import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { Suspense } from "react";
import { AuthCard } from "@/components/auth/auth-card";
import { VerifyForm } from "@/components/auth/verify-form";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("Auth");
  return { title: t("verifyTitle"), robots: { index: false } };
}

export default async function Page() {
  const t = await getTranslations("Auth");
  return (
    <AuthCard title={t("verifyTitle")} intro={t("verifyIntro")}>
      {/* Suspense: the form reads search params on the client */}
      <Suspense>
        <VerifyForm />
      </Suspense>
    </AuthCard>
  );
}
