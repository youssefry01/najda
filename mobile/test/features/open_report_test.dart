import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:najda/core/l10n/l10n_x.dart';
import 'package:najda/core/location/location_sharing.dart';
import 'package:najda/core/push/push_os_status.dart';
import 'package:najda/core/storage/preferences.dart';
import 'package:najda/core/theme/app_theme.dart';
import 'package:najda/core/update/app_update.dart';
import 'package:najda/features/auth/application/auth_controller.dart';
import 'package:najda/features/guidance/application/guidance_provider.dart';
import 'package:najda/features/home/presentation/citizen_home_screen.dart';
import 'package:najda/features/incident/application/incident_providers.dart';
import 'package:najda/features/kyc/application/kyc_providers.dart';
import 'package:najda/features/kyc/domain/kyc.dart';
import 'package:najda/features/notifications/application/notifications_providers.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// The home screen with a server that answers [kyc] when it likes, or never.
Future<List<String>> _home(WidgetTester tester, Future<KycState> kyc) async {
  SharedPreferences.setMockInitialValues({});
  final preferences = await SharedPreferences.getInstance();
  final opened = <String>[];

  Widget page(String name) {
    opened.add(name);
    return Scaffold(body: Text(name));
  }

  // As in the app: the home screen lives in a tab, and these pages cover the tab bar.
  final root = GlobalKey<NavigatorState>();
  final router = GoRouter(
    navigatorKey: root,
    initialLocation: '/citizen',
    routes: [
      ShellRoute(
        builder: (_, _, child) => Scaffold(body: child),
        routes: [
          GoRoute(
            path: '/citizen',
            builder: (_, _) => const CitizenHomeScreen(),
            routes: [
              for (final name in ['report', 'verify'])
                GoRoute(
                  path: name,
                  parentNavigatorKey: root,
                  builder: (_, _) => page(name),
                ),
            ],
          ),
        ],
      ),
    ],
  );

  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        sharedPreferencesProvider.overrideWithValue(preferences),
        currentUserProvider.overrideWithValue(null),
        kycStateProvider.overrideWith((_) => kyc),
        myIncidentsProvider.overrideWith((_) => const Stream.empty()),
        guidanceProvider.overrideWith((_) async => null),
        locationReadinessProvider.overrideWith(
          (_) async => LocationReadiness.ready,
        ),
        unreadNotificationCountProvider.overrideWithValue(0),
        availableUpdateProvider.overrideWith((_) async => null),
        pushOsAllowedProvider.overrideWith((_) async => true),
      ],
      child: MaterialApp.router(
        theme: AppTheme.light,
        routerConfig: router,
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
      ),
    ),
  );
  await tester.pump(const Duration(milliseconds: 300));
  return opened;
}

void main() {
  testWidgets('the report page opens at once while the server is silent', (
    tester,
  ) async {
    final opened = await _home(tester, Completer<KycState>().future);

    await tester.ensureVisible(find.text('Fire'));
    await tester.tap(find.text('Fire'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));

    expect(find.text('report'), findsOneWidget);
    expect(opened.toSet(), {'report'});
  });

  testWidgets('impatient taps open it only once', (tester) async {
    await _home(tester, Completer<KycState>().future);

    await tester.ensureVisible(find.text('Fire'));
    await tester.tap(find.text('Fire'));
    await tester.tap(find.text('Fire'), warnIfMissed: false);
    await tester.pumpAndSettle();
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(find.byType(CitizenHomeScreen), findsOneWidget);
    expect(find.text('report'), findsNothing);

    await tester.tap(find.text('Fire'));
    await tester.pumpAndSettle();
    expect(find.text('report'), findsOneWidget);
  });

  testWidgets('someone known to need verification is sent there first', (
    tester,
  ) async {
    final opened = await _home(
      tester,
      Future.value(
        KycState.fromJson(const {
          'status': 'NOT_STARTED',
          'required': true,
          'verified': false,
        }),
      ),
    );

    await tester.ensureVisible(find.text('Fire'));
    await tester.tap(find.text('Fire'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));

    expect(opened.toSet(), {'verify'});
  });
}
