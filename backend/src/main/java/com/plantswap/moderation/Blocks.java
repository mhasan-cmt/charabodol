package com.plantswap.moderation;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Read side of user blocks (EC14), with no dependencies so deals, chat and search can all ask it.
 * A block works both ways: either side having blocked the other is enough.
 */
@Component
public class Blocks {

    /** SQL fragment: no block in either direction between {@code :viewerId} and {@code ownerColumn}. */
    public static String notBlockedSql(String ownerColumn) {
        return """
                NOT EXISTS (SELECT 1 FROM user_blocks b
                            WHERE (b.blocker_id = :viewerId AND b.blocked_id = %1$s)
                               OR (b.blocker_id = %1$s AND b.blocked_id = :viewerId))""".formatted(ownerColumn);
    }

    private final JdbcTemplate jdbc;

    public Blocks(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean between(long a, long b) {
        Boolean blocked = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM user_blocks
                               WHERE (blocker_id = ? AND blocked_id = ?) OR (blocker_id = ? AND blocked_id = ?))""",
                Boolean.class, a, b, b, a);
        return Boolean.TRUE.equals(blocked);
    }
}
