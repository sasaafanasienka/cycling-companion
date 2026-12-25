---
tracker_id: ""
id: 4
type: story
title: "Evidence: G8 map, G9 fallback and the AS-6 performance run"
parent: "epic-e03-map-and-position"
covers: ["E03-REQ-96", "E03-REQ-97", "E03-REQ-98", "E03-REQ-99", "E03-REQ-100", "E03-REQ-101", "E03-REQ-102", "E03-REQ-103", "E03-REQ-104", "E03-REQ-105", "E03-REQ-106", "E03-REQ-107", "E03-REQ-108", "E03-REQ-109", "E03-REQ-110", "E03-REQ-111", "E03-REQ-112", "E03-REQ-113", "E03-REQ-114", "E03-REQ-115"]
okrs: ["OKR-2", "OKR-3"]
invariants: ["INV-5", "INV-7", "INV-9", "INV-14", "INV-15"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md", "_bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/initiative-velocompanion/stand-checks.md", "docs/journal-format-v1.md", "scripts/journal-okr.ps1", "AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s08-energy-and-measurement.md"]
after: [1, 2, 3]
refined: true
hitl: true
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim E03-REQ-* ids, binding INV-N, and compact I/O verification. Verification level: device (HITL) on two real phones. -->

# Evidence: G8 map, G9 fallback and the AS-6 performance run

## Description

A person runs the map checks on two real phones: G8 airplane mode shows the no-map state with the last frame and cache, then network return loads tiles; G9 shows the own fallback fix, stale metrics, return without a >300 m animation and no ownFix-to-metrics path; AS-6 measures map fps and map power on the reference old device and decides whether the raster fallback applies. The same stand sample measures OKR-2 from `position_draw` lines.

## Requirements

- **E03-REQ-96 — G9 run:** A person shall run the G9 fallback check on two real phones. (G9)
- **E03-REQ-97 — G9 own fix:** The G9 run shall show the own fix moving on the map while the link is down. (G9)
- **E03-REQ-98 — G9 stale:** The G9 run shall show speed, distance, and time stale while the fallback is active. (G9)
- **E03-REQ-99 — G9 return:** The G9 run shall show the own fix stop and primary values resume after link return. (G9)
- **E03-REQ-100 — G9 jump:** The G9 run shall show no animated jump greater than 300m on link return. (G9)
- **E03-REQ-101 — G9 no path:** The G9 run shall confirm the absence of an ownFix-to-metrics path. (G9, INV-15)
- **E03-REQ-102 — G9 mode:** The G9 run shall confirm the mode stays under rider control after link return. (G9, E02-INV-4)
- **E03-REQ-103 — G8 map run:** A person shall run the G8 map check on two real phones. (G8)
- **E03-REQ-104 — G8 tethering:** The G8 map run shall use Bluetooth tethering as its network path. (G8)
- **E03-REQ-105 — G8 airplane:** The G8 map run shall show «Нет карты» with the last frame and cache in airplane mode. (G8)
- **E03-REQ-106 — G8 return:** The G8 map run shall show tiles loading after the network returns. (G8)
- **E03-REQ-107 — G8 no wait:** The G8 map run shall show no waiting state while the network is unavailable. (G8)
- **E03-REQ-108 — AS-6 measure:** A person shall measure map frame rate and map power on the reference old device. (AS-6, OKR-3)
- **E03-REQ-109 — AS-6 record:** The AS-6 record shall state whether the vector map holds 15 fps in motion and 0.45 W over 30 minutes. (AS-6, OKR-3)
- **E03-REQ-110 — AS-6 fail:** IF the vector map fails either AS-6 threshold, THEN the companion shall select the raster fallback. (AS-6, ADR-013)
- **E03-REQ-111 — AS-6 notes:** The AS-6 record shall state the raster-fallback decision in the E03 Notes. (AS-6)
- **E03-REQ-112 — OKR-2 measure:** A person shall measure OKR-2 p95 from position_draw lines of a ride journal. (OKR-2)
- **E03-REQ-113 — OKR-2 pass:** The OKR-2 sample shall show p95 at 2000 ms or lower, or record the shortfall. (OKR-2)
- **E03-REQ-114 — Evidence record:** A person shall record the G8, G9, AS-6, and OKR-2 evidence with the plan. (G8, G9, AS-6, OKR-2)
- **E03-REQ-115 — HITL only:** JVM and emulator results shall not close G8, G9, AS-6, OKR-2, G10, or F-2. (G8, G9, G10, F-2)

## Invariants & Boundaries

- Binding invariants: `INV-5` (explicit state, ride screen reachable), `INV-7` (measurement local, no telemetry), `INV-9` (ride screen persists), `INV-14` (own fix only in rider-confirmed fallback), `INV-15` (sources never merged).
- Must not change: E03 map, position, fallback and journal code beyond what the measured defects need; this story records evidence, it does not redesign the feature.
- Must not change: E01/E02/E04/E05/E06 artifacts, `:protocol`, `SCHEMA-v2.md`, versions, `VeloBuild.kt`, `docs/journal-format-v1.md` and scripts; the evidence is written beside the plan, not into those contracts.
- Boundary: G8 map is the E03 half of the E06 gate; it uses the working Bluetooth-tethering path from the E06 evidence (classic system bond on the verified pair, companion «Доступ да інтэрнэту» on, Wi-Fi off at the companion, manual recovery after airplane mode). It does not change E06 or pairing.
- Boundary: G9 uses the rider button; the mode is never toggled by the link. The >300 m jump is checked visually (no animation); the no-ownFix-to-metrics path is checked by a source/test audit.
- Boundary: AS-6 uses the reference old device named by A-8; the fps is measured in motion and the map power over 30 minutes. If the paired companion is not that old device, the record names the actual device and does not claim the A-8 result.
- Boundary: OKR-2 is measured from `position_draw` lines of a ride journal; JVM replay and emulator do not become the sample. The stand sample is recorded with the exports.
- Boundary: G10/OKR-3 is S5, F-2 is S6; this story does not claim either.
- Boundary: no telemetry/upload; everything stays on the two devices and is exported manually (INV-6, INV-7).

## Verification

Level: **device (HITL)** on two real phones. G8, G9, AS-6 and OKR-2 stay open until the run is recorded with the plan; JVM/emulator do not close them.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E03-REQ-96..102 | Two phones; live ride; link lost >5 s; rider taps fallback; own fix; link returns; a >300 m return | Own fix moves on the map, metrics stay stale; on return the own fix stops, primary values resume, no >300 m animation, no ownFix-to-metrics path, mode stays rider-controlled | Person; journal/screenshots; source audit; `dumpsys` |
| E03-REQ-103..107 | Two phones; Bluetooth tethering Up; airplane mode; network returns | G8: airplane mode shows «Нет карты» with last frame/cache, no waiting state; return loads tiles; tethering is the network path | Person; screenshots; `network` journal; `dumpsys` |
| E03-REQ-108..111 | Reference old device; moving and stationary; 30-minute map run | fps and map power recorded; vector holds 15 fps in motion and 0.45 W over 30 min or the raster fallback is selected; decision in E03 Notes | Person; frame-rate trace; battery/power measurement; evidence linked from plan |
| E03-REQ-112..113 | Ride journal from the stand with position_draw lines | OKR-2 p95 computed from the sample; p95 ≤2000 ms or the shortfall recorded; no JVM sample used | Person; journal exports; script/merge |
| E03-REQ-114..115 | Evidence files; JVM/emulator runs | G8/G9/AS-6/OKR-2 evidence recorded with the plan; JVM/emulator results not accepted as closure | Record check; plan links |

Verify: on two real phones the rider records G8 airplane-mode and return screenshots/journal, G9 fallback and return evidence, AS-6 fps and 30-minute map-power measurement with the raster decision, and the OKR-2 p95 from `position_draw`; JVM and emulator results are not accepted as closure.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, sections Requirements, Boundaries, Done when
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections Epic map E03, OKRs (OKR-2, OKR-3), Invariants (INV-5, INV-7, INV-9, INV-14, INV-15), Deferred decisions (OQ-1, A-7), Assumptions (A-8)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone, #state-patterns, #key-flows (Flow 4)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-10, AD-12, AD-13, AD-14, Энергетический конверт, Операционный конверт (G8, G9, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md; ADR-010; ADR-012; ADR-013; ADR-014
- stand — _bmad-output/initiative-velocompanion/stand-checks.md, sections 3 and 5
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md; `.../2026-12-25-stand-run/summary.md`
- story — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md; _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s08-energy-and-measurement.md
- contract — docs/journal-format-v1.md, sections 3.1 and 4
- policy — AGENTS.md, section Running and verifying

## Notes

- Decision: 2026-12-25 — G8 map, G9 and AS-6 are the E03 stand story; G10/OKR-3 is S5 and F-2 is S6. The split keeps each HITL claim with its own evidence and story plan.
- Decision: 2026-12-25 — the G8 map run uses the E06 evidence path for Bluetooth tethering; no pairing flow, rider instruction or tethering setting changes in E03. The classic-pair follow-up stays backlog bug 2.
- Decision: 2026-12-25 — AS-6 runs on the reference old device of A-8; if only the verified API 33 companion is available, the record names the actual device and records the A-8 deviation instead of claiming the band. The raster decision is recorded in the E03 Notes.
- Decision: 2026-12-25 — G9 checks the rider-controlled mode after link return; the own-fix source stops, but the mode does not auto-disable (E02-INV-4, E03-REQ-80/102).
- Decision: 2026-12-25 — OKR-2 is measured from `position_draw` lines; the JVM replay proves the arithmetic but the stand sample is the only claim. The sample, raw journal exports and p95 (or shortfall) are linked from S4's plan.
- Decision: 2026-12-25 — JVM and emulator results never close G8, G9, AS-6, OKR-2, G10 or F-2; if the stand cannot run, the item stays open or is accepted by the owner as an open limitation, never reported as passed.
- High-risk check beyond criteria: on the same stand, confirm that a network loss with the BLE link alive shows no-map, while a BLE link drop with the network alive keeps the last map frame; the two loss paths must stay distinguishable.
- Open question: F-2 (S6) may show that the old A-8 companion cannot bring up tethering; if so, the G8/G9/AS-6 record states the A-8 limitation and does not claim old-device map support.
