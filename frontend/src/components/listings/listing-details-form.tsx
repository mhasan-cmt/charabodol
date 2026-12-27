"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useLocale, useTranslations } from "next-intl";
import type { ReactNode } from "react";
import { useState } from "react";
import { Controller, useForm, useWatch } from "react-hook-form";
import { selectClass } from "@/components/ui/select-class";
import { FormField, FormMessage } from "@/components/form-field";
import { SpeciesPicker, WantedSpeciesPicker } from "@/components/listings/species-picker";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { AreaOptions } from "@/lib/master-data/areas";
import { useSpecies } from "@/lib/master-data/species";
import {
  CARE_LEVELS,
  LIGHTS,
  LISTING_TYPES,
  type ListingForm,
  listingSchema,
  type ListingValues,
  localName,
  MAX_DELIVERY_CHARGE,
  MAX_PRICE,
  PLANT_SIZES,
  SPECIES_OTHER,
} from "@/lib/listings";

type Props = {
  defaults: ListingForm;
  /** Type is fixed once the listing exists. */
  typeLocked: boolean;
  submitLabel: string;
  /** Returns an API error code, or undefined on success. */
  onSave: (values: ListingValues) => Promise<string | undefined>;
  /** Extra fields shown just above the submit button (the photo picker on the one-page create form). */
  children?: ReactNode;
};

/** Details of a listing. Rarely-changed facts (size, care, light, pot) sit in a closed "more details" box. */
export function ListingDetailsForm({ defaults, typeLocked, submitLabel, onSave, children }: Props) {
  const t = useTranslations("Listing");
  const locale = useLocale();
  const species = useSpecies();
  const [serverError, setServerError] = useState<string>();
  const { register, handleSubmit, control, formState } = useForm<ListingForm, unknown, ListingValues>({
    resolver: zodResolver(listingSchema),
    defaultValues: defaults,
  });
  const type = useWatch({ control, name: "type" });
  const homeDelivery = useWatch({ control, name: "homeDelivery" });
  const offeredChoice = useWatch({ control, name: "speciesChoice" });
  const errors = formState.errors;

  const onSubmit = handleSubmit(async (values) => {
    setServerError(undefined);
    const picked = species.data?.find((s) => String(s.id) === values.speciesChoice);
    const title = values.title || (picked ? localName(picked, locale) : values.speciesText);
    setServerError(await onSave({ ...values, title }));
  });

  return (
    <form onSubmit={onSubmit} noValidate className="grid gap-4">
      <fieldset className="grid gap-2" disabled={typeLocked}>
        <legend className="mb-1 text-sm font-medium">{t("fields.type")}</legend>
        <div className="grid gap-2 sm:grid-cols-3">
          {LISTING_TYPES.map((v) => (
            <label key={v} className="flex cursor-pointer items-center gap-2 rounded-lg border p-3 has-checked:border-primary has-checked:bg-accent">
              <input type="radio" value={v} {...register("type")} />
              <span>
                <span className="block font-medium">{t(`type.${v}`)}</span>
                <span className="block text-xs text-muted-foreground">{t(`typeHint.${v}`)}</span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>

      {/* Search instead of a 100-item dropdown; a plant that isn't listed can be kept by its typed name. */}
      <FormField label={t("fields.species")} error={errors.speciesChoice?.message ?? errors.speciesText?.message}>
        {(f) => (
          <Controller
            control={control}
            name="speciesChoice"
            render={({ field: choice }) => (
              <Controller
                control={control}
                name="speciesText"
                render={({ field: text }) => (
                  <SpeciesPicker
                    field={f}
                    choice={choice.value}
                    otherText={text.value}
                    otherValue={SPECIES_OTHER}
                    onChange={(c, typed) => {
                      choice.onChange(c);
                      text.onChange(typed);
                    }}
                  />
                )}
              />
            )}
          />
        )}
      </FormField>

      <FormField label={<>{t("fields.title")} <span className="font-normal text-muted-foreground">{t("optional")}</span></>}
        hint={t("titleHint")} error={errors.title?.message}>
        {(f) => <Input {...f} maxLength={100} {...register("title")} />}
      </FormField>

      {type === "SELL" ? (
        <FormField label={t("fields.price")} error={errors.price?.message}>
          {(f) => <Input {...f} type="number" inputMode="numeric" min={1} max={MAX_PRICE} {...register("price")} />}
        </FormField>
      ) : null}

      <FormField label={t("fields.description")} hint={t("descriptionHint")} error={errors.description?.message}>
        {(f) => <Textarea {...f} rows={4} maxLength={2000} {...register("description")} />}
      </FormField>

      <FormField label={t("fields.area")} hint={t("areaHint")} error={errors.areaId?.message}>
        {(f) => (
          <select {...f} className={selectClass} {...register("areaId")}>
            <AreaOptions />
          </select>
        )}
      </FormField>

      <div className="grid gap-3 rounded-xl border p-3">
        <label className="flex items-center gap-2">
          <input type="checkbox" {...register("homeDelivery")} />
          {t("fields.homeDelivery")}
        </label>
        {homeDelivery ? (
          <FormField label={t("fields.deliveryCharge")} hint={t("deliveryHint")} error={errors.deliveryCharge?.message}>
            {(f) => <Input {...f} type="number" inputMode="numeric" min={0} max={MAX_DELIVERY_CHARGE} {...register("deliveryCharge")} />}
          </FormField>
        ) : null}
      </div>

      <details className="rounded-xl border p-3">
        <summary className="cursor-pointer text-sm font-medium">{t("moreDetails")}</summary>
        <div className="mt-3 grid items-start gap-3 sm:grid-cols-2">
        <FormField label={t("fields.size")}>
          {(f) => (
            <select {...f} className={selectClass} {...register("size")}>
              {PLANT_SIZES.map((v) => <option key={v} value={v}>{t(`size.${v}`)}</option>)}
            </select>
          )}
        </FormField>
        <FormField label={t("fields.careLevel")}>
          {(f) => (
            <select {...f} className={selectClass} {...register("careLevel")}>
              {CARE_LEVELS.map((v) => <option key={v} value={v}>{t(`careLevel.${v}`)}</option>)}
            </select>
          )}
        </FormField>
        <FormField label={t("fields.light")}>
          {(f) => (
            <select {...f} className={selectClass} {...register("light")}>
              {LIGHTS.map((v) => <option key={v} value={v}>{t(`light.${v}`)}</option>)}
            </select>
          )}
        </FormField>
        <label className="flex items-center gap-2 self-end pb-2">
          <input type="checkbox" {...register("potIncluded")} />
          {t("fields.pot")}
        </label>
        </div>
      </details>

      {type === "SWAP" ? (
        // Easiest answer first: most people are happy with any plant. Specific wishes are optional extras.
        <fieldset className="grid gap-4 rounded-2xl border p-4">
          <legend className="px-1 text-sm font-medium">{t("fields.lookingFor")}</legend>
          <label className="flex cursor-pointer items-start gap-3 rounded-xl border p-3 transition-colors has-checked:border-brand has-checked:bg-sage/60">
            <input type="checkbox" className="mt-1 size-4 accent-[var(--brand)]" {...register("openToOffers")} />
            <span>
              <span className="block font-medium">{t("openToOffers")}</span>
              <span className="block text-xs text-muted-foreground">{t("openToOffersHint")}</span>
            </span>
          </label>
          <div className="grid gap-2">
            <p id="wanted-species-label" className="text-sm font-medium">
              {t("fields.wantedSpecies")} <span className="font-normal text-muted-foreground">{t("optional")}</span>
            </p>
            <Controller
              control={control}
              name="wantedSpeciesIds"
              render={({ field }) => (
                <WantedSpeciesPicker value={field.value} onChange={field.onChange} labelledBy="wanted-species-label"
                  offeredId={Number(offeredChoice) || undefined} />
              )}
            />
          </div>
          <FormField label={t("fields.lookingForText")} hint={t("lookingForHint")} error={errors.lookingFor?.message}>
            {(f) => <Textarea {...f} rows={2} maxLength={300} {...register("lookingFor")} />}
          </FormField>
        </fieldset>
      ) : null}

      {children}

      <FormMessage code={serverError} />
      <Button type="submit" disabled={formState.isSubmitting}>
        {submitLabel}
      </Button>
    </form>
  );
}
