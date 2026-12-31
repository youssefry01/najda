import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";

export interface OnlineDispatcher {
  id: number;
  name: string;
}

const REPORT_EVERY_MS = 20_000;

/**
 * Tells the server this console is open, and learns who else's is. When the reports stop, the incidents this
 * dispatcher was handling go back to the queue -- so it keeps reporting while the tab is in the background.
 */
export function useDispatcherPresence(): OnlineDispatcher[] {
  const { data } = useQuery({
    queryKey: ["dispatchers", "online"],
    queryFn: () => apiFetch<OnlineDispatcher[]>("/api/dispatchers/online", { method: "PUT" }),
    refetchInterval: REPORT_EVERY_MS,
    refetchIntervalInBackground: true,
    staleTime: 0,
  });
  return data ?? [];
}

/** Signing out: give the incidents back at once instead of after the usual wait. Best effort. */
export const reportDispatcherOffline = () =>
  apiFetch("/api/dispatchers/online", { method: "DELETE" }).catch(() => undefined);
