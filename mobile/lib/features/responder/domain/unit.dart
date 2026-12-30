import '../../../core/utils/wire_enum.dart';

/// The kinds of unit that can be sent to an incident.
enum UnitType implements WireEnum {
  ambulance('AMBULANCE'),
  fireTruck('FIRE_TRUCK'),
  policeCar('POLICE_CAR'),
  firstResponder('FIRST_RESPONDER');

  const UnitType(this.wire);
  @override
  final String wire;
}

/// Whether a unit can take a mission right now.
enum UnitStatus implements WireEnum {
  available('AVAILABLE'),
  busy('BUSY'),
  offline('OFFLINE'),
  maintenance('MAINTENANCE');

  const UnitStatus(this.wire);
  @override
  final String wire;
}

/// A vehicle or first responder as the backend describes it, with its base (the facility) and its last
/// known position.
class ResponseUnit {
  const ResponseUnit({
    required this.id,
    required this.plateNumber,
    required this.unitType,
    required this.status,
    required this.facilityId,
    required this.facilityLatitude,
    required this.facilityLongitude,
    required this.latitude,
    required this.longitude,
    required this.currentLeadName,
  });

  factory ResponseUnit.fromJson(Map<String, dynamic> json) => ResponseUnit(
    id: json['id'] as int,
    plateNumber: json['plateNumber'] as String?,
    unitType: enumFromWire(UnitType.values, json['unitType']),
    status: enumFromWire(UnitStatus.values, json['status']),
    facilityId: json['facilityId'] as int?,
    facilityLatitude: (json['facilityLatitude'] as num?)?.toDouble(),
    facilityLongitude: (json['facilityLongitude'] as num?)?.toDouble(),
    latitude: (json['latitude'] as num?)?.toDouble(),
    longitude: (json['longitude'] as num?)?.toDouble(),
    currentLeadName: json['currentLeadName'] as String?,
  );

  final int id;
  final String? plateNumber;
  final UnitType unitType;
  final UnitStatus status;
  final int? facilityId;
  /// The unit's base, drawn on the map when the crew chooses a hospital.
  final double? facilityLatitude;
  final double? facilityLongitude;
  /// Where the unit was last seen. `null` when no position is known.
  final double? latitude;
  final double? longitude;
  final String? currentLeadName;

  /// The plate number, or the id for a unit without one.
  String get displayName => plateNumber ?? '#$id';
}
