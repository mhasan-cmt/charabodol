import type { MetadataRoute } from "next";
import { siteConfig } from "@/config/site";

// Cloudflare prepends its managed AI-crawler rules to this file in production.
export default function robots(): MetadataRoute.Robots {
  const privatePaths = ["admin", "me", "messages", "notifications", "settings", "deals", "listings/new"];
  return {
    rules: { userAgent: "*", allow: "/", disallow: privatePaths.map((p) => `/*/${p}`) },
    sitemap: `${siteConfig.url}/sitemap.xml`,
  };
}
