"use client";

import { useLocale, useTranslations } from "next-intl";
import { ExternalLink, GraduationCap, MapPin, MessageCircle, Phone, Tag } from "lucide-react";
import { resolveText } from "@/lib/guidance/content";
import type { FirstAidPartner } from "@/types/firstAid";

const ACTION =
  "inline-flex items-center gap-1.5 rounded-lg border border-slate-300 px-3 py-2 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800";

export default function PartnerCard({ partner }: { partner: FirstAidPartner }) {
  const t = useTranslations("firstAid");
  const locale = useLocale();
  const offer = resolveText(partner.offer, locale);

  return (
    <article className="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-5 text-start dark:border-slate-800 dark:bg-slate-900">
      <div className="flex items-center gap-3">
        <span className="flex h-14 w-14 shrink-0 items-center justify-center overflow-hidden rounded-xl bg-slate-100 text-slate-400 dark:bg-slate-800">
          {partner.logo ? (
            // eslint-disable-next-line @next/next/no-img-element
            <img src={partner.logo} alt="" className="h-full w-full object-contain" />
          ) : (
            <GraduationCap className="h-7 w-7" aria-hidden="true" />
          )}
        </span>
        <div className="min-w-0">
          <h3 className="wrap-break-word font-semibold text-slate-900 dark:text-white">{resolveText(partner.name, locale)}</h3>
          <p className="flex items-center gap-1 text-sm text-slate-500 dark:text-slate-400">
            <MapPin className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            {resolveText(partner.city, locale)}
          </p>
        </div>
      </div>

      <p className="whitespace-pre-line text-sm leading-6 text-slate-600 dark:text-slate-300">{resolveText(partner.description, locale)}</p>

      {offer && (
        <div className="flex items-start gap-2 rounded-xl bg-emerald-50 px-3 py-2.5 text-sm text-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-300">
          <Tag className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <p>
            <span className="font-semibold">{offer}</span>
            {partner.offerEndsOn && (
              <span className="block text-xs">
                {t("offerEnds", { date: new Date(`${partner.offerEndsOn}T12:00:00`).toLocaleDateString(locale, { dateStyle: "long" }) })}
              </span>
            )}
          </p>
        </div>
      )}

      <div className="mt-auto flex flex-wrap gap-2">
        {partner.website && (
          <a href={partner.website} target="_blank" rel="noopener noreferrer sponsored" className={ACTION}>
            <ExternalLink className="h-4 w-4" aria-hidden="true" />
            {t("website")}
          </a>
        )}
        {partner.phone && (
          <a href={`tel:${partner.phone.replaceAll(" ", "")}`} className={ACTION}>
            <Phone className="h-4 w-4" aria-hidden="true" />
            <bdi dir="ltr">{partner.phone}</bdi>
          </a>
        )}
        {partner.whatsapp && (
          <a href={`https://wa.me/${partner.whatsapp.replace("+", "")}`} target="_blank" rel="noopener noreferrer" className={ACTION}>
            <MessageCircle className="h-4 w-4" aria-hidden="true" />
            {t("whatsapp")}
          </a>
        )}
      </div>
    </article>
  );
}
