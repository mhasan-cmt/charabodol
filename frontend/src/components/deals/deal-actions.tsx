"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { selectClass } from "@/components/ui/select-class";
import { FormField, FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { type Deal, type DealAction, HANDOVER_METHODS, localInputToIso, REPORT_REASONS, useDealAction } from "@/lib/deals";

type Form = "DECLINE" | "CANCEL" | "PROPOSE_HANDOVER" | "REPORT_PROBLEM";
const FORMS: Form[] = ["DECLINE", "CANCEL", "PROPOSE_HANDOVER", "REPORT_PROBLEM"];
// One-way steps ask first; everything else runs on tap.
const CONFIRM_FIRST: DealAction[] = ["WITHDRAW", "CONFIRM_RECEIVED"];
const PRIMARY: DealAction[] = ["ACCEPT", "CONFIRM_HANDOVER", "CONFIRM_RECEIVED"];

/** Buttons for exactly the actions the server says this viewer may take now. */
export function DealActions({ deal }: { deal: Deal }) {
  const t = useTranslations("Deal");
  const mutation = useDealAction(deal.publicId!);
  const [open, setOpen] = useState<Form>();
  const actions = deal.allowedActions ?? [];
  if (actions.length === 0) return null;

  const run = (action: DealAction) => {
    if (CONFIRM_FIRST.includes(action) && !window.confirm(t(`confirm.${action as "WITHDRAW"}`))) return;
    mutation.mutate({ action } as Parameters<typeof mutation.mutate>[0], { onSuccess: () => setOpen(undefined) });
  };

  return (
    <section className="grid gap-3">
      <div className="flex flex-wrap gap-2">
        {actions.map((a) => (
          <Button
            key={a}
            variant={PRIMARY.includes(a) ? "default" : a === "REPORT_PROBLEM" || a === "CANCEL" || a === "DECLINE" ? "ghost" : "outline"}
            disabled={mutation.isPending}
            onClick={() => (FORMS.includes(a as Form) ? setOpen(open === a ? undefined : (a as Form)) : run(a))}
            aria-expanded={FORMS.includes(a as Form) ? open === a : undefined}
          >
            {t(`action.${a}`)}
          </Button>
        ))}
      </div>
      <FormMessage code={mutation.error?.message} />
      {open === "DECLINE" ? <ReasonForm optional onSubmit={(reason) => mutation.mutate({ action: "DECLINE", reason }, { onSuccess: () => setOpen(undefined) })} /> : null}
      {open === "CANCEL" ? <ReasonForm onSubmit={(reason) => mutation.mutate({ action: "CANCEL", reason: reason ?? "" }, { onSuccess: () => setOpen(undefined) })} /> : null}
      {open === "PROPOSE_HANDOVER" ? <HandoverForm busy={mutation.isPending} onSubmit={(handover) => mutation.mutate({ action: "PROPOSE_HANDOVER", handover }, { onSuccess: () => setOpen(undefined) })} /> : null}
      {open === "REPORT_PROBLEM" ? <ReportForm busy={mutation.isPending} onSubmit={(report) => mutation.mutate({ action: "REPORT_PROBLEM", report }, { onSuccess: () => setOpen(undefined) })} /> : null}
    </section>
  );
}

function ReasonForm({ optional, onSubmit }: { optional?: boolean; onSubmit: (reason?: string) => void }) {
  const t = useTranslations("Deal");
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string>();
  return (
    <form
      className="grid gap-2 rounded-lg border p-3"
      onSubmit={(e) => {
        e.preventDefault();
        if (!optional && !reason.trim()) return setError("required");
        onSubmit(reason.trim() || undefined);
      }}
    >
      <FormField label={t(optional ? "reasonOptional" : "reason")} error={error}>
        {(f) => <Textarea {...f} rows={2} maxLength={300} value={reason} onChange={(e) => setReason(e.target.value)} />}
      </FormField>
      <Button type="submit" variant="destructive">{t("submit")}</Button>
    </form>
  );
}

function HandoverForm({ busy, onSubmit }: { busy: boolean; onSubmit: (h: { method: (typeof HANDOVER_METHODS)[number]; place: string; at: string }) => void }) {
  const t = useTranslations("Deal");
  const [method, setMethod] = useState<(typeof HANDOVER_METHODS)[number]>("MEETUP");
  const [place, setPlace] = useState("");
  const [at, setAt] = useState("");
  const [error, setError] = useState<string>();
  return (
    <form
      className="grid gap-3 rounded-lg border p-3"
      onSubmit={(e) => {
        e.preventDefault();
        if (!place.trim() || !at) return setError("required");
        if (new Date(at) <= new Date()) return setError("future");
        onSubmit({ method, place: place.trim(), at: localInputToIso(at) });
      }}
    >
      <FormField label={t("handover.method")}>
        {(f) => (
          <select {...f} className={selectClass} value={method} onChange={(e) => setMethod(e.target.value as typeof method)}>
            {HANDOVER_METHODS.map((m) => <option key={m} value={m}>{t(`method.${m}`)}</option>)}
          </select>
        )}
      </FormField>
      <FormField label={t("handover.place")} hint={t("handover.placeHint")}>
        {(f) => <Input {...f} maxLength={200} value={place} onChange={(e) => setPlace(e.target.value)} />}
      </FormField>
      <FormField label={t("handover.at")} error={error}>
        {(f) => <Input {...f} type="datetime-local" value={at} onChange={(e) => setAt(e.target.value)} />}
      </FormField>
      <Button type="submit" disabled={busy}>{t("handover.send")}</Button>
    </form>
  );
}

function ReportForm({ busy, onSubmit }: { busy: boolean; onSubmit: (r: { reason: string; details?: string }) => void }) {
  const t = useTranslations("Deal");
  const [reason, setReason] = useState<(typeof REPORT_REASONS)[number]>("SCAM");
  const [details, setDetails] = useState("");
  return (
    <form
      className="grid gap-3 rounded-lg border border-destructive/40 p-3"
      onSubmit={(e) => {
        e.preventDefault();
        onSubmit({ reason, details: details.trim() || undefined });
      }}
    >
      <p className="text-sm text-muted-foreground">{t("reportHint")}</p>
      <FormField label={t("reportReason")}>
        {(f) => (
          <select {...f} className={selectClass} value={reason} onChange={(e) => setReason(e.target.value as typeof reason)}>
            {REPORT_REASONS.map((r) => <option key={r} value={r}>{t(`reportReasons.${r}`)}</option>)}
          </select>
        )}
      </FormField>
      <FormField label={t("reportDetails")}>
        {(f) => <Textarea {...f} rows={3} maxLength={1000} value={details} onChange={(e) => setDetails(e.target.value)} />}
      </FormField>
      <Button type="submit" variant="destructive" disabled={busy}>{t("action.REPORT_PROBLEM")}</Button>
    </form>
  );
}
