"use client";

import { useRef, useState } from "react";
import { useTranslations } from "next-intl";
import { MapPin, Search } from "lucide-react";
import Map, { Marker, NavigationControl, type MapRef } from "react-map-gl/maplibre";
import "@/lib/map/rtlText";
import "maplibre-gl/dist/maplibre-gl.css";
import { setWorkerUrl } from "maplibre-gl";
import { useIncidentLocationConfig } from "@/hooks/incidents/useIncidentLocationConfig";
import { useAddressSearch, type AddressMatch } from "@/hooks/phone-reports/usePhoneReports";
import { isWithinBoundary } from "@/lib/geo/location";

setWorkerUrl("/maplibre/maplibre-gl-worker.mjs");

const CAIRO = { latitude: 30.0444, longitude: 31.2357 };

export interface PickedPoint {
  latitude: number;
  longitude: number;
}

interface LocationPickerProps {
  point: PickedPoint | null;
  address: string;
  onAddressChange: (address: string) => void;
  onPick: (point: PickedPoint) => void;
}

/** Finds the place a caller describes: search what they say, then fix the pin on the map. */
export default function LocationPicker({ point, address, onAddressChange, onPick }: LocationPickerProps) {
  const t = useTranslations("phoneReport");
  const mapRef = useRef<MapRef>(null);
  const { data: rules } = useIncidentLocationConfig();
  const search = useAddressSearch();
  const [outside, setOutside] = useState(false);

  function pick(next: PickedPoint) {
    const inEgypt = !rules || isWithinBoundary(rules.boundary, next.latitude, next.longitude);
    setOutside(!inEgypt);
    if (inEgypt) onPick(next);
  }

  function choose(match: AddressMatch) {
    onAddressChange(match.label.slice(0, 255));
    pick(match);
    mapRef.current?.flyTo({ center: [match.longitude, match.latitude], zoom: 16, duration: 800 });
    search.reset();
  }

  const canSearch = address.trim().length >= 3 && !search.isPending;

  return (
    <div className="flex flex-col gap-2">
      <div className="flex gap-2">
        <input
          id="phone-report-address"
          value={address}
          maxLength={255}
          onChange={(event) => onAddressChange(event.target.value)}
          onKeyDown={(event) => {
            if (event.key !== "Enter") return;
            event.preventDefault(); // Enter searches here; it must not send the report
            if (canSearch) search.mutate(address.trim());
          }}
          placeholder={t("addressPlaceholder")}
          className="flex-1 rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-800 px-3 py-2 text-sm"
        />
        <button
          type="button"
          onClick={() => search.mutate(address.trim())}
          disabled={!canSearch}
          className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 dark:border-slate-700 px-3 text-sm font-medium cursor-pointer hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-50"
        >
          <Search aria-hidden className="h-4 w-4" />
          {search.isPending ? t("searching") : t("search")}
        </button>
      </div>

      {search.data && (
        search.data.length === 0 ? (
          <p role="status" className="text-xs text-slate-600 dark:text-slate-300">{t("noMatches")}</p>
        ) : (
          <ul aria-label={t("matches")} className="divide-y divide-slate-100 dark:divide-slate-800 rounded-md border border-slate-200 dark:border-slate-700">
            {search.data.map((match) => (
              <li key={`${match.latitude},${match.longitude}`}>
                <button type="button" onClick={() => choose(match)} className="w-full px-3 py-2 text-start text-sm cursor-pointer hover:bg-slate-50 dark:hover:bg-slate-800">
                  {match.label}
                </button>
              </li>
            ))}
          </ul>
        )
      )}
      {search.isError && <p role="alert" className="text-xs text-red-600 dark:text-red-400">{t("searchFailed")}</p>}

      <div className="relative h-64 overflow-hidden rounded-lg border border-slate-200 dark:border-slate-700" dir="ltr">
        <div className="absolute inset-0 dark:invert dark:hue-rotate-180">
          <Map
            ref={mapRef}
            initialViewState={{ ...(point ?? CAIRO), zoom: point ? 15 : 10 }}
            mapStyle="https://tiles.openfreemap.org/styles/liberty"
            cursor="crosshair"
            onClick={(event) => pick({ latitude: event.lngLat.lat, longitude: event.lngLat.lng })}
          >
            <NavigationControl position="bottom-right" showCompass={false} />
            {point && (
              <Marker longitude={point.longitude} latitude={point.latitude} anchor="bottom">
                <div className="flex h-9 w-9 items-center justify-center rounded-full border-2 border-white bg-[#db313f] shadow-lg dark:invert dark:hue-rotate-180">
                  <MapPin size={18} className="text-white" />
                </div>
              </Marker>
            )}
          </Map>
        </div>
      </div>
      <p className={`text-xs ${outside ? "font-medium text-red-600 dark:text-red-400" : "text-slate-500 dark:text-slate-400"}`} role={outside ? "alert" : undefined}>
        {outside ? t("outsideEgypt") : t("pinHint")}
      </p>
    </div>
  );
}
