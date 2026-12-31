import type { UnitType } from "./unit";
export type IncidentCategory = "MEDICAL" | "POLICE" | "FIRE";
export type LocationSource = "GPS" | "MANUAL_PIN" | "FIXED_INSTALLATION" | "DISPATCHER_PIN";
/** Who raised an incident: a person through the app, or a registered hardware device. */
export type IncidentSource = "CITIZEN_APP" | "SENSOR_DEVICE" | "PHONE_CALL";
export type DeviceTriggerType = "BUTTON" | "AUTO_FIRE" | "PANEL_ALARM";

/** What dispatch needs to judge an incident raised by hardware. Absent for an incident a citizen reported. */
export interface DeviceIncidentInfo {
  deviceId: number;
  /** The unit's name and its registered place, as one line. */
  label: string;
  triggerType: DeviceTriggerType;
  /** Sensor readings at the moment of the event (tempC, smoke, flame...). */
  readings: Record<string, number | boolean | string>;
}
export type IncidentStatus =
  | "NEW" | "AI_PROCESSED" | "DISPATCHER_REVIEW" | "ASSIGNED" | "IN_PROGRESS" | "RESOLVED" | "CANCELLED";
export type AiPriority = "CRITICAL" | "HIGH" | "MEDIUM" | "LOW";

/** Levels of the emergency triage model; NONE = nothing urgent found for that service. */
export type TriageLevel = AiPriority | "NONE";
export type TriageService = "ambulance" | "fire" | "police";

export interface AiTriageServiceLevel {
  service: TriageService;
  unitType: UnitType;
  level: TriageLevel;
  /** True when this unit type is worth sending now (level HIGH or CRITICAL). */
  recommended: boolean;
  recommendation: string | null;
  /** Flag -> the exact words of the report it was read from. */
  evidence: Record<string, string>;
}

/** The AI team's emergency model triage of an incident. Advisory only: the dispatcher decides. */
export interface AiTriage {
  overallLevel: TriageLevel;
  /** Always ambulance, fire, police in that order. */
  services: AiTriageServiceLevel[];
  recommendedUnitTypes: UnitType[];
  ambulanceSendRecommended: boolean;
  questionsToAsk: string[];
  needsHumanReview: boolean;
  reviewReasons: string[];
  model: string | null;
  rulesVersion: string | null;
  analyzedAt: string | null;
}
export type MediaType = "PHOTO" | "VIDEO" | "AUDIO" | "TEXT";
export type TranscriptStatus = "PENDING" | "PROCESSING" | "DONE" | "FAILED";

export interface IncidentMedia {
  id: number;
  mediaType: MediaType;
  textContent: string | null;
  uploadedAt: string;
  updatedAt: string | null;
  /** Machine-extracted text: the speech transcript for AUDIO / VIDEO, a short description for PHOTO. Null until ready.
   *  Always show it labelled as automatic: it can contain errors. */
  transcript?: string | null;
  /** Null when the attachment isn't analysed (TEXT, or the feature is off on the server). */
  transcriptStatus?: TranscriptStatus | null;
  /** Language detected in a voice note / video (ISO 639-1, e.g. "ar"). Null for photos and when unknown. */
  transcriptLanguage?: string | null;
  /** Arabic version of a photo's description (`transcript` is its English original). Null for audio / video. */
  transcriptAr?: string | null;
}

export type CancellationCategory =
  | "SUBMITTED_BY_MISTAKE" | "SITUATION_RESOLVED" | "GOT_HELP_ELSEWHERE" | "DUPLICATE_REPORT" | "OTHER";

/** Who the emergency is about. For OTHER the reporter's medical profile never applies. */
export type ReportedFor = "SELF" | "OTHER";

export interface Incident {
  id: number;
  /** Null for a phone report: the caller has no account. */
  citizenId: number | null;
  /** For a phone report the name the caller gave, or null. Show it through `useReporterName`. */
  citizenName: string | null;
  category: IncidentCategory;
  latitude: number;
  longitude: number;
  address: string | null;
  locationSource: LocationSource;
  source?: IncidentSource;
  /** Set only when source is SENSOR_DEVICE. */
  device?: DeviceIncidentInfo | null;
  /** Set only for an incident a dispatcher took over the phone. */
  phoneReport?: { takenBy: string } | null;
  /** The dispatcher handling it; null while it waits for one. */
  owner?: { id: number; name: string; since: string } | null;
  injuredCount: number;
  status: IncidentStatus;
  aiPriority: AiPriority | null;
  aiConfidence: number | null;
  aiSuggestedDuplicateOfId: number | null;
  aiDuplicateConfidence: number | null;
  media: IncidentMedia[];
  createdAt: string;
  cancellationCategory: CancellationCategory | null;
  cancellationReason: string | null;
  cancelledAt: string | null;
  falseReportType: FalseReportType | null;
  reportedFor?: ReportedFor;
  falseReportMarkedAt: string | null;
  /** Null until the emergency model has analysed the incident (about 2 minutes after the quick priority). */
  aiTriage?: AiTriage | null;
}

export interface SubmitIncidentRequest {
  category: IncidentCategory;
  textMessage: string | null;
  latitude: number;
  longitude: number;
  locationSource: LocationSource;
  injuredCount: number;
  /** Only has an effect for users who've consented on their medical profile; false = "this report is for someone else". */
  shareMedicalProfile?: boolean;
  reportedFor?: ReportedFor;
  deviceLatitude: number | null;
  deviceLongitude: number | null;
}

export interface IncidentLocationConfig {
  allowManualPin: boolean;
  manualPinMaxRadiusMeters: number;
  /** GeoJSON geometry -- the same polygon the server validates against. */
  boundary: { type: "Polygon" | "MultiPolygon"; coordinates: number[][][] | number[][][][] };
}

export interface CreateIncidentMediaRequest {
  incidentId: number;
  mediaType: Exclude<MediaType, "TEXT">;
  url: string;
}

/** How a dispatcher can reach an incident's caller. A citizen's number is only present when it is verified. */
export interface CallerContact {
  phone: string | null;
  phoneVerified: boolean;
}

export interface CallerHistory {
  cancellationWindowDays: number;
  totalReports: number;
  cancelledReports: number;
  cancelledAfterDispatch: number;
  falseReportWindowDays: number;
  falseReports: number;
}

export interface FlaggedCaller {
  userId: number;
  name: string;
  email: string | null;
  accountEnabled: boolean;
  cancellationWindowDays: number;
  totalReports: number;
  cancelledReports: number;
  cancelledAfterDispatch: number;
  falseReportWindowDays: number;
  falseReports: number;
  lastCancelledAt: string | null;
}

/** What a dispatcher writes down during a call. */
export interface PhoneReportRequest {
  category: IncidentCategory;
  description: string;
  callerName: string | null;
  callerPhone: string | null;
  latitude: number;
  longitude: number;
  address: string | null;
  injuredCount: number;
  clientRequestId: string;
}

export interface NearbyIncident {
  id: number;
  category: IncidentCategory;
  status: IncidentStatus;
  address: string | null;
  message: string | null;
  distanceMeters: number;
  createdAt: string;
}

export type IncidentEventType =
  | "REPORTED" | "EDITED"
  | "TAKEN" | "TAKEN_OVER" | "RELEASED" | "OWNER_LOST"
  | "UNIT_ASSIGNED" | "UNIT_ACCEPTED" | "UNIT_REJECTED" | "UNIT_WITHDREW" | "UNIT_EN_ROUTE" | "UNIT_ARRIVED" | "UNIT_FINISHED" | "ASSIGNMENT_CANCELLED"
  | "MARKED_DUPLICATE" | "MARKED_FALSE_REPORT" | "FALSE_REPORT_CLEARED" | "CANCELLED" | "RESOLVED";

export interface IncidentEvent {
  id: number;
  type: IncidentEventType;
  /** Null when the system did it. */
  actor: string | null;
  details: Record<string, string>;
  at: string;
}

export interface IncidentViewer {
  userId: number;
  name: string;
}

export type FalseReportType = "PRANK_OR_HOAX" | "SPAM_OR_TEST" | "MALICIOUS";