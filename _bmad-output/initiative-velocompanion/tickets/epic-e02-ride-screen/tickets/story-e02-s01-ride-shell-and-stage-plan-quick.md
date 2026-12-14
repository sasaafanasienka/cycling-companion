# Quick review lens — e02-s01-ride-shell-and-stage

Standalone prompt for an independent review session on the same machine. Copy everything below the line into a fresh session (ideally a different model) and paste the findings back.

---

You are reviewing one change in the repository `C:\DIY\cycling-companion` (Android, Kotlin, Jetpack Compose, Gradle). Do not modify code, do not run builds or tests, do not invoke skills. Review by inspection only and return findings as text.

## What to read first

1. `AGENTS.md` at the repository root — the project rules (device names, BLE-only link, notification zone, permissions, verification policy).
2. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s01-ride-shell-and-stage-plan.md` — the plan: intent, boundaries, the I/O & Edge-Case Matrix and the acceptance criteria. Everything below `## Code Map` is the implementer's own account; treat the `<frozen-after-approval>` block and `**Acceptance Criteria:**` as the intent.
3. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s01-ride-shell-and-stage.md` — the story (73 requirements, gates V1 and V2, verification level `both`).
4. `_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md` — tokens: colours, typography, sizes, spacing, radii, opacities.
5. `_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md` — bands, speed stages, center stage, timings, microcopy (must be quoted verbatim).
6. `_bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md`, `ADR-009-notification-zone-payload.md`, `ADR-014-di-state-and-test-seams.md`, and `_bmad-output/arch-velocompanion/arch-velocompanion.md` sections AD-7, AD-9, AD-10, AD-11, AD-14.

## The change under review

Baseline `4d2a9077bb7a08449f4f3807090968e3eb0bf629` (branch `feat/ux-companion-layout`, nothing committed).

Produce the diff yourself:

```powershell
cd C:\DIY\cycling-companion
git diff 4d2a9077bb7a08449f4f3807090968e3eb0bf629 -- companion
git status --porcelain
```

New files (all untracked, read them in full):

- `companion/src/main/kotlin/com/velocompanion/companion/ui/theme/VeloTokens.kt`, `Contrast.kt`, `Theme.kt`, `PlatformTypeface.kt`
- `companion/src/main/kotlin/com/velocompanion/companion/ride/` — `Resident.kt`, `CenterStageArbiter.kt`, `SpeedStage.kt`, `BandLayout.kt`, `RideMetrics.kt`, `StatusRail.kt`, `RideUiState.kt`, `RideFrameSource.kt`, `RideSourceProvider.kt`, `RideSession.kt`
- `companion/src/debug/kotlin/com/velocompanion/companion/ride/FakeRideFrameSource.kt` and `.../app/DebugRideInitializer.kt` — debug-only wiring, must not exist in release
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/` — `RideScreen.kt`, `StatusRailBand.kt`, `SpeedBand.kt`, `CenterStageSlot.kt`, `MetricsRow.kt`, `MapBandPlaceholder.kt`, `Motion.kt`
- `companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt`
- `companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt`
- `companion/src/debug/AndroidManifest.xml`
- `companion/src/test/kotlin/com/velocompanion/companion/ride/` and `.../ui/theme/VeloTokensTest.kt`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/screenshots/*.png`

Modified: `companion/src/main/AndroidManifest.xml`, `companion/src/main/res/values/strings.xml`, `companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt`.

## What the change must do

The ride screen appears on fake data behind a seam, without BLE: four bands (status rail 32dp/72dp, speed band 260dp/92dp, center stage, map band `floor(0.30 × contentHeight)` with a 48dp fade), the dark theme from DESIGN.md tokens, the speed at 148sp or 60sp with a fit cascade that never clips or ellipsizes a digit, exactly one center-stage resident by priority call 900 → notification 800 → media 700 → metrics 100 with 120ms preemption, 180 + 120ms sequential swaps and a 600ms return in the previous size, the metrics row as the default resident, and a status rail with link dot, frame age, both batteries, GPS and clock. Out of scope: map render (E03), notification queue and payload (E04), media remote (E05), settings sheet (s06), stale marks and ride end (s05), the awaiting-data dash and degradations (s07), and any metric computation (INV-13).

## What to report

Report unmet requirements, invariants or acceptance criteria (cite the `E02-REQ-*`, `INV-*`, `E02-INV-*` or `ADR-*` id), broken project rules, and bugs. For each finding give: the file and line, what goes wrong, and the evidence you checked in the surrounding code. Output a markdown list of findings only — no severity, no ranking, no summary.
