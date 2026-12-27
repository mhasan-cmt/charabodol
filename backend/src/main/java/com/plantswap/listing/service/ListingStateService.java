package com.plantswap.listing.service;

import static com.plantswap.listing.domain.ListingEnums.Status.ACTIVE;
import static com.plantswap.listing.domain.ListingEnums.Status.ARCHIVED;
import static com.plantswap.listing.domain.ListingEnums.Status.COMPLETED;
import static com.plantswap.listing.domain.ListingEnums.Status.DRAFT;
import static com.plantswap.listing.domain.ListingEnums.Status.REMOVED;
import static com.plantswap.listing.domain.ListingEnums.Status.RESERVED;

import com.plantswap.common.ApiException;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingEnums.Status;
import java.time.Instant;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** The only place a listing's status changes. Mirrors the table in STATE_MACHINES.md §1. */
@Service
public class ListingStateService {

    public enum Actor { OWNER, SYSTEM, ADMIN }

    private record Edge(Status from, Status to, Actor actor) {}

    private static final Set<Edge> EDGES = Set.of(
            new Edge(DRAFT, ACTIVE, Actor.OWNER),        // publish (needs ≥1 photo)
            new Edge(ACTIVE, RESERVED, Actor.SYSTEM),    // a deal on it is accepted
            new Edge(RESERVED, ACTIVE, Actor.SYSTEM),    // that deal is cancelled/expired
            new Edge(RESERVED, COMPLETED, Actor.SYSTEM), // deal completed
            new Edge(ACTIVE, ARCHIVED, Actor.OWNER),
            new Edge(DRAFT, ARCHIVED, Actor.OWNER),
            // After a disputed deal (EC06) the owner decides; ListingService checks no open deal remains.
            new Edge(RESERVED, ACTIVE, Actor.OWNER),
            new Edge(RESERVED, ARCHIVED, Actor.OWNER));

    public void transition(Listing listing, Status to, Actor actor) {
        Status from = listing.getStatus();
        // Admin removal, or the system removing a deleted account's listings (EC41), from any status.
        boolean adminRemoval = to == REMOVED && (actor == Actor.ADMIN || actor == Actor.SYSTEM) && from != REMOVED;
        if (!adminRemoval && !EDGES.contains(new Edge(from, to, actor))) {
            throw new ApiException(HttpStatus.CONFLICT, "LISTING_INVALID_TRANSITION");
        }
        if (to == ACTIVE && from == DRAFT && listing.getImages().isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "LISTING_PHOTO_REQUIRED");
        }
        listing.changeStatus(to, Instant.now());
    }
}
