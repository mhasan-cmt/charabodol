package com.plantswap.article.service;

import com.plantswap.article.domain.Article;
import com.plantswap.article.domain.ArticleStatus;
import com.plantswap.article.dto.ArticleDtos;
import com.plantswap.article.mapper.ArticleMapper;
import com.plantswap.article.repository.ArticleRepository;
import com.plantswap.article.service.ArticleStateService.Actor;
import com.plantswap.common.ApiException;
import com.plantswap.common.PageResponse;
import com.plantswap.notification.service.NotificationService;
import com.plantswap.user.domain.User;
import com.plantswap.user.service.UserService;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin side of STATE_MACHINES §3: the review queue, approve/reject (EC34, EC35), unpublish, comment hiding. */
@Service
@Transactional
public class ArticleReviewService {

    private final ArticleRepository articles;
    private final ArticleStateService state;
    private final ArticleMapper mapper;
    private final UserService users;
    private final NotificationService notifications;
    private final JdbcTemplate jdbc;
    private final boolean singleAdmin;

    public ArticleReviewService(ArticleRepository articles, ArticleStateService state, ArticleMapper mapper,
            UserService users, NotificationService notifications, JdbcTemplate jdbc,
            @Value("${app.blog.single-admin:true}") boolean singleAdmin) {
        this.articles = articles;
        this.state = state;
        this.mapper = mapper;
        this.users = users;
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.singleAdmin = singleAdmin;
    }

    /** Oldest first, so nobody waits longest. Admins see the full article, version included. */
    @Transactional(readOnly = true)
    public PageResponse<ArticleDtos.Detail> queue(UUID adminId, ArticleStatus status, int page, int size) {
        users.admin(adminId);
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        var result = articles.findByStatusOrderByUpdatedAtAsc(status, PageRequest.of(pageNo, pageSize));
        return new PageResponse<>(result.getContent().stream().map(mapper::toDetail).toList(), pageNo, pageSize,
                result.getTotalElements());
    }

    public ArticleDtos.Detail approve(UUID adminId, UUID articleId, ArticleDtos.Review req) {
        User admin = users.admin(adminId);
        Article a = lockedAtVersion(articleId, req.version());
        // EC35: with several admins, nobody approves their own article.
        if (!singleAdmin && a.getAuthor().getId().equals(admin.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ARTICLE_SELF_APPROVAL");
        }
        state.transition(a, ArticleStatus.PUBLISHED, Actor.ADMIN);
        a.recordReview(admin, req.note());
        logDecision(a, admin, "APPROVED", req.note());
        notifyAuthor(a, "ARTICLE_APPROVED", null, "/blog/" + a.getSlug());
        return detail(a);
    }

    public ArticleDtos.Detail reject(UUID adminId, UUID articleId, ArticleDtos.Review req) {
        User admin = users.admin(adminId);
        if (req.note() == null) throw new ApiException(HttpStatus.BAD_REQUEST, "ARTICLE_REVIEW_NOTE_REQUIRED");
        Article a = lockedAtVersion(articleId, req.version());
        state.transition(a, ArticleStatus.REJECTED, Actor.ADMIN);
        a.recordReview(admin, req.note());
        logDecision(a, admin, "REJECTED", req.note());
        notifyAuthor(a, "ARTICLE_REJECTED", req.note(), "/me/articles/" + a.getPublicId() + "/edit");
        return detail(a);
    }

    public ArticleDtos.Detail unpublish(UUID adminId, UUID articleId) {
        users.admin(adminId);
        Article a = articles.lockByPublicId(articleId).orElseThrow(ArticleService::notFound);
        state.transition(a, ArticleStatus.UNPUBLISHED, Actor.ADMIN);
        return detail(a);
    }

    public ArticleDtos.Detail republish(UUID adminId, UUID articleId) {
        users.admin(adminId);
        Article a = articles.lockByPublicId(articleId).orElseThrow(ArticleService::notFound);
        state.transition(a, ArticleStatus.PUBLISHED, Actor.ADMIN);
        return detail(a);
    }

    public void hideComment(UUID adminId, long commentId) {
        users.admin(adminId);
        if (jdbc.update("UPDATE article_comments SET hidden = TRUE WHERE id = ?", commentId) == 0) {
            throw ArticleService.notFound();
        }
    }

    private ArticleDtos.Detail detail(Article a) {
        articles.flush(); // the returned version must already include this change (EC34)
        return mapper.toDetail(a);
    }

    /** EC34: the admin decided on what they read; if the author changed it since, they must reload. */
    private Article lockedAtVersion(UUID articleId, int version) {
        Article a = articles.lockByPublicId(articleId).orElseThrow(ArticleService::notFound);
        if (a.getVersion() != version) throw new ApiException(HttpStatus.CONFLICT, "ARTICLE_VERSION_CONFLICT");
        return a;
    }

    /** EC36: notes stay readable after the author resubmits. */
    private void logDecision(Article a, User admin, String decision, String note) {
        jdbc.update("INSERT INTO article_reviews (article_id, reviewer_id, decision, note) VALUES (?, ?, ?, ?)",
                a.getId(), admin.getId(), decision, note);
    }

    private void notifyAuthor(Article a, String type, String note, String path) {
        Map<String, String> payload = new HashMap<>();
        payload.put("articleId", a.getPublicId().toString());
        payload.put("articleTitle", a.getTitle());
        payload.put("slug", a.getSlug());
        if (note != null) payload.put("note", note);
        notifications.notify(a.getAuthor(), type, payload, path);
    }

}
