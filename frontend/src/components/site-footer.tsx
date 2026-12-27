import { Heart } from "lucide-react";
import { getLocale, getTranslations } from "next-intl/server";
import { BrandLogo } from "@/components/brand-logo";
import { siteConfig, siteName } from "@/config/site";
import { Link } from "@/i18n/navigation";

/** Dark multi-column footer. */
export async function SiteFooter() {
  const [t, tl, locale] = await Promise.all([getTranslations("Footer"), getTranslations("Legal"), getLocale()]);
  const columns = [
    {
      title: t("plants"),
      links: [
        { href: "/listings", label: t("browse") },
        { href: { pathname: "/listings", query: { type: "SWAP" } }, label: t("swaps") },
        { href: { pathname: "/listings", query: { type: "GIVEAWAY" } }, label: t("giveaways") },
        { href: { pathname: "/listings", query: { type: "SELL" } }, label: t("sales") },
        { href: "/listings/new", label: t("post") },
      ],
    },
    {
      title: t("blog"),
      links: [
        { href: "/blog", label: t("allArticles") },
        { href: { pathname: "/blog", query: { category: "plant-care" } }, label: t("plantCare") },
        { href: { pathname: "/blog", query: { category: "rooftop-garden" } }, label: t("rooftop") },
        { href: "/me/articles/new", label: t("write") },
      ],
    },
    {
      title: t("account"),
      links: [
        { href: "/me/listings", label: t("myListings") },
        { href: "/me/deals", label: t("myDeals") },
        { href: "/messages", label: t("messages") },
        { href: "/settings/profile", label: t("profile") },
      ],
    },
    {
      title: t("legal"),
      links: [
        { href: "/legal/privacy", label: tl("links.privacy") },
        { href: "/legal/terms", label: tl("links.terms") },
        { href: "/legal/guidelines", label: tl("links.guidelines") },
      ],
    },
  ] as const;

  return (
    <footer className="mt-20 bg-night text-[#d7e4e1]">
      <div className="mx-auto grid max-w-6xl grid-cols-2 gap-10 px-4 py-14 md:grid-cols-[1.4fr_repeat(4,1fr)]">
        <div className="col-span-2 grid content-start gap-4 md:col-span-1">
          <BrandLogo tone="light" />
          <p className="max-w-xs text-sm leading-relaxed text-[#a9bab4]">{t("tagline")}</p>
          <p className="text-sm text-[#a9bab4]">{t("free")}</p>
          <div className="mt-2 grid max-w-xs gap-3 rounded-2xl border border-white/10 bg-white/5 p-4">
            <p className="text-sm font-medium text-white">{t("supportTitle")}</p>
            <p className="text-sm leading-relaxed text-[#a9bab4]">{t("supportText")}</p>
            <a
              href={siteConfig.supportUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex w-fit items-center gap-2 rounded-full bg-brand px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-brand-bright"
            >
              <Heart className="size-4 fill-current" aria-hidden />
              {t("supportButton")}
            </a>
          </div>
        </div>
        {columns.map((col) => (
          <nav key={col.title} aria-label={col.title} className="grid content-start gap-3 text-sm">
            <h2 className="text-xs font-medium tracking-wider text-[#7f948d] uppercase">{col.title}</h2>
            <ul className="grid gap-2">
              {col.links.map((l) => (
                <li key={l.label}>
                  <Link href={l.href} className="transition-colors hover:text-white">
                    {l.label}
                  </Link>
                </li>
              ))}
            </ul>
          </nav>
        ))}
      </div>
      <div className="border-t border-white/10">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-2 px-4 py-5 text-xs text-[#7f948d]">
          <p>{t("copyright", { name: siteName(locale) })}</p>
          <p>{t("madeIn")}</p>
        </div>
      </div>
    </footer>
  );
}
