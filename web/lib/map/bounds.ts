import type { Point } from "@/hooks/missions/useDrivingRoute";

/** A first view that shows every point, close enough to tell them apart. */
export function viewOf(points: Point[]) {
  if (points.length === 1) return { ...points[0], zoom: 14 };
  const longitudes = points.map((point) => point.longitude);
  const latitudes = points.map((point) => point.latitude);
  return {
    bounds: [
      [Math.min(...longitudes), Math.min(...latitudes)],
      [Math.max(...longitudes), Math.max(...latitudes)],
    ] as [[number, number], [number, number]],
    fitBoundsOptions: { padding: 44, maxZoom: 15 },
  };
}
