import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { connection } from "next/server";
import { getFormatter, getLocale, getTranslations } from "next-intl/server";
import { cache, Suspense } from "react";
import { Avatar } from "@/components/avatar";
import { ListingGrid } from "@/components/listings/listing-card";
import { BlockButton } from "@/components/profile/block-button";
import { ReportButton } from "@/components/report-button";
import { Stars } from "@/components/stars";
import { api } from "@/lib/api/client";
import { PersonName } from "@/components/person-name";

// Public profile — server-rendered for SEO (CLAUDE.md). React cache() dedupes metadata + page fetch.
const getProfile = cache(async (publicId: string) => {
  await connection(); // request-time render (openapi-fetch isn't prerender-safe)
  const { data, response } = await api.GET("/api/v1/users/{publicId}", { params: { path: { publicId } } });
  if (data) return data;
  if (response.status === 404 || response.status === 400) return undefined; // unknown or malformed id
  throw new Error(`Profile fetch failed: ${response.status}`); // outage ≠ "user doesn't exist"
});

export async function generateMetadata({ params }: PageProps<"/[locale]/users/[publicId]">): Promise<Metadata> {
  const profile = await getProfile((await params).publicId);
  return profile ? { title: profile.displayName, description: profile.bio } : {};
}

export default function Page({ params }: PageProps<"/[locale]/users/[publicId]">) {
  return (
    <main className="mx-auto w-full max-w-4xl flex-1 px-4 py-10">
      <Suspense>
        <Profile params={params} />
      </Suspense>
    </main>
  );
}

async function Profile({ params }: { params: PageProps<"/[locale]/users/[publicId]">["params"] }) {
  const profile = await getProfile((await params).publicId);
  if (!profile) notFound();
  const [t, format, locale] = await Promise.all([getTranslations("Profile"), getFormatter(), getLocale()]);
  const area = locale === "bn" ? profile.area?.nameBn : profile.area?.nameEn;
  const stats = profile.stats;

  return (
    <article className="grid gap-6">
      <header className="flex items-center gap-4">
        <Avatar url={profile.avatarUrl} name={profile.displayName} className="size-20 text-2xl" />
        <div>
          <h1 className="text-3xl font-medium tracking-tight md:text-4xl">{profile.displayName}</h1>
          <p className="text-muted-foreground">{area}</p>
          {profile.memberSince ? (
            <p className="text-sm text-muted-foreground">
              {t("memberSince", { date: format.dateTime(new Date(profile.memberSince), { year: "numeric", month: "long" }) })}
            </p>
          ) : null}
        </div>
      </header>
      {profile.bio ? <p className="whitespace-pre-line">{profile.bio}</p> : null}
      <BlockButton publicId={profile.publicId!} />
      <ReportButton targetType="USER" targetId={profile.publicId!} ownerId={profile.publicId} />
      <dl className="grid grid-cols-3 gap-2 text-center">
        <Stat label={t("completedSwaps")} value={format.number(stats?.completedSwaps ?? 0)} />
        <Stat label={t("completedGiveaways")} value={format.number(stats?.completedGiveaways ?? 0)} />
        <Stat
          label={t("rating")}
          value={stats?.averageRating ? `★ ${format.number(stats.averageRating, { maximumFractionDigits: 1 })}` : t("noRating")}
          note={stats?.ratingCount ? t("ratingCount", { count: stats.ratingCount }) : undefined}
        />
      </dl>
      <section className="grid gap-3">
        <h2 className="text-lg font-semibold">{t("listings")}</h2>
        <Listings publicId={profile.publicId!} empty={t("noListings")} />
      </section>
      <section className="grid gap-3">
        <h2 className="text-lg font-semibold">{t("reviews")}</h2>
        <Reviews publicId={profile.publicId!} empty={t("noReviews")} />
      </section>
    </article>
  );
}

/** ponytail: latest 20 revealed reviews, no paging — add it when someone has more worth reading. */
async function Reviews({ publicId, empty }: { publicId: string; empty: string }) {
  const [{ data }, t, format] = await Promise.all([
    api.GET("/api/v1/users/{publicId}/reviews", { params: { path: { publicId }, query: { size: 20 } } }),
    getTranslations("Review"),
    getFormatter(),
  ]);
  const reviews = data?.items ?? [];
  if (reviews.length === 0) return <p className="text-muted-foreground">{empty}</p>;
  return (
    <ul className="grid gap-3">
      {reviews.map((r, i) => (
        <li key={i} className="grid gap-1 rounded-lg border p-3 text-sm">
          <p className="flex flex-wrap items-center gap-2">
            <Stars rating={r.rating ?? 0} label={t("stars", { count: r.rating ?? 0 })} />
            <span className="font-medium"><PersonName name={r.reviewer?.displayName} /></span>
            {r.createdAt ? (
              <span className="text-xs text-muted-foreground">{format.dateTime(new Date(r.createdAt), { dateStyle: "medium" })}</span>
            ) : null}
          </p>
          {r.comment ? <p className="whitespace-pre-line">{r.comment}</p> : null}
        </li>
      ))}
    </ul>
  );
}

async function Listings({ publicId, empty }: { publicId: string; empty: string }) {
  const { data } = await api.GET("/api/v1/users/{publicId}/listings", { params: { path: { publicId }, query: { size: 24 } } });
  return <ListingGrid listings={data?.items ?? []} empty={empty} />;
}

function Stat({ label, value, note }: { label: string; value: string; note?: string }) {
  return (
    <div className="rounded-lg border p-3">
      <dt className="text-sm text-muted-foreground">{label}</dt>
      <dd className="text-lg font-semibold">{value}</dd>
      {note ? <dd className="text-xs text-muted-foreground">{note}</dd> : null}
    </div>
  );
}
