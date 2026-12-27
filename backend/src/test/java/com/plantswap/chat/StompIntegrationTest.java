package com.plantswap.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plantswap.auth.service.TokenService;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.ByteArrayMessageConverter;
import org.springframework.messaging.converter.CompositeMessageConverter;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** Real STOMP sessions over a real WebSocket against the running app. */
class StompIntegrationTest extends ChatTestSupport {

    private static final long WAIT_SECONDS = 5;

    @LocalServerPort
    private int port;

    @Autowired
    private JwtEncoder jwtEncoder;

    private final WebSocketStompClient client = client();
    private final List<StompSession> sessions = new java.util.ArrayList<>();

    @AfterEach
    void disconnect() {
        for (StompSession s : sessions) {
            try {
                if (s.isConnected()) s.disconnect();
            } catch (org.springframework.messaging.MessageDeliveryException alreadyClosed) {
                // Race: the server can close the socket (e.g. after an ERROR frame, EC22) between the check and the send.
            }
        }
    }

    @Test
    void EC24_messageReachesBothPeopleAndEveryTab() throws Exception {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String c = conversation(asker, swap(owner, "Fern"));

        BlockingQueue<Map<String, Object>> ownerTab1 = subscribe(connect(owner), "/user/queue/messages");
        BlockingQueue<Map<String, Object>> ownerTab2 = subscribe(connect(owner), "/user/queue/messages");
        StompSession askerSession = connect(asker);
        BlockingQueue<Map<String, Object>> askerQueue = subscribe(askerSession, "/user/queue/messages");
        settle();

        String cid = clientId();
        askerSession.send("/app/conversations/" + c + "/send", Map.of("kind", "TEXT", "body", "সালাম! এখনো আছে?", "clientId", cid));

        for (var queue : List.of(ownerTab1, ownerTab2, askerQueue)) {
            Map<String, Object> event = queue.poll(WAIT_SECONDS, TimeUnit.SECONDS);
            assertThat(event).as("frame").isNotNull().containsEntry("type", "MESSAGE").containsEntry("conversationId", c);
            @SuppressWarnings("unchecked")
            Map<String, Object> message = (Map<String, Object>) event.get("message");
            assertThat(message).containsEntry("body", "সালাম! এখনো আছে?").containsEntry("clientId", cid);
        }

        // Read receipts travel the same way.
        Number id = (Number) ((Map<?, ?>) history(owner, c, null).getLast()).get("id");
        exchange(org.springframework.http.HttpMethod.POST, "/api/v1/conversations/" + c + "/read", Map.of("lastMessageId", id), bearer(owner));
        Map<String, Object> read = askerQueue.poll(WAIT_SECONDS, TimeUnit.SECONDS);
        assertThat(read).containsEntry("type", "READ").containsEntry("reader", publicIdOf(owner));
    }

    @Test
    void failedSendsComeBackOnTheErrorQueue() throws Exception {
        String owner = verifiedUser();
        String asker = verifiedUser();
        String stranger = verifiedUser();
        String c = conversation(asker, swap(owner, "Fern"));
        StompSession session = connect(stranger);
        BlockingQueue<Map<String, Object>> errors = subscribe(session, "/user/queue/errors");
        settle();

        session.send("/app/conversations/" + c + "/send", Map.of("kind", "TEXT", "body", "hi", "clientId", "abc"));
        assertThat(errors.poll(WAIT_SECONDS, TimeUnit.SECONDS)).containsEntry("code", "NOT_FOUND").containsEntry("clientId", "abc");
    }

    @Test
    void dealChangesArePushedToBothSides() throws Exception {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String deal = newDeal(requester, swap(owner, "Target"), swap(requester, "Offer"));
        BlockingQueue<Map<String, Object>> ownerDeals = subscribe(connect(owner), "/user/queue/deals");
        BlockingQueue<Map<String, Object>> requesterDeals = subscribe(connect(requester), "/user/queue/deals");
        settle();

        ok(act(owner, deal, "accept", null));
        assertThat(ownerDeals.poll(WAIT_SECONDS, TimeUnit.SECONDS)).containsEntry("dealId", deal).containsEntry("status", "ACCEPTED");
        assertThat(requesterDeals.poll(WAIT_SECONDS, TimeUnit.SECONDS)).containsEntry("dealId", deal);
    }

    @Test
    void notificationsArePushedToTheOtherSide() throws Exception {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String deal = newDeal(requester, swap(owner, "Target"), swap(requester, "Offer"));
        BlockingQueue<Map<String, Object>> queue = subscribe(connect(requester), "/user/queue/notifications");
        settle();

        ok(act(owner, deal, "accept", null));
        Map<String, Object> frame = queue.poll(WAIT_SECONDS, TimeUnit.SECONDS);
        assertThat(frame).as("frame").isNotNull().containsEntry("type", "DEAL_ACCEPTED");
        assertThat((Map<?, ?>) frame.get("payload")).extracting(p -> p.get("dealId")).isEqualTo(deal);
    }

    @Test
    void connectWithoutAValidTokenIsRefused() {
        assertThatThrownBy(() -> connectWith(null)).isInstanceOf(ExecutionException.class);
        assertThatThrownBy(() -> connectWith("Bearer not-a-jwt")).isInstanceOf(ExecutionException.class);
    }

    /** EC22: the token expires while the socket is open — the next frame gets ERROR AUTH_TOKEN_EXPIRED. */
    @Test
    void EC22_expiredTokenOnAnOpenSocketGetsAnAuthError() throws Exception {
        String user = verifiedUser();
        String shortLived = mint(publicIdOf(user), Instant.now().plusSeconds(2));
        BlockingQueue<String> errorFrames = new LinkedBlockingQueue<>();
        StompSession session = connectWith("Bearer " + shortLived, errorFrames);
        Thread.sleep(2500);

        session.send("/app/conversations/" + java.util.UUID.randomUUID() + "/send", Map.of("kind", "TEXT", "body", "late"));
        assertThat(errorFrames.poll(WAIT_SECONDS, TimeUnit.SECONDS)).isEqualTo("AUTH_TOKEN_EXPIRED");
    }

    // ---- helpers ----

    private StompSession connect(String token) throws Exception {
        return connectWith("Bearer " + token);
    }

    private StompSession connectWith(String authorization) throws Exception {
        return connectWith(authorization, new LinkedBlockingQueue<>());
    }

    private StompSession connectWith(String authorization, BlockingQueue<String> errorFrames) throws Exception {
        StompHeaders headers = new StompHeaders();
        if (authorization != null) headers.add("Authorization", authorization);
        StompSession session = client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() {
                    @Override
                    public Type getPayloadType(StompHeaders h) {
                        return byte[].class;
                    }

                    @Override
                    public void handleFrame(StompHeaders h, Object payload) {
                        if (h.getFirst("message") != null) errorFrames.add(h.getFirst("message")); // ERROR frame
                    }
                }).get(WAIT_SECONDS, TimeUnit.SECONDS);
        sessions.add(session);
        return session;
    }

    private BlockingQueue<Map<String, Object>> subscribe(StompSession session, String destination) {
        BlockingQueue<Map<String, Object>> queue = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void handleFrame(StompHeaders headers, Object payload) {
                queue.add((Map<String, Object>) payload);
            }
        });
        return queue;
    }

    /** SUBSCRIBE frames are processed asynchronously; give the broker a moment before sending. */
    private static void settle() throws InterruptedException {
        Thread.sleep(300);
    }

    private String mint(String subject, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(subject).issuedAt(Instant.now()).expiresAt(expiresAt)
                .claim(TokenService.CLAIM_ROLE, "USER").claim(TokenService.CLAIM_EMAIL_VERIFIED, true).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private static WebSocketStompClient client() {
        WebSocketStompClient c = new WebSocketStompClient(new StandardWebSocketClient());
        c.setMessageConverter(new CompositeMessageConverter(List.of(new ByteArrayMessageConverter(), new JacksonJsonMessageConverter())));
        return c;
    }
}
