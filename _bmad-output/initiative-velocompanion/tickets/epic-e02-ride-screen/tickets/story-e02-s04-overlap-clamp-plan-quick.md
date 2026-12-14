# Quick review lens — e02-s04-overlap-clamp

Standalone prompt for an independent review session on the same machine. Copy everything below the line into a fresh
session (ideally a different model) and paste the findings back. It exists because no reviewer subagent was available
at the delegation depth this story was built at; the Quick lens was executed in-session, and this file is the
independent re-run.

---

You are reviewing one change in the repository `C:\DIY\cycling-companion` (Android, Kotlin, Jetpack Compose, Gradle).
Do not modify code, do not run builds or tests, do not invoke skills. Review by inspection only and return findings as
text.

## What to read first

1. `AGENTS.md` at the repository root — the project rules (device names, BLE-only link, notification zone, permissions,
   running and verifying).
2. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s04-overlap-clamp-plan.md` —
   the plan: intent, boundaries, the I/O & Edge-Case Matrix and the acceptance criteria. Everything from `## Code Map`
   down is the implementer's own account; treat the `<frozen-after-approval>` block and `**Acceptance Criteria:**` as
   the intent, and `## Implementation Notes` as claims to check, not facts.
3. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s04-overlap-clamp.md` — the
   story (`E02-REQ-69..75`, gate V3, verification level `emulator`).
4. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md`
   — section «Налезание карточки»: one limit, `floor(0.27 × band)`, 64dp is the rounded reference.
5. `_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md` — `## Layout & Spacing`
   (`card-overlap-max` 27 %, `card-overlap-reference` 64dp, `nav-visible-min-at-max-overlap` 171dp,
   `puck-zone-radius` 56dp / `puck-zone-center` 0.62) and `## Elevation & Depth`.
6. `_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md` — `## Screen Bands and Layout`
   rules 3–6 and `## Center Stage` rules 2 and 6, plus the `notification-long-text` state row.
7. `_bmad-output/arch-velocompanion/arch-velocompanion.md` — AD-9 (one centre-stage resident, 27 %), and INV-19.

## The change under review

Baseline `6a37077693e051aba5c9fbfba417e7073f2eadb2` (branch `feat/e02-s03-map-band`, nothing committed).

Produce the diff yourself:

```powershell
cd C:\DIY\cycling-companion
git diff 6a37077693e051aba5c9fbfba417e7073f2eadb2 -- companion/src
git status --porcelain
```

New files (untracked; read them in full):

- `companion/src/main/kotlin/com/velocompanion/companion/ride/CardOverlap.kt`
- `companion/src/test/kotlin/com/velocompanion/companion/ride/CardOverlapTest.kt`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s04-overlap-clamp-plan.md`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/screenshots/e02-s04-long-text-*.png`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/screenshots/e02-s04-long-text-*.json`

Modified: `ride/BandLayout.kt`, `ride/ui/CenterStageSlot.kt`, `ride/ui/RideScreen.kt`, `ui/RideActivity.kt`,
`ui/theme/VeloTokens.kt`, and their tests.

## What to look for

- Unmet requirements, invariants, or acceptance criteria, citing the `E02-REQ-*` / `INV-*` ids.
- A second overlap limit: anything that reads 64dp (`CARD_OVERLAP_MAX_DP`) as a limit instead of the formula, or a
  place where the 27 % is applied outside `CardOverlap`.
- A path where the drawn card can reach the puck circle (r=56dp at 62 % of the band) or the attribution box
  (96×14dp above `navigationBars + 8dp`), at any content height or navigation inset.
- A path where the card can grow past its budget — content that outvotes `cardMaxHeightDp` — or where a card can land
  shallower than the rule allows for no reason.
- Whether the 73 % visible floor still follows from the limit, and whether any state (expanded rail, media strip, high
  contrast, 640dp screen, font scale 1.3×/2.0×) can move the band or the limit.
- Broken project rules, and bugs in the layout arithmetic (rounding, `Int` division, negative placement).
- Whether the emulator evidence in the plan's `## Implementation Notes` actually says what the numbers in
  `screenshots/e02-s04-long-text-*.json` say. The dumps are `uiautomator` XML with `resource-id`
  `map-band`, `map-puck-zone`, `map-attribution` and `stage-card`; the window is 945 × 2185 px at density 420
  (2.625 px/dp) and 945 × 1817 px for the 640dp case.

Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list
of findings only — no severity, priority, or ranking.
