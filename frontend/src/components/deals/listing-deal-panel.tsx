"use client";

import { useQuery } from "@tanstack/react-query";
import { useLocale, useTranslations } from "next-intl";
import { useState } from "react";
import { selectClass } from "@/components/ui/select-class";
import { DealRow } from "@/components/deals/deal-row";
import { FormField, FormMessage } from "@/components/form-field";
import { Button, buttonVariants } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import { type ListingType, taka } from "@/lib/listings";

type Props = { listingId: string; ownerId: string; type: ListingType; active: boolean; price?: number; deliveryCharge?: number };
type Offer = Pick<Props, "listingId" | "type" | "price" | "deliveryCharge">;

/** Under a listing: the owner sees incoming offers; everyone else can make an offer or request. */
export function ListingDealPanel({ listingId, ownerId, type, active, price, deliveryCharge }: Props) {
  const t = useTranslations("Deal");
  const { status, me } = useAuth();

  if (status === "loading") return null;
  if (!me) {
    return active ? (
      <Link href="/login" className={buttonVariants({ className: "w-full" })}>
        {t(`loginTo.${type}`)}
      </Link>
    ) : null;
  }
  if (me.publicId === ownerId) return <IncomingDeals listingId={listingId} />;
  if (!active) return null;
  return (
    <div className="grid gap-3">
      <AskOwner listingId={listingId} />
      <ProposeForm listingId={listingId} type={type} price={price} deliveryCharge={deliveryCharge} />
    </div>
  );
}

/** "Is this still available?" — opens (or reuses) my conversation with the owner. */
function AskOwner({ listingId }: { listingId: string }) {
  const t = useTranslations("Chat");
  const router = useRouter();
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const open = async () => {
    setBusy(true);
    const { data, code } = await attempt(api.POST("/api/v1/conversations", { body: { listingId } }));
    setBusy(false);
    if (!data) return setError(code);
    router.push(`/messages/${data.publicId}`);
  };
  return (
    <div className="grid gap-1">
      <Button variant="outline" onClick={() => void open()} disabled={busy}>{t("askOwner")}</Button>
      <FormMessage code={error} />
    </div>
  );
}

function IncomingDeals({ listingId }: { listingId: string }) {
  const t = useTranslations("Deal");
  const query = useQuery({
    queryKey: ["deals", "listing", listingId],
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/listings/{id}/deals", { params: { path: { id: listingId } } }));
      if (!data) throw new Error(code);
      return data;
    },
  });
  return (
    <section className="grid gap-2">
      <h2 className="font-medium">{t("incomingTitle")}</h2>
      <FormMessage code={query.error?.message} />
      {query.data?.length === 0 ? <p className="text-sm text-muted-foreground">{t("incomingEmpty")}</p> : null}
      {(query.data ?? []).map((d) => <DealRow key={d.publicId} deal={d} />)}
    </section>
  );
}

function ProposeForm({ listingId, type, price, deliveryCharge }: Offer) {
  const t = useTranslations("Deal");
  const locale = useLocale();
  const router = useRouter();
  const [offered, setOffered] = useState("");
  const [message, setMessage] = useState("");
  const [delivery, setDelivery] = useState(false);
  const [address, setAddress] = useState("");
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  // One key per form: a double tap or network retry returns the same deal (EC03).
  const [idempotencyKey] = useState(() => crypto.randomUUID());

  const mine = useQuery({
    queryKey: ["my-swap-listings"],
    enabled: type === "SWAP",
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/me/listings", { params: { query: { status: "ACTIVE", size: 50 } } }));
      if (!data) throw new Error(code);
      return (data.items ?? []).filter((l) => l.type === "SWAP");
    },
  });

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(undefined);
    if (type === "SWAP" && !offered) return setError("CHOOSE_OFFER");
    if (delivery && !address.trim()) return setError("ADDRESS_REQUIRED");
    setBusy(true);
    const { data, code } = await attempt(
      api.POST("/api/v1/deals", {
        params: { header: { "Idempotency-Key": idempotencyKey } },
        body: {
          targetListingId: listingId,
          offeredListingId: offered || undefined,
          message: message || undefined,
          deliveryAddress: delivery ? address.trim() : undefined,
        },
      }),
    );
    setBusy(false);
    if (!data) return setError(code);
    router.push(`/deals/${data.publicId}`);
  };

  if (type === "SWAP" && mine.data?.length === 0) {
    return (
      <div className="grid gap-2 rounded-lg border p-3 text-sm">
        <p>{t("needSwapListing")}</p>
        <Link href="/listings/new" className={buttonVariants({ variant: "outline", size: "sm", className: "w-fit" })}>
          {t("postOne")}
        </Link>
      </div>
    );
  }

  return (
    <form onSubmit={submit} className="grid gap-3 rounded-lg border p-3">
      {type === "SWAP" ? (
        <FormField label={t("offerWhich")}>
          {(f) => (
            <select {...f} className={selectClass} value={offered} onChange={(e) => setOffered(e.target.value)}>
              <option value="">{t("offerPlaceholder")}</option>
              {(mine.data ?? []).map((l) => <option key={l.publicId} value={l.publicId}>{l.title}</option>)}
            </select>
          )}
        </FormField>
      ) : null}
      {deliveryCharge != null ? (
        <fieldset className="grid gap-2">
          <legend className="mb-1 text-sm font-medium">{t("howToGet")}</legend>
          <label className="flex items-center gap-2 text-sm">
            <input type="radio" name="how" checked={!delivery} onChange={() => setDelivery(false)} />
            {t("pickup")}
          </label>
          <label className="flex items-center gap-2 text-sm">
            <input type="radio" name="how" checked={delivery} onChange={() => setDelivery(true)} />
            {t("delivery", { charge: taka(deliveryCharge, locale) })}
          </label>
          {delivery ? (
            <FormField label={t("addressLabel")} hint={t("addressHint")}>
              {(f) => <Textarea {...f} rows={2} maxLength={300} value={address} onChange={(e) => setAddress(e.target.value)} />}
            </FormField>
          ) : null}
        </fieldset>
      ) : null}
      <CostSummary price={price} deliveryCharge={delivery ? deliveryCharge : undefined} />
      <FormField label={t(`messageLabel.${type}`)}>
        {(f) => <Textarea {...f} rows={2} maxLength={500} value={message} onChange={(e) => setMessage(e.target.value)} />}
      </FormField>
      <FormMessage code={error} />
      <Button type="submit" disabled={busy}>{t(`propose.${type}`)}</Button>
    </form>
  );
}

/** What the requester pays the owner directly; nothing to show for a free pickup. */
export function CostSummary({ price, deliveryCharge }: { price?: number; deliveryCharge?: number }) {
  const t = useTranslations("Deal");
  const locale = useLocale();
  if (price == null && deliveryCharge == null) return null;
  const rows: [string, number][] = [];
  if (price != null) rows.push([t("priceLabel"), price]);
  if (deliveryCharge != null) rows.push([t("deliveryLabel"), deliveryCharge]);
  const total = rows.reduce((sum, [, n]) => sum + n, 0);
  return (
    <div className="grid gap-1 rounded-lg bg-muted p-3 text-sm">
      {rows.length > 1
        ? rows.map(([label, n]) => (
            <p key={label} className="flex justify-between"><span>{label}</span><span>{taka(n, locale)}</span></p>
          ))
        : null}
      <p className="flex justify-between font-semibold"><span>{t("totalLabel")}</span><span>{taka(total, locale)}</span></p>
      <p className="text-xs text-muted-foreground">{t("payDirect")}</p>
    </div>
  );
}
