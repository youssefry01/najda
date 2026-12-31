"use client";

import { useTranslations } from "next-intl";
import { Users } from "lucide-react";
import LiveIndicator from "@/components/ui/LiveIndicator";
import { useDispatcherPresence } from "@/hooks/dispatch/useDispatcherPresence";
import { useDispatchStore } from "@/store/dispatch-store";
import NewPhoneReportButton from "./PhoneReport/NewPhoneReportButton";

/** What is true for the whole console: is it live, and who else is on duty. */
export default function DispatchToolbar() {
  const t = useTranslations("dispatchToolbar");
  const online = useDispatcherPresence();
  const { setSelectedIncidentId, setTab } = useDispatchStore();

  /** Shows the incident in a list that contains it. */
  function openIncident(id: number) {
    setTab("all");
    setSelectedIncidentId(id);
  }

  return (
    <div className="flex items-center gap-x-4 gap-y-2 flex-wrap border-b border-slate-200 dark:border-slate-800 px-3 py-2">
      <LiveIndicator />
      <span
        title={online.map((dispatcher) => dispatcher.name).join(", ")}
        className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-600 dark:text-slate-300"
      >
        <Users aria-hidden className="h-4 w-4" />
        {t("online", { count: online.length })}
      </span>
      <div className="ms-auto">
        <NewPhoneReportButton onOpenIncident={openIncident} />
      </div>
    </div>
  );
}
