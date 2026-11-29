"use client";

import { useTranslations } from "next-intl";
import { Cpu } from "lucide-react";
import type { DeviceIncidentInfo } from "@/types/incident";

type ReadingText = ReturnType<typeof useTranslations<"deviceIncident">>;

function readingText(t: ReadingText, key: string, value: number | boolean | string): string {
  if (key === "tempC" && typeof value === "number") return `${t("temperature")}: ${value.toFixed(1)} °C`;
  if (key === "smoke") return `${t("smoke")}: ${String(value)}`;
  if (key === "flame") return `${t("flame")}: ${value === true ? t("flameDetected") : t("flameNone")}`;
  return `${key}: ${String(value)}`;
}

/**
 * Shown wherever dispatch reads an incident that hardware raised: which unit, how it was triggered, and what its
 * sensors read at that moment, so a kit alarm can be judged before units are sent. Renders nothing for a citizen report.
 */
export default function DeviceIncidentBadge({ device }: { device?: DeviceIncidentInfo | null }) {
  const t = useTranslations("deviceIncident");
  if (!device) return null;

  const readings = Object.entries(device.readings ?? {});

  return (
    <div className="flex items-start gap-2 rounded-lg border border-sky-300 dark:border-sky-800 bg-sky-50 dark:bg-sky-950/40 px-3 py-2">
      <Cpu className="mt-0.5 h-4 w-4 shrink-0 text-sky-700 dark:text-sky-300" />
      <div className="min-w-0">
        <p className="text-sm font-semibold text-sky-900 dark:text-sky-100">{t("badge")}</p>
        <p className="text-xs text-sky-800 dark:text-sky-200">{t("note")}</p>
        <dl className="mt-2 grid grid-cols-[auto_1fr] gap-x-3 gap-y-0.5 text-xs">
          <dt className="text-sky-700 dark:text-sky-300">{t("unit")}</dt>
          <dd className="font-medium text-sky-900 dark:text-sky-100 wrap-break-word">{device.label}</dd>
          <dt className="text-sky-700 dark:text-sky-300">{t("trigger")}</dt>
          <dd className="font-medium text-sky-900 dark:text-sky-100">{t(`triggerType.${device.triggerType}`)}</dd>
        </dl>
        <p className="mt-2 text-xs font-medium text-sky-700 dark:text-sky-300">{t("readings")}</p>
        {readings.length === 0 ? (
          <p className="text-xs italic text-sky-800 dark:text-sky-200">{t("noReadings")}</p>
        ) : (
          <ul className="mt-0.5 flex flex-col gap-0.5 text-xs text-sky-900 dark:text-sky-100">
            {readings.map(([key, value]) => (
              <li key={key}>{readingText(t, key, value)}</li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}

/** A small marker for lists: this incident came from a device, not from a person. */
export function DeviceChip({ device }: { device?: DeviceIncidentInfo | null }) {
  const t = useTranslations("deviceIncident");
  if (!device) return null;
  return (
    <span className="inline-flex items-center gap-1 rounded-full bg-sky-50 px-2 py-0.5 text-xs font-medium text-sky-700 dark:bg-sky-950/40 dark:text-sky-300">
      <Cpu className="h-3 w-3" />
      {t("chip")}
    </span>
  );
}