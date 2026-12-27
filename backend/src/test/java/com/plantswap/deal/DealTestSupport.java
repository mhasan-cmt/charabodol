package com.plantswap.deal;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.listing.ListingTestSupport;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

/** Deal API helpers on top of the listing helpers. */
public abstract class DealTestSupport extends ListingTestSupport {

    @Autowired
    protected JdbcTemplate jdbc;

    /** An ACTIVE swap listing (titles are prefixed to satisfy the 3-character minimum). */
    protected String swap(String token, String title) {
        return createActive(token, swapBody("Plant " + title));
    }

    protected String giveaway(String token, String title) {
        Map<String, Object> body = swapBody("Plant " + title);
        body.put("type", "GIVEAWAY");
        return createActive(token, body);
    }

    protected ResponseEntity<Map> propose(String token, String target, String offered) {
        Map<String, Object> body = new HashMap<>();
        body.put("targetListingId", target);
        if (offered != null) body.put("offeredListingId", offered);
        body.put("message", "Hi!");
        return exchange(HttpMethod.POST, "/api/v1/deals", body, bearer(token));
    }

    /** Creates a deal and returns its id, asserting 201. */
    protected String newDeal(String token, String target, String offered) {
        var res = propose(token, target, offered);
        assertThat(res.getStatusCode()).as("propose: %s", res.getBody()).isEqualTo(HttpStatus.CREATED);
        return (String) res.getBody().get("publicId");
    }

    protected ResponseEntity<Map> act(String token, String dealId, String action, Object body) {
        return exchange(HttpMethod.POST, "/api/v1/deals/" + dealId + "/" + action, body, bearer(token));
    }

    protected Map<String, Object> ok(ResponseEntity<Map> res) {
        assertThat(res.getStatusCode()).as("%s", res.getBody()).isEqualTo(HttpStatus.OK);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = res.getBody();
        return body;
    }

    protected static Map<String, Object> handoverBody() {
        return Map.of("method", "MEETUP", "place", "Dhanmondi Lake gate 3",
                "at", Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString());
    }

    /** ACCEPTED → handover proposed by owner → confirmed by requester → SCHEDULED. */
    protected void schedule(String owner, String requester, String dealId) {
        ok(act(owner, dealId, "handover", handoverBody()));
        assertThat(ok(act(requester, dealId, "handover/confirm", null))).containsEntry("status", "SCHEDULED");
    }

    /** A swap taken all the way to COMPLETED. */
    protected String completedSwap(String owner, String requester) {
        String deal = newDeal(requester, swap(owner, "Target"), swap(requester, "Offer"));
        ok(act(owner, deal, "accept", null));
        schedule(owner, requester, deal);
        ok(act(owner, deal, "confirm-received", null));
        assertThat(ok(act(requester, deal, "confirm-received", null))).containsEntry("status", "COMPLETED");
        return deal;
    }

    protected Map<String, Object> me(String token) {
        return ok(exchange(HttpMethod.GET, "/api/v1/me", null, bearer(token)));
    }

    protected String dealStatus(String dealId) {
        return jdbc.queryForObject("SELECT status FROM deals WHERE public_id = ?::uuid", String.class, dealId);
    }

    protected String listingStatus(String listingId) {
        return jdbc.queryForObject("SELECT status FROM listings WHERE public_id = ?::uuid", String.class, listingId);
    }

    protected int eventCount(String dealId) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM deal_events e JOIN deals d ON d.id = e.deal_id WHERE d.public_id = ?::uuid""",
                Integer.class, dealId);
    }

    protected Map<String, Object> get(String token, String dealId) {
        return ok(exchange(HttpMethod.GET, "/api/v1/deals/" + dealId, null, bearer(token)));
    }

    protected static HttpHeaders withKey(HttpHeaders headers, String key) {
        headers.add("Idempotency-Key", key);
        return headers;
    }
}
