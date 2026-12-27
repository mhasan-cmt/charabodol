package com.plantswap.user.service;

import com.plantswap.area.domain.Area;
import com.plantswap.area.repository.AreaRepository;
import com.plantswap.common.ApiException;
import com.plantswap.common.image.ImageProcessor;
import com.plantswap.common.storage.StorageService;
import com.plantswap.user.domain.Role;
import com.plantswap.user.domain.User;
import com.plantswap.user.domain.UserStatus;
import com.plantswap.user.dto.MeResponse;
import com.plantswap.user.dto.PublicProfileResponse;
import com.plantswap.user.dto.UpdateMeRequest;
import com.plantswap.user.mapper.UserMapper;
import com.plantswap.user.repository.UserRepository;
import com.plantswap.common.ratelimit.RateLimiter;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional
public class UserService {

    static final int AVATAR_MAX_SIDE = 512;
    static final int AVATAR_UPLOADS_PER_HOUR = 10;

    private final UserRepository users;
    private final AreaRepository areas;
    private final UserMapper mapper;
    private final ImageProcessor images;
    private final StorageService storage;
    private final RateLimiter rateLimiter;
    private final JdbcTemplate jdbc;

    public UserService(UserRepository users, AreaRepository areas, UserMapper mapper, ImageProcessor images,
            StorageService storage, RateLimiter rateLimiter, JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.users = users;
        this.areas = areas;
        this.mapper = mapper;
        this.images = images;
        this.storage = storage;
        this.rateLimiter = rateLimiter;
    }

    @Transactional(readOnly = true)
    public MeResponse me(UUID publicId) {
        return mapper.toMe(current(publicId));
    }

    public MeResponse updateMe(UUID publicId, UpdateMeRequest req) {
        User user = current(publicId);
        if (req.displayName() != null) user.setDisplayName(req.displayName());
        if (req.bio() != null) user.setBio(req.bio().isEmpty() ? null : req.bio());
        if (req.phone() != null) user.setPhone(req.phone().isEmpty() ? null : req.phone());
        if (req.locale() != null) user.setLocale(req.locale());
        if (req.areaId() != null) {
            Area area = areas.findById(req.areaId()).filter(Area::isActive)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "AREA_INVALID"));
            user.setArea(area);
        }
        return mapper.toMe(user);
    }

    /** EC17/EC18: magic-byte check, re-encode to WebP (metadata stripped), then swap the stored key. */
    public MeResponse updateAvatar(UUID publicId, byte[] upload) {
        User user = current(publicId);
        rateLimiter.check("avatar:" + publicId, AVATAR_UPLOADS_PER_HOUR, Duration.ofHours(1));
        byte[] webp = images.toWebp(upload, AVATAR_MAX_SIDE);
        String key = "avatars/" + user.getPublicId() + "/" + UUID.randomUUID() + ".webp";
        storage.put(key, webp, "image/webp");
        String old = user.getAvatarKey();
        user.setAvatarKey(key);
        // Remove the previous object only after the new key is committed.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.deleteQuietly(old);
            }
        });
        return mapper.toMe(user);
    }

    @Transactional(readOnly = true)
    public PublicProfileResponse publicProfile(UUID publicId) {
        return users.findByPublicId(publicId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .map(u -> mapper.toPublic(u, stats(u.getId())))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
    }

    private PublicProfileResponse.Stats stats(long userId) {
        return jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM deals WHERE status = 'COMPLETED' AND type = 'SWAP' AND ? IN (owner_id, requester_id)),
                       (SELECT count(*) FROM deals WHERE status = 'COMPLETED' AND type = 'GIVEAWAY' AND ? IN (owner_id, requester_id)),
                       r.average, r.total
                FROM (SELECT avg(rating)::float8 AS average, count(*) AS total FROM reviews
                      WHERE reviewee_id = ? AND revealed_at IS NOT NULL) r""",
                (rs, i) -> new PublicProfileResponse.Stats(rs.getLong(1), rs.getLong(2), rs.getObject(3, Double.class), rs.getLong(4)),
                userId, userId, userId);
    }

    /** The caller's account: 401 if it vanished, 403 if suspended. Shared by features acting as the caller. */
    /** The caller, who must be an admin. The token's role can be stale; the database decides. */
    public User admin(UUID publicId) {
        User user = current(publicId);
        if (user.getRole() != Role.ADMIN) throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN");
        return user;
    }

    public User current(UUID publicId) {
        // A valid token for a vanished account is an auth problem, not a 404.
        User user = users.findByPublicId(publicId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED"));
        if (user.getStatus() == UserStatus.DELETED) throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_ACCOUNT_SUSPENDED"); // don't wait for token expiry
        }
        return user;
    }
}
