import type { components } from "@/lib/api/schema";

export type ChatMessage = components["schemas"]["ChatMessage"];
export type Conversation = components["schemas"]["Conversation"];
// STOMP frames aren't in the OpenAPI document; these mirror ChatDtos.Event / ChatDtos.Error (API.md).
export type ChatEvent = {
  type: "MESSAGE" | "READ";
  conversationId: string;
  message?: ChatMessage;
  reader?: string;
  lastReadMessageId?: number;
};
export type ChatError = { code: string; conversationId?: string; clientId?: string };

export const MAX_MESSAGE_LENGTH = 2000; // EC25, mirrors the backend

/** Query keys shared by the chat screens and the real-time connection. */
export const chatKeys = {
  messages: (id: string) => ["messages", id] as const,
  conversation: (id: string) => ["conversation", id] as const,
  inbox: ["conversations"] as const,
  unread: ["unread"] as const,
};

/** Union by id, oldest → newest. Pushed frames, catch-up pages and REST replies can overlap (EC23). */
export function mergeMessages(current: ChatMessage[] | undefined, incoming: ChatMessage[]): ChatMessage[] {
  const byId = new Map<number, ChatMessage>();
  for (const m of [...(current ?? []), ...incoming]) if (m.id !== undefined) byId.set(m.id, m);
  return [...byId.values()].sort((a, b) => (a.id ?? 0) - (b.id ?? 0));
}

/** Translation key for a system message; unknown codes fall back to a generic line. */
export function systemKey(code: string | undefined, known: (key: string) => boolean): string {
  const key = `system.${code ?? ""}`;
  return known(key) ? key : "system.UNKNOWN";
}

/** ws(s)://host/ws from the API base URL (same host serves both). */
export function webSocketUrl(apiBase: string | undefined, location?: { protocol: string; host: string }): string {
  if (apiBase && /^https?:\/\//.test(apiBase)) return `${apiBase.replace(/^http/, "ws").replace(/\/$/, "")}/ws`;
  const secure = location?.protocol === "https:";
  return `${secure ? "wss" : "ws"}://${location?.host ?? "localhost"}/ws`;
}
