package com.plantswap.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.chat.ChatTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class ReportIntegrationTest extends ChatTestSupport {

    @Test
    void reportAUserAListingAndAMessage_repeatsDoNotPileUp() {
        String owner = verifiedUser();
        String reporter = verifiedUser();
        String ownerId = publicIdOf(owner);
        String listing = swap(owner, "Suspicious");
        String c = conversation(reporter, listing);
        sent(sendText(reporter, c, "still available?", null));
        Object messageId = sent(sendText(owner, c, "send 500 taka on bKash first", null)).get("id");

        assertThat(report(reporter, "USER", ownerId, "SCAM").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(report(reporter, "LISTING", listing, "SPAM").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(report(reporter, "LISTING", listing, "SPAM").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(report(reporter, "MESSAGE", messageId.toString(), "SCAM").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(jdbc.queryForList("""
                SELECT target_type FROM reports WHERE status = 'OPEN'
                AND reporter_id = (SELECT id FROM users WHERE public_id = ?::uuid) ORDER BY id""", String.class,
                publicIdOf(reporter))).containsExactly("USER", "LISTING", "MESSAGE");
    }

    @Test
    void cannotReportYourselfYourOwnThingsOrWhatYouCannotSee() {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String stranger = verifiedUser();
        String listing = swap(owner, "Mine");
        String c = conversation(asker, listing);
        Object messageId = sent(sendText(asker, c, "private chat", null)).get("id");

        assertThat(report(owner, "USER", publicIdOf(owner), "OTHER").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(report(owner, "LISTING", listing, "OTHER").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(report(asker, "MESSAGE", messageId.toString(), "OTHER").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(report(stranger, "MESSAGE", messageId.toString(), "ABUSE").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(report(stranger, "LISTING", "not-a-uuid", "SPAM").getBody()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(report(stranger, "DEAL", listing, "SPAM").getBody()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(report(stranger, "LISTING", listing, "BORING").getBody()).containsEntry("code", "VALIDATION_FAILED");
    }

    @Test
    void EC16_tenReportsADay() {
        String owner = verifiedUser();
        String reporter = verifiedUser();
        String listing = swap(owner, "Reported");
        for (int i = 0; i < ReportService.REPORTS_PER_DAY; i++) {
            assertThat(report(reporter, "LISTING", listing, "SPAM").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        }
        var limited = report(reporter, "LISTING", listing, "SPAM");
        assertThat(limited.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(limited.getBody()).containsEntry("code", "RATE_LIMITED");
    }

    private ResponseEntity<Map> report(String token, String type, String id, String reason) {
        return exchange(HttpMethod.POST, "/api/v1/reports",
                Map.of("targetType", type, "targetId", id, "reason", reason, "details", "see chat"), bearer(token));
    }
}
