# Quick review lens — e02-s06-settings-and-contrast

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
2. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s06-settings-and-contrast.md` — the story (`E02-REQ-112..131`, INV-10, risk high, verification level `both`, G5 stand-only).
3. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s06-settings-and-contrast-plan.md` — the plan; treat `<frozen-after-approval>` and `**Acceptance Criteria:**` as intent and `## Implementation Notes` as claims to check.
4. `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md`, `DESIGN.md` (`Colors`, `Settings sheet`, `high-contrast`), `EXPERIENCE.md` (`Settings`, `Map Band and Tone`, `Accessibility Floor`), ADR-009, ADR-010 and ADR-014.

## The change under review

Baseline `3eb1547f0b0f2169fba1b0eda7db5da6aee3452d` (branch `feat/e02-s06-settings-and-contrast`, nothing committed).

Produce the diff yourself:

```powershell
cd C:\DIY\cycling-companion
git diff 3eb1547f0b0f2169fba1b0eda7db5da6aee3452d -- companion primary
git status --porcelain
```

New files (untracked; read them in full):

- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideSettings.kt`
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideSettingsCopy.kt`
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideWindow.kt`
- `companion/src/main/kotlin/com/velocompanion/companion/ride/MapStyle.kt`
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/SettingsSheet.kt`
- `companion/src/test/kotlin/com/velocompanion/companion/ride/RideSettingsTest.kt`
- `companion/src/test/kotlin/com/velocompanion/companion/ride/RideWindowTest.kt`
- `companion/src/test/kotlin/com/velocompanion/companion/ride/MapStyleTest.kt`
- `companion/src/test/kotlin/com/velocompanion/companion/ui/theme/ThemeContrastTest.kt`
- `_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/screenshots/e02-s06-*`

Modified: `ride/{RideFrameSource,CompanionRideFeed,RideSession,RideUiState,RideSourceProvider}.kt`, `ride/ui/{RideScreen,MapBandSlot,CenterStageSlot,MediaStripBand,MetricsRow,StatusRailBand}.kt`, `app/RideGraph.kt`, `ui/RideActivity.kt`, `platform/AndroidPlatform.kt`, `ui/theme/VeloTokens.kt`, the primary `VeloTokens.kt` mirror, debug initializer/fake, and tests.

## What to look for

- Unmet requirements, invariants, or acceptance criteria, citing the `E02-REQ-*` / `INV-*` ids.
- One sheet opened only from the status-rail clock, at one level, closed by downward swipe or scrim tap; no opening while a call resident is shown; no profiles or switcher.
- Map tone dark/light independent of the always-dark interface, 240ms crossfade (0ms reduce motion) with unchanged bands/cards, persisted across restart; whether the light-tone placeholder treatment contradicts E02-REQ-63.
- High contrast on/off: 7:1 floor for every ride value in normal and high contrast from the theme object, stale >=7:1, attribution >=4.5:1 in both map tones, no transparency under value text, card scrim 0.98 and 2dp lines.
- Brightness 20–100% default 75, clamped, applied to window attributes through the port, never a wakelock; `FLAG_KEEP_SCREEN_ON`; no restricted battery permission.
- Read-only filter row from the last notification `verdict` with the hint that it changes on the primary (and whether numeric 1/2/3 mapping is an unverified assumption); read-only link row with link state and frame age; no `:protocol` change or settings frame.
- No new dependency, no version bump, no release/debug leakage, debug code only in debug, parity mirror exact, no changes to E02 2.7/2.8.
- Whether the JVM tests and emulator artifacts in the plan actually support what the plan claims (G5 must remain open).

Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list of findings only — no severity, priority, or ranking.
