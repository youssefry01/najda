import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { DeviceDetail } from "@/types/device";

/** One device with its latest events. The key shares the ["devices"] prefix, so every device mutation refreshes it too. */
export function useDevice(deviceId: number | null) {
  return useQuery({
    queryKey: ["devices", deviceId],
    queryFn: () => apiFetch<DeviceDetail>(`/api/admin/devices/${deviceId}`),
    enabled: deviceId !== null,
    refetchInterval: 15_000,
  });
}