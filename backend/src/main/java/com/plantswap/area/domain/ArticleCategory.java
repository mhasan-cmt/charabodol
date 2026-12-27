package com.plantswap.area.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "article_categories")
public class ArticleCategory {

    @Id
    private Long id;
    private String slug;
    private String nameBn;
    private String nameEn;

    protected ArticleCategory() {}

    public Long getId() { return id; }
    public String getSlug() { return slug; }
    public String getNameBn() { return nameBn; }
    public String getNameEn() { return nameEn; }
}
