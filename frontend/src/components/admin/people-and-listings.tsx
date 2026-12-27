"use client";

import { useQuery } from "@tanstack/react-query";
import { useFormatter, useTranslations } from "next-intl";
import { useState } from "react";
import { Pill } from "@/components/admin/admin-shell";
import { FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Link } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";

const PAGE = 50;
// ponytail: first 50 rows per search; add paging when the community outgrows it.

function SearchBox({ onSearch }: { onSearch: (q: string) => void }) {
  const t = useTranslations("Admin");
  const [q, setQ] = useState("");
  return (
    <form role="search" className="flex gap-2" onSubmit={(e) => { e.preventDefault(); onSearch(q.trim()); }}>
      <Input aria-label={t("search")} placeholder={t("search")} value={q} onChange={(e) => setQ(e.target.value)} />
      <Button type="submit" variant="outline">{t("search")}</Button>
    </form>
  );
}

/** People: search by name or email, suspend/unsuspend (EC07). Shared-IP counts help spot duplicate accounts (EC10). */
export function UsersTable() {
  const t = useTranslations("Admin");
  const format = useFormatter();
  const [q, setQ] = useState("");
  const [error, setError] = useState<string>();
  const query = useQuery({
    queryKey: ["admin", "users", q],
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/admin/users", { params: { query: { q: q || undefined, size: PAGE } } }));
      if (!data) throw new Error(code);
      return data.items ?? [];
    },
  });

  const toggle = async (id: string, name: string, suspended: boolean) => {
    if (!suspended && !window.confirm(t("suspendConfirm", { name }))) return;
    setError(undefined);
    const path = suspended ? "/api/v1/admin/users/{id}/unsuspend" : "/api/v1/admin/users/{id}/suspend";
    const { code } = await attempt(api.POST(path, { params: { path: { id } } }));
    if (code) return setError(code);
    void query.refetch();
  };

  return (
    <div className="grid gap-4">
      <SearchBox onSearch={setQ} />
      <FormMessage code={error ?? query.error?.message} />
      <ul className="grid gap-2">
        {(query.data ?? []).map((u) => {
          const suspended = u.status === "SUSPENDED";
          return (
            <li key={u.publicId} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border p-3">
              <div className="grid gap-0.5 text-sm">
                <p className="flex flex-wrap items-center gap-2">
                  <Link href={`/users/${u.publicId}`} className="font-medium hover:underline">{u.displayName}</Link>
                  <Pill tone={suspended ? "warn" : "ok"}>{t(`status.${u.status}` as "status.ACTIVE")}</Pill>
                  {u.role === "ADMIN" ? <Pill>ADMIN</Pill> : null}
                </p>
                <p className="wrap-anywhere text-muted-foreground">{u.email} · {u.area}</p>
                <p className="text-xs text-muted-foreground">
                  {t("liveListings", { count: u.liveListings ?? 0 })}
                  {u.openReports ? <> · <span className="text-red-700">{t("reports", { count: u.openReports })}</span></> : null}
                  {u.sameIpAccounts ? ` · ${t("sameIp", { count: u.sameIpAccounts })}` : null}
                  {u.createdAt ? ` · ${format.dateTime(new Date(u.createdAt), { dateStyle: "medium" })}` : null}
                </p>
              </div>
              {u.role !== "ADMIN" ? (
                <Button size="sm" variant={suspended ? "outline" : "destructive"} onClick={() => void toggle(u.publicId!, u.displayName ?? "", suspended)}>
                  {suspended ? t("unsuspend") : t("suspend")}
                </Button>
              ) : null}
            </li>
          );
        })}
      </ul>
    </div>
  );
}

/** Listings: search by title, remove (ends open deals first). */
export function ListingsTable() {
  const t = useTranslations("Admin");
  const tl = useTranslations("Listing");
  const [q, setQ] = useState("");
  const [error, setError] = useState<string>();
  const query = useQuery({
    queryKey: ["admin", "listings", q],
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/admin/listings", { params: { query: { q: q || undefined, size: PAGE } } }));
      if (!data) throw new Error(code);
      return data.items ?? [];
    },
  });

  const remove = async (id: string) => {
    if (!window.confirm(t("removeConfirm"))) return;
    setError(undefined);
    const { code } = await attempt(api.POST("/api/v1/admin/listings/{id}/remove", { params: { path: { id } } }));
    if (code) return setError(code);
    void query.refetch();
  };

  return (
    <div className="grid gap-4">
      <SearchBox onSearch={setQ} />
      <FormMessage code={error ?? query.error?.message} />
      <ul className="grid gap-2">
        {(query.data ?? []).map((l) => (
          <li key={l.publicId} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border p-3 text-sm">
            <div className="grid gap-0.5">
              <p className="flex flex-wrap items-center gap-2">
                <Link href={`/listings/${l.publicId}`} className="font-medium hover:underline">{l.title}</Link>
                <Pill tone={l.status === "REMOVED" ? "warn" : "ok"}>{tl(`status.${l.status}` as "status.ACTIVE")}</Pill>
                <Pill>{tl(`type.${l.type}` as "type.SWAP")}</Pill>
              </p>
              <p className="text-muted-foreground">
                <Link href={`/users/${l.ownerId}`} className="hover:underline">{l.ownerName}</Link>
                {l.openReports ? <> · <span className="text-red-700">{t("reports", { count: l.openReports })}</span></> : null}
              </p>
            </div>
            {l.status !== "REMOVED" ? (
              <Button size="sm" variant="destructive" onClick={() => void remove(l.publicId!)}>{t("remove")}</Button>
            ) : null}
          </li>
        ))}
      </ul>
    </div>
  );
}
