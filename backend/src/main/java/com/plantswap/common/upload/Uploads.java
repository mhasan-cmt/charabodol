package com.plantswap.common.upload;

import com.plantswap.common.storage.StorageService;
import java.time.Duration;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tracks objects stored before they're attached to anything (chat images: upload first, send later).
 * EC20: a nightly job deletes uploads still unattached after 24h.
 */
@Component
public class Uploads {

    public enum Purpose { LISTING, AVATAR, CHAT, ARTICLE_COVER }

    static final Duration ORPHAN_AFTER = Duration.ofHours(24);
    private static final Logger log = LoggerFactory.getLogger(Uploads.class);

    private final JdbcTemplate jdbc;
    private final StorageService storage;

    public Uploads(JdbcTemplate jdbc, StorageService storage) {
        this.jdbc = jdbc;
        this.storage = storage;
    }

    public void record(long ownerId, String key, Purpose purpose) {
        jdbc.update("INSERT INTO uploads (owner_id, storage_key, purpose) VALUES (?, ?, ?)", ownerId, key, purpose.name());
    }

    /** Claims the caller's own unattached upload; false if it isn't theirs, the wrong kind, or already used. */
    public boolean attach(long ownerId, String key, Purpose purpose) {
        return jdbc.update("""
                UPDATE uploads SET attached_at = now()
                WHERE owner_id = ? AND storage_key = ? AND purpose = ? AND attached_at IS NULL""",
                ownerId, key, purpose.name()) == 1;
    }

    @Scheduled(cron = "${app.uploads.cleanup-cron:0 30 3 * * *}", zone = "UTC")
    public void cleanupNightly() {
        deleteOrphans(Instant.now().minus(ORPHAN_AFTER));
    }

    public int deleteOrphans(Instant createdBefore) {
        List<String> keys = jdbc.queryForList(
                "SELECT storage_key FROM uploads WHERE attached_at IS NULL AND created_at < ?", String.class,
                Timestamp.from(createdBefore));
        int deleted = 0;
        for (String key : keys) {
            // Row first, and only if still unattached: a late send that claimed it keeps its object.
            if (jdbc.update("DELETE FROM uploads WHERE storage_key = ? AND attached_at IS NULL", key) == 1) {
                storage.deleteQuietly(key);
                deleted++;
            }
        }
        if (deleted > 0) log.info("Deleted {} orphan upload(s)", deleted);
        return deleted;
    }
}
