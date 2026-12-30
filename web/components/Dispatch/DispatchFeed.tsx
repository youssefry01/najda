"use client";

import { useActiveIncidents } from "@/hooks/incidents/useActiveIncidents";
import { useDispatchAlerts } from "@/hooks/dispatch/useDispatchAlerts";
import useTitle from "@/hooks/useTitle";
import { isWaiting } from "@/lib/dispatch/urgency";
import { useDispatchStore } from "@/store/dispatch-store";
import DispatchToolbar from "./DispatchToolbar";
import IncidentDetailPanel from "./IncidentDetailPanel";
import IncidentQueueList from "./IncidentQueueList";

export default function DispatchFeed() {
  const { data: incidents } = useActiveIncidents();
  const { soundOn, selectedIncidentId } = useDispatchStore();
  const waiting = (incidents ?? []).filter(isWaiting).length;

  useDispatchAlerts(incidents, soundOn);
  useTitle(`${waiting > 0 ? `(${waiting}) ` : ""}Dispatch - NAJDA`);

  return (
    <div className="flex flex-col h-[calc(100dvh-4rem)] bg-white dark:bg-slate-950 transition-colors">
      <DispatchToolbar />
      <div className="flex min-h-0 flex-1">
        {/* On a small screen the list and the incident take turns. */}
        <div className={`${selectedIncidentId ? "hidden lg:block" : "block"} w-full lg:w-96 shrink-0`}>
          <IncidentQueueList />
        </div>
        <div className={`${selectedIncidentId ? "flex" : "hidden lg:flex"} min-w-0 flex-1`}>
          <IncidentDetailPanel />
        </div>
      </div>
    </div>
  );
}
