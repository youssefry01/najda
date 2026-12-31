"use client";

import { useTranslations } from "next-intl";
import { useActiveIncidents } from "@/hooks/incidents/useActiveIncidents";
import BackToListButton from "@/components/ui/BackToListButton";
import { useDispatchStore } from "@/store/dispatch-store";
import IncidentDetail from "./IncidentDetail";

export default function IncidentDetailPanel() {
  const t = useTranslations("incidentDetail");
  const { selectedIncidentId, setSelectedIncidentId } = useDispatchStore();
  const { data: incidents } = useActiveIncidents();
  const incident = incidents?.find((candidate) => candidate.id === selectedIncidentId);

  return (
    <div className="flex min-w-0 flex-1 flex-col">
      {selectedIncidentId && <BackToListButton label={t("backToList")} onClick={() => setSelectedIncidentId(null)} />}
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
