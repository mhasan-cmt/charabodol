"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useFormatter, useTranslations } from "next-intl";
import { useEffect } from "react";
import { Link, useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/utils";

/**
 * Newest first; opening the page marks everything read (unread ones stay highlighted for this visit).
 * ponytail: latest 50 only — add paging if people really scroll back further.
 */
export function NotificationList() {
  const t = useTranslations("Notifications");
  const format = useFormatter();
  const { status } = useAuth();
  const router = useRouter();
  const queryClient = useQueryClient();

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  const query = useQuery({
    queryKey: ["notifications", "list"],
    enabled: status === "authenticated",
    queryFn: async () => (await api.GET("/api/v1/notifications", { params: { query: { size: 50 } } })).data?.items ?? [],
  });
  const hasUnread = query.data?.some((n) => !n.readAt) ?? false;

  useEffect(() => {
    if (!hasUnread) return;
    void api
      .POST("/api/v1/notifications/read", { body: { all: true } })
      .then(() => queryClient.invalidateQueries({ queryKey: ["notifications", "unread"] }));
  }, [hasUnread, queryClient]);

  if (!query.data) return null;
  if (query.data.length === 0) return <p className="text-muted-foreground">{t("empty")}</p>;

  return (
    <ul className="grid gap-2">
      {query.data.map((n) => {
        const key = `type.${n.type}`;
        const href = notificationHref(n.type, n.payload);
        return (
          <li key={n.id}>
            <Link
              href={href}
              className={cn("grid gap-0.5 rounded-lg border p-3 hover:bg-muted", !n.readAt && "border-primary bg-accent")}
            >
              <span>
                {t((t.has(key as "type.UNKNOWN") ? key : "type.UNKNOWN") as "type.UNKNOWN", {
                  actor: n.payload?.actorName ?? t("someone"),
                  title: n.payload?.listingTitle ?? n.payload?.articleTitle ?? "",
                })}
              </span>
              {n.createdAt ? (
                <time className="text-xs text-muted-foreground" dateTime={n.createdAt}>
                  {format.dateTime(new Date(n.createdAt), { dateStyle: "medium", timeStyle: "short" })}
                </time>
              ) : null}
            </Link>
          </li>
        );
      })}
    </ul>
  );
}

/** Where a notification leads: the deal, the published article, or the editor for a rejected one. */
export function notificationHref(type: string | undefined, payload: Record<string, string> | undefined): string {
  if (payload?.dealId) return `/deals/${payload.dealId}`;
  if (type === "ARTICLE_APPROVED" && payload?.slug) return `/blog/${payload.slug}`;
  if (type === "ARTICLE_REJECTED" && payload?.articleId) return `/me/articles/${payload.articleId}/edit`;
  return "/notifications";
}
