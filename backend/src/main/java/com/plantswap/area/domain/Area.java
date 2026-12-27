package com.plantswap.area.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/** Master data; admin CRUD arrives in M8. */
@Entity
@Immutable
@Table(name = "areas")
public class Area {

    @Id
    private Long id;
    private String slug;
    private String nameBn;
    private String nameEn;
    private String zone;
    private int sortOrder;
    private boolean active;

    protected Area() {}

    public Long getId() { return id; }
    public String getSlug() { return slug; }
    public String getNameBn() { return nameBn; }
    public String getNameEn() { return nameEn; }
    public String getZone() { return zone; }
    public int getSortOrder() { return sortOrder; }
    public boolean isActive() { return active; }
}
