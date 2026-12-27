package com.plantswap.chat;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.deal.DealTestSupport;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Chat API helpers. */
public abstract class ChatTestSupport extends DealTestSupport {

    protected String publicIdOf(String token) {
        return (String) ok(exchange(HttpMethod.GET, "/api/v1/me", null, bearer(token))).get("publicId");
    }

    protected ResponseEntity<Map> openChat(String token, String listingId) {
        return exchange(HttpMethod.POST, "/api/v1/conversations", Map.of("listingId", listingId), bearer(token));
    }

    protected String conversation(String token, String listingId) {
        return (String) ok(openChat(token, listingId)).get("publicId");
    }

    protected ResponseEntity<Map> sendText(String token, String conversationId, String body, String clientId) {
        Map<String, Object> req = new HashMap<>();
        req.put("kind", "TEXT");
        req.put("body", body);
        if (clientId != null) req.put("clientId", clientId);
        return exchange(HttpMethod.POST, "/api/v1/conversations/" + conversationId + "/messages", req, bearer(token));
    }

    protected Map<String, Object> sent(ResponseEntity<Map> res) {
        assertThat(res.getStatusCode()).as("%s", res.getBody()).isEqualTo(HttpStatus.CREATED);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = res.getBody();
        return body;
    }

    @SuppressWarnings("unchecked")
    protected List<Map<String, Object>> history(String token, String conversationId, String query) {
        var res = http.exchange("/api/v1/conversations/" + conversationId + "/messages" + (query == null ? "" : "?" + query),
                HttpMethod.GET, new HttpEntity<>(bearer(token)), List.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        return res.getBody();
    }

    protected Map<String, Object> conversationOf(String token, String conversationId) {
        return ok(exchange(HttpMethod.GET, "/api/v1/conversations/" + conversationId, null, bearer(token)));
    }

    protected long unreadTotal(String token) {
        return ((Number) ok(exchange(HttpMethod.GET, "/api/v1/conversations/unread-count", null, bearer(token)))
                .get("count")).longValue();
    }

    protected static String clientId() {
        return UUID.randomUUID().toString();
    }
}
