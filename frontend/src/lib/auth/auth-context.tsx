"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { createContext, useCallback, useContext, useEffect, useMemo, useState, useSyncExternalStore } from "react";
import { api, refreshSession } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";
import { getAccessToken, hasSessionHint, setAccessToken, subscribe } from "@/lib/auth/session";

export type Me = components["schemas"]["MeResponse"];

type AuthState = {
  status: "loading" | "authenticated" | "anonymous";
  me: Me | undefined;
  /** Store a fresh access token and load the account; undefined (and signed out) if that fails. */
  signIn: (accessToken: string) => Promise<Me | undefined>;
  signOut: () => Promise<void>;
};

const AuthContext = createContext<AuthState | null>(null);

const meQuery = {
  queryKey: ["me"],
  queryFn: async (): Promise<Me> => {
    const { data, error } = await api.GET("/api/v1/me");
    if (error || !data) throw error ?? new Error("no data");
    return data;
  },
} as const;

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const queryClient = useQueryClient();
  const token = useSyncExternalStore(subscribe, getAccessToken, () => null);
  const [restoring, setRestoring] = useState(true);

  // On first load, trade the refresh cookie for an access token — only if we've logged in before.
  useEffect(() => {
    const restore = !getAccessToken() && hasSessionHint() ? refreshSession() : Promise.resolve(null);
    restore.finally(() => setRestoring(false));
  }, []);

  const me = useQuery({ ...meQuery, enabled: token !== null });

  const signIn = useCallback(
    async (accessToken: string) => {
      setAccessToken(accessToken);
      try {
        return await queryClient.fetchQuery(meQuery);
      } catch {
        setAccessToken(null);
        return undefined;
      }
    },
    [queryClient],
  );

  const signOut = useCallback(async () => {
    await api.POST("/api/v1/auth/logout").catch(() => undefined);
    setAccessToken(null);
    queryClient.removeQueries({ queryKey: meQuery.queryKey });
  }, [queryClient]);

  const status: AuthState["status"] =
    restoring || (token !== null && me.isPending) ? "loading" : token !== null && me.data ? "authenticated" : "anonymous";

  const value = useMemo(() => ({ status, me: me.data, signIn, signOut }), [status, me.data, signIn, signOut]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth outside <AuthProvider>");
  return ctx;
}
