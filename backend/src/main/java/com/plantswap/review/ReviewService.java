package com.plantswap.review;

import com.plantswap.common.ApiException;
import com.plantswap.common.Normalize;
import com.plantswap.common.PageResponse;
import com.plantswap.common.storage.StorageService;
import com.plantswap.user.domain.User;
import com.plantswap.user.service.UserService;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ratings (PRODUCT_SPEC §4.5): each participant of a COMPLETED deal rates the other once, within 14
 * days. EC13: a review is hidden until both have rated or the window has closed, so nobody can
 * retaliate. Cancelled/disputed deals are never rateable (EC06).
 */
@Service
@Transactional
public class ReviewService {

    static final Duration WINDOW = Duration.ofDays(14);

    @Schema(name = "CreateReviewRequest")
    public record Create(@NotNull @Min(1) @Max(5) Integer rating, @Size(max = 1000) String comment) {
        public Create {
            comment = Normalize.text(comment);
        }
    }

    @Schema(name = "Reviewer")
    public record Reviewer(UUID publicId, String displayName, String avatarUrl) {}

    @Schema(name = "Review")
    public record ReviewDto(int rating, String comment, Reviewer reviewer, Instant createdAt) {}

    /** {@code theirs} stays null until it is revealed (EC13). */
    @Schema(name = "DealReviews")
    public record DealReviews(boolean canReview, Instant windowEndsAt, ReviewDto mine, ReviewDto theirs) {}

    private record DealRow(long id, String status, long ownerId, long requesterId, Instant completedAt) {
        long other(long me) {
            return me == ownerId ? requesterId : ownerId;
        }

        boolean windowOpen() {
            return "COMPLETED".equals(status) && completedAt.plus(WINDOW).isAfter(Instant.now());
        }
    }

    private static final String SELECT = """
            SELECT r.rating, r.comment, r.created_at, u.public_id, u.display_name, u.avatar_key
            FROM reviews r JOIN users u ON u.id = r.reviewer_id\s""";

    private final JdbcTemplate jdbc;
    private final UserService users;
    private final StorageService storage;

    public ReviewService(JdbcTemplate jdbc, UserService users, StorageService storage) {
        this.jdbc = jdbc;
        this.users = users;
        this.storage = storage;
    }

    public DealReviews create(UUID userId, UUID dealId, Create req) {
        User me = users.current(userId);
        DealRow deal = deal(dealId, me, true); // row lock: two simultaneous reviews must see each other to reveal
        if (!"COMPLETED".equals(deal.status())) throw new ApiException(HttpStatus.CONFLICT, "REVIEW_NOT_ALLOWED");
        if (!deal.windowOpen()) throw new ApiException(HttpStatus.CONFLICT, "REVIEW_WINDOW_CLOSED");
        if (mine(deal, me.getId()) != null) throw new ApiException(HttpStatus.CONFLICT, "REVIEW_DUPLICATE");
        jdbc.update("INSERT INTO reviews (deal_id, reviewer_id, reviewee_id, rating, comment) VALUES (?, ?, ?, ?, ?)",
                deal.id(), me.getId(), deal.other(me.getId()), req.rating(), req.comment());
        jdbc.update("""
                UPDATE reviews SET revealed_at = now()
                WHERE deal_id = ? AND (SELECT count(*) FROM reviews WHERE deal_id = ?) = 2""", deal.id(), deal.id());
        return view(deal, me.getId());
    }

    @Transactional(readOnly = true)
    public DealReviews forDeal(UUID userId, UUID dealId) {
        User me = users.current(userId);
        return view(deal(dealId, me, false), me.getId());
    }

    /** Public: revealed reviews about a user, newest first. */
    @Transactional(readOnly = true)
    public PageResponse<ReviewDto> forUser(UUID userPublicId, int page, int size) {
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        String where = "WHERE r.revealed_at IS NOT NULL AND r.reviewee_id = (SELECT id FROM users WHERE public_id = ?) ";
        List<ReviewDto> items = jdbc.query(SELECT + where + "ORDER BY r.created_at DESC, r.id DESC LIMIT ? OFFSET ?",
                this::map, userPublicId, pageSize, (long) pageNo * pageSize);
        Long total = jdbc.queryForObject("SELECT count(*) FROM reviews r " + where, Long.class, userPublicId);
        return new PageResponse<>(items, pageNo, pageSize, total == null ? 0 : total);
    }

    /** EC13: once the window has closed, a one-sided review becomes visible. Same schedule as the deal jobs. */
    @Scheduled(cron = "${app.deals.job-cron:0 0 * * * *}", zone = "UTC")
    public int revealClosed() {
        return jdbc.update("""
                UPDATE reviews r SET revealed_at = now() FROM deals d
                WHERE d.id = r.deal_id AND r.revealed_at IS NULL AND d.completed_at < now() - make_interval(days => ?)""",
                (int) WINDOW.toDays());
    }

    private DealReviews view(DealRow deal, long me) {
        ReviewDto mine = mine(deal, me);
        ReviewDto theirs = jdbc.query(SELECT + "WHERE r.deal_id = ? AND r.reviewer_id = ? AND r.revealed_at IS NOT NULL",
                this::map, deal.id(), deal.other(me)).stream().findFirst().orElse(null);
        Instant windowEndsAt = deal.completedAt() == null ? null : deal.completedAt().plus(WINDOW);
        return new DealReviews(deal.windowOpen() && mine == null, windowEndsAt, mine, theirs);
    }

    private ReviewDto mine(DealRow deal, long me) {
        return jdbc.query(SELECT + "WHERE r.deal_id = ? AND r.reviewer_id = ?", this::map, deal.id(), me)
                .stream().findFirst().orElse(null);
    }

    /** 404 for anyone who isn't part of the deal, like the deal endpoints. */
    private DealRow deal(UUID dealId, User me, boolean lock) {
        return jdbc.query("SELECT id, status, owner_id, requester_id, completed_at FROM deals WHERE public_id = ?"
                        + (lock ? " FOR UPDATE" : ""),
                (rs, i) -> new DealRow(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getLong(4), instant(rs, 5)), dealId)
                .stream().filter(d -> d.ownerId() == me.getId() || d.requesterId() == me.getId()).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
    }

    private ReviewDto map(ResultSet rs, int row) throws SQLException {
        return new ReviewDto(rs.getInt(1), rs.getString(2),
                new Reviewer(rs.getObject(4, UUID.class), rs.getString(5), storage.publicUrl(rs.getString(6))), instant(rs, 3));
    }

    private static Instant instant(ResultSet rs, int column) throws SQLException {
        OffsetDateTime at = rs.getObject(column, OffsetDateTime.class);
        return at == null ? null : at.toInstant();
    }
}
