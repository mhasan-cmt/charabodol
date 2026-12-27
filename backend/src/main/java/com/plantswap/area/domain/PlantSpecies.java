package com.plantswap.area.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "plant_species")
public class PlantSpecies {

    @Id
    private Long id;
    private String slug;
    private String nameBn;
    private String nameEn;
    private String scientificName;
    private String careLevelDefault;
    private boolean active;

    protected PlantSpecies() {}

    public Long getId() { return id; }
    public String getSlug() { return slug; }
    public String getNameBn() { return nameBn; }
    public String getNameEn() { return nameEn; }
    public String getScientificName() { return scientificName; }
    public String getCareLevelDefault() { return careLevelDefault; }
    public boolean isActive() { return active; }
}
