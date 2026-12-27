package com.plantswap.listing.dto;

import com.plantswap.listing.domain.ListingEnums.CareLevel;
import com.plantswap.listing.domain.ListingEnums.Light;
import com.plantswap.listing.domain.ListingEnums.Size;
import com.plantswap.listing.domain.ListingEnums.Type;
import com.plantswap.common.Normalize;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Creates a DRAFT. {@code areaId} defaults to the owner's area. Species: pick one or type it.
 * SELL needs {@code price}; {@code homeDelivery = true} needs {@code deliveryCharge} (0 = free delivery).
 */
public record CreateListingRequest(
        @NotNull Type type,
        @NotNull @jakarta.validation.constraints.Size(min = 3, max = 100) String title,
        @jakarta.validation.constraints.Size(max = 2000) String description,
        Long speciesId,
        @jakarta.validation.constraints.Size(max = 100) String speciesText,
        @NotNull Size size,
        Boolean potIncluded,
        @NotNull CareLevel careLevel,
        @NotNull Light light,
        Long areaId,
        @jakarta.validation.constraints.Size(max = 300) String lookingFor,
        Boolean openToOffers,
        @jakarta.validation.constraints.Size(max = 10) List<Long> wantedSpeciesIds,
        @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(MAX_PRICE) Integer price,
        Boolean homeDelivery,
        @jakarta.validation.constraints.Min(0) @jakarta.validation.constraints.Max(MAX_DELIVERY_CHARGE) Integer deliveryCharge) {

    public static final int MAX_PRICE = 1_000_000;
    public static final int MAX_DELIVERY_CHARGE = 10_000;

    public CreateListingRequest {
        title = Normalize.text(title);
        description = Normalize.text(description);
        speciesText = Normalize.text(speciesText);
        lookingFor = Normalize.text(lookingFor);
        potIncluded = Boolean.TRUE.equals(potIncluded);
        openToOffers = Boolean.TRUE.equals(openToOffers);
    }
}
