"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { selectClass } from "@/components/ui/select-class";
import { FormField, FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import { REPORT_REASONS } from "@/lib/deals";

type Props = {
  targetType: "USER" | "LISTING" | "MESSAGE" | "ARTICLE" | "COMMENT";
  targetId: string;
  /** Owner of the thing: hidden for them (you can't report yourself). */
  ownerId?: string;
  className?: string;
};

/** "Report" link that opens a small reason form (PRODUCT_SPEC §4.8). Hidden for visitors. */
export function ReportButton({ targetType, targetId, ownerId, className }: Props) {
  const t = useTranslations("Report");
  const tDeal = useTranslations("Deal"); // same reasons as "report a problem" on a deal
  const { me } = useAuth();
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState<(typeof REPORT_REASONS)[number]>("SCAM");
  const [details, setDetails] = useState("");
  const [state, setState] = useState<{ busy?: boolean; error?: string; sent?: boolean }>({});
  if (!me || me.publicId === ownerId) return null;
  if (state.sent) return <p role="status" className="text-xs text-muted-foreground">{t("sent")}</p>;

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setState({ busy: true });
    const { code } = await attempt(
      api.POST("/api/v1/reports", { body: { targetType, targetId, reason, details: details.trim() || undefined } }),
    );
    setState(code ? { error: code } : { sent: true });
  };

  return (
    <div className={className}>
      <button type="button" className="text-xs text-muted-foreground underline" aria-expanded={open} onClick={() => setOpen(!open)}>
        {t("report")}
      </button>
      {open ? (
        <form className="mt-2 grid gap-3 rounded-lg border border-destructive/40 p-3 text-left" onSubmit={(e) => void submit(e)}>
          <p className="text-sm text-muted-foreground">{t("hint")}</p>
          <FormField label={tDeal("reportReason")}>
            {(f) => (
              <select {...f} className={selectClass} value={reason} onChange={(e) => setReason(e.target.value as typeof reason)}>
                {REPORT_REASONS.map((r) => <option key={r} value={r}>{r === "OTHER" ? t("other") : tDeal(`reportReasons.${r}`)}</option>)}
              </select>
            )}
          </FormField>
          <FormField label={tDeal("reportDetails")}>
            {(f) => <Textarea {...f} rows={3} maxLength={1000} value={details} onChange={(e) => setDetails(e.target.value)} />}
          </FormField>
          <Button type="submit" variant="destructive" size="sm" disabled={state.busy}>{t("report")}</Button>
          <FormMessage code={state.error} />
        </form>
      ) : null}
    </div>
  );
}
