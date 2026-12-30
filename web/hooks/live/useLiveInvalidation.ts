import { useEffect, useRef } from "react";
import { hashKey, useQueryClient, type QueryClient, type QueryKey } from "@tanstack/react-query";
import { liveHub } from "@/lib/ws/hub";

/** One change often reaches a screen through several topics and several hooks: refetch once for all of them. */
const COALESCE_MS = 120;
const pending = new Set<string>();

function invalidateSoon(queryClient: QueryClient, queryKey: QueryKey) {
  const id = hashKey(queryKey);
  if (pending.has(id)) return;
  pending.add(id);
  setTimeout(() => {
    pending.delete(id);
    void queryClient.invalidateQueries({ queryKey });
  }, COALESCE_MS);
}

/**
 * Keeps a query fresh: it is refetched whenever the backend announces a change on `topic`, after a reconnect, and
 * every few seconds while live updates are unavailable (see `LiveHub`). Pass `null` to stay disconnected.
 */
export function useLiveInvalidation(topic: string | null, queryKey: QueryKey) {
  const queryClient = useQueryClient();

  // Read through a ref so a freshly built queryKey array doesn't tear down the subscription every render.
  const queryKeyRef = useRef(queryKey);
  useEffect(() => {
    queryKeyRef.current = queryKey;
  });

  useEffect(() => {
    if (!topic) return;
    return liveHub.subscribe(topic, () => invalidateSoon(queryClient, queryKeyRef.current));
  }, [queryClient, topic]);
}
