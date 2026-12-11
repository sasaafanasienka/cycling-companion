---
tracker_id: ""
id: 3
type: story
title: "Map band: exactly 30%, a fading top and an honest placeholder"
parent: "epic-e02-ride-screen"
covers: ["E02-REQ-56", "E02-REQ-57", "E02-REQ-58", "E02-REQ-59", "E02-REQ-60", "E02-REQ-61", "E02-REQ-62", "E02-REQ-63", "E02-REQ-64", "E02-REQ-65", "E02-REQ-66", "E02-REQ-67", "E02-REQ-68"]
okrs: []
invariants: ["INV-14", "INV-19", "E02-INV-1"]
context: ["_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone", "_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md"]
after: [1]
refined: true
hitl: false
risk: medium
---

<!-- Refined Story: flat atomic EARS clauses citing the verbatim `E02-REQ-*` ids of the epic contract, binding `INV-N`, and compact I/O verification. Verification level: both. -->

# Map band: exactly 30%, a fading top and an honest placeholder

## Description

The map band takes exactly `floor(0.30 x content height)` in every state, including an expanded status rail, fades its top 48dp into the background and, while `E03` has no renderer, shows an honest placeholder: the sunken surface, a 4% hatch, «Нет карты» and the tethering hint. The puck zone and the attribution corner stay reserved, and the band carries no handle, no chrome and no spinner past 2 s.

## Requirements

- **E02-REQ-56 — Exactly 30%:** The companion shall keep the map band at `floor(0.30 × content height)` in every state. (R33, E02-INV-1)
- **E02-REQ-57 — Reference height:** The companion shall render the map band 234dp high at a 780dp content height.
- **E02-REQ-58 — No handle:** The companion shall not offer a drag handle, a resize gesture, or a map expansion on the map band.
- **E02-REQ-59 — Fade:** The companion shall fade the top 48dp of the map band into the background colour.
- **E02-REQ-60 — Fade high contrast:** WHILE high contrast is on, the companion shall shorten the map fade to 24dp.
- **E02-REQ-61 — No chrome:** The companion shall draw no border, shadow, or corner radius on the map band.
- **E02-REQ-62 — Placeholder:** WHILE no map renderer is installed, the companion shall fill the band with an explicit placeholder state.
- **E02-REQ-63 — Placeholder content:** The companion shall render the placeholder with the sunken surface, a 4% hatch, "Нет карты", and the tethering hint.
- **E02-REQ-64 — Attribution reserved:** The companion shall reserve the bottom-right corner of the map band for attribution above the gesture bar.
- **E02-REQ-65 — Puck zone reserved:** The companion shall reserve a puck zone of radius 56dp centred at 62% of the map band height.
- **E02-REQ-66 — No spinner:** The companion shall not show a loading spinner in the map band for more than 2 s.
- **E02-REQ-67 — Last frame:** IF the link drops, THEN the companion shall keep the last map frame and keep fading its top.
- **E02-REQ-68 — No own position:** The companion shall not draw its own position in the map band outside the minimal-fallback mode. (INV-14)

## Invariants & Boundaries

- Binding invariants: `INV-14` (the companion shows its own position only in minimal-fallback), `INV-19` (the stage never covers the puck or the attribution), `E02-INV-1` (the map band is fixed at 30% of the content height).
- Must not change: the four-band total from story 1; the band takes the space it was given and adds no height.
- Must not change: `:protocol`; no tile, style or network payload crosses it (ADR-013, INV-16).
- Must not change: the speed stage and the card geometry; the fade never moves them.
- Boundary: rendering, tiles, the puck and the attribution as content are `E03`; this story owns the place, the 30%, the fade and the reserved zones.
- Boundary: the 24dp fade in high contrast is measured here; the mode switch is story 6.
- Boundary: the band keeps the last frame during a drop; the stale marks on values are story 5.

## Verification

Gates V3 and G1, level **both**. The JVM tests pin the arithmetic at any content height. The emulator screenshots and one bounds dump pin what a rendered band shows: 234dp at 780dp, the 48dp and 24dp fades, the placeholder and the two reserved zones.

| Case / ID | Input / Condition | Expected Observable Output | Check Method |
| --- | --- | --- | --- |
| E02-REQ-56, E02-REQ-57, E02-REQ-98 | 780dp content height with the rail at 32dp, then at 72dp | 234dp both times, and the expanded rail takes its 40dp from the center stage | JVM arithmetic test |
| E02-REQ-56, E02-REQ-73 | Content heights from 640dp to 900dp | `floor(0.30 x h)` exactly, and at least 73% of the band visible in every state | JVM property test |
| E02-REQ-59, E02-REQ-60, E02-REQ-61 | Normal mode, then high contrast | The top 48dp fades to the background, 24dp in high contrast, and no border, shadow or radius appears | Emulator screenshots |
| E02-REQ-62, E02-REQ-63, E02-REQ-66 | No renderer installed | The sunken surface, a 4% hatch, «Нет карты», «Тетеринг на основном телефоне», and no spinner longer than 2 s | Emulator screenshot |
| E02-REQ-64, E02-REQ-65 | Any state | The attribution corner sits bottom-right above the gesture bar, and the puck zone of radius 56dp is centred at 62% of the band | `uiautomator` bounds dump |
| E02-REQ-67 | A link drop with a last frame on screen | The last frame stays and its top keeps fading | JVM state test and an emulator screenshot |
| E02-REQ-68 | The ride screen outside minimal-fallback | No own position is drawn | JVM state test |
| E02-REQ-58 | A drag on the band | No handle, no resize and no expansion | Emulator interaction |

Verify: the emulator shows a 234dp band with a 48dp fade and the placeholder, the bounds dump reports the same height with the rail expanded, and the property test never returns a height other than `floor(0.30 x h)`.

**Done when**

- The band equals `floor(0.30 x content height)` at every measured height, including the expanded rail.
- The 48dp fade and the 24dp high-contrast fade render against the background colour, with no border, shadow or radius.
- The placeholder is a first-class state with the sunken surface, the 4% hatch, «Нет карты» and the tethering hint.
- The puck zone of radius 56dp and the attribution corner are reserved and reported by a bounds dump.
- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper.

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md, sections Requirements (Полоса карты), Boundaries
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md, sections Requirements, Seams, Assumptions (E02-AS-3)
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Colors, Layout & Spacing
- design — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md, sections Screen Bands and Layout, Map Band and Tone
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-10, AD-13
- architecture — _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md, section Decision
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-11 — the band is built as a slot with an explicit placeholder state, so `E03` installs a renderer without moving the band; the placeholder is a state, not a missing view.
- Assumption: 30% is computed after system insets (`E02-AS-3`), so 32 + 260 + 242 + 12 + 234 = 780dp holds and the expanded rail takes its 40dp from the center stage.
- Assumption: the style seam is a tone flag on the band, not a renderer, so this story can prove the fade and the reserved zones before `E03` lands.
