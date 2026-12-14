# Quick review lens — e02-s03-map-band

Standalone prompt for an independent review session on the same machine. Copy everything below the line into a fresh session (ideally a different model) and paste the findings back. It exists because no reviewer subagent was available at the delegation depth this story was built at; the Quick lens was executed in-session, and this file is the independent re-run.

---

You are reviewing one change in the repository `C:\DIY\cycling-companion` (Android, Kotlin, Jetpack Compose, Gradle). Do not modify code, do not run builds or tests, do not invoke skills. Review by inspection only and return findings as text.

## What to read first

1. `AGENTS.md` at the repository root — the project rules (device names, BLE-only link, notification zone, permissions, running and verifying).
2. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s03-map-band-plan.md` — the plan: intent, boundaries, the I/O & Edge-Case Matrix and the acceptance criteria. Everything from `## Code Map` down is the implementer's own account; treat the `<frozen-after-approval>` block and `**Acceptance Criteria:**` as the intent, and the `## Implementation Notes` as claims to check, not facts.
3. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s03-map-band.md` — the story (E02-REQ-56..68, gates V3 and G1, verification level `both`).
4. `_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md` — `## Screen Bands and Layout` (rules 4–6) and `## Map Band and Tone`, plus the `high-contrast` state row.
5. `_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md` — `## Layout & Spacing` (nav-height, nav-fade-height, puck-zone-radius), `navigation` / `nav-band` components, `## Elevation & Depth`, `## Accessibility` (attribution 4.5:1).
6. `_bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md` — what belongs to `E03` and why no tile or network payload exists in `:protocol`.
7. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md` — the band contract and `E02-AS-3` (`30% × content height` after system insets).

## The change under review

Baseline `ade1dde4e8bea5e1b36870ebfb95d518c9b6e53b` (branch `feat/e02-s02-slot-seam`, nothing committed).

Produce the diff yourself:

```powershell
cd C:\DIY\cycling-companion
git diff ade1dde4e8bea5e1b36870ebfb95d518c9b6e53b -- companion/src
git status --porcelain
```

New files (untracked; read them in full):

- `companion/src/main/kotlin/com/velocompanion/companion/ride/MapBandRule.kt`
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MapBandSlot.kt` (replaces the deleted `MapBandPlaceholder.kt`)
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/TestTags.kt`
- `companion/src/test/kotlin/com/velocompanion/companion/ride/MapBandStateTest.kt`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s03-map-band-plan.md`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/screenshots/e02-s03-map-band-*.png`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/screenshots/e02-s03-bounds-*.json`

Each bounds dump was exported by deleting `/sdcard/u.json` and the local copy first, then polling for a fresh `uiautomator dump`; the three dumps are distinct files, and the `rail-expanded` one differs from `normal` by the speed node's +105px shift and the extra «Связи нет · 0 с» node.

## What to look for

Report unmet requirements, invariants or acceptance criteria (cite the traced `E02-REQ-*` / `INV-*` ids), broken project rules, and bugs. Each finding: the location, what goes wrong, and the evidence you checked against the surrounding code. Output a Markdown list of findings only — no severity, priority or ranking.

Specific questions worth answering, in the order the story asks them:

1. Is the band exactly `floor(0.30 × contentHeight)` in every state, including the expanded rail and the strip — and does anything in the diff let the band move or take height it was not given? Does its top stay put when the rail expands or the strip appears?
2. Are the fade heights 48dp and 24dp driven by one token and one source of truth, or can two copies drift? Is the fade drawn *above* the placeholder text so the text does not wash out, and does it stay clear of the puck circle?
3. Are the puck zone (radius 56dp, centre at 62% of the band) and the attribution corner (8dp from the end, 8dp above the navigation inset, `nav-attribution` 11sp/14sp) actually reserved — i.e. does the placeholder text end above the circle, and can any drawn element land inside either zone? Check the low-screen arithmetic (192dp band) as well as 234dp.
4. Is the hatch exactly 4% of the area in both modes — the step derived from the token and the stroke, not hard-coded? Do 2dp lines keep 4%?
5. Is the placeholder honest: `surface-sunken`, hatch, «Нет карты», «Тетеринг на основном телефоне» verbatim from EXPERIENCE.md, no spinner anywhere, no simulated map, no chrome (border, shadow, radius, handle)?
6. Are the four band states (no position, no internet, link drop with a last frame, incompatible versions) separated correctly between `E02` and `E03` — does anything in `:protocol`, the renderer or the tiles appear in this change? Does the link drop keep the last frame and the fade, and does an incompatible version leave the band alone?
7. Does the band draw its own position anywhere (INV-14)? Is `minimal-fallback` mentioned only as a rule that something else enables?
8. Do the JVM tests cover every row of the plan's I/O & Edge-Case Matrix, and does any test assert something weaker than the requirement it names? Check the two new test files and the changed one line by line against the matrix.
9. Do the screenshots and the bounds dumps support what the Implementation Notes claim — 234dp at 780dp, identical rectangles in the expanded-rail and high-contrast runs, the puck centre at 62%, the attribution 8dp above the gesture bar? Read the JSON dumps and state the arithmetic you get from them (`density = 420dpi → 2.625 px/dp`, status-bar inset 137px).
10. Does the change keep the debug fake in `src/debug` only, add no Gradle dependency, leave `verification-metadata.xml` and existing theme tokens untouched, and avoid touching the center-stage seam beyond the `highContrast` pass-through?
