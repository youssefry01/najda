"use client";

import { useState, type FormEvent, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import ConfirmDialog from "@/components/ui/ConfirmDialog";
import Sheet from "@/components/ui/Sheet";
import { useSavePhoneReport } from "@/hooks/phone-reports/usePhoneReports";
import { CATEGORY_BADGE, categoryLabel } from "@/lib/dispatch/format";
import { isCallerPhone, normalizeCallerPhone } from "@/lib/dispatch/phoneNumber";
import type { Incident, IncidentCategory } from "@/types/incident";
import LocationPicker, { type PickedPoint } from "./LocationPicker";
import NearbyIncidents from "./NearbyIncidents";

const CATEGORIES: IncidentCategory[] = ["MEDICAL", "FIRE", "POLICE"];
const MAX_DESCRIPTION = 5000;
const MAX_INJURED = 999;

const INPUT = "w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-800 px-3 py-2 text-sm aria-invalid:border-red-500";

interface PhoneReportSheetProps {
  /** Given when correcting an existing phone report. */
  incident?: Incident;
  callerPhone?: string | null;
  onClose: () => void;
  onOpenIncident: (incidentId: number) => void;
}

/** What a dispatcher writes down while someone is on the phone. In the order the questions are asked. */
export default function PhoneReportSheet({ incident, callerPhone, onClose, onOpenIncident }: PhoneReportSheetProps) {
  const t = useTranslations("phoneReport");
  const tEnums = useTranslations("enums");
  const save = useSavePhoneReport(incident?.id);

  // One id for as long as the form is open: a double click or a retry can never file the same call twice.
  const [requestId] = useState(() => crypto.randomUUID());
  const [phone, setPhone] = useState(callerPhone ?? "");
  const [numberHidden, setNumberHidden] = useState(!!incident && !callerPhone);
  const [name, setName] = useState(incident?.citizenName ?? "");
  const [category, setCategory] = useState<IncidentCategory | null>(incident?.category ?? null);
  const [description, setDescription] = useState(incident?.media.find((item) => item.mediaType === "TEXT")?.textContent ?? "");
  const [injured, setInjured] = useState(incident?.injuredCount ?? 0);
  const [address, setAddress] = useState(incident?.address ?? "");
  const [point, setPoint] = useState<PickedPoint | null>(incident ? { latitude: incident.latitude, longitude: incident.longitude } : null);
  const [touched, setTouched] = useState(false);
  const [showErrors, setShowErrors] = useState(false);
  const [confirmingDiscard, setConfirmingDiscard] = useState(false);

  const number = normalizeCallerPhone(phone);
  const errors = {
    phone: !numberHidden && !isCallerPhone(number) ? t("phoneError") : null,
    category: category === null ? t("categoryError") : null,
    description: !description.trim() ? t("descriptionError") : null,
    location: point === null ? t("locationError") : null,
  };
  const isComplete = Object.values(errors).every((error) => error === null);
  const errorOf = (field: keyof typeof errors) => (showErrors ? errors[field] : null);

  /** Remembers that something was written, so closing by accident cannot lose it. */
  function edit<T>(set: (value: T) => void) {
    return (value: T) => {
      setTouched(true);
      set(value);
    };
  }

  function handleSubmit(event: FormEvent) {
    event.preventDefault();
    if (!isComplete) {
      setShowErrors(true);
      return;
    }
    save.mutate(
      {
        category: category!,
        description: description.trim(),
        callerName: name.trim() || null,
        callerPhone: numberHidden ? null : number,
        latitude: point!.latitude,
        longitude: point!.longitude,
        address: address.trim() || null,
        injuredCount: injured,
        clientRequestId: requestId,
      },
      {
        onSuccess: (saved) => {
          onOpenIncident(saved.id);
          onClose();
        },
      },
    );
  }

  return (
    <Sheet title={incident ? t("editTitle", { id: incident.id }) : t("title")} onClose={() => (touched ? setConfirmingDiscard(true) : onClose())}>
      <form onSubmit={handleSubmit} noValidate className="flex min-h-0 flex-1 flex-col">
        <div className="flex flex-1 flex-col gap-5 overflow-y-auto px-5 py-5">
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="phone-report-phone" label={t("phone")} error={errorOf("phone")}>
              <input
                id="phone-report-phone"
                autoFocus
                type="tel"
                dir="ltr"
                value={phone}
                disabled={numberHidden}
                aria-invalid={!!errorOf("phone")}
                aria-describedby={errorOf("phone") ? "phone-report-phone-error" : undefined}
                onChange={(event) => edit(setPhone)(event.target.value)}
                className={`${INPUT} disabled:opacity-50`}
              />
              <label className="mt-1.5 flex items-center gap-2 text-xs text-slate-600 dark:text-slate-300">
                <input type="checkbox" checked={numberHidden} onChange={(event) => edit(setNumberHidden)(event.target.checked)} />
                {t("numberHidden")}
              </label>
            </Field>
            <Field id="phone-report-name" label={t("name")}>
              <input id="phone-report-name" value={name} maxLength={120} onChange={(event) => edit(setName)(event.target.value)} className={INPUT} />
            </Field>
          </div>

          <fieldset>
            <legend className="mb-1.5 text-sm font-medium">{t("category")}</legend>
            <div className="grid grid-cols-3 gap-2">
              {CATEGORIES.map((option) => (
                <label
                  key={option}
                  className={`flex cursor-pointer items-center justify-center rounded-md border-2 px-3 py-2.5 text-sm font-semibold focus-within:ring-2 focus-within:ring-blue-500 ${CATEGORY_BADGE[option]} ${category === option ? "border-current" : "border-transparent opacity-70 hover:opacity-100"}`}
                >
                  <input type="radio" name="category" className="sr-only" checked={category === option} onChange={() => edit(setCategory)(option)} />
                  {categoryLabel(tEnums, option)}
                </label>
              ))}
            </div>
            <ErrorText error={errorOf("category")} />
          </fieldset>

          <Field id="phone-report-description" label={t("description")} error={errorOf("description")}>
            <textarea
              id="phone-report-description"
              rows={4}
              value={description}
              maxLength={MAX_DESCRIPTION}
              placeholder={t("descriptionPlaceholder")}
              aria-invalid={!!errorOf("description")}
              aria-describedby={errorOf("description") ? "phone-report-description-error" : undefined}
              onChange={(event) => edit(setDescription)(event.target.value)}
              className={INPUT}
            />
          </Field>

          <Field id="phone-report-injured" label={t("injured")}>
            <input
              id="phone-report-injured"
              type="number"
              min={0}
              max={MAX_INJURED}
              value={injured}
              onChange={(event) => edit(setInjured)(Math.min(MAX_INJURED, Math.max(0, Math.trunc(Number(event.target.value)))))}
              className={`${INPUT} max-w-28`}
            />
          </Field>

          <Field id="phone-report-address" label={t("location")} error={errorOf("location")}>
            <LocationPicker point={point} address={address} onAddressChange={edit(setAddress)} onPick={edit(setPoint)} />
          </Field>

          <NearbyIncidents
            point={point}
            excludeId={incident?.id}
            onOpen={(id) => {
              onOpenIncident(id);
              onClose();
            }}
          />
        </div>

        <footer className="flex flex-col gap-2 border-t border-slate-200 dark:border-slate-800 px-5 py-4">
          {save.isError && <p role="alert" className="text-sm text-red-600 dark:text-red-400">{save.error.message}</p>}
          {showErrors && !isComplete && <p role="alert" className="text-sm text-red-600 dark:text-red-400">{t("incomplete")}</p>}
          <button type="submit" disabled={save.isPending} className="rounded-md bg-red-700 px-4 py-3 text-sm font-semibold text-white cursor-pointer hover:bg-red-800 disabled:opacity-60">
            {save.isPending ? t("saving") : incident ? t("saveChanges") : t("submit")}
          </button>
        </footer>
      </form>

      {confirmingDiscard && (
        <ConfirmDialog
          title={t("discardTitle")}
          description={t("discardText")}
          confirmLabel={t("discard")}
          tone="danger"
          onConfirm={onClose}
          onCancel={() => setConfirmingDiscard(false)}
        />
      )}
    </Sheet>
  );
}

function Field({ id, label, error, children }: { id: string; label: string; error?: string | null; children: ReactNode }) {
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-medium">{label}</label>
      {children}
      <ErrorText id={`${id}-error`} error={error} />
    </div>
  );
}

function ErrorText({ id, error }: { id?: string; error?: string | null }) {
  return error ? <p id={id} className="mt-1 text-xs font-medium text-red-600 dark:text-red-400">{error}</p> : null;
}
