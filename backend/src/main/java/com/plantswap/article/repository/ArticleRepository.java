package com.plantswap.article.repository;

import com.plantswap.article.domain.Article;
import com.plantswap.article.domain.ArticleStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ArticleRepository extends JpaRepository<Article, Long> {

    Optional<Article> findByPublicId(UUID publicId);

    /** Serialises review decisions against author actions on the same article. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Article a where a.publicId = :publicId")
    Optional<Article> lockByPublicId(UUID publicId);

    Optional<Article> findBySlug(String slug);

    boolean existsBySlug(String slug);

    Page<Article> findByAuthorIdOrderByUpdatedAtDesc(Long authorId, Pageable page);

    Page<Article> findByStatusOrderByUpdatedAtAsc(ArticleStatus status, Pageable page);

    List<Article> findByIdIn(Collection<Long> ids);

    /** EC29: the current slug of a published article that used to be reachable at {@code slug}. */
    @Query(value = """
            SELECT a.slug FROM article_slug_redirects r JOIN articles a ON a.id = r.article_id
            WHERE r.slug = :slug AND a.status = 'PUBLISHED'""", nativeQuery = true)
    Optional<String> currentSlugFor(String slug);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM article_slug_redirects WHERE slug = :slug)", nativeQuery = true)
    boolean isRedirectSlug(String slug);

    @Modifying
    @Query(value = "INSERT INTO article_slug_redirects (slug, article_id) VALUES (:slug, :articleId) "
            + "ON CONFLICT (slug) DO NOTHING", nativeQuery = true)
    void addRedirect(String slug, Long articleId);

    @Modifying
    @Query(value = "UPDATE articles SET view_count = view_count + 1 WHERE id = :id", nativeQuery = true)
    void incrementViews(Long id);
}
