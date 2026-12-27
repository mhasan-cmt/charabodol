package com.plantswap.auth.service;

import com.plantswap.auth.domain.EmailOtp;
import com.plantswap.auth.domain.OtpPurpose;
import com.plantswap.auth.repository.EmailOtpRepository;
import com.plantswap.common.ApiException;
import com.plantswap.common.Hashing;
import com.plantswap.user.domain.User;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** EC37/EC40: 6-digit codes, hashed, 10-minute expiry, 5 attempts, a new code voids older ones. */
@Service
@Transactional(noRollbackFor = ApiException.class) // failed attempts must be persisted
public class OtpService {

    static final Duration TTL = Duration.ofMinutes(10);
    static final int MAX_ATTEMPTS = 5;

    private final EmailOtpRepository otps;
    private final SecureRandom random = new SecureRandom();

    public OtpService(EmailOtpRepository otps) {
        this.otps = otps;
    }

    /** @return the clear code, for the email only — never logged or stored. */
    public String issue(User user, OtpPurpose purpose) {
        Instant now = Instant.now();
        otps.invalidateAll(user.getId(), purpose, now);
        String code = "%06d".formatted(random.nextInt(1_000_000));
        otps.save(new EmailOtp(user.getId(), hash(user, purpose, code), purpose, now.plus(TTL)));
        return code;
    }

    public void verify(User user, OtpPurpose purpose, String code) {
        EmailOtp otp = otps.findFirstByUserIdAndPurposeAndUsedAtIsNullOrderByIdDesc(user.getId(), purpose)
                .orElseThrow(() -> error("OTP_INVALID"));
        Instant now = Instant.now();
        if (now.isAfter(otp.getExpiresAt())) throw error("OTP_EXPIRED");
        // Atomic "claim an attempt" before comparing: parallel guesses can't all read attempts=0 (EC37).
        if (otps.claimAttempt(otp.getId(), MAX_ATTEMPTS) == 0) throw error("OTP_ATTEMPTS_EXCEEDED");
        if (!Hashing.matches(otp.getCodeHash(), hash(user, purpose, code))) {
            throw error(otp.getAttempts() + 1 >= MAX_ATTEMPTS ? "OTP_ATTEMPTS_EXCEEDED" : "OTP_INVALID");
        }
        // Atomic single use: two parallel correct submissions can't both succeed.
        if (otps.markUsed(otp.getId(), now) == 0) throw error("OTP_INVALID");
    }

    private static String hash(User user, OtpPurpose purpose, String code) {
        return Hashing.sha256Hex(user.getPublicId() + ":" + purpose + ":" + code);
    }

    private static ApiException error(String code) {
        return new ApiException(HttpStatus.BAD_REQUEST, code);
    }
}
