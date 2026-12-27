package com.plantswap.listing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plantswap.common.ApiException;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingEnums.Status;
import com.plantswap.listing.domain.ListingEnums.Type;
import com.plantswap.listing.service.ListingStateService;
import com.plantswap.listing.service.ListingStateService.Actor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Every row of STATE_MACHINES §1, plus every other (from, to, actor) combination as illegal. */
class ListingStateServiceTest {

    private final ListingStateService state = new ListingStateService();

    private static final Set<String> LEGAL = Set.of(
            "DRAFT>ACTIVE>OWNER", "ACTIVE>RESERVED>SYSTEM", "RESERVED>ACTIVE>SYSTEM", "RESERVED>COMPLETED>SYSTEM",
            "ACTIVE>ARCHIVED>OWNER", "DRAFT>ARCHIVED>OWNER",
            "RESERVED>ACTIVE>OWNER", "RESERVED>ARCHIVED>OWNER"); // after a disputed deal (EC06)

    @ParameterizedTest
    @CsvSource({
        "DRAFT, ACTIVE, OWNER", "ACTIVE, RESERVED, SYSTEM", "RESERVED, ACTIVE, SYSTEM",
        "RESERVED, COMPLETED, SYSTEM", "ACTIVE, ARCHIVED, OWNER", "DRAFT, ARCHIVED, OWNER",
        "RESERVED, ACTIVE, OWNER", "RESERVED, ARCHIVED, OWNER"
    })
    void legalTransitions(Status from, Status to, Actor actor) {
        Listing l = listing(from, true);
        state.transition(l, to, actor);
        assertThat(l.getStatus()).isEqualTo(to);
    }

    /** Admin removal, and the system removing a deleted account's listings (EC41). */
    @Test
    void adminAndSystemCanRemoveFromAnyStatusExceptRemoved() {
        for (Actor actor : new Actor[] {Actor.ADMIN, Actor.SYSTEM}) {
            for (Status from : Status.values()) {
                Listing l = listing(from, true);
                if (from == Status.REMOVED) {
                    assertIllegal(l, Status.REMOVED, actor);
                } else {
                    state.transition(l, Status.REMOVED, actor);
                    assertThat(l.getStatus()).isEqualTo(Status.REMOVED);
                }
            }
        }
    }

    @Test
    void everyOtherCombinationIsIllegal() {
        List<String> checked = new ArrayList<>();
        for (Status from : Status.values()) {
            for (Status to : Status.values()) {
                for (Actor actor : Actor.values()) {
                    boolean adminRemoval = to == Status.REMOVED && actor != Actor.OWNER && from != Status.REMOVED;
                    if (adminRemoval || LEGAL.contains(from + ">" + to + ">" + actor)) continue;
                    assertIllegal(listing(from, true), to, actor);
                    checked.add(from + ">" + to);
                }
            }
        }
        assertThat(checked).hasSize(6 * 6 * 3 - LEGAL.size() - 10); // minus 5 admin + 5 system removals
    }

    @Test
    void publishNeedsAPhoto() {
        Listing l = listing(Status.DRAFT, false);
        assertThatThrownBy(() -> state.transition(l, Status.ACTIVE, Actor.OWNER))
                .isInstanceOf(ApiException.class).hasMessage("LISTING_PHOTO_REQUIRED");
        assertThat(l.getStatus()).isEqualTo(Status.DRAFT);
    }

    @Test
    void publishStampsPublishedAtOnceOnly() {
        Listing l = listing(Status.DRAFT, true);
        state.transition(l, Status.ACTIVE, Actor.OWNER);
        var first = l.getPublishedAt();
        assertThat(first).isNotNull();
        state.transition(l, Status.RESERVED, Actor.SYSTEM);
        state.transition(l, Status.ACTIVE, Actor.SYSTEM);
        assertThat(l.getPublishedAt()).isEqualTo(first);
    }

    private void assertIllegal(Listing l, Status to, Actor actor) {
        Status before = l.getStatus();
        assertThatThrownBy(() -> state.transition(l, to, actor))
                .as("%s -> %s by %s", before, to, actor)
                .isInstanceOf(ApiException.class).hasMessage("LISTING_INVALID_TRANSITION");
        assertThat(l.getStatus()).isEqualTo(before);
    }

    private static Listing listing(Status status, boolean withPhoto) {
        Listing l = new Listing(null, Type.SWAP);
        if (withPhoto) l.addImage("k", "t", 10, 10);
        try {
            Field f = Listing.class.getDeclaredField("status");
            f.setAccessible(true);
            f.set(l, status);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return l;
    }
}
