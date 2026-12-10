#!/usr/bin/env python3
"""One-time (idempotent) setup of the iOS flavors, the iOS counterpart of scripts/setup_android.sh.

Flutter maps `--flavor local` onto an Xcode *scheme* named `local` and the build configurations
`Debug-local` / `Release-local` / `Profile-local`. This script adds those for `local`, `qa` and
`production` to ios/Runner.xcodeproj so nobody has to click through Xcode (and so the result is
reviewable in a diff). Running it again changes nothing.

What it does
  * clones the Debug / Release / Profile build configurations of the project, the Runner target and
    the RunnerTests target once per flavor (named `<Mode>-<flavor>`);
  * points each Runner configuration at ios/Flutter/<Mode>-<flavor>.xcconfig, which carries the
    flavor's bundle id, display name, entitlements and sign-in redirect schemes;
  * copies the shared Runner scheme to one scheme per flavor, wired to that flavor's configurations;
  * moves the project's iOS deployment target to 15.0 (what Flutter's generated Swift package asks for);
  * gives the three original configurations the production bundle id instead of com.example.najda.

Run from mobile/:  python3 scripts/ios_setup_flavors.py
"""
from __future__ import annotations

import hashlib
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "ios"
PBXPROJ = ROOT / "Runner.xcodeproj" / "project.pbxproj"
SCHEMES = ROOT / "Runner.xcodeproj" / "xcshareddata" / "xcschemes"

FLAVORS = {  # flavor -> bundle id (must match lib/core/config/flavor.dart)
    "local": "com.najda.mobile.local",
    "qa": "com.najda.mobile.test",
    "production": "com.najda.mobile",
}
MODES = ("Debug", "Release", "Profile")
DEPLOYMENT_TARGET = "15.0"

RUNNER_LIST = "97C147051CF9000F007C117D"  # Build configuration list for PBXNativeTarget "Runner"
TESTS_LIST = "331C8087294A63A400263BE5"  # ... for PBXNativeTarget "RunnerTests"
PROJECT_LIST = "97C146E91CF9000F007C117D"  # ... for PBXProject "Runner"
FLUTTER_GROUP = "9740EEB11CF90186004384FC"
RUNNER_GROUP = "97C146F01CF9000F007C117D"


def new_id(seed: str, taken: set[str]) -> str:
    """A stable 24-hex object id derived from [seed], so a re-run (or a re-generation) gives the same ids."""
    candidate = hashlib.sha1(seed.encode()).hexdigest()[:24].upper()
    n = 0
    while candidate in taken:
        n += 1
        candidate = hashlib.sha1(f"{seed}#{n}".encode()).hexdigest()[:24].upper()
    taken.add(candidate)
    return candidate


def main() -> int:
    text = PBXPROJ.read_text()
    if "Debug-local" in text:
        print("iOS flavors are already set up - nothing to do.")
        return 0

    taken = set(re.findall(r"\b[0-9A-F]{24}\b", text))

    # ---- locate the configuration lists and the build configurations they own ----------------------
    list_re = re.compile(
        r"(\t\t(?P<id>[0-9A-F]{24}) /\* Build configuration list for [^*]+ \*/ = \{\n"
        r"\t\t\tisa = XCConfigurationList;\n\t\t\tbuildConfigurations = \(\n)"
        r"(?P<entries>(?:\t\t\t\t[0-9A-F]{24} /\* [^*]+ \*/,\n)+)"
        r"(?P<tail>\t\t\t\);)"
    )
    lists = {m["id"]: m for m in list_re.finditer(text)}
    for needed in (RUNNER_LIST, TESTS_LIST, PROJECT_LIST):
        if needed not in lists:
            sys.exit(f"Unexpected project layout: configuration list {needed} not found.")

    def entries_of(list_id: str) -> dict[str, str]:
        return {
            name: cid
            for cid, name in re.findall(r"\t\t\t\t([0-9A-F]{24}) /\* ([^*]+) \*/,\n", lists[list_id]["entries"])
        }

    cfg_re = re.compile(
        r"\t\t(?P<id>[0-9A-F]{24}) /\* (?P<name>[^*]+) \*/ = \{\n\t\t\tisa = XCBuildConfiguration;\n.*?\n\t\t\};\n",
        re.S,
    )
    blocks = {m["id"]: m.group(0) for m in cfg_re.finditer(text)}

    # ---- new xcconfig file references (one per Runner configuration) --------------------------------
    file_refs: list[str] = []
    xcconfig_ref: dict[tuple[str, str], str] = {}
    for flavor in FLAVORS:
        for mode in MODES:
            ref = new_id(f"xcconfig/{mode}-{flavor}", taken)
            xcconfig_ref[(mode, flavor)] = ref
            fname = f"{mode}-{flavor}.xcconfig"
            file_refs.append(
                f"\t\t{ref} /* {fname} */ = {{isa = PBXFileReference; lastKnownFileType = text.xcconfig; "
                f"name = {fname}; path = Flutter/{fname}; sourceTree = \"<group>\"; }};\n"
            )
    entitlements_ref = new_id("file/Runner.entitlements", taken)
    file_refs.append(
        f"\t\t{entitlements_ref} /* Runner.entitlements */ = {{isa = PBXFileReference; "
        f"lastKnownFileType = text.plist.entitlements; path = Runner.entitlements; sourceTree = \"<group>\"; }};\n"
    )

    # ---- clone the configurations -------------------------------------------------------------------
    new_blocks: list[str] = []
    new_entries: dict[str, list[str]] = {RUNNER_LIST: [], TESTS_LIST: [], PROJECT_LIST: []}

    for list_id in (PROJECT_LIST, RUNNER_LIST, TESTS_LIST):
        originals = entries_of(list_id)
        for flavor, bundle in FLAVORS.items():
            for mode in MODES:
                block = blocks[originals[mode]]
                cid = new_id(f"cfg/{list_id}/{mode}-{flavor}", taken)
                name = f"{mode}-{flavor}"
                block = block.replace(originals[mode], cid, 1)
                block = re.sub(rf"/\* {mode} \*/ = \{{", f"/* {name} */ = {{", block, count=1)
                block = re.sub(rf"\t\t\tname = {mode};\n", f"\t\t\tname = {name};\n", block, count=1)

                if list_id == RUNNER_LIST:
                    ref = xcconfig_ref[(mode, flavor)]
                    # Debug.xcconfig / Release.xcconfig -> the flavor's own file (which includes them).
                    block = re.sub(
                        r"baseConfigurationReference = [0-9A-F]{24} /\* [^*]+ \*/;",
                        f"baseConfigurationReference = {ref} /* {name}.xcconfig */;",
                        block,
                    )
                    # The bundle id / display name now come from the xcconfig; a value here would override it.
                    block = re.sub(r"\t\t\t\tPRODUCT_BUNDLE_IDENTIFIER = [^;]+;\n", "", block)
                elif list_id == TESTS_LIST:
                    block = re.sub(
                        r"PRODUCT_BUNDLE_IDENTIFIER = [^;]+;",
                        f"PRODUCT_BUNDLE_IDENTIFIER = {bundle}.RunnerTests;",
                        block,
                    )
                new_blocks.append(block)
                new_entries[list_id].append(f"\t\t\t\t{cid} /* {name} */,\n")

    # ---- apply to the text -------------------------------------------------------------------------
    # 1. new configurations
    marker = "/* End XCBuildConfiguration section */"
    text = text.replace(marker, "".join(new_blocks) + marker, 1)

    # 2. register them in their lists
    for list_id, extra in new_entries.items():
        m = list_re.search(text, text.index(f"\t\t{list_id} /* Build configuration list"))
        start = m.start("tail")
        text = text[:start] + "".join(extra) + text[start:]

    # 3. file references + group membership
    text = text.replace("/* End PBXFileReference section */", "".join(file_refs) + "/* End PBXFileReference section */", 1)

    def add_children(text: str, group_id: str, lines: list[str]) -> str:
        m = re.search(rf"\t\t{group_id} /\* [^*]+ \*/ = \{{\n\t\t\tisa = PBXGroup;\n\t\t\tchildren = \(\n", text)
        if not m:  # groups without a name comment
            m = re.search(rf"\t\t{group_id} = \{{\n\t\t\tisa = PBXGroup;\n\t\t\tchildren = \(\n", text)
        end = text.index("\t\t\t);", m.end())
        return text[:end] + "".join(lines) + text[end:]

    text = add_children(
        text,
        FLUTTER_GROUP,
        [f"\t\t\t\t{xcconfig_ref[(m_, f_)]} /* {m_}-{f_}.xcconfig */,\n" for f_ in FLAVORS for m_ in MODES],
    )
    text = add_children(text, RUNNER_GROUP, [f"\t\t\t\t{entitlements_ref} /* Runner.entitlements */,\n"])

    # 4. deployment target + bundle id of the three original configurations
    text = text.replace("IPHONEOS_DEPLOYMENT_TARGET = 13.0;", f"IPHONEOS_DEPLOYMENT_TARGET = {DEPLOYMENT_TARGET};")
    text = text.replace("PRODUCT_BUNDLE_IDENTIFIER = com.example.najda.RunnerTests;", "PRODUCT_BUNDLE_IDENTIFIER = com.najda.mobile.RunnerTests;")
    text = text.replace("PRODUCT_BUNDLE_IDENTIFIER = com.example.najda;", "PRODUCT_BUNDLE_IDENTIFIER = com.najda.mobile;")

    PBXPROJ.write_text(text)

    # ---- schemes -----------------------------------------------------------------------------------
    base = (SCHEMES / "Runner.xcscheme").read_text()
    for flavor in FLAVORS:
        scheme = re.sub(
            r'buildConfiguration = "(Debug|Release|Profile)"',
            lambda m: f'buildConfiguration = "{m.group(1)}-{flavor}"',
            base,
        )
        (SCHEMES / f"{flavor}.xcscheme").write_text(scheme)

    print(f"Added {len(new_blocks)} build configurations, {len(FLAVORS)} schemes and {len(file_refs)} file references.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
