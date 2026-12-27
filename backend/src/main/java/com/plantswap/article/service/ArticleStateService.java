package com.plantswap.article.service;

import static com.plantswap.article.domain.ArticleStatus.DRAFT;
import static com.plantswap.article.domain.ArticleStatus.PENDING_REVIEW;
import static com.plantswap.article.domain.ArticleStatus.PUBLISHED;
import static com.plantswap.article.domain.ArticleStatus.REJECTED;
import static com.plantswap.article.domain.ArticleStatus.UNPUBLISHED;

import com.plantswap.article.domain.Article;
import com.plantswap.article.domain.ArticleStatus;
import com.plantswap.common.ApiException;
import java.time.Instant;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** The only place an article's status changes. Mirrors the table in STATE_MACHINES.md §3. */
@Service
public class ArticleStateService {

    /** AUTHOR = a regular user acting on their own article; ADMIN_AUTHOR = an admin on their own. */
    public enum Actor { AUTHOR, ADMIN_AUTHOR, ADMIN }

    private record Edge(ArticleStatus from, ArticleStatus to, Actor actor) {}

    private static final Set<Edge> EDGES = Set.of(
            new Edge(DRAFT, PENDING_REVIEW, Actor.AUTHOR),
            new Edge(DRAFT, PENDING_REVIEW, Actor.ADMIN_AUTHOR), // EC35: only when other admins review
            new Edge(DRAFT, PUBLISHED, Actor.ADMIN_AUTHOR),      // admins skip review
            new Edge(PENDING_REVIEW, PUBLISHED, Actor.ADMIN),
            new Edge(PENDING_REVIEW, REJECTED, Actor.ADMIN),
            new Edge(REJECTED, DRAFT, Actor.AUTHOR),             // on edit
            new Edge(REJECTED, DRAFT, Actor.ADMIN_AUTHOR),
            new Edge(PENDING_REVIEW, DRAFT, Actor.AUTHOR),       // withdraw to edit
            new Edge(PENDING_REVIEW, DRAFT, Actor.ADMIN_AUTHOR),
            new Edge(PUBLISHED, UNPUBLISHED, Actor.AUTHOR),
            new Edge(PUBLISHED, UNPUBLISHED, Actor.ADMIN_AUTHOR),
            new Edge(PUBLISHED, UNPUBLISHED, Actor.ADMIN),
            new Edge(UNPUBLISHED, DRAFT, Actor.AUTHOR),          // on edit; goes through review again
            new Edge(UNPUBLISHED, PUBLISHED, Actor.ADMIN),
            new Edge(UNPUBLISHED, PUBLISHED, Actor.ADMIN_AUTHOR));

    public void transition(Article article, ArticleStatus to, Actor actor) {
        if (!EDGES.contains(new Edge(article.getStatus(), to, actor))) {
            throw new ApiException(HttpStatus.CONFLICT, "ARTICLE_INVALID_TRANSITION");
        }
        if (to == PENDING_REVIEW || (to == PUBLISHED && article.getStatus() == DRAFT)) requireComplete(article);
        article.changeStatus(to, Instant.now());
    }

    /** §3: title, body, category, language required before review or publishing. */
    private static void requireComplete(Article a) {
        boolean emptyBody = a.getBodyHtml() == null || a.getBodyHtml().replaceAll("<[^>]*>", "").isBlank();
        if (a.getTitle() == null || a.getCategory() == null || a.getLanguage() == null || emptyBody) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ARTICLE_INCOMPLETE");
        }
    }
}
