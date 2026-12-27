package com.plantswap.deal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

/** Happy paths and side effects of STATE_MACHINES §2, plus EC02, EC03, EC06, EC08, EC09. */
class DealFlowIntegrationTest extends DealTestSupport {

    @Test
    @SuppressWarnings("unchecked")
    void swap_fullLifecycle_reservesThenCompletesBothListings() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target = swap(owner, "Monstera");
        String offered = swap(requester, "Pothos");

        String deal = newDeal(requester, target, offered);
        Map<String, Object> proposed = get(requester, deal);
        assertThat(proposed).containsEntry("status", "PROPOSED").containsEntry("type", "SWAP").containsEntry("myRole", "REQUESTER");
        assertThat((List<String>) proposed.get("allowedActions")).containsExactly("WITHDRAW");
        assertThat((List<String>) get(owner, deal).get("allowedActions")).containsExactly("ACCEPT", "DECLINE");

        assertThat(ok(act(owner, deal, "accept", null))).containsEntry("status", "ACCEPTED");
        assertThat(listingStatus(target)).isEqualTo("RESERVED");
        assertThat(listingStatus(offered)).isEqualTo("RESERVED");

        // Owner proposes, requester confirms → SCHEDULED; requester reschedules, owner confirms.
        schedule(owner, requester, deal);
        ok(act(requester, deal, "handover", handoverBody()));
        assertThat((List<String>) get(owner, deal).get("allowedActions")).contains("CONFIRM_HANDOVER");
        assertThat(ok(act(owner, deal, "handover/confirm", null))).containsEntry("status", "SCHEDULED");

        // One side confirming isn't enough for a swap.
        assertThat(ok(act(requester, deal, "confirm-received", null))).containsEntry("status", "SCHEDULED");
        Map<String, Object> done = ok(act(owner, deal, "confirm-received", null));
        assertThat(done).containsEntry("status", "COMPLETED").containsKey("completedAt");
        assertThat(listingStatus(target)).isEqualTo("COMPLETED");
        assertThat(listingStatus(offered)).isEqualTo("COMPLETED");

        List<Map<String, Object>> events = (List<Map<String, Object>>) done.get("events");
        assertThat(events).extracting(e -> e.get("toStatus"))
                .containsExactly("PROPOSED", "ACCEPTED", "ACCEPTED", "SCHEDULED", "SCHEDULED", "SCHEDULED",
                        "SCHEDULED", "SCHEDULED", "COMPLETED");
    }

    @Test
    void giveaway_recipientConfirmationCompletes_ownerCannotConfirm() {
        String owner = verifiedUser();
        String recipient = verifiedUser();
        String listing = giveaway(owner, "Free aloe");
        String deal = newDeal(recipient, listing, null);
        ok(act(owner, deal, "accept", null));
        schedule(owner, recipient, deal);

        assertThat(act(owner, deal, "confirm-received", null).getBody()).containsEntry("code", "DEAL_INVALID_TRANSITION");
        assertThat(ok(act(recipient, deal, "confirm-received", null))).containsEntry("status", "COMPLETED");
        assertThat(listingStatus(listing)).isEqualTo("COMPLETED");
    }

    @Test
    void accept_autoDeclinesOtherOffersOnBothListings() {
        String owner = verifiedUser();
        String a = verifiedUser();
        String b = verifiedUser();
        String target = swap(owner, "Target");
        String aOffer = swap(a, "A's plant");
        String bOffer = swap(b, "B's plant");
        String elsewhere = swap(b, "Another target");

        String winning = newDeal(a, target, aOffer);
        String losing = newDeal(b, target, bOffer);
        String aOfferedElsewhere = newDeal(a, elsewhere, aOffer); // A's plant is also offered to B

        ok(act(owner, winning, "accept", null));
        assertThat(dealStatus(losing)).isEqualTo("DECLINED");
        assertThat(get(b, losing)).containsEntry("declineReason", "LISTING_RESERVED");
        // EC02: A's plant is now reserved, so its other offer can't happen either.
        assertThat(dealStatus(aOfferedElsewhere)).isEqualTo("DECLINED");
        assertThat(get(a, aOfferedElsewhere)).containsEntry("declineReason", "OFFERED_LISTING_UNAVAILABLE");
        assertThat(listingStatus(bOffer)).isEqualTo("ACTIVE");
    }

    @Test
    void EC02_archivingAListingDeclinesOffersThatNeedIt() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target1 = swap(owner, "T1");
        String target2 = swap(owner, "T2");
        String offered = swap(requester, "Offered");
        String d1 = newDeal(requester, target1, offered);
        String other = swap(requester, "Other");
        String d2 = newDeal(requester, target2, other);

        ok(action(requester, offered, "archive"));
        assertThat(dealStatus(d1)).isEqualTo("DECLINED");
        assertThat(get(requester, d1)).containsEntry("declineReason", "OFFERED_LISTING_UNAVAILABLE");

        ok(action(owner, target2, "archive"));
        assertThat(get(requester, d2)).containsEntry("declineReason", "LISTING_UNAVAILABLE");
    }

    @Test
    void cancel_releasesListingsAndNeedsAReason() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target = swap(owner, "T");
        String offered = swap(requester, "O");
        String deal = newDeal(requester, target, offered);
        ok(act(owner, deal, "accept", null));

        assertThat(act(requester, deal, "cancel", Map.of()).getBody()).containsEntry("code", "VALIDATION_FAILED");
        Map<String, Object> cancelled = ok(act(requester, deal, "cancel", Map.of("reason", "Plant died")));
        assertThat(cancelled).containsEntry("status", "CANCELLED").containsEntry("cancelReason", "Plant died");
        assertThat(listingStatus(target)).isEqualTo("ACTIVE");
        assertThat(listingStatus(offered)).isEqualTo("ACTIVE");
    }

    @Test
    void EC06_reportProblem_cancelsAsDispute_listingsWaitForTheirOwners() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target = swap(owner, "T");
        String offered = swap(requester, "O");
        String deal = newDeal(requester, target, offered);
        ok(act(owner, deal, "accept", null));

        // Only SCHEDULED deals can be disputed.
        assertThat(act(owner, deal, "report-problem", Map.of("reason", "SCAM")).getBody())
                .containsEntry("code", "DEAL_INVALID_TRANSITION");
        // RESERVED with an open deal: the owner can't pull the listing out from under it.
        assertThat(action(owner, target, "publish").getBody()).containsEntry("code", "LISTING_HAS_OPEN_DEAL");

        schedule(owner, requester, deal);
        Map<String, Object> disputed = ok(act(requester, deal, "report-problem",
                Map.of("reason", "SCAM", "details", "Never showed up")));
        assertThat(disputed).containsEntry("status", "CANCELLED").containsEntry("cancelReason", "DISPUTE");
        assertThat(listingStatus(target)).isEqualTo("RESERVED");
        assertThat(listingStatus(offered)).isEqualTo("RESERVED");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM reports r JOIN deals d ON d.id = r.target_id
                WHERE r.target_type = 'DEAL' AND d.public_id = ?::uuid AND r.reporter_id IS NOT NULL""",
                Integer.class, deal)).isEqualTo(1);
        assertThat((List<?>) disputed.get("allowedActions")).isEmpty(); // cancelled deals are never rateable

        // Each owner decides: re-publish one, archive the other.
        assertThat(ok(action(owner, target, "publish"))).containsEntry("status", "ACTIVE");
        assertThat(ok(action(requester, offered, "archive"))).containsEntry("status", "ARCHIVED");
    }

    @Test
    void EC08_ownListingAndInvalidOffersAreRejected() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String swap = swap(owner, "Swap me");
        String ownersOther = swap(owner, "Owner's other");
        String requesterGiveaway = giveaway(requester, "Requester's giveaway");
        String requesterSwap = swap(requester, "Requester's swap");

        assertThat(propose(owner, swap, ownersOther).getBody()).containsEntry("code", "DEAL_OWN_LISTING");
        assertThat(propose(requester, swap, requesterGiveaway).getBody()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(propose(requester, swap, ownersOther).getBody()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(propose(requester, swap, null).getBody()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(propose(owner, requesterGiveaway, ownersOther).getBody()).containsEntry("code", "VALIDATION_FAILED");
        assertThat(propose(requester, swap, requesterSwap).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void duplicatesAndClosedListingsAreRejected() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target = swap(owner, "T");
        String o1 = swap(requester, "O1");
        String o2 = swap(requester, "O2");
        newDeal(requester, target, o1);
        assertThat(propose(requester, target, o2).getBody()).containsEntry("code", "DEAL_DUPLICATE");

        String draft = createDraft(owner, swapBody("Plant draft"));
        assertThat(propose(requester, draft, o2).getBody()).containsEntry("code", "LISTING_NOT_ACTIVE");
    }

    @Test
    void giveawayRequestsAreCappedAtFiveOpen() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        for (int i = 0; i < 5; i++) newDeal(requester, giveaway(owner, "Free " + i), null);
        assertThat(propose(requester, giveaway(owner, "Free 6"), null).getBody())
                .containsEntry("code", "GIVEAWAY_REQUEST_LIMIT");
    }

    @Test
    void EC03_retriesDoNotDuplicateWork() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target = swap(owner, "T");
        String offered = swap(requester, "O");

        // Same Idempotency-Key → same deal, 200 the second time.
        String key = UUID.randomUUID().toString();
        Map<String, Object> body = Map.of("targetListingId", target, "offeredListingId", offered);
        var first = exchange(HttpMethod.POST, "/api/v1/deals", body, withKey(bearer(requester), key));
        var second = exchange(HttpMethod.POST, "/api/v1/deals", body, withKey(bearer(requester), key));
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.OK);
        String deal = (String) first.getBody().get("publicId");
        assertThat(second.getBody()).containsEntry("publicId", deal);

        // Double-tapped actions: 200 with the current deal, no second event.
        ok(act(owner, deal, "accept", null));
        int afterAccept = eventCount(deal);
        assertThat(ok(act(owner, deal, "accept", null))).containsEntry("status", "ACCEPTED");
        assertThat(eventCount(deal)).isEqualTo(afterAccept);

        schedule(owner, requester, deal);
        int afterSchedule = eventCount(deal);
        ok(act(requester, deal, "handover/confirm", null));
        ok(act(requester, deal, "confirm-received", null));
        ok(act(requester, deal, "confirm-received", null));
        assertThat(eventCount(deal)).isEqualTo(afterSchedule + 1);
    }

    @Test
    void EC09_listingsInADealCannotBeEdited() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String target = swap(owner, "T");
        String offered = swap(requester, "O");
        String deal = newDeal(requester, target, offered);

        // While only PROPOSED, the owner may still edit (EC09) …
        var edit = exchange(HttpMethod.PATCH, "/api/v1/listings/" + target, Map.of("title", "Edited title"), bearer(owner));
        assertThat(edit.getStatusCode()).isEqualTo(HttpStatus.OK);
        // … but not once it is reserved.
        ok(act(owner, deal, "accept", null));
        var locked = exchange(HttpMethod.PATCH, "/api/v1/listings/" + target, Map.of("title", "Too late"), bearer(owner));
        assertThat(locked.getBody()).containsEntry("code", "LISTING_NOT_EDITABLE");
    }

    @Test
    void readsArePrivateToParticipants() {
        String owner = verifiedUser();
        String requester = verifiedUser();
        String stranger = verifiedUser();
        String target = giveaway(owner, "Free fern");
        String deal = newDeal(requester, target, null);

        assertThat(exchange(HttpMethod.GET, "/api/v1/deals/" + deal, null, bearer(stranger)).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(act(stranger, deal, "accept", null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(exchange(HttpMethod.GET, "/api/v1/listings/" + target + "/deals", null, bearer(requester)).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        var incoming = http.exchange("/api/v1/listings/" + target + "/deals", HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(bearer(owner)), List.class);
        assertThat(incoming.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(incoming.getBody()).hasSize(1);

        var mine = exchange(HttpMethod.GET, "/api/v1/me/deals?role=owner", null, bearer(owner));
        assertThat(ids(mine)).containsExactly(deal);
        assertThat(ids(exchange(HttpMethod.GET, "/api/v1/me/deals?role=requester", null, bearer(owner)))).isEmpty();
        assertThat(ids(exchange(HttpMethod.GET, "/api/v1/me/deals?status=PROPOSED", null, bearer(requester)))).containsExactly(deal);
    }
}
