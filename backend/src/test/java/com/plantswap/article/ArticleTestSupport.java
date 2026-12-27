package com.plantswap.article;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.chat.ChatTestSupport;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Article API helpers. */
public abstract class ArticleTestSupport extends ChatTestSupport {

    protected String adminUser() {
        String email = "admin-" + UUID.randomUUID() + "@example.com";
        registerAndVerify(email);
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE email = ?", email);
        return accessToken(login(email, PASSWORD)); // the role claim is issued at login
    }

    protected static Map<String, Object> doc(String paragraph) {
        return Map.of("type", "doc", "content",
                List.of(Map.of("type", "paragraph", "content", List.of(Map.of("type", "text", "text", paragraph)))));
    }

    protected static Map<String, Object> articleBody(String title, String lang) {
        Map<String, Object> body = new HashMap<>();
        body.put("language", lang);
        body.put("title", title);
        body.put("bodyJson", doc("Water twice a week and keep it in bright, indirect light."));
        body.put("categoryId", 1);
        body.put("tags", List.of("rose", "যত্ন"));
        return body;
    }

    protected Map<String, Object> createArticle(String token, Map<String, Object> body) {
        return created(exchange(HttpMethod.POST, "/api/v1/articles", body, bearer(token)));
    }

    protected ResponseEntity<Map> articleAction(String token, Object id, String action) {
        return exchange(HttpMethod.POST, "/api/v1/articles/" + id + "/" + action, null, bearer(token));
    }

    protected ResponseEntity<Map> patchArticle(String token, Object id, Map<String, Object> body) {
        return exchange(HttpMethod.PATCH, "/api/v1/articles/" + id, body, bearer(token));
    }

    protected ResponseEntity<Map> review(String admin, Object id, String decision, Object version, String note) {
        Map<String, Object> body = new HashMap<>();
        body.put("version", version);
        if (note != null) body.put("note", note);
        return exchange(HttpMethod.POST, "/api/v1/admin/articles/" + id + "/" + decision, body, bearer(admin));
    }

    /** Created by a regular user, submitted and approved; returns the approved article. */
    protected Map<String, Object> publishedByUser(String author, String admin, String title) {
        Object id = createArticle(author, articleBody(title, "en")).get("publicId");
        Map<String, Object> pending = ok(articleAction(author, id, "submit"));
        return ok(review(admin, id, "approve", pending.get("version"), null));
    }

    protected ResponseEntity<Map> publicArticle(String slug) {
        return http.getForEntity("/api/v1/articles/" + slug, Map.class);
    }

    protected String articleStatus(Object id) {
        return jdbc.queryForObject("SELECT status FROM articles WHERE public_id = ?::uuid", String.class, id);
    }

    protected Map<String, Object> created(ResponseEntity<Map> res) {
        assertThat(res.getStatusCode()).as("%s", res.getBody()).isEqualTo(HttpStatus.CREATED);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = res.getBody();
        return body;
    }
}
