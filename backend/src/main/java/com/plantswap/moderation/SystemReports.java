package com.plantswap.moderation;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Reports raised by the system (reporter_id NULL) and by deal disputes, for the admin queue (M8).
 * People's own reports go through {@link ReportService}.
 */
@Component
public class SystemReports {

    private final JdbcTemplate jdbc;

    public SystemReports(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void listing(long listingId, String reason, String details) {
        jdbc.update("INSERT INTO reports (target_type, target_id, reason, details) VALUES ('LISTING', ?, ?, ?)",
                listingId, reason, details);
    }

    /** EC06: a participant's "report problem" on a deal. */
    public void deal(long dealId, long reporterId, String reason, String details) {
        jdbc.update("INSERT INTO reports (reporter_id, target_type, target_id, reason, details) VALUES (?, 'DEAL', ?, ?, ?)",
                reporterId, dealId, reason, details);
    }
}
