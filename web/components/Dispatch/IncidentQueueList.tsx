"use client";

import { useMemo } from "react";
import { MapPin, PhoneIncoming, Search, UserCheck, UserRound } from "lucide-react";
import { useNow, useTranslations } from "next-intl";
import useAuth from "@/hooks/auth/useAuth";
import { useActiveIncidents } from "@/hooks/incidents/useActiveIncidents";
import { DeviceChip } from "@/components/Shared/DeviceIncidentBadge";
import { CATEGORY_BADGE, categoryLabel, incidentStatusLabel, PRIORITY_BADGE, PRIORITY_EDGE } from "@/lib/dispatch/format";
import { byUrgency, formatWait, isOverdue, isWaiting, waitedSeconds } from "@/lib/dispatch/urgency";
import { useReporterName } from "@/hooks/incidents/useReporterName";
import { useDispatchStore, type DispatchTab } from "@/store/dispatch-store";
import type { Incident } from "@/types/incident";

const TABS: DispatchTab[] = ["waiting", "mine", "all"];

/** Every open incident, most urgent first. The same list for every dispatcher, whoever handles what. */
export default function IncidentQueueList() {
  const t = useTranslations("incidentQueue");
  const tCommon = useTranslations("common");
  const { user } = useAuth();
  const { data: incidents, isLoading, isError } = useActiveIncidents();
  const reporterName = useReporterName();
  const { tab, setTab, searchQuery, setSearchQuery, selectedIncidentId, setSelectedIncidentId } = useDispatchStore();
  const now = useNow({ updateInterval: 1000 }).getTime();

  const lists = useMemo<Record<DispatchTab, Incident[]>>(() => {
    const all = (incidents ?? []).toSorted(byUrgency);
    return { waiting: all.filter(isWaiting), mine: all.filter((incident) => incident.owner?.id === user?.id), all };
  }, [incidents, user?.id]);

  const query = searchQuery.trim().toLowerCase();
  const shown = lists[tab].filter(
    (incident) =>
      !query ||
      [String(incident.id), reporterName(incident), incident.address ?? "", incident.category].some((text) => text.toLowerCase().includes(query)),
  );

  return (
    <div className="flex h-full flex-col border-e border-slate-200 dark:border-slate-800">
      <div className="flex flex-col gap-3 border-b border-slate-200 dark:border-slate-800 p-3">
        <div role="tablist" aria-label={t("label")} className="flex gap-1.5">
          {TABS.map((option) => (
            <button
              key={option}
              type="button"
              role="tab"
              aria-selected={tab === option}
              onClick={() => setTab(option)}
              className={`flex-1 rounded-md px-2 py-1.5 text-sm font-medium cursor-pointer transition-colors ${
                tab === option
                  ? "bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-900"
                  : "bg-slate-100 text-slate-600 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
              }`}
            >
              {t(option)} <span className="text-xs opacity-70">({lists[option].length})</span>
            </button>
          ))}
        </div>
        <div className="relative">
          <Search aria-hidden className="absolute inset-s-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
          <input
            type="search"
            aria-label={t("searchPlaceholder")}
            value={searchQuery}
            onChange={(event) => setSearchQuery(event.target.value)}
            placeholder={t("searchPlaceholder")}
            className="w-full rounded-md border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-800 py-1.5 ps-8 pe-2 text-sm text-slate-900 dark:text-slate-100"
          />
        </div>
      </div>

      <div className="flex-1 overflow-y-auto">
        {isLoading ? (
          <p className="p-4 text-sm text-slate-500 dark:text-slate-400">{tCommon("loading")}</p>
        ) : isError && !incidents ? (
          <p role="alert" className="p-4 text-sm font-medium text-red-600 dark:text-red-400">{t("loadError")}</p>
        ) : shown.length === 0 ? (
          <p className="p-4 text-sm text-slate-500 dark:text-slate-400">{t(query ? "noMatch" : `empty.${tab}`)}</p>
        ) : (
          <ul>
            {shown.map((incident) => (
              <li key={incident.id}>
                <IncidentRow
                  incident={incident}
                  reporter={reporterName(incident)}
                  isMine={incident.owner?.id === user?.id}
                  now={now}
                  selected={incident.id === selectedIncidentId}
                  onSelect={() => setSelectedIncidentId(incident.id)}
                />
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}

interface IncidentRowProps {
  incident: Incident;
  reporter: string;
  isMine: boolean;
  now: number;
  selected: boolean;
  onSelect: () => void;
}

function IncidentRow({ incident, reporter, isMine, now, selected, onSelect }: IncidentRowProps) {
  const t = useTranslations("incidentQueue");
  const tEnums = useTranslations("enums");
  const overdue = isOverdue(incident, now);
  const wait = formatWait(waitedSeconds(incident, now));
  const OwnerIcon = isMine ? UserCheck : UserRound;

  return (
    <button
      type="button"
      onClick={onSelect}
      aria-current={selected}
      className={`w-full border-b border-s-4 border-b-slate-100 dark:border-b-slate-800/60 p-3 text-start cursor-pointer transition-colors ${
        incident.aiPriority ? PRIORITY_EDGE[incident.aiPriority] : "border-s-slate-300 dark:border-s-slate-700"
      } ${selected ? "bg-blue-50 dark:bg-blue-950/30" : overdue ? "bg-red-50 dark:bg-red-950/20" : "hover:bg-slate-50 dark:hover:bg-slate-800/40"}`}
    >
      <span className="flex items-center justify-between gap-2">
        <span className="flex flex-wrap items-center gap-1.5">
          <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${CATEGORY_BADGE[incident.category]}`}>{categoryLabel(tEnums, incident.category)}</span>
          {incident.aiPriority && (
            <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${PRIORITY_BADGE[incident.aiPriority]}`}>{tEnums(`aiPriority.${incident.aiPriority}`)}</span>
          )}
          <DeviceChip device={incident.device} />
          {incident.phoneReport && <PhoneIncoming aria-label={t("phoneCall")} className="h-3.5 w-3.5 text-slate-500 dark:text-slate-400" />}
        </span>
        <span
          title={t("reportedAgo")}
          className={`font-mono text-xs tabular-nums ${overdue ? "font-bold text-red-700 dark:text-red-400 motion-safe:animate-pulse" : "text-slate-500 dark:text-slate-400"}`}
        >
          {wait}
        </span>
      </span>
      <span className="mt-1.5 block truncate text-sm font-medium text-slate-900 dark:text-slate-100">#{incident.id} · {reporter}</span>
      {incident.address && (
        <span className="mt-0.5 flex items-center gap-1 text-xs text-slate-500 dark:text-slate-400">
          <MapPin aria-hidden className="h-3 w-3 shrink-0" />
          <span className="truncate">{incident.address}</span>
        </span>
      )}
      <span className="mt-1 flex items-center justify-between gap-2 text-xs">
        <span className="text-slate-500 dark:text-slate-400">{incidentStatusLabel(tEnums, incident.status)}</span>
        {incident.owner ? (
          <span className="inline-flex min-w-0 items-center gap-1 text-slate-600 dark:text-slate-300">
            <OwnerIcon aria-hidden className="h-3.5 w-3.5 shrink-0" />
            <span className="truncate">{isMine ? t("you") : incident.owner.name}</span>
          </span>
        ) : (
          <span className="font-semibold text-red-700 dark:text-red-400">{t("unhandled")}</span>
        )}
      </span>
    </button>
  );
}
