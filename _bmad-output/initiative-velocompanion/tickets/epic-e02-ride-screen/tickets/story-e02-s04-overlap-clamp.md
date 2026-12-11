---
tracker_id: ""
id: 4
type: story
title: "Card overlap: 27% of the map with the puck and attribution always visible"
parent: "epic-e02-ride-screen"
covers: ["E02-REQ-69", "E02-REQ-70", "E02-REQ-71", "E02-REQ-72", "E02-REQ-73", "E02-REQ-74", "E02-REQ-75"]
okrs: []
invariants: ["INV-19"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#layout--spacing", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md"]
after: [1, 3]
refined: true
hitl: false
risk: medium
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E02-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: emulator. -->

# Card overlap: 27% of the map with the puck and attribution always visible

## Description

A center-stage card may press onto the map band, but not past `floor(0.27 × band height)` — 63dp at the 780dp reference, where the PRD rounds to 64dp: the puck zone and the attribution stay visible, at least 73% of the band remains, and the clamp holds when the text grows and when the system font scale passes 1.3x. A `uiautomator` bounds dump proves the numbers on the emulator.

## Requirements

- **E02-REQ-69 — Overlap limit:** The companion shall keep card overlap at or below `floor(0.27 × map band height)`. (INV-19)
- **E02-REQ-70 — Reference overlap:** WHILE the content height is 780dp, the companion shall keep card overlap at the exact floor, 63dp.
- **E02-REQ-71 — Puck never covered:** The companion shall never cover the puck zone with a center-stage resident. (INV-19)
- **E02-REQ-72 — Attribution never covered:** The companion shall never cover the map attribution with a center-stage resident. (INV-19)
- **E02-REQ-73 — Visible map floor:** The companion shall keep at least 73% of the map band visible in every state.
- **E02-REQ-74 — Long text clamp:** WHEN a card text grows, the companion shall clamp the card at the overlap limit.
- **E02-REQ-75 — Overlap at scale:** WHILE the system font scale is above 1.3, the companion shall keep the card overlap within the limit.

## Invariants & Boundaries

- Binding invariants: `INV-19` (the stage never covers the puck, the attribution or more than 27% of the band).
- Must not change: the card geometry from story 1 (328dp, 28dp radius, height capped at 360dp, centre 48dp below the screen centre, bottom no deeper than the overlap limit below the map top); this story enforces it.
- Must not change: the puck zone and the attribution corner reserved in story 3.
- Boundary: card content and its 3 s and 8 s timers belong to `E04` and `E05`; the clamp is layout, not content.
- Boundary: the high-contrast fade and the settings sheet are story 6.

## Verification

Gate V3, level **emulator**. This story closes on the emulator, because the overlap is a bounds fact: the dump reports the card and the band, and the screenshot shows the puck and the attribution where the numbers say.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E02-REQ-69, E02-REQ-70 | A long notification card over the map at 780dp | The overlap is at or below `floor(0.27 × band)`, that is 63dp, not 64dp, at 780dp | `uiautomator` bounds dump |
| E02-REQ-71, E02-REQ-72 | The same card over the puck zone and the attribution | The puck zone of radius 56dp and the attribution corner stay uncovered | Bounds dump and an emulator screenshot |
| E02-REQ-73 | Every resident that overlaps the band | At least 73% of the band stays visible | Bounds dump |
| E02-REQ-74 | Card text that grows line by line | The card stops at the overlap limit and the text clamps inside it | Emulator screenshot series |
| E02-REQ-75 | System font scale 1.3x and 2.0x | The overlap stays inside the limit and the clamp holds | Emulator screenshots at both scales |

Verify: the bounds dump shows `cardBottom <= navTop + floor(0.27 × band)`, the ratio at or below 0.27, the puck zone and the attribution uncovered and at least 73% of the band visible, at 1.0x, 1.3x and 2.0x font scale.

**Done when**

- The overlap limit `floor(0.27 × band)` and the clamp at that same limit are enforced by one layout rule the card content cannot negotiate.
- The puck zone and the attribution stay uncovered for every resident that overlaps the band.
- The clamp holds when the text grows and at a font scale of 1.3x and 2.0x.
- A bounds dump and screenshots at the three scales are attached to the PR.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md, sections Requirements (Налезание карточки), Done when (V3)
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md, sections Requirements, Rules, edge cases and failure modes
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Layout & Spacing, Elevation & Depth
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md, sections Screen Bands and Layout, Center Stage
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, section AD-9
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md, section Decision

## Notes

- Decision: 2026-12-11 — the clamp is one layout rule with one binding number, so `E04` and `E05` never negotiate overlap: content may grow, the card does not.
- Assumption: 64dp in the PRD is the rounded 27% of 234dp; the binding value is the formula, 63dp at the 780dp reference (`E02-REQ-69`, `E02-REQ-70`), and the dump asserts the formula, so a taller screen cannot trade one for the other.
- Assumption: the emulator is connected and `uiautomator` can dump bounds; if it is absent the story stays open rather than passing on a screenshot alone.
