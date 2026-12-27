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
import { useAuth } from "@/lib/auth/auth-context";
import { verifySchema } from "@/lib/validation";

export function VerifyForm() {
  const t = useTranslations("Auth");
  const router = useRouter();
  const { signIn } = useAuth();
  const [serverError, setServerError] = useState<string>();
  const [resent, setResent] = useState(false);
  const { register, handleSubmit, formState, getValues, trigger } = useForm({
    resolver: zodResolver(verifySchema),
    defaultValues: { email: useSearchParams().get("email") ?? "", code: "" },
  });

  const onSubmit = handleSubmit(async (values) => {
    setServerError(undefined);
    const { data, code } = await attempt(api.POST("/api/v1/auth/verify-email", { body: values }));
    if (code || !data?.accessToken) return setServerError(code ?? "UNKNOWN");
    if (!(await signIn(data.accessToken))) return setServerError("UNKNOWN");
    router.push("/");
  });

  // EC40: a fresh code invalidates earlier ones; the server rate-limits (EC16).
  const resend = async () => {
    setServerError(undefined);
    setResent(false);
    if (!(await trigger("email"))) return;
    const { code } = await attempt(api.POST("/api/v1/auth/resend-otp", { body: { email: getValues("email").trim() } }));
    if (code) setServerError(code);
    else setResent(true);
  };

  return (
    <form onSubmit={onSubmit} noValidate className="grid gap-4">
      <FormField label={t("email")} error={formState.errors.email?.message}>
        {(f) => <Input {...f} type="email" autoComplete="email" {...register("email")} />}
      </FormField>
      <FormField label={t("code")} error={formState.errors.code?.message}>
        {(f) => (
          <Input
            {...f}
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            className="text-center text-lg tracking-[0.5em]"
            {...register("code")}
          />
        )}
      </FormField>
      <FormMessage code={serverError} />
      {resent ? <FormMessage tone="success" code={t("resendSent")} /> : null}
      <Button type="submit" disabled={formState.isSubmitting}>
        {t("verifySubmit")}
      </Button>
      <Button type="button" variant="ghost" onClick={resend}>
        {t("resend")}
      </Button>
    </form>
  );
}
