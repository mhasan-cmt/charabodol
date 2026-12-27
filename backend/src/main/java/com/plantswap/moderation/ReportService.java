package com.plantswap.moderation;

import com.plantswap.common.ApiException;
import com.plantswap.common.Normalize;
import com.plantswap.common.ratelimit.RateLimiter;
import com.plantswap.user.domain.User;
import com.plantswap.user.service.UserService;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * User reports (PRODUCT_SPEC §4.8) into the same {@code reports} table as system reports; admins
 * work the queue in M8. Deals are reported through "report problem" (EC06), not here.
 */
@Service
@Transactional
public class ReportService {

    static final int REPORTS_PER_DAY = 10; // EC16

    /**
     * {@code targetId}: public id (UUID) for USER, LISTING and ARTICLE; the numeric id for MESSAGE and
     * COMMENT.
     */
    @Schema(name = "CreateReportRequest")
    public record Create(@NotNull @Pattern(regexp = "USER|LISTING|MESSAGE|ARTICLE|COMMENT") String targetType,
            @NotBlank @Size(max = 40) String targetId,
            @NotNull @Pattern(regexp = "SPAM|SCAM|ABUSE|INAPPROPRIATE|OTHER") String reason,
            @Size(max = 1000) String details) {
        public Create {
            details = Normalize.text(details);
        }
    }

    private final JdbcTemplate jdbc;
    private final UserService users;
    private final RateLimiter rateLimiter;

    public ReportService(JdbcTemplate jdbc, UserService users, RateLimiter rateLimiter) {
        this.jdbc = jdbc;
        this.users = users;
        this.rateLimiter = rateLimiter;
    }

    /** Reporting the same thing again while the first report is still open changes nothing. */
    public void create(UUID userId, Create req) {
        User me = users.current(userId);
        long targetId = resolve(me.getId(), req);
        rateLimiter.check("report:" + userId, REPORTS_PER_DAY, Duration.ofDays(1));
        jdbc.update("""
                INSERT INTO reports (reporter_id, target_type, target_id, reason, details)
                SELECT ?, ?, ?, ?, ? WHERE NOT EXISTS (
                    SELECT 1 FROM reports WHERE reporter_id = ? AND target_type = ? AND target_id = ? AND status = 'OPEN')""",
                me.getId(), req.targetType(), targetId, req.reason(), req.details(), me.getId(), req.targetType(), targetId);
    }

    /** Internal id of something the caller can see and that isn't their own; 404 otherwise. */
    private long resolve(long me, Create req) {
        List<Long> found;
        try {
            found = switch (req.targetType()) {
                case "USER" -> jdbc.queryForList("SELECT id FROM users WHERE public_id = ? AND id <> ?", Long.class,
                        UUID.fromString(req.targetId()), me);
                case "LISTING" -> jdbc.queryForList("""
                        SELECT id FROM listings WHERE public_id = ? AND owner_id <> ? AND status NOT IN ('DRAFT', 'REMOVED')""",
                        Long.class, UUID.fromString(req.targetId()), me);
                case "ARTICLE" -> jdbc.queryForList("""
                        SELECT id FROM articles WHERE public_id = ? AND author_id <> ? AND status = 'PUBLISHED'""",
                        Long.class, UUID.fromString(req.targetId()), me);
                case "COMMENT" -> jdbc.queryForList("""
                        SELECT c.id FROM article_comments c JOIN articles a ON a.id = c.article_id
                        WHERE c.id = ? AND c.author_id <> ? AND NOT c.hidden AND a.status = 'PUBLISHED'""",
                        Long.class, Long.parseLong(req.targetId()), me);
                default -> jdbc.queryForList("""
                        SELECT m.id FROM messages m JOIN conversations c ON c.id = m.conversation_id
                        WHERE m.id = ? AND m.sender_id <> ? AND ? IN (c.user_a_id, c.user_b_id)""",
                        Long.class, Long.parseLong(req.targetId()), me, me);
            };
        } catch (IllegalArgumentException e) { // not a UUID / not a number
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        }
        if (found.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return found.getFirst();
    }
}
