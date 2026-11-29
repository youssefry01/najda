export type IncidentCategory = "MEDICAL" | "POLICE" | "FIRE";
export type LocationSource = "GPS" | "MANUAL_PIN" | "FIXED_INSTALLATION";
/** Who raised an incident: a person through the app, or a registered hardware device. */
export type IncidentSource = "CITIZEN_APP" | "SENSOR_DEVICE";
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
  citizenId: number;
  citizenName: string;
  category: IncidentCategory;
  latitude: number;
  longitude: number;
  address: string | null;
  locationSource: LocationSource;
  source?: IncidentSource;
  /** Set only when source is SENSOR_DEVICE. */
  device?: DeviceIncidentInfo | null;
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

/** How a dispatcher can reach an incident's caller. The phone is only present when it is verified. */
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

export interface IncidentViewer {
  userId: number;
  name: string;
}

export type FalseReportType = "PRANK_OR_HOAX" | "SPAM_OR_TEST" | "MALICIOUS";