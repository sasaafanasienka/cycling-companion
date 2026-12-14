---
title: 'Hotfix 0.3.1: pairing finds the other phone or says why'
type: bugfix
ticket: ''
created: '2026-12-14'
status: built
baseline_revision: 'bbec82fdcf92896c50dd74363f497fe9d6655531'
route: full
route_source: auto
risk: high
review: quick
review_source: auto
lenses_ran: ["quick"]
review_loop_iteration: 1
context:
  - AGENTS.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** R39, R40, R41, R42, R43, R47, R48, R49, R50, R51, INV-5, INV-12, INV-20, E01-REQ-70

**Problem:** Two real phones on 0.3.1 never find each other. The companion's
`BLUETOOTH_SCAN` is declared without `neverForLocation` while
`ACCESS_FINE_LOCATION` stops at SDK 30, so Android 12+ returns an empty scan
without an error; `startScan()`'s `false` and the advertise failure codes are
dropped, so the screen says «Ищем…» forever; and the scan is pinned to the
recorded address, so one stale or rotated address jams the search.

**Approach:** Make every radio refusal a value on the screen instead of silence:
declare the permission pair correctly, keep the address out of the scan filter
and use it only as an identity check per result, carry the platform error code
into the state, and add a collapsible «Диагностика» line so the rider can tell
"searching" from "refused" without logcat. Success signal: on the emulator the
pairing screen shows a non-empty diagnostics block whose search row and last
error code agree with what actually ran, and the JVM suite proves the refusals.

## Boundaries & Constraints

**Always:** INV-5 (nothing blocks the ride screen: states and one action, no
dialogs); INV-20 (the address stays an identity check, never authorization);
INV-12 and ADR-006 (bond semantics, GATT-before-bond, no app-level key are
untouched); ADR-011 (`Build.VERSION` only in `platform/`; version facts reach the
screen through `PlatformCapabilities`); Russian rider-facing text, no jargon.

**Never:** no new blocking dialog or overlay; no `createBond()` on the companion;
no address in `ScanFilter` as a hard pin; no `setDeviceAddress`; no change to the
frame schema, the `:protocol` module, the identity check or the pair record
format; no rework of auto-connect (story 5) or of the advertising interval
policy (AD-10); no dependency added; no version bump of the apps.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| R39, E01-REQ-70 | scan refused synchronously | `startScan()` returns `false` | `LinkStartResult.Refused(SCAN_REFUSED)`; screen: «система не дала запустить поиск» + «Повторить»; no «Ищем…» | notice instead of the search line; no throw |
| R39 | scan throttled by the OS | fifth start inside 30 s, or `onScanFailed(6)` | `Refused(SCAN_THROTTLED)`; text names half a minute before retry | same, Retry stays the only action |
| R39 | scan fails asynchronously | `onScanFailed(3)` | `startFailure` flow carries the refusal; screen stops saying «Ищем…» | transport stops, link is dropped |
| R47, R49 | scan with a stale recorded address | record `AA:…:01`, radio answers `AA:…:02` | scan keeps running by service UUID; before 10 s the foreign result is ignored; after 10 s it is taken and the model says «это не та пара» | «Забыть пару» + «Повторить» remain reachable |
| R41, R42 | advertise refused: too many advertisers | `onStartFailure(2)` | `Refused(ADVERTISE_TOO_MANY_ADVERTISERS, code = 2)`; «слишком много реклам в системе — закройте другие приложения с Bluetooth»; code visible in diagnostics | one action (retry), next attempt waits the AD-10 interval |
| R41 | advertise refused internally | `onStartFailure(4)` or `1` | `Refused(ADVERTISE_INTERNAL_ERROR/DATA_TOO_LARGE, code)`; «система не смогла включить рекламу» | diag shows the code |
| R42 | diagnostics opened | pairing screen, any state | six facts: Android version, adapter, permissions, advertising/scanning, recorded address, last error code | collapsed by default, one small row |

</frozen-after-approval>

## Code Map

- `companion/src/main/AndroidManifest.xml` — `BLUETOOTH_SCAN` needs
  `android:usesPermissionFlags="neverForLocation"`; keep
  `ACCESS_FINE_LOCATION` `maxSdkVersion="30"`. Comment block already explains s04.
- `primary/src/main/AndroidManifest.xml` — no `BLUETOOTH_SCAN` here (the primary
  advertises, never scans); `BLUETOOTH_ADVERTISE`/`BLUETOOTH_CONNECT` take no
  `usesPermissionFlags`. Only the comment changes; do not add SCAN.
- `companion/.../link/BleCompanionTransport.kt` — `startScan():146` ignores the
  boolean; `scanFilters():206` calls `setDeviceAddress`; `scanCallback:219`
  checks `selector.accepts` then stops the scan; `onScanFailed:229` calls
  `markLost(CONNECTION_FAILED)`. `stop():184`, `markLost:511`.
- `companion/.../link/PeerSelector.kt` — 31 lines, pure, `scanAddress` + `accepts`.
- `companion/.../link/LinkStartResult.kt` — mirrored with primary (parity task):
  add `code: Int?` to `Refused` and the new `LinkStartFailure` values; **edit both
  copies byte-identically** apart from the `package` line.
- `primary/.../link/BlePrimaryTransport.kt` — `advertiseCallback:309` drops
  `errorCode`; `start():153..182`; `markLost:494`.
- `companion/.../app/CompanionPairingGraph.kt` — `_linkRefusal:67` holds only the
  cause; `openLink():205` maps `Refused` → `_linkRefusal`, must also collect the
  transport's new failure flow; `connect/retry:124,133`.
- `primary/.../app/PrimaryPairingGraph.kt` — same shape, plus
  `maybeOpenLink:207` (re-advertise policy) and `openLink():229`; the screen never
  reads `linkRefusal` today.
- `companion/.../onboarding/CompanionOnboarding.kt` — `scanFailed: Boolean`
  (`input:166`, `noticeFor:377`, `buttonsFor:315`), `CompanionNotice.ScanFailed`,
  `Ready:181`. Diagnostics model goes here (package is not parity-covered).
- `primary/.../pairing/PrimaryPairingScreen.kt` — `PairingScreenInput:129`,
  `PairingNotice`, `noticeFor:259`, `buttonsFor:306`, `Ready:151`.
- `companion/.../ui/CompanionActivity.kt` — `OnboardingScreen:278`, `noticeText:466`,
  `noticeColor:428`; `scanFailed = refusal != null` at `150` and `246`.
- `primary/.../ui/PrimaryActivity.kt` — `PairingScreen:244`, `noticeText:406`.
- `companion/.../platform/AndroidPlatform.kt`, `primary/.../platform/AndroidPlatform.kt`
  — add the platform-version fact to the capabilities.
- `*/platform/PlatformContract.kt` — mirrored: one new capability member.
- `build-logic/.../AppCopyParity.kt` — `COMPANION_ONLY`/`PRIMARY_ONLY` must list
  every new file under `link/`, `pairing/`, `platform/`.
- Zero-value facts: `markLost`/`stop` close both channels, so a transport is used
  once; `LinkSlot.open` returns `null` and the slot stays free when the start was
  refused; `PairingLimits.advertisingRestartMillis` is the AD-10 interval.

## Tasks & Acceptance

**Execution:**
- [ ] `companion/src/main/AndroidManifest.xml`, `primary/src/main/AndroidManifest.xml`
      — `neverForLocation` on SCAN, comments say why location stays for ≤30 and why
      ADVERTISE/CONNECT carry no flags — this alone ends the silent empty scan.
- [ ] `companion/.../link/PeerSelector.kt` — scan by service UUID only, address
      checked per result with a 10 s grace fallback — a stale address can no longer
      jam the search.
- [ ] `companion/.../link/ScanThrottle.kt` (new, registered in `AppCopyParity`) —
      scan codes as values plus the five-per-30-s budget — the throttle decision
      becomes a JVM-testable value.
- [ ] `companion/.../link/BleCompanionTransport.kt` — honour the `startScan()`
      return, map `onScanFailed`, publish `startFailure: StateFlow<Refused?>`, drop
      the address filter — refusals reach the screen instead of a dead scan.
- [ ] `primary/.../link/AdvertiseCodes.kt` (new, registered) — advertise codes to
      `LinkStartFailure` values — same reason on the server side.
- [ ] `primary/.../link/BlePrimaryTransport.kt` — `onStartFailure` maps and
      publishes the code, `startFailure` flow — the code stops being thrown away.
- [ ] `companion/.../link/LinkStartResult.kt` + `primary/.../link/LinkStartResult.kt`
      — `Refused(cause, code)` and the new causes — one shared vocabulary.
- [ ] `*/platform/PlatformContract.kt` + both `platform/AndroidPlatform.kt` — an
      `androidVersion` capability — the version fact stays inside the facade.
- [ ] `companion/.../onboarding/CompanionOnboarding.kt`,
      `primary/.../pairing/PrimaryPairingScreen.kt` — `scanRefusal`/`advertiseRefusal`
      inputs, throttle wording, advertise wording by code, `diagnostics` in `Ready`.
- [ ] `*/app/*Graph.kt` — carry `Refused` (with code) to the screen, collect the
      transport failure flow, record a failed advertise so it cannot storm.
- [ ] `*/ui/*Activity.kt` — the small collapsible «Диагностика» block and the new
      notices/strings; no dialog.
- [ ] `*/res/values/strings.xml` — Russian labels and values, no jargon.
- [ ] Tests: `PeerSelectorTest`, new `ScanThrottleTest`, new `AdvertiseCodesTest`,
      `CompanionOnboardingTest`, `PrimaryPairingScreenTest`, `PairingCoordinatorTest`
      — cover the matrix rows.

**Acceptance Criteria:**
- R39: WHEN the OS refuses `startScan()`, the companion screen shall show an
  explicit refusal line with a real action instead of a running search.
- R39: WHEN the refusal is the five-per-thirty-seconds throttle, the line shall
  say that a retry needs about half a minute.
- R41, R42: WHEN advertising fails, the primary screen shall say which kind of
  failure it was and keep the code in the state.
- R47: WHEN a pair record holds another address, the scan shall still run and the
  peer shall surface as «это не та пара» rather than as an empty search.
- R40: the diagnostics block shall expose the six facts at any pairing state.
- INV-5: no pairing state shall be reachable only through a dialog or a log line.

## Implementation Notes

- 2026-12-14: the plan's «check the boolean `startScan()` returns» is not
  implementable on the public SDK: `javap` on `android.jar` (36, 36.1, 37) shows
  `void startScan(List<ScanFilter>, ScanSettings, ScanCallback)`, and only the
  `PendingIntent` overload returns an `int`. So the refusal is caught before the
  call by the app's own five-per-30-s budget (`ScanThrottle.startRefusal`) and
  after it by `onScanFailed(code)`; the observable behaviour the plan asked for
  (explicit refusal + Retry + throttle wording) is unchanged. The budget lives in
  the graph, not the transport: the OS limit is per app, and one transport is one
  attempt.
- 2026-12-14: the scan throttle is a shared object passed into the transport,
  because `openLink` builds a fresh transport per attempt — a per-transport budget
  would never fill.
- 2026-12-14: a refused scan/advertise also blanks `searchingSeconds`: the model
  would otherwise print «Ищем… 2 с» next to «система не дала» (two tests catch it).
- 2026-12-14: `onAdvertisingFailed` reuses the AD-10 interval as backoff, and the
  graph calls it from the `Lost` handler when `link.startFailure` is set, so one
  refusal cannot become an advertise storm.

## Plan Change Log

## Review Triage Log

Headless run at delegation depth 0: reviewer subagents cannot be launched, so the
quick lens was run inline against the staged diff
(`git diff` since `bbec82f`, untracked files included). Every finding below was
found during that pass and inside `## Verification`, and each was fixed before
this entry was written.

| # | Finding | Verdict | Route | Evidence / action |
|---|---------|---------|-------|-------------------|
| 1 | `Ready.searchingSeconds` stayed non-null while a refusal was on screen, so the line could read «Ищем… 2 с» beside «система не дала» | high | patch | Two JVM tests failed (`CompanionOnboardingTest`, `PrimaryPairingScreenTest`); both models now blank the seconds when `scanRefusal`/`advertiseRefusal` is set |
| 2 | The primary transport never entered `LinkState.Connecting`, so diagnostics printed «Реклама: не идёт» under «Ищем руль…» (seen on the emulator screenshot) | high | patch | `BlePrimaryTransport.start()` sets `Connecting` after `startAdvertising`; recaptured `primary-diagnostics-advertising.png` reads «Реклама: идёт» |
| 3 | The plan asked to check the boolean returned by `startScan(...)`; `javap` on `android.jar` 36/36.1/37 shows `void` for the callback overload | medium | bad_plan (amended in place) | Refusal is now caught before the call by the app's own five-per-30-s budget and after it by `onScanFailed(code)`; the observable behaviour the plan requires is unchanged. Recorded in Implementation Notes |
| 4 | A per-transport scan budget would never fill, because `openLink` builds a fresh transport per attempt | medium | bad_plan (amended in place) | `ScanThrottle` moved into the graph and injected; `ScanThrottleTest` covers the window |
| 5 | A failed advertise would re-enter `maybeOpenLink` at once and storm (AD-10) | medium | bad_plan (amended in place) | `PairingCoordinator.onAdvertisingFailed` reuses the interval; `PairingCoordinatorTest` proves the wait |

## Design Notes

**Why the address leaves the filter.** `ScanFilter.setDeviceAddress` matches the
advertiser's over-the-air address; a resolvable private address rotates, and a
recorded address may belong to a phone the rider replaced. An empty scan is then
indistinguishable from "nobody is around". The service UUID is the product's
contract (ADR-006 step 2), the address is the identity check (INV-20), so:

```kotlin
val address = selector.choose(result.device.address, now) ?: return // keep scanning
```

`choose` returns the address on a match at once, remembers a foreign one, and
returns it only once `ADDRESS_GRACE_MILLIS` (10 s) have passed, so the model can
answer «это не та пара» with its «Забыть пару» instead of an empty 30 s window.

**Why `Refused` carries a code.** A `LinkStartFailure` is the sentence the rider
reads; the platform code (2 = too many advertisers, 6 = scanning too frequently)
is the fact the diagnostics line needs. Keeping both in one value avoids a second
flow of "the last error somewhere else".

**Why the failed advertise records a timestamp.** `maybeOpenLink` re-advertises
when `millisUntilAdvertisingAllowed` is 0; a failed `startAdvertising` never
called `onAdvertisingStarted`, so an unguarded failure would retry at once in a
loop. `onAdvertisingFailed(now)` reuses the AD-10 interval as the backoff.

## Verification

**Commands:**
- `gradlew.bat check` — PASS (platform guard, app-copy parity, lint on both apps).
- `gradlew.bat test` — PASS: companion 257, primary 94, protocol 72 — 423 tests,
  0 failures (baseline 398, none removed).
- `gradlew.bat assembleDebug assembleRelease` — PASS.
- `gradlew.bat lint` — PASS, `lint-results-debug.txt`: «No issues found» in both apps.
- `adb install -r` both debug APKs on `emulator-5554` — PASS.
- `aapt2 dump permissions companion-debug.apk` — `BLUETOOTH_SCAN`
  `usesPermissionFlags='neverForLocation'`, `ACCESS_FINE_LOCATION`
  `maxSdkVersion='30'`; primary keeps flagless `BLUETOOTH_ADVERTISE`/`CONNECT`.
- Screenshots with «Диагностика» expanded:
  `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/screenshots/companion-diagnostics-searching.png`
  and `primary-diagnostics-advertising.png`.
