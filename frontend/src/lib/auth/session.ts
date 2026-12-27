// Access token lives only in memory (never localStorage — XSS could read it). The refresh token is an
// httpOnly cookie the browser sends to /api/v1/auth/*. A non-secret "has session" hint in localStorage
// lets anonymous visitors skip the refresh call on page load.

const SESSION_HINT = "ps_has_session";

let accessToken: string | null = null;
const listeners = new Set<() => void>();

export function getAccessToken(): string | null {
  return accessToken;
}

export function setAccessToken(token: string | null): void {
  accessToken = token;
  try {
    if (token) localStorage.setItem(SESSION_HINT, "1");
    else localStorage.removeItem(SESSION_HINT);
  } catch {
    // storage blocked (private mode): the hint is only an optimisation
  }
  listeners.forEach((l) => l());
}

export function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function hasSessionHint(): boolean {
  try {
    return localStorage.getItem(SESSION_HINT) === "1";
  } catch {
    return false;
  }
}

/** True when the JWT expires within `seconds` (or can't be read). Signature is the server's job. */
export function tokenExpiresWithin(token: string, seconds: number, now = Date.now()): boolean {
  try {
    const payload = token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
    const { exp } = JSON.parse(atob(payload)) as { exp: number };
    return exp * 1000 - now < seconds * 1000;
  } catch {
    return true;
  }
}
