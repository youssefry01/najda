import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';
import 'package:location/location.dart' as device;

final locationServiceProvider = Provider<LocationService>(
  (ref) => const LocationService(),
);

class LatLngPosition {
  const LatLngPosition(this.latitude, this.longitude);

  final double latitude;
  final double longitude;
}

sealed class LocationOutcome {
  const LocationOutcome();
}

final class LocationFound extends LocationOutcome {
  const LocationFound(this.position);

  final LatLngPosition position;
}

final class LocationDenied extends LocationOutcome {
  const LocationDenied();
}

final class LocationFailed extends LocationOutcome {
  const LocationFailed();
}

final class LocationPermissionPermanentlyDenied extends LocationOutcome {
  const LocationPermissionPermanentlyDenied();
}

final class LocationServiceDisabled extends LocationOutcome {
  const LocationServiceDisabled();
}

final class LocationService {
  const LocationService();

  static const _maxAccuracyMeters = 1000.0;
  static const _fastPathMaxAge = Duration(seconds: 30);
  static const _fallbackMaxAge = Duration(minutes: 2);
  static const _requestTimeout = Duration(seconds: 15);

  bool _isFresh(Position position, Duration maxAge) {
    final age = DateTime.now().difference(position.timestamp);
    return !age.isNegative && age <= maxAge;
  }

  bool _isAcceptable(Position position) {
    return position.accuracy.isFinite &&
        position.accuracy >= 0 &&
        position.accuracy <= _maxAccuracyMeters &&
        position.latitude.isFinite &&
        position.longitude.isFinite &&
        position.latitude >= -90 &&
        position.latitude <= 90 &&
        position.longitude >= -180 &&
        position.longitude <= 180 &&
        !position.isMocked;
  }

  /// Makes sure the phone's location (GPS) switch is on. On Android this shows the system's own
  /// "turn on device location" dialog, so the user does not have to leave the app. iOS has no such
  /// dialog, so there it only reports the state and callers fall back to [openLocationSettings].
  Future<bool> ensureServiceEnabled() async {
    try {
      if (await Geolocator.isLocationServiceEnabled()) return true;
      if (defaultTargetPlatform != TargetPlatform.android) return false;

      await device.Location().requestService();
      // Check again rather than trusting the dialog's return value.
      return await Geolocator.isLocationServiceEnabled();
    } catch (e) {
      debugPrint('[Location] Could not switch device location on: $e');
      return false;
    }
  }

  /// iOS 14+ lets people allow only *approximate* location (accuracy of kilometres). Such a fix fails
  /// [_maxAccuracyMeters], so an emergency report could never be sent. Asks, once per call and with a reason
  /// (`NSLocationTemporaryUsageDescriptionDictionary` > `EmergencyReport` in Info.plist), to be given precise
  /// location for this use. A no-op everywhere else, and when the person already allowed precise location.
  Future<void> _ensurePreciseLocationOnIos() async {
    if (defaultTargetPlatform != TargetPlatform.iOS) return;
    try {
      if (await Geolocator.getLocationAccuracy() == LocationAccuracyStatus.reduced) {
        await Geolocator.requestTemporaryFullAccuracy(purposeKey: 'EmergencyReport');
      }
    } catch (e) {
      debugPrint('[Location] Could not ask for precise location: $e');
    }
  }

  /// Checks/request permissions without confusing disabled GPS
  /// with denied permission.
  Future<bool> ensurePermission() async {
    var permission = await Geolocator.checkPermission();

    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
    }

    final granted =
        permission == LocationPermission.whileInUse ||
        permission == LocationPermission.always;

    // Second prompt straight after the first: switch the phone's GPS on if it is off.
    if (granted) {
      await ensureServiceEnabled();
      await _ensurePreciseLocationOnIos();
    }
    return granted;
  }

  /// Opens device location settings.
  Future<void> openLocationSettings() async {
    await Geolocator.openLocationSettings();
  }

  /// Opens this application's settings.
  Future<void> openAppSettings() async {
    await Geolocator.openAppSettings();
  }

  /// Gets a fresh location when possible, with a validated cached fallback.
  Future<LocationOutcome> currentPosition() async {
    try {
      // 1. Handle permission first.
      var permission = await Geolocator.checkPermission();

      if (permission == LocationPermission.denied) {
        permission = await Geolocator.requestPermission();
      }

      if (permission == LocationPermission.deniedForever) {
        return const LocationPermissionPermanentlyDenied();
      }

      if (permission == LocationPermission.denied) {
        return const LocationDenied();
      }

      // 2. Make sure device location is on, asking the user to switch it on if not.
      if (!await ensureServiceEnabled()) {
        return const LocationServiceDisabled();
      }
      
      await _ensurePreciseLocationOnIos();

      // 3. Use a fresh, acceptable cached position if available.
      Position? last;
      try {
        last = await Geolocator.getLastKnownPosition();
      } catch (e) {
        debugPrint('[Location] Last-known lookup failed: $e');
      }

      if (last != null &&
          _isFresh(last, _fastPathMaxAge) &&
          _isAcceptable(last)) {
        return LocationFound(LatLngPosition(last.latitude, last.longitude));
      }

      // 4. Try to obtain a new position.
      Position? position;

      try {
        position = await Geolocator.getCurrentPosition(
          locationSettings: const LocationSettings(
            accuracy: LocationAccuracy.high,
            timeLimit: _requestTimeout,
          ),
        ).timeout(_requestTimeout);
      } catch (e) {
        debugPrint('[Location] Current position failed: $e');

        // 5. Only use a recent cached fallback.
        if (last != null &&
            _isFresh(last, _fallbackMaxAge) &&
            _isAcceptable(last)) {
          position = last;
        }
      }

      if (position == null) {
        return const LocationFailed();
      }

      // 6. Validate the result before returning it.
      if (position.isMocked) {
        debugPrint('[Location] Mock location rejected');
        return const LocationFailed();
      }

      if (!_isAcceptable(position)) {
        debugPrint(
          '[Location] Invalid or inaccurate position: '
          '${position.accuracy} meters',
        );
        return const LocationFailed();
      }

      return LocationFound(
        LatLngPosition(position.latitude, position.longitude),
      );
    } catch (e) {
      debugPrint('[Location] Failed to get position: $e');
      return const LocationFailed();
    }
  }

  /// Continuous updates for responder tracking.
  Stream<LatLngPosition> positionStream() {
    return Geolocator.getPositionStream(
          locationSettings: const LocationSettings(
            accuracy: LocationAccuracy.medium,
            distanceFilter: 25,
          ),
        )
        .where(_isAcceptable)
        .map(
          (position) => LatLngPosition(position.latitude, position.longitude),
        );
  }
}
