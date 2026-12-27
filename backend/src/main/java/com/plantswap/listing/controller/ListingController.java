package com.plantswap.listing.controller;

import com.plantswap.auth.security.RequiresVerifiedEmail;
import com.plantswap.common.Normalize;
import com.plantswap.common.PageResponse;
import com.plantswap.listing.domain.ListingEnums.CareLevel;
import com.plantswap.listing.domain.ListingEnums.Size;
import com.plantswap.listing.domain.ListingEnums.Status;
import com.plantswap.listing.domain.ListingEnums.Type;
import com.plantswap.listing.dto.CreateListingRequest;
import com.plantswap.listing.dto.ImageOrderRequest;
import com.plantswap.listing.dto.ListingCard;
import com.plantswap.listing.dto.ListingDetail;
import com.plantswap.listing.dto.UpdateListingRequest;
import com.plantswap.listing.repository.ListingSearch;
import com.plantswap.listing.service.ListingImageService;
import com.plantswap.listing.service.ListingService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class ListingController {

    public enum Sort { newest, near }

    private final ListingService listings;
    private final ListingImageService images;

    public ListingController(ListingService listings, ListingImageService images) {
        this.listings = listings;
        this.images = images;
    }

    /** ACTIVE listings. {@code sort=near} orders by {@code fromAreaId}: same area, then neighbours, then the rest. */
    @GetMapping("/listings")
    public PageResponse<ListingCard> browse(
            @RequestParam(required = false) Type type,
            @RequestParam(required = false) Long areaId,
            @RequestParam(required = false) Long speciesId,
            @RequestParam(required = false) Size plantSize,
            @RequestParam(required = false) CareLevel careLevel,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "newest") Sort sort,
            @RequestParam(required = false) Long fromAreaId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        Long viewer = jwt == null ? null : listings.internalUserId(UUID.fromString(jwt.getSubject()));
        var criteria = new ListingSearch.Criteria(type, areaId, speciesId, plantSize, careLevel,
                Normalize.text(q), sort == Sort.near, fromAreaId, null, viewer);
        return listings.browse(criteria, page, size);
    }

    @GetMapping("/listings/{id}")
    public ListingDetail get(@PathVariable UUID id, @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return listings.get(id, jwt == null ? null : UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/users/{publicId}/listings")
    public PageResponse<ListingCard> byUser(@PathVariable UUID publicId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return listings.byUser(publicId, page, size);
    }

    @GetMapping("/me/listings")
    public PageResponse<ListingCard> mine(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return listings.mine(user(jwt), status, page, size);
    }

    @PostMapping("/listings")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresVerifiedEmail
    public ListingDetail create(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateListingRequest req) {
        return listings.create(user(jwt), req);
    }

    @PatchMapping("/listings/{id}")
    @RequiresVerifiedEmail
    public ListingDetail update(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody UpdateListingRequest req) {
        return listings.update(user(jwt), id, req);
    }

    @PostMapping("/listings/{id}/publish")
    @RequiresVerifiedEmail
    public ListingDetail publish(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return listings.publish(user(jwt), id);
    }

    @PostMapping("/listings/{id}/archive")
    @RequiresVerifiedEmail
    public ListingDetail archive(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return listings.archive(user(jwt), id);
    }

    @PostMapping(path = "/listings/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresVerifiedEmail
    public ListingDetail addImage(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestPart("file") MultipartFile file) throws IOException {
        return images.add(user(jwt), id, file.getBytes());
    }

    @DeleteMapping("/listings/{id}/images/{imageId}")
    @RequiresVerifiedEmail
    public ListingDetail deleteImage(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @PathVariable long imageId) {
        return images.delete(user(jwt), id, imageId);
    }

    @PutMapping("/listings/{id}/images/order")
    @RequiresVerifiedEmail
    public ListingDetail reorderImages(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody ImageOrderRequest req) {
        return images.reorder(user(jwt), id, req.imageIds());
    }

    private static UUID user(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
