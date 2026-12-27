import { cn } from "@/lib/utils";

/** Plain <img>: avatars are already 512px WebP from our storage, nothing for next/image to optimise. */
export function Avatar({ url, name, className }: { url?: string; name?: string; className?: string }) {
  const base = cn("inline-flex shrink-0 items-center justify-center overflow-hidden rounded-full bg-muted", className);
  if (!url) {
    return (
      <span className={base} aria-hidden>
        {name?.trim().charAt(0).toUpperCase()}
      </span>
    );
  }
  // eslint-disable-next-line @next/next/no-img-element
  return <img src={url} alt="" className={cn(base, "object-cover")} />;
}
