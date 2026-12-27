package com.plantswap.admin;

import com.plantswap.auth.service.TokenService;
import com.plantswap.common.ApiException;
import com.plantswap.common.PageResponse;
import com.plantswap.deal.service.DealService;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingEnums;
import com.plantswap.listing.repository.ListingRepository;
import com.plantswap.listing.service.ListingStateService;
import com.plantswap.user.domain.Role;
import com.plantswap.user.domain.User;
import com.plantswap.user.domain.UserStatus;
import com.plantswap.user.repository.UserRepository;
import com.plantswap.user.service.UserService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin panel: dashboard numbers, people (suspend, EC07) and listings (remove). Reports live in {@link AdminReportService}. */
@Service
@Transactional
public class AdminService {

    private final NamedParameterJdbcTemplate jdbc;
    private final UserService users;
    private final UserRepository userRepository;
    private final ListingRepository listings;
    private final ListingStateService listingState;
    private final DealService deals;
    private final TokenService tokens;

    public AdminService(NamedParameterJdbcTemplate jdbc, UserService users, UserRepository userRepository,
            ListingRepository listings, ListingStateService listingState, DealService deals, TokenService tokens) {
        this.jdbc = jdbc;
        this.users = users;
        this.userRepository = userRepository;
        this.listings = listings;
        this.listingState = listingState;
        this.deals = deals;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public AdminDtos.Stats stats(UUID adminId) {
        users.admin(adminId);
        var none = new MapSqlParameterSource();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        jdbc.query("SELECT status, count(*) FROM deals GROUP BY status ORDER BY status", none,
                rs -> { byStatus.put(rs.getString(1), rs.getLong(2)); });
        return new AdminDtos.Stats(
                count("SELECT count(*) FROM users WHERE status = 'ACTIVE'"),
                count("SELECT count(*) FROM users WHERE status = 'SUSPENDED'"),
                count("SELECT count(*) FROM listings WHERE status = 'ACTIVE'"),
                count("SELECT count(*) FROM articles WHERE status = 'PENDING_REVIEW'"),
                count("SELECT count(*) FROM reports WHERE status = 'OPEN'"),
                byStatus);
    }

    // ---- people ----

    /** {@code q} matches name or email; deleted accounts are left out. Newest first. */
    @Transactional(readOnly = true)
    public PageResponse<AdminDtos.UserRow> users(UUID adminId, String q, UserStatus status, int page, int size) {
        users.admin(adminId);
        var p = new MapSqlParameterSource();
        StringBuilder where = new StringBuilder(" FROM users u JOIN areas a ON a.id = u.area_id WHERE u.status <> 'DELETED'");
        if (status != null) {
            where.append(" AND u.status = :status");
            p.addValue("status", status.name());
        }
        if (q != null) {
            where.append(" AND (u.display_name ILIKE :q OR u.email ILIKE :q)");
            p.addValue("q", "%" + escapeLike(q) + "%");
        }
        return page(where.toString(), """
                SELECT u.public_id, u.display_name, u.email, u.role, u.status, a.name_en, u.signup_ip, u.created_at,
                  (SELECT count(*) FROM listings l WHERE l.owner_id = u.id AND l.status IN ('ACTIVE', 'RESERVED')) AS live,
                  (SELECT count(*) FROM reports r WHERE r.status = 'OPEN' AND (
                      (r.target_type = 'USER' AND r.target_id = u.id)
                      OR (r.target_type = 'LISTING' AND r.target_id IN (SELECT id FROM listings WHERE owner_id = u.id)))) AS reports,
                  (SELECT count(*) - 1 FROM users s WHERE s.signup_ip = u.signup_ip) AS same_ip""",
                " ORDER BY u.created_at DESC", p, page, size, AdminService::userRow);
    }

    /** EC07: open deals end (counterparts are told), listings disappear from browse, every session ends. */
    public void suspend(UUID adminId, UUID userId) {
        User admin = users.admin(adminId);
        User target = userRepository.findByPublicId(userId).filter(u -> u.getStatus() != UserStatus.DELETED)
                .orElseThrow(AdminService::notFound);
        if (target.getId().equals(admin.getId()) || target.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.CONFLICT, "ADMIN_CANNOT_SUSPEND_ADMIN");
        }
        if (target.getStatus() == UserStatus.SUSPENDED) return;
        target.setStatus(UserStatus.SUSPENDED); // first, so the suspended person isn't notified of their own deals ending
        deals.endDealsOf(target.getId(), DealService.REASON_USER_SUSPENDED);
        tokens.revokeAll(target);
    }

    /** Listings come back on their own (they were only hidden); ended deals stay ended. */
    public void unsuspend(UUID adminId, UUID userId) {
        users.admin(adminId);
        User target = userRepository.findByPublicId(userId).filter(u -> u.getStatus() == UserStatus.SUSPENDED)
                .orElseThrow(AdminService::notFound);
        target.setStatus(UserStatus.ACTIVE);
    }

    // ---- listings ----

    @Transactional(readOnly = true)
    public PageResponse<AdminDtos.ListingRow> listings(UUID adminId, String q, ListingEnums.Status status, int page,
            int size) {
        users.admin(adminId);
        var p = new MapSqlParameterSource();
        StringBuilder where = new StringBuilder(" FROM listings l JOIN users o ON o.id = l.owner_id WHERE TRUE");
        if (status != null) {
            where.append(" AND l.status = :status");
            p.addValue("status", status.name());
        }
        if (q != null) {
            where.append(" AND l.title ILIKE :q");
            p.addValue("q", "%" + escapeLike(q) + "%");
        }
        return page(where.toString(), """
                SELECT l.public_id, l.title, l.type, l.status, o.public_id AS owner_id, o.display_name, o.status AS owner_status,
                  l.created_at, (SELECT count(*) FROM reports r WHERE r.status = 'OPEN' AND r.target_type = 'LISTING'
                                 AND r.target_id = l.id) AS reports""",
                " ORDER BY l.created_at DESC", p, page, size, AdminService::listingRow);
    }

    /** Ends open deals on it (releasing any reserved partner listing), then REMOVED. Shared with report actions. */
    public void removeListing(UUID adminId, UUID listingId) {
        users.admin(adminId);
        Listing l = listings.lockByPublicId(listingId).orElseThrow(AdminService::notFound);
        removeListing(l);
    }

    void removeListing(Listing l) {
        if (l.getStatus() == ListingEnums.Status.REMOVED) return;
        deals.endDealsForListing(l.getId(), DealService.REASON_LISTING_UNAVAILABLE);
        listingState.transition(l, ListingEnums.Status.REMOVED, ListingStateService.Actor.ADMIN);
    }

    // ---- helpers ----

    private long count(String sql) {
        Long n = jdbc.queryForObject(sql, new MapSqlParameterSource(), Long.class);
        return n == null ? 0 : n;
    }

    private <T> PageResponse<T> page(String from, String select, String order, MapSqlParameterSource p, int page,
            int size, org.springframework.jdbc.core.RowMapper<T> mapper) {
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        long total = jdbc.queryForObject("SELECT count(*)" + from, p, Long.class);
        p.addValue("limit", pageSize).addValue("offset", (long) pageNo * pageSize);
        List<T> items = jdbc.query(select + from + order + " LIMIT :limit OFFSET :offset", p, mapper);
        return new PageResponse<>(items, pageNo, pageSize, total);
    }

    private static AdminDtos.UserRow userRow(ResultSet rs, int i) throws SQLException {
        return new AdminDtos.UserRow(rs.getObject("public_id", UUID.class), rs.getString("display_name"),
                rs.getString("email"), rs.getString("role"), rs.getString("status"), rs.getString("name_en"),
                rs.getLong("live"), rs.getLong("reports"), rs.getString("signup_ip"),
                Math.max(rs.getLong("same_ip"), 0), rs.getTimestamp("created_at").toInstant());
    }

    private static AdminDtos.ListingRow listingRow(ResultSet rs, int i) throws SQLException {
        return new AdminDtos.ListingRow(rs.getObject("public_id", UUID.class), rs.getString("title"),
                rs.getString("type"), rs.getString("status"), rs.getObject("owner_id", UUID.class),
                rs.getString("display_name"), rs.getString("owner_status"), rs.getLong("reports"),
                rs.getTimestamp("created_at").toInstant());
    }

    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
    }
}
