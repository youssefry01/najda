import { useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";

type OwnershipAction = { kind: "take" } | { kind: "release" } | { kind: "take-over"; reason: string };

/** Take, give back or take over an incident. */
export function useIncidentOwnership(incidentId: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (action: OwnershipAction) =>
      apiFetch(`/api/incidents/${incidentId}/${action.kind}`, {
        method: "POST",
        body: action.kind === "take-over" ? JSON.stringify({ reason: action.reason }) : undefined,
      }),
    // Also after a refusal: someone else was faster, and the screen must show who.
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: ["incidents"] });
      void queryClient.invalidateQueries({ queryKey: ["timeline", incidentId] });
    },
  });
}
