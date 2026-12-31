import { ArrowLeft } from "lucide-react";

/** On a small screen the list and the open incident take turns: this returns to the list. */
export default function BackToListButton({ label, onClick }: { label: string; onClick: () => void }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex w-full items-center gap-2 border-b border-slate-200 dark:border-slate-800 px-4 py-2.5 text-sm font-medium cursor-pointer text-slate-700 dark:text-slate-200 lg:hidden"
    >
      <ArrowLeft aria-hidden className="h-4 w-4 rtl:rotate-180" />
      {label}
    </button>
  );
}
