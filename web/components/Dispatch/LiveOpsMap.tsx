"use client";

import { useMemo, useState } from "react";
import Map, { Marker } from "react-map-gl/maplibre";
import "@/lib/map/rtlText";
import "maplibre-gl/dist/maplibre-gl.css";
import { setWorkerUrl } from "maplibre-gl";
import { Building2, MapPin } from "lucide-react";
import { useIncidentMissions } from "@/hooks/missions/useIncidentMissions";
import { useIncidentTransfers } from "@/hooks/hospitals/useIncidentTransfers";
import TripEta from "./TripEta";
import ApproximateRouteNote from "@/components/Map/ApproximateRouteNote";
import RouteModeToggle from "@/components/Map/RouteModeToggle";
import TripRoute, { type RouteMode } from "@/components/Map/TripRoute";
import { unitPosition } from "@/lib/dispatch/position";
import { UnitIcon } from "@/lib/dispatch/unitIcons";
import { VISIBLE_STATUSES, ROUTE_STATUSES, ROUTE_COLORS } from "@/lib/dispatch/missionRoutes";
import type { Trip } from "@/hooks/missions/useDrivingRoute";
import type { HospitalTransfer } from "@/types/hospitalTransfer";
import type { Incident } from "@/types/incident";
import type { UnitAssignmentSelection } from "@/hooks/dispatch/useUnitAssignmentSelection";

setWorkerUrl("/maplibre/maplibre-gl-worker.mjs");

/** An ambulance taking a patient to hospital. Only call it for a transfer whose positions are known. */
function hospitalTrip(transfer: HospitalTransfer): Trip {
  return {
    from: {
      latitude: (transfer.unitLatitude ?? transfer.unitFacilityLatitude)!,
      longitude: (transfer.unitLongitude ?? transfer.unitFacilityLongitude)!,
    },
    to: { latitude: transfer.hospitalLatitude!, longitude: transfer.hospitalLongitude! },
  };
}

export default function LiveOpsMap({ incident, assignment }: { incident: Incident; assignment?: UnitAssignmentSelection }) {
  const { data: missions } = useIncidentMissions(incident.id);

  const visibleMissions = (missions ?? []).filter((m) =>
    VISIBLE_STATUSES.includes(m.status)
  );

  const routeMissions = visibleMissions.filter((m) =>
    ROUTE_STATUSES.includes(m.status)
  );

  const [routeMode, setRouteMode] = useState<RouteMode>("driving");

  // Ambulances already taking a patient to a hospital: show where they are HEADING (the hospital), not only the
  // way to the incident. Uses the transfer's own unit position, so it works even when no unit-assignment
  // controller is passed to this map.
  const { data: transfers } = useIncidentTransfers(incident.id);
  const hospitalTrips = useMemo(
    () =>
      (transfers ?? []).filter(
        (trip) =>
          trip.status !== "ARRIVED" && trip.hospitalLatitude != null && trip.hospitalLongitude != null &&
          (trip.unitLatitude ?? trip.unitFacilityLatitude) != null && (trip.unitLongitude ?? trip.unitFacilityLongitude) != null,
      ),
    [transfers],
  );
  const missionTrips = routeMissions.flatMap((mission) => {
    const from = unitPosition(assignment?.units?.find((unit) => unit.id === mission.unitId));
    return from ? [{ mission, trip: { from, to: { latitude: incident.latitude, longitude: incident.longitude } } }] : [];
  });
  const hospitalRoutes = hospitalTrips.map((transfer) => ({ transfer, trip: hospitalTrip(transfer) }));
  /** A mission keeps one colour for its marker and its line, whatever the other missions do. */
  const colorOf = (missionId: number) =>
    ROUTE_COLORS[visibleMissions.findIndex((mission) => mission.id === missionId) % ROUTE_COLORS.length];

  return (
    <div data-testid="live-map" className="relative w-full h-full overflow-hidden border border-slate-200 dark:border-slate-800" dir="ltr">
      <div className="absolute top-2 right-2 z-10 flex flex-col items-end gap-1.5">
        <RouteModeToggle mode={routeMode} onChange={setRouteMode} />
        {routeMode === "driving" && (
          <ApproximateRouteNote trips={[...missionTrips, ...hospitalRoutes].map(({ trip }) => trip)} />
        )}
      </div>

      {hospitalTrips.length > 0 && (
        <div className="absolute bottom-2 left-2 z-10 flex flex-col gap-1 rounded-md border border-slate-200 dark:border-slate-700 bg-white/95 dark:bg-slate-900/95 px-2.5 py-1.5 shadow-md">
          {hospitalTrips.map((trip) => <TripEta key={trip.id} trip={trip} />)}
        </div>
      )}

      <div className="absolute inset-0 dark:invert dark:hue-rotate-180">
        <Map initialViewState={{ longitude: incident.longitude, latitude: incident.latitude, zoom: 13 }} mapStyle="https://tiles.openfreemap.org/styles/liberty">
          <Marker longitude={incident.longitude} latitude={incident.latitude} anchor="bottom">
            <div className="dark:invert dark:hue-rotate-180">
              <div className="h-9 w-9 rounded-full bg-[#db313f] flex items-center justify-center shadow-lg border-2 border-white">
                <MapPin size={18} className="text-white" />
              </div>
            </div>
          </Marker>

          {/* Units actively working THIS incident -- always shown, colored per mission's route. */}
          {visibleMissions.map((m) => {
            const position = unitPosition(assignment?.units?.find((unit) => unit.id === m.unitId));
            if (!position) return null;
            return (
              <Marker key={`mission-${m.id}`} longitude={position.longitude} latitude={position.latitude} anchor="bottom">
                <div className="dark:invert dark:hue-rotate-180" title={`${m.unitPlateNumber} · assigned`}>
                  <div className="h-7 w-7 rounded-full flex items-center justify-center shadow-md border-2 border-white" style={{ backgroundColor: colorOf(m.id) }}>
                    <UnitIcon unitType={m.unitType} />
                  </div>
                </div>
              </Marker>
            );
          })}

          {/* Assignable units -- interactive when a selection controller is passed in. */}
          {assignment?.sorted.map(({ unit, lat, lon }) => {
            if (lat == null || lon == null) return null;
            const isHovered = assignment.hoveredId === unit.id;
            const isSelected = assignment.selectedId === unit.id;
            return (
              <Marker key={`assignable-${unit.id}`} longitude={lon} latitude={lat} anchor="bottom">
                <button
                  type="button"
                  onMouseEnter={() => assignment.setHoveredId(unit.id)}
                  onMouseLeave={() => assignment.setHoveredId(null)}
                  onClick={() => assignment.setSelectedId(unit.id)}
                  className="dark:invert dark:hue-rotate-180 cursor-pointer"
                  title={unit.plateNumber ?? unit.ownerName ?? unit.unitType}
                >
                  <div
                    className={`rounded-full flex items-center justify-center shadow-md border-2 border-white transition-transform duration-150 ${isSelected ? "bg-blue-600" : "bg-slate-500"} ${isHovered ? "scale-125 brightness-110" : "scale-100"}`}
                    style={{ width: isSelected ? 34 : 26, height: isSelected ? 34 : 26 }}
                  >
                    <UnitIcon unitType={unit.unitType} size={isSelected ? 16 : 12} />
                  </div>
                </button>
              </Marker>
            );
          })}

          {/* Hospital trips: the hospital, the ambulance carrying the patient, and the route between them. */}
          {hospitalRoutes.map(({ transfer, trip }) => (
            <div key={`trip-${transfer.id}`}>
              <Marker longitude={trip.to.longitude} latitude={trip.to.latitude} anchor="bottom">
                <div className="dark:invert dark:hue-rotate-180" title={transfer.hospitalName ?? undefined}>
                  <div className="h-8 w-8 rounded-full bg-purple-600 flex items-center justify-center shadow-lg border-2 border-white"><Building2 size={15} className="text-white" /></div>
                </div>
              </Marker>
              <Marker longitude={trip.from.longitude} latitude={trip.from.latitude} anchor="bottom">
                <div className="dark:invert dark:hue-rotate-180">
                  <div className="h-7 w-7 rounded-full bg-purple-600 flex items-center justify-center shadow-md border-2 border-white"><UnitIcon unitType={transfer.unitType as never} /></div>
                </div>
              </Marker>
              <TripRoute id={`trip-route-${transfer.id}`} trip={trip} color="#9333ea" mode={routeMode} />
            </div>
          ))}

          {missionTrips.map(({ mission, trip }) => (
            <TripRoute key={mission.id} id={`route-${mission.id}`} trip={trip} color={colorOf(mission.id)} mode={routeMode} />
          ))}
        </Map>
      </div>
    </div>
  );
}