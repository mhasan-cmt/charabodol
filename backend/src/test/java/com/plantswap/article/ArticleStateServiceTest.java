package com.plantswap.article;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.plantswap.area.domain.ArticleCategory;
import com.plantswap.article.domain.Article;
import com.plantswap.article.domain.ArticleStatus;
import com.plantswap.article.service.ArticleStateService;
import com.plantswap.article.service.ArticleStateService.Actor;
import com.plantswap.common.ApiException;
import com.plantswap.user.domain.User;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Every row of STATE_MACHINES §3 and every other (from, to, actor) combination as illegal. */
class ArticleStateServiceTest {

    private final ArticleStateService state = new ArticleStateService();

    private static final Set<String> LEGAL = Set.of(
            "DRAFT>PENDING_REVIEW>AUTHOR", "DRAFT>PENDING_REVIEW>ADMIN_AUTHOR", "DRAFT>PUBLISHED>ADMIN_AUTHOR",
            "PENDING_REVIEW>PUBLISHED>ADMIN", "PENDING_REVIEW>REJECTED>ADMIN",
            "REJECTED>DRAFT>AUTHOR", "REJECTED>DRAFT>ADMIN_AUTHOR",
            "PENDING_REVIEW>DRAFT>AUTHOR", "PENDING_REVIEW>DRAFT>ADMIN_AUTHOR",
            "PUBLISHED>UNPUBLISHED>AUTHOR", "PUBLISHED>UNPUBLISHED>ADMIN_AUTHOR", "PUBLISHED>UNPUBLISHED>ADMIN",
            "UNPUBLISHED>DRAFT>AUTHOR", "UNPUBLISHED>PUBLISHED>ADMIN", "UNPUBLISHED>PUBLISHED>ADMIN_AUTHOR");

    @ParameterizedTest
    @CsvSource({
        "DRAFT, PENDING_REVIEW, AUTHOR", "DRAFT, PENDING_REVIEW, ADMIN_AUTHOR", "DRAFT, PUBLISHED, ADMIN_AUTHOR",
        "PENDING_REVIEW, PUBLISHED, ADMIN", "PENDING_REVIEW, REJECTED, ADMIN",
        "REJECTED, DRAFT, AUTHOR", "REJECTED, DRAFT, ADMIN_AUTHOR",
        "PENDING_REVIEW, DRAFT, AUTHOR", "PENDING_REVIEW, DRAFT, ADMIN_AUTHOR",
        "PUBLISHED, UNPUBLISHED, AUTHOR", "PUBLISHED, UNPUBLISHED, ADMIN_AUTHOR", "PUBLISHED, UNPUBLISHED, ADMIN",
        "UNPUBLISHED, DRAFT, AUTHOR", "UNPUBLISHED, PUBLISHED, ADMIN", "UNPUBLISHED, PUBLISHED, ADMIN_AUTHOR"
    })
    void legalTransitions(ArticleStatus from, ArticleStatus to, Actor actor) {
        Article a = article(from, true);
        state.transition(a, to, actor);
        assertThat(a.getStatus()).isEqualTo(to);
    }

    @Test
    void everyOtherCombinationIsIllegal() {
        int checked = 0;
        for (ArticleStatus from : ArticleStatus.values()) {
            for (ArticleStatus to : ArticleStatus.values()) {
                for (Actor actor : Actor.values()) {
                    if (LEGAL.contains(from + ">" + to + ">" + actor)) continue;
                    Article a = article(from, true);
                    assertThatThrownBy(() -> state.transition(a, to, actor))
                            .as("%s -> %s by %s", from, to, actor)
                            .isInstanceOf(ApiException.class).hasMessage("ARTICLE_INVALID_TRANSITION");
                    assertThat(a.getStatus()).isEqualTo(from);
                    checked++;
                }
            }
        }
        assertThat(checked).isEqualTo(5 * 5 * 3 - LEGAL.size());
    }

    @Test
    void submitAndDirectPublishNeedTitleBodyAndCategory() {
        for (Actor actor : new Actor[] {Actor.AUTHOR, Actor.ADMIN_AUTHOR}) {
            Article a = article(ArticleStatus.DRAFT, false);
            assertThatThrownBy(() -> state.transition(a, ArticleStatus.PENDING_REVIEW, actor))
                    .isInstanceOf(ApiException.class).hasMessage("ARTICLE_INCOMPLETE");
            assertThat(a.getStatus()).isEqualTo(ArticleStatus.DRAFT);
        }
        Article a = article(ArticleStatus.DRAFT, true);
        a.setBody(null, "<p></p>"); // empty editor
        assertThatThrownBy(() -> state.transition(a, ArticleStatus.PUBLISHED, Actor.ADMIN_AUTHOR))
                .isInstanceOf(ApiException.class).hasMessage("ARTICLE_INCOMPLETE");
    }

    @Test
    void publishedAtIsStampedOnceAndSurvivesUnpublish() {
        Article a = article(ArticleStatus.DRAFT, true);
        state.transition(a, ArticleStatus.PUBLISHED, Actor.ADMIN_AUTHOR);
        Instant first = a.getPublishedAt();
        assertThat(first).isNotNull();
        state.transition(a, ArticleStatus.UNPUBLISHED, Actor.ADMIN);
        state.transition(a, ArticleStatus.PUBLISHED, Actor.ADMIN);
        assertThat(a.getPublishedAt()).isEqualTo(first);
    }

    private static Article article(ArticleStatus status, boolean complete) {
        Article a = new Article(mock(User.class), "bn", "slug");
        if (complete) {
            a.setTitle("গোলাপের যত্ন");
            a.setCategory(mock(ArticleCategory.class));
            a.setBody(null, "<p>body</p>");
        }
        a.changeStatus(status, Instant.now());
        return a;
    }
}
