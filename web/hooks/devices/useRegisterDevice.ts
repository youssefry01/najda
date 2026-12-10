import { useMutation, useQueryClient } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { RegisterDeviceRequest, RegisterDeviceResponse } from "@/types/device";

export function useRegisterDevice() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: RegisterDeviceRequest) =>
      apiFetch<RegisterDeviceResponse>("/api/admin/devices", { method: "POST", body: JSON.stringify(payload) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["devices"] }),
  });
}