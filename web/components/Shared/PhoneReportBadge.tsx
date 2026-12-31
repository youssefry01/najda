"use client";

import { useTranslations } from "next-intl";
import { PhoneIncoming } from "lucide-react";
import type { Incident } from "@/types/incident";

/** Tells a crew that the caller is not in the app: nobody answers in the chat and there is no medical profile. */
export default function PhoneReportBadge({ phoneReport }: Pick<Incident, "phoneReport">) {
  const t = useTranslations("phoneReportBadge");
  if (!phoneReport) return null;

  return (
    <div className="flex items-start gap-2 rounded-lg border border-sky-300 dark:border-sky-800 bg-sky-50 dark:bg-sky-950/40 px-3 py-2">
      <PhoneIncoming aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-sky-700 dark:text-sky-300" />
      <div>
        <p className="text-sm font-semibold text-sky-900 dark:text-sky-100">{t("title", { name: phoneReport.takenBy })}</p>
        <p className="text-xs text-sky-800 dark:text-sky-200">{t("note")}</p>
      </div>
    </div>
  );
}
