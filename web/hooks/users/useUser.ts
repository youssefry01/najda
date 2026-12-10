import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { User } from "@/types/user";

/**
 * One user, for the admin detail view. It is fetched by id so the view does not depend on which page or filter the
 * table is showing: editing a role must not make the person vanish from under the open dialog.
 */
export function useUser(userId: number | null) {
  return useQuery({
    queryKey: ["users", "detail", userId],
    queryFn: () => apiFetch<User>(`/api/users/${userId}`),
    enabled: userId !== null,
    staleTime: 30_000,
  });
}