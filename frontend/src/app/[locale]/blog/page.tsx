import type { Metadata } from "next";
import { connection } from "next/server";
import { getLocale, getTranslations } from "next-intl/server";
import { Suspense } from "react";
import { ArticleCard } from "@/components/blog/article-card";
import { FilterSelect } from "@/components/filter-select";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { siteConfig } from "@/config/site";
import { Link } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { ARTICLE_LANGUAGES } from "@/lib/articles";
import { localName } from "@/lib/listings";
import { clean, one, type Search } from "@/lib/search-params";

const PAGE_SIZE = 12;

export async function generateMetadata({ params }: PageProps<"/[locale]/blog">): Promise<Metadata> {
  const { locale } = await params;
  const t = await getTranslations("Blog");
  return {
    title: t("title"),
    description: t("description"),
    alternates: { types: { "application/rss+xml": `${siteConfig.url}/${locale}/blog/rss.xml` } },
  };
}

export default async function Page({ searchParams }: PageProps<"/[locale]/blog">) {
  const t = await getTranslations("Blog");
  return (
    <main className="mx-auto grid w-full max-w-6xl flex-1 gap-8 px-4 py-10">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-3xl font-medium tracking-tight md:text-4xl">{t("title")}</h1>
        <Link href="/me/articles/new" className={buttonVariants({ size: "sm" })}>
          {t("write")}
        </Link>
      </div>
      <Suspense>
        <Results searchParams={searchParams} />
      </Suspense>
    </main>
  );
}

async function Results({ searchParams }: { searchParams: Promise<Search> }) {
  await connection(); // request-time render (openapi-fetch isn't prerender-safe)
  const sp = await searchParams;
  const filters = {
    q: one(sp.q),
    lang: ARTICLE_LANGUAGES.find((l) => l === one(sp.lang)),
    category: one(sp.category),
    tag: one(sp.tag),
    page: Math.max(0, Number(one(sp.page)) || 0),
  };
  const [t, tLang, locale, articles, categories] = await Promise.all([
    getTranslations("Blog"),
    getTranslations("Language"),
    getLocale(),
    api.GET("/api/v1/articles", { params: { query: { ...filters, size: PAGE_SIZE } } }),
    api.GET("/api/v1/article-categories"),
  ]);
  const page = articles.data;
  const total = page?.total ?? 0;
  const hasNext = (filters.page + 1) * PAGE_SIZE < total;
  const pageHref = (p: number) => ({ pathname: "/blog" as const, query: { ...clean(sp), page: String(p) } });

  return (
    <>
      <form method="get" className="grid gap-3 rounded-2xl border bg-muted/50 p-4 sm:grid-cols-2">
        <Input name="q" defaultValue={filters.q} placeholder={t("searchPlaceholder")} aria-label={t("search")} className="sm:col-span-2" />
        <FilterSelect name="category" label={t("category")} value={filters.category} any={t("any")}
          options={(categories.data ?? []).map((c) => [c.slug ?? "", localName(c, locale)])} />
        <FilterSelect name="lang" label={t("language")} value={filters.lang} any={t("any")}
          options={ARTICLE_LANGUAGES.map((l) => [l, tLang(l)])} />
        {filters.tag ? <input type="hidden" name="tag" value={filters.tag} /> : null}
        <div className="flex flex-wrap items-center gap-2 sm:col-span-2">
          <Button type="submit">{t("apply")}</Button>
          <Link href="/blog" className={buttonVariants({ variant: "ghost" })}>
            {t("reset")}
          </Link>
          {filters.tag ? <span className="rounded-full bg-muted px-3 py-1 text-sm">#{filters.tag}</span> : null}
        </div>
      </form>
      {page ? null : <p role="alert" className="text-sm text-destructive">{t("loadFailed")}</p>}
      {page && total === 0 ? <p className="py-8 text-center text-muted-foreground">{t("empty")}</p> : null}
      <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {(page?.items ?? []).map((a) => (
          <li key={a.publicId}>
            <ArticleCard article={a} />
          </li>
        ))}
      </ul>
      {filters.page > 0 || hasNext ? (
        <nav className="flex justify-between" aria-label={t("pagination")}>
          {filters.page > 0 ? <Link href={pageHref(filters.page - 1)} className={buttonVariants({ variant: "outline" })}>{t("prev")}</Link> : <span />}
          {hasNext ? <Link href={pageHref(filters.page + 1)} className={buttonVariants({ variant: "outline" })}>{t("next")}</Link> : null}
        </nav>
      ) : null}
    </>
  );
}
