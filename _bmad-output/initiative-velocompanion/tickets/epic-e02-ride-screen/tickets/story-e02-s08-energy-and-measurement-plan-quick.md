# Quick review lens — e02-s08-energy-and-measurement

Standalone prompt for an independent review session on the same machine. Copy everything below the line into a fresh
session (ideally a different model) and paste the findings back. It exists because no reviewer subagent was available
at the delegation depth this story was built at; the Quick lens was executed in-session, and this file is the
independent re-run.

---

You are reviewing one change in the repository `C:\DIY\cycling-companion` (Android, Kotlin, Jetpack Compose, Gradle).
Do not modify code, do not run builds or tests, do not invoke skills. Review by inspection only and return findings as
text.

## What to read first

1. `AGENTS.md` at the repository root — project policy (no telemetry/analytics/crash reporting, never push `main`, no
   `debug.keystore`/`local.properties`/`*.jks`, BLE only, frames through `:protocol`, builds through `gradlew.bat`, no
   network for measurement).
2. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s08-energy-and-measurement.md` —
   the story (`E02-REQ-143..152`, invariant INV-7, OKRs OKR-2/OKR-3/OKR-4, verification level `both`).
3. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s08-energy-and-measurement-plan.md` —
   the plan; treat `<frozen-after-approval>` and `**Acceptance Criteria:**` as intent and `## Implementation Notes` as
   claims to check.
4. Context named by the plan: the E02 epic, E02 PRD (Instrumentation, Product specifics), the architecture spine
   (AD-10, AD-14, journal and energy sections), ADR-010, ADR-014, `EXPERIENCE.md` (Screen Bands and Layout),
   `docs/journal-format-v1.md`, and the earlier E02 plan (`story-e02-s01-ride-shell-and-stage-plan.md`).

## The change under review

Baseline `02bf06788b6e7b9efe39e14bd51757fe1b30cdf7` (branch `feat/e02-s08-energy-and-measurement`, nothing pushed).
Produce the diff yourself:

```powershell
cd C:\DIY\cycling-companion
git diff 02bf06788b6e7b9efe39e14bd51757fe1b30cdf7 -- companion primary docs
git status --porcelain
```

New files (untracked; read them in full):

- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideEventSink.kt`
- `companion/src/test/kotlin/com/velocompanion/companion/ride/RideMeasurementTest.kt`
- `companion/src/debug/kotlin/com/velocompanion/companion/app/DebugRideJournal.kt`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s08-energy-and-measurement-plan.md`

Modified: `docs/journal-format-v1.md`; companion `journal/{JournalFormat,CompanionJournal,JournalMeasure}.kt`,
`ride/{RideFrameSource,CompanionRideFeed,RideSession}.kt`, `ride/ui/{RideScreen,CenterStageSlot}.kt`,
`app/RideGraph.kt`, `ui/RideActivity.kt`, `src/debug/.../DebugRideInitializer.kt`; primary and companion
`journal/JournalGoldenLineTest.kt`, companion `journal/{JournalMeasureTest,CompanionJournalTest}.kt`; primary
`journal/JournalFormat.kt`.

## What to look for

- E02-REQ-143: no ride-layout timer faster than 1 Hz was introduced; the single periodic ticker and one-shot
  animation/transition timers are understood; the counter test is meaningful.
- E02-REQ-144: while the screen is off the map band is not redrawn — the Activity lifecycle wiring (`onResume` /
  `onPause` -> `RideSession.setScreenOn`), `publish()` gate, pending draw handling and resume behavior; check for
  paths that still publish or draw while off, and that on-resume state is not lost.
- E02-REQ-145: a telemetry frame's new values are applied and drawn within 32 ms (injected-clock draw test, the
  apply->draw measurement seam, `DRAW_IN_STEP_MS`); look for a path that delays apply or journaling something other
  than the frame.
- E02-REQ-146/147: exactly one `draw` line per applied frame with `sampleAt`, `drawAt`, `latencyMs`; sampleAt clock
  conversion via `time_sync`, drawAt = line `mono`, latency non-negative; no draw without an adopted session; the
  20-minute replay fixture and p95 arithmetic are correct (nearest-rank p95, 2000 ms limit).
- E02-REQ-148/149: `first_draw` once per session per process immediately before the first `draw`, with `sinceStart`
  from session adoption and `latencyMs`; the 8 s budget test covers the boundary (8000/8001) and the replay.
- E02-REQ-150: one `stage` line per speed-stage change with `from`, `to`, `resident` kind; no line on initial A or
  unchanged stage; resident kind is the one drawn at the change.
- E02-REQ-151: the five events (`draw`, `first_draw`, `stage`, `settings`, `overlap`) are additive in the v1 format,
  docs and both apps' format/golden-line tests match, the existing golden line is byte-identical, and the format's
  metric value rules (no negatives except offset, fixed tokens) are respected.
- Extras: settings keys/values (`mapTone`, `highContrast`, `brightness`) and overlap (`cardBottom`, `navTop`, ratio
  four decimals, <= 0.27); ride-scoped events are not written without an adopted id; deduping does not drop real
  changes.
- E02-REQ-152 / INV-7: no wakelock API/permission added, layout holds with `FLAG_KEEP_SCREEN_ON`, no analytics/crash
  reporting/network upload, journal stays app-private local, no notification text/PII, `:protocol` untouched, no new
  dependency, no version literal/bump, debug-only code absent from release, E02 2.1–2.7 behavior unchanged.
- Whether the JVM tests and the emulator artifacts/plan claims actually support what the plan claims (G10, on-air p95,
  cold-start first frame must remain open without two phones).

Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list
of findings only — no severity, priority, or ranking.
