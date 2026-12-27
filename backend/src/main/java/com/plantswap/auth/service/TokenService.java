package com.plantswap.auth.service;

import com.plantswap.auth.domain.RefreshToken;
import com.plantswap.auth.repository.RefreshTokenRepository;
import com.plantswap.common.ApiException;
import com.plantswap.common.Hashing;
import com.plantswap.common.config.AppProperties;
import com.plantswap.user.domain.User;
import com.plantswap.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Access JWT (15 min, HS256) + opaque refresh token (30 days, stored hashed, rotated on every use).
 * EC39: presenting an already-rotated refresh token revokes its whole family.
 * ponytail: two tabs refreshing with the same cookie at the same moment count as reuse and log out;
 * add a few-seconds grace window if that shows up in practice.
 */
@Service
@Transactional(noRollbackFor = ApiException.class) // family revocation must commit even though we throw
public class TokenService {

    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_EMAIL_VERIFIED = "ev";
    private static final int USER_AGENT_MAX = 255;

    public record Tokens(String accessToken, long expiresIn, String refreshToken) {}

    private final JwtEncoder jwtEncoder;
    private final RefreshTokenRepository refreshTokens;
    private final UserRepository users;
    private final AppProperties.Jwt props;
    private final SecureRandom random = new SecureRandom();

    public TokenService(JwtEncoder jwtEncoder, RefreshTokenRepository refreshTokens, UserRepository users, AppProperties app) {
        this.jwtEncoder = jwtEncoder;
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.props = app.jwt();
    }

    public Tokens issue(User user, String userAgent) {
        return create(user, UUID.randomUUID(), userAgent);
    }

    public Tokens rotate(String rawRefresh, String userAgent) {
        if (rawRefresh == null || rawRefresh.isBlank()) throw invalid();
        RefreshToken token = refreshTokens.findByTokenHash(Hashing.sha256Hex(rawRefresh)).orElseThrow(this::invalid);
        Instant now = Instant.now();
        if (token.getRevokedAt() != null || refreshTokens.revokeIfActive(token.getId(), now) == 0) {
            refreshTokens.revokeFamily(token.getFamilyId(), now);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REFRESH_REUSED");
        }
        if (now.isAfter(token.getExpiresAt())) throw invalid();
        User user = users.findById(token.getUserId()).orElseThrow(this::invalid);
        AuthService.assertActive(user);
        return create(user, token.getFamilyId(), userAgent);
    }

    public void revokeFamilyOf(String rawRefresh) {
        if (rawRefresh == null || rawRefresh.isBlank()) return;
        refreshTokens.findByTokenHash(Hashing.sha256Hex(rawRefresh))
                .ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId(), Instant.now()));
    }

    public void revokeAll(User user) {
        refreshTokens.revokeAllForUser(user.getId(), Instant.now());
    }

    private Tokens create(User user, UUID familyId, String userAgent) {
        Instant now = Instant.now();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String ua = userAgent == null ? null : userAgent.substring(0, Math.min(userAgent.length(), USER_AGENT_MAX));
        refreshTokens.save(new RefreshToken(user.getId(), familyId, Hashing.sha256Hex(raw), now.plus(props.refreshTtl()), ua));
        return new Tokens(accessToken(user, now), props.accessTtl().toSeconds(), raw);
    }

    private String accessToken(User user, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getPublicId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.accessTtl()))
                .claim(CLAIM_ROLE, user.getRole().name())
                .claim(CLAIM_EMAIL_VERIFIED, user.isEmailVerified())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "AUTH_REFRESH_INVALID");
    }
}
