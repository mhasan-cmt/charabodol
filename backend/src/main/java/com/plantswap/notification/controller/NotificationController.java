package com.plantswap.notification.controller;

import com.plantswap.common.PageResponse;
import com.plantswap.notification.dto.NotificationDto;
import com.plantswap.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    /** Either {@code ids} or {@code all: true}. */
    @Schema(name = "MarkNotificationsReadRequest")
    public record MarkRead(@Size(max = 100) List<Long> ids, Boolean all) {}

    @Schema(name = "NotificationUnreadCount")
    public record UnreadCount(long count) {}

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public PageResponse<NotificationDto> list(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return notifications.list(user(jwt), page, size);
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return new UnreadCount(notifications.unreadCount(user(jwt)));
    }

    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MarkRead req) {
        notifications.markRead(user(jwt), req.ids(), Boolean.TRUE.equals(req.all()));
    }

    private static UUID user(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
