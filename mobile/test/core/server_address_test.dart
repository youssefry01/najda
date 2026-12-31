import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:najda/core/config/server_address.dart';
import 'package:shared_preferences/shared_preferences.dart';

const _site = 'https://www.najda.tech';
const _builtIn = ServerAddress(
  apiBaseUrl: 'https://najda-68ek.onrender.com',
  wsUrl: 'wss://najda-68ek.onrender.com/ws',
);
const _vps = {
  'apiBaseUrl': 'https://api.najda.tech',
  'wsUrl': 'wss://api.najda.tech/ws',
};

/// The web app, answering with [reply]; `null` means it cannot be reached.
class _Site implements HttpClientAdapter {
  _Site(this.reply);

  Object? reply;
  final asked = <Uri>[];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    asked.add(options.uri);
    if (reply == null) throw TimeoutException('unreachable');
    return ResponseBody.fromString(
      reply is String ? reply! as String : jsonEncode(reply),
      200,
      headers: {
        'content-type': [reply is String ? 'text/html' : 'application/json'],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

void main() {
  late SharedPreferences preferences;
  final site = _Site(null);
  final dio = Dio()..httpClientAdapter = site;

  Future<ServerAddress> start({String webAppUrl = _site}) =>
      ServerAddressResolver(
        preferences,
        dio: dio,
      ).resolve(builtIn: _builtIn, webAppUrl: webAppUrl);

  setUp(() async {
    SharedPreferences.setMockInitialValues({});
    preferences = await SharedPreferences.getInstance();
    site
      ..reply = null
      ..asked.clear();
  });

  test('uses the address the web app publishes', () async {
    site.reply = _vps;
    expect((await start()).apiBaseUrl, 'https://api.najda.tech');
    expect(site.asked.single, Uri.parse('$_site/api/app-config'));
  });

  test('without an answer: the last published address, else its own', () async {
    expect(await start(), _builtIn);

    site.reply = _vps;
    await start();
    site.reply = null;
    expect((await start()).wsUrl, 'wss://api.najda.tech/ws');
  });

  test('an answer that is not an address changes nothing', () async {
    for (final reply in [
      '<html>Sign in to Wi-Fi</html>',
      <String, Object>{},
      {'apiBaseUrl': 5},
      <Object>[],
    ]) {
      site.reply = reply;
      expect(await start(), _builtIn, reason: '$reply');
    }
  });

  test('never follows an address that is not ours or not encrypted', () async {
    for (final api in [
      'https://evil.example',
      'https://najda.tech.evil.example',
      'https://evilnajda.tech',
      'https://api.najda.tech@evil.example',
      'https://someone-else.onrender.com',
      'http://api.najda.tech',
      '',
    ]) {
      site.reply = {..._vps, 'apiBaseUrl': api};
      expect(await start(), _builtIn, reason: api);
    }
    for (final ws in ['ws://api.najda.tech/ws', 'wss://evil.example/ws']) {
      site.reply = {..._vps, 'wsUrl': ws};
      expect(await start(), _builtIn, reason: ws);
    }
  });

  test('a saved address is checked again before it is used', () async {
    for (final saved in [
      'not json',
      jsonEncode({..._vps, 'wsUrl': 'wss://evil.example/ws'}),
    ]) {
      await preferences.setString('server_address', saved);
      expect(await start(), _builtIn, reason: saved);
    }
  });

  test('local development never asks', () async {
    site.reply = _vps;
    expect(await start(webAppUrl: 'http://192.168.1.10:3000'), _builtIn);
    expect(site.asked, isEmpty);
  });
}
