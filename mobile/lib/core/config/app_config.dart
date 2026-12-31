import 'dart:io' show Platform;

import 'package:firebase_core/firebase_core.dart';
import 'package:flutter_dotenv/flutter_dotenv.dart';

import '../utils/clean_url.dart';
import 'flavor.dart';
import 'server_address.dart';

/// Thrown at startup when the flavor's env file is missing values. Caught in
/// `bootstrap()` and shown on screen: a missing config value should fail
/// loudly on boot, never silently 404 the first API call.
class MissingConfigException implements Exception {
  const MissingConfigException(this.keys, this.envFile);

  final List<String> keys;
  final String envFile;

  @override
  String toString() =>
      'Missing ${keys.join(', ')} in $envFile. Copy .env.example, fill it in, and rebuild.';
}

/// Immutable, typed view of the flavor's env file.
class AppConfig {
  const AppConfig({
    required this.flavor,
    required this.server,
    required this.webAppUrl,
    required this.firebase,
    required this.googleWebClientId,
    required this.googleIosClientId,
    required this.emailJs,
  });

  final Flavor flavor;
  final ServerAddress server;
  final String webAppUrl;
  final FirebaseOptions firebase;
  final String googleWebClientId;

  /// The iOS OAuth client id (empty off iOS). Google Sign-In on iPhone needs it because there is no
  /// GoogleService-Info.plist to read it from.
  final String googleIosClientId;
  final EmailJsConfig emailJs;

  String get apiBaseUrl => server.apiBaseUrl;
  String get wsUrl => server.wsUrl;

  /// The same configuration, talking to another backend.
  AppConfig withServer(ServerAddress server) => AppConfig(
    flavor: flavor,
    server: server,
    webAppUrl: webAppUrl,
    firebase: firebase,
    googleWebClientId: googleWebClientId,
    googleIosClientId: googleIosClientId,
    emailJs: emailJs,
  );

  static Future<AppConfig> load(Flavor flavor) async {
    await dotenv.load(fileName: flavor.envFile);

    final missing = <String>[];
    String required(String key) {
      final value = dotenv.maybeGet(key)?.trim() ?? '';
      if (value.isEmpty) missing.add(key);
      return value;
    }

    String optional(String key) => dotenv.maybeGet(key)?.trim() ?? '';

    final apiBaseUrl = required('API_BASE_URL');
    final webAppUrl = required('WEB_APP_URL');
    final wsUrl = required('WS_URL');

    final isAndroid = Platform.isAndroid;
    final isIos = Platform.isIOS;

    // Each platform only has to supply its own keys, so an iPhone build does not need the Android key and vice versa.
    String requiredOn({required bool platform, required String key}) =>
        platform ? required(key) : optional(key);

    final generalKey = required('FIREBASE_API_KEY');
    final androidKey = requiredOn(
      platform: isAndroid,
      key: 'FIREBASE_ANDROID_API_KEY',
    );
    final iosKey = optional('FIREBASE_IOS_API_KEY');
    final projectId = required('FIREBASE_PROJECT_ID');
    final storageBucket = required('FIREBASE_STORAGE_BUCKET');
    final senderId = required('FIREBASE_MESSAGING_SENDER_ID');
    final webAppId = required('FIREBASE_APP_ID');
    final androidAppId = optional('FIREBASE_ANDROID_APP_ID');
    // On iOS Firebase must be given the *iOS* app id (1:<project number>:ios:<hash>) of this flavor's bundle id.
    // The web app id would initialise, then break push and phone verification.
    final iosAppId = requiredOn(platform: isIos, key: 'FIREBASE_IOS_APP_ID');

    final googleWebClientId = required('GOOGLE_WEB_CLIENT_ID');
    final googleIosClientId = requiredOn(
      platform: isIos,
      key: 'GOOGLE_IOS_CLIENT_ID',
    );

    if (missing.isNotEmpty) {
      throw MissingConfigException(missing, flavor.envFile);
    }

    final firebase = FirebaseOptions(
      apiKey: isAndroid
          ? androidKey
          : (iosKey.isNotEmpty ? iosKey : generalKey),
      appId: isAndroid && androidAppId.isNotEmpty
          ? androidAppId
          : (isIos ? iosAppId : webAppId),
      messagingSenderId: senderId,
      projectId: projectId,
      storageBucket: storageBucket,
      iosBundleId: isIos ? flavor.applicationId : null,
      iosClientId: isIos ? googleIosClientId : null,
    );

    return AppConfig(
      flavor: flavor,
      server: ServerAddress(
        apiBaseUrl: cleanUrl(apiBaseUrl),
        wsUrl: cleanUrl(wsUrl),
      ),
      webAppUrl: cleanUrl(webAppUrl),
      firebase: firebase,
      googleWebClientId: googleWebClientId,
      googleIosClientId: googleIosClientId,
      emailJs: EmailJsConfig(
        serviceId: optional('EMAILJS_SERVICE_ID'),
        templateId: optional('EMAILJS_TEMPLATE_ID'),
        publicKey: optional('EMAILJS_PUBLIC_KEY'),
      ),
    );
  }
}

class EmailJsConfig {
  const EmailJsConfig({
    required this.serviceId,
    required this.templateId,
    required this.publicKey,
  });

  final String serviceId;
  final String templateId;
  final String publicKey;

  bool get isConfigured =>
      serviceId.isNotEmpty && templateId.isNotEmpty && publicKey.isNotEmpty;
}
