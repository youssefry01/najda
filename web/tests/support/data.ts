import type { Incident } from "@/types/incident";
import type { User } from "@/types/user";

export const SARA = { id: 1, name: "Sara Adel" };
export const OMAR = { id: 2, name: "Omar Nabil" };

export const dispatcher = {
  id: SARA.id, firstName: "Sara", lastName: "Adel", email: "sara@example.com", roleName: "DISPATCHER", enabled: true,
} as unknown as User;

export function incident(changes: Partial<Incident> = {}): Incident {
  return {
    id: 100,
    citizenId: 50,
    citizenName: "Mona Said",
    category: "MEDICAL",
    latitude: 30.0444,
    longitude: 31.2357,
    address: "Tahrir Square, Cairo",
    locationSource: "GPS",
    source: "CITIZEN_APP",
    injuredCount: 0,
    status: "NEW",
    aiPriority: null,
    aiConfidence: null,
    aiSuggestedDuplicateOfId: null,
    aiDuplicateConfidence: null,
    media: [],
    createdAt: new Date().toISOString(),
    cancellationCategory: null,
    cancellationReason: null,
    cancelledAt: null,
    falseReportType: null,
    falseReportMarkedAt: null,
    owner: null,
    ...changes,
  };
}

export const minutesAgo = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString();
