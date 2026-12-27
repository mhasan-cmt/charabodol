"use client";

import { Client } from "@stomp/stompjs";
import { useQueryClient } from "@tanstack/react-query";
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from "react";
import { refreshSession } from "@/lib/api/client";
import { useAuth } from "@/lib/auth/auth-context";
import { getAccessToken, tokenExpiresWithin } from "@/lib/auth/session";
import { type ChatError, type ChatEvent, type ChatMessage, chatKeys, mergeMessages, webSocketUrl } from "@/lib/chat";

type SendPayload = { kind: "TEXT" | "IMAGE"; body?: string; imageKey?: string; clientId: string };

type Realtime = {
  connected: boolean;
  /** Bumps on every (re)connect so screens can fetch what they missed (EC23). */
  generation: number;
  /** False when offline — the caller falls back to REST. */
  send: (conversationId: string, payload: SendPayload) => boolean;
  onError: (listener: (error: ChatError) => void) => () => void;
};

const RealtimeContext = createContext<Realtime | null>(null);
const TOKEN_MARGIN_SECONDS = 60;

/** One STOMP connection per tab while signed in. Pushed frames go straight into the TanStack Query cache. */
export function RealtimeProvider({ children }: { children: React.ReactNode }) {
  const { status } = useAuth();
  const queryClient = useQueryClient();
  const clientRef = useRef<Client | null>(null);
  const errorListeners = useRef(new Set<(error: ChatError) => void>());
  const [connected, setConnected] = useState(false);
  const [generation, setGeneration] = useState(0);

  useEffect(() => {
    if (status !== "authenticated") return;
    const client = new Client({
      brokerURL: webSocketUrl(process.env.NEXT_PUBLIC_API_URL, window.location),
      reconnectDelay: 3000,
      heartbeatIncoming: 20000,
      heartbeatOutgoing: 20000,
      // A fresh token for every (re)connect — EC22: an expired session reconnects with a refreshed one.
      beforeConnect: async (c) => {
        let token = getAccessToken();
        if (!token || tokenExpiresWithin(token, TOKEN_MARGIN_SECONDS)) token = await refreshSession();
        c.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {};
      },
      onConnect: () => {
        setConnected(true);
        setGeneration((g) => g + 1);
        client.subscribe("/user/queue/messages", (frame) => {
          const event = JSON.parse(frame.body) as ChatEvent;
          const id = event.conversationId;
          if (event.type === "MESSAGE" && event.message) {
            // Only conversations already on screen keep a message cache; others refetch when opened.
            const message = event.message;
            queryClient.setQueryData(chatKeys.messages(id), (old: ChatMessage[] | undefined) =>
              old ? mergeMessages(old, [message]) : old,
            );
          }
          void queryClient.invalidateQueries({ queryKey: chatKeys.conversation(id) });
          void queryClient.invalidateQueries({ queryKey: chatKeys.inbox });
          void queryClient.invalidateQueries({ queryKey: chatKeys.unread });
        });
        client.subscribe("/user/queue/deals", (frame) => {
          const { dealId } = JSON.parse(frame.body) as { dealId: string };
          void queryClient.invalidateQueries({ queryKey: ["deal", dealId] });
          void queryClient.invalidateQueries({ queryKey: ["deals"] });
        });
        client.subscribe("/user/queue/notifications", () => {
          void queryClient.invalidateQueries({ queryKey: ["notifications"] });
        });
        client.subscribe("/user/queue/errors", (frame) => {
          const error = JSON.parse(frame.body) as ChatError;
          errorListeners.current.forEach((l) => l(error));
        });
      },
      onWebSocketClose: () => setConnected(false),
      onStompError: (frame) => {
        setConnected(false);
        // Expired or rejected token: drop the socket; the automatic reconnect runs beforeConnect again.
        if (/AUTH_TOKEN_EXPIRED|UNAUTHORIZED/.test(frame.headers.message ?? "")) void client.forceDisconnect();
      },
    });
    client.activate();
    clientRef.current = client;
    return () => {
      clientRef.current = null;
      setConnected(false);
      void client.deactivate();
    };
  }, [status, queryClient]);

  const send = useCallback((conversationId: string, payload: SendPayload) => {
    const client = clientRef.current;
    if (!client?.connected) return false;
    client.publish({ destination: `/app/conversations/${conversationId}/send`, body: JSON.stringify(payload) });
    return true;
  }, []);

  const onError = useCallback((listener: (error: ChatError) => void) => {
    errorListeners.current.add(listener);
    return () => {
      errorListeners.current.delete(listener);
    };
  }, []);

  const value = useMemo(() => ({ connected, generation, send, onError }), [connected, generation, send, onError]);
  return <RealtimeContext.Provider value={value}>{children}</RealtimeContext.Provider>;
}

export function useRealtime(): Realtime {
  const ctx = useContext(RealtimeContext);
  if (!ctx) throw new Error("useRealtime outside <RealtimeProvider>");
  return ctx;
}
