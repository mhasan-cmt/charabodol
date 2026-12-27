import { getTranslations } from "next-intl/server";
import { Suspense } from "react";
import { BrandLogo } from "@/components/brand-logo";
import { HeaderShell } from "@/components/header/header-shell";
import { MainNav } from "@/components/header/main-nav";
import { LocaleSwitcher } from "@/components/locale-switcher";
import { UserMenu, VerifyBanner } from "@/components/user-menu";
import { Link } from "@/i18n/navigation";

export async function SiteHeader() {
  const t = await getTranslations("Header");
  return (
    // Suspense: on dynamic routes (e.g. /users/[id]) the pathname is only known at request time.
    <Suspense fallback={<div className="h-[4.75rem]" aria-hidden />}>
      <HeaderShell>
        <div className="flex min-h-16 items-center justify-between gap-3 px-3 py-2 sm:px-4">
          <Link href="/" className="shrink-0" title={t("home")}>
            <BrandLogo className="group-data-[hero=true]/header:[&_span:last-child]:text-white max-sm:group-has-data-signed-in/header:[&>span:last-child]:sr-only" />
          </Link>
          <MainNav className="hidden md:block" />
          <div className="flex items-center gap-2">
            <LocaleSwitcher />
            <UserMenu />
          </div>
        </div>
        {/* Phones: the section pills get their own row. */}
        <MainNav className="overflow-x-auto px-3 pb-2 md:hidden" />
      </HeaderShell>
      <div className="px-3">
        <VerifyBanner />
      </div>
    </Suspense>
  );
}
