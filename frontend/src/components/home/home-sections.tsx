import { Coffee, Gift, Heart, PenLine, Plus } from "lucide-react";
import { connection } from "next/server";
import { getTranslations } from "next-intl/server";
import { ArticleCard } from "@/components/blog/article-card";
import { SectionHeading } from "@/components/home/section-heading";
import { siteConfig } from "@/config/site";
import { ListingGrid } from "@/components/listings/listing-card";
import { Reveal } from "@/components/reveal";
import { buttonVariants } from "@/components/ui/button";
import { Link } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import type { ListingType } from "@/lib/listings";
import { cn } from "@/lib/utils";

const LATEST = 8;
const BLOG_ITEMS = 5;

const SECTION = { SWAP: "swaps", GIVEAWAY: "giveaways", SELL: "sales" } as const;

export async function LatestListings({ type }: { type: ListingType }) {
  await connection(); // fresh per request, not frozen at build time
  const [t, { data }] = await Promise.all([
    getTranslations("Home"),
    api.GET("/api/v1/listings", { params: { query: { type, size: LATEST } } }),
  ]);
  const key = SECTION[type];
  return (
    <section className="mx-auto max-w-6xl px-4 py-12">
      <SectionHeading
        eyebrow={t(`${key}.eyebrow`)}
        title={t(`${key}.title`)}
        action={{ href: { pathname: "/listings", query: { type } }, label: t("seeAll") }}
      />
      <Reveal>
        <ListingGrid listings={data?.items ?? []} empty={t("empty")} />
      </Reveal>
    </section>
  );
}

/** Lead article large on the left, the next four in a 2×2 grid, like a magazine front page. */
export async function BlogHighlights() {
  await connection();
  const [t, { data }] = await Promise.all([
    getTranslations("Home.blog"),
    api.GET("/api/v1/articles", { params: { query: { size: BLOG_ITEMS } } }),
  ]);
  const [lead, ...rest] = data?.items ?? [];
  if (!lead) return null; // no published articles yet: skip the section rather than show an empty shell
  return (
    <section className="bg-muted/60 py-20">
      <div className="mx-auto max-w-6xl px-4">
        <SectionHeading eyebrow={t("eyebrow")} title={t("title")} action={{ href: "/blog", label: t("all") }} />
        <div className="grid gap-4 lg:grid-cols-2">
          <Reveal>
            <ArticleCard article={lead} featured />
          </Reveal>
          <div className="grid gap-4 sm:grid-cols-2">
            {rest.map((a, i) => (
              <Reveal key={a.publicId} delay={(i + 1) * 80}>
                <ArticleCard article={a} />
              </Reveal>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}

/** Closing call to action on a deep-green card. */
export async function CtaBand() {
  const t = await getTranslations("Home.cta");
  return (
    <section className="mx-auto max-w-6xl px-4 py-16">
      <Reveal className="relative overflow-hidden rounded-3xl bg-brand-deep px-6 py-14 text-center text-white md:px-16">
        <div className="absolute inset-0 bg-[radial-gradient(50%_80%_at_10%_100%,#2fb37a66,transparent_70%),radial-gradient(40%_60%_at_90%_0%,#e2384b33,transparent_70%)]" aria-hidden />
        <div className="relative mx-auto grid max-w-2xl justify-items-center gap-4">
          <Gift className="animate-float size-10 text-brand-bright" strokeWidth={1.5} aria-hidden />
          <h2 className="text-3xl md:text-4xl">{t("title")}</h2>
          <p className="text-white/75">{t("body")}</p>
          <div className="mt-2 flex flex-wrap justify-center gap-3">
            <Link href="/listings/new" className={cn(buttonVariants({ size: "lg" }), "rounded-full bg-white text-brand-deep hover:bg-sage")}>
              <Plus aria-hidden />
              {t("post")}
            </Link>
            <Link href="/me/articles/new" className={cn(buttonVariants({ size: "lg", variant: "ghost" }), "rounded-full border border-white/25 text-white hover:bg-white/10 hover:text-white")}>
              <PenLine aria-hidden />
              {t("write")}
            </Link>
          </div>
        </div>
      </Reveal>
    </section>
  );
}

/** Warm "keep the site running" band: tips go to an external page (Superchat BD); swaps stay free. */
export async function SupportBand() {
  const t = await getTranslations("Home.support");
  return (
    <section className="mx-auto max-w-6xl px-4 pb-16">
      <Reveal className="grid items-center gap-6 rounded-3xl border border-amber-200 bg-gradient-to-br from-amber-50 to-orange-50 p-6 md:grid-cols-[auto_1fr_auto] md:p-10">
        <span className="grid size-16 place-items-center rounded-2xl bg-amber-100 text-amber-700">
          <Coffee className="animate-float size-8" strokeWidth={1.75} aria-hidden />
        </span>
        <div className="grid gap-2">
          <h2 className="text-2xl font-medium tracking-tight text-amber-950 md:text-3xl">{t("title")}</h2>
          <p className="max-w-2xl leading-relaxed text-amber-900/80">{t("body")}</p>
        </div>
        <a
          href={siteConfig.supportUrl}
          target="_blank"
          rel="noopener noreferrer"
          className={cn(buttonVariants({ size: "lg" }), "w-fit rounded-full bg-amber-600 text-white hover:bg-amber-700")}
        >
          <Heart className="fill-current" aria-hidden />
          {t("button")}
        </a>
      </Reveal>
    </section>
  );
}
