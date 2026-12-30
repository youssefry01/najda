import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:stomp_dart_client/stomp_dart_client.dart';

import '../network/api_client.dart';

final stompHubProvider = Provider<StompHub>((ref) {
  final auth = ref.watch(firebaseAuthProvider);
  final hub = StompHub(
    ref.watch(appConfigProvider).wsUrl,
    getToken: () async => auth.currentUser?.getIdToken(),
  );
  ref.onDispose(hub.dispose);
  return hub;
});

/// One shared live-update connection for the whole app.
///
/// The socket opens when the first screen listens to a topic and closes when the last one stops. Topics are
/// reference-counted and re-subscribed after every reconnect. Messages carry no data, only "this changed": screens
/// refetch over REST, where access is checked.
///
/// [catchUp] fires whenever something may have been missed: after a reconnect and, while the socket cannot be used at
/// all (some networks and VPNs block it), every few seconds -- so no screen depends on the socket working.
class StompHub {
  StompHub(
    this._url, {
    required this.getToken,
    this.createClient = _defaultClient,
    this.backupAfter = const Duration(seconds: 6),
    this.backupEvery = const Duration(seconds: 8),
  });

  final String _url;

  /// The signed-in user's ID token. The server only accepts connections that carry one.
  final Future<String?> Function() getToken;
  final StompClient Function(StompConfig config) createClient;
  final Duration backupAfter;
  final Duration backupEvery;

  final Map<String, _Topic> _topics = {};
  final StreamController<void> _catchUp = StreamController<void>.broadcast();

  /// Read by the client at every connect; [_refreshToken] keeps it current.
  final Map<String, String> _connectHeaders = {};

  StompClient? _client;
  Timer? _backupDelay;
  Timer? _backupTimer;
  bool _connected = false;
  bool _hasConnectedBefore = false;

  static StompClient _defaultClient(StompConfig config) => StompClient(config: config);

  /// Emits when data sources should refetch because an event may have been missed.
  Stream<void> get catchUp => _catchUp.stream;

  /// Frame bodies published on [destination] (`null` for an empty body).
  Stream<String?> topic(String destination) {
    final topic = _topics.putIfAbsent(
      destination,
      () => _Topic(destination, onListen: _onListen, onCancel: _onCancel),
    );
    return topic.controller.stream;
  }

  void _onListen(_Topic topic) {
    _ensureClient();
    if (_connected) _subscribe(topic);
  }

  void _onCancel(_Topic topic) {
    topic.unsubscribe?.call();
    topic.unsubscribe = null;
    _topics.remove(topic.destination);
    unawaited(topic.controller.close());
    if (_topics.isEmpty) _disconnect();
  }

  void _ensureClient() {
    if (_client != null) return;
    _client = createClient(
      StompConfig(
        url: _url,
        reconnectDelay: const Duration(seconds: 5),
        connectionTimeout: const Duration(seconds: 10),
        beforeConnect: _refreshToken,
        stompConnectHeaders: _connectHeaders,
        onConnect: _onConnect,
        onDisconnect: (_) => _onLost(),
        onWebSocketDone: _onLost,
        // Errors are expected on flaky mobile networks; the client retries on
        // its own and consumers recover through [catchUp].
        onWebSocketError: (_) => _onLost(),
        onStompError: (_) {},
      ),
    )..activate();
    _scheduleBackup();
  }

  /// Before every (re)connect: an ID token lives one hour, a shift lasts longer.
  Future<void> _refreshToken() async {
    String? token;
    try {
      token = await getToken();
    } catch (_) {
      token = null; // offline: the connection attempt fails too, and is retried
    }
    _connectHeaders.clear();
    if (token != null) _connectHeaders['Authorization'] = 'Bearer $token';
  }

  void _onConnect(StompFrame frame) {
    final mayHaveMissedEvents = _hasConnectedBefore || _backupTimer != null;
    _stopBackup();
    _connected = true;
    for (final topic in _topics.values) {
      _subscribe(topic);
    }
    if (mayHaveMissedEvents) _catchUp.add(null);
    _hasConnectedBefore = true;
  }

  void _onLost() {
    _connected = false;
    if (_client != null) _scheduleBackup();
  }

  void _scheduleBackup() {
    if (_backupDelay != null || _backupTimer != null) return;
    _backupDelay = Timer(backupAfter, () {
      _backupDelay = null;
      _catchUp.add(null);
      _backupTimer = Timer.periodic(backupEvery, (_) => _catchUp.add(null));
    });
  }

  void _stopBackup() {
    _backupDelay?.cancel();
    _backupTimer?.cancel();
    _backupDelay = null;
    _backupTimer = null;
  }

  void _subscribe(_Topic topic) {
    topic.unsubscribe?.call();
    topic.unsubscribe = _client?.subscribe(
      destination: topic.destination,
      callback: (frame) {
        if (!topic.controller.isClosed) topic.controller.add(frame.body);
      },
    );
  }

  void _disconnect() {
    _stopBackup();
    final client = _client;
    _client = null;
    client?.deactivate();
    _connected = false;
    _hasConnectedBefore = false;
  }

  void dispose() {
    _disconnect();
    for (final topic in _topics.values) {
      unawaited(topic.controller.close());
    }
    _topics.clear();
    unawaited(_catchUp.close());
  }
}

class _Topic {
  _Topic(
    this.destination, {
    required void Function(_Topic) onListen,
    required void Function(_Topic) onCancel,
  }) {
    controller = StreamController<String?>.broadcast(
      onListen: () => onListen(this),
      onCancel: () => onCancel(this),
    );
  }

  final String destination;
  // The owning StompHub closes this controller when the topic is cancelled or
  // disposed; the analyzer cannot track that ownership across callbacks.
  // ignore: close_sinks
  late final StreamController<String?> controller;
  StompUnsubscribe? unsubscribe;
}
