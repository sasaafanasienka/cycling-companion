# Quick review lens — e02-s07-degradations-fallback

Standalone prompt for an independent review session on the same machine. Copy everything below the line into a fresh
session (ideally a different model) and paste the findings back. It exists because no reviewer subagent was available
at the delegation depth this story was built at; the Quick lens was executed in-session, and this file is the
independent re-run.

---

You are reviewing one change in the repository `C:\DIY\cycling-companion` (Android, Kotlin, Jetpack Compose, Gradle).
Do not modify code, do not run builds or tests, do not invoke skills. Review by inspection only and return findings as
text.

## What to read first

1. `AGENTS.md` at the repository root — project policy (no telemetry, never push `main`, no `debug.keystore`/`local.properties`/`*.jks`, BLE only, frames through `:protocol`, builds through `gradlew.bat`).
2. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s07-degradations-fallback.md` — the story (`E02-REQ-132..142`, `E02-REQ-159`, `E02-REQ-160`, invariants INV-5/INV-9/INV-14/E02-INV-4, verification level `both`).
3. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s07-degradations-fallback-plan.md` — the plan; treat `<frozen-after-approval>` and `**Acceptance Criteria:**` as intent and `## Implementation Notes` as claims to check.
4. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md`, `DESIGN.md` (`Colors`, `No-data mark`, `Stale mark`, `Status rail`), `EXPERIENCE.md` (`No Data and Stale`, `State Patterns`, `Interaction Primitives`), ADR-007, ADR-011, and the s05/s06 plans for continuity.

## The change under review

Baseline `a8f417bb820849ec93985cbfecf9fbce1ad22be5` (branch `feat/e02-s07-degradations-fallback`, nothing committed).

Produce the diff yourself:

```powershell
cd C:\DIY\cycling-companion
git diff a8f417bb820849ec93985cbfecf9fbce1ad22be5 -- companion primary
git status --porcelain
```

New files (untracked; read them in full):

- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideAccess.kt`
- `companion/src/test/kotlin/com/velocompanion/companion/ride/RideDegradationTest.kt`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s07-degradations-fallback-plan.md`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/screenshots/e02-s07-*`

Modified: `ride/{RideSession,RideUiState,StatusRail,RideMetrics,BandLayout}.kt`, `ride/ui/{StatusRailBand,MetricsRow,RideScreen}.kt`, `app/RideGraph.kt`, `ui/RideActivity.kt`, `platform/AndroidPlatform.kt`, `ui/theme/VeloTokens.kt`, the primary `VeloTokens.kt` mirror, `src/debug/AndroidManifest.xml`, and tests.

## What to look for

- Unmet requirements/invariants/acceptance criteria: denied state names the loss and offers one 48dp action while the ride screen stays reachable; unavailable capability shows the reason, never a dead control; layout stays reachable with no dialog/toast/overlay; no runtime permission request in the story's code; platform facade consumption only.
- Initial zeros `0`, `0:00`, `0,0 км` before the first frame; 1 s awaiting-data timeout renders each value `—` in `colors.textMuted`, without hatch, chip or stale colour, at >=7:1; a value is never awaiting-data and stale at the same time (including in fallback mode with no frame); first frame before 1 s cancels the dash; ride end keeps zeros and is not re-dashed.
- Link down at startup expands the rail and keeps the map at `floor(0.30 x contentHeight)` and the layout intact; the fallback button is offered only after more than 5 s without a link; being offered never enables the mode; link state never enables or disables the mode.
- Rider tap toggles `minimal-fallback`; status rail shows its state; second tap turns it off even after the link returns; while the mode is on every live ride value stays stale; no value is computed from a fallback fix (no own-fix path; E03 owns rendering); label is «GPS телефона на руле».
- Location denied disables the fallback button with its reason and label; `DegradationRules` combines Bluetooth/location losses into one notice with one action; 48dp button geometry; rail row heights (72 dp link-only; 48dp rows when degradation/two rows) still keep map 30% and do not overlap buttons; no layout breakage at 780dp/640dp.
- Boundaries: no `:protocol`, `:primary` behaviour, E04/E05, build-logic/deps/version, telemetry, or release debug-class changes; primary VeloTokens is an exact mirror; debug manifest/emulator extras are debug-only; release manifest still has no new permissions and no debug classes.
- Whether the JVM tests and emulator artifacts in the plan actually support what the plan claims (live permission denial, real GATT drop G4 and own position E03 must remain open).

Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list of findings only — no severity, priority, or ranking.
