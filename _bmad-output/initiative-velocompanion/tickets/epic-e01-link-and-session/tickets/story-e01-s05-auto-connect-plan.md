---
title: 'Auto-connect and auto-restore after pairing'
type: feature
ticket: '5'
created: '2026-12-15'
status: done
baseline_revision: '7e1bcb8ddc2585386b57f3b1d0d7e2c05769ee18'
route: full
route_source: auto
risk: high
review: ''
review_source: ''
lenses_ran: []
review_loop_iteration: 0
context:
  - '_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md'
  - '_bmad-output/arch-velocompanion/arch-velocompanion.md'
  - '_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md'
  - '_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md'
  - '_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md'
  - '_bmad-output/prd-velocompanion/prd-velocompanion.md'
  - '_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md'
  - 'AGENTS.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-52, E01-REQ-53, E01-REQ-54, E01-REQ-55, E01-REQ-56, E01-REQ-57, E01-REQ-58, E01-REQ-59, E01-REQ-60, E01-REQ-61, E01-REQ-62, R51, R52, INV-1, INV-2, INV-20, OKR-1

**Problem:** After a pair exists the companion still needs the rider to tap «Подключиться» and the transport never reconnects by itself; `primary` advertises only after that tap, and the link has no jittered retry schedule, scan fallback, or lifecycle stop. `time_sync` is not exchanged at all, and the radio stays at the default MTU and connection interval.

**Approach:** Add a pure, virtual-clock JVM link supervisor on `companion` (1/2/4/8/15 s + ±20 % jitter, one attempt in flight, 10 s scan window at most once per 60 s and three in a row, 30 s stable reset, 10 min background stop, Bluetooth/permission blocks), drive `connectGatt(address, autoConnect = true)` and bounded scan windows from it, auto-advertise on `primary` while its process lives and no link exists, show the auto-connect state and diagnostics on the companion screen, and add `time_sync` cadence/offset, MTU 247 and balanced priority on the link.

## Boundaries & Constraints

**Always:** INV-1 — one BLE GATT link, scan never concurrent with `connectGatt`, one attempt in flight; INV-2 — every frame stays a versioned `:protocol` frame; INV-20 — no automatic `createBond()`, a lost OS bond is «нужно сопряжение»; 30 s stable link resets to 1 s; background > 10 min or ride end stops attempts and foreground resumes; Bluetooth off / missing permissions mean no attempts with explicit state; no scan loop above 10 s per 60 s; no version literals outside the catalog.

**Never:** change `:protocol`, the ride screen/layout, journal 1.8, or `primary`'s existing bond/identity semantics; auto-bond from `companion`; call `BluetoothAdapter.enable()`; add restricted permissions; request permissions or Bluetooth without a rider action; add a dialog.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-52, R51 | startup with record | pair + bond + BT on + foreground | `connectGatt(address, autoConnect = true)` immediately, no scan | refuse → block state, no storm |
| E01-REQ-53, R52 | link dropped 90 s | never connects | retries with 1,2,4,8,15 s ±20 %, ceiling 15 s, one in flight | schedule restarts at 1 s after 30 s stable |
| E01-REQ-54 | 5 min outage | 3 failures or 30 s without link | 10 s scan window, ≥60 s between starts, max 3 in a row, then autoConnect; never with connect | scan budget ≤10 s/60 s |
| E01-REQ-55, E01-REQ-56 | link drops | active session | explicit card state and frame age, no dialog | no blocking UI |
| E01-REQ-57, E01-REQ-58 | two builds | `hello` overlapping or not | 19-byte `hello`, lowest shared major, `ack` mismatch | explicit version state |
| E01-REQ-59, E01-REQ-60 | 70 s live + reconnect | 4 exchanges | `time_sync` every 30 s and right after reconnect, offset from lowest RTT | no sample before 4 exchanges |
| E01-REQ-61, E01-REQ-62 | connect | companion connects | request MTU 247 once, `attPayload = mtu − 3`, request balanced priority | unchanged values on refusal |
| Bluetooth / permission | adapter off or missing permission | record exists | no attempts, explicit state, attempt immediately when restored | rider tap opens system screen |
| lifecycle | background >10 min / ride end | no link or dropped link | attempts stop, foreground/new ride resumes | no new Connect while stopped |
| INV-20 | OS bond lost | record exists | «нужно сопряжение», no `createBond()` | no connect loop |

</frozen-after-approval>

## Code Map

- `companion/.../link/BleCompanionTransport.kt` — current GATT client; `startScan()` scans to first result, `connect()` uses `autoConnect=false`; no MTU/priority. Add `startAutoConnect(address)` (no scan), bounded fallback support, `requestMtu(247)` once, `requestConnectionPriority(BALANCED)`, `onMtuChanged` → `attPayloadBytes`.
- `companion/.../app/CompanionPairingGraph.kt` — owns transport, PairingClient, identity ticker, senders; currently starts only on `connect()`. Add auto supervisor wiring, Bluetooth broadcast, foreground tracking, `connectNow()`, time_sync tick, diagnosis snapshot and debug seam.
- `companion/.../pairing/PairingClient.kt` — handles `hello`/identity; add `time_sync` request on link live/every 30 s and response sample handling through a pure `TimeSyncExchange`.
- `primary/.../app/PrimaryPairingGraph.kt` — advertises only after `connect()` (`searchOpen`), re-advertise gated by 15 s cap. Auto-open advertising when a pair record exists and the process is alive; resume after drop/foreground, stop after 10 min background.
- `primary/.../link/BlePrimaryTransport.kt` — fixed `attPayload=20`; add `onMtuChanged` and use negotiated payload.
- `primary/.../pairing/PairingCoordinator.kt` — answer `time_sync` with `t0` echo and `t1 = now`.
- `companion/.../onboarding/CompanionOnboarding.kt` + `CompanionActivity.kt` — pure screen model and Compose; add auto-connect notice/diagnostics (phase, retry seconds, mode) and an immediate-attempt action.
- `companion/src/debug/.../DebugOnboardingScenario.kt` — new debug states for emulator screenshots.
- `build-logic/.../AppCopyParity.kt` — declare new companion-only files in `link/` and `pairing/` so `check` stays green.
- Existing JVM patterns: `companion/src/test/.../link/ScanThrottleTest.kt`, `SubscriptionRetryTest.kt`, `pairing/PairingClientTest.kt`, fakes in `PairingFakes.kt`.

## Tasks & Acceptance

**Execution:**
- [x] `companion/.../link/AutoConnectSupervisor.kt` (new) — pure virtual-clock supervisor + schedule/commands/snapshot — covers startup, backoff, jitter, scan budget, background, blocks.
- [x] `companion/.../link/BleCompanionTransport.kt` — `startAutoConnect`, autoConnect=true path, MTU 247/payload, balanced priority — R51/R52/REQ-61/62.
- [x] `companion/.../app/CompanionPairingGraph.kt`, `app/AppForeground.kt` (new) — wire supervisor, ticker, Bluetooth broadcast, foreground, diagnostics, no-bond state — app behavior.
- [x] `companion/.../pairing/PairingClient.kt`, `pairing/TimeSyncExchange.kt` (new) — `time_sync` cadence and offset; `primary/.../pairing/PairingCoordinator.kt` responds.
- [x] `primary/.../app/PrimaryPairingGraph.kt`, `link/BlePrimaryTransport.kt` — auto-advertise/re-advertise under 15 s cap, lifecycle stop, MTU callback.
- [x] `companion/.../onboarding/CompanionOnboarding.kt`, `ui/CompanionActivity.kt`, `strings.xml`, debug scenarios — visible auto states, diagnostics, immediate tap.
- [x] `companion/src/test/.../link/AutoConnectSupervisorTest.kt` + `ReconnectScheduleTest.kt`, `pairing/TimeSyncExchangeTest.kt`, `pairing/PairingClientTest.kt` additions — JVM proof.
- [x] `primary/src/test/.../pairing/TimeSyncResponseTest.kt` — primary answer with virtual clock.
- [x] `build-logic/.../AppCopyParity.kt` — register new companion-only files.
- [x] Emulator screenshots for `connecting`, `retry`, `connected`, bluetooth-off/permission states.

**Acceptance Criteria:**
- E01-REQ-52/R51: WHEN a record and bond exist and the app starts with Bluetooth on, the companion shall connect automatically without a tap or scan.
- E01-REQ-53/R52: WHEN the link drops, the companion shall retry at 1, 2, 4, 8, 15 s ±20 % with a 15 s ceiling and one attempt in flight.
- E01-REQ-54: WHEN reconnecting, the companion shall start a 10 s scan window only after 3 failures or 30 s without a link, at most once per 60 s and at most 3 in a row, never concurrently with a connect.
- E01-REQ-55/56: WHILE a session is active, the link state and frame age shall be visible without a blocking dialog.
- E01-REQ-57/58: WHEN the link connects, both shall exchange 19-byte `hello` and use the lowest shared major.
- E01-REQ-59/60: WHILE live, the companion shall exchange `time_sync` every 30 s and after reconnect; after 4 exchanges the offset shall come from the lowest RTT.
- E01-REQ-61/62: WHEN connecting, the companion shall request MTU 247 once and use `mtu − 3`; the link shall request balanced priority.
- WHEN Bluetooth is off or permissions are missing, no attempts shall run, the state shall say why, and restoring it shall attempt immediately.
- WHEN the app stays over 10 min in the background or the ride ends, attempts shall stop; returning to foreground shall resume.
- WHEN the record exists but the OS bond is gone, the screen shall say «нужно сопряжение» and no `createBond()` shall be called.

## Implementation Notes

- `AutoConnectSupervisor` (pure JVM, virtual clock, injected jitter) owns the whole schedule: retry steps 1/2/4/8/15 s with ±20 % jitter and the 15 s ceiling; a pending `autoConnect` attempt is re-armed at the next step (not counted as a failed GATT callback), while three explicit GATT failures or 30 s without a link open the scan fallback. A scan window is 10 s, windows start at least 60 s apart, three in a row are followed by `autoConnect` only until a successful connection; a stable 30 s link resets the schedule to 1 s. Background >10 min, ride end, missing permissions, Bluetooth off, and a missing bond are explicit phases with no attempts; foreground/Bluetooth-on/permission-grant/new bond attempt immediately.
- `BleCompanionTransport.startAutoConnect(address)` calls `connectGatt(address, autoConnect = true)` with no scan; `startScan()` remains the pairing and bounded fallback path. The graph closes the previous transport synchronously before a `Connect`/`Scan` command, so one attempt is in flight and scan/connect never overlap. MTU 247 is requested once per connection and `attPayload` becomes `mtu - 3` in both transports; the companion requests `CONNECTION_PRIORITY_BALANCED`.
- `CompanionPairingGraph` starts on Activity create, owns a 250 ms auto ticker, a `BluetoothAdapter.ACTION_STATE_CHANGED` receiver and process-wide foreground tracking (`AppForeground`, ActivityLifecycleCallbacks; no new lifecycle dependency). Diagnostics and the screen read one `AutoConnectSnapshot`; the diagnostics row prints phase, mode (`autoConnect`/скан), next retry seconds and attempt. Retry from an identity diagnosis with a record is a fresh immediate autoConnect, never the pairing scan.
- `time_sync`: `TimeSyncExchange` asks every 30 s and immediately after each link-live, keeps the last four samples and adopts the offset of the lowest-RTT sample after four exchanges; `PairingCoordinator` echoes `t0` and stamps its own `t1`. Hello/effective version were already covered by s04/protocol tests.
- Primary: with a recorded pair the graph auto-advertises from `start()`, re-advertises after a lost link and resumes on foreground; the 15 s restart interval stays in `PairingCoordinator`. A 10-minute background stop closes an advertising-only link and reopens it on foreground; a live link is kept.
- Deviation: `primary` is a GATT server and the public Android SDK exposes no `requestConnectionPriority` on `BluetoothGattServer`/`BluetoothDevice`; only the companion (GATT client) calls `requestConnectionPriority(BALANCED)`, and the connection parameters apply to the shared link. `E01-REQ-62` is therefore implemented on the client side only.
- E01-REQ-55's frame age remains on the ride screen untouched in this story (user constraint); the auto screen shows link phase and retry state, and diagnostics expose the auto-connect snapshot.
- Tests: companion 338 tests, primary 114 tests, all green. New suites: `AutoConnectSupervisorTest` (19), `ReconnectScheduleTest` (5), `AutoConnectOnboardingTest` (10), `TimeSyncExchangeTest` (5), `PairingTimeSyncTest` (3), primary `TimeSyncResponseTest` (2). Emulator screenshots are under `screenshots/s05-auto-connect/`.

## Design Notes

One pure supervisor owns the booking: commands are `Connect(address, autoConnect=true)`, `Scan(address)`, `StopCurrent`; time and jitter are injected. It hands out at most one connect attempt; a scan command closes any current attempt first. A pending `autoConnect` attempt is re-armed at the next schedule interval without counting as a callback failure; three explicit GATT failures still trigger the scan path. The scan window is 10 s and the next window starts no sooner than 60 s after the previous start; after the third window the supervisor returns to `autoConnect` and does not scan again until a successful connection. The graph only executes commands and feeds link/platform/lifecycle facts back.

## Verification

**Commands:**
- `.\gradlew.bat check` -- expected: BUILD SUCCESSFUL, parity and platform guards green
- `.\gradlew.bat test` -- expected: all modules green, new supervisor/time-sync tests listed
- `.\gradlew.bat assembleDebug` -- expected: both debug APKs
- `.\gradlew.bat assembleRelease` -- expected: both release APKs
- `.\gradlew.bat lint` -- expected: no errors/warnings
- `adb install -r` both debug APKs on `Pixel_9`; `am start --es demo <connecting|retry|connected|bt_off|permission>` and screenshots into the ticket screenshots folder
