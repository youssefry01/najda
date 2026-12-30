"use client";

import { Layer, Source } from "react-map-gl/maplibre";
import { useDrivingRoute, type Trip } from "@/hooks/missions/useDrivingRoute";

export type RouteMode = "driving" | "straight";

interface TripRouteProps {
  /** Unique on its map. */
  id: string;
  trip: Trip;
  color: string;
  mode?: RouteMode;
}

/**
 * The line from a unit to where it is going. There is always one: the driving route as a solid line, or a dashed
 * straight line while the route is loading, unavailable or not wanted.
 */
export default function TripRoute({ id, trip, color, mode = "driving" }: TripRouteProps) {
  const { data: route } = useDrivingRoute(mode === "driving" ? trip : null);
  const start: [number, number] = [trip.from.longitude, trip.from.latitude];
  const end: [number, number] = [trip.to.longitude, trip.to.latitude];
  const driving = mode === "driving" && route ? route.coordinates : null;

  return (
    <Source
      id={id}
      type="geojson"
      data={{
        type: "Feature",
        geometry: { type: "LineString", coordinates: driving ? [start, ...driving] : [start, end] },
        properties: {},
      }}
    >
      {/* A layer cannot drop its dash pattern once it has one, so each look is its own layer. */}
      <Layer
        key={driving ? "driving" : "straight"}
        id={`${id}-${driving ? "driving" : "straight"}`}
        type="line"
        paint={
          driving
            ? { "line-color": color, "line-width": 4, "line-opacity": 0.85 }
            : { "line-color": color, "line-width": 3, "line-opacity": 0.65, "line-dasharray": [2, 2] }
        }
      />
    </Source>
  );
}
