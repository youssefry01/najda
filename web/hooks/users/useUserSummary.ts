import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { UserSummary } from "@/types/user";

/** User counts over everyone (total and per role): the stat tiles and the role chips of the admin users screen. */
export function useUserSummary() {
  return useQuery({
    queryKey: ["users", "summary"],
    queryFn: () => apiFetch<UserSummary>("/api/users/summary"),
    staleTime: 30_000,
  });
}