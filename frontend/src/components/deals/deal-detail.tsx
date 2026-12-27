"use client";

import { useQuery } from "@tanstack/react-query";
import { useFormatter, useTranslations } from "next-intl";
import { useEffect } from "react";
import { DealActions } from "@/components/deals/deal-actions";
import { DealReviews } from "@/components/deals/deal-reviews";
import { StatusBadge } from "@/components/deals/deal-row";
import { CostSummary } from "@/components/deals/listing-deal-panel";
import { FormMessage } from "@/components/form-field";
import { ListingCard } from "@/components/listings/listing-card";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import type { Deal, DealEvent } from "@/lib/deals";
import { nameOrDeleted } from "@/components/person-name";

/** Participant-only deal page: both plants, handover, confirmations, actions and the timeline. */
export function DealDetail({ id }: { id: string }) {
  const t = useTranslations("Deal");
  const name = useNameOrDeleted();
  const format = useFormatter();
  const { status } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  const query = useQuery({
    queryKey: ["deal", id],
    enabled: status === "authenticated",
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/deals/{id}", { params: { path: { id } } }));
      if (!data) throw new Error(code);
      return data;
    },
  });
  if (query.error) return <FormMessage code={query.error.message} />;
  const deal = query.data;
  if (!deal) return null;

  const other = deal.myRole === "OWNER" ? deal.requester : deal.owner;
  const when = (iso?: string) => (iso ? format.dateTime(new Date(iso), { dateStyle: "medium", timeStyle: "short" }) : "");
  const open = deal.status === "PROPOSED" || deal.status === "ACCEPTED" || deal.status === "SCHEDULED";

  return (
    <article className="grid gap-6">
      <header className="grid gap-1">
        <div className="flex items-center gap-2">
          <StatusBadge status={deal.status} />
          <span className="text-sm text-muted-foreground">{t(`kind.${deal.type ?? "SWAP"}`)}</span>
        </div>
        <h1 className="text-xl font-semibold">
          {t.rich(deal.myRole === "OWNER" ? `headline.incoming.${deal.type ?? "SWAP"}` : `headline.outgoing.${deal.type ?? "SWAP"}`, {
            name: name(other?.displayName),
            who: (chunks) => <Link href={`/users/${other?.publicId}`} className="underline">{chunks}</Link>,
          })}
        </h1>
        {open && deal.expiresAt ? <p className="text-sm text-muted-foreground">{t("expires", { date: when(deal.expiresAt) })}</p> : null}
        {deal.conversationId ? (
          <Link href={`/messages/${deal.conversationId}`} className="w-fit text-sm font-medium underline">{t("openChat")}</Link>
        ) : null}
      </header>

      <div className="grid grid-cols-2 gap-3 sm:max-w-md">
        {deal.targetListing ? <ListingCard listing={deal.targetListing} /> : null}
        {deal.offeredListing ? <ListingCard listing={deal.offeredListing} /> : null}
      </div>

      <CostSummary price={deal.price} deliveryCharge={deal.delivery?.charge} />
      {deal.delivery ? (
        <p className="text-sm"><span className="font-medium">{t("addressLabel")}:</span> {deal.delivery.address}</p>
      ) : null}
      {deal.message ? <blockquote className="border-l-4 pl-3 whitespace-pre-line">{deal.message}</blockquote> : null}
      <Outcome deal={deal} />
      <Handover deal={deal} when={when} />
      {deal.status === "SCHEDULED" ? <Confirmations deal={deal} when={when} /> : null}
      <DealActions deal={deal} />
      {deal.status === "COMPLETED" ? <DealReviews dealId={id} otherName={name(other?.displayName)} /> : null}
      <Timeline deal={deal} when={when} />
    </article>
  );
}

function Outcome({ deal }: { deal: Deal }) {
  const t = useTranslations("Deal");
  const reason = deal.status === "DECLINED" ? deal.declineReason : deal.status === "CANCELLED" ? deal.cancelReason : undefined;
  if (!reason) return null;
  const key = `reasons.${reason}` as "reasons.DISPUTE"; // system codes are translated; people's own words shown as-is
  return <p className="rounded-lg bg-muted p-3 text-sm">{t.has(key) ? t(key) : reason}</p>;
}

function Handover({ deal, when }: { deal: Deal; when: (iso?: string) => string }) {
  const t = useTranslations("Deal");
  const h = deal.handover;
  if (!h) return null;
  const mine = h.proposedBy === (deal.myRole === "OWNER" ? deal.owner : deal.requester)?.publicId;
  return (
    <section className="grid gap-1 rounded-lg border p-3 text-sm">
      <h2 className="font-medium">{t("handover.title")}</h2>
      <p>{t(`method.${h.method ?? "MEETUP"}`)} · {h.place}</p>
      <p>{when(h.at)}</p>
      <p className="text-muted-foreground">
        {h.confirmedAt ? t("handover.confirmed") : mine ? t("handover.waitingOther") : t("handover.waitingYou")}
      </p>
    </section>
  );
}

function Confirmations({ deal, when }: { deal: Deal; when: (iso?: string) => string }) {
  const t = useTranslations("Deal");
  const name = useNameOrDeleted();
  const rows: [string, string | undefined][] =
    deal.type === "SWAP"
      ? [[name(deal.owner?.displayName), deal.ownerConfirmedAt], [name(deal.requester?.displayName), deal.requesterConfirmedAt]]
      : [[name(deal.requester?.displayName), deal.requesterConfirmedAt]];
  return (
    <section className="grid gap-1 rounded-lg border p-3 text-sm">
      <h2 className="font-medium">{t("received.title")}</h2>
      {rows.map(([name, at]) => (
        <p key={name}>{at ? t("received.yes", { name, date: when(at) }) : t("received.no", { name })}</p>
      ))}
      <p className="text-xs text-muted-foreground">{t(`received.hint.${deal.type ?? "SWAP"}`)}</p>
    </section>
  );
}

function Timeline({ deal, when }: { deal: Deal; when: (iso?: string) => string }) {
  const t = useTranslations("Deal");
  const name = useNameOrDeleted();
  const events = deal.events ?? [];
  const nameOf = (e: DealEvent) =>
    !e.actor ? t("system") : e.actor === deal.owner?.publicId ? name(deal.owner?.displayName) : name(deal.requester?.displayName);
  return (
    <section className="grid gap-2">
      <h2 className="font-medium">{t("timeline")}</h2>
      <ol className="grid gap-2 border-l pl-4">
        {events.map((e, i) => {
          const key = e.payload?.type ?? e.toStatus ?? "PROPOSED";
          return (
            <li key={i} className="text-sm">
              <p>
                <span className="font-medium">{nameOf(e)}</span> {t(`event.${key as "PROPOSED"}`)}
              </p>
              <p className="text-xs text-muted-foreground">{when(e.createdAt)}</p>
            </li>
          );
        })}
      </ol>
    </section>
  );
}

/** Display name, or "deleted user" for an erased account (EC41). */
function useNameOrDeleted() {
  const t = useTranslations("Chat");
  return (n?: string) => nameOrDeleted(n, t("deletedUser"));
}
