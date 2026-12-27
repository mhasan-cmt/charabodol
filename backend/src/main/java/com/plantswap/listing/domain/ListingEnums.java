package com.plantswap.listing.domain;

/** Namespace for the listing enums; values match the CHECK constraints in V4__listings.sql. */
public final class ListingEnums {

    private ListingEnums() {}

    public enum Type { SWAP, GIVEAWAY, SELL }

    public enum Status { DRAFT, ACTIVE, RESERVED, COMPLETED, ARCHIVED, REMOVED }

    public enum Size { SMALL, MEDIUM, LARGE }

    public enum CareLevel { EASY, MODERATE, EXPERT }

    public enum Light { LOW, MEDIUM, BRIGHT_INDIRECT, DIRECT }
}
