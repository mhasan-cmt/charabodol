import { Leaf } from "lucide-react";
import type { ListingDetail } from "@/lib/listings";

type Image = NonNullable<ListingDetail["images"]>[number];

/** Swipeable photo strip using CSS scroll-snap — no JS, works on every phone browser. */
export function ListingGallery({ images, title }: { images: Image[]; title: string }) {
  if (images.length === 0) {
    return (
      <div className="flex aspect-square items-center justify-center rounded-lg bg-muted">
        <Leaf className="size-12 text-muted-foreground" aria-hidden />
      </div>
    );
  }
  return (
    <div className="flex snap-x snap-mandatory gap-2 overflow-x-auto rounded-lg">
      {images.map((img, i) => (
        // eslint-disable-next-line @next/next/no-img-element -- server already resized to ≤1600px WebP
        <img
          key={img.id}
          src={img.url}
          width={img.width}
          height={img.height}
          alt={i === 0 ? title : ""}
          loading={i === 0 ? "eager" : "lazy"}
          fetchPriority={i === 0 ? "high" : undefined}
          className="aspect-square w-full shrink-0 snap-center rounded-lg bg-muted object-cover"
        />
      ))}
    </div>
  );
}
