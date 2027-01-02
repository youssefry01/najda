import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:najda/core/l10n/l10n_x.dart';
import 'package:najda/core/theme/app_theme.dart';
import 'package:najda/features/auth/application/auth_controller.dart';
import 'package:najda/features/first_aid/application/first_aid_provider.dart';
import 'package:najda/features/first_aid/domain/first_aid.dart';
import 'package:najda/features/first_aid/presentation/first_aid_screen.dart';
import 'package:najda/features/first_aid/presentation/widgets/learn_first_aid_card.dart';
import 'package:najda/features/incident/application/active_incident_provider.dart';
import 'package:najda/features/incident/domain/incident.dart';

Map<String, String> _both(String text) => {'en': text, 'ar': text};

final _response = <String, dynamic>{
  'version': 1,
  'content': {
    'videos': [
      {'id': 'cpr', 'youtubeId': 'kTYtDSWtfbA', 'language': 'ar', 'title': _both('CPR'), 'source': 'BBC', 'visible': true},
    ],
    'partners': [
      {
        'id': 'centre', 'name': _both('Centre'), 'logo': null, 'description': _both('Courses'), 'city': _both('Cairo'),
        'offer': _both('15% off'), 'offerEndsOn': '2027-02-01', 'website': 'https://centre.example',
        'phone': null, 'whatsapp': '+201012345678', 'visible': true,
      },
    ],
  },
};

Future<void> _show(WidgetTester tester, Widget page, List<Override> overrides, {Locale locale = const Locale('en')}) =>
    tester.pumpWidget(
      ProviderScope(
        overrides: [currentUserProvider.overrideWithValue(null), ...overrides],
        child: MaterialApp.router(
          theme: AppTheme.light,
          locale: locale,
          routerConfig: GoRouter(routes: [GoRoute(path: '/', builder: (_, _) => page)]),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
        ),
      ),
    );

void main() {
  test('reads what the server publishes', () {
    final content = FirstAidContent.fromJson(_response);
    expect(content.videos.single.page.toString(), 'https://www.youtube.com/watch?v=kTYtDSWtfbA');
    final partner = content.partners.single;
    expect(partner.whatsapp.toString(), 'https://wa.me/201012345678');
    expect(partner.offerEndsOn, DateTime(2027, 2));
    expect(partner.phone, isNull);
  });

  testWidgets('shows the videos and centres, in Arabic too', (tester) async {
    for (final locale in AppLocalizations.supportedLocales) {
      await _show(tester, const FirstAidScreen(), [
        firstAidProvider.overrideWith((_) async => FirstAidContent.fromJson(_response)),
      ], locale: locale);
      await tester.pumpAndSettle();
      for (final text in ['CPR', 'Centre', '15% off']) {
        expect(find.text(text), findsOneWidget, reason: '$text in $locale');
      }
      expect(tester.takeException(), isNull);
      await tester.pumpWidget(const SizedBox());
    }
  });

  testWidgets('without a connection the page still says what a course teaches', (tester) async {
    await _show(tester, const FirstAidScreen(), [
      firstAidProvider.overrideWith((_) => throw Exception('offline')),
    ]);
    await tester.pumpAndSettle();
    expect(find.text('The videos and centres couldn’t be loaded.'), findsOneWidget);
    expect(find.text('CPR and defibrillators'), findsOneWidget);
    expect(find.text('Do you teach first aid?'), findsOneWidget);
  });

  testWidgets('the home card steps aside during an emergency', (tester) async {
    await _show(tester, const LearnFirstAidCard(), [activeIncidentProvider.overrideWithValue(null)]);
    await tester.pump();
    expect(find.text('Learn first aid'), findsOneWidget);
    await tester.pumpWidget(const SizedBox());

    await _show(tester, const LearnFirstAidCard(), [activeIncidentProvider.overrideWithValue(_incident)]);
    await tester.pump();
    expect(find.text('Learn first aid'), findsNothing);
  });
}

final _incident = Incident.fromJson(const <String, dynamic>{
  'id': 1, 'category': 'MEDICAL', 'status': 'NEW', 'createdAt': '2027-01-01T10:00:00Z',
  'latitude': 30.0, 'longitude': 31.2, 'injuredCount': 1,
});
