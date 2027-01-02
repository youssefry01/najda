import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { FirstAidContent, FirstAidDocument } from "@/types/firstAid";

const KEY = ["first-aid"] as const;
const EDITOR_KEY = ["first-aid", "all"] as const;

/** What everyone sees: no hidden items, no offer that has ended. */
export const useFirstAid = () =>
  useQuery({ queryKey: KEY, queryFn: () => apiFetch<FirstAidDocument>("/api/first-aid"), staleTime: 5 * 60_000 });

/** Everything, for the admin editor. */
export const useFirstAidEditor = () =>
  useQuery({ queryKey: EDITOR_KEY, queryFn: () => apiFetch<FirstAidDocument>("/api/first-aid/all"), refetchOnWindowFocus: false });

export function useSaveFirstAid() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: { baseVersion: number; content: FirstAidContent }) =>
      apiFetch<FirstAidDocument>("/api/first-aid", { method: "PUT", body: JSON.stringify(payload) }),
    onSuccess: (saved) => {
      queryClient.setQueryData(EDITOR_KEY, saved);
      void queryClient.invalidateQueries({ queryKey: KEY, exact: true });
    },
  });
}
