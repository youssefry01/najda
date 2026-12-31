import type { Point } from "@/hooks/missions/useDrivingRoute";
import type { ResponseUnit } from "@/types/unit";

/** Where a unit is: its last reported position, or its home station when it has not reported one. */
export function unitPosition(
  unit: Pick<ResponseUnit, "latitude" | "longitude" | "facilityLatitude" | "facilityLongitude"> | undefined,
): Point | null {
  const latitude = unit?.latitude ?? unit?.facilityLatitude;
  const longitude = unit?.longitude ?? unit?.facilityLongitude;
  return latitude == null || longitude == null ? null : { latitude, longitude };
}
