package com.plantswap.chat.mapper;

import com.plantswap.chat.domain.Conversation;
import com.plantswap.chat.domain.Message;
import com.plantswap.chat.dto.ChatDtos;
import com.plantswap.common.TextWarnings;
import com.plantswap.common.storage.StorageService;
import com.plantswap.deal.domain.Deal;
import com.plantswap.listing.domain.Listing;
import com.plantswap.user.domain.User;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Component;

/** Hand-written like DealMapper: image URLs are signed per read and some fields depend on the viewer. */
@Component
public class ChatMapper {

    /** Chat photos are private: links are signed and short-lived (re-signed on every fetch). */
    static final Duration IMAGE_URL_TTL = Duration.ofHours(6);

    private final StorageService storage;

    public ChatMapper(StorageService storage) {
        this.storage = storage;
    }

    public ChatDtos.MessageDto message(Message m) {
        // EC11, except on a sale listing where talking about the price is the point.
        boolean warn = m.getKind() == Message.Kind.TEXT
                && m.getConversation().getListing().getType() != com.plantswap.listing.domain.ListingEnums.Type.SELL
                && TextWarnings.check(m.getBody()).contains(TextWarnings.PRICE_MENTIONED); // EC11
        return new ChatDtos.MessageDto(m.getId(), m.getConversation().getPublicId(),
                m.getSender() == null ? null : m.getSender().getPublicId(), m.getKind(), m.getBody(),
                storage.presignedUrl(m.getImageKey(), IMAGE_URL_TTL), m.getClientId(), m.getSystemCode(),
                m.getKind() == Message.Kind.SYSTEM ? m.getSystemPayload() : null, m.getCreatedAt(), warn,
                m.getRemovedAt() != null);
    }

    public ChatDtos.Party party(User u) {
        return new ChatDtos.Party(u.getPublicId(), u.getDisplayName(), storage.publicUrl(u.getAvatarKey()));
    }

    public ChatDtos.ListingRef listing(Listing l) {
        String cover = l.getImages().isEmpty() ? null : storage.publicUrl(l.getImages().getFirst().getThumbKey());
        return new ChatDtos.ListingRef(l.getPublicId(), l.getTitle(), cover, l.getType(), l.getStatus(),
                l.getOwner().getPublicId());
    }

    public ChatDtos.DealRef deal(Deal d) {
        return new ChatDtos.DealRef(d.getPublicId(), d.getType(), d.getStatus());
    }

    public ChatDtos.ConversationDto conversation(Conversation c, User me, Message last, long unread, String readOnlyReason,
            long myLastRead, long otherLastRead, List<Deal> deals) {
        return new ChatDtos.ConversationDto(c.getPublicId(), listing(c.getListing()), party(c.other(me.getId())),
                last == null ? null : message(last), unread, readOnlyReason != null, readOnlyReason,
                myLastRead, otherLastRead, deals.stream().map(this::deal).toList(), c.getLastMessageAt());
    }
}
