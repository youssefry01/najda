"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { Hand, UserCheck, UserRound } from "lucide-react";
import useAuth from "@/hooks/auth/useAuth";
import { useIncidentOwnership } from "@/hooks/dispatch/useIncidentOwnership";
import { useRelativeTime } from "@/hooks/shared/useRelativeTime";
import type { Incident } from "@/types/incident";

const MAX_REASON = 200;

const BUTTON = "shrink-0 px-3 py-1.5 rounded-md text-sm font-medium cursor-pointer transition-colors disabled:opacity-50";

/** Who handles this incident, and the one button that changes it. */
export default function OwnershipBar({ incident }: { incident: Incident }) {
  const t = useTranslations("ownership");
  const tCommon = useTranslations("common");
  const { user } = useAuth();
  const ownership = useIncidentOwnership(incident.id);
  const relativeTime = useRelativeTime();
  const [reason, setReason] = useState<string | null>(null);

  const { owner } = incident;
  const isMine = owner?.id === user?.id;

  const [Icon, tone, text] = !owner
    ? ([Hand, "border-red-300 dark:border-red-900 bg-red-50 dark:bg-red-950/30 text-red-800 dark:text-red-200", t("nobody")] as const)
    : isMine
      ? ([UserCheck, "border-emerald-300 dark:border-emerald-900 bg-emerald-50 dark:bg-emerald-950/30 text-emerald-800 dark:text-emerald-200", t("mine")] as const)
      : ([UserRound, "border-sky-300 dark:border-sky-900 bg-sky-50 dark:bg-sky-950/30 text-sky-900 dark:text-sky-100", t("other", { name: owner.name, since: relativeTime(owner.since) })] as const);

  return (
    <section aria-label={t("label")} className={`flex flex-col gap-3 rounded-lg border px-3 py-2.5 ${tone}`}>
      <div className="flex items-center gap-2.5">
        <Icon aria-hidden className="h-5 w-5 shrink-0" />
        <p className="flex-1 text-sm font-medium">{text}</p>
        {!owner && (
          <button type="button" onClick={() => ownership.mutate({ kind: "take" })} disabled={ownership.isPending} className={`${BUTTON} bg-red-700 text-white hover:bg-red-800`}>
            {t("take")}
          </button>
        )}
        {isMine && owner && (
          <button type="button" onClick={() => ownership.mutate({ kind: "release" })} disabled={ownership.isPending} className={`${BUTTON} border border-emerald-400 dark:border-emerald-800 hover:bg-emerald-100 dark:hover:bg-emerald-900/40`}>
            {t("release")}
          </button>
        )}
        {owner && !isMine && reason === null && (
          <button type="button" onClick={() => setReason("")} className={`${BUTTON} border border-sky-400 dark:border-sky-800 hover:bg-sky-100 dark:hover:bg-sky-900/40`}>
            {t("takeOver")}
          </button>
        )}
      </div>

      {owner && !isMine && reason !== null && (
        <form
          className="flex flex-col gap-2"
          onSubmit={(event) => {
            event.preventDefault();
            ownership.mutate({ kind: "take-over", reason: reason.trim() }, { onSuccess: () => setReason(null) });
          }}
        >
          <label className="flex flex-col gap-1 text-xs">
            {t("reasonLabel", { name: owner.name })}
            <input
              autoFocus
              value={reason}
              maxLength={MAX_REASON}
              onChange={(event) => setReason(event.target.value)}
              className="rounded-md border border-sky-300 dark:border-sky-800 bg-white dark:bg-slate-900 px-3 py-2 text-sm text-slate-900 dark:text-slate-100"
            />
          </label>
          <div className="flex gap-2">
            <button type="submit" disabled={!reason.trim() || ownership.isPending} className={`${BUTTON} bg-sky-700 text-white hover:bg-sky-800`}>
              {t("confirmTakeOver")}
            </button>
            <button type="button" onClick={() => setReason(null)} className={BUTTON}>{tCommon("cancel")}</button>
          </div>
        </form>
      )}

      {ownership.isError && <p role="alert" className="text-xs font-medium text-red-700 dark:text-red-300">{ownership.error.message}</p>}
    </section>
  );
}
