"use client";

import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Play } from "lucide-react";
import { youtubePlayer, youtubeThumbnail } from "@/lib/first-aid/youtube";
import { resolveText } from "@/lib/guidance/content";
import { LANGUAGES } from "@/lib/locale/languages";
import type { FirstAidVideo } from "@/types/firstAid";

/** Shows YouTube's picture first: the player, and everything it loads, only arrives when someone presses play. */
export default function VideoCard({ video }: { video: FirstAidVideo }) {
  const t = useTranslations("firstAid");
  const locale = useLocale();
  const [playing, setPlaying] = useState(false);
  const title = resolveText(video.title, locale);

  return (
    <article className="flex flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white text-start dark:border-slate-800 dark:bg-slate-900">
      <div className="relative aspect-video bg-slate-900">
        {playing ? (
          <iframe
            src={youtubePlayer(video.youtubeId)}
            title={title}
            allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
            allowFullScreen
            className="absolute inset-0 h-full w-full"
          />
        ) : (
          <button
            type="button"
            onClick={() => setPlaying(true)}
            aria-label={t("play", { title })}
            className="group absolute inset-0 cursor-pointer focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-red-500 focus-visible:ring-inset"
          >
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img src={youtubeThumbnail(video.youtubeId)} alt="" loading="lazy" className="h-full w-full object-cover opacity-90 transition-opacity group-hover:opacity-100" />
            <span className="absolute inset-0 m-auto flex h-14 w-14 items-center justify-center rounded-full bg-red-600 text-white shadow-lg transition-transform motion-safe:group-hover:scale-110">
              <Play className="ms-0.5 h-6 w-6 fill-current" aria-hidden="true" />
            </span>
          </button>
        )}
      </div>
      <div className="flex flex-1 flex-col gap-2 p-4">
        <h3 className="font-semibold text-slate-900 dark:text-white">{title}</h3>
        <p className="mt-auto flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-slate-500 dark:text-slate-400">
          <span className="rounded-full bg-slate-100 px-2 py-0.5 font-medium text-slate-700 dark:bg-slate-800 dark:text-slate-300">
            {LANGUAGES.find(({ id }) => id === video.language)?.name}
          </span>
          <bdi>{video.source}</bdi>
        </p>
      </div>
    </article>
  );
}
