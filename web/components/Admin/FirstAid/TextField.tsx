import type { InputHTMLAttributes } from "react";

interface TextFieldProps extends InputHTMLAttributes<HTMLInputElement> {
  label: string;
  error?: string | null;
}

/** A single-language value: a link, a number, a date. */
export default function TextField({ label, error, ...input }: TextFieldProps) {
  return (
    <label className="flex min-w-0 flex-col gap-1">
      <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{label}</span>
      <input
        {...input}
        aria-invalid={!!error}
        className={`w-full min-w-0 rounded-md border bg-white px-3 py-2 text-sm text-slate-900 dark:bg-slate-800 dark:text-slate-100 ${error ? "border-red-400 dark:border-red-500" : "border-slate-300 dark:border-slate-700"}`}
      />
      {error && <span className="text-xs text-red-600 dark:text-red-400">{error}</span>}
    </label>
  );
}
