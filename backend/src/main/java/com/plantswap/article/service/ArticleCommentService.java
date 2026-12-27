package com.plantswap.article.service;

import com.plantswap.article.dto.ArticleDtos;
import com.plantswap.common.PageResponse;
import com.plantswap.common.ratelimit.RateLimiter;
import com.plantswap.common.storage.StorageService;
import com.plantswap.user.domain.User;
import com.plantswap.user.service.UserService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Comments on published articles. EC33: plain text only — stored as typed, rendered as text by the
 * client, never as HTML. Hidden comments disappear for everyone.
 */
@Service
@Transactional
public class ArticleCommentService {

    public static final int COMMENTS_PER_HOUR = 20; // EC16

    private static final String SELECT = """
            SELECT c.id, c.body, c.created_at, u.public_id, u.display_name, u.avatar_key
            FROM article_comments c JOIN users u ON u.id = c.author_id""";

    private final JdbcTemplate jdbc;
    private final UserService users;
    private final RateLimiter rateLimiter;
    private final StorageService storage;

    public ArticleCommentService(JdbcTemplate jdbc, UserService users, RateLimiter rateLimiter, StorageService storage) {
        this.jdbc = jdbc;
        this.users = users;
        this.rateLimiter = rateLimiter;
        this.storage = storage;
    }

    /** Oldest first, like a conversation. */
    @Transactional(readOnly = true)
    public PageResponse<ArticleDtos.Comment> list(UUID articleId, int page, int size) {
        long article = publishedArticle(articleId);
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        long total = jdbc.queryForObject(
                "SELECT count(*) FROM article_comments WHERE article_id = ? AND NOT hidden", Long.class, article);
        List<ArticleDtos.Comment> items = jdbc.query(
                SELECT + " WHERE c.article_id = ? AND NOT c.hidden ORDER BY c.created_at, c.id LIMIT ? OFFSET ?",
                this::row, article, pageSize, (long) pageNo * pageSize);
        return new PageResponse<>(items, pageNo, pageSize, total);
    }

    public ArticleDtos.Comment create(UUID userId, UUID articleId, ArticleDtos.CreateComment req) {
        User me = users.current(userId);
        long article = publishedArticle(articleId);
        rateLimiter.check("comment:" + userId, COMMENTS_PER_HOUR, Duration.ofHours(1));
        var key = new GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement("INSERT INTO article_comments (article_id, author_id, body) VALUES (?, ?, ?)",
                    new String[] {"id"});
            ps.setLong(1, article);
            ps.setLong(2, me.getId());
            ps.setString(3, req.body());
            return ps;
        }, key);
        return jdbc.queryForObject(SELECT + " WHERE c.id = ?", this::row, key.getKey().longValue());
    }

    private long publishedArticle(UUID articleId) {
        return jdbc.queryForList("SELECT id FROM articles WHERE public_id = ? AND status = 'PUBLISHED'", Long.class,
                articleId).stream().findFirst().orElseThrow(ArticleService::notFound);
    }

    private ArticleDtos.Comment row(ResultSet rs, int i) throws SQLException {
        var author = new ArticleDtos.Author(rs.getObject("public_id", UUID.class), rs.getString("display_name"),
                storage.publicUrl(rs.getString("avatar_key")));
        return new ArticleDtos.Comment(rs.getLong("id"), rs.getString("body"), author,
                rs.getTimestamp("created_at").toInstant());
    }
}
