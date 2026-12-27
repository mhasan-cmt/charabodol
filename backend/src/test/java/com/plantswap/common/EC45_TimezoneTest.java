package com.plantswap.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.AbstractIntegrationTest;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** EC45: DB in UTC; tests run under a non-UTC JVM zone (surefire argLine) to catch zone bugs. */
class EC45_TimezoneTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void EC45_testsRunWithNonUtcDefaultZone() {
        assertThat(TimeZone.getDefault().getID()).isEqualTo("Asia/Dhaka");
    }

    @Test
    void EC45_dbSessionIsUtc() {
        assertThat(jdbc.queryForObject("show time zone", String.class)).isEqualTo("UTC");
    }

    @Test
    void EC45_timestamptzRoundTripsSameInstant() {
        Instant instant = Instant.parse("2026-01-01T23:30:00Z"); // already Jan 2 in Dhaka
        OffsetDateTime back = jdbc.queryForObject(
                "select ?::timestamptz", OffsetDateTime.class, Timestamp.from(instant));
        assertThat(back.toInstant()).isEqualTo(instant);
        assertThat(jdbc.queryForObject("select to_char(?::timestamptz, 'YYYY-MM-DD')", String.class,
                back.withOffsetSameInstant(ZoneOffset.UTC))).isEqualTo("2026-01-01");
    }
}
