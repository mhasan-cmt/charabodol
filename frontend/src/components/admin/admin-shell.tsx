"use client";

import { BarChart3, BookOpen, Flag, Leaf, MapPin, Users } from "lucide-react";
import { useTranslations } from "next-intl";
import { useEffect } from "react";
import { Link, usePathname, useRouter } from "@/i18n/navigation";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/utils";

const NAV = [
  { href: "/admin", key: "dashboard", icon: BarChart3 },
  { href: "/admin/reports", key: "reports", icon: Flag },
  { href: "/admin/articles", key: "articles", icon: BookOpen },
  { href: "/admin/users", key: "users", icon: Users },
  { href: "/admin/listings", key: "listings", icon: Leaf },
  { href: "/admin/master-data", key: "masterData", icon: MapPin },
] as const;

/**
 * Admin-only frame with section tabs. The API refuses non-admins anyway (403); this just keeps
 * everyone else from seeing an empty panel.
 */
export function AdminShell({ children }: { children: React.ReactNode }) {
  const t = useTranslations("Admin");
  const { status, me } = useAuth();
  const router = useRouter();
  const pathname = usePathname();

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
    else if (status === "authenticated" && me?.role !== "ADMIN") router.replace("/");
  }, [status, me, router]);

  if (status !== "authenticated" || me?.role !== "ADMIN") return null;
  return (
    <div className="grid grid-cols-1 gap-6 md:grid-cols-[13rem_1fr]">
      <nav aria-label={t("title")} className="md:sticky md:top-28 md:self-start">
        <ul className="flex gap-1 overflow-x-auto [scrollbar-width:none] md:grid">
          {NAV.map(({ href, key, icon: Icon }) => {
            const active = href === "/admin" ? pathname === "/admin" : pathname.startsWith(href);
            return (
              <li key={href}>
                <Link
                  href={href}
                  aria-current={active ? "page" : undefined}
                  className={cn(
                    "flex items-center gap-2 rounded-xl px-3 py-2 text-sm whitespace-nowrap",
                    active ? "bg-sage font-medium text-brand-deep" : "hover:bg-muted",
                  )}
                >
                  <Icon className="size-4" aria-hidden />
                  {t(`nav.${key}`)}
                </Link>
              </li>
            );
          })}
        </ul>
      </nav>
      <div className="min-w-0">{children}</div>
    </div>
  );
}

/** Small pill for statuses in admin tables. */
export function Pill({ children, tone = "muted" }: { children: React.ReactNode; tone?: "muted" | "warn" | "ok" }) {
  return (
    <span
      className={cn(
        "inline-block rounded-full px-2 py-0.5 text-xs",
        tone === "warn" && "bg-red-50 text-red-700",
        tone === "ok" && "bg-sage text-brand-deep",
        tone === "muted" && "bg-muted text-muted-foreground",
      )}
    >
      {children}
    </span>
  );
}
