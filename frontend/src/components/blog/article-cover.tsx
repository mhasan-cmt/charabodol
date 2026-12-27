"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { FormMessage } from "@/components/form-field";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import type { ArticleDetail } from "@/lib/articles";

/** Cover photo picker; the backend re-encodes it to WebP (EC17/EC18) and replaces the old one. */
export function ArticleCover({ article, onChange }: { article: ArticleDetail; onChange: (a: ArticleDetail) => void }) {
  const t = useTranslations("ArticleEditor");
  const [state, setState] = useState<{ busy?: boolean; error?: string }>({});

  const upload = async (file: File | undefined) => {
    if (!file || !article.publicId) return;
    setState({ busy: true });
    const { data, code } = await attempt(
      api.POST("/api/v1/articles/{id}/cover", {
        params: { path: { id: article.publicId } },
        body: { file: "" },
        bodySerializer: () => {
          const form = new FormData();
          form.append("file", file);
          return form;
        },
      }),
    );
    setState(code ? { error: code } : {});
    if (data) onChange(data);
  };

  return (
    <div className="grid gap-2">
      <span className="text-sm font-medium">{t("cover")}</span>
      {article.coverUrl ? (
        // eslint-disable-next-line @next/next/no-img-element -- WebP from storage, already resized
        <img src={article.coverUrl} alt="" className="aspect-video w-full max-w-md rounded-lg object-cover" />
      ) : null}
      <input
        type="file"
        accept="image/jpeg,image/png,image/webp"
        aria-label={t("cover")}
        disabled={state.busy}
        onChange={(e) => void upload(e.target.files?.[0])}
        className="text-sm"
      />
      <FormMessage code={state.error} />
    </div>
  );
}
