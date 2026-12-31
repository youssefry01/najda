import '../../../core/network/json.dart';
import '../../../core/utils/wire_enum.dart';
import 'incident_media.dart';

enum IncidentCategory implements WireEnum {
  medical('MEDICAL'),
  police('POLICE'),
  fire('FIRE');

  const IncidentCategory(this.wire);
  @override
  final String wire;
}

enum LocationSource implements WireEnum {
  gps('GPS'),
  manualPin('MANUAL_PIN'),

  /// A registered device's installed position. Only the server sets it; the app never sends it.
  fixedInstallation('FIXED_INSTALLATION'),

  /// Placed by a dispatcher during a phone call. Only the server sets it.
  dispatcherPin('DISPATCHER_PIN');

  const LocationSource(this.wire);
  @override
  final String wire;
}

enum IncidentStatus implements WireEnum {
  created('NEW'),
  aiProcessed('AI_PROCESSED'),
  dispatcherReview('DISPATCHER_REVIEW'),
  assigned('ASSIGNED'),
  inProgress('IN_PROGRESS'),
  resolved('RESOLVED'),
  cancelled('CANCELLED');

  const IncidentStatus(this.wire);
  @override
  final String wire;

  /// The report is still waiting on dispatch: details can still be edited.
  bool get isEditableByCitizen => this == created || this == aiProcessed || this == dispatcherReview;

  /// A citizen can withdraw a report until it is closed (the backend also
  /// refuses once a unit has arrived on scene).
  bool get isCancellableByCitizen => this != resolved && this != cancelled;

  bool get acceptsEvidence => isCancellableByCitizen;

  /// Once a unit has accepted, the backend requires a reason to cancel.
  bool get cancelNeedsReason => this == assigned || this == inProgress;
}

enum CancellationCategory implements WireEnum {
  submittedByMistake('SUBMITTED_BY_MISTAKE'),
  situationResolved('SITUATION_RESOLVED'),
  gotHelpElsewhere('GOT_HELP_ELSEWHERE'),
  duplicateReport('DUPLICATE_REPORT'),
  other('OTHER');

  const CancellationCategory(this.wire);
  @override
  final String wire;

  /// The backend requires a free-text explanation for "other".
  bool get needsDetails => this == other;
}

enum AiPriority implements WireEnum {
  critical('CRITICAL'),
  high('HIGH'),
  medium('MEDIUM'),
  low('LOW');

  const AiPriority(this.wire);
  @override
  final String wire;
}

/// Mirrors the backend's incident response.
class Incident {
  const Incident({
    required this.id,
    required this.citizenId,
    required this.citizenName,
    required this.category,
    required this.latitude,
    required this.longitude,
    required this.address,
    required this.locationSource,
    required this.injuredCount,
    required this.status,
    required this.aiPriority,
    required this.createdAt,
    required this.cancellationCategory,
    required this.cancellationReason,
    required this.closedAsFalseReport,
    required this.media,
    this.reportedFor = ReportedFor.self,
    this.device,
    this.phoneReportTakenBy,
  });

  factory Incident.fromJson(Map<String, dynamic> json) => Incident(
        id: json['id'] as int,
        citizenId: json['citizenId'] as int?,
        citizenName: json['citizenName'] as String? ?? '',
        category: enumFromWire(IncidentCategory.values, json['category']),
        latitude: (json['latitude'] as num).toDouble(),
        longitude: (json['longitude'] as num).toDouble(),
        address: json['address'] as String?,
        // A location source this app does not know yet must never make the whole report unreadable.
        locationSource: enumFromWire(LocationSource.values, json['locationSource'], fallback: LocationSource.gps),
        injuredCount: json['injuredCount'] as int? ?? 0,
        status: enumFromWire(IncidentStatus.values, json['status']),
        aiPriority: json['aiPriority'] == null
            ? null
            : enumFromWire(AiPriority.values, json['aiPriority']),
        createdAt: parseDate(json['createdAt']),
        cancellationCategory: json['cancellationCategory'] == null
            ? null
            : enumFromWire(CancellationCategory.values, json['cancellationCategory']),
        cancellationReason: json['cancellationReason'] as String?,
        closedAsFalseReport: json['falseReportType'] != null,
        reportedFor: ReportedFor.fromWire(json['reportedFor']),
        device: json['device'] is Map
            ? DeviceIncidentInfo.fromJson(Map<String, dynamic>.from(json['device'] as Map))
            : null,
        phoneReportTakenBy: json['phoneReport'] is Map ? (json['phoneReport'] as Map)['takenBy'] as String? ?? '' : null,
        media: _parseMedia(json['media']),
      );

  /// Reads the attachments one by one: a single row the app cannot understand is skipped, instead of making
  /// the whole report (and its evidence) fail to load.
  static List<IncidentMedia> _parseMedia(Object? raw) {
    final items = <IncidentMedia>[];
    for (final item in (raw as List<dynamic>? ?? const [])) {
      try {
        items.add(IncidentMedia.fromJson(Map<String, dynamic>.from(item as Map)));
      } catch (_) {
        // skip
      }
    }
    return items;
  }

  final int id;
  /// Null for a phone report: the caller has no account.
  final int? citizenId;
  final String citizenName;
  final IncidentCategory category;
  final double latitude;
  final double longitude;
  final String? address;
  final LocationSource locationSource;
  final int injuredCount;
  final IncidentStatus status;
  final AiPriority? aiPriority;
  final DateTime createdAt;
  final CancellationCategory? cancellationCategory;
  final String? cancellationReason;

  /// Dispatch closed this report as a false report.
  final bool closedAsFalseReport;

  /// Who the emergency is about. For "someone else" the reporter's medical profile does not apply.
  final ReportedFor reportedFor;

  /// Set only when a registered device raised this incident (a kit with a button or sensors). Then nobody phoned it
  /// in: the person it is filed under is only the site's responsible contact.
  final DeviceIncidentInfo? device;

  /// Set only when the emergency was reported by phone: the dispatcher who took the call.
  final String? phoneReportTakenBy;

  final List<IncidentMedia> media;

  IncidentMedia? get messageMedia =>
      media.where((m) => m.kind == MediaKind.text).firstOrNull;
  List<IncidentMedia> get evidence =>
      media.where((m) => m.kind != MediaKind.text).toList();
}

/// How a device triggered an incident. Mirrors the backend's trigger type.
enum DeviceTriggerType {
  button('BUTTON'),
  autoFire('AUTO_FIRE'),
  panelAlarm('PANEL_ALARM');

  const DeviceTriggerType(this.wire);
  final String wire;

  /// Null for a trigger this app does not know yet: the card then just says it came from a device.
  static DeviceTriggerType? fromWire(Object? value) {
    for (final trigger in values) {
      if (trigger.wire == value) return trigger;
    }
    return null;
  }
}

/// What responders need to judge an incident that hardware raised: which unit, how it was triggered, and what its
/// sensors read at that moment. Mirrors the backend's `device` block of an incident.
class DeviceIncidentInfo {
  const DeviceIncidentInfo({required this.label, required this.triggerType, required this.readings});

  factory DeviceIncidentInfo.fromJson(Map<String, dynamic> json) => DeviceIncidentInfo(
        label: json['label'] as String? ?? '',
        triggerType: DeviceTriggerType.fromWire(json['triggerType']),
        readings: _parseReadings(json['readings']),
      );

  /// Only plain numbers, booleans and text are kept: anything else a newer server might add is ignored.
  static Map<String, Object> _parseReadings(Object? raw) {
    final readings = <String, Object>{};
    if (raw is Map) {
      raw.forEach((key, value) {
        if (value is num || value is bool || value is String) readings[key.toString()] = value as Object;
      });
    }
    return readings;
  }

  /// The unit's name and its registered place, as one line.
  final String label;
  final DeviceTriggerType? triggerType;
  final Map<String, Object> readings;
}

/// Who the emergency is about. It decides whether the reporter's medical profile may be used at all:
/// that profile describes the REPORTER, so it can only ever apply when the reporter is the patient.
enum ReportedFor {
  self('SELF'),
  other('OTHER');

  const ReportedFor(this.wire);
  final String wire;

  static ReportedFor fromWire(Object? value) =>
      value == 'OTHER' ? ReportedFor.other : ReportedFor.self;
}

/// What `POST /api/incidents` accepts. Mirrors the backend's `SubmitIncidentRequest`.
class SubmitIncidentRequest {
  const SubmitIncidentRequest({
    required this.category,
    required this.textMessage,
    required this.latitude,
    required this.longitude,
    required this.locationSource,
    required this.injuredCount,
    this.shareMedicalProfile = true,
    this.reportedFor = ReportedFor.self,
    this.deviceLatitude,
    this.deviceLongitude,
    this.clientRequestId,
  });

  factory SubmitIncidentRequest.fromJson(Map<String, dynamic> json) => SubmitIncidentRequest(
        category: enumFromWire(IncidentCategory.values, json['category']),
        textMessage: json['textMessage'] as String?,
        latitude: (json['latitude'] as num).toDouble(),
        longitude: (json['longitude'] as num).toDouble(),
        locationSource: enumFromWire(LocationSource.values, json['locationSource']),
        injuredCount: (json['injuredCount'] as num?)?.toInt() ?? 0,
        shareMedicalProfile: json['shareMedicalProfile'] as bool? ?? true,
        reportedFor: ReportedFor.fromWire(json['reportedFor']),
        deviceLatitude: (json['deviceLatitude'] as num?)?.toDouble(),
        deviceLongitude: (json['deviceLongitude'] as num?)?.toDouble(),
        clientRequestId: json['clientRequestId'] as String?,
      );

  final IncidentCategory category;
  final String? textMessage;
  final double latitude;
  final double longitude;
  final LocationSource locationSource;
  final int injuredCount;

  /// "Share my medical profile with responders" for this report (the backend
  /// also requires the standing consent on the profile itself).
  final bool shareMedicalProfile;

  /// Me or someone else. "Someone else" never shares the reporter's medical profile.
  final ReportedFor reportedFor;

  /// The device's own GPS fix; the server checks a manually moved pin against it.
  final double? deviceLatitude;
  final double? deviceLongitude;

  /// Random id that makes submitting idempotent: a retry carrying the same id
  /// gets the original incident back instead of creating a second one.
  final String? clientRequestId;

  Map<String, Object?> toJson() => {
        'category': category.wire,
        'textMessage': textMessage,
        'latitude': latitude,
        'longitude': longitude,
        'locationSource': locationSource.wire,
        'injuredCount': injuredCount,
        'shareMedicalProfile': shareMedicalProfile,
        'reportedFor': reportedFor.wire,
        'deviceLatitude': deviceLatitude,
        'deviceLongitude': deviceLongitude,
        'clientRequestId': clientRequestId,
      };
}
