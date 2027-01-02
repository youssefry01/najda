"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { GraduationCap } from "lucide-react";
import LocalizedField from "@/components/Admin/Guidance/LocalizedField";
import { toLogo } from "@/lib/first-aid/logo";
import { emptyText } from "@/lib/guidance/draft";
import type { FirstAidPartner } from "@/types/firstAid";
import TextField from "./TextField";

const WEB_PREFIX = "https://";

export default function PartnerFields({ partner, onChange }: { partner: FirstAidPartner; onChange: (changes: Partial<FirstAidPartner>) => void }) {
  const t = useTranslations("adminFirstAid");
  const [logoError, setLogoError] = useState(false);

  async function pickLogo(file: File | undefined) {
    if (!file) return;
    try {
      onChange({ logo: await toLogo(file) });
      setLogoError(false);
    } catch {
      setLogoError(true);
    }
  }

  return (
    <>
      <div className="flex flex-wrap items-center gap-3">
        <span className="flex h-16 w-16 items-center justify-center overflow-hidden rounded-xl bg-slate-100 text-slate-400 dark:bg-slate-800">
          {partner.logo ? (
            // eslint-disable-next-line @next/next/no-img-element
            <img src={partner.logo} alt="" className="h-full w-full object-contain" />
          ) : (
            <GraduationCap className="h-7 w-7" aria-hidden="true" />
          )}
        </span>
        <label className="cursor-pointer rounded-md border border-slate-300 px-3 py-2 text-sm font-medium text-slate-700 focus-within:ring-2 focus-within:ring-blue-500 hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800">
          {t("chooseLogo")}
          <input type="file" accept="image/png,image/jpeg,image/webp" className="sr-only" onChange={(e) => { void pickLogo(e.target.files?.[0]); e.target.value = ""; }} />
        </label>
        {partner.logo && (
          <button type="button" onClick={() => onChange({ logo: null })} className="cursor-pointer text-sm text-slate-500 hover:text-red-600">{t("removeLogo")}</button>
        )}
        {logoError && <span role="alert" className="text-xs text-red-600 dark:text-red-400">{t("logoError")}</span>}
      </div>

      <LocalizedField label={t("partnerName")} value={partner.name} onChange={(name) => onChange({ name })} />
      <LocalizedField label={t("city")} value={partner.city} onChange={(city) => onChange({ city })} />
      <LocalizedField label={t("description")} value={partner.description} multiline onChange={(description) => onChange({ description })} />
      <LocalizedField label={t("offer")} value={partner.offer ?? emptyText()} optional onChange={(offer) => onChange({ offer })} />

      <div className="grid gap-4 sm:grid-cols-2">
        <TextField label={t("offerEndsOn")} type="date" disabled={!partner.offer} value={partner.offerEndsOn ?? ""} onChange={(e) => onChange({ offerEndsOn: e.target.value || null })} />
        <TextField label={t("website")} type="url" dir="ltr" placeholder={WEB_PREFIX} value={partner.website ?? ""} onChange={(e) => onChange({ website: e.target.value })} />
        <TextField label={t("phone")} type="tel" dir="ltr" value={partner.phone ?? ""} onChange={(e) => onChange({ phone: e.target.value })} />
        <TextField label={t("whatsapp")} type="tel" dir="ltr" placeholder="+20…" value={partner.whatsapp ?? ""} onChange={(e) => onChange({ whatsapp: e.target.value })} />
      </div>
      <p className="text-xs text-slate-500 dark:text-slate-400">{t("contactHint")}</p>
    </>
  );
}
