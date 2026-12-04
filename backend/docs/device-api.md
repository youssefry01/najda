# Najda device API, protocol v1: firmware contract

For the hardware team. This document is the contract between the Smart Emergency Kit firmware and the Najda
backend. The names, headers, codes and signing steps below are **frozen for v1**: the backend will not change them.
Changes are additive only (see section 12), so firmware written against this document keeps working.

Everything here was checked against the running code: the signing vectors against two independent implementations,
the C reference in `docs/firmware/` against the server's own authenticator, and the tables below are generated from
the backend source.

## 1. How it works in one minute

- The kit is a **registered device**. An admin registers it in the web console and gets a **device id** (for example
  `NJD-KIT-000123`) and a one-time **secret** (64 hex characters). Both are flashed into the unit.
- The kit talks HTTPS to the Najda server. Every request is **signed** with the secret (section 4).
- The kit **never sends a location**. The server uses the position registered for the device.
- The kit reports **facts** (a button was held, two sensors agreed, the enclosure was opened). The **server decides**
  what becomes an incident, and a dispatcher decides what happens next.
- A press must **never be lost**: the kit queues events it cannot deliver and retries (section 8).

## 2. Endpoints

Base URL: the backend host (HTTPS only). All bodies are UTF-8 JSON. No query strings. Maximum body: 8192 bytes.

| Method and path | Purpose |
|---|---|
| `POST /api/devices/{deviceId}/events` | An emergency, a cancel, a test, or an alert |
| `POST /api/devices/{deviceId}/heartbeat` | "I am alive" plus health. The answer carries the server clock and the unit's config |
| `GET /api/devices/{deviceId}/status` | The state of the newest incident of this device, for the display |

`{deviceId}` is the public id, for example `NJD-KIT-000123`.

## 3. Provisioning

| Item | What it is |
|---|---|
| Device id | `NJD-KIT-` plus six digits. Printed on the unit. Goes in the path and in `X-Device-Id` |
| Secret | 64 lowercase hex characters, shown **once** at registration. Store it in NVS, ideally with flash encryption. Never log it. If it is lost, an admin rotates the key |
| Key version | A number starting at 1. Sent in `X-Key-Version`. After a rotation the admin gives you the new secret and the new version; the old pair keeps working for 24 hours, so a unit in the field is not locked out while it is updated |

Use the secret **exactly as issued, as text**. Do not hex-decode it.

## 4. Authentication: signing every request

Headers on **every** request:

| Header | Value |
|---|---|
| `X-Device-Id` | The device id. Must equal the id in the path |
| `X-Key-Version` | The key version, for example `1` |
| `X-Timestamp` | Unix time in **seconds**, as decimal text, from your clock |
| `X-Nonce` | 16 to 64 characters of `A-Z a-z 0-9 _ -`. Use 16 random hex characters. Never reuse one |
| `X-Signature` | 64 hex characters, computed as below |
| `Content-Type` | `application/json` (for requests with a body) |

Computing the signature:

```
bodyHash  = hex( SHA-256( body ) )                      lowercase hex; the body is empty for GET
canonical = "v1\n" + METHOD + "\n" + path + "\n" + timestamp + "\n" + nonce + "\n" + bodyHash
signature = hex( HMAC-SHA256( key = the 64 secret characters as text, message = canonical ) )
```

- `METHOD` is `GET` or `POST`, upper case.
- `path` is the path only, as sent: `/api/devices/NJD-KIT-000123/events`. No host, no query.
- `timestamp` and `nonce` are the **same text** you send in the headers.
- `body` is the **exact bytes** you send. Build the JSON once, sign that buffer, send that buffer.
- The line breaks in `canonical` are single `\n` characters (0x0A), with no trailing newline.

Rules the server enforces:

1. The timestamp must be within **120 seconds** of server time.
2. Each nonce can be used **once** per device.
3. Therefore **every attempt needs a new timestamp and a new nonce, including a retry of the same event.** The
   **event id** stays the same on a retry; that is what makes the retry idempotent (section 5).

The reference implementation is `docs/firmware/njd_signing.h` (C, mbedTLS, works with every ESP32 core). Build and
run its self-test on a PC before flashing anything:

```
gcc -Wall -Wextra -O1 njd_signing_selftest.c -lmbedcrypto -o njd_signing_selftest && ./njd_signing_selftest
```

### Test vectors (your firmware must reproduce these exactly)

Master key used to derive the secrets (test only): `test-master-key-0123456789-ABCDEFGHIJKLMNOP`.
Device `NJD-KIT-000001`, key version 1, secret:

```
06aba574e139dd7aab9f07b18fb97c1c11b8616f5df1f54ad6a50702a3fee608
```

(Key version 2 would be `60567d1fb033245a51438209a22570bcde99e3f6451b10350172564e7180a5ff`.)

**Vector 1, POST with a body.** Path `/api/devices/NJD-KIT-000001/events`, timestamp `1796000000`, nonce
`9f2c0b7e41a8d3c5`, body (one line, no trailing newline):

```
{"v":1,"eventId":"6b1e5a52-0f0e-4d2c-9a5e-3a4a8f6d7c10","type":"BUTTON","category":"FIRE","triggeredAt":1796000000,"seq":42,"readings":{"tempC":71.25,"smoke":612,"flame":true},"battery":94,"rssi":-61,"fw":"0.3.1"}
```

```
bodyHash  = 39457bb3ce33a3ca1515c80b2210d7ca0686db4421b7b6cfa5d62cbea177cc70
signature = 717b631ab7d87a3818d768cc3fce309615e1b1103e6cc78802e6290c2f4603eb
```

**Vector 2, GET with no body.** Path `/api/devices/NJD-KIT-000001/status`, timestamp `1796000005`, nonce
`a1b2c3d4e5f60718`:

```
bodyHash  = e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855
signature = 495f99655702f4de6b751511e0004380c54394607b44f629b987064c6337649f
```

A PC tool that signs and sends real requests is in `tools/device_sign.py` (`python device_sign.py selftest` checks
these same vectors).

### Time and TLS

- The clock must be set before the first request: use **NTP** at boot and again every 24 hours, and send Unix
  seconds.
- TLS needs a roughly correct clock too (certificate dates). Before NTP succeeds, set the clock to the **firmware
  build time** as a floor, so certificates validate.
- If your clock is wrong anyway, the server answers `401 CLOCK_SKEW` **with `serverTime`** (and every error carries
  `serverTime`). Set your clock from it and retry at once. A device with no NTP can therefore still send an emergency.
- Validate the server certificate. Use the ESP32 certificate bundle (`setCACertBundle`) or pin the root of the chain the
  server presents (`openssl s_client -connect HOST:443 -showcerts`). Never use `setInsecure()` in a release.

## 5. `POST /events`

Request body:

```json
{
  "v": 1,
  "eventId": "6b1e5a52-0f0e-4d2c-9a5e-3a4a8f6d7c10",
  "type": "BUTTON",
  "category": "FIRE",
  "triggeredAt": 1796000000,
  "seq": 42,
  "readings": { "tempC": 71.25, "smoke": 612, "flame": true },
  "battery": 94,
  "rssi": -61,
  "fw": "0.3.1"
}
```

| Field | Rule |
|---|---|
| `v` | Required. Always the integer `1` |
| `eventId` | Required. 8 to 64 characters of `A-Z a-z 0-9 _ -`. Use a UUID v4 (`njd_make_event_id`). Create it **once**, when the event happens, store it with the queued event, and reuse it on every retry |
| `type` | Required. One of the types below |
| `category` | `MEDICAL`, `POLICE` or `FIRE`. **Required for `BUTTON`.** `AUTO_FIRE` and `PANEL_ALARM` are always FIRE. Ignored for other types |
| `inputId` | 0 to 255. For `PANEL_ALARM` (and `PANEL_FAULT`): which wired input fired. The server maps it to a zone label |
| `cancelsEventId` | Required for `CANCEL`: the `eventId` of the event being cancelled |
| `triggeredAt` | Optional. Your clock in epoch seconds. Informational only |
| `seq` | Optional. A counter you keep in flash, increasing with every event. Lets the server order events you queued while offline |
| `readings` | Optional. A flat object: numbers, booleans, or strings up to 64 characters. At most 24 entries, keys up to 32 characters. No nesting. Known keys: `tempC`, `smoke` (raw ADC value), `flame` (true when active) |
| `battery` | Optional. 0 to 100 |
| `rssi` | Optional. -150 to 0 |
| `fw` | Optional. Firmware version, up to 40 characters |

Fields the server does not know are **ignored**, so newer firmware never breaks an older server.

### Event types

| `type` | Meaning | Result |
|---|---|---|
| `BUTTON` | A person held an emergency button (needs `category`) | Opens an incident, or joins the open one |
| `AUTO_FIRE` | Two independent sensors agreed | Opens a FIRE incident |
| `PANEL_ALARM` | The building's fire panel closed its alarm contact | Opens a FIRE incident |
| `CANCEL` | The person cancels a mistaken report | Cancels that incident |
| `TEST` | A commissioning or monthly test | Recorded only. Never dispatched |
| `PRE_ALARM` | One sensor stayed over its threshold, no second signal | Alert to the responsible person and admins |
| `TAMPER` | The enclosure was opened | Alert |
| `PROBE_FAULT` | The heat probe is disconnected or broken | Alert |
| `PANEL_FAULT` | The fire panel reports a fault | Alert |
| `SENSOR_FAULT` | Any other sensor problem | Alert |

A device that is not **active**, or is in **test mode**, never creates an incident: its events are recorded and
answered `TEST_OK`. A brand-new device starts that way until an admin activates it.

### Answers

| HTTP | `status` | Meaning |
|---|---|---|
| 202 | `ACCEPTED` | An incident was created. `incidentId` is set |
| 202 | `RECORDED` | An alert was recorded and the people responsible were told |
| 200 | `ALREADY_ACTIVE` | This device already has an open incident in this category. Its `incidentId` is returned. Not an error |
| 200 | `CANCELLED` | The incident was cancelled |
| 200 | `TEST_OK` | Recorded only (a `TEST` event, test mode, or not yet activated) |

Any of these with `"duplicate": true` (HTTP 200) means this `eventId` was already processed: the original result is
returned and nothing is done twice. **Treat every one of these answers as "delivered": remove the event from the
queue.**

Body: `{"status":"ACCEPTED","eventId":"...","incidentId":123,"duplicate":false,"serverTime":1796000001}`.

A device may have **one open incident per category**. A second press of the same category while one is open returns
`ALREADY_ACTIVE`, so a double press never creates two incidents.

## 6. `POST /heartbeat`

Send every `heartbeatSec` seconds (60 by default), whether or not anything happened.

```json
{
  "v": 1,
  "battery": 94,
  "rssi": -61,
  "uptime": 86400,
  "fw": "0.3.1",
  "readings": { "tempC": 24.5, "smoke": 130, "flame": false },
  "tamper": false,
  "faults": ["PROBE"],
  "queueDepth": 0,
  "configVersion": 3
}
```

Only `v` is required. `faults` is a list of up to 8 codes (`A-Z 0-9 _`, up to 24 characters) for problems that exist
right now; send `[]` when healthy. `queueDepth` is how many events are still waiting in the unit's queue.

Answer (200):

```json
{
  "serverTime": 1796000001,
  "deviceStatus": "ACTIVE",
  "config": { "holdMs": 2000, "cancelHoldMs": 5000, "silentCategories": ["POLICE"], "testMode": false, "configVersion": 3 }
}
```

(The `config` object holds every key of section 7.) Use `serverTime` to correct your clock if it differs by more than a
few seconds. **Store the config in flash** and use it after a reboot; use the compiled-in defaults only until you have
received one.

If the server hears nothing from a live device for **3 minutes**, it marks it offline and alerts the responsible
person and the admins. When the device speaks again it is marked online.

## 7. Config: tuning without a re-flash

The server sends these with every heartbeat. They can be set per device. The compiled-in defaults must be the same
numbers as the defaults column.

| Key | Default | Allowed range | Meaning |
|---|---|---|---|
| `holdMs` | 2000 ms | 1000 to 10000 | How long a button is held before the press counts. A short beep at half this time, a long beep at this time. |
| `cancelHoldMs` | 5000 ms | 1000 to 20000 | How long the same button is held to cancel a mistaken report. Always longer than holdMs. |
| `cancelWindowSec` | 30 s | 5 to 300 | How long after sending a report the cancel gesture is offered. |
| `heartbeatSec` | 60 s | 15 to 90 (half the 3-minute offline threshold) | Interval between heartbeats. |
| `heatFixedC` | 60 °C | 30 to 200 | Temperature at which the heat condition starts. |
| `heatRiseCPerMin` | 8 °C/min | 1 to 60 | Rise in temperature per minute that also starts the heat condition. Ignored during the first 60 s after boot. |
| `heatConfirmSec` | 10 s | 1 to 120 | How long the heat or smoke condition must hold before it counts. |
| `smokeFactor` | 2.0 × clean air | 1.1 to 10.0 | Smoke counts when the reading is at least this many times the clean-air baseline. |
| `flameSamples` | 3 samples | 1 to 20 | Consecutive one-second samples with the flame sensor active before the flame condition counts. |
| `twoOfThreeWindowSec` | 30 s | 5 to 300 | Two different conditions within this window raise AUTO_FIRE. |
| `preAlarmSec` | 60 s | 10 to 600 | A single condition that holds this long without a second one raises PRE_ALARM. |

Also in the config: `silentCategories` (categories whose button gives no sound or light, for example a silent police
alarm), `testMode` (when true, events are recorded only; show it on the unit), and `configVersion` (report it back
in the heartbeat).

## 8. Reliability rules

1. **A press is never dropped.** Write the event (with its `eventId` and `seq`) to flash **before** the first send, and
   remove it only after an answer from section 5.
2. **Retry** on a network error, any `5xx`, `429` (wait for `Retry-After`) and `401 CLOCK_SKEW` (set the clock from
   `serverTime`, retry at once). Back off from 30 s doubling to 5 minutes. **Do not back off the first retry of an
   emergency longer than 5 s.**
3. **Re-sign every attempt** with a new timestamp and nonce. Keep the same `eventId`.
4. **Do not retry** other `4xx` answers: they will never succeed (section 9). Drop the event and raise a local fault.
5. Send queued events **in `seq` order**. A cap of 50 queued events is enough; if the queue is full, drop the oldest
   `TEST` and alert events first, **never an emergency**.
6. Rate limits per device: 30 events and 10 heartbeats per minute. Above that the server answers `429`.
7. Keep a local 30-second guard against sending the same category twice. The server also joins them
   (`ALREADY_ACTIVE`), so this is only to avoid noise.

## 9. Errors

Every error body is `{"code": "...", "message": "...", "serverTime": 1796000001}`.

| HTTP | `code` | Meaning | What the firmware does |
|---|---|---|---|
| 400 | `INVALID_PAYLOAD` | A field is missing, the wrong type, out of range, or the body is over 8192 bytes | Do not retry. It is a firmware bug: log it |
| 401 | `BAD_SIGNATURE` | The request was not accepted: wrong secret, wrong key version, unknown device, replayed nonce, or a malformed header. The server deliberately does not say which | Check the secret and key version. Retry once with a new nonce, then raise a local fault |
| 401 | `CLOCK_SKEW` | The signature is valid but your clock is more than 120 s off | Set the clock from `serverTime` and retry at once |
| 403 | `DEVICE_DISABLED` | An admin disabled or retired this device | Stop sending. Show a fault. Heartbeat slowly (every 5 minutes) in case it is re-enabled |
| 403 | `CATEGORY_NOT_ALLOWED` | The device may not report this category | Do not retry. Tell the installer: wrong button wiring or registration |
| 403 | `FORBIDDEN` | The id in the path is not the device that signed | Firmware bug |
| 404 | `EVENT_NOT_FOUND` | A `CANCEL` named an event this device never sent | Do not retry |
| 409 | `CANCEL_NOT_ALLOWED` | The incident can no longer be cancelled (a unit has arrived, or it is closed) | Show "cannot cancel" |
| 429 | `RATE_LIMITED` | Too many requests | Wait for `Retry-After` seconds |
| 500 | `INTERNAL_ERROR` | A server fault | Retry with back-off |
| 503 | `DEVICE_AUTH_NOT_CONFIGURED` | The server's device keys are not set up yet | Retry with back-off |

A request to a path that does not exist answers `404` in the server's general format (no `code`). Treat any
unexpected status as "retry later".

During bring-up an admin can switch on verbose errors on the server: 401 answers then include a `detail` field naming
the exact reason (`SIGNATURE_MISMATCH`, `REPLAYED_NONCE`, `KEY_VERSION_NOT_ACCEPTED`, `UNKNOWN_DEVICE`...). It is off
in production.

## 10. `GET /status`

Poll every 5 to 10 seconds **only while a report is open** (and for a minute after). Answer:

```json
{
  "serverTime": 1796000001,
  "deviceStatus": "ACTIVE",
  "testMode": false,
  "incident": { "incidentId": 123, "category": "FIRE", "state": "UNIT_EN_ROUTE", "etaSeconds": null },
  "openCount": 1
}
```

`incident` is the newest incident of this device: open, or closed in the last 10 minutes. It is `null` when there is
none.

| `state` | Show on the display |
|---|---|
| `RECEIVED` | Report received |
| `UNIT_ASSIGNED` | A unit has been assigned |
| `UNIT_EN_ROUTE` | Help is on the way |
| `UNIT_ARRIVED` | Help has arrived |
| `CLOSED` | Closed |
| `CANCELLED` | Cancelled |

`etaSeconds` is reserved and always `null` in v1: show the state, not a time. Keep the display in English plus icons;
the standard OLED fonts cannot shape Arabic. Put Arabic on the printed labels.

## 11. What the firmware decides locally

The kit reads its inputs, applies these rules and sends events. Values in `code font` come from the config (section 7).

**Buttons.** Hold `holdMs` (short beep at half, long beep at `holdMs`), then send `BUTTON` with the button's category.
Debounce in software. Hold the **same** button for `cancelHoldMs` within `cancelWindowSec` of sending to send `CANCEL`
with `cancelsEventId` set to that press's `eventId`. For a category in `silentCategories`, give no sound and no light.
LEDs and the buzzer must work without any network.

**Fire sensing.** Evaluate once per second.

| Condition | Starts when |
|---|---|
| Heat | Temperature is at least `heatFixedC` for `heatConfirmSec`, **or** it rises at least `heatRiseCPerMin` over a minute (ignored in the first 60 s after boot) |
| Smoke | The MQ-2 reading is at least `smokeFactor` times the clean-air baseline for `heatConfirmSec` |
| Flame | The flame sensor is active for `flameSamples` consecutive samples (its output goes LOW on a flame) |

- Two **different** conditions that start within `twoOfThreeWindowSec` of each other: send **`AUTO_FIRE`** with the
  readings.
- One condition that holds for `preAlarmSec` with no second one: send **`PRE_ALARM`** once, and sound the local
  buzzer. Send it again only after every condition has cleared.
- The building's fire panel contact closed and stable for 1 s: send **`PANEL_ALARM`** with the `inputId`. The
  certified panel is trusted, so no second signal is needed. If the panel has a fault output, send `PANEL_FAULT`.

**Faults.** Probe open: `PROBE_FAULT`. Enclosure opened: `TAMPER`. Both stay in the heartbeat while they last. The MQ-2
needs a one-time burn-in of 24 to 48 hours and a warm-up of a few minutes after every boot: ignore its readings until
then, and measure the clean-air baseline after warm-up.

## 12. Versioning

- Every body carries `"v": 1`.
- v1 changes are **additive only**: new optional fields, new event types, new config keys. Ignore fields and config
  keys you do not know, and handle an unknown `status` or `state` as "retry later" or "show nothing".
- A breaking change would be a new version (`v: 2`) on new endpoints; v1 would keep working.

## 13. Commissioning a unit

1. In the web console, **Devices, Register device**: name, place, installed position, responsible person, categories.
   Copy the **secret** (shown once) and the **device id**.
2. Flash the id, secret and key version (1) into the unit. Power it on.
3. Send a `TEST` event. Expect `200 TEST_OK`. The device now shows "last seen" in the console.
4. Press each button and check the console shows the events as recorded only (the unit is not live yet).
5. In the console, **Activate**. Run the test plan below.
6. For monthly tests, switch **test mode** on in the console, test, and switch it off.

## 14. Test plan and what the server must answer

The unit must be active and not in test mode, except where noted.

| # | Action | Expected |
|---|---|---|
| H-01 | Hold each button for `holdMs` | `202 ACCEPTED` with an `incidentId`; the incident shows in the dispatch queue |
| H-02 | Press for less than `holdMs` | Nothing is sent |
| H-03 | Press the same button twice quickly | The first is `202 ACCEPTED`; a second event gets `200 ALREADY_ACTIVE` with the same `incidentId` |
| H-04 | Switch Wi-Fi off, press, switch it on | The event is queued, then delivered once; a retry of the same `eventId` gives `200`, `"duplicate": true` |
| H-05 | Warm the thermocouple over the threshold | After `preAlarmSec`: `202 RECORDED` for `PRE_ALARM`, and no incident |
| H-06 | Heat and smoke within the window | `202 ACCEPTED` for `AUTO_FIRE`, readings attached |
| H-07 | Cancel within the window | `200 CANCELLED`; after a unit has arrived: `409 CANCEL_NOT_ALLOWED` |
| H-08 | Unplug the thermocouple | `PROBE_FAULT` is `202 RECORDED`; the unit stays online |
| H-09 | Open the enclosure | `TAMPER` is `202 RECORDED` |
| H-10 | Stop heartbeats for 3 minutes | The server marks the device offline and alerts; nothing to answer |
| H-11 | Replay an old signed request | `401 BAD_SIGNATURE` |
| H-12 | Send a `TEST` event | `200 TEST_OK`, no dispatch |
| H-13 | A dispatcher assigns a unit | `GET /status` moves through `UNIT_ASSIGNED`, `UNIT_EN_ROUTE`, `UNIT_ARRIVED` |
| H-14 | A citizen and the kit report the same fire | Dispatch sees a possible-duplicate suggestion |
| H-15 | Set the clock 10 minutes wrong, press | `401 CLOCK_SKEW` with `serverTime`; the unit corrects and retries; the press arrives |
| H-16 | Switch the device to test mode in the console, press | `200 TEST_OK`, no incident |

## 15. Security checklist for the firmware

- Secret in NVS with flash encryption; never in logs or on the display; never in the firmware image.
- TLS certificate validation on (certificate bundle or pinned root). No `setInsecure()` in a release.
- Signed firmware updates only, with rollback on failure.
- A fresh nonce from the hardware random generator (`esp_random`) for every request.
- A watchdog that restarts the unit if the main loop stalls; the buzzer and LEDs work with no network.