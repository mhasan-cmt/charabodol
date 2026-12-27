package com.plantswap.listing.domain;

/**
 * Published (synchronously, inside the transaction) when a listing leaves ACTIVE for good — archived
 * now, removed by an admin in M8. Deals react by declining offers that depend on it (EC02).
 */
public record ListingUnavailableEvent(Long listingId) {}
