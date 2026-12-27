"use client";

import { useEffect, useState } from "react";
import { usePathname } from "@/i18n/navigation";
import { cn } from "@/lib/utils";

const SCROLLED_AFTER = 24;

/**
 * Floating rounded header. On the home page it starts as dark glass over the hero video and turns
 * light once you scroll; children style themselves with `group-data-[hero=true]/header:`.
 */
export function HeaderShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const [scrolled, setScrolled] = useState(false);

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > SCROLLED_AFTER);
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  const overHero = pathname === "/" && !scrolled;
  return (
    <header className="sticky top-0 z-50 px-3 pt-3">
      <div
        data-hero={overHero}
        className={cn(
          "group/header mx-auto max-w-6xl rounded-2xl border backdrop-blur-xl transition-[background-color,border-color,box-shadow] duration-300",
          overHero
            ? "border-white/15 bg-black/20 text-white"
            : "border-border/80 bg-white/85 text-foreground shadow-[0_8px_30px_-12px_rgb(15_26_22/0.18)]",
        )}
      >
        {children}
      </div>
    </header>
  );
}
