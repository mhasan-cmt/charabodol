package com.plantswap.article.service;

import com.plantswap.common.ApiException;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.util.HtmlUtils;

/**
 * EC33: TipTap JSON → HTML. Only known node and mark types are rendered (unknown wrappers are dropped,
 * their text kept, always escaped), then the result goes through an OWASP allow-list as a second wall.
 * The plain text feeds the auto excerpt and EC15 contact-info warnings.
 */
public final class ArticleRenderer {

    public record Rendered(String html, String text) {}

    static final int MAX_DEPTH = 20;
    static final int MAX_NODES = 5000;     // nodes + marks
    static final int MAX_MARKS = 10;       // per text node; each mark rewraps the text
    static final int MAX_TEXT = 100_000;   // characters in the whole body

    private static final Pattern SAFE_HREF = Pattern.compile("(?i)^(https?://|mailto:)[^\\s\"'<>]+$");

    private static final PolicyFactory POLICY = new HtmlPolicyBuilder()
            .allowElements("p", "h2", "h3", "h4", "strong", "em", "s", "u", "code", "pre", "blockquote",
                    "ul", "ol", "li", "hr", "br", "a")
            .allowUrlProtocols("http", "https", "mailto")
            .allowAttributes("href").onElements("a")
            .requireRelsOnLinks("nofollow", "noopener", "ugc")
            .toFactory();

    private ArticleRenderer() {}

    public static Rendered render(Map<String, Object> doc) {
        if (doc == null) return new Rendered("", "");
        if (!"doc".equals(doc.get("type"))) throw invalid();
        var html = new StringBuilder();
        var text = new StringBuilder();
        children(doc, html, text, 0, new int[] {0});
        return new Rendered(POLICY.sanitize(html.toString()), text.toString().replaceAll("\\s+", " ").trim());
    }

    private static void node(Object raw, StringBuilder html, StringBuilder text, int depth, int[] count) {
        if (!(raw instanceof Map<?, ?> n)) throw invalid();
        if (depth > MAX_DEPTH || ++count[0] > MAX_NODES) throw invalid();
        String type = String.valueOf(n.get("type"));
        switch (type) {
            case "text" -> text(n, html, text, count);
            case "hardBreak" -> {
                html.append("<br>");
                text.append(' ');
            }
            case "horizontalRule" -> html.append("<hr>");
            case "heading" -> block(n, "h" + headingLevel(n), html, text, depth, count);
            case "paragraph" -> block(n, "p", html, text, depth, count);
            case "blockquote" -> block(n, "blockquote", html, text, depth, count);
            case "bulletList" -> block(n, "ul", html, text, depth, count);
            case "orderedList" -> block(n, "ol", html, text, depth, count);
            case "listItem" -> block(n, "li", html, text, depth, count);
            case "codeBlock" -> {
                html.append("<pre><code>");
                children(n, html, text, depth, count);
                html.append("</code></pre>");
                text.append(' ');
            }
            default -> children(n, html, text, depth, count); // unknown wrapper: keep its text only
        }
    }

    private static void block(Map<?, ?> n, String tag, StringBuilder html, StringBuilder text, int depth, int[] count) {
        html.append('<').append(tag).append('>');
        children(n, html, text, depth, count);
        html.append("</").append(tag).append('>');
        text.append(' ');
    }

    private static void children(Map<?, ?> n, StringBuilder html, StringBuilder text, int depth, int[] count) {
        Object content = n.get("content");
        if (content == null) return;
        if (!(content instanceof List<?> list)) throw invalid();
        for (Object child : list) node(child, html, text, depth + 1, count);
    }

    private static void text(Map<?, ?> n, StringBuilder html, StringBuilder text, int[] count) {
        String value = n.get("text") instanceof String s ? s : "";
        text.append(value);
        if (text.length() > MAX_TEXT) throw invalid();
        String out = HtmlUtils.htmlEscape(value, "UTF-8");
        if (n.get("marks") instanceof List<?> marks) {
            if (marks.size() > MAX_MARKS || (count[0] += marks.size()) > MAX_NODES) throw invalid();
            for (Object m : marks) out = mark(m, out);
        }
        html.append(out);
    }

    private static String mark(Object raw, String inner) {
        if (!(raw instanceof Map<?, ?> m)) return inner;
        return switch (String.valueOf(m.get("type"))) {
            case "bold" -> "<strong>" + inner + "</strong>";
            case "italic" -> "<em>" + inner + "</em>";
            case "strike" -> "<s>" + inner + "</s>";
            case "underline" -> "<u>" + inner + "</u>";
            case "code" -> "<code>" + inner + "</code>";
            case "link" -> link(m, inner);
            default -> inner;
        };
    }

    private static String link(Map<?, ?> m, String inner) {
        Object href = m.get("attrs") instanceof Map<?, ?> attrs ? attrs.get("href") : null;
        if (!(href instanceof String h) || !SAFE_HREF.matcher(h).matches()) return inner;
        return "<a href=\"" + HtmlUtils.htmlEscape(h, "UTF-8") + "\">" + inner + "</a>";
    }

    /** h1 is the page title, so body headings are h2–h4. */
    private static int headingLevel(Map<?, ?> n) {
        Object level = n.get("attrs") instanceof Map<?, ?> attrs ? attrs.get("level") : null;
        int l = level instanceof Number num ? num.intValue() : 2;
        return Math.min(Math.max(l, 2), 4);
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.BAD_REQUEST, "ARTICLE_BODY_INVALID");
    }
}
