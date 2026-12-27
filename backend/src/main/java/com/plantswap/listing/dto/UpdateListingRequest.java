package com.plantswap.listing.dto;

import com.plantswap.listing.domain.ListingEnums.CareLevel;
import com.plantswap.listing.domain.ListingEnums.Light;
import com.plantswap.listing.domain.ListingEnums.Size;
import static com.plantswap.listing.dto.CreateListingRequest.MAX_DELIVERY_CHARGE;
import static com.plantswap.listing.dto.CreateListingRequest.MAX_PRICE;

import java.util.List;

/**
 * PATCH semantics: null leaves a field unchanged. {@code ""} clears description, speciesText and
 * lookingFor; {@code speciesId = 0} clears the picked species. Type is fixed at creation.
 * {@code homeDelivery = false} turns delivery off; {@code true} needs {@code deliveryCharge}.
 */
public record UpdateListingRequest(
        @jakarta.validation.constraints.Size(min = 3, max = 100) String title,
        @jakarta.validation.constraints.Size(max = 2000) String description,
        Long speciesId,
        @jakarta.validation.constraints.Size(max = 100) String speciesText,
        Size size,
        Boolean potIncluded,
        CareLevel careLevel,
        Light light,
        Long areaId,
        @jakarta.validation.constraints.Size(max = 300) String lookingFor,
        Boolean openToOffers,
        @jakarta.validation.constraints.Size(max = 10) List<Long> wantedSpeciesIds,
        @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(MAX_PRICE) Integer price,
        Boolean homeDelivery,
        @jakarta.validation.constraints.Min(0) @jakarta.validation.constraints.Max(MAX_DELIVERY_CHARGE) Integer deliveryCharge) {

    public UpdateListingRequest {
        title = title == null ? null : title.trim();
        description = description == null ? null : description.trim();
        speciesText = speciesText == null ? null : speciesText.trim();
        lookingFor = lookingFor == null ? null : lookingFor.trim();
    }
}
