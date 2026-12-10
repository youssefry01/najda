import { useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import type { Device } from "@/types/device";

export function useDevices() {
  return useQuery({
    queryKey: ["devices"],
    queryFn: () => apiFetch<Device[]>("/api/admin/devices"),
    // Online or offline, and "last seen", change without anyone touching this screen.
    refetchInterval: 30_000,
  });
}