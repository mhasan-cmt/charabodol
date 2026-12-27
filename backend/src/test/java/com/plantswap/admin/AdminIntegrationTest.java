package com.plantswap.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.article.ArticleTestSupport;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Admin panel API, EC07 (suspension) and EC41 (account deletion). */
class AdminIntegrationTest extends ArticleTestSupport {

    @Test
    void nonAdminsGetForbiddenEverywhere() {
        String user = verifiedUser();
        for (String path : List.of("/stats", "/reports", "/users", "/listings", "/areas", "/species", "/article-categories")) {
            assertThat(admin(user, HttpMethod.GET, path, null).getStatusCode()).as(path).isEqualTo(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void statsCountTheQueues() {
        String admin = adminUser();
        String owner = verifiedUser();
        String reporter = verifiedUser();
        report(reporter, "LISTING", swap(owner, "Counted"));
        Map<String, Object> stats = ok(admin(admin, HttpMethod.GET, "/stats", null));
        assertThat(((Number) stats.get("openReports")).longValue()).isPositive();
        assertThat(((Number) stats.get("activeListings")).longValue()).isPositive();
        assertThat(stats).containsKey("dealsByStatus");
    }

    // ---- EC07 ----

    @Test
    void EC07_suspensionEndsOpenDealsReleasesListingsHidesTheirPlantsAndLocksThemOut() {
        String admin = adminUser();
        String bad = verifiedUser();
        String partner = verifiedUser();
        String other = verifiedUser();
        String badPlant = swap(bad, "Bad");
        String partnerPlant = swap(partner, "Partner");
        String accepted = newDeal(partner, badPlant, partnerPlant);
        ok(act(bad, accepted, "accept", null)); // both listings RESERVED
        String pending = newDeal(bad, swap(other, "Other"), swap(bad, "Bad two"));
        String badId = publicIdOf(bad);
        String partnerId = publicIdOf(partner);

        assertThat(admin(admin, HttpMethod.POST, "/users/" + badId + "/suspend", null).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(dealStatus(accepted)).isEqualTo("CANCELLED");
        assertThat(dealStatus(pending)).isEqualTo("DECLINED");
        assertThat(jdbc.queryForObject("SELECT cancel_reason FROM deals WHERE public_id = ?::uuid", String.class, accepted))
                .isEqualTo("USER_SUSPENDED");
        assertThat(listingStatus(partnerPlant)).isEqualTo("ACTIVE"); // the partner gets their plant back
        assertThat(notificationsOf(partnerId, "DEAL_CANCELLED")).isEqualTo(1);
        assertThat(notificationsOf(badId, "DEAL_CANCELLED")).isZero(); // suspended people aren't notified

        assertThat(http.getForEntity("/api/v1/listings/" + badPlant, Map.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(ids(http.getForEntity("/api/v1/listings?size=50", Map.class))).doesNotContain(badPlant);
        assertThat(exchange(HttpMethod.GET, "/api/v1/me", null, bearer(bad)).getBody())
                .containsEntry("code", "AUTH_ACCOUNT_SUSPENDED");

        ok204(admin(admin, HttpMethod.POST, "/users/" + partnerId + "/suspend", null));
        ok204(admin(admin, HttpMethod.POST, "/users/" + partnerId + "/unsuspend", null));
        assertThat(http.getForEntity("/api/v1/listings/" + partnerPlant, Map.class).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void adminsCannotBeSuspended() {
        String admin = adminUser();
        String other = adminUser();
        assertThat(admin(admin, HttpMethod.POST, "/users/" + publicIdOf(other) + "/suspend", null).getBody())
                .containsEntry("code", "ADMIN_CANNOT_SUSPEND_ADMIN");
        assertThat(admin(admin, HttpMethod.POST, "/users/" + publicIdOf(admin) + "/suspend", null).getBody())
                .containsEntry("code", "ADMIN_CANNOT_SUSPEND_ADMIN");
    }

    @Test
    void usersListSearchesByNameOrEmailAndShowsSharedIps() {
        String admin = adminUser();
        String user = verifiedUser();
        String email = (String) me(user).get("email");
        var page = admin(admin, HttpMethod.GET, "/users?q=" + email, null);
        assertThat(items(page)).singleElement().satisfies(u -> {
            assertThat(u).containsEntry("email", email).containsEntry("status", "ACTIVE");
            assertThat(((Number) u.get("sameIpAccounts")).longValue()).isPositive(); // every test signs up from 127.0.0.1
        });
    }

    // ---- listings ----

    @Test
    void removingAReservedListingCancelsItsDealAndReleasesThePartnersPlant() {
        String admin = adminUser();
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target = swap(owner, "Removed");
        String offered = swap(requester, "Offered");
        String deal = newDeal(requester, target, offered);
        ok(act(owner, deal, "accept", null));

        ok204(admin(admin, HttpMethod.POST, "/listings/" + target + "/remove", null));
        assertThat(listingStatus(target)).isEqualTo("REMOVED");
        assertThat(dealStatus(deal)).isEqualTo("CANCELLED");
        assertThat(listingStatus(offered)).isEqualTo("ACTIVE");
        assertThat(items(admin(admin, HttpMethod.GET, "/listings?status=REMOVED&q=Removed", null)))
                .anySatisfy(l -> assertThat(l).containsEntry("publicId", target));
    }

    // ---- reports ----

    @Test
    void removingReportedContentClosesEveryOpenReportOnIt() {
        String admin = adminUser();
        String owner = verifiedUser();
        String a = verifiedUser();
        String b = verifiedUser();
        String listing = swap(owner, "Scammy");
        report(a, "LISTING", listing);
        report(b, "LISTING", listing);

        List<Map<String, Object>> open = items(admin(admin, HttpMethod.GET, "/reports?size=50", null)).stream()
                .filter(r -> listing.equals(r.get("targetRef"))).toList();
        assertThat(open).hasSize(2).allSatisfy(r -> assertThat(r)
                .containsEntry("preview", "Plant Scammy").containsEntry("targetLink", "/listings/" + listing)
                .containsEntry("targetOwnerId", publicIdOf(owner)));

        ok204(action(admin, open.getFirst().get("id"), "REMOVE_CONTENT", "price scam"));
        assertThat(listingStatus(listing)).isEqualTo("REMOVED");
        assertThat(jdbc.queryForList("""
                SELECT status FROM reports WHERE target_type = 'LISTING'
                AND target_id = (SELECT id FROM listings WHERE public_id = ?::uuid)""", String.class, listing))
                .containsOnly("ACTIONED");
        assertThat(action(admin, open.get(1).get("id"), "DISMISS", null).getBody())
                .containsEntry("code", "REPORT_ALREADY_HANDLED");
    }

    @Test
    void aRemovedMessageLosesItsTextForBothSides() {
        String admin = adminUser();
        String owner = verifiedUser();
        String asker = verifiedUser();
        String c = conversation(asker, swap(owner, "Chatty"));
        Object messageId = sent(sendText(owner, c, "send money first", null)).get("id");
        report(asker, "MESSAGE", messageId.toString());
        long reportId = reportIdFor("MESSAGE", messageId.toString());

        ok204(action(admin, reportId, "REMOVE_CONTENT", null));
        Map<String, Object> removed = history(asker, c, null).stream()
                .filter(m -> messageId.equals(m.get("id"))).findFirst().orElseThrow();
        assertThat(removed).containsEntry("removed", true).containsEntry("body", null);
    }

    @Test
    void suspendingFromAReportAndDismissing() {
        String admin = adminUser();
        String rude = verifiedUser();
        String victim = verifiedUser();
        String rudeId = publicIdOf(rude);
        report(victim, "USER", rudeId);
        long reportId = reportIdFor("USER", rudeId);
        assertThat(action(admin, reportId, "REMOVE_CONTENT", null).getBody())
                .containsEntry("code", "REPORT_ACTION_NOT_APPLICABLE");
        ok204(action(admin, reportId, "SUSPEND_USER", "abusive in chat"));
        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE public_id = ?::uuid", String.class, rudeId))
                .isEqualTo("SUSPENDED");

        String innocent = verifiedUser();
        report(victim, "USER", publicIdOf(innocent));
        ok204(action(admin, reportIdFor("USER", publicIdOf(innocent)), "DISMISS", "not a violation"));
        assertThat(items(admin(admin, HttpMethod.GET, "/reports?status=DISMISSED", null)))
                .anySatisfy(r -> assertThat(r).containsEntry("resolutionNote", "not a violation"));
    }

    // ---- master data ----

    @Test
    void masterDataCanBeAddedRenamedAndSwitchedOff() {
        String admin = adminUser();
        // Areas made here have no neighbours, which MasterDataIntegrationTest forbids: clean up before and after.
        jdbc.update("DELETE FROM areas WHERE slug LIKE 'test-area-%'");
        String slug = "test-area-" + System.nanoTime();
        Map<String, Object> area = new HashMap<>(Map.of("slug", slug, "nameBn", "টেস্ট", "nameEn", "Test", "zone", "NORTH",
                "sortOrder", 999, "active", true));
        Map<String, Object> created = created(admin(admin, HttpMethod.POST, "/areas", area));
        assertThat(publicSlugs("/api/v1/areas")).contains(slug);

        area.put("active", false);
        ok(admin(admin, HttpMethod.PUT, "/areas/" + created.get("id"), area));
        assertThat(publicSlugs("/api/v1/areas")).doesNotContain(slug);
        assertThat(admin(admin, HttpMethod.POST, "/areas", area).getStatusCode()).isEqualTo(HttpStatus.CONFLICT); // slug taken
        Map<String, Object> badSlug = new HashMap<>(area);
        badSlug.put("slug", "Bad Slug");
        assertThat(admin(admin, HttpMethod.POST, "/areas", badSlug).getBody())
                .containsEntry("code", "VALIDATION_FAILED");

        Map<String, Object> species = created(admin(admin, HttpMethod.POST, "/species", Map.of("slug", "test-sp-" + System.nanoTime(),
                "nameBn", "টেস্ট গাছ", "nameEn", "Test plant", "careLevelDefault", "EASY", "active", true)));
        assertThat(species).containsEntry("nameEn", "Test plant");

        Map<String, Object> cat = created(admin(admin, HttpMethod.POST, "/article-categories",
                Map.of("slug", "test-cat-" + System.nanoTime(), "nameBn", "টেস্ট", "nameEn", "Test")));
        ok204(admin(admin, HttpMethod.DELETE, "/article-categories/" + cat.get("id"), null));
        jdbc.update("DELETE FROM areas WHERE slug LIKE 'test-area-%'");
    }

    @Test
    void aCategoryInUseCannotBeDeleted() {
        String admin = adminUser();
        String author = verifiedUser();
        createArticle(author, articleBody("Uses category one", "en"));
        assertThat(admin(admin, HttpMethod.DELETE, "/article-categories/1", null).getBody())
                .containsEntry("code", "CATEGORY_IN_USE");
    }

    // ---- EC41 ----

    @Test
    void EC41_deletingAnAccountEndsDealsRemovesListingsAndErasesPersonalData() {
        String leaver = verifiedUser();
        String partner = verifiedUser();
        String email = (String) me(leaver).get("email");
        String leaverId = publicIdOf(leaver);
        String plant = swap(leaver, "Leaving");
        String partnerPlant = swap(partner, "Staying");
        String deal = newDeal(partner, plant, partnerPlant);
        ok(act(leaver, deal, "accept", null));
        String c = conversation(partner, swap(leaver, "Chat"));
        sent(sendText(leaver, c, "hello from me", null));
        String kept = (String) createArticle(leaver, articleBody("Kept article", "en")).get("publicId");

        assertThat(deleteMe(leaver, "wrong-password", false).getBody()).containsEntry("code", "AUTH_INVALID_CREDENTIALS");
        assertThat(deleteMe(leaver, PASSWORD, false).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(dealStatus(deal)).isEqualTo("CANCELLED");
        assertThat(listingStatus(partnerPlant)).isEqualTo("ACTIVE");
        assertThat(listingStatus(plant)).isEqualTo("REMOVED");
        assertThat(login(email, PASSWORD).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exchange(HttpMethod.GET, "/api/v1/me", null, bearer(leaver)).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(http.getForEntity("/api/v1/users/" + leaverId, Map.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT email, display_name, phone, signup_ip, status FROM users WHERE public_id = ?::uuid", leaverId);
        assertThat(row.get("email").toString()).endsWith("@deleted.invalid");
        assertThat(row).containsEntry("display_name", "").containsEntry("phone", null)
                .containsEntry("signup_ip", null).containsEntry("status", "DELETED");
        assertThat(history(partner, c, null)).anySatisfy(m -> assertThat(m).containsEntry("body", "hello from me"));
        assertThat(articleStatus(kept)).isEqualTo("DRAFT"); // kept, author anonymised by the empty name

    }

    @Test
    void EC41_articlesGoTooWhenTheUserAsks() {
        String leaver = verifiedUser();
        Object id = createArticle(leaver, articleBody("Gone article", "en")).get("publicId");
        assertThat(deleteMe(leaver, PASSWORD, true).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM articles WHERE public_id = ?::uuid", Integer.class, id)).isZero();
    }

    // ---- helpers ----

    private ResponseEntity<Map> admin(String token, HttpMethod method, String path, Object body) {
        return exchange(method, "/api/v1/admin" + path, body, bearer(token));
    }

    private ResponseEntity<Map> action(String admin, Object reportId, String action, String note) {
        Map<String, Object> body = new HashMap<>();
        body.put("action", action);
        if (note != null) body.put("note", note);
        return admin(admin, HttpMethod.POST, "/reports/" + reportId + "/action", body);
    }

    private void report(String token, String type, String id) {
        var res = exchange(HttpMethod.POST, "/api/v1/reports",
                Map.of("targetType", type, "targetId", id, "reason", "SCAM"), bearer(token));
        assertThat(res.getStatusCode()).as("%s", res.getBody()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    private long reportIdFor(String type, String ref) {
        String table = switch (type) {
            case "USER" -> "users";
            case "LISTING" -> "listings";
            default -> null;
        };
        String target = table == null ? "?::bigint" : "(SELECT id FROM " + table + " WHERE public_id = ?::uuid)";
        return jdbc.queryForObject("SELECT max(id) FROM reports WHERE target_type = ? AND target_id = " + target,
                Long.class, type, ref);
    }

    private ResponseEntity<Map> deleteMe(String token, String password, boolean deleteArticles) {
        return exchange(HttpMethod.DELETE, "/api/v1/me", Map.of("password", password, "deleteArticles", deleteArticles),
                bearer(token));
    }

    private int notificationsOf(String userPublicId, String type) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM notifications n JOIN users u ON u.id = n.user_id
                WHERE u.public_id = ?::uuid AND n.type = ?""", Integer.class, userPublicId, type);
    }

    @SuppressWarnings("unchecked")
    private List<Object> publicSlugs(String path) {
        List<Map<String, Object>> rows = http.getForObject(path, List.class);
        return rows.stream().map(r -> r.get("slug")).toList();
    }

    private static void ok204(ResponseEntity<Map> res) {
        assertThat(res.getStatusCode()).as("%s", res.getBody()).isEqualTo(HttpStatus.NO_CONTENT);
    }
}
