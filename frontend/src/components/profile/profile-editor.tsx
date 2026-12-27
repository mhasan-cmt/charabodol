"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { selectClass } from "@/components/ui/select-class";
import { Avatar } from "@/components/avatar";
import { FormField, FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { usePathname, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { type Me, useAuth } from "@/lib/auth/auth-context";
import { AreaOptions, useAreas } from "@/lib/master-data/areas";
import { profileSchema } from "@/lib/validation";

export function ProfileEditor() {
  const { status, me } = useAuth();
  const { data: areas } = useAreas();
  const router = useRouter();

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  // Wait for areas too: a <select> can't take its default value before its options exist.
  if (!me || !areas) return null;
  return (
    <div className="grid gap-8">
      <AvatarUpload me={me} />
      <DetailsForm me={me} key={me.publicId} />
    </div>
  );
}

function AvatarUpload({ me }: { me: Me }) {
  const t = useTranslations("Profile");
  const queryClient = useQueryClient();
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  const upload = async (file: File) => {
    setError(undefined);
    setBusy(true);
    const { data, code } = await attempt(
      api.POST("/api/v1/me/avatar", {
        body: { file: "" },
        bodySerializer: () => {
          const form = new FormData();
          form.append("file", file);
          return form;
        },
      }),
    );
    setBusy(false);
    if (code) setError(code);
    else if (data) queryClient.setQueryData(["me"], data);
  };

  return (
    <section className="flex items-center gap-4">
      <Avatar url={me.avatarUrl} name={me.displayName} className="size-20 text-2xl" />
      <div className="grid gap-1">
        <span className="font-medium">{t("avatar")}</span>
        <label className="w-fit cursor-pointer text-sm underline">
          {t("avatarChange")}
          <input
            type="file"
            accept="image/jpeg,image/png,image/webp"
            className="sr-only"
            disabled={busy}
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (file) void upload(file);
              e.target.value = "";
            }}
          />
        </label>
        <span className="text-sm text-muted-foreground">{t("avatarHint")}</span>
        <FormMessage code={error} />
      </div>
    </section>
  );
}

function DetailsForm({ me }: { me: Me }) {
  const t = useTranslations("Profile");
  const tLang = useTranslations("Language");
  const queryClient = useQueryClient();
  const router = useRouter();
  const pathname = usePathname();
  const [serverError, setServerError] = useState<string>();
  const [saved, setSaved] = useState(false);
  const { register, handleSubmit, formState } = useForm({
    resolver: zodResolver(profileSchema),
    defaultValues: {
      displayName: me.displayName ?? "",
      bio: me.bio ?? "",
      areaId: String(me.area?.id ?? ""),
      phone: me.phone ?? "",
      locale: (me.locale === "en" ? "en" : "bn") as "bn" | "en",
    },
  });

  const onSubmit = handleSubmit(async (values) => {
    setServerError(undefined);
    setSaved(false);
    // "" for bio/phone clears them server-side.
    const { data, code } = await attempt(api.PATCH("/api/v1/me", { body: values }));
    if (code || !data) return setServerError(code ?? "UNKNOWN");
    queryClient.setQueryData(["me"], data);
    setSaved(true);
    if (values.locale !== me.locale) router.replace(pathname, { locale: values.locale });
  });

  return (
    <form onSubmit={onSubmit} noValidate className="grid gap-4">
      <FormField label={t("displayName")} error={formState.errors.displayName?.message}>
        {(f) => <Input {...f} autoComplete="nickname" {...register("displayName")} />}
      </FormField>
      <FormField label={t("bio")} error={formState.errors.bio?.message}>
        {(f) => <Textarea {...f} rows={3} maxLength={300} {...register("bio")} />}
      </FormField>
      <FormField label={t("area")} error={formState.errors.areaId?.message}>
        {(f) => (
          <select {...f} className={selectClass} {...register("areaId")}>
            <AreaOptions />
          </select>
        )}
      </FormField>
      <FormField label={t("phone")} hint={t("phoneHint")} error={formState.errors.phone?.message}>
        {(f) => <Input {...f} type="tel" inputMode="tel" autoComplete="tel" {...register("phone")} />}
      </FormField>
      <FormField label={t("language")}>
        {(f) => (
          <select {...f} className={selectClass} {...register("locale")}>
            <option value="bn">{tLang("bn")}</option>
            <option value="en">{tLang("en")}</option>
          </select>
        )}
      </FormField>
      <FormMessage code={serverError} />
      {saved ? <FormMessage tone="success" code={t("saved")} /> : null}
      <Button type="submit" disabled={formState.isSubmitting}>
        {t("save")}
      </Button>
    </form>
  );
}
