import type { NextConfig } from "next";
import createNextIntlPlugin from "next-intl/plugin";

const nextConfig: NextConfig = {
  output: "standalone", // small self-contained server for the production Docker image
  cacheComponents: true,
  // SEO: put <title>/<meta>/OG tags in <head> for everyone, not streamed into <body>. Next only does this
  // for a short list of bots by default; Bing, link-preview crawlers and audits need it too.
  htmlLimitedBots: /.*/,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default createNextIntlPlugin()(nextConfig);
