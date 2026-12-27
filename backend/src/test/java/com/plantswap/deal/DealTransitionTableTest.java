package com.plantswap.deal;

import static com.plantswap.deal.domain.DealEnums.Actor.OWNER;
import static com.plantswap.deal.domain.DealEnums.Actor.REQUESTER;
import static com.plantswap.deal.domain.DealEnums.Actor.SYSTEM;
import static org.assertj.core.api.Assertions.assertThat;

import com.plantswap.deal.domain.DealEnums.Actor;
import com.plantswap.deal.domain.DealEnums.Status;
import com.plantswap.deal.service.DealStateService;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** STATE_MACHINES §2 written out independently; every (from, to, actor) combination must match it. */
class DealTransitionTableTest {

    private static final Set<String> LEGAL = Set.of(
            "PROPOSED>ACCEPTED>OWNER",
            "PROPOSED>DECLINED>OWNER", "PROPOSED>DECLINED>SYSTEM",
            "PROPOSED>WITHDRAWN>REQUESTER",
            "PROPOSED>EXPIRED>SYSTEM",
            "ACCEPTED>SCHEDULED>OWNER", "ACCEPTED>SCHEDULED>REQUESTER",
            "SCHEDULED>SCHEDULED>OWNER", "SCHEDULED>SCHEDULED>REQUESTER",
            "ACCEPTED>CANCELLED>OWNER", "ACCEPTED>CANCELLED>REQUESTER", "ACCEPTED>CANCELLED>SYSTEM",
            "SCHEDULED>CANCELLED>OWNER", "SCHEDULED>CANCELLED>REQUESTER", "SCHEDULED>CANCELLED>SYSTEM",
            "ACCEPTED>EXPIRED>SYSTEM", "SCHEDULED>EXPIRED>SYSTEM",
            "SCHEDULED>COMPLETED>OWNER", "SCHEDULED>COMPLETED>REQUESTER", "SCHEDULED>COMPLETED>SYSTEM");

    @Test
    void everyCombinationMatchesTheDocumentedTable() {
        Set<String> legalSeen = new HashSet<>();
        int illegal = 0;
        for (Status from : Status.values()) {
            for (Status to : Status.values()) {
                for (Actor actor : Actor.values()) {
                    String edge = from + ">" + to + ">" + actor;
                    boolean legal = DealStateService.isLegal(from, to, actor);
                    assertThat(legal).as(edge).isEqualTo(LEGAL.contains(edge));
                    if (legal) legalSeen.add(edge); else illegal++;
                }
            }
        }
        assertThat(legalSeen).isEqualTo(LEGAL);
        assertThat(illegal).isEqualTo(8 * 8 * 3 - LEGAL.size());
    }

    @Test
    void terminalStatesHaveNoWayOut() {
        for (Status terminal : Set.of(Status.COMPLETED, Status.DECLINED, Status.WITHDRAWN, Status.EXPIRED, Status.CANCELLED)) {
            for (Status to : Status.values()) {
                for (Actor actor : Set.of(OWNER, REQUESTER, SYSTEM)) {
                    assertThat(DealStateService.isLegal(terminal, to, actor)).as("%s -> %s", terminal, to).isFalse();
                }
            }
        }
    }
}
