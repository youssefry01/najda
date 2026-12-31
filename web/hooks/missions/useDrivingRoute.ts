import { queryOptions, useQueries, useQuery } from "@tanstack/react-query";
import { fetchDrivingRoute } from "@/lib/dispatch/osrm";

export interface Point {
  latitude: number;
  longitude: number;
}

export interface Trip {
  from: Point;
  to: Point;
}

/** A route that could not be fetched is asked for again this often. A parked unit never moves, so nothing else would. */
export const ROUTE_RETRY_MS = 15_000;

const round = (value: number) => Math.round(value * 1000) / 1000; // ~100 m: a moving unit doesn't refetch on every update

/** One cache entry per trip, shared by every map line and arrival time that needs it. */
function drivingRouteQuery(trip: Trip | null) {
  const destination = trip && [round(trip.to.latitude), round(trip.to.longitude)];
  return queryOptions({
    queryKey: ["driving-route", destination, trip && [round(trip.from.latitude), round(trip.from.longitude)]],
    queryFn: async () => {
      const { from, to } = trip!;
      const route = await fetchDrivingRoute(from.longitude, from.latitude, to.longitude, to.latitude);
      if (!route) throw new Error("Driving route unavailable");
      return route;
    },
    enabled: !!trip,
    staleTime: Infinity,
    retry: 1,
    refetchInterval: (query) => (query.state.data ? false : ROUTE_RETRY_MS),
  });
}

/** The driving route of a trip. While the unit moves, the last route to the same place stays until the new one arrives. */
export function useDrivingRoute(trip: Trip | null) {
  const query = drivingRouteQuery(trip);
  return useQuery({
    ...query,
    placeholderData: (previous, previousQuery) =>
      JSON.stringify(previousQuery?.queryKey[1]) === JSON.stringify(query.queryKey[1]) ? previous : undefined,
  });
}

/** True when at least one trip has no driving route yet, so its line on the map is only a straight hint. */
export function useAnyRouteMissing(trips: Trip[]): boolean {
  return useQueries({ queries: trips.map(drivingRouteQuery) }).some((result) => !result.data);
}
