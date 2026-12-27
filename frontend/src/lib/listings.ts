import { z } from "zod";
import type { components } from "@/lib/api/schema";

export type ListingCard = components["schemas"]["ListingCard"];
export type ListingDetail = components["schemas"]["ListingDetail"];
export type Species = components["schemas"]["SpeciesDto"];
export type ListingPage = components["schemas"]["PageResponseListingCard"];

// Enum values mirror the backend; labels live in messages under `Listing.<group>.<value>`.
export const LISTING_TYPES = ["SWAP", "GIVEAWAY", "SELL"] as const;
export type ListingType = (typeof LISTING_TYPES)[number];
export const PLANT_SIZES = ["SMALL", "MEDIUM", "LARGE"] as const;
export const CARE_LEVELS = ["EASY", "MODERATE", "EXPERT"] as const;
export const LIGHTS = ["LOW", "MEDIUM", "BRIGHT_INDIRECT", "DIRECT"] as const;
export const STATUSES = ["DRAFT", "ACTIVE", "RESERVED", "COMPLETED", "ARCHIVED", "REMOVED"] as const;
export const MAX_IMAGES = 6;
export const MAX_PRICE = 1_000_000; // mirrors CreateListingRequest
export const MAX_DELIVERY_CHARGE = 10_000;

/** Whole taka in the active locale, e.g. "৳৫০০" in bn. */
export function taka(amount: number, locale: string): string {
  return new Intl.NumberFormat(locale, { style: "currency", currency: "BDT", currencyDisplay: "narrowSymbol", maximumFractionDigits: 0 }).format(amount);
}

// Number inputs arrive as strings; "" means not set.
const money = (max: number) =>
  z.union([z.literal(""), z.coerce.number<string>().int({ error: "invalid" }).min(0, { error: "invalid" }).max(max, { error: "tooLong" })]);

/** Bangla or English master-data name for the active locale. */
export function localName(item: { nameBn?: string; nameEn?: string } | undefined, locale: string): string {
  return (locale === "bn" ? item?.nameBn : item?.nameEn) ?? "";
}

/** The species line on a card: picked species, else what the owner typed. */
export function speciesLabel(listing: Pick<ListingCard, "species" | "speciesText">, locale: string): string {
  return listing.species ? localName(listing.species, locale) : (listing.speciesText ?? "");
}

const OTHER = "other";
export const SPECIES_OTHER = OTHER;

// Mirrors CreateListingRequest; the backend stays the authority (species/want rules return codes too).
export const listingSchema = z
  .object({
    type: z.enum(LISTING_TYPES),
    // Empty = use the plant's name (resolved by the form, which knows the species list).
    title: z.string().trim().max(100, { error: "tooLong" }).refine((s) => s.length === 0 || s.length >= 3, { error: "tooShort" }),
    description: z.string().trim().max(2000, { error: "tooLong" }),
    speciesChoice: z.string().min(1, { error: "required" }),
    speciesText: z.string().trim().max(100, { error: "tooLong" }),
    size: z.enum(PLANT_SIZES),
    potIncluded: z.boolean(),
    careLevel: z.enum(CARE_LEVELS),
    light: z.enum(LIGHTS),
    areaId: z.coerce.number<string>({ error: "required" }).int().positive({ error: "required" }),
    lookingFor: z.string().trim().max(300, { error: "tooLong" }),
    openToOffers: z.boolean(),
    wantedSpeciesIds: z.array(z.string()).max(10, { error: "tooMany" }),
    price: money(MAX_PRICE),
    homeDelivery: z.boolean(),
    deliveryCharge: money(MAX_DELIVERY_CHARGE),
  })
  .refine((v) => v.type !== "SELL" || (v.price !== "" && v.price > 0), { path: ["price"], error: "required" })
  .refine((v) => !v.homeDelivery || v.deliveryCharge !== "", { path: ["deliveryCharge"], error: "required" })
  .refine((v) => v.speciesChoice !== OTHER || v.speciesText.length > 0, { path: ["speciesText"], error: "required" })
  .refine((v) => v.type !== "SWAP" || v.openToOffers || v.lookingFor.length > 0 || v.wantedSpeciesIds.length > 0, {
    path: ["lookingFor"],
    error: "wantRequired",
  });

export type ListingForm = z.input<typeof listingSchema>;
export type ListingValues = z.output<typeof listingSchema>;

/** Form values → request body. Empty strings clear optional text on PATCH; speciesId 0 clears the pick. */
export function toRequest(v: ListingValues) {
  const picked = v.speciesChoice !== OTHER;
  return {
    title: v.title,
    description: v.description,
    speciesId: picked ? Number(v.speciesChoice) : 0,
    speciesText: picked ? "" : v.speciesText,
    size: v.size,
    potIncluded: v.potIncluded,
    careLevel: v.careLevel,
    light: v.light,
    areaId: v.areaId,
    lookingFor: v.lookingFor,
    openToOffers: v.openToOffers,
    wantedSpeciesIds: v.wantedSpeciesIds.map(Number),
    price: v.type === "SELL" && v.price !== "" ? v.price : undefined,
    homeDelivery: v.homeDelivery,
    deliveryCharge: v.homeDelivery && v.deliveryCharge !== "" ? v.deliveryCharge : undefined,
  };
}

/** Listing → form defaults (edit), or blank defaults for a new listing in the owner's area. */
export function toForm(l: ListingDetail | undefined, defaultAreaId: number | undefined): ListingForm {
  return {
    type: l?.type ?? "SWAP",
    title: l?.title ?? "",
    description: l?.description ?? "",
    speciesChoice: l?.species?.id ? String(l.species.id) : l?.speciesText ? OTHER : "",
    speciesText: l?.speciesText ?? "",
    size: l?.size ?? "MEDIUM",
    potIncluded: l?.potIncluded ?? false,
    careLevel: l?.careLevel ?? "EASY",
    light: l?.light ?? "BRIGHT_INDIRECT",
    areaId: String(l?.area?.id ?? defaultAreaId ?? ""),
    lookingFor: l?.lookingFor ?? "",
    openToOffers: l ? Boolean(l.openToOffers) : true,
    wantedSpeciesIds: (l?.wantedSpecies ?? []).map((s) => String(s.id)),
    price: l?.price != null ? String(l.price) : "",
    homeDelivery: l?.deliveryCharge != null,
    deliveryCharge: l?.deliveryCharge != null ? String(l.deliveryCharge) : "",
  };
}
