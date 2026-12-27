package com.plantswap.article;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** EC35 with several admins ({@code app.blog.single-admin=false}): admins go through review and can't self-approve. */
@TestPropertySource(properties = "app.blog.single-admin=false")
class EC35_MultiAdminIntegrationTest extends ArticleTestSupport {

    @Test
    void EC35_adminArticlesNeedAnotherAdmin() {
        String alice = adminUser();
        String bob = adminUser();
        Object id = createArticle(alice, articleBody("Admin draft", "en")).get("publicId");

        Map<String, Object> pending = ok(articleAction(alice, id, "submit"));
        assertThat(pending).containsEntry("status", "PENDING_REVIEW");
        assertThat(review(alice, id, "approve", pending.get("version"), null).getBody())
                .containsEntry("code", "ARTICLE_SELF_APPROVAL");
        assertThat(articleStatus(id)).isEqualTo("PENDING_REVIEW");
        assertThat(ok(review(bob, id, "approve", pending.get("version"), null))).containsEntry("status", "PUBLISHED");
    }
}
