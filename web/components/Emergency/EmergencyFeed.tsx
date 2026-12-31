"use client";

import { useRelativeTime } from "@/hooks/shared/useRelativeTime";
import { useEffect, useState } from "react";
import Link from "next/link";
import { useLocale, useTranslations } from "next-intl";
import type { User } from "@/types/user";
import SosPanel from "./SosPanel";
import EmergencyConfirmation from "./EmergencyConfirmation";
import MyActiveIncidentPanel from "./MyActiveIncidentPanel";
import { useMyIncidents } from "@/hooks/incidents/useMyIncidents";
import { useKycStatus } from "@/hooks/kyc/useKyc";
import VerifyAccountPanel from "@/components/Kyc/VerifyAccountPanel";
import { categoryLabel, incidentStatusLabel } from "@/lib/dispatch/format";
import { LANGUAGES } from "@/lib/locale/languages";

const ACTIVE_STATUSES = ["NEW", "AI_PROCESSED", "DISPATCHER_REVIEW", "ASSIGNED", "IN_PROGRESS"];
const PAST_STATUSES = ["RESOLVED", "CANCELLED"];

const STAGE_KEY = "najda-emergency-stage";
type Stage = "initial" | "confirmation";

export default function EmergencyFeed({ user }: { user: User | null }) {
  const relativeTime = useRelativeTime();
  const t = useTranslations("emergencyFeed");
  const tEnums = useTranslations("enums");
  const { data: myIncidents } = useMyIncidents();
  const activeIncident = myIncidents?.find((i) => ACTIVE_STATUSES.includes(i.status));
  // Verification is required of this person to report (the server enforces it; this just explains it).
  const { data: kyc } = useKycStatus();
  const kycBlocked = !!kyc && kyc.required && !kyc.verified;
  // Reporting also needs a verified email and phone number (the server enforces it too).
  const contactBlocked = !!user && (!user.emailVerified || !user.phoneVerified);
  const pastIncidents = (myIncidents ?? []).filter((i) => PAST_STATUSES.includes(i.status));
  const [emergencyStage, setEmergencyStage] = useState<Stage>("initial");
  const [stageHydrated, setStageHydrated] = useState(false);

  const locale = useLocale();
  const dir = LANGUAGES.find(l => l.id === locale)?.dir ?? "ltr";

  useEffect(() => {
    try {
      if (sessionStorage.getItem(STAGE_KEY) === "confirmation") {
        // eslint-disable-next-line react-hooks/set-state-in-effect
        setEmergencyStage("confirmation");
      }
    } catch {}
    setStageHydrated(true);
  }, []);

  useEffect(() => {
    if (!stageHydrated) return;
    try {
      if (emergencyStage === "confirmation") sessionStorage.setItem(STAGE_KEY, "confirmation");
      else sessionStorage.removeItem(STAGE_KEY);
    } catch {}
  }, [emergencyStage, stageHydrated]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    if (activeIncident) setEmergencyStage("initial");
  }, [activeIncident]);

  return (
    <div className="bg-white dark:bg-slate-950 md:py-8 transition-colors" dir={dir}>
      <div className="flex flex-col w-full mx-auto my-4 lg:my-0 max-w-5xl px-4 2xl:px-0">
        <div className="min-h-screen w-full bg-white dark:bg-slate-950 flex flex-col transition-colors">
          {activeIncident ? (
            <MyActiveIncidentPanel incident={activeIncident} />
          ) : user && (contactBlocked || kycBlocked) ? (
            <VerifyAccountPanel user={user} kyc={kyc} variant="report" />
          ) : (
            <>
              {stageHydrated && emergencyStage === "initial" && <SosPanel setEmergencyStage={setEmergencyStage} />}
              {stageHydrated && emergencyStage === "confirmation" && (
                <EmergencyConfirmation user={user} setEmergencyStage={setEmergencyStage} />
              )}
            </>
          )}

          {stageHydrated && emergencyStage === "initial" && !activeIncident && pastIncidents.length > 0 && (
            <div className="mt-8">
              <p className="text-xs font-medium uppercase tracking-wide text-slate-400 dark:text-slate-500 mb-2">{t("pastEmergencies")}</p>
              <div className="flex flex-col gap-1.5">
                {pastIncidents.map((i) => (
                  <Link
                    key={i.id}
                    href={`/incidents/${i.id}`}
                    className="flex items-center justify-between px-3 py-2 border border-slate-200 dark:border-slate-800 rounded-md text-sm hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors"
                  >
                    <span className="text-slate-900 dark:text-slate-100">#{i.id} — {categoryLabel(tEnums, i.category)}</span>
                    <span className="text-xs text-slate-500 dark:text-slate-400">{incidentStatusLabel(tEnums, i.status)} · {relativeTime(i.createdAt)}</span>
                  </Link>
                ))}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}