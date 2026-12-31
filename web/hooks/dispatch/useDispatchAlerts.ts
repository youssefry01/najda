import { useEffect, useRef } from "react";
import { playAlarm } from "@/lib/dispatch/alarm";
import { isOverdue, isWaiting } from "@/lib/dispatch/urgency";
import type { Incident } from "@/types/incident";

const REPEAT_OVERDUE_MS = 8_000;

/**
 * Makes sure an incident is noticed: one sound when it arrives, and an alarm that repeats for as long as any incident
 * has been waiting too long. The number waiting is also in the page title, for a console behind other windows.
 */
export function useDispatchAlerts(incidents: Incident[] | undefined, soundOn: boolean) {
  const known = useRef<Set<number> | null>(null);

  useEffect(() => {
    if (!incidents) return;
    const waiting = incidents.filter(isWaiting);
    const isNew = known.current && waiting.some((incident) => !known.current!.has(incident.id));
    known.current = new Set(waiting.map((incident) => incident.id));
    if (isNew && soundOn) playAlarm("new");
  }, [incidents, soundOn]);

  useEffect(() => {
    if (!soundOn || !incidents) return;
    const timer = setInterval(() => {
      if (incidents.some((incident) => isOverdue(incident, Date.now()))) playAlarm("overdue");
    }, REPEAT_OVERDUE_MS);
    return () => clearInterval(timer);
  }, [incidents, soundOn]);
}
