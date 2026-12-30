/// An address from the env file, safe to append a path to: no trailing slash and no doubled one inside. The backend
/// refuses `//ws`, so one stray slash would otherwise switch live updates off.
String cleanUrl(String raw) => raw
    .trim()
    .replaceAllMapped(RegExp('([^:])/{2,}'), (match) => '${match[1]}/')
    .replaceAll(RegExp(r'/+$'), '');
