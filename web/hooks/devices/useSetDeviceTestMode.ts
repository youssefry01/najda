import { useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { Device } from "@/types/device";

export function useSetDeviceTestMode() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ deviceId, enabled }: { deviceId: number; enabled: boolean }) =>
      apiFetch<Device>(`/api/admin/devices/${deviceId}/test-mode`, { method: "PUT", body: JSON.stringify({ enabled }) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["devices"] }),
  });
}