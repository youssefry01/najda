"use client";

import { useRef, useState } from "react";
import { useTranslations } from "next-intl";
import Map, { Marker, NavigationControl, type MapRef } from "react-map-gl/maplibre";
import "@/lib/map/rtlText";
import "maplibre-gl/dist/maplibre-gl.css";
import { setWorkerUrl } from "maplibre-gl";
import { MapPin, Users, LocateFixed, Building2 } from "lucide-react";
import ApproximateRouteNote from "@/components/Map/ApproximateRouteNote";
import RouteModeToggle from "@/components/Map/RouteModeToggle";
import TripRoute, { type RouteMode } from "@/components/Map/TripRoute";
import { unitPosition } from "@/lib/dispatch/position";
import { viewOf } from "@/lib/map/bounds";
import { UnitIcon } from "@/lib/dispatch/unitIcons";
import { missionStatusLabel } from "@/lib/dispatch/format";
import { OWN_ROUTE_COLOR, isRoutable, type TeammateUnit } from "@/lib/dispatch/missionRoutes";
import type { UnitType } from "@/types/unit";

setWorkerUrl("/maplibre/maplibre-gl-worker.mjs");

export default function MissionRouteMap({
  unitType, unitLatitude, unitLongitude, facilityLatitude, facilityLongitude, destinationLatitude, destinationLongitude, teammates = [],
  destinationKind = "incident", referenceLatitude, referenceLongitude,
}: {
  unitType: UnitType;
  unitLatitude: number | null; unitLongitude: number | null;
  facilityLatitude: number | null; facilityLongitude: number | null;
  destinationLatitude: number; destinationLongitude: number;
  teammates?: TeammateUnit[];
  /** "hospital": the route ends at a hospital; the incident is then drawn as a small reference pin. */
  destinationKind?: "incident" | "hospital";
  referenceLatitude?: number; referenceLongitude?: number;
}) {
  const t = useTranslations("missionRouteMap");
  const [routeMode, setRouteMode] = useState<RouteMode>("driving");

  const tEnums = useTranslations("enums");
  const [showTeammates, setShowTeammates] = useState(true);

  const mapRef = useRef<MapRef>(null);

  const recenterOnIncident = () =>
    mapRef.current?.flyTo({ center: [destinationLongitude, destinationLatitude], zoom: 14, duration: 800 });

  const origin = unitPosition({
    latitude: unitLatitude, longitude: unitLongitude, facilityLatitude, facilityLongitude,
  });
  const usingFacility = origin !== null && unitLatitude == null;
  const destination = { latitude: destinationLatitude, longitude: destinationLongitude };
  const ownTrip = origin && { from: origin, to: destination };
  const teammateTrips = showTeammates
    ? teammates.filter(isRoutable).map((unit) => ({ unit, trip: { from: unit, to: destination } }))
    : [];

  return (
    <div className="relative w-full h-48 rounded-lg overflow-hidden border border-slate-200 dark:border-slate-800" dir="ltr">
      <div className="absolute top-2 left-2 z-10 flex flex-col items-start gap-1.5">
        {teammates.length > 0 && (
          <button
            type="button"
            aria-pressed={showTeammates}
            onClick={() => setShowTeammates((visible) => !visible)}
            className={`flex items-center gap-1 px-2 py-1 rounded-md shadow-md border text-[11px] font-medium cursor-pointer transition-colors ${showTeammates ? "bg-blue-600 text-white border-blue-600" : "bg-white dark:bg-slate-900 text-slate-600 dark:text-slate-300 border-slate-200 dark:border-slate-700"}`}
          >
            <Users size={12} /> {t("otherUnits", { count: teammates.length })}
          </button>
        )}

        <button
          type="button"
          title={t("recenter")}
          aria-label={t("recenter")}
          onClick={recenterOnIncident}
          className="p-1.5 rounded-md shadow-md border bg-white dark:bg-slate-900 text-slate-600 dark:text-slate-300 border-slate-200 dark:border-slate-700 cursor-pointer hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
        >
          <LocateFixed size={14} />
        </button>
      </div>

      {origin && (
        <div className="absolute top-2 right-2 z-10 flex flex-col items-end gap-1.5">
          <RouteModeToggle mode={routeMode} onChange={setRouteMode} />
          {routeMode === "driving" && ownTrip && (
            <ApproximateRouteNote trips={[ownTrip, ...teammateTrips.map(({ trip }) => trip)]} />
          )}
        </div>
      )}

      <div className="absolute inset-0 dark:invert dark:hue-rotate-180">
        {/* Framed again once the unit's position arrives, and when the trip turns from the incident to the hospital. */}
        <Map key={`${destinationKind}-${origin !== null}`} ref={mapRef} initialViewState={viewOf(origin ? [origin, destination] : [destination])} mapStyle="https://tiles.openfreemap.org/styles/liberty">
          <NavigationControl position="bottom-right" showCompass={false} />
          {showTeammates && teammates.map((unit) => (
            <Marker key={`teammate-${unit.missionId}`} longitude={unit.longitude} latitude={unit.latitude} anchor="bottom">
              <div className="dark:invert dark:hue-rotate-180" title={`${unit.plateNumber ?? tEnums(`unitType.${unit.unitType}`)} · ${missionStatusLabel(tEnums, unit.status)}`}>
                <div className="h-7 w-7 rounded-full flex items-center justify-center shadow-md border-2 border-white" style={{ backgroundColor: unit.color }}>
                  <UnitIcon unitType={unit.unitType} />
                </div>
              </div>
            </Marker>
          ))}
          {teammateTrips.map(({ unit, trip }) => (
            <TripRoute
              key={`teammate-route-${unit.missionId}`}
              id={`teammate-route-${unit.missionId}`}
              trip={trip}
              color={unit.color}
              mode={routeMode}
            />
          ))}
          {origin && (
            <Marker longitude={origin.longitude} latitude={origin.latitude} anchor="bottom">
              <div className="dark:invert dark:hue-rotate-180" title={usingFacility ? t("yourStation") : t("yourUnit")}>
                <div className="h-7 w-7 rounded-full bg-blue-600 flex items-center justify-center shadow-md border-2 border-white"><UnitIcon unitType={unitType} /></div>
              </div>
            </Marker>
          )}
          {destinationKind === "hospital" && referenceLatitude != null && referenceLongitude != null && (
            <Marker longitude={referenceLongitude} latitude={referenceLatitude} anchor="bottom">
              <div className="dark:invert dark:hue-rotate-180">
                <div className="h-6 w-6 rounded-full bg-[#db313f] flex items-center justify-center shadow-md border-2 border-white"><MapPin size={11} className="text-white" /></div>
              </div>
            </Marker>
          )}
          <Marker longitude={destinationLongitude} latitude={destinationLatitude} anchor="bottom">
            <div className="dark:invert dark:hue-rotate-180">
              {destinationKind === "hospital" ? (
                <div className="h-8 w-8 rounded-full bg-purple-600 flex items-center justify-center shadow-lg border-2 border-white"><Building2 size={15} className="text-white" /></div>
              ) : (
                <div className="h-8 w-8 rounded-full bg-[#db313f] flex items-center justify-center shadow-lg border-2 border-white"><MapPin size={15} className="text-white" /></div>
              )}
            </div>
          </Marker>
          {ownTrip && (
            <TripRoute
              id="mission-route"
              trip={ownTrip}
              color={destinationKind === "hospital" ? "#9333ea" : OWN_ROUTE_COLOR}
              mode={routeMode}
            />
          )}
        </Map>
      </div>
      {!origin && <p className="absolute bottom-1 left-2 text-[10px] text-white bg-black/50 px-1.5 py-0.5 rounded">{t("noUnitLocation")}</p>}
      {usingFacility && <p className="absolute bottom-1 left-2 text-[10px] text-white bg-black/50 px-1.5 py-0.5 rounded">{t("fromStation")}</p>}
    </div>
  );
}
