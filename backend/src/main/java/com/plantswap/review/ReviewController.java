package com.plantswap.review;

import com.plantswap.auth.security.RequiresVerifiedEmail;
import com.plantswap.common.PageResponse;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ReviewController {

    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @PostMapping("/deals/{id}/review")
    @RequiresVerifiedEmail
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewService.DealReviews create(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id, @Valid @RequestBody ReviewService.Create req) {
        return reviews.create(UUID.fromString(jwt.getSubject()), id, req);
    }

    /** Participants only: my review, theirs once revealed (EC13), and whether I can still rate. */
    @GetMapping("/deals/{id}/reviews")
    public ReviewService.DealReviews forDeal(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return reviews.forDeal(UUID.fromString(jwt.getSubject()), id);
    }

    @GetMapping("/users/{publicId}/reviews")
    public PageResponse<ReviewService.ReviewDto> forUser(@PathVariable UUID publicId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return reviews.forUser(publicId, page, size);
    }
}
