package com.plantswap.listing.dto;

import com.plantswap.area.dto.AreaDto;
import com.plantswap.area.dto.SpeciesDto;
import com.plantswap.listing.domain.ListingEnums.CareLevel;
import com.plantswap.listing.domain.ListingEnums.Size;
import com.plantswap.listing.domain.ListingEnums.Status;
import com.plantswap.listing.domain.ListingEnums.Type;
import java.time.Instant;
import java.util.UUID;

/** Compact listing for grids. {@code coverThumbUrl} is the thumbnail of the first photo, if any. */
public record ListingCard(
        UUID publicId,
        Type type,
        Status status,
        String title,
        String coverThumbUrl,
        AreaDto area,
        SpeciesDto species,
        String speciesText,
        Size size,
        CareLevel careLevel,
        Integer price,
        Integer deliveryCharge,
        Instant publishedAt) {}
