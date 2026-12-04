import { useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { RotateKeyResponse } from "@/types/device";

export function useRotateDeviceKey() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (deviceId: number) =>
      apiFetch<RotateKeyResponse>(`/api/admin/devices/${deviceId}/rotate-key`, { method: "POST" }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["devices"] }),
  });
}