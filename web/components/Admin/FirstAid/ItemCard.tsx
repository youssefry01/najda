"use client";

import { useState, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { ArrowDown, ArrowUp, ChevronDown, Eye, EyeOff, Trash2 } from "lucide-react";

interface ItemCardProps {
  title: string;
  visible: boolean;
  isFirst: boolean;
  isLast: boolean;
  /** New items start opened, ready to be filled in. */
  startOpen: boolean;
  onVisible: (visible: boolean) => void;
  onMove: (direction: -1 | 1) => void;
  onRemove: () => void;
  children: ReactNode;
}

const ICON_BUTTON =
  "p-1.5 rounded-md cursor-pointer text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-30 disabled:cursor-default transition-colors";

/** One video or partner in the editor: folded to a line, with its order, visibility and removal always at hand. */
export default function ItemCard({ title, visible, isFirst, isLast, startOpen, onVisible, onMove, onRemove, children }: ItemCardProps) {
  const t = useTranslations("adminFirstAid");
  const [open, setOpen] = useState(startOpen);

  return (
    <li className="rounded-lg border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
      <div className="flex items-center gap-1 px-3 py-2">
        <button type="button" onClick={() => setOpen((value) => !value)} aria-expanded={open} className="flex min-w-0 flex-1 cursor-pointer items-center gap-2 text-start">
          <ChevronDown className={`h-4 w-4 shrink-0 text-slate-400 transition-transform ${open ? "rotate-180" : ""}`} aria-hidden="true" />
          <span className={`truncate text-sm font-medium ${visible ? "text-slate-900 dark:text-slate-100" : "text-slate-400 dark:text-slate-500"}`}>{title}</span>
        </button>
        <button type="button" onClick={() => onVisible(!visible)} aria-label={visible ? t("hide") : t("show")} title={visible ? t("hide") : t("show")} className={ICON_BUTTON}>
          {visible ? <Eye className="h-4 w-4" /> : <EyeOff className="h-4 w-4" />}
        </button>
        <button type="button" onClick={() => onMove(-1)} disabled={isFirst} aria-label={t("moveUp")} className={ICON_BUTTON}><ArrowUp className="h-4 w-4" /></button>
        <button type="button" onClick={() => onMove(1)} disabled={isLast} aria-label={t("moveDown")} className={ICON_BUTTON}><ArrowDown className="h-4 w-4" /></button>
        <button type="button" onClick={() => window.confirm(t("removeConfirm")) && onRemove()} aria-label={t("remove")} className={`${ICON_BUTTON} hover:text-red-600`}>
          <Trash2 className="h-4 w-4" />
        </button>
      </div>
      {open && <div className="flex flex-col gap-4 border-t border-slate-100 p-4 dark:border-slate-800">{children}</div>}
    </li>
  );
}
