"use client";

import Link from "next/link";
import { useTranslations } from "next-intl";
import { RotateCw } from "lucide-react";

interface ErrorScreenProps {
  title: string;
  description: string;
  onRetry?: () => void;
}

/** A page-sized message with a way out. Always shows the emergency numbers: someone may be here in an emergency. */
export default function ErrorScreen({ title, description, onRetry }: ErrorScreenProps) {
  const t = useTranslations("errorScreen");
  return (
    <main className="mx-auto flex min-h-[60vh] max-w-lg flex-col items-center justify-center gap-4 px-6 py-16 text-center">
      <h1 className="text-2xl font-semibold text-slate-900 dark:text-slate-100">{title}</h1>
      <p className="text-slate-600 dark:text-slate-300">{description}</p>
      <div className="mt-2 flex flex-wrap justify-center gap-3">
        {onRetry && (
          <button type="button" onClick={onRetry} className="inline-flex items-center gap-2 rounded-md bg-red-700 px-4 py-2.5 text-sm font-semibold text-white cursor-pointer hover:bg-red-800">
            <RotateCw aria-hidden className="h-4 w-4" />
            {t("retry")}
          </button>
        )}
        <Link href="/" className="rounded-md border border-slate-300 dark:border-slate-700 px-4 py-2.5 text-sm font-semibold text-slate-800 dark:text-slate-100 hover:bg-slate-50 dark:hover:bg-slate-800">
          {t("home")}
        </Link>
      </div>
      <p className="mt-4 text-sm font-medium text-red-700 dark:text-red-400">{t("emergencyNumbers")}</p>
    </main>
  );
}
