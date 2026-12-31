import { useSyncExternalStore } from "react";
import { liveHub, type LiveStatus } from "@/lib/ws/hub";

/** Whether this page currently hears about changes instantly, or refreshes on a timer instead. */
export function useLiveStatus(): LiveStatus {
  return useSyncExternalStore(liveHub.onStatusChange, liveHub.getStatus, () => "connecting");
}
