"use client";

import { useQuery } from "@tanstack/react-query";
import { useFormatter, useTranslations } from "next-intl";
import { useState } from "react";
import { Avatar } from "@/components/avatar";
import { FormMessage } from "@/components/form-field";
import { ReportButton } from "@/components/report-button";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { Link } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { hasContactInfo } from "@/lib/articles";
import { useAuth } from "@/lib/auth/auth-context";
import { PersonName } from "@/components/person-name";

const MAX_LENGTH = 1000;
// ponytail: first 50 comments only — add "load more" once a thread actually gets that long.
const PAGE_SIZE = 50;

/** Comments under a published article. EC33: bodies are plain text, rendered as text (React escapes). */
export function ArticleComments({ articleId }: { articleId: string }) {
  const t = useTranslations("Blog");
  const format = useFormatter();
  const { me } = useAuth();
  const [body, setBody] = useState("");
  const [state, setState] = useState<{ busy?: boolean; error?: string }>({});

  const comments = useQuery({
    queryKey: ["article-comments", articleId],
    queryFn: async () => {
      const { data, code } = await attempt(
        api.GET("/api/v1/articles/{id}/comments", { params: { path: { id: articleId }, query: { size: PAGE_SIZE } } }),
      );
      if (!data) throw new Error(code);
      return data.items ?? [];
    },
  });

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setState({ busy: true });
    const { code } = await attempt(
      api.POST("/api/v1/articles/{id}/comments", { params: { path: { id: articleId } }, body: { body: body.trim() } }),
    );
    if (code) return setState({ error: code });
    setBody("");
    setState({});
    void comments.refetch();
  };

  const items = comments.data ?? [];
  return (
    <section className="grid gap-4 border-t pt-6" aria-labelledby="comments-heading">
      <h2 id="comments-heading" className="text-xl font-semibold">
        {t("comments", { count: items.length })}
      </h2>
      <FormMessage code={comments.error?.message} />
      <ul className="grid gap-3">
        {items.map((c) => (
          <li key={c.id} className="grid gap-1 rounded-lg border p-3">
            <div className="flex items-center gap-2 text-sm">
              <Avatar url={c.author?.avatarUrl} name={c.author?.displayName} className="size-6 text-xs" />
              <span className="font-medium"><PersonName name={c.author?.displayName} /></span>
              {c.createdAt ? (
                <time className="text-xs text-muted-foreground" dateTime={c.createdAt}>
                  {format.dateTime(new Date(c.createdAt), { dateStyle: "medium", timeStyle: "short" })}
                </time>
              ) : null}
            </div>
            <p className="text-sm whitespace-pre-line">{c.body}</p>
            <ReportButton targetType="COMMENT" targetId={String(c.id)} ownerId={c.author?.publicId} />
          </li>
        ))}
      </ul>

      {me ? (
        <form className="grid gap-2" onSubmit={(e) => void submit(e)}>
          <label htmlFor="comment-body" className="text-sm font-medium">
            {t("addComment")}
          </label>
          <Textarea id="comment-body" rows={3} maxLength={MAX_LENGTH} value={body} onChange={(e) => setBody(e.target.value)} />
          {/* EC15: warn before posting contact details publicly; it doesn't block. */}
          {hasContactInfo(body) ? <p role="status" className="text-sm text-amber-700">{t("contactWarning")}</p> : null}
          <Button type="submit" size="sm" className="w-fit" disabled={state.busy || !body.trim()}>
            {t("postComment")}
          </Button>
          <FormMessage code={state.error} />
        </form>
      ) : (
        <p className="text-sm text-muted-foreground">
          <Link href="/login" className="underline">{t("loginToComment")}</Link>
        </p>
      )}
    </section>
  );
}
