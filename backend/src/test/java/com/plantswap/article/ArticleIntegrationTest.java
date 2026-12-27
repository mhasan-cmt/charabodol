package com.plantswap.article;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.article.service.ArticleCommentService;
import com.plantswap.article.service.ArticleService;
import com.plantswap.common.image.TestImages;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;

/** Blog lifecycle (STATE_MACHINES §3) end to end, and the M7 edge cases. */
class ArticleIntegrationTest extends ArticleTestSupport {

    @Test
    void userArticleNeedsApproval_thenGoesLiveAndTheAuthorIsNotified() {
        String author = verifiedUser();
        String admin = adminUser();
        Map<String, Object> draft = createArticle(author, articleBody("Repotting a monstera", "en"));
        Object id = draft.get("publicId");
        assertThat(draft).containsEntry("status", "DRAFT").containsEntry("slug", "repotting-a-monstera");
        assertThat((String) draft.get("excerpt")).startsWith("Water twice a week");

        Map<String, Object> pending = ok(articleAction(author, id, "submit"));
        assertThat(pending).containsEntry("status", "PENDING_REVIEW");
        assertThat(publicArticle("repotting-a-monstera").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(ids(exchange(HttpMethod.GET, "/api/v1/admin/articles", null, bearer(admin)))).contains(id);

        Map<String, Object> approved = ok(review(admin, id, "approve", pending.get("version"), null));
        assertThat(approved).containsEntry("status", "PUBLISHED");
        var page = publicArticle("repotting-a-monstera");
        assertThat(page.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(page.getBody()).containsEntry("bodyJson", null).containsEntry("reviewNote", null);
        assertThat((String) page.getBody().get("bodyHtml")).contains("<p>Water twice a week");
        assertThat(lastMailTo(me(author).get("email").toString()).getSubject()).contains("Repotting a monstera");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM notifications WHERE type = 'ARTICLE_APPROVED' AND payload->>'articleId' = ?""",
                Integer.class, id)).isEqualTo(1);
    }

    @Test
    void adminArticlePublishesDirectly() {
        String admin = adminUser();
        Object id = createArticle(admin, articleBody("Admin news", "en")).get("publicId");
        assertThat(ok(articleAction(admin, id, "submit"))).containsEntry("status", "PUBLISHED");
        assertThat(publicArticle("admin-news").getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void submitNeedsCategoryAndBody() {
        String author = verifiedUser();
        Map<String, Object> body = articleBody("Half done", "en");
        body.remove("categoryId");
        body.remove("bodyJson");
        Object id = createArticle(author, body).get("publicId");
        assertThat(articleAction(author, id, "submit").getBody()).containsEntry("code", "ARTICLE_INCOMPLETE");
    }

    @Test
    void regularUsersCannotEditALiveArticle_butCanUnpublishEditAndResubmit() {
        String author = verifiedUser();
        String admin = adminUser();
        Object id = publishedByUser(author, admin, "Live one").get("publicId");

        assertThat(patchArticle(author, id, Map.of("title", "Changed")).getBody())
                .containsEntry("code", "ARTICLE_NOT_EDITABLE");
        assertThat(ok(articleAction(author, id, "unpublish"))).containsEntry("status", "UNPUBLISHED");
        assertThat(publicArticle("live-one").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(ok(patchArticle(author, id, Map.of("excerpt", "new excerpt"))))
                .containsEntry("status", "DRAFT").containsEntry("excerpt", "new excerpt");
        assertThat(ok(articleAction(author, id, "submit"))).containsEntry("status", "PENDING_REVIEW");
    }

    @Test
    void pendingArticlesAreLockedUntilWithdrawn() {
        String author = verifiedUser();
        Object id = createArticle(author, articleBody("Wait for it", "en")).get("publicId");
        ok(articleAction(author, id, "submit"));
        assertThat(patchArticle(author, id, Map.of("title", "x")).getBody()).containsEntry("code", "ARTICLE_NOT_EDITABLE");
        assertThat(ok(articleAction(author, id, "withdraw"))).containsEntry("status", "DRAFT");
        assertThat(patchArticle(author, id, Map.of("title", "Now editable")).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void othersCannotSeeOrTouchSomeoneElsesDraft_andNonAdminsCannotReview() {
        String author = verifiedUser();
        String stranger = verifiedUser();
        Object id = createArticle(author, articleBody("Mine only", "en")).get("publicId");
        assertThat(exchange(HttpMethod.GET, "/api/v1/me/articles/" + id, null, bearer(stranger)).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(patchArticle(stranger, id, Map.of("title", "x")).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(articleAction(stranger, id, "submit").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        ok(articleAction(author, id, "submit"));
        assertThat(review(stranger, id, "approve", 1, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(review(author, id, "approve", 1, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void myArticlesListsEveryStatus() {
        String author = verifiedUser();
        Object a = createArticle(author, articleBody("First", "en")).get("publicId");
        Object b = createArticle(author, articleBody("Second", "bn")).get("publicId");
        ok(articleAction(author, b, "submit"));
        var mine = exchange(HttpMethod.GET, "/api/v1/me/articles", null, bearer(author));
        assertThat(ids(mine)).containsExactlyInAnyOrder(a, b);
        assertThat(exchange(HttpMethod.GET, "/api/v1/me/articles/" + a, null, bearer(author)).getBody())
                .containsKey("bodyJson");
    }

    @Test
    void blogIndexFiltersByLanguageCategoryTagAndText() {
        String author = verifiedUser();
        String admin = adminUser();
        String unique = "zx" + System.nanoTime();
        Object en = publishedByUser(author, admin, "Rose care " + unique).get("publicId");
        Map<String, Object> bnBody = articleBody("গোলাপের যত্ন " + unique, "bn");
        bnBody.put("categoryId", 2);
        bnBody.put("tags", List.of("ছাদ বাগান"));
        Object bn = createArticle(admin, bnBody).get("publicId");
        ok(articleAction(admin, bn, "submit"));
        createArticle(author, articleBody("Unpublished " + unique, "en"));

        assertThat(ids(browse("q=" + unique))).containsExactly(bn, en);
        assertThat(ids(browse("q=" + unique + "&lang=bn"))).containsExactly(bn);
        assertThat(ids(browse("q=" + unique + "&category=indoor-plants"))).containsExactly(bn);
        assertThat(ids(browse("q=" + unique + "&tag=chhad-bagan"))).containsExactly(bn);
        assertThat(ids(browse("q=" + unique + "&tag=rose"))).containsExactly(en);
        assertThat(ids(browse("q=গোলাপ&lang=bn"))).contains(bn);
    }

    @Test
    void sitemapListsPublishedArticlesAndActiveListingsOnly() {
        String author = verifiedUser();
        String admin = adminUser();
        String published = (String) publishedByUser(author, admin, "Sitemap article").get("slug");
        String draft = (String) createArticle(author, articleBody("Sitemap draft", "en")).get("slug");
        String listing = swap(author, "Sitemap fern");
        String draftListing = createDraft(author, swapBody("Draft fern"));

        Map<String, List<Map<String, Object>>> map = http.getForObject("/api/v1/sitemap", Map.class);
        List<Object> slugs = map.get("articles").stream().map(a -> a.get("slug")).toList();
        List<Object> listings = map.get("listings").stream().map(l -> l.get("publicId")).toList();
        assertThat(slugs).contains(published).doesNotContain(draft);
        assertThat(listings).contains(listing).doesNotContain(draftListing);
    }

    @Test
    void coverIsReencodedToWebp() {
        String author = verifiedUser();
        Object id = createArticle(author, articleBody("With cover", "en")).get("publicId");
        var body = new LinkedMultiValueMap<String, Object>();
        body.add("file", new ByteArrayResource(TestImages.png(64, 48)) {
            @Override
            public String getFilename() {
                return "cover.png";
            }
        });
        HttpHeaders headers = bearer(author);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        var res = http.exchange("/api/v1/articles/" + id + "/cover", HttpMethod.POST, new HttpEntity<>(body, headers),
                Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat((String) res.getBody().get("coverUrl")).contains("/articles/" + id + "/").endsWith(".webp");
    }

    // ---- edge cases ----

    @Test
    void EC15_contactInfoInAnArticleIsFlaggedForTheAuthorOnly() {
        String author = verifiedUser();
        String admin = adminUser();
        Map<String, Object> body = articleBody("Call me", "en");
        body.put("bodyJson", doc("Questions? Call ০১৭১১-২২৩৩৪৪ or mail me@example.com"));
        Map<String, Object> draft = createArticle(author, body);
        assertThat((List<Object>) draft.get("warnings")).containsExactly("CONTACT_INFO");
        Object id = draft.get("publicId");
        ok(review(admin, id, "approve", ok(articleAction(author, id, "submit")).get("version"), null));
        assertThat((List<?>) publicArticle("call-me").getBody().get("warnings")).isEmpty();
    }

    @Test
    void EC29_banglaTitlesGetLatinSlugs_collisionsAndEmptyTitlesFallBack() {
        String author = verifiedUser();
        String first = (String) createArticle(author, articleBody("টবের মাটি তৈরি", "bn")).get("slug");
        Map<String, Object> second = createArticle(author, articleBody("টবের মাটি তৈরি", "bn"));
        Map<String, Object> emoji = createArticle(author, articleBody("🌱🌱", "bn"));

        assertThat(first).isEqualTo("tober-mati-toiri");
        assertThat((String) second.get("slug"))
                .isEqualTo("tober-mati-toiri-" + second.get("publicId").toString().substring(0, 8));
        assertThat((String) emoji.get("slug")).isEqualTo("article-" + emoji.get("publicId").toString().substring(0, 8));
    }

    @Test
    void EC29_renamingAPublishedArticleRedirectsTheOldSlug() {
        String admin = adminUser();
        Object id = createArticle(admin, articleBody("Old name here", "en")).get("publicId");
        ok(articleAction(admin, id, "submit"));
        assertThat(ok(patchArticle(admin, id, Map.of("title", "New name here")))).containsEntry("slug", "new-name-here");

        var old = http.exchange("/api/v1/articles/old-name-here", HttpMethod.GET, null, Map.class);
        // TestRestTemplate follows redirects, so we land on the new article.
        assertThat(old.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(old.getBody()).containsEntry("slug", "new-name-here");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM article_slug_redirects WHERE slug = 'old-name-here'",
                Integer.class)).isEqualTo(1);
        assertThat(publicArticle("no-such-article").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void EC33_scriptsInTheBodyAndCommentsAreNeverHtml() {
        String author = verifiedUser();
        String admin = adminUser();
        String reader = verifiedUser();
        Map<String, Object> body = articleBody("Safe article", "en");
        body.put("bodyJson", Map.of("type", "doc", "content", List.of(
                Map.of("type", "paragraph", "content", List.of(Map.of("type", "text", "text", "<script>x()</script>"))),
                Map.of("type", "rawHtml", "content", List.of(Map.of("type", "text", "text", "<img onerror=y>"))))));
        Object id = createArticle(author, body).get("publicId");
        ok(review(admin, id, "approve", ok(articleAction(author, id, "submit")).get("version"), null));

        String html = (String) publicArticle("safe-article").getBody().get("bodyHtml");
        assertThat(html).doesNotContain("<script", "<img").contains("&lt;script&gt;");

        var comment = created(comment(reader, id, "<b>hi</b><script>z()</script>"));
        assertThat(comment).containsEntry("body", "<b>hi</b><script>z()</script>"); // plain text, client escapes
    }

    @Test
    void EC34_approvingAStaleVersionIsAConflict() {
        String author = verifiedUser();
        String admin = adminUser();
        Object id = createArticle(author, articleBody("Moving target", "en")).get("publicId");
        Object seen = ok(articleAction(author, id, "submit")).get("version");
        // While the admin reads, the author withdraws, edits and resubmits.
        ok(articleAction(author, id, "withdraw"));
        ok(patchArticle(author, id, Map.of("excerpt", "rewritten")));
        Object fresh = ok(articleAction(author, id, "submit")).get("version");

        assertThat(review(admin, id, "approve", seen, null).getBody()).containsEntry("code", "ARTICLE_VERSION_CONFLICT");
        assertThat(review(admin, id, "reject", seen, "too short").getBody())
                .containsEntry("code", "ARTICLE_VERSION_CONFLICT");
        assertThat(articleStatus(id)).isEqualTo("PENDING_REVIEW");
        assertThat(ok(review(admin, id, "approve", fresh, null))).containsEntry("status", "PUBLISHED");
    }

    @Test
    void EC36_rejectNeedsANote_unchangedResubmitIsAllowed_historyIsKept_andSubmitsAreRateLimited() {
        String author = verifiedUser();
        String admin = adminUser();
        Object id = createArticle(author, articleBody("Try again", "en")).get("publicId");
        Object v = ok(articleAction(author, id, "submit")).get("version");
        assertThat(review(admin, id, "reject", v, null).getBody()).containsEntry("code", "ARTICLE_REVIEW_NOTE_REQUIRED");

        Map<String, Object> rejected = ok(review(admin, id, "reject", v, "Add photos of the soil"));
        assertThat(rejected).containsEntry("status", "REJECTED");
        assertThat(exchange(HttpMethod.GET, "/api/v1/me/articles/" + id, null, bearer(author)).getBody())
                .containsEntry("reviewNote", "Add photos of the soil");
        assertThat(lastMailTo(me(author).get("email").toString()).getText()).contains("Add photos of the soil");

        // Unchanged: an empty PATCH moves REJECTED → DRAFT, then resubmit.
        assertThat(ok(patchArticle(author, id, Map.of()))).containsEntry("status", "DRAFT");
        v = ok(articleAction(author, id, "submit")).get("version");
        ok(review(admin, id, "reject", v, "Still no photos"));
        assertThat(jdbc.queryForList("""
                SELECT note FROM article_reviews WHERE article_id = (SELECT id FROM articles WHERE public_id = ?::uuid)
                ORDER BY id""", String.class, id)).containsExactly("Add photos of the soil", "Still no photos");

        for (int i = 2; i < ArticleService.SUBMITS_PER_DAY; i++) {
            ok(patchArticle(author, id, Map.of()));
            ok(articleAction(author, id, "submit"));
            ok(articleAction(author, id, "withdraw"));
        }
        assertThat(articleAction(author, id, "submit").getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    // ---- comments ----

    @Test
    void verifiedReadersCommentOnPublishedArticles_hiddenCommentsDisappear() {
        String author = verifiedUser();
        String admin = adminUser();
        String reader = verifiedUser();
        Object id = publishedByUser(author, admin, "Talk about it").get("publicId");
        Object draft = createArticle(author, articleBody("Not yet", "en")).get("publicId");

        Map<String, Object> c = created(comment(reader, id, "  Thanks, this helped!  "));
        assertThat(c).containsEntry("body", "Thanks, this helped!");
        assertThat(comment(reader, draft, "early").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(comment(reader, id, " ").getBody()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(http.postForEntity("/api/v1/articles/" + id + "/comments", Map.of("body", "anon"), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        var listed = http.getForEntity("/api/v1/articles/" + id + "/comments", Map.class);
        assertThat(listed.getStatusCode()).as("%s", listed.getBody()).isEqualTo(HttpStatus.OK);
        assertThat(items(listed)).hasSize(1);
        assertThat(exchange(HttpMethod.POST, "/api/v1/admin/comments/" + c.get("id") + "/hide", null, bearer(reader))
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchange(HttpMethod.POST, "/api/v1/admin/comments/" + c.get("id") + "/hide", null, bearer(admin))
                .getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(items(http.getForEntity("/api/v1/articles/" + id + "/comments", Map.class))).isEmpty();
    }

    @Test
    void EC16_commentsAreRateLimited() {
        String author = verifiedUser();
        String admin = adminUser();
        String reader = verifiedUser();
        Object id = publishedByUser(author, admin, "Busy thread").get("publicId");
        for (int i = 0; i < ArticleCommentService.COMMENTS_PER_HOUR; i++) created(comment(reader, id, "c" + i));
        assertThat(comment(reader, id, "one more").getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void articlesAndCommentsCanBeReported() {
        String author = verifiedUser();
        String admin = adminUser();
        String reader = verifiedUser();
        Object id = publishedByUser(author, admin, "Reportable").get("publicId");
        Object commentId = created(comment(author, id, "spam spam")).get("id");

        assertThat(report(reader, "ARTICLE", id.toString()).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(report(reader, "COMMENT", commentId.toString()).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(report(author, "ARTICLE", id.toString()).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(report(author, "COMMENT", commentId.toString()).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private org.springframework.http.ResponseEntity<Map> comment(String token, Object articleId, String text) {
        return exchange(HttpMethod.POST, "/api/v1/articles/" + articleId + "/comments", Map.of("body", text),
                bearer(token));
    }

    private org.springframework.http.ResponseEntity<Map> report(String token, String type, String id) {
        return exchange(HttpMethod.POST, "/api/v1/reports",
                Map.of("targetType", type, "targetId", id, "reason", "SPAM"), bearer(token));
    }

    private org.springframework.http.ResponseEntity<Map> browse(String query) {
        return http.getForEntity("/api/v1/articles?" + query, Map.class);
    }
}
