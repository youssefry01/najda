"use client";

import Link from "next/link";
import { useLocale, useTranslations } from "next-intl";
import { Bandage, Flame, HeartPulse, Phone, Wind, type LucideIcon } from "lucide-react";
import PartnerCard from "@/components/FirstAid/PartnerCard";
import PartnerInvitation from "@/components/FirstAid/PartnerInvitation";
import VideoCard from "@/components/FirstAid/VideoCard";
import { useFirstAid } from "@/hooks/first-aid/useFirstAid";
import { LANGUAGES } from "@/lib/locale/languages";

const TOPICS: { key: "cpr" | "choking" | "bleeding" | "burns"; Icon: LucideIcon }[] = [
  { key: "cpr", Icon: HeartPulse },
  { key: "choking", Icon: Wind },
  { key: "bleeding", Icon: Bandage },
  { key: "burns", Icon: Flame },
];

function SectionTitle({ title, description }: { title: string; description: string }) {
  return (
    <div className="mb-8 max-w-3xl">
      <h2 className="text-2xl font-bold text-slate-900 sm:text-3xl dark:text-white">{title}</h2>
      <p className="mt-2 leading-7 text-slate-600 dark:text-slate-300">{description}</p>
    </div>
  );
}

export default function FirstAidPage() {
  const t = useTranslations("firstAid");
  const locale = useLocale();
  const dir = LANGUAGES.find(({ id }) => id === locale)?.dir ?? "ltr";
  const { data, isPending } = useFirstAid();
  const videos = data?.content.videos ?? [];
  const partners = data?.content.partners ?? [];

  return (
    <main className="min-h-screen bg-slate-50 transition-colors dark:bg-slate-950" dir={dir}>
      <section className="bg-slate-950 py-16 text-center text-white sm:py-20">
        <div className="mx-auto max-w-4xl px-4 sm:px-6">
          <p className="text-xs font-semibold uppercase tracking-[0.2em] text-red-400 sm:text-sm sm:tracking-[0.3em]">{t("eyebrow")}</p>
          <h1 className="mt-4 text-3xl font-bold sm:text-5xl">{t("title")}</h1>
          <p className="mx-auto mt-6 max-w-2xl text-base leading-7 text-slate-300 sm:text-lg sm:leading-8">{t("description")}</p>
        </div>
      </section>

      <div className="mx-auto flex max-w-6xl flex-col gap-16 px-4 py-12 sm:px-6 sm:py-16">
        {(isPending || videos.length > 0) && (
          <section>
            <SectionTitle title={t("videosTitle")} description={t("videosDescription")} />
            <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
              {isPending
                ? [0, 1, 2].map((index) => <div key={index} className="aspect-4/3 animate-pulse rounded-2xl bg-slate-200 dark:bg-slate-900" />)
                : videos.map((video) => <VideoCard key={video.id} video={video} />)}
            </div>
            <p className="mt-6 flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-900 dark:border-red-900/60 dark:bg-red-950/30 dark:text-red-200">
              <Phone className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              {t("numberNote")}
            </p>
          </section>
        )}

        <section>
          <SectionTitle title={t("topicsTitle")} description={t("topicsDescription")} />
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {TOPICS.map(({ key, Icon }) => (
              <li key={key} className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900">
                <span className="flex h-11 w-11 items-center justify-center rounded-xl bg-red-100 text-red-600 dark:bg-red-950/50 dark:text-red-400">
                  <Icon className="h-5 w-5" aria-hidden="true" />
                </span>
                <h3 className="mt-4 font-semibold text-slate-900 dark:text-white">{t(`topics.${key}Title`)}</h3>
                <p className="mt-1.5 text-sm leading-6 text-slate-600 dark:text-slate-300">{t(`topics.${key}Body`)}</p>
              </li>
            ))}
          </ul>
        </section>

        <section id="partners">
          <SectionTitle title={t("partnersTitle")} description={t("partnersDescription")} />
          {partners.length > 0 && (
            <>
              <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
                {partners.map((partner) => <PartnerCard key={partner.id} partner={partner} />)}
              </div>
              <p className="mb-10 mt-4 text-xs text-slate-500 dark:text-slate-400">{t("partnerNote")}</p>
            </>
          )}
          <PartnerInvitation />
        </section>

        <section className="text-center">
          <h2 className="text-2xl font-bold text-slate-900 dark:text-white">{t("readyTitle")}</h2>
          <p className="mx-auto mt-3 max-w-2xl leading-7 text-slate-600 dark:text-slate-300">{t("readyDescription")}</p>
          <Link href="/become-a-responder" className="mt-6 inline-block rounded-lg bg-red-600 px-6 py-3 font-semibold text-white transition-colors hover:bg-red-500">
            {t("readyAction")}
          </Link>
        </section>
      </div>
    </main>
  );
}
