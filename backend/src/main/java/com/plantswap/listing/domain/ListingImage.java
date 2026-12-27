package com.plantswap.listing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "listing_images")
public class ListingImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id")
    private Listing listing;

    private String storageKey;
    private String thumbKey;
    private int width;
    private int height;
    private int position;

    protected ListingImage() {}

    ListingImage(Listing listing, String storageKey, String thumbKey, int width, int height, int position) {
        this.listing = listing;
        this.storageKey = storageKey;
        this.thumbKey = thumbKey;
        this.width = width;
        this.height = height;
        this.position = position;
    }

    public Long getId() { return id; }
    public String getStorageKey() { return storageKey; }
    public String getThumbKey() { return thumbKey; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int getPosition() { return position; }

    void setPosition(int position) { this.position = position; }
}
