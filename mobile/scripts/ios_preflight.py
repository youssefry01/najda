#!/usr/bin/env python3
"""iOS readiness preflight for NAJDA. Needs only Python 3.9+ -- no Mac, no Xcode, no Flutter.

It answers "would an iOS build of this repo be configured correctly?" by checking, statically, the things that
usually fail late (on a Mac, or in App Store Connect) and are cheap to catch early:

  * the Xcode project parses and every object reference resolves, each flavor has its configurations and scheme;
  * bundle ids agree between Dart (lib/core/config/flavor.dart), the xcconfig files and Firebase / Google setup;
  * every plugin that needs an Info.plist permission string / background mode / URL scheme has it;
  * entitlements, deployment target, Podfile flavor mapping, ATS, app icon (no alpha), localizations;
  * with --app: the *built* Runner.app (bundle id, resolved variables, the right env file bundled and no other).

Usage (from mobile/):
  python3 scripts/ios_preflight.py                       # source checks; unfinished sign-in ids are warnings
  python3 scripts/ios_preflight.py --strict production   # ...and they are errors for the production flavor
  python3 scripts/ios_preflight.py --app build/ios/iphoneos/Runner.app --flavor production --strict production

Exit status 1 when anything is an ERROR; warnings never fail the run.
"""
from __future__ import annotations

import argparse
import plistlib
import re
import struct
import sys
from pathlib import Path

MOBILE = Path(__file__).resolve().parent.parent
IOS = MOBILE / "ios"
MIN_IOS = (15, 0)
FLAVORS = ("local", "qa", "production")
MODES = ("Debug", "Release", "Profile")
ENV_FILE = {"local": ".env.local", "qa": ".env.test", "production": ".env.production"}

errors: list[str] = []
warnings: list[str] = []


def error(msg: str) -> None:
    errors.append(msg)
    print(f"  ERROR  {msg}")


def warn(msg: str) -> None:
    warnings.append(msg)
    print(f"  warn   {msg}")


def ok(msg: str) -> None:
    print(f"  ok     {msg}")


def section(title: str) -> None:
    print(f"\n== {title}")


# ---------------------------------------------------------------------------------------------------------
# A small parser for the old-style (OpenStep) property list that project.pbxproj is written in.
# ---------------------------------------------------------------------------------------------------------
_TOKEN = re.compile(
    r"""\s*(?:
      /\*.*?\*/ |                      # comment
      //[^\n]* |                       # line comment
      (?P<str>"(?:\\.|[^"\\])*") |
      (?P<atom>[A-Za-z0-9_./$\-+*:<>@~]+) |
      (?P<punct>[{}();=,])
    )""",
    re.S | re.X,
)


def parse_pbxproj(text: str):
    pos = 0
    tokens: list[tuple[str, str]] = []
    # skip the "// !$*UTF8*$!" header, which the line-comment rule swallows
    while pos < len(text):
        m = _TOKEN.match(text, pos)
        if not m:
            if text[pos:].strip() == "":
                break
            raise ValueError(f"unparseable text near offset {pos}: {text[pos:pos + 40]!r}")
        pos = m.end()
        if m.group("str") is not None:
            raw = m.group("str")[1:-1]
            tokens.append(("s", re.sub(r"\\(.)", r"\1", raw)))
        elif m.group("atom") is not None:
            tokens.append(("s", m.group("atom")))
        elif m.group("punct") is not None:
            tokens.append(("p", m.group("punct")))
    idx = 0

    def value():
        nonlocal idx
        kind, tok = tokens[idx]
        if kind == "p" and tok == "{":
            idx += 1
            out = {}
            while not (tokens[idx][0] == "p" and tokens[idx][1] == "}"):
                key = tokens[idx][1]
                assert tokens[idx + 1] == ("p", "="), f"expected '=' after {key}"
                idx += 2
                out[key] = value()
                assert tokens[idx] == ("p", ";"), f"expected ';' after value of {key}"
                idx += 1
            idx += 1
            return out
        if kind == "p" and tok == "(":
            idx += 1
            out = []
            while not (tokens[idx][0] == "p" and tokens[idx][1] == ")"):
                out.append(value())
                if tokens[idx] == ("p", ","):
                    idx += 1
            idx += 1
            return out
        idx += 1
        return tok

    result = value()
    if idx != len(tokens):
        raise ValueError("trailing content after the root object")
    return result


# ---------------------------------------------------------------------------------------------------------
def read_xcconfig(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    for line in path.read_text().splitlines():
        line = line.strip()
        if not line or line.startswith("//") or line.startswith("#"):
            continue
        key, _, value = line.partition("=")
        values[key.strip()] = value.strip()
    return values


def dart_application_ids() -> dict[str, str]:
    src = (MOBILE / "lib/core/config/flavor.dart").read_text()
    start = src.index("String get applicationId")
    body = src[start : src.index("};", start)]  # only this switch, not the releaseChannel one below it
    return {m[0]: m[1] for m in re.findall(r"Flavor\.(\w+) => '([^']+)'", body)}


def pubspec_dependencies() -> set[str]:
    deps: set[str] = set()
    in_deps = False
    for line in (MOBILE / "pubspec.yaml").read_text().splitlines():
        if re.match(r"^dependencies:", line):
            in_deps = True
            continue
        if in_deps and re.match(r"^\S", line):
            in_deps = False
        m = re.match(r"^  ([a-z0-9_]+):", line)
        if in_deps and m:
            deps.add(m.group(1))
    return deps


def png_info(path: Path) -> tuple[int, int, int]:
    data = path.read_bytes()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG")
    w, h, _bit_depth, color_type = struct.unpack(">IIBB", data[16:26])
    return w, h, color_type


def version_tuple(text: str) -> tuple[int, ...]:
    return tuple(int(p) for p in re.findall(r"\d+", text)[:2]) or (0,)


# ---------------------------------------------------------------------------------------------------------
# 1. Xcode project
# ---------------------------------------------------------------------------------------------------------
def check_project() -> dict:
    section("Xcode project")
    path = IOS / "Runner.xcodeproj/project.pbxproj"
    text = path.read_text()
    try:
        root = parse_pbxproj(text)
    except Exception as exc:  # noqa: BLE001 - any parse failure is the finding
        error(f"project.pbxproj does not parse: {exc}")
        return {}
    objects = root["objects"]
    ok(f"project.pbxproj parses ({len(objects)} objects)")

    # every object id mentioned anywhere must exist
    ids = set(objects)
    dangling = set()

    def walk(node, parent_key=""):
        if isinstance(node, dict):
            for k, v in node.items():
                walk(v, k)
        elif isinstance(node, list):
            for v in node:
                walk(v, parent_key)
        elif isinstance(node, str) and re.fullmatch(r"[0-9A-F]{24}", node) and node not in ids:
            dangling.add((parent_key, node))

    walk({k: v for k, v in root.items() if k != "objects"})
    for obj in objects.values():
        walk(obj)
    if dangling:
        error("dangling object references: " + ", ".join(f"{k}={v}" for k, v in sorted(dangling)[:6]))
    else:
        ok("every object reference resolves")

    projects = [o for o in objects.values() if o.get("isa") == "PBXProject"]
    targets = {objects[t]["name"]: objects[t] for t in projects[0]["targets"]}
    lists = {
        "project": objects[projects[0]["buildConfigurationList"]],
        "Runner": objects[targets["Runner"]["buildConfigurationList"]],
        "RunnerTests": objects[targets["RunnerTests"]["buildConfigurationList"]],
    }
    configs = {
        owner: {objects[c]["name"]: objects[c] for c in lst["buildConfigurations"]} for owner, lst in lists.items()
    }

    bundle_ids = dart_application_ids()
    for flavor in FLAVORS:
        for mode in MODES:
            name = f"{mode}-{flavor}"
            missing = [o for o in configs if name not in configs[o]]
            if missing:
                error(f"build configuration '{name}' is missing from: {', '.join(missing)}  (run scripts/ios_setup_flavors.py)")
                continue
            runner = configs["Runner"][name]
            settings = runner["buildSettings"]
            if "PRODUCT_BUNDLE_IDENTIFIER" in settings:
                error(f"{name}: PRODUCT_BUNDLE_IDENTIFIER is set on the Runner target and overrides the flavor's xcconfig")
            ref = objects.get(runner.get("baseConfigurationReference", ""), {})
            expected = f"{mode}-{flavor}.xcconfig"
            if not str(ref.get("path", "")).endswith(expected):
                error(f"{name}: base configuration should be {expected}, found {ref.get('path')!r}")
            tests_id = configs["RunnerTests"][name]["buildSettings"].get("PRODUCT_BUNDLE_IDENTIFIER", "")
            if flavor in bundle_ids and tests_id != f"{bundle_ids[flavor]}.RunnerTests":
                error(f"{name}: RunnerTests bundle id is {tests_id!r}")
        if all(f"{m}-{flavor}" in configs["Runner"] for m in MODES):
            ok(f"flavor '{flavor}': Debug/Release/Profile configurations in project, Runner and RunnerTests")

    for owner, group in configs.items():
        for name, cfg in group.items():
            target = cfg["buildSettings"].get("IPHONEOS_DEPLOYMENT_TARGET")
            if target and version_tuple(target) < MIN_IOS:
                error(f"{owner}/{name}: IPHONEOS_DEPLOYMENT_TARGET {target} is below {'.'.join(map(str, MIN_IOS))}")
    package_swift = IOS / "Flutter/ephemeral/Packages/FlutterGeneratedPluginSwiftPackage/Package.swift"
    if package_swift.exists():
        m = re.search(r'\.iOS\("([\d.]+)"\)', package_swift.read_text())
        if m and version_tuple(m.group(1)) > MIN_IOS:
            error(f"Flutter's generated Swift package needs iOS {m.group(1)}; raise MIN_IOS and the deployment target")
    ok(f"deployment target is at least iOS {'.'.join(map(str, MIN_IOS))} everywhere")

    if "com.example" in text:
        error("project.pbxproj still contains a com.example bundle id")
    else:
        ok("no com.example bundle id left in the project")

    # schemes
    for flavor in FLAVORS:
        scheme = IOS / f"Runner.xcodeproj/xcshareddata/xcschemes/{flavor}.xcscheme"
        if not scheme.exists():
            error(f"scheme '{flavor}' is missing: `flutter build ios --flavor {flavor}` cannot find it")
            continue
        used = set(re.findall(r'buildConfiguration = "([^"]+)"', scheme.read_text()))
        bad = {u for u in used if not u.endswith(f"-{flavor}")}
        if bad:
            error(f"scheme '{flavor}' still uses configurations {sorted(bad)}")
        else:
            ok(f"scheme '{flavor}' uses only *-{flavor} configurations")
    return objects


# ---------------------------------------------------------------------------------------------------------
# 2. Flavor settings (xcconfig) vs Dart
# ---------------------------------------------------------------------------------------------------------
def check_flavors(strict: set[str]) -> None:
    section("Flavors: bundle ids, entitlements, sign-in redirects")
    ids = dart_application_ids()
    if set(ids) != set(FLAVORS):
        error(f"flavor.dart applicationId covers {sorted(ids)}, expected {sorted(FLAVORS)}")
    for flavor in FLAVORS:
        path = IOS / f"Flutter/flavors/{flavor}.xcconfig"
        if not path.exists():
            error(f"{path.relative_to(MOBILE)} is missing")
            continue
        cfg = read_xcconfig(path)
        if cfg.get("PRODUCT_BUNDLE_IDENTIFIER") != ids.get(flavor):
            error(f"{flavor}: bundle id {cfg.get('PRODUCT_BUNDLE_IDENTIFIER')!r} != flavor.dart {ids.get(flavor)!r}")
        else:
            ok(f"{flavor}: bundle id {ids[flavor]} matches flavor.dart")
        if not cfg.get("NAJDA_DISPLAY_NAME"):
            error(f"{flavor}: NAJDA_DISPLAY_NAME is empty")
        ent = cfg.get("CODE_SIGN_ENTITLEMENTS")
        if ent and not (IOS / ent).exists():
            error(f"{flavor}: CODE_SIGN_ENTITLEMENTS points at {ent}, which does not exist")
        if flavor == "production" and not ent:
            error("production: no CODE_SIGN_ENTITLEMENTS, so push notifications cannot work in the released app")
        for key, shape in (
            ("GOOGLE_REVERSED_CLIENT_ID", r"com\.googleusercontent\.apps\.[0-9]+-[a-z0-9]+"),
            ("FIREBASE_ENCODED_APP_ID", r"app-1-[0-9]+-ios-[0-9a-f]+"),
        ):
            value = cfg.get(key, "")
            if "REPLACE_ME" in value or not value:
                (error if flavor in strict else warn)(
                    f"{flavor}: {key} is still a placeholder -> fill {ENV_FILE[flavor]} and run `python3 scripts/ios_sync_env.py`"
                )
            elif not re.fullmatch(shape, value):
                error(f"{flavor}: {key} = {value!r} does not look right")
            else:
                ok(f"{flavor}: {key} is set")

    ents = IOS / "Runner/Runner.entitlements"
    if ents.exists():
        data = plistlib.loads(ents.read_bytes())
        if "aps-environment" not in data:
            error("Runner.entitlements has no aps-environment (push)")
    else:
        error("ios/Runner/Runner.entitlements is missing")


# ---------------------------------------------------------------------------------------------------------
# 3. Info.plist vs the plugins the app uses
# ---------------------------------------------------------------------------------------------------------
USAGE_KEYS = {
    "geolocator": ["NSLocationWhenInUseUsageDescription"],
    "location": ["NSLocationWhenInUseUsageDescription"],
    "image_picker": ["NSCameraUsageDescription", "NSPhotoLibraryUsageDescription"],
    "file_picker": ["NSPhotoLibraryUsageDescription"],
    "record": ["NSMicrophoneUsageDescription"],
    "local_auth": ["NSFaceIDUsageDescription"],
}


def check_plist(plist: dict, *, built: bool, strict: set[str], flavor: str | None) -> None:
    deps = pubspec_dependencies()
    needed: dict[str, str] = {}
    for dep, keys in USAGE_KEYS.items():
        if dep in deps:
            for key in keys:
                needed.setdefault(key, dep)
    for key, dep in sorted(needed.items()):
        text = plist.get(key)
        if not isinstance(text, str) or not text.strip():
            error(f"Info.plist: {key} is missing (used by {dep}); iOS ends the app the moment it asks for it")
        elif len(text.strip()) < 25:
            warn(f"Info.plist: {key} is very short: {text!r}")
        else:
            ok(f"{key} present ({dep})")

    if "geolocator" in deps:
        # location_service.dart asks for precise location with this purpose key (iOS "Approximate" trap).
        purposes = plist.get("NSLocationTemporaryUsageDescriptionDictionary", {})
        if purposes.get("EmergencyReport"):
            ok("NSLocationTemporaryUsageDescriptionDictionary has the EmergencyReport purpose")
        else:
            error("Info.plist: NSLocationTemporaryUsageDescriptionDictionary > EmergencyReport is missing; "
                  "requestTemporaryFullAccuracy would fail and 'Approximate' location would block emergency reports")

    if "firebase_messaging" in deps:
        if "remote-notification" in plist.get("UIBackgroundModes", []):
            ok("UIBackgroundModes has remote-notification (push + phone verification)")
        else:
            error("Info.plist: UIBackgroundModes lacks remote-notification")

    schemes = [s for t in plist.get("CFBundleURLTypes", []) for s in t.get("CFBundleURLSchemes", [])]
    if "google_sign_in" in deps:
        if any(s == "$(GOOGLE_REVERSED_CLIENT_ID)" or s.startswith("com.googleusercontent.apps.") for s in schemes):
            ok("Google Sign-In redirect URL scheme registered")
        else:
            error("Info.plist: no Google Sign-In redirect scheme (CFBundleURLTypes)")
    if "firebase_auth" in deps:
        if any(s == "$(FIREBASE_ENCODED_APP_ID)" or s.startswith("app-1-") for s in schemes):
            ok("Firebase phone-verification redirect URL scheme registered")
        else:
            error("Info.plist: no Firebase phone-verification redirect scheme (CFBundleURLTypes)")

    arb = sorted((MOBILE / "lib/l10n/arb").glob("app_*.arb"))
    locales = {p.stem.removeprefix("app_") for p in arb}
    declared = set(plist.get("CFBundleLocalizations", []))
    if locales and not locales <= declared:
        error(f"Info.plist: CFBundleLocalizations {sorted(declared)} lacks {sorted(locales - declared)}; iOS will not offer those languages")
    else:
        ok(f"CFBundleLocalizations covers {sorted(locales)}")

    ats = plist.get("NSAppTransportSecurity", {})
    if ats.get("NSAllowsArbitraryLoads"):
        error("Info.plist: NSAllowsArbitraryLoads is on; use https (NSAllowsLocalNetworking already covers LAN testing)")
    else:
        ok("App Transport Security is not disabled")
    if "ITSAppUsesNonExemptEncryption" not in plist:
        warn("Info.plist: ITSAppUsesNonExemptEncryption is not set; App Store Connect will ask on every build")

    if built:
        unresolved = [f"{k}={v}" for k, v in plist.items() if isinstance(v, str) and "$(" in v]
        unresolved += [s for s in schemes if "$(" in s]
        if unresolved:
            error(f"built Info.plist still has unresolved variables: {unresolved}")
        else:
            ok("built Info.plist has no unresolved $(VARIABLES)")
        if "REPLACE_ME" in repr(plist):
            (error if flavor in strict else warn)("built Info.plist still contains REPLACE_ME sign-in placeholders")
        if str(plist.get("CFBundleIdentifier", "")).startswith("com.example"):
            error("built app has a com.example bundle id")
        minimum = plist.get("MinimumOSVersion", "")
        if minimum and version_tuple(minimum) < MIN_IOS:
            error(f"built app MinimumOSVersion is {minimum}")
        if flavor:
            expected = dart_application_ids().get(flavor)
            if plist.get("CFBundleIdentifier") != expected:
                error(f"built bundle id {plist.get('CFBundleIdentifier')!r} != {expected!r} for flavor {flavor}")
            else:
                ok(f"built bundle id is {expected}")
    else:
        name = plist.get("CFBundleDisplayName", "")
        if "NAJDA_DISPLAY_NAME" not in name:
            warn("Info.plist: CFBundleDisplayName is not driven by NAJDA_DISPLAY_NAME (flavors would share one name)")


def check_source_plist(strict: set[str]) -> None:
    section("Info.plist, entitlements, permissions")
    path = IOS / "Runner/Info.plist"
    try:
        plist = plistlib.loads(path.read_bytes())
    except Exception as exc:  # noqa: BLE001
        error(f"Info.plist does not parse: {exc}")
        return
    check_plist(plist, built=False, strict=strict, flavor=None)


# ---------------------------------------------------------------------------------------------------------
# 4. Podfile, icons, env template
# ---------------------------------------------------------------------------------------------------------
def check_podfile() -> None:
    section("CocoaPods")
    path = IOS / "Podfile"
    if not path.exists():
        error("ios/Podfile is missing: every plugin here is CocoaPods-based, and the default Podfile does not know the flavor configurations")
        return
    text = path.read_text()
    m = re.search(r"^platform :ios, '([\d.]+)'", text, re.M)
    if not m or version_tuple(m.group(1)) < MIN_IOS:
        error(f"Podfile platform is {m.group(1) if m else 'not set'}, expected >= {'.'.join(map(str, MIN_IOS))}")
    else:
        ok(f"Podfile platform :ios, {m.group(1)}")
    missing = [f"{mo}-{fl}" for fl in FLAVORS for mo in MODES if f"'{mo}-{fl}'" not in text]
    if missing:
        error(f"Podfile does not map build configurations: {', '.join(missing)}")
    else:
        ok("Podfile maps all 9 flavor build configurations")


def check_icons() -> None:
    section("App icon")
    folder = IOS / "Runner/Assets.xcassets/AppIcon.appiconset"
    marketing = folder / "Icon-App-1024x1024@1x.png"
    if not marketing.exists():
        error("1024x1024 marketing icon is missing")
        return
    w, h, color = png_info(marketing)
    if (w, h) != (1024, 1024):
        error(f"marketing icon is {w}x{h}, must be 1024x1024")
    elif color in (4, 6):
        error("marketing icon has an alpha channel; App Store Connect rejects it (flatten it onto a solid background)")
    else:
        ok("1024x1024 icon, no alpha channel")


def check_env_template() -> None:
    section("Dart / env template")
    example = (MOBILE / ".env.example").read_text()
    for key in ("FIREBASE_IOS_APP_ID", "GOOGLE_IOS_CLIENT_ID"):
        if re.search(rf"^{key}=", example, re.M):
            ok(f".env.example documents {key}")
        else:
            error(f".env.example does not list {key}")
    config = (MOBILE / "lib/core/config/app_config.dart").read_text()
    for key in ("FIREBASE_IOS_APP_ID", "GOOGLE_IOS_CLIENT_ID"):
        if key in config:
            ok(f"app_config.dart reads {key}")
        else:
            error(f"app_config.dart never reads {key}: iOS would silently use the web Firebase app id")
    cleartext = []
    for dart in (MOBILE / "lib").rglob("*.dart"):
        for n, line in enumerate(dart.read_text().splitlines(), 1):
            if re.search(r"""['"]http://(?!localhost|127\.0\.0\.1|10\.|192\.168\.)""", line) and not line.strip().startswith(("//", "///")):
                cleartext.append(f"{dart.relative_to(MOBILE)}:{n}")
    if cleartext:
        warn("hard-coded http:// URLs (blocked by App Transport Security on iPhone): " + ", ".join(cleartext[:5]))
    else:
        ok("no hard-coded http:// URLs in lib/")


# ---------------------------------------------------------------------------------------------------------
# 5. A built Runner.app
# ---------------------------------------------------------------------------------------------------------
def check_built_app(app: Path, flavor: str | None, strict: set[str]) -> None:
    section(f"Built app: {app}")
    info = app / "Info.plist"
    if not info.exists():
        error(f"{info} not found")
        return
    plist = plistlib.loads(info.read_bytes())
    check_plist(plist, built=True, strict=strict, flavor=flavor)
    assets = app / "Frameworks/App.framework/flutter_assets"
    if flavor and assets.exists():
        want = ENV_FILE[flavor]
        present = {p.name for p in assets.glob(".env*")}
        if want not in present:
            error(f"{want} is not bundled in the app")
        others = present - {want}
        if others:
            error(f"app bundles other flavors' env files {sorted(others)} (the flavor filter in pubspec.yaml failed)")
        elif want in present:
            ok(f"only {want} is bundled")
    ents = list(app.glob("embedded.mobileprovision"))
    ok("provisioning profile embedded") if ents else ok("no provisioning profile (an unsigned / simulator build)")


# ---------------------------------------------------------------------------------------------------------
def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--strict", default="", help="comma-separated flavors for which unfinished sign-in ids are errors")
    ap.add_argument("--app", type=Path, help="a built Runner.app to inspect instead of the source tree")
    ap.add_argument("--flavor", choices=FLAVORS, help="flavor the --app was built with")
    args = ap.parse_args()
    strict = {f for f in args.strict.split(",") if f}

    if args.app:
        check_built_app(args.app, args.flavor, strict)
    else:
        check_project()
        check_flavors(strict)
        check_source_plist(strict)
        check_podfile()
        check_icons()
        check_env_template()

    print(f"\n{len(errors)} error(s), {len(warnings)} warning(s)")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
