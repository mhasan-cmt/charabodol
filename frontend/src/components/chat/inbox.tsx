"use client";

import { useQuery } from "@tanstack/react-query";
import { useFormatter, useNow, useTranslations } from "next-intl";
import { useEffect } from "react";
import { Avatar } from "@/components/avatar";
import { FormMessage } from "@/components/form-field";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import { type Conversation, chatKeys } from "@/lib/chat";
import { PersonName } from "@/components/person-name";

// ponytail: one page of 50 conversations; add paging when someone has more.
const PAGE_SIZE = 50;

export function Inbox() {
  const t = useTranslations("Chat");
  const { status } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  const query = useQuery({
    queryKey: chatKeys.inbox,
    enabled: status === "authenticated",
    queryFn: async () => {
      const { data, code } = await attempt(api.GET("/api/v1/conversations", { params: { query: { size: PAGE_SIZE } } }));
      if (!data) throw new Error(code);
      return data.items ?? [];
    },
  });

  return (
    <div className="grid gap-2">
      <FormMessage code={query.error?.message} />
      {query.data?.length === 0 ? <p className="py-8 text-center text-muted-foreground">{t("empty")}</p> : null}
      <ul className="grid gap-2">
        {(query.data ?? []).map((c) => <li key={c.publicId}><Row c={c} /></li>)}
      </ul>
    </div>
  );
}

function Row({ c }: { c: Conversation }) {
  const t = useTranslations("Chat");
  const format = useFormatter();
  const now = useNow({ updateInterval: 60_000 });
  const last = c.lastMessage;
  const preview = !last ? "" : last.kind === "SYSTEM" ? t("systemPreview") : last.kind === "IMAGE" ? t("photo") : last.body;
  const unread = c.unreadCount ?? 0;
  return (
    <Link href={`/messages/${c.publicId}`} className="flex items-center gap-3 rounded-lg border p-3 hover:bg-accent">
      <Avatar url={c.other?.avatarUrl} name={c.other?.displayName} className="size-11" />
      <div className="grid min-w-0 flex-1">
        <p className="flex items-baseline gap-2">
          <span className={unread ? "font-semibold" : "font-medium"}><PersonName name={c.other?.displayName} /></span>
          <span className="truncate text-xs text-muted-foreground">{c.listing?.title}</span>
        </p>
        <p className={`truncate text-sm ${unread ? "text-foreground" : "text-muted-foreground"}`}>{preview}</p>
      </div>
      <div className="grid justify-items-end gap-1">
        {c.lastMessageAt ? <span className="text-xs text-muted-foreground">{format.relativeTime(new Date(c.lastMessageAt), now)}</span> : null}
        {unread ? (
          <span className="min-w-5 rounded-full bg-primary px-1.5 text-center text-xs text-primary-foreground" aria-label={t("unread", { count: unread })}>
            {format.number(unread)}
          </span>
        ) : null}
      </div>
    </Link>
  );
}
