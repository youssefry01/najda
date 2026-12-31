import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import { useLiveInvalidation } from "@/hooks/live/useLiveInvalidation";
import type { ChatMessage } from "@/types/chat";

export function useIncidentChat(incidentId: number | null) {
  const queryKey = ["chat", incidentId];
  useLiveInvalidation(incidentId != null ? `/topic/incidents/${incidentId}/chat` : null, queryKey);

  return useQuery({
    queryKey,
    queryFn: () => apiFetch<ChatMessage[]>(`/api/incidents/${incidentId}/chat`),
    enabled: incidentId != null,
  });
}
