package com.plantswap.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

/** EC14: what a block does, and that unblocking restores messaging. */
class BlockIntegrationTest extends ChatTestSupport {

    @Test
    void EC14_blockEndsDealsHidesListingsAndFreezesChat() {
        String alice = verifiedUser();
        String bob = verifiedUser();
        String bobId = publicIdOf(bob);
        String aliceListing = swap(alice, "Alice monstera");
        String aliceOther = swap(alice, "Alice fern");
        String bobOffer = swap(bob, "Bob pothos");
        String bobOffer2 = swap(bob, "Bob snake");

        String accepted = newDeal(bob, aliceListing, bobOffer);
        ok(act(alice, accepted, "accept", null));
        String proposed = newDeal(bob, aliceOther, bobOffer2);
        String c = (String) get(alice, accepted).get("conversationId");
        sent(sendText(bob, c, "see you tomorrow", null));

        var res = exchange(HttpMethod.POST, "/api/v1/users/" + bobId + "/block", null, bearer(alice));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // Open deals end; reserved listings come back.
        assertThat(get(alice, accepted)).containsEntry("status", "CANCELLED").containsEntry("cancelReason", "USER_BLOCKED");
        assertThat(get(alice, proposed)).containsEntry("status", "DECLINED").containsEntry("declineReason", "USER_BLOCKED");
        assertThat(listingStatus(aliceListing)).isEqualTo("ACTIVE");
        assertThat(listingStatus(bobOffer)).isEqualTo("ACTIVE");

        // Chat stays readable but nobody can send — either direction.
        assertThat(conversationOf(bob, c)).containsEntry("readOnly", true).containsEntry("readOnlyReason", "BLOCKED");
        assertThat(sendText(bob, c, "hello?", null).getBody()).containsEntry("code", "USER_BLOCKED");
        assertThat(sendText(alice, c, "bye", null).getBody()).containsEntry("code", "USER_BLOCKED");
        assertThat(history(bob, c, "size=50")).extracting(m -> m.get("body")).contains("see you tomorrow");

        // No new offers or chats; Alice's listings disappear from Bob's search, not from anonymous search.
        assertThat(propose(bob, aliceListing, bobOffer).getBody()).containsEntry("code", "USER_BLOCKED");
        assertThat(openChat(bob, aliceOther).getBody()).containsEntry("code", "USER_BLOCKED");
        assertThat(ids(exchange(HttpMethod.GET, "/api/v1/listings?q=Alice&size=50", null, bearer(bob))))
                .doesNotContain(aliceListing, aliceOther);
        assertThat(ids(http.getForEntity("/api/v1/listings?q=Alice&size=50", Map.class))).contains(aliceListing);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> blocked = http.exchange("/api/v1/me/blocks", HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(bearer(alice)), List.class).getBody();
        assertThat(blocked).extracting(b -> b.get("publicId")).containsExactly(bobId);

        // Unblock: talking works again; the ended deals stay ended.
        assertThat(exchange(HttpMethod.DELETE, "/api/v1/users/" + bobId + "/block", null, bearer(alice)).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        sent(sendText(bob, c, "sorry about that", null));
        assertThat(get(alice, accepted)).containsEntry("status", "CANCELLED");
    }

    @Test
    void cannotBlockYourself() {
        String me = verifiedUser();
        assertThat(exchange(HttpMethod.POST, "/api/v1/users/" + publicIdOf(me) + "/block", null, bearer(me)).getBody())
                .containsEntry("code", "VALIDATION_FAILED");
    }
}
