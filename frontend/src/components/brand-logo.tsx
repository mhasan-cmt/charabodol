import { Sprout } from "lucide-react";
import { useLocale } from "next-intl";
import { siteName } from "@/config/site";
import { cn } from "@/lib/utils";

/** Leaf badge + wordmark in the page's language (name from config/site.ts, CLAUDE.md). */
export function BrandLogo({ className, tone = "dark" }: { className?: string; tone?: "dark" | "light" }) {
  const locale = useLocale();
  return (
    <span className={cn("flex items-center gap-2.5", className)}>
      <span className="grid size-9 place-items-center rounded-xl bg-brand text-white shadow-sm shadow-brand/30">
        <Sprout className="size-5" strokeWidth={2} aria-hidden />
      </span>
      <span className={cn("text-lg leading-none font-semibold tracking-tight", tone === "light" ? "text-white" : "text-foreground")}>
        {siteName(locale)}
      </span>
    </span>
  );
}
