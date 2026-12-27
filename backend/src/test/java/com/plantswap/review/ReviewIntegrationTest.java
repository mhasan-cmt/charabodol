package com.plantswap.review;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.deal.DealTestSupport;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class ReviewIntegrationTest extends DealTestSupport {

    @Autowired
    private ReviewService reviews;

    @Test
    void EC13_reviewsStayHiddenUntilBothSidesHaveRated() {
        String alice = verifiedUser();
        String bob = verifiedUser();
        String aliceId = (String) me(alice).get("publicId");
        String bobId = (String) me(bob).get("publicId");
        String deal = completedSwap(alice, bob);

        var first = review(alice, deal, 4, "Healthy plant, on time");
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(first.getBody()).containsEntry("canReview", false).containsEntry("theirs", null);
        assertThat((Map<?, ?>) first.getBody().get("mine")).extracting(m -> m.get("rating")).isEqualTo(4);

        // Bob can't see it anywhere yet — not on the deal, not on his profile, not in his rating.
        assertThat(dealReviews(bob, deal)).containsEntry("canReview", true).containsEntry("theirs", null).containsEntry("mine", null);
        assertThat(profileReviews(bobId)).isEmpty();
        assertThat(stats(bobId)).containsEntry("ratingCount", 0).containsEntry("averageRating", null);

        assertThat(review(bob, deal, 5, null).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // Both revealed together.
        assertThat((Map<?, ?>) dealReviews(bob, deal).get("theirs")).extracting(m -> m.get("comment")).isEqualTo("Healthy plant, on time");
        assertThat(profileReviews(bobId)).singleElement().satisfies(r -> {
            assertThat(r).containsEntry("rating", 4);
            assertThat((Map<?, ?>) r.get("reviewer")).extracting(u -> u.get("publicId")).isEqualTo(aliceId);
        });
        assertThat(stats(bobId)).containsEntry("ratingCount", 1).containsEntry("averageRating", 4.0)
                .containsEntry("completedSwaps", 1).containsEntry("completedGiveaways", 0);
        assertThat(stats(aliceId)).containsEntry("averageRating", 5.0);
    }

    @Test
    void EC13_aOneSidedReviewIsRevealedWhenTheWindowCloses_andTheWindowReallyCloses() {
        String alice = verifiedUser();
        String bob = verifiedUser();
        String bobId = (String) me(bob).get("publicId");
        String deal = completedSwap(alice, bob);
        review(alice, deal, 2, "No-show twice before we finally met");

        reviews.revealClosed();
        assertThat(profileReviews(bobId)).isEmpty(); // window still open

        jdbc.update("UPDATE deals SET completed_at = now() - interval '15 days' WHERE public_id = ?::uuid", deal);
        assertThat(reviews.revealClosed()).isGreaterThanOrEqualTo(1);
        assertThat(profileReviews(bobId)).hasSize(1);

        assertThat(review(bob, deal, 1, "revenge").getBody()).containsEntry("code", "REVIEW_WINDOW_CLOSED"); // 14 days
        assertThat(dealReviews(bob, deal)).containsEntry("canReview", false);
    }

    @Test
    void onlyParticipantsOfACompletedDealRate_onceEach() {
        String alice = verifiedUser();
        String bob = verifiedUser();
        String stranger = verifiedUser();
        String deal = completedSwap(alice, bob);

        assertThat(review(stranger, deal, 5, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(review(alice, deal, 6, null).getBody()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(review(alice, deal, 5, null).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var again = review(alice, deal, 1, null);
        assertThat(again.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(again.getBody()).containsEntry("code", "REVIEW_DUPLICATE");
    }

    @Test
    void EC06_cancelledAndDisputedDealsAreNeverRateable() {
        String alice = verifiedUser();
        String bob = verifiedUser();
        String deal = newDeal(bob, swap(alice, "Target"), swap(bob, "Offer"));
        ok(act(alice, deal, "accept", null));
        assertThat(review(bob, deal, 5, null).getBody()).containsEntry("code", "REVIEW_NOT_ALLOWED"); // not completed yet
        schedule(alice, bob, deal);
        ok(act(bob, deal, "report-problem", Map.of("reason", "SCAM", "details", "Never showed up")));

        var res = review(bob, deal, 1, "no-show");
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(res.getBody()).containsEntry("code", "REVIEW_NOT_ALLOWED");
        assertThat(dealReviews(alice, deal)).containsEntry("canReview", false);
    }

    private ResponseEntity<Map> review(String token, String dealId, int rating, String comment) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("rating", rating);
        body.put("comment", comment);
        return act(token, dealId, "review", body);
    }

    private Map<String, Object> dealReviews(String token, String dealId) {
        return ok(exchange(HttpMethod.GET, "/api/v1/deals/" + dealId + "/reviews", null, bearer(token)));
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> profileReviews(String userId) {
        return (List<Map<String, Object>>) http.getForObject("/api/v1/users/" + userId + "/reviews", Map.class).get("items");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> stats(String userId) {
        return (Map<String, Object>) http.getForObject("/api/v1/users/" + userId, Map.class).get("stats");
    }
}
