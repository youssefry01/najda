"use client";

import { ArrowLeft } from "lucide-react";
import { useTranslations } from "next-intl";
import { useActiveIncidents } from "@/hooks/incidents/useActiveIncidents";
import { useDispatchStore } from "@/store/dispatch-store";
import IncidentDetail from "./IncidentDetail";

export default function IncidentDetailPanel() {
  const t = useTranslations("incidentDetail");
  const { selectedIncidentId, setSelectedIncidentId } = useDispatchStore();
  const { data: incidents } = useActiveIncidents();
  const incident = incidents?.find((candidate) => candidate.id === selectedIncidentId);

  return (
    <div className="flex min-w-0 flex-1 flex-col">
      {selectedIncidentId && (
        <button
          type="button"
          onClick={() => setSelectedIncidentId(null)}
          className="flex items-center gap-2 border-b border-slate-200 dark:border-slate-800 px-4 py-2.5 text-sm font-medium cursor-pointer text-slate-700 dark:text-slate-200 lg:hidden"
        >
          <ArrowLeft aria-hidden className="h-4 w-4 rtl:rotate-180" />
          {t("backToList")}
        </button>
      )}
      {incident ? (
        // Keyed by incident: a half-written message, a selected unit or an open confirmation belongs to the incident
        // it was started on and must never carry over to the next one.
        <IncidentDetail key={incident.id} incident={incident} />
      ) : (
        <p className="flex flex-1 items-center justify-center p-6 text-center text-sm text-slate-500 dark:text-slate-400">
          {t(selectedIncidentId ? "noLongerInView" : "selectPrompt")}
        </p>
      )}
    </div>
  );
}
