"use client";

import { useMemo, useState } from "react";
import { useTranslations } from "next-intl";
import { Plus, Trash2, X } from "lucide-react";
import { useUsersPage } from "@/hooks/users/useUsersPage";
import { useDebouncedValue } from "@/hooks/shared/useDebouncedValue";
import { useRegisterDevice } from "@/hooks/devices/useRegisterDevice";
import { useUpdateDevice } from "@/hooks/devices/useUpdateDevice";
import SearchableSelect from "@/components/ui/SearchableSelect";
import FacilityCoordinateFields from "./FacilityCoordinateFields";
import type { GeoPoint } from "./FacilityLocationPicker";
import { categoryLabel } from "@/lib/dispatch/format";
import { DEVICE_CAPABILITIES, DEVICE_CATEGORIES, DEVICE_CONFIG_FIELDS, type DeviceConfigKey } from "@/lib/devices/format";
import type { IncidentCategory } from "@/types/incident";
import type {
  Device,
  DeviceCapability,
  DeviceConfigOverrides,
  RegisterDeviceRequest,
  RegisterDeviceResponse,
} from "@/types/device";

const INPUT =
  "px-3 py-2 bg-white dark:bg-slate-800 border border-slate-300 dark:border-slate-700 text-slate-900 dark:text-slate-100 rounded-md text-sm";

type InputRow = { input: string; label: string };

function toggle<T>(list: T[], value: T): T[] {
  return list.includes(value) ? list.filter((v) => v !== value) : [...list, value];
}

function Chip({ active, onClick, children }: { active: boolean; onClick: () => void; children: React.ReactNode }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={active}
      className={`px-3 py-1 rounded-full text-xs font-medium border cursor-pointer transition-colors ${
        active
          ? "bg-blue-600 border-blue-600 text-white"
          : "border-slate-300 text-slate-600 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800"
      }`}
    >
      {children}
    </button>
  );
}

/**
 * Registers a device, or edits one. Creating shows the one-time secret through onRegistered. Editing sends every
 * field, and the config overrides it holds: an empty set clears them, so the device follows the global defaults again.
 */
export default function DeviceFormModal({
  device,
  onClose,
  onRegistered,
}: {
  device: Device | null;
  onClose: () => void;
  onRegistered: (response: RegisterDeviceResponse) => void;
}) {
  const t = useTranslations("devices.form");
  const tDevices = useTranslations("devices");
  const tEnums = useTranslations("enums");
  const tCommon = useTranslations("common");
  const isEditing = device !== null;

  // Who can be responsible is searched on the server: one fixed list would only ever hold the first page of users.
  const [userSearch, setUserSearch] = useState("");
  const debouncedUserSearch = useDebouncedValue(userSearch.trim(), 250);
  const { data: usersPage } = useUsersPage({ page: 0, size: 20, enabled: true, search: debouncedUserSearch || undefined });
  const register = useRegisterDevice();
  const update = useUpdateDevice();
  const mutation = isEditing ? update : register;

  const [name, setName] = useState(device?.name ?? "");
  const [siteName, setSiteName] = useState(device?.siteName ?? "");
  const [building, setBuilding] = useState(device?.building ?? "");
  const [floorLabel, setFloorLabel] = useState(device?.floorLabel ?? "");
  const [zone, setZone] = useState(device?.zone ?? "");
  const [address, setAddress] = useState(device?.address ?? "");
  const [location, setLocation] = useState<GeoPoint | null>(
    device ? { latitude: device.latitude, longitude: device.longitude } : null,
  );
  const [coordinatesValid, setCoordinatesValid] = useState(true);
  const [responsibleUserId, setResponsibleUserId] = useState<number | null>(device?.responsibleUserId ?? null);
  const [responsibleName, setResponsibleName] = useState(device?.responsibleUserName ?? "");
  const [allowed, setAllowed] = useState<IncidentCategory[]>(device?.allowedCategories ?? ["MEDICAL", "FIRE", "POLICE"]);
  const [silent, setSilent] = useState<IncidentCategory[]>(device?.silentCategories ?? []);
  const [capabilities, setCapabilities] = useState<DeviceCapability[]>(device?.capabilities ?? ["BUTTONS"]);
  const [inputs, setInputs] = useState<InputRow[]>(
    Object.entries(device?.inputLabels ?? {}).map(([input, label]) => ({ input, label })),
  );
  const [overrides, setOverrides] = useState<Record<string, string>>(
    Object.fromEntries(Object.entries(device?.configOverrides ?? {}).map(([key, value]) => [key, String(value)])),
  );
  const [problem, setProblem] = useState<string | null>(null);

  const userOptions = useMemo(
    () => (usersPage?.content ?? []).map((u) => ({ value: u.id, label: `${u.firstName} ${u.lastName}`.trim(), hint: u.email })),
    [usersPage],
  );

  function chooseResponsible(id: number | null) {
    setResponsibleUserId(id);
    // The list changes as the person types, so remember the name of whoever was picked.
    setResponsibleName(userOptions.find((o) => o.value === id)?.label ?? "");
  }

  function toggleAllowed(category: IncidentCategory) {
    const next = toggle(allowed, category);
    setAllowed(next);
    // A category the device may not report cannot be a silent one.
    setSilent((current) => current.filter((c) => next.includes(c)));
  }

  function buildOverrides(): DeviceConfigOverrides | string {
    const result: Record<string, number> = {};
    for (const { key } of DEVICE_CONFIG_FIELDS) {
      const text = (overrides[key] ?? "").trim();
      if (text === "") continue;
      const value = Number(text.replace(",", "."));
      if (!Number.isFinite(value)) return t("errors.configNumber", { field: tDevices(`config.${key}`) });
      result[key] = value;
    }
    return result as DeviceConfigOverrides;
  }

  function buildInputLabels(): Record<number, string> | string {
    const result: Record<number, string> = {};
    for (const row of inputs) {
      if (row.input.trim() === "" && row.label.trim() === "") continue;
      const number = Number(row.input);
      if (!Number.isInteger(number) || number < 0 || number > 255) return t("errors.inputNumber");
      if (row.label.trim() === "") return t("errors.inputLabel", { input: number });
      result[number] = row.label.trim();
    }
    return result;
  }

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setProblem(null);

    if (!location || !coordinatesValid) return setProblem(t("errors.location"));
    if (responsibleUserId === null) return setProblem(t("errors.responsible"));
    if (allowed.length === 0) return setProblem(t("errors.categories"));

    const config = buildOverrides();
    if (typeof config === "string") return setProblem(config);
    const inputLabels = buildInputLabels();
    if (typeof inputLabels === "string") return setProblem(inputLabels);

    const payload: RegisterDeviceRequest = {
      name: name.trim(),
      siteName: siteName.trim(),
      building: building.trim(),
      floorLabel: floorLabel.trim(),
      zone: zone.trim(),
      address: address.trim(),
      latitude: location.latitude,
      longitude: location.longitude,
      responsibleUserId,
      allowedCategories: allowed,
      silentCategories: silent,
      capabilities,
      inputLabels,
      config,
    };

    if (isEditing) update.mutate({ deviceId: device.id, payload }, { onSuccess: onClose });
    else register.mutate(payload, { onSuccess: (response) => onRegistered(response) });
  }

  return (
    <div className="fixed inset-0 z-60 flex items-end sm:items-center justify-center bg-black/40 p-0 sm:p-4" onClick={onClose}>
      <div
        onClick={(e) => e.stopPropagation()}
        className="w-full sm:max-w-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-t-2xl sm:rounded-xl shadow-xl max-h-[90vh] overflow-y-auto"
      >
        <div className="flex items-center justify-between px-5 py-4 border-b border-slate-200 dark:border-slate-800 sticky top-0 bg-white dark:bg-slate-900 z-10">
          <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            {isEditing ? t("editTitle", { id: device.publicId }) : t("createTitle")}
          </h3>
          <button type="button" onClick={onClose} aria-label={tCommon("cancel")} className="p-1.5 rounded-md cursor-pointer text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors">
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-5 flex flex-col gap-5">
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="flex flex-col gap-1.5 sm:col-span-2">
              <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("name")}</span>
              <input value={name} onChange={(e) => setName(e.target.value)} required maxLength={120} placeholder={t("namePlaceholder")} className={INPUT} />
            </label>
            <label className="flex flex-col gap-1.5">
              <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("siteName")}</span>
              <input value={siteName} onChange={(e) => setSiteName(e.target.value)} required maxLength={120} className={INPUT} />
            </label>
            <label className="flex flex-col gap-1.5">
              <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("building")}</span>
              <input value={building} onChange={(e) => setBuilding(e.target.value)} maxLength={120} className={INPUT} />
            </label>
            <label className="flex flex-col gap-1.5">
              <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("floor")}</span>
              <input value={floorLabel} onChange={(e) => setFloorLabel(e.target.value)} maxLength={40} className={INPUT} />
            </label>
            <label className="flex flex-col gap-1.5">
              <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("zone")}</span>
              <input value={zone} onChange={(e) => setZone(e.target.value)} maxLength={120} className={INPUT} />
            </label>
            <label className="flex flex-col gap-1.5 sm:col-span-2">
              <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("address")}</span>
              <input value={address} onChange={(e) => setAddress(e.target.value)} maxLength={255} className={INPUT} />
            </label>
          </div>

          <div className="flex flex-col gap-1.5">
            <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("location")}</span>
            <p className="text-xs text-slate-500 dark:text-slate-400">{t("locationHint")}</p>
            <FacilityCoordinateFields value={location} onChange={setLocation} onValidityChange={setCoordinatesValid} />
          </div>

          <div className="flex flex-col gap-1.5">
            <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("responsible")}</span>
            <p className="text-xs text-slate-500 dark:text-slate-400">{t("responsibleHint")}</p>
            <SearchableSelect options={userOptions} value={responsibleUserId} onChange={chooseResponsible} selectedLabel={responsibleName} onSearchChange={setUserSearch} showNone={false} placeholder={t("responsiblePlaceholder")} />
          </div>

          <div className="flex flex-col gap-1.5">
            <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("allowed")}</span>
            <div className="flex flex-wrap gap-2">
              {DEVICE_CATEGORIES.map((c) => (
                <Chip key={c} active={allowed.includes(c)} onClick={() => toggleAllowed(c)}>
                  {categoryLabel(tEnums, c)}
                </Chip>
              ))}
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("silent")}</span>
            <p className="text-xs text-slate-500 dark:text-slate-400">{t("silentHint")}</p>
            <div className="flex flex-wrap gap-2">
              {DEVICE_CATEGORIES.filter((c) => allowed.includes(c)).map((c) => (
                <Chip key={c} active={silent.includes(c)} onClick={() => setSilent(toggle(silent, c))}>
                  {categoryLabel(tEnums, c)}
                </Chip>
              ))}
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("capabilities")}</span>
            <div className="flex flex-wrap gap-2">
              {DEVICE_CAPABILITIES.map((c) => (
                <Chip key={c} active={capabilities.includes(c)} onClick={() => setCapabilities(toggle(capabilities, c))}>
                  {tDevices(`capability.${c}`)}
                </Chip>
              ))}
            </div>
          </div>

          <div className="flex flex-col gap-2">
            <span className="text-sm font-medium text-slate-700 dark:text-slate-300">{t("inputs")}</span>
            <p className="text-xs text-slate-500 dark:text-slate-400">{t("inputsHint")}</p>
            {inputs.map((row, index) => (
              <div key={index} className="flex items-center gap-2">
                <input
                  value={row.input}
                  onChange={(e) => setInputs(inputs.map((r, i) => (i === index ? { ...r, input: e.target.value } : r)))}
                  inputMode="numeric"
                  placeholder={t("inputNumber")}
                  aria-label={t("inputNumber")}
                  className={`${INPUT} w-24`}
                />
                <input
                  value={row.label}
                  onChange={(e) => setInputs(inputs.map((r, i) => (i === index ? { ...r, label: e.target.value } : r)))}
                  maxLength={100}
                  placeholder={t("inputLabel")}
                  aria-label={t("inputLabel")}
                  className={`${INPUT} flex-1 min-w-0`}
                />
                <button type="button" onClick={() => setInputs(inputs.filter((_, i) => i !== index))} aria-label={tCommon("delete")} className="p-2 rounded-md cursor-pointer text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800">
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
            <button type="button" onClick={() => setInputs([...inputs, { input: "", label: "" }])} className="flex items-center gap-1.5 self-start cursor-pointer text-sm text-blue-600 dark:text-blue-400 hover:underline">
              <Plus className="h-4 w-4" /> {t("addInput")}
            </button>
          </div>

          <details className="rounded-md border border-slate-200 dark:border-slate-800 p-3">
            <summary className="cursor-pointer text-sm font-medium text-slate-700 dark:text-slate-300">{t("advanced")}</summary>
            <p className="mt-2 text-xs text-slate-500 dark:text-slate-400">{t("advancedHint")}</p>
            <div className="mt-3 grid gap-3 sm:grid-cols-2">
              {DEVICE_CONFIG_FIELDS.map(({ key, unit }) => (
                <label key={key} className="flex flex-col gap-1">
                  <span className="text-xs font-medium text-slate-600 dark:text-slate-300">
                    {tDevices(`config.${key}`)} {unit && <span className="text-slate-400">({unit})</span>}
                  </span>
                  <input
                    value={overrides[key] ?? ""}
                    onChange={(e) => setOverrides((current) => ({ ...current, [key]: e.target.value }))}
                    inputMode="decimal"
                    placeholder={device ? String(device.config[key as DeviceConfigKey]) : t("default")}
                    className={INPUT}
                  />
                </label>
              ))}
            </div>
          </details>

          {(problem || mutation.isError) && (
            <p role="alert" className="text-sm text-red-600 dark:text-red-400">
              {problem ?? (mutation.error instanceof Error ? mutation.error.message : t("saveFailed"))}
            </p>
          )}

          <button
            type="submit"
            disabled={mutation.isPending}
            className="py-2.5 bg-blue-600 text-white text-sm font-medium rounded-md cursor-pointer hover:bg-blue-700 transition-colors disabled:opacity-50"
          >
            {mutation.isPending ? t("saving") : isEditing ? tCommon("save") : t("create")}
          </button>
        </form>
      </div>
    </div>
  );
}