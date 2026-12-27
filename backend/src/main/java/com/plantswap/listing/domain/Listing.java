package com.plantswap.listing.domain;

import com.plantswap.area.domain.Area;
import com.plantswap.area.domain.PlantSpecies;
import com.plantswap.listing.domain.ListingEnums.CareLevel;
import com.plantswap.listing.domain.ListingEnums.Light;
import com.plantswap.listing.domain.ListingEnums.Size;
import com.plantswap.listing.domain.ListingEnums.Status;
import com.plantswap.listing.domain.ListingEnums.Type;
import com.plantswap.user.domain.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "listings")
public class Listing {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private UUID publicId = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", updatable = false)
    private User owner;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private Type type;

    @Enumerated(EnumType.STRING)
    private Status status = Status.DRAFT;

    private String title;
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "species_id")
    private PlantSpecies species;

    private String speciesText;

    @Enumerated(EnumType.STRING)
    private Size size;

    private boolean potIncluded;

    @Enumerated(EnumType.STRING)
    private CareLevel careLevel;

    @Enumerated(EnumType.STRING)
    private Light light;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "area_id")
    private Area area;

    private String lookingFor;
    private boolean openToOffers;
    private Integer price;          // SELL only, whole taka
    private Integer deliveryCharge; // null = no home delivery

    @Column(insertable = false, updatable = false)
    private long viewCount;

    private Instant publishedAt;

    @Version
    private int version; // EC01: optimistic lock for concurrent reservations (M4)

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    @OneToMany(mappedBy = "listing", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<ListingImage> images = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "listing_wanted_species",
            joinColumns = @JoinColumn(name = "listing_id"),
            inverseJoinColumns = @JoinColumn(name = "species_id"))
    private Set<PlantSpecies> wantedSpecies = new HashSet<>();

    protected Listing() {}

    public Listing(User owner, Type type) {
        this.owner = owner;
        this.type = type;
    }

    public boolean isOwnedBy(UUID userPublicId) {
        return owner.getPublicId().equals(userPublicId);
    }

    public ListingImage addImage(String storageKey, String thumbKey, int width, int height) {
        int next = images.stream().mapToInt(ListingImage::getPosition).max().orElse(-1) + 1;
        ListingImage image = new ListingImage(this, storageKey, thumbKey, width, height, next);
        images.add(image);
        return image;
    }

    public void removeImage(ListingImage image) {
        images.remove(image);
    }

    /** Positions follow the given order; the caller has checked it is a permutation of the current ids. */
    public void reorderImages(List<Long> imageIds) {
        for (ListingImage image : images) image.setPosition(imageIds.indexOf(image.getId()));
        images.sort((a, b) -> Integer.compare(a.getPosition(), b.getPosition()));
    }

    /** Only {@code ListingStateService} calls this (STATE_MACHINES §1). */
    public void changeStatus(Status to, Instant now) {
        if (to == Status.ACTIVE && publishedAt == null) publishedAt = now;
        this.status = to;
    }

    public Long getId() { return id; }
    public UUID getPublicId() { return publicId; }
    public User getOwner() { return owner; }
    public Type getType() { return type; }
    public Status getStatus() { return status; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public PlantSpecies getSpecies() { return species; }
    public String getSpeciesText() { return speciesText; }
    public Size getSize() { return size; }
    public boolean isPotIncluded() { return potIncluded; }
    public CareLevel getCareLevel() { return careLevel; }
    public Light getLight() { return light; }
    public Area getArea() { return area; }
    public String getLookingFor() { return lookingFor; }
    public boolean isOpenToOffers() { return openToOffers; }
    public Integer getPrice() { return price; }
    public Integer getDeliveryCharge() { return deliveryCharge; }
    public long getViewCount() { return viewCount; }
    public Instant getPublishedAt() { return publishedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<ListingImage> getImages() { return images; }
    public Set<PlantSpecies> getWantedSpecies() { return wantedSpecies; }

    public void setTitle(String title) { this.title = title; }
    public void setDescription(String description) { this.description = description; }
    public void setSpecies(PlantSpecies species) { this.species = species; }
    public void setSpeciesText(String speciesText) { this.speciesText = speciesText; }
    public void setSize(Size size) { this.size = size; }
    public void setPotIncluded(boolean potIncluded) { this.potIncluded = potIncluded; }
    public void setCareLevel(CareLevel careLevel) { this.careLevel = careLevel; }
    public void setLight(Light light) { this.light = light; }
    public void setArea(Area area) { this.area = area; }
    public void setLookingFor(String lookingFor) { this.lookingFor = lookingFor; }
    public void setOpenToOffers(boolean openToOffers) { this.openToOffers = openToOffers; }
    public void setPrice(Integer price) { this.price = price; }
    public void setDeliveryCharge(Integer deliveryCharge) { this.deliveryCharge = deliveryCharge; }

    public void setWantedSpecies(Set<PlantSpecies> wanted) {
        wantedSpecies.clear();
        wantedSpecies.addAll(wanted);
    }
}
