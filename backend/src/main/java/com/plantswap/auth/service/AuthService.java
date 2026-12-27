package com.plantswap.auth.service;

import com.plantswap.area.domain.Area;
import com.plantswap.area.repository.AreaRepository;
import com.plantswap.auth.domain.OtpPurpose;
import com.plantswap.auth.dto.LoginRequest;
import com.plantswap.auth.dto.RegisterRequest;
import com.plantswap.auth.dto.ResetPasswordRequest;
import com.plantswap.auth.dto.VerifyEmailRequest;
import com.plantswap.auth.service.TokenService.Tokens;
import com.plantswap.common.ApiException;
import com.plantswap.common.config.AppProperties;
import com.plantswap.common.ratelimit.RateLimiter;
import com.plantswap.user.domain.User;
import com.plantswap.user.domain.UserStatus;
import com.plantswap.user.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Account lifecycle. EC38: register / resend / forgot-password answer identically whether or not the
 * email exists — the difference only shows up in the recipient's inbox (mail is sent asynchronously
 * after commit, so response timing doesn't reveal it either).
 */
@Service
@Transactional(noRollbackFor = ApiException.class) // OTP attempt counts + token revocations must commit
public class AuthService {

    private static final Duration OTP_WINDOW = Duration.ofMinutes(15);
    private static final int OTP_SENDS_PER_EMAIL_PER_HOUR = 10;
    private static final int CODE_CHECKS_PER_EMAIL = 10;
    private static final int LOGINS_PER_EMAIL = 20;
    private static final int SIGNUP_MAILS_PER_EMAIL_PER_DAY = 3;

    private final UserRepository users;
    private final AreaRepository areas;
    private final PasswordEncoder passwordEncoder;
    private final OtpService otp;
    private final TokenService tokens;
    private final AuthMailer mailer;
    private final RateLimiter rateLimiter;
    private final AppProperties.RateLimit limits;
    private final String dummyHash;

    public AuthService(UserRepository users, AreaRepository areas, PasswordEncoder passwordEncoder, OtpService otp,
            TokenService tokens, AuthMailer mailer, RateLimiter rateLimiter, AppProperties app) {
        this.users = users;
        this.areas = areas;
        this.passwordEncoder = passwordEncoder;
        this.otp = otp;
        this.tokens = tokens;
        this.mailer = mailer;
        this.rateLimiter = rateLimiter;
        this.limits = app.rateLimit();
        this.dummyHash = passwordEncoder.encode("timing-equaliser-not-a-password");
    }

    public void register(RegisterRequest req, String ip) {
        rateLimiter.check("signup:" + ip, limits.signupsPerDay(), Duration.ofDays(1)); // EC10
        // Repeat sign-ups mail the victim each time — cap per address so register can't be an inbox bomb.
        rateLimiter.check("signup-mail:" + req.email(), SIGNUP_MAILS_PER_EMAIL_PER_DAY, Duration.ofDays(1));
        Area area = areas.findById(req.areaId()).filter(Area::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "AREA_INVALID"));
        String hash = passwordEncoder.encode(req.password()); // both branches pay the bcrypt cost (EC38 timing)
        Optional<User> existing = users.findByEmail(req.email());
        if (existing.isPresent()) {
            mailer.sendAlreadyRegistered(existing.get());
            return;
        }
        User user = users.save(new User(req.email(), hash, req.name(), area, req.locale(), ip));
        mailer.sendOtp(user, OtpPurpose.VERIFY, otp.issue(user, OtpPurpose.VERIFY));
    }

    public Tokens verifyEmail(VerifyEmailRequest req, String userAgent) {
        throttleCodeChecks(req.email());
        User user = users.findByEmail(req.email()).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "OTP_INVALID"));
        otp.verify(user, OtpPurpose.VERIFY, req.code());
        assertActive(user);
        user.markEmailVerified(Instant.now());
        return tokens.issue(user, userAgent); // verified → logged in, token carries ev=true
    }

    public void resendVerification(String email, String ip) {
        throttleOtpSends(email, ip);
        users.findByEmail(email).filter(u -> !u.isEmailVerified())
                .ifPresent(u -> mailer.sendOtp(u, OtpPurpose.VERIFY, otp.issue(u, OtpPurpose.VERIFY)));
    }

    public Tokens login(LoginRequest req, String userAgent) {
        // Per account as well as per IP: stops slow credential stuffing of one email from many IPs.
        rateLimiter.check("login:" + req.email(), LOGINS_PER_EMAIL, OTP_WINDOW);
        Optional<User> user = users.findByEmail(req.email());
        boolean passwordOk = passwordEncoder.matches(req.password(), user.map(User::getPasswordHash).orElse(dummyHash));
        if (user.isEmpty() || !passwordOk) throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_INVALID_CREDENTIALS");
        assertActive(user.get());
        // Unverified users may log in (browse, edit profile); ✅ endpoints reject them via the `ev` claim.
        return tokens.issue(user.get(), userAgent);
    }

    public Tokens refresh(String rawRefresh, String userAgent) {
        return tokens.rotate(rawRefresh, userAgent);
    }

    public void logout(String rawRefresh) {
        tokens.revokeFamilyOf(rawRefresh);
    }

    public void forgotPassword(String email, String ip) {
        throttleOtpSends(email, ip);
        users.findByEmail(email).ifPresent(u -> mailer.sendOtp(u, OtpPurpose.RESET, otp.issue(u, OtpPurpose.RESET)));
    }

    public void resetPassword(ResetPasswordRequest req) {
        throttleCodeChecks(req.email());
        User user = users.findByEmail(req.email()).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "OTP_INVALID"));
        otp.verify(user, OtpPurpose.RESET, req.code());
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.markEmailVerified(Instant.now()); // the code proved inbox ownership
        tokens.revokeAll(user); // sign out every device
    }

    static void assertActive(User user) {
        if (user.getStatus() == UserStatus.DELETED) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_INVALID_CREDENTIALS");
        }
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_ACCOUNT_SUSPENDED");
        }
    }

    /**
     * EC16: 3 codes per 15 minutes per email *and IP* (so a stranger can't use up a victim's resends),
     * plus a looser per-email cap so rotating IPs can't flood one inbox.
     */
    private void throttleOtpSends(String email, String ip) {
        rateLimiter.check("otp:" + email + ":" + ip, limits.otpPer15Minutes(), OTP_WINDOW);
        rateLimiter.check("otp:" + email, OTP_SENDS_PER_EMAIL_PER_HOUR, Duration.ofHours(1));
    }

    /** Bounds guessing across codes too: each code allows 5 tries, but resends mint new codes. */
    private void throttleCodeChecks(String email) {
        rateLimiter.check("otp-check:" + email, CODE_CHECKS_PER_EMAIL, OTP_WINDOW);
    }
}
