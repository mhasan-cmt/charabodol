package com.plantswap.area.repository;

import com.plantswap.area.domain.ArticleCategory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArticleCategoryRepository extends JpaRepository<ArticleCategory, Long> {

    List<ArticleCategory> findAllByOrderById();
}
