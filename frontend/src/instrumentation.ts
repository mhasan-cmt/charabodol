// EC48: server-side error reporting. Does nothing unless NEXT_PUBLIC_SENTRY_DSN is set.
import * as Sentry from "@sentry/nextjs";

const dsn = process.env.NEXT_PUBLIC_SENTRY_DSN;

export function register() {
  if (!dsn) return;
  Sentry.init({
    dsn,
    environment: process.env.NEXT_PUBLIC_SENTRY_ENVIRONMENT ?? "production",
    tracesSampleRate: 0, // errors only; no performance tracing. v11 sends no PII by default.
  });
}

// Errors thrown while rendering server components / route handlers.
export const onRequestError = dsn ? Sentry.captureRequestError : undefined;
