package com.plantswap.listing.dto;

import com.plantswap.area.dto.AreaDto;
import com.plantswap.area.dto.SpeciesDto;
import com.plantswap.listing.domain.ListingEnums.CareLevel;
import com.plantswap.listing.domain.ListingEnums.Light;
import com.plantswap.listing.domain.ListingEnums.Size;
import com.plantswap.listing.domain.ListingEnums.Status;
import com.plantswap.listing.domain.ListingEnums.Type;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Full listing. {@code price} is set on SELL listings; {@code deliveryCharge == null} means no home delivery.
 * {@code warnings} (EC12/EC15 codes such as PRICE_MENTIONED, CONTACT_INFO) is only
 * filled for the owner; everyone else gets an empty list.
 */
public record ListingDetail(
        UUID publicId,
        Type type,
        Status status,
        String title,
        String description,
        SpeciesDto species,
        String speciesText,
        Size size,
        boolean potIncluded,
        CareLevel careLevel,
        Light light,
        AreaDto area,
        String lookingFor,
        boolean openToOffers,
        Integer price,
        Integer deliveryCharge,
        List<SpeciesDto> wantedSpecies,
        List<Image> images,
        Owner owner,
        long viewCount,
        Instant publishedAt,
        Instant createdAt,
        Instant updatedAt,
        List<String> warnings) {

    @Schema(name = "ListingImage")
    public record Image(Long id, String url, String thumbUrl, int width, int height, int position) {}

    @Schema(name = "ListingOwner")
    public record Owner(UUID publicId, String displayName, String avatarUrl, AreaDto area) {}

    public ListingDetail withWarnings(List<String> codes) {
        return new ListingDetail(publicId, type, status, title, description, species, speciesText, size, potIncluded,
                careLevel, light, area, lookingFor, openToOffers, price, deliveryCharge, wantedSpecies, images, owner, viewCount,
                publishedAt, createdAt, updatedAt, List.copyOf(codes));
    }
}
