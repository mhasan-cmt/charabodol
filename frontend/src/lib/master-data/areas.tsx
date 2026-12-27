"use client";

import { useQuery } from "@tanstack/react-query";
import { useLocale } from "next-intl";
import { api } from "@/lib/api/client";
import type { components } from "@/lib/api/schema";

export type Area = components["schemas"]["AreaDto"];

/** Fetched client-side so builds don't need a running backend. */
export function useAreas() {
  const locale = useLocale();
  const query = useQuery({
    queryKey: ["areas"],
    queryFn: async () => {
      const { data, error } = await api.GET("/api/v1/areas");
      if (error || !data) throw error ?? new Error("areas");
      return data;
    },
    staleTime: 60 * 60 * 1000,
  });
  return { ...query, nameOf: (a: Area | undefined) => (locale === "bn" ? a?.nameBn : a?.nameEn) ?? "" };
}

export function AreaOptions() {
  const { data, nameOf } = useAreas();
  return (data ?? []).map((a) => (
    <option key={a.id} value={a.id}>
      {nameOf(a)}
    </option>
  ));
}
