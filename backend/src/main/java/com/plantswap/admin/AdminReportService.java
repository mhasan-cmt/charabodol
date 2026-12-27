package com.plantswap.admin;

import com.plantswap.article.service.ArticleReviewService;
import com.plantswap.common.ApiException;
import com.plantswap.common.PageResponse;
import com.plantswap.common.storage.StorageService;
import com.plantswap.user.domain.User;
import com.plantswap.user.service.UserService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * The reports queue (PRODUCT_SPEC §4.8). An action closes every open report on the same target, so
 * five people reporting one scam listing is one decision, not five.
 */
@Service
@Transactional
public class AdminReportService {

    public enum Status { OPEN, ACTIONED, DISMISSED }

    /**
     * Per target type: a reference, a frontend link, the reported text and whose content it is. For a
     * deal report the "owner" is whoever the reporter dealt with. Constants only — no user input.
     */
    private static final String TARGET = """
            LEFT JOIN LATERAL (
              SELECT u.public_id::text AS ref, '/users/' || u.public_id AS link, u.display_name AS preview, u.id AS owner
                FROM users u WHERE r.target_type = 'USER' AND u.id = r.target_id
              UNION ALL SELECT l.public_id::text, '/listings/' || l.public_id, l.title, l.owner_id
                FROM listings l WHERE r.target_type = 'LISTING' AND l.id = r.target_id
              UNION ALL SELECT m.id::text, NULL, m.body, m.sender_id
                FROM messages m WHERE r.target_type = 'MESSAGE' AND m.id = r.target_id
              UNION ALL SELECT a.public_id::text, '/blog/' || a.slug, a.title, a.author_id
                FROM articles a WHERE r.target_type = 'ARTICLE' AND a.id = r.target_id
              UNION ALL SELECT c.id::text, '/blog/' || a.slug, c.body, c.author_id
                FROM article_comments c JOIN articles a ON a.id = c.article_id WHERE r.target_type = 'COMMENT' AND c.id = r.target_id
              UNION ALL SELECT d.public_id::text, NULL, NULL,
                       CASE WHEN d.owner_id = r.reporter_id THEN d.requester_id ELSE d.owner_id END
                FROM deals d WHERE r.target_type = 'DEAL' AND d.id = r.target_id
            ) t ON TRUE
            LEFT JOIN users ow ON ow.id = t.owner""";

    private final NamedParameterJdbcTemplate jdbc;
    private final UserService users;
    private final AdminService admin;
    private final ArticleReviewService articles;
    private final StorageService storage;

    public AdminReportService(NamedParameterJdbcTemplate jdbc, UserService users, AdminService admin,
            ArticleReviewService articles, StorageService storage) {
        this.jdbc = jdbc;
        this.users = users;
        this.admin = admin;
        this.articles = articles;
        this.storage = storage;
    }

    /** OPEN oldest first (nobody waits longest); closed ones newest first. */
    @Transactional(readOnly = true)
    public PageResponse<AdminDtos.ReportRow> queue(UUID adminId, Status status, int page, int size) {
        users.admin(adminId);
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        var p = new MapSqlParameterSource("status", status.name())
                .addValue("limit", pageSize).addValue("offset", (long) pageNo * pageSize);
        long total = jdbc.queryForObject("SELECT count(*) FROM reports WHERE status = :status", p, Long.class);
        String order = status == Status.OPEN ? "r.created_at, r.id" : "r.handled_at DESC NULLS LAST, r.id DESC";
        List<AdminDtos.ReportRow> items = jdbc.query("""
                SELECT r.*, rep.public_id AS reporter_pid, rep.display_name AS reporter_name,
                       t.ref, t.link, t.preview, ow.public_id AS owner_pid, ow.display_name AS owner_name
                FROM reports r LEFT JOIN users rep ON rep.id = r.reporter_id
                """ + TARGET + " WHERE r.status = :status ORDER BY " + order + " LIMIT :limit OFFSET :offset",
                p, AdminReportService::row);
        return new PageResponse<>(items, pageNo, pageSize, total);
    }

    public void act(UUID adminId, long reportId, AdminDtos.ReportAction req) {
        User me = users.admin(adminId);
        var p = new MapSqlParameterSource("id", reportId);
        List<Target> found = jdbc.query("""
                SELECT r.target_type, r.target_id, r.status, t.ref, ow.public_id AS owner_pid FROM reports r
                """ + TARGET + " WHERE r.id = :id FOR UPDATE OF r", p, (rs, i) -> new Target(rs.getString("target_type"),
                rs.getLong("target_id"), rs.getString("status"), rs.getString("ref"),
                rs.getObject("owner_pid", UUID.class)));
        Target t = found.stream().findFirst().orElseThrow(AdminService::notFound);
        if (!"OPEN".equals(t.status())) throw new ApiException(HttpStatus.CONFLICT, "REPORT_ALREADY_HANDLED");

        switch (req.action()) {
            case "REMOVE_CONTENT" -> removeContent(adminId, t);
            case "SUSPEND_USER" -> {
                if (t.ownerId() == null) throw new ApiException(HttpStatus.CONFLICT, "REPORT_ACTION_NOT_APPLICABLE");
                admin.suspend(adminId, t.ownerId());
            }
            default -> { } // DISMISS: nothing to change but the report itself
        }
        jdbc.update("""
                UPDATE reports SET status = :outcome, handled_by = :admin, handled_at = now(), resolution_note = :note
                WHERE status = 'OPEN' AND target_type = :type AND target_id = :target""",
                new MapSqlParameterSource("outcome", "DISMISS".equals(req.action()) ? "DISMISSED" : "ACTIONED")
                        .addValue("admin", me.getId()).addValue("note", req.note())
                        .addValue("type", t.type()).addValue("target", t.id()));
    }

    private void removeContent(UUID adminId, Target t) {
        var p = new MapSqlParameterSource("id", t.id());
        switch (t.type()) {
            case "LISTING" -> admin.removeListing(adminId, UUID.fromString(t.ref()));
            case "ARTICLE" -> {
                String status = jdbc.queryForObject("SELECT status FROM articles WHERE id = :id", p, String.class);
                if ("PUBLISHED".equals(status)) articles.unpublish(adminId, UUID.fromString(t.ref()));
            }
            case "COMMENT" -> jdbc.update("UPDATE article_comments SET hidden = TRUE WHERE id = :id", p);
            case "MESSAGE" -> removeMessage(t.id());
            default -> throw new ApiException(HttpStatus.CONFLICT, "REPORT_ACTION_NOT_APPLICABLE"); // USER, DEAL
        }
    }

    /** Body and photo are erased for good; the photo object goes once the change is committed. */
    private void removeMessage(long messageId) {
        var p = new MapSqlParameterSource("id", messageId);
        List<String> keys = jdbc.queryForList("SELECT image_key FROM messages WHERE id = :id", p, String.class);
        String imageKey = keys.isEmpty() ? null : keys.getFirst(); // null for text messages
        jdbc.update("""
                UPDATE messages SET body = NULL, image_key = NULL, removed_at = now()
                WHERE id = :id AND kind <> 'SYSTEM'""", p);
        if (imageKey == null) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.deleteQuietly(imageKey);
            }
        });
    }

    private record Target(String type, long id, String status, String ref, UUID ownerId) {}

    private static AdminDtos.ReportRow row(ResultSet rs, int i) throws SQLException {
        Timestamp handled = rs.getTimestamp("handled_at");
        return new AdminDtos.ReportRow(rs.getLong("id"), rs.getString("target_type"), rs.getString("ref"),
                rs.getString("link"), rs.getString("preview"), rs.getObject("owner_pid", UUID.class),
                rs.getString("owner_name"), rs.getString("reason"), rs.getString("details"),
                rs.getObject("reporter_pid", UUID.class), rs.getString("reporter_name"), rs.getString("status"),
                rs.getString("resolution_note"), rs.getTimestamp("created_at").toInstant(),
                handled == null ? null : handled.toInstant());
    }
}
