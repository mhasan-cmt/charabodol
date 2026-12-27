"use client";

import { SlidersHorizontal } from "lucide-react";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

/** Phones: the filter fields hide behind a toggle so results show without scrolling. sm+: always shown. */
export function CollapsibleFilters({ label, active, children }: { label: string; active: number; children: React.ReactNode }) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button type="button" variant="outline" className="sm:hidden" aria-expanded={open} aria-controls="listing-filters" onClick={() => setOpen((o) => !o)}>
        <SlidersHorizontal aria-hidden />
        {label}
        {active ? <span className="rounded-full bg-brand px-1.5 text-xs leading-5 text-white">{active}</span> : null}
      </Button>
      <div id="listing-filters" className={cn("contents", !open && "max-sm:hidden")}>
        {children}
      </div>
    </>
  );
}
