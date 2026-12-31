"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { PhoneIncoming } from "lucide-react";
import PhoneReportSheet from "./PhoneReportSheet";

interface NewPhoneReportButtonProps {
  /** The report just filed, or the open incident chosen instead. */
  onOpenIncident: (incidentId: number) => void;
}

/** Writes down an emergency for someone who phoned in. On the dispatch console and the admin incidents page. */
export default function NewPhoneReportButton({ onOpenIncident }: NewPhoneReportButtonProps) {
  const t = useTranslations("phoneReport");
  const [reporting, setReporting] = useState(false);

  return (
    <>
      <button
        type="button"
        onClick={() => setReporting(true)}
        className="inline-flex items-center justify-center gap-2 rounded-md bg-red-700 px-3.5 py-2 text-sm font-semibold text-white cursor-pointer hover:bg-red-800"
      >
        <PhoneIncoming aria-hidden className="h-4 w-4 shrink-0" />
        {t("title")}
      </button>
      {reporting && <PhoneReportSheet onClose={() => setReporting(false)} onOpenIncident={onOpenIncident} />}
    </>
  );
}
