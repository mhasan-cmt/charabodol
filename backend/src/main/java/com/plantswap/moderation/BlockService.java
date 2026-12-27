package com.plantswap.moderation;

import com.plantswap.common.ApiException;
import com.plantswap.common.storage.StorageService;
import com.plantswap.deal.service.DealService;
import com.plantswap.user.domain.User;
import com.plantswap.user.repository.UserRepository;
import com.plantswap.user.service.UserService;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * EC14: blocking hides each other's listings, refuses offers and messages, makes existing chats
 * read-only and ends open deals between the two. Unblocking restores sending (ended deals stay ended).
 */
@Service
@Transactional
public class BlockService {

    @Schema(name = "BlockedUser")
    public record BlockedUser(UUID publicId, String displayName, String avatarUrl) {}

    private final JdbcTemplate jdbc;
    private final UserService users;
    private final UserRepository userRepository;
    private final DealService deals;
    private final StorageService storage;

    public BlockService(JdbcTemplate jdbc, UserService users, UserRepository userRepository, DealService deals,
            StorageService storage) {
        this.jdbc = jdbc;
        this.users = users;
        this.userRepository = userRepository;
        this.deals = deals;
        this.storage = storage;
    }

    public void block(UUID meId, UUID targetId) {
        User me = users.current(meId);
        User target = target(me, targetId);
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                me.getId(), target.getId());
        deals.endDealsBetween(me.getId(), target.getId());
    }

    public void unblock(UUID meId, UUID targetId) {
        User me = users.current(meId);
        User target = target(me, targetId);
        jdbc.update("DELETE FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?", me.getId(), target.getId());
    }

    /** People I blocked (not people who blocked me — that stays private). */
    @Transactional(readOnly = true)
    public List<BlockedUser> mine(UUID meId) {
        User me = users.current(meId);
        return jdbc.query("""
                SELECT u.public_id, u.display_name, u.avatar_key FROM user_blocks b JOIN users u ON u.id = b.blocked_id
                WHERE b.blocker_id = ? ORDER BY b.created_at DESC""",
                (rs, i) -> new BlockedUser(rs.getObject(1, UUID.class), rs.getString(2), storage.publicUrl(rs.getString(3))),
                me.getId());
    }

    private User target(User me, UUID targetId) {
        User target = userRepository.findByPublicId(targetId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
        if (target.getId().equals(me.getId())) throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_FAILED");
        return target;
    }
}
