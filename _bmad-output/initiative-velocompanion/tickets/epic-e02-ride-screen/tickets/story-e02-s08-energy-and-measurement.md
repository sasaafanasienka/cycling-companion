---
tracker_id: ""
id: 8
type: story
title: "Energy envelope, first frame and the draw journal"
parent: "epic-e02-ride-screen"
covers: ["E02-REQ-143", "E02-REQ-144", "E02-REQ-145", "E02-REQ-146", "E02-REQ-147", "E02-REQ-148", "E02-REQ-149", "E02-REQ-150", "E02-REQ-151", "E02-REQ-152"]
okrs: ["OKR-2", "OKR-3", "OKR-4"]
invariants: ["INV-7"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md", "_bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md", "AGENTS.md"]
after: [1, "1.9"]
refined: true
hitl: false
risk: medium
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E02-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both. -->

# Energy envelope, first frame and the draw journal

## Description

The screen keeps its energy envelope and makes itself measurable: no layout timer faster than 1 Hz, no map redraw while the screen is off, a drawn frame within 32ms, and one line per applied frame in the session journal (`draw`, `first_draw`, `stage`, `settings`, `overlap`). `OKR-2`, `OKR-4` and `G10` are read from that journal once the two-phone stand exists.

## Requirements

- **E02-REQ-143 — No sub-second timers:** The companion shall not schedule a ride-layout timer more often than once per second. (AD-10)
- **E02-REQ-144 — No redraw when off:** WHILE the screen is off, the companion shall not redraw the map band. (AD-10)
- **E02-REQ-145 — Draw in step:** WHEN a telemetry frame is applied, the companion shall draw the new values within 32ms.
- **E02-REQ-146 — Draw journal:** WHEN a telemetry frame is applied, the companion shall journal one `draw` line with the sample and draw timestamps. (OKR-2)
- **E02-REQ-147 — Pixel latency:** The companion shall keep the p95 sample-to-draw latency at 2000 ms or lower. (OKR-2)
- **E02-REQ-148 — First draw journal:** WHEN the ride screen draws its first ride value, the companion shall journal `first_draw` with `sinceStart`. (OKR-4)
- **E02-REQ-149 — First draw budget:** The companion shall keep `first_draw.sinceStart` at 8 s or lower. (OKR-4)
- **E02-REQ-150 — Stage journal:** WHEN the speed stage changes, the companion shall journal the change with the resident kind.
- **E02-REQ-151 — Journal extension:** The companion shall extend the session journal format with the draw, stage, and settings events and keep the golden-line test green. (ADR-014)
- **E02-REQ-152 — Battery run:** The companion shall hold the ride layout through the G10 discharge run without a wakelock. (OKR-3)

## Invariants & Boundaries

- Binding invariants: `INV-7` (measurement stays local: a journal on the device, no telemetry).
- Must not change: the journal format; new events extend it and the golden line stays byte-identical (ADR-014).
- Must not change: nothing leaves the device; no analytics, no crash reporting, no network.
- Must not change: the draw path itself; this story measures it and keeps it inside 32ms.
- Boundary: `G10`, the p95 on air and the cold-start first frame need two phones (`E02-AS-5`).
- Boundary: the stage change events come from the arbitration of story 1; this story journals them.
- Waits on the stand: `G10`, `OKR-2` p95 and `OKR-4` first frame stay open until two phones exist.

## Verification

Gates OKR-2 and OKR-4, level **both**. The journal is a JVM fact: injected frames and an injected clock produce every line, and the golden-line test holds the format. The emulator run shows the same lines written by the running app; the three bands need the air and a battery.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E02-REQ-143 | Any ride layout state | No layout timer runs more often than once per second | JVM test on an injected clock |
| E02-REQ-144 | The screen off | The map band is not redrawn | JVM test on a fake lifecycle |
| E02-REQ-145 | A frame applied | The new values are drawn within 32ms | JVM test on an injected clock |
| E02-REQ-146, E02-REQ-147 | Frames applied over 20 minutes of injected time | One `draw` line per applied frame with `sampleAt`, `drawAt` and `latencyMs`, and a p95 at or below 2000ms | JVM test and journal replay |
| E02-REQ-148, E02-REQ-149 | The first ride value drawn | One `first_draw` line with `sinceStart`, and the 8000ms budget holds in the replay | JVM test |
| E02-REQ-150 | A stage change | One `stage` line carrying the resident kind | JVM test |
| E02-REQ-151 | The new events added to the format | The golden-line test still passes and the line layout is unchanged | Golden-line test |
| E02-REQ-152 | The G10 discharge run | The layout holds through the run with no wakelock; the run itself waits for the stand | Stand, recorded as open |

Verify: the journal replay from injected frames yields one `draw` line per frame, one `first_draw` with `sinceStart`, a `stage` line per change and a byte-identical golden line; no timer runs faster than 1 Hz and no map redraw happens with the screen off.

**Done when**

- The journal carries `draw`, `first_draw`, `stage`, `settings` and `overlap` lines, and the golden-line test is green with the same line layout.
- Every applied frame is drawn within 32ms and the p95 replay stays at or below 2000ms on injected data.
- `first_draw.sinceStart` is recorded and the budget appears as a test, not as a comment.
- No layout timer runs faster than 1 Hz and the map band is not redrawn with the screen off.
- `G10`, the p95 on air and the cold-start first frame are recorded as open with their reason (`E02-AS-5`).
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md, sections Requirements (Энергия, первый кадр и замеры), Done when (G10, OKR-2, OKR-4)
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md, sections Instrumentation, Product specifics
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-10, AD-14, Журнал сессии: два писателя, один формат, Энергетический конверт
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md, sections Decision, Verification
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md, section Screen Bands and Layout
- policy — AGENTS.md, sections Policy, Running and verifying

## Notes

- Decision: 2026-12-11 — the journal is the only measurement surface: no analytics, no crash reporting, no network (`INV-7`, `A-8`).
- Assumption: the session journal and its format arrive with `E01` story 9; the epic gate keeps this story behind that epic, so it extends the format instead of starting a second one.
- Assumption: the emulator confirms that the running app writes the lines; the numbers that need the air, the sun and a battery are read on two phones.
- Decision: 2026-12-16 — the E02 epic gate was dropped; this story now names E01 story 9 directly in `after` (`1.9`) because it extends the session journal format.
