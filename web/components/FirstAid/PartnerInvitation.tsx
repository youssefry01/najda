import Link from "next/link";
import { useTranslations } from "next-intl";
import { Check, GraduationCap, MapPin, Tag } from "lucide-react";

const POINTS = ["point1", "point2", "point3"] as const;

/** For training centres: what a listing looks like, and how to get one. The sample names no real or invented centre. */
export default function PartnerInvitation() {
  const t = useTranslations("firstAid.invitation");

  return (
    <div className="grid items-center gap-8 rounded-3xl bg-slate-950 p-6 text-start text-white sm:p-10 lg:grid-cols-2">
      <div>
        <h3 className="text-2xl font-bold">{t("title")}</h3>
        <p className="mt-3 leading-7 text-slate-300">{t("description")}</p>
        <ul className="mt-5 flex flex-col gap-2.5 text-sm text-slate-200">
          {POINTS.map((point) => (
            <li key={point} className="flex items-start gap-2">
              <Check className="mt-0.5 h-4 w-4 shrink-0 text-red-400" aria-hidden="true" />
              {t(point)}
            </li>
          ))}
        </ul>
        <Link href="/support" className="mt-7 inline-block rounded-lg bg-red-600 px-6 py-3 font-semibold text-white transition-colors hover:bg-red-500">
          {t("contact")}
        </Link>
      </div>

      <figure>
        <div className="flex flex-col gap-4 rounded-2xl bg-white p-5 text-slate-900 shadow-xl dark:bg-slate-900 dark:text-white">
          <div className="flex items-center gap-3">
            <span className="flex h-14 w-14 shrink-0 items-center justify-center rounded-xl bg-red-50 text-red-600 dark:bg-red-950/50 dark:text-red-400">
              <GraduationCap className="h-7 w-7" aria-hidden="true" />
            </span>
            <div>
              <p className="font-semibold">{t("sampleName")}</p>
              <p className="flex items-center gap-1 text-sm text-slate-500 dark:text-slate-400">
                <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                {t("sampleCity")}
              </p>
            </div>
          </div>
          <p className="text-sm leading-6 text-slate-600 dark:text-slate-300">{t("sampleDescription")}</p>
          <p className="flex items-center gap-2 rounded-xl bg-emerald-50 px-3 py-2.5 text-sm font-semibold text-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-300">
            <Tag className="h-4 w-4 shrink-0" aria-hidden="true" />
            {t("sampleOffer")}
          </p>
        </div>
        <figcaption className="mt-3 text-center text-xs text-slate-400">{t("sampleCaption")}</figcaption>
      </figure>
    </div>
  );
}
