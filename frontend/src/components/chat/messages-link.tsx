"use client";

import { useQuery } from "@tanstack/react-query";
import { MessageCircle } from "lucide-react";
import { useTranslations } from "next-intl";
import { IconLink } from "@/components/header/icon-link";
import { api } from "@/lib/api/client";
import { chatKeys } from "@/lib/chat";

/** Header icon with the unread badge; pushed messages invalidate the count (lib/realtime). */
export function MessagesLink() {
  const t = useTranslations("Header");
  const { data: count = 0 } = useQuery({
    queryKey: chatKeys.unread,
    queryFn: async () => (await api.GET("/api/v1/conversations/unread-count")).data?.count ?? 0,
  });
  const label = count > 0 ? `${t("messages")} · ${t("unread", { count })}` : t("messages");
  return (
    <IconLink href="/messages" label={label} count={count}>
      <MessageCircle className="size-5" strokeWidth={1.9} aria-hidden />
    </IconLink>
  );
}
