"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useLocale, useTranslations } from "next-intl";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { FormField, FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { AreaOptions } from "@/lib/master-data/areas";
import { selectClass } from "@/components/ui/select-class";
import { registerSchema } from "@/lib/validation";

export function RegisterForm() {
  const t = useTranslations("Auth");
  const locale = useLocale();
  const router = useRouter();
  const [serverError, setServerError] = useState<string>();
  const { register, handleSubmit, formState } = useForm({
    resolver: zodResolver(registerSchema),
    defaultValues: { name: "", email: "", password: "", areaId: "" },
  });

  const onSubmit = handleSubmit(async (values) => {
    setServerError(undefined);
    const { code } = await attempt(api.POST("/api/v1/auth/register", { body: { ...values, locale } }));
    if (code) return setServerError(code);
    // Same 202 whether or not the email already had an account (EC38) — always go to the code screen.
    router.push({ pathname: "/verify", query: { email: values.email } });
  });

  return (
    <form onSubmit={onSubmit} noValidate className="grid gap-4">
      <FormField label={t("name")} error={formState.errors.name?.message}>
        {(f) => <Input {...f} autoComplete="name" {...register("name")} />}
      </FormField>
      <FormField label={t("email")} error={formState.errors.email?.message}>
        {(f) => <Input {...f} type="email" autoComplete="email" {...register("email")} />}
      </FormField>
      <FormField label={t("password")} hint={t("passwordHint")} error={formState.errors.password?.message}>
        {(f) => <Input {...f} type="password" autoComplete="new-password" {...register("password")} />}
      </FormField>
      <FormField label={t("area")} error={formState.errors.areaId?.message}>
        {(f) => (
          <select {...f} className={selectClass} {...register("areaId")}>
            <option value="">{t("areaPlaceholder")}</option>
            <AreaOptions />
          </select>
        )}
      </FormField>
      <FormMessage code={serverError} />
      <Button type="submit" disabled={formState.isSubmitting}>
        {t("registerSubmit")}
      </Button>
      {/* EC49: consent at sign-up, with the documents one tap away. */}
      <p className="text-xs text-muted-foreground">
        {t.rich("agree", {
          terms: (chunks) => <Link href="/legal/terms" className="underline">{chunks}</Link>,
          privacy: (chunks) => <Link href="/legal/privacy" className="underline">{chunks}</Link>,
        })}
      </p>
      <p className="text-sm">
        {t("haveAccount")}{" "}
        <Link href="/login" className="underline">
          {t("loginSubmit")}
        </Link>
      </p>
    </form>
  );
}
