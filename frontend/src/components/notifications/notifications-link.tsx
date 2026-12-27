"use client";

import { useQuery } from "@tanstack/react-query";
import { Bell } from "lucide-react";
import { useTranslations } from "next-intl";
import { IconLink } from "@/components/header/icon-link";
import { api } from "@/lib/api/client";

/** Header icon with the unread badge; pushed notifications invalidate the count (lib/realtime). */
export function NotificationsLink() {
  const t = useTranslations("Header");
  const { data: count = 0 } = useQuery({
    queryKey: ["notifications", "unread"],
    queryFn: async () => (await api.GET("/api/v1/notifications/unread-count")).data?.count ?? 0,
  });
  const label = count > 0 ? `${t("notifications")} · ${t("unread", { count })}` : t("notifications");
  return (
    <IconLink href="/notifications" label={label} count={count}>
      <Bell className="size-5" strokeWidth={1.9} aria-hidden />
    </IconLink>
  );
}
