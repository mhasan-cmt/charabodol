package com.plantswap.area.repository;

import com.plantswap.area.domain.PlantSpecies;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PlantSpeciesRepository extends JpaRepository<PlantSpecies, Long> {

    List<PlantSpecies> findByActiveTrueOrderByNameEn();

    /** Substring or trigram match on Bangla, English and scientific names, best match first. Full EC27 in M3. */
    @Query(value = """
            SELECT * FROM plant_species
            WHERE active AND (
                  name_bn ILIKE '%' || :q || '%' OR name_en ILIKE '%' || :q || '%'
               OR scientific_name ILIKE '%' || :q || '%'
               OR similarity(name_bn, :q) > 0.3 OR similarity(name_en, :q) > 0.3)
            ORDER BY greatest(similarity(name_bn, :q), similarity(name_en, :q),
                              similarity(coalesce(scientific_name, ''), :q)) DESC, name_en
            LIMIT 20
            """, nativeQuery = true)
    List<PlantSpecies> search(String q);
}
