"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useTranslations } from "next-intl";
import { useSearchParams } from "next/navigation";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { FormField, FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import { loginSchema } from "@/lib/validation";

export function LoginForm() {
  const t = useTranslations("Auth");
  const router = useRouter();
  const { signIn } = useAuth();
  const resetDone = useSearchParams().get("reset") === "1";
  const [serverError, setServerError] = useState<string>();
  const { register, handleSubmit, formState } = useForm({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: "", password: "" },
  });

  const onSubmit = handleSubmit(async (values) => {
    setServerError(undefined);
    const { data, code } = await attempt(api.POST("/api/v1/auth/login", { body: values }));
    if (code || !data?.accessToken) return setServerError(code ?? "UNKNOWN");
    const me = await signIn(data.accessToken);
    if (!me) return setServerError("UNKNOWN");
    if (!me.emailVerified) return router.push({ pathname: "/verify", query: { email: values.email } });
    router.push("/", { locale: me.locale === "en" ? "en" : "bn" }); // preference saved on the profile
  });

  return (
    <form onSubmit={onSubmit} noValidate className="grid gap-4">
      {resetDone ? <FormMessage tone="success" code={t("resetDone")} /> : null}
      <FormField label={t("email")} error={formState.errors.email?.message}>
        {(f) => <Input {...f} type="email" autoComplete="email" {...register("email")} />}
      </FormField>
      <FormField label={t("password")} error={formState.errors.password?.message}>
        {(f) => <Input {...f} type="password" autoComplete="current-password" {...register("password")} />}
      </FormField>
      <FormMessage code={serverError} />
      <Button type="submit" disabled={formState.isSubmitting}>
        {t("loginSubmit")}
      </Button>
      <div className="flex flex-wrap justify-between gap-2 text-sm">
        <Link href="/forgot-password" className="underline">
          {t("forgotLink")}
        </Link>
        <span>
          {t("noAccount")}{" "}
          <Link href="/register" className="underline">
            {t("registerSubmit")}
          </Link>
        </span>
      </div>
    </form>
  );
}
