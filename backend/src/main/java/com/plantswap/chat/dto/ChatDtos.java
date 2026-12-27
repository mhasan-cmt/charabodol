package com.plantswap.chat.dto;

import com.plantswap.chat.domain.Message;
import com.plantswap.common.Normalize;
import com.plantswap.deal.domain.DealEnums;
import com.plantswap.listing.domain.ListingEnums;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Request/response shapes for chat (REST and STOMP). */
public final class ChatDtos {

    private ChatDtos() {}

    @Schema(name = "OpenConversationRequest")
    public record Open(@NotNull UUID listingId) {}

    /** TEXT needs {@code body}; IMAGE needs an {@code imageKey} from the image upload. {@code clientId} de-duplicates resends (EC23). */
    @Schema(name = "SendMessageRequest")
    public record Send(@NotNull @Pattern(regexp = "TEXT|IMAGE") String kind,
            @Size(max = Message.MAX_BODY) String body, @Size(max = 200) String imageKey,
            @Size(max = 64) String clientId) {
        public Send {
            body = Normalize.text(body);
            clientId = Normalize.text(clientId);
        }
    }

    @Schema(name = "MarkReadRequest")
    public record Read(@NotNull Long lastMessageId) {}

    @Schema(name = "ChatImageUpload")
    public record ImageUploaded(String imageKey) {}

    /**
     * {@code senderId == null} = system message ({@code systemCode} + {@code systemPayload}, translated
     * by the client). {@code safetyWarning} (EC11) flags money/payment talk; the client shows it to the recipient.
     * {@code removed}: a moderator removed it; body and image are gone.
     */
    @Schema(name = "ChatMessage")
    public record MessageDto(Long id, UUID conversationId, UUID senderId, Message.Kind kind, String body,
            String imageUrl, String clientId, String systemCode, Map<String, String> systemPayload, Instant createdAt,
            boolean safetyWarning, boolean removed) {}

    @Schema(name = "ChatParty")
    public record Party(UUID publicId, String displayName, String avatarUrl) {}

    @Schema(name = "ChatListing")
    public record ListingRef(UUID publicId, String title, String coverThumbUrl, ListingEnums.Type type,
            ListingEnums.Status status, UUID ownerId) {}

    @Schema(name = "ChatDealRef")
    public record DealRef(UUID publicId, ListingEnums.Type type, DealEnums.Status status) {}

    /**
     * {@code readOnly} with {@code readOnlyReason} BLOCKED | LISTING_REMOVED | USER_SUSPENDED (EC14, EC26).
     * Read pointers drive "seen" receipts. {@code deals} = deals linked to this conversation, newest first.
     */
    @Schema(name = "Conversation")
    public record ConversationDto(UUID publicId, ListingRef listing, Party other, MessageDto lastMessage,
            long unreadCount, boolean readOnly, String readOnlyReason, long myLastReadMessageId,
            long otherLastReadMessageId, List<DealRef> deals, Instant lastMessageAt) {}

    /** Frames on {@code /user/queue/messages}: type MESSAGE carries {@code message}; READ carries reader + pointer. */
    @Schema(name = "ChatEvent")
    public record Event(String type, UUID conversationId, MessageDto message, UUID reader, Long lastReadMessageId) {
        public static Event message(MessageDto m) {
            return new Event("MESSAGE", m.conversationId(), m, null, null);
        }

        public static Event read(UUID conversationId, UUID reader, long lastReadMessageId) {
            return new Event("READ", conversationId, null, reader, lastReadMessageId);
        }
    }

    /** Sent on {@code /user/queue/errors} when a STOMP send fails. */
    @Schema(name = "ChatError")
    public record Error(String code, UUID conversationId, String clientId) {}
}
