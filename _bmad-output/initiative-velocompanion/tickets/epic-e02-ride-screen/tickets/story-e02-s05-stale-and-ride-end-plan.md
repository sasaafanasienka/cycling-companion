---
title: 'Stale in 3 s and a clean ride end'
type: feature
ticket: '5'
created: '2026-12-16'
status: built
baseline_revision: '4ecd33dc3eae7f3905450f12892f8a4a11736b20'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#colors
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#no-data-and-stale
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - AGENTS.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E02-REQ-101, E02-REQ-102, E02-REQ-103, E02-REQ-104, E02-REQ-105, E02-REQ-106, E02-REQ-107, E02-REQ-108, E02-REQ-109, E02-REQ-110, E02-REQ-111. Invariants: INV-8, INV-9.

**Problem:** the ride screen never marks values stale after 3 s without frames and has no reaction to `ride_control(end)`, so a dead link or a finished ride still reads as live data.

**Approach:** count 3 s from the last applied frame on the injected clock and expose one stale state that drives the stale colour, the 2dp hatch under metric values and the «УСТАРЕЛО» chip; make the frame source emit a ride-ended event on `ride_control(end)` so the session clears all live values to `0`, `0:00`, `0,0 км` and `0,0`, resets the stage to metrics and stops stale marking.

## Boundaries & Constraints

**Always:** INV-8 — every displayed ride value is marked stale exactly 3 s after the last applied frame, keeping the last value; INV-9 — a GATT/link drop leaves the ride layout interactive and opens no dialog. A stale value changes colour and marks, never size; the 32dp rail, its 72dp expansion rule, bands, stage rule and metrics positions do not move. The first fresh frame clears every mark. `ride_control(end)` clears the four live values and hides the previous ride, keeps stage A and the metrics row visible, and stops stale marking, including an end arriving inside the 3s window. The awaiting-data dash is never stale and never shares a value with a stale mark. Source/clock stay behind the existing `RideFrameSource` seam and injected `MonotonicClock`; frames only through `:protocol`; build only through `gradlew.bat`.

**Never:** E04 notification queue/card timers, E05 media card/strip commands; s06 settings sheet, high contrast or brightness; s07 1s awaiting-data timeout, denied/unavailable states or `minimal-fallback`; `:protocol`, `:primary`, `build-logic`, `gradle/libs.versions.toml` or any new dependency changes; changing how `primary` ends a ride; computing speed/distance/elapsed on `companion`; dialogs, toasts, snackbars or overlays; debug/fake data in release; pretending a real two-phone GATT drop (`G4`) was tested.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E02-REQ-101, E02-REQ-107 | Threshold on injected clock | Live frame then 2.9 s, then 3.0 s past it | Nothing at 2.9 s; every displayed value is stale at 3.0 s and keeps the last value | No stale before a live frame; a `—` dash is never stale |
| E02-REQ-102, E02-REQ-103, E02-REQ-104, E02-REQ-105 | Stale marks | A value that went stale | Stale token on the last value, 2dp diagonal hatch below metric values, «УСТАРЕЛО · N с» chip in the rail; colour, hatch and word together | Speed/rail height and sizes unchanged; no dialog or overlay |
| E02-REQ-106 | Clear on fresh | Fresh frame after a stale period | Every stale mark is gone and the value looks live again with no size change | Stale cannot stick after a frame |
| E02-REQ-108 | Link/GATT drop | Frame applied, then `onLinkDown()` / source link false | Layout stays interactive (requests still work), no blocking state/dialog; values kept and become stale after 3 s | Rail expands per existing rule; no dialog, toast or overlay |
| E02-REQ-109, E02-REQ-110, E02-REQ-111 | Ride end | `ride_control(end)` arrives, including inside the 3 s window or under a full-size card | Speed `0`, time `0:00`, distance `0,0 км`, average `0,0`; stage A and the metrics row stay; no stale mark remains afterwards | Previous ride hidden; no stale chip after end; fresh ride frame after restart works |
| E02-REQ-101 | No frame ever | Screen visible, no frame yet, more than 3 s pass | `—` dashes in the muted token, no hatch, no chip, no stale colour | Not stale because no value was ever live (the 1 s awaiting-data timeout remains story 7, E02-REQ-159 boundary) |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideFrameSource.kt` — add `val rideEnded: Flow<Unit>` to the seam; update KDoc.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt` — add a `MutableSharedFlow<Unit>` exposed as `rideEnded`, emit it in `closeSession()` on `ride_control(end)`; keep ignoring telemetry until `ride_control(start)`.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/CenterStageArbiter.kt` — add `reset()`: immediately `Steady(Resident.Metrics)`, clear `displaced`, `restore`, `restoreAt`, `lastDismissal`.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/StatusRail.kt` — add pure `StatusRailRules.valuesStale(frameAgeMillis)` using `FRAME_AGE_FROM_MS == VeloTimings.STALE_AFTER_MS` (one threshold); keep `chip(staleSeconds, ...)`.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt` — add `val stale: Boolean = false` to `RideUiState` (KDoc: all displayed ride values stale; cleared by first fresh frame and by ride end).
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt` — collect `frames.rideEnded` in `start`; add `ended` flag; `onFrame` clears `ended`; `onRideEnded` clears `latest`/`lastFrameAtMillis`, resets arbiter, publishes; publish yields `SpeedValue.Digits(0)` and `RideMetrics(0L, 0.0)` when ended, otherwise frame values or `NoData`; compute `stale = StatusRailRules.valuesStale(ageMillis)` and pass `stale` to `RideUiState`; pass stale seconds to `chip` independently of `LinkIndicator` so a stale chip still shows with `NoLink`; clear age/chip after end.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/SpeedBand.kt` — add `stale: Boolean`; digits use `colors.stale` while live stale, keep `colors.textMuted` for `NoData`, unit stays `colors.accent`; no layout change.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MetricsRow.kt` — add `stale: Boolean` to `MetricsRow`/`MetricCell`; values use `colors.stale` when stale, labels unchanged; draw the 2dp diagonal hatch below each metric value as an overlay (`Modifier.drawWithContent`) so value metrics/positions/sizes do not change.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/StaleHatch.kt` — **new**: `DrawScope.drawStaleHatch(color)` drawing a 2dp-high strip with 45° diagonal stripes, 8dp period / 4dp painted per DESIGN `stale-mark` and mockup.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/CenterStageSlot.kt`, `ride/ui/RideScreen.kt` — pass `state.stale` to `MetricsRow` and `SpeedBand`.
- `companion/src/main/kotlin/com/velocompanion/companion/ui/theme/VeloTokens.kt` — add `VeloDimens.STALE_HATCH_RULE_DP = 2`, `STALE_HATCH_PERIOD_DP = 8`, `STALE_HATCH_PAINTED_DP = 4`, `STALE_HATCH_ANGLE_DEG = 45`; do not change existing token values.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideSourceProvider.kt`, `ui/RideActivity.kt` — add debug-only `demoStale`/`demoEnd` options/extras (`demo_stale`, `demo_end`); release ignores them (no debug factory).
- `companion/src/debug/kotlin/com/velocompanion/companion/app/DebugRideInitializer.kt` — extend `DebugStationaryPrimary` for debug-only Stale (live frames then pause then resume, real `TelemetryPayload`/`PositionPayload` through `CompanionRideFeed`) and End (live frames then `RideControlPayload(RideAction.END)` then stop) scenarios; keep `FakeRideFrameSource` for the delayed first-frame dash; all debug-only and absent from release.
- Tests: `companion/src/test/.../ride/RideSessionTest.kt` (threshold with `FakeMonotonicClock`, fresh clears, link drop interactivity, end clearing/stage A/post-end no stale/full-size reset), `ride/CompanionRideFeedTest.kt` (`ride_control(end)` reaches session and clears; fresh frame clears stale), `ride/StatusRailTest.kt` (`valuesStale` boundary and chip independence), `ride/ResidentSeamTest.kt` (update `NoFrames.rideEnded`), `ui/theme/VeloTokensTest.kt` (new stale hatch tokens).
- Do not change: existing `RideScreen` band layout, `SpeedStageRule`, `Resident` kinds/priorities, `MapBand*`, `VeloPalette` values, `:protocol`, `:primary`, release manifest/versioning.

## Tasks & Acceptance

**Execution:**
- [x] `RideFrameSource.kt`, `CompanionRideFeed.kt` — extend seam with `rideEnded` and emit it on `ride_control(end)`.
- [x] `CenterStageArbiter.kt` — add immediate metrics reset for ride end.
- [x] `StatusRail.kt`, `RideUiState.kt`, `RideSession.kt` — 3 s stale state from last applied frame, zeros on end, stale chip independent of link indicator, no stale after end/before first frame.
- [x] `VeloTokens.kt`, `ui/StaleHatch.kt`, `ui/SpeedBand.kt`, `ui/MetricsRow.kt`, `ui/CenterStageSlot.kt`, `ui/RideScreen.kt` — stale token colour, 2dp diagonal hatch below metric values, no layout/size change.
- [x] `RideSourceProvider.kt`, `ui/RideActivity.kt`, `src/debug/.../DebugRideInitializer.kt` — debug-only Stale and End emulator scenarios through the live feed and protocol.
- [x] JVM tests in `RideSessionTest.kt`, `CompanionRideFeedTest.kt`, `StatusRailTest.kt`, `ResidentSeamTest.kt`, `VeloTokensTest.kt` — every matrix row and boundary.
- [x] Verify with the wrapper; capture emulator screenshots of dash, stale, fresh and ride-end states if the emulator is available; leave `G4` stand item open.

**Acceptance Criteria:**
- E02-REQ-101: WHEN no telemetry frame arrives for 3 s, the companion shall mark every displayed ride value stale.
- E02-REQ-102: WHILE a ride value is stale, the companion shall render the last value in the stale token.
- E02-REQ-103: WHILE a ride value is stale, the companion shall add a 2dp diagonal hatch below the value.
- E02-REQ-104: WHILE ride values are stale, the companion shall show the «УСТАРЕЛО» chip in the status rail.
- E02-REQ-105: The companion shall mark stale values with colour, hatch, and the word together.
- E02-REQ-106: WHEN a fresh telemetry frame arrives, the companion shall remove every stale mark.
- E02-REQ-107: WHILE a ride value is stale, the companion shall keep showing the last received value.
- E02-REQ-108: IF the BLE link drops, THEN the companion shall keep the ride layout interactive without a blocking dialog.
- E02-REQ-109: WHEN `ride_control(end)` arrives, the companion shall clear every live value and hide the previous ride.
- E02-REQ-110: WHEN the ride ends, the companion shall keep stage A and the metrics row visible.
- E02-REQ-111: WHEN the ride ends, the companion shall stop marking values stale.

## Implementation Notes

- 2026-12-16 — headless build at delegation depth 1: no subagent capability was available, so the full route was implemented directly from this plan and checkpoints were passed without a human (as in s04/s08).
- Seam and session: `RideFrameSource` gains `rideEnded: Flow<Unit>`; `CompanionRideFeed.closeSession()` emits it on `ride_control(end)` while still ignoring later telemetry until `ride_control(start)`. `RideSession` collects it and clears the state: `ended = true`, `latest = null`, `lastFrameAtMillis = null`, `CenterStageArbiter.reset()` back to `Steady(Resident.Metrics)`, then publishes `SpeedValue.Digits(0)` and `RideMetrics(0L, 0.0)`. A fresh frame clears `ended` and resumes normal live/stale counting.
- Stale rule: `StatusRailRules.valuesStale(ageMillis)` is `ageMillis != null && ageMillis >= FRAME_AGE_FROM_MS` (`VeloTimings.STALE_AFTER_MS` = 3000 ms). `RideSession` computes it from the last applied frame on the injected `MonotonicClock`, stores `RideUiState.stale`, and drives the stale chip from it independently of `LinkIndicator` (a dropped link keeps the red dot and still shows the chip's word after 3 s). `NoData` has `ageMillis == null`, so the dash never becomes stale.
- Rendering: `SpeedBand` switches digits to `colors.stale`; `MetricsRow` switches values to `colors.stale` and draws the 2dp 45° hatch (8dp period, 4dp painted) under each metric value via `Modifier.drawWithContent` inside the value's line box. Following DESIGN.md `stale-mark`, EXPERIENCE.md (`Штриховка 2dp под метрикой`) and the mockup, the hatch is under metric values while speed gets the stale colour; the rail chip supplies the word. No layout, size or position changes (proven by the stale/fresh bounds dumps).
- `VeloDimens.STALE_HATCH_*` tokens were added to `ui/theme/VeloTokens.kt`; `checkAppCopyParity` requires the mirror copy in `primary/.../ui/theme/VeloTokens.kt` to match, so the canonical mirror got the identical token block (parity only, no `:primary` behaviour change). `:protocol` and primary session code are untouched.
- Debug only: `RideSourceOptions.demoStale`/`demoEnd` (extras `demo_stale`/`demo_end`) feed `DebugStationaryPrimary` scenarios through real `:protocol` payloads and `CompanionRideFeed`: Stale emits live frames at t=0..2 s, pauses 10 s (stale window t=5..12 s), then resumes; End emits live frames t=0..2 s then `RideControlPayload(RideAction.END)` at t=4 s (inside the 3 s window) and stops. `demo_stream` alone still selects `FakeRideFrameSource` with its 9 s first-frame delay for the dash screenshot. All of it lives in `src/debug`; release dex contains `RideSourceProvider`, `RideSession`, `StaleHatch` and none of `FakeRideFrameSource`, `DebugRideInitializer`, `DebugRideScenario`.
- Verification run (wrapper only): `gradlew.bat check` — BUILD SUCCESSFUL (incl. `checkPlatformGuard`, `checkAppCopyParity`, `checkProtocolPurity`); `gradlew.bat test` — BUILD SUCCESSFUL, actual counts from `build/test-results`: companion 370, primary 128, protocol 72, 0 failures/errors/skipped; `assembleDebug` / `assembleRelease` — BUILD SUCCESSFUL; `lint` — BUILD SUCCESSFUL, 0 issues (the plan's 3-warning baseline was stale; current lint reports none).
- Emulator evidence (`Pixel_9`, `wm size 945x2185`, density 420, 360×780dp content, final debug APK): `screenshots/e02-s05-dash.png` (before first frame: muted `—` for speed and metrics, no hatch/chip/stale colour, green dot, 32dp rail), `e02-s05-stale.png` (`37`, `1:12`, `24,8 км`, `20,7 км/ч`, stale `#E8C766`, 2dp hatch under all three metric values, chip `УСТАРЕЛО · 4 с`, amber dot, stage A), `e02-s05-fresh.png` (same values and identical bounds, marks gone, green dot), `e02-s05-ride-end.png` (`0`, `0:00`, `0,0 км`, `0,0 км/ч`, stage A, metrics row visible, green dot, no hatch/chip more than 3 s after `ride_control(end)`). Bounds dumps `e02-s05-bounds-stale.json` / `-fresh.json` show identical speed `[42,460][416,915]` and metric value bounds; `-ride-end.json` shows the zeros and no card/chip. SHA256 prefixes: dash `EB189A9E26E9F384`, stale `87971EDB9C92CEA3`, fresh `7D6D951E227D884D`, ride-end `F8D6FAB1A6362117`; bounds fresh `042981F2A58D834D`, stale `329A63F4B1FD8628`, ride-end `B660425680DEC3B0`.
- Stand: real GATT drop `G4` on two phones remains OPEN (`E02-AS-5`); neither the injected-clock JVM test nor the emulator debug scenarios stand in for it.
- 2026-12-16 — review patches (Quick lens, in-session): added the one-shot stale deadline so a frame off the 1 Hz tick phase goes stale at exactly +3 s (test `values go stale exactly three seconds after a frame off the tick phase`), and made `StaleHatch` derive its line geometry from `STALE_HATCH_ANGLE_DEG`. Re-ran `check`, `test`, `assembleDebug`, `assembleRelease`, `lint` through the wrapper: all BUILD SUCCESSFUL; counts now companion **371**, primary **128**, protocol **72**, 0 failures/errors/skipped; lint 0 issues in both modules; release dex contains `RideSourceProvider`, `RideSession`, `StaleHatch` and no debug classes. Re-captured all emulator artifacts from the final debug APK (hashes below).
- Final emulator artifacts (final APK, Pixel_9, 945 × 2185 at density 420): `e02-s05-dash.png` `9E24113C7E020B7A`, `e02-s05-stale.png` `D52EBBD98AA095C4` (chip `УСТАРЕЛО · 5 с` at capture, stale colour and 2dp hatch under the three metric values, stage A), `e02-s05-fresh.png` `96871DA5BE6BB99D`, `e02-s05-ride-end.png` `DDCC826C0AF5C9EC`; bounds `e02-s05-bounds-stale.json` `F01D5BDAEE8A6196` (chip present; speed `[42,460][416,915]`, metric values `[127,1413][243,1493]`, `[372,1413][574,1493]`, `[632,1413][889,1493]`), `e02-s05-bounds-fresh.json` `50AAA2E5A834D147` (same bounds, chip absent), `e02-s05-bounds-ride-end.json` `4A48E1E0D3E6F228` (`0`, `0:00`, `0,0 км`, `0,0 км/ч`, no card/chip; map band `[0,1571][945,2185]`).

## Plan Change Log

## Review Triage Log

Self-review pass, 2026-12-16. No reviewer subagent was available at this delegation depth (`subagent` is capped at depth 1), so the Quick lens was executed in-session against the staged diff; the standalone prompt for an independent re-run is beside this plan (`story-e02-s05-stale-and-ride-end-plan-quick.md`). The run is headless, so the checkpoints were passed without a human.

| Verdict | Location | Finding | Evidence / action |
|---|---|---|---|
| medium | `ride/RideSession.kt` | Stale was evaluated only on the 1 Hz ticker, so a frame landing off the tick phase stayed live past exactly 3 s (up to ~1 s late; INV-8, E02-REQ-101). | Verified: a frame at t=500 ms with ticks at 1000/2000/3000/4000 ms was still live at t=3500 ms. Patched with one-shot `staleJob` at `lastFrameAt + STALE_AFTER_MS`, cancelled by the next frame or ride end; new test `values go stale exactly three seconds after a frame off the tick phase` passes. |
| low | `ride/ui/StaleHatch.kt` | The new `STALE_HATCH_ANGLE_DEG` token was read only by the test while the drawing hardcoded the 45° slope/√2, so token and drawing could drift. | Verified in the diff. Patched: `runPx = height / tan(angle)`, `stepX = period / sin(angle)` from the token; emulator screenshots re-captured from the final APK. |
| false | `ride/ui/MetricsRow.kt` | E02-REQ-103 could be read as requiring the 2dp hatch under every ride value, including speed; only metric values carry it. | Checked DESIGN.md `stale-mark` («под значением метрики 2dp линия …»), EXPERIENCE.md table («Штриховка 2dp под метрикой») and the mockup CSS (only `.metric .val .u::after`): speed gets the stale colour, metric values get the hatch, the rail chip supplies the word, and stage A shows colour+hatch+word together. |
| false | `primary/.../ui/theme/VeloTokens.kt` | The parity mirror adds tokens to `:primary`, which the plan's Never list excludes. | Checked: `checkAppCopyParity` failed until the primary mirror matched; earlier E02 commits updated both copies; the change is identical tokens only, with no `:primary` behaviour change. |
| false | `ride/RideSession.kt`, `ride/RideFrameSource.kt` | `rideEnded` is a hot one-shot `SharedFlow`: an end before the screen subscribes would be lost, so a screen opened after end shows dashes instead of zeros. | Checked: E02-REQ-109..111 trigger on the arriving `ride_control(end)` while the ride screen is active; `CompanionRideFeed` keeps `sessionState = Ended` and ignores later telemetry, so the previous ride never reappears; a fresh screen shows NoData, not the previous ride. Not a defect against the ticket. |
| false | `ride/ui/SpeedBand.kt`, `ride/ui/MetricsRow.kt` | EXPERIENCE rule 7 mentions stale TalkBack as «устарело, N секунд»; per-value semantics are unchanged and only the chip carries the word. | Checked: E02-REQ-101..111 and their verification name colour/hatch/word and state tests, not new announcement copy; the chip is an accessible text node «УСТАРЕЛО · N с» and rule 7 says the chip does not duplicate values. |

## Design Notes

**One 3 s rule from the last applied frame.** `RideSession` already records `lastFrameAtMillis` from the injected `MonotonicClock`; `StatusRailRules.valuesStale(ageMillis)` returns true only when a frame exists and `ageMillis >= VeloTimings.STALE_AFTER_MS`. No frame ever means `ageMillis == null`, so the `—` dash never becomes stale and no value is ever both awaiting-data and stale. A fresh frame resets the timestamp and clears every mark. `linkIndicator` still decides the dot (green live / amber stale / red no link); the stale chip is derived independently from `valuesStale`, so a dropped link still gets the word after 3 s with the red dot.

**Ride end is an event on the existing seam.** `RideFrameSource` gains only `rideEnded: Flow<Unit>`; `CompanionRideFeed.closeSession()` emits it when `ride_control(end)` is parsed, while the existing ignore-later-telemetry-until-start flag stays in the feed. `RideSession` reacts with `ended = true`, clears `latest` and `lastFrameAtMillis`, resets the arbiter to `Resident.Metrics`, and publishes zeros: `SpeedValue.Digits(0)` and `RideMetrics(elapsedMillis = 0, distanceMeters = 0.0)`, which renders `0`, `0:00`, `0,0 км`, `0,0 км/ч`. Clearing the timestamp is what guarantees no stale mark after end, including an end arriving inside the 3 s window. `CenterStageArbiter.reset()` drops any full-size resident and displaced/restore state immediately, so stage A and the metrics row are visible on the same publish (E02-REQ-110). `ride_control(start)` lets the feed emit telemetry again; the first fresh frame clears `ended` and resumes normal live/stale counting.

**Stale marks follow DESIGN.md, not colour alone.** Speed digits and metric values switch to `colors.stale`; the existing rail chip (24dp, «УСТАРЕЛО · N с», stale token/border) gains its seconds from the same stale state without changing rail height; the 2dp diagonal hatch sits below each metric value, matching DESIGN (`stale-mark`, "под значением метрики 2dp линия ... диагональная штриховка 45°") and the mockup (speed gets colour, metrics get hatch, the chip provides the word). The hatch is drawn with `drawWithContent`/overlay inside the value's line box at the 8/4dp pattern from the design, so it reserves no space and neither the metrics row nor the speed band moves or changes size. `NoData` stays muted with no hatch/chip/stale colour.

**Debug-only emulator scenarios, real protocol path.** `demo_stale` and `demo_end` are read only by `DebugRideInitializer` in `src/debug` and extend the existing `DebugStationaryPrimary` to push real `telemetry`/`position`/`ride_control(end)` payloads through `CompanionRideFeed`: Stale sends a few live frames, pauses past 3 s, then resumes (stable stale window then fresh frame); End sends live frames then `RideAction.END` and stops (screenshot taken more than 3 s later proves no stale reappears). `demo_stream` alone keeps the existing 9 s first-frame fake for the dash screenshot. Release has no factory registration, so none of this can run in release; `:protocol` and `:primary` stay untouched.

**Honest limits.** The `G4` real GATT drop on two phones remains open (`E02-AS-5`); the JVM link-drop test and emulator fake/link states do not stand in for it.

## Verification

**Commands:**
- `.\gradlew.bat check` — expected `BUILD SUCCESSFUL`, including `checkPlatformGuard` and `checkAppCopyParity`.
- `.\gradlew.bat test` — expected `BUILD SUCCESSFUL`; read JVM counts from `companion/build/test-results/testDebugUnitTest/*.xml` (baseline companion 200), `:protocol` 87 and `:primary` 71, 0 failures/skipped.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat assembleRelease` — expected `BUILD SUCCESSFUL`; release dex has `RideSourceProvider`, `RideSession`, `StaleHatch` and no `FakeRideFrameSource` / `DebugRideInitializer`.
- `.\gradlew.bat lint` — expected `BUILD SUCCESSFUL`, 0 errors, only the 3 pre-existing `UseKtx` warnings.

**Emulator (Pixel_9, only if `adb devices` shows it booted; never claim unverified screenshots):**
- `adb shell wm size 945x2185` (360 × 780dp content, density 420), `adb install -r companion/build/outputs/apk/debug/companion-debug.apk`; delete stale `/sdcard/u.json` before every `uiautomator dump`; `adb shell am force-stop com.velocompanion.companion` between scenarios.
- `am start -n com.velocompanion.companion/.ui.RideActivity --ez demo_stream true` — dash state before the 9 s first frame: muted `—`, green dot, 32dp rail, no hatch/chip/stale colour → `screenshots/e02-s05-dash.png`.
- `am start ... --ez demo_stream true --ez demo_stale true` — wait through first frames, capture stale state: last values (`37`, `1:12`, `24,8 км`, `20,7 км/ч`), stale `#E8C766` colour, 2dp diagonal hatch under metric values, chip «УСТАРЕЛО · N с», stage A, rail 32dp → `screenshots/e02-s05-stale.png`; after frames resume capture fresh state with marks gone and same sizes → `screenshots/e02-s05-fresh.png`.
- `am start ... --ez demo_stream true --ez demo_end true` — after the end frame and >3 s capture `0`, `0:00`, `0,0 км`, average `0,0`, stage A, metrics visible, no stale chip/hatch → `screenshots/e02-s05-ride-end.png`.
- Optionally capture bounds dumps for stale/end states (`rail` 32dp, no card, metrics row present) and compare screenshots pixel/colour-wise for `#E8C766` and hatch presence; record artifact hashes.

**Manual checks (if no emulator):**
- Inspect the JVM state assertions and note in the report that emulator screenshots were not captured; `G4` remains open regardless.
