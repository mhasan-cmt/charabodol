"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useFormatter, useTranslations } from "next-intl";
import { useState } from "react";
import { selectClass } from "@/components/ui/select-class";
import { FormField, FormMessage } from "@/components/form-field";
import { Stars } from "@/components/stars";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import type { components } from "@/lib/api/schema";

type Review = components["schemas"]["Review"];
const RATINGS = [5, 4, 3, 2, 1];

/** Ratings on a COMPLETED deal: rate once within 14 days; the other side's review appears once both rated (EC13). */
export function DealReviews({ dealId, otherName }: { dealId: string; otherName: string }) {
  const t = useTranslations("Review");
  const format = useFormatter();
  const queryClient = useQueryClient();
  const queryKey = ["deal", dealId, "reviews"];
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();

  const { data } = useQuery({
    queryKey,
    queryFn: async () => (await api.GET("/api/v1/deals/{id}/reviews", { params: { path: { id: dealId } } })).data ?? null,
  });
  if (!data) return null;

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(undefined);
    const res = await attempt(
      api.POST("/api/v1/deals/{id}/review", { params: { path: { id: dealId } }, body: { rating, comment: comment.trim() || undefined } }),
    );
    setBusy(false);
    if (!res.data) return setError(res.code ?? "UNKNOWN");
    queryClient.setQueryData(queryKey, res.data);
  };

  const waiting = data.mine && !data.theirs;
  return (
    <section className="grid gap-3 rounded-lg border p-3">
      <h2 className="font-medium">{t("title")}</h2>
      {data.canReview ? (
        <form className="grid gap-3" onSubmit={(e) => void submit(e)}>
          <p className="text-sm">{t("prompt", { name: otherName })}</p>
          <FormField label={t("rating")}>
            {(f) => (
              <select {...f} className={selectClass} value={rating} onChange={(e) => setRating(Number(e.target.value))}>
                {RATINGS.map((r) => (
                  <option key={r} value={r}>
                    {"★".repeat(r)} · {t("stars", { count: r })}
                  </option>
                ))}
              </select>
            )}
          </FormField>
          <FormField label={t("comment")}>
            {(f) => <Textarea {...f} rows={3} maxLength={1000} value={comment} onChange={(e) => setComment(e.target.value)} />}
          </FormField>
          <Button type="submit" disabled={busy}>{t("submit")}</Button>
          <FormMessage code={error} />
        </form>
      ) : null}
      {data.mine ? <ReviewLine title={t("mine")} review={data.mine} /> : null}
      {data.theirs ? <ReviewLine title={t("theirs", { name: otherName })} review={data.theirs} /> : null}
      {(data.canReview || waiting) && data.windowEndsAt ? (
        <p className="text-xs text-muted-foreground">
          {t("hidden", { date: format.dateTime(new Date(data.windowEndsAt), { dateStyle: "medium" }) })}
        </p>
      ) : null}
      {!data.canReview && !data.mine ? <p className="text-sm text-muted-foreground">{t("closed")}</p> : null}
    </section>
  );
}

function ReviewLine({ title, review }: { title: string; review: Review }) {
  const t = useTranslations("Review");
  return (
    <div className="grid gap-0.5 text-sm">
      <p className="font-medium">
        {title} <Stars rating={review.rating ?? 0} label={t("stars", { count: review.rating ?? 0 })} />
      </p>
      {review.comment ? <p className="whitespace-pre-line">{review.comment}</p> : null}
    </div>
  );
}
