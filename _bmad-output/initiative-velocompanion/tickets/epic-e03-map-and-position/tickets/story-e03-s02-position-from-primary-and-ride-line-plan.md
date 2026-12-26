---
title: 'Position from primary moves the map and draws the ride line'
type: feature
ticket: '2'
created: '2026-12-26'
status: in-review
baseline_revision: 'e5f09e7e04010243caf8d580baafc4ac01396c6d'
route: full
route_source: pinned
risk: high
review: none
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
  - _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - docs/journal-format-v1.md
  - AGENTS.md
  - protocol/SCHEMA-v2.md
  - protocol/src/main/kotlin/com/velocompanion/protocol/payload/PositionPayload.kt
  - primary/src/main/kotlin/com/velocompanion/primary/location/PositionSource.kt
  - primary/src/main/kotlin/com/velocompanion/primary/session/RideMetricsEngine.kt
  - primary/src/main/kotlin/com/velocompanion/primary/session/RideStreamer.kt
  - primary/src/test/kotlin/com/velocompanion/primary/session/RideMetricsEngineTest.kt
  - primary/src/test/kotlin/com/velocompanion/primary/session/RideStreamerTest.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideFrameSource.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/MapBandRule.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt
  - companion/src/main/kotlin/com/velocompanion/companion/ride/RideSourceProvider.kt
  - companion/src/main/kotlin/com/velocompanion/companion/journal/JournalFormat.kt
  - companion/src/main/kotlin/com/velocompanion/companion/journal/JournalMeasure.kt
  - companion/src/main/kotlin/com/velocompanion/companion/journal/CompanionJournal.kt
  - companion/src/test/kotlin/com/velocompanion/companion/ride/CompanionRideFeedTest.kt
  - companion/src/test/kotlin/com/velocompanion/companion/ride/RideSessionTest.kt
  - companion/src/test/kotlin/com/velocompanion/companion/ride/RideMeasurementTest.kt
  - scripts/journal-okr.ps1
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E03-REQ-57, E03-REQ-58, E03-REQ-59, E03-REQ-60, E03-REQ-61, E03-REQ-62, E03-REQ-63, E03-REQ-64, E03-REQ-65, E03-REQ-66, E03-REQ-67, E03-REQ-68, E03-REQ-69, E03-REQ-70, E03-REQ-71, E03-REQ-72, E03-REQ-73, E03-REQ-74, E03-REQ-75, E03-REQ-76, E03-REQ-77; INV-7, INV-9, INV-13, INV-15, INV-19; OKR-2

**Problem:** The map band is installed but position is still ignored: `position` frames never move a puck or camera, there is no in-memory ride line or `gapBefore` dash, and the journal cannot measure OKR-2 from position.

**Approach:** Consume only the primary's `position` frame through the existing ride feed/session seam into a pure in-memory position tracker (latest puck, solid line segments, dashed `gapBefore` segments), render the line as MapLibre GeoJSON layers and the 18dp/3dp-ring puck in the reserved zone, center the camera on the puck with no user action, and add the additive ride-scoped `position_draw` journal event (`sampleAt`/`drawAt`/`latencyMs`, no coordinates) plus OKR-2 measurement from `draw` and `position_draw`.

## Boundaries & Constraints

**Always:** Position only from a primary `position` frame while the BLE link is up and the session is open; never own fix/ownFix=1 (S3). Puck stays in the reserved 56dp/62% zone; camera centers on the puck; card never covers puck or attribution; last puck/line/frame stay when frames stop, network is no-map, or BLE drops; link drop appends no line points and never becomes no-map. Line is session-scoped, memory only, 2dp in the map tone's route colour, dashed `gapBefore` from the previous point, no backfill, cleared on ride end while the map stays. No speed/distance/time/average from position (telemetry only). `position_draw` is additive journal v1, ride-scoped like `draw`, never `session=none`, timestamp-only with latest `time_sync` offset and no coordinates; existing lines/golden lines/ring/export stay byte-identical. OKR-2 arithmetic p95 ≤ 2000 ms is proven on JVM only; no stand claim.

**Never:** Change `:protocol`/`SCHEMA-v2.md` or frame types/fields/lengths/versions (20-byte 1 Hz `position`, read `ownFix`/`gapBefore` only); change `:primary` (`PositionSource`, `RideMetricsEngine`, `RideStreamer`), metric row/speed stages/center-stage residents/E02 overlap clamp/map band height/fade, E06 network state, E01/E02/E04/E05/E06 closed artifacts, `stand-checks.md`, version/`VeloBuild.kt`/tags/release, telemetry/analytics/secrets/non-public APIs, backlog bug 2, `tickets.toml`, story/epic files/statuses. No Room/GPX/file/history for the line. No own fix or ownFix→metrics path. Do not claim HITL (G8/G9/AS-6/OKR-2 air/G10/F-2).

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E03-REQ-57,58,59,60 | Link up; accepted primary position frame | `position` frame with lat/lon/sampledAt; link `hasLink=true` | Tracker accepts newest non-ownFix sample; puck point set; camera plan targets it; puck overlay in reserved zone; map centers without user action | Non-position source/ownFix/older sample ignored |
| E03-REQ-61 | Card occupies center stage | Long notification card over map | Band/card geometry untouched; puck and attribution remain outside card clamp | No new overlay/chrome |
| E03-REQ-62,63 | No new frame; no-map state (network down/key/quota/tile unavailable) | Last known puck held; placeholder shown | Stranded puck/line retained; placeholder draws over map; puck overlay stays at its last known reserved-zone spot | No clear/reset on frame starvation or network loss |
| E03-REQ-64,65,66 | Position series; `gapBefore=1`; >300 m jump; duplicate/out-of-order | 2dp route colour of selected tone; solid segment for normal steps; dashed segment prev→new on gap; no invented intermediate points | First sample only sets puck (no zero-length line); duplicate/older sampledAt ignored; line stays in memory only | `ownFix=1` ignored; no backfill/DB/GPX |
| E03-REQ-67 | `ride_control(end)` | Session ends | Ride line cleared, map/puck retained; late positions ignored until a new ride | `onRideEnded` clears pending position draws |
| E03-REQ-68,69,70 | BLE link drops | `hasLink=false` | Last puck/line rendered state kept; availability unchanged (never no-map); position frames ignored and no new line points/pending draws | Frames after `onLinkDown` dropped in feed/session |
| E03-REQ-71 | Position frames beside/without telemetry | Position only | Speed/distance/elapsed/average state unchanged; no speed/accuracy field read from position | No metric derivation path |
| E03-REQ-72..77 | Accepted position drawn; session adopted; time_sync offset; draw vs position_draw | One `position_draw` line per drawn accepted frame with `sampleAt` = primary sampledAt − latest offset, `drawAt`, non-negative `latencyMs`; no coordinates; ride-scoped; no line without adopted id/`session=none`; p95 nearest rank ≤2000 ms | Existing golden lines unchanged; screen-off frames not journaled, latest once on resume | Journal never carries lat/lon or speed; no session id → no line |

</frozen-after-approval>

## Code Map

- `companion/.../journal/JournalFormat.kt` — added `JournalEvent.POSITION_DRAW("position_draw")`; enum wire only; existing `render/parse` unchanged.
- `companion/.../journal/CompanionJournal.kt` — added `onPositionDraw(sampledAtMillis, drawAtMillis)` mirroring `onDraw`: returns without `currentSessionId`; offset `lastOffsetMillis ?: 0`; `sampleAt=(sampledAt-offset).coerceAtLeast(0)`, `latency=(drawAt-sampleAt).coerceAtLeast(0)`; metrics `sampleAt`, `drawAt`, `latencyMs`, line mono `drawAt`; never `first_draw`.
- `companion/.../journal/JournalMeasure.kt` — `okr2` takes companion `draw` + `position_draw` `latencyMs` (nearest rank, 2000 ms limit); added `positionDraw: Okr2Result` computed from `position_draw` only, defaulted on `JournalMeasurement` so existing fixtures/tests stay valid.
- `companion/.../ride/RidePosition.kt` (new) — pure `MapPoint(latitudeE7, longitudeE7)`, `PositionFrame`, `RideLineSegment(points, dashed)`, `RideMapPosition(puck, line)`, `RidePositionTracker.accept/clearLine`, `MapPositionRule.plan(position, tone)` (camera target, solid/gap lines, `MapStyles.forTone(tone)` route/puck/ring colours, `RIDE_ZOOM`), `MapPositionRule.cameraTopPaddingPx` (62% zone-centre padding), 2dp/18dp/3dp tokens and `GAP_DASH_LENGTH_METERS = 2.0`.
- `companion/.../ride/RideFrameSource.kt` — added `val positions: Flow<PositionFrame>` default `emptyFlow()`; `CompanionRideFeed` emits decoded position fields only (no speed/accuracy/fixQuality).
- `companion/.../ride/CompanionRideFeed.kt` — `onPosition(payload)` guard `ended || !_link.value.hasLink`; emits `PositionFrame(latitudeE7, longitudeE7, sampledAtMillis, gapBefore, ownFix)`; `eventSink.onPositionDraw` forwards timestamps only; no telemetry/metric update; position payload never reaches journal.
- `companion/.../ride/RideEventSink.kt` — added default `onPositionDraw(frame: PositionFrame, drawAtMillis: Long) = Unit`; no-op in `None`.
- `companion/.../ride/RideSession.kt` — collects `frames.positions`; accepts only `hasLink`, not ended, `tracker.accept(frame)`; tracks serial/latest; queues `PendingPositionDraw` while screen on; drains in `onDrawn()` with `events.onPositionDraw(frame, now)`; clears pending/latest and `tracker.clearLine()` in `onRideEnded`; keeps puck; publishes `mapPosition`; never touches speed/metrics/stale.
- `companion/.../ride/RideUiState.kt` — added `mapPosition: RideMapPosition = RideMapPosition()` (MapBandState/E02 fields untouched).
- `companion/.../ride/ui/MapBandSlot.kt` — optional `puck: MapPoint? = null`; inside existing 112dp `map-puck-zone` Box draws 18dp puck with 3dp ring using tone `puck`/`background` tokens (test tag `map-puck`); drawn above placeholder/map/fade so no-map keeps it; placeholder/fade/attribution/zones unchanged.
- `companion/.../ride/ui/RideScreen.kt` — passes `state.mapPosition.puck` into `MapBandSlot`; no layout changes.
- `companion/.../map/MapPositionGeoJson.kt` (new) — pure GeoJSON builders: solid MultiLineStrings and `dashes()` splitting a `gapBefore` segment into 2 m/2 m dash pieces (presentation only; the state still holds only the two accepted endpoints); no URL/network/DB.
- `companion/.../map/MapPositionLayers.kt` (new) — MapLibre source/layer setup/update (solid + gap `LineLayer`, 2dp route colour, round cap/join; gap geometry is pre-dashed by `MapPositionGeoJson.gap`), camera `moveCamera(newLatLngZoom(puck, RIDE_ZOOM))`, top padding `cameraTopPaddingPx(height)` so the target sits at 62%; colour updates on tone without recreating `MapView`.
- `companion/.../map/MapScreen.kt` — added required `position: RideMapPosition`, `tone: MapTone`; remembers `MapPositionRule.plan`; tracks `mapHeightPx` via `onSizeChanged`/`mutableIntStateOf`; applies plan on style load and on plan/height change; captures `styleRef` in both `setStyle` callbacks; existing S1 availability/frame-policy/lifecycle untouched.
- `companion/.../ui/RideActivity.kt` — passes `state.mapPosition` and `state.mapTone` to `MapScreen`; debug-only extra `demo_position` plumbing (release default false); layout/args intact.
- `companion/src/debug/.../DebugRideInitializer.kt` — debug scenario `Position`: deterministic 4-point Minsk route (P0..P2 solid, P3 `gapBefore` ~20 m, then holds the last puck) + telemetry; existing scenarios keep moving to a valid on-land coordinate (Minsk) so the camera renders a map; `demo_position` branches; debug only.
- `companion/src/main/.../ride/RideSourceProvider.kt` — debug-only `demoPosition` option default false.
- `docs/journal-format-v1.md` — added `position_draw` row/paragraph, ride-scope note, OKR-2 arithmetic from `draw` and `position_draw`, script procedure mention; existing text/lines unchanged.
- `scripts/journal-okr.ps1` — prints OKR-2 combined p95 (draw + position_draw) and position_draw-only p95 with nearest rank/limit 2000 and PASS/FAIL; OKR-1/OKR-4 arithmetic unchanged.
- `scripts/fixtures/journal-okr2-*.txt` (new) — synthetic OKR-2 fixtures (not a stand sample).
- Tests (new/updated): `ride/RidePositionTest.kt`, `ride/PositionRideTest.kt`, `ride/PositionJournalRideTest.kt`, `ride/PositionSourceAuditTest.kt`, `map/MapPositionGeoJsonTest.kt`, `journal/JournalGoldenLineTest.kt`, `journal/JournalMeasureTest.kt`, `journal/CompanionJournalTest.kt`, `ride/CompanionRideFeedTest.kt`.
- Evidence: `_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/evidence/2026-12-26-s02/` (S1's `2026-12-26/` untouched).

## Tasks & Acceptance

**Execution:**
- [x] `docs/journal-format-v1.md` + `companion/.../journal/JournalFormat.kt`, `CompanionJournal.kt`, `JournalMeasure.kt` — add `position_draw`, ride-scoped offset timestamps, OKR-2 combined/position p95.
- [x] `companion/.../ride/RidePosition.kt`, `RideFrameSource.kt`, `CompanionRideFeed.kt`, `RideEventSink.kt`, `RideSession.kt`, `RideUiState.kt` — pure tracker + feed/session flow, link/drop/end/screen-on rules, no metrics.
- [x] `companion/.../map/MapPositionGeoJson.kt`, `MapPositionLayers.kt`, `MapScreen.kt`, `ride/ui/MapBandSlot.kt`, `RideScreen.kt`, `RideActivity.kt`, debug initializer/provider — render puck + line + camera, gap dash, tone colours, debug `demo_position`.
- [x] New/updated tests — pure tracker/plan/gap/duplicate/ownFix/large-jump, fake/loopback feed + session (puck/camera/line/drop/end/screen), journal golden/privacy/scope/offset/OKR-2, geoJSON, no-metrics/no-persistence source checks.
- [x] `scripts/journal-okr.ps1` + synthetic fixtures — add OKR-2 output and verify arithmetic against fixtures.
- [x] Run JVM tests, `assembleDebug`, `lint`, `check`; run emulator Pixel_9 debug `-Pvelo.mapAbi=x86_64` for puck/line/attribution under long card and no-map puck; record actual commands/results/evidence.
- [x] Plan status/tasks/notes/verification, evidence summary, commit/push branch, open PR (no merge/release/story-status edits), verify clean tree.

**Acceptance Criteria:**
- E03-REQ-57: WHILE BLE link is up, position shall be accepted only from the primary's `position` frame; a frame with `ownFix=1` is not drawn here.
- E03-REQ-58,59,60: WHEN an accepted position frame arrives, the puck point updates, the map camera targets it without user action, and the puck is drawn inside the reserved zone.
- E03-REQ-61: WHILE a card occupies the center stage, puck and attribution remain visible and E02 geometry/overlap unchanged.
- E03-REQ-62,63: WHILE no new position arrives or no-map is shown, the last known puck (and line) are kept; placeholder covers only the map, not the puck.
- E03-REQ-64,65: The ride line is built from accepted position samples in memory only, 2dp wide in the selected tone's route colour; first sample makes no line segment; no backfill/history/file.
- E03-REQ-66: WHEN a frame has `gapBefore=1`, a dashed segment is drawn from the previous point to the new point; later points continue a solid segment.
- E03-REQ-67: WHEN the ride ends, the ride line is cleared and the map/puck remains; no late append.
- E03-REQ-68,69,70: IF BLE drops, the last rendered puck/line remains, availability does not become no-map, and no position points or pending draws are appended while down.
- E03-REQ-71: Position frames never change speed/distance/time/average; values remain telemetry-only and no position-to-metric path exists.
- E03-REQ-72,73,74,75,76: WHEN an accepted position is drawn with an adopted session, exactly one additive `position_draw` line (sampleAt/drawAt/latencyMs, latest offset, no coordinates) is written; no line without an adopted id or with `session=none`; existing lines/golden lines/export byte-identical.
- E03-REQ-77: JVM nearest-rank p95 of position/draw latency stays ≤ 2000 ms on injected fixtures and script arithmetic matches; stand OKR-2 remains open S4.
- High-risk check: gap >300 m, duplicate and out-of-order frames — no duplicate line point, no invented intermediate points, no metric change; golden line re-checked after additive event.

## Implementation Notes

- 2026-12-26 — Headless delegated build (depth 1, no human checkpoint, no reviewer subagents: `workflow.route=full`, `workflow.review=none`; plan approved by delegation). Branch `feat/e03-s02-position-from-primary-and-ride-line`; baseline `e5f09e7e04010243caf8d580baafc4ac01396c6d`. Only companion position/map/journal/debug/test code, `docs/journal-format-v1.md`, `scripts/journal-okr.ps1`, new fixtures and the new evidence folder changed. `:protocol`, `SCHEMA-v2.md`, `:primary`, versions/`VeloBuild.kt`, `stand-checks.md`, closed E01/E02/E04/E05/E06 artifacts, `tickets.toml` and story/epic statuses untouched. No release/tag.
- Position seam: `CompanionRideFeed` converts accepted `position` payloads to `PositionFrame(latE7, lonE7, sampledAt, gapBefore, ownFix)` only while link is up and ride not ended; speed/accuracy/fixQuality are never forwarded. `RideSession` gates on `frames.link.value.hasLink` + not ended, feeds `RidePositionTracker` (rejects ownFix and `sampledAt <= last`; first sample only sets puck; normal samples extend a solid segment; `gapBefore` starts a dashed segment from previous point; large jumps add only the two endpoints; no backfill), and never touches speed/distance/elapsed/average/stale. Screen-off frames are not published/journaled; resume draws the latest once. Ride end clears line/continuity/pending draws but keeps the last puck/map. Link drop keeps state and rejects points; availability is unchanged (link state is not an availability input).
- Rendering: `RideUiState.mapPosition` feeds `MapPositionRule.plan` -> solid/dashed line lists + camera target + tone route/puck/ring colours. `MapScreen` sets up two GeoJSON `LineLayer`s (2dp round cap/join), moves camera to the puck with `moveCamera`, and applies top padding `(0.62 - 0.5) * 2 * height` so the target sits at the reserved-zone centre (62%); `mapHeightPx` is observed with `onSizeChanged` so padding applies once layout is known. The puck itself is a Compose Canvas (18dp, 3dp ring) inside the existing `map-puck-zone` Box, drawn above the map/placeholder/fade, so it is visible under the long card and in no-map and its bounds are exposed by `uiautomator`.
- Gap rendering: MapLibre's `line-dasharray` paint property did not render any pixels on the emulator's OpenGL/SwiftShader renderer (tried direct `Float[]` and Expression literal, round and butt caps; readback showed the expected values but the gap layer was invisible and the frame appeared frozen at the prior camera). The gap layer therefore draws **geometry dashes**: `MapPositionGeoJson.dashes` splits each two-endpoint gap segment into 2m dash / 2m gap pieces; the in-memory line still has only the accepted endpoints (no backfilled/invented positions). `MapPositionGeoJson.solid` and `gap` emit deterministic `[lon,lat]` MultiLineStrings; empty/single-point inputs produce an empty FeatureCollection.
- Journal: `position_draw` is additive v1 (`sampleAt`, `drawAt`, `latencyMs`, same layout as `draw`), written by `CompanionJournal.onPositionDraw` only with an adopted id, using the latest `time_sync` offset and never `first_draw` or `session=none`; lat/lon/speed/accuracy/ownFix/gapBefore cannot enter it. OKR-2 `JournalMeasure.okr2` now takes companion `draw` and `position_draw` latencies (nearest rank, 2000 ms limit); `JournalMeasurement.positionDraw` / `JournalMeasure.positionDraw` is the position-only subset. `scripts/journal-okr.ps1` prints both; docs updated (`position_draw` row/paragraph, ride-scope list, OKR-2, procedure). Existing golden line unchanged.
- Debug/evidence: `demo_position` adds a debug-only 4-point Minsk route in the debug primary (P0–P2 solid, P3 `gapBefore` ~20 m, then holds the last puck so the emulator can capture a stable card frame); existing debug scenarios use the same on-land base coordinate. Evidence `.../evidence/2026-12-26-s02/`: `summary.md`, `e03-s02-jvm-results.txt`, `e03-s02-card-line-puck-attribution.png`, `e03-s02-no-map-puck.png`/`.xml`, `e03-s02-puck-bounds.xml`, `e03-s02-journal-position-draw.txt`, `e03-s02-script-okr2-fixture-output.txt`.
- Open/HITL not claimed: G8/G9 two-phone, AS-6 hardware fps/power, OKR-2 p95 on the air/stand, G10/OKR-3, F-2 vendor-ROM spike, F-1 provider and Q-5 stay open (S4/S5/S6/product owner). JVM and emulator close only the local story contract.

## Plan Change Log

- 2026-12-26 — Gap rendering changed from a `line-dasharray` paint property in `MapPositionLayers` to geometry dash pieces in `MapPositionGeoJson.dashes` (2 m dash / 2 m gap): the emulator's MapLibre OpenGL renderer produced no visible pixels for the dash-painted gap layer (both direct `Float[]` and Expression literal, round/butt cap; layer readback had the values). The frozen intent (E03-REQ-64..66) is unchanged; the line still holds only accepted endpoints and dashes are presentation.
- 2026-12-26 — Debug `demo_position` route shortened to four points and made to hold after the gap point (~20 m) so the stable emulator frame can show the solid line + dashed gap + puck + attribution under the long card; debug-only, not product behavior.
- 2026-12-26 — OKR-2 gained the position-only `positionDraw` result alongside the combined `okr2` result; script prints both; synthetic fixtures added under `scripts/fixtures/`.
- 2026-12-26 — `MapScreen` now takes required `position`/`tone` and observes `mapHeightPx` via `onSizeChanged`/`mutableIntStateOf` so the 62% camera padding is applied after layout (Compose lint `ModifierParameter`/`AutoboxingStateCreation` clean; companion lint 0).

## Review Triage Log

Self-review only (no reviewer subagents at delegation depth 1; `workflow.review=none`, `lenses_ran: []`): read the diff and ran every verification command. Verdict counts after fixes: high 0, medium 2, low 2, false 1, maybe-false 0.

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| MapLibre `line-dasharray` paint hid the gap layer on the emulator OpenGL renderer (gap line invisible; camera frame appeared frozen at the prior point); direct and Expression forms both failed. | medium | patch | Switched the gap layer to geometry dashes in `MapPositionGeoJson.dashes` (2 m/2 m) with no dash paint; emulator screenshot shows solid + dashed gap + puck + attribution under the long card; pure tests cover `dashes`. |
| Camera padding was applied with `mapView.height` read inside the plan effect, which could be 0 on first style load; `MapScreen` also introduced two Compose lint issues. | medium | patch | `onSizeChanged` + `mutableIntStateOf(0)` feed `mapHeightPx` into the effect; made `position`/`tone` required so `modifier` is the first optional parameter; companion lint 0. |
| `PositionSourceAuditTest` used token `onDraw`, which is a substring of `pendingPositionDraws` (false positive). | low | patch | Narrowed scan tokens to `events.onDraw`, `onDrawn`, `pendingPositionDraws`; reran audit test. |
| `MapPositionGeoJsonTest` initially expected the old two-point gap MultiLineString and `PositionRideTest` expected two line segments for a no-gap jump. | low | patch | Updated tests to the intended behavior (gap dashes; a no-gap jump extends the solid segment); full suite green. |
| Emulator first map load was offline because network probe had not reached Up before `MapRuntime.install` in a too-fast launch. | false | none | Not a product bug: waited 6 s after `CompanionActivity` (journal `network|state=up|transport=wifi`) before launching `RideActivity`; evidence run then loaded the style and tiles and recorded `networkAvailable=true`. |

## Design Notes

- Position ownership: the companion never computes position; only the primary's `position` payload is consumed. `RidePositionTracker` is pure and session-scoped: acceptance is `ownFix == false` and strictly newer `sampledAt`; a first sample only places the puck; `gapBefore` starts a dashed segment from the previous point; following samples extend a solid segment from the new point. `clearLine` drops the line and continuity but keeps the last puck. Nothing is persisted (no Room/GPX/file/history).
- Link gating: the feed checks `!_link.value.hasLink || ended`; the session checks `frames.link.value.hasLink` and its own `ended` flag. A link drop does not change `MapAvailability` (network state remains the only availability input), so the map/frame/line stay and the next frames cannot append points. No-map (network unavailable) draws the S1 placeholder over the map while the Compose puck overlay and attribution remain visible in their reserved zones.
- Screen/ride lifecycle: accepted positions are published and queued for `position_draw` only while screen is on; while off the tracker still holds the accepted geometry but nothing is published/journaled, and on resume the latest accepted puck/line is published/drawn/journaled once. Ride end clears the line, continuity and pending draws, keeps the last puck and map, and the feed ignores late positions until a new ride/session.
- Camera: each plan change moves the MapLibre camera instantly (`moveCamera`) to the puck at a fixed follow zoom 17; top padding `(0.62 - 0.5) * 2 * height` puts the target at the 62% band position, matching the Compose puck at the centre of the existing 112dp reserved zone (radius 56dp). The puck is a Compose overlay so it survives no-map and is above the tone overlay; the map line is under the tone overlay like the base map.
- Journal/OKR-2: `position_draw` mirrors `draw` timestamps; sample time is `sampledAt - latest time_sync offset` (0 before first exchange), latency clamped at 0. `JournalMeasure.okr2` pools `draw` + `position_draw`, while `positionDraw` reports the position-only subset; the script prints both. `first_draw` remains telemetry-only. The line remains byte-identical for all existing events; only additive lines are written.
- Debug scenario: `demo_position` is debug-source-only and not read by release (only `RideSourceProvider` option plumbing/`RideActivity` extra); the existing default route is unaffected except that debug stationary positions now sit on land so the camera shows a map.

## Verification

**Commands and results (2026-12-26, final tree):**
- `.\gradlew.bat test assembleDebug lint check --console=plain` — BUILD SUCCESSFUL (exit 0). Test XML totals: `:protocol` 85, `:primary` 322, `:companion` 764 tests; 0 failures, 0 errors, 0 skipped (1171 total). Companion lint 0 issues; primary lint 1 pre-existing `UseKtx` warning. `check` includes copy parity/platform guard/protocol purity; `assembleDebug` emits default arm64-v8a/armeabi-v7a/universal APKs and `companion-debug.apk`.
- New companion suites: `RidePositionTest` 9, `PositionRideTest` 8, `PositionJournalRideTest` 2, `PositionSourceAuditTest` 5, `MapPositionGeoJsonTest` 4; `JournalGoldenLineTest` +1, `JournalMeasureTest` +2, `CompanionRideFeedTest` +1; `CompanionJournalTest` privacy test also writes `position_draw`.
- `scripts/journal-okr.ps1 -PrimaryFile scripts/fixtures/journal-okr2-primary.txt -CompanionFile scripts/fixtures/journal-okr2-companion.txt` — OKR-2 draw+position_draw p95 1800 ms (n=40, rank 38) PASS; position_draw-only p95 1150 ms (n=20, rank 19) PASS (fixture only, not a stand sample); output in `evidence/2026-12-26-s02/e03-s02-script-okr2-fixture-output.txt`.
- Emulator (Pixel_9 AVD, Android 17/API 37, 1080×2424, density 420, x86_64, `emulator-5556`, debug `:companion:assembleDebug -Pvelo.mapAbi=x86_64`): CompanionActivity waited 6 s for `network|state=up|transport=wifi`, then `RideActivity --ez demo_stream true --ez demo_position true --es demo_notification long`; long card + puck (18dp/3dp ring) at puck-zone centre (map-band [0,1742][1080,2424], puck-zone [393,2018][687,2312], puck [517,2142][564,2189]), solid + dashed gap line and attribution [807,2304][1059,2341] visible (`e03-s02-card-line-puck-attribution.png`, `e03-s02-puck-bounds.xml`). Airplane mode: journal `network|state=dropped|transport=none`; `e03-s02-no-map-puck.png`/`.xml` shows «Нет карты» + «Тетеринг на основном телефоне» with puck/attribution retained; airplane mode disabled afterwards. Journal excerpt `e03-s02-journal-position-draw.txt`: 4 `position_draw` lines for session `e7a389b02a2d0617` (sampleAt/drawAt/latencyMs only; no coordinates/speed). Details: `evidence/2026-12-26-s02/summary.md`, `e03-s02-jvm-results.txt`.
- `tickets.py trace epic-e03-map-and-position` — `plan_coverage` for `3.2` has no missing ids/context; plan status `in-review`; story/epic/tickets statuses unchanged.
- Not claimed (open HITL): G8/G9 two-phone stand, AS-6 hardware fps/power, OKR-2 on the air/stand, G10/OKR-3, F-2, real-phone acceptance; F-1 and Q-5 stay with the product owner. Emulator results only prove the renderer/puck/line/camera/no-map path.
