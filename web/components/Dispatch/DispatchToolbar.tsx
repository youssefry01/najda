"use client";

import { useEffect, useState } from "react";
import { useTranslations } from "next-intl";
import { Bell, BellOff, PhoneIncoming, Users } from "lucide-react";
import LiveIndicator from "@/components/ui/LiveIndicator";
import { useDispatcherPresence } from "@/hooks/dispatch/useDispatcherPresence";
import { playAlarm, unlockAlarm } from "@/lib/dispatch/alarm";
import { useDispatchStore } from "@/store/dispatch-store";
import PhoneReportSheet from "./PhoneReport/PhoneReportSheet";

/** What is true for the whole console: is it live, who else is on duty, does it make sound. */
export default function DispatchToolbar() {
  const t = useTranslations("dispatchToolbar");
  const online = useDispatcherPresence();
  const { soundOn, setSoundOn, setSelectedIncidentId, setTab } = useDispatchStore();
  const [reporting, setReporting] = useState(false);

  // Browsers stay silent until the first click anywhere on the page.
  useEffect(() => {
    window.addEventListener("pointerdown", unlockAlarm, { once: true });
    return () => window.removeEventListener("pointerdown", unlockAlarm);
  }, []);

  function toggleSound() {
    unlockAlarm();
    setSoundOn(!soundOn);
    if (!soundOn) playAlarm("new"); // so it is clear what to listen for
  }

  /** The report just filed, or the open incident chosen instead: show it, in a list that contains it. */
  function openIncident(id: number) {
    setTab("all");
    setSelectedIncidentId(id);
  }

  const SoundIcon = soundOn ? Bell : BellOff;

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
      <button
        type="button"
        onClick={toggleSound}
        aria-pressed={soundOn}
        className="inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-xs font-medium cursor-pointer text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
      >
        <SoundIcon aria-hidden className="h-4 w-4" />
        {t(soundOn ? "soundOn" : "soundOff")}
      </button>
      <button
        type="button"
        onClick={() => setReporting(true)}
        className="ms-auto inline-flex items-center gap-2 rounded-md bg-red-700 px-3.5 py-2 text-sm font-semibold text-white cursor-pointer hover:bg-red-800"
      >
        <PhoneIncoming aria-hidden className="h-4 w-4" />
        {t("newPhoneReport")}
      </button>
      {reporting && <PhoneReportSheet onClose={() => setReporting(false)} onOpenIncident={openIncident} />}
    </div>
  );
}
