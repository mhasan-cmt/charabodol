import type { MetadataRoute } from "next";
import { connection } from "next/server";
import { siteConfig } from "@/config/site";
import { routing } from "@/i18n/routing";
import { api } from "@/lib/api/client";

const STATIC_PAGES = ["", "/listings", "/blog"];

/** Home, browse and blog in both locales; published articles in their own language; active listings in both. */
export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  await connection(); // built per request so new articles and listings appear without a redeploy
  const { data } = await api.GET("/api/v1/sitemap");
  const url = (locale: string, path: string) => `${siteConfig.url}/${locale}${path}`;
  const alternates = (path: string) => ({ languages: Object.fromEntries(routing.locales.map((l) => [l, url(l, path)])) });

  const pages = STATIC_PAGES.map((path) => ({ url: url(routing.defaultLocale, path), alternates: alternates(path) }));
  const articles = (data?.articles ?? []).map((a) => ({
    url: url(a.language ?? routing.defaultLocale, `/blog/${a.slug}`),
    lastModified: a.updatedAt,
  }));
  const listings = (data?.listings ?? []).map((l) => ({
    url: url(routing.defaultLocale, `/listings/${l.publicId}`),
    lastModified: l.updatedAt,
    alternates: alternates(`/listings/${l.publicId}`),
  }));
  return [...pages, ...articles, ...listings];
}
