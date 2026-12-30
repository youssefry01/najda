import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import { useLiveInvalidation } from "@/hooks/live/useLiveInvalidation";
import type { Incident } from "@/types/incident";

export function useMyIncidents() {
  useLiveInvalidation("/topic/incidents", ["incidents", "mine"]);

  return useQuery({
    queryKey: ["incidents", "mine"],
    queryFn: () => apiFetch<Incident[]>("/api/incidents/mine"),
    staleTime: 15_000,
  });
}