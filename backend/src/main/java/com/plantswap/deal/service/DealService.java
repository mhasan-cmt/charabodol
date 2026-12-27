package com.plantswap.deal.service;

import static com.plantswap.deal.domain.DealEnums.Status.ACCEPTED;
import static com.plantswap.deal.domain.DealEnums.Status.CANCELLED;
import static com.plantswap.deal.domain.DealEnums.Status.COMPLETED;
import static com.plantswap.deal.domain.DealEnums.Status.DECLINED;
import static com.plantswap.deal.domain.DealEnums.Status.PROPOSED;
import static com.plantswap.deal.domain.DealEnums.Status.SCHEDULED;
import static com.plantswap.deal.domain.DealEnums.Status.WITHDRAWN;

import com.plantswap.chat.service.ChatService;
import com.plantswap.common.ApiException;
import com.plantswap.moderation.Blocks;
import com.plantswap.common.PageResponse;
import com.plantswap.common.ratelimit.RateLimiter;
import com.plantswap.deal.domain.Deal;
import com.plantswap.deal.domain.DealEnums.Actor;
import com.plantswap.deal.domain.DealEnums.Status;
import com.plantswap.deal.dto.DealRequests;
import com.plantswap.deal.dto.DealResponse;
import com.plantswap.deal.mapper.DealMapper;
import com.plantswap.deal.repository.DealEventRepository;
import com.plantswap.deal.repository.DealRepository;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingEnums;
import com.plantswap.listing.domain.ListingEnums.Type;
import com.plantswap.listing.domain.ListingUnavailableEvent;
import com.plantswap.listing.repository.ListingRepository;
import com.plantswap.moderation.SystemReports;
import com.plantswap.user.domain.User;
import com.plantswap.user.service.UserService;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Deal use cases. Every status change goes through {@link DealStateService} after {@link DealLocks}. */
@Service
@Transactional
public class DealService {

    static final Duration PROPOSED_TTL = Duration.ofDays(7);
    static final int MAX_OPEN_GIVEAWAY_REQUESTS = 5;   // PRODUCT_SPEC §4.3
    static final int OFFERS_PER_DAY = 20;               // EC16
    static final int GIVEAWAY_REQUESTS_PER_IP_PER_DAY = 10; // EC10
    public static final String REASON_LISTING_UNAVAILABLE = "LISTING_UNAVAILABLE";
    public static final String REASON_USER_BLOCKED = "USER_BLOCKED";
    public static final String REASON_USER_SUSPENDED = "USER_SUSPENDED";   // EC07
    public static final String REASON_ACCOUNT_DELETED = "ACCOUNT_DELETED"; // EC41

    public enum RoleFilter { owner, requester }

    public record Created(DealResponse deal, boolean replayed) {}

    private final DealRepository deals;
    private final DealEventRepository events;
    private final DealStateService state;
    private final DealLocks locks;
    private final DealMapper mapper;
    private final ListingRepository listings;
    private final UserService users;
    private final RateLimiter rateLimiter;
    private final IdempotencyKeys idempotency;
    private final SystemReports reports;
    private final ChatService chat;
    private final Blocks blocks;

    public DealService(DealRepository deals, DealEventRepository events, DealStateService state, DealLocks locks,
            DealMapper mapper, ListingRepository listings, UserService users, RateLimiter rateLimiter,
            IdempotencyKeys idempotency, SystemReports reports, ChatService chat, Blocks blocks) {
        this.chat = chat;
        this.blocks = blocks;
        this.deals = deals;
        this.events = events;
        this.state = state;
        this.locks = locks;
        this.mapper = mapper;
        this.listings = listings;
        this.users = users;
        this.rateLimiter = rateLimiter;
        this.idempotency = idempotency;
        this.reports = reports;
    }

    // ---- create ----

    /** EC03: a repeated {@code Idempotency-Key} returns the deal it created instead of a second one. */
    public Created create(UUID userId, DealRequests.Create req, String idempotencyKey, String clientIp) {
        UUID replay = idempotency.begin(userId, idempotencyKey);
        if (replay != null) return new Created(get(userId, replay), true);
        rateLimiter.check("deal:" + userId, OFFERS_PER_DAY, Duration.ofDays(1));
        User requester = users.current(userId);
        Listing target = listings.findByPublicId(req.targetListingId()).orElseThrow(DealService::notFound);
        Listing offered = req.offeredListingId() == null ? null
                : listings.findByPublicId(req.offeredListingId()).orElseThrow(DealService::notFound);
        locks.lockListings(target, offered); // nobody reserves/archives them while we check (EC01)
        checkCreate(requester, target, offered, clientIp);
        if (req.deliveryAddress() != null && target.getDeliveryCharge() == null) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "DELIVERY_NOT_OFFERED");
        }

        Deal deal = new Deal(target, offered, requester, req.message(), req.deliveryAddress(),
                Instant.now().plus(PROPOSED_TTL));
        deal.linkConversation(chat.forDeal(target, target.getOwner(), requester));
        try {
            deals.saveAndFlush(deal);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "DEAL_DUPLICATE"); // partial unique index backstop
        }
        state.record(deal, requester, null, PROPOSED, Map.of());
        idempotency.complete(userId, idempotencyKey, deal.getPublicId());
        return new Created(view(deal, userId, true), false);
    }

    private void checkCreate(User requester, Listing target, Listing offered, String clientIp) {
        if (target.getStatus() != ListingEnums.Status.ACTIVE) throw new ApiException(HttpStatus.CONFLICT, "LISTING_NOT_ACTIVE");
        if (target.getOwner().getId().equals(requester.getId())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "DEAL_OWN_LISTING"); // EC08
        }
        if (blocks.between(requester.getId(), target.getOwner().getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "USER_BLOCKED"); // EC14
        }
        if (target.getType() == Type.SWAP) {
            boolean validOffer = offered != null && offered.getType() == Type.SWAP
                    && offered.getOwner().getId().equals(requester.getId());
            if (!validOffer) throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_FAILED"); // EC08
            if (offered.getStatus() != ListingEnums.Status.ACTIVE) throw new ApiException(HttpStatus.CONFLICT, "LISTING_NOT_ACTIVE");
        } else if (offered != null) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_FAILED");
        } else if (target.getType() == Type.GIVEAWAY) {
            long open = deals.countByRequesterIdAndTypeAndStatusIn(requester.getId(), Type.GIVEAWAY, Status.OPEN);
            if (open >= MAX_OPEN_GIVEAWAY_REQUESTS) throw new ApiException(HttpStatus.CONFLICT, "GIVEAWAY_REQUEST_LIMIT");
            rateLimiter.check("giveaway-ip:" + clientIp, GIVEAWAY_REQUESTS_PER_IP_PER_DAY, Duration.ofDays(1)); // EC10
        }
        if (deals.existsByTargetListingIdAndRequesterIdAndStatusIn(target.getId(), requester.getId(), Status.OPEN)) {
            throw new ApiException(HttpStatus.CONFLICT, "DEAL_DUPLICATE");
        }
    }

    // ---- actions (each: load, check participant, lock, transition) ----

    public DealResponse accept(UUID userId, UUID dealId) {
        return act(userId, dealId, (d, role, user) -> state.transition(d, ACCEPTED, role, user, Map.of()));
    }

    public DealResponse decline(UUID userId, UUID dealId, String reason) {
        return act(userId, dealId, (d, role, user) -> {
            if (d.getStatus() == PROPOSED && role == Actor.OWNER) d.setDeclineReason(reason);
            state.transition(d, DECLINED, role, user, reason == null ? Map.of() : Map.of("reason", reason));
        });
    }

    public DealResponse withdraw(UUID userId, UUID dealId) {
        return act(userId, dealId, (d, role, user) -> state.transition(d, WITHDRAWN, role, user, Map.of()));
    }

    public DealResponse cancel(UUID userId, UUID dealId, String reason) {
        return act(userId, dealId, (d, role, user) -> {
            if (d.getStatus() == CANCELLED) return; // retried tap (EC03)
            if (Status.OPEN.contains(d.getStatus()) && d.getStatus() != PROPOSED) d.cancel(user, reason);
            state.transition(d, CANCELLED, role, user, Map.of("reason", reason));
        });
    }

    /** Either side proposes (or re-proposes) method, place and time; the other side confirms. */
    public DealResponse proposeHandover(UUID userId, UUID dealId, DealRequests.Handover req) {
        return act(userId, dealId, (d, role, user) -> {
            if (d.getStatus() != ACCEPTED && d.getStatus() != SCHEDULED) throw invalid();
            d.proposeHandover(user, req.method(), req.place(), req.at());
            state.record(d, user, d.getStatus(), d.getStatus(), Map.of("type", "HANDOVER_PROPOSED",
                    "method", req.method().name(), "place", req.place(), "at", req.at().toString()));
        });
    }

    public DealResponse confirmHandover(UUID userId, UUID dealId) {
        return act(userId, dealId, (d, role, user) -> {
            if (!d.hasPendingHandover()) {
                if (d.getHandoverConfirmedAt() != null && Status.OPEN.contains(d.getStatus())) return; // EC03
                throw invalid();
            }
            if (d.getHandoverProposedBy().getId().equals(user.getId())) throw invalid(); // the *other* side confirms
            d.confirmHandover(Instant.now());
            state.transition(d, SCHEDULED, role, user, Map.of("type", "HANDOVER_CONFIRMED"));
        });
    }

    /** SWAP completes when both confirm; GIVEAWAY/SELL when the recipient does. Idempotent per user. */
    public DealResponse confirmReceived(UUID userId, UUID dealId) {
        return act(userId, dealId, (d, role, user) -> {
            if (d.confirmedAt(role) != null) return; // EC03
            if (d.getStatus() != SCHEDULED) throw invalid();
            if (d.getType() != Type.SWAP && role == Actor.OWNER) throw invalid(); // only the recipient confirms
            d.confirmReceived(role, Instant.now());
            state.record(d, user, SCHEDULED, SCHEDULED, Map.of("type", "RECEIVED_CONFIRMED"));
            if (d.receiptComplete()) state.transition(d, COMPLETED, role, user, Map.of());
        });
    }

    /** EC06: cancels with reason DISPUTE, files a report on the deal; listings stay RESERVED for their owners. */
    public DealResponse reportProblem(UUID userId, UUID dealId, DealRequests.ReportProblem req) {
        return act(userId, dealId, (d, role, user) -> {
            if (d.getStatus() == CANCELLED && DealStateService.REASON_DISPUTE.equals(d.getCancelReason())) return;
            if (d.getStatus() != SCHEDULED) throw invalid();
            d.cancel(user, DealStateService.REASON_DISPUTE);
            state.transition(d, CANCELLED, role, user, Map.of("reason", DealStateService.REASON_DISPUTE));
            reports.deal(d.getId(), user.getId(), req.reason(), req.details());
        });
    }

    /** EC02: a listing was archived (or removed) — offers that need it can't happen any more. */
    @EventListener
    public void onListingUnavailable(ListingUnavailableEvent event) {
        for (Deal d : deals.findInvolving(event.listingId(), Set.of(PROPOSED))) {
            state.declineForUnavailableListing(d, Set.of(event.listingId()), REASON_LISTING_UNAVAILABLE);
        }
    }

    /**
     * EC14: a block ends every open deal between the two people. Pending offers are declined; agreed
     * deals are cancelled and their listings released. Reason code {@code USER_BLOCKED}.
     */
    public void endDealsBetween(long userA, long userB) {
        for (Deal d : deals.findBetween(userA, userB, Status.OPEN)) end(d, REASON_USER_BLOCKED);
    }

    /** EC07/EC41: every open deal the user is in ends the same way a block ends them, with {@code reason}. */
    public void endDealsOf(long userId, String reason) {
        for (Deal d : deals.findForUser(userId, Status.OPEN)) end(d, reason);
    }

    /** Admin removes a listing: every open deal on it ends first, so reserved listings are released cleanly. */
    public void endDealsForListing(long listingId, String reason) {
        for (Deal d : deals.findInvolving(listingId, Status.OPEN)) end(d, reason);
    }

    /** Pending offers are declined; agreed deals are cancelled, which releases their listings. */
    private void end(Deal d, String reasonCode) {
        locks.lockListingsThenDeal(d);
        Map<String, String> reason = Map.of("reason", reasonCode);
        if (d.getStatus() == PROPOSED) {
            d.setDeclineReason(reasonCode);
            state.transition(d, DECLINED, Actor.SYSTEM, null, reason);
        } else if (Status.OPEN.contains(d.getStatus())) {
            d.cancel(null, reasonCode);
            state.transition(d, CANCELLED, Actor.SYSTEM, null, reason);
        }
    }

    // ---- reads ----

    @Transactional(readOnly = true)
    public DealResponse get(UUID userId, UUID dealId) {
        Deal d = deals.findByPublicId(dealId).orElseThrow(DealService::notFound);
        if (d.roleOf(userId) == null) throw notFound();
        return view(d, userId, true);
    }

    @Transactional(readOnly = true)
    public PageResponse<DealResponse> mine(UUID userId, RoleFilter role, Status status, int page, int size) {
        User me = users.current(userId);
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        Set<Status> statuses = status == null ? EnumSet.allOf(Status.class) : EnumSet.of(status);
        PageRequest pr = PageRequest.of(pageNo, pageSize);
        Page<Deal> result = role == null ? deals.findForParticipant(me.getId(), statuses, pr)
                : role == RoleFilter.owner ? deals.findByOwnerIdAndStatusInOrderByUpdatedAtDesc(me.getId(), statuses, pr)
                : deals.findByRequesterIdAndStatusInOrderByUpdatedAtDesc(me.getId(), statuses, pr);
        List<DealResponse> items = result.getContent().stream().map(d -> view(d, userId, false)).toList();
        return new PageResponse<>(items, pageNo, pageSize, result.getTotalElements());
    }

    /** Incoming offers/requests on one of my listings, newest first. */
    @Transactional(readOnly = true)
    public List<DealResponse> forListing(UUID userId, UUID listingId) {
        Listing l = listings.findByPublicId(listingId).orElseThrow(DealService::notFound);
        if (!l.isOwnedBy(userId)) throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN");
        // ponytail: unpaged — a listing gets a handful of offers; page it if that stops being true.
        return deals.findByTargetListingIdOrderByCreatedAtDesc(l.getId()).stream().map(d -> view(d, userId, false)).toList();
    }

    // ---- helpers ----

    @FunctionalInterface
    private interface Step {
        void apply(Deal deal, Actor role, User user);
    }

    private DealResponse act(UUID userId, UUID dealId, Step step) {
        User user = users.current(userId);
        Deal d = deals.findByPublicId(dealId).orElseThrow(DealService::notFound);
        Actor role = d.roleOf(userId);
        if (role == null) throw notFound(); // don't reveal other people's deals
        locks.lockListingsThenDeal(d);
        step.apply(d, role, user);
        return view(d, userId, true);
    }

    private DealResponse view(Deal d, UUID viewer, boolean withEvents) {
        deals.flush(); // timestamps/versions current in the response
        return mapper.toResponse(d, viewer, withEvents ? events.findByDealIdOrderById(d.getId()) : List.of());
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.CONFLICT, "DEAL_INVALID_TRANSITION");
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
    }
}
