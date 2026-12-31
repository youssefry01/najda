"use client";

import { useTranslations } from "next-intl";
import ErrorScreen from "@/components/ui/ErrorScreen";

export default function NotFound() {
  const t = useTranslations("errorScreen");
  return <ErrorScreen title={t("notFoundTitle")} description={t("notFoundText")} />;
}
