---
title: 'Energy envelope: two foreground services without long wakelocks'
type: feature
ticket: '7'
created: '2026-12-16'
status: built
baseline_revision: 'd37d94a910d1c5b1eab4085a02048c91b3008b6c'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-82, E01-REQ-83, E01-REQ-84, E01-REQ-85, E01-REQ-86, E01-REQ-87, E01-REQ-88, E01-REQ-89, E01-INV-4, E01-INV-1

**Problem:** `primary` already has `RideSessionService` with `connectedDevice|location`, an ongoing `IMPORTANCE_LOW` notification and the s08 End-ride action, and `RideActivity` already holds `FLAG_KEEP_SCREEN_ON`. `companion` has no foreground service at all, no notification permission/capability, no bounded primary wakelock exists, and neither onboarding has the battery step/text required by E01-REQ-87/89.

**Approach:** Add one `CompanionLinkService` of type `connectedDevice` with an ongoing low-importance notification driven by link state and primary battery, start it with the app and stop it on teardown; guard the primary identity critical section with a reusable PARTIAL wake lock that is capped at 10 s and released in `finally`; add an onboarding battery step/card in both apps that only opens `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` and explains vendor settings as text; prove the envelope on the JVM and with emulator/adb where available.

## Boundaries & Constraints

**Always:** E01-INV-4 — never declare or call `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`; E01-INV-1 — only `gradlew.bat`, no bare `gradle`. One FGS per app, exact types `connectedDevice|location` (primary) and `connectedDevice` (companion); no `dataSync` or other disallowed types. Any primary wake lock is `PARTIAL` with timeout ≤ 10 000 ms and released in `try/finally`; `companion` never takes one. Screen stays on only via `FLAG_KEEP_SCREEN_ON`. `Build.VERSION` stays under `platform/`. No telemetry/crash reporting.

**Never:** Do not touch `:protocol`, story 1.9 journals, E02 stories 2.6–2.8, dependencies, version files or release; do not remove the existing primary End-ride action; no second service per app; no programmatic battery-settings change or vendor bypass; no battery permission in either manifest.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-82 | primary session starts | confirmed live link, location granted | one `RideSessionService` with `connectedDevice|location`; manifest declares both | no location → connectedDevice-only FGS and stream degrades, no crash |
| E01-REQ-83 | companion app opens | any foreground launch | one `CompanionLinkService` with `connectedDevice` | permission refusal → service stops, app and onboarding continue |
| E01-REQ-84 | inspect both manifests | full build | no `dataSync`, `mediaProcessing`, `camera`, `microphone`, `phoneCall`, `mediaProjection` | lint + manifest test fail on drift |
| E01-REQ-85 | primary identity exchange | announce or bond callback | PARTIAL lock, timeout ≤ 10 s, released even when block throws | timeout > 10 s is rejected before acquisition; gateway failure runs the block unlocked |
| E01-REQ-86 | companion runs | all flows | no wake lock API or `WAKE_LOCK` permission | source/manifest test fails if present |
| E01-REQ-87 | onboarding battery step | rider taps the battery action | opens `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` in both apps | ROM without the screen → system refusal swallowed, screen state remains |
| E01-REQ-88 | notification exists | service running | ongoing on channel importance `LOW`; companion text shows link state and primary battery when known | POST_NOTIFICATIONS denied → service still runs, notification may be hidden |
| E01-REQ-89 | battery step copy | screen read | Xiaomi/Huawei/Samsung vendor settings described as text only, no bypass | no programmatic change or restricted permission anywhere |
| E01-INV-4 | manifest/source search | both modules | restricted permission and request action absent | test/lint fail if found |

</frozen-after-approval>

## Code Map

- `primary/src/main/AndroidManifest.xml` — already declares one `.app.RideSessionService` with `connectedDevice|location` and FGS permissions; add only `WAKE_LOCK`, no restricted battery permission.
- `primary/src/main/kotlin/com/velocompanion/primary/app/RideSessionService.kt`, `RideNotificationContent.kt` — existing s08 FGS and ongoing LOW channel/End-ride action; keep behavior, adjust stale comment only.
- `primary/src/main/kotlin/com/velocompanion/primary/platform/PrimaryWakeLock.kt` (new) — `PARTIAL_WAKE_LOCK` gateway + bounded `PrimaryWakeLock`; declare in `AppCopyParity.PRIMARY_ONLY`.
- `primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt` — wrap identity `onAnnounce`/`onBond` callbacks in `PrimaryWakeLock.withTimeout`; leave protocol and link semantics untouched.
- `primary/.../pairing/PrimaryPairingScreen.kt`, `ui/PrimaryActivity.kt`, `res/values/strings.xml` — add battery step action/constant and vendor text, open settings intent with immutable pending-intent flags.
- `companion/src/main/AndroidManifest.xml` — add `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `POST_NOTIFICATIONS` and one `.app.CompanionLinkService` (`connectedDevice`).
- `companion/.../app/CompanionNotificationContent.kt`, `app/CompanionLinkService.kt` (new) — pure LOW/ongoing spec and FGS using `ServiceCompat.startForeground`; notification text from link + primary battery.
- `companion/.../app/CompanionPairingGraph.kt` — start/update/stop `CompanionLinkService` on graph lifecycle, link transitions and battery changes; no protocol changes.
- `companion/.../platform/AndroidPlatform.kt` — `requiresNotificationPermission` true on API 33+; `onboarding/CompanionOnboarding.kt` — add notification permission to required names and battery action/step.
- `companion/.../ui/CompanionActivity.kt`, `res/values/strings.xml` — battery step UI/text and handling for the new system screen action.
- Existing tests: `primary/.../app/RideNotificationContentTest.kt`, `primary/.../pairing/PrimaryPairingScreenTest.kt`, `companion/.../onboarding/CompanionOnboardingTest.kt`, `companion/.../onboarding/AutoConnectOnboardingTest.kt`; new tests under app/onboarding/platform package names. Source-scan tests locate files from the module directory upward.

## Tasks & Acceptance

**Execution:**
- [x] `companion/src/main/AndroidManifest.xml` + `companion/.../app/CompanionLinkService.kt` + `CompanionNotificationContent.kt` — add the single companion FGS/notification and manifest types/permissions — E01-REQ-83/84/88.
- [x] `companion/.../app/CompanionPairingGraph.kt` — start service on launch, update on link/battery, stop on teardown — service runs while the app runs.
- [x] `companion/.../platform/AndroidPlatform.kt` + `onboarding/CompanionOnboarding.kt` — notification capability/permission and `batteryAction` — E01-REQ-87/88.
- [x] `companion/.../ui/CompanionActivity.kt` + `res/values/strings.xml` — render battery step/vendor text and open `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` — E01-REQ-87/89.
- [x] `primary/.../platform/PrimaryWakeLock.kt` (new) + `app/PrimaryPairingGraph.kt` + manifest `WAKE_LOCK` — bounded PARTIAL lock around identity critical section — E01-REQ-85.
- [x] `primary/.../pairing/PrimaryPairingScreen.kt` + `ui/PrimaryActivity.kt` + `res/values/strings.xml` — battery step/vendor text and settings intent — E01-REQ-87/89.
- [x] `build-logic/.../AppCopyParity.kt` — declare `platform/PrimaryWakeLock.kt` as primary-only so `check` stays green.
- [x] Tests: companion notification/content + manifest/source envelope + battery/permission onboarding; primary wakelock timeout/release + manifest/source envelope + battery onboarding; extend existing notification/permission tests.
- [x] Verification: `gradlew.bat test`, `check`, `lint`, `assembleDebug`, `assembleRelease`; if emulator boots, install both debug APKs, read `dumpsys activity services`/`dumpsys power`, check notification and battery screen, capture `adb` evidence; leave two-phone stand items open.

**Acceptance Criteria:**
- E01-REQ-82: WHILE a primary session is active and location is granted, `RideSessionService` shall run with `connectedDevice|location` and the manifest shall declare exactly that type.
- E01-REQ-83: WHILE `companion` is running its foreground service, the system shall show exactly one `CompanionLinkService` with `connectedDevice`.
- E01-REQ-84: The build shall contain no `dataSync` or other disallowed foreground-service type in either manifest.
- E01-REQ-85: WHEN `primary` takes a wake lock, it shall be `PARTIAL`, have a timeout of at most 10 000 ms and be released in a `finally` block.
- E01-REQ-86: The companion shall take no wake lock and declare no `WAKE_LOCK` permission.
- E01-REQ-87: WHEN the rider reaches the onboarding battery step and taps its action, the system shall open `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`.
- E01-REQ-88: WHILE either service runs, its notification shall be ongoing on an `IMPORTANCE_LOW` channel.
- E01-REQ-89: The battery step shall explain vendor settings (Xiaomi/Huawei/Samsung) as text only and shall not change them programmatically.

## Implementation Notes

- Primary's `RideSessionService` (from s08) already declared `connectedDevice|location`, ran an ongoing `IMPORTANCE_LOW` notification with the End-ride action, and `RideActivity` already held `FLAG_KEEP_SCREEN_ON`; those were kept. The new primary work is `platform/PrimaryWakeLock.kt` (`PARTIAL_WAKE_LOCK`, 10 000 ms cap, `try/finally` release) and wrapping the identity `onAnnounce`/`onBond` critical sections; `WAKE_LOCK` was added to the primary manifest.
- Companion got `CompanionLinkService` + pure `CompanionNotificationContent`, manifest FGS/`connectedDevice`/notification permissions, and graph lifecycle wiring. Notification text is coalesced from `CompanionRideRuntime.feed.link` (link + primary battery). The service starts only once the BLE permissions are granted (API 34+ prerequisite) and stops when the auto-connect supervisor is `Stopped` (10 min background/ride end) or the graph tears down; it restarts on return/grant. `POST_NOTIFICATIONS` is requested on API 33+ through the existing permission model.
- Battery step is a dedicated section shown in every `Ready` onboarding state on both apps, with Xiaomi/Huawei/Samsung vendor text and a button that maps to `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`; no restricted permission or request action is declared or called. Source/manifest tests cover both.
- Emulator evidence: `screenshots/s07-energy-envelope/emulator-evidence.md` (Pixel_9 API 37: companion type `0x10`, primary type `0x18`, both notifications `IMPORTANCE_LOW`/ongoing, `dumpsys power` `Wake Locks: size=0`, both battery intents, and the permission-gated companion start). Two-phone stand items remain open: real BLE link lifecycle, physical-phone `dumpsys` rows, ongoing-notification swipe test, identity wake-lock duration, and vendor battery-screen appearance.

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; reviewed the full staged diff, manifests, models and tests directly).

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| Companion started the `connectedDevice` FGS unconditionally on app launch; on API 34+ the runtime refuses that type before `BLUETOOTH_CONNECT`, leaving an avoidable service failure and no FGS until another refresh | medium | patch | Gated `refreshNotification` on the BLE access state; verified on the emulator that the service is absent without the BLE permissions and starts after granting them and resuming. Re-ran test/check/lint/builds. |
| Companion FGS stayed alive when auto-connect became `Stopped` (background >10 min or ride ended), contrary to ADR-010's stop rule | medium | patch | `refreshNotification` now stops the service while the auto phase is `Stopped`; `tickAuto` triggers the refresh on a Stopped transition. Re-ran test/check/lint/builds. |
| Direct `ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE` in companion (minSdk 26) produced an `InlinedApi` lint warning | low | patch | Moved the API 29 gate into `platform/AndroidPlatform.kt` as `connectedDeviceForegroundServiceType()`; lint reports no issues. |
| Primary notification still uses the s08 static ride text rather than dynamic link state | false | — | E01-REQ-82..89 require the declared type and an ongoing `IMPORTANCE_LOW` notification, not dynamic text; the s08 title/text + End-ride action were preserved deliberately (parent instruction: do not redo unrelated features). The manifest test and `RideNotificationContentTest` cover the required facts. |

## Design Notes

The primary service already satisfies the service/notification requirements from s08; do not rebuild it. The new primary work is only the energy guard: one `PrimaryWakeLock` seam with an injectable gateway so timeout/release is a JVM fact, used around the identity write/bond critical section. The companion service mirrors the primary notification shape but is driven by `CompanionRideRuntime.feed.link` (`hasLink`, `primaryBattery`); updates are coalesced by state equality and stop with the graph. The battery step is a dedicated section shown in every `Ready` onboarding state so it never blocks pairing or the ride screen; its action is a pure `openSystemScreen` value with the exact platform action string. Companion notification permission is added to the existing permission model rather than invented as a second flow.

## Verification

**Commands:**
- `.\gradlew.bat test` — expected: BUILD SUCCESSFUL; new energy-envelope, battery, permission and wake-lock tests green.
- `.\gradlew.bat check` — expected: BUILD SUCCESSFUL; parity, platform guard and tests green.
- `.\gradlew.bat lint` — expected: BUILD SUCCESSFUL; no NewApi/ForegroundServiceType/permission errors.
- `.\gradlew.bat assembleDebug` — expected: both debug APKs.
- `.\gradlew.bat assembleRelease` — expected: both release APKs.
- `adb install -r` both debug APKs on an available emulator; run `adb shell dumpsys activity services`, `adb shell dumpsys power`, inspect the notification/battery screen and save output under the ticket screenshots folder.

**Manual checks:**
- Read the battery step text on both apps: vendor settings explained, no bypass.
- Confirm the two-phone `dumpsys activity services` / `dumpsys power` rows and ongoing notification swipe test on physical phones remain open stand items.
