"use client";

import { useQueryClient } from "@tanstack/react-query";
import { useLocale, useTranslations } from "next-intl";
import { Link, usePathname } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/utils";

const OPTIONS = [
  { locale: "bn", label: "বাং" },
  { locale: "en", label: "EN" },
] as const;

/** Segmented বাং | EN toggle. Logged in: the choice is saved on the profile (emails follow it). */
export function LocaleSwitcher() {
  const t = useTranslations("LocaleSwitcher");
  const locale = useLocale();
  const pathname = usePathname();
  const queryClient = useQueryClient();
  const { status } = useAuth();

  const savePreference = (next: string) => {
    if (status !== "authenticated") return;
    api
      .PATCH("/api/v1/me", { body: { locale: next } })
      .then(({ data }) => data && queryClient.setQueryData(["me"], data))
      .catch(() => undefined); // best effort; the page switch already happened
  };

  return (
    <div role="group" aria-label={t("label")} className="flex rounded-full border bg-background/60 p-0.5 text-sm group-data-[hero=true]/header:border-white/20 group-data-[hero=true]/header:bg-white/10">
      {OPTIONS.map((o) =>
        o.locale === locale ? (
          <span key={o.locale} aria-current="true" className="rounded-full bg-white px-2.5 py-0.5 font-medium text-brand-deep shadow-sm">
            {o.label}
          </span>
        ) : (
          <Link
            key={o.locale}
            href={pathname}
            locale={o.locale}
            lang={o.locale}
            onClick={() => savePreference(o.locale)}
            className={cn("rounded-full px-2.5 py-0.5 text-muted-foreground hover:text-foreground",
              "group-data-[hero=true]/header:text-white/75 group-data-[hero=true]/header:hover:text-white")}
          >
            {o.label}
          </Link>
        ),
      )}
    </div>
  );
}
