"use client";

import Link from "next/link";
import { useTranslations } from "next-intl";
import VideoCard from "@/components/FirstAid/VideoCard";
import { useFirstAid } from "@/hooks/first-aid/useFirstAid";

export default function FirstAidSection() {
  const t = useTranslations("landing.firstAid");
  const { data } = useFirstAid();
  const video = data?.content.videos[0];

  return (
    <section id="first-aid" className="bg-white py-16 transition-colors duration-300 sm:py-24 dark:bg-slate-950">
      <div className={`mx-auto grid max-w-6xl items-center gap-10 px-4 sm:px-6 ${video ? "text-center lg:grid-cols-2 lg:text-start" : "max-w-4xl text-center"}`}>
        <div>
          <p className="text-xs font-semibold uppercase tracking-[0.2em] text-red-600 sm:text-sm sm:tracking-[0.3em] dark:text-red-400">{t("eyebrow")}</p>
          <h2 className="mt-3 text-3xl font-bold text-slate-900 sm:mt-4 sm:text-5xl dark:text-white">{t("title")}</h2>
          <p className="mt-4 text-base text-slate-600 sm:mt-6 sm:text-lg dark:text-slate-300">{t("description")}</p>
          <Link href="/first-aid" className="mt-8 inline-block rounded-lg bg-red-600 px-8 py-4 font-semibold text-white shadow-md transition hover:bg-red-500">
            {t("action")}
          </Link>
        </div>
        {video && <VideoCard video={video} />}
      </div>
    </section>
  );
}
