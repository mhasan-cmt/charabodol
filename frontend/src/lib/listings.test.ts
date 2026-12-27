import { describe, expect, it } from "vitest";
import { listingSchema, SPECIES_OTHER, taka, toForm, toRequest } from "./listings";

const valid = { ...toForm(undefined, 3), title: "Money plant", speciesChoice: "12" };

describe("listingSchema", () => {
  it("accepts a new swap with defaults (open to offers)", () => {
    expect(listingSchema.safeParse(valid).success).toBe(true);
  });

  it("needs a typed name when species is 'other'", () => {
    const r = listingSchema.safeParse({ ...valid, speciesChoice: SPECIES_OTHER, speciesText: " " });
    expect(r.success).toBe(false);
    expect(r.error?.issues[0]?.path).toEqual(["speciesText"]);
  });

  it("needs a want for a swap, but not for a giveaway", () => {
    const noWant = { ...valid, openToOffers: false, lookingFor: "", wantedSpeciesIds: [] };
    expect(listingSchema.safeParse(noWant).success).toBe(false);
    expect(listingSchema.safeParse({ ...noWant, type: "GIVEAWAY" }).success).toBe(true);
  });
});

describe("toRequest", () => {
  it("sends the picked species and clears the typed one", () => {
    const body = toRequest(listingSchema.parse({ ...valid, speciesText: "leftover" }));
    expect(body).toMatchObject({ speciesId: 12, speciesText: "", areaId: 3 });
  });

  it("clears the picked species when 'other' is chosen", () => {
    const body = toRequest(listingSchema.parse({ ...valid, speciesChoice: SPECIES_OTHER, speciesText: "Fern" }));
    expect(body).toMatchObject({ speciesId: 0, speciesText: "Fern" });
  });
});

describe("toForm", () => {
  it("round-trips an existing listing with a typed species", () => {
    const form = toForm({ type: "GIVEAWAY", title: "Fern", speciesText: "Fern", area: { id: 5 }, openToOffers: false }, 3);
    expect(form).toMatchObject({ type: "GIVEAWAY", speciesChoice: SPECIES_OTHER, areaId: "5", openToOffers: false });
  });
});

describe("selling and delivery", () => {
  it("needs a price above zero for a sale", () => {
    const sell = { ...valid, type: "SELL" as const };
    expect(listingSchema.safeParse(sell).error?.issues[0]?.path).toEqual(["price"]);
    expect(listingSchema.safeParse({ ...sell, price: "0" }).success).toBe(false);
    expect(listingSchema.safeParse({ ...sell, price: "450" }).success).toBe(true);
  });

  it("needs a charge when home delivery is on (0 = free)", () => {
    expect(listingSchema.safeParse({ ...valid, homeDelivery: true }).error?.issues[0]?.path).toEqual(["deliveryCharge"]);
    expect(listingSchema.safeParse({ ...valid, homeDelivery: true, deliveryCharge: "0" }).success).toBe(true);
  });

  it("sends price only for sales and the charge only with delivery", () => {
    const swap = toRequest(listingSchema.parse({ ...valid, price: "300", deliveryCharge: "50" }));
    expect(swap).toMatchObject({ price: undefined, homeDelivery: false, deliveryCharge: undefined });
    const sale = toRequest(listingSchema.parse({ ...valid, type: "SELL", price: "300", homeDelivery: true, deliveryCharge: "50" }));
    expect(sale).toMatchObject({ price: 300, homeDelivery: true, deliveryCharge: 50 });
  });

  it("allows an empty title (the plant's name is used) but not a 1-2 letter one", () => {
    expect(listingSchema.safeParse({ ...valid, title: "" }).success).toBe(true);
    expect(listingSchema.safeParse({ ...valid, title: "ab" }).success).toBe(false);
  });

  it("formats taka per locale", () => {
    expect(taka(500, "en")).toBe("৳500");
    expect(taka(500, "bn")).toContain("৫০০");
  });
});
