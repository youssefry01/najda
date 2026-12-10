#!/usr/bin/env python3
"""
Signs and sends requests to the Najda device API (protocol v1), exactly as the firmware must.

    python device_sign.py selftest
    python device_sign.py --url https://YOUR-APP.onrender.com --id NJD-KIT-000001 --secret <64 hex> event TEST
    python device_sign.py ... event BUTTON --category FIRE --readings tempC=71.2,smoke=612,flame=true
    python device_sign.py ... event CANCEL --cancels <eventId of the event to cancel>
    python device_sign.py ... heartbeat --battery 94
    python device_sign.py ... status

Only the Python standard library is used. The signing steps are the contract; see DeviceSigning.java:

    canonical = "v1\\n" + METHOD + "\\n" + path + "\\n" + timestamp + "\\n" + nonce + "\\n" + hex(sha256(body))
    signature = hex(hmac_sha256(key = secret as its 64 ASCII characters, msg = canonical))
"""
import argparse
import hashlib
import hmac
import json
import secrets
import sys
import time
import urllib.error
import urllib.request
import uuid


def sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def derive_secret(master_key: str, public_id: str, key_version: int) -> str:
    message = f"njd-device-v1|{public_id}|{key_version}".encode()
    return hmac.new(master_key.encode(), message, hashlib.sha256).hexdigest()


def sign(secret: str, method: str, path: str, timestamp: str, nonce: str, body: bytes) -> str:
    canonical = f"v1\n{method.upper()}\n{path}\n{timestamp}\n{nonce}\n{sha256_hex(body)}"
    return hmac.new(secret.encode(), canonical.encode(), hashlib.sha256).hexdigest()


def selftest() -> int:
    """The same vectors DeviceSigningTest.java checks: both sides must agree to the byte."""
    master = "test-master-key-0123456789-ABCDEFGHIJKLMNOP"
    secret = derive_secret(master, "NJD-KIT-000001", 1)
    body = ('{"v":1,"eventId":"6b1e5a52-0f0e-4d2c-9a5e-3a4a8f6d7c10","type":"BUTTON","category":"FIRE",'
            '"triggeredAt":1796000000,"seq":42,"readings":{"tempC":71.25,"smoke":612,"flame":true},'
            '"battery":94,"rssi":-61,"fw":"0.3.1"}').encode()
    checks = [
        ("secret v1", secret, "06aba574e139dd7aab9f07b18fb97c1c11b8616f5df1f54ad6a50702a3fee608"),
        ("secret v2", derive_secret(master, "NJD-KIT-000001", 2),
         "60567d1fb033245a51438209a22570bcde99e3f6451b10350172564e7180a5ff"),
        ("body hash", sha256_hex(body), "39457bb3ce33a3ca1515c80b2210d7ca0686db4421b7b6cfa5d62cbea177cc70"),
        ("POST signature", sign(secret, "POST", "/api/devices/NJD-KIT-000001/events", "1796000000",
                                "9f2c0b7e41a8d3c5", body),
         "717b631ab7d87a3818d768cc3fce309615e1b1103e6cc78802e6290c2f4603eb"),
        ("GET signature", sign(secret, "GET", "/api/devices/NJD-KIT-000001/status", "1796000005",
                               "a1b2c3d4e5f60718", b""),
         "495f99655702f4de6b751511e0004380c54394607b44f629b987064c6337649f"),
    ]
    failed = 0
    for name, got, expected in checks:
        ok = got == expected
        failed += 0 if ok else 1
        print(("OK   " if ok else "FAIL ") + name + ("" if ok else f"\n  expected {expected}\n  got      {got}"))
    return 1 if failed else 0


def parse_readings(text):
    readings = {}
    for pair in (text or "").split(","):
        if not pair.strip():
            continue
        key, _, value = pair.partition("=")
        value = value.strip()
        if value.lower() in ("true", "false"):
            readings[key.strip()] = value.lower() == "true"
        else:
            try:
                readings[key.strip()] = int(value)
            except ValueError:
                try:
                    readings[key.strip()] = float(value)
                except ValueError:
                    readings[key.strip()] = value
    return readings


def send(args, method, endpoint, payload):
    path = f"/api/devices/{args.id}/{endpoint}"
    body = b"" if payload is None else json.dumps(payload, separators=(",", ":")).encode()
    timestamp = str(int(time.time()))
    nonce = secrets.token_hex(8)  # a fresh nonce AND timestamp for every attempt, even a retry of the same event
    headers = {
        "X-Device-Id": args.id,
        "X-Key-Version": str(args.key_version),
        "X-Timestamp": timestamp,
        "X-Nonce": nonce,
        "X-Signature": sign(args.secret, method, path, timestamp, nonce, body),
    }
    if body:
        headers["Content-Type"] = "application/json"

    url = args.url.rstrip("/") + path
    print(f"> {method} {url}")
    for name, value in headers.items():
        print(f">   {name}: {value}")
    if body:
        print(f"> {body.decode()}")
    if args.dry_run:
        return 0

    request = urllib.request.Request(url, data=body or None, method=method, headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            status, text = response.status, response.read().decode()
    except urllib.error.HTTPError as error:
        status, text = error.code, error.read().decode()
    print(f"< HTTP {status}")
    try:
        print(json.dumps(json.loads(text), indent=2))
    except ValueError:
        print(text)
    return 0 if status < 400 else 1


def main() -> int:
    if len(sys.argv) > 1 and sys.argv[1] == "selftest":
        return selftest()

    parser = argparse.ArgumentParser(description="Sign and send Najda device API requests (protocol v1)")
    parser.add_argument("--url", required=True, help="server base URL, e.g. https://YOUR-APP.onrender.com")
    parser.add_argument("--id", required=True, help="device public id, e.g. NJD-KIT-000001")
    parser.add_argument("--secret", required=True, help="the 64-character device secret issued at registration")
    parser.add_argument("--key-version", type=int, default=1)
    parser.add_argument("--dry-run", action="store_true", help="print the signed request, send nothing")
    sub = parser.add_subparsers(dest="command", required=True)

    event = sub.add_parser("event")
    event.add_argument("type", help="BUTTON, AUTO_FIRE, PANEL_ALARM, CANCEL, TEST, PRE_ALARM, TAMPER, ...")
    event.add_argument("--category", help="MEDICAL, POLICE or FIRE (required for BUTTON)")
    event.add_argument("--event-id", help="default: a new UUID. Reuse it to test idempotent retries")
    event.add_argument("--cancels", help="for CANCEL: the eventId of the event to cancel")
    event.add_argument("--input-id", type=int)
    event.add_argument("--readings", help="e.g. tempC=71.2,smoke=612,flame=true")
    event.add_argument("--battery", type=int)

    heartbeat = sub.add_parser("heartbeat")
    heartbeat.add_argument("--battery", type=int, default=100)
    heartbeat.add_argument("--readings", help="e.g. tempC=24.5")
    heartbeat.add_argument("--tamper", action="store_true")

    sub.add_parser("status")

    args = parser.parse_args()

    if args.command == "event":
        payload = {"v": 1, "eventId": args.event_id or str(uuid.uuid4()), "type": args.type.upper(),
                   "triggeredAt": int(time.time()), "fw": "script-0.1"}
        if args.category:
            payload["category"] = args.category.upper()
        if args.cancels:
            payload["cancelsEventId"] = args.cancels
        if args.input_id is not None:
            payload["inputId"] = args.input_id
        if args.readings:
            payload["readings"] = parse_readings(args.readings)
        if args.battery is not None:
            payload["battery"] = args.battery
        return send(args, "POST", "events", payload)
    if args.command == "heartbeat":
        payload = {"v": 1, "battery": args.battery, "fw": "script-0.1", "tamper": args.tamper}
        if args.readings:
            payload["readings"] = parse_readings(args.readings)
        return send(args, "POST", "heartbeat", payload)
    return send(args, "GET", "status", None)


if __name__ == "__main__":
    sys.exit(main())