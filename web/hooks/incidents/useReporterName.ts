import { useCallback } from "react";
import { useTranslations } from "next-intl";
import type { Incident } from "@/types/incident";

type Reporter = Pick<Incident, "citizenName" | "device" | "phoneReport">;

/**
 * Who to show as the reporter of an incident. A device incident is filed under the person responsible for the unit,
 * but that person did not report anything: showing their name would send dispatch looking for the wrong caller. A
 * phone caller may not have given a name.
 */
export function useReporterName(): (incident: Reporter) => string {
  const t = useTranslations("reporter");
  return useCallback(
    (incident: Reporter) => incident.device?.label ?? incident.citizenName ?? t(incident.phoneReport ? "phoneCaller" : "unknown"),
    [t],
  );
}
