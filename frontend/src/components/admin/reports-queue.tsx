"use client";

import { useQuery } from "@tanstack/react-query";
import { ExternalLink } from "lucide-react";
import { useFormatter, useTranslations } from "next-intl";
import { useState } from "react";
import { Pill } from "@/components/admin/admin-shell";
import { FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Link } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import type { components } from "@/lib/api/schema";
import { cn } from "@/lib/utils";

type Report = components["schemas"]["AdminReport"];
type Status = "OPEN" | "ACTIONED" | "DISMISSED";
type Action = "DISMISS" | "REMOVE_CONTENT" | "SUSPEND_USER";
const STATUSES: Status[] = ["OPEN", "ACTIONED", "DISMISSED"];
const REMOVABLE = new Set(["LISTING", "ARTICLE", "COMMENT", "MESSAGE"]);

/** Reports queue: oldest open report first. One action closes every open report on the same target. */
export function ReportsQueue() {
  const t = useTranslations("Admin");
  const [status, setStatus] = useState<Status>("OPEN");
  const query = useQuery({
    queryKey: ["admin", "reports", status],
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/admin/reports", { params: { query: { status, size: 50 } } }));
      if (!data) throw new Error(code);
      return data.items ?? [];
    },
  });

  return (
    <div className="grid gap-4">
      <div role="tablist" className="flex gap-1">
        {STATUSES.map((s) => (
          <button key={s} role="tab" aria-selected={s === status} onClick={() => setStatus(s)}
            className={cn("rounded-full px-3 py-1 text-sm", s === status ? "bg-primary text-primary-foreground" : "bg-muted")}>
            {t(`status.${s}`)}
          </button>
        ))}
      </div>
      <FormMessage code={query.error?.message} />
      {query.data?.length === 0 ? <p className="py-10 text-center text-muted-foreground">{t("empty")}</p> : null}
      <ul className="grid gap-3">
        {(query.data ?? []).map((r) => (
          <li key={r.id}>
            <ReportCard report={r} onDone={() => void query.refetch()} />
          </li>
        ))}
      </ul>
    </div>
  );
}

function ReportCard({ report: r, onDone }: { report: Report; onDone: () => void }) {
  const t = useTranslations("Admin");
  const tDeal = useTranslations("Deal");
  const tReport = useTranslations("Report");
  const format = useFormatter();
  const [note, setNote] = useState("");
  const [state, setState] = useState<{ busy?: boolean; error?: string }>({});
  const open = r.status === "OPEN";

  const act = async (action: Action) => {
    if (action === "SUSPEND_USER" && !window.confirm(t("suspendConfirm", { name: r.targetOwnerName || "?" }))) return;
    setState({ busy: true });
    const { code } = await attempt(
      api.POST("/api/v1/admin/reports/{id}/action", { params: { path: { id: r.id! } }, body: { action, note: note.trim() || undefined } }),
    );
    setState(code ? { error: code } : {});
    if (!code) onDone();
  };

  return (
    <article className="grid gap-3 rounded-2xl border p-4">
      <header className="flex flex-wrap items-center gap-2 text-sm">
        <Pill tone="warn">{t(`target.${r.targetType}` as "target.USER")}</Pill>
        <span className="font-medium">
          {r.reason === "OTHER" ? tReport("other") : tDeal(`reportReasons.${r.reason}` as "reportReasons.SCAM")}
        </span>
        {r.createdAt ? (
          <time className="text-muted-foreground" dateTime={r.createdAt}>
            {format.dateTime(new Date(r.createdAt), { dateStyle: "medium", timeStyle: "short" })}
          </time>
        ) : null}
      </header>
      {r.preview ? <p className="rounded-xl bg-muted p-3 text-sm whitespace-pre-line">{r.preview}</p> : null}
      {r.details ? <p className="text-sm">“{r.details}”</p> : null}
      <p className="flex flex-wrap gap-x-4 gap-y-1 text-xs text-muted-foreground">
        {r.targetOwnerId ? (
          <Link href={`/users/${r.targetOwnerId}`} className="underline">
            {t("owner", { name: r.targetOwnerName || "—" })}
          </Link>
        ) : null}
        <span>{r.reporterId ? t("reportedBy", { name: r.reporterName ?? "" }) : t("system")}</span>
        {r.targetLink ? (
          <Link href={r.targetLink} target="_blank" className="inline-flex items-center gap-1 underline">
            {t("open")} <ExternalLink className="size-3" aria-hidden />
          </Link>
        ) : null}
      </p>
      {r.resolutionNote ? <p className="text-sm text-muted-foreground">{r.resolutionNote}</p> : null}
      {open ? (
        <div className="grid gap-2 sm:grid-cols-[1fr_auto]">
          <Input aria-label={t("note")} placeholder={t("note")} value={note} maxLength={1000} onChange={(e) => setNote(e.target.value)} />
          <div className="flex flex-wrap gap-2">
            <Button size="sm" variant="outline" disabled={state.busy} onClick={() => void act("DISMISS")}>{t("action.DISMISS")}</Button>
            {REMOVABLE.has(r.targetType ?? "") ? (
              <Button size="sm" disabled={state.busy} onClick={() => void act("REMOVE_CONTENT")}>{t("action.REMOVE_CONTENT")}</Button>
            ) : null}
            {r.targetOwnerId ? (
              <Button size="sm" variant="destructive" disabled={state.busy} onClick={() => void act("SUSPEND_USER")}>
                {t("action.SUSPEND_USER")}
              </Button>
            ) : null}
          </div>
        </div>
      ) : null}
      <FormMessage code={state.error} />
    </article>
  );
}
