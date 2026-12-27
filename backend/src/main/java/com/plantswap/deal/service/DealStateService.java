package com.plantswap.deal.service;

import static com.plantswap.deal.domain.DealEnums.Actor.OWNER;
import static com.plantswap.deal.domain.DealEnums.Actor.REQUESTER;
import static com.plantswap.deal.domain.DealEnums.Actor.SYSTEM;
import static com.plantswap.deal.domain.DealEnums.Status.ACCEPTED;
import static com.plantswap.deal.domain.DealEnums.Status.CANCELLED;
import static com.plantswap.deal.domain.DealEnums.Status.COMPLETED;
import static com.plantswap.deal.domain.DealEnums.Status.DECLINED;
import static com.plantswap.deal.domain.DealEnums.Status.EXPIRED;
import static com.plantswap.deal.domain.DealEnums.Status.PROPOSED;
import static com.plantswap.deal.domain.DealEnums.Status.SCHEDULED;
import static com.plantswap.deal.domain.DealEnums.Status.WITHDRAWN;

import com.plantswap.chat.domain.Conversation;
import com.plantswap.chat.service.ChatService;
import com.plantswap.common.ApiException;
import com.plantswap.common.realtime.Push;
import java.util.HashMap;
import java.util.List;
import com.plantswap.deal.domain.Deal;
import com.plantswap.deal.domain.DealEnums.Actor;
import com.plantswap.deal.domain.DealEnums.Status;
import com.plantswap.deal.domain.DealEvent;
import com.plantswap.deal.repository.DealEventRepository;
import com.plantswap.deal.repository.DealRepository;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingEnums;
import com.plantswap.listing.service.ListingStateService;
import com.plantswap.notification.service.NotificationService;
import com.plantswap.user.domain.User;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * The only place a deal's status changes (STATE_MACHINES §2), including the listing side effects:
 * reserve on accept, release on cancel/expire, complete on completion. Callers lock first ({@link DealLocks}).
 */
@Service
public class DealStateService {

    public static final Duration ACCEPTED_TTL = Duration.ofDays(14);
    public static final String REASON_DISPUTE = "DISPUTE";
    public static final String REASON_LISTING_RESERVED = "LISTING_RESERVED";
    public static final String REASON_OFFERED_UNAVAILABLE = "OFFERED_LISTING_UNAVAILABLE"; // EC02

    private record Edge(Status from, Status to, Actor actor) {}

    private static final Set<Edge> EDGES = Stream.of(
            edges(PROPOSED, ACCEPTED, OWNER),
            edges(PROPOSED, DECLINED, OWNER, SYSTEM),
            edges(PROPOSED, WITHDRAWN, REQUESTER),
            edges(PROPOSED, EXPIRED, SYSTEM),
            edges(ACCEPTED, SCHEDULED, OWNER, REQUESTER),   // the other party confirms the handover
            edges(SCHEDULED, SCHEDULED, OWNER, REQUESTER),  // reschedule confirmed
            edges(ACCEPTED, CANCELLED, OWNER, REQUESTER, SYSTEM),
            edges(SCHEDULED, CANCELLED, OWNER, REQUESTER, SYSTEM),
            edges(ACCEPTED, EXPIRED, SYSTEM),
            edges(SCHEDULED, EXPIRED, SYSTEM),
            edges(SCHEDULED, COMPLETED, OWNER, REQUESTER, SYSTEM))
            .flatMap(Set::stream).collect(Collectors.toUnmodifiableSet());

    private final DealRepository deals;
    private final DealEventRepository events;
    private final ListingStateService listingState;
    private final DealLocks locks;
    private final ChatService chat;
    private final Push push;
    private final NotificationService notifications;

    public DealStateService(DealRepository deals, DealEventRepository events, ListingStateService listingState,
            DealLocks locks, ChatService chat, Push push, NotificationService notifications) {
        this.notifications = notifications;
        this.deals = deals;
        this.events = events;
        this.listingState = listingState;
        this.locks = locks;
        this.chat = chat;
        this.push = push;
    }

    public static boolean isLegal(Status from, Status to, Actor actor) {
        return EDGES.contains(new Edge(from, to, actor));
    }

    /**
     * Applies {@code from → to}. Returns false (no change, no event) when the deal is already in
     * {@code to} and {@code actor} could have put it there — a retried tap is a success (EC03).
     */
    public boolean transition(Deal deal, Status to, Actor actor, User actorUser, Map<String, String> details) {
        Map<String, String> payload = details == null ? Map.of() : details;
        Status from = deal.getStatus();
        if (from == to && to != SCHEDULED && EDGES.stream().anyMatch(e -> e.to() == to && e.actor() == actor)) {
            return false;
        }
        if (!isLegal(from, to, actor)) throw new ApiException(HttpStatus.CONFLICT, "DEAL_INVALID_TRANSITION");
        if (to == COMPLETED && actor != SYSTEM && !deal.receiptComplete()) {
            throw new ApiException(HttpStatus.CONFLICT, "DEAL_INVALID_TRANSITION");
        }
        Instant now = Instant.now();
        switch (to) {
            case ACCEPTED -> reserve(deal, now);
            case CANCELLED, EXPIRED -> {
                boolean dispute = REASON_DISPUTE.equals(payload.get("reason"));
                if (from != PROPOSED && !dispute) release(deal); // EC06: disputed listings wait for their owners
            }
            case COMPLETED -> {
                forEachListing(deal, l -> listingState.transition(l, ListingEnums.Status.COMPLETED, ListingStateService.Actor.SYSTEM));
                deal.complete(now);
            }
            default -> { }
        }
        deal.changeStatus(to);
        record(deal, actorUser, from, to, payload);
        return true;
    }

    /**
     * Timeline entry (every transition, creation, handover proposals). Each one is also posted as a
     * system message in the deal's conversation and pushed to both sides' {@code /queue/deals}.
     */
    public void record(Deal deal, User actor, Status from, Status to, Map<String, String> payload) {
        Map<String, String> details = payload == null ? Map.of() : payload;
        events.save(new DealEvent(deal, actor, from, to, details));

        Map<String, String> system = new HashMap<>(details);
        system.put("dealId", deal.getPublicId().toString());
        if (actor != null) system.put("actor", actor.getPublicId().toString());
        String code = "DEAL_" + details.getOrDefault("type", to.name());
        chat.postSystem(conversation(deal), code, system);
        push.afterCommit(List.of(deal.getOwner().getPublicId(), deal.getRequester().getPublicId()), Push.DEALS,
                Map.of("dealId", deal.getPublicId().toString(), "status", to.name()));
        notifyOthers(deal, actor, to, code);
    }

    /**
     * PRODUCT_SPEC §4.7: everyone in the deal except whoever acted hears about it. System events go to
     * both sides, except an automatic decline, which only the requester needs to know about.
     */
    private void notifyOthers(Deal deal, User actor, Status to, String code) {
        Map<String, String> payload = new HashMap<>();
        payload.put("dealId", deal.getPublicId().toString());
        payload.put("listingTitle", deal.getTargetListing().getTitle());
        if (actor != null) payload.put("actorName", actor.getDisplayName());
        for (User user : List.of(deal.getOwner(), deal.getRequester())) {
            boolean acted = actor != null && actor.getId().equals(user.getId());
            boolean ownerOfAutoDecline = actor == null && to == DECLINED && user == deal.getOwner();
            if (!acted && !ownerOfAutoDecline) notifications.notify(user, code, payload, "/deals/" + deal.getPublicId());
        }
    }

    /** Deals created before chat existed get their conversation on first use. */
    private Conversation conversation(Deal deal) {
        if (deal.getConversation() != null) return deal.getConversation();
        Conversation c = chat.forDeal(deal.getTargetListing(), deal.getOwner(), deal.getRequester());
        deal.linkConversation(c);
        return c;
    }

    private void reserve(Deal deal, Instant now) {
        forEachListing(deal, l -> {
            if (l.getStatus() != ListingEnums.Status.ACTIVE) throw new ApiException(HttpStatus.CONFLICT, "LISTING_NOT_ACTIVE");
        });
        forEachListing(deal, l -> listingState.transition(l, ListingEnums.Status.RESERVED, ListingStateService.Actor.SYSTEM));
        deal.accept(now, now.plus(ACCEPTED_TTL));
        declineOthers(deal);
    }

    /** Every other PROPOSED deal touching either reserved listing is auto-declined. */
    private void declineOthers(Deal accepted) {
        Set<Long> reserved = Stream.of(accepted.getTargetListing(), accepted.getOfferedListing())
                .filter(l -> l != null).map(Listing::getId).collect(Collectors.toSet());
        for (Long listingId : reserved) {
            for (Deal other : deals.findInvolving(listingId, Set.of(PROPOSED))) {
                if (other.getId().equals(accepted.getId())) continue;
                declineForUnavailableListing(other, reserved, REASON_LISTING_RESERVED);
            }
        }
    }

    /**
     * EC02: {@code other} loses a listing it depends on. The caller holds the listing locks.
     * Reason is OFFERED_LISTING_UNAVAILABLE when it was the offered plant that went away.
     */
    public void declineForUnavailableListing(Deal other, Set<Long> goneListingIds, String targetGoneReason) {
        locks.lockDeal(other);
        if (other.getStatus() != PROPOSED) return; // already handled in this or another transaction
        boolean targetGone = goneListingIds.contains(other.getTargetListing().getId());
        String reason = targetGone ? targetGoneReason : REASON_OFFERED_UNAVAILABLE;
        other.setDeclineReason(reason);
        transition(other, DECLINED, SYSTEM, null, Map.of("reason", reason));
    }

    private void release(Deal deal) {
        forEachListing(deal, l -> {
            if (l.getStatus() == ListingEnums.Status.RESERVED) {
                listingState.transition(l, ListingEnums.Status.ACTIVE, ListingStateService.Actor.SYSTEM);
            }
        });
    }

    private static void forEachListing(Deal deal, java.util.function.Consumer<Listing> action) {
        action.accept(deal.getTargetListing());
        if (deal.getOfferedListing() != null) action.accept(deal.getOfferedListing());
    }

    private static Set<Edge> edges(Status from, Status to, Actor... actors) {
        return Stream.of(actors).map(a -> new Edge(from, to, a)).collect(Collectors.toSet());
    }
}
