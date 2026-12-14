---
title: 'Ride shell and stage: four bands, two speed stages and one resident'
type: feature
ticket: '1'
created: '2026-12-11'
status: in-review
baseline_revision: '4d2a9077bb7a08449f4f3807090968e3eb0bf629'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 0
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#speed-stages
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - AGENTS.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E02-REQ-01, E02-REQ-02, E02-REQ-03, E02-REQ-04, E02-REQ-05, E02-REQ-06, E02-REQ-07, E02-REQ-08, E02-REQ-09, E02-REQ-10, E02-REQ-11, E02-REQ-12, E02-REQ-13, E02-REQ-14, E02-REQ-15, E02-REQ-16, E02-REQ-17, E02-REQ-18, E02-REQ-19, E02-REQ-20, E02-REQ-21, E02-REQ-22, E02-REQ-23, E02-REQ-24, E02-REQ-25, E02-REQ-26, E02-REQ-27, E02-REQ-28, E02-REQ-29, E02-REQ-30, E02-REQ-31, E02-REQ-32, E02-REQ-33, E02-REQ-34, E02-REQ-35, E02-REQ-36, E02-REQ-37, E02-REQ-38, E02-REQ-39, E02-REQ-40, E02-REQ-41, E02-REQ-42, E02-REQ-43, E02-REQ-44, E02-REQ-45, E02-REQ-46, E02-REQ-76, E02-REQ-77, E02-REQ-78, E02-REQ-79, E02-REQ-80, E02-REQ-81, E02-REQ-82, E02-REQ-83, E02-REQ-84, E02-REQ-85, E02-REQ-86, E02-REQ-87, E02-REQ-88, E02-REQ-89, E02-REQ-90, E02-REQ-91, E02-REQ-92, E02-REQ-93, E02-REQ-94, E02-REQ-95, E02-REQ-96, E02-REQ-97, E02-REQ-98, E02-REQ-99, E02-REQ-100, E02-REQ-157, E02-REQ-158. Invariants: INV-4, INV-9, INV-13, INV-18, E02-INV-2, E02-INV-3.

**Problem:** `companion` has no ride screen: the shell only pairs. No band, no speed stage and no center-stage resident can be seen or measured, so V1, V2 and every later screenshot gate have nothing to stand on.

**Approach:** add `companion/ride/` with one `RideUiState` on a `StateFlow`, a pure model (bands, stages, arbiter, formats, tokens) and a Compose layout of the four bands; frames arrive from a fake source behind the `RideFrameSource` seam.

## Boundaries & Constraints

**Always:** INV-4 — a notification lives in the center stage only, never elsewhere; INV-9 — a link drop leaves the screen usable and opens no dialog; INV-13 and E02-INV-3 — speed, distance and elapsed come only from telemetry frames, `companion` computes none of them; INV-18 — at most one center-stage item, loser never partial; E02-INV-2 — the stage follows the resident kind or a value too wide, nothing else; AD-10 — no timer faster than 1 Hz, `FLAG_KEEP_SCREEN_ON`, no wakelock; AD-11 — `Build.VERSION` only in `platform/`; ADR-014 — manual DI, `StateFlow`, sealed states; every size, colour and opacity from DESIGN.md tokens.

**Never:** map render, tiles, puck or attribution content (E03, s03); notification queue, card payload, 3 s and 8 s timers, `event = call` resolver (E04, s02); media card, strip, 8 s dwell, player commands (E05, s02); stale marking of values and `ride_control(end)` (s05); settings sheet, high contrast, brightness (s06); the 1 s awaiting-data dash and degradation modes (s07); computing speed, distance or elapsed; dialogs, toasts, snackbars, overlays; clipping, ellipsis, wrapping or `scaleX` on the speed digits; any new Gradle dependency; edits to `:protocol`, `CompanionPairingGraph` or the pairing flow.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E02-REQ-01, 03, 05, 06 | Four bands | content 780dp, portrait, gesture bar | rail below the system status bar, 16dp margins, 12dp gap, map 234dp | no scroll, collapse or drag container |
| E02-REQ-12, 13 | Stage from resident | metrics → full-size card | 148sp in 260dp, then 60sp in 92dp, swapped ≤120ms | — |
| E02-REQ-14, 15, 16 | Resident decides stage | strip only, chip only | stage A stays | unknown priority ignored |
| E02-REQ-24, 25, 26, 157, 158 | Width and zero | `104` at 360dp and 1.3× scale; `0` at start | three digits, shrink to ≥60sp, then stage B geometry at 60sp; `0` alone | never clipped, truncated or ellipsized |
| E02-REQ-28, 29, 33, 34, 35 | Arbitration | metrics 100, media 700, notification 800, call 900 in turn | call preempts ≤120ms; exit 180ms then enter 120ms; previous resident back after 600ms in its size | unknown priority ignored, current resident kept |
| E02-REQ-27, 30, 31, 32, 36, 37 | One resident | any request sequence | one visible resident, never empty, loser never beside or partial, one transition at a time | — |
| E02-REQ-38..43 | Card geometry | test-only card | 328dp, 28dp radius, `surface-over-map` 0.92, 1dp hairline, centre 48dp below the screen centre, ≤360dp, bottom no deeper than the overlap limit, shadow 0 8 24 at 45% | — |
| E02-REQ-76..82, 85 | Metrics | `1:12`, `24,8 км`, 360dp then 320dp, card shown | `1:12`, `24,8 км`, average = distance/elapsed marked derived; two columns below a 340dp screen width dropping the average; row hidden under a card | — |
| E02-REQ-86..91, 94, 95 | Status rail | live, stale, no link; `P 84`, `C 61`, `C 12`; GPS 3D/2D/none | 32dp rail (72dp when down), 8dp dot green/amber/red, age in whole seconds from 3s, danger below 15%, chip slot 28dp/44dp reserved and empty | rail never covered |
| E02-REQ-92, 93, 96, 11 | Taps | clock, no media pipeline, speed, elsewhere in rail | clock routed to the settings action, no 44dp player button, speed ignores taps, other rail taps do nothing | — |
| E02-REQ-97, 98, 99, 100 | Expanded rail | link down, incompatible versions | «Связи нет · N с» + one 48dp button «Минимальный + свой GPS», map still 30%, extra 40dp from the stage; «Версии несовместимы» | — |
| E02-REQ-135 | Before the first frame | screen visible, no frame | `0`, `0:00`, `0,0 км` | dash transition stays in s07 |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt` — pairing screen; keep its state rendering untouched, add only a control that starts `RideActivity`.
- `companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt` — do not change; `RideGraph` follows its manual-DI shape (constructor context, own `CoroutineScope`, `StateFlow`).
- `companion/src/main/kotlin/com/velocompanion/companion/platform/PlatformContract.kt` — reuse `MonotonicClock`; add nothing to it (mirrored with `:primary`).
- `companion/src/main/AndroidManifest.xml` — one `<activity>` for the ride screen, portrait, not exported.
- `companion/src/main/res/values/strings.xml` — ride microcopy verbatim from EXPERIENCE.md.
- `companion/build.gradle.kts` — unchanged: JUnit, `kotlin-test`, `coroutines-test` and Compose are already on the classpath, so `gradle/verification-metadata.xml` needs no update.
- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/AppCopyParity.kt` — untouched; `ride/` and `ui/` are outside `COVERED_PREFIXES`.
- New in `src/main`: `ride/Resident.kt`, `ride/CenterStageArbiter.kt`, `ride/SpeedStage.kt`, `ride/BandLayout.kt`, `ride/RideMetrics.kt`, `ride/StatusRail.kt`, `ride/RideUiState.kt`, `ride/RideFrameSource.kt`, `ride/RideSourceProvider.kt`, `ride/RideSession.kt`, `ride/ui/*.kt`, `ui/theme/VeloTokens.kt`, `ui/theme/Contrast.kt`, `ui/theme/Theme.kt`, `ui/theme/PlatformTypeface.kt`, `app/RideGraph.kt`, `ui/RideActivity.kt`.
- New in `src/debug` (never in the release APK): `ride/FakeRideFrameSource.kt`, `app/DebugRideInitializer.kt`, `AndroidManifest.xml`.

## Tasks & Acceptance

**Execution:**
- [x] `ui/theme/VeloTokens.kt` — DESIGN.md colours, sizes, spacing, radii, opacities, motion as plain Kotlin constants (no `android.*`) — one source for theme and tests.
- [x] `ui/theme/Theme.kt` — `VelocompanionTheme` builds the dark scheme, typography roles and `LocalVeloTheme`; tabular figures on every speed style — E02-REQ-07, 09, 22.
- [x] `ride/BandLayout.kt` — `floor(0.30 × height)` map, rail 32/72, speed 260/92, gap 12, stage takes the remainder — E02-REQ-01, 86, 98, 157.
- [x] `ride/Resident.kt` — `ResidentKind`, canonical priority, `SizeClass`, `ResidentSource`, `DismissReason`, `ResidentRequest` — E02-REQ-46, 53.
- [x] `ride/CenterStageArbiter.kt` — one visible resident, priorities, 120ms call preempt, 180+120 swap, 600ms return in the previous size, one transition at a time — E02-REQ-27..37.
- [x] `ride/SpeedStage.kt` — stage from the resident, fit 148 → shrink → 60 → stage B geometry, never below 60, never clipped — E02-REQ-12..25, 157, 158.
- [x] `ride/RideMetrics.kt` — `H:MM`/`HH:MM`, `24,8 км`, average = distance/elapsed marked derived, two columns below a 340dp screen width, zeros before the first frame — E02-REQ-76..82, 85, 135.
- [x] `ride/StatusRail.kt` — dot colour, age from 3 s, `P nn`/`C nn` with danger, GPS state, clock, chip precedence, expanded rail copy — E02-REQ-86..100.
- [x] `ride/RideUiState.kt` — one immutable state: rail, speed, stage, metrics, map placeholder, actions — E02-REQ-46.
- [x] `ride/RideFrameSource.kt`, `ride/RideSourceProvider.kt` — the seam in `src/main`, with no factory in release; `src/debug/.../ride/FakeRideFrameSource.kt` — its deterministic debug-only stand-in — E02-REQ-83, INV-13.
- [x] `ride/RideSession.kt` — joins frames, clock and arbiter into `StateFlow<RideUiState>`; one 1 Hz ticker only — E02-REQ-88, 143.
- [x] `ride/ui/RideScreen.kt` + `StatusRailBand.kt`, `SpeedBand.kt`, `CenterStageSlot.kt`, `MetricsRow.kt`, `MapBandPlaceholder.kt`, `CenterCardStub.kt` — the four bands, slots, hatch placeholder and 48dp fade — E02-REQ-01..11, 38..43, 44, 45, 62, 63.
- [x] `app/RideGraph.kt`, `ui/RideActivity.kt` — manual DI container, edge-to-edge, portrait, `FLAG_KEEP_SCREEN_ON`, clock seam — E02-REQ-02, 03, 10, 126.
- [x] `AndroidManifest.xml`, `strings.xml`, `CompanionActivity.kt` — the ride surface opens from the shell; pairing untouched.
- [x] `companion/src/test/kotlin/.../ride/*Test.kt`, `.../ui/theme/VeloTokensTest.kt` — eight JVM suites over the matrix rows.
- [x] Verify with the wrapper, then capture emulator screenshots of both stages, three digits and the zero.

**Acceptance Criteria:**
- E02-REQ-01: WHEN the ride screen opens, the system shall show a status rail, a speed band, a center stage and a map band in one portrait, non-scrollable layout.
- E02-REQ-12: WHEN the center stage holds the metrics row, the system shall render the speed at 148sp in a 260dp band.
- E02-REQ-13: WHEN a full-size card holds the center stage, the system shall render the speed at 60sp in a 92dp band.
- E02-REQ-14: WHEN only the strip or the chip is present, the system shall keep stage A.
- E02-REQ-19: WHEN the value does not fit, the system shall shrink it and shall never render it below 60sp.
- E02-REQ-24: WHEN the speed is 104 km/h, the system shall render three digits with no shortening.
- E02-REQ-26: WHEN the speed is zero, the system shall render `0` alone.
- E02-REQ-158: WHEN the value is wider than the measure, the system shall change geometry rather than clip, truncate or ellipsize.
- E02-REQ-28: WHEN residents compete, the system shall keep exactly one and order them call 900, notification 800, media 700, metrics 100.
- E02-REQ-29: WHEN a call arrives, the system shall replace the current resident within 120ms.
- E02-REQ-33: WHEN one resident replaces another, the system shall exit the loser for 180ms and enter the winner for 120ms.
- E02-REQ-35: WHEN the last higher resident leaves, the system shall restore the previous resident after 600ms in its previous size.
- E02-REQ-37: WHILE the screen is visible, the center stage shall never be empty.
- E02-REQ-78: WHEN 72 minutes have elapsed, the system shall render `1:12`.
- E02-REQ-79: WHEN the distance is 24.8 km, the system shall render `24,8 км`.
- E02-REQ-81: WHEN the average is shown, the system shall mark it as derived in the accessibility semantics.
- E02-REQ-82: WHILE the screen width is below 340dp, the companion shall show two columns and drop the average first.
- E02-REQ-87: WHEN the link state changes, the system shall show an 8dp dot in green, amber or red.
- E02-REQ-88: WHEN the last frame is 3 s old, the system shall show the age in whole seconds.
- E02-REQ-90: WHEN a battery is below 15%, the system shall render that level in the danger token.
- E02-REQ-97: WHILE the link is down, the system shall show «Связи нет · N с» and one 48dp button «Минимальный + свой GPS».
- E02-REQ-100: WHEN versions are incompatible, the system shall show «Версии несовместимы» in the status rail.
- E02-REQ-135: WHEN the layout becomes visible, the system shall show `0`, `0:00` and `0,0 км` before the first frame.

## Design Notes

**Decision: 2026-12-11 — this story is built on fake data behind a seam.** The ticket waits on `epic-e01-link-and-session`, which is paused on stories that need two physical phones; the shell and stage are provable without BLE. Frames therefore come from `FakeRideFrameSource` — a debug-only class in `src/debug`, registered by `DebugRideInitializer` through `RideSourceProvider` — behind `RideFrameSource` (`telemetry: Flow<TelemetryFrame>`, `link: StateFlow<LinkSnapshot>`), time from an injected `MonotonicClock`, and nothing in `ride/` talks to `BleCompanionTransport`. In release the provider has no factory, so the ride screen stays closed. Real `telemetry`/`position` arrive from E01 s08, notifications from E04, media from E05 — all through the same seam and the same `ResidentRequest`, so no slot rewrite follows. Replacing the fake source with the real one is one registration in `RideSourceProvider`, not a change in `RideGraph`.

**Arbiter phases.** `Steady(resident)`, `Exiting(loser, winner, endsAt)` and `Entering(winner, endsAt, fromExit)`; what is drawn is `Steady.resident ?: Exiting.loser ?: Entering.winner`, which is what keeps the stage non-empty during a swap. Exit is 180ms, or 120ms when the winner is a call. The enter is two numbers, not one: 120ms when the phase follows an exit (`fromExit = true` — a resident swap, E02-REQ-33) and 180ms when the resident appears without a predecessor (`fromExit = false` — the 600ms restore of a displaced resident, E02-REQ-34). `StagePresentation.enterMillis` picks between them, and the phase chains from the previous `endsAt`, so durations do not drift with tick jitter. A second request while a transition runs only replaces the pending winner when it outranks it — one transition at a time.

**Return in the previous size.** On dismissing the top resident the stage falls back to metrics immediately (inline, stage A) and a pending restore fires at `+600ms` for the displaced full-size resident, carrying its own `SizeClass`, so the speed goes back to 60sp and not to a converted card.

**Fit policy.** `SpeedFit.plan(stage, available, measure)` takes a `measure(sp) -> width` function, so tests use linear metrics and Compose passes a `TextMeasurer`. Order: 148sp; largest size in `[60,148]` that fits; else `60sp` with stage B geometry. Example at 360dp with a 0.6em/char font: `104` + unit needs ~331dp > 328dp, so the plan lands near 132sp and never clips.

**Band arithmetic.** `map = height * 30 / 100` in integer maths, `stage = height − rail − speed − gap − map`: 32 + 260 + 242 + 12 + 234 = 780, and 72 + 260 + 202 + 12 + 234 = 780 with the rail expanded, stage B giving 410dp.

**Slot extension.** `ResidentRequest(kind, priority, sizeClass, source)` is the only way in and `dismiss(kind, reason)` is the only way out; the dismissal reason travels on the dismissal, not on the request. `CenterStageSlot` renders by `kind` and never inspects `source`. E04 and E05 add a `kind` branch and a request, not a container.

**Chips.** One rail chip at a time: the stale chip wins over the missed-call chip (EXPERIENCE rule 5); both live in the reserved 44dp target left of the clock, 28dp visual for the missed call and 24dp for stale.

## Verification

**Commands:**
- `.\gradlew.bat check` — expected: `BUILD SUCCESSFUL`, including `checkPlatformGuard` and `checkAppCopyParity`.
- `.\gradlew.bat test` — expected: `BUILD SUCCESSFUL`; counts from `companion/build/test-results/testDebugUnitTest/*.xml` > 0 and no `NO-SOURCE`.
- `.\gradlew.bat assembleDebug` — expected: `BUILD SUCCESSFUL`, APK at `companion/build/outputs/apk/debug/`.
- `.\gradlew.bat lint` — expected: `BUILD SUCCESSFUL`, no `NewApi` error at `minSdk` 26.
- `adb devices` then `adb install -r` and `adb exec-out screencap -p` — expected: stage A, `104`, `0`, stage B under a light system theme.

**Manual checks (if no CLI):**
- Emulator: four bands edge to edge, 16dp margins, 12dp gap, rail below the system status bar, map band 234dp at 780dp, hatch and «Нет карты» + «Тетеринг на основном телефоне».

## Implementation Notes

- Decision 2026-12-11 (confirmed in code): the screen runs behind `RideFrameSource`; in debug the source is `FakeRideFrameSource` (registered by `DebugRideInitializer` through `RideSourceProvider`), in release there is no factory and the screen stays closed until E01 s08 registers the real one — one registration, not a change in `RideGraph`. Nothing under `ride/` imports BLE or `:protocol` internals.
- Files added, `src/main`: `ui/theme/{VeloTokens,Contrast,Theme,PlatformTypeface}.kt`, `ride/{Resident,CenterStageArbiter,SpeedStage,BandLayout,RideMetrics,StatusRail,RideUiState,RideFrameSource,RideSourceProvider,RideSession}.kt`, `ride/ui/{RideScreen,StatusRailBand,SpeedBand,CenterStageSlot,MetricsRow,MapBandPlaceholder,Motion}.kt`, `app/RideGraph.kt`, `ui/RideActivity.kt`; `src/debug`: `ride/FakeRideFrameSource.kt`, `app/DebugRideInitializer.kt`, `AndroidManifest.xml`; plus seven JVM suites. Touched: `AndroidManifest.xml`, `strings.xml`, `CompanionActivity.kt` (one button that opens the ride surface; pairing logic untouched).
- Content height: `contentHeight = screen height − status bar inset`. The map band therefore also covers the gesture-bar area, because DESIGN keeps the map under system navigation; the reference arithmetic 32 + 260 + 242 + 12 + 234 = 780 holds at 780dp of post-status-bar content. E02-AS-3's "after system insets" is read this way on purpose (the alternative would float the map above the gesture bar).
- Microcopy lives in `RideCopy` (Kotlin), not `strings.xml`, so the JVM tests compare the exact contract strings («Связи нет · N с», «УСТАРЕЛО · N с», «Нет карты», «Тетеринг на основном телефоне», «Версии несовместимы»). Only the shell button label is a resource.
- Typeface: DESIGN names `sans-serif-condensed`, which the public Compose API cannot reach without bundling a font asset; the screen uses the system sans with `fontFeatureSettings = "tnum"`, so tabular digits and every size/tracking token are exact while the condensed face is not. Bundling the font is a visual-pass follow-up, not a requirement of this story.
- Rail taps: one `pointerInput` on the row dispatches through `StatusRailRules.tapTarget` (only clock, player, chip), and each of the three carries `semantics { role = Button; onClick(...) }` so TalkBack can still activate it. This keeps E02-REQ-96 in the model instead of duplicating hit zones in the layout.
- The stale chip slot and its formatting are implemented and unit-tested, but the session keeps the chip off: turning it on belongs to s05 together with the stale colour and hatch, because a chip without the marks would violate E02-REQ-105. Settings sheet (s06), fallback action (s07) and missed-call data (s02) are seams.
- `src/debug/AndroidManifest.xml` exports `RideActivity` only in debug builds so the emulator can open it directly with `--ez demo_card true`; release keeps `android:exported="false"`.
- Verification: `check`, `test`, `assembleDebug`, `lint` green through the wrapper. Tests: companion 126 (64 new), primary 71, `:protocol` 83. Lint: 0 errors, 3 pre-existing `UseKtx` warnings in `platform/`.
- Emulator (Pixel_9, 411 × 891dp, light system theme): `screenshots/e02-s01-stage-a-zero.png` (`0`, `0:00`, `0,0 км`), `e02-s01-stage-a-24.png` (`24`, `1:12`, `24,8 км`, `20,7 км/ч`), `e02-s01-stage-a-104.png` (three digits, no clipping), `e02-s01-stage-b-card.png` (60sp in the 92dp band, card in the slot, metrics hidden).

## Review Triage Log

Self-review pass, 2026-12-11. No subagents were available at this delegation depth, so the Quick lens was executed in-session against the staged diff; the standalone prompt for an independent re-run is beside this plan.

| Verdict | Location | Finding | Evidence / action |
|---|---|---|---|
| medium | `ride/ui/StatusRailBand.kt` | `StatusRailRules.tapTarget` was tested but unused by the UI, so the tested rule and the real hit targets were two sources of truth. | Verified: the row had three `clickable`s and no caller of the rule. Patch: the row now dispatches taps through `tapTarget`, elements keep `semantics onClick` for TalkBack. Re-verified by compile, tests and a fresh emulator screenshot. |
| low | `ride/ui/CenterStageSlot.kt` | `Modifier.offset(y = …)` read animation state outside the layout lambda (lint `UseOfNonLambdaOffsetOverload`, recomposition per frame). | Verified by lint warning; patch to `Modifier.offset { IntOffset(...) }`. Lint now 0 errors, warning gone. |
| low | `src/main/AndroidManifest.xml` | Two lint warnings about the locked portrait orientation. | Verified: E02-REQ-02 and A-9 require portrait; suppressed with an explanatory `tools:ignore`, not by weakening the lock. |
| defer | `ride/ui/SpeedBand.kt` | DESIGN's `sans-serif-condensed` is not used; no public Compose API reaches it without a font asset. | Recorded in Implementation Notes as a visual-pass follow-up; sizes, weights, tracking and `tnum` are exact, so E02-REQ-22 holds. |
| defer | `ride/RideSession.kt` | One-shot `delay` per stage transition (120/180/600ms) can be read as a sub-second timer against E02-REQ-143. | Verified: no periodic timer exists besides the 1 Hz ticker; transitions are event-driven animation sequencing, the same class as the required 120ms crossfade. Recorded for the reviewer to challenge. |

### Review round 1 — `changes_requested` (2026-12-11)

Corrected numbers first: the paragraph above said «64 новых» and «восемь JVM-сьютов»; at this round the tree carried **81 new tests in seven suites** (`BandLayoutTest` 13, `CenterStageArbiterTest` 12, `RideFormatTest` 13, `RideSessionTest` 9, `SpeedStageTest` 9, `StatusRailTest` 13, `VeloTokensTest` 12) — the nits round below added three more and the current count is **84** (see the last section). `:companion` is 143 tests in total, `:primary` 71, `:protocol` 83.

What changed in this round:

- **F-5 — fake data off the release path.** `FakeRideFrameSource` moved to `companion/src/debug/`; `RideSourceProvider` (main) holds the seam with no factory in release; `DebugRideInitializer`, a debug-only `ContentProvider`, registers the fake before `Application.onCreate`. `RideGraph` takes a `RideFrameSource` and knows nothing about the fake; `RideActivity` finishes immediately when no source is registered, and the shell renders the «Экран поездки» button only when `RideSourceProvider.isAvailable`. Verified: `assembleRelease` succeeds and `classes*.dex` contains `RideSourceProvider` but neither `FakeRideFrameSource` nor `DebugRideInitializer`; the release manifest keeps `RideActivity` at `android:exported="false"` and has no provider.
- **F-1 — versions rendered.** `StatusRailState.versionText` carries «Версии несовместимы» and the rail draws it in `danger` instead of the battery/GPS cluster. The tautological constant comparison is replaced by a session test that runs a source with `versionIncompatible = true` and reads the same string the rail renders.
- **F-2 — columns from the screen.** `RideScreen` passes `maxWidth` (360dp at the reference) to `MetricColumns.forWidth`, while only the speed measurement uses the 328dp content width. `forWidth(360f) = Three`, `forWidth(328f) = Two`; the font scale is a second input (F-15).
- **F-3 — the stage is drawn from `phase`.** `CenterStageSlot` owns one `Animatable` per phase: `Exiting` fades the loser for its own 180ms (120ms for a call), `Entering` fades the winner in with the 8dp rise over `StagePresentation.enterMillis` — 120ms on a swap (`fromExit = true`) and 180ms on an entry without a predecessor — and `StagePresentation.painted(phase, progress)` decides what is on screen. The card keeps no animation of its own, so both the swap and the entry use the numbers from `VeloTimings` rather than a second set.
- **F-4 — a displaced resident whose source removed it does not return.** The arbiter keeps `displaced` by kind; `dismiss(kind)` drops a matching displaced entry even when the holder is someone else and cancels the pending restore. Test: media → notification → `dismiss(notification)` → `dismiss(media)` returns false → after 600ms the stage is still metrics.
- **F-6 — real condensed digits.** `PlatformTypeface.systemFamily("sans-serif-condensed")` builds the family through the platform `Typeface.create` (public API, no asset, no APK growth); `veloTypography(digits, text)` puts it on the speed, metric-value and no-data roles and the system sans on the text roles. `VeloTokensTest` pins the families by role. The fit cascade is now also exercised with a condensed metric (≈0.52em per digit) at 1.3× scale, where «104» must shrink and never drop below 60sp.
- **F-7 — hit zones include the 8dp gaps.** The rail is `[clock 48][gap 8][chip 44][gap 8][player 44]` from the right edge; `StatusRailRules.tapTarget` models it and the test walks every edge, including both gaps and the 16dp that used to leak into the neighbour.
- **F-8 — observable arbiter assertions.** `assertVisibleIsTheOnlyResident`/`transitionsRunning` are gone: the phase test now checks that the painted resident is the loser during `Exiting` and the winner during `Entering` (through `StagePresentation`), and the second-request test checks that the pending winner changes while a single deadline remains.
- **F-9 — expanded rail keeps its rows.** The top row stays 32dp, the action row is 40dp under it (72dp total), the 48dp button overflows the row by 4dp on each side, and the clock keeps 32dp of height; the chip slot is 44dp wide and row-height tall, so it no longer climbs into the action row.
- **F-10 — hatch follows the token.** `MapBand.hatchStepDp()` derives the step from `MAP_HATCH_AREA`, and the test proves the resulting coverage is 4%. Note for the lead: `stroke / (0.04 × √2)` yields 17.7dp, which is 8% coverage, not 4%; the coverage-true step is `stroke × √2 / area` = 35.36dp at 1dp and 4%. The token, the drawing and the test now agree on 4%.
- **F-11 / F-12 — reserved map zones.** The attribution block is inset from the top of the navigation bar plus 8dp, and `MapBand.geometry` is used in the composition: the placeholder text block is placed above `puckTop`, and a test proves it does not enter the puck zone at the reference band.
- **F-13 — stale is not colour-only.** The session now lights the `УСТАРЕЛО · N с` chip together with the amber dot, so stale has a word as well as a colour; the value colour and the 2dp hatch stay in s05 by the story boundary, and `E02-REQ-105` is recorded as satisfied by point + word until then.
- **F-14 — no dead targets.** `RideActions` fields are nullable, `StatusRailRules.affordances` derives what is really wired, and the rail draws and hit-tests only those. In this story nothing is wired, so the fallback button and the clock tap (s06/s07) do not appear; `E02-REQ-92` is recorded as «размещено, не связано» in the acceptance criteria.
- **F-15 — font scale drops a column.** `MetricColumns.forWidth(width, fontScale)` returns `Two` above 1.15× as well as below 340dp, and a test pins 1.0/1.15/1.3.
- **F-16 — the speed block is bottom-aligned for real.** The block is placed at the bottom of the band with `alignByBaseline` inside the row, so the declared alignment and the render agree and the empty 122dp under the digits is gone.
- **F-17 / F-18 / F-19 / F-20 / F-21** — one `CARD_STUB_HEIGHT_DP` in `VeloDimens`; the fake's KDoc matches its 9s first frame and it accepts `noLink`/`versionIncompatible`; `RideFormat.clock` pins `Locale.US` and is tested; `RideSessionTest` carries `@OptIn(ExperimentalCoroutinesApi::class)` and the build no longer warns; dead constants and fields (`STALE_WASH`, `CARD_SCRIM_HIGH_CONTRAST`, `MAP_CHROME_IDLE`, `hasLiveFrame`, `isZero`, `transitionJob`, `placeholder` wired, `MAP_HATCH_AREA` now drives the hatch) are gone or in use, and `MEDIA_STRIP_*`/`METRICS_RAISE_WITH_STRIP_DP` are live in the strip seam.
- **Strip seam for E05.** `BandLayout.bands(..., stripVisible)` reserves `MEDIA_STRIP_DP + MEDIA_STRIP_GAP_DP` (68dp) and `RideUiState.stripVisible` carries the flag, so the 242dp stage becomes 174dp and the metrics keep their 12dp above the map without E05 changing any signature.
- **Overlap is a percentage.** `CardPlacement` clamps the card bottom at `mapTop + floor(0.27 × band)`; at the reference band that is 63dp, and `CARD_OVERLAP_MAX_DP = 64` remains documented as the reference value (the two numbers in E02-REQ-69/70 conflict by 0.4pp, percentages bind).

### Review round 1 — lead review, six majors and the minors

Every finding was verified at the cited line before changing code; all of them were real.

| Verdict | ID | Finding | Resolution |
|---|---|---|---|
| high | F-5 | The fake frame source sat on the release path, so one tap in a release build would show invented speed and batteries. | Moved to `src/debug`, seam left in main with no factory, provider registers the fake only in debug, `RideActivity` finishes without a source, the shell hides the button; verified absent from the release dex. |
| high | F-1 | `versionIncompatible` reached the state but nothing drew it; the "test" compared a constant with a literal. | Rail renders «Версии несовместимы» instead of the battery/GPS cluster; session test reads the rendered string from a source with the flag on. |
| high | F-2 | Metric columns were computed from the 328dp content width, so the 360dp reference lost the average. | `RideScreen` passes `maxWidth`; `forWidth(360) = Three`, `forWidth(328) = Two`, font scale as a second input. |
| high | F-3 | The stage branched on flags, so the loser vanished in one frame and the stage read as empty; the 120/180ms numbers existed only in the arbiter. | The slot is driven by `phase` through `StagePresentation.painted`; exit 180 (120 for a call) and enter 120 come from `VeloTimings`; the card has no second animation. |
| high | F-4 | A displaced resident returned after its source had removed it. | `displaced` is kept by kind and cleared on `dismiss`, even when the dismissed resident is not the holder; the story's own scenario is a test. |
| high | F-6 | No condensed digits: the family was SansSerif, so the fit cascade was never exercised. | `PlatformTypeface.systemFamily("sans-serif-condensed")` via `Typeface.create`; families pinned by role, cascade tested with a condensed metric at 1.3×. |
| medium | F-7 | Hit zones ignored the 8dp gaps and drifted by 16dp. | `tapTarget` models 48/8/44/8/44 from the right edge; the test walks both gaps and the leaked edges. |
| medium | F-8 | Two arbiter assertions were tautological. | Replaced with painted-resident checks per phase and a pending-winner check that also proves a single deadline. |
| low | F-9 | The expanded rail squeezed the clock to 24dp and the chip target overflowed into the action row. | Top row 32dp, action row 40dp, 48dp button overlapping by 4dp, chip slot 44dp wide and row-tall. |
| low | F-10 | The hatch was 24dp apart (5.9%) while the token said 4%. | Step derived from `MAP_HATCH_AREA`; coverage asserted at 4%. The review's `stroke/(0.04×√2)` gives 8%, so the coverage-true step is used and the discrepancy is reported. |
| low | F-11 | The attribution zone ignored the navigation bar inset. | `navigationBars` bottom padding plus 8dp. |
| low | F-12 | The puck zone was not reserved and the placeholder text sat in it. | `MapBand.geometry` is used in the composition; the text block is placed above `puckTop` and a test pins it. |
| medium | F-13 | Stale was signalled by colour alone. | The session lights the stale chip with the amber dot; value colour and hatch stay in s05, so `E02-REQ-105` is satisfied by point + word for now. |
| medium | F-14 | Clock and fallback button hung on empty lambdas. | `RideActions` fields are nullable, `affordances` decides what is drawn and hit-tested; `E02-REQ-92` recorded as placed, not wired. |
| low | F-15 | A 1.3× system font clipped the three-column metrics. | `forWidth(width, fontScale)` drops to two columns above 1.15×; test pins the three scales. |
| low | F-16 | The speed row's bottom alignment was inert and left 122dp of emptiness. | The block is bottom-aligned in the band; declared alignment and render now agree. |
| low | F-17 | `CARD_STUB_HEIGHT_DP` was declared twice. | One `VeloDimens.CARD_STUB_HEIGHT_DP`. |
| low | F-18 | The fake's KDoc said 1.5s while the constant was 9s, and there was no no-link variant. | KDoc matches 9s; the fake takes `noLink` and `versionIncompatible` for the two new screenshots. |
| low | F-19 | The clock used the default locale. | `RideFormat.clock` pins `Locale.US`, tested. |
| low | F-20 | `RideSessionTest` used the experimental coroutines API without opt-in. | `@OptIn(ExperimentalCoroutinesApi::class)`; no warnings from the new code. |
| low | F-21 | Dead constants and fields. | Removed (`STALE_WASH`, `CARD_SCRIM_HIGH_CONTRAST`, `MAP_CHROME_IDLE`, `hasLiveFrame`, `isZero`, `transitionJob`) or wired (`placeholder`, `MAP_HATCH_AREA`, `MEDIA_STRIP_*`, `METRICS_RAISE_WITH_STRIP_DP`). |
| low | F-22 | Wrong numbers in the plan. | Corrected to 81 tests in seven suites; `ResidentRequest.dismissReason` removed. |
| low | F-23 | Missing screenshots. | Added `e02-s01-link-down-expanded.png` and `e02-s01-version-incompatible.png`. |
| medium | — | The media strip was unknown to `BandLayout`/`RideUiState`, which would force E05 to change signatures. | `bands(..., stripVisible)` reserves 68dp, `RideUiState.stripVisible` carries the flag; 242 → 174dp with the strip. |

### Nits round — `accept_with_nits` (2026-12-11)

- **N-5 — two enter durations, both live.** `StagePhase.Entering` carries `fromExit`. A swap (exit ran before) enters in `STAGE_ENTER_MS` = 120ms, per E02-REQ-33; an entry without a predecessor (the 600ms restore) enters in `CARD_ENTER_MS` = 180ms, per E02-REQ-34/DESIGN `card-enter`. `StagePresentation.enterMillis(phase)` picks between them, the slot animates with that value, and both paths are asserted (swap entry 120ms with a 120ms phase; restore entry 180ms with a 180ms phase).
- **N-9 — sequential crossfade is a deliberate choice.** INV-18 forbids two residents on the stage at once, so the outgoing fades out completely before the incoming starts; it cannot overlap. To keep the meeting frame from being fully transparent, the enter starts at `StagePresentation.ENTER_ALPHA_FLOOR` = 0.15 and rises to 1. The rule is tested (`the stage is never fully transparent on the frame where the phases meet`), so the next reviewer sees a decision, not a gap.
- **N-4 — the strip slot exists.** The column now renders a `stripDp`-tall slot between the stage and the map when `stripVisible` is on (56dp + 12dp reserved; E05 fills it). `BandLayoutTest` sums the column children with and without the slot: 780dp in both cases, map 234dp in both. With that, E05 needs only to flip `RideUiState.stripVisible` and draw inside the slot — no signature, no arithmetic.
- **N-3 — measurement and render share styles.** `scaledTextStyle(base, sp)` builds both the rendered digit/unit style and the one handed to `TextMeasurer`, so family, weight, `tnum` and tracking are identical in both paths. The condensed metric constant in `SpeedStageTest` is recalibrated to ≈0.47em per digit (emulator measurement: «104» at 148sp spans ≈198dp, i.e. 0.45em).
- **N-6 / N-8 — no unverifiable assertions.** `RideUiState.metricsVisible`/`fullSizeResident` are gone; tests read `state.painted.resident.sizeClass` (the same projection the renderer uses) or the phase. `assertNotNull` on a non-null type and `kind in entries` are removed; the sequence test now compares the painted kind with the phase's own resident, and alpha stays a separate assertion.
- **N-1 — zero screenshot re-shot.** `e02-s01-stage-a-zero.png` is captured only after the first drawn frame (the emulator frame counter is polled), so it shows the real layout — `0`, `0:00`, `0,0 км`, `0,0 км/ч` — not the system splash.
- Counts after this round: **84 new tests in seven suites** (`BandLayoutTest` 14, `CenterStageArbiterTest` 14, `RideFormatTest` 13, `RideSessionTest` 9, `SpeedStageTest` 9, `StatusRailTest` 13, `VeloTokensTest` 12); `:companion` 143 in total.
