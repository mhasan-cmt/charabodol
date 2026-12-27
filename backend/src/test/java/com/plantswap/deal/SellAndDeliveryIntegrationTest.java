package com.plantswap.deal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

/** Selling (direct payment, price snapshot) and owner-priced home delivery. */
class SellAndDeliveryIntegrationTest extends DealTestSupport {

    private Map<String, Object> sellBody(Integer price, Integer deliveryCharge) {
        Map<String, Object> body = swapBody("Plant for sale");
        body.put("type", "SELL");
        if (price != null) body.put("price", price);
        if (deliveryCharge != null) {
            body.put("homeDelivery", true);
            body.put("deliveryCharge", deliveryCharge);
        }
        return body;
    }

    private Map<String, Object> deal(String target, String address) {
        Map<String, Object> body = new HashMap<>();
        body.put("targetListingId", target);
        if (address != null) body.put("deliveryAddress", address);
        return body;
    }

    @Test
    void sellListing_needsPrice_andDeliveryNeedsCharge() {
        String owner = verifiedUser();
        assertThat(create(owner, sellBody(null, null)).getBody()).containsEntry("code", "LISTING_PRICE_REQUIRED");

        Map<String, Object> noCharge = sellBody(500, null);
        noCharge.put("homeDelivery", true);
        assertThat(create(owner, noCharge).getBody()).containsEntry("code", "LISTING_DELIVERY_CHARGE_REQUIRED");

        assertThat(create(owner, sellBody(0, null)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        var created = create(owner, sellBody(500, 80));
        assertThat(created.getBody()).containsEntry("price", 500).containsEntry("deliveryCharge", 80);
    }

    @Test
    void priceIsDroppedFromNonSellListings_andSellSkipsPriceWarning() {
        String owner = verifiedUser();
        Map<String, Object> swap = swapBody("Swap 500 taka");
        swap.put("price", 500);
        assertThat(create(owner, swap).getBody()).containsEntry("price", null);

        Map<String, Object> sell = sellBody(500, null);
        sell.put("description", "Price 500 taka");
        assertThat((java.util.List<Object>) create(owner, sell).getBody().get("warnings")).doesNotContain("PRICE_MENTIONED");
    }

    @Test
    void sell_withDelivery_buyerConfirmationCompletes_priceSnapshotKept() {
        String owner = verifiedUser();
        String buyer = verifiedUser();
        String listing = createActive(owner, sellBody(450, 60));

        var created = exchange(HttpMethod.POST, "/api/v1/deals", deal(listing, "House 12, Road 5, Dhanmondi"), bearer(buyer));
        assertThat(created.getStatusCode()).as("%s", created.getBody()).isEqualTo(HttpStatus.CREATED);
        String dealId = (String) created.getBody().get("publicId");
        assertThat(created.getBody()).containsEntry("type", "SELL").containsEntry("price", 450)
                .containsEntry("delivery", Map.of("charge", 60, "address", "House 12, Road 5, Dhanmondi"));

        // The owner raising the price later doesn't change the agreed deal.
        ok(exchange(HttpMethod.PATCH, "/api/v1/listings/" + listing, Map.of("price", 900), bearer(owner)));
        assertThat(get(owner, dealId)).containsEntry("price", 450);

        ok(act(owner, dealId, "accept", null));
        schedule(owner, buyer, dealId);
        assertThat(act(owner, dealId, "confirm-received", null).getBody()).containsEntry("code", "DEAL_INVALID_TRANSITION");
        assertThat(ok(act(buyer, dealId, "confirm-received", null))).containsEntry("status", "COMPLETED");
        assertThat(listingStatus(listing)).isEqualTo("COMPLETED");
    }

    @Test
    void deliveryRequest_onListingWithoutDelivery_isRejected() {
        String owner = verifiedUser();
        String buyer = verifiedUser();
        String listing = createActive(owner, sellBody(300, null));

        var res = exchange(HttpMethod.POST, "/api/v1/deals", deal(listing, "Mirpur 10"), bearer(buyer));
        assertThat(res.getBody()).containsEntry("code", "DELIVERY_NOT_OFFERED");

        var pickup = exchange(HttpMethod.POST, "/api/v1/deals", deal(listing, null), bearer(buyer));
        assertThat(pickup.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(pickup.getBody()).containsEntry("delivery", null);
    }

    @Test
    void sellRequests_dontCountTowardsGiveawayLimit() {
        String buyer = verifiedUser();
        String owner = verifiedUser();
        for (int i = 0; i < 6; i++) {
            var res = exchange(HttpMethod.POST, "/api/v1/deals", deal(createActive(owner, sellBody(100, null)), null), bearer(buyer));
            assertThat(res.getStatusCode()).as("request %d: %s", i, res.getBody()).isEqualTo(HttpStatus.CREATED);
        }
    }
}
