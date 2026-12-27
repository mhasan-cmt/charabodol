"use client";

import { useQuery } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useEffect } from "react";
import { ArticleCard } from "@/components/blog/article-card";
import { FormMessage } from "@/components/form-field";
import { buttonVariants } from "@/components/ui/button";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";

// ponytail: one page of 50 — add paging when someone actually writes that much.
const PAGE_SIZE = 50;

/** The signed-in author's articles in every status; each opens the editor. */
export function MyArticles() {
  const t = useTranslations("MyArticles");
  const { status } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  const query = useQuery({
    queryKey: ["my-articles"],
    enabled: status === "authenticated",
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/me/articles", { params: { query: { size: PAGE_SIZE } } }));
      if (!data) throw new Error(code);
      return data.items ?? [];
    },
  });

  return (
    <div className="grid gap-4">
      <div className="flex justify-end">
        <Link href="/me/articles/new" className={buttonVariants({ size: "sm" })}>
          {t("new")}
        </Link>
      </div>
      <FormMessage code={query.error?.message} />
      {query.data && query.data.length === 0 ? <p className="py-8 text-center text-muted-foreground">{t("empty")}</p> : null}
      <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {(query.data ?? []).map((a) => (
          <li key={a.publicId}>
            <ArticleCard article={a} href={`/me/articles/${a.publicId}/edit`} showStatus />
          </li>
        ))}
      </ul>
    </div>
  );
}
