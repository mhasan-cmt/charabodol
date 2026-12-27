"use client";

import { TriangleAlert } from "lucide-react";
import { useFormatter, useTranslations } from "next-intl";
import { useEffect, useRef } from "react";
import { ReportButton } from "@/components/report-button";
import { Button } from "@/components/ui/button";
import { type ChatMessage, type Conversation, systemKey } from "@/lib/chat";
import { cn } from "@/lib/utils";
import { nameOrDeleted } from "@/components/person-name";

/** A message the user sent that the server hasn't echoed back yet (optimistic send). */
export type Pending = { clientId: string; body?: string; previewUrl?: string; failed?: string };

type Props = {
  conversation: Conversation;
  meId: string;
  messages: ChatMessage[];
  pending: Pending[];
  hasOlder: boolean;
  onLoadOlder: () => void;
  onRetry: (p: Pending) => void;
};

export function MessageList({ conversation, meId, messages, pending, hasOlder, onLoadOlder, onRetry }: Props) {
  const t = useTranslations("Chat");
  const format = useFormatter();
  const bottom = useRef<HTMLDivElement>(null);
  const lastId = messages.at(-1)?.id;

  // Follow new messages (and my own pending ones) to the bottom.
  useEffect(() => {
    bottom.current?.scrollIntoView({ block: "end" });
  }, [lastId, pending.length]);

  const names: Record<string, string> = {
    [meId]: t("you"),
    [conversation.other?.publicId ?? ""]: nameOrDeleted(conversation.other?.displayName, t("deletedUser")),
  };
  const myLastSeenId = [...messages].reverse().find((m) => m.senderId === meId && (m.id ?? 0) <= (conversation.otherLastReadMessageId ?? 0))?.id;

  return (
    <div className="flex flex-col gap-2" aria-live="polite">
      {hasOlder ? (
        <Button variant="ghost" size="sm" className="self-center" onClick={onLoadOlder}>
          {t("loadOlder")}
        </Button>
      ) : null}
      {messages.map((m) =>
        m.kind === "SYSTEM" ? (
          <p key={m.id} className="mx-auto max-w-[85%] rounded-full bg-muted px-3 py-1 text-center text-xs text-muted-foreground">
            {t(systemKey(m.systemCode, (k) => t.has(k as never)) as "system.UNKNOWN", {
              actor: names[m.systemPayload?.actor ?? ""] ?? t("someone"),
            })}
          </p>
        ) : (
          <Bubble
            key={m.id}
            mine={m.senderId === meId}
            body={m.removed ? undefined : m.body}
            removed={m.removed ? t("removed") : undefined}
            imageUrl={m.imageUrl}
            time={m.createdAt ? format.dateTime(new Date(m.createdAt), { timeStyle: "short" }) : ""}
            seen={m.id === myLastSeenId}
            warning={m.safetyWarning && m.senderId !== meId}
            report={m.senderId !== meId && m.id !== undefined ? <ReportButton targetType="MESSAGE" targetId={String(m.id)} /> : null}
          />
        ),
      )}
      {pending.map((p) => (
        <div key={p.clientId} className="grid justify-items-end gap-0.5">
          <Bubble mine body={p.body} imageUrl={p.previewUrl} time={p.failed ? "" : t("sending")} faded />
          {p.failed ? (
            <button className="text-xs text-destructive underline" onClick={() => onRetry(p)}>
              {t("failedRetry")}
            </button>
          ) : null}
        </div>
      ))}
      <div ref={bottom} />
    </div>
  );
}

type BubbleProps = { mine: boolean; body?: string; removed?: string; imageUrl?: string; time: string; seen?: boolean; warning?: boolean; faded?: boolean; report?: React.ReactNode };

function Bubble({ mine, body, removed, imageUrl, time, seen, warning, faded, report }: BubbleProps) {
  const t = useTranslations("Chat");
  return (
    <div className={cn("grid max-w-[80%] gap-0.5", mine ? "justify-items-end self-end" : "justify-items-start self-start")}>
      <div className={cn("rounded-2xl px-3 py-2", mine ? "bg-primary text-primary-foreground" : "bg-muted", faded && "opacity-60")}>
        {imageUrl ? (
          // eslint-disable-next-line @next/next/no-img-element -- private signed URL, already resized server-side
          <img src={imageUrl} alt="" className="mb-1 max-h-64 rounded-lg" />
        ) : null}
        {/* EC25: plain text only — React escapes it and nothing is turned into a link. */}
        {body ? <p className="break-words whitespace-pre-wrap">{body}</p> : null}
        {removed ? <p className="text-sm italic opacity-75">{removed}</p> : null}
      </div>
      {warning ? (
        <p role="note" className="flex items-start gap-1 text-xs text-amber-700">
          <TriangleAlert className="mt-0.5 size-3 shrink-0" aria-hidden />
          {t("moneyWarning")}
        </p>
      ) : null}
      <span className="text-[11px] text-muted-foreground">
        {time}
        {seen ? ` · ${t("seen")}` : ""}
      </span>
      {report}
    </div>
  );
}
