"use client";

import { ArrowLeftRight, Gift, Tag } from "lucide-react";
import { useFormatter, useNow, useTranslations } from "next-intl";
import { Avatar } from "@/components/avatar";
import { Link } from "@/i18n/navigation";
import type { Deal } from "@/lib/deals";
import { cn } from "@/lib/utils";
import { PersonName } from "@/components/person-name";

/** One line in a deal list: the other person, what's being exchanged, status, and a nudge if it's my move. */
export function DealRow({ deal }: { deal: Deal }) {
  const t = useTranslations("Deal");
  const format = useFormatter();
  const now = useNow({ updateInterval: 60_000 });
  const other = deal.myRole === "OWNER" ? deal.requester : deal.owner;
  const myMove = (deal.allowedActions ?? []).some((a) => a !== "CANCEL" && a !== "PROPOSE_HANDOVER" && a !== "WITHDRAW" && a !== "REPORT_PROBLEM");
  const Icon = deal.type === "SWAP" ? ArrowLeftRight : deal.type === "SELL" ? Tag : Gift;

  return (
    <Link href={`/deals/${deal.publicId}`} className="flex items-center gap-3 rounded-lg border p-3 hover:bg-accent">
      <Avatar url={other?.avatarUrl} name={other?.displayName} className="size-10" />
      <div className="grid min-w-0 flex-1 gap-0.5">
        <p className="truncate text-sm">
          <span className="font-medium"><PersonName name={other?.displayName} /></span>{" "}
          <span className="text-muted-foreground">
            {t(deal.myRole === "OWNER" ? `incoming.${deal.type ?? "SWAP"}` : `outgoing.${deal.type ?? "SWAP"}`)}
          </span>
        </p>
        <p className="flex items-center gap-1 truncate text-sm">
          <Icon className="size-3.5 shrink-0 text-muted-foreground" aria-hidden />
          <span className="truncate">
            {deal.targetListing?.title}
            {deal.offeredListing ? ` ⇄ ${deal.offeredListing.title}` : ""}
          </span>
        </p>
        {deal.updatedAt ? (
          <p className="text-xs text-muted-foreground">{format.relativeTime(new Date(deal.updatedAt), now)}</p>
        ) : null}
      </div>
      <div className="grid justify-items-end gap-1">
        <StatusBadge status={deal.status} />
        {myMove ? <span className="text-xs font-medium text-primary">{t("yourMove")}</span> : null}
      </div>
    </Link>
  );
}

export function StatusBadge({ status }: { status?: Deal["status"] }) {
  const t = useTranslations("Deal");
  if (!status) return null;
  const tone =
    status === "COMPLETED" ? "bg-emerald-100 text-emerald-900"
    : status === "ACCEPTED" || status === "SCHEDULED" ? "bg-sky-100 text-sky-900"
    : status === "PROPOSED" ? "bg-amber-100 text-amber-900"
    : "bg-muted text-muted-foreground";
  return <span className={cn("rounded-full px-2 py-0.5 text-xs font-medium", tone)}>{t(`status.${status}`)}</span>;
}
