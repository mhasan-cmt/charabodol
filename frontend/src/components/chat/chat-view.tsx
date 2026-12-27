"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ShieldAlert } from "lucide-react";
import { useTranslations } from "next-intl";
import { useCallback, useEffect, useState } from "react";
import { Composer } from "@/components/chat/composer";
import { MessageList, type Pending } from "@/components/chat/message-list";
import { DealActions } from "@/components/deals/deal-actions";
import { StatusBadge } from "@/components/deals/deal-row";
import { FormMessage } from "@/components/form-field";
import { Avatar } from "@/components/avatar";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import { type ChatMessage, chatKeys, mergeMessages } from "@/lib/chat";
import { useRealtime } from "@/lib/realtime";
import { PersonName } from "@/components/person-name";

const PAGE = 50;
const SEND_TIMEOUT_MS = 15_000;

export function ChatView({ id }: { id: string }) {
  const t = useTranslations("Chat");
  const { status, me } = useAuth();
  const router = useRouter();
  const queryClient = useQueryClient();
  const realtime = useRealtime();
  const [pending, setPending] = useState<Pending[]>([]);
  const [hasOlder, setHasOlder] = useState(false);
  const [error, setError] = useState<string>();

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  const conversation = useQuery({
    queryKey: chatKeys.conversation(id),
    enabled: status === "authenticated",
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/conversations/{id}", { params: { path: { id } } }));
      if (!data) throw new Error(code);
      return data;
    },
  });

  const messages = useQuery({
    queryKey: chatKeys.messages(id),
    enabled: status === "authenticated",
    staleTime: Infinity, // kept fresh by pushed frames + catch-up, not refetching
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/conversations/{id}/messages", { params: { path: { id }, query: { size: PAGE } } }));
      if (!data) throw new Error(code);
      setHasOlder(data.length === PAGE);
      return data;
    },
  });

  const merge = useCallback(
    (incoming: ChatMessage[]) => queryClient.setQueryData(chatKeys.messages(id), (old: ChatMessage[] | undefined) => mergeMessages(old, incoming)),
    [queryClient, id],
  );

  // EC23: after every reconnect, fetch whatever arrived while the socket was down.
  const lastId = messages.data?.at(-1)?.id;
  useEffect(() => {
    if (realtime.generation < 2 || lastId === undefined) return;
    void attempt(api.GET("/api/v1/conversations/{id}/messages", { params: { path: { id }, query: { after: lastId, size: 100 } } }))
      .then(({ data }) => data && merge(data));
    // eslint-disable-next-line react-hooks/exhaustive-deps -- only on reconnect, not on every new message
  }, [realtime.generation]);

  // A failed STOMP send comes back on the error queue with our clientId.
  useEffect(
    () => realtime.onError((e) => {
      if (e.conversationId !== id) return;
      setPending((ps) => ps.map((p) => (p.clientId === e.clientId ? { ...p, failed: e.code } : p)));
    }),
    [realtime, id],
  );

  // Mark the other person's latest message read while this tab is visible (EC24 syncs other tabs).
  const lastFromOther = [...(messages.data ?? [])].reverse().find((m) => m.senderId && m.senderId !== me?.publicId)?.id;
  const myRead = conversation.data?.myLastReadMessageId ?? 0;
  useEffect(() => {
    if (!lastFromOther || lastFromOther <= myRead || document.visibilityState !== "visible") return;
    void attempt(api.POST("/api/v1/conversations/{id}/read", { params: { path: { id } }, body: { lastMessageId: lastFromOther } })).then(() => {
      void queryClient.invalidateQueries({ queryKey: chatKeys.conversation(id) });
      void queryClient.invalidateQueries({ queryKey: chatKeys.unread });
    });
  }, [lastFromOther, myRead, id, queryClient]);

  const deliver = async (p: Pending, payload: { kind: "TEXT" | "IMAGE"; body?: string; imageKey?: string }) => {
    const full = { ...payload, clientId: p.clientId };
    setPending((ps) => [...ps.filter((x) => x.clientId !== p.clientId), { ...p, failed: undefined }]);
    if (realtime.send(id, full)) {
      // No echo in time (socket died mid-send): offer a retry; the clientId makes it safe.
      setTimeout(() => setPending((ps) => ps.map((x) => (x.clientId === p.clientId ? { ...x, failed: "NETWORK" } : x))), SEND_TIMEOUT_MS);
      return;
    }
    const { data, code } = await attempt(api.POST("/api/v1/conversations/{id}/messages", { params: { path: { id } }, body: full }));
    if (data) merge([data]);
    else setPending((ps) => ps.map((x) => (x.clientId === p.clientId ? { ...x, failed: code } : x)));
  };

  const sendText = (body: string) => {
    const p = { clientId: crypto.randomUUID(), body };
    void deliver(p, { kind: "TEXT", body });
  };

  const sendImage = async (file: File) => {
    setError(undefined);
    const p: Pending = { clientId: crypto.randomUUID(), previewUrl: URL.createObjectURL(file) };
    setPending((ps) => [...ps, p]);
    const { data, code } = await attempt(
      api.POST("/api/v1/conversations/{id}/images", {
        params: { path: { id } },
        body: { file: "" },
        bodySerializer: () => {
          const form = new FormData();
          form.append("file", file);
          return form;
        },
      }),
    );
    if (!data?.imageKey) {
      setPending((ps) => ps.filter((x) => x.clientId !== p.clientId));
      return setError(code);
    }
    void deliver(p, { kind: "IMAGE", imageKey: data.imageKey });
  };

  const retry = (p: Pending) => (p.body ? void deliver(p, { kind: "TEXT", body: p.body }) : setPending((ps) => ps.filter((x) => x !== p)));

  const loadOlder = async () => {
    const first = messages.data?.[0]?.id;
    if (!first) return;
    const { data } = await attempt(api.GET("/api/v1/conversations/{id}/messages", { params: { path: { id }, query: { before: first, size: PAGE } } }));
    if (data) {
      merge(data);
      setHasOlder(data.length === PAGE);
    }
  };

  if (conversation.error) return <FormMessage code={conversation.error.message} />;
  const c = conversation.data;
  if (!c || !me?.publicId) return null;
  const echoed = new Set((messages.data ?? []).map((m) => m.clientId).filter(Boolean));
  const visiblePending = pending.filter((p) => !echoed.has(p.clientId));

  return (
    <div className="grid gap-4 md:grid-cols-[1fr_18rem]">
      <section className="flex h-[calc(100dvh-9rem)] min-h-96 flex-col overflow-hidden rounded-lg border">
        <header className="flex items-center gap-3 border-b p-3">
          <Avatar url={c.other?.avatarUrl} name={c.other?.displayName} className="size-9" />
          <div className="min-w-0">
            <Link href={`/users/${c.other?.publicId}`} className="font-medium hover:underline"><PersonName name={c.other?.displayName} /></Link>
            <Link href={`/listings/${c.listing?.publicId}`} className="block truncate text-sm text-muted-foreground hover:underline">
              {c.listing?.title}
            </Link>
          </div>
          {!realtime.connected ? <span className="ml-auto text-xs text-muted-foreground">{t("offline")}</span> : null}
        </header>
        <p className="flex items-center gap-2 bg-amber-50 px-3 py-2 text-xs text-amber-950">
          <ShieldAlert className="size-4 shrink-0" aria-hidden />
          {t("safety")}
        </p>
        <div className="flex-1 overflow-y-auto p-3">
          <MessageList conversation={c} meId={me.publicId} messages={messages.data ?? []} pending={visiblePending}
            hasOlder={hasOlder} onLoadOlder={() => void loadOlder()} onRetry={retry} />
        </div>
        <FormMessage code={error} />
        {c.readOnly ? (
          <p className="border-t bg-muted p-3 text-center text-sm" role="status">{t(`readOnly.${c.readOnlyReason ?? "BLOCKED"}` as "readOnly.BLOCKED")}</p>
        ) : (
          <Composer onSend={sendText} onImage={(f) => void sendImage(f)} />
        )}
      </section>
      <DealSidePanel dealId={c.deals?.[0]?.publicId} />
    </div>
  );
}

/** The newest deal in this conversation, with its actions — so people can agree and act in one place. */
function DealSidePanel({ dealId }: { dealId?: string }) {
  const t = useTranslations("Chat");
  const deal = useQuery({
    queryKey: ["deal", dealId],
    enabled: Boolean(dealId),
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/deals/{id}", { params: { path: { id: dealId! } } }));
      if (!data) throw new Error(code);
      return data;
    },
  });
  if (!dealId) return <aside className="hidden text-sm text-muted-foreground md:block">{t("noDeal")}</aside>;
  const d = deal.data;
  if (!d) return null;
  return (
    <aside className="grid content-start gap-3 rounded-lg border p-3">
      <div className="flex items-center justify-between gap-2">
        <h2 className="font-medium">{t("deal")}</h2>
        <StatusBadge status={d.status} />
      </div>
      <p className="text-sm">
        {d.targetListing?.title}
        {d.offeredListing ? ` ⇄ ${d.offeredListing.title}` : ""}
      </p>
      <DealActions deal={d} />
      <Link href={`/deals/${d.publicId}`} className="text-sm underline">{t("dealDetails")}</Link>
    </aside>
  );
}
