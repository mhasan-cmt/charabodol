package com.plantswap.chat.service;

import com.plantswap.chat.domain.Conversation;
import com.plantswap.chat.domain.Message;
import com.plantswap.chat.dto.ChatDtos;
import com.plantswap.chat.mapper.ChatMapper;
import com.plantswap.chat.repository.ConversationRepository;
import com.plantswap.chat.repository.MessageRepository;
import com.plantswap.chat.repository.ReadState;
import com.plantswap.common.ApiException;
import com.plantswap.common.PageResponse;
import com.plantswap.common.image.ImageProcessor;
import com.plantswap.common.ratelimit.RateLimiter;
import com.plantswap.common.realtime.Push;
import com.plantswap.common.storage.StorageService;
import com.plantswap.common.upload.Uploads;
import com.plantswap.deal.repository.DealRepository;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingEnums;
import com.plantswap.listing.repository.ListingRepository;
import com.plantswap.moderation.Blocks;
import com.plantswap.user.domain.User;
import com.plantswap.user.domain.UserStatus;
import com.plantswap.user.service.UserService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Conversations, messages, read state and system messages. Every write pushes to both participants after commit. */
@Service
@Transactional
public class ChatService {

    static final int MESSAGES_PER_MINUTE = 30;  // EC16 / EC25 flood control
    static final int IMAGES_PER_HOUR = 30;
    static final int IMAGE_MAX_SIDE = 1280;
    static final int MAX_PAGE = 100;

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ReadState reads;
    private final ChatMapper mapper;
    private final ListingRepository listings;
    private final DealRepository deals;
    private final UserService users;
    private final Blocks blocks;
    private final RateLimiter rateLimiter;
    private final ImageProcessor images;
    private final StorageService storage;
    private final Uploads uploads;
    private final Push push;

    public ChatService(ConversationRepository conversations, MessageRepository messages, ReadState reads,
            ChatMapper mapper, ListingRepository listings, DealRepository deals, UserService users, Blocks blocks,
            RateLimiter rateLimiter, ImageProcessor images, StorageService storage, Uploads uploads, Push push) {
        this.conversations = conversations;
        this.messages = messages;
        this.reads = reads;
        this.mapper = mapper;
        this.listings = listings;
        this.deals = deals;
        this.users = users;
        this.blocks = blocks;
        this.rateLimiter = rateLimiter;
        this.images = images;
        this.storage = storage;
        this.uploads = uploads;
        this.push = push;
    }

    // ---- conversations ----

    /** "Is this still available?": get-or-create my conversation with the listing's owner. */
    public ChatDtos.ConversationDto open(UUID userId, UUID listingId) {
        User me = users.current(userId);
        Listing listing = listings.findByPublicId(listingId).orElseThrow(ChatService::notFound);
        User owner = listing.getOwner();
        if (owner.getId().equals(me.getId())) throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "CHAT_OWN_LISTING");
        if (blocks.between(me.getId(), owner.getId())) throw blocked();
        var existing = find(listing, me, owner);
        if (existing != null) return view(existing, me);
        if (listing.getStatus() != ListingEnums.Status.ACTIVE) throw new ApiException(HttpStatus.CONFLICT, "LISTING_NOT_ACTIVE");
        return view(create(listing, me, owner), me);
    }

    /** For deals: the conversation the deal's system messages go to, created if needed. No checks. */
    public Conversation forDeal(Listing target, User owner, User requester) {
        Conversation c = find(target, owner, requester);
        return c != null ? c : create(target, owner, requester);
    }

    @Transactional(readOnly = true)
    public PageResponse<ChatDtos.ConversationDto> list(UUID userId, int page, int size) {
        User me = users.current(userId);
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        Page<Conversation> result = conversations.findForUser(me.getId(), PageRequest.of(pageNo, pageSize));
        Map<Long, Long> unread = reads.unreadByConversation(me.getId());
        List<ChatDtos.ConversationDto> items = result.getContent().stream()
                .map(c -> view(c, me, unread.getOrDefault(c.getId(), 0L))).toList();
        return new PageResponse<>(items, pageNo, pageSize, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public long unreadTotal(UUID userId) {
        User me = users.current(userId);
        return reads.unreadByConversation(me.getId()).values().stream().mapToLong(Long::longValue).sum();
    }

    @Transactional(readOnly = true)
    public ChatDtos.ConversationDto get(UUID userId, UUID conversationId) {
        User me = users.current(userId);
        return view(participantOf(conversationId, me), me);
    }

    // ---- messages ----

    /** History: {@code before} pages backwards (newest first page when absent); {@code after} catches up after a reconnect (EC23). */
    @Transactional(readOnly = true)
    public List<ChatDtos.MessageDto> history(UUID userId, UUID conversationId, Long before, Long after, int size) {
        User me = users.current(userId);
        Conversation c = participantOf(conversationId, me);
        PageRequest limit = PageRequest.of(0, Math.min(Math.max(size, 1), MAX_PAGE));
        List<Message> found = after != null
                ? messages.findAfter(c.getId(), after, limit)
                : messages.findBefore(c.getId(), before == null ? Long.MAX_VALUE : before, limit).reversed();
        return found.stream().map(mapper::message).toList(); // always oldest → newest
    }

    public ChatDtos.MessageDto send(UUID userId, UUID conversationId, ChatDtos.Send req) {
        User me = users.current(userId);
        Conversation c = participantOf(conversationId, me);
        if (req.clientId() != null) {
            var dup = messages.findBySenderIdAndClientId(me.getId(), req.clientId());
            if (dup.isPresent()) return mapper.message(dup.get()); // resend after a flaky network (EC23)
        }
        requireWritable(c, me);
        rateLimiter.check("msg:" + userId, MESSAGES_PER_MINUTE, Duration.ofMinutes(1));
        Message m = "IMAGE".equals(req.kind()) ? imageMessage(c, me, req) : textMessage(c, me, req);
        try {
            messages.saveAndFlush(m);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT"); // concurrent resend with the same clientId
        }
        c.touch(Instant.now());
        reads.markRead(c.getId(), me.getId(), m.getId()); // my own message is never unread for me
        return publish(c, m);
    }

    /** Upload first, then send an IMAGE message with the returned key. Unused keys are cleaned up (EC20). */
    public ChatDtos.ImageUploaded uploadImage(UUID userId, UUID conversationId, byte[] bytes) {
        User me = users.current(userId);
        Conversation c = participantOf(conversationId, me);
        requireWritable(c, me);
        rateLimiter.check("chat-image:" + userId, IMAGES_PER_HOUR, Duration.ofHours(1));
        byte[] webp = images.toWebp(bytes, IMAGE_MAX_SIDE);
        String key = "chat/" + c.getPublicId() + "/" + UUID.randomUUID() + ".webp";
        storage.put(key, webp, "image/webp");
        try {
            uploads.record(me.getId(), key, Uploads.Purpose.CHAT);
        } catch (RuntimeException e) {
            storage.deleteQuietly(key);
            throw e;
        }
        return new ChatDtos.ImageUploaded(key);
    }

    /** Moves my read pointer forward and tells both sides (my other tabs, their "seen" tick — EC24). */
    public void markRead(UUID userId, UUID conversationId, long lastMessageId) {
        User me = users.current(userId);
        Conversation c = participantOf(conversationId, me);
        Message m = messages.findById(lastMessageId)
                .filter(x -> x.getConversation().getId().equals(c.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED"));
        reads.markRead(c.getId(), me.getId(), m.getId());
        long pointer = reads.lastRead(c.getId(), me.getId());
        push.afterCommit(participants(c), Push.MESSAGES, ChatDtos.Event.read(c.getPublicId(), me.getPublicId(), pointer));
    }

    /** System messages (deal events, listing updates). Posted even into read-only conversations: they're facts. */
    public void postSystem(Conversation c, String code, Map<String, String> payload) {
        Message m = messages.saveAndFlush(Message.system(c, code, payload));
        c.touch(Instant.now());
        publish(c, m);
    }

    /** EC09: an ACTIVE listing changed after people started talking about it. */
    public void listingUpdated(Listing listing) {
        for (Conversation c : conversations.findByListingId(listing.getId())) {
            postSystem(c, "LISTING_UPDATED", Map.of("listingId", listing.getPublicId().toString()));
        }
    }

    // ---- helpers ----

    private Message textMessage(Conversation c, User me, ChatDtos.Send req) {
        if (req.body() == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        return Message.fromUser(c, me, Message.Kind.TEXT, req.body(), null, req.clientId());
    }

    private Message imageMessage(Conversation c, User me, ChatDtos.Send req) {
        String key = req.imageKey();
        boolean ownsKey = key != null && key.startsWith("chat/" + c.getPublicId() + "/")
                && uploads.attach(me.getId(), key, Uploads.Purpose.CHAT);
        if (!ownsKey) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        return Message.fromUser(c, me, Message.Kind.IMAGE, req.body(), key, req.clientId());
    }

    private ChatDtos.MessageDto publish(Conversation c, Message m) {
        ChatDtos.MessageDto dto = mapper.message(m);
        push.afterCommit(participants(c), Push.MESSAGES, ChatDtos.Event.message(dto));
        return dto;
    }

    /** EC14 / EC26: the conversation stays readable, but nobody can send. */
    private String readOnlyReason(Conversation c, User me) {
        User other = c.other(me.getId());
        if (blocks.between(me.getId(), other.getId())) return "BLOCKED";
        if (c.getListing().getStatus() == ListingEnums.Status.REMOVED) return "LISTING_REMOVED";
        if (other.getStatus() == UserStatus.SUSPENDED) return "USER_SUSPENDED";
        return null;
    }

    private void requireWritable(Conversation c, User me) {
        String reason = readOnlyReason(c, me);
        if ("BLOCKED".equals(reason)) throw blocked();
        if (reason != null) throw new ApiException(HttpStatus.CONFLICT, "CONVERSATION_READ_ONLY");
    }

    private ChatDtos.ConversationDto view(Conversation c, User me) {
        return view(c, me, reads.unreadByConversation(me.getId()).getOrDefault(c.getId(), 0L));
    }

    private ChatDtos.ConversationDto view(Conversation c, User me, long unread) {
        Message last = messages.findFirstByConversationIdOrderByIdDesc(c.getId()).orElse(null);
        long otherId = c.other(me.getId()).getId();
        return mapper.conversation(c, me, last, unread, readOnlyReason(c, me),
                reads.lastRead(c.getId(), me.getId()), reads.lastRead(c.getId(), otherId),
                deals.findByConversationIdOrderByCreatedAtDesc(c.getId()));
    }

    private Conversation participantOf(UUID conversationId, User me) {
        Conversation c = conversations.findByPublicId(conversationId).orElseThrow(ChatService::notFound);
        if (!c.hasParticipant(me.getId())) throw notFound(); // don't reveal other people's chats
        return c;
    }

    private Conversation find(Listing listing, User one, User other) {
        long a = Math.min(one.getId(), other.getId());
        long b = Math.max(one.getId(), other.getId());
        return conversations.findByListingIdAndUserAIdAndUserBId(listing.getId(), a, b).orElse(null);
    }

    private Conversation create(Listing listing, User one, User other) {
        try {
            return conversations.saveAndFlush(new Conversation(listing, one, other));
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT"); // both opened it at the same instant; retry finds it
        }
    }

    private static List<UUID> participants(Conversation c) {
        return List.of(c.getUserA().getPublicId(), c.getUserB().getPublicId());
    }

    private static ApiException blocked() {
        return new ApiException(HttpStatus.FORBIDDEN, "USER_BLOCKED");
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
    }
}
