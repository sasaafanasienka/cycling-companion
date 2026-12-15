---
title: 'Telemetry and position stream with End ride in the notification'
type: feature
ticket: 'story-e01-s08-telemetry-stream'
created: '2026-12-15'
status: built
baseline_revision: '1e00e92925c4eb1a69a6cee12cd73c83f2a01b51'
route: full
route_source: auto
risk: high
review: ''
review_source: ''
lenses_ran: []
review_loop_iteration: 0
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - AGENTS.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-63, E01-REQ-64, E01-REQ-65, E01-REQ-66, E01-REQ-67, E01-REQ-68, E01-REQ-69, E01-REQ-105, E01-REQ-106, E01-REQ-107; INV-13, INV-5

**Problem:** the ride screen still takes frames from a debug-only fake; `primary` sends no telemetry or position stream and has no End ride action, so E01 cannot deliver live ride data or stop a ride from the notification.

**Approach:** add a primary-side metrics engine over a position-source seam (`LocationManager` in `platform/`, fake in tests), a 1 Hz streamer that emits 20-byte `telemetry` and `position` frames and an immediate reconnect duplicate, a minimal `RideSessionService` foreground notification with `End ride`, and a companion feed that turns link frames into `RideFrameSource` data and closes its session on `ride_control(end)`. Wire the release path of the ride screen to that feed; keep the fake debug-only behind an explicit flag.

## Boundaries & Constraints

**Always:** INV-13 — speed, distance and elapsed time are computed only on `primary`; INV-5 — a missing permission or link yields an explicit state and never blocks the layout; `telemetry` and `position` are exactly 20 bytes and are never fragmented; `ride_control(end)` is sent before the stream stops; `End ride` is an ongoing low-importance notification action; all versions stay in `gradle/libs.versions.toml`; build only through `gradlew.bat`; no protocol or E02 layout edits; pairing logic unchanged.

**Never:** changing `:protocol` frames or schemas; recomputing speed/distance/elapsed on `companion`; adding a second service, full energy envelope (wakelocks, battery onboarding), or `dataSync`; replacing pairing/identity logic; adding any dependency outside the catalog; showing the debug fake in release or outside its flag.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-63, E01-REQ-64 | live session, virtual clock | session active for 3 s | one `telemetry` and one `position` per second | no session — no frames |
| E01-REQ-65 | reconnect mid-session | link restored | `telemetry` + `position` sent before next tick | no link — nothing queued |
| E01-REQ-66, E01-REQ-67, E01-REQ-106 | tap End ride | active session | `ride_control(end)` before stop; no stream frame afterward | no link — still stop locally |
| E01-REQ-68 | divergent data on companion | no new telemetry, time advances | displayed speed/distance/elapsed unchanged | no telemetry at all — dash state |
| E01-REQ-69 | MTU 23 | stream frame | frame is exactly 20 bytes; fragmenter rejects it | malformed input stays protocol concern |
| E01-REQ-105 | notification while session active | service running | ongoing notification with `End ride` action | permission denied — state remains explicit |
| E01-REQ-107 | `ride_control(end)` arrives | companion session open | feed closes session and ignores later telemetry | — |
| INV-13 | primary metrics | location fix or no fix | no GPS fix: speed 0, distance frozen; metrics from fixes only | accuracy > 30 m ignored |

</frozen-after-approval>

## Code Map

- `protocol/.../payload/TelemetryPayload.kt`, `PositionPayload.kt`, `RideControlPayload.kt` — frozen frame layouts; use as-is (20 bytes, 5-byte control).
- `primary/.../platform/AndroidPlatform.kt` — `MonotonicClock`, permission gateway; add `AndroidLocationSource` (`LocationManager`, 1 s interval) and battery source here to avoid new parity files.
- `primary/.../app/PrimaryPairingGraph.kt` — owns link, coordinator and outbound channel; add stream/session lifecycle, reconnect duplicate and End ride bridge; do not alter pairing state machine.
- `primary/.../pairing/PairingCoordinator.kt` — owns link `seq`; expose one shared `nextSeq()` for session frames and its `hello`/`ack`.
- `companion/.../app/CompanionPairingGraph.kt` — already collects link state and `incoming`; feed `CompanionRideFeed` from here, keep pairing intact.
- `companion/.../ride/RideFrameSource.kt`, `ride/RideSession.kt` — seam and state holder; use existing `SpeedValue.NoData`/nullable `RideMetrics` for absent data.
- `companion/.../ride/RideSourceProvider.kt`, `ui/RideActivity.kt` — live factory by default; debug flag only selects the fake in debug builds.
- `companion/src/debug/.../FakeRideFrameSource.kt`, `DebugRideInitializer.kt` — debug-only fake behind `demo_stream` flag; leave debug scenarios working.
- `primary/.../res/values/strings.xml`, `AndroidManifest.xml` — End ride strings, minimal `RideSessionService` declaration and its FGS permissions.

## Tasks & Acceptance

**Execution:**
- [ ] `primary/.../location/PositionSource.kt` + `primary/.../session/RideMetricsEngine.kt` — position seam, ADR-007 metric rules (speed, haversine distance, teleport/dead-zone gates, elapsed, no-fix zero) — single source of truth.
- [ ] `primary/.../platform/AndroidPlatform.kt` — real `LocationManager` source + battery percent — platform facade only.
- [ ] `primary/.../session/RideStreamer.kt` — 1 Hz tick, immediate reconnect duplicate, `ride_control(end)` before stop, 20-byte frame construction — shared seq and testable coroutine loop.
- [ ] `primary/.../app/RideNotificationContent.kt` + `RideSessionService.kt` — ongoing low-channel notification with `End ride` action and process bridge — minimal FGS for REQ-105/106.
- [ ] `primary/.../app/PrimaryPairingGraph.kt` + `PairingCoordinator.kt` — start session on confirmed live link, duplicate on reconnect, end on received/issued `ride_control(end)`, stop service — integrate without touching pairing logic.
- [ ] `companion/.../ride/CompanionRideFeed.kt` — parse `telemetry`/`position`/`ride_control` into `RideFrameSource`, track link and session, close on `end` — live path.
- [ ] `companion/.../ride/RideSourceProvider.kt`, `RideActivity.kt`, `RideSession.kt`, `CompanionPairingGraph.kt`, debug fake/initializer — default to live feed, fake only behind debug flag, absent data dash — REQ-68/107.
- [ ] JVM tests — `RideMetricsEngineTest`, `RideStreamerTest`, `RideNotificationContentTest`, `CompanionRideFeedTest`, updated `RideSessionTest` — cover every matrix row.
- [ ] Emulator screenshot of the ride screen showing 0 km/h — capture evidence, never commit artifacts.

**Acceptance Criteria:**
- E01-REQ-63/64: WHILE a session is active, `primary` sends one `telemetry` and one `position` frame per second.
- E01-REQ-65: WHEN the link is restored, `primary` sends both frames before the next tick.
- E01-REQ-66/67/106: WHEN End ride is tapped or `ride_control(end)` is received, `primary` sends the end command before stopping both streams and no stream frame follows.
- E01-REQ-68: `companion` changes speed, distance and elapsed only on a received `telemetry` frame; without data it shows the dash state.
- E01-REQ-69: `telemetry`/`position` are 20 bytes and are never fragmented at MTU 23.
- E01-REQ-105: while a session is active, the primary notification is ongoing with an `End ride` action.
- E01-REQ-107: WHEN `companion` receives `ride_control(end)`, it closes its session.
- INV-13/INV-5: no companion-side metric computation; denied/missing state stays explicit.

## Implementation Notes

- 2026-12-15 — headless build; checkpoints passed without a human. The ride session starts automatically when a confirmed identity has a live link (`PrimaryPairingGraph.syncRideSession`), because this story has no separate Start-ride UI; a later story may replace this trigger with an explicit user action. `ride_control(start)` reopens a finished session, `ride_control(end)` closes it on both sides.
- 2026-12-15 — primary's onboarding permission list now also asks `ACCESS_FINE_LOCATION` + `ACCESS_COARSE_LOCATION`: the real `LocationManager` source and the location FGS type need them (story 7's envelope is not built yet). The pairing state machine itself is unchanged.
- 2026-12-15 — the journal does not exist until s09; companion "closes the session" in `CompanionRideFeed.sessionState` and ignores later telemetry. The E02 screen clear on `ride_control(end)` remains story E02 s05.
- 2026-12-15 — verification: `check`, `test`, `assembleDebug`, `assembleRelease`, `lint` green through `gradlew.bat`. Emulator evidence: `build/evidence/e01-s08-ride-screen.png` (0 km/h via debug-only simulated primary feeding `CompanionRideFeed`; no BLE peer on emulator) and `build/evidence/e01-s08-ride-no-data.png` (dash/no-link state). Artifacts are untracked build output.

## Design Notes

The stream ticker is the only cadence owner: it emits immediately on session start, then every 1 s; reconnect calls the same ticker's `duplicateNow()` with `gapBefore = true` on the duplicate position. The `primary` keeps counting and ticking while the link is lost, but the graph drops stream frames without a confirmed live link, then sends the duplicate on confirmation. The metrics engine keeps the last accepted fix; a fix older than 3 s or no fix yields speed 0 and gpsFix none, elapsed still advances while the session is running. `RideStreamer.end(true)` sends the control frame synchronously through the same outbound channel before cancelling the ticker, so no stream frame is emitted after it. The companion feed is the only thing that translates protocol payloads into `TelemetryFrame` and owns the session-closed flag; `ride_control(end)` closes it and later telemetry is ignored until a start. The release ride screen always uses the feed; the debug fake is selected only when the debug initializer sees `RideSourceOptions.demoStream`.

## Verification

**Commands:**
- `.\gradlew.bat test` — all JVM tests green, including new stream metrics/stream/feed/state/notification tests.
- `.\gradlew.bat check` — unit tests plus platform-guard and app-copy-parity checks.
- `.\gradlew.bat assembleDebug assembleRelease` — both APKs build.
- `.\gradlew.bat lint` — no new lint errors.
- `adb install -r companion/build/outputs/apk/debug/companion-debug.apk` then `am start -n com.velocompanion.companion/.ui.RideActivity ...` — screenshot shows 0 km/h without fake cycling values.
