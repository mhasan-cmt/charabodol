import { Suspense } from "react";
import { Hero } from "@/components/home/hero";
import { BlogHighlights, CtaBand, LatestListings, SupportBand } from "@/components/home/home-sections";
import { HowItWorks } from "@/components/home/how-it-works";
import { StatsStrip } from "@/components/home/stats-strip";

export default function HomePage() {
  return (
    <main className="flex-1">
      <Hero />
      <Suspense fallback={<div className="h-32 bg-night" aria-hidden />}>
        <StatsStrip />
      </Suspense>
      <HowItWorks />
      <Suspense>
        <LatestListings type="SWAP" />
      </Suspense>
      <Suspense>
        <LatestListings type="GIVEAWAY" />
      </Suspense>
      <Suspense>
        <LatestListings type="SELL" />
      </Suspense>
      <Suspense>
        <BlogHighlights />
      </Suspense>
      <CtaBand />
      <SupportBand />
    </main>
  );
}
