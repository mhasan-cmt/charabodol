package com.plantswap.deal.mapper;

import com.plantswap.common.storage.StorageService;
import com.plantswap.deal.domain.Deal;
import com.plantswap.deal.domain.DealEnums.Actor;
import com.plantswap.deal.domain.DealEvent;
import com.plantswap.deal.dto.DealResponse;
import com.plantswap.listing.mapper.ListingMapper;
import com.plantswap.user.domain.User;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Hand-written: most fields depend on the viewer (role, allowed actions), which MapStruct would only
 * express through expressions. Nested listings reuse the MapStruct {@link ListingMapper}.
 */
@Component
public class DealMapper {

    private final ListingMapper listings;
    private final StorageService storage;

    public DealMapper(ListingMapper listings, StorageService storage) {
        this.listings = listings;
        this.storage = storage;
    }

    public DealResponse toResponse(Deal d, UUID viewer, List<DealEvent> events) {
        Actor role = d.roleOf(viewer);
        DealResponse.Handover handover = d.getHandoverProposedBy() == null ? null : new DealResponse.Handover(
                d.getHandoverMethod(), d.getHandoverPlace(), d.getHandoverAt(),
                d.getHandoverProposedBy().getPublicId(), d.getHandoverConfirmedAt());
        return new DealResponse(
                d.getPublicId(), d.getType(), d.getStatus(), role, List.copyOf(d.allowedActions(role)),
                d.getConversation() == null ? null : d.getConversation().getPublicId(),
                listings.toCard(d.getTargetListing()),
                d.getOfferedListing() == null ? null : listings.toCard(d.getOfferedListing()),
                party(d.getOwner()), party(d.getRequester()),
                d.getMessage(), d.getPrice(),
                d.getDeliveryCharge() == null ? null : new DealResponse.Delivery(d.getDeliveryCharge(), d.getDeliveryAddress()),
                d.getDeclineReason(), d.getCancelReason(),
                d.getCancelledBy() == null ? null : d.getCancelledBy().getPublicId(),
                handover, d.getOwnerConfirmedAt(), d.getRequesterConfirmedAt(), d.getExpiresAt(),
                d.getAcceptedAt(), d.getCompletedAt(), d.getCreatedAt(), d.getUpdatedAt(),
                events.stream().map(this::event).toList());
    }

    private DealResponse.Party party(User u) {
        return new DealResponse.Party(u.getPublicId(), u.getDisplayName(), storage.publicUrl(u.getAvatarKey()));
    }

    private DealResponse.Event event(DealEvent e) {
        return new DealResponse.Event(e.getActor() == null ? null : e.getActor().getPublicId(),
                e.getFromStatus(), e.getToStatus(), e.getPayload(), e.getCreatedAt());
    }
}
