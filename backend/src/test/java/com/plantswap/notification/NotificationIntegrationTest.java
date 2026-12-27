package com.plantswap.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.chat.ChatTestSupport;
import com.plantswap.deal.service.DealJobs;
import com.plantswap.notification.service.UnreadMessageMailer;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mail.SimpleMailMessage;

/** M6 acceptance: a notification for every event in PRODUCT_SPEC §4.7 (article events arrive with the blog, M7). */
class NotificationIntegrationTest extends ChatTestSupport {

    @Autowired
    private DealJobs jobs;

    @Autowired
    private UnreadMessageMailer unreadMailer;

    @Test
    void everyDealEventNotifiesTheOtherSide_inAppAndByEmail() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String ownerEmail = (String) me(owner).get("email");
        String requesterEmail = (String) me(requester).get("email");
        String target = swap(owner, "Monstera");

        String declined = newDeal(requester, target, swap(requester, "Cactus"));
        assertThat(types(owner)).containsExactly("DEAL_PROPOSED");            // new offer/request
        assertThat(lastMailTo(ownerEmail).getSubject()).contains("new request for Plant Monstera");
        assertThat(types(requester)).isEmpty();                               // you aren't told about your own action

        ok(act(owner, declined, "decline", null));
        assertThat(types(requester)).containsExactly("DEAL_DECLINED");        // declined
        assertThat(lastMailTo(requesterEmail).getSubject()).contains("declined");

        String deal = newDeal(requester, target, swap(requester, "Pothos"));
        ok(act(owner, deal, "accept", null));
        assertThat(types(requester)).startsWith("DEAL_ACCEPTED");             // accepted
        assertThat(lastMailTo(requesterEmail).getText()).contains("accepted your request", "/en/deals/" + deal);

        ok(act(owner, deal, "handover", handoverBody()));
        assertThat(types(requester)).startsWith("DEAL_HANDOVER_PROPOSED");    // handover proposed
        assertThat(lastMailTo(requesterEmail).getSubject()).contains("handover proposed");

        ok(act(requester, deal, "handover/confirm", null));
        assertThat(types(owner)).startsWith("DEAL_HANDOVER_CONFIRMED");       // handover confirmed
        assertThat(lastMailTo(ownerEmail).getSubject()).contains("handover confirmed");

        ok(act(owner, deal, "confirm-received", null));
        ok(act(requester, deal, "confirm-received", null));
        assertThat(types(owner)).startsWith("DEAL_COMPLETED", "DEAL_RECEIVED_CONFIRMED"); // deal completed
        assertThat(lastMailTo(ownerEmail).getSubject()).contains("deal completed");

        Map<String, Object> newest = notifications(owner).getFirst();
        assertThat(newest).containsEntry("readAt", null);
        assertThat((Map<?, ?>) newest.get("payload")).extracting(p -> p.get("dealId"), p -> p.get("listingTitle"), p -> p.get("actorName"))
                .containsExactly(deal, "Plant Monstera", "Test User");
    }

    @Test
    void unreadCountAndMarkingRead_onlyMyOwn() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String other = verifiedUser();
        String target = swap(owner, "Fern");
        newDeal(requester, target, swap(requester, "A"));
        newDeal(other, target, swap(other, "B"));
        assertThat(unreadNotifications(owner)).isEqualTo(2);
        Object oldest = notifications(owner).getLast().get("id");

        assertThat(markRead(requester, Map.of("ids", List.of(oldest)))).isEqualTo(204); // someone else's id: no effect
        assertThat(unreadNotifications(owner)).isEqualTo(2);

        assertThat(markRead(owner, Map.of("ids", List.of(oldest)))).isEqualTo(204);
        assertThat(unreadNotifications(owner)).isEqualTo(1);
        assertThat(notifications(owner).getLast().get("readAt")).isNotNull();

        assertThat(markRead(owner, Map.of("all", true))).isEqualTo(204);
        assertThat(unreadNotifications(owner)).isZero();
        assertThat(exchange(HttpMethod.GET, "/api/v1/notifications", null, new org.springframework.http.HttpHeaders())
                .getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void EC31_emailsUseTheRecipientsLocaleNotTheActors() {
        String owner = verifiedUser();
        String requester = verifiedUser(); // locale en
        ok(exchange(HttpMethod.PATCH, "/api/v1/me", Map.of("locale", "bn"), bearer(owner)));
        String ownerEmail = (String) me(owner).get("email");
        String requesterEmail = (String) me(requester).get("email");

        String deal = newDeal(requester, swap(owner, "Tulsi"), swap(requester, "Aloe"));
        SimpleMailMessage toOwner = lastMailTo(ownerEmail);
        assertThat(toOwner.getSubject()).contains("নতুন অফার");
        assertThat(toOwner.getText()).contains("/bn/deals/" + deal);

        ok(act(owner, deal, "accept", null)); // a Bangla-speaking actor, an English-speaking recipient
        SimpleMailMessage toRequester = lastMailTo(requesterEmail);
        assertThat(toRequester.getSubject()).contains("was accepted");
        assertThat(toRequester.getText()).contains("/en/deals/" + deal);
    }

    @Test
    void messageUnreadForThirtyMinutesIsEmailedOnce_readMessagesNever() {
        String owner = verifiedUser();
        String asker = verifiedUser();
        ok(exchange(HttpMethod.PATCH, "/api/v1/me", Map.of("locale", "bn"), bearer(owner)));
        String ownerEmail = (String) me(owner).get("email");
        String c = conversation(asker, swap(owner, "Fern"));
        Mockito.clearInvocations(mailSender);

        Number first = (Number) sent(sendText(asker, c, "Is this still available?", null)).get("id");
        unreadMailer.run(Instant.now());
        assertThat(mailsTo(ownerEmail)).isEmpty(); // not 30 minutes yet

        age(first);
        unreadMailer.run(Instant.now());
        assertThat(mailsTo(ownerEmail)).singleElement().satisfies(m -> {
            assertThat(m.getSubject()).contains("নতুন মেসেজ");                 // EC31
            assertThat(m.getText()).contains("/bn/messages/" + c);
        });

        unreadMailer.run(Instant.now());
        assertThat(mailsTo(ownerEmail)).hasSize(1); // once per batch

        Number second = (Number) sent(sendText(asker, c, "Hello?", null)).get("id");
        age(second);
        exchange(HttpMethod.POST, "/api/v1/conversations/" + c + "/read", Map.of("lastMessageId", second), bearer(owner));
        unreadMailer.run(Instant.now());
        assertThat(mailsTo(ownerEmail)).hasSize(1); // read in time: no mail
        assertThat(mailsTo((String) me(asker).get("email"))).isEmpty(); // never about your own messages
    }

    @Test
    void EC05_reminderAfter48HoursGoesOnceToTheSideThatHasNotConfirmed() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String deal = newDeal(requester, swap(owner, "T"), swap(requester, "O"));
        ok(act(owner, deal, "accept", null));
        schedule(owner, requester, deal);
        ok(act(owner, deal, "confirm-received", null));

        jobs.remindOneSided(Instant.now());
        assertThat(types(requester)).doesNotContain("DEAL_RECEIPT_REMINDER"); // only 0h in

        jdbc.update("UPDATE deals SET owner_confirmed_at = now() - interval '49 hours' WHERE public_id = ?::uuid", deal);
        jobs.remindOneSided(Instant.now());
        jobs.remindOneSided(Instant.now());
        assertThat(types(requester)).containsOnlyOnce("DEAL_RECEIPT_REMINDER");
        assertThat(types(owner)).doesNotContain("DEAL_RECEIPT_REMINDER");
        assertThat(lastMailTo((String) me(requester).get("email")).getSubject()).contains("did you receive your plant?");
    }

    // ---- helpers ----

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> notifications(String token) {
        return (List<Map<String, Object>>) ok(exchange(HttpMethod.GET, "/api/v1/notifications?size=50", null, bearer(token)))
                .get("items");
    }

    /** Newest first. */
    private List<Object> types(String token) {
        return notifications(token).stream().map(n -> n.get("type")).toList();
    }

    private List<SimpleMailMessage> mailsTo(String email) {
        return Mockito.mockingDetails(mailSender).getInvocations().stream()
                .map(i -> i.getArgument(0)).filter(SimpleMailMessage.class::isInstance).map(SimpleMailMessage.class::cast)
                .filter(m -> m.getTo()[0].equalsIgnoreCase(email)).toList();
    }

    private void age(Number messageId) {
        jdbc.update("UPDATE messages SET created_at = now() - interval '31 minutes' WHERE id = ?", messageId.longValue());
    }

    private long unreadNotifications(String token) {
        return ((Number) ok(exchange(HttpMethod.GET, "/api/v1/notifications/unread-count", null, bearer(token))).get("count"))
                .longValue();
    }

    private int markRead(String token, Map<String, Object> body) {
        return exchange(HttpMethod.POST, "/api/v1/notifications/read", body, bearer(token)).getStatusCode().value();
    }
}
