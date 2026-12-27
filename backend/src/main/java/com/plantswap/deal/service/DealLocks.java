package com.plantswap.deal.service;

import com.plantswap.deal.domain.Deal;
import com.plantswap.listing.domain.Listing;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Comparator;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Row locks for deal transitions (EC01, EC04). Every path locks the deal's listings in id order, then
 * the deal itself, so two transactions touching the same listing serialise instead of deadlocking.
 * {@code refresh} both locks and re-reads, so decisions are made on the committed state.
 */
@Component
public class DealLocks {

    private final EntityManager em;

    public DealLocks(EntityManager em) {
        this.em = em;
    }

    public void lockListingsThenDeal(Deal deal) {
        lockListings(deal.getTargetListing(), deal.getOfferedListing());
        em.refresh(deal, LockModeType.PESSIMISTIC_WRITE);
    }

    public void lockListings(Listing... listings) {
        Stream.of(listings).filter(l -> l != null)
                .sorted(Comparator.comparing(Listing::getId))
                .forEach(l -> em.refresh(l, LockModeType.PESSIMISTIC_WRITE));
    }

    /** For deals whose listings the caller already holds (auto-decline inside accept/archive). */
    public void lockDeal(Deal deal) {
        em.refresh(deal, LockModeType.PESSIMISTIC_WRITE);
    }
}
