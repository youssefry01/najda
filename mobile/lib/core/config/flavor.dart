import 'package:flutter/services.dart' show appFlavor;

/// Build flavors. Each one maps 1:1 to an Android product flavor (see
/// android/app/build.gradle.kts) and to an env file:
///
/// | flavor       | env file              | applicationId            | purpose                |
/// |--------------|-----------------------|--------------------------|------------------------|
/// | `local`      | `.env.local`      | `com.najda.mobile.local` | day-to-day development |
/// | `qa`         | `.env.test`       | `com.najda.mobile.test`  | your own test APK      |
/// | `production` | `.env.production` | `com.najda.mobile`       | the released app       |
///
/// The test flavor is called `qa` because the Android Gradle Plugin rejects
/// product-flavor names that start with "test" (they collide with its unit-test
/// source sets). Everything user-facing -- the env file, the app id suffix and
/// the app label -- still says "test".
enum Flavor {
  local('.env.local'),
  qa('.env.test'),
  production('.env.production');

  const Flavor(this._envFileName);

  final String _envFileName;

  /// Resolved from `--flavor` (Flutter exposes it as [appFlavor]).
  static Flavor get current {
    const name = appFlavor;
    for (final flavor in Flavor.values) {
      if (flavor.name == name) return flavor;
    }
    throw StateError(
      'Unknown or missing flavor "$name". Run the app with '
      '--flavor local|qa|production (see README).',
    );
  }

  String get envFile => _envFileName;

  /// The Android application id and the iOS bundle id. They match on purpose, so one Firebase / Google Cloud setup
  /// reads the same on both platforms. Keep in sync with android_overlay/app/najda-flavors.gradle.kts and
  /// ios/Flutter/flavors/*.xcconfig (`scripts/ios_preflight.py` fails when they drift apart).
  String get applicationId => switch (this) {
    Flavor.local => 'com.najda.mobile.local',
    Flavor.qa => 'com.najda.mobile.test',
    Flavor.production => 'com.najda.mobile',
  };

  bool get isProduction => this == Flavor.production;

  /// Label for the corner banner / version line.
  String get label => this == Flavor.qa ? 'test' : name;

  /// Which release stream the backend should report for this flavor; `null` when nothing is published for it.
  String? get releaseChannel => switch (this) {
    Flavor.local => null,
    Flavor.qa => 'test',
    Flavor.production => 'production',
  };
}
