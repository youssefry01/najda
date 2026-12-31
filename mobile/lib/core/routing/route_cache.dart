import 'dart:async';

import 'route_service.dart';

/// Driving routes already fetched for one map.
///
/// Only successes are remembered. A failed one is tried again a little later through [onRetry]: a parked unit never
/// moves, so nothing else would ever ask for its route a second time.
class RouteCache {
  RouteCache({required this.fetch, required this.onRetry, this.retryAfter = const Duration(seconds: 15)});

  static const _maxRoutes = 40;

  final Future<DrivingRoute?> Function(RouteQuery query) fetch;

  /// Called once, [retryAfter] after a failure: redraw the map, which asks for its missing routes again.
  final void Function() onRetry;
  final Duration retryAfter;

  final Map<RouteQuery, DrivingRoute> _routes = {};
  Timer? _retry;

  /// The route, or `null` when no router answered (callers then draw a straight line).
  Future<DrivingRoute?> get(RouteQuery query) async {
    final known = _routes[query];
    if (known != null) return known;

    DrivingRoute? route;
    try {
      route = await fetch(query);
    } catch (_) {
      route = null;
    }
    if (route == null) {
      _scheduleRetry();
      return null;
    }
    if (_routes.length >= _maxRoutes) _routes.clear();
    return _routes[query] = route;
  }

  void _scheduleRetry() {
    if (_retry?.isActive ?? false) return;
    _retry = Timer(retryAfter, onRetry);
  }

  void dispose() => _retry?.cancel();
}
