package com.plantswap.article;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plantswap.article.service.ArticleRenderer;
import com.plantswap.common.ApiException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ArticleRendererTest {

    @Test
    void rendersTheSupportedTipTapNodesAndMarks() {
        var doc = doc(
                Map.of("type", "heading", "attrs", Map.of("level", 2), "content", List.of(text("যত্ন"))),
                Map.of("type", "paragraph", "content", List.of(
                        text("Water "),
                        Map.of("type", "text", "text", "weekly", "marks", List.of(Map.of("type", "bold"))),
                        Map.of("type", "hardBreak"),
                        Map.of("type", "text", "text", "guide", "marks",
                                List.of(Map.of("type", "link", "attrs", Map.of("href", "https://example.com/x")))))),
                Map.of("type", "bulletList", "content", List.of(
                        Map.of("type", "listItem", "content", List.of(paragraph("one")))))
        );
        var r = ArticleRenderer.render(doc);
        assertThat(r.html()).contains("<h2>যত্ন</h2>", "<strong>weekly</strong>", "<br />", "<ul><li><p>one</p></li></ul>")
                .contains("href=\"https://example.com/x\"").contains("nofollow", "noopener");
        assertThat(r.text()).isEqualTo("যত্ন Water weekly guide one");
    }

    @Test
    void EC33_textIsEscapedAndScriptsNeverSurvive() {
        var r = ArticleRenderer.render(doc(paragraph("<script>alert(1)</script><img src=x onerror=alert(1)>")));
        assertThat(r.html()).doesNotContain("<script", "<img").contains("&lt;script&gt;");
    }

    @Test
    void EC33_unsafeLinksAndUnknownNodesAreDropped() {
        var r = ArticleRenderer.render(doc(
                Map.of("type", "paragraph", "content", List.of(Map.of("type", "text", "text", "click",
                        "marks", List.of(Map.of("type", "link", "attrs", Map.of("href", "javascript:alert(1)")))))),
                Map.of("type", "iframe", "attrs", Map.of("src", "https://evil"), "content", List.of(text("kept"))),
                Map.of("type", "heading", "attrs", Map.of("level", 1), "content", List.of(text("h")))));
        assertThat(r.html()).doesNotContain("javascript", "href", "iframe", "evil", "<h1>")
                .contains("click", "kept", "<h2>h</h2>");
    }

    @Test
    void EC33_malformedOrHugeDocumentsAreRejected() {
        assertThatThrownBy(() -> ArticleRenderer.render(Map.of("type", "paragraph")))
                .isInstanceOf(ApiException.class).hasMessage("ARTICLE_BODY_INVALID");
        assertThatThrownBy(() -> ArticleRenderer.render(Map.of("type", "doc", "content", "nope")))
                .isInstanceOf(ApiException.class).hasMessage("ARTICLE_BODY_INVALID");
        Map<String, Object> deep = paragraph("x");
        for (int i = 0; i < 30; i++) deep = Map.of("type", "blockquote", "content", List.of(deep));
        Map<String, Object> tooDeep = deep;
        var manyMarks = java.util.Collections.nCopies(11, Map.of("type", "bold"));
        assertThatThrownBy(() -> ArticleRenderer.render(doc(Map.of("type", "paragraph", "content",
                List.of(Map.of("type", "text", "text", "x", "marks", manyMarks))))))
                .isInstanceOf(ApiException.class).hasMessage("ARTICLE_BODY_INVALID");
        assertThatThrownBy(() -> ArticleRenderer.render(doc(paragraph("x".repeat(100_001)))))
                .isInstanceOf(ApiException.class).hasMessage("ARTICLE_BODY_INVALID");
        assertThatThrownBy(() -> ArticleRenderer.render(doc(tooDeep)))
                .isInstanceOf(ApiException.class).hasMessage("ARTICLE_BODY_INVALID");
    }

    @SafeVarargs
    private static Map<String, Object> doc(Map<String, Object>... blocks) {
        return Map.of("type", "doc", "content", List.of(blocks));
    }

    private static Map<String, Object> paragraph(String s) {
        return Map.of("type", "paragraph", "content", List.of(text(s)));
    }

    private static Map<String, Object> text(String s) {
        return Map.of("type", "text", "text", s);
    }
}
