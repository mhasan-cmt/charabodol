import type { Metadata } from "next";
import { connection } from "next/server";
import { getLocale, getTranslations } from "next-intl/server";
import { Suspense } from "react";
import { FilterSelect as Select } from "@/components/filter-select";
import { CollapsibleFilters } from "@/components/listings/collapsible-filters";
import { ListingGrid } from "@/components/listings/listing-card";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Link } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { CARE_LEVELS, LISTING_TYPES, localName, PLANT_SIZES } from "@/lib/listings";
import { clean, one, type Search } from "@/lib/search-params";

const PAGE_SIZE = 24;

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("Browse");
  return { title: t("title") };
}

export default async function Page({ searchParams }: PageProps<"/[locale]/listings">) {
  const t = await getTranslations("Browse");
  return (
    <main className="mx-auto grid w-full max-w-6xl flex-1 gap-8 px-4 py-10">
      <h1 className="text-3xl font-medium tracking-tight md:text-4xl">{t("title")}</h1>
      <Suspense>
        <Results searchParams={searchParams} />
      </Suspense>
    </main>
  );
}

function pick<T extends string>(v: string | undefined, allowed: readonly T[]): T | undefined {
  return allowed.find((a) => a === v);
}

function num(v: string | undefined): number | undefined {
  const n = Number(v);
  return Number.isInteger(n) && n > 0 ? n : undefined;
}

async function Results({ searchParams }: { searchParams: Promise<Search> }) {
  await connection(); // request-time render (openapi-fetch isn't prerender-safe)
  const sp = await searchParams;
  const filters = {
    q: one(sp.q),
    type: pick(one(sp.type), LISTING_TYPES),
    areaId: num(one(sp.areaId)),
    speciesId: num(one(sp.speciesId)),
    plantSize: pick(one(sp.plantSize), PLANT_SIZES),
    careLevel: pick(one(sp.careLevel), CARE_LEVELS),
    near: one(sp.sort) === "near",
    page: Math.max(0, Number(one(sp.page)) || 0),
  };
  // "Near" sorts around the chosen area (same area, then neighbours) instead of filtering to it.
  const query = {
    q: filters.q,
    type: filters.type,
    speciesId: filters.speciesId,
    plantSize: filters.plantSize,
    careLevel: filters.careLevel,
    ...(filters.near ? { sort: "near" as const, fromAreaId: filters.areaId } : { areaId: filters.areaId }),
    page: filters.page,
    size: PAGE_SIZE,
  };
  const [t, tl, locale, listings, areas, species] = await Promise.all([
    getTranslations("Browse"),
    getTranslations("Listing"),
    getLocale(),
    api.GET("/api/v1/listings", { params: { query } }),
    api.GET("/api/v1/areas"),
    api.GET("/api/v1/species"),
  ]);
  const page = listings.data;
  const total = page?.total ?? 0;
  const hasNext = (filters.page + 1) * PAGE_SIZE < total;
  const activeFilters = [filters.type, filters.areaId, filters.speciesId, filters.plantSize, filters.careLevel, filters.near || undefined]
    .filter((v) => v !== undefined).length;
  const pageHref = (p: number) => ({ pathname: "/listings" as const, query: { ...clean(sp), page: String(p) } });

  return (
    <>
      <form method="get" className="grid gap-3 rounded-2xl border bg-muted/50 p-4 sm:grid-cols-3">
        <Input name="q" defaultValue={filters.q} placeholder={t("searchPlaceholder")} aria-label={t("search")} className="sm:col-span-3" />
        <CollapsibleFilters label={t("filters")} active={activeFilters}>
        <Select name="type" label={t("type")} value={filters.type} any={t("any")}
          options={LISTING_TYPES.map((v) => [v, tl(`type.${v}`)])} />
        <Select name="areaId" label={t("area")} value={filters.areaId} any={t("anyArea")}
          options={(areas.data ?? []).map((a) => [String(a.id), localName(a, locale)])} />
        <Select name="speciesId" label={t("species")} value={filters.speciesId} any={t("any")}
          options={(species.data ?? []).map((s) => [String(s.id), localName(s, locale)] as [string, string])
            .sort((a, b) => a[1].localeCompare(b[1], locale))} />
        <Select name="plantSize" label={t("size")} value={filters.plantSize} any={t("any")}
          options={PLANT_SIZES.map((v) => [v, tl(`size.${v}`)])} />
        <Select name="careLevel" label={t("careLevel")} value={filters.careLevel} any={t("any")}
          options={CARE_LEVELS.map((v) => [v, tl(`careLevel.${v}`)])} />
        <Select name="sort" label={t("sort")} value={filters.near ? "near" : "newest"}
          options={[["newest", t("sortNewest")], ["near", t("sortNear")]]} />
        </CollapsibleFilters>
        <div className="flex gap-2 sm:col-span-3">
          <Button type="submit">{t("apply")}</Button>
          <Link href="/listings" className={buttonVariants({ variant: "ghost" })}>
            {t("reset")}
          </Link>
        </div>
      </form>
      {filters.near && !filters.areaId ? <p className="text-sm text-muted-foreground">{t("nearNeedsArea")}</p> : null}
      {page ? (
        <p className="text-sm text-muted-foreground" aria-live="polite">{t("count", { count: total })}</p>
      ) : (
        <p role="alert" className="text-sm text-destructive">{t("loadFailed")}</p>
      )}
      <ListingGrid listings={page?.items ?? []} empty={t("empty")} />
      {filters.page > 0 || hasNext ? (
        <nav className="flex justify-between" aria-label={t("pagination")}>
          {filters.page > 0 ? <Link href={pageHref(filters.page - 1)} className={buttonVariants({ variant: "outline" })}>{t("prev")}</Link> : <span />}
          {hasNext ? <Link href={pageHref(filters.page + 1)} className={buttonVariants({ variant: "outline" })}>{t("next")}</Link> : null}
        </nav>
      ) : null}
    </>
  );
}
