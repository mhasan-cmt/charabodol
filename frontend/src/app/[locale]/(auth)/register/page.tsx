import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { Suspense } from "react";
import { AuthCard } from "@/components/auth/auth-card";
import { RegisterForm } from "@/components/auth/register-form";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("Auth");
  return { title: t("registerTitle"), robots: { index: false } };
}

export default async function Page() {
  const t = await getTranslations("Auth");
  return (
    <AuthCard title={t("registerTitle")}>
      {/* Suspense: the form reads search params on the client */}
      <Suspense>
        <RegisterForm />
      </Suspense>
    </AuthCard>
  );
}
