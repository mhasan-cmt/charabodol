package com.plantswap.notification.dto;

import java.time.Instant;
import java.util.Map;

/** Also the frame pushed on {@code /user/queue/notifications}. Clients translate {@code type} with {@code payload}. */
public record NotificationDto(long id, String type, Map<String, String> payload, Instant readAt, Instant createdAt) {}
