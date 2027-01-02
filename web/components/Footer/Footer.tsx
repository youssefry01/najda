"use client"

import { useTranslations } from "next-intl";
import Link from "next/link";
import LogoIcon from "../ui/LogoIcon";
import StatusPill from "../ui/StatusPill";

export default function Footer() {
  const tLabel = useTranslations("labels");
  const t = useTranslations("footer");
  const currentYear = new Date().getUTCFullYear();

  const links = [
    { label: t("about"), href: "/about" },
    { label: t("firstAid"), href: "/first-aid" },
    { label: t("privacy"), href: "/privacy" },
    { label: t("terms"), href: "/terms" },
    { label: t("support"), href: "/support" },
  ];

  return (
    <footer className="w-full bg-(--color-bg) border-t border-[#e5e7eb] dark:border-slate-800 px-6 py-8">
      <div className="max-w-4xl mx-auto flex flex-col sm:flex-row items-center justify-between lg:gap-4 gap-6">
        <Link href="/">
          <LogoIcon />
        </Link>

        <div className="flex flex-wrap justify-center text-center gap-x-6 gap-y-3 lg:mb-0">
          {links.map((link) => (
            <Link
              key={link.href}
              href={link.href}
              className="text-xs font-semibold text-slate-500 hover:text-slate-900 transition-colors dark:text-white dark:hover:text-slate-300"
            >
              {link.label}
            </Link>
          ))}
        </div>

        <div className="flex flex-col items-center gap-3 sm:items-end">
          <StatusPill />
          <p className="lg:text-sm text-xs text-slate-500 text-text-muted">
            &copy; {currentYear} {tLabel("rights")}
          </p>
        </div>
      </div>
    </footer>
  );
}