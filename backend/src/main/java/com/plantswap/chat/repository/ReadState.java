package com.plantswap.chat.repository;

import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Per-user read pointers ("seen" receipts + unread counts). Unread = the other person's messages
 * after my pointer; system messages don't count (deal events have their own badges).
 */
@Repository
public class ReadState {

    private final JdbcTemplate jdbc;

    public ReadState(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Pointers only move forward, so an old tab can't un-read newer messages (EC24). */
    public void markRead(long conversationId, long userId, long messageId) {
        jdbc.update("""
                INSERT INTO conversation_reads (conversation_id, user_id, last_read_message_id) VALUES (?, ?, ?)
                ON CONFLICT (conversation_id, user_id)
                DO UPDATE SET last_read_message_id = GREATEST(conversation_reads.last_read_message_id, EXCLUDED.last_read_message_id)""",
                conversationId, userId, messageId);
    }

    public long lastRead(long conversationId, long userId) {
        Long id = jdbc.query("SELECT last_read_message_id FROM conversation_reads WHERE conversation_id = ? AND user_id = ?",
                rs -> rs.next() ? rs.getLong(1) : 0L, conversationId, userId);
        return id == null ? 0 : id;
    }

    /** conversation id → unread count, for every conversation of {@code userId} that has any. */
    public Map<Long, Long> unreadByConversation(long userId) {
        Map<Long, Long> out = new HashMap<>();
        jdbc.query("""
                SELECT m.conversation_id, count(*) FROM messages m
                JOIN conversations c ON c.id = m.conversation_id
                LEFT JOIN conversation_reads r ON r.conversation_id = m.conversation_id AND r.user_id = ?
                WHERE (c.user_a_id = ? OR c.user_b_id = ?)
                  AND m.sender_id IS NOT NULL AND m.sender_id <> ?
                  AND m.id > coalesce(r.last_read_message_id, 0)
                GROUP BY m.conversation_id""",
                rs -> { out.put(rs.getLong(1), rs.getLong(2)); }, userId, userId, userId, userId);
        return out;
    }
}
