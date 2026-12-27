"use client";

import { useQuery } from "@tanstack/react-query";
import { useFormatter, useTranslations } from "next-intl";
import { FormMessage } from "@/components/form-field";
import { Link } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";

/** Headline numbers; the two queues link straight to their pages. */
export function AdminDashboard() {
  const t = useTranslations("Admin");
  const td = useTranslations("Deal");
  const format = useFormatter();
  const stats = useQuery({
    queryKey: ["admin", "stats"],
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/admin/stats"));
      if (!data) throw new Error(code);
      return data;
    },
  });
  if (stats.error) return <FormMessage code={stats.error.message} />;
  const s = stats.data;
  if (!s) return null;

  const tiles = [
    { label: t("stats.openReports"), value: s.openReports, href: "/admin/reports", urgent: (s.openReports ?? 0) > 0 },
    { label: t("stats.pendingArticles"), value: s.pendingArticles, href: "/admin/articles", urgent: (s.pendingArticles ?? 0) > 0 },
    { label: t("stats.users"), value: s.users, href: "/admin/users" },
    { label: t("stats.suspendedUsers"), value: s.suspendedUsers, href: "/admin/users" },
    { label: t("stats.activeListings"), value: s.activeListings, href: "/admin/listings" },
  ];
  return (
    <div className="grid gap-6">
      <ul className="grid grid-cols-2 gap-3 lg:grid-cols-5">
        {tiles.map((tile) => (
          <li key={tile.label}>
            <Link href={tile.href} className="grid gap-1 rounded-2xl border p-4 transition-shadow hover:shadow-md">
              <span className={tile.urgent ? "text-3xl font-medium text-flag-red" : "text-3xl font-medium"}>
                {format.number(tile.value ?? 0)}
              </span>
              <span className="text-sm text-muted-foreground">{tile.label}</span>
            </Link>
          </li>
        ))}
      </ul>
      <section className="grid gap-3 rounded-2xl border p-4">
        <h2 className="font-medium">{t("stats.deals")}</h2>
        <dl className="grid grid-cols-2 gap-2 text-sm sm:grid-cols-4">
          {Object.entries(s.dealsByStatus ?? {}).map(([status, n]) => (
            <div key={status} className="rounded-xl bg-muted p-3">
              <dt className="text-muted-foreground">{td(`status.${status}` as "status.PROPOSED")}</dt>
              <dd className="text-xl font-medium">{format.number(n)}</dd>
            </div>
          ))}
        </dl>
      </section>
    </div>
  );
}
