import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { getFormatter, getLocale, getTranslations } from "next-intl/server";
import { siteConfig, siteName } from "@/config/site";
import { Link } from "@/i18n/navigation";
import { routing } from "@/i18n/routing";
import { cn } from "@/lib/utils";

// EC49: privacy policy, terms and community guidelines. Text lives in messages (Legal.*), bn + en.
const DOCS = ["privacy", "terms", "guidelines"] as const;
type Doc = (typeof DOCS)[number];
/** Bump when the wording changes in a meaningful way (Terms promise notice before big changes). */
const LAST_UPDATED = "2026-11-17";

export function generateStaticParams() {
  return routing.locales.flatMap((locale) => DOCS.map((doc) => ({ locale, doc })));
}

function isDoc(doc: string): doc is Doc {
  return (DOCS as readonly string[]).includes(doc);
}

export async function generateMetadata({ params }: PageProps<"/[locale]/legal/[doc]">): Promise<Metadata> {
  const { doc } = await params;
  if (!isDoc(doc)) return {};
  const t = await getTranslations("Legal");
  return { title: t(`${doc}.title`) };
}

export default async function Page({ params }: PageProps<"/[locale]/legal/[doc]">) {
  const { doc } = await params;
  if (!isDoc(doc)) notFound();
  const [t, format, locale] = await Promise.all([getTranslations("Legal"), getFormatter(), getLocale()]);
  const name = siteName(locale);
  const sections = t.raw(`${doc}.sections`) as { h: string; p: string }[];
  const fill = (text: string) => text.replaceAll("{name}", name);

  return (
    <main className="mx-auto grid w-full max-w-6xl flex-1 gap-10 px-4 py-10 md:grid-cols-[14rem_1fr]">
      <nav aria-label={t("links.privacy")} className="md:sticky md:top-28 md:self-start">
        <ul className="flex flex-wrap gap-2 md:grid">
          {DOCS.map((d) => (
            <li key={d}>
              <Link
                href={`/legal/${d}`}
                aria-current={d === doc ? "page" : undefined}
                className={cn("block rounded-xl px-3 py-2 text-sm", d === doc ? "bg-sage font-medium text-brand-deep" : "hover:bg-muted")}
              >
                {t(`links.${d}`)}
              </Link>
            </li>
          ))}
        </ul>
      </nav>
      <article className="grid max-w-3xl content-start gap-6">
        <header className="grid gap-2">
          <h1 className="text-3xl font-medium tracking-tight md:text-4xl">{t(`${doc}.title`)}</h1>
          <p className="text-sm text-muted-foreground">
            {t("updated", { date: format.dateTime(new Date(LAST_UPDATED), { dateStyle: "long" }) })}
          </p>
          <p className="text-lg text-muted-foreground">{t(`${doc}.intro`, { name })}</p>
        </header>
        {sections.map((s) => (
          <section key={s.h} className="grid gap-2">
            <h2 className="text-xl font-medium">{s.h}</h2>
            <p className="leading-relaxed">{fill(s.p)}</p>
          </section>
        ))}
        {siteConfig.contactEmail ? (
          <p className="rounded-2xl bg-sage p-4 text-brand-deep">
            {t("contact", { email: siteConfig.contactEmail })}
          </p>
        ) : null}
      </article>
    </main>
  );
}
