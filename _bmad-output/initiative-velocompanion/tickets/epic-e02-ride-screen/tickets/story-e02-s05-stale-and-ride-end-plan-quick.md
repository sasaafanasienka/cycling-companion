# Quick review lens — e02-s05-stale-and-ride-end

Standalone prompt for an independent review session on the same machine. Copy everything below the line into a fresh
session (ideally a different model) and paste the findings back. It exists because no reviewer subagent was available
at the delegation depth this story was built at; the Quick lens was executed in-session, and this file is the
independent re-run.

---

You are reviewing one change in the repository `C:\DIY\cycling-companion` (Android, Kotlin, Jetpack Compose, Gradle).
Do not modify code, do not run builds or tests, do not invoke skills. Review by inspection only and return findings as
text.

## What to read first

1. `AGENTS.md` at the repository root — the project rules (device names, BLE-only link, notification zone, permissions, running and verifying).
2. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s05-stale-and-ride-end-plan.md`
   — the plan: intent, boundaries, the I/O & Edge-Case Matrix and the acceptance criteria. Everything from `## Code Map`
   down is the implementer's own account; treat the `<frozen-after-approval>` block and `**Acceptance Criteria:**` as
   the intent, and `## Implementation Notes` as claims to check, not facts.
3. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s05-stale-and-ride-end.md` —
   the story (`E02-REQ-101..111`, gates V5 and G4, verification level `both`).
4. `_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md` — `stale-mark`, `stale-chip`, `no-data` tokens and the Colors section.
5. `_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md` — `## No Data and Stale`, `## Accessibility Floor`, the `stale-values`, `link-lost`, `ride-ended` state rows.
6. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md` — sections `Stale и конец поездки`, `Rules, edge cases and failure modes`, `Instrumentation`.
7. `_bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md`, `ADR-014-di-state-and-test-seams.md`, and `_bmad-output/arch-velocompanion/arch-velocompanion.md` sections AD-7, AD-10, AD-14.

## The change under review

Baseline `4ecd33dc3eae7f3905450f12892f8a4a11736b20` (branch `feat/e02-s05-stale-and-ride-end`, nothing committed).

Produce the diff yourself:

```powershell
cd C:\DIY\cycling-companion
git diff 4ecd33dc3eae7f3905450f12892f8a4a11736b20 -- companion primary
git status --porcelain
```

New files (untracked or staged, read them in full):

- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/StaleHatch.kt`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s05-stale-and-ride-end-plan.md`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/screenshots/e02-s05-*`

Modified: `ride/RideFrameSource.kt`, `ride/CompanionRideFeed.kt`, `ride/CenterStageArbiter.kt`, `ride/RideSession.kt`, `ride/RideUiState.kt`, `ride/StatusRail.kt`, `ride/ui/{SpeedBand,MetricsRow,CenterStageSlot,RideScreen}.kt`, `ui/RideActivity.kt`, `ui/theme/VeloTokens.kt`, the debug initializer/fake, the primary theme mirror, and their tests.

## What to look for

- Unmet requirements, invariants, or acceptance criteria, citing the `E02-REQ-*` / `INV-*` ids.
- The 3 s stale threshold from the last applied frame on the injected clock: does it mark every value stale at 3.0 s and never at 2.9 s, including when a frame arrives off the 1 Hz ticker phase; does a fresh frame clear colour, hatch and chip; are the last values kept; is the dash never stale?
- Ride end: does `ride_control(end)` reach the screen through the seam, clear the four live values to `0`, `0:00`, `0,0 км`, `0,0`, hide the previous ride, reset to stage A and the metrics row even under a full-size card, and stop stale marking (including an end inside the 3 s window)?
- The link-drop state: is the layout still interactive with no dialog/blocking state, and does the stale chip still appear when the link is down?
- Visual contract: stale colour, the 2dp diagonal hatch below metric values (2dp rule, 45°, 8/4dp pattern), the 24dp «УСТАРЕЛО · N с» rail chip, no layout/size/position movement, rail stays 32dp (72dp only for no-link), no hatch/chip/stale colour on the dash.
- Broken project rules: no telemetry, no new dependencies, no `:protocol`/primary behaviour changes beyond the parity mirror, debug/fake code absent from release, only `gradlew.bat`.
- Whether the JVM tests and emulator artifacts in the plan actually support what the plan claims.

Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list of findings only — no severity, priority, or ranking.
