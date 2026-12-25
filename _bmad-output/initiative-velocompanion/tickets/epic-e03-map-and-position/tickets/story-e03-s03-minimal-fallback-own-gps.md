---
tracker_id: ""
id: 3
type: story
title: "Minimal fallback shows the companion's own position by the rider's tap"
parent: "epic-e03-map-and-position"
covers: ["E03-REQ-78", "E03-REQ-79", "E03-REQ-80", "E03-REQ-81", "E03-REQ-82", "E03-REQ-83", "E03-REQ-84", "E03-REQ-85", "E03-REQ-86", "E03-REQ-87", "E03-REQ-88", "E03-REQ-89", "E03-REQ-90", "E03-REQ-91", "E03-REQ-92", "E03-REQ-93", "E03-REQ-94", "E03-REQ-95"]
okrs: []
invariants: ["INV-5", "INV-9", "INV-13", "INV-14", "INV-15"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md", "_bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/initiative-velocompanion/stand-checks.md", "AGENTS.md", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/StatusRail.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideAccess.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/RideSourceProvider.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/MapBandRule.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt", "companion/src/main/kotlin/com/velocompanion/companion/ride/ui/StatusRailBand.kt", "companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt", "companion/src/main/kotlin/com/velocompanion/companion/platform/PlatformContract.kt", "companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt", "companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt", "companion/src/test/kotlin/com/velocompanion/companion/ride/RideSessionTest.kt", "companion/src/test/kotlin/com/velocompanion/companion/ride/RideDegradationTest.kt"]
after: [1, 2]
refined: true
hitl: false
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim E03-REQ-* ids, binding INV-N, and compact I/O verification. Verification level: both (jvm + emulator). -->

# Minimal fallback shows the companion's own position by the rider's tap

## Description

The rider turns `minimal-fallback` on with the status-rail button; only then, and only while the link is down, the companion starts its own GNSS and draws its fix as a position. Speed, distance and time stay stale, the own fix never reaches metrics or the ride line, and when the link returns the own-fix source stops while the rider-controlled mode stays as the rider left it.

## Requirements

- **E03-REQ-78 — Own fix start:** WHILE minimal-fallback is active and the BLE link is down, the companion shall start its own GNSS. (INV-14, ADR-007)
- **E03-REQ-79 — Mode by tap:** The companion shall start minimal-fallback only after a rider tap on the status-rail button. (AD-7, E02-REQ-139)
- **E03-REQ-80 — Mode no auto off:** The companion shall not turn minimal-fallback off when the BLE link returns. (E02-INV-4)
- **E03-REQ-81 — Own fix stop:** WHEN the BLE link is up and a newer primary position arrives, the companion shall stop the own-fix source. (INV-14, ADR-007)
- **E03-REQ-82 — Primary resumes:** WHILE the BLE link is up, the companion shall take position from the primary's position frame even while the mode is on. (R12, INV-14)
- **E03-REQ-83 — Stale:** WHILE minimal-fallback is active, the companion shall keep speed, distance, and time stale. (INV-14, INV-15, E02-REQ-140)
- **E03-REQ-84 — No merge:** The companion shall not merge an own fix into speed, distance, time, or average. (INV-15)
- **E03-REQ-85 — No path:** The companion shall contain no ownFix-to-metrics path. (INV-15, G9)
- **E03-REQ-86 — GNSS only:** The companion shall run GNSS only while minimal-fallback is active and the BLE link is down. (AD-10, ADR-010)
- **E03-REQ-87 — FGS type:** WHILE minimal-fallback is active, the companion shall include the location foreground-service type. (AD-10, ADR-010)
- **E03-REQ-88 — Denied:** IF location permission is denied, THEN the companion shall keep the fallback button disabled with the reason. (INV-5, E02-REQ-141)
- **E03-REQ-89 — Label:** WHILE the own fix is shown, the companion shall label it «GPS телефона на руле». (E02-REQ-142)
- **E03-REQ-90 — Toggle off:** WHEN the rider taps the active fallback button, the companion shall turn off the mode and stop the own fix. (E02-REQ-139)
- **E03-REQ-91 — No own outside:** The companion shall not render its own position outside minimal-fallback. (INV-14, E02-REQ-68)
- **E03-REQ-92 — OwnFix flag:** The companion shall use the position frame's ownFix flag to mark own-fix positions. (ADR-007)
- **E03-REQ-93 — 300m:** WHEN the first primary position after fallback is over 300m from the shown position, the companion shall center instantly and show «позиция обновлена». (ADR-007, G9)
- **E03-REQ-94 — No mixing:** WHILE minimal-fallback is active, the companion shall not append own-fix points to the ride line. (INV-15)
- **E03-REQ-95 — Off mode last position:** WHILE minimal-fallback is off and the BLE link is down, the companion shall keep the puck at the last primary position. (INV-14, E02-REQ-140)

## Invariants & Boundaries

- Binding invariants: `INV-5` (denied/unavailable state, ride screen reachable), `INV-9` (no blocking dialog on link drop), `INV-13` (primary owns ride metrics), `INV-14` (fallback only while link down and rider-confirmed), `INV-15` (sources never merged).
- Must not change: E02's fallback rules and UI — the button is offered only after >5 s without a link, the rider tap toggles the mode, the mode never switches itself, and the label is «GPS телефона на руле» (E02-REQ-138..142, E02-INV-4).
- Must not change: E01's pairing/permission/foreground-service contracts except the guarded `location` foreground-service type while fallback is active; the service returns to `connectedDevice` when fallback is off (ADR-010).
- Must not change: `:protocol`, `SCHEMA-v2.md`, `:primary` sources, versions and `VeloBuild.kt`; no location or own fix crosses the BLE link.
- Must not change: the metric row, speed stages, center stage, map band, E02 settings and E06 network state; fallback draws only the own position.
- Must not change: existing journal v1 lines; this story writes no journal event for own fix (the position drawing journal belongs to S2 and is scoped to accepted position frames).
- Boundary: the own GNSS is a position source only. It never feeds speed, distance, time, average or the ride line; source mixing is forbidden (INV-14, INV-15, ADR-007).
- Boundary: the mode is the rider's state; the link state never enables or disables it. On link return the own-fix source stops and primary positions resume immediately, while the mode stays on until the rider toggles it.
- Boundary: without location permission the own fix is unavailable; the button stays disabled with the reason and the ride screen stays reachable (INV-5).
- Boundary: GNSS and the `location` FGS type run only while the mode is on and the link is down; they stop when the rider turns the mode off or the link returns (AD-10, ADR-010).
- Boundary: G9's two-phone run, the >300 m visual evidence and the hardware measurement are S4; this story proves the mode/state rules and the own-fix path on JVM/emulator.

## Verification

Level: **both (jvm + emulator)**. G9 on two phones and the >300 m hardware evidence stay in S4.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E03-REQ-78..82 | Link down >5 s; rider tap; own-fix samples; link returns with a newer primary position | Mode offered, then active only by tap; GNSS starts only in active mode with link down; own fix shown; on link return own fix stops, primary position resumes and mode stays on | JVM `RideSession`/source tests; emulator fallback screenshots |
| E03-REQ-83..85 | Fallback active; telemetry and position frames present; code/source scan | Speed/distance/time stay stale; no own-fix value reaches metrics or average; no `ownFix->metrics` path | JVM test with a deliberately different own fix; source scan for metric inputs |
| E03-REQ-86..87 | Fallback on/off, link down/up; FGS inspection | GNSS and `location` FGS type only while mode active and link down; `connectedDevice` otherwise | JVM state test; emulator `dumpsys activity services`; source scan |
| E03-REQ-88..91 | Location denied; active fallback; rider taps active button; link up with mode on | Button disabled with reason, no GNSS; label shown; tap turns mode off and stops own fix; no own position outside mode; primary position used when link up | JVM tests; emulator denied/label screenshots |
| E03-REQ-92..95 | `ownFix=1` frame; first primary position >300 m away; fallback on with position series; mode off with link down | OwnFix flag marks own position; >300 m return centers instantly and shows «позиция обновлена»; own fix never appended to line; else last primary puck stays | JVM position/line tests; emulator screenshot for the state |

Verify: JVM drives link loss, the rider tap, own-fix samples and link return, asserting the mode is never toggled by the link, own GNSS starts only in fallback with the link down, the own fix is labelled and never enters metrics or the ride line, the FGS type follows fallback, and a >300 m return centers without animation; the emulator shows the fallback button, own position and active-mode row.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, sections Requirements, Boundaries, Done when
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections Epic map E03, Requirements INIT-02 (R12), Invariants (INV-5, INV-9, INV-13, INV-14, INV-15), Deferred decisions (OQ-1), Assumptions (A-3)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Components (Status rail, Nav band)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone, #state-patterns, #key-flows (Flow 4)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-10, AD-11, Энергетический конверт, Операционный конверт (G9)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md; ADR-010; ADR-011; ADR-013
- stand — _bmad-output/initiative-velocompanion/stand-checks.md, section 3
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-25 — E03 wires the own GNSS behind the existing E02 fallback button: the button is offered after >5 s without a link, the rider tap is the only enable/disable, and the link never toggles the mode (E02-REQ-138..140, E02-INV-4). The mode is not auto-disabled on link return; only the own-fix source stops.
- Decision: 2026-12-25 — INV-14/15 are enforced structurally: the own-fix path ends at the map puck; no `ownFix` input exists in the metric calculator, speed/distance/time/average, or the ride line. The own fix is labelled «GPS телефона на руле» and marked with `ownFix` (ADR-007, G9).
- Decision: 2026-12-25 — on link return with a newer primary position, the own-fix source stops immediately and the primary position takes over; if the first primary position is >300 m from the shown position, the map centers instantly and shows «позиция обновлена» without animation. The FGS type returns to `connectedDevice` when fallback is off.
- Source conflict: ADR-007 says «Резерв гаснет, когда связь жива ≥ 2 с и принята позиция primary с sampledAt новее последней показанной»; E02-REQ-138..140, E02-INV-4, `stand-checks.md` and the owner's constraint say the rider-controlled mode is never auto-disabled. E03 follows E02 and the owner: on link return the own-fix source stops and primary positions resume, while the mode flag stays under the rider's control until a second tap. A wording correction to ADR-007 is offered to the architect.
- Decision: 2026-12-25 — G9 on two phones is S4; this story proves the local rules and the own-fix path. The G9 evidence is not claimed here.
- High-risk check beyond criteria: with the link alive and the mode already on, inject a fresh primary position and a different own fix; assert the map shows the primary position, the own fix is not drawn and NO metric/line changes. Repeat with the mode off and link down; assert the puck stays at the last primary position.
- Open question: F-2 (old companion PANU) is S6; this story's fallback path works without a network and does not depend on the answer. The mode/own-fix behavior is the same for every companion.
