"use client";

import { useFormatter } from "next-intl";
import { Link } from "@/i18n/navigation";

/** Round icon button for the header, with an optional unread badge. */
export function IconLink({ href, label, count, children }: {
  href: string;
  label: string;
  count?: number;
  children: React.ReactNode;
}) {
  const format = useFormatter();
  return (
    <Link
      href={href}
      aria-label={label}
      title={label}
      className="relative grid size-10 place-items-center rounded-full text-foreground/80 transition-colors hover:bg-muted hover:text-foreground group-data-[hero=true]/header:text-white/90 group-data-[hero=true]/header:hover:bg-white/10"
    >
      {children}
      {count ? (
        <span className="absolute -top-0.5 -right-0.5 grid min-w-5 place-items-center rounded-full bg-flag-red px-1 text-[0.7rem] leading-5 font-medium text-white ring-2 ring-white">
          {format.number(count)}
        </span>
      ) : null}
    </Link>
  );
}
