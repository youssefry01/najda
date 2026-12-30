"use client";

import { useEffect } from "react";
import { useTranslations } from "next-intl";
import ErrorScreen from "@/components/ui/ErrorScreen";

export default function PageError({ error, retry }: { error: unknown; retry: () => void }) {
  const t = useTranslations("errorScreen");
  useEffect(() => console.error(error), [error]);
  return <ErrorScreen title={t("errorTitle")} description={t("errorText")} onRetry={retry} />;
}
