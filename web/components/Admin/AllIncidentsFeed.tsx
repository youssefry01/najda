"use client";

import { useRelativeTime } from "@/hooks/shared/useRelativeTime";
import { useReporterName } from "@/hooks/incidents/useReporterName";
import { useMemo, useState } from "react";
import { Search } from "lucide-react";
import { useTranslations } from "next-intl";
import { useAllIncidents } from "@/hooks/incidents/useAllIncidents";
import { CATEGORY_BADGE, categoryLabel, incidentStatusLabel } from "@/lib/dispatch/format";
import BackToListButton from "@/components/ui/BackToListButton";
import IncidentDetail from "@/components/Dispatch/IncidentDetail";
import NewPhoneReportButton from "@/components/Dispatch/PhoneReport/NewPhoneReportButton";
import { useDispatcherPresence } from "@/hooks/dispatch/useDispatcherPresence";
import { DeviceChip } from "@/components/Shared/DeviceIncidentBadge";
import FlaggedCallersPanel from "./FlaggedCallersPanel";
import type { IncidentStatus } from "@/types/incident";

const ALL_STATUSES: IncidentStatus[] = ["NEW", "AI_PROCESSED", "DISPATCHER_REVIEW", "ASSIGNED", "IN_PROGRESS", "RESOLVED", "CANCELLED"];

export default function AllIncidentsFeed() {
  const relativeTime = useRelativeTime();
  const reporterName = useReporterName();
  const tEnums = useTranslations("enums");
  const tCommon = useTranslations("common");
  const tDetail = useTranslations("incidentDetail");
  const t = useTranslations("allIncidents");
  const { data: incidents, isLoading } = useAllIncidents();
  const [searchQuery, setSearchQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState<IncidentStatus | "all">("all");
  const [selectedId, setSelectedId] = useState<number | null>(null);
  // Looked up on every refresh, so the open incident is never an old copy.
  const selected = incidents?.find((incident) => incident.id === selectedId);
  useDispatcherPresence(); // an admin can handle incidents from here too

  const filtered = useMemo(() => {
    if (!incidents) return [];
    const q = searchQuery.trim().toLowerCase();
    return incidents.filter((i) => {
      const matchesStatus = statusFilter === "all" || i.status === statusFilter;
      const matchesQuery = !q || reporterName(i).toLowerCase().includes(q) || String(i.id).includes(q);
      return matchesStatus && matchesQuery;
    });
  }, [incidents, searchQuery, statusFilter, reporterName]);

  /** Shows the incident in a list that contains it. */
  function openIncident(id: number) {
    setSearchQuery("");
    setStatusFilter("all");
    setSelectedId(id);
  }

  return (
    <div className="flex h-[calc(100dvh-8rem)]">
      {/* On a small screen the list and the incident take turns. */}
      <div className={`${selected ? "hidden lg:flex" : "flex"} w-full lg:w-96 border-e border-slate-200 dark:border-slate-800 flex-col overflow-y-auto shrink-0`}>
        <div className="flex flex-col p-3 border-b border-slate-200 dark:border-slate-800">
          <NewPhoneReportButton onOpenIncident={openIncident} />
        </div>

        <FlaggedCallersPanel />

        <div className="p-3 border-b border-slate-200 dark:border-slate-800 flex flex-col gap-2">
          <div className="relative">
            <Search className="absolute inset-s-2.5 top-1/2 -translate-y-1/2 w-3.5 h-3.5 text-slate-400" />
            <input
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder={t("searchPlaceholder")}
              className="w-full ps-8 pe-2 py-1.5 text-sm bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-md text-slate-900 dark:text-slate-100"
            />
          </div>
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as IncidentStatus | "all")}
            className="px-2 py-1.5 text-sm cursor-pointer bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-md text-slate-900 dark:text-slate-100"
          >
            <option value="all">{t("allStatuses")}</option>
            {ALL_STATUSES.map((s) => (
              <option key={s} value={s}>{incidentStatusLabel(tEnums, s)}</option>
            ))}
          </select>
        </div>

        <div className="flex-1 overflow-y-auto">
          {isLoading ? (
            <p className="p-4 text-sm text-slate-500 dark:text-slate-400">{tCommon("loading")}</p>
          ) : filtered.length === 0 ? (
            <p className="p-4 text-sm text-slate-500 dark:text-slate-400">{t("noMatch")}</p>
          ) : (
            filtered.map((incident) => (
              <button
                key={incident.id}
                type="button"
                onClick={() => setSelectedId(incident.id)}
                className={`w-full text-start p-3 border-b cursor-pointer border-slate-100 dark:border-slate-800/60 transition-colors ${selectedId === incident.id ? "bg-blue-50 dark:bg-blue-950/30" : "hover:bg-slate-50 dark:hover:bg-slate-800/40"}`}
              >
                <div className="flex items-center justify-between gap-2">
                  <span className={`px-2 py-0.5 rounded-full text-xs font-medium ${CATEGORY_BADGE[incident.category]}`}>{categoryLabel(tEnums, incident.category)}</span>
                  <span className="text-xs text-slate-400 dark:text-slate-500">{relativeTime(incident.createdAt)}</span>
                </div>
                <p className="mt-1.5 text-sm font-medium text-slate-900 dark:text-slate-100">
                  #{incident.id} — {reporterName(incident)}{" "}
                  <DeviceChip device={incident.device} />
                </p>
                <span className="text-xs text-slate-500 dark:text-slate-400">{incidentStatusLabel(tEnums, incident.status)}</span>
              </button>
            ))
          )}
        </div>
      </div>

      {selected ? (
        <div className="flex min-w-0 flex-1 flex-col">
          <BackToListButton label={tDetail("backToList")} onClick={() => setSelectedId(null)} />
          <IncidentDetail key={selected.id} incident={selected} onDeleted={() => setSelectedId(null)} />
        </div>
      ) : (
        <div className="hidden flex-1 lg:flex items-center justify-center text-sm text-slate-400 dark:text-slate-500">{t("selectPrompt")}</div>
      )}
    </div>
  );
}