import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { connection } from "next/server";
import { getFormatter, getLocale, getTranslations } from "next-intl/server";
import { cache, Suspense } from "react";
import { Avatar } from "@/components/avatar";
import { ListingDealPanel } from "@/components/deals/listing-deal-panel";
import { ListingGallery } from "@/components/listings/listing-gallery";
import { ReportButton } from "@/components/report-button";
import { Link } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { localName, speciesLabel, taka } from "@/lib/listings";

// Server-rendered for SEO and link previews (CLAUDE.md). cache() dedupes metadata + page fetch.
const getListing = cache(async (id: string) => {
  await connection(); // status and photos change; always render at request time
  const { data, response } = await api.GET("/api/v1/listings/{id}", { params: { path: { id } } });
  if (data) return data;
  if (response.status === 404 || response.status === 400) return undefined;
  throw new Error(`Listing fetch failed: ${response.status}`);
});

const DESCRIPTION_PREVIEW = 160;

export async function generateMetadata({ params }: PageProps<"/[locale]/listings/[id]">): Promise<Metadata> {
  const listing = await getListing((await params).id);
  if (!listing) return {};
  const description = listing.description?.slice(0, DESCRIPTION_PREVIEW);
  const cover = listing.images?.[0];
  return {
    title: listing.title,
    description,
    openGraph: {
      type: "article",
      title: listing.title,
      description,
      images: cover?.url ? [{ url: cover.url, width: cover.width, height: cover.height }] : undefined,
    },
  };
}

export default function Page({ params }: PageProps<"/[locale]/listings/[id]">) {
  return (
    <main className="mx-auto w-full max-w-4xl flex-1 px-4 py-10">
      <Suspense>
        <Listing params={params} />
      </Suspense>
    </main>
  );
}

async function Listing({ params }: { params: PageProps<"/[locale]/listings/[id]">["params"] }) {
  const listing = await getListing((await params).id);
  if (!listing) notFound();
  const [t, format, locale] = await Promise.all([getTranslations("Listing"), getFormatter(), getLocale()]);
  const owner = listing.owner;
  const wanted = (listing.wantedSpecies ?? []).map((s) => localName(s, locale));

  return (
    <article className="grid gap-6 md:grid-cols-2">
      <ListingGallery images={listing.images ?? []} title={listing.title ?? ""} />
      <div className="grid content-start gap-4">
        <header className="grid gap-1">
          <p className="text-sm font-medium text-primary">{t(`type.${listing.type ?? "SWAP"}`)}</p>
          <h1 className="text-3xl font-medium tracking-tight md:text-4xl">{listing.title}</h1>
          <p className="text-muted-foreground">
            {speciesLabel(listing, locale)} · {localName(listing.area, locale)}
          </p>
          {listing.price != null ? <p className="text-2xl font-semibold text-brand-deep">{taka(listing.price, locale)}</p> : null}
          {listing.deliveryCharge != null ? (
            <p className="text-sm">
              {listing.deliveryCharge === 0 ? t("freeDelivery") : t("homeDelivery", { charge: taka(listing.deliveryCharge, locale) })}
            </p>
          ) : null}
          {listing.status !== "ACTIVE" ? (
            <p className="w-fit rounded-full bg-muted px-2 py-0.5 text-sm">{t(`status.${listing.status ?? "ACTIVE"}`)}</p>
          ) : null}
        </header>

        <dl className="grid grid-cols-2 gap-2 text-sm">
          <Fact label={t("fields.size")} value={t(`size.${listing.size ?? "MEDIUM"}`)} />
          <Fact label={t("fields.careLevel")} value={t(`careLevel.${listing.careLevel ?? "EASY"}`)} />
          <Fact label={t("fields.light")} value={t(`light.${listing.light ?? "MEDIUM"}`)} />
          <Fact label={t("fields.pot")} value={listing.potIncluded ? t("potYes") : t("potNo")} />
        </dl>

        {listing.description ? <p className="whitespace-pre-line">{listing.description}</p> : null}

        {listing.type === "SWAP" ? (
          <section className="rounded-lg border p-3 text-sm">
            <h2 className="font-medium">{t("fields.lookingFor")}</h2>
            {listing.lookingFor ? <p className="whitespace-pre-line">{listing.lookingFor}</p> : null}
            {wanted.length > 0 ? <p>{wanted.join(", ")}</p> : null}
            {listing.openToOffers ? <p className="text-muted-foreground">{t("openToOffers")}</p> : null}
          </section>
        ) : null}

        {owner ? (
          <Link href={`/users/${owner.publicId}`} className="flex items-center gap-3 rounded-lg border p-3">
            <Avatar url={owner.avatarUrl} name={owner.displayName} className="size-10" />
            <span className="grid">
              <span className="font-medium">{owner.displayName}</span>
              <span className="text-sm text-muted-foreground">{localName(owner.area, locale)}</span>
            </span>
          </Link>
        ) : null}

        {listing.publishedAt ? (
          <p className="text-xs text-muted-foreground">
            {t("postedOn", { date: format.dateTime(new Date(listing.publishedAt), { dateStyle: "medium" }) })}
          </p>
        ) : null}
        {owner?.publicId && listing.publicId ? (
          <ListingDealPanel
            listingId={listing.publicId}
            ownerId={owner.publicId}
            type={listing.type ?? "SWAP"}
            price={listing.price}
            deliveryCharge={listing.deliveryCharge}
            active={listing.status === "ACTIVE"}
          />
        ) : null}
        {listing.publicId ? <ReportButton targetType="LISTING" targetId={listing.publicId} ownerId={owner?.publicId} /> : null}
      </div>
    </article>
  );
}

function Fact({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg bg-muted p-2">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="font-medium">{value}</dd>
    </div>
  );
}
