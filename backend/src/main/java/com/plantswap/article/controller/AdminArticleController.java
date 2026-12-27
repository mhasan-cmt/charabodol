package com.plantswap.article.controller;

import com.plantswap.article.domain.ArticleStatus;
import com.plantswap.article.dto.ArticleDtos;
import com.plantswap.article.service.ArticleReviewService;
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

/** Article review (STATE_MACHINES §3) and comment moderation. The admin UI arrives in M8. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminArticleController {

    private final ArticleReviewService reviews;

    public AdminArticleController(ArticleReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/articles")
    public PageResponse<ArticleDtos.Detail> queue(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "PENDING_REVIEW") ArticleStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return reviews.queue(user(jwt), status, page, size);
    }

    @PostMapping("/articles/{id}/approve")
    public ArticleDtos.Detail approve(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id, @Valid @RequestBody ArticleDtos.Review req) {
        return reviews.approve(user(jwt), id, req);
    }

    @PostMapping("/articles/{id}/reject")
    public ArticleDtos.Detail reject(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id, @Valid @RequestBody ArticleDtos.Review req) {
        return reviews.reject(user(jwt), id, req);
    }

    @PostMapping("/articles/{id}/unpublish")
    public ArticleDtos.Detail unpublish(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return reviews.unpublish(user(jwt), id);
    }

    @PostMapping("/articles/{id}/publish")
    public ArticleDtos.Detail republish(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return reviews.republish(user(jwt), id);
    }

    @PostMapping("/comments/{id}/hide")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hideComment(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        reviews.hideComment(user(jwt), id);
    }

    private static UUID user(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
