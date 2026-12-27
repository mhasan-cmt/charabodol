package com.plantswap.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.AbstractIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

class FoundationIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void healthEndpointIsUp() {
        var res = http.getForEntity("/actuator/health", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).containsEntry("status", "UP");
    }

    @Test
    void flywayAppliedExtensions() {
        var exts = jdbc.queryForList("select extname from pg_extension", String.class);
        assertThat(exts).contains("citext", "pg_trgm");
    }

    @Test
    void openApiDocsAreExposed() {
        var res = http.getForEntity("/v3/api-docs", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).containsKey("openapi");
    }
}
