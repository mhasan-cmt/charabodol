package com.plantswap.user.dto;

import com.plantswap.area.dto.AreaDto;
import java.time.Instant;
import java.util.UUID;

/** Safe for anyone: no email, no phone. */
public record PublicProfileResponse(
        UUID publicId,
        String displayName,
        String avatarUrl,
        String bio,
        AreaDto area,
        Instant memberSince,
        Stats stats) {

    /** Completed deals on either side; rating over revealed reviews only (EC13). {@code averageRating} null = none yet. */
    public record Stats(long completedSwaps, long completedGiveaways, Double averageRating, long ratingCount) {}
}
