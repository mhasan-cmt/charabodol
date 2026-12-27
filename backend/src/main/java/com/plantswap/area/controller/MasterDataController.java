package com.plantswap.area.controller;

import com.plantswap.area.dto.AreaDto;
import com.plantswap.area.dto.ArticleCategoryDto;
import com.plantswap.area.dto.SpeciesDto;
import com.plantswap.area.mapper.MasterDataMapper;
import com.plantswap.area.repository.AreaRepository;
import com.plantswap.area.repository.ArticleCategoryRepository;
import com.plantswap.area.repository.PlantSpeciesRepository;
import com.plantswap.common.Normalize;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only master data; no service layer until there is logic to put in one. */
@RestController
@RequestMapping("/api/v1")
public class MasterDataController {

    private final AreaRepository areas;
    private final PlantSpeciesRepository species;
    private final ArticleCategoryRepository categories;
    private final MasterDataMapper mapper;

    public MasterDataController(AreaRepository areas, PlantSpeciesRepository species,
            ArticleCategoryRepository categories, MasterDataMapper mapper) {
        this.areas = areas;
        this.categories = categories;
        this.species = species;
        this.mapper = mapper;
    }

    @GetMapping("/areas")
    public List<AreaDto> areas() {
        return mapper.toAreaDtos(areas.findByActiveTrueOrderBySortOrder());
    }

    @GetMapping("/species")
    public List<SpeciesDto> species(@RequestParam(required = false) String q) {
        String query = Normalize.text(q);
        return mapper.toSpeciesDtos(query == null ? species.findByActiveTrueOrderByNameEn() : species.search(query));
    }

    @GetMapping("/article-categories")
    public List<ArticleCategoryDto> articleCategories() {
        return mapper.toCategoryDtos(categories.findAllByOrderById());
    }
}
