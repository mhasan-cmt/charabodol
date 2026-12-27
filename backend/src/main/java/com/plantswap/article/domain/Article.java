package com.plantswap.article.domain;

import com.plantswap.area.domain.ArticleCategory;
import com.plantswap.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "articles")
public class Article {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private UUID publicId = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", updatable = false)
    private User author;

    private String slug;
    private String language;
    private String title;
    private String excerpt;

    /** TipTap document as the editor sent it; readers only ever get {@link #bodyHtml}. */
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> bodyJson;

    private String bodyHtml;
    private String coverKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private ArticleCategory category;

    @Enumerated(EnumType.STRING)
    private ArticleStatus status = ArticleStatus.DRAFT;

    private String reviewNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    private Instant publishedAt;

    @Column(insertable = false, updatable = false)
    private long viewCount;

    @Version
    private int version; // EC34: approve/reject must name the version the admin read

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    @ManyToMany
    @JoinTable(name = "article_tags",
            joinColumns = @JoinColumn(name = "article_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"))
    private Set<Tag> tags = new LinkedHashSet<>();

    protected Article() {}

    public Article(User author, String language, String slug) {
        this.author = author;
        this.language = language;
        this.slug = slug;
    }

    public boolean isAuthoredBy(UUID userPublicId) {
        return author.getPublicId().equals(userPublicId);
    }

    /** Only {@code ArticleStateService} calls this (STATE_MACHINES §3). */
    public void changeStatus(ArticleStatus to, Instant now) {
        if (to == ArticleStatus.PUBLISHED && publishedAt == null) publishedAt = now;
        this.status = to;
    }

    public void recordReview(User reviewer, String note) {
        this.reviewedBy = reviewer;
        this.reviewNote = note;
    }

    public Long getId() { return id; }
    public UUID getPublicId() { return publicId; }
    public User getAuthor() { return author; }
    public String getSlug() { return slug; }
    public String getLanguage() { return language; }
    public String getTitle() { return title; }
    public String getExcerpt() { return excerpt; }
    public Map<String, Object> getBodyJson() { return bodyJson; }
    public String getBodyHtml() { return bodyHtml; }
    public String getCoverKey() { return coverKey; }
    public ArticleCategory getCategory() { return category; }
    public ArticleStatus getStatus() { return status; }
    public String getReviewNote() { return reviewNote; }
    public Instant getPublishedAt() { return publishedAt; }
    public long getViewCount() { return viewCount; }
    public int getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Set<Tag> getTags() { return tags; }

    public void setSlug(String slug) { this.slug = slug; }
    public void setLanguage(String language) { this.language = language; }
    public void setTitle(String title) { this.title = title; }
    public void setExcerpt(String excerpt) { this.excerpt = excerpt; }
    public void setCoverKey(String coverKey) { this.coverKey = coverKey; }
    public void setCategory(ArticleCategory category) { this.category = category; }

    public void setBody(Map<String, Object> json, String html) {
        this.bodyJson = json;
        this.bodyHtml = html;
    }

    public void setTags(Set<Tag> newTags) {
        tags.clear();
        tags.addAll(newTags);
    }
}
