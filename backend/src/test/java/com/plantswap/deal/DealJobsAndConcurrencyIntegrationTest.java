package com.plantswap.deal;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.deal.service.DealJobs;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

class DealJobsAndConcurrencyIntegrationTest extends DealTestSupport {

    @Autowired
    private DealJobs jobs;

    private void setTime(String dealId, String column, String ago) {
        jdbc.update("UPDATE deals SET " + column + " = now() - ?::interval WHERE public_id = ?::uuid", ago, dealId);
    }

    @Test
    void expiry_proposedAndStaleAcceptedDealsExpire_acceptedReleasesListings() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String t1 = swap(owner, "T1");
        String t2 = swap(owner, "T2");
        String o1 = swap(requester, "O1");
        String o2 = swap(requester, "O2");
        String proposed = newDeal(requester, t1, o1);
        String accepted = newDeal(requester, t2, o2);
        ok(act(owner, accepted, "accept", null));
        assertThat(get(owner, accepted).get("expiresAt")).isNotNull();

        setTime(proposed, "expires_at", "1 minute");
        setTime(accepted, "expires_at", "1 minute");
        assertThat(jobs.expire(Instant.now())).isGreaterThanOrEqualTo(2);

        assertThat(dealStatus(proposed)).isEqualTo("EXPIRED");
        assertThat(dealStatus(accepted)).isEqualTo("EXPIRED");
        assertThat(listingStatus(t2)).isEqualTo("ACTIVE");
        assertThat(listingStatus(o2)).isEqualTo("ACTIVE");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> events = (List<Map<String, Object>>) get(owner, accepted).get("events");
        assertThat(events.getLast()).containsEntry("toStatus", "EXPIRED").containsEntry("actor", null);
    }

    @Test
    void EC05_confirmedSwapsDontExpire_theyAutoCompleteSevenDaysAfterTheFirstConfirmation() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target = swap(owner, "T");
        String offered = swap(requester, "O");
        String deal = newDeal(requester, target, offered);
        ok(act(owner, deal, "accept", null));
        schedule(owner, requester, deal);
        ok(act(requester, deal, "confirm-received", null));

        setTime(deal, "expires_at", "1 day");
        setTime(deal, "requester_confirmed_at", "6 days");
        jobs.expire(Instant.now());
        jobs.autoComplete(Instant.now());
        assertThat(dealStatus(deal)).isEqualTo("SCHEDULED"); // half-confirmed: not expired, not yet auto-completed

        setTime(deal, "requester_confirmed_at", "8 days");
        assertThat(jobs.autoComplete(Instant.now())).isGreaterThanOrEqualTo(1);
        assertThat(dealStatus(deal)).isEqualTo("COMPLETED");
        assertThat(listingStatus(target)).isEqualTo("COMPLETED");
        assertThat(listingStatus(offered)).isEqualTo("COMPLETED");
    }

    /** EC01: two offers on one listing accepted at the same moment — exactly one wins. */
    @RepeatedTest(3)
    void EC01_concurrentAccept_onlyOneSucceeds() throws Exception {
        String owner = verifiedUser();
        String a = verifiedUser();
        String b = verifiedUser();
        String target = swap(owner, "Contested");
        String dealA = newDeal(a, target, swap(a, "A"));
        String dealB = newDeal(b, target, swap(b, "B"));

        List<ResponseEntity<Map>> results = race(
                () -> act(owner, dealA, "accept", null),
                () -> act(owner, dealB, "accept", null));

        long wins = results.stream().filter(r -> r.getStatusCode().value() == 200).count();
        assertThat(wins).as("%s", results).isEqualTo(1);
        ResponseEntity<Map> loser = results.stream().filter(r -> r.getStatusCode().value() != 200).findFirst().orElseThrow();
        assertThat(loser.getStatusCode().value()).isEqualTo(409);
        assertThat(loser.getBody().get("code")).isIn("DEAL_INVALID_TRANSITION", "LISTING_NOT_ACTIVE");
        assertThat(List.of(dealStatus(dealA), dealStatus(dealB))).containsExactlyInAnyOrder("ACCEPTED", "DECLINED");
        assertThat(listingStatus(target)).isEqualTo("RESERVED");
    }

    /** EC04: the expiry job and the owner's accept race on the same deal — state stays consistent. */
    @RepeatedTest(3)
    void EC04_expiryJobRacingAnAccept_oneOutcomeOnly() throws Exception {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target = swap(owner, "T");
        String offered = swap(requester, "O");
        String deal = newDeal(requester, target, offered);
        setTime(deal, "expires_at", "1 second");

        Future<ResponseEntity<Map>> accept;
        Future<Integer> expire;
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            CountDownLatch go = new CountDownLatch(1);
            accept = pool.submit(() -> { go.await(); return act(owner, deal, "accept", null); });
            expire = pool.submit(() -> { go.await(); return jobs.expire(Instant.now()); });
            go.countDown();
            accept.get();
            expire.get();
        }
        String status = dealStatus(deal);
        if (accept.get().getStatusCode().value() == 200) {
            assertThat(status).isEqualTo("ACCEPTED");
            assertThat(listingStatus(target)).isEqualTo("RESERVED");
        } else {
            assertThat(accept.get().getBody()).containsEntry("code", "DEAL_INVALID_TRANSITION");
            assertThat(status).isEqualTo("EXPIRED");
            assertThat(listingStatus(target)).isEqualTo("ACTIVE");
        }
    }

    @SafeVarargs
    private List<ResponseEntity<Map>> race(Callable<ResponseEntity<Map>>... calls) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(calls.length)) {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<ResponseEntity<Map>>> futures = java.util.Arrays.stream(calls)
                    .map(c -> pool.submit(() -> { go.await(); return c.call(); })).toList();
            go.countDown();
            List<ResponseEntity<Map>> out = new java.util.ArrayList<>();
            for (Future<ResponseEntity<Map>> f : futures) out.add(f.get());
            return out;
        }
    }
}
