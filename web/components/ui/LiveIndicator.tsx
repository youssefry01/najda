"use client";

import { useTranslations } from "next-intl";
import { useLiveStatus } from "@/hooks/live/useLiveStatus";
import type { LiveStatus } from "@/lib/ws/hub";

const DOT: Record<LiveStatus, string> = {
  connecting: "bg-slate-400 animate-pulse",
  live: "bg-emerald-500",
  backup: "bg-amber-500",
};

/** Tells people who depend on this screen whether what they see is live or refreshed every few seconds. */
export default function LiveIndicator() {
  const t = useTranslations("liveStatus");
  const status = useLiveStatus();

  return (
    <span
      role="status"
      title={t(`${status}Hint`)}
      className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-600 dark:text-slate-300"
    >
      <span aria-hidden className={`h-2 w-2 rounded-full ${DOT[status]}`} />
      {t(status)}
    </span>
  );
}
