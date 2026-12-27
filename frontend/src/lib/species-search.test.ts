import { describe, expect, it } from "vitest";
import type { Species } from "@/lib/listings";
import { fold, searchSpecies } from "./species-search";

const species: Species[] = [
  { id: 1, slug: "money-plant", nameBn: "মানি প্ল্যান্ট", nameEn: "Money Plant", scientificName: "Epipremnum aureum" },
  { id: 2, slug: "tulsi", nameBn: "তুলসী", nameEn: "Holy Basil", scientificName: "Ocimum tenuiflorum" },
  { id: 3, slug: "rose", nameBn: "গোলাপ", nameEn: "Rose", scientificName: "Rosa" },
  { id: 4, slug: "desert-rose", nameBn: "অ্যাডেনিয়াম", nameEn: "Desert Rose", scientificName: "Adenium obesum" },
] as Species[];

describe("searchSpecies", () => {
  it("finds Bangla, English and scientific names", () => {
    expect(searchSpecies(species, "মানি").map((s) => s.id)).toEqual([1]);
    expect(searchSpecies(species, "basil").map((s) => s.id)).toEqual([2]);
    expect(searchSpecies(species, "epipremnum").map((s) => s.id)).toEqual([1]);
  });

  it("forgives common Bangla spelling swaps and spacing", () => {
    expect(searchSpecies(species, "তুলশি").map((s) => s.id)).toEqual([2]);
    expect(searchSpecies(species, "মানিপ্ল্যান্ট").map((s) => s.id)).toEqual([1]);
  });

  it("ranks names starting with the query before names merely containing it", () => {
    expect(searchSpecies(species, "rose").map((s) => s.id)).toEqual([3, 4]);
  });

  it("suggests popular plants for an empty query and skips excluded ones", () => {
    expect(searchSpecies(species, "  ", 8, new Set([1])).map((s) => s.slug)).toEqual(["rose", "tulsi"]);
  });

  it("folds case and joiners", () => {
    expect(fold("Money Plant")).toBe("moneyplant");
  });
});
