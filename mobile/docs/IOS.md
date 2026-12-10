# NAJDA on iOS: setup and verification

The Dart code is platform-neutral; this page covers what iPhone adds: native configuration, accounts, and how to
prove the app is ready, in order of cost. Everything under **Verification** is ordered so that you can stop at any rung
and still know exactly what has and has not been proven.

## 1. What you can do for how much

| Goal | Needs a Mac? | Apple account | Cost | Push notifications |
|---|---|---|---|---|
| Prove the app **compiles and launches** on iOS | No (GitHub's macOS runner does it) | None | Free on public repos¹ | n/a |
| **See it running** in the iPhone Simulator | Yes (Xcode is free) | None | Free | No (Simulator has no APNs in most setups) |
| Run on **your own iPhone** | Yes | Free Apple ID ("Personal Team") | Free | **No.** Free accounts cannot sign the Push capability |
| **Testers** via TestFlight, push, App Store | Yes (or CI with signing secrets) | Apple Developer Program | US$99 / year | Yes |

A free-account build is signed for **7 days** and then stops opening until rebuilt, is limited to a few apps per phone,
and cannot be shared. It is a developer convenience, not a distribution channel.

¹ On a private repository GitHub counts macOS minutes at 10x. `ios-ci.yml` runs only for pull requests that touch
`mobile/` and by hand, to keep that small.

The `local` and `qa` flavors carry **no entitlements** on purpose, so they sign with a free Apple ID. `production`
carries Push, so it needs a paid account. Once you have one, add
`CODE_SIGN_ENTITLEMENTS = Runner/Runner.entitlements` to `ios/Flutter/flavors/qa.xcconfig` to test push on a device.

## 2. What is already done in the repo

| Area | Change |
|---|---|
| Flavors | `local` / `qa` / `production` exist on iOS exactly like on Android: Xcode build configurations `Debug-local` ... `Release-production`, three schemes, one `ios/Flutter/flavors/<flavor>.xcconfig` each (bundle id, display name, entitlements). Added by `scripts/ios_setup_flavors.py` (idempotent) |
| Bundle ids | `com.najda.mobile` / `.test` / `.local`, identical to Android. Was `com.example.najda` |
| `Info.plist` | Permission texts (location, precise-location request, camera, microphone, photos, Face ID), `remote-notification`, Google and Firebase phone-auth redirect URL schemes, English + Arabic declared, `NSAllowsLocalNetworking` for LAN test backends |
| `Podfile` | Added. Maps every flavor configuration; without it `pod install` fails once flavors exist. iOS 15 minimum (what Flutter's generated Swift package requires) |
| `Runner.entitlements` | Push + keychain, production flavor only |
| Firebase on iPhone | `app_config.dart` used the **web** app id on iOS, which breaks push and phone verification. It now takes `FIREBASE_IOS_APP_ID`, `iosBundleId` and `GOOGLE_IOS_CLIENT_ID` |
| Google Sign-In | Passes the iOS client id (there is no `GoogleService-Info.plist`) |
| Push token | iOS only issues an FCM token after Apple issues an APNs token. Asking early threw `apns-token-not-set` and could break **sign-out**. Now waits, and degrades to "no push" |
| Precise location | iOS 14+ lets people grant *Approximate* location. That fix is km-accurate, fails the app's 1000 m check, and **blocks the emergency report**. The app now asks for precise location with a reason |
| Self-update | The Android "new APK on GitHub" prompt is off on iOS (App Review rejects it; TestFlight / the store update the app) |

## 3. One-time setup (needs you: consoles and accounts)

1. **Firebase console -> Project settings -> Add app -> iOS**, three times, one per bundle id. For each, copy the
   *App ID* (`1:<number>:ios:<hash>`) into that flavor's env file as `FIREBASE_IOS_APP_ID`. (You do not need to
   download `GoogleService-Info.plist`: the app is configured from the env file.)
2. **Google Cloud -> Credentials -> Create OAuth client -> iOS**, one per bundle id. Copy the client id into
   `GOOGLE_IOS_CLIENT_ID`. Also fill `GOOGLE_WEB_CLIENT_ID` as before.
3. Run `python3 scripts/ios_sync_env.py`. It derives the two redirect strings Xcode needs
   (`GOOGLE_REVERSED_CLIENT_ID`, `FIREBASE_ENCODED_APP_ID`) from the env files and writes them into
   `ios/Flutter/flavors/*.xcconfig`. Commit those; they are not secrets.
4. **Paid account only:** create an APNs *Auth Key* (.p8) in the Apple developer portal and upload it in Firebase ->
   Project settings -> Cloud Messaging -> Apple app configuration. Enable the Push capability for the bundle id.
5. **Signing on your own Mac:** put your team id in `ios/Flutter/Signing.xcconfig` (git-ignored, picked up by every
   flavor): `DEVELOPMENT_TEAM = ABCDE12345`. With a free Apple ID the bundle id must be unique to you; if Xcode says it
   is unavailable, change the suffix in `lib/core/config/flavor.dart` **and** `ios/Flutter/flavors/<flavor>.xcconfig`
   (the preflight fails if they disagree).
6. **Backend:** confirm it accepts device registrations with `platform: "IOS"` and sends FCM messages with an APNs
   payload. (I could only see the mobile code, not the backend.)

## 4. Verification ladder

Work down the list. Each rung proves something the rung above cannot.

### Rung 0: static preflight (anywhere, 5 seconds, needs only Python)

```bash
cd mobile
python3 scripts/ios_preflight.py                    # source tree
python3 scripts/ios_preflight.py --strict production  # before a release: unfinished sign-in ids become errors
```

Proves: the Xcode project parses and every reference resolves; each flavor has all nine configurations and its scheme;
bundle ids agree between Dart, xcconfig and tests; every plugin that needs a permission text / background mode / URL
scheme has one; entitlements, Podfile mapping, iOS minimum, ATS not disabled, icon has no alpha; env template matches
the code. Does **not** prove: that it compiles, links or runs.

### Rung 1: real build on Apple's toolchain (CI, no Mac)

`.github/workflows/ios-ci.yml` runs it on every pull request touching `mobile/` (or from Actions -> Run workflow):
analyze + unit tests, `xcodebuild -list` sees the three schemes, `flutter build ios --simulator --flavor local`,
`flutter build ios --release --no-codesign --flavor production`, then the preflight again **on the built app**
(resolved `$(VARIABLES)`, bundle id, only the right env file bundled). A smoke job boots an iPhone Simulator, launches
the app, fails on a crash report and keeps a screenshot.

Proves: Swift, CocoaPods, Firebase, MapLibre etc. all build for iOS and the app starts. With the placeholder env files
CI uses, the app shows its *missing configuration* screen; that is the expected screenshot.

**Pass:** the three jobs are green. **First run:** expect to fix one or two things (a `Podfile.lock` to commit, a
plugin version); that is what this rung is for.

### Rung 2: Simulator, functional pass (a Mac, free)

```bash
flutter run --flavor local -d "iPhone 16"          # then also a small phone (SE) and an iPad
```

Use the matrix in section 5. Simulator limits: no real GPS (Features -> Location), no camera, no biometrics beyond
simulated Face ID (Features -> Face ID), no push, `tel:` does nothing.

### Rung 3: your own iPhone (a Mac, free Apple ID)

```bash
flutter run --flavor qa --release -d <your iPhone>   # first time: trust the profile in Settings -> General -> VPN & Device Management
```

Needed for: real GPS, camera and microphone, Face ID, `tel:` calls to 122 / 123 / 180, thermal and battery behaviour,
Arabic keyboard, and Google Sign-In / phone verification on real hardware. **Cannot** test push (free account).

### Rung 4: TestFlight (paid account)

```bash
flutter build ipa --flavor production --export-method app-store
```

Upload with Xcode Organizer or Transporter. Internal testers (up to 100 App Store Connect users) get the build in
minutes; external testers need Beta App Review once. This is the first rung where **push**, the production backend and
the release signing path are tested together, so it is the real "ready" signal.

### Rung 5: App Store review readiness

Checked before submitting, not before testing. See section 6.

## 5. Manual test matrix (iOS-specific risk for NAJDA)

| Area | What to check | Rung |
|---|---|---|
| Launch | Native splash, then the in-app splash, without a white flash; correct app name per flavor | 2 |
| Location permission | Allow While Using -> report works. **Choose Approximate** -> the app asks for precise location; if refused, the failure message is understandable and the emergency numbers are shown. Deny, then re-enable in Settings | 2, 3 |
| Emergency calls | 122 / 123 / 180 buttons dial on an iPhone with a SIM. On iPad / Wi-Fi-only the buttons do nothing silently: decide whether that is acceptable | 3 |
| Evidence | Take a photo, record a video, record a voice note; deny the camera / microphone and see the explanation; incoming call or Siri mid-recording | 3 |
| Offline outbox | Airplane mode -> send a report with media -> reconnect -> delivered once. Also kill the app while queued | 2, 3 |
| Sign-in | Email + password, Google (redirect returns to the app), sign-out and back in, force-quit stays signed in. If Firebase Auth shows `keychain-error` on the Simulator, run the `production` flavor or add Keychain Sharing | 2, 3 |
| Phone verification | SMS code flow (uses silent push, or a reCAPTCHA web page when push is unavailable). Use a Firebase *test phone number* in the Simulator | 2, 3 |
| Biometric lock | Enable in Settings -> Face ID prompt text is the one from Info.plist; lock after 2 minutes in the background; emergency numbers and Log out reachable from the lock screen | 3 |
| Push | Permission prompt; token registered (backend row has `IOS`); notification arrives with the app closed, in the background, and open (in-app banner); tap opens the right screen; sign-out stops delivery | 4 |
| Urgent alerts | Mission offers must break through. Normal pushes can be silenced by Focus modes; breaking through reliably needs the *Time Sensitive* capability and `interruption-level` in the backend's APNs payload. Decide whether you want that | 4 |
| Maps and routes | MapLibre renders, markers tappable, route drawn, no flicker | 2, 3 |
| Arabic / RTL | Whole app mirrors; iOS system sheets (permission prompts, share sheet) appear in Arabic; digits stay LTR | 2, 3 |
| Layout | iPhone SE, Pro Max, iPad; Dynamic Island and home-indicator insets; text size at the largest accessibility setting; landscape | 2 |
| Identity check (Didit) | Opens in Safari, returns to the app, status refreshes | 3 |
| Updates | No "update available" banner appears on iOS | 2 |

## 6. Before the App Store (not needed for TestFlight)

- **Sign in with Apple.** The app offers Google sign-in, and App Review requires an equivalent privacy-preserving login
  option (guideline 4.8), in practice Sign in with Apple. Not implemented.
- **In-app account deletion** is mandatory for apps that create accounts (guideline 5.1.1(v)). I found none in the
  mobile code; it also needs a backend endpoint.
- **Review access.** Reviewers need a working account. Reporting requires identity verification, so supply a pre-verified
  account (the admin override exists) and explain that responder / desk roles are admin-provisioned. Production backend
  must be reachable over **https**.
- **Positioning.** The app must not read as a replacement for real emergency services: keep the existing "not a real
  emergency service" wording in the store description and in the review notes.
- **Privacy answers** in App Store Connect: precise location, photos / videos, audio, contact info, health (medical
  profile), identifiers; plus the privacy policy URL.
- **Privacy manifest.** Generate the privacy report in Xcode (Product -> Archive -> Generate Privacy Report) and fix any
  required-reason-API warnings that App Store Connect reports after upload.
- **Export compliance.** `ITSAppUsesNonExemptEncryption = false` is set (the app uses only OS-provided TLS and
  encryption). Confirm that statement is true for you.
- **Arabic permission texts.** The prompts are in English; add `ar.lproj/InfoPlist.strings` translations.
- **Store listing.** Screenshots for the required device sizes (the CI screenshot is not one), keywords, support URL.

## 7. Troubleshooting

| Symptom | Likely cause |
|---|---|
| `flutter run` / `build` says no scheme for the flavor, or "does not define custom schemes" | `scripts/ios_setup_flavors.py` was not applied (preflight reports it) |
| `pod install`: unknown build configuration | A `Podfile` without the flavor map (replaced by `flutter create`) |
| App starts, then `StateError: Unknown or missing flavor` | Built from the default **Runner** scheme; use `--flavor` |
| Missing configuration screen naming `FIREBASE_IOS_APP_ID` / `GOOGLE_IOS_CLIENT_ID` | Env file lacks the iOS values (section 3) |
| Google Sign-In returns to the app with an error / never returns | `GOOGLE_REVERSED_CLIENT_ID` is still `REPLACE_ME` (run `ios_sync_env.py`), or the client id belongs to another bundle id |
| Phone code never arrives, or a Safari page opens and cannot return | `FIREBASE_ENCODED_APP_ID` placeholder, or no APNs key and the reCAPTCHA fallback is blocked |
| "Personal development teams do not support the Push Notifications capability" | A flavor with `CODE_SIGN_ENTITLEMENTS` signed with a free Apple ID |
| `[firebase_auth/keychain-error]` on the Simulator | Unsigned build without a keychain group; use the `production` flavor or enable Keychain Sharing |
| `apns-token-not-set` in logs | Expected on the Simulator or without Push; the app now treats it as "no push" |
| Report fails with a location error only on iPhone | The person chose Approximate location and refused the precise-location request |
| App stops opening after a week (free account) | The 7-day provisioning profile expired; rebuild from Xcode / `flutter run` |
