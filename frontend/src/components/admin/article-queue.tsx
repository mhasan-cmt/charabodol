"use client";

import { useQuery } from "@tanstack/react-query";
import { useLocale, useTranslations } from "next-intl";
import { useState } from "react";
import { Pill } from "@/components/admin/admin-shell";
import { FormMessage } from "@/components/form-field";
import { PersonName } from "@/components/person-name";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import type { ArticleDetail } from "@/lib/articles";
import { localName } from "@/lib/listings";

/** Articles waiting for review, oldest first. Approve/reject send the version read (EC34). */
export function ArticleQueue() {
  const t = useTranslations("Admin");
  const query = useQuery({
    queryKey: ["admin", "articles"],
    queryFn: async () => {
      const { data, code } = await attempt(
        api.GET("/api/v1/admin/articles", { params: { query: { status: "PENDING_REVIEW", size: 50 } } }),
      );
      if (!data) throw new Error(code);
      return data.items ?? [];
    },
  });
  return (
    <div className="grid gap-3">
      <FormMessage code={query.error?.message} />
      {query.data?.length === 0 ? <p className="py-10 text-center text-muted-foreground">{t("empty")}</p> : null}
      {(query.data ?? []).map((a) => (
        <ArticleReview key={a.publicId} article={a} onDone={() => void query.refetch()} />
      ))}
    </div>
  );
}

function ArticleReview({ article: a, onDone }: { article: ArticleDetail; onDone: () => void }) {
  const t = useTranslations("Admin");
  const tLang = useTranslations("Language");
  const locale = useLocale();
  const [preview, setPreview] = useState(false);
  const [rejecting, setRejecting] = useState(false);
  const [note, setNote] = useState("");
  const [state, setState] = useState<{ busy?: boolean; error?: string }>({});

  const decide = async (decision: "approve" | "reject") => {
    setState({ busy: true });
    const path = decision === "approve" ? "/api/v1/admin/articles/{id}/approve" : "/api/v1/admin/articles/{id}/reject";
    const { code } = await attempt(
      api.POST(path, { params: { path: { id: a.publicId! } }, body: { version: a.version ?? 0, note: note.trim() || undefined } }),
    );
    setState(code ? { error: code } : {});
    if (!code) onDone();
  };

  return (
    <article className="grid gap-3 rounded-2xl border p-4">
      <header className="grid gap-1">
        <p className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
          {a.language ? <Pill tone="ok">{tLang(a.language as "bn")}</Pill> : null}
          {a.category ? <span>{localName(a.category, locale)}</span> : null}
          <span><PersonName name={a.author?.displayName} /></span>
        </p>
        <h2 lang={a.language} className="text-lg font-medium">{a.title}</h2>
        {a.excerpt ? <p lang={a.language} className="text-sm text-muted-foreground">{a.excerpt}</p> : null}
      </header>
      {preview ? (
        // bodyHtml is sanitised server-side (EC33)
        <div lang={a.language} className="article-body rounded-xl bg-muted p-4" dangerouslySetInnerHTML={{ __html: a.bodyHtml ?? "" }} />
      ) : null}
      {rejecting ? (
        <Textarea aria-label={t("rejectNote")} placeholder={t("rejectNote")} rows={3} maxLength={1000} value={note}
          onChange={(e) => setNote(e.target.value)} />
      ) : null}
      <div className="flex flex-wrap gap-2">
        <Button size="sm" variant="outline" onClick={() => setPreview(!preview)}>{t("preview")}</Button>
        <Button size="sm" disabled={state.busy} onClick={() => void decide("approve")}>{t("approve")}</Button>
        {rejecting ? (
          <Button size="sm" variant="destructive" disabled={state.busy || !note.trim()} onClick={() => void decide("reject")}>
            {t("reject")}
          </Button>
        ) : (
          <Button size="sm" variant="destructive" onClick={() => setRejecting(true)}>{t("reject")}</Button>
        )}
      </div>
      <FormMessage code={state.error} />
    </article>
  );
}
