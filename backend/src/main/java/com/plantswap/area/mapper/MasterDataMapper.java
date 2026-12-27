package com.plantswap.area.mapper;

import com.plantswap.area.domain.Area;
import com.plantswap.area.domain.ArticleCategory;
import com.plantswap.area.domain.PlantSpecies;
import com.plantswap.area.dto.AreaDto;
import com.plantswap.area.dto.ArticleCategoryDto;
import com.plantswap.area.dto.SpeciesDto;
import java.util.List;
import org.mapstruct.Mapper;

@Mapper
public interface MasterDataMapper {

    AreaDto toDto(Area area);

    List<AreaDto> toAreaDtos(List<Area> areas);

    SpeciesDto toDto(PlantSpecies species);

    List<SpeciesDto> toSpeciesDtos(List<PlantSpecies> species);

    ArticleCategoryDto toDto(ArticleCategory category);

    List<ArticleCategoryDto> toCategoryDtos(List<ArticleCategory> categories);
}
