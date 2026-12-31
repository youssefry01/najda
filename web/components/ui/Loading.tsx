import { useTranslations } from "next-intl";

export default function Loading() {
  const t = useTranslations("common");
  return (
    <div role="status" className="flex min-h-[70vh] w-full items-center justify-center">
      <span className="h-10 w-10 animate-spin rounded-full border-4 border-red-700 border-t-transparent" />
      <span className="sr-only">{t("loading")}</span>
    </div>
  );
}
