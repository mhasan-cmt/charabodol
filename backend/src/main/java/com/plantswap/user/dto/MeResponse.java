package com.plantswap.user.dto;

import com.plantswap.area.dto.AreaDto;
import java.time.Instant;
import java.util.UUID;

/** Own account — includes private fields (email, phone). Never returned for other users. */
public record MeResponse(
        UUID publicId,
        String email,
        String displayName,
        String avatarUrl,
        String bio,
        AreaDto area,
        String phone,
        String locale,
        String role,
        boolean emailVerified,
        Instant createdAt) {}
