package com.plantswap.article.service;

import com.plantswap.area.domain.ArticleCategory;
import com.plantswap.area.repository.ArticleCategoryRepository;
import com.plantswap.article.domain.Article;
import com.plantswap.article.domain.ArticleStatus;
import com.plantswap.article.domain.Tag;
import com.plantswap.article.dto.ArticleDtos;
import com.plantswap.article.mapper.ArticleMapper;
import com.plantswap.article.repository.ArticleRepository;
import com.plantswap.article.repository.ArticleSearch;
import com.plantswap.article.repository.TagRepository;
import com.plantswap.article.service.ArticleStateService.Actor;
import com.plantswap.common.ApiException;
import com.plantswap.common.PageResponse;
import com.plantswap.common.TextWarnings;
import com.plantswap.common.image.ImageProcessor;
import com.plantswap.common.ratelimit.RateLimiter;
import com.plantswap.common.storage.StorageService;
import com.plantswap.user.domain.Role;
import com.plantswap.user.domain.User;
import com.plantswap.user.service.UserService;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Author actions on articles and public reads. Admin review lives in {@link ArticleReviewService}. */
@Service
@Transactional
public class ArticleService {

    static final int EXCERPT_LENGTH = 200;
    static final int COVER_MAX_SIDE = 1600;
    static final int CREATES_PER_DAY = 10;
    public static final int SUBMITS_PER_DAY = 5;   // EC36: resubmitting unchanged is allowed, but not endlessly
    static final int COVERS_PER_HOUR = 10;
    static final int UPDATES_PER_HOUR = 120; // autosave-friendly, but each save re-renders the body
    static final int TAG_SLUG_MAX = 40; // tags.slug column

    private final ArticleRepository articles;
    private final ArticleSearch search;
    private final TagRepository tags;
    private final ArticleCategoryRepository categories;
    private final ArticleStateService state;
    private final ArticleMapper mapper;
    private final UserService users;
    private final RateLimiter rateLimiter;
    private final ImageProcessor images;
    private final StorageService storage;
    private final boolean singleAdmin;

    public ArticleService(ArticleRepository articles, ArticleSearch search, TagRepository tags,
            ArticleCategoryRepository categories, ArticleStateService state, ArticleMapper mapper, UserService users,
            RateLimiter rateLimiter, ImageProcessor images, StorageService storage,
            @Value("${app.blog.single-admin:true}") boolean singleAdmin) {
        this.articles = articles;
        this.search = search;
        this.tags = tags;
        this.categories = categories;
        this.state = state;
        this.mapper = mapper;
        this.users = users;
        this.rateLimiter = rateLimiter;
        this.images = images;
        this.storage = storage;
        this.singleAdmin = singleAdmin;
    }

    // ---- author actions ----

    public ArticleDtos.Detail create(UUID userId, ArticleDtos.Create req) {
        User author = users.current(userId);
        rateLimiter.check("article-create:" + userId, CREATES_PER_DAY, Duration.ofDays(1));
        Article a = new Article(author, req.language(), "");
        a.setTitle(req.title());
        a.setSlug(uniqueSlug(req.title(), a));
        if (req.categoryId() != null) a.setCategory(category(req.categoryId()));
        if (req.tags() != null) a.setTags(resolveTags(req.tags()));
        setBody(a, req.bodyJson(), req.excerpt());
        return forAuthor(articles.save(a));
    }

    public ArticleDtos.Detail update(UUID userId, UUID articleId, ArticleDtos.Update req) {
        Article a = editable(userId, articleId);
        rateLimiter.check("article-update:" + userId, UPDATES_PER_HOUR, Duration.ofHours(1));
        if (req.language() != null) a.setLanguage(req.language());
        if (req.title() != null && !req.title().equals(a.getTitle())) retitle(a, req.title());
        if (req.categoryId() != null) a.setCategory(category(req.categoryId()));
        if (req.tags() != null) a.setTags(resolveTags(req.tags()));
        if (req.bodyJson() != null || req.excerpt() != null) {
            setBody(a, req.bodyJson() != null ? req.bodyJson() : a.getBodyJson(),
                    req.excerpt() != null ? req.excerpt() : a.getExcerpt());
        }
        return forAuthor(a);
    }

    /** DRAFT → PENDING_REVIEW; an admin author publishes directly unless other admins review (EC35). */
    public ArticleDtos.Detail submit(UUID userId, UUID articleId) {
        Article a = lockedOwned(userId, articleId);
        rateLimiter.check("article-submit:" + userId, SUBMITS_PER_DAY, Duration.ofDays(1));
        boolean admin = a.getAuthor().getRole() == Role.ADMIN;
        ArticleStatus to = admin && singleAdmin ? ArticleStatus.PUBLISHED : ArticleStatus.PENDING_REVIEW;
        state.transition(a, to, actor(a));
        return forAuthor(a);
    }

    public ArticleDtos.Detail withdraw(UUID userId, UUID articleId) {
        Article a = lockedOwned(userId, articleId);
        state.transition(a, ArticleStatus.DRAFT, actor(a));
        return forAuthor(a);
    }

    public ArticleDtos.Detail unpublish(UUID userId, UUID articleId) {
        Article a = lockedOwned(userId, articleId);
        state.transition(a, ArticleStatus.UNPUBLISHED, actor(a));
        return forAuthor(a);
    }

    /** EC17/EC18 like avatars: re-encoded to WebP; the old object goes once the new key is committed. */
    public ArticleDtos.Detail setCover(UUID userId, UUID articleId, byte[] upload) {
        Article a = editable(userId, articleId);
        rateLimiter.check("article-cover:" + userId, COVERS_PER_HOUR, Duration.ofHours(1));
        String key = "articles/" + a.getPublicId() + "/" + UUID.randomUUID() + ".webp";
        storage.put(key, images.toWebp(upload, COVER_MAX_SIDE), "image/webp");
        String old = a.getCoverKey();
        a.setCoverKey(key);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.deleteQuietly(old);
            }
        });
        return forAuthor(a);
    }

    // ---- reads ----

    @Transactional(readOnly = true)
    public PageResponse<ArticleDtos.Card> mine(UUID userId, int page, int size) {
        User me = users.current(userId);
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        var result = articles.findByAuthorIdOrderByUpdatedAtDesc(me.getId(), PageRequest.of(pageNo, pageSize));
        return new PageResponse<>(mapper.toCards(result.getContent()), pageNo, pageSize, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ArticleDtos.Detail mineOne(UUID userId, UUID articleId) {
        return forAuthor(owned(userId, articleId));
    }

    /** A published article by its current slug; counts a view. */
    public Optional<ArticleDtos.Detail> published(String slug) {
        return articles.findBySlug(slug).filter(a -> a.getStatus() == ArticleStatus.PUBLISHED).map(a -> {
            articles.incrementViews(a.getId());
            return mapper.toDetail(a).forReaders();
        });
    }

    /** EC29: where an old slug lives now, if anywhere. */
    @Transactional(readOnly = true)
    public Optional<String> redirectFor(String slug) {
        return articles.currentSlugFor(slug);
    }

    @Transactional(readOnly = true)
    public PageResponse<ArticleDtos.Card> browse(ArticleSearch.Criteria criteria, int page, int size) {
        int pageSize = PageResponse.clampSize(size);
        int pageNo = Math.max(page, 0);
        ArticleSearch.Result result = search.search(criteria, pageNo, pageSize);
        Map<Long, Article> byId = articles.findByIdIn(result.ids()).stream()
                .collect(Collectors.toMap(Article::getId, Function.identity()));
        List<Article> ordered = result.ids().stream().map(byId::get).toList();
        return new PageResponse<>(mapper.toCards(ordered), pageNo, pageSize, result.total());
    }

    // ---- helpers ----

    /**
     * The author's article, made editable: REJECTED and UNPUBLISHED go back to DRAFT (§3 "on edit").
     * An admin author edits PUBLISHED/UNPUBLISHED in place. Regular users can't edit a live article.
     */
    private Article editable(UUID userId, UUID articleId) {
        Article a = lockedOwned(userId, articleId);
        Actor actor = actor(a);
        switch (a.getStatus()) {
            case DRAFT -> { }
            case REJECTED -> state.transition(a, ArticleStatus.DRAFT, actor);
            case UNPUBLISHED -> {
                if (actor == Actor.AUTHOR) state.transition(a, ArticleStatus.DRAFT, actor);
            }
            case PUBLISHED -> {
                if (actor == Actor.AUTHOR) throw new ApiException(HttpStatus.CONFLICT, "ARTICLE_NOT_EDITABLE");
            }
            case PENDING_REVIEW -> throw new ApiException(HttpStatus.CONFLICT, "ARTICLE_NOT_EDITABLE");
        }
        return a;
    }

    private Article owned(UUID userId, UUID articleId) {
        users.current(userId);
        Article a = articles.findByPublicId(articleId).orElseThrow(ArticleService::notFound);
        if (!a.isAuthoredBy(userId)) throw notFound();
        return a;
    }

    /** Row lock so author actions can't interleave with an admin's approve/reject (EC34). */
    private Article lockedOwned(UUID userId, UUID articleId) {
        users.current(userId); // suspended accounts can't act
        Article a = articles.lockByPublicId(articleId).orElseThrow(ArticleService::notFound);
        if (!a.isAuthoredBy(userId)) throw notFound();
        return a;
    }

    private static Actor actor(Article a) {
        return a.getAuthor().getRole() == Role.ADMIN ? Actor.ADMIN_AUTHOR : Actor.AUTHOR;
    }

    /** Flushes first so the returned {@code version} is the one EC34 will compare against. */
    private ArticleDtos.Detail forAuthor(Article a) {
        articles.flush();
        String bodyText = ArticleRenderer.render(a.getBodyJson()).text();
        return mapper.toDetail(a).withWarnings(TextWarnings.check(a.getTitle(), a.getExcerpt(), bodyText));
    }

    private void setBody(Article a, Map<String, Object> json, String excerpt) {
        ArticleRenderer.Rendered r = ArticleRenderer.render(json);
        a.setBody(json, r.html());
        a.setExcerpt(excerpt == null || excerpt.isEmpty() ? autoExcerpt(r.text()) : excerpt);
    }

    static String autoExcerpt(String text) {
        if (text.isEmpty()) return null;
        if (text.length() <= EXCERPT_LENGTH) return text;
        String cut = text.substring(0, EXCERPT_LENGTH);
        int space = cut.lastIndexOf(' ');
        return (space > EXCERPT_LENGTH / 2 ? cut.substring(0, space) : cut) + "…";
    }

    /** EC29: a published article keeps answering at its old slug (301). */
    private void retitle(Article a, String title) {
        a.setTitle(title);
        String slug = uniqueSlug(title, a);
        if (slug.equals(a.getSlug())) return;
        if (a.getPublishedAt() != null) articles.addRedirect(a.getSlug(), a.getId());
        a.setSlug(slug);
    }

    /** Transliterated title; taken → suffixed with the short id; nothing usable → {@code article-{shortId}}. */
    private String uniqueSlug(String title, Article self) {
        String shortId = self.getPublicId().toString().substring(0, 8);
        String base = Slugs.of(title);
        if (base.isEmpty()) return "article-" + shortId;
        if (base.equals(self.getSlug()) || !slugTaken(base)) return base;
        String suffixed = base + "-" + shortId;
        return suffixed.equals(self.getSlug()) || !slugTaken(suffixed) ? suffixed : "article-" + self.getPublicId();
    }

    private boolean slugTaken(String slug) {
        return articles.existsBySlug(slug) || articles.isRedirectSlug(slug);
    }

    private Set<Tag> resolveTags(List<String> names) {
        Set<Tag> found = new LinkedHashSet<>();
        for (String raw : names) {
            String name = raw.trim();
            String full = Slugs.of(name);
            if (full.isEmpty()) continue;
            String slug = full.length() <= TAG_SLUG_MAX ? full : full.substring(0, TAG_SLUG_MAX).replaceAll("-+$", "");
            found.add(tags.findBySlug(slug).orElseGet(() -> tags.save(new Tag(slug, name))));
        }
        return found;
    }

    private ArticleCategory category(Long id) {
        return categories.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ARTICLE_CATEGORY_INVALID"));
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
    }
}
