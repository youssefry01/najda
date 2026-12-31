"use client";

import { useTranslations } from "next-intl";
import type { RouteMode } from "./TripRoute";

const MODES: RouteMode[] = ["driving", "straight"];

export default function RouteModeToggle({ mode, onChange }: { mode: RouteMode; onChange: (mode: RouteMode) => void }) {
  const t = useTranslations("missionRouteMap");
  return (
    <div className="flex bg-white dark:bg-slate-900 rounded-md shadow-md border border-slate-200 dark:border-slate-700 overflow-hidden text-xs font-medium">
      {MODES.map((option) => (
        <button
          key={option}
          type="button"
          aria-pressed={mode === option}
          onClick={() => onChange(option)}
          className={`px-2.5 py-1.5 cursor-pointer transition-colors ${mode === option ? "bg-blue-600 text-white" : "text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800"}`}
        >
          {t(option)}
        </button>
      ))}
    </div>
  );
}
