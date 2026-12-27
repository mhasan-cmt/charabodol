import type { Species } from "@/lib/listings";

// Same folding as the backend search (ListingSearch): letters people swap freely become one form,
// so "তুলশী" finds "তুলসী" and "মনিপ্লান্ট" still finds "মানি প্ল্যান্ট" by its parts.
const FOLD_FROM = "শষীূণ";
const FOLD_TO = "সসিুন";

export function fold(s: string): string {
  let out = "";
  for (const c of s.toLowerCase().normalize("NFC")) {
    const i = FOLD_FROM.indexOf(c);
    out += i < 0 ? c : FOLD_TO[i];
  }
  return out.replace(/[\s‌‍্‌-]+/g, ""); // spaces, hasanta and joiners don't matter for matching
}

/** Plants that suggest themselves before anything is typed (slugs from the seed data). */
export const POPULAR_SLUGS = ["money-plant", "snake-plant", "aloe-vera", "rose", "tulsi", "monstera", "peace-lily", "zz-plant"];

/**
 * Species matching the query in Bangla, English or the scientific name, best first: names that
 * start with the query, then names that contain it. Empty query → the popular plants.
 */
export function searchSpecies(all: Species[], query: string, limit = 8, exclude: ReadonlySet<number> = new Set()): Species[] {
  const pool = all.filter((s) => s.id !== undefined && !exclude.has(s.id));
  const q = fold(query.trim());
  if (!q) {
    return POPULAR_SLUGS.map((slug) => pool.find((s) => s.slug === slug)).filter((s): s is Species => Boolean(s)).slice(0, limit);
  }
  const scored: [number, Species][] = [];
  for (const s of pool) {
    const names = [s.nameBn, s.nameEn, s.scientificName].filter(Boolean).map((n) => fold(n!));
    if (names.some((n) => n.startsWith(q))) scored.push([0, s]);
    else if (names.some((n) => n.includes(q))) scored.push([1, s]);
  }
  return scored.sort((a, b) => a[0] - b[0]).slice(0, limit).map(([, s]) => s);
}
