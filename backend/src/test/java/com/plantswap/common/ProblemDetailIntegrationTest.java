package com.plantswap.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.AbstractIntegrationTest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Import(ProblemDetailIntegrationTest.Endpoints.class)
class ProblemDetailIntegrationTest extends AbstractIntegrationTest {

    @TestConfiguration
    @RestController
    static class Endpoints {
        record Body(@NotBlank String name) {}

        @GetMapping("/test/conflict")
        void conflict() {
            throw new ApiException(HttpStatus.CONFLICT, "DEAL_INVALID_TRANSITION");
        }

        @GetMapping("/test/boom")
        void boom() {
            throw new IllegalStateException("secret internals");
        }

        @PostMapping("/test/validate")
        void validate(@Valid @RequestBody Body body) {}
    }

    @Test
    void apiExceptionBecomesProblemDetailWithCode() {
        var res = http.getForEntity("/test/conflict", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(res.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(res.getBody()).containsEntry("code", "DEAL_INVALID_TRANSITION").containsEntry("status", 409);
    }

    @Test
    @SuppressWarnings("unchecked")
    void validationErrorsReturnFieldCodes() {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        var res = http.postForEntity("/test/validate", new HttpEntity<>("{\"name\":\"\"}", headers), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody()).containsEntry("code", "VALIDATION_FAILED");
        assertThat((List<Object>) res.getBody().get("errors"))
                .containsExactly((Object) Map.of("field", "name", "code", "NotBlank"));
    }

    @Test
    void unknownRouteIsNotFoundCode() {
        var res = http.getForEntity("/nope", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(res.getBody()).containsEntry("code", "NOT_FOUND").doesNotContainKey("detail");
    }

    @Test
    void unexpectedErrorDoesNotLeakInternals() {
        var res = http.getForEntity("/test/boom", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(res.getBody()).containsEntry("code", "INTERNAL_ERROR");
        assertThat(res.getBody().toString()).doesNotContain("secret internals");
    }
}
