package com.plantswap.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.AbstractIntegrationTest;
import com.plantswap.auth.security.RequiresVerifiedEmail;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Import(AuthFlowIntegrationTest.Endpoints.class)
class AuthFlowIntegrationTest extends AbstractIntegrationTest {

    /** Stand-in ✅ endpoint until M3 adds real ones (POST /listings etc.). */
    @TestConfiguration
    @RestController
    static class Endpoints {
        @GetMapping("/api/test/verified-only")
        @RequiresVerifiedEmail
        Map<String, String> verifiedOnly() {
            return Map.of("ok", "yes");
        }
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    com.plantswap.user.repository.UserRepository users;

    @Autowired
    com.plantswap.auth.service.OtpService otpService;

    private static String email() {
        return "u-" + UUID.randomUUID() + "@example.com";
    }

    @Test
    void fullSignupVerifyLoginRefreshLogoutFlow() {
        String email = email();
        var registered = register(email);
        assertThat(registered.getBody()).isNull();

        var verified = post("/api/v1/auth/verify-email", Map.of("email", email, "code", lastCodeFor(email)));
        assertThat(verified.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(verified.getBody()).containsKeys("accessToken", "expiresIn").doesNotContainKey("refreshToken");
        String setCookie = verified.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("HttpOnly").contains("Path=/api/v1/auth").contains("SameSite=Lax");

        var me = exchange(HttpMethod.GET, "/api/v1/me", null, bearer(accessToken(verified)));
        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(me.getBody()).containsEntry("email", email).containsEntry("emailVerified", true);

        var loggedIn = login(email, PASSWORD);
        assertThat(loggedIn.getStatusCode()).isEqualTo(HttpStatus.OK);

        var refreshed = exchange(HttpMethod.POST, "/api/v1/auth/refresh", null, cookie(refreshCookie(loggedIn)));
        assertThat(refreshed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(refreshCookie(refreshed)).isNotEqualTo(refreshCookie(loggedIn));
        assertThat(exchange(HttpMethod.GET, "/api/v1/me", null, bearer(accessToken(refreshed))).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        var logout = exchange(HttpMethod.POST, "/api/v1/auth/logout", null, cookie(refreshCookie(refreshed)));
        assertThat(logout.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(logout.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
        var afterLogout = exchange(HttpMethod.POST, "/api/v1/auth/refresh", null, cookie(refreshCookie(refreshed)));
        assertThat(afterLogout.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void unverifiedUserIsBlockedFromVerifiedEndpointsUntilVerified() {
        String email = email();
        register(email);
        String code = lastCodeFor(email);

        var unverified = login(email, PASSWORD);
        assertThat(unverified.getStatusCode()).isEqualTo(HttpStatus.OK); // may log in and browse
        var blocked = exchange(HttpMethod.GET, "/api/test/verified-only", null, bearer(accessToken(unverified)));
        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(blocked.getBody()).containsEntry("code", "AUTH_EMAIL_NOT_VERIFIED");

        var verified = post("/api/v1/auth/verify-email", Map.of("email", email, "code", code));
        var allowed = exchange(HttpMethod.GET, "/api/test/verified-only", null, bearer(accessToken(verified)));
        assertThat(allowed.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void protectedEndpointsRejectMissingOrForgedTokens() {
        var none = exchange(HttpMethod.GET, "/api/v1/me", null, new HttpHeaders());
        assertThat(none.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(none.getBody()).containsEntry("code", "UNAUTHORIZED");

        var forged = exchange(HttpMethod.GET, "/api/v1/me", null, bearer("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ4In0.bad"));
        assertThat(forged.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(forged.getBody()).containsEntry("code", "UNAUTHORIZED");
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameError() {
        String email = email();
        registerAndVerify(email);
        var wrong = login(email, "not-the-password");
        var unknown = login(email(), "not-the-password");
        assertThat(wrong.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(wrong.getBody()).containsEntry("code", "AUTH_INVALID_CREDENTIALS");
        assertThat(unknown.getBody()).isEqualTo(wrong.getBody());
    }

    @Test
    void passwordResetChangesPasswordAndSignsOutEverywhere() {
        String email = email();
        String oldRefresh = refreshCookie(registerAndVerify(email));

        assertThat(post("/api/v1/auth/forgot-password", Map.of("email", email)).getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        var reset = post("/api/v1/auth/reset-password",
                Map.of("email", email, "code", lastCodeFor(email), "newPassword", "brand-new-pass-2"));
        assertThat(reset.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(login(email, PASSWORD).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(login(email, "brand-new-pass-2").getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(exchange(HttpMethod.POST, "/api/v1/auth/refresh", null, cookie(oldRefresh)).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void longBanglaPasswordIsAValidationErrorNotACrash() {
        var res = post("/api/v1/auth/register", Map.of("name", "নাম", "email", email(),
                "password", "আমারপাসওয়ার্ড".repeat(3), "areaId", anyAreaId())); // > 72 UTF-8 bytes
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(res.getBody()).containsEntry("code", "VALIDATION_FAILED");
    }

    // ---- edge cases ----

    @Test
    void EC37_otpIsHashedAndLockedAfterFiveWrongAttempts() {
        String email = email();
        register(email);
        String code = lastCodeFor(email);
        String stored = jdbc.queryForObject(
                "SELECT code_hash FROM email_otps o JOIN users u ON u.id = o.user_id WHERE u.email = ?", String.class, email);
        assertThat(stored).isNotEqualTo(code).hasSize(64);

        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 1; i <= 4; i++) {
            assertThat(post("/api/v1/auth/verify-email", Map.of("email", email, "code", wrong)).getBody())
                    .containsEntry("code", "OTP_INVALID");
        }
        assertThat(post("/api/v1/auth/verify-email", Map.of("email", email, "code", wrong)).getBody())
                .containsEntry("code", "OTP_ATTEMPTS_EXCEEDED");
        // Even the right code is dead now.
        assertThat(post("/api/v1/auth/verify-email", Map.of("email", email, "code", code)).getBody())
                .containsEntry("code", "OTP_ATTEMPTS_EXCEEDED");
    }

    @Test
    void EC38_registerAnswersIdenticallyForExistingEmail() {
        String email = email();
        var first = post("/api/v1/auth/register",
                Map.of("name", "A", "email", email, "password", PASSWORD, "areaId", anyAreaId(), "locale", "en"));
        var second = post("/api/v1/auth/register",
                Map.of("name", "B", "email", email, "password", "other-password", "areaId", anyAreaId(), "locale", "en"));
        assertThat(second.getStatusCode()).isEqualTo(first.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(second.getBody()).isEqualTo(first.getBody());
        assertThat(lastMailTo(email).getSubject()).contains("already have an account");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, email)).isEqualTo(1);
    }

    @Test
    void EC38_forgotPasswordAnswersIdenticallyForUnknownEmail() {
        String known = email();
        registerAndVerify(known);
        var a = post("/api/v1/auth/forgot-password", Map.of("email", known));
        var b = post("/api/v1/auth/forgot-password", Map.of("email", email()));
        assertThat(a.getStatusCode()).isEqualTo(b.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(a.getBody()).isEqualTo(b.getBody());
        // Only the real account gets a mail; nothing is ever sent to the unknown address.
        org.mockito.Mockito.verify(mailSender, org.mockito.Mockito.never()).send(
                org.mockito.ArgumentMatchers.<org.springframework.mail.SimpleMailMessage>argThat(
                        m -> !m.getTo()[0].equalsIgnoreCase(known)));
    }

    @Test
    void EC37_parallelWrongGuessesCannotExceedFiveAttempts() throws Exception {
        String email = email();
        register(email);
        String code = lastCodeFor(email);
        String wrong = code.equals("000000") ? "111111" : "000000";
        var user = users.findByEmail(email).orElseThrow();

        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(16)) {
            var guesses = java.util.stream.IntStream.range(0, 30).mapToObj(i -> pool.submit(() -> {
                try {
                    otpService.verify(user, com.plantswap.auth.domain.OtpPurpose.VERIFY, wrong);
                } catch (com.plantswap.common.ApiException expected) {
                    // every guess is wrong
                }
            })).toList();
            for (var g : guesses) g.get();
        }

        assertThat(jdbc.queryForObject("SELECT attempts FROM email_otps WHERE user_id = ?", Integer.class, user.getId()))
                .isEqualTo(5);
        assertThat(post("/api/v1/auth/verify-email", Map.of("email", email, "code", code)).getBody())
                .containsEntry("code", "OTP_ATTEMPTS_EXCEEDED");
    }

    @Test
    void suspendedAccountsLoseAccessImmediately() {
        String email = email();
        var session = registerAndVerify(email);
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE email = ?", email);

        var me = exchange(HttpMethod.GET, "/api/v1/me", null, bearer(accessToken(session)));
        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(me.getBody()).containsEntry("code", "AUTH_ACCOUNT_SUSPENDED");
        assertThat(exchange(HttpMethod.POST, "/api/v1/auth/refresh", null, cookie(refreshCookie(session))).getBody())
                .containsEntry("code", "AUTH_ACCOUNT_SUSPENDED");
        assertThat(login(email, PASSWORD).getBody()).containsEntry("code", "AUTH_ACCOUNT_SUSPENDED");
    }

    @Test
    void EC39_reusingARotatedRefreshTokenRevokesTheWholeFamily() {
        var login = registerAndVerify(email());
        String first = refreshCookie(login);
        String second = refreshCookie(exchange(HttpMethod.POST, "/api/v1/auth/refresh", null, cookie(first)));

        var reuse = exchange(HttpMethod.POST, "/api/v1/auth/refresh", null, cookie(first));
        assertThat(reuse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(reuse.getBody()).containsEntry("code", "AUTH_REFRESH_REUSED");
        // The legitimate latest token died with the family → forced re-login.
        assertThat(exchange(HttpMethod.POST, "/api/v1/auth/refresh", null, cookie(second)).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void EC40_expiredOtpHasClearCodeAndResendInvalidatesPreviousCode() {
        String email = email();
        register(email);
        String first = lastCodeFor(email);
        jdbc.update("UPDATE email_otps SET expires_at = now() - interval '1 minute' "
                + "WHERE user_id = (SELECT id FROM users WHERE email = ?)", email);
        assertThat(post("/api/v1/auth/verify-email", Map.of("email", email, "code", first)).getBody())
                .containsEntry("code", "OTP_EXPIRED");

        assertThat(post("/api/v1/auth/resend-otp", Map.of("email", email)).getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        String second = lastCodeFor(email);
        assertThat(post("/api/v1/auth/resend-otp", Map.of("email", email)).getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        String third = lastCodeFor(email);

        // 1-in-a-million chance the two random codes collide; then this line would fail spuriously.
        assertThat(post("/api/v1/auth/verify-email", Map.of("email", email, "code", second)).getBody())
                .containsEntry("code", "OTP_INVALID");
        assertThat(post("/api/v1/auth/verify-email", Map.of("email", email, "code", third)).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void EC42_emailIsTrimmedAndCaseInsensitive() {
        String local = "Mixed-" + UUID.randomUUID();
        register("  " + local + "@Example.COM ");
        String code = lastCodeFor(local.toLowerCase() + "@example.com");
        assertThat(post("/api/v1/auth/verify-email", Map.of("email", local.toUpperCase() + "@EXAMPLE.com", "code", code))
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(login(local.toLowerCase() + "@example.com", PASSWORD).getStatusCode()).isEqualTo(HttpStatus.OK);

        register(local.toUpperCase() + "@example.com"); // same person, different case → no second account
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class,
                local.toLowerCase() + "@example.com")).isEqualTo(1);
    }

    @Test
    void EC28_banglaDigitOtpIsAccepted() {
        String email = email();
        register(email);
        StringBuilder bangla = new StringBuilder();
        for (char c : lastCodeFor(email).toCharArray()) bangla.append((char) ('০' + (c - '0')));
        assertThat(post("/api/v1/auth/verify-email", Map.of("email", email, "code", bangla.toString())).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void EC10_signupsAreRateLimitedPerIp() {
        for (int i = 0; i < 5; i++) register(email());
        var sixth = post("/api/v1/auth/register",
                Map.of("name", "X", "email", email(), "password", PASSWORD, "areaId", anyAreaId()));
        assertThat(sixth.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(sixth.getBody()).containsEntry("code", "RATE_LIMITED");
        assertThat(sixth.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isNotBlank();
    }

    @Test
    void EC16_authEndpointsAreLimitedTo10PerMinutePerIp() {
        String email = email();
        for (int i = 0; i < 10; i++) {
            assertThat(login(email, "wrong-password").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }
        var eleventh = login(email, "wrong-password");
        assertThat(eleventh.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        long retryAfter = Long.parseLong(eleventh.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
        assertThat(retryAfter).isBetween(1L, 60L);
    }

    @Test
    void EC16_otpResendIsLimitedTo3Per15Minutes() {
        String email = email();
        register(email);
        for (int i = 0; i < 3; i++) {
            assertThat(post("/api/v1/auth/resend-otp", Map.of("email", email)).getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        }
        var fourth = post("/api/v1/auth/resend-otp", Map.of("email", email));
        assertThat(fourth.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(Long.parseLong(fourth.getHeaders().getFirst(HttpHeaders.RETRY_AFTER))).isBetween(1L, 900L);
    }
}
