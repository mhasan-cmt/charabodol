package com.plantswap.article.repository;

import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Blog index over PUBLISHED articles: language, category slug, tag slug and text search (the 'simple'
 * tsvector on title + excerpt, or a title substring for partial Bangla words). Returns ordered ids.
 */
@Repository
public class ArticleSearch {

    public record Criteria(String language, String category, String tag, String q) {}

    public record Result(List<Long> ids, long total) {}

    private final NamedParameterJdbcTemplate jdbc;

    public ArticleSearch(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Result search(Criteria c, int page, int size) {
        var p = new MapSqlParameterSource();
        StringBuilder sql = new StringBuilder("FROM articles a WHERE a.status = 'PUBLISHED'");
        if (c.language() != null) {
            sql.append(" AND a.language = :lang");
            p.addValue("lang", c.language());
        }
        if (c.category() != null) {
            sql.append(" AND a.category_id = (SELECT id FROM article_categories WHERE slug = :category)");
            p.addValue("category", c.category());
        }
        if (c.tag() != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM article_tags at JOIN tags t ON t.id = at.tag_id"
                    + " WHERE at.article_id = a.id AND t.slug = :tag)");
            p.addValue("tag", c.tag());
        }
        if (c.q() != null) {
            sql.append(" AND (a.search_vector @@ plainto_tsquery('simple', :q) OR a.title ILIKE :like)");
            p.addValue("q", c.q()).addValue("like", "%" + escapeLike(c.q()) + "%");
        }
        long total = jdbc.queryForObject("SELECT count(*) " + sql, p, Long.class);
        if (total == 0) return new Result(List.of(), 0);
        p.addValue("limit", size).addValue("offset", (long) page * size);
        List<Long> ids = jdbc.queryForList(
                "SELECT a.id " + sql + " ORDER BY a.published_at DESC, a.id DESC LIMIT :limit OFFSET :offset", p, Long.class);
        return new Result(ids, total);
    }

    /** ILIKE treats % and _ as wildcards; the default escape character is backslash. */
    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
