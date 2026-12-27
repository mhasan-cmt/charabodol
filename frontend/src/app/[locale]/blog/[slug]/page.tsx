import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { connection } from "next/server";
import { getFormatter, getLocale, getTranslations } from "next-intl/server";
import { cache, Suspense } from "react";
import { Avatar } from "@/components/avatar";
import { ArticleComments } from "@/components/blog/article-comments";
import { ReportButton } from "@/components/report-button";
import { siteConfig } from "@/config/site";
import { Link, permanentRedirect } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import type { ArticleDetail } from "@/lib/articles";
import { localName } from "@/lib/listings";
import { PersonName } from "@/components/person-name";

// Server-rendered for SEO and link previews. cache() dedupes metadata + page fetch.
// fetch follows the API's 301 for an old slug (EC29); the page then redirects to the new URL.
const getArticle = cache(async (slug: string) => {
  await connection();
  const { data, response } = await api.GET("/api/v1/articles/{slug}", { params: { path: { slug } } });
  if (data) return data;
  if (response.status === 404) return undefined;
  throw new Error(`Article fetch failed: ${response.status}`);
});

const articleUrl = (locale: string, slug?: string) => `${siteConfig.url}/${locale}/blog/${slug}`;

export async function generateMetadata({ params }: PageProps<"/[locale]/blog/[slug]">): Promise<Metadata> {
  const { locale, slug } = await params;
  const article = await getArticle(decodeURIComponent(slug));
  if (!article) return {};
  return {
    title: article.title,
    description: article.excerpt,
    alternates: { canonical: articleUrl(locale, article.slug) },
    openGraph: {
      type: "article",
      url: articleUrl(locale, article.slug),
      title: article.title,
      description: article.excerpt,
      publishedTime: article.publishedAt,
      modifiedTime: article.updatedAt,
      authors: article.author?.displayName ? [article.author.displayName] : undefined,
      tags: article.tags?.map((t) => t.name ?? ""),
      images: article.coverUrl ? [{ url: article.coverUrl }] : undefined,
    },
  };
}

export default function Page({ params }: PageProps<"/[locale]/blog/[slug]">) {
  return (
    <main className="mx-auto w-full max-w-3xl flex-1 px-4 py-10">
      <Suspense>
        <Article params={params} />
      </Suspense>
    </main>
  );
}

async function Article({ params }: { params: PageProps<"/[locale]/blog/[slug]">["params"] }) {
  const { slug } = await params;
  const article = await getArticle(decodeURIComponent(slug));
  if (!article) notFound();
  const [t, format, locale] = await Promise.all([getTranslations("Blog"), getFormatter(), getLocale()]);
  if (article.slug && article.slug !== decodeURIComponent(slug)) {
    permanentRedirect({ href: `/blog/${article.slug}`, locale }); // EC29: old slug → current one
  }

  return (
    <article className="grid gap-6">
      <JsonLd article={article} url={articleUrl(locale, article.slug)} />
      <header className="grid gap-3">
        {article.category ? (
          <Link href={{ pathname: "/blog", query: { category: article.category.slug } }} className="text-sm font-medium text-primary">
            {localName(article.category, locale)}
          </Link>
        ) : null}
        <h1 lang={article.language} className="text-3xl leading-tight font-semibold">
          {article.title}
        </h1>
        <div className="flex items-center gap-3 text-sm text-muted-foreground">
          {article.author ? (
            <Link href={`/users/${article.author.publicId}`} className="flex items-center gap-2 hover:underline">
              <Avatar url={article.author.avatarUrl} name={article.author.displayName} className="size-8 text-sm" />
              <span className="font-medium text-foreground"><PersonName name={article.author.displayName} /></span>
            </Link>
          ) : null}
          {article.publishedAt ? (
            <time dateTime={article.publishedAt}>{format.dateTime(new Date(article.publishedAt), { dateStyle: "long" })}</time>
          ) : null}
        </div>
      </header>

      {article.coverUrl ? (
        // eslint-disable-next-line @next/next/no-img-element -- WebP from storage, already resized
        <img src={article.coverUrl} alt="" className="aspect-video w-full rounded-lg object-cover" />
      ) : null}

      {/* EC33: bodyHtml is rendered server-side from TipTap JSON and sanitised with an allow-list. */}
      <div lang={article.language} className="article-body" dangerouslySetInnerHTML={{ __html: article.bodyHtml ?? "" }} />

      {article.tags && article.tags.length > 0 ? (
        <ul className="flex flex-wrap gap-2" aria-label={t("tags")}>
          {article.tags.map((tag) => (
            <li key={tag.slug}>
              <Link href={{ pathname: "/blog", query: { tag: tag.slug } }} className="rounded-full bg-muted px-3 py-1 text-sm hover:underline">
                #{tag.name}
              </Link>
            </li>
          ))}
        </ul>
      ) : null}

      {article.publicId ? <ReportButton targetType="ARTICLE" targetId={article.publicId} ownerId={article.author?.publicId} /> : null}
      {article.publicId ? <ArticleComments articleId={article.publicId} /> : null}
    </article>
  );
}

/** schema.org BlogPosting for search engines. `<` is escaped so text can't close the script tag. */
function JsonLd({ article, url }: { article: ArticleDetail; url: string }) {
  const data = {
    "@context": "https://schema.org",
    "@type": "BlogPosting",
    headline: article.title,
    description: article.excerpt,
    inLanguage: article.language,
    datePublished: article.publishedAt,
    dateModified: article.updatedAt,
    image: article.coverUrl ? [article.coverUrl] : undefined,
    author: article.author?.displayName ? { "@type": "Person", name: article.author.displayName } : undefined,
    publisher: { "@type": "Organization", name: siteConfig.name },
    mainEntityOfPage: url,
    keywords: article.tags?.map((t) => t.name).join(", "),
  };
  return (
    <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(data).replace(/</g, "\\u003c") }} />
  );
}
