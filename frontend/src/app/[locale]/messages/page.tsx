import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { Inbox } from "@/components/chat/inbox";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("Chat");
  return { title: t("inboxTitle"), robots: { index: false } };
}

export default async function Page() {
  const t = await getTranslations("Chat");
  return (
    <main className="mx-auto w-full max-w-2xl flex-1 px-4 py-10">
      <h1 className="mb-4 text-3xl font-medium tracking-tight md:text-4xl">{t("inboxTitle")}</h1>
      <Inbox />
    </main>
  );
}
