import { useCallback } from "react";
import { useFormatter, useNow } from "next-intl";

/** "5 min. ago" in the reader's language, kept current while the page stays open. */
export function useRelativeTime(): (iso: string) => string {
  const format = useFormatter();
  const now = useNow({ updateInterval: 30_000 });

  return useCallback(
    (iso: string) => {
      const date = new Date(iso);
      const days = (now.getTime() - date.getTime()) / 86_400_000;
      return days < 1
        ? format.relativeTime(date > now ? now : date, { now, style: "short" })
        : format.dateTime(date, { dateStyle: "medium" });
    },
    [format, now],
  );
}
