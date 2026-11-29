import { useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { User } from "@/types/user";
import type { UsersPage } from "./useUsersPage";

export function useUpdateUserFacility() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ userId, facilityId }: { userId: number; facilityId: number | null }) =>
      apiFetch<User>(`/api/users/${userId}/facility`, { method: "PATCH", body: JSON.stringify({ facilityId }) }),
    onSuccess: (updated) => {
      // Show the change at once in the open dialog and in whichever table pages are cached.
      queryClient.setQueryData<User>(["users", "detail", updated.id], updated);
      queryClient.setQueriesData<UsersPage>({ queryKey: ["users", "page"] }, (old) =>
        old && { ...old, content: old.content.map((user) => (user.id === updated.id ? updated : user)) },
      );
      queryClient.invalidateQueries({ queryKey: ["users"], refetchType: "none" });
      // Linking a facility marks it "registered": refresh the facility list lazily.
      queryClient.invalidateQueries({ queryKey: ["facilities"], refetchType: "none" });
    },
  });
}
