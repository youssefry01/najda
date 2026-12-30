import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useLocale } from "next-intl";
import { apiFetch } from "@/lib/api/client";
import type { Incident, NearbyIncident, PhoneReportRequest } from "@/types/incident";

/** Files a new phone report, or corrects an existing one when `incidentId` is given. */
export function useSavePhoneReport(incidentId?: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (report: PhoneReportRequest) =>
      apiFetch<Incident>(incidentId ? `/api/phone-reports/${incidentId}` : "/api/phone-reports", {
        method: incidentId ? "PUT" : "POST",
        body: JSON.stringify(report),
      }),
    onSuccess: (saved) => {
      void queryClient.invalidateQueries({ queryKey: ["incidents"] });
      void queryClient.invalidateQueries({ queryKey: ["caller-contact", saved.id] });
      void queryClient.invalidateQueries({ queryKey: ["timeline", saved.id] });
    },
  });
}

/** Open incidents around the pin: maybe this one is already known. */
export function useNearbyIncidents(point: { latitude: number; longitude: number } | null) {
  return useQuery({
    queryKey: ["incidents", "nearby", point?.latitude, point?.longitude],
    queryFn: () =>
      apiFetch<NearbyIncident[]>(`/api/phone-reports/nearby?latitude=${point!.latitude}&longitude=${point!.longitude}`),
    enabled: !!point,
  });
}

export interface AddressMatch {
  label: string;
  latitude: number;
  longitude: number;
}

/** Looks an address up on demand (Enter or the button), never while typing: the free map service asks for that. */
export function useAddressSearch() {
  const locale = useLocale();
  return useMutation({
    mutationFn: (text: string) =>
      apiFetch<AddressMatch[]>(`/api/phone-reports/address-search?q=${encodeURIComponent(text)}&language=${locale}`),
  });
}
