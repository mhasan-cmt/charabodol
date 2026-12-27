// Helpers for reading Next.js page searchParams in server-rendered filter pages.

export type Search = Record<string, string | string[] | undefined>;

/** First non-empty value of a search param. */
export function one(v: string | string[] | undefined): string | undefined {
  const s = Array.isArray(v) ? v[0] : v;
  return s ? s : undefined;
}

/** Only the params that have a value, flattened — for building pagination links. */
export function clean(sp: Search): Record<string, string> {
  return Object.fromEntries(Object.entries(sp).flatMap(([k, v]) => (one(v) ? [[k, one(v)!]] : [])));
}
