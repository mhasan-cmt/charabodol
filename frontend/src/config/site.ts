// The brand name lives only here (see CLAUDE.md); use siteName(locale) for anything people read.
export const siteConfig = {
  /** English wordmark; also the name for machine-facing metadata (JSON-LD publisher). */
  name: "Charabodol",
  nameBn: "চারাবদল",
  /** Public origin for absolute URLs (sitemap, RSS, OG, JSON-LD). */
  url: (process.env.NEXT_PUBLIC_SITE_URL ?? "http://localhost:3000").replace(/\/$/, ""),
  /**
   * Muted, looping hero background (MP4) and its still frame. Defaults are bundled in public/hero
   * (Pexels clip 11700405 by Justin Stretch, Pexels License); env vars point elsewhere, e.g. a CDN.
   */
  heroVideo: process.env.NEXT_PUBLIC_HERO_VIDEO_URL || "/hero/hero.mp4",
  heroPoster: process.env.NEXT_PUBLIC_HERO_POSTER_URL || "/hero/hero-poster.webp",
  /**
   * How-to video opened from the hero (Bangla voice-over + captions). Bundled in public/guide; point the
   * env vars at object storage or a CDN to serve it from there instead.
   */
  guideVideo: process.env.NEXT_PUBLIC_GUIDE_VIDEO_URL || "/guide/guide.mp4",
  guidePoster: process.env.NEXT_PUBLIC_GUIDE_POSTER_URL || "/guide/guide-poster.webp",
  guideCaptions: process.env.NEXT_PUBLIC_GUIDE_CAPTIONS_URL || "/guide/guide.bn.vtt",
  /** "Support us" tip page linked from the footer (Superchat BD). Set the env var to change it. */
  supportUrl: process.env.NEXT_PUBLIC_SUPPORT_URL || "https://superchat.bd/shafinlovesplants",
  /** Shown on the legal pages (EC49). */
  contactEmail: process.env.NEXT_PUBLIC_CONTACT_EMAIL || undefined,
} as const;

/** The brand name in the page's language. */
export function siteName(locale: string): string {
  return locale === "bn" ? siteConfig.nameBn : siteConfig.name;
}
