"use client";

import { X } from "lucide-react";
import { useTranslations } from "next-intl";
import { useEffect, useMemo, useState } from "react";
import { ListingDetailsForm } from "@/components/listings/listing-details-form";
import { Button } from "@/components/ui/button";
import { useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import { useAreas } from "@/lib/master-data/areas";
import { useSpecies } from "@/lib/master-data/species";
import { type ListingValues, MAX_IMAGES, toForm, toRequest } from "@/lib/listings";

/**
 * One screen to post a plant: photos and details together, one Publish button. Behind it the same
 * three API calls as before (create draft → upload photos → publish). If a later step fails, the draft
 * exists, so we hand over to the edit page at the step that failed.
 */
export function NewListing() {
  const t = useTranslations("Listing");
  const { status, me } = useAuth();
  const router = useRouter();
  const areas = useAreas();
  const species = useSpecies();
  const [files, setFiles] = useState<File[]>([]);

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  // <select>s need their options before their default values apply.
  if (!me || !areas.data || !species.data) return null;

  const publish = async (values: ListingValues): Promise<string | undefined> => {
    if (files.length === 0) return "PHOTO_REQUIRED";
    const body = toRequest(values);
    const created = await attempt(
      api.POST("/api/v1/listings", {
        body: { ...body, type: values.type, speciesId: body.speciesId || undefined, speciesText: body.speciesText || undefined },
      }),
    );
    if (!created.data) return created.code;
    const id = created.data.publicId!;
    for (const file of files) {
      const { code } = await attempt(
        api.POST("/api/v1/listings/{id}/images", {
          params: { path: { id } },
          body: { file: "" },
          bodySerializer: () => {
            const form = new FormData();
            form.append("file", file);
            return form;
          },
        }),
      );
      if (code) {
        router.replace(`/listings/${id}/edit?step=photos`);
        return code;
      }
    }
    const published = await attempt(api.POST("/api/v1/listings/{id}/publish", { params: { path: { id } } }));
    if (!published.data) {
      router.replace(`/listings/${id}/edit?step=review`);
      return published.code;
    }
    router.push(`/listings/${id}`);
    return undefined;
  };

  return (
    <ListingDetailsForm defaults={toForm(undefined, me.area?.id)} typeLocked={false} submitLabel={t("publish")} onSave={publish}>
      <PhotoPicker files={files} onChange={setFiles} />
    </ListingDetailsForm>
  );
}

/** Photos chosen locally (uploaded on publish). First one is the cover. */
function PhotoPicker({ files, onChange }: { files: File[]; onChange: (files: File[]) => void }) {
  const t = useTranslations("Listing");
  const previews = useMemo(() => files.map((f) => URL.createObjectURL(f)), [files]);
  useEffect(() => () => previews.forEach((u) => URL.revokeObjectURL(u)), [previews]);

  return (
    <section className="grid gap-2">
      <p className="text-sm font-medium">{t("steps.photos")}</p>
      <p className="text-sm text-muted-foreground">{t("photosHint", { max: MAX_IMAGES })}</p>
      {files.length > 0 ? (
        <ul className="grid grid-cols-3 gap-2">
          {previews.map((url, i) => (
            <li key={url} className="relative grid gap-1">
              {/* eslint-disable-next-line @next/next/no-img-element -- local preview (blob URL) */}
              <img src={url} alt="" className="aspect-square w-full rounded-lg bg-muted object-cover" />
              {i === 0 ? <span className="text-center text-xs font-medium">{t("cover")}</span> : null}
              <Button type="button" size="icon-sm" variant="secondary" className="absolute top-1 right-1"
                onClick={() => onChange(files.filter((_, j) => j !== i))} aria-label={t("deletePhoto")}>
                <X />
              </Button>
            </li>
          ))}
        </ul>
      ) : null}
      {files.length < MAX_IMAGES ? (
        <label className="w-fit cursor-pointer rounded-md border px-4 py-2 text-sm font-medium">
          {t("addPhotos")}
          <input
            type="file"
            accept="image/jpeg,image/png,image/webp"
            multiple
            className="sr-only"
            onChange={(e) => {
              const picked = Array.from(e.target.files ?? []);
              e.target.value = "";
              onChange([...files, ...picked].slice(0, MAX_IMAGES));
            }}
          />
        </label>
      ) : null}
    </section>
  );
}
