import type { Metadata } from "next";
import { Noto_Sans_Bengali } from "next/font/google";
import { notFound } from "next/navigation";
import { locale as rootLocale } from "next/root-params";
import { hasLocale, NextIntlClientProvider } from "next-intl";
import { getTranslations } from "next-intl/server";
import { Providers } from "@/components/providers";
import { SiteFooter } from "@/components/site-footer";
import { SiteHeader } from "@/components/site-header";
import { siteConfig, siteName } from "@/config/site";
import { routing } from "@/i18n/routing";
import "../globals.css";

// EC32: bengali subset so conjuncts (ক্ষ, স্ব, ল্য…) render with a proper Bangla font on Android.
// Variable font: one file covers every weight we use.
const notoBengali = Noto_Sans_Bengali({
  subsets: ["bengali", "latin"],
  variable: "--font-sans",
  display: "swap",
});

export function generateStaticParams() {
  return routing.locales.map((locale) => ({ locale }));
}

export async function generateMetadata(): Promise<Metadata> {
  const [t, locale] = await Promise.all([getTranslations("Metadata"), rootLocale()]);
  const name = siteName(locale);
  return {
    metadataBase: new URL(siteConfig.url), // absolute og:image URLs for link previews
    title: { default: name, template: `%s · ${name}` },
    description: t("description"),
    openGraph: { type: "website", siteName: name, locale: locale === "bn" ? "bn_BD" : "en_US" },
  };
}

export default async function LocaleLayout({ children }: LayoutProps<"/[locale]">) {
  const locale = await rootLocale();
  if (!hasLocale(routing.locales, locale)) notFound();

  return (
    <html lang={locale} className={`${notoBengali.variable} h-full antialiased`}>
      <body className="flex min-h-full flex-col">
        <NextIntlClientProvider>
          <Providers>
            <SiteHeader />
            {children}
            <SiteFooter />
          </Providers>
        </NextIntlClientProvider>
      </body>
    </html>
  );
}
