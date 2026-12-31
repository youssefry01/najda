"use client";

import { useRelativeTime } from "@/hooks/shared/useRelativeTime";
import { useEffect, useState } from "react";
import { useTranslations } from "next-intl";
import { RotateCw, Sparkles, TriangleAlert, X } from "lucide-react";
import { useRetryAiPriority } from "@/hooks/incidents/useRetryAiPriority";
import { PRIORITY_BADGE } from "@/lib/dispatch/format";
import type { AiTriage, Incident, TriageLevel } from "@/types/incident";
import type { UnitType } from "@/types/unit";

const LEVEL_BADGE: Record<TriageLevel, string> = {
  ...PRIORITY_BADGE,
  NONE: "bg-slate-100 text-slate-500 dark:bg-slate-800 dark:text-slate-400",
};

/** The detailed model normally answers about 2 minutes after the quick priority; past that, stop promising it. */
const PENDING_WINDOW_MS = 10 * 60 * 1000;

function LevelBadge({ level, label }: { level: TriageLevel; label: string }) {
  return <span className={`px-2 py-0.5 rounded-full text-xs font-medium ${LEVEL_BADGE[level] ?? LEVEL_BADGE.NONE}`}>{label}</span>;
}

/** True while the detailed triage is still expected for this incident (open, recent, quick priority already in). */
function useTriagePending(incident: Incident): boolean {
  const [openedAt] = useState(() => Date.now());   // when this view opened: the hint needn't tick live
  const open = incident.status !== "RESOLVED" && incident.status !== "CANCELLED";
  const recent = openedAt - new Date(incident.createdAt).getTime() < PENDING_WINDOW_MS;
  return !incident.aiTriage && open && recent && !!incident.aiPriority;
}

/** The unit types the triage says are worth sending, as small chips. Renders nothing without a recommendation. */
export function RecommendedUnitChips({ types, onPick, active }: {
  types: UnitType[];
  onPick?: (type: UnitType) => void;
  active?: UnitType | "all";
}) {
  const tEnums = useTranslations("enums");
  if (types.length === 0) return null;
  return (
    <div className="flex gap-1.5 flex-wrap">
      {types.map((type) =>
        onPick ? (
          <button
            key={type}
            type="button"
            onClick={() => onPick(type)}
            className={`px-2 py-0.5 rounded-md text-xs font-medium cursor-pointer transition-colors ${
              active === type ? "bg-violet-700 text-white" : "bg-violet-600 text-white hover:bg-violet-700"
            }`}
          >
            {tEnums(`unitType.${type}`)}
          </button>
        ) : (
          <span key={type} className="px-2 py-0.5 rounded-md text-xs font-medium bg-violet-600 text-white">
            {tEnums(`unitType.${type}`)}
          </span>
        ),
      )}
    </div>
  );
}

/** Everything the emergency model said about one incident. */
export function AiTriageDetails({ triage }: { triage: AiTriage }) {
  const relativeTime = useRelativeTime();
  const t = useTranslations("aiTriage");
  return (
    <div className="flex flex-col gap-4">
      <div className="flex items-center gap-2 text-sm text-slate-600 dark:text-slate-300">
        {t("overall")}
        <LevelBadge level={triage.overallLevel} label={t(`levels.${triage.overallLevel}`)} />
      </div>

      <div>
        <p className="text-xs font-medium uppercase tracking-wide text-slate-400 dark:text-slate-500 mb-1.5">{t("send")}</p>
        {triage.recommendedUnitTypes.length > 0 ? (
          <RecommendedUnitChips types={triage.recommendedUnitTypes} />
        ) : (
          <p className="text-xs text-slate-500 dark:text-slate-400">{t("noUnits")}</p>
        )}
      </div>

      <ul className="flex flex-col gap-3">
        {triage.services.map((s) => {
          const quotes = Object.values(s.evidence ?? {}).filter(Boolean);
          return (
            <li key={s.service} className="flex flex-col gap-1">
              <div className="flex items-center gap-2">
                <span className="text-sm font-medium text-slate-800 dark:text-slate-100 w-24">{t(`services.${s.service}`)}</span>
                <LevelBadge level={s.level} label={t(`levels.${s.level}`)} />
              </div>
              {s.recommendation && <p className="text-xs text-slate-700 dark:text-slate-300">{s.recommendation}</p>}
              {quotes.length > 0 && (
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  {t("evidence")}: {quotes.map((q) => `“${q}”`).join(" · ")}
                </p>
              )}
            </li>
          );
        })}
      </ul>

      {triage.questionsToAsk.length > 0 && (
        <div>
          <p className="text-xs font-medium uppercase tracking-wide text-slate-400 dark:text-slate-500 mb-1">{t("questions")}</p>
          <ul className="list-disc ps-5 text-sm text-slate-800 dark:text-slate-200 flex flex-col gap-0.5">
            {triage.questionsToAsk.map((q) => <li key={q}>{q}</li>)}
          </ul>
        </div>
      )}

      {triage.needsHumanReview && (
        <div className="flex items-start gap-1.5 text-xs text-amber-800 dark:text-amber-300">
          <TriangleAlert className="h-3.5 w-3.5 mt-0.5 shrink-0" />
          <span>
            {t("review")}
            {triage.reviewReasons.length > 0 && `: ${triage.reviewReasons.join(" · ")}`}
          </span>
        </div>
      )}

      <p className="text-[11px] text-slate-400 dark:text-slate-500">
        {t("advisory")}
        {triage.analyzedAt && <> · {t("analyzed", { time: relativeTime(triage.analyzedAt) })}</>}
        {triage.model && <> · {triage.model}</>}
      </p>
    </div>
  );
}

/** Lightbox with the triage. Closes on the backdrop, the X or Escape. */
export function AiTriageModal({ incident, canRetry, onClose }: { incident: Incident; canRetry: boolean; onClose: () => void }) {
  const t = useTranslations("aiTriage");
  const retry = useRetryAiPriority();
  const pending = useTriagePending(incident);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => { if (e.key === "Escape") onClose(); };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  return (
    <div className="fixed inset-0 z-70 flex items-end sm:items-center justify-center bg-black/40 p-0 sm:p-4" onClick={onClose}>
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="ai-triage-title"
        onClick={(e) => e.stopPropagation()}
        className="w-full sm:max-w-lg bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-t-2xl sm:rounded-xl shadow-xl max-h-[85vh] overflow-y-auto"
      >
        <div className="flex items-center justify-between px-5 py-4 border-b border-slate-200 dark:border-slate-800">
          <h3 id="ai-triage-title" className="flex items-center gap-1.5 text-base font-semibold text-slate-900 dark:text-slate-100">
            <Sparkles className="h-4 w-4 text-violet-600 dark:text-violet-300" />
            {t("title")} · #{incident.id}
          </h3>
          <button type="button" onClick={onClose} aria-label={t("close")} className="p-1.5 rounded-md cursor-pointer text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800">
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-5 flex flex-col gap-4">
          {incident.aiTriage ? (
            <AiTriageDetails triage={incident.aiTriage} />
          ) : (
            <div className="flex flex-col gap-1.5">
              <p className="text-sm text-slate-700 dark:text-slate-200">
                {pending ? t("pending") : t("noTriage")}
              </p>
              {incident.aiPriority && <p className="text-xs text-slate-500 dark:text-slate-400">{t("quickOnly")}</p>}
            </div>
          )}

          {canRetry && (
            <div className="flex items-center gap-2 border-t border-slate-200 dark:border-slate-800 pt-3">
              <button
                type="button"
                onClick={() => retry.mutate(incident.id)}
                disabled={retry.isPending || retry.isSuccess}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium cursor-pointer rounded-md border border-violet-300 dark:border-violet-800 text-violet-700 dark:text-violet-300 hover:bg-violet-50 dark:hover:bg-violet-950/30 disabled:opacity-50"
              >
                <RotateCw className="h-3.5 w-3.5" />
                {retry.isSuccess ? t("rerunQueued") : t("rerun")}
              </button>
              {retry.isError && <span className="text-xs text-red-600 dark:text-red-400">{t("rerunError")}</span>}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

/**
 * The priority shown at the top of an incident. It starts as the quick OpenRouter estimate and is replaced by the
 * emergency model's level; clicking it opens the triage lightbox. A sparkle marks that the detailed triage is in,
 * a pulsing one that it is still running.
 */
export function AiPriorityBadge({ incident, canRetry }: { incident: Incident; canRetry: boolean }) {
  const t = useTranslations("aiTriage");
  const tEnums = useTranslations("enums");
  const [open, setOpen] = useState(false);
  const pending = useTriagePending(incident);
  if (!incident.aiPriority) return null;

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        title={t("openDetails")}
        aria-haspopup="dialog"
        className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-xs font-medium cursor-pointer hover:ring-2 hover:ring-violet-300 dark:hover:ring-violet-800 ${PRIORITY_BADGE[incident.aiPriority]}`}
      >
        {incident.aiTriage && <Sparkles className="h-3 w-3" />}
        {pending && <Sparkles className="h-3 w-3 animate-pulse opacity-60" />}
        {tEnums(`aiPriority.${incident.aiPriority}`)}
      </button>
      {open && <AiTriageModal incident={incident} canRetry={canRetry} onClose={() => setOpen(false)} />}
    </>
  );
}
