package com.plantswap.chat.controller;

import com.plantswap.auth.security.RequiresVerifiedEmail;
import com.plantswap.chat.dto.ChatDtos;
import com.plantswap.chat.service.ChatService;
import com.plantswap.common.PageResponse;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** REST side of chat. Real-time sending goes over STOMP ({@link ChatStompController}); this is the fallback. */
@RestController
@RequestMapping("/api/v1/conversations")
public class ChatController {

    private final ChatService chat;

    public ChatController(ChatService chat) {
        this.chat = chat;
    }

    @PostMapping
    @RequiresVerifiedEmail
    public ChatDtos.ConversationDto open(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChatDtos.Open req) {
        return chat.open(user(jwt), req.listingId());
    }

    @GetMapping
    public PageResponse<ChatDtos.ConversationDto> list(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return chat.list(user(jwt), page, size);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return Map.of("count", chat.unreadTotal(user(jwt)));
    }

    @GetMapping("/{id}")
    public ChatDtos.ConversationDto get(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return chat.get(user(jwt), id);
    }

    /** Oldest → newest. {@code before}: page back through history; {@code after}: catch up after a reconnect (EC23). */
    @GetMapping("/{id}/messages")
    public List<ChatDtos.MessageDto> messages(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id, @RequestParam(required = false) Long before, @RequestParam(required = false) Long after,
            @RequestParam(defaultValue = "50") int size) {
        return chat.history(user(jwt), id, before, after, size);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresVerifiedEmail
    public ChatDtos.MessageDto send(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody ChatDtos.Send req) {
        return chat.send(user(jwt), id, req);
    }

    @PostMapping(path = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresVerifiedEmail
    public ChatDtos.ImageUploaded image(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestPart("file") MultipartFile file) throws IOException {
        return chat.uploadImage(user(jwt), id, file.getBytes());
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody ChatDtos.Read req) {
        chat.markRead(user(jwt), id, req.lastMessageId());
    }

    private static UUID user(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
