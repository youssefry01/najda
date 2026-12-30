import { useDrivingRoute, type Point } from "@/hooks/missions/useDrivingRoute";
import { ROAD_CIRCUITY, estimateEtaMinutes, etaFromRoute } from "@/lib/dispatch/eta";
import { haversineKm } from "@/lib/dispatch/haversine";
import type { UnitType } from "@/types/unit";

export type { Point };

export interface Eta {
  minutes: number;
  distanceKm: number;
  /** "route": real driving route. "estimate": the road-distance model (route unavailable or still loading). */
  source: "route" | "estimate";
}

/**
 * Arrival time from `from` to `to`: the routed driving time when a route can be fetched, the road-distance
 * model otherwise -- so something sensible is always shown, and it improves as soon as the route arrives.
 */
export function useRouteEta(from: Point | null, to: Point | null, unitType?: UnitType): Eta | null {
  const { data: route } = useDrivingRoute(from && to ? { from, to } : null);

  if (!from || !to) return null;
  if (route) {
    return { minutes: etaFromRoute(route.durationMin), distanceKm: route.distanceKm, source: "route" };
  }
  const straightKm = haversineKm(from.latitude, from.longitude, to.latitude, to.longitude);
  return { minutes: estimateEtaMinutes(straightKm, unitType), distanceKm: straightKm * ROAD_CIRCUITY, source: "estimate" };
}
