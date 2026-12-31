import type { AiPriority, Incident } from "@/types/incident";

/** Not analysed yet counts as serious: nobody knows how bad it is, so it must not sink below a routine report. */
const RANK: Record<AiPriority | "UNKNOWN", number> = { CRITICAL: 0, HIGH: 1, UNKNOWN: 2, MEDIUM: 3, LOW: 4 };

/** How long an incident may wait for a dispatcher before the console marks it as overdue. */
const MAX_WAIT_SECONDS = { critical: 30, other: 90 };

/** Most urgent first; the longest waiting first among equals. */
export function byUrgency(a: Incident, b: Incident): number {
  return (
    RANK[a.aiPriority ?? "UNKNOWN"] - RANK[b.aiPriority ?? "UNKNOWN"] ||
    new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime()
  );
}

/** Nobody is handling it: it is waiting for a dispatcher, whatever its units are doing. */
export const isWaiting = (incident: Incident): boolean => !incident.owner;

export function waitedSeconds(incident: Incident, now: number): number {
  return Math.max(0, Math.floor((now - new Date(incident.createdAt).getTime()) / 1000));
}

export function isOverdue(incident: Incident, now: number): boolean {
  const limit = incident.aiPriority === "CRITICAL" ? MAX_WAIT_SECONDS.critical : MAX_WAIT_SECONDS.other;
  return isWaiting(incident) && waitedSeconds(incident, now) >= limit;
}

/** 95 -> "1:35", 3700 -> "1:01:40". */
export function formatWait(seconds: number): string {
  const parts = [Math.floor(seconds / 60) % 60, seconds % 60].map((part) => String(part).padStart(2, "0"));
  const hours = Math.floor(seconds / 3600);
  return hours > 0 ? `${hours}:${parts.join(":")}` : `${Number(parts[0])}:${parts[1]}`;
}
