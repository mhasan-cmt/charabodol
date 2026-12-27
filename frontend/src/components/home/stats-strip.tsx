import { connection } from "next/server";
import { getFormatter, getTranslations } from "next-intl/server";
import { api } from "@/lib/api/client";

/** Dark band of live numbers under the hero, all from public endpoints (Bangla digits via Intl). */
export async function StatsStrip() {
  await connection(); // live counts, not build-time ones
  const [t, format, listings, giveaways, areas, articles] = await Promise.all([
    getTranslations("Home.stats"),
    getFormatter(),
    api.GET("/api/v1/listings", { params: { query: { size: 1 } } }),
    api.GET("/api/v1/listings", { params: { query: { type: "GIVEAWAY", size: 1 } } }),
    api.GET("/api/v1/areas"),
    api.GET("/api/v1/articles", { params: { query: { size: 1 } } }),
  ]);
  const stats = [
    { value: listings.data?.total, label: t("listings") },
    { value: giveaways.data?.total, label: t("giveaways") },
    { value: areas.data?.length, label: t("areas") },
    { value: articles.data?.total, label: t("articles") },
    { value: 0, label: t("price"), literal: true },
  ];

  return (
    <section aria-label={t("label")} className="bg-night text-white">
      <dl className="mx-auto grid max-w-6xl grid-cols-2 divide-white/10 px-4 py-4 sm:grid-cols-3 sm:py-0 lg:grid-cols-5 lg:divide-x">
        {stats.map((s) => (
          <div key={s.label} className="grid content-start gap-1 px-4 py-5 last:col-span-2 sm:py-8 sm:last:col-span-1 lg:px-6">
            <dd className="order-first text-4xl font-medium tracking-tight text-brand-bright md:text-5xl">
              {format.number(s.value ?? 0)}
              {s.literal ? <span className="ml-1 text-2xl">৳</span> : s.value ? <sup className="ml-0.5 text-lg">+</sup> : null}
            </dd>
            <dt className="text-sm text-white/65">{s.label}</dt>
          </div>
        ))}
      </dl>
    </section>
  );
}
