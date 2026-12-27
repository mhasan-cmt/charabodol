package com.plantswap.notification.service;

import com.plantswap.auth.service.AuthMailer;
import com.plantswap.common.PageResponse;
import com.plantswap.common.config.AppProperties;
import com.plantswap.common.realtime.Push;
import com.plantswap.notification.domain.Notification;
import com.plantswap.notification.dto.NotificationDto;
import com.plantswap.notification.repository.NotificationRepository;
import com.plantswap.user.domain.User;
import com.plantswap.user.domain.UserStatus;
import com.plantswap.user.service.UserService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * In-app notifications (stored, pushed on {@code /user/queue/notifications} after commit) and their
 * emails. Emails use the recipient's locale (EC31); templates are {@code notify.<TYPE>.subject/body}
 * in i18n/mail*.properties with {0} app name, {1} listing or article title, {2} actor name (or the
 * review note for articles), {3} link.
 */
@Service
@Transactional
public class NotificationService {

    public static final String RECEIPT_REMINDER = "DEAL_RECEIPT_REMINDER";

    /** PRODUCT_SPEC §4.7 events (plus cancellation and the EC05 reminder). Other types are in-app only. */
    static final Set<String> EMAILED = Set.of("DEAL_PROPOSED", "DEAL_ACCEPTED", "DEAL_DECLINED", "DEAL_CANCELLED",
            "DEAL_HANDOVER_PROPOSED", "DEAL_HANDOVER_CONFIRMED", "DEAL_COMPLETED", RECEIPT_REMINDER,
            "ARTICLE_APPROVED", "ARTICLE_REJECTED");

    private final NotificationRepository notifications;
    private final UserService users;
    private final Push push;
    private final AuthMailer mailer;
    private final AppProperties app;

    public NotificationService(NotificationRepository notifications, UserService users, Push push, AuthMailer mailer,
            AppProperties app) {
        this.notifications = notifications;
        this.users = users;
        this.push = push;
        this.mailer = mailer;
        this.app = app;
    }

    /** {@code path}: frontend path the email links to, e.g. {@code /deals/{id}}. */
    public void notify(User to, String type, Map<String, String> payload, String path) {
        if (to.getStatus() != UserStatus.ACTIVE) return; // EC07/EC41: suspended or deleted people get nothing
        Notification n = notifications.save(new Notification(to, type, payload));
        push.afterCommit(List.of(to.getPublicId()), Push.NOTIFICATIONS, dto(n));
        if (EMAILED.contains(type)) {
            String title = payload.getOrDefault("listingTitle", payload.getOrDefault("articleTitle", ""));
            String detail = payload.getOrDefault("actorName", payload.getOrDefault("note", ""));
            mailer.send(to, "notify." + type, title, detail,
                    app.frontendUrl() + "/" + to.getLocale() + path);
        }
    }

    @Transactional(readOnly = true)
    public boolean alreadySent(String type, UUID dealId) {
        return notifications.existsForDeal(type, dealId.toString());
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationDto> list(UUID userId, int page, int size) {
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        Page<Notification> result = notifications.findByUserIdOrderByIdDesc(users.current(userId).getId(),
                PageRequest.of(pageNo, pageSize));
        return new PageResponse<>(result.getContent().stream().map(NotificationService::dto).toList(), pageNo, pageSize,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return notifications.countByUserIdAndReadAtIsNull(users.current(userId).getId());
    }

    /** Marks the given ids (mine only), or everything when {@code all}. */
    public void markRead(UUID userId, List<Long> ids, boolean all) {
        long me = users.current(userId).getId();
        if (all) notifications.markAllRead(me, Instant.now());
        else if (ids != null && !ids.isEmpty()) notifications.markRead(me, ids, Instant.now());
    }

    private static NotificationDto dto(Notification n) {
        return new NotificationDto(n.getId(), n.getType(), n.getPayload(), n.getReadAt(), n.getCreatedAt());
    }
}
