import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { Suspense } from "react";
import { ListingWizard, type Step } from "@/components/listings/listing-wizard";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("Listing");
  return { title: t("editTitle"), robots: { index: false } };
}

export default async function Page(props: PageProps<"/[locale]/listings/[id]/edit">) {
  const t = await getTranslations("Listing");
  return (
    <main className="mx-auto w-full max-w-lg flex-1 px-4 py-10">
      <h1 className="mb-4 text-3xl font-medium tracking-tight md:text-4xl">{t("editTitle")}</h1>
      <Suspense>
        <Editor {...props} />
      </Suspense>
    </main>
  );
}

async function Editor({ params, searchParams }: PageProps<"/[locale]/listings/[id]/edit">) {
  const [{ id }, sp] = await Promise.all([params, searchParams]);
  const step: Step = sp.step === "photos" || sp.step === "review" ? sp.step : "details";
  return <ListingWizard listingId={id} initialStep={step} />;
}
