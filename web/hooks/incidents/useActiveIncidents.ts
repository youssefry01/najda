import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import { useLiveInvalidation } from "@/hooks/live/useLiveInvalidation";
import type { Incident } from "@/types/incident";

export function useActiveIncidents() {
  useLiveInvalidation("/topic/incidents", ["incidents"]);

  return useQuery({
    queryKey: ["incidents", "active"],
    queryFn: () => apiFetch<Incident[]>("/api/incidents/active"),
  });
}