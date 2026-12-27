package com.plantswap.common.realtime;

import com.plantswap.common.config.AppProperties;
import java.security.Principal;
import java.time.Instant;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

/**
 * STOMP over {@code /ws} (plain WebSocket). The access token goes in the CONNECT frame's
 * {@code Authorization} header (browsers can't set headers on the upgrade request).
 * EC22: every later frame is checked against the token's expiry; an expired session gets an ERROR
 * frame {@code AUTH_TOKEN_EXPIRED} and the client refreshes and reconnects.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    public static final String TOKEN_EXPIRED = "AUTH_TOKEN_EXPIRED";
    private static final String EXP = "tokenExpiresAt";
    private static final long HEARTBEAT_MS = 20_000;

    private final JwtDecoder jwtDecoder;
    private final AppProperties app;

    public WebSocketConfig(JwtDecoder jwtDecoder, AppProperties app) {
        this.jwtDecoder = jwtDecoder;
        this.app = app;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOrigins(app.corsOrigins().toArray(String[]::new));
        // ERROR frames carry our code (e.g. AUTH_TOKEN_EXPIRED), not Spring's "Failed to send message…" wrapper.
        registry.setErrorHandler(new StompSubProtocolErrorHandler() {
            @Override
            public Message<byte[]> handleClientMessageProcessingError(Message<byte[]> clientMessage, Throwable ex) {
                Throwable root = ex;
                while (root.getCause() != null) root = root.getCause();
                return super.handleClientMessageProcessingError(clientMessage, root);
            }
        });
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        ThreadPoolTaskScheduler heartbeats = new ThreadPoolTaskScheduler();
        heartbeats.setPoolSize(1);
        heartbeats.setThreadNamePrefix("ws-heartbeat-");
        heartbeats.initialize();
        registry.enableSimpleBroker("/queue")
                .setHeartbeatValue(new long[] {HEARTBEAT_MS, HEARTBEAT_MS}) // keeps mobile NATs from dropping idle sockets
                .setTaskScheduler(heartbeats);
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor stomp = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (stomp == null || stomp.getCommand() == null) return message;
                switch (stomp.getCommand()) {
                    case CONNECT -> authenticate(stomp);
                    case SEND -> { requireLive(stomp); requirePrefix(stomp, "/app/"); }
                    case SUBSCRIBE -> { requireLive(stomp); requirePrefix(stomp, "/user/queue/"); } // own queues only
                    default -> { }
                }
                return message;
            }
        });
    }

    private void authenticate(StompHeaderAccessor stomp) {
        String header = stomp.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) throw new MessagingException("UNAUTHORIZED");
        try {
            Jwt jwt = jwtDecoder.decode(header.substring("Bearer ".length()));
            stomp.setUser(new JwtAuthenticationToken(jwt));
            Map<String, Object> session = stomp.getSessionAttributes();
            if (session != null) session.put(EXP, jwt.getExpiresAt());
        } catch (JwtException e) {
            throw new MessagingException(e.getMessage() != null && e.getMessage().contains("expired") ? TOKEN_EXPIRED : "UNAUTHORIZED");
        }
    }

    private static void requireLive(StompHeaderAccessor stomp) {
        Principal user = stomp.getUser();
        Map<String, Object> session = stomp.getSessionAttributes();
        Instant exp = session == null ? null : (Instant) session.get(EXP);
        if (user == null || exp == null) throw new MessagingException("UNAUTHORIZED");
        if (Instant.now().isAfter(exp)) throw new MessagingException(TOKEN_EXPIRED); // EC22
    }

    private static void requirePrefix(StompHeaderAccessor stomp, String prefix) {
        String destination = stomp.getDestination();
        if (destination == null || !destination.startsWith(prefix)) throw new MessagingException("FORBIDDEN");
    }
}
