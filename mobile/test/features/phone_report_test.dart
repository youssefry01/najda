import 'package:flutter_test/flutter_test.dart';
import 'package:najda/features/incident/domain/incident.dart';

void main() {
  test('a crew can open an incident whose caller has no account', () {
    final incident = Incident.fromJson({
      'id': 9,
      'citizenId': null,
      'citizenName': null,
      'category': 'FIRE',
      'latitude': 30.0444,
      'longitude': 31.2357,
      'address': '12 Tahrir St',
      'locationSource': 'DISPATCHER_PIN',
      'source': 'PHONE_CALL',
      'phoneReport': {'takenBy': 'Sara Adel'},
      'injuredCount': 2,
      'status': 'ASSIGNED',
      'aiPriority': null,
      'createdAt': '2026-12-30T10:00:00Z',
      'reportedFor': 'OTHER',
      'media': <dynamic>[],
    });

    expect(incident.citizenId, isNull);
    expect(incident.phoneReportTakenBy, 'Sara Adel');
    expect(incident.locationSource, LocationSource.dispatcherPin);
  });

  test('a citizen report has no phone details', () {
    final incident = Incident.fromJson({
      'id': 1,
      'citizenId': 5,
      'citizenName': 'Mona Said',
      'category': 'MEDICAL',
      'latitude': 30.0,
      'longitude': 31.0,
      'locationSource': 'GPS',
      'status': 'NEW',
      'createdAt': '2026-12-30T10:00:00Z',
      'media': <dynamic>[],
    });
    expect(incident.phoneReportTakenBy, isNull);
    expect(incident.citizenId, 5);
  });
}
