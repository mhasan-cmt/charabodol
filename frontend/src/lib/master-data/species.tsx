"use client";

import { useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api/client";

/** Full species list (~100 rows), cached for the session like areas. */
export function useSpecies() {
  return useQuery({
    queryKey: ["species"],
    queryFn: async () => {
      const { data, error } = await api.GET("/api/v1/species");
      if (error || !data) throw error ?? new Error("species");
      return data;
    },
    staleTime: 60 * 60 * 1000,
  });
}
