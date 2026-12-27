package com.plantswap.notification.service;

import com.plantswap.auth.service.AuthMailer;
import com.plantswap.common.config.AppProperties;
import com.plantswap.user.domain.User;
import com.plantswap.user.repository.UserRepository;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * PRODUCT_SPEC §4.7: a chat message still unread after 30 minutes is emailed to its recipient — one
 * mail per conversation per batch of unread messages, in the recipient's locale (EC31).
 * ponytail: scans the last two days of messages every run; index messages(created_at) if chat volume grows.
 */
@Component
public class UnreadMessageMailer {

    static final Duration UNREAD_FOR = Duration.ofMinutes(30);
    static final Duration LOOK_BACK = Duration.ofDays(2);

    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final AuthMailer mailer;
    private final AppProperties app;
    private final TransactionTemplate tx;

    public UnreadMessageMailer(JdbcTemplate jdbc, UserRepository users, AuthMailer mailer, AppProperties app,
            TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.users = users;
        this.mailer = mailer;
        this.app = app;
        this.tx = tx;
    }

    @Scheduled(cron = "${app.notifications.unread-mail-cron:0 */5 * * * *}", zone = "UTC")
    public void runScheduled() {
        run(Instant.now());
    }

    /** Returns how many emails were queued. The mark and the mail commit together (mail goes out after commit). */
    public int run(Instant now) {
        return tx.execute(status -> {
            List<Map<String, Object>> due = jdbc.queryForList("""
                    SELECT c.id AS conversation_id, c.public_id, u.id AS user_id, max(m.id) AS last_id,
                           max(s.display_name) AS sender_name
                    FROM messages m
                    JOIN conversations c ON c.id = m.conversation_id
                    JOIN users s ON s.id = m.sender_id
                    JOIN users u ON u.id = CASE WHEN m.sender_id = c.user_a_id THEN c.user_b_id ELSE c.user_a_id END
                    LEFT JOIN conversation_reads r ON r.conversation_id = c.id AND r.user_id = u.id
                    LEFT JOIN unread_message_emails e ON e.conversation_id = c.id AND e.user_id = u.id
                    WHERE m.created_at > ?
                      AND m.id > COALESCE(r.last_read_message_id, 0) AND m.id > COALESCE(e.message_id, 0)
                      AND u.status = 'ACTIVE'
                    GROUP BY c.id, c.public_id, u.id
                    HAVING min(m.created_at) < ?""",
                    Timestamp.from(now.minus(LOOK_BACK)), Timestamp.from(now.minus(UNREAD_FOR)));
            for (Map<String, Object> row : due) {
                User user = users.findById(((Number) row.get("user_id")).longValue()).orElseThrow();
                mailer.send(user, "notify.MESSAGE_UNREAD", row.get("sender_name"),
                        app.frontendUrl() + "/" + user.getLocale() + "/messages/" + row.get("public_id"));
                jdbc.update("""
                        INSERT INTO unread_message_emails (conversation_id, user_id, message_id) VALUES (?, ?, ?)
                        ON CONFLICT (conversation_id, user_id) DO UPDATE SET message_id = EXCLUDED.message_id""",
                        row.get("conversation_id"), row.get("user_id"), row.get("last_id"));
            }
            return due.size();
        });
    }
}
