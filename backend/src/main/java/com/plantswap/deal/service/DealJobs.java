package com.plantswap.deal.service;

import static com.plantswap.deal.domain.DealEnums.Status.ACCEPTED;
import static com.plantswap.deal.domain.DealEnums.Status.COMPLETED;
import static com.plantswap.deal.domain.DealEnums.Status.EXPIRED;
import static com.plantswap.deal.domain.DealEnums.Status.PROPOSED;
import static com.plantswap.deal.domain.DealEnums.Status.SCHEDULED;

import com.plantswap.deal.domain.Deal;
import com.plantswap.deal.domain.DealEnums.Actor;
import com.plantswap.deal.domain.DealEnums.Status;
import com.plantswap.deal.repository.DealRepository;
import com.plantswap.listing.domain.ListingEnums.Type;
import com.plantswap.notification.service.NotificationService;
import com.plantswap.user.domain.User;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Hourly, in UTC (EC45): expire stale deals and auto-complete one-sided swaps (EC05). Each deal is
 * handled in its own transaction and re-checked under the same locks as user actions, so a user
 * acting at the same moment either wins or gets 409 (EC04).
 */
@Component
public class DealJobs {

    private static final Logger log = LoggerFactory.getLogger(DealJobs.class);
    static final Duration AUTO_COMPLETE_AFTER = Duration.ofDays(7);
    static final Duration REMIND_AFTER = Duration.ofHours(48);

    private final DealRepository deals;
    private final DealStateService state;
    private final DealLocks locks;
    private final TransactionTemplate tx;
    private final NotificationService notifications;

    public DealJobs(DealRepository deals, DealStateService state, DealLocks locks, TransactionTemplate tx,
            NotificationService notifications) {
        this.notifications = notifications;
        this.deals = deals;
        this.state = state;
        this.locks = locks;
        this.tx = tx;
    }

    @Scheduled(cron = "${app.deals.job-cron:0 0 * * * *}", zone = "UTC")
    public void runAll() {
        Instant now = Instant.now();
        expire(now);
        autoComplete(now);
        remindOneSided(now);
    }

    /** PROPOSED past expiry; ACCEPTED/SCHEDULED past expiry with nobody having confirmed receipt. */
    public int expire(Instant now) {
        List<Long> ids = deals.findExpiredIds(Set.of(PROPOSED, ACCEPTED, SCHEDULED), now);
        return apply(ids, EXPIRED, d -> Status.OPEN.contains(d.getStatus()) && d.getExpiresAt().isBefore(now)
                && d.getOwnerConfirmedAt() == null && d.getRequesterConfirmedAt() == null, Map.of());
    }

    /** EC05: a swap confirmed by one side only completes 7 days after that confirmation. */
    public int autoComplete(Instant now) {
        Instant cutoff = now.minus(AUTO_COMPLETE_AFTER);
        List<Long> ids = deals.findOneSidedConfirmedBefore(cutoff);
        return apply(ids, COMPLETED, d -> d.getStatus() == SCHEDULED && d.getType() == Type.SWAP && oneSidedBefore(d, cutoff),
                Map.of("reason", "AUTO_COMPLETED"));
    }

    /** EC05: 48h after a one-sided confirmation, nudge the side that hasn't confirmed — once per deal. */
    public int remindOneSided(Instant now) {
        Instant cutoff = now.minus(REMIND_AFTER);
        int sent = 0;
        for (Long id : deals.findOneSidedConfirmedBefore(cutoff)) {
            Boolean done = tx.execute(s -> {
                Deal d = deals.findById(id).orElseThrow();
                locks.lockDeal(d); // two overlapping runs must not both send
                if (d.getStatus() != SCHEDULED || !oneSidedBefore(d, cutoff)
                        || notifications.alreadySent(NotificationService.RECEIPT_REMINDER, d.getPublicId())) return false;
                User waitingOn = d.getOwnerConfirmedAt() == null ? d.getOwner() : d.getRequester();
                notifications.notify(waitingOn, NotificationService.RECEIPT_REMINDER,
                        Map.of("dealId", d.getPublicId().toString(), "listingTitle", d.getTargetListing().getTitle()),
                        "/deals/" + d.getPublicId());
                return true;
            });
            if (Boolean.TRUE.equals(done)) sent++;
        }
        return sent;
    }

    private int apply(List<Long> ids, Status to, Predicate<Deal> stillEligible, Map<String, String> payload) {
        int changed = 0;
        for (Long id : ids) {
            try {
                Boolean done = tx.execute(s -> {
                    Deal d = deals.findById(id).orElse(null);
                    if (d == null) return false;
                    locks.lockListingsThenDeal(d);
                    return stillEligible.test(d) && state.transition(d, to, Actor.SYSTEM, null, payload);
                });
                if (Boolean.TRUE.equals(done)) changed++;
            } catch (RuntimeException e) {
                log.warn("Deal job could not move deal {} to {}", id, to, e); // one bad row mustn't stop the run
            }
        }
        if (changed > 0) log.info("Deal job: {} deal(s) → {}", changed, to);
        return changed;
    }

    private static boolean oneSidedBefore(Deal d, Instant cutoff) {
        Instant owner = d.getOwnerConfirmedAt();
        Instant requester = d.getRequesterConfirmedAt();
        Instant only = owner == null ? requester : requester == null ? owner : null;
        return only != null && only.isBefore(cutoff);
    }
}
