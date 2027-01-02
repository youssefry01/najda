"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import LocalizedField from "@/components/Admin/Guidance/LocalizedField";
import { youtubeIdOf, youtubeThumbnail } from "@/lib/first-aid/youtube";
import type { Locale } from "@/lib/locale/config";
import { LANGUAGES } from "@/lib/locale/languages";
import type { FirstAidVideo } from "@/types/firstAid";
import TextField from "./TextField";

const EXAMPLE_LINK = "https://youtu.be/…";

export default function VideoFields({ video, onChange }: { video: FirstAidVideo; onChange: (changes: Partial<FirstAidVideo>) => void }) {
  const t = useTranslations("adminFirstAid");
  const [link, setLink] = useState(video.youtubeId && `https://youtu.be/${video.youtubeId}`);

  return (
    <>
      <div className="flex flex-col gap-4 sm:flex-row">
        {video.youtubeId && (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={youtubeThumbnail(video.youtubeId)} alt="" className="aspect-video w-full rounded-md object-cover sm:w-44" />
        )}
        <div className="flex min-w-0 flex-1 flex-col gap-4">
          <TextField
            label={t("link")}
            dir="ltr"
            value={link}
            placeholder={EXAMPLE_LINK}
            error={link.trim() && !video.youtubeId ? t("linkError") : null}
            onChange={(e) => {
              setLink(e.target.value);
              onChange({ youtubeId: youtubeIdOf(e.target.value) ?? "" });
            }}
          />
          <div className="grid gap-4 sm:grid-cols-2">
            <TextField label={t("source")} value={video.source} onChange={(e) => onChange({ source: e.target.value })} />
            <label className="flex flex-col gap-1">
              <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("language")}</span>
              <select
                value={video.language}
                onChange={(e) => onChange({ language: e.target.value as Locale })}
                className="rounded-md border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100"
              >
                {LANGUAGES.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
              </select>
            </label>
          </div>
        </div>
      </div>
      <LocalizedField label={t("videoTitle")} value={video.title} onChange={(title) => onChange({ title })} />
    </>
  );
}
