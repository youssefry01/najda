"use client";

import { ReactNode } from "react";
import { useTranslations } from "next-intl";
import useAuth from "@/hooks/auth/useAuth";

export default function DisabledGate({ children }: { children: ReactNode }) {
  const t = useTranslations("disabledAccount");
  const tError = useTranslations("errorScreen");
  const { user, status, isProfileLoading, isProfileError } = useAuth();

  // Don't gate while auth/profile state is still unknown.
  if (status !== "authenticated" || isProfileLoading || isProfileError || !user) {
    return <>{children}</>;
  }

  if (!user.enabled) {
    return (
      <main className="flex min-h-[70vh] items-center justify-center px-6">
        <div className="w-full max-w-md space-y-4 text-center">
          <h1 className="text-2xl font-semibold text-slate-900 dark:text-slate-100">{t("title")}</h1>
          <p className="text-sm text-slate-600 dark:text-slate-300">{t("text")}</p>
          <p className="text-sm font-medium text-red-700 dark:text-red-400">{tError("emergencyNumbers")}</p>
        </div>
      </main>
    );
  }

  return <>{children}</>;
}