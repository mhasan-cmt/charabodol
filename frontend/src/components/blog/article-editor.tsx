"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useLocale, useTranslations } from "next-intl";
import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { selectClass } from "@/components/ui/select-class";
import { ArticleCover } from "@/components/blog/article-cover";
import { RichTextEditor } from "@/components/blog/rich-text-editor";
import { FormField, FormMessage } from "@/components/form-field";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import {
  ARTICLE_LANGUAGES,
  type ArticleCategory,
  type ArticleDetail,
  type ArticleForm,
  articleSchema,
  isEditable,
  toArticleRequest,
  type TipTapDoc,
} from "@/lib/articles";
import { useAuth } from "@/lib/auth/auth-context";
import { localName } from "@/lib/listings";

/** Create (no id) or edit one of my articles, then submit it for review (admins publish directly). */
export function ArticleEditor({ articleId }: { articleId?: string }) {
  const { status, me } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  const categories = useQuery({
    queryKey: ["article-categories"],
    queryFn: async () => (await api.GET("/api/v1/article-categories")).data ?? [],
    staleTime: 60 * 60 * 1000,
  });
  const article = useQuery({
    queryKey: ["my-article", articleId],
    enabled: Boolean(articleId) && status === "authenticated",
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/me/articles/{id}", { params: { path: { id: articleId! } } }));
      if (!data) throw new Error(code);
      return data;
    },
  });

  if (article.error) return <FormMessage code={article.error.message} />;
  // <select>s need their options before their default values apply.
  if (!me || !categories.data || (articleId && !article.data)) return null;
  return <EditorForm key={article.data?.publicId ?? "new"} article={article.data} categories={categories.data} isAdmin={me.role === "ADMIN"} />;
}

type FormProps = { article?: ArticleDetail; categories: ArticleCategory[]; isAdmin: boolean };

function EditorForm({ article, categories, isAdmin }: FormProps) {
  const t = useTranslations("ArticleEditor");
  const tb = useTranslations("Blog");
  const tLang = useTranslations("Language");
  const locale = useLocale();
  const router = useRouter();
  const queryClient = useQueryClient();
  const [body, setBody] = useState<TipTapDoc | undefined>(article?.bodyJson);
  const [state, setState] = useState<{ busy?: boolean; error?: string; saved?: boolean }>({});
  const editable = !article || isEditable(article.status, isAdmin);

  const { register, handleSubmit, formState } = useForm<ArticleForm>({
    resolver: zodResolver(articleSchema),
    defaultValues: {
      language: article?.language === "en" ? "en" : article?.language === "bn" ? "bn" : (locale as "bn" | "en"),
      title: article?.title ?? "",
      excerpt: article?.excerpt ?? "",
      categoryId: article?.category?.id ? String(article.category.id) : "",
      tags: (article?.tags ?? []).map((tag) => tag.name).join(", "),
    },
  });
  const errors = formState.errors;

  const update = (a: ArticleDetail) => queryClient.setQueryData(["my-article", a.publicId], a);

  /** Saves the form; returns the saved article or undefined (error shown). */
  const save = async (values: ArticleForm): Promise<ArticleDetail | undefined> => {
    const req = toArticleRequest(articleSchema.parse(values), body);
    const { data, code } = article?.publicId
      ? await attempt(api.PATCH("/api/v1/articles/{id}", { params: { path: { id: article.publicId } }, body: req }))
      : await attempt(api.POST("/api/v1/articles", { body: req }));
    if (!data) {
      setState({ error: code });
      return undefined;
    }
    update(data);
    return data;
  };

  const run = async (fn: () => Promise<ArticleDetail | undefined>) => {
    setState({ busy: true });
    const saved = await fn();
    if (!saved) return;
    setState({ saved: true });
    void queryClient.invalidateQueries({ queryKey: ["my-articles"] });
    if (!article) router.replace(`/me/articles/${saved.publicId}/edit`);
  };

  const action = async (id: string, name: "submit" | "withdraw" | "unpublish") => {
    const paths = {
      submit: "/api/v1/articles/{id}/submit",
      withdraw: "/api/v1/articles/{id}/withdraw",
      unpublish: "/api/v1/articles/{id}/unpublish",
    } as const;
    const { data, code } = await attempt(api.POST(paths[name], { params: { path: { id } } }));
    if (!data) {
      setState({ error: code });
      return undefined;
    }
    update(data);
    return data;
  };

  const saveDraft = handleSubmit((values) => run(() => save(values)));
  const submit = handleSubmit((values) =>
    run(async () => {
      const saved = await save(values);
      return saved?.publicId ? action(saved.publicId, "submit") : undefined;
    }),
  );

  return (
    <div className="grid gap-4">
      {article ? <StatusPanel article={article} isAdmin={isAdmin} onAction={(name) => run(() => action(article.publicId!, name))} busy={state.busy} /> : null}

      <form onSubmit={(e) => void saveDraft(e)} noValidate className="grid gap-4">
        <fieldset disabled={!editable || state.busy} className="grid gap-4">
          <FormField label={t("title")} error={errors.title?.message}>
            {(f) => <Input {...f} {...register("title")} maxLength={150} />}
          </FormField>
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField label={t("language")}>
              {(f) => (
                <select {...f} {...register("language")} className={selectClass}>
                  {ARTICLE_LANGUAGES.map((l) => <option key={l} value={l}>{tLang(l)}</option>)}
                </select>
              )}
            </FormField>
            <FormField label={t("category")} hint={t("categoryHint")}>
              {(f) => (
                <select {...f} {...register("categoryId")} className={selectClass}>
                  <option value="">{t("chooseCategory")}</option>
                  {categories.map((c) => <option key={c.id} value={c.id}>{localName(c, locale)}</option>)}
                </select>
              )}
            </FormField>
          </div>
          <div className="grid gap-1.5">
            <span id="article-body-label" className="text-sm font-medium">{t("body")}</span>
            <RichTextEditor initial={article?.bodyJson} onChange={setBody} disabled={!editable} labelledBy="article-body-label" />
          </div>
          <FormField label={t("excerpt")} hint={t("excerptHint")} error={errors.excerpt?.message}>
            {(f) => <Textarea {...f} {...register("excerpt")} rows={2} maxLength={300} />}
          </FormField>
          <FormField label={t("tags")} hint={t("tagsHint")} error={errors.tags?.message}>
            {(f) => <Input {...f} {...register("tags")} />}
          </FormField>
        </fieldset>

        {article?.publicId && editable ? <ArticleCover article={article} onChange={update} /> : null}

        {editable ? (
          <div className="flex flex-wrap gap-2">
            <Button type="submit" variant="outline" disabled={state.busy}>{t("saveDraft")}</Button>
            <Button type="button" disabled={state.busy} onClick={() => void submit()}>
              {isAdmin ? t("publish") : t("submit")}
            </Button>
            {article?.status === "PUBLISHED" && article.slug ? (
              <Link href={`/blog/${article.slug}`} className={buttonVariants({ variant: "ghost" })}>{tb("view")}</Link>
            ) : null}
          </div>
        ) : null}
        {state.saved ? <p role="status" className="text-sm text-primary">{t("saved")}</p> : null}
        <FormMessage code={state.error} />
      </form>
    </div>
  );
}

function StatusPanel({ article, isAdmin, onAction, busy }: {
  article: ArticleDetail;
  isAdmin: boolean;
  onAction: (name: "withdraw" | "unpublish") => void;
  busy?: boolean;
}) {
  const t = useTranslations("ArticleEditor");
  const tb = useTranslations("Blog");
  const status = article.status ?? "DRAFT";
  return (
    <section className="grid gap-2 rounded-lg border p-3 text-sm" aria-live="polite">
      <p>
        <span className="rounded-full bg-muted px-2 py-0.5 font-medium">{tb(`status.${status}`)}</span>{" "}
        {t(`statusHint.${status}`)}
      </p>
      {status === "REJECTED" && article.reviewNote ? (
        <p className="rounded-md bg-accent p-2"><span className="font-medium">{t("reviewNote")}</span> {article.reviewNote}</p>
      ) : null}
      {(article.warnings ?? []).includes("CONTACT_INFO") ? <p className="text-amber-700">{t("contactWarning")}</p> : null}
      <div className="flex flex-wrap gap-2">
        {status === "PENDING_REVIEW" ? (
          <Button type="button" size="sm" variant="outline" disabled={busy} onClick={() => onAction("withdraw")}>{t("withdraw")}</Button>
        ) : null}
        {status === "PUBLISHED" ? (
          <>
            {!isAdmin && article.slug ? (
              <Link href={`/blog/${article.slug}`} className={buttonVariants({ size: "sm", variant: "ghost" })}>{tb("view")}</Link>
            ) : null}
            <Button type="button" size="sm" variant="outline" disabled={busy}
              onClick={() => window.confirm(t("unpublishConfirm")) && onAction("unpublish")}>
              {t("unpublish")}
            </Button>
          </>
        ) : null}
      </div>
    </section>
  );
}
