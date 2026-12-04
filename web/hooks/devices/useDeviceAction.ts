import { useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { Device, DeviceAction } from "@/types/device";

/** Activate, disable, enable or retire a device. A 409 from the server (wrong state) surfaces as the mutation error. */
export function useDeviceAction() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ deviceId, action, reason }: { deviceId: number; action: DeviceAction; reason?: string }) =>
      apiFetch<Device>(`/api/admin/devices/${deviceId}/${action}`, {
        method: "POST",
        body: action === "disable" ? JSON.stringify({ reason: reason?.trim() || null }) : undefined,
      }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["devices"] }),
  });
}