---
id: 5
type: story
title: "G10: full companion discharge with tethering and the map"
parent: epic-e03-map-and-position
covers: ["E03-REQ-116", "E03-REQ-117", "E03-REQ-118", "E03-REQ-119", "E03-REQ-120", "E03-REQ-121", "E03-REQ-122", "E03-REQ-123", "E03-REQ-124"]
okrs: ["OKR-3"]
invariants: ["INV-1", "INV-5", "INV-7", "INV-16"]
context: ["AGENTS.md", "docs/journal-format-v1.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md", "_bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md", "_bmad-output/initiative-velocompanion/stand-checks.md", "_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md", "_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s01-map-band-renderer-and-network.md", "_bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s02-position-from-primary-and-ride-line.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s08-energy-and-measurement.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand-plan.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md", "_bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-e06-s02/summary.md"]
after: [1, 2]
refined: true
hitl: true
risk: medium
---

<!-- Refined Story, moved from backlog ticket 4 into E03 as S5: flat atomic EARS clauses citing E03-REQ-116..124, binding INV-N, and compact I/O verification. Verification level: device (HITL). -->

# G10: full companion discharge with tethering and the map

## Description

A person discharges the companion from 100% with the screen on, the ride layout with the E03 map, and Bluetooth tethering active, then records the shutdown time against the OKR-3 Passable floor of 4 hours. The run keeps the network journal lines so the tethering share of the drain stays visible; JVM and the emulator do not close OKR-3.

## Requirements

- **E03-REQ-116 — G10 run:** A person shall run the G10 full discharge with the map and Bluetooth tethering active. (OKR-3)
- **E03-REQ-117 — G10 layout:** The G10 run shall keep the ride layout, map, screen on, and tethering active during the discharge. (OKR-3)
- **E03-REQ-118 — G10 compare:** The G10 record shall compare the shutdown time with the 4-hour OKR-3 Passable floor. (OKR-3)
- **E03-REQ-119 — G10 network:** The G10 record shall keep the network journal lines so the tethering share is visible. (OKR-3)
- **E03-REQ-120 — G10 wakelock:** The G10 record shall show no held wake lock. (OKR-3)
- **E03-REQ-121 — G10 evidence only:** The OKR-3 result shall come only from the G10 stand run, not JVM or emulator. (OKR-3)
- **E03-REQ-122 — G10 record:** A person shall record the result with device model, Android version, battery and dumpsys output, and journal exports. (OKR-3)
- **E03-REQ-123 — G10 shortfall:** IF the shutdown time is under 4 hours, THEN the record shall state the shortfall and not claim OKR-3 Passable. (OKR-3)
- **E03-REQ-124 — G10 map:** The G10 run shall use the E03 map renderer in the ride layout. (OKR-3)

## Invariants & Boundaries

- Binding invariants: `INV-1` (BLE-only link), `INV-5` (explicit unavailable state; ride screen reachable), `INV-7` (no telemetry), `INV-16` (no map data on the wire).
- Must not change: E03 map, position, fallback and journal code; E06 network and guidance code; E01/E02/E04/E05 artifacts; `stand-checks.md` history; `docs/journal-format-v1.md`; scripts; `:protocol`; versions; `VeloBuild.kt`. The run records evidence only.
- Must not change: the F-2 spike's answer or old-companion support claim — this story runs G10 and does not claim old-device map support before S6.
- Boundary: the run happens after the E03 map and position stories and with a working Bluetooth-tethering path (the E06 evidence path: classic system bond on the verified pair, companion «Доступ да інтэрнэту» on, Wi-Fi off at the companion, manual recovery after airplane mode).
- Boundary: the run uses the E03 map renderer in the ride layout, not a placeholder or a separate test screen; the screen stays on with `FLAG_KEEP_SCREEN_ON`, not a wake lock.
- Boundary: JVM and the emulator do not close OKR-3; the result comes only from the two-phone stand. If the run is not executed, the item stays open or is accepted by the owner as an open limitation, never reported as passed.
- Boundary: the measured time is compared with the OKR-3 bands Passable 4 h, Good 6 h, Excellent 8 h; the run does not claim a band it did not measure.
- Boundary: the record names the companion model and Android version; A-8 names the old Android 8–10 reference companion, so a run on the verified API 33 companion records the deviation instead of claiming the A-8 result.
- Boundary: backlog 2 (classic pairing/rider instruction) is a separate E01/E06 follow-up; this story follows the E06 evidence path and does not change pairing or tethering.

## Verification

Level: **device (HITL)** on two real phones. The run and its record are the evidence; JVM/emulator results do not close OKR-3.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E03-REQ-116, E03-REQ-117, E03-REQ-124 | Companion at 100%, screen on, E03 map in the ride layout, link live, Bluetooth tethering active; discharge to shutdown | Ride layout and map stay, tethering is active, shutdown time is recorded and compared with 4 hours; no held wake lock | Person on two real phones; full discharge; `dumpsys`; journal export |
| E03-REQ-118, E03-REQ-123 | Shutdown time above and below 4 hours | Time is compared with the Passable floor; a shortfall is stated and OKR-3 Passable is not claimed | Person reading the record |
| E03-REQ-119, E03-REQ-122 | The same run; journal exported after shutdown | `network` lines show tethering active; device model, Android version, battery and `dumpsys` output, and journal exports are recorded with the plan | Person; journal export; evidence linked from the plan |
| E03-REQ-120 | The same run; `dumpsys power` | No held wake lock is reported | Person; `dumpsys` output |
| E03-REQ-121 | JVM or emulator run | No JVM or emulator result is accepted as the OKR-3 answer | Record check |

Verify: on the two-phone stand the companion runs from 100% to shutdown in the ride layout with the E03 map and active Bluetooth tethering; time is compared with 4 hours, network journal lines are exported, the device and Android version are recorded, and no held wake lock is reported.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, sections Requirements, Boundaries, Done when
- decision — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md, section Notes (2026-12-25: G10/OKR-3 accepted as an open limitation; the run moves to E03/the stand with the map)
- okr — _bmad-output/prd-velocompanion/prd-velocompanion.md, section OKRs (OKR-3: Passable 4 h, Good 6 h, Excellent 8 h)
- contract — _bmad-output/initiative-velocompanion/stand-checks.md, section 5 (G10, full discharge)
- contract — docs/journal-format-v1.md, section 2.1 Events and metrics (`network` line)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md; ADR-012; ADR-013
- story — _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/story-e03-s01-map-band-renderer-and-network.md; `story-e03-s02-position-from-primary-and-ride-line.md`
- story — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance.md, Requirements E06-REQ-26..28
- story — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md, Requirements E06-REQ-44..48
- story — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s08-energy-and-measurement.md, Requirements E02-REQ-152
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md, section G8 / E06 results
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md, section G10 / OKR-3 — not run
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Request: 2026-12-25 — the owner accepted G10/OKR-3 as an open limitation for closing E06; the full discharge moves to E03/the stand with the map, and OKR-3 is not claimed achieved.
- Decision: 2026-12-25 — backlog ticket 4 moved into E03 as S5; the story now covers E03-REQ-116..E03-REQ-124 and waits for the E03 map and position stories (`after = [1, 2]`) and the working tethering path.
- Decision: 2026-12-25 — the run uses the E03 map renderer in the ride layout and the E06 evidence path for Bluetooth tethering; this story does not change pairing, tethering or rider instructions. Backlog bug 2 remains the separate E01/E06 follow-up.
- Boundary: A-8 names the old Android 8–10 reference companion; if the run uses the verified API 33 companion, the record names it and records the A-8 deviation, without claiming the old-device band.
- Decision: 2026-12-25 — OKR-3 is claimed only from the completed G10 run with its record; a missing run stays open or owner-accepted, never passed. A shortfall below 4 hours is stated and not softened.
- Decision: 2026-12-25 — F-2 (S6) may limit the old A-8 companion's tethering; the G10 record states the limitation and does not claim old-device map support before S6 is answered.
- Risk proposed medium: a missing or wrong run leaves OKR-3 unmeasured or falsely claimed; the map and tethering change the drain.
- Evidence so far: `evidence/2026-12-25-classic-pair/summary.md`; `evidence/2026-12-25-stand-run/summary.md`; no full discharge was run.
