"use client";

import { useQuery } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useEffect, useState } from "react";
import { DealRow } from "@/components/deals/deal-row";
import { FormMessage } from "@/components/form-field";
import { useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import { DEAL_STATUSES, type DealStatus } from "@/lib/deals";
import { cn } from "@/lib/utils";

type Role = "all" | "owner" | "requester";
const ROLES: Role[] = ["all", "requester", "owner"];
// ponytail: one page of 50 per tab; add paging when someone has more deals than that in one status.
const PAGE_SIZE = 50;

export function MyDeals() {
  const t = useTranslations("MyDeals");
  const td = useTranslations("Deal");
  const { status: auth } = useAuth();
  const router = useRouter();
  const [status, setStatus] = useState<DealStatus | "ALL">("ALL");
  const [role, setRole] = useState<Role>("all");

  useEffect(() => {
    if (auth === "anonymous") router.replace("/login");
  }, [auth, router]);

  const query = useQuery({
    queryKey: ["deals", "mine", status, role],
    enabled: auth === "authenticated",
    queryFn: async () => {
      const q = { status: status === "ALL" ? undefined : status, role: role === "all" ? undefined : role, size: PAGE_SIZE };
      const { data, code } = await attempt(api.GET("/api/v1/me/deals", { params: { query: q } }));
      if (!data) throw new Error(code);
      return data.items ?? [];
    },
  });

  return (
    <div className="grid gap-4">
      <div role="tablist" aria-label={t("byRole")} className="grid grid-cols-3 rounded-lg bg-muted p-1 text-sm">
        {ROLES.map((r) => (
          <button key={r} role="tab" aria-selected={r === role} onClick={() => setRole(r)}
            className={cn("rounded-md py-1.5", r === role && "bg-background font-medium shadow-sm")}>
            {t(`role.${r}`)}
          </button>
        ))}
      </div>
      <div role="tablist" aria-label={t("byStatus")} className="flex flex-wrap gap-1">
        {(["ALL", ...DEAL_STATUSES] as const).map((s) => (
          <button key={s} role="tab" aria-selected={s === status} onClick={() => setStatus(s)}
            className={cn("rounded-full px-3 py-1 text-sm", s === status ? "bg-primary text-primary-foreground" : "bg-muted")}>
            {s === "ALL" ? t("all") : td(`status.${s}`)}
          </button>
        ))}
      </div>
      <FormMessage code={query.error?.message} />
      {query.data?.length === 0 ? <p className="py-8 text-center text-muted-foreground">{t("empty")}</p> : null}
      <ul className="grid gap-2">
        {(query.data ?? []).map((d) => <li key={d.publicId}><DealRow deal={d} /></li>)}
      </ul>
    </div>
  );
}
