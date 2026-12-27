/** Stable backend error code from a ProblemDetail body (frontend translates it via messages `Errors`). */
export function apiErrorCode(error: unknown): string {
  if (typeof error === "object" && error !== null && "code" in error && typeof error.code === "string") {
    return error.code;
  }
  return "UNKNOWN";
}

/** Runs an openapi-fetch call; network failures become code "NETWORK" instead of throwing. */
export async function attempt<T>(request: Promise<{ data?: T; error?: unknown }>): Promise<{ data?: T; code?: string }> {
  try {
    const { data, error } = await request;
    return error !== undefined ? { code: apiErrorCode(error) } : { data };
  } catch {
    return { code: "NETWORK" };
  }
}
