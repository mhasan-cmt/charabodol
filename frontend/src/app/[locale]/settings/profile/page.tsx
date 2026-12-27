import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { DeleteAccount } from "@/components/profile/delete-account";
import { ProfileEditor } from "@/components/profile/profile-editor";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("Profile");
  return { title: t("editTitle"), robots: { index: false } };
}

export default async function Page() {
  const t = await getTranslations("Profile");
  return (
    <main className="mx-auto w-full max-w-lg flex-1 px-4 py-10">
      <h1 className="mb-6 text-3xl font-medium tracking-tight md:text-4xl">{t("editTitle")}</h1>
      <ProfileEditor />
      <DeleteAccount />
    </main>
  );
}
