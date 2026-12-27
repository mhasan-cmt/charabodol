"use client";

import { useQuery } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useEffect, useState } from "react";
import { FormMessage } from "@/components/form-field";
import { ListingCard } from "@/components/listings/listing-card";
import { Button, buttonVariants } from "@/components/ui/button";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import { STATUSES } from "@/lib/listings";
import { cn } from "@/lib/utils";

type Status = (typeof STATUSES)[number];
const TABS: (Status | "ALL")[] = ["ALL", "DRAFT", "ACTIVE", "RESERVED", "COMPLETED", "ARCHIVED"];
// ponytail: one page of 50 — a user has at most 20 active + 20 drafts; add paging if archives grow past that.
const PAGE_SIZE = 50;

export function MyListings() {
  const t = useTranslations("MyListings");
  const tl = useTranslations("Listing");
  const { status: auth } = useAuth();
  const router = useRouter();
  const [tab, setTab] = useState<(typeof TABS)[number]>("ALL");
  const [error, setError] = useState<string>();

  useEffect(() => {
    if (auth === "anonymous") router.replace("/login");
  }, [auth, router]);

  const query = useQuery({
    queryKey: ["my-listings", tab],
    enabled: auth === "authenticated",
    queryFn: async () => {
      const status = tab === "ALL" ? undefined : tab;
      const { data, code } = await attempt(api.GET("/api/v1/me/listings", { params: { query: { status, size: PAGE_SIZE } } }));
      if (!data) throw new Error(code);
      return data.items ?? [];
    },
  });

  const archive = async (id: string) => {
    if (!window.confirm(t("archiveConfirm"))) return; // one-way: archived listings can't come back
    setError(undefined);
    const { code } = await attempt(api.POST("/api/v1/listings/{id}/archive", { params: { path: { id } } }));
    if (code) return setError(code);
    void query.refetch();
  };

  const republish = async (id: string) => {
    setError(undefined);
    const { code } = await attempt(api.POST("/api/v1/listings/{id}/publish", { params: { path: { id } } }));
    if (code) return setError(code);
    void query.refetch();
  };

  return (
    <div className="grid gap-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div role="tablist" className="flex flex-wrap gap-1">
          {TABS.map((s) => (
            <button
              key={s}
              role="tab"
              aria-selected={s === tab}
              onClick={() => setTab(s)}
              className={cn("rounded-full px-3 py-1 text-sm", s === tab ? "bg-primary text-primary-foreground" : "bg-muted")}
            >
              {s === "ALL" ? t("all") : tl(`status.${s}`)}
            </button>
          ))}
        </div>
        <Link href="/listings/new" className={buttonVariants({ size: "sm" })}>
          {t("new")}
        </Link>
      </div>
      <FormMessage code={error ?? query.error?.message} />
      {query.data && query.data.length === 0 ? <p className="py-8 text-center text-muted-foreground">{t("empty")}</p> : null}
      <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
        {(query.data ?? []).map((l) => {
          const editable = l.status === "DRAFT" || l.status === "ACTIVE";
          return (
            <li key={l.publicId} className="grid gap-1">
              <ListingCard listing={l} showStatus href={l.status === "DRAFT" ? `/listings/${l.publicId}/edit` : undefined} />
              {editable || l.status === "RESERVED" ? (
                <div className="flex flex-wrap gap-1">
                  {editable ? (
                    <Link href={`/listings/${l.publicId}/edit`} className={buttonVariants({ size: "sm", variant: "outline" })}>
                      {t("edit")}
                    </Link>
                  ) : (
                    // After a disputed deal the plant stays reserved until its owner decides (EC06).
                    <Button size="sm" variant="outline" onClick={() => void republish(l.publicId!)}>
                      {t("republish")}
                    </Button>
                  )}
                  <Button size="sm" variant="ghost" onClick={() => void archive(l.publicId!)}>
                    {t("archive")}
                  </Button>
                </div>
              ) : null}
            </li>
          );
        })}
      </ul>
    </div>
  );
}
