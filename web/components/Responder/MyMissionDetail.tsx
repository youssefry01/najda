"use client";

import { useMemo } from "react";
import { useIncidentMissions } from "@/hooks/missions/useIncidentMissions";
import { getTeammateUnits } from "@/lib/dispatch/missionRoutes";
import { useTranslations } from "next-intl";
import { useIncident } from "@/hooks/incidents/useIncident";
import { useAvailableUnits } from "@/hooks/units/useAvailableUnits";
import MissionRouteMap from "./MissionRouteMap";
import ReportedForBadge from "@/components/Shared/ReportedForBadge";
import DeviceIncidentBadge from "@/components/Shared/DeviceIncidentBadge";
import PhoneReportBadge from "@/components/Shared/PhoneReportBadge";
import { useHospitalTransferForMission } from "@/hooks/hospitals/useHospitalTransferForMission";
import { useFacilities } from "@/hooks/facilities/useFacilities";
import IncidentMediaGallery from "@/components/Shared/IncidentMediaGallery";
import PatientMedicalProfilePanel from "@/components/Shared/PatientMedicalProfilePanel";
import IncidentChatPanel from "@/components/Dispatch/IncidentChatPanel";
import type { Mission } from "@/types/mission";

export default function MyMissionDetail({ mission }: { mission: Mission }) {
  const t = useTranslations("myMissionDetail");
  const tIncident = useTranslations("incidentDetail");
  const { data: incident, isLoading } = useIncident(mission.incidentId, { live: true });
  const { data: units } = useAvailableUnits();
  const unit = units?.find((u) => u.id === mission.unitId);

  const { data: incidentMissions } = useIncidentMissions(mission.incidentId);

  // Once an ambulance has chosen a hospital, the map's destination becomes that hospital.
  const { data: transfer } = useHospitalTransferForMission(mission.id);
  const { data: hospitals } = useFacilities("HOSPITAL");
  const hospital = transfer?.hospitalId ? hospitals?.find((h) => h.id === transfer.hospitalId) : undefined;
  const toHospital = !!transfer && transfer.status !== "ARRIVED" && !!hospital;
  const teammates = useMemo(
    () => getTeammateUnits(mission, incidentMissions ?? [], units ?? []),
    [mission, incidentMissions, units],
  );

  if (isLoading) return <p className="text-sm text-slate-500 dark:text-slate-400">{t("loading")}</p>;
  if (!incident) return null;

  const textMessage = incident.media.find((m) => m.mediaType === "TEXT")?.textContent;
  const attachments = incident.media.filter((m) => m.mediaType !== "TEXT");

  return (
    <div className="mt-3 flex flex-col gap-3 border-t border-slate-100 dark:border-slate-800 pt-3">
      <DeviceIncidentBadge device={incident.device} />
      <PhoneReportBadge phoneReport={incident.phoneReport} />
      {!incident.device && !incident.phoneReport && <ReportedForBadge reportedFor={incident.reportedFor} />}

      {(toHospital || mission.status !== "ARRIVED") && (
        <MissionRouteMap
          unitType={mission.unitType}
          unitLatitude={unit?.latitude ?? null} unitLongitude={unit?.longitude ?? null}
          facilityLatitude={unit?.facilityLatitude ?? null} facilityLongitude={unit?.facilityLongitude ?? null}
          destinationLatitude={toHospital ? hospital!.latitude : incident.latitude}
          destinationLongitude={toHospital ? hospital!.longitude : incident.longitude}
          destinationKind={toHospital ? "hospital" : "incident"}
          referenceLatitude={toHospital ? incident.latitude : undefined}
          referenceLongitude={toHospital ? incident.longitude : undefined}
          teammates={toHospital ? [] : teammates}
        />
      )}

      <div>
        <p className="text-xs font-medium uppercase tracking-wide text-slate-400 dark:text-slate-500 mb-1">{t("reportedAddress")}</p>
        <p className="text-sm text-slate-900 dark:text-slate-100">{incident.address ? incident.address : <span className="text-slate-400 dark:text-slate-500 italic">{tIncident("noMessage")}</span>}</p>
      </div>

      <div>
        <p className="text-xs font-medium uppercase tracking-wide text-slate-400 dark:text-slate-500 mb-1">{t("reportedMessage")}</p>
        <p className="text-sm text-slate-900 dark:text-slate-100">{textMessage || <span className="text-slate-400 dark:text-slate-500 italic">{tIncident("noMessage")}</span>}</p>
      </div>

      {incident.injuredCount > 0 && (
        <p className="text-sm text-amber-700 dark:text-amber-400">{t("reportedInjured", { count: incident.injuredCount })}</p>
      )}

      {attachments.length > 0 && (
        <div>
          <IncidentMediaGallery media={attachments} canDelete={false} />
        </div>
      )}

      {!incident.device && !incident.phoneReport && <PatientMedicalProfilePanel incidentId={incident.id} reportedFor={incident.reportedFor} />}

      <IncidentChatPanel incidentId={incident.id} />
      
    </div>
  );
}