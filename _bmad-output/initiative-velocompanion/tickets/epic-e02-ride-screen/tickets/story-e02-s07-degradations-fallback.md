---
tracker_id: ""
id: 7
type: story
title: "Explicit degradations and minimal-fallback by one tap"
parent: "epic-e02-ride-screen"
covers: ["E02-REQ-132", "E02-REQ-133", "E02-REQ-134", "E02-REQ-135", "E02-REQ-136", "E02-REQ-137", "E02-REQ-138", "E02-REQ-139", "E02-REQ-140", "E02-REQ-141", "E02-REQ-142", "E02-REQ-159", "E02-REQ-160"]
okrs: []
invariants: ["INV-5", "INV-9", "INV-14", "E02-INV-4"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md", "_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md", "AGENTS.md"]
after: [1, 5]
refined: true
hitl: false
risk: medium
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E02-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both. -->

# Explicit degradations and minimal-fallback by one tap

## Description

A denied permission or an unavailable capability shows its own line with one 48dp action and leaves the ride screen reachable, never a dead control. Before the first frame each value is an em dash in the muted token, and the `minimal-fallback` mode turns on only when the rider taps the button in the 72dp expanded rail, where every ride value stays stale while it runs.

## Requirements

- **E02-REQ-132 — Denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride layout reachable. (INV-5)
- **E02-REQ-133 — Denied content:** The companion shall name what the rider loses in a denied state and offer one 48dp action.
- **E02-REQ-134 — Unavailable:** IF a capability is unavailable on the device, THEN the companion shall show the reason instead of a dead control.
- **E02-REQ-135 — Zeros before data:** WHEN the ride layout becomes visible, the companion shall show 0, 0:00, and 0,0 km before the first frame.
- **E02-REQ-136 — Awaiting data:** IF no telemetry frame arrives within 1 s, THEN the companion shall render each ride value as an em dash in the muted token.
- **E02-REQ-159 — Never both:** The companion shall never mark one ride value as awaiting data and stale at once.
- **E02-REQ-160 — Plain dash:** The companion shall render the awaiting-data dash without a hatch, a chip, or the stale colour, at 7:1 contrast or higher.
- **E02-REQ-137 — No link at start:** WHILE the link is down at startup, the companion shall show the expanded rail and keep the layout intact.
- **E02-REQ-138 — Fallback offered:** WHILE the link is down longer than 5 s, the companion shall offer the fallback button and not enable the mode. (INV-14, E02-INV-4)
- **E02-REQ-139 — Fallback by tap:** WHEN the rider taps the fallback button, the companion shall toggle the mode and show the state in the status rail. (E02-INV-4)
- **E02-REQ-140 — Fallback no metrics:** WHILE the minimal-fallback mode is on, the companion shall keep every ride value stale. (INV-14, INV-15)
- **E02-REQ-141 — Fallback denied:** IF the location permission is denied, THEN the companion shall disable the fallback button and show the reason.
- **E02-REQ-142 — Fallback label:** The companion shall label the fallback position as "GPS телефона на руле".

## Invariants & Boundaries

- Binding invariants: `INV-5` (a denied permission shows an explicit state and keeps the ride screen reachable), `INV-9` (no blocking dialog over the ride screen), `INV-14` (the companion shows its own position only in minimal-fallback), `E02-INV-4` (only a rider tap enables minimal-fallback).
- Must not change: no runtime permission is requested here; `E01` onboarding owns requests and this story only renders what the gateway reports.
- Must not change: the map band stays 30%; the expanded rail takes its 40dp from the center stage.
- Must not change: the mode is never enabled or disabled by the link state (ADR-007).
- Boundary: own position under `minimal-fallback` is `E03`; this story shows the label and keeps the values stale.
- Boundary: the dash is a per-value state and never shares a value with the stale mark.
- Waits on the stand: a permission denied on a live system stays open until two phones exist.

## Verification

Gates V2 and G4, level **both**. Fake capabilities drive the denied and unavailable states on the JVM, the screenshot pair separates the dash from the stale mark, and the live denial stays a stand line.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E02-REQ-132, E02-REQ-133 | Denied location and denied Bluetooth on fake capabilities | The denied state names what the rider loses, offers one 48dp action, and the ride layout stays reachable | JVM test |
| E02-REQ-134 | A device without the capability | The reason is shown instead of a dead control | JVM test |
| E02-REQ-135 | The layout becomes visible | `0`, `0:00` and `0,0 км` before the first frame | JVM test and an emulator screenshot |
| E02-REQ-136, E02-REQ-160 | No frame within 1 s | Each value becomes «—» in the muted token, without hatch, chip or the stale colour, at 7:1 or higher | Emulator screenshot test and a contrast measurement |
| E02-REQ-159 | A value that awaits data, then a value that went stale | No value carries both marks, and the dash clears before a stale mark can appear | JVM state test and a screenshot pair |
| E02-REQ-137, E02-REQ-138 | No link at startup, then 6 s without a link | The expanded rail with the layout intact; the fallback button offered after 5 s with the mode still off | JVM test and an emulator screenshot |
| E02-REQ-139 | A tap on the fallback button, then a second tap | The mode toggles and the rail shows its state | JVM test |
| E02-REQ-140 | The mode on | Every ride value stays stale and no value is computed from the fallback fix | JVM test |
| E02-REQ-141, E02-REQ-142 | Location denied while the mode is offered | The button is disabled with the reason, and the label reads «GPS телефона на руле» | JVM test and an emulator screenshot |

Verify: fake capabilities produce the denied and unavailable states with one action each, the screenshot pair shows the dash without hatch or chip against the stale mark, and two taps on the fallback button toggle the mode while every value stays stale.

**Done when**

- A denied permission and an unavailable capability each show a named loss with one 48dp action, and the ride layout stays reachable.
- Before the first frame the values are `0`, `0:00` and `0,0 км`; after one second without a frame they are «—» in the muted token, without hatch, chip or the stale colour.
- No value is ever marked as awaiting data and stale at the same time.
- The fallback button appears after 5 s without a link without enabling the mode; a tap toggles it and the rail shows the state.
- While `minimal-fallback` runs, every ride value stays stale and no value comes from the fallback fix.
- A denied location leaves the fallback button disabled with its reason.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md, sections Requirements (Деградации и minimal-fallback), Boundaries
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md, sections Requirements, Rules, edge cases and failure modes, Open questions (E02-OQ-2), Assumptions
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Colors, Components
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md, sections No Data and Stale, State Patterns, Interaction Primitives
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-11
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md, section Decision
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md, section Decision
- policy — AGENTS.md, sections Policy, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-11 — the fallback mode is a rider decision and never a reaction to the link: it is offered after 5 s without a link and toggled only by a tap (ADR-007, `E02-INV-4`).
- Decision: 2026-12-11 — «Нет данных» is a plain «—» in `colors.textMuted`; the token must exist at 7:1, and the story fails if the palette cannot supply it (E02-OQ-2).
- Assumption: permission requests stay in `E01` onboarding; this story consumes `Granted`, `Denied(reason)` and `Unavailable` from the platform facade and calls no request API (ADR-011).
