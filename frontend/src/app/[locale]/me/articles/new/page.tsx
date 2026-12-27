import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { ArticleEditor } from "@/components/blog/article-editor";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("ArticleEditor");
  return { title: t("newTitle"), robots: { index: false } };
}

export default async function Page() {
  const t = await getTranslations("ArticleEditor");
  return (
    <main className="mx-auto w-full max-w-3xl flex-1 px-4 py-10">
      <h1 className="mb-4 text-3xl font-medium tracking-tight md:text-4xl">{t("newTitle")}</h1>
      <ArticleEditor />
    </main>
  );
}
