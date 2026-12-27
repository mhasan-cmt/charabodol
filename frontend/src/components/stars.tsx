/** Read-only 1–5 rating. No hooks, so server and client components can both use it. */
export function Stars({ rating, label }: { rating: number; label: string }) {
  const full = Math.max(0, Math.min(5, Math.round(rating)));
  return (
    <span role="img" aria-label={label} className="tracking-wide text-amber-600">
      {"★".repeat(full)}
      {"☆".repeat(5 - full)}
    </span>
  );
}
