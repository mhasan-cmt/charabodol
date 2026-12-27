package com.plantswap.article.dto;

import com.plantswap.area.dto.ArticleCategoryDto;
import com.plantswap.article.domain.ArticleStatus;
import com.plantswap.common.Normalize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Article request/response records (kept together; each is a few lines). */
public final class ArticleDtos {

    private ArticleDtos() {}

    /** {@code bodyJson}: a TipTap document. Blank {@code excerpt} → the first lines of the body. */
    @Schema(name = "CreateArticleRequest")
    public record Create(
            @NotNull @Pattern(regexp = "bn|en") String language,
            @NotBlank @Size(max = 150) String title,
            @Size(max = 300) String excerpt,
            Map<String, Object> bodyJson,
            Long categoryId,
            @Size(max = 5) List<@NotBlank @Size(max = 30) String> tags) {
        public Create {
            title = Normalize.text(title);
            excerpt = excerpt == null ? null : excerpt.trim();
        }
    }

    /** PATCH: null leaves a field unchanged; {@code excerpt = ""} switches back to the automatic excerpt. */
    @Schema(name = "UpdateArticleRequest")
    public record Update(
            @Pattern(regexp = "bn|en") String language,
            @Size(min = 1, max = 150) String title,
            @Size(max = 300) String excerpt,
            Map<String, Object> bodyJson,
            Long categoryId,
            @Size(max = 5) List<@NotBlank @Size(max = 30) String> tags) {
        public Update {
            title = title == null ? null : title.trim();
            excerpt = excerpt == null ? null : excerpt.trim();
        }
    }

    @Schema(name = "ArticleAuthor")
    public record Author(UUID publicId, String displayName, String avatarUrl) {}

    @Schema(name = "ArticleTag")
    public record TagDto(String slug, String name) {}

    /**
     * Full article. {@code bodyJson}, {@code reviewNote} and {@code warnings} (EC15 codes) are only
     * filled for the author; readers get null/empty.
     */
    @Schema(name = "ArticleDetail")
    public record Detail(
            UUID publicId,
            String slug,
            String language,
            String title,
            String excerpt,
            String bodyHtml,
            Map<String, Object> bodyJson,
            String coverUrl,
            ArticleCategoryDto category,
            List<TagDto> tags,
            Author author,
            ArticleStatus status,
            String reviewNote,
            int version,
            long viewCount,
            Instant publishedAt,
            Instant updatedAt,
            List<String> warnings) {

        public Detail forReaders() {
            return new Detail(publicId, slug, language, title, excerpt, bodyHtml, null, coverUrl, category, tags,
                    author, status, null, version, viewCount, publishedAt, updatedAt, List.of());
        }

        public Detail withWarnings(List<String> codes) {
            return new Detail(publicId, slug, language, title, excerpt, bodyHtml, bodyJson, coverUrl, category, tags,
                    author, status, reviewNote, version, viewCount, publishedAt, updatedAt, List.copyOf(codes));
        }
    }

    @Schema(name = "ArticleCard")
    public record Card(
            UUID publicId,
            String slug,
            String language,
            String title,
            String excerpt,
            String coverUrl,
            ArticleCategoryDto category,
            Author author,
            ArticleStatus status,
            Instant publishedAt,
            Instant updatedAt) {}

    @Schema(name = "ArticleComment")
    public record Comment(long id, String body, Author author, Instant createdAt) {}

    @Schema(name = "CreateCommentRequest")
    public record CreateComment(@NotBlank @Size(max = 1000) String body) {
        public CreateComment {
            body = Normalize.text(body);
        }
    }

    /** EC34: the version the admin was looking at; a newer one → 409. {@code note} is required to reject. */
    @Schema(name = "ArticleReviewRequest")
    public record Review(@NotNull Integer version, @Size(max = 1000) String note) {
        public Review {
            note = Normalize.text(note);
        }
    }
}
