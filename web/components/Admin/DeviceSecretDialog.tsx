"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { Check, Copy, KeyRound } from "lucide-react";

export type DeviceSecretInfo = {
  title: string;
  publicId: string;
  secret: string;
  keyVersion: number;
  note: string;
  /** Extra line under the note, e.g. until when the previous key still works. */
  detail?: string;
};

function CopyRow({ label, value }: { label: string; value: string }) {
  const t = useTranslations("devices.secret");
  const [copied, setCopied] = useState(false);

  async function copy() {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // Clipboard access can be refused; the value is selectable on screen as a fallback.
    }
  }

  return (
    <div>
      <p className="text-xs font-medium uppercase tracking-wide text-slate-400 dark:text-slate-500 mb-1">{label}</p>
      <div className="flex items-center gap-2">
        <code className="flex-1 min-w-0 break-all rounded-md border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-900 select-all dark:border-slate-700 dark:bg-slate-800 dark:text-slate-100">
          {value}
        </code>
        <button
          type="button"
          onClick={copy}
          className="shrink-0 cursor-pointer rounded-md border border-slate-300 p-2 text-slate-600 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800"
          aria-label={t("copy")}
        >
          {copied ? <Check className="h-4 w-4 text-emerald-600" /> : <Copy className="h-4 w-4" />}
        </button>
      </div>
    </div>
  );
}

/**
 * Shows a device secret exactly once. The server does not store it and cannot show it again, so this dialog cannot be
 * dismissed by a stray click or Escape: the admin has to confirm that the secret is saved.
 */
export default function DeviceSecretDialog({ info, onClose }: { info: DeviceSecretInfo; onClose: () => void }) {
  const t = useTranslations("devices.secret");
  const [saved, setSaved] = useState(false);

  return (
    <div className="fixed inset-0 z-80 flex items-end sm:items-center justify-center bg-black/50 p-0 sm:p-4">
      <div
        role="alertdialog"
        aria-modal="true"
        className="w-full sm:max-w-lg bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-t-2xl sm:rounded-xl shadow-xl p-5 flex flex-col gap-4"
      >
        <div className="flex items-center gap-2">
          <KeyRound className="h-5 w-5 text-amber-600" />
          <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">{info.title}</h3>
        </div>

        <p className="rounded-md border border-amber-300 bg-amber-50 px-3 py-2 text-sm text-amber-900 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-100">
          {t("warning")}
        </p>

        <CopyRow label={t("deviceId")} value={info.publicId} />
        <CopyRow label={t("secret")} value={info.secret} />
        <CopyRow label={t("keyVersion")} value={String(info.keyVersion)} />

        <p className="text-xs text-slate-500 dark:text-slate-400">{info.note}</p>
        {info.detail && <p className="text-xs font-medium text-slate-700 dark:text-slate-300">{info.detail}</p>}

        <label className="flex items-center gap-2 text-sm text-slate-700 dark:text-slate-300 cursor-pointer">
          <input type="checkbox" checked={saved} onChange={(e) => setSaved(e.target.checked)} className="h-4 w-4 cursor-pointer" />
          {t("confirmSaved")}
        </label>

        <button
          type="button"
          onClick={onClose}
          disabled={!saved}
          className="py-2.5 bg-blue-600 text-white text-sm font-medium rounded-md cursor-pointer hover:bg-blue-700 transition-colors disabled:cursor-not-allowed disabled:opacity-50"
        >
          {t("done")}
        </button>
      </div>
    </div>
  );
}