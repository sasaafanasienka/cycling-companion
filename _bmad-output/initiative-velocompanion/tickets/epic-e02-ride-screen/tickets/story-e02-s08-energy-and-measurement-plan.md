---
title: 'Energy envelope, first frame and the draw journal'
type: feature
ticket: '8'
created: '2026-12-16'
status: built
baseline_revision: '02bf06788b6e7b9efe39e14bd51757fe1b30cdf7'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - docs/journal-format-v1.md
  - AGENTS.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E02-REQ-143, E02-REQ-144, E02-REQ-145, E02-REQ-146, E02-REQ-147, E02-REQ-148, E02-REQ-149, E02-REQ-150, E02-REQ-151, E02-REQ-152. Invariants: INV-7. OKRs: OKR-2, OKR-3, OKR-4.

**Problem:** The ride screen has no energy/measurement contract in code: the session still publishes while the host is stopped (screen off), and the companion journal has no `draw`, `first_draw`, `stage`, `settings` or `overlap` lines, so OKR-2/OKR-4 cannot be read and the 1 Hz/32 ms envelope is unverified.

**Approach:** Instrument the existing frame → state → draw path without changing its rendering: add a ride-event sink from the session/feed into the companion journal, extend the v1 journal format and mirrored format code in both apps additively with the five events, gate publishing on the host screen state, and add pure replay arithmetic for draw p95 latency and the `first_draw.sinceStart` budget.

## Boundaries & Constraints

**Always:** INV-7 — measurement stays local in the app-private journal, no telemetry, analytics, crash reporting or network; no ride-layout timer faster than once per second; no map-band redraw (no state publication) while the screen is off; a frame's new values are drawable in the same apply turn and the apply→draw measurement stays within 32 ms; exactly one `draw` line per applied frame with `sampleAt`, `drawAt`, `latencyMs`; one `first_draw` per session per process with `sinceStart` and an 8000 ms budget test; one `stage` line per speed-stage change carrying the resident kind; `settings` and `overlap` lines; the existing v1 golden line stays byte-identical and the new events are the same in docs and both apps; `:protocol` unchanged; builds only through `gradlew.bat`; commits never include keystores or secrets.

**Never:** analytics/crash upload or any network for measurement; moving the journal into `:protocol` or changing the existing v1 line layout; changing E01 journal semantics beyond these additive companion events; changing E02 2.1–2.7 layout, contrast, degradation, settings persistence, stage rules or draw path; new dependencies; app version bump or version literal; dialogs/overlays/wakelocks; claiming G10, on-air p95 or cold-start first frame (E02-AS-5) verified without two phones; debug classes in release; editing ticket files or running `tickets.py pull`/`mark`.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E02-REQ-143 | Steady ride, virtual clock | Link up, one frame, 10 s of injected time | No timer-driven state change faster than once per 1000 ms; only the 1 Hz ticker advances age | No sub-second periodic layout timer exists |
| E02-REQ-144 | Screen off / fake lifecycle | Host stopped/screen off, frames and ticks pass | No state publication / map redraw while off; latest values appear on resume | Off frames are not drawn or journaled as draws |
| E02-REQ-145 | Frame applied then drawn | Applied at t, display callback at t+16 ms | New speed/metrics are visible after apply; apply→draw ≤32 ms; draw line records the same moment | Draw callback is idempotent with no pending frame |
| E02-REQ-146, E02-REQ-147 | 20 min injected replay | 1200 frames at 1 Hz, `time_sync` offset, one draw per frame | One `draw` line per applied frame with `sampleAt`, `drawAt`, `latencyMs`; replay p95 ≤2000 ms | A frame drawn twice is not journaled twice |
| E02-REQ-148, E02-REQ-149 | First ride value drawn | Session adopted at S, first frame drawn at S+Δ; Δ=8000 and Δ=8001 cases | One `first_draw` line with `sinceStart=Δ` and `latencyMs`; budget helper passes at 8000, fails above | Second draw/draw after cold start does not erase the first mark |
| E02-REQ-150 | Stage change | Full-size resident takes stage, then leaves | One `stage` line `from=A to=B resident=notification`, then `from=B to=A resident=metrics`; no line without a change | No ride journal line without an adopted session |
| E02-REQ-151 | Format extension | Render/parse each new event; existing golden line | Existing golden line unchanged; new golden lines byte-identical in both apps; docs describe event order/keys | Unknown session lines behave as v1 |
| E02-REQ-152 | Energy envelope | Companion sources/manifest; G10 stand | No wake lock API or permission; ride layout uses `FLAG_KEEP_SCREEN_ON`; G10 recorded open | Stand run not claimed as verified |
| Extras | Settings / overlap | Rider changes map tone/contrast/brightness; full-size card placed at 780dp | One `settings` line per changed key/value; one `overlap` line with `cardBottom`, `navTop`, `ratio` ≤0.27 | No session: ride events not written |
| INV-7 | Privacy | Ride with notification and telemetry | No notification text, contact, coordinate or key in journal; no upload/network code added | Journal failure never breaks the ride |

</frozen-after-approval>

## Code Map

- `docs/journal-format-v1.md` — section 2.1 event table + lifecycle notes + OKR-2/first_draw replay arithmetic; existing golden literal untouched.
- `companion/src/main/kotlin/com/velocompanion/companion/journal/JournalFormat.kt` — add `DRAW`, `FIRST_DRAW`, `STAGE`, `SETTINGS`, `OVERLAP` to `JournalEvent`; exact mirror in `primary/src/main/kotlin/com/velocompanion/primary/journal/JournalFormat.kt`.
- `companion/.../journal/CompanionJournal.kt` — add `onDraw(sampledAtPrimary, drawAtCompanion)` (writes `first_draw` once per session then `draw`), `onStage(from,to,resident)`, `onSettings(key,value)`, `onOverlap(cardBottom,navTop,bandHeight)`; reuse `currentSessionId`, `sessionOpenedMono`, `lastOffsetMillis`, `sessionId` rules; skip when no ride session is open.
- `companion/.../journal/JournalMeasure.kt` — add `Okr2Result`/`FirstDrawBudgetResult` + `okr2`/`firstDrawBudget` and expose them on `JournalMeasurement`; nearest-rank p95; 2000 ms and 8000 ms constants; existing OKR-1/OKR-4 untouched.
- `companion/.../ride/RideEventSink.kt` — new pure interface (`onDraw`, `onStage`, `onSettings`, `onOverlap`) + no-op `None` and the `DRAW_IN_STEP_MS = 32` constant.
- `companion/.../ride/RideFrameSource.kt` — default `val eventSink: RideEventSink get() = RideEventSink.None` so fakes stay source-compatible.
- `companion/.../ride/CompanionRideFeed.kt` — override `eventSink` forwarding to the attached `CompanionJournal`; no metric computation.
- `companion/.../ride/RideSession.kt` — inject `events = frames.eventSink`; pending draw queue + `onDrawn()`; `setScreenOn(on)` + publish gate; stage-change, settings-change and overlap journaling; no changes to stage/threshold math.
- `companion/.../ride/ui/RideScreen.kt` — add optional `onDrawn`/`onOverlap` callbacks, a `SideEffect` after composition reports each applied state once, pass card placement from the slot; geometry constants unchanged.
- `companion/.../ride/ui/CenterStageSlot.kt` — add optional `onCardPlaced(topDp, heightDp, riseDp)` from `ClampedCard` after measure; no layout change.
- `companion/.../app/RideGraph.kt` and `companion/.../ui/RideActivity.kt` — wire `onDrawn`/`onOverlap` and `onResume`/`onPause` screen state; no permission or window changes.
- `companion/src/debug/.../app/DebugRideInitializer.kt` and `DebugRideJournal.kt` — emulator scenario attaches a debug journal and emits a `ride_session` + `time_sync` so the running app writes the same lines; absent from release.
- Tests: new `companion/src/test/.../ride/RideMeasurementTest.kt`; extend `journal/JournalMeasureTest.kt`, both `journal/JournalGoldenLineTest.kt`; cover every matrix row with injected clocks/fake lifecycle.
- Do not change: `:protocol`, `build-logic`, dependency catalog, version files, manifests/permissions, E02 2.1–2.7 behavior, existing golden line, `JournalMeasure` OKR-1/OKR-4 results.

## Tasks & Acceptance

**Execution:**
- [x] `docs/journal-format-v1.md` — document the five additive events, metric order/meaning, ride-scoped rule, OKR-2/first_draw arithmetic.
- [x] Both `journal/JournalFormat.kt` — add the five event names; add matching new-event golden tests in both `JournalGoldenLineTest.kt` while keeping the existing literal intact.
- [x] `journal/CompanionJournal.kt`, `journal/JournalMeasure.kt` — implement the event writers and replay helpers.
- [x] `ride/RideEventSink.kt`, `ride/RideFrameSource.kt`, `ride/CompanionRideFeed.kt`, `ride/RideSession.kt` — wire draw/apply, screen-off gate, stage/settings/overlap events.
- [x] `ride/ui/RideScreen.kt`, `ride/ui/CenterStageSlot.kt`, `app/RideGraph.kt`, `ui/RideActivity.kt` — complete the draw and overlap hooks in the running app.
- [x] Debug wiring for emulator evidence; JVM tests for E02-REQ-143..152 and extras; replay 20-minute fixture.
- [x] Verify via `gradlew.bat`: `check`, `test`, `lint`, `assembleDebug`, `assembleRelease`, clean-checkout build if required; emulator journal inspection if an emulator is available; record stand items open.

**Acceptance Criteria:**
- E02-REQ-143: No ride-layout timer shall be scheduled more often than once per second.
- E02-REQ-144: WHILE the screen is off, the companion shall not redraw the map band.
- E02-REQ-145: WHEN a telemetry frame is applied, the companion shall draw the new values within 32ms.
- E02-REQ-146: WHEN a telemetry frame is applied, the companion shall journal one `draw` line with the sample and draw timestamps.
- E02-REQ-147: The companion shall keep the p95 sample-to-draw latency at 2000 ms or lower.
- E02-REQ-148: WHEN the ride screen draws its first ride value, the companion shall journal `first_draw` with `sinceStart`.
- E02-REQ-149: The companion shall keep `first_draw.sinceStart` at 8 s or lower.
- E02-REQ-150: WHEN the speed stage changes, the companion shall journal the change with the resident kind.
- E02-REQ-151: The companion shall extend the session journal format with the draw, stage and settings events and keep the golden-line test green.
- E02-REQ-152: The companion shall hold the ride layout through the G10 discharge run without a wakelock.

## Implementation Notes

- 2026-12-16 — headless build at delegation depth 1: no subagent capability was available, so the full route was implemented directly from this plan and checkpoints were passed without a human (as in s04–s07). The Quick review lens ran in-session and its standalone prompt is beside this plan (`story-e02-s08-energy-and-measurement-plan-quick.md`).
- Journal format: `docs/journal-format-v1.md` gains `first_draw`, `draw`, `stage`, `settings`, `overlap` rows, the ride-scoped rule and OKR-2/first-draw arithmetic; both `JournalFormat.kt` files gain the same five `JournalEvent` values; both `JournalGoldenLineTest.kt` files keep the original golden literal and assert new golden lines/parse round-trip. `CompanionJournal` gained `onDraw` (converts primary `sampledAt` with the latest completed `time_sync` offset, writes `first_draw` once per session before the first `draw`), `onStage`, `onSettings`, `onOverlap` (four-decimal floor ratio); all return without a line when no ride session is adopted. `JournalMeasure` gained `okr2` and `firstDrawBudget` with nearest-rank p95 and the 2000/8000 ms limits.
- Ride measurement path: `RideEventSink` is the pure seam (`onDraw`, `onStage`, `onSettings`, `onOverlap`, no-op `None`, `DRAW_IN_STEP_MS = 32`); `RideFrameSource.eventSink` defaults to `None`; `CompanionRideFeed` forwards to its attached journal. `RideSession` keeps one pending entry per applied frame, flushes exactly once per frame from `onDrawn()`, publishes no state while `screenOn` is false (`setScreenOn`), journals one `stage` line per published stage change with the visible resident id, one `settings` line per real changed key/value (`mapTone`, `highContrast`, `brightness`), and deduped resting `overlap` geometry. `RideActivity` forwards `onResume`/`onPause`; `RideScreen` reports an applied state after composition via `SideEffect` and reports resting card geometry from `CenterStageSlot`; `RideGraph` exposes the hooks. `DebugRideInitializer`/`DebugRideJournal` (debug only) attach the local journal and announce a debug `ride_session`/`time_sync` so the emulator scenario writes real journal lines; release dex contains none of the debug classes.
- Final verification (wrapper only):
  - `.\gradlew.bat check` — **BUILD SUCCESSFUL** (`checkProtocolPurity`, `checkPlatformGuard`, `checkAppCopyParity` included).
  - `.\gradlew.bat test` — **BUILD SUCCESSFUL**; test-result XML: companion **481** tests, primary **180**, protocol **83**; 0 failures, 0 errors, 0 skipped.
  - `.\gradlew.bat lint` — **BUILD SUCCESSFUL**; `lint-results-debug.sarif` ruleIds = 0 in both apps.
  - `.\gradlew.bat assembleDebug` and `.\gradlew.bat assembleRelease` — **BUILD SUCCESSFUL** (`companion-debug.apk` 12,504,958 bytes; `companion-release-unsigned.apk` 8,672,757 bytes). Release dex contains `RideSession`, `RideEventSink`, `CompanionJournal`, `JournalMeasure`; absent: `DebugRideJournal`, `DebugRideInitializer`, `FakeRideFrameSource`.
- Emulator evidence (Pixel_9, `wm size 945x2185`, density 420 = 360×780dp; final debug APK; commands `adb install -r ...`, `adb shell pm clear ...`, launch `com.velocompanion.companion/.ui.RideActivity --ez demo_stream true --ez stationary true --ez demo_card true --ez long_card true`): the app-private `files/journal/journal-v1-000001.log` contained `first_frame`, `first_draw` with `sinceStart=678`, `draw` lines with `sampleAt`/`drawAt`/`latencyMs` (e.g. `draw|sampleAt=910160|drawAt=910197|latencyMs=37`), `stage|from=A|to=B|resident=notification`, `overlap|cardBottom=608|navTop=546|ratio=0.2649`, and after UI taps `settings|key=mapTone|value=light`, `settings|key=highContrast|value=on`, `settings|key=brightness|value=30`. After power-off, draw-line count stayed 59 across 4 s of screen-off frames, then resumed to 64 after wake/unlock. This is an emulator debug scenario, not a two-phone stand sample.
- Open keep for reviewer: `RideScreen` now reports via `SideEffect` (post-composition) instead of `drawWithContent`; every applied state that reaches composition yields one draw line even when the only changed value is hidden. `G10` discharge run, OKR-2 p95 on air and cold-start first frame remain **OPEN** (`E02-AS-5`); no wakelock claim beyond the existing source/manifest scan (`EnergyEnvelopeManifestTest`) and `FLAG_KEEP_SCREEN_ON` wiring.

## Plan Change Log

## Review Triage Log

In-session Quick-lens pass, 2026-12-16 (no reviewer subagent was available at delegation depth 1; standalone prompt beside this plan). Findings verified against the diff and emulator artifacts:

| Verdict | Location | Finding | Evidence / action |
|---|---|---|---|
| medium | `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt` | A frame whose only changed value was hidden (stationary ride with a full-size card hiding the metrics) was applied to state but Compose skipped the draw pass, so no `draw` line was written until a later redraw; E02-REQ-146 requires one `draw` line per applied frame. | Verified on the emulator: the 8 s stationary+card scenario wrote only 2 `draw` lines while frames arrived every second. Patched `RideScreen` to report the applied state from `SideEffect` after composition instead of only `drawWithContent`; the same emulator scenario now writes consecutive `draw` lines every second, and all wrapper checks/tests/lint/builds are green. |

## Design Notes

**Draw timing.** `draw` is written from the `SideEffect` that runs after each applied state reaches composition (so a frame whose only changed value is hidden still gets its line); the line's `mono` and `drawAt` are the companion monotonic time at that callback. `sampleAt` is the primary frame's `sampledAtMillis` converted to the companion clock with the latest completed `time_sync` offset (`sampleAt = sampledAtMillis - offset`); `latencyMs = drawAt - sampleAt` with non-negative clamping. Before any `time_sync`, offset 0 is used and documented. One pending entry is kept per applied frame; the next draw flushes each entry once, so a frame drawn twice never produces a second line. `first_draw` is the first such flush of a session and precedes its `draw` line; `sinceStart = drawAt - sessionOpenedMono`.

**Screen off.** `RideActivity` forwards `onResume`/`onPause` to `RideSession.setScreenOn`; while off, `publish()` is a no-op, pending draw entries are dropped, and on resume the latest frame is published and queued once. No state emission means no map recomposition/redraw. Settings/stage/overlap events are journaled only when the resulting state is published (or a rider setting changed) and only under an adopted session id.

**Stage / settings / overlap.** `stage` is emitted once whenever the published `SpeedStage` changes, with `from`, `to` and the visible resident's `id`; initial A is not a change. Settings keys are `mapTone` (`dark`/`light`), `highContrast` (`on`/`off`) and `brightness` (integer percent), emitted only on a real change. `overlap` is reported from the resting card layout (`riseDp == 0`) in content dp: `navTop` is the map-band top, `cardBottom` the measured card bottom, `ratio` is `floor(overlap / bandHeight * 10000)/10000` written as a 4-decimal token; repeated identical placements are deduped.

## Verification

**Commands:**
- `.\gradlew.bat check` — expected `BUILD SUCCESSFUL`, including `checkPlatformGuard`, `checkAppCopyParity`, `checkProtocolPurity`.
- `.\gradlew.bat test` — expected `BUILD SUCCESSFUL`; read test-result XML for counts and 0 failures/errors/skipped.
- `.\gradlew.bat lint` — expected `BUILD SUCCESSFUL`, no new issues.
- `.\gradlew.bat assembleDebug` and `.\gradlew.bat assembleRelease` — expected `BUILD SUCCESSFUL`; release dex has no debug classes.
- Clean-checkout build if the workflow requires it and the environment permits.
- Emulator only if `adb devices` shows one (or an AVD can be started): launch `RideActivity` with the debug scenario, pull `/data/data/com.velocompanion.companion/files/journal/journal-v1-000001.log` via `run-as`, confirm `first_draw`, `draw`, `stage`, `settings`, `overlap` lines from the running app; record hashes/commands. If no emulator is available, record that honestly.

**Manual checks / open items:**
- JVM replay of 20-minute injected frames proves 1200 `draw` lines, p95 ≤2000 ms, first_draw ≤8000 ms in fixture; it is not the two-phone stand sample.
- `G10` discharge run, OKR-2 p95 on air and cold-start first frame remain OPEN (`E02-AS-5`); no wakelock claim beyond source/manifest checks.
