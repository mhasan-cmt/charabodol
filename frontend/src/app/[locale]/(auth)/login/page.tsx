import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { Suspense } from "react";
import { AuthCard } from "@/components/auth/auth-card";
import { LoginForm } from "@/components/auth/login-form";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("Auth");
  return { title: t("loginTitle"), robots: { index: false } };
}

export default async function Page() {
  const t = await getTranslations("Auth");
  return (
    <AuthCard title={t("loginTitle")}>
      {/* Suspense: the form reads search params on the client */}
      <Suspense>
        <LoginForm />
      </Suspense>
    </AuthCard>
  );
}
