import type { IncidentCategory } from "@/types/incident";
import type { DeviceCapability, DeviceStatus } from "@/types/device";

export const DEVICE_STATUS_BADGE: Record<DeviceStatus, string> = {
  PROVISIONED: "bg-amber-50 text-amber-700 dark:bg-amber-950/40 dark:text-amber-300",
  ACTIVE: "bg-emerald-50 text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300",
  DISABLED: "bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300",
  RETIRED: "bg-slate-100 text-slate-400 dark:bg-slate-800 dark:text-slate-500",
};

export const DEVICE_STATUSES: DeviceStatus[] = ["PROVISIONED", "ACTIVE", "DISABLED", "RETIRED"];
export const DEVICE_CAPABILITIES: DeviceCapability[] = ["BUTTONS", "HEAT", "SMOKE", "FLAME", "PANEL", "TAMPER"];
export const DEVICE_CATEGORIES: IncidentCategory[] = ["MEDICAL", "FIRE", "POLICE"];

/** The config numbers an admin may override, with the unit each is shown in. Order is the order on screen. */
export const DEVICE_CONFIG_FIELDS = [
  { key: "holdMs", unit: "ms" },
  { key: "cancelHoldMs", unit: "ms" },
  { key: "cancelWindowSec", unit: "s" },
  { key: "heartbeatSec", unit: "s" },
  { key: "heatFixedC", unit: "°C" },
  { key: "heatRiseCPerMin", unit: "°C/min" },
  { key: "heatConfirmSec", unit: "s" },
  { key: "smokeFactor", unit: "×" },
  { key: "flameSamples", unit: "" },
  { key: "twoOfThreeWindowSec", unit: "s" },
  { key: "preAlarmSec", unit: "s" },
] as const;

export type DeviceConfigKey = (typeof DEVICE_CONFIG_FIELDS)[number]["key"];

/** "12 min", "3 h", "2 d": how long ago a unit was last heard from, for a quick read of the table. */
export function agoShort(iso: string, now: number = Date.now()): string {
  const seconds = Math.max(0, Math.round((now - new Date(iso).getTime()) / 1000));
  if (seconds < 60) return `${seconds} s`;
  const minutes = Math.round(seconds / 60);
  if (minutes < 60) return `${minutes} min`;
  const hours = Math.round(minutes / 60);
  if (hours < 48) return `${hours} h`;
  return `${Math.round(hours / 24)} d`;
}