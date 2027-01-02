"use client";

import { useState, type ReactNode } from "react";
import Link from "next/link";
import { useLocale, useTranslations } from "next-intl";
import { ExternalLink, Loader2, Plus } from "lucide-react";
import Loading from "@/components/ui/Loading";
import { useFirstAidEditor, useSaveFirstAid } from "@/hooks/first-aid/useFirstAid";
import { ApiError } from "@/lib/api/client";
import { isContentComplete, newPartner, newVideo, normalizeContent } from "@/lib/first-aid/draft";
import { resolveText } from "@/lib/guidance/content";
import { moveItem, removeAt } from "@/lib/guidance/draft";
import type { FirstAidContent, FirstAidDocument, FirstAidPartner, FirstAidVideo } from "@/types/firstAid";
import ItemCard from "./ItemCard";
import PartnerFields from "./PartnerFields";
import VideoFields from "./VideoFields";

/** Loads the section, hidden items included, then hands it to the editor. */
export default function FirstAidEditor() {
  const t = useTranslations("adminFirstAid");
  const { data, isError, refetch } = useFirstAidEditor();

  if (isError && !data) {
    return (
      <div className="mx-auto flex max-w-3xl flex-col items-center gap-3 px-4 py-16 text-center">
        <p role="alert" className="text-sm text-slate-600 dark:text-slate-400">{t("loadError")}</p>
        <button type="button" onClick={() => refetch()} className="cursor-pointer rounded-md bg-blue-600 px-3.5 py-2 text-sm font-medium text-white hover:bg-blue-700">{t("retry")}</button>
      </div>
    );
  }
  if (!data) return <Loading />;

  // Keyed by version: after a save (or a reload) the editor restarts from what the server holds.
  return <FirstAidForm key={data.version} document={data} onReload={() => void refetch()} />;
}

function Section({ title, hint, addLabel, onAdd, children }: { title: string; hint: string; addLabel: string; onAdd: () => void; children: ReactNode }) {
  return (
    <section className="flex flex-col gap-3">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">{title}</h2>
          <p className="text-sm text-slate-500 dark:text-slate-400">{hint}</p>
        </div>
        <button type="button" onClick={onAdd} className="flex cursor-pointer items-center gap-1.5 rounded-md border border-slate-300 px-3 py-2 text-sm font-medium text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800">
          <Plus className="h-4 w-4" />
          {addLabel}
        </button>
      </div>
      <ul className="flex flex-col gap-2">{children}</ul>
    </section>
  );
}

function FirstAidForm({ document, onReload }: { document: FirstAidDocument; onReload: () => void }) {
  const t = useTranslations("adminFirstAid");
  const locale = useLocale();
  const save = useSaveFirstAid();
  const [draft, setDraft] = useState<FirstAidContent>(() => structuredClone(document.content));

  const { videos, partners } = draft;
  const dirty = JSON.stringify(draft) !== JSON.stringify(document.content);
  const complete = isContentComplete(draft);
  const isNew = (id: string) => ![...document.content.videos, ...document.content.partners].some((item) => item.id === id);
  const setVideos = (next: FirstAidVideo[]) => setDraft((current) => ({ ...current, videos: next }));
  const setPartners = (next: FirstAidPartner[]) => setDraft((current) => ({ ...current, partners: next }));
  // By id and on the latest draft: a logo that finishes loading late must not undo what was typed meanwhile.
  const changeVideo = (id: string, changes: Partial<FirstAidVideo>) =>
    setDraft((current) => ({ ...current, videos: current.videos.map((video) => (video.id === id ? { ...video, ...changes } : video)) }));
  const changePartner = (id: string, changes: Partial<FirstAidPartner>) =>
    setDraft((current) => ({ ...current, partners: current.partners.map((partner) => (partner.id === id ? { ...partner, ...changes } : partner)) }));

  return (
    <div className="mx-auto flex max-w-4xl flex-col gap-8 px-4 py-6 sm:px-6 sm:py-8">
      <div className="sticky top-0 z-10 -mx-4 flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 bg-slate-50/95 px-4 py-3 backdrop-blur sm:-mx-6 sm:px-6 dark:border-slate-800 dark:bg-slate-950/95">
        <div>
          <h1 className="text-xl font-semibold text-slate-900 sm:text-2xl dark:text-slate-100">{t("title")}</h1>
          <Link href="/first-aid" target="_blank" className="mt-1 inline-flex items-center gap-1 text-sm text-blue-600 hover:underline dark:text-blue-400">
            {t("viewPage")}
            <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
          </Link>
        </div>
        <div className="flex items-center gap-2">
          {dirty && <span className="text-xs text-amber-700 dark:text-amber-400">{t("unsaved")}</span>}
          <button
            type="button"
            disabled={!dirty || save.isPending}
            onClick={() => setDraft(structuredClone(document.content))}
            className="cursor-pointer rounded-md px-3 py-2 text-sm text-slate-600 hover:bg-slate-100 disabled:cursor-default disabled:opacity-40 dark:text-slate-300 dark:hover:bg-slate-800"
          >
            {t("discard")}
          </button>
          <button
            type="button"
            disabled={!dirty || !complete || save.isPending}
            onClick={() => save.mutate({ baseVersion: document.version, content: normalizeContent(draft) })}
            className="flex cursor-pointer items-center gap-1.5 rounded-md bg-blue-600 px-3.5 py-2 text-sm font-medium text-white transition-colors hover:bg-blue-700 disabled:cursor-default disabled:opacity-50"
          >
            {save.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
            {save.isPending ? t("saving") : t("save")}
          </button>
        </div>
      </div>

      <p className="text-sm text-slate-500 dark:text-slate-400">{t("subtitle")}</p>
      {dirty && !complete && <p role="status" className="text-sm text-amber-700 dark:text-amber-400">{t("incomplete")}</p>}
      {save.isError && (
        <div role="alert" className="flex flex-wrap items-center gap-3 rounded-md bg-red-50 px-3 py-2 text-sm text-red-700 dark:bg-red-950/40 dark:text-red-300">
          <span>{save.error.message || t("saveError")}</span>
          {save.error instanceof ApiError && save.error.status === 409 && (
            <button type="button" onClick={onReload} className="cursor-pointer font-medium underline">{t("reload")}</button>
          )}
        </div>
      )}

      <Section title={t("videos")} hint={t("videosHint")} addLabel={t("addVideo")} onAdd={() => setVideos([...videos, newVideo()])}>
        {videos.map((video, index) => (
          <ItemCard
            key={video.id}
            title={resolveText(video.title, locale) || t("newVideo")}
            visible={video.visible}
            isFirst={index === 0}
            isLast={index === videos.length - 1}
            startOpen={isNew(video.id)}
            onVisible={(visible) => changeVideo(video.id, { visible })}
            onMove={(direction) => setVideos(moveItem(videos, index, direction))}
            onRemove={() => setVideos(removeAt(videos, index))}
          >
            <VideoFields video={video} onChange={(changes) => changeVideo(video.id, changes)} />
          </ItemCard>
        ))}
      </Section>

      <Section title={t("partners")} hint={t("partnersHint")} addLabel={t("addPartner")} onAdd={() => setPartners([...partners, newPartner()])}>
        {partners.map((partner, index) => (
          <ItemCard
            key={partner.id}
            title={resolveText(partner.name, locale) || t("newPartner")}
            visible={partner.visible}
            isFirst={index === 0}
            isLast={index === partners.length - 1}
            startOpen={isNew(partner.id)}
            onVisible={(visible) => changePartner(partner.id, { visible })}
            onMove={(direction) => setPartners(moveItem(partners, index, direction))}
            onRemove={() => setPartners(removeAt(partners, index))}
          >
            <PartnerFields partner={partner} onChange={(changes) => changePartner(partner.id, changes)} />
          </ItemCard>
        ))}
      </Section>
    </div>
  );
}
