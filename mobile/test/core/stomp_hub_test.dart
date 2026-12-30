import 'package:fake_async/fake_async.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:najda/core/live/stomp_hub.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

/// Stands in for the socket: the test decides when it opens, drops or delivers.
class _FakeClient implements StompClient {
  _FakeClient(this.config);

  @override
  final StompConfig config;
  final Map<String, StompFrameCallback> handlers = {};
  bool closed = false;

  @override
  void activate() {}

  @override
  void deactivate() => closed = true;

  @override
  StompUnsubscribe subscribe({
    required String destination,
    required StompFrameCallback callback,
    Map<String, String>? headers,
  }) {
    handlers[destination] = callback;
    return ({Map<String, String>? unsubscribeHeaders}) => handlers.remove(destination);
  }

  Future<void> open() async {
    await config.beforeConnect();
    config.onConnect(StompFrame(command: 'CONNECTED'));
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

void main() {
  late _FakeClient client;
  late String? token;

  StompHub hub() => StompHub(
    'ws://test/ws',
    getToken: () async => token,
    createClient: (config) => client = _FakeClient(config),
  );

  setUp(() => token = 'token-1');

  test('the connection carries a fresh token every time it opens', () async {
    final live = hub();
    live.topic('/topic/incidents').listen((_) {});
    await client.open();
    expect(client.config.stompConnectHeaders, {'Authorization': 'Bearer token-1'});

    token = 'token-2';
    await client.open();
    expect(client.config.stompConnectHeaders, {'Authorization': 'Bearer token-2'});
    live.dispose();
  });

  test('screens are refreshed on a timer while the socket is blocked, and not after it opens', () {
    fakeAsync((async) {
      final live = hub();
      var refreshes = 0;
      live.topic('/topic/missions').listen((_) {});
      live.catchUp.listen((_) => refreshes++);

      async.elapse(const Duration(seconds: 5));
      expect(refreshes, 0);
      async.elapse(const Duration(seconds: 25)); // at 6 s, then every 8 s
      expect(refreshes, 4);

      client.open();
      async.flushMicrotasks();
      expect(refreshes, 5); // one last catch-up
      async.elapse(const Duration(minutes: 2));
      expect(refreshes, 5);
      live.dispose();
    });
  });

  test('a message reaches the screen listening to its topic', () async {
    final live = hub();
    final heard = <String?>[];
    live.topic('/topic/units').listen(heard.add);
    await client.open();
    client.handlers['/topic/units']!(StompFrame(command: 'MESSAGE', body: '{"type":"refresh"}'));
    await pumpEventQueue();
    expect(heard, ['{"type":"refresh"}']);
    live.dispose();
    expect(client.closed, isTrue);
  });
}
