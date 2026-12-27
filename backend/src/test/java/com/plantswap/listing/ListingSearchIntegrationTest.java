package com.plantswap.listing;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;

/** EC27: Bangla/English/mixed search, partial words and spelling variants; filters and "near" sort. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ListingSearchIntegrationTest extends ListingTestSupport {

    private final Map<String, String> ids = new java.util.HashMap<>();
    private String token;

    @BeforeAll
    void seed() {
        token = verifiedUser();
        var money = swapBody("সুন্দর মানি প্ল্যান্ট");
        money.put("speciesId", speciesId("Money"));
        money.put("description", "লতানো গাছ, টবসহ দেব");
        ids.put("MONEY", createActive(token, money));

        var snake = swapBody("Snake plant pup");
        snake.put("speciesId", speciesId("Snake"));
        ids.put("SNAKE", createActive(token, snake));

        var rose = swapBody("গোলাপের চারা");
        rose.put("speciesId", speciesId("Rose"));
        rose.put("type", "GIVEAWAY");
        ids.put("ROSE", createActive(token, rose));

        var tulsi = swapBody("তুলসী গাছ");
        tulsi.put("speciesId", speciesId("Holy Basil"));
        ids.put("TULSI", createActive(token, tulsi));

        var monstera = swapBody("Monstera cutting");
        monstera.put("speciesText", "মনস্টেরা ডেলিসিওসা");
        ids.put("MONSTERA", createActive(token, monstera));
    }

    @ParameterizedTest(name = "\"{0}\" finds {1}")
    @CsvSource({
        "মানি, MONEY",              // partial Bangla phrase
        "প্ল্যান্ট, MONEY",          // Bangla word inside the title
        "money, MONEY",            // English species name of a Bangla listing
        "Epipremnum, MONEY",       // scientific name
        "মানি plant, MONEY",        // mixed Bangla + English
        "টবসহ, MONEY",              // description
        "মানী, MONEY",              // spelling variant (ী for ি)
        "গোলাপ, ROSE",              // prefix of গোলাপের
        "rose, ROSE",              // English species name
        "তুলশী, TULSI",             // spelling variant (শ for স)
        "snake, SNAKE",
        "SNAKE PLANT, SNAKE",      // case-insensitive, multi-word
        "স্নেক, SNAKE",             // Bangla species name of an English listing
        "মনস্টেরা, MONSTERA",        // free-text species
    })
    void EC27_banglaAndMixedQueries(String q, String expected) {
        assertThat(ids(search("q", q))).as("q=%s", q).contains(ids.get(expected));
    }

    @Test
    void EC27_queriesDoNotMatchUnrelatedListings() {
        assertThat(ids(search("q", "গোলাপ"))).doesNotContain(ids.get("MONEY"), ids.get("SNAKE"));
        assertThat(ids(search("q", "মানি plant"))).doesNotContain(ids.get("ROSE"));
        assertThat(ids(search("q", "50%_off"))).isEmpty(); // LIKE wildcards are literal
    }

    @Test
    void filtersNarrowResults() {
        assertThat(ids(search("type", "GIVEAWAY", "q", "গোলাপ"))).contains(ids.get("ROSE"));
        assertThat(ids(search("type", "SWAP", "q", "গোলাপ"))).doesNotContain(ids.get("ROSE"));
        assertThat(ids(search("speciesId", String.valueOf(speciesId("Snake"))))).contains(ids.get("SNAKE"))
                .doesNotContain(ids.get("MONEY"));
        assertThat(ids(search("plantSize", "LARGE", "q", "snake"))).doesNotContain(ids.get("SNAKE"));
    }

    @Test
    void pagingReportsTotal() {
        var page = search("q", "প্ল্যান্ট", "size", "1");
        assertThat(items(page)).hasSize(1);
        assertThat(((Number) page.getBody().get("total")).longValue()).isGreaterThanOrEqualTo(1);
        assertThat(page.getBody()).containsEntry("size", 1);
    }

    @Test
    void nearSortPutsSameAreaThenNeighboursFirst() {
        String other = verifiedUser();
        Long home = anyAreaId();
        Long neighbour = jdbcNeighbour(home);
        Long far = jdbcFarArea(home);
        String marker = "nearsort" + System.nanoTime();
        // Created oldest → newest: home, far, neighbour — so "newest" and "near" disagree.
        String homeId = createActive(other, withArea(swapBody(marker + " home"), home));
        String farId = createActive(other, withArea(swapBody(marker + " far"), far));
        String neighbourId = createActive(other, withArea(swapBody(marker + " neighbour"), neighbour));

        assertThat(ids(search("q", marker))).containsExactly(neighbourId, farId, homeId);
        var near = search("q", marker, "sort", "near", "fromAreaId", String.valueOf(home));
        assertThat(ids(near)).containsExactly(homeId, neighbourId, farId);
    }

    private static Map<String, Object> withArea(Map<String, Object> body, Long areaId) {
        body.put("areaId", areaId);
        return body;
    }

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    private Long jdbcNeighbour(Long area) {
        return jdbc.queryForObject("SELECT min(neighbour_id) FROM area_neighbours WHERE area_id = ?", Long.class, area);
    }

    private Long jdbcFarArea(Long area) {
        return jdbc.queryForObject("""
                SELECT min(id) FROM areas WHERE id <> ? AND active
                  AND id NOT IN (SELECT neighbour_id FROM area_neighbours WHERE area_id = ?)""", Long.class, area, area);
    }

    private ResponseEntity<Map> search(String... params) {
        var uri = UriComponentsBuilder.fromPath("/api/v1/listings");
        for (int i = 0; i < params.length; i += 2) uri.queryParam(params[i], params[i + 1]);
        URI encoded = uri.encode().build().toUri();
        return http.getForEntity(encoded, Map.class);
    }
}
