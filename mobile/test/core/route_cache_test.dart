import 'package:fake_async/fake_async.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:najda/core/routing/route_cache.dart';
import 'package:najda/core/routing/route_service.dart';

void main() {
  const query = (fromLng: 31.238, fromLat: 30.048, toLng: 31.25, toLat: 30.063);
  const route = DrivingRoute(coordinates: [(31.238, 30.048), (31.25, 30.063)], distanceKm: 4.6, durationMin: 10);

  test('a route is fetched once and then reused', () async {
    var fetches = 0;
    final cache = RouteCache(
      fetch: (_) async {
        fetches++;
        return route;
      },
      onRetry: () => fail('nothing failed'),
    );
    expect(await cache.get(query), route);
    expect(await cache.get(query), route);
    expect(fetches, 1);
  });

  test('a parked unit gets its route once the router recovers', () {
    fakeAsync((async) {
      var routersUp = false;
      DrivingRoute? drawn;
      late final RouteCache cache;
      Future<void> redraw() async => drawn = await cache.get(query);
      cache = RouteCache(
        fetch: (_) async => routersUp ? route : throw Exception('router down'),
        onRetry: redraw,
      );

      redraw();
      async.flushMicrotasks();
      expect(drawn, isNull);

      routersUp = true;
      async.elapse(const Duration(seconds: 16));
      expect(drawn, route);
    });
  });

  test('a closed map stops retrying', () {
    fakeAsync((async) {
      var retries = 0;
      final cache = RouteCache(fetch: (_) async => null, onRetry: () => retries++);
      cache.get(query);
      async.flushMicrotasks();
      cache.dispose();
      async.elapse(const Duration(minutes: 1));
      expect(retries, 0);
    });
  });
}
