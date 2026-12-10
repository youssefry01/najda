import 'dart:async';
import 'dart:io';

import 'package:firebase_core/firebase_core.dart' show FirebaseException;
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../features/notifications/data/notifications_repository.dart';
import '../l10n/locale_controller.dart';
import 'push_notifications.dart';

/// Push delivery through Firebase Cloud Messaging. FCM is free and unlimited on
/// the Spark plan; the backend sends through the Admin SDK it already has.
///
/// Registration is always (token, platform, language): the backend writes each
/// push in the device's language.
class FcmPushNotificationService implements PushNotificationService {
  FcmPushNotificationService(this._ref);

  final Ref _ref;
  StreamSubscription<String>? _refreshSubscription;
  String? _registeredToken;

  FirebaseMessaging get _fcm => FirebaseMessaging.instance;

  @override
  bool get isDeliveryAvailable => true;

  @override
  Future<PushEnableResult> enable() async {
    // Android 13+ shows the "allow notifications" dialog here; earlier versions grant silently.
    final settings = await _fcm.requestPermission();
    if (settings.authorizationStatus == AuthorizationStatus.denied) {
      return PushEnableResult.permissionDenied;
    }

    await _register();
    // Tokens rotate; keep the backend's copy current without the user noticing.
    _refreshSubscription ??= _fcm.onTokenRefresh.listen(
      (token) => unawaited(_register(token)),
      onError: (Object error) => debugPrint('[Push] token refresh failed: $error'),
    );
    return PushEnableResult.enabled;
  }

  @override
  Future<void> disable() async {
    await unregisterDevice();
    await _refreshSubscription?.cancel();
    _refreshSubscription = null;
    // Drops the device from FCM itself: nothing can reach it until it is turned back on.
    try {
      await _fcm.deleteToken();
    } on FirebaseException catch (e) {
      // iOS without an APNs token has nothing to delete; the switch must still turn off.
      debugPrint('[Push] deleteToken skipped (${e.code})');
    }
    _registeredToken = null;
  }

  @override
  Future<void> unregisterDevice() async {
    final token = _registeredToken ?? await _tokenOrNull();
    if (token == null) return;
    await _ref.read(notificationsRepositoryProvider).unregisterDevice(token);
    _registeredToken = null;
  }

  /// The FCM token, or `null` when there is none *yet*.
  ///
  /// On iOS Firebase can only mint a token after Apple has handed the phone an APNs token. That takes a moment
  /// after launch, and never happens in a build without the Push capability (free Apple accounts, some
  /// Simulators). Asking too early throws `apns-token-not-set`, which would otherwise break sign-out and the
  /// notification switch. [FirebaseMessaging.onTokenRefresh] delivers the token once it exists.
  Future<String?> _tokenOrNull() async {
    try {
      if (Platform.isIOS) {
        var apns = await _fcm.getAPNSToken();
        for (var attempt = 0; apns == null && attempt < 10; attempt++) {
          await Future<void>.delayed(const Duration(seconds: 1));
          apns = await _fcm.getAPNSToken();
        }
        if (apns == null) {
          debugPrint(
            '[Push] no APNs token (Simulator, or the build has no Push capability): push is unavailable',
          );
          return null;
        }
      }
      return await _fcm.getToken();
    } on FirebaseException catch (e) {
      debugPrint('[Push] no FCM token yet (${e.code}): ${e.message}');
      return null;
    }
  }

  Future<void> _register([String? knownToken]) async {
    final token = knownToken ?? await _tokenOrNull();
    if (token == null) return; // FCM has not issued one yet; onTokenRefresh will deliver it
    await _ref.read(notificationsRepositoryProvider).registerDevice(
          token: token,
          platform: Platform.isIOS ? 'IOS' : 'ANDROID',
          locale: _ref.read(localeControllerProvider).languageCode,
        );
    _registeredToken = token;
  }
}
