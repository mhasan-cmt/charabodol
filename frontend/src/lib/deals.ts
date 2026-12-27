"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import type { components } from "@/lib/api/schema";

export type Deal = components["schemas"]["DealResponse"];
export type DealEvent = components["schemas"]["DealEvent"];
export type DealAction = NonNullable<Deal["allowedActions"]>[number];
export type DealStatus = NonNullable<Deal["status"]>;
export type HandoverInput = components["schemas"]["HandoverRequest"];
export type ReportInput = components["schemas"]["ReportProblemRequest"];

export const DEAL_STATUSES: DealStatus[] = [
  "PROPOSED", "ACCEPTED", "SCHEDULED", "COMPLETED", "DECLINED", "WITHDRAWN", "EXPIRED", "CANCELLED",
];
export const HANDOVER_METHODS = ["MEETUP", "PICKUP", "DROPOFF"] as const;
export const REPORT_REASONS = ["SCAM", "ABUSE", "SPAM", "INAPPROPRIATE", "OTHER"] as const;

/** One call per action; bodies only where the endpoint takes one. Every call returns the updated deal. */
type ActionInput =
  | { action: "ACCEPT" | "WITHDRAW" | "CONFIRM_HANDOVER" | "CONFIRM_RECEIVED" }
  | { action: "DECLINE"; reason?: string }
  | { action: "CANCEL"; reason: string }
  | { action: "PROPOSE_HANDOVER"; handover: HandoverInput }
  | { action: "REPORT_PROBLEM"; report: ReportInput };

function call(id: string, input: ActionInput) {
  const path = { params: { path: { id } } };
  switch (input.action) {
    case "ACCEPT": return api.POST("/api/v1/deals/{id}/accept", path);
    case "WITHDRAW": return api.POST("/api/v1/deals/{id}/withdraw", path);
    case "CONFIRM_HANDOVER": return api.POST("/api/v1/deals/{id}/handover/confirm", path);
    case "CONFIRM_RECEIVED": return api.POST("/api/v1/deals/{id}/confirm-received", path);
    case "DECLINE": return api.POST("/api/v1/deals/{id}/decline", { ...path, body: { reason: input.reason } });
    case "CANCEL": return api.POST("/api/v1/deals/{id}/cancel", { ...path, body: { reason: input.reason } });
    case "PROPOSE_HANDOVER": return api.POST("/api/v1/deals/{id}/handover", { ...path, body: input.handover });
    case "REPORT_PROBLEM": return api.POST("/api/v1/deals/{id}/report-problem", { ...path, body: input.report });
  }
}

/** Runs a deal action; on success the cached deal is replaced and deal lists refetch. Rejects with the API code. */
export function useDealAction(id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (input: ActionInput) => {
      const { data, code } = await attempt(call(id, input));
      if (!data) throw new Error(code ?? "UNKNOWN");
      return data;
    },
    onSuccess: (deal) => {
      queryClient.setQueryData(["deal", id], deal);
      void queryClient.invalidateQueries({ queryKey: ["deals"] });
    },
  });
}

/** `<input type="datetime-local">` value (viewer's local time) → ISO instant for the API. */
export function localInputToIso(value: string): string {
  return new Date(value).toISOString();
}
