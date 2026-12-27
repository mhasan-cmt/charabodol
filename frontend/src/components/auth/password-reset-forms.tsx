"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useTranslations } from "next-intl";
import { useSearchParams } from "next/navigation";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { FormField, FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { emailSchema, resetSchema } from "@/lib/validation";

export function ForgotPasswordForm() {
  const t = useTranslations("Auth");
  const router = useRouter();
  const [serverError, setServerError] = useState<string>();
  const { register, handleSubmit, formState } = useForm({
    resolver: zodResolver(emailSchema),
    defaultValues: { email: "" },
  });

  const onSubmit = handleSubmit(async (values) => {
    setServerError(undefined);
    const { code } = await attempt(api.POST("/api/v1/auth/forgot-password", { body: values }));
    if (code) return setServerError(code);
    router.push({ pathname: "/reset-password", query: { email: values.email } }); // same for unknown emails (EC38)
  });

  return (
    <form onSubmit={onSubmit} noValidate className="grid gap-4">
      <FormField label={t("email")} error={formState.errors.email?.message}>
        {(f) => <Input {...f} type="email" autoComplete="email" {...register("email")} />}
      </FormField>
      <FormMessage code={serverError} />
      <Button type="submit" disabled={formState.isSubmitting}>
        {t("forgotSubmit")}
      </Button>
    </form>
  );
}

export function ResetPasswordForm() {
  const t = useTranslations("Auth");
  const router = useRouter();
  const [serverError, setServerError] = useState<string>();
  const { register, handleSubmit, formState } = useForm({
    resolver: zodResolver(resetSchema),
    defaultValues: { email: useSearchParams().get("email") ?? "", code: "", newPassword: "" },
  });

  const onSubmit = handleSubmit(async (values) => {
    setServerError(undefined);
    const { code } = await attempt(api.POST("/api/v1/auth/reset-password", { body: values }));
    if (code) return setServerError(code);
    router.push({ pathname: "/login", query: { reset: "1" } });
  });

  return (
    <form onSubmit={onSubmit} noValidate className="grid gap-4">
      <FormField label={t("email")} error={formState.errors.email?.message}>
        {(f) => <Input {...f} type="email" autoComplete="email" {...register("email")} />}
      </FormField>
      <FormField label={t("code")} error={formState.errors.code?.message}>
        {(f) => <Input {...f} inputMode="numeric" autoComplete="one-time-code" maxLength={6} {...register("code")} />}
      </FormField>
      <FormField label={t("newPassword")} hint={t("passwordHint")} error={formState.errors.newPassword?.message}>
        {(f) => <Input {...f} type="password" autoComplete="new-password" {...register("newPassword")} />}
      </FormField>
      <FormMessage code={serverError} />
      <Button type="submit" disabled={formState.isSubmitting}>
        {t("resetSubmit")}
      </Button>
    </form>
  );
}
