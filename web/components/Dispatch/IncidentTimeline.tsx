"use client";

import { useFormatter, useTranslations } from "next-intl";
import { useIncidentTimeline } from "@/hooks/dispatch/useIncidentTimeline";
import type { IncidentEvent } from "@/types/incident";

/** Everything that happened to an incident, newest first, with who did it and when. It cannot be edited by anyone. */
export default function IncidentTimeline({ incidentId }: { incidentId: number }) {
  const t = useTranslations("timeline");
  const format = useFormatter();
  const describe = useEventText();
  const { data: events, isError } = useIncidentTimeline(incidentId);

  if (isError) return <p className="text-sm text-red-600 dark:text-red-400">{t("error")}</p>;
  if (!events) return <p className="text-sm text-slate-500 dark:text-slate-400">{t("loading")}</p>;
  if (events.length === 0) return <p className="text-sm text-slate-500 dark:text-slate-400">{t("empty")}</p>;

  return (
    <ol className="flex flex-col gap-3 border-s border-slate-200 dark:border-slate-700 ps-4">
      {events.toReversed().map((event) => (
        <li key={event.id} className="relative text-sm">
          <span aria-hidden className="absolute -inset-s-[1.3rem] top-1.5 h-2 w-2 rounded-full bg-slate-400 dark:bg-slate-500" />
          <p className="text-slate-900 dark:text-slate-100">{describe(event)}</p>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            <time dateTime={event.at}>{format.dateTime(new Date(event.at), { dateStyle: "short", timeStyle: "medium" })}</time>
            {" · "}{event.actor ?? t("system")}
          </p>
        </li>
      ))}
    </ol>
  );
}

function useEventText() {
  const t = useTranslations("timeline");
  const tEnums = useTranslations("enums");

  return ({ type, details }: IncidentEvent): string => {
    switch (type) {
      case "REPORTED":
        return t(`reported.${details.source as "CITIZEN_APP" | "SENSOR_DEVICE" | "PHONE_CALL"}`);
      case "CANCELLED":
        return t("events.CANCELLED", { reason: tEnums(`cancellationCategory.${details.reason}`) });
      case "MARKED_FALSE_REPORT":
        return t("events.MARKED_FALSE_REPORT", { reason: tEnums(`falseReportType.${details.reason}`) });
      default:
        return t(`events.${type}`, details);
    }
  };
}
