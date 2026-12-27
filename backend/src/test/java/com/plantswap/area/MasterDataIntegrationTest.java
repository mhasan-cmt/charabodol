package com.plantswap.area;

import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.AbstractIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class MasterDataIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @SuppressWarnings("unchecked")
    void areasAreSeededInBothLanguagesAndPublic() {
        List<Map<String, Object>> areas = http.getForObject("/api/v1/areas", List.class);
        assertThat(areas).hasSizeGreaterThanOrEqualTo(50);
        assertThat(areas).anySatisfy(a -> assertThat(a).containsEntry("slug", "mirpur").containsEntry("nameBn", "মিরপুর"));
        assertThat(areas).allSatisfy(a -> assertThat(a).containsKeys("nameBn", "nameEn", "zone"));
    }

    @Test
    void neighbourLinksAreSymmetricAndEveryAreaHasOne() {
        Integer asymmetric = jdbc.queryForObject("""
                SELECT count(*) FROM area_neighbours n
                WHERE NOT EXISTS (SELECT 1 FROM area_neighbours r WHERE r.area_id = n.neighbour_id AND r.neighbour_id = n.area_id)
                """, Integer.class);
        Integer isolated = jdbc.queryForObject(
                "SELECT count(*) FROM areas a WHERE NOT EXISTS (SELECT 1 FROM area_neighbours n WHERE n.area_id = a.id)",
                Integer.class);
        assertThat(asymmetric).isZero();
        assertThat(isolated).isZero();
    }

    @Test
    @SuppressWarnings("unchecked")
    void speciesSearchMatchesBanglaEnglishAndScientificNames() {
        assertThat(http.getForObject("/api/v1/species", List.class)).hasSizeGreaterThanOrEqualTo(100);
        assertThat(slugs("/api/v1/species?q=গোলাপ")).first().isEqualTo("rose");
        assertThat(slugs("/api/v1/species?q=money")).contains("money-plant");
        assertThat(slugs("/api/v1/species?q=Monstera deliciosa")).first().isEqualTo("monstera");
    }

    @SuppressWarnings("unchecked")
    private List<String> slugs(String url) {
        List<Map<String, Object>> list = http.getForObject(url, List.class);
        return list.stream().map(m -> (String) m.get("slug")).toList();
    }
}
