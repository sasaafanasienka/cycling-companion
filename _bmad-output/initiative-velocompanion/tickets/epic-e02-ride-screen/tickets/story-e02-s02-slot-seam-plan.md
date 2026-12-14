---
title: 'Center-stage seam: one resident request, the size class and the media strip'
type: feature
ticket: '2'
created: '2026-12-12'
status: built
baseline_revision: 'ad29c1e4f39664597a460e2ab8e4c294dae4a3ba'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: [quick]
review_loop_iteration: 1
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - protocol/SCHEMA-v1.md
  - AGENTS.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E02-REQ-47, E02-REQ-48, E02-REQ-49, E02-REQ-50, E02-REQ-51, E02-REQ-52, E02-REQ-53, E02-REQ-54, E02-REQ-55, E02-REQ-153, E02-REQ-154, E02-REQ-155, E02-REQ-156. Invariants: INV-18, E02-INV-5.

**Problem:** story 1 left one resident shape and an arbiter, but the request cannot carry a kind the stage has not declared, the strip band has no switch its owner can flip, and the call signal that should raise `Call` to 900 is a value nobody writes or reads. Until those three exist, `E04` and `E05` must edit the stage instead of sending it a request.

**Approach:** open the resident kind to declaration (identity plus its canonical priority and size class) and let the stage accept a declared set; add the strip flag to the session with the rule that a full-size holder hides it; add `call (5)` to `NotificationEvent`, a companion reader that turns the `event` byte into a request, and a golden vector for it.

## Boundaries & Constraints

**Always:** INV-18 — no more than one center-stage item, the loser never partial; E02-INV-5 — every resident enters through one request and the stage never detects where it came from; E02-REQ-53 — only cards, calls and the full media card are full-size, so only they move the speed to stage B; E02-REQ-155 — without a reliable call signal the wire carries `posted` and the card stays at 800; E02-REQ-61/66-style restraint — no overlay, no spinner, no dialog anywhere in this seam; AD-5/ADR-005 — a new value of an existing enum is additive, layout and major untouched, an unknown value is a safe default plus a counter.

**Never:** card content (icon, sender, text, buttons) and the notification queue with its 3 s and 8 s — `E04`; the strip's track, artist and play/pause, its 8 s and its 600 ms return — `E05`; map render, puck, attribution — `E03`; stale marks, `ride_control(end)`, settings, brightness, degraded states; any new Gradle dependency; any change to `:protocol` beyond the new `event` value, its schema line and its vector; a second source of truth for the speed stage.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E02-REQ-47, 48, 54 | One request for every kind | notification, call and a fixture card declared by the test | each enters through `RideSession.request` and is drawn by its size class; the stage code is not touched | rejected request leaves the stage as it was |
| E02-REQ-52 | Unknown kind | a kind outside the accepted set; a foreign priority 850; a foreign size class | ignored, the current resident stays and no transition starts | no exception, `false` returned |
| E02-REQ-53 | Size class decides the stage | card, call, missed call, full media card, metrics, plus inline and full fixture kinds | stage B exactly when the size class is full-size; metrics and the strip keep stage A | — |
| E02-REQ-49, 50 | Strip band | `stripVisible` with the metrics in the centre | 68 dp (56 + 12) reserved, stage 242 → 174 dp, map still 234 dp, metrics bottom +68 dp, bands sum to the content height | — |
| E02-REQ-51 | Strip hides under a card | full-size request while the strip is visible | the strip flag drops on that request (one frame, ≤ 120 ms) and stays down until its owner asks again | strip never takes the stage |
| E02-REQ-55 | Metrics resident | nothing higher is active | metrics at priority 100 with no source pipeline, stage A | — |
| E02-REQ-153..156 | Call signal on the wire | `notification` frames with `event` 5, then 4, then 1, then an undeclared 6 | 5 → `Call` 900, 4 → `MissedCall` 800, 1 → `Notification` 800, 6 → `Notification` 800 and `unknown_event` +1 | a reader that does not know 5 shows `posted` at 800 and counts `unknown_event` |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/ride/Resident.kt` — `ResidentKind` becomes a declared value (`id`, `priority`, `sizeClass`) with companions `Call`/`Notification`/`MissedCall`/`Media`/`Metrics` and `CANONICAL`; `ResidentRequest` keeps `(kind, priority, sizeClass, source)`; `RESIDENT_PRIORITIES` becomes the canonical level set (100/700/800/900).
- `companion/src/main/kotlin/com/velocompanion/companion/ride/CenterStageArbiter.kt` — new constructor parameter `acceptedKinds: Set<ResidentKind> = ResidentKind.CANONICAL`; `request` rejects a kind outside it before any transition; the rest of the algorithm is untouched.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt` — passes `acceptedKinds` through; new `setStripVisible(Boolean)` records the owner's intent; `publish` derives `stripVisible` from the intent and whether the stage holds a full-size resident (winner or still fading loser) and never clears the intent; `RideUiState` carries both `stripRequested` and `stripVisible`.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt` — the reserved `Box` becomes `MediaStripBand` (328 × 56 dp surface, 12 dp above the map, empty `content` slot for `E05`); the one call site of `CenterStageSlot` now passes `cardContent`, the single place where a resident kind becomes card content.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/StageSlot.kt` — new: `StageContent` and `StageSlotRule.content/pick`, the tested rule for "metrics or card" and the seam the `cardContent` hook hangs on.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/CenterStageSlot.kt` — new additive parameter `cardContent: @Composable (Resident) -> Unit = { CenterCardStub() }`; the slot keeps size, entry, exit, return and placement, the kind brings the content.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MediaStripBand.kt` — new: the band, its `surface-over-map` material, the 1 dp `hairline` border and the 12 dp gap; no shadow.
- `companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt` — new: `event` byte → `ResidentRequest?`, injectable known set, `unknownEventCount`.
- `companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt`, `ui/RideActivity.kt`, `ride/RideSourceProvider.kt`, `src/debug/AndroidManifest.xml` — `demoStrip` option, `demo_strip` extra and the debug manifest note so the emulator can show the band.
- `companion/src/main/kotlin/com/velocompanion/companion/ui/theme/VeloTokens.kt` — exception to the "hands off `theme/*`" rule: **new size tokens only** (`MEDIA_STRIP_CORNER_DP` 16 dp from DESIGN `media-strip`); no existing token, colour or type is changed.
- `protocol/src/main/kotlin/com/velocompanion/protocol/payload/NotificationPayload.kt` — `NotificationEvent.CALL = 5`.
- `protocol/SCHEMA-v1.md` — the `notification` event list gains `5 call`.
- `protocol/src/test/kotlin/com/velocompanion/protocol/GoldenVectors.kt`, `TestFrames.kt` — vector `V23` on `event = call`, `EXPECTED_COUNT` 23.
- `_bmad-output/arch-velocompanion/arch-velocompanion.md` — the G2 vector table (lines 757–770) and the G2 gate row say 23 and list the new vector; ADR-004 has no vector table.
- Tests: `ride/ResidentSeamTest.kt` (new), `ride/StageSlotTest.kt` (new), `ride/NotificationResidentReaderTest.kt` (new), `ride/BandLayoutTest.kt`, `ride/RideSessionTest.kt`, `ride/CenterStageArbiterTest.kt`, `ride/SpeedStageTest.kt`.
- Do not touch: `MetricsRow.kt`, `StatusRail*`, the rest of `theme/*` (existing tokens), `:primary`, `build-logic`.

## Tasks & Acceptance

**Execution:**
- [x] `ride/Resident.kt` — declared kind with id/priority/size class, canonical five, canonical levels — E02-REQ-46, 53.
- [x] `ride/CenterStageArbiter.kt` — accepted-set check before the priority check; everything else unchanged — E02-REQ-47, 52, 54.
- [x] `ride/RideSession.kt` — `acceptedKinds`, `setStripVisible`, strip latch on a full-size holder — E02-REQ-49, 50, 51.
- [x] `ride/ui/MediaStripBand.kt`, `ride/ui/RideScreen.kt` — the band drawn in the reserved slot, empty content — E02-REQ-49.
- [x] `notifications/NotificationResidentReader.kt` — 5 → Call 900, 4 → MissedCall 800, 1/2 → Notification 800, 3 → no resident, unknown → Notification 800 + counter — the read side of E02-REQ-153..156; the `primary`'s write side of 153..155 belongs to `E04`.
- [x] `app/RideGraph.kt`, `ui/RideActivity.kt`, `ride/RideSourceProvider.kt` — `demo_strip` debug flag — E02-REQ-49 verification.
- [x] `payload/NotificationPayload.kt`, `protocol/SCHEMA-v1.md` — `call (5)`, additive, layout untouched — E02-REQ-153.
- [x] `protocol/test/GoldenVectors.kt`, `TestFrames.kt` — `V23` on `event = call`, count 23 — G2.
- [x] `_bmad-output/arch-velocompanion/arch-velocompanion.md` — 23 vectors in the table and in the gate row.
- [x] Tests for every matrix row, including the legacy reader that does not know 5.
- [x] Verify with the wrapper; capture the emulator strip screenshot.

**Acceptance Criteria:**
- E02-REQ-47: WHEN a resident is offered, the system shall accept it only through `ResidentRequest` and draw it by size class.
- E02-REQ-52: IF a request carries a kind outside the accepted set, THEN the system shall ignore it and keep the current resident.
- E02-REQ-53: WHEN only the size class differs, the system shall move the speed to stage B for full-size and keep stage A otherwise, whatever the kind.
- E02-REQ-49: WHILE the strip is visible, the system shall reserve 328 × 56 dp plus 12 dp above the map and keep the map at 30%.
- E02-REQ-50: WHILE the strip is visible, the system shall raise the metrics row by 68 dp and keep it visible.
- E02-REQ-51: WHEN a full-size card enters, the system shall hide the strip within 120 ms.
- E02-REQ-55: WHEN nothing higher is active, the system shall render the metrics at priority 100 with no source pipeline.
- E02-REQ-153: WHEN a call rings on the `primary`, the `primary` shall set `event` to call (5) in the notification frame. The value, its schema line, vector V23 and the reader's 900 mapping are built here; the `primary` that stamps it is `E04`'s notification pipeline and owns that check.
- E02-REQ-154: WHEN a call is missed on the `primary`, the `primary` shall set `event` to missed_call (4) in the notification frame. The reader's 800 mapping is built here; the stamping side is `E04`'s.
- E02-REQ-156: WHEN a `notification` frame carries `event` 1, the system shall place the Notification resident at 800.
- E02-REQ-155: IF the `primary` has no reliable call signal, THEN the `primary` shall send the notification frame with `event` posted. This story builds no sender and claims no check for it: the rule is verified in `E04`, where the notification pipeline lives. What is proven here is a different, reader-side fact — an unknown `event` value lands at 800 and increments `unknown_event` (ADR-005) — and that fact is not this requirement.

## Design Notes

**Why the kind is open and the accepted set is injected.** An enum in `ride/` would make `E04` edit the stage to add a kind, which is the opposite of `E02-REQ-54`, and would make `E02-REQ-52` untestable (an unknown kind could not be constructed). A declared value plus an `acceptedKinds` set keeps both real: the fixture kind is accepted when the test declares it (`CenterStageArbiter(clock, ResidentKind.CANONICAL + FixtureCard)`), and the same fixture against the default arbiter is the unknown-kind case. `E04`/`E05` need nothing: the canonical five already cover them, and a genuinely new kind is a declaration plus one line in the graph, never a change to `CenterStageSlot` or to the arbiter algorithm. Priority stays one of 100/700/800/900 — the ladder of `E02-REQ-28` is not negotiable by a new kind.

**Who owns the strip's return.** The scene owns hiding: while the stage holds a full-size resident — the winner, or the loser still fading out — the strip is not drawn, so `E02-REQ-51` costs one frame and cannot be violated by a forgotten branch. The scene does not own the strip's request: `stripRequested` is the owner's intent and stays set, so `stripVisible` is derivable (`stripRequested && stage has no full-size resident`) and `E05` never has to guess why the strip vanished or re-assert it after every card. The player's own 600 ms return (ADR-008) remains `E05`'s timer over its full card; the band, its place and its arithmetic stay the scene's.

**The card's content is a hook, the scene keeps the size.** `CenterStageSlot` chooses metrics or a card by size class, owns entry, exit, return and placement, and takes `cardContent: @Composable (Resident) -> Unit`; the single call site lives in `RideScreen`, where a resident kind becomes card content. `StageSlotRule.content/pick` is the tested rule behind that choice, so the slot's branch is provable on the JVM without Compose. The default is the `E02-AS-2` stub, which keeps the slot usable on its own.

**`removed` is not a resident.** `event` 3 means the card leaves the stage; mapping it to a fresh Notification resident would show a card on removal. The reader returns `null` for it and `E04` dismisses with `RemovedBySource`. The 800 default applies to the events that do carry a card (1, 2, and any unknown value).

**The vector table.** `ADR-004` has no vector table; the G2 table and its "22 штуки" count live in `arch-velocompanion.md` (lines 747 and 757–770). The new vector is added there and the count becomes 23, otherwise the spine and `GoldenVectors.EXPECTED_COUNT` disagree.

## Verification

**Commands:**
- `.\gradlew.bat check` — expected `BUILD SUCCESSFUL`, including `checkPlatformGuard` and `checkAppCopyParity`.
- `.\gradlew.bat test` — expected `BUILD SUCCESSFUL`; counts read from `companion/build/test-results/testDebugUnitTest/*.xml`, `protocol/build/test-results/test/*.xml`, `primary/build/test-results/testDebugUnitTest/*.xml`.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat assembleRelease` — expected `BUILD SUCCESSFUL`; `classes*.dex` of the release APK contains `RideSourceProvider` and neither `FakeRideFrameSource` nor `DebugRideInitializer`.
- `.\gradlew.bat lint` — expected `BUILD SUCCESSFUL`, no new error at `minSdk` 26.
- `adb install -r companion/build/outputs/apk/debug/*.apk`, `adb shell am start -n com.velocompanion.companion/.ui.RideActivity --ez demo_strip true`, `adb exec-out screencap -p` — expected: the 56 dp band 12 dp above the map, speed at 148 sp, metrics raised.

**Manual checks (if no CLI):**
- Emulator: strip band 328 × 56 dp, 12 dp above the map, map still 30%, speed 148 sp; with `--ez demo_card true` the band disappears and the speed drops to 60 sp.

## Implementation Notes

- 2026-12-12 — `ResidentKind` became a declared value (`id`, `priority`, `sizeClass`, equality on all three) with `CANONICAL` and `LEVELS`; the arbiter takes `acceptedKinds` (default `CANONICAL`). A test-only kind is declared by the test and passed in, so the third-kind case and the unknown-kind case are both real and neither touches `CenterStageSlot` or the arbitration algorithm. A declared kind still may not take a priority outside 900/800/700/100.
- 2026-12-12 — the strip is split into intent and visibility after review: `setStripVisible` records the owner's intent, `RideUiState` carries `stripRequested` and `stripVisible`, and visibility is derived from the intent plus the stage (no full-size resident, winner or fading loser). The intent is never cleared, so `E05` sees that its request stands. `MediaStripBand` draws the 328 × 56 dp band, the 12 dp gap and a 1 dp `hairline` border over `surface-over-map` α 0.92, with no shadow (the card's shadow exists because it overlaps a possibly bright map; the strip sits above it).
- 2026-12-12 — card content became a hook after review: `CenterStageSlot(..., cardContent: @Composable (Resident) -> Unit = { CenterCardStub() })`, plumbed from the single call site in `RideScreen`; `StageSlotRule` holds the tested metrics-or-card rule, so `E04`/`E05` bring content without touching size, entry or return.
- 2026-12-12 — the wire reader lives in `companion/notifications/NotificationResidentReader.kt`, not in `ride/`: the stage stays free of `:protocol`, and `E04` grows its pipeline in the same package. `removed (3)` returns `null` (no resident) because removing a card belongs to the source; the 800 default covers `posted`, `updated` and any unknown value. `unknownEventCount` is the ADR-005 counter; s08 wires it into the journal.
- 2026-12-12 — `NotificationEvent.CALL = 5`, `SCHEMA-v1.md` documents it, `V23` pins the frame, `EXPECTED_COUNT` is 23. ADR-004 has no vector table, so the G2 table and its count in `arch-velocompanion.md` (the gate row, the "23 штуки" heading and the new row) were updated instead.
- 2026-12-12 — debug only: the `demo_strip` extra and `RideSourceOptions.demoStrip` ask the session for the strip the same way `E05` will; nothing in release reads it. Release dex checked: `RideSourceProvider` present, `FakeRideFrameSource` and `DebugRideInitializer` absent.
- Verification (after the review round): `check`, `test`, `assembleDebug`, `assembleRelease`, `lint` green through the wrapper. Tests: companion 168 (+25), `:protocol` 87 (+4), primary 71; lint 0 errors, 3 pre-existing warnings. Release dex: `StageSlotRule` and `RideSourceProvider` present, `FakeRideFrameSource` / `DebugRideInitializer` absent. Emulator screenshots re-shot after the changes: `screenshots/e02-s02-strip-band.png` (band with its hairline border above the map, metrics raised, speed 148 sp) and `screenshots/e02-s02-strip-hidden.png` (card in the stage, strip gone, speed 60 sp).

## Plan Change Log

## Review Triage Log

Self-review pass, 2026-12-12. No reviewer subagent was available at this delegation depth, so the Quick lens was executed in-session against the staged diff; the standalone prompt for an independent re-run is beside this plan (`story-e02-s02-slot-seam-plan-quick.md`).

| Verdict | Location | Finding | Evidence / action |
|---|---|---|---|
| false | `notifications/NotificationResidentReader.kt` | `removed (3)` returns no resident while the story reads "any other value → 800". | Checked: ADR-009 says `removed` takes the card away immediately, so turning it into a fresh resident would show a card on removal — the defect would be the literal mapping, not the code. The deviation is recorded in Design Notes and in the story report; the 800 default covers `posted`, `updated` and every unknown value. |
| low | `ride/RideSession.kt` (`setStripVisible`) | The scene drops the strip request when a full-size holder takes the stage, so its owner must observe the state to get the strip back instead of relying on its own flag. | Verified: `E02-REQ-51` forces the hide, and the return timing is `E05`'s 600 ms (ADR-008), so the alternative — the scene re-showing it — would violate the same rule or steal the owner's timer. Documented in the KDoc. Rejected as low: the fix would add public surface (`stripRequested` in the state) for a contract that is already documented and observable. |
| low | `ride/ui/RideScreen.kt` | When the strip disappears, the stage grows back by 68 dp on the card's request frame, so the still-fading metrics row drops 68 dp for the 180 ms of the exit. | Verified by reading `BandLayout.bands` with `stripVisible` flipping at the request: the stage goes 174 → 242 dp and the metrics are bottom-aligned in it. This is the band arithmetic the layout is defined by, the row is fading out over those 180 ms, and no requirement asks for geometry pinning; the fix would add state to separate "band drawn" from "68 dp reserved". Rejected as low per the patch rule (more than a direct correction). |
| low | `ride/ui/RideScreen.kt`, `ride/ui/MediaStripBand.kt`, `ride/RideSession.kt` | Dead imports in files this change edits. | Verified with a symbol count before deleting: **ten**, not four — `Animatable`, `LinearEasing`, `tween`, `LaunchedEffect`, `FontWeight`, `StagePhase`, `StagePresentation`, `VeloTimings` in `RideScreen` (pre-existing from story 1), `fillMaxWidth` in `MediaStripBand`, `kotlinx.coroutines.Job` in `RideSession`. All ten removed; the earlier "four" in this row was wrong. |

### Review round 2 — `accept_with_nits` (2026-12-12)

| Verdict | ID | Finding | Resolution |
|---|---|---|---|
| high | F-1 | The slot still drew the stub itself: `CenterStageSlot` called `CenterCardStub()` with no content parameter, so `E04`/`E05` had to edit the slot for their cards. | Patched: additive `cardContent: @Composable (Resident) -> Unit = { CenterCardStub() }`, plumbed from the one call site in `RideScreen`; `StageSlotRule` holds the tested metrics-or-card rule and `StageSlotTest` proves a fake content is chosen for a full-size resident and never for an inline one, and that the choice does not move the stage. Placement (card top offset, rise) stays the slot's. |
| medium | F-4 | `setStripVisible` was one-way: the scene cleared the owner's request and only exposed `stripVisible`, so `E05` would lose the strip forever after the first card. | Patched: intent and visibility are separate — `RideUiState.stripRequested` (never cleared by the scene) and `stripVisible = stripRequested && no full-size resident on the stage` (winner, or the loser still fading). The session test now asserts the intent survives the card and the strip returns with the metrics. |
| low | F-2/F-3 | Dead imports: eight in `RideScreen`, one in `MediaStripBand`, one in `RideSession`. | Fixed, all ten; the count in the row above is corrected. |
| low | F-6 | The debug manifest comment did not mention `demo_strip`. | Fixed: the comment now lists `demo_card`, `demo_strip`, `version_incompatible`, `no_link`. |
| low | F-7 | `VeloTokens.kt` changed while the plan declared `theme/*` hands off, and the file was missing from the Code Map. | Fixed: the file is in the Code Map with an explicit exception — new size tokens only (`MEDIA_STRIP_CORNER_DP`); no existing token changed. |
| low | F-8 | `CenterStageArbiterTest.requestFor` silently fell through to metrics for an unlisted kind. | Fixed: `else -> error("тест не объявлял вид $kind")`. |
| low | F-9 | The level ladder comes from `CANONICAL` and `acceptedKinds` does not extend it, which the KDoc did not say. | Documented on `acceptedKinds`: the set extends kinds, not levels; the ladder (900/800/700/100) belongs to the stage and a new kind takes one of those levels. The existing test pins the behaviour. |
| low | F-10 | The strip had only a fill while the card has a `hairline` border and a shadow. | Decided explicitly: 1 dp `hairline` border added (same material as the card), no shadow — the card's shadow exists because it overlaps a possibly bright map, and the strip sits above it. Recorded in the `MediaStripBand` KDoc and in Implementation Notes. |
