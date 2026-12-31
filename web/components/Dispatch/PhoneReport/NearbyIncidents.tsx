"use client";

import { useTranslations } from "next-intl";
import { TriangleAlert } from "lucide-react";
import { useNearbyIncidents } from "@/hooks/phone-reports/usePhoneReports";
import { useRelativeTime } from "@/hooks/shared/useRelativeTime";
import { categoryLabel } from "@/lib/dispatch/format";
import type { PickedPoint } from "./LocationPicker";

interface NearbyIncidentsProps {
  point: PickedPoint | null;
  /** The report being corrected is not its own duplicate. */
  excludeId?: number;
  onOpen: (incidentId: number) => void;
}

/** "This may already be reported": open incidents within a kilometre of the pin. */
export default function NearbyIncidents({ point, excludeId, onOpen }: NearbyIncidentsProps) {
  const t = useTranslations("phoneReport");
  const tEnums = useTranslations("enums");
  const relativeTime = useRelativeTime();
  const { data } = useNearbyIncidents(point);
  const nearby = (data ?? []).filter((incident) => incident.id !== excludeId);

  if (nearby.length === 0) return null;

  return (
    <section role="status" className="rounded-lg border border-amber-300 dark:border-amber-800 bg-amber-50 dark:bg-amber-950/30 p-3">
      <h3 className="flex items-center gap-2 text-sm font-semibold text-amber-900 dark:text-amber-100">
        <TriangleAlert aria-hidden className="h-4 w-4" />
        {t("nearbyTitle", { count: nearby.length })}
      </h3>
      <ul className="mt-2 flex flex-col gap-1.5">
        {nearby.map((incident) => (
          <li key={incident.id} className="flex items-start justify-between gap-3 text-sm text-amber-900 dark:text-amber-100">
            <span className="min-w-0">
              <span className="font-medium">#{incident.id} · {categoryLabel(tEnums, incident.category)} · {t("metersAway", { meters: incident.distanceMeters })}</span>
              {" · "}{relativeTime(incident.createdAt)}
              {incident.message && <span className="block truncate text-xs">{incident.message}</span>}
            </span>
            <button type="button" onClick={() => onOpen(incident.id)} className="shrink-0 text-xs font-semibold underline cursor-pointer">
              {t("openInstead")}
            </button>
          </li>
        ))}
      </ul>
    </section>
  );
}
