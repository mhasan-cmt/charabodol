package com.plantswap.listing.repository;

import com.plantswap.listing.domain.ListingEnums.CareLevel;
import com.plantswap.listing.domain.ListingEnums.Size;
import com.plantswap.listing.domain.ListingEnums.Type;
import com.plantswap.moderation.Blocks;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Browse/search over ACTIVE listings (EC27). Returns ordered ids; the service loads the entities.
 *
 * <p>Matching: the whole query against the 'simple' tsvector, OR every word of the query matching
 * somewhere — substring (partial Bangla words), trigram word-similarity (spelling variants), or the
 * picked species' Bangla/English/scientific name (mixed queries like "মানি plant").
 */
@Repository
public class ListingSearch {

    static final int MAX_WORDS = 5;
    static final double WORD_SIMILARITY = 0.5;

    /** {@code viewerId}: the signed-in viewer's internal id, to hide blocked people's listings (EC14). */
    public record Criteria(Type type, Long areaId, Long speciesId, Size size, CareLevel careLevel, String q,
            boolean near, Long fromAreaId, Long ownerId, Long viewerId) {}

    public record Result(List<Long> ids, long total) {}

    private final NamedParameterJdbcTemplate jdbc;

    public ListingSearch(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Result search(Criteria c, int page, int size) {
        var params = new MapSqlParameterSource();
        String where = where(c, params);
        long total = jdbc.queryForObject("SELECT count(*) " + where, params, Long.class);
        if (total == 0) return new Result(List.of(), 0);

        String order = " ORDER BY l.published_at DESC, l.id DESC";
        if (c.near() && c.fromAreaId() != null) {
            params.addValue("fromArea", c.fromAreaId());
            order = """
                     ORDER BY CASE WHEN l.area_id = :fromArea THEN 0
                                   WHEN EXISTS (SELECT 1 FROM area_neighbours n
                                                WHERE n.area_id = :fromArea AND n.neighbour_id = l.area_id) THEN 1
                                   ELSE 2 END,
                              l.published_at DESC, l.id DESC""";
        }
        params.addValue("limit", size).addValue("offset", (long) page * size);
        List<Long> ids = jdbc.queryForList("SELECT l.id " + where + order + " LIMIT :limit OFFSET :offset", params, Long.class);
        return new Result(ids, total);
    }

    private static String where(Criteria c, MapSqlParameterSource p) {
        StringBuilder sql = new StringBuilder("""
                FROM listings l
                JOIN users o ON o.id = l.owner_id AND o.status = 'ACTIVE'
                LEFT JOIN plant_species sp ON sp.id = l.species_id
                WHERE l.status = 'ACTIVE'""");
        if (c.ownerId() != null) filter(sql, p, "l.owner_id", "ownerId", c.ownerId());
        if (c.viewerId() != null) {
            sql.append("\n  AND ").append(Blocks.notBlockedSql("l.owner_id"));
            p.addValue("viewerId", c.viewerId());
        }
        if (c.type() != null) filter(sql, p, "l.type", "type", c.type().name());
        if (c.areaId() != null) filter(sql, p, "l.area_id", "areaId", c.areaId());
        if (c.speciesId() != null) filter(sql, p, "l.species_id", "speciesId", c.speciesId());
        if (c.size() != null) filter(sql, p, "l.size", "size", c.size().name());
        if (c.careLevel() != null) filter(sql, p, "l.care_level", "careLevel", c.careLevel().name());
        List<String> words = words(c.q());
        if (!words.isEmpty()) {
            p.addValue("q", c.q()).addValue("sim", WORD_SIMILARITY);
            List<String> perWord = new ArrayList<>();
            for (int i = 0; i < words.size(); i++) {
                String w = "w" + i;
                String like = "l" + i;
                String word = fold(words.get(i));
                p.addValue(w, word).addValue(like, "%" + escapeLike(word) + "%");
                perWord.add("""
                        (%3$s ILIKE :%2$s OR %4$s ILIKE :%2$s OR %5$s ILIKE :%2$s
                         OR %6$s ILIKE :%2$s OR sp.name_en ILIKE :%2$s OR sp.scientific_name ILIKE :%2$s
                         OR word_similarity(:%1$s, %3$s) > :sim
                         OR word_similarity(:%1$s, %5$s) > :sim
                         OR word_similarity(:%1$s, %6$s) > :sim
                         OR word_similarity(:%1$s, coalesce(sp.name_en, '')) > :sim)""".formatted(w, like,
                        foldSql("l.title"), foldSql("l.description"), foldSql("l.species_text"), foldSql("sp.name_bn")));
            }
            sql.append("\n  AND (l.search_vector @@ plainto_tsquery('simple', :q) OR (")
                    .append(String.join(" AND ", perWord)).append("))");
        }
        return sql.toString();
    }

    private static void filter(StringBuilder sql, MapSqlParameterSource p, String column, String name, Object value) {
        sql.append("\n  AND ").append(column).append(" = :").append(name);
        p.addValue(name, value);
    }

    /**
     * Bangla spelling variants: letters people swap freely (শ/ষ/স, ী/ি, ূ/ু, ণ/ন) fold to one form
     * on both sides, so তুলশী finds তুলসী. Same length in and out, so translate() maps 1:1.
     * ponytail: folded columns can't use the trigram index — fine at city scale; add a stored folded column if search slows.
     */
    static final String FOLD_FROM = "শষীূণ";
    static final String FOLD_TO = "সসিুন";

    static String fold(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            int i = FOLD_FROM.indexOf(c);
            out.append(i < 0 ? c : FOLD_TO.charAt(i));
        }
        return out.toString();
    }

    /** Constants only — no user input reaches this string. */
    private static String foldSql(String column) {
        return "translate(coalesce(" + column + ", ''), '" + FOLD_FROM + "', '" + FOLD_TO + "')";
    }

    static List<String> words(String q) {
        if (q == null || q.isBlank()) return List.of();
        return Arrays.stream(q.trim().split("\\s+")).limit(MAX_WORDS).toList();
    }

    /** ILIKE treats % and _ as wildcards; the default escape character is backslash. */
    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
