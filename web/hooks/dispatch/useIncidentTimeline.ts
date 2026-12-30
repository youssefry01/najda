import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import { useLiveInvalidation } from "@/hooks/live/useLiveInvalidation";
import type { IncidentEvent } from "@/types/incident";

export function useIncidentTimeline(incidentId: number) {
  const queryKey = ["timeline", incidentId];
  useLiveInvalidation("/topic/incidents", queryKey);
  return useQuery({
    queryKey,
    queryFn: () => apiFetch<IncidentEvent[]>(`/api/incidents/${incidentId}/timeline`),
  });
}
