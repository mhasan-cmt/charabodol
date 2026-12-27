package com.plantswap.admin;

import com.plantswap.common.ApiException;
import com.plantswap.user.service.UserService;
import java.lang.reflect.RecordComponent;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Areas, species and article categories. Areas and species are switched off with {@code active}
 * rather than deleted (listings point at them); a category can only be deleted while unused.
 * Duplicate slugs surface as 409 CONFLICT from the unique index.
 */
@Service
@Transactional
public class AdminMasterDataService {

    private final NamedParameterJdbcTemplate jdbc;
    private final UserService users;

    public AdminMasterDataService(NamedParameterJdbcTemplate jdbc, UserService users) {
        this.jdbc = jdbc;
        this.users = users;
    }

    // ---- areas ----

    @Transactional(readOnly = true)
    public List<AdminDtos.Area> areas(UUID adminId) {
        users.admin(adminId);
        return jdbc.query("SELECT id, slug, name_bn, name_en, zone, sort_order, active FROM areas ORDER BY sort_order, id",
                new DataClassRowMapper<>(AdminDtos.Area.class));
    }

    public AdminDtos.Area saveArea(UUID adminId, Long id, AdminDtos.Area a) {
        users.admin(adminId);
        var p = params(a, id);
        Long saved = id == null
                ? jdbc.queryForObject("""
                        INSERT INTO areas (slug, name_bn, name_en, zone, sort_order, active)
                        VALUES (:slug, :nameBn, :nameEn, :zone, :sortOrder, :active) RETURNING id""", p, Long.class)
                : updated(jdbc.update("""
                        UPDATE areas SET slug = :slug, name_bn = :nameBn, name_en = :nameEn, zone = :zone,
                        sort_order = :sortOrder, active = :active WHERE id = :id""", p), id);
        return jdbc.queryForObject("SELECT id, slug, name_bn, name_en, zone, sort_order, active FROM areas WHERE id = :id",
                new MapSqlParameterSource("id", saved), new DataClassRowMapper<>(AdminDtos.Area.class));
    }

    // ---- species ----

    @Transactional(readOnly = true)
    public List<AdminDtos.Species> species(UUID adminId) {
        users.admin(adminId);
        return jdbc.query("""
                SELECT id, slug, name_bn, name_en, scientific_name, care_level_default, active
                FROM plant_species ORDER BY name_en""", new DataClassRowMapper<>(AdminDtos.Species.class));
    }

    public AdminDtos.Species saveSpecies(UUID adminId, Long id, AdminDtos.Species s) {
        users.admin(adminId);
        var p = params(s, id);
        Long saved = id == null
                ? jdbc.queryForObject("""
                        INSERT INTO plant_species (slug, name_bn, name_en, scientific_name, care_level_default, active)
                        VALUES (:slug, :nameBn, :nameEn, :scientificName, :careLevelDefault, :active) RETURNING id""",
                        p, Long.class)
                : updated(jdbc.update("""
                        UPDATE plant_species SET slug = :slug, name_bn = :nameBn, name_en = :nameEn,
                        scientific_name = :scientificName, care_level_default = :careLevelDefault, active = :active
                        WHERE id = :id""", p), id);
        return jdbc.queryForObject("""
                SELECT id, slug, name_bn, name_en, scientific_name, care_level_default, active
                FROM plant_species WHERE id = :id""", new MapSqlParameterSource("id", saved),
                new DataClassRowMapper<>(AdminDtos.Species.class));
    }

    // ---- article categories ----

    @Transactional(readOnly = true)
    public List<AdminDtos.Category> categories(UUID adminId) {
        users.admin(adminId);
        return jdbc.query("SELECT id, slug, name_bn, name_en FROM article_categories ORDER BY id",
                new DataClassRowMapper<>(AdminDtos.Category.class));
    }

    public AdminDtos.Category saveCategory(UUID adminId, Long id, AdminDtos.Category c) {
        users.admin(adminId);
        var p = params(c, id);
        Long saved = id == null
                ? jdbc.queryForObject("""
                        INSERT INTO article_categories (slug, name_bn, name_en) VALUES (:slug, :nameBn, :nameEn)
                        RETURNING id""", p, Long.class)
                : updated(jdbc.update("""
                        UPDATE article_categories SET slug = :slug, name_bn = :nameBn, name_en = :nameEn
                        WHERE id = :id""", p), id);
        return jdbc.queryForObject("SELECT id, slug, name_bn, name_en FROM article_categories WHERE id = :id",
                new MapSqlParameterSource("id", saved), new DataClassRowMapper<>(AdminDtos.Category.class));
    }

    public void deleteCategory(UUID adminId, long id) {
        users.admin(adminId);
        var p = new MapSqlParameterSource("id", id);
        if (jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM articles WHERE category_id = :id)", p, Boolean.class)) {
            throw new ApiException(HttpStatus.CONFLICT, "CATEGORY_IN_USE");
        }
        if (jdbc.update("DELETE FROM article_categories WHERE id = :id", p) == 0) throw AdminService.notFound();
    }

    // ---- helpers ----

    /** Record components as named parameters; {@code :id} comes from the path, never the body. */
    private static MapSqlParameterSource params(Record r, Long id) {
        var p = new MapSqlParameterSource();
        try {
            for (RecordComponent c : r.getClass().getRecordComponents()) p.addValue(c.getName(), c.getAccessor().invoke(r));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return p.addValue("id", id);
    }

    private static Long updated(int rows, long id) {
        if (rows == 0) throw AdminService.notFound();
        return id;
    }
}
