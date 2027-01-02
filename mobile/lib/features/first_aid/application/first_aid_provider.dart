import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_client.dart';
import '../../../core/network/json.dart';
import '../domain/first_aid.dart';

/// Loaded when the page opens, and again the next time: a side page, so nothing waits for it.
final firstAidProvider = FutureProvider.autoDispose<FirstAidContent>(
  (ref) async => FirstAidContent.fromJson(
    asJsonMap(await ref.watch(apiClientProvider).get('/api/first-aid')),
  ),
  retry: (_, _) => null,
);
