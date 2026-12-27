package com.plantswap.chat.controller;

import com.plantswap.auth.service.TokenService;
import com.plantswap.chat.dto.ChatDtos;
import com.plantswap.chat.service.ChatService;
import com.plantswap.common.ApiException;
import com.plantswap.common.realtime.Push;
import jakarta.validation.Validator;
import java.security.Principal;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Controller;

/**
 * {@code SEND /app/conversations/{id}/send}. The saved message reaches every session of both people
 * through {@code /user/queue/messages}; failures go back on {@code /user/queue/errors} with the clientId.
 */
@Controller
public class ChatStompController {

    private static final Logger log = LoggerFactory.getLogger(ChatStompController.class);

    private final ChatService chat;
    private final Push push;
    private final Validator validator;

    public ChatStompController(ChatService chat, Push push, Validator validator) {
        this.chat = chat;
        this.push = push;
        this.validator = validator;
    }

    @MessageMapping("/conversations/{id}/send")
    public void send(@DestinationVariable UUID id, @Payload ChatDtos.Send req, Principal principal) {
        UUID user = UUID.fromString(principal.getName());
        try {
            if (!verified(principal)) throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "AUTH_EMAIL_NOT_VERIFIED");
            if (!validator.validate(req).isEmpty()) {
                throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
            }
            chat.send(user, id, req);
        } catch (ApiException e) {
            push.now(user, Push.ERRORS, new ChatDtos.Error(e.getCode(), id, req == null ? null : req.clientId()));
        } catch (RuntimeException e) {
            log.error("STOMP send failed", e);
            push.now(user, Push.ERRORS, new ChatDtos.Error("UNKNOWN", id, req == null ? null : req.clientId()));
        }
    }

    private static boolean verified(Principal principal) {
        return principal instanceof JwtAuthenticationToken token
                && Boolean.TRUE.equals(token.getToken().getClaimAsBoolean(TokenService.CLAIM_EMAIL_VERIFIED));
    }
}
