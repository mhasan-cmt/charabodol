import createClient, { type Middleware } from "openapi-fetch";
import { getAccessToken, setAccessToken, tokenExpiresWithin } from "@/lib/auth/session";
import type { paths } from "./schema";

// The only way to call the backend. Regenerate types with `pnpm gen:api` (backend must be running).
// credentials: "include" so the httpOnly refresh cookie reaches /api/v1/auth/* across ports in dev.
// On the server (SSR) prefer the internal address (prod: http://backend:8080 on the Docker network),
// so rendering doesn't go out through the public proxy and back.
const baseUrl =
  typeof window === "undefined" ? (process.env.API_INTERNAL_URL ?? process.env.NEXT_PUBLIC_API_URL) : process.env.NEXT_PUBLIC_API_URL;
export const api = createClient<paths>({ baseUrl, credentials: "include" });

const AUTH_PREFIX = "/api/v1/auth/";
const REFRESH_EARLY_SECONDS = 30;

let refreshing: Promise<string | null> | null = null;

/**
 * Single-flight per tab, and serialised across tabs with a Web Lock: the refresh cookie rotates on
 * every use, so two tabs refreshing with the same cookie would look like token theft (EC39).
 */
export function refreshSession(): Promise<string | null> {
  refreshing ??= withCrossTabLock(doRefresh).finally(() => {
    refreshing = null;
  });
  return refreshing;
}

async function doRefresh(): Promise<string | null> {
  try {
    const { data, response } = await api.POST("/api/v1/auth/refresh");
    if (data?.accessToken) {
      setAccessToken(data.accessToken);
      return data.accessToken;
    }
    // Only a definite "no" ends the session; a 5xx/429 keeps the hint so the next load retries.
    if (response.status === 401 || response.status === 403) setAccessToken(null);
    return null;
  } catch {
    return null; // offline / flaky network: stay "logged in" as far as the hint goes
  }
}

function withCrossTabLock<T>(fn: () => Promise<T>): Promise<T> {
  if (typeof navigator !== "undefined" && navigator.locks) return navigator.locks.request("ps-refresh", fn) as Promise<T>;
  return fn();
}

// Refresh proactively before expiry instead of retrying on 401 (request bodies can't be replayed).
const auth: Middleware = {
  async onRequest({ request, schemaPath }) {
    if (schemaPath.startsWith(AUTH_PREFIX)) return;
    let token = getAccessToken();
    if (token && tokenExpiresWithin(token, REFRESH_EARLY_SECONDS)) token = await refreshSession();
    if (token) request.headers.set("Authorization", `Bearer ${token}`);
    return request;
  },
  onResponse({ response, schemaPath }) {
    if (response.status === 401 && !schemaPath.startsWith(AUTH_PREFIX) && getAccessToken()) {
      setAccessToken(null); // session is gone server-side
    }
  },
};
api.use(auth);
