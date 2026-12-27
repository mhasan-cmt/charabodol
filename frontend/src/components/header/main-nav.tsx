"use client";

import { Heart } from "lucide-react";
import { useTranslations } from "next-intl";
import { siteConfig } from "@/config/site";
import { Link, usePathname } from "@/i18n/navigation";
import { cn } from "@/lib/utils";

const ITEMS = [
  { href: "/", key: "home" },
  { href: "/listings", key: "browse" },
  { href: "/blog", key: "blog" },
] as const;

/** Segmented pill navigation; the current section gets the raised white pill. */
export function MainNav({ className }: { className?: string }) {
  const t = useTranslations("Header");
  const pathname = usePathname();
  const isActive = (href: string) => (href === "/" ? pathname === "/" : pathname.startsWith(href));

  return (
    <nav aria-label={t("mainNav")} className={className}>
      <ul className="flex items-center gap-1 rounded-full bg-muted/90 p-1 group-data-[hero=true]/header:bg-white/10">
        {ITEMS.map(({ href, key }) => (
          <li key={href}>
            <Link
              href={href}
              aria-current={isActive(href) ? "page" : undefined}
              className={cn(
                "block rounded-full px-4 py-1.5 text-[0.95rem] whitespace-nowrap transition-colors",
                isActive(href)
                  ? "bg-white text-brand-deep shadow-sm"
                  : "text-foreground/80 hover:text-foreground group-data-[hero=true]/header:text-white/85 group-data-[hero=true]/header:hover:text-white",
              )}
            >
              {t(key)}
            </Link>
          </li>
        ))}
        <li>
          <a
            href={siteConfig.supportUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="flex items-center gap-1.5 rounded-full px-4 py-1.5 text-[0.95rem] whitespace-nowrap text-foreground/80 transition-colors hover:text-foreground group-data-[hero=true]/header:text-white/85 group-data-[hero=true]/header:hover:text-white"
          >
            <Heart className="size-4 animate-pulse fill-flag-red text-flag-red" aria-hidden />
            {t("support")}
          </a>
        </li>
      </ul>
    </nav>
  );
}
