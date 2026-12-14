# Quick review lens — e02-s02-slot-seam

Standalone prompt for an independent review session on the same machine. Copy everything below the line into a fresh session (ideally a different model) and paste the findings back. It exists because no reviewer subagent was available at the delegation depth this story was built at; the Quick lens was executed in-session, and this file is the independent re-run.

---

You are reviewing one change in the repository `C:\DIY\cycling-companion` (Android, Kotlin, Jetpack Compose, Gradle). Do not modify code, do not run builds or tests, do not invoke skills. Review by inspection only and return findings as text.

## What to read first

1. `AGENTS.md` at the repository root — the project rules (device names, BLE-only link, notification zone, permissions, verification policy).
2. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s02-slot-seam-plan.md` — the plan: intent, boundaries, the I/O & Edge-Case Matrix and the acceptance criteria. Everything from `## Code Map` down is the implementer's own account; treat the `<frozen-after-approval>` block and `**Acceptance Criteria:**` as the intent.
3. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s02-slot-seam.md` — the story (13 requirements, gate V2, verification level `both`).
4. `_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md` (Layout & Spacing, Components) and `EXPERIENCE.md` (Center Stage, Media Player, Screen Bands) — the layout and timing contract.
5. `_bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md`, `ADR-009-notification-zone-payload.md`, `ADR-014-di-state-and-test-seams.md`, and `_bmad-output/arch-velocompanion/arch-velocompanion.md` sections AD-8, AD-9, AD-14 and the G2 vector table.
6. `protocol/SCHEMA-v1.md`, section `notification`.

## The change under review

Baseline `ad29c1e4f39664597a460e2ab8e4c294dae4a3ba` (branch `feat/e02-s01-ride-shell`, nothing committed).

Produce the diff yourself:

```powershell
cd C:\DIY\cycling-companion
git diff ad29c1e4f39664597a460e2ab8e4c294dae4a3ba
git status --porcelain
```

New files (untracked; read them in full):

- `companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt`
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MediaStripBand.kt`
- `companion/src/test/kotlin/com/velocompanion/companion/notifications/NotificationResidentReaderTest.kt`
- `companion/src/test/kotlin/com/velocompanion/companion/ride/ResidentSeamTest.kt`
- `protocol/src/test/kotlin/com/velocompanion/protocol/NotificationEventTest.kt`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/screenshots/e02-s02-*.png`

## What to look for

Report unmet requirements, invariants or acceptance criteria (cite the traced `E02-REQ-*` / `INV-*` ids), broken project rules, and bugs. Each finding: the location, what goes wrong, and the evidence you checked against the surrounding code. Output a Markdown list of findings only — no severity, priority or ranking.

Specific questions worth answering, in the order the story asks them:

1. Is `ResidentRequest` still the only way into the stage, and does the stage read neither the source nor a kind identifier when it draws?
2. Can a kind the stage was not told about take the stage, and can a new kind be added without editing `CenterStageSlot` or the arbitration algorithm?
3. Does the speed stage depend only on the resident's size class, never on its kind?
4. With the strip visible: 68 dp reserved, map still 30 %, metrics +68 dp, bands summing to the content height. Does the strip hide within 120 ms under a full-size card, and does the scene avoid owning the strip's return timer?
5. `event = call (5)`: does the payload, the schema line and the golden vector agree, and does a reader that does not know 5 fall back to `posted` at 800 and count `unknown_event`? Does anything in `:protocol` reach beyond the new value?
6. Is the debug strip wiring confined to the debug path, and is `:protocol` still free of Android, I/O, clocks and logs?
