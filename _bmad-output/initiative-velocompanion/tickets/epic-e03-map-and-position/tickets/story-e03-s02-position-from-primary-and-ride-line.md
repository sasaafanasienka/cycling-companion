---
tracker_id: ""
id: 2
type: story
title: "Position from primary moves the map and draws the ride line"
parent: "epic-e03-map-and-position"
covers: ["E03-REQ-57", "E03-REQ-58", "E03-REQ-59", "E03-REQ-60", "E03-REQ-61", "E03-REQ-62", "E03-REQ-63", "E03-REQ-64", "E03-REQ-65", "E03-REQ-66", "E03-REQ-67", "E03-REQ-68", "E03-REQ-69", "E03-REQ-70", "E03-REQ-71", "E03-REQ-72", "E03-REQ-73", "E03-REQ-74", "E03-REQ-75", "E03-REQ-76", "E03-REQ-77"]
okrs: ["OKR-2"]
invariants: ["INV-7", "INV-9", "INV-13", "INV-15", "INV-19"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md", "_bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage", "_bmad-output/initiative-velocompanion/stand-checks.md", "docs/journal-format-v1.md", "AGENTS.md", "protocol/SCHEMA-v2.md", "protocol/src/main/kotlin/com/velocompanion/protocol/payload/PositionPayload.kt", "primary/src/main/kotlin/com/velocompanion/primary/location/PositionSource.kt", "primary/src/main/kotlin/com/velocompanion/primary/session/RideMetricsEngine.kt", "primary/src/main/kotlin/com/velocompanion/primary/session/RideStreamer.kt", "primary/src/test/kotlin/com/velocompanion/primary/session/RideMetricsEngineTest.kt", "primary/src/test/kotlin/com/velocompanion/primary/session/RideStreamerTest.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideFrameSource.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/MapBandRule.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt", "companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideSourceProvider.kt", "companion/src/main/kotlin/com/velocompanion/companion/journal/JournalFormat.kt", "companion/src/main/kotlin/com/velocompanion/companion/journal/JournalMeasure.kt", "companion/src/main/kotlin/com/velocompanion/companion/journal/CompanionJournal.kt", "companion/src/test/kotlin/com/velocompanion/companion/ride/CompanionRideFeedTest.kt", "companion/src/test/kotlin/com/velocompanion/companion/ride/RideSessionTest.kt", "companion/src/test/kotlin/com/velocompanion/companion/ride/RideMeasurementTest.kt", "scripts/journal-okr.ps1"]
after: [1]
refined: true
hitl: false
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim E03-REQ-* ids, binding INV-N, and compact I/O verification. Verification level: both (jvm + emulator). -->

# Position from primary moves the map and draws the ride line

## Description

The map follows the primary's position frame: a puck in the reserved zone, the current ride line kept only in memory, a dashed gap for `gapBefore`, and the last frame held when the BLE link drops. Each drawn position writes an additive `position_draw` journal line so OKR-2 is measured by position, not only by telemetry.

## Requirements

- **E03-REQ-57 — Position source:** WHILE the BLE link is up, the companion shall take its position only from the primary's position frame. (R12, INV-13)
- **E03-REQ-58 — Position update:** WHEN an accepted position frame arrives, the companion shall update the puck. (R11)
- **E03-REQ-59 — Puck zone:** WHILE a position is known, the companion shall draw the puck in the reserved puck zone. (R11, E02-REQ-65)
- **E03-REQ-60 — Camera:** WHILE a position is known, the companion shall center the map on the position without user action. (R11, UX)
- **E03-REQ-61 — Card floor:** WHILE a card occupies the center stage, the companion shall keep the puck and attribution visible. (INV-19)
- **E03-REQ-62 — Last position:** WHILE no new position arrives, the companion shall keep the puck at the last known position. (A-7)
- **E03-REQ-63 — No-map puck:** WHILE the no-map state is shown, the companion shall keep the puck at the last known position. (UX map-no-tiles)
- **E03-REQ-64 — Line memory:** The companion shall draw the current ride line from received position samples in memory only. (A-3)
- **E03-REQ-65 — Line style:** The companion shall draw the ride line 2dp wide in the map tone's route colour. (UX)
- **E03-REQ-66 — Gap:** WHEN a position frame carries gapBefore, the companion shall draw a dashed gap from the previous point. (ADR-007)
- **E03-REQ-67 — Ride end:** WHEN the ride ends, the companion shall clear the ride line and keep the map. (R6)
- **E03-REQ-68 — Link drop frame:** IF the BLE link drops, THEN the companion shall keep the last rendered map frame. (E02-REQ-67, INV-9)
- **E03-REQ-69 — Link drop no-map:** IF the BLE link drops, THEN the companion shall not replace the map with the no-map state. (INV-9)
- **E03-REQ-70 — Link drop line:** WHILE the BLE link is down, the companion shall not append points to the ride line. (ADR-007)
- **E03-REQ-71 — No metrics:** The companion shall not derive speed, distance, time, or average from position frames. (INV-15)
- **E03-REQ-72 — Position draw:** WHEN the companion draws an accepted position frame, it shall write position_draw with sample and draw timestamps. (OKR-2)
- **E03-REQ-73 — Journal additive:** The position_draw line shall extend journal format v1 additively without changing existing lines. (ADR-014)
- **E03-REQ-74 — Journal privacy:** The position_draw line shall not carry coordinates. (INV-6, ADR-014)
- **E03-REQ-75 — Journal scoping:** The position_draw line shall be ride-scoped like draw, never carrying session=none. (ADR-014)
- **E03-REQ-76 — Position time:** The companion shall convert the position sample time with the latest time_sync offset. (OKR-2, ADR-014)
- **E03-REQ-77 — OKR-2 p95:** The companion shall keep p95 position sample-to-draw latency at 2000 ms or lower. (OKR-2)

## Invariants & Boundaries

- Binding invariants: `INV-7` (local journal, no telemetry), `INV-9` (ride screen persists), `INV-13` (primary owns ride metrics), `INV-15` (sources never merged), `INV-19` (puck and attribution never covered).
- Must not change: `:protocol` and `SCHEMA-v2.md`; `position` stays 20 bytes at 1 Hz, `flags.ownFix`/`flags.gapBefore` are read as declared, and no new frame or field is added (INV-16, AD-5, ADR-015).
- Must not change: `primary`'s `PositionSource`, `RideMetricsEngine` and `RideStreamer` — position continues to be produced by `primary`; this story only consumes it. Speed, distance and elapsed stay owned by `telemetry` (INV-13, AD-7).
- Must not change: the metric row, speed stages, center-stage residents, E02 overlap clamp, map band height/fade and E06 network state; the map draws the position inside the existing band.
- Must not change: existing journal v1 lines, golden lines, ring and export; `position_draw` is additive, ride-scoped, timestamp-only and never carries coordinates or `session=none`.
- Must not change: E01/E02/E04/E05/E06 artifacts, versions and `VeloBuild.kt`; no release or plan work.
- Boundary: the ride line is session-scoped and in memory only — no GPX, Room, history or post-ride file (A-3, OQ-5). It is built from received position frames; missed positions are not backfilled, and `gapBefore` draws a dashed gap.
- Boundary: the puck is the primary's position while the link is up; no own fix is drawn here (INV-14). Own fix and `ownFix=1` frames are S3.
- Boundary: a BLE link drop freezes the map and line; the last rendered frame stays and no fake points are invented. A network loss is S1's no-map state; the two losses are distinct.
- Boundary: a position frame is not a ride metric — no speed, distance, time or average is derived from it; `position` and `telemetry` are separate frames.
- Boundary: the G9 stand, >300 m return behavior and OKR-2 p95 measurement on air are S3/S4; this story proves the puck, line, gap, journal and local p95 rule on JVM/emulator.

## Verification

Level: **both (jvm + emulator)**. G9 and the air measurement stay in S3/S4.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E03-REQ-57..63 | Link up; position frames at 1 Hz; no new frame; card over map; no-map network state; BLE drop | Puck appears in reserved zone, map centres, last position kept when frames stop, puck/attribution visible under a card, no-map keeps the last puck, link drop keeps the frame | JVM feed/session tests; emulator screenshots with a long card and no-map |
| E03-REQ-64..70 | Position series; `gapBefore=1`; ride end; BLE drop; network Up | Line is in memory only; 2dp tone colour; dashed gap; ride end clears line; drop keeps last frame, no no-map and no new points | JVM line state tests; emulator line screenshot; source scan for persistence |
| E03-REQ-71 | Position frames beside telemetry | No speed/distance/time/average derived from position; values remain telemetry-only | JVM test asserting no metric output from position; source scan |
| E03-REQ-72..77 | Accepted position drawn; ride journal; existing draw lines; time_sync offset | One `position_draw` line per drawn frame with sample/draw timestamps, no coordinates, ride-scoped, no `session=none`; existing lines byte-identical; p95 arithmetic uses latest offset | JVM journal golden-line/measure tests; `scripts/journal-okr.ps1`/new fixture; replay |

Verify: JVM feeds position frames through the loopback/fake source and asserts the puck and camera move, the line stays in memory, `gapBefore` draws a dashed gap, ride end clears the line, a link drop keeps the last frame without new points, and `position_draw` carries sample/draw timestamps and no coordinates; the emulator shows the puck, line and attribution under a long card.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, sections Requirements, Boundaries, Done when
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections Epic map E03, Requirements INIT-02 (R11, R12), OKRs (OKR-2), Invariants (INV-9, INV-13, INV-15, INV-19)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Layout & Spacing, Components (Nav band)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone, #center-stage
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-13, AD-14, Frame catalog v2 (`position`)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md; ADR-013; ADR-014; ADR-015
- contract — protocol/SCHEMA-v2.md, section `position` (0x02)
- contract — docs/journal-format-v1.md, sections 2.1 Events and metrics, 3 Session lifecycle and measurement
- policy — AGENTS.md, sections Conventions that differ from defaults, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-25 — position is consumed only from the primary's `position` frame while the link is up; it feeds the map puck and the in-memory ride line. It never feeds speed, distance, time or average; those remain `telemetry` from `primary` (INV-13, INV-15, AD-7).
- Decision: 2026-12-25 — the ride line is created and dropped with the session, in memory only; no Room, GPX, file or history. A missed position is not backfilled; `gapBefore=1` draws a dashed gap. The last rendered map frame stays on a BLE link drop (E02-REQ-67, INV-9).
- Decision: 2026-12-25 — `position_draw` is a new additive journal v1 event: `sampleAt`, `drawAt`, `latencyMs`, ride-scoped, timestamp-only, no coordinates and no `session=none`; it mirrors `draw` from E02 and uses the latest `time_sync` offset. The builder updates `docs/journal-format-v1.md`, golden-line tests, the measurement script and OKR-2 fixture; existing lines stay byte-identical (ADR-014).
- Decision: 2026-12-25 — the map follows the puck without user action; there is no backfill after a gap and no animation for a >300 m jump (the return path is S3). The no-map state of S1 keeps the last known puck.
- Decision: 2026-12-25 — `position_draw` p95 is measured locally; the JVM replay proves the arithmetic and line format, while the real stand sample is S4. This story does not claim OKR-2 on air.
- High-risk check beyond criteria: feed a position series with a gap >300 m, a duplicate frame and a stale/out-of-order frame; assert no duplicate line point, no invented intermediate points and no metric value change. Re-run the journal golden line after adding `position_draw`.
- Open question: F-1 provider remains with the product owner; none of this story's position behavior depends on it.
