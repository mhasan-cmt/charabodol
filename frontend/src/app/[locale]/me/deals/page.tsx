import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { MyDeals } from "@/components/deals/my-deals";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("MyDeals");
  return { title: t("title"), robots: { index: false } };
}

export default async function Page() {
  const t = await getTranslations("MyDeals");
  return (
    <main className="mx-auto w-full max-w-2xl flex-1 px-4 py-10">
      <h1 className="mb-4 text-3xl font-medium tracking-tight md:text-4xl">{t("title")}</h1>
      <MyDeals />
    </main>
  );
}
