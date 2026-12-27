import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { Suspense } from "react";
import { AuthCard } from "@/components/auth/auth-card";
import { ForgotPasswordForm } from "@/components/auth/password-reset-forms";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("Auth");
  return { title: t("forgotTitle"), robots: { index: false } };
}

export default async function Page() {
  const t = await getTranslations("Auth");
  return (
    <AuthCard title={t("forgotTitle")} intro={t("forgotIntro")}>
      {/* Suspense: the form reads search params on the client */}
      <Suspense>
        <ForgotPasswordForm />
      </Suspense>
    </AuthCard>
  );
}
