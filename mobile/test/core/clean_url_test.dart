import 'package:flutter_test/flutter_test.dart';
import 'package:najda/core/utils/clean_url.dart';

void main() {
  test('stray slashes never reach the backend', () {
    expect(cleanUrl('https://api.example.com/'), 'https://api.example.com');
    expect(cleanUrl('wss://api.example.com//ws'), 'wss://api.example.com/ws');
    expect(cleanUrl(' http://10.0.2.2:8080 '), 'http://10.0.2.2:8080');
  });
}
