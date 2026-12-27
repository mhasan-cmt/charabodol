"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useLocale, useTranslations } from "next-intl";
import { useEffect, useState } from "react";
import { FormMessage } from "@/components/form-field";
import { ListingDetailsForm } from "@/components/listings/listing-details-form";
import { ListingPhotos } from "@/components/listings/listing-photos";
import { Button, buttonVariants } from "@/components/ui/button";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import { useAreas } from "@/lib/master-data/areas";
import { useSpecies } from "@/lib/master-data/species";
import { type ListingDetail, localName, speciesLabel, toForm, toRequest } from "@/lib/listings";
import { cn } from "@/lib/utils";

export type Step = "details" | "photos" | "review";
const STEPS: Step[] = ["details", "photos", "review"];

/** Edit a listing: details → photos → review & publish. New listings use the one-page NewListing form. */
export function ListingWizard({ listingId, initialStep = "details" }: { listingId: string; initialStep?: Step }) {
  const t = useTranslations("Listing");
  const { status, me } = useAuth();
  const router = useRouter();
  const queryClient = useQueryClient();
  const areas = useAreas();
  const species = useSpecies();
  const [step, setStep] = useState<Step>(initialStep);

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  const listing = useQuery({
    queryKey: ["listing", listingId],
    enabled: Boolean(listingId) && status === "authenticated",
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/listings/{id}", { params: { path: { id: listingId! } } }));
      if (!data) throw new Error(code);
      return data;
    },
  });

  // <select>s need their options before their default values apply.
  if (!me || !areas.data || !species.data || (listingId && !listing.data)) {
    return listing.error ? <FormMessage code={listing.error.message} /> : null;
  }
  const current = listing.data;
  const setCurrent = (l: ListingDetail) => queryClient.setQueryData(["listing", l.publicId], l);

  const save = async (values: Parameters<typeof toRequest>[0]) => {
    if (!current) return undefined;
    const body = toRequest(values);
    const { data, code } = await attempt(api.PATCH("/api/v1/listings/{id}", { params: { path: { id: current.publicId! } }, body }));
    if (!data) return code;
    setCurrent(data);
    setStep("photos");
    return undefined;
  };

  return (
    <div className="grid gap-6">
      <ol className="flex gap-2 text-sm">
        {STEPS.map((s, i) => (
          <li key={s} className="flex-1">
            <button
              type="button"
              disabled={!current}
              onClick={() => setStep(s)}
              className={cn("w-full border-b-2 pb-1 text-left", s === step ? "border-primary font-medium" : "border-muted text-muted-foreground")}
              aria-current={s === step ? "step" : undefined}
            >
              {i + 1}. {t(`steps.${s}`)}
            </button>
          </li>
        ))}
      </ol>

      {step === "details" ? (
        <ListingDetailsForm
          key={current?.updatedAt ?? "new"}
          defaults={toForm(current, me.area?.id)}
          typeLocked={Boolean(current)}
          submitLabel={current ? t("saveContinue") : t("createDraft")}
          onSave={save}
        />
      ) : null}
      {step === "photos" && current ? (
        <>
          <ListingPhotos listing={current} onChange={setCurrent} />
          <Button onClick={() => setStep("review")} disabled={(current.images ?? []).length === 0}>
            {t("continue")}
          </Button>
        </>
      ) : null}
      {step === "review" && current ? <Review listing={current} onChange={setCurrent} /> : null}
    </div>
  );
}

function Review({ listing, onChange }: { listing: ListingDetail; onChange: (l: ListingDetail) => void }) {
  const t = useTranslations("Listing");
  const locale = useLocale();
  const router = useRouter();
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const warnings = listing.warnings ?? [];

  const publish = async () => {
    setBusy(true);
    const { data, code } = await attempt(api.POST("/api/v1/listings/{id}/publish", { params: { path: { id: listing.publicId! } } }));
    setBusy(false);
    if (code || !data) return setError(code ?? "UNKNOWN");
    onChange(data);
    router.push(`/listings/${data.publicId}`);
  };

  return (
    <section className="grid gap-4">
      <div className="flex gap-3">
        {/* eslint-disable-next-line @next/next/no-img-element -- server-made thumbnail */}
        <img src={listing.images?.[0]?.thumbUrl} alt="" className="size-24 rounded-lg bg-muted object-cover" />
        <div>
          <p className="text-sm text-primary">{t(`type.${listing.type ?? "SWAP"}`)}</p>
          <h2 className="text-lg font-semibold">{listing.title}</h2>
          <p className="text-sm text-muted-foreground">
            {speciesLabel(listing, locale)} · {localName(listing.area, locale)}
          </p>
        </div>
      </div>

      {/* EC12 / EC15: warn before the listing goes public; the author decides. */}
      {warnings.length > 0 ? (
        <div role="alert" className="grid gap-1 rounded-lg border border-amber-300 bg-amber-50 p-3 text-sm text-amber-950">
          {warnings.map((w) => {
            const key = `warnings.${w}` as "warnings.PRICE_MENTIONED"; // codes from the backend; unknown ones show raw
            return <p key={w}>{t.has(key) ? t(key) : w}</p>;
          })}
          <p className="text-xs">{t("warningsHint")}</p>
        </div>
      ) : null}

      <FormMessage code={error} />
      {listing.status === "DRAFT" ? (
        <Button onClick={() => void publish()} disabled={busy}>
          {t("publish")}
        </Button>
      ) : (
        <Link href={`/listings/${listing.publicId}`} className={buttonVariants()}>
          {t("viewListing")}
        </Link>
      )}
    </section>
  );
}
