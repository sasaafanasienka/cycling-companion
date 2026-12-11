---
tracker_id: ""
id: 5
type: story
title: "Stale in 3 s and a clean ride end"
parent: "epic-e02-ride-screen"
covers: ["E02-REQ-101", "E02-REQ-102", "E02-REQ-103", "E02-REQ-104", "E02-REQ-105", "E02-REQ-106", "E02-REQ-107", "E02-REQ-108", "E02-REQ-109", "E02-REQ-110", "E02-REQ-111"]
okrs: []
invariants: ["INV-8", "INV-9"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#colors", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#no-data-and-stale", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md"]
after: [1]
refined: true
hitl: false
risk: high
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E02-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both. -->

# Stale in 3 s and a clean ride end

## Description

Values go stale exactly 3 s after the last applied frame, and the mark is three channels at once: the stale token, a 2dp diagonal hatch and the «УСТАРЕЛО» chip in the status rail; the last value stays in place and the first fresh frame removes all three. `ride_control(end)` empties the live values and clears the marks, so the previous ride never reads as the current one.

## Requirements

- **E02-REQ-101 — Stale after 3 s:** WHEN no telemetry frame arrives for 3 s, the companion shall mark every displayed ride value stale. (INV-8)
- **E02-REQ-102 — Stale colour:** WHILE a ride value is stale, the companion shall render the last value in the stale token.
- **E02-REQ-103 — Stale hatch:** WHILE a ride value is stale, the companion shall add a 2dp diagonal hatch below the value.
- **E02-REQ-104 — Stale chip:** WHILE ride values are stale, the companion shall show the "УСТАРЕЛО" chip in the status rail.
- **E02-REQ-105 — Not colour only:** The companion shall mark stale values with colour, hatch, and the word together.
- **E02-REQ-106 — Clear on fresh:** WHEN a fresh telemetry frame arrives, the companion shall remove every stale mark.
- **E02-REQ-107 — Keep last value:** WHILE a ride value is stale, the companion shall keep showing the last received value.
- **E02-REQ-108 — No block on drop:** IF the BLE link drops, THEN the companion shall keep the ride layout interactive without a blocking dialog. (INV-9)
- **E02-REQ-109 — End clears values:** WHEN `ride_control(end)` arrives, the companion shall clear every live value and hide the previous ride. (R6)
- **E02-REQ-110 — End state:** WHEN the ride ends, the companion shall keep stage A and the metrics row visible.
- **E02-REQ-111 — End clears stale:** WHEN the ride ends, the companion shall stop marking values stale.

## Invariants & Boundaries

- Binding invariants: `INV-8` (every displayed ride value is marked stale after 3 s without a frame), `INV-9` (a link drop leaves the ride screen usable and opens no dialog).
- Must not change: the stage rule; a stale value changes colour and marks, never size.
- Must not change: the 32dp rail height; the chip appears without moving the bands.
- Must not change: how the primary ends a ride; this story reacts to the `ride_control` frame and owns no session control.
- Boundary: the gap itself is produced by the source; the screen counts 3 s from the last applied frame (`E02-AS-1`).
- Boundary: the awaiting-data dash is story 7 and never shares a value with the stale mark.
- Waits on the stand: `G4` on a real GATT drop stays open until two phones exist (`E02-AS-5`).

## Verification

Gates G4 and V5, level **both**. The threshold is a JVM fact on an injected clock, the marks are an emulator fact in a screenshot pair, and the real drop is a stand fact that stays open.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E02-REQ-101, E02-REQ-107 | Injected clock at 2.9 s, then at 3.0 s past the last frame | Nothing at 2.9 s; every displayed value is stale at 3.0 s and the last value is still shown | JVM test on an injected clock |
| E02-REQ-102, E02-REQ-103, E02-REQ-104, E02-REQ-105 | A value that went stale | The stale token, a 2dp diagonal hatch under the value, the «УСТАРЕЛО» chip in the rail: colour, hatch and word together | Emulator screenshot test |
| E02-REQ-106 | A fresh frame after a stale period | Every mark is gone and the value looks live again with no size change | JVM test and an emulator screenshot |
| E02-REQ-108 | A GATT drop | The ride layout stays interactive and no dialog opens | JVM state test |
| E02-REQ-109, E02-REQ-110, E02-REQ-111 | `ride_control(end)` | Speed `0`, time `0:00`, distance `0,0 км`, average `0,0`; stage A and the metrics row stay; no stale mark remains | JVM test and an emulator screenshot |

Verify: the injected clock marks every value stale at 3.0 s and never at 2.9 s, the first fresh frame clears all three marks, the screenshot pair shows the dash state and the stale state apart, and `ride_control(end)` leaves `0`, `0:00` and `0,0 км` with no mark.

**Done when**

- The 3 s threshold is proven on an injected clock, and the screenshot test shows colour, hatch and word together.
- The first fresh frame clears the colour, the hatch and the chip without changing any value size.
- `ride_control(end)` clears the four live values, keeps stage A and the metrics row, and leaves no stale mark.
- The layout stays interactive through a drop, with no dialog, toast or overlay.
- `G4` on a real GATT drop is recorded as open until two phones exist (`E02-AS-5`).
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md, sections Requirements (Stale и конец поездки), Done when (G4, V5)
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md, sections Requirements, Instrumentation, Open questions (E02-OQ-2)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, section Colors
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md, sections No Data and Stale, State Patterns
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-10
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, section Decision

## Notes

- Decision: 2026-12-11 — the 3 s count starts at the last applied frame, so a late frame cannot extend the live window by more than one frame interval (`E02-AS-1`).
- Decision: 2026-12-11 — «Нет данных» and «Устарело» never share a value: a value that was never live shows the dash of story 7 and cannot be stale (`E02-REQ-159`).
- Extra check beyond the criteria (high risk): run the stale test with a `ride_control(end)` arriving inside the 3 s window, so an ended ride cannot be marked stale afterwards.
