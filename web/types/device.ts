import type { IncidentCategory } from "./incident";

/** Mirrors the backend's DeviceStatus. */
export type DeviceStatus = "PROVISIONED" | "ACTIVE" | "DISABLED" | "RETIRED";

/** What a unit has fitted. Informational. */
export type DeviceCapability = "BUTTONS" | "HEAT" | "SMOKE" | "FLAME" | "PANEL" | "TAMPER";

export type DeviceEventType =
  | "BUTTON" | "AUTO_FIRE" | "PANEL_ALARM" | "CANCEL" | "TEST"
  | "PRE_ALARM" | "TAMPER" | "PROBE_FAULT" | "PANEL_FAULT" | "SENSOR_FAULT";

export type DeviceEventOutcome =
  | "INCIDENT_CREATED" | "ALREADY_ACTIVE" | "INCIDENT_CANCELLED" | "TEST" | "RECORDED" | "REJECTED";

/** Flat sensor readings, exactly as the unit sent them (tempC, smoke, flame...). */
export type DeviceReadings = Record<string, number | boolean | string>;

/** The config a unit runs with: global defaults overridden by this device's own settings. */
export interface DeviceConfig {
  holdMs: number;
  cancelHoldMs: number;
  cancelWindowSec: number;
  heartbeatSec: number;
  heatFixedC: number;
  heatRiseCPerMin: number;
  heatConfirmSec: number;
  smokeFactor: number;
  flameSamples: number;
  twoOfThreeWindowSec: number;
  preAlarmSec: number;
  silentCategories: IncidentCategory[];
  testMode: boolean;
  configVersion: number;
}

/** The numbers an admin may override for one device. Anything left out follows the global default. */
export type DeviceConfigOverrides = Partial<
  Omit<DeviceConfig, "silentCategories" | "testMode" | "configVersion">
>;

export interface DeviceHealth {
  online: boolean;
  lastSeenAt: string;
  batteryPercent: number | null;
  rssi: number | null;
  firmwareVersion: string | null;
  uptimeSeconds: number | null;
  tamper: boolean;
  faults: string[];
  readings: DeviceReadings;
  queueDepth: number | null;
  configVersion: number | null;
}

export interface Device {
  id: number;
  /** The id printed on the unit, e.g. NJD-KIT-000123. */
  publicId: string;
  name: string;
  siteName: string;
  building: string | null;
  floorLabel: string | null;
  zone: string | null;
  address: string | null;
  latitude: number;
  longitude: number;
  responsibleUserId: number;
  responsibleUserName: string;
  status: DeviceStatus;
  testMode: boolean;
  allowedCategories: IncidentCategory[];
  silentCategories: IncidentCategory[];
  capabilities: DeviceCapability[];
  /** Panel or sensor input number to zone label. JSON keys arrive as strings. */
  inputLabels: Record<string, string>;
  keyVersion: number;
  config: DeviceConfig;
  configOverrides: DeviceConfigOverrides;
  createdAt: string;
  updatedAt: string;
  disabledAt: string | null;
  disabledReason: string | null;
  /** Null until the unit has reported for the first time. */
  health: DeviceHealth | null;
  falseAlarmsLast30Days: number;
}

export interface DeviceEventSummary {
  eventId: string;
  type: DeviceEventType;
  category: IncidentCategory | null;
  outcome: DeviceEventOutcome;
  detail: string | null;
  incidentId: number | null;
  receivedAt: string;
  triggeredAt: string;
  readings: DeviceReadings;
}

export interface DeviceDetail {
  device: Device;
  recentEvents: DeviceEventSummary[];
}

export interface RegisterDeviceRequest {
  name: string;
  siteName: string;
  building?: string;
  floorLabel?: string;
  zone?: string;
  address?: string;
  latitude: number;
  longitude: number;
  responsibleUserId: number;
  allowedCategories: IncidentCategory[];
  silentCategories?: IncidentCategory[];
  capabilities?: DeviceCapability[];
  inputLabels?: Record<number, string>;
  config?: DeviceConfigOverrides;
}

/** A field left out is unchanged. An empty `config` clears the device's overrides. */
export type UpdateDeviceRequest = Partial<RegisterDeviceRequest>;

/** Returned once: the secret is not stored anywhere and cannot be shown again. */
export interface RegisterDeviceResponse {
  device: Device;
  secret: string;
  keyVersion: number;
  note: string;
}

export interface RotateKeyResponse {
  secret: string;
  keyVersion: number;
  /** The previous key keeps working until this moment, so a unit in the field is not locked out. */
  previousKeyValidUntil: string;
  note: string;
}

export type DeviceAction = "activate" | "disable" | "enable" | "retire";