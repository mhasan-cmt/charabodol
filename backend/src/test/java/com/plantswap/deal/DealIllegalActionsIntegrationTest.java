package com.plantswap.deal;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.deal.service.DealJobs;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Builds a giveaway deal in every status, then fires every action as each participant. The actions
 * the API offers must be exactly the documented ones, and every other action must change nothing:
 * same status, no new timeline event (STATE_MACHINES §2 "anything not listed is illegal").
 */
class DealIllegalActionsIntegrationTest extends DealTestSupport {

    @Autowired
    private DealJobs jobs;

    private static final Map<String, Object> ACTION_BODIES = new LinkedHashMap<>();

    static {
        ACTION_BODIES.put("ACCEPT", null);
        ACTION_BODIES.put("DECLINE", Map.of());
        ACTION_BODIES.put("WITHDRAW", null);
        ACTION_BODIES.put("CANCEL", Map.of("reason", "test"));
        ACTION_BODIES.put("PROPOSE_HANDOVER", null); // filled per call (needs a future time)
        ACTION_BODIES.put("CONFIRM_HANDOVER", null);
        ACTION_BODIES.put("CONFIRM_RECEIVED", null);
        ACTION_BODIES.put("REPORT_PROBLEM", Map.of("reason", "OTHER"));
    }

    private static final Map<String, String> PATHS = Map.of(
            "ACCEPT", "accept", "DECLINE", "decline", "WITHDRAW", "withdraw", "CANCEL", "cancel",
            "PROPOSE_HANDOVER", "handover", "CONFIRM_HANDOVER", "handover/confirm",
            "CONFIRM_RECEIVED", "confirm-received", "REPORT_PROBLEM", "report-problem");

    /** Documented allowed actions per (status, role) for a GIVEAWAY with no pending handover proposal. */
    private static Set<String> expected(String status, String role) {
        return switch (status) {
            case "PROPOSED" -> role.equals("OWNER") ? Set.of("ACCEPT", "DECLINE") : Set.of("WITHDRAW");
            case "ACCEPTED" -> Set.of("PROPOSE_HANDOVER", "CANCEL");
            case "SCHEDULED" -> role.equals("OWNER") ? Set.of("PROPOSE_HANDOVER", "CANCEL", "REPORT_PROBLEM")
                    : Set.of("PROPOSE_HANDOVER", "CANCEL", "REPORT_PROBLEM", "CONFIRM_RECEIVED");
            default -> Set.of();
        };
    }

    @Test
    void onlyDocumentedActionsAreOffered_andEveryOtherActionChangesNothing() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        Map<String, String> dealByStatus = new LinkedHashMap<>();

        // Terminal states first so no more than 5 giveaway requests are open at once.
        String completed = newDeal(requester, giveaway(owner, "c"), null);
        ok(act(owner, completed, "accept", null));
        schedule(owner, requester, completed);
        ok(act(requester, completed, "confirm-received", null));
        dealByStatus.put("COMPLETED", completed);

        String declined = newDeal(requester, giveaway(owner, "d"), null);
        ok(act(owner, declined, "decline", Map.of()));
        dealByStatus.put("DECLINED", declined);

        String withdrawn = newDeal(requester, giveaway(owner, "w"), null);
        ok(act(requester, withdrawn, "withdraw", null));
        dealByStatus.put("WITHDRAWN", withdrawn);

        String cancelled = newDeal(requester, giveaway(owner, "x"), null);
        ok(act(owner, cancelled, "accept", null));
        ok(act(owner, cancelled, "cancel", Map.of("reason", "changed my mind")));
        dealByStatus.put("CANCELLED", cancelled);

        String expired = newDeal(requester, giveaway(owner, "e"), null);
        jdbc.update("UPDATE deals SET expires_at = now() - interval '1 minute' WHERE public_id = ?::uuid", expired);
        jobs.expire(Instant.now());
        dealByStatus.put("EXPIRED", expired);

        dealByStatus.put("PROPOSED", newDeal(requester, giveaway(owner, "p"), null));

        String accepted = newDeal(requester, giveaway(owner, "a"), null);
        ok(act(owner, accepted, "accept", null));
        dealByStatus.put("ACCEPTED", accepted);

        String scheduled = newDeal(requester, giveaway(owner, "s"), null);
        ok(act(owner, scheduled, "accept", null));
        schedule(owner, requester, scheduled);
        dealByStatus.put("SCHEDULED", scheduled);

        Map<String, String> tokens = Map.of("OWNER", owner, "REQUESTER", requester);
        int checked = 0;
        for (var entry : dealByStatus.entrySet()) {
            String status = entry.getKey();
            String deal = entry.getValue();
            assertThat(dealStatus(deal)).isEqualTo(status);
            for (var role : tokens.entrySet()) {
                @SuppressWarnings("unchecked")
                List<String> offered = (List<String>) get(role.getValue(), deal).get("allowedActions");
                assertThat(Set.copyOf(offered)).as("%s as %s", status, role.getKey()).isEqualTo(expected(status, role.getKey()));

                for (String action : ACTION_BODIES.keySet()) {
                    if (offered.contains(action)) continue;
                    int events = eventCount(deal);
                    Object body = action.equals("PROPOSE_HANDOVER") ? handoverBody() : ACTION_BODIES.get(action);
                    var res = act(role.getValue(), deal, PATHS.get(action), body);
                    assertThat(res.getStatusCode().is5xxServerError()).as("%s %s as %s", action, status, role.getKey()).isFalse();
                    assertThat(dealStatus(deal)).as("%s on %s as %s", action, status, role.getKey()).isEqualTo(status);
                    assertThat(eventCount(deal)).as("%s on %s as %s adds no event", action, status, role.getKey()).isEqualTo(events);
                    checked++;
                }
            }
        }
        assertThat(checked).isGreaterThan(100);
    }
}
