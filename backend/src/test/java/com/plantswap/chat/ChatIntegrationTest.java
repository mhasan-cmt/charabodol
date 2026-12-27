package com.plantswap.chat;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.common.image.TestImages;
import com.plantswap.common.upload.Uploads;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

class ChatIntegrationTest extends ChatTestSupport {

    @Autowired
    private Uploads uploads;

    @Test
    void openIsGetOrCreate_andOnlyForOthersActiveListings() {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String listing = swap(owner, "Fern");

        String first = conversation(asker, listing);
        assertThat(conversation(asker, listing)).isEqualTo(first);
        assertThat(openChat(owner, listing).getBody()).containsEntry("code", "CHAT_OWN_LISTING");
        assertThat(openChat(asker, createDraft(owner, swapBody("Plant draft"))).getBody())
                .containsEntry("code", "LISTING_NOT_ACTIVE");

        // Strangers can't see or post into it.
        String stranger = verifiedUser();
        assertThat(exchange(HttpMethod.GET, "/api/v1/conversations/" + first, null, bearer(stranger)).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(sendText(stranger, first, "hi", null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void EC23_historyPagesBothWays_andClientIdDeduplicatesResends() {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String c = conversation(asker, swap(owner, "Fern"));
        for (int i = 1; i <= 5; i++) sent(sendText(i % 2 == 0 ? owner : asker, c, "m" + i, null));

        List<Map<String, Object>> latest = history(owner, c, "size=3");
        assertThat(latest).extracting(m -> m.get("body")).containsExactly("m3", "m4", "m5"); // oldest → newest
        Number oldestShown = (Number) latest.getFirst().get("id");
        assertThat(history(owner, c, "before=" + oldestShown + "&size=10")).extracting(m -> m.get("body"))
                .containsExactly("m1", "m2");
        // Reconnect catch-up: everything after the last id the client had.
        Number m2 = (Number) history(owner, c, "size=10").get(1).get("id");
        assertThat(history(owner, c, "after=" + m2)).extracting(m -> m.get("body")).containsExactly("m3", "m4", "m5");

        String cid = clientId();
        Object firstId = sent(sendText(asker, c, "only once", cid)).get("id");
        Object retryId = sent(sendText(asker, c, "only once", cid)).get("id");
        assertThat(retryId).isEqualTo(firstId);
        assertThat(history(owner, c, "size=50")).filteredOn(m -> "only once".equals(m.get("body"))).hasSize(1);
    }

    @Test
    void EC25_lengthLimitAndFloodControl() {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String c = conversation(asker, swap(owner, "Fern"));
        assertThat(sendText(asker, c, "x".repeat(2001), null).getBody()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(sendText(asker, c, "<b>bold</b>", null).getBody()).containsEntry("body", "<b>bold</b>"); // stored as text

        for (int i = 0; i < 29; i++) sent(sendText(asker, c, "spam " + i, null));
        var limited = sendText(asker, c, "one too many", null);
        assertThat(limited.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(limited.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isNotNull();
    }

    @Test
    void EC11_paymentTalkIsFlaggedForTheRecipient() {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String c = conversation(asker, swap(owner, "Fern"));
        assertThat(sent(sendText(owner, c, "ডেলিভারি চার্জ ১০০ টাকা বিকাশ করুন 01712345678", null)))
                .containsEntry("safetyWarning", true);
        assertThat(sent(sendText(owner, c, "Send the fee via bKash", null))).containsEntry("safetyWarning", true);
        assertThat(sent(sendText(owner, c, "শনিবার বিকেলে ধানমন্ডি লেকে দেখা হবে?", null))).containsEntry("safetyWarning", false);
    }

    @Test
    void EC24_unreadCountsAndReadPointersOnlyMoveForward() {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String c = conversation(asker, swap(owner, "Fern"));
        Number first = (Number) sent(sendText(asker, c, "hello", null)).get("id");
        Number second = (Number) sent(sendText(asker, c, "are you there?", null)).get("id");

        assertThat(unreadTotal(owner)).isEqualTo(2);
        assertThat(unreadTotal(asker)).isZero(); // own messages are never unread
        assertThat(conversationOf(owner, c)).containsEntry("unreadCount", 2);

        markRead(owner, c, second);
        assertThat(unreadTotal(owner)).isZero();
        markRead(owner, c, first); // an older tab reporting an older id
        assertThat(unreadTotal(owner)).isZero();
        assertThat(((Number) conversationOf(asker, c).get("otherLastReadMessageId")).longValue()).isEqualTo(second.longValue());

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> inbox = (List<Map<String, Object>>) ok(
                exchange(HttpMethod.GET, "/api/v1/conversations", null, bearer(owner))).get("items");
        assertThat(inbox).extracting(i -> i.get("publicId")).containsExactly(c);
        assertThat(inbox.getFirst()).extractingByKey("lastMessage").extracting("body").isEqualTo("are you there?");
    }

    @Test
    void EC20_imageMessagesUsePrivateLinks_andUnusedUploadsAreCleanedUp() {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String c = conversation(asker, swap(owner, "Fern"));

        String key = uploadImage(asker, c);
        assertThat(key).startsWith("chat/" + c + "/");
        // Someone else can't send my upload; I can, once.
        assertThat(sendImage(owner, c, key).getBody()).containsEntry("code", "VALIDATION_FAILED");
        Map<String, Object> image = sent(sendImage(asker, c, key));
        assertThat(image).containsEntry("kind", "IMAGE");
        String url = (String) image.get("imageUrl");
        assertThat(url).contains("X-Amz-Signature");
        assertThat(RestClient.create().get().uri(URI.create(url)).retrieve().toBodilessEntity().getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(sendImage(asker, c, key).getBody()).containsEntry("code", "VALIDATION_FAILED"); // already used

        String orphan = uploadImage(asker, c);
        jdbc.update("UPDATE uploads SET created_at = now() - interval '25 hours' WHERE storage_key IN (?, ?)", orphan, key);
        assertThat(uploads.deleteOrphans(Instant.now().minusSeconds(24 * 3600))).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM uploads WHERE storage_key = ?", Integer.class, orphan)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM uploads WHERE storage_key = ?", Integer.class, key)).isOne();
    }

    @Test
    void dealEventsArriveAsSystemMessages() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target = swap(owner, "Target");
        String deal = newDeal(requester, target, swap(requester, "Offer"));
        String c = (String) get(owner, deal).get("conversationId");
        assertThat(c).isNotNull();

        ok(act(owner, deal, "accept", null));
        schedule(owner, requester, deal);
        List<Map<String, Object>> messages = history(owner, c, "size=50");
        assertThat(messages).extracting(m -> m.get("systemCode"))
                .containsExactly("DEAL_PROPOSED", "DEAL_ACCEPTED", "DEAL_HANDOVER_PROPOSED", "DEAL_HANDOVER_CONFIRMED");
        assertThat(messages.getLast()).extractingByKey("systemPayload").extracting("dealId").isEqualTo(deal);
        assertThat(messages.getFirst()).containsEntry("senderId", null).containsEntry("kind", "SYSTEM");
        // A question asked from the listing page lands in the same conversation as the deal.
        assertThat(conversation(requester, target)).isEqualTo(c);
    }

    @Test
    void EC09_editingAnActiveListingNotifiesItsChats() {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String listing = swap(owner, "Fern");
        String c = conversation(asker, listing);
        ok(exchange(HttpMethod.PATCH, "/api/v1/listings/" + listing, Map.of("size", "LARGE"), bearer(owner)));
        assertThat(history(asker, c, null)).extracting(m -> m.get("systemCode")).containsExactly("LISTING_UPDATED");
    }

    @Test
    void EC26_removedListingOrSuspendedUserMakesTheChatReadOnly() {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String listing = swap(owner, "Fern");
        String c = conversation(asker, listing);
        sent(sendText(asker, c, "before", null));

        jdbc.update("UPDATE listings SET status = 'REMOVED' WHERE public_id = ?::uuid", listing);
        assertThat(conversationOf(asker, c)).containsEntry("readOnly", true).containsEntry("readOnlyReason", "LISTING_REMOVED");
        assertThat(sendText(asker, c, "after", null).getBody()).containsEntry("code", "CONVERSATION_READ_ONLY");
        assertThat(history(asker, c, null)).extracting(m -> m.get("body")).containsExactly("before"); // still readable

        jdbc.update("UPDATE listings SET status = 'ACTIVE' WHERE public_id = ?::uuid", listing);
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE public_id = ?::uuid", publicIdOf(owner));
        assertThat(conversationOf(asker, c)).containsEntry("readOnlyReason", "USER_SUSPENDED");
    }

    private void markRead(String token, String c, Number messageId) {
        var res = exchange(HttpMethod.POST, "/api/v1/conversations/" + c + "/read", Map.of("lastMessageId", messageId), bearer(token));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    private String uploadImage(String token, String c) {
        var body = new LinkedMultiValueMap<String, Object>();
        body.add("file", new ByteArrayResource(TestImages.png(64, 48)) {
            @Override
            public String getFilename() {
                return "p.png";
            }
        });
        HttpHeaders headers = bearer(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        var res = http.exchange("/api/v1/conversations/" + c + "/images", HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        return (String) res.getBody().get("imageKey");
    }

    private org.springframework.http.ResponseEntity<Map> sendImage(String token, String c, String key) {
        return exchange(HttpMethod.POST, "/api/v1/conversations/" + c + "/messages",
                Map.of("kind", "IMAGE", "imageKey", key, "clientId", clientId()), bearer(token));
    }
}
