"use client";

import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Pencil, X } from "lucide-react";
import { useDevice } from "@/hooks/devices/useDevice";
import { useDeviceAction } from "@/hooks/devices/useDeviceAction";
import { useRotateDeviceKey } from "@/hooks/devices/useRotateDeviceKey";
import { useSetDeviceTestMode } from "@/hooks/devices/useSetDeviceTestMode";
import ConfirmDialog from "@/components/ui/ConfirmDialog";
import { categoryLabel } from "@/lib/dispatch/format";
import { DEVICE_CONFIG_FIELDS, DEVICE_STATUS_BADGE, agoShort, type DeviceConfigKey } from "@/lib/devices/format";
import type { DeviceSecretInfo } from "./DeviceSecretDialog";
import type { Device, DeviceAction } from "@/types/device";

type Confirming = DeviceAction | "rotate" | null;

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="min-w-0">
      <p className="text-xs font-medium uppercase tracking-wide text-slate-400 dark:text-slate-500">{label}</p>
      <div className="mt-0.5 text-sm text-slate-900 dark:text-slate-100 wrap-break-word">{children}</div>
    </div>
  );
}

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <section className="flex flex-col gap-2">
      <h4 className="text-xs font-medium uppercase tracking-wide text-slate-400 dark:text-slate-500">{title}</h4>
      {children}
    </section>
  );
}

export default function DeviceDetailModal({
  deviceId,
  onClose,
  onEdit,
  onSecret,
}: {
  deviceId: number;
  onClose: () => void;
  onEdit: (device: Device) => void;
  onSecret: (info: DeviceSecretInfo) => void;
}) {
  const t = useTranslations("devices.detail");
  const tDevices = useTranslations("devices");
  const tEnums = useTranslations("enums");
  const tCommon = useTranslations("common");
  const locale = useLocale();

  const { data, isLoading } = useDevice(deviceId);
  const action = useDeviceAction();
  const rotate = useRotateDeviceKey();
  const testMode = useSetDeviceTestMode();

  const [confirming, setConfirming] = useState<Confirming>(null);
  const [reason, setReason] = useState("");

  const device = data?.device;
  const error = [action, rotate, testMode].find((m) => m.isError)?.error;

  function runAction(kind: DeviceAction) {
    if (!device) return;
    action.mutate({ deviceId: device.id, action: kind, reason }, { onSettled: () => setConfirming(null) });
  }

  function runRotate() {
    if (!device) return;
    rotate.mutate(device.id, {
      onSuccess: (result) => {
        onSecret({
          title: t("rotatedTitle"),
          publicId: device.publicId,
          secret: result.secret,
          keyVersion: result.keyVersion,
          note: result.note,
          detail: t("previousValidUntil", { time: new Date(result.previousKeyValidUntil).toLocaleString(locale) }),
        });
      },
      onSettled: () => setConfirming(null),
    });
  }

  const fmt = (iso: string) => new Date(iso).toLocaleString(locale);
  const place = device ? [device.siteName, device.building, device.floorLabel, device.zone].filter(Boolean).join(", ") : "";
  const live = device?.status === "ACTIVE" || device?.status === "PROVISIONED";

  return (
    <div className="fixed inset-0 z-60 flex items-end sm:items-center justify-center bg-black/40 p-0 sm:p-4" onClick={onClose}>
      <div onClick={(e) => e.stopPropagation()} className="w-full sm:max-w-3xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-t-2xl sm:rounded-xl shadow-xl max-h-[90vh] overflow-y-auto">
        <div className="flex items-start justify-between gap-3 px-5 py-4 border-b border-slate-200 dark:border-slate-800 sticky top-0 bg-white dark:bg-slate-900 z-10">
          <div className="min-w-0">
            <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100 truncate">{device ? device.name : t("loading")}</h3>
            {device && (
              <div className="mt-1 flex flex-wrap items-center gap-2">
                <code className="text-xs text-slate-500 dark:text-slate-400">{device.publicId}</code>
                <span className={`px-2 py-0.5 rounded-full text-xs font-medium ${DEVICE_STATUS_BADGE[device.status]}`}>{tDevices(`status.${device.status}`)}</span>
                {device.testMode && <span className="px-2 py-0.5 rounded-full text-xs font-medium bg-sky-50 text-sky-700 dark:bg-sky-950/40 dark:text-sky-300">{tDevices("testMode")}</span>}
              </div>
            )}
          </div>
          <button type="button" onClick={onClose} aria-label={tCommon("cancel")} className="p-1.5 rounded-md cursor-pointer text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors">
            <X className="w-4 h-4" />
          </button>
        </div>

        {isLoading || !device || !data ? (
          <p className="p-6 text-sm text-slate-500 dark:text-slate-400">{tCommon("loading")}</p>
        ) : (
          <div className="p-5 flex flex-col gap-6">
            <div className="flex flex-wrap gap-2">
              <button type="button" onClick={() => onEdit(device)} disabled={device.status === "RETIRED"} className="flex items-center gap-1.5 px-3 py-1.5 text-sm cursor-pointer border border-slate-300 dark:border-slate-700 rounded-md text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-40 disabled:cursor-not-allowed">
                <Pencil className="h-3.5 w-3.5" /> {tCommon("edit")}
              </button>
              {device.status === "PROVISIONED" && (
                <button type="button" onClick={() => runAction("activate")} disabled={action.isPending} className="px-3 py-1.5 text-sm cursor-pointer bg-emerald-600 text-white rounded-md hover:bg-emerald-700 disabled:opacity-50">
                  {t("activate")}
                </button>
              )}
              {live && (
                <button
                  type="button"
                  onClick={() => testMode.mutate({ deviceId: device.id, enabled: !device.testMode })}
                  disabled={testMode.isPending}
                  className="px-3 py-1.5 text-sm cursor-pointer border border-slate-300 dark:border-slate-700 rounded-md text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-50"
                >
                  {device.testMode ? t("testModeOff") : t("testModeOn")}
                </button>
              )}
              {device.status !== "RETIRED" && (
                <button type="button" onClick={() => setConfirming("rotate")} className="px-3 py-1.5 text-sm cursor-pointer border border-slate-300 dark:border-slate-700 rounded-md text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800">
                  {t("rotateKey")}
                </button>
              )}
              {device.status === "DISABLED" && (
                <button type="button" onClick={() => setConfirming("enable")} className="px-3 py-1.5 text-sm cursor-pointer border border-slate-300 dark:border-slate-700 rounded-md text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800">
                  {t("enable")}
                </button>
              )}
              {live && (
                <button type="button" onClick={() => setConfirming("disable")} className="px-3 py-1.5 text-sm cursor-pointer border border-orange-300 dark:border-orange-800 rounded-md text-orange-700 dark:text-orange-300 hover:bg-orange-50 dark:hover:bg-orange-950/30">
                  {t("disable")}
                </button>
              )}
              {device.status !== "RETIRED" && (
                <button type="button" onClick={() => setConfirming("retire")} className="px-3 py-1.5 text-sm cursor-pointer border border-red-300 dark:border-red-900 rounded-md text-red-700 dark:text-red-300 hover:bg-red-50 dark:hover:bg-red-950/30">
                  {t("retire")}
                </button>
              )}
            </div>

            {device.status === "PROVISIONED" && <p className="text-sm text-amber-800 dark:text-amber-200 bg-amber-50 dark:bg-amber-950/30 border border-amber-200 dark:border-amber-900 rounded-md px-3 py-2">{t("provisionedHint")}</p>}
            {device.disabledAt && <p className="text-sm text-slate-600 dark:text-slate-300">{t("disabledOn", { time: fmt(device.disabledAt) })}{device.disabledReason ? ` — ${device.disabledReason}` : ""}</p>}
            {error && <p role="alert" className="text-sm text-red-600 dark:text-red-400">{error instanceof Error ? error.message : t("actionFailed")}</p>}

            <Section title={t("about")}>
              <div className="grid gap-3 sm:grid-cols-2">
                <Field label={t("place")}>{place}</Field>
                <Field label={t("coordinates")}>{device.latitude.toFixed(6)}, {device.longitude.toFixed(6)}</Field>
                {device.address && <Field label={t("address")}>{device.address}</Field>}
                <Field label={t("responsible")}>{device.responsibleUserName}</Field>
                <Field label={t("allowed")}>{device.allowedCategories.map((c) => categoryLabel(tEnums, c)).join(", ")}</Field>
                <Field label={t("silent")}>{device.silentCategories.length ? device.silentCategories.map((c) => categoryLabel(tEnums, c)).join(", ") : "—"}</Field>
                <Field label={t("capabilities")}>{device.capabilities.length ? device.capabilities.map((c) => tDevices(`capability.${c}`)).join(", ") : "—"}</Field>
                <Field label={t("keyVersion")}>{device.keyVersion}</Field>
                <Field label={t("falseAlarms")}>{device.falseAlarmsLast30Days}</Field>
                <Field label={t("created")}>{fmt(device.createdAt)}</Field>
              </div>
              {Object.keys(device.inputLabels).length > 0 && (
                <Field label={t("inputs")}>
                  {Object.entries(device.inputLabels).map(([input, label]) => `${input}: ${label}`).join(" · ")}
                </Field>
              )}
            </Section>

            <Section title={t("health")}>
              {!device.health ? (
                <p className="text-sm text-slate-500 dark:text-slate-400">{t("neverReported")}</p>
              ) : (
                <div className="grid gap-3 sm:grid-cols-3">
                  <Field label={t("connection")}>
                    <span className="inline-flex items-center gap-1.5">
                      <span className={`h-2 w-2 rounded-full ${device.health.online ? "bg-emerald-500" : "bg-red-500"}`} />
                      {device.health.online ? tDevices("online") : tDevices("offline")} · {tDevices("lastSeen", { time: agoShort(device.health.lastSeenAt) })}
                    </span>
                  </Field>
                  <Field label={t("battery")}>{device.health.batteryPercent === null ? "—" : `${device.health.batteryPercent}%`}</Field>
                  <Field label={t("signal")}>{device.health.rssi === null ? "—" : `${device.health.rssi} dBm`}</Field>
                  <Field label={t("firmware")}>{device.health.firmwareVersion ?? "—"}</Field>
                  <Field label={t("tamper")}>{device.health.tamper ? t("tamperOpen") : t("tamperClosed")}</Field>
                  <Field label={t("faults")}>{device.health.faults.length ? device.health.faults.join(", ") : t("noFaults")}</Field>
                  <Field label={t("queued")}>{device.health.queueDepth ?? "—"}</Field>
                  <Field label={t("configRunning")}>{device.health.configVersion ?? "—"} / {device.config.configVersion}</Field>
                  <Field label={t("readings")}>
                    {Object.keys(device.health.readings).length
                      ? Object.entries(device.health.readings).map(([k, v]) => `${k}: ${String(v)}`).join(" · ")
                      : "—"}
                  </Field>
                </div>
              )}
            </Section>

            <Section title={t("config")}>
              <div className="grid gap-x-6 gap-y-1 sm:grid-cols-2 text-sm">
                {DEVICE_CONFIG_FIELDS.map(({ key, unit }) => {
                  const overridden = key in device.configOverrides;
                  return (
                    <div key={key} className="flex justify-between gap-3 border-b border-slate-100 dark:border-slate-800/60 py-1">
                      <span className="text-slate-600 dark:text-slate-300">{tDevices(`config.${key}`)}</span>
                      <span className={overridden ? "font-semibold text-blue-700 dark:text-blue-300" : "text-slate-900 dark:text-slate-100"}>
                        {String(device.config[key as DeviceConfigKey])} {unit}
                        {overridden && <span className="ms-1 text-xs font-normal">({t("overridden")})</span>}
                      </span>
                    </div>
                  );
                })}
              </div>
            </Section>

            <Section title={t("events")}>
              {data.recentEvents.length === 0 ? (
                <p className="text-sm text-slate-500 dark:text-slate-400">{t("noEvents")}</p>
              ) : (
                <div className="overflow-x-auto">
                  <table className="card-table w-full text-xs">
                    <thead>
                      <tr className="text-start uppercase tracking-wide text-slate-400 dark:text-slate-500">
                        <th className="py-2 pe-3 text-start font-medium">{t("time")}</th>
                        <th className="py-2 pe-3 text-start font-medium">{t("type")}</th>
                        <th className="py-2 pe-3 text-start font-medium">{t("outcome")}</th>
                        <th className="py-2 text-start font-medium">{t("incident")}</th>
                      </tr>
                    </thead>
                    <tbody>
                      {data.recentEvents.map((event) => (
                        <tr key={event.eventId} className="border-t border-slate-100 dark:border-slate-800/60 text-slate-700 dark:text-slate-300 align-top">
                          <td className="py-1.5 pe-3 whitespace-nowrap">{fmt(event.receivedAt)}</td>
                          <td data-label={t("type")} className="py-1.5 pe-3">
                            {tDevices(`event.type.${event.type}`)}
                            {event.category && <span className="text-slate-400"> · {categoryLabel(tEnums, event.category)}</span>}
                          </td>
                          <td data-label={t("outcome")} className="py-1.5 pe-3">
                            {tDevices(`event.outcome.${event.outcome}`)}
                            {event.detail && <span className="block text-slate-400">{event.detail}</span>}
                          </td>
                          <td data-label={t("incident")} className="py-1.5">{event.incidentId ? `#${event.incidentId}` : "—"}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Section>
          </div>
        )}
      </div>

      {confirming === "disable" && device && (
        <div className="fixed inset-0 z-70 flex items-end sm:items-center justify-center bg-black/40 p-0 sm:p-4" onClick={(e) => { e.stopPropagation(); setConfirming(null); }}>
          <div onClick={(e) => e.stopPropagation()} className="w-full sm:max-w-sm bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-t-2xl sm:rounded-xl shadow-xl p-5 flex flex-col gap-3">
            <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">{t("disableTitle")}</h3>
            <p className="text-sm text-slate-500 dark:text-slate-400">{t("disableDescription")}</p>
            <input value={reason} onChange={(e) => setReason(e.target.value)} maxLength={255} placeholder={t("reasonPlaceholder")} className="px-3 py-2 bg-white dark:bg-slate-800 border border-slate-300 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-md text-sm" />
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setConfirming(null)} className="px-3 py-1.5 text-sm cursor-pointer text-slate-600 dark:text-slate-300">{tCommon("cancel")}</button>
              <button type="button" onClick={() => runAction("disable")} disabled={action.isPending} className="px-3 py-1.5 text-sm cursor-pointer bg-orange-600 text-white rounded-md hover:bg-orange-700 disabled:opacity-50">{t("disable")}</button>
            </div>
          </div>
        </div>
      )}
      {confirming === "enable" && <ConfirmDialog title={t("enableTitle")} description={t("enableDescription")} confirmLabel={t("enable")} onConfirm={() => runAction("enable")} onCancel={() => setConfirming(null)} />}
      {confirming === "retire" && <ConfirmDialog tone="danger" title={t("retireTitle")} description={t("retireDescription")} confirmLabel={t("retire")} onConfirm={() => runAction("retire")} onCancel={() => setConfirming(null)} />}
      {confirming === "rotate" && <ConfirmDialog title={t("rotateTitle")} description={t("rotateDescription")} confirmLabel={t("rotateKey")} onConfirm={runRotate} onCancel={() => setConfirming(null)} />}
    </div>
  );
}