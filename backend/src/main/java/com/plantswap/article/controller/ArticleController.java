package com.plantswap.article.controller;

import com.plantswap.article.dto.ArticleDtos;
import com.plantswap.article.repository.ArticleSearch;
import com.plantswap.article.service.ArticleCommentService;
import com.plantswap.article.service.ArticleService;
import com.plantswap.auth.security.RequiresVerifiedEmail;
import com.plantswap.common.ApiException;
import com.plantswap.common.Normalize;
import com.plantswap.common.PageResponse;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class ArticleController {

    public enum Lang { bn, en }

    static final int MAX_QUERY = 100; // public, unauthenticated search: keep each query cheap

    private final ArticleService articles;
    private final ArticleCommentService comments;

    public ArticleController(ArticleService articles, ArticleCommentService comments) {
        this.articles = articles;
        this.comments = comments;
    }

    /** Published articles, newest first. {@code category} and {@code tag} are slugs. */
    @GetMapping("/articles")
    public PageResponse<ArticleDtos.Card> browse(
            @RequestParam(required = false) Lang lang,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (q != null && q.length() > MAX_QUERY) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        var criteria = new ArticleSearch.Criteria(lang == null ? null : lang.name(), Normalize.text(category),
                Normalize.text(tag), Normalize.text(q));
        return articles.browse(criteria, page, size);
    }

    /** A published article; an old slug answers 301 to the current one (EC29). */
    @GetMapping("/articles/{slug}")
    @ApiResponse(responseCode = "200", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "301", description = "moved to a new slug", content = @Content)
    public ResponseEntity<ArticleDtos.Detail> get(@PathVariable String slug) {
        return articles.published(slug).map(ResponseEntity::ok).orElseGet(() -> {
            String current = articles.redirectFor(slug)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
            URI location = URI.create("/api/v1/articles/" + URLEncoder.encode(current, StandardCharsets.UTF_8));
            return ResponseEntity.status(HttpStatus.MOVED_PERMANENTLY).location(location).build();
        });
    }

    @GetMapping("/me/articles")
    public PageResponse<ArticleDtos.Card> mine(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return articles.mine(user(jwt), page, size);
    }

    /** The author's own article in any status, with the editor JSON. */
    @GetMapping("/me/articles/{id}")
    public ArticleDtos.Detail mineOne(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return articles.mineOne(user(jwt), id);
    }

    @PostMapping("/articles")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresVerifiedEmail
    public ArticleDtos.Detail create(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ArticleDtos.Create req) {
        return articles.create(user(jwt), req);
    }

    @PatchMapping("/articles/{id}")
    @RequiresVerifiedEmail
    public ArticleDtos.Detail update(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id, @Valid @RequestBody ArticleDtos.Update req) {
        return articles.update(user(jwt), id, req);
    }

    @PostMapping("/articles/{id}/submit")
    @RequiresVerifiedEmail
    public ArticleDtos.Detail submit(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return articles.submit(user(jwt), id);
    }

    @PostMapping("/articles/{id}/withdraw")
    @RequiresVerifiedEmail
    public ArticleDtos.Detail withdraw(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return articles.withdraw(user(jwt), id);
    }

    @PostMapping("/articles/{id}/unpublish")
    @RequiresVerifiedEmail
    public ArticleDtos.Detail unpublish(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return articles.unpublish(user(jwt), id);
    }

    @PostMapping(path = "/articles/{id}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresVerifiedEmail
    public ArticleDtos.Detail cover(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestPart("file") MultipartFile file) throws IOException {
        return articles.setCover(user(jwt), id, file.getBytes());
    }

    @GetMapping("/articles/{id}/comments")
    public PageResponse<ArticleDtos.Comment> comments(@PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return comments.list(id, page, size);
    }

    @PostMapping("/articles/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresVerifiedEmail
    public ArticleDtos.Comment comment(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id, @Valid @RequestBody ArticleDtos.CreateComment req) {
        return comments.create(user(jwt), id, req);
    }

    private static UUID user(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
