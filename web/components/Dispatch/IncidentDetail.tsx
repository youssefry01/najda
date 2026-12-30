"use client";

import { useState, type ReactNode } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Pencil, PhoneIncoming, Trash2 } from "lucide-react";
import useAuth from "@/hooks/auth/useAuth";
import { useCallerContact } from "@/hooks/incidents/useCallerContact";
import { useCompleteIncident } from "@/hooks/incidents/useCompleteIncident";
import { useDeleteIncident } from "@/hooks/incidents/useDeleteIncident";
import { useDismissDuplicateSuggestion } from "@/hooks/incidents/useDismissDuplicateSuggestion";
import { useMarkDuplicate } from "@/hooks/incidents/useMarkDuplicate";
import { useReporterName } from "@/hooks/incidents/useReporterName";
import { useRetryAiPriority } from "@/hooks/incidents/useRetryAiPriority";
import { useUnitAssignmentSelection } from "@/hooks/dispatch/useUnitAssignmentSelection";
import { useRelativeTime } from "@/hooks/shared/useRelativeTime";
import { ADMIN_ROLES } from "@/lib/auth/roles";
import { CATEGORY_BADGE, categoryLabel, incidentStatusLabel } from "@/lib/dispatch/format";
import { LANGUAGES } from "@/lib/locale/languages";
import CancelIncidentSection from "@/components/Emergency/CancelIncidentSection";
import MarkDuplicateModal from "@/components/Admin/MarkDuplicateModal";
import { AiPriorityBadge } from "@/components/Shared/AiTriageCard";
import CallerHistoryNotice from "@/components/Shared/CallerHistoryNotice";
import CallerPhone from "@/components/Shared/CallerPhone";
import CancellationNotice from "@/components/Shared/CancellationNotice";
import DeviceIncidentBadge from "@/components/Shared/DeviceIncidentBadge";
import FalseReportSection from "@/components/Shared/FalseReportSection";
import IncidentMediaGallery from "@/components/Shared/IncidentMediaGallery";
import IncidentVitalsSection from "@/components/Shared/IncidentVitalsSection";
import PatientMedicalProfilePanel from "@/components/Shared/PatientMedicalProfilePanel";
import ReportedForBadge from "@/components/Shared/ReportedForBadge";
import ConfirmDialog from "@/components/ui/ConfirmDialog";
import type { Incident } from "@/types/incident";
import IncidentChatPanel from "./IncidentChatPanel";
import IncidentPresenceBanner from "./IncidentPresenceBanner";
import IncidentTimeline from "./IncidentTimeline";
import LiveOpsMap from "./LiveOpsMap";
import MissionStatusList from "./MissionStatusList";
import OwnershipBar from "./OwnershipBar";
import PhoneReportSheet from "./PhoneReport/PhoneReportSheet";
import UnitAssignmentPanel from "./UnitAssignmentPanel";

const CLOSED_STATUSES = ["RESOLVED", "CANCELLED"];

type Dialog = "duplicate" | "suggested-duplicate" | "complete" | "edit" | "delete";

interface IncidentDetailProps {
  incident: Incident;
  /** Where to go after a Super Admin deleted it; without this, deleting is not offered. */
  onDeleted?: () => void;
}

/**
 * Everything about one incident, for dispatchers and admins. Anyone may watch and chat; the controls that change it
 * are there only while nobody else is handling it (the server enforces the same).
 */
export default function IncidentDetail({ incident, onDeleted }: IncidentDetailProps) {
  const locale = useLocale();
  const dir = LANGUAGES.find((language) => language.id === locale)?.dir ?? "ltr";
  const t = useTranslations("incidentDetail");
  const tEnums = useTranslations("enums");
  const tCommon = useTranslations("common");
  const relativeTime = useRelativeTime();
  const reporterName = useReporterName();

  const { user } = useAuth();
  const { data: caller } = useCallerContact(incident.id);
  const selection = useUnitAssignmentSelection(incident);
  const completeIncident = useCompleteIncident();
  const deleteIncident = useDeleteIncident();
  const retryAi = useRetryAiPriority();
  const markDuplicate = useMarkDuplicate();
  const dismissSuggestion = useDismissDuplicateSuggestion();
  const [dialog, setDialog] = useState<Dialog | null>(null);

  const isAdmin = ADMIN_ROLES.includes(user?.roleName ?? "");
  const isOpen = !CLOSED_STATUSES.includes(incident.status);
  const canAct = isOpen && (!incident.owner || incident.owner.id === user?.id);
  const textMessage = incident.media.find((item) => item.mediaType === "TEXT")?.textContent;
  const attachments = incident.media.filter((item) => item.mediaType !== "TEXT");
  const failed = [completeIncident, markDuplicate, dismissSuggestion, deleteIncident].find((action) => action.isError);
  const closeDialog = () => setDialog(null);

  return (
    <div className="flex min-h-0 flex-1 flex-col lg:flex-row overflow-y-auto lg:overflow-hidden" dir={dir}>
      <div className="h-72 shrink-0 lg:h-full lg:w-3/5">
        <LiveOpsMap incident={incident} assignment={isOpen ? selection : undefined} />
      </div>

      <div className="flex flex-col gap-5 p-4 sm:p-6 lg:w-2/5 lg:overflow-y-auto lg:border-s border-slate-200 dark:border-slate-800">
        <header>
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">{t("incidentLabel", { id: incident.id })}</h2>
            <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${CATEGORY_BADGE[incident.category]}`}>{categoryLabel(tEnums, incident.category)}</span>
            {incident.aiPriority ? (
              <AiPriorityBadge incident={incident} canRetry />
            ) : (
              <button type="button" onClick={() => retryAi.mutate(incident.id)} disabled={retryAi.isPending} className="rounded-full border border-slate-300 dark:border-slate-700 px-2 py-0.5 text-xs font-medium cursor-pointer text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-50">
                {retryAi.isPending ? t("retryingAi") : t("retryAi")}
              </button>
            )}
          </div>
          <p className="mt-0.5 text-sm text-slate-600 dark:text-slate-300">
            {reporterName(incident)} · {incidentStatusLabel(tEnums, incident.status)} · {relativeTime(incident.createdAt)}
          </p>
          <CallerPhone incidentId={incident.id} />
          {incident.phoneReport && (
            <p className="mt-1.5 flex items-center gap-1.5 text-xs text-slate-600 dark:text-slate-300">
              <PhoneIncoming aria-hidden className="h-3.5 w-3.5" />
              {t("phoneReport", { name: incident.phoneReport.takenBy })}
              {canAct && (
                <button type="button" onClick={() => setDialog("edit")} className="ms-2 inline-flex items-center gap-1 font-medium text-blue-700 dark:text-blue-400 hover:underline cursor-pointer">
                  <Pencil aria-hidden className="h-3 w-3" />
                  {tCommon("edit")}
                </button>
              )}
            </p>
          )}
        </header>

        {isOpen && <OwnershipBar incident={incident} />}
        {isOpen && <IncidentPresenceBanner incidentId={incident.id} />}
        <CancellationNotice incident={incident} showFalseReport={false} />
        {!incident.device && !incident.phoneReport && <CallerHistoryNotice incidentId={incident.id} />}
        <DeviceIncidentBadge device={incident.device} />

        {incident.aiSuggestedDuplicateOfId && canAct && (
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-md border border-amber-200 dark:border-amber-900 bg-amber-50 dark:bg-amber-950/30 p-2.5">
            <span className="text-xs text-amber-900 dark:text-amber-200">
              {t("possibleDuplicate", { id: incident.aiSuggestedDuplicateOfId, confidence: Math.round((incident.aiDuplicateConfidence ?? 0) * 100) })}
            </span>
            <span className="flex shrink-0 gap-1.5">
              <button type="button" onClick={() => setDialog("suggested-duplicate")} className="rounded-md bg-amber-700 px-2 py-1 text-xs font-medium text-white cursor-pointer">{tCommon("confirm")}</button>
              <button type="button" onClick={() => dismissSuggestion.mutate(incident.id)} className="rounded-md border border-amber-400 dark:border-amber-800 px-2 py-1 text-xs font-medium cursor-pointer text-amber-900 dark:text-amber-200">{t("notDuplicate")}</button>
            </span>
          </div>
        )}

        {incident.address && (
          <Section title={t("addressLabel")}>
            <p className="text-sm text-slate-900 dark:text-slate-100">{incident.address}</p>
          </Section>
        )}
        <Section title={t("messageLabel")}>
          <p className="whitespace-pre-wrap text-sm text-slate-900 dark:text-slate-100">
            {textMessage || <span className="italic text-slate-500 dark:text-slate-400">{t("noMessage")}</span>}
          </p>
          {incident.injuredCount > 0 && <p className="mt-1 text-sm font-medium text-amber-700 dark:text-amber-400">{t("injured", { count: incident.injuredCount })}</p>}
        </Section>
        {attachments.length > 0 && (
          <Section title={t("evidenceLabel", { count: attachments.length })}>
            <IncidentMediaGallery media={attachments} canDelete={isAdmin} />
          </Section>
        )}

        {canAct && (
          <Section title={t("assignUnitLabel")}>
            <UnitAssignmentPanel incident={incident} selection={selection} />
          </Section>
        )}
        <Section title={t("missionsLabel")}>
          <MissionStatusList incidentId={incident.id} canManage={canAct} />
        </Section>

        {!incident.device && !incident.phoneReport && <ReportedForBadge reportedFor={incident.reportedFor} />}
        {isOpen && user?.roleName === "DISPATCHER" && !incident.phoneReport && (
          <PatientMedicalProfilePanel incidentId={incident.id} reportedFor={incident.reportedFor} />
        )}

        <Section title={t("chatLabel")}>
          <IncidentChatPanel incidentId={incident.id} readOnly={!isOpen} />
        </Section>
        <IncidentVitalsSection incidentId={incident.id} />
        <Section title={t("timelineLabel")}>
          <IncidentTimeline incidentId={incident.id} />
        </Section>

        {(canAct || incident.falseReportType || (!isOpen && isAdmin)) && (
          <div className="flex flex-col gap-3 border-t border-slate-200 dark:border-slate-800 pt-4">
            {canAct && (
              <>
                <button type="button" onClick={() => setDialog("complete")} className="self-start rounded-md border border-emerald-400 dark:border-emerald-800 px-3 py-1.5 text-sm font-medium cursor-pointer text-emerald-800 dark:text-emerald-300 hover:bg-emerald-50 dark:hover:bg-emerald-950/30">
                  {t("markComplete")}
                </button>
                <button type="button" onClick={() => setDialog("duplicate")} className="self-start text-sm cursor-pointer text-slate-700 dark:text-slate-200 hover:underline">
                  {t("markAsDuplicate")}
                </button>
                {incident.phoneReport && <CancelIncidentSection incidentId={incident.id} unitOnTheWay={incident.status === "ASSIGNED"} />}
              </>
            )}
            <FalseReportSection incident={incident} canClear={isAdmin} />
          </div>
        )}

        {onDeleted && user?.roleName === "SUPER_ADMIN" && (
          <button type="button" onClick={() => setDialog("delete")} className="flex items-center gap-1.5 self-start text-sm cursor-pointer text-red-700 dark:text-red-400 hover:underline">
            <Trash2 aria-hidden className="h-4 w-4" /> {t("deleteIncident")}
          </button>
        )}
        {failed && <p role="alert" className="text-sm text-red-600 dark:text-red-400">{failed.error?.message}</p>}
      </div>

      {dialog === "duplicate" && <MarkDuplicateModal incident={incident} onClose={closeDialog} />}
      {dialog === "edit" && <PhoneReportSheet incident={incident} callerPhone={caller?.phone} onClose={closeDialog} onOpenIncident={() => {}} />}
      {dialog === "suggested-duplicate" && (
        <ConfirmDialog
          title={t("duplicateTitle", { id: incident.aiSuggestedDuplicateOfId ?? 0 })}
          description={t("duplicateText")}
          confirmLabel={tCommon("confirm")}
          onConfirm={() => {
            markDuplicate.mutate({ incidentId: incident.id, canonicalIncidentId: incident.aiSuggestedDuplicateOfId! });
            closeDialog();
          }}
          onCancel={closeDialog}
        />
      )}
      {dialog === "complete" && (
        <ConfirmDialog
          title={t("markComplete")}
          description={t("completeWarning")}
          confirmLabel={tCommon("confirm")}
          onConfirm={() => {
            completeIncident.mutate(incident.id);
            closeDialog();
          }}
          onCancel={closeDialog}
        />
      )}
      {dialog === "delete" && (
        <ConfirmDialog
          title={t("deleteIncident")}
          description={t("deleteWarning")}
          confirmLabel={t("confirmDelete")}
          tone="danger"
          onConfirm={() => {
            deleteIncident.mutate(incident.id, { onSuccess: onDeleted });
            closeDialog();
          }}
          onCancel={closeDialog}
        />
      )}
    </div>
  );
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section>
      <h3 className="mb-1.5 text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">{title}</h3>
      {children}
    </section>
  );
}
