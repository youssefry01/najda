"use client";

import { useTranslations } from "next-intl";
import { useAnyRouteMissing, type Trip } from "@/hooks/missions/useDrivingRoute";

/** Shown on a map while a dashed line stands in for a driving route that is loading or unavailable. */
export default function ApproximateRouteNote({ trips }: { trips: Trip[] }) {
  const t = useTranslations("missionRouteMap");
  if (!useAnyRouteMissing(trips)) return null;
  return (
    <p className="text-[11px] text-white bg-black/60 px-1.5 py-0.5 rounded" role="status">
      {t("approximate")}
    </p>
  );
}
