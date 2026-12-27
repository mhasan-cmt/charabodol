package com.plantswap.deal.dto;

import com.plantswap.deal.domain.DealEnums.Action;
import com.plantswap.deal.domain.DealEnums.Actor;
import com.plantswap.deal.domain.DealEnums.HandoverMethod;
import com.plantswap.deal.domain.DealEnums.Status;
import com.plantswap.listing.domain.ListingEnums.Type;
import com.plantswap.listing.dto.ListingCard;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A deal as one participant sees it. {@code price} is set on SELL deals (taka, paid directly at handover).
 * {@code myRole} and {@code allowedActions} are for the caller;
 * {@code events} (the timeline) is only filled on the detail endpoint.
 */
public record DealResponse(
        UUID publicId,
        Type type,
        Status status,
        Actor myRole,
        List<Action> allowedActions,
        UUID conversationId,
        ListingCard targetListing,
        ListingCard offeredListing,
        Party owner,
        Party requester,
        String message,
        Integer price,
        Delivery delivery,
        String declineReason,
        String cancelReason,
        UUID cancelledBy,
        Handover handover,
        Instant ownerConfirmedAt,
        Instant requesterConfirmedAt,
        Instant expiresAt,
        Instant acceptedAt,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt,
        List<Event> events) {

    @Schema(name = "DealParty")
    public record Party(UUID publicId, String displayName, String avatarUrl) {}

    /** Home delivery asked for with the request; {@code null} on the deal = pickup/meetup. Paid to the owner directly. */
    @Schema(name = "DealDelivery")
    public record Delivery(int charge, String address) {}

    /** {@code confirmedAt == null} means the proposal is waiting for the other side. */
    @Schema(name = "DealHandover")
    public record Handover(HandoverMethod method, String place, Instant at, UUID proposedBy, Instant confirmedAt) {}

    /** {@code actor == null} means the system (auto-decline, expiry, auto-complete). */
    @Schema(name = "DealEvent")
    public record Event(UUID actor, Status fromStatus, Status toStatus, Map<String, String> payload, Instant createdAt) {}
}
