---
id: 4
type: story
title: "G10: full companion discharge with tethering and the map"
parent: backlog
covers: []
okrs: [OKR-3]
invariants: [INV-1, INV-5, INV-7, INV-16]
context: [AGENTS.md, docs/journal-format-v1.md, _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md, _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md, _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md, _bmad-output/initiative-velocompanion/stand-checks.md, _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand-plan.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md, _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-e06-s02/summary.md]
after: []
refined: true
hitl: true
risk: medium
---

# G10: full companion discharge with tethering and the map

## Description

A person discharges the companion from 100% with the screen on, the ride layout with the E03 map, and Bluetooth tethering active, then records the shutdown time against the OKR-3 Passable floor of 4 hours. The run keeps the network journal lines so the tethering share of the drain stays visible; JVM and the emulator do not close OKR-3.

## Requirements

- **REQ-01 — Run layout:** The G10 run shall discharge the companion from 100% with the screen on, the ride layout, the E03 map, and Bluetooth tethering active.
- **REQ-02 — Shutdown time:** The G10 run shall record the time from 100% to shutdown and compare it with the OKR-3 Passable floor of 4 hours.
- **REQ-03 — Network share:** The G10 run shall keep the `network` journal lines so the tethering share of the drain is visible.
- **REQ-04 — Evidence only:** The OKR-3 result shall come only from the G10 stand run, not from JVM or emulator tests.
- **REQ-05 — Record:** A person shall record the result with the plan, including the battery and `dumpsys` output and journal exports.
- **REQ-06 — Shortfall:** IF the run shows less than 4 hours, THEN the record shall state the shortfall and not claim OKR-3 Passable.
- **REQ-07 — No held wakelock:** The G10 run shall record `dumpsys power` showing no held wake lock.

## Invariants & Boundaries

- Binding invariants: `INV-1` (BLE-only link), `INV-5` (explicit unavailable state; ride screen reachable), `INV-7` (no telemetry), `INV-16` (no map data on the wire).
- Must not change: E03 map, E06 network and guidance, E01–E05 artifacts, `stand-checks.md` history, `docs/journal-format-v1.md`, scripts, `:protocol`, versions, `VeloBuild.kt`; the run records evidence only.
- Boundary: the run happens after E03 lands the map and with a working Bluetooth-tethering path (the E06 evidence path: classic bond, companion «Доступ да інтэрнэту» on, Wi-Fi off at the companion, manual recovery after airplane mode).
- Boundary: JVM and the emulator do not close OKR-3; the result comes only from the two-phone stand.
- Boundary: this ticket waits for E03 and moves into E03's breakdown when E03 is sliced; it is not part of E06.
- Boundary: the measured time is compared with the OKR-3 bands Passable 4 h, Good 6 h, Excellent 8 h; the run does not claim a band it did not measure.

## Verification

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| REQ-01, REQ-02, REQ-07 | Companion at 100%, screen on, ride layout with the E03 map, link live, Bluetooth tethering active; discharge to shutdown | Shutdown time is recorded and compared with the 4-hour Passable floor; the ride layout stays; `dumpsys power` shows no held wake lock | Person on two real phones; full discharge; journal export; `dumpsys power` |
| REQ-03, REQ-05 | The same run, journal exported after shutdown | `network` journal lines are kept and show tethering active; the result, raw battery/`dumpsys` output and journal exports are recorded with the plan | Person; journal export; evidence linked from the plan |
| REQ-06 | Shutdown time below 4 hours | The record states the shortfall and does not claim OKR-3 Passable | Person reading the record |
| REQ-04 | JVM or emulator run | No JVM or emulator result is accepted as the OKR-3 answer | Record check |

Verify: a person runs the full discharge on two real phones, records the shutdown time against 4 hours, exports the `network` journal lines and `dumpsys power`, and links the evidence from the plan.

## References

- parent — none; standalone ticket in `_bmad-output/backlog/tickets.toml`, entry 4
- decision — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/epic-e06-companion-internet.md, section Notes (2026-12-25: G10/OKR-3 accepted as an open limitation; the run moves to E03/the stand with the map)
- okr — _bmad-output/prd-velocompanion/prd-velocompanion.md, section OKRs (OKR-3: Passable 4 h, Good 6 h, Excellent 8 h)
- contract — _bmad-output/initiative-velocompanion/stand-checks.md, section 5 (G10, full discharge)
- contract — docs/journal-format-v1.md, section 2.1 Events and metrics (`network` line)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
- story — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance.md, Requirements E06-REQ-26..28
- story — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md, Requirements E06-REQ-44..48
- story — _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/epic-e03-map-and-position.md, section OKRs (OKR-3)
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md, section G8 / E06 results
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-stand-run/summary.md, section G10 / OKR-3 — not run
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Request: 2026-12-25 — the owner accepted G10/OKR-3 as an open limitation for closing E06; the full discharge moves to E03/the stand with the map, and OKR-3 is not claimed achieved.
- Decision: 2026-12-25 — the owner accepted G10/OKR-3 as an open limitation and moved the full discharge to E03/separate stand together with the map; OKR-3 is not declared achieved.
- Blocked: the run waits for E03 (map) and a working tethering path; this backlog ticket moves into E03 when E03 is sliced. E03 is still unrefined and is not started here.
- Risk proposed medium: a missing or wrong run leaves OKR-3 unmeasured or falsely claimed; the map and tethering change the drain.
- Run conditions from E06 evidence: classic system bond, companion «Доступ да інтэрнэту» on, Wi-Fi off at the companion for the Bluetooth path, manual recovery after airplane mode; keep the state/journal evidence with the result.
- Evidence so far: `evidence/2026-12-25-classic-pair/summary.md`; `evidence/2026-12-25-stand-run/summary.md`; no full discharge was run.
