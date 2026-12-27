import { connection } from "next/server";
import { hasLocale } from "next-intl";
import { siteConfig, siteName } from "@/config/site";
import { routing } from "@/i18n/routing";
import { api } from "@/lib/api/client";

const ITEMS = 30;

/** Escapes the five XML special characters. */
function xml(s: string | undefined): string {
  return (s ?? "").replace(/[<>&'"]/g, (c) => ({ "<": "&lt;", ">": "&gt;", "&": "&amp;", "'": "&apos;", '"': "&quot;" })[c]!);
}

/** RSS 2.0 per language: /bn/blog/rss.xml lists Bangla articles, /en/… English ones. */
export async function GET(_req: Request, { params }: RouteContext<"/[locale]/blog/rss.xml">) {
  await connection(); // request-time: new articles show up without a rebuild
  const { locale } = await params;
  if (!hasLocale(routing.locales, locale)) return new Response("Not found", { status: 404 });
  const { data } = await api.GET("/api/v1/articles", { params: { query: { lang: locale, size: ITEMS } } });
  const blog = `${siteConfig.url}/${locale}/blog`;
  const items = (data?.items ?? [])
    .map((a) => {
      const link = `${blog}/${a.slug}`;
      return `<item><title>${xml(a.title)}</title><link>${xml(link)}</link><guid isPermaLink="false">${a.publicId}</guid>`
        + (a.publishedAt ? `<pubDate>${new Date(a.publishedAt).toUTCString()}</pubDate>` : "")
        + `<description>${xml(a.excerpt)}</description></item>`;
    })
    .join("");
  const body = `<?xml version="1.0" encoding="UTF-8"?><rss version="2.0"><channel><title>${xml(siteName(locale))}</title>`
    + `<link>${xml(blog)}</link><description>${xml(siteName(locale))}</description><language>${locale}</language>${items}</channel></rss>`;
  return new Response(body, {
    headers: { "Content-Type": "application/rss+xml; charset=utf-8", "Cache-Control": "public, max-age=900" },
  });
}
