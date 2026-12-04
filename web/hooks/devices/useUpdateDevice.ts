import { useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { Device, UpdateDeviceRequest } from "@/types/device";

export function useUpdateDevice() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ deviceId, payload }: { deviceId: number; payload: UpdateDeviceRequest }) =>
      apiFetch<Device>(`/api/admin/devices/${deviceId}`, { method: "PATCH", body: JSON.stringify(payload) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["devices"] }),
  });
}