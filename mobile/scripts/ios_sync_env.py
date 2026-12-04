#!/usr/bin/env python3
"""Copies the two iOS sign-in redirect strings out of a flavor's env file into its xcconfig.

Xcode builds Info.plist *before* Flutter bundles the env file, so the app's URL schemes cannot be read from it at
run time. Both strings are derived, not secret, and this script derives them so nobody types them by hand:

  GOOGLE_IOS_CLIENT_ID  123-abc.apps.googleusercontent.com  ->  GOOGLE_REVERSED_CLIENT_ID = com.googleusercontent.apps.123-abc
  FIREBASE_IOS_APP_ID   1:123:ios:0a1b2c                    ->  FIREBASE_ENCODED_APP_ID    = app-1-123-ios-0a1b2c

Run from mobile/ after filling .env.local / .env.test / .env.production (flavors whose env file is missing or has
no iOS values yet are skipped):   python3 scripts/ios_sync_env.py [local|qa|production ...]
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

MOBILE = Path(__file__).resolve().parent.parent
ENV_FILE = {"local": ".env.local", "qa": ".env.test", "production": ".env.production"}


def read_env(path: Path) -> dict[str, str]:
    values = {}
    for line in path.read_text().splitlines():
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            key, _, value = line.partition("=")
            values[key.strip()] = value.strip().strip("\"'")
    return values


def main(argv: list[str]) -> int:
    flavors = argv or list(ENV_FILE)
    status = 0
    for flavor in flavors:
        if flavor not in ENV_FILE:
            print(f"unknown flavor {flavor!r} (choose from {', '.join(ENV_FILE)})")
            return 2
        env_path = MOBILE / ENV_FILE[flavor]
        if not env_path.exists():
            print(f"{flavor}: {env_path.name} not found - skipped")
            continue
        env = read_env(env_path)
        client = re.fullmatch(r"(\d+-[a-z0-9]+)\.apps\.googleusercontent\.com", env.get("GOOGLE_IOS_CLIENT_ID", ""))
        app = re.fullmatch(r"1:(\d+):ios:([0-9a-f]+)", env.get("FIREBASE_IOS_APP_ID", ""))
        if not client or not app:
            print(
                f"{flavor}: GOOGLE_IOS_CLIENT_ID / FIREBASE_IOS_APP_ID missing or malformed in {env_path.name} - skipped"
            )
            status = 1
            continue
        target = MOBILE / f"ios/Flutter/flavors/{flavor}.xcconfig"
        text = target.read_text()
        text = re.sub(
            r"^GOOGLE_REVERSED_CLIENT_ID = .*$", f"GOOGLE_REVERSED_CLIENT_ID = com.googleusercontent.apps.{client[1]}", text, flags=re.M
        )
        text = re.sub(
            r"^FIREBASE_ENCODED_APP_ID = .*$", f"FIREBASE_ENCODED_APP_ID = app-1-{app[1]}-ios-{app[2]}", text, flags=re.M
        )
        target.write_text(text)
        print(f"{flavor}: updated {target.relative_to(MOBILE)}")
    return status


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
