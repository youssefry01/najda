import type { Incident } from "@/types/incident";

/**
 * Who to show as the reporter of an incident. A device incident is filed under the person responsible for the unit,
 * but that person did not report anything: showing their name would send dispatch looking for the wrong caller.
 */
export function reporterName(incident: Pick<Incident, "citizenName" | "device">): string {
  return incident.device?.label ?? incident.citizenName;
}