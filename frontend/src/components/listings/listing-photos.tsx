"use client";

import { ArrowLeft, ArrowRight, Trash2 } from "lucide-react";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { type ListingDetail, MAX_IMAGES } from "@/lib/listings";

type Props = { listing: ListingDetail; onChange: (listing: ListingDetail) => void };

/** Upload (one request per file, in order), reorder by moving left/right, delete. First photo = cover. */
export function ListingPhotos({ listing, onChange }: Props) {
  const t = useTranslations("Listing");
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const id = listing.publicId!;
  const images = listing.images ?? [];

  const run = async (call: () => Promise<{ data?: ListingDetail; code?: string }>) => {
    const { data, code } = await call();
    if (code) setError(code);
    if (data) onChange(data);
    return !code;
  };

  const upload = async (files: File[]) => {
    setError(undefined);
    setBusy(true);
    for (const file of files.slice(0, MAX_IMAGES - images.length)) {
      const ok = await run(() =>
        attempt(
          api.POST("/api/v1/listings/{id}/images", {
            params: { path: { id } },
            body: { file: "" },
            bodySerializer: () => {
              const form = new FormData();
              form.append("file", file);
              return form;
            },
          }),
        ),
      );
      if (!ok) break;
    }
    setBusy(false);
  };

  const move = (index: number, delta: number) => {
    const ids = images.map((i) => i.id!);
    [ids[index], ids[index + delta]] = [ids[index + delta], ids[index]];
    void run(() => attempt(api.PUT("/api/v1/listings/{id}/images/order", { params: { path: { id } }, body: { imageIds: ids } })));
  };

  const remove = (imageId: number) =>
    run(() => attempt(api.DELETE("/api/v1/listings/{id}/images/{imageId}", { params: { path: { id, imageId } } })));

  return (
    <section className="grid gap-4">
      <p className="text-sm text-muted-foreground">{t("photosHint", { max: MAX_IMAGES })}</p>
      <ul className="grid grid-cols-3 gap-2">
        {images.map((img, i) => (
          <li key={img.id} className="grid gap-1">
            {/* eslint-disable-next-line @next/next/no-img-element -- server-made thumbnail */}
            <img src={img.thumbUrl} alt="" className="aspect-square w-full rounded-lg bg-muted object-cover" />
            {i === 0 ? <span className="text-center text-xs font-medium">{t("cover")}</span> : null}
            <div className="flex justify-center gap-1">
              <Button type="button" size="icon-sm" variant="ghost" disabled={i === 0} onClick={() => move(i, -1)} aria-label={t("moveLeft")}>
                <ArrowLeft />
              </Button>
              <Button type="button" size="icon-sm" variant="ghost" onClick={() => void remove(img.id!)} aria-label={t("deletePhoto")}>
                <Trash2 />
              </Button>
              <Button type="button" size="icon-sm" variant="ghost" disabled={i === images.length - 1} onClick={() => move(i, 1)} aria-label={t("moveRight")}>
                <ArrowRight />
              </Button>
            </div>
          </li>
        ))}
      </ul>
      {images.length < MAX_IMAGES ? (
        <label className="w-fit cursor-pointer rounded-md border px-4 py-2 text-sm font-medium aria-disabled:opacity-50" aria-disabled={busy}>
          {busy ? t("uploading") : t("addPhotos")}
          <input
            type="file"
            accept="image/jpeg,image/png,image/webp"
            multiple
            className="sr-only"
            disabled={busy}
            onChange={(e) => {
              const files = Array.from(e.target.files ?? []);
              e.target.value = "";
              if (files.length) void upload(files);
            }}
          />
        </label>
      ) : null}
      <FormMessage code={error} />
    </section>
  );
}
