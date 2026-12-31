import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import { useLiveInvalidation } from "@/hooks/live/useLiveInvalidation";
import type { Mission } from "@/types/mission";

export function useMyMissions() {
  useLiveInvalidation("/topic/missions", ["missions"]);

  return useQuery({
    queryKey: ["missions", "mine"],
    queryFn: () => apiFetch<Mission[]>("/api/missions/mine"),
  });
}