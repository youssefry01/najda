"use client";

import { useMemo, useState } from "react";
import { useTranslations } from "next-intl";
import { Plus, RotateCcw, Search } from "lucide-react";
import { useDevices } from "@/hooks/devices/useDevices";
import { DEVICE_STATUSES, DEVICE_STATUS_BADGE, agoShort } from "@/lib/devices/format";
import DeviceFormModal from "./DeviceFormModal";
import DeviceDetailModal from "./DeviceDetailModal";
import DeviceSecretDialog, { type DeviceSecretInfo } from "./DeviceSecretDialog";
import type { Device, DeviceStatus } from "@/types/device";

function FilterChip({ active, onClick, children }: { active: boolean; onClick: () => void; children: React.ReactNode }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`shrink-0 px-3 py-1 rounded-full text-xs font-medium cursor-pointer transition-colors ${
        active ? "bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-900" : "bg-slate-100 text-slate-600 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
      }`}
    >
      {children}
    </button>
  );
}

/** A unit that is live but silent needs attention; a unit still being set up, or switched off, does not. */
function connection(device: Device): "online" | "offline" | "never" {
  if (!device.health) return "never";
  return device.health.online ? "online" : "offline";
}

export default function DevicesFeed() {
  const t = useTranslations("devices");
  const tCommon = useTranslations("common");
  const { data: devices, isLoading, isFetching, refetch } = useDevices();

  const [editing, setEditing] = useState<Device | "new" | null>(null);
  const [viewingId, setViewingId] = useState<number | null>(null);
  const [secret, setSecret] = useState<DeviceSecretInfo | null>(null);
  const [query, setQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState<DeviceStatus | "all">("all");

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return (devices ?? []).filter((d) => {
      if (statusFilter !== "all" && d.status !== statusFilter) return false;
      if (!q) return true;
      return [d.publicId, d.name, d.siteName, d.building, d.zone, d.responsibleUserName]
        .some((value) => (value ?? "").toLowerCase().includes(q));
    });
  }, [devices, query, statusFilter]);

  const offlineLive = (devices ?? []).filter((d) => d.status === "ACTIVE" && connection(d) === "offline").length;

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 md:px-8 py-6 sm:py-8 flex flex-col gap-6">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl sm:text-2xl font-semibold text-slate-900 dark:text-slate-100">{t("title")}</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-1">
            {devices?.length ?? 0} {t("subtitle")}
            {offlineLive > 0 && <span className="ms-2 font-medium text-red-600 dark:text-red-400">· {t("offlineCount", { count: offlineLive })}</span>}
          </p>
        </div>
        <div className="flex items-center gap-2">
          <button type="button" onClick={() => setEditing("new")} className="flex items-center gap-1.5 px-3.5 py-2 cursor-pointer bg-blue-600 text-white text-sm font-medium rounded-md hover:bg-blue-700 transition-colors shrink-0">
            <Plus className="w-4 h-4" /> {t("add")}
          </button>
          <button type="button" onClick={() => refetch()} disabled={isFetching} className="flex items-center gap-1.5 px-3.5 py-2 cursor-pointer border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-200 text-sm font-medium rounded-md hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-50">
            <RotateCcw className={`w-4 h-4 ${isFetching ? "animate-spin" : ""}`} /> {tCommon("refresh")}
          </button>
        </div>
      </div>

      <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl overflow-hidden">
        <div className="flex flex-col gap-3 p-4 border-b border-slate-200 dark:border-slate-800">
          <div className="relative">
            <Search className="absolute inset-s-3 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400" />
            <input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder={t("search")}
              className="w-full ps-9 pe-3 py-2 bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-md text-sm text-slate-900 dark:text-slate-100"
            />
          </div>
          <div className="flex items-center gap-2 overflow-x-auto pb-1">
            <FilterChip active={statusFilter === "all"} onClick={() => setStatusFilter("all")}>{t("allStatuses")}</FilterChip>
            {DEVICE_STATUSES.map((s) => (
              <FilterChip key={s} active={statusFilter === s} onClick={() => setStatusFilter(s)}>{t(`status.${s}`)}</FilterChip>
            ))}
          </div>
        </div>

        {isLoading ? (
          <p className="p-6 text-sm text-slate-500 dark:text-slate-400">{tCommon("loading")}</p>
        ) : !devices || devices.length === 0 ? (
          <p className="p-6 text-sm text-slate-500 dark:text-slate-400">{t("empty")}</p>
        ) : filtered.length === 0 ? (
          <p className="p-6 text-sm text-slate-500 dark:text-slate-400">{t("noMatch")}</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="card-table w-full text-sm">
              <thead>
                <tr className="border-b border-slate-200 dark:border-slate-800 text-xs uppercase tracking-wide text-slate-500 dark:text-slate-400">
                  <th className="px-4 py-3 text-start font-medium">{t("columns.device")}</th>
                  <th className="px-4 py-3 text-start font-medium">{t("columns.place")}</th>
                  <th className="px-4 py-3 text-start font-medium">{t("columns.responsible")}</th>
                  <th className="px-4 py-3 text-start font-medium">{t("columns.status")}</th>
                  <th className="px-4 py-3 text-start font-medium">{t("columns.connection")}</th>
                  <th className="px-4 py-3 text-start font-medium">{t("columns.battery")}</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((d) => {
                  const state = connection(d);
                  return (
                    <tr key={d.id} onClick={() => setViewingId(d.id)} className="border-b border-slate-100 dark:border-slate-800/60 hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors cursor-pointer">
                      <td className="px-4 py-3 font-medium text-slate-900 dark:text-slate-100">
                        {d.name}
                        <span className="block text-xs font-normal text-slate-500 dark:text-slate-400">{d.publicId}</span>
                      </td>
                      <td data-label={t("columns.place")} className="px-4 py-3 text-slate-600 dark:text-slate-300">{[d.siteName, d.building, d.zone].filter(Boolean).join(", ")}</td>
                      <td data-label={t("columns.responsible")} className="px-4 py-3 text-slate-600 dark:text-slate-300">{d.responsibleUserName}</td>
                      <td data-label={t("columns.status")} className="px-4 py-3">
                        <span className={`px-2 py-0.5 rounded-full text-xs font-medium ${DEVICE_STATUS_BADGE[d.status]}`}>{t(`status.${d.status}`)}</span>
                        {d.testMode && <span className="ms-1.5 px-2 py-0.5 rounded-full text-xs font-medium bg-sky-50 text-sky-700 dark:bg-sky-950/40 dark:text-sky-300">{t("testMode")}</span>}
                      </td>
                      <td data-label={t("columns.connection")} className="px-4 py-3 text-slate-600 dark:text-slate-300">
                        <span className="inline-flex items-center gap-1.5">
                          <span className={`h-2 w-2 rounded-full ${state === "online" ? "bg-emerald-500" : state === "offline" ? "bg-red-500" : "bg-slate-400"}`} />
                          {state === "never" ? t("neverSeen") : d.health ? `${state === "online" ? t("online") : t("offline")} · ${agoShort(d.health.lastSeenAt)}` : ""}
                        </span>
                        {d.health?.tamper && <span className="ms-2 text-xs font-medium text-red-600 dark:text-red-400">{t("tamperAlert")}</span>}
                      </td>
                      <td data-label={t("columns.battery")} className="px-4 py-3 text-slate-600 dark:text-slate-300">{d.health?.batteryPercent == null ? "—" : `${d.health.batteryPercent}%`}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {editing && (
        <DeviceFormModal
          device={editing === "new" ? null : editing}
          onClose={() => setEditing(null)}
          onRegistered={(response) => {
            setEditing(null);
            setSecret({
              title: t("secret.registeredTitle"),
              publicId: response.device.publicId,
              secret: response.secret,
              keyVersion: response.keyVersion,
              note: response.note,
            });
          }}
        />
      )}
      {viewingId !== null && (
        <DeviceDetailModal
          deviceId={viewingId}
          onClose={() => setViewingId(null)}
          onEdit={(device) => setEditing(device)}
          onSecret={setSecret}
        />
      )}
      {secret && <DeviceSecretDialog info={secret} onClose={() => setSecret(null)} />}
    </div>
  );
}