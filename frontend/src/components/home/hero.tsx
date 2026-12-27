import { ArrowRight, ChevronDown, Search, Sparkles } from "lucide-react";
import { getLocale, getTranslations } from "next-intl/server";
import { siteConfig } from "@/config/site";
import { GuideVideo } from "@/components/home/guide-video";
import { Link } from "@/i18n/navigation";

// Popular searches shown as chips under the search box (message keys under Home.chips).
const CHIPS = ["moneyPlant", "snakePlant", "rose", "aloe"] as const;

/**
 * Full-bleed hero that slides under the floating header. Background: the configured muted video, or
 * layered greens with soft light when there is none. The search box submits to /listings?q=.
 */
export async function Hero() {
  const [t, locale] = await Promise.all([getTranslations("Home"), getLocale()]);
  return (
    <section className="relative -mt-[8.25rem] flex min-h-[92svh] items-center overflow-hidden bg-night pt-36 pb-24 text-white md:-mt-[5.5rem] md:pt-32">
      <HeroBackground />
      <div className="relative mx-auto grid w-full max-w-4xl justify-items-center gap-6 px-4 text-center">
        <p className="animate-fade-up inline-flex items-center gap-2 rounded-full border border-white/20 bg-white/10 px-4 py-1.5 text-sm backdrop-blur">
          <Sparkles className="size-4 text-brand-bright" aria-hidden />
          {t("eyebrow")}
        </p>
        <h1 className="text-[2.6rem] leading-[1.1] font-medium tracking-tight sm:text-6xl md:text-7xl">
          {t.rich("heroTitle", {
            green: (chunks) => <span className="text-brand-bright">{chunks}</span>,
            red: (chunks) => <span className="text-flag-red">{chunks}</span>,
            br: () => <br />,
          })}
        </h1>
        <p className="animate-fade-up max-w-2xl text-lg text-white/80 [animation-delay:160ms] md:text-xl">{t("subtitle")}</p>

        <form
          action={`/${locale}/listings`}
          method="get"
          role="search"
          className="animate-fade-up mt-2 flex w-full max-w-2xl items-center gap-2 rounded-2xl border border-white/20 bg-white/10 p-2 shadow-2xl shadow-black/30 backdrop-blur-xl [animation-delay:240ms]"
        >
          <Search className="ml-2 size-5 shrink-0 text-white/70" aria-hidden />
          <input
            name="q"
            type="search"
            aria-label={t("searchLabel")}
            placeholder={t("searchPlaceholder")}
            className="h-12 min-w-0 flex-1 bg-transparent text-base text-white outline-none placeholder:text-white/60"
          />
          <button
            type="submit"
            aria-label={t("searchLabel")}
            className="grid size-12 shrink-0 place-items-center rounded-xl bg-brand text-white transition-colors hover:bg-brand-bright"
          >
            <ArrowRight className="size-5" aria-hidden />
          </button>
        </form>
        <ul className="animate-fade-up flex flex-wrap justify-center gap-2 [animation-delay:320ms]" aria-label={t("popular")}>
          {CHIPS.map((c) => (
            <li key={c}>
              <Link
                href={{ pathname: "/listings", query: { q: t(`chips.${c}`) } }}
                className="block rounded-full border border-white/20 bg-white/10 px-3.5 py-1.5 text-sm text-white/90 backdrop-blur transition-colors hover:bg-white hover:text-brand-deep"
              >
                {t(`chips.${c}`)}
              </Link>
            </li>
          ))}
        </ul>
        <GuideVideo />
      </div>
      <a href="#how" aria-label={t("scrollDown")} className="absolute bottom-6 left-1/2 -translate-x-1/2 text-white/70 hover:text-white">
        <ChevronDown className="animate-float size-7" aria-hidden />
      </a>
    </section>
  );
}

function HeroBackground() {
  return (
    <div className="absolute inset-0" aria-hidden>
      {siteConfig.heroVideo ? (
        <video
          className="absolute inset-0 size-full object-cover"
          src={siteConfig.heroVideo}
          poster={siteConfig.heroPoster}
          autoPlay
          muted
          loop
          playsInline
          preload="metadata"
        />
      ) : (
        <div className="absolute inset-0 bg-[radial-gradient(70%_60%_at_20%_80%,#1f8a5f_0%,transparent_60%),radial-gradient(60%_50%_at_85%_20%,#2fb37a55_0%,transparent_60%),linear-gradient(160deg,#0b4d36_0%,#0f1a16_75%)]">
          <LeafPattern />
        </div>
      )}
      {/* Readability: darken towards the edges and the bottom where the stats strip starts. */}
      <div className="absolute inset-0 bg-[linear-gradient(180deg,rgb(15_26_22/0.55)_0%,rgb(15_26_22/0.25)_45%,rgb(15_26_22/0.85)_100%)]" />
    </div>
  );
}

/** Faint repeating leaf outline, so the no-video hero still has texture. */
function LeafPattern() {
  return (
    <svg className="absolute inset-0 size-full opacity-[0.07]" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <pattern id="leaf" width="120" height="120" patternUnits="userSpaceOnUse" patternTransform="rotate(-18)">
          <path d="M20 90C20 50 50 20 95 18c-2 45-32 74-75 72Z M20 90 70 40" fill="none" stroke="white" strokeWidth="1.6" strokeLinecap="round" />
        </pattern>
      </defs>
      <rect width="100%" height="100%" fill="url(#leaf)" />
    </svg>
  );
}
