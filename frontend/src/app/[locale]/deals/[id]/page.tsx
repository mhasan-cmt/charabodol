import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { Suspense } from "react";
import { DealDetail } from "@/components/deals/deal-detail";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("Deal");
  return { title: t("title"), robots: { index: false } };
}

export default function Page({ params }: PageProps<"/[locale]/deals/[id]">) {
  return (
    <main className="mx-auto w-full max-w-2xl flex-1 px-4 py-10">
      <Suspense>
        <Detail params={params} />
      </Suspense>
    </main>
  );
}

async function Detail({ params }: { params: PageProps<"/[locale]/deals/[id]">["params"] }) {
  const { id } = await params;
  return <DealDetail id={id} />;
}
