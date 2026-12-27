package com.plantswap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Base for integration tests: full app on a random port against real Postgres 16, Redis and MinIO
 * (Testcontainers). Mail is captured by a mock so tests can read OTP codes.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "app.jwt.secret=test-secret-test-secret-test-secret-0123456789",
            "app.cookie-secure=false",
            "app.mail-async=false",
            "app.deals.job-cron=-", // tests call DealJobs directly
            "app.uploads.cleanup-cron=-",
            "app.notifications.unread-mail-cron=-"
        })
@AutoConfigureTestRestTemplate
@Import(TestcontainersConfiguration.class)
public abstract class AbstractIntegrationTest {

    protected static final String PASSWORD = "correct-horse-1";
    private static final Pattern CODE = Pattern.compile("\\b(\\d{6})\\b");

    @Autowired
    protected TestRestTemplate http;

    @Autowired
    private StringRedisTemplate redis;

    @MockitoBean
    protected JavaMailSender mailSender;

    @BeforeEach
    void resetSharedState() {
        // Rate-limit counters are per IP and every test calls from 127.0.0.1.
        redis.getConnectionFactory().getConnection().serverCommands().flushAll();
        Mockito.clearInvocations(mailSender);
    }

    // ---- mail ----

    protected SimpleMailMessage lastMailTo(String email) {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        List<SimpleMailMessage> sent = captor.getAllValues().stream()
                .filter(m -> m.getTo() != null && m.getTo()[0].equalsIgnoreCase(email.trim()))
                .toList();
        assertThat(sent).as("mail to " + email).isNotEmpty();
        return sent.getLast();
    }

    protected String lastCodeFor(String email) {
        Matcher m = CODE.matcher(lastMailTo(email).getText());
        assertThat(m.find()).as("OTP in mail body").isTrue();
        return m.group(1);
    }

    // ---- http helpers ----

    protected ResponseEntity<Map> post(String path, Object body) {
        return exchange(HttpMethod.POST, path, body, new HttpHeaders());
    }

    protected ResponseEntity<Map> exchange(HttpMethod method, String path, Object body, HttpHeaders headers) {
        if (body != null && headers.getContentType() == null) headers.setContentType(MediaType.APPLICATION_JSON);
        return http.exchange(path, method, new HttpEntity<>(body, headers), Map.class);
    }

    protected static HttpHeaders bearer(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        return h;
    }

    protected static HttpHeaders cookie(String refreshCookie) {
        HttpHeaders h = new HttpHeaders();
        h.add(HttpHeaders.COOKIE, "refresh_token=" + refreshCookie);
        return h;
    }

    /** Value of the refresh_token cookie set by a response. */
    protected static String refreshCookie(ResponseEntity<?> res) {
        return res.getHeaders().get(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("refresh_token="))
                .map(c -> c.substring("refresh_token=".length(), c.indexOf(';')))
                .findFirst().orElseThrow();
    }

    protected static Long anyAreaId() {
        return 1L;
    }

    /** Registers and verifies; returns the verify response (access token + refresh cookie). */
    protected ResponseEntity<Map> registerAndVerify(String email) {
        register(email);
        var res = post("/api/v1/auth/verify-email", Map.of("email", email, "code", lastCodeFor(email)));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        return res;
    }

    protected ResponseEntity<Map> register(String email) {
        var res = post("/api/v1/auth/register",
                Map.of("name", "Test User", "email", email, "password", PASSWORD, "areaId", anyAreaId(), "locale", "en"));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        return res;
    }

    protected ResponseEntity<Map> login(String email, String password) {
        return post("/api/v1/auth/login", Map.of("email", email, "password", password));
    }

    protected static String accessToken(ResponseEntity<Map> res) {
        return (String) res.getBody().get("accessToken");
    }
}
