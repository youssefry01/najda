import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../utils/clean_url.dart';

/// Where the backend is: its API and its live-updates (WebSocket) address.
@immutable
class ServerAddress {
  const ServerAddress({required this.apiBaseUrl, required this.wsUrl});

  /// An address that came from outside the app, or `null` when it is incomplete or not one of ours. Everything a
  /// person sends goes there, sign-in included, so whoever changes the published address must not be able to
  /// point the app at a server of their own.
  static ServerAddress? trusted(Object? json) {
    if (json case {'apiBaseUrl': final String api, 'wsUrl': final String ws}) {
      final address = ServerAddress(
        apiBaseUrl: cleanUrl(api),
        wsUrl: cleanUrl(ws),
      );
      if (_isOurs(address.apiBaseUrl, 'https') &&
          _isOurs(address.wsUrl, 'wss')) {
        return address;
      }
    }
    return null;
  }

  static const _domain = 'najda.tech';
  static const _otherHosts = {
    'najda-68ek.onrender.com',
    'najda-test-i6c0.onrender.com',
  };

  static bool _isOurs(String url, String scheme) {
    final uri = Uri.tryParse(url);
    return uri != null &&
        uri.scheme == scheme &&
        uri.userInfo.isEmpty &&
        (uri.host.endsWith('.$_domain') || _otherHosts.contains(uri.host));
  }

  final String apiBaseUrl;
  final String wsUrl;

  Map<String, String> toJson() => {'apiBaseUrl': apiBaseUrl, 'wsUrl': wsUrl};

  @override
  bool operator ==(Object other) =>
      other is ServerAddress &&
      other.apiBaseUrl == apiBaseUrl &&
      other.wsUrl == wsUrl;

  @override
  int get hashCode => Object.hash(apiBaseUrl, wsUrl);
}

/// Finds the backend at startup. The web app publishes the address it uses itself, so the backend can move without a
/// new release. Never fails: without an answer the app uses the last published address, then the one it was built with.
class ServerAddressResolver {
  ServerAddressResolver(this._preferences, {Dio? dio})
    : _dio = dio ?? Dio(BaseOptions(connectTimeout: _patience));

  static const _storageKey = 'server_address';

  /// Opening an emergency app cannot wait long for this.
  static const _patience = Duration(seconds: 3);

  final SharedPreferences _preferences;
  final Dio _dio;

  Future<ServerAddress> resolve({
    required ServerAddress builtIn,
    required String webAppUrl,
  }) async {
    // Local development talks to the machine named in its env file, and to nothing else.
    if (!webAppUrl.startsWith('https://')) return builtIn;

    return await _published(webAppUrl) ?? _lastPublished() ?? builtIn;
  }

  Future<ServerAddress?> _published(String webAppUrl) async {
    try {
      final response = await _dio
          .get<Object?>('$webAppUrl/api/app-config')
          .timeout(_patience);
      final address = ServerAddress.trusted(response.data);
      if (address != null) {
        await _preferences.setString(_storageKey, jsonEncode(address.toJson()));
      }
      return address;
    } catch (error) {
      debugPrint('[Server] no published address: $error');
      return null;
    }
  }

  ServerAddress? _lastPublished() {
    try {
      final saved = _preferences.getString(_storageKey);
      return saved == null ? null : ServerAddress.trusted(jsonDecode(saved));
    } on FormatException {
      return null;
    }
  }
}
