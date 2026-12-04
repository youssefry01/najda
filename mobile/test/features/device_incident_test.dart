import 'package:flutter_test/flutter_test.dart';
import 'package:najda/features/incident/domain/incident.dart';

Map<String, dynamic> _incidentJson([Map<String, dynamic> overrides = const {}]) => {
      'id': 7,
      'citizenId': 1,
      'citizenName': 'Mona Manager',
      'category': 'FIRE',
      'latitude': 30.0444,
      'longitude': 31.2357,
      'address': 'Gate 2, Compound A',
      'locationSource': 'GPS',
      'injuredCount': 0,
      'status': 'NEW',
      'aiPriority': null,
      'createdAt': '2026-11-26T10:00:00Z',
      'cancellationCategory': null,
      'cancellationReason': null,
      'falseReportType': null,
      'reportedFor': 'SELF',
      'media': <dynamic>[],
      ...overrides,
    };

void main() {
  group('Incident.fromJson and hardware incidents', () {
    test('reads an incident raised by a device', () {
      final incident = Incident.fromJson(_incidentJson({
        'locationSource': 'FIXED_INSTALLATION',
        'source': 'SENSOR_DEVICE',
        'reportedFor': 'OTHER',
        'device': {
          'deviceId': 3,
          'label': 'Gate 2 kit - Compound A, Gate 2',
          'triggerType': 'AUTO_FIRE',
          'readings': {'tempC': 71.25, 'smoke': 612, 'flame': true},
        },
      }));

      expect(incident.locationSource, LocationSource.fixedInstallation);
      expect(incident.device, isNotNull);
      expect(incident.device!.label, 'Gate 2 kit - Compound A, Gate 2');
      expect(incident.device!.triggerType, DeviceTriggerType.autoFire);
      expect(incident.device!.readings['tempC'], 71.25);
      expect(incident.device!.readings['smoke'], 612);
      expect(incident.device!.readings['flame'], true);
    });

    test('an ordinary report has no device block', () {
      final incident = Incident.fromJson(_incidentJson());
      expect(incident.device, isNull);
      expect(incident.locationSource, LocationSource.gps);
    });

    test('a null device block is an ordinary report too', () {
      expect(Incident.fromJson(_incidentJson({'device': null})).device, isNull);
    });

    test('a location source the app does not know yet falls back instead of failing', () {
      final incident = Incident.fromJson(_incidentJson({'locationSource': 'SATELLITE_FIX'}));
      expect(incident.locationSource, LocationSource.gps);
    });

    test('keeps only plain readings and ignores anything else', () {
      final incident = Incident.fromJson(_incidentJson({
        'device': {
          'label': 'Kit',
          'triggerType': 'BUTTON',
          'readings': {
            'tempC': 40,
            'note': 'ok',
            'nested': {'a': 1},
            'list': [1, 2],
          },
        },
      }));
      expect(incident.device!.readings.length, 2);
      expect(incident.device!.readings.containsKey('nested'), false);
      expect(incident.device!.readings.containsKey('list'), false);
    });

    test('an unknown trigger type is kept as null, not an error', () {
      final incident = Incident.fromJson(_incidentJson({
        'device': {'label': 'Kit', 'triggerType': 'LASER', 'readings': <String, dynamic>{}},
      }));
      expect(incident.device!.triggerType, isNull);
      expect(incident.device!.readings.isEmpty, true);
    });

    test('a device block without readings still parses', () {
      final incident = Incident.fromJson(_incidentJson({
        'device': {'label': 'Kit', 'triggerType': 'PANEL_ALARM'},
      }));
      expect(incident.device!.triggerType, DeviceTriggerType.panelAlarm);
      expect(incident.device!.readings.isEmpty, true);
    });
  });
}