package com.plantswap.article.controller;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * What the frontend's sitemap.xml lists: published articles and active listings, newest first.
 * ponytail: one capped list; split into sitemap index pages if either ever passes the cap.
 */
@RestController
@RequestMapping("/api/v1")
public class SitemapController {

    static final int MAX_ENTRIES = 5000;

    @Schema(name = "SitemapArticle")
    public record ArticleEntry(String slug, String language, Instant updatedAt) {}

    @Schema(name = "SitemapListing")
    public record ListingEntry(UUID publicId, Instant updatedAt) {}

    public record Sitemap(List<ArticleEntry> articles, List<ListingEntry> listings) {}

    private final JdbcTemplate jdbc;

    public SitemapController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/sitemap")
    public Sitemap sitemap() {
        List<ArticleEntry> articles = jdbc.query("""
                SELECT slug, language, updated_at FROM articles WHERE status = 'PUBLISHED'
                ORDER BY published_at DESC LIMIT ?""",
                (rs, i) -> new ArticleEntry(rs.getString(1), rs.getString(2), rs.getTimestamp(3).toInstant()),
                MAX_ENTRIES);
        List<ListingEntry> listings = jdbc.query("""
                SELECT public_id, updated_at FROM listings WHERE status = 'ACTIVE'
                ORDER BY published_at DESC LIMIT ?""",
                (rs, i) -> new ListingEntry(rs.getObject(1, UUID.class), rs.getTimestamp(2).toInstant()),
                MAX_ENTRIES);
        return new Sitemap(articles, listings);
    }
}
