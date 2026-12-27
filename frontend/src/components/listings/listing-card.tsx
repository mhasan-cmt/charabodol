import { Gift, Leaf, MapPin, Repeat2, Tag, Truck } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { Link } from "@/i18n/navigation";
import { type ListingCard as Card, localName, speciesLabel, taka } from "@/lib/listings";
import { cn } from "@/lib/utils";

/** Grid tile. Links to the public page; pass `href` to point elsewhere (e.g. the editor for drafts). */
export function ListingCard({ listing, href, showStatus }: { listing: Card; href?: string; showStatus?: boolean }) {
  const t = useTranslations("Listing");
  const locale = useLocale();
  const giveaway = listing.type === "GIVEAWAY";
  const TypeIcon = giveaway ? Gift : listing.type === "SELL" ? Tag : Repeat2;
  return (
    <Link
      href={href ?? `/listings/${listing.publicId}`}
      className="group grid h-full content-start overflow-hidden rounded-2xl border bg-card transition-all duration-300 hover:-translate-y-1 hover:border-brand/30 hover:shadow-xl hover:shadow-brand/10"
    >
      <div className="relative aspect-[4/3] overflow-hidden bg-muted">
        {listing.coverThumbUrl ? (
          // eslint-disable-next-line @next/next/no-img-element -- already a 400px WebP thumbnail
          <img
            src={listing.coverThumbUrl}
            alt=""
            loading="lazy"
            className="size-full object-cover transition-transform duration-500 group-hover:scale-105"
          />
        ) : (
          <div className="glow-sage grid size-full place-items-center">
            <Leaf className="size-10 text-brand/60" strokeWidth={1.5} aria-hidden />
          </div>
        )}
        <span
          className={cn(
            "absolute top-2.5 left-2.5 inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-medium shadow-sm backdrop-blur",
            giveaway ? "bg-amber-50/95 text-amber-900" : "bg-white/95 text-brand-deep",
          )}
        >
          <TypeIcon className="size-3.5" aria-hidden />
          {t(`type.${listing.type ?? "SWAP"}`)}
        </span>
        {showStatus && listing.status ? (
          <span className="absolute top-2.5 right-2.5 rounded-full bg-night/80 px-2.5 py-0.5 text-xs text-white backdrop-blur">
            {t(`status.${listing.status}`)}
          </span>
        ) : null}
      </div>
      <div className="grid gap-1 p-3.5">
        <h3 className="line-clamp-2 font-medium tracking-tight group-hover:text-brand">{listing.title}</h3>
        <p className="truncate text-sm text-muted-foreground">{speciesLabel(listing, locale)}</p>
        {listing.price != null ? <p className="font-semibold text-brand-deep">{taka(listing.price, locale)}</p> : null}
        {listing.deliveryCharge != null ? (
          <p className="flex items-center gap-1 truncate text-xs text-muted-foreground">
            <Truck className="size-3.5 shrink-0" aria-hidden />
            {listing.deliveryCharge === 0 ? t("freeDelivery") : t("homeDelivery", { charge: taka(listing.deliveryCharge, locale) })}
          </p>
        ) : null}
        <p className="flex items-center gap-1 truncate text-xs text-muted-foreground">
          <MapPin className="size-3.5 shrink-0" aria-hidden />
          {localName(listing.area, locale)}
        </p>
      </div>
    </Link>
  );
}

export function ListingGrid({ listings, empty }: { listings: Card[]; empty: string }) {
  if (listings.length === 0) {
    return <p className="rounded-2xl border border-dashed py-12 text-center text-muted-foreground">{empty}</p>;
  }
  return (
    <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 sm:gap-4 lg:grid-cols-4">
      {listings.map((l) => (
        <li key={l.publicId}>
          <ListingCard listing={l} />
        </li>
      ))}
    </ul>
  );
}
