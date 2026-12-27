import type { Metadata } from "next";
import { getTranslations } from "next-intl/server";
import { Suspense } from "react";
import { ChatView } from "@/components/chat/chat-view";

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations("Chat");
  return { title: t("inboxTitle"), robots: { index: false } };
}

export default function Page({ params }: PageProps<"/[locale]/messages/[id]">) {
  return (
    <main className="mx-auto w-full max-w-5xl flex-1 px-4 py-4">
      <Suspense>
        <Chat params={params} />
      </Suspense>
    </main>
  );
}

async function Chat({ params }: { params: PageProps<"/[locale]/messages/[id]">["params"] }) {
  const { id } = await params;
  return <ChatView id={id} />;
}
