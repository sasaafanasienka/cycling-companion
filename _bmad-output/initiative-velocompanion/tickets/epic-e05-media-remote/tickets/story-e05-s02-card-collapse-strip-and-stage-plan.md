---
title: 'Card collapses to the strip and yields the stage'
type: feature
ticket: '2'
created: '2026-12-18'
status: in-review
baseline_revision: '3d80f066e63f7c89f84c94209711719a22541542'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e05-media-remote/epic-e05-media-remote.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - protocol/SCHEMA-v2.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E05-REQ-50..72; INV-18, INV-19; OKR-5 (no journal/p95 here)

**Problem:** The full media card never leaves the center stage and no strip exists, so the card steals the stage forever, pause/notification/call cannot change its form, and the player button is a no-op with an active session.

**Approach:** Add a companion-local media form (full vs strip) and an 8 s dwell timer started at `StagePhase.Steady(Media)`; collapse the full card into the existing `media-strip` band (328×56dp, 12dp above the map), expand on strip tap/player button, and keep the form on pause. Reuse E02's arbiter and `setStripVisible`: the strip is not a resident, hides under any full-size card and while a notification/call temporarily yields media; restore after 600 ms in the previous form, with a fresh 8 s for a restored full card. Session end/removal hides both forms.

## Boundaries & Constraints

**Always:** INV-18 one stage item; INV-19 map floor (27%, puck, attribution untouched); E02 arbiter, resident priorities (call 900/notification 800/media 700/metrics 100) and 120/180/600 ms transitions are consumed unchanged; the strip is a separate non-resident band with metrics visible at 68 dp and speed stage A; the full card is the only holder of stage B; pause changes only the play/pause glyph; visibility is driven by session activity; `state=none` or a removed media notification is the only permanent exit; player button changes form only; no protocol v2.1, version, permission, manifest, release, journal, OKR script, E01/E02/E04 artifact, `stand-checks.md` or ticket-tree edits.

**Never:** s03 (`tap`/`applied` journal, p95, G7, OKR-7 pilot), E06/E03, a second center-stage resident or second surface, changing `CenterStageArbiter`/`ResidentKind`/`MediaStripBand` geometry, audio stack, `androidx.media`, `MediaController`, audio focus/stream, session list, access-denied UI/chip on companion; do not edit s01 story/plan.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E05-REQ-50..52 | Full card, 8 s, tap | Card reaches full opacity; 8 s without tap; tap on card body or transport button | Timer starts only at `Steady(Media)`; at 8 s collapses to strip via 180 ms exit; any card tap restarts 8 s | Tap while entering/not steady does not create an early collapse |
| E05-REQ-53..55 | Strip tap, button, content | Strip visible; tap strip; tap strip play/pause | Tap expands full card for fresh 8 s; play/pause sends the command and keeps the strip; strip shows track, artist, 48dp button | Pending command blocks strip button, no second send |
| E05-REQ-56..61 | Strip geometry and coexistence | Strip visible with metrics; full card shown | 328×56dp, 12dp gap above map, not a resident; metrics visible and raised 68dp; speed A; full card hides strip | No overlap with puck/attribution (existing E02 floor) |
| E05-REQ-62..63 | Pause, continuity | Session paused; active session no higher card | Form and size unchanged, only play/pause glyph; surface always card or strip | `state=none` clears; no strip without an active session |
| E05-REQ-64..67 | Higher card yields and restores | Notification/call occupies center; last higher card hides | Both forms hidden (strip immediately; full card through arbiter, call 120 ms, notification 180 ms per unchanged E02); primary never paused; surface returns after 600 ms in previous form; restored full card gets fresh 8 s | Queued higher cards restart the 600 ms wait; media does not flash during it |
| E05-REQ-68..69 | Session end | `state=none` or removed media notification | Both forms hidden; no strip remains; strip never returns | Displaced media copy removed from arbiter |
| E05-REQ-70..72 | Player button with session | Tap while full; tap while strip; playback state | Full→strip; strip→full for 8 s; playback state unchanged | Without session the s01 3 s no-player behavior remains |

</frozen-after-approval>

## Story coverage

- Covers: `E05-REQ-50`, `E05-REQ-51`, `E05-REQ-52`, `E05-REQ-53`, `E05-REQ-54`, `E05-REQ-55`, `E05-REQ-56`, `E05-REQ-57`, `E05-REQ-58`, `E05-REQ-59`, `E05-REQ-60`, `E05-REQ-61`, `E05-REQ-62`, `E05-REQ-63`, `E05-REQ-64`, `E05-REQ-65`, `E05-REQ-66`, `E05-REQ-67`, `E05-REQ-68`, `E05-REQ-69`, `E05-REQ-70`, `E05-REQ-71`, `E05-REQ-72`.
- Invariants: `INV-18`, `INV-19`.
- OKRs: none.

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt` -- own media form/dwell/restore state; fix `syncMediaStage` to stop bypassing E02's 600 ms restore; new `onMediaCardTap`/`onMediaStripTap`, player-button form toggle, `state=none` clearing; keep s01 commands/pending/no-player; clear timers on ride end.
- `companion/src/main/kotlin/com/velocompanion/companion/media/MediaModels.kt` -- add `MediaStripUi` (title/artist/playing/pending, enabled, «Применяется») derived from `MediaMetadata` using the existing card fallbacks.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt` -- add `mediaStrip: MediaStripUi?`; add `RideActions.onMediaCardTap`/`onMediaStripTap`.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MediaCard.kt` -- body tap callback resets dwell; expose the shared transport button/glyph and allow 48dp size.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MediaStripBand.kt` -- consume existing band: add optional `onClick` (whole strip expands), test tag, keep 328×56/12dp/16dp geometry.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/MediaStripContent.kt` (new) -- note 18dp, one-line title · artist (strip-title 20/24 700, strip-artist 14/18 500), 48dp play/pause; separate click target.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt` -- pass strip content and expand tap only when `state.stripVisible`; no second surface.
- `companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt` -- pass card body tap into `MediaCard`.
- `companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt` -- wire the two new actions to `RideSession`.
- `companion/src/main/kotlin/com/velocompanion/companion/ui/theme/VeloTokens.kt` + `Theme.kt` and their `primary/...` mirrors -- strip typography and dimensions (`STRIP_*`, note 18dp); both copies identical for `checkAppCopyParity`.
- `companion/src/debug/kotlin/com/velocompanion/companion/app/DebugRideInitializer.kt` -- debug-only s02 scenarios (collapse, strip, pause forms, notification/call hide+restore, state-none strip) through real frames; no release code.
- Tests: `companion/src/test/.../ride/MediaRideSessionTest.kt` (replace the s01 no-op/no-timer assertions with s02 behavior; add fake-clock E05-REQ-50..72, strip visibility/metrics/stage, pause form, notification/call hide+600 ms restore in both forms, fresh 8 s, state-none strip, player toggle), `media/MediaCardUiTest.kt` (strip content model), `ride/MediaCardGeometryTest.kt` (strip tokens 56/328/12/16, 48dp button, strip-title/artist).
- Do not change: E02 `CenterStageArbiter`, `ResidentKind`, `CenterStageSlot`, `BandLayout`, `CardOverlap`, `SpeedStage`, `NotificationQueue`/E04 queue/timer/card logic, `MediaStripBand` geometry, protocol/journal/OKR/versions/tickets.

## Tasks & Acceptance

**Execution:**
- [ ] `RideSession.kt` -- media form state, 8 s dwell, tap reset, expand/collapse, player-button toggle, higher-card yield + 600 ms restore in previous form, fresh full timer, `state=none` clears both; fix `syncMediaStage` not to preempt E02 restore -- core E05-REQ-50..72.
- [ ] `MediaModels.kt`, `RideUiState.kt` -- strip model and new state/actions -- UI content and callbacks.
- [ ] `RideActivity.kt`, `RideScreen.kt`, `MediaCard.kt`, `MediaStripBand.kt`, `MediaStripContent.kt`, `RideGraph.kt` -- wire body tap, strip content/tap/button, player toggle; keep strip separate from the stage.
- [ ] `VeloTokens.kt` + `Theme.kt` (companion + primary mirrors) -- strip tokens -- no literals and copy parity.
- [ ] `DebugRideInitializer.kt` -- debug-only s02 scenarios and ack simulation -- emulator evidence.
- [ ] Tests in the Code Map -- every E05-REQ-50..72 behavior; replace s01 temporary assertions -- JVM proof.
- [ ] Emulator `Pixel_9` -- debug companion; capture card→strip 56dp, metrics/stage A, pause both forms, notification/call hide+restore 600 ms in previous form, player toggle, state-none strip; save `e05-s02-*` screenshots/UI dumps -- both-level evidence.

**Acceptance Criteria:**
- E05-REQ-50..52: WHEN the full card reaches full opacity, the 8 s timer starts; after 8 s without a tap it collapses to the strip; any tap on the card restarts the timer.
- E05-REQ-53..55: WHEN the strip is tapped it expands the full card for a fresh 8 s; WHEN the strip play/pause is tapped it sends the command without expanding; the strip shows track, artist and a 48dp button.
- E05-REQ-56..61: the strip is a separate 56dp band, 328dp wide, 12dp above the map, not a resident; metrics stay visible raised 68dp, speed is stage A; a full card hides the strip.
- E05-REQ-62..63: WHEN the session pauses, the media surface keeps its form and visibility and changes only the play/pause icon; while the session is active and no higher card occupies the stage, the surface is visible as card or strip.
- E05-REQ-64..67: WHEN a notification or call occupies the stage, both forms hide and the primary is not paused; WHEN the last higher card hides, the surface returns after 600 ms in its previous form and a restored full card gets a fresh 8 s.
- E05-REQ-68..69: WHEN the session ends or its media notification is removed, both forms hide and the surface does not return; no strip without an active session.
- E05-REQ-70..72: the player button collapses a full card, expands a strip for 8 s, and never changes the playback state; without a session s01's 3 s no-player state remains.
- Boundaries: no second stage resident, no E02/E04 rewrites, no protocol/journal/version/audio/dependency/access-UI changes; s01 story/plan untouched.

## Implementation Notes

- Branch `feat/e05-s02-card-collapse-strip-and-stage`, baseline `3d80f066e63f7c89f84c94209711719a22541542`. Only the companion, its debug source set, the shared theme/token copies and the tests changed; no primary runtime, protocol, version, manifest, journal, OKR or E01/E02/E04 code changed.
- Replaces s01's temporary assertions in `MediaRideSessionTest`: "paused media stays full ... no s02 collapse timer" and "an active session player button does not toggle the form in s01" now assert the s02 behavior (the paused card collapses on its 8 s; the player button toggles full ↔ strip). s01 story/plan are not edited.
- `RideSession` owns `MediaForm` (FULL/STRIP), the 8 s dwell job, `mediaHiddenByHigher` and the 600 ms restore job. The dwell starts only in `Steady(Media)` with form FULL, is restarted by `onMediaCardTap`/`onMediaCommand` on the full card and by a strip tap/player-button expansion, and is not restarted by metadata/pause. Collapse/player-button full→strip calls `arbiter.dismiss(Media)` (also removing a displaced copy), so a higher card cannot bring the full form back after the rider chose the strip. Strip→full requests the existing Media resident again; the timer starts when it reaches Steady.
- The strip is the existing `MediaStripBand` with `stripRequested` owned by E05 and E02's `stripVisible = stripRequested && !stageHasCard` still deciding visibility. `updateMediaVisibilityState` clears the strip request at higher-card preemption and schedules a 600 ms return from the last higher card's dismissal (E02's `RETURN_DELAY_MS`); a new higher card cancels the deadline. `syncMediaStage` was fixed so it no longer bypasses E02's 600 ms return deadline and never requests a full card while the form is STRIP or media is hidden. A full card displaced by a notification/call is still restored by the E02 arbiter; the restore job only clears the hidden flag at the same deadline. `state=none`/ride end cancels every job, clears `stripRequested` and dismisses the Media resident/displaced copy.
- Pause changes only `MediaCardUi.playing` / `MediaStripUi.playing`; no dismiss/request and no dwell restart. The player button calls only the form toggle; no media command is sent.
- UI: `MediaStripContent` shows the 18dp note, one line «трек · исполнитель» (strip-title 20/24 700, strip-artist 14/18 500; pending shows «Применяется» in accent) and a 48dp play/pause via the shared transport button. `MediaStripBand` gained an optional whole-strip click and the `media-strip` tag; `MediaCard` gained an optional body tap (transport buttons reset through the command path). `RideScreen` passes the strip content and tap; `RideActivity`/`RideGraph` wire the card tap and strip tap. Theme/token copies were updated in both applications for `checkAppCopyParity`.
- Debug-only scenarios added to `DebugRideInitializer` through real frames: `strip_paused`, `preempt_strip`, `call_strip`, `call_full`, `none_strip` (existing `card`, `paused`, `preempt`, `pending`, `none` also exercise s02). Release has none of this.

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; reviewed the full diff, the new tests and the emulator evidence manually). No intent_gap or bad_plan loopback was needed.

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| s01's `syncMediaStage` requested Media as soon as the stage was steady after a notification, bypassing E02's 600 ms return deadline (E05-REQ-66) | high | patch | The request is now gated by `mediaHiddenByHigher`/the restore job and `arbiter.nextDeadlineMillis()`; both full-card and strip 600 ms returns are covered in `MediaCollapseStripTest` and the emulator before/after screenshots. |
| The collapsed card could have left a displaced Media copy in the arbiter, so a notification could restore the full form after the rider chose the strip | medium | patch | `collapseMediaToStrip` calls `arbiter.dismiss(Media, RemovedBySource)` to drop the displaced copy; the player-button full→strip path uses the same method. |
| The existing s01 audit checked the literal `VeloDimens.MEDIA_BUTTON_DP.dp` in `MediaCard.kt`; parameterising the shared transport button's size removed that literal | low | patch | The default parameter is now `size: Dp = VeloDimens.MEDIA_BUTTON_DP.dp`, so the 64dp card geometry stays audited and the strip passes `VeloDimens.ACTION_DP.dp`. |
| E02's existing notification exit is 180 ms (call 120 ms); E05-REQ-64 asks for both forms hidden within 120 ms | note | keep | The story forbids rewriting the arbiter's 120/180/600 transitions. The strip hides at the request (0 ms); the full card yields through the unchanged arbiter (call 120 ms, notification 180 ms). This is the only constraint-driven reading recorded here; E02 is not changed. |

## Design Notes

- **One surface, two forms.** `mediaForm` (FULL/STRIP) lives in `RideSession` and is companion-local (ADR-008); no frame carries it. The strip is not a resident: the full card is the existing Media resident at 700, the strip is `stripRequested` on the existing E02 band. `stripRequested` is owned by E05 while a session is active; `stripVisible` stays E02's derivation (`stripRequested && !stageHasCard`), so a full-size card hides the strip and stage A/metrics 68dp come from the existing layout.
- **Dwell timer.** One job, started only in `Steady(Media)` while form=FULL and not yielded; card body tap and transport taps restart it; metadata updates/pause do not. The timer collapses by dismissing the Media resident (E02's 180 ms exit) and switching the form; the strip appears when the card is no longer painted. A restored full card gets a new timer when it reaches Steady again.
- **Higher cards.** A notification/call hides the strip immediately (owned request cleared, `stripRequested=false`) and yields the full card through the arbiter. E02 already restores a displaced full-size Media resident after 600 ms; `syncMediaStage` must not request Media during that gap (`nextDeadlineMillis`/hidden gate). For a strip (not a resident) the 600 ms deadline is scheduled when the last higher card is dismissed and canceled if another higher card requests; at the deadline the strip returns. A full card that comes back on its own gets a fresh 8 s. E02's own 180 ms notification exit / 120 ms call preempt are not changed (the story forbids rewriting them); the strip itself hides at request time, within 120 ms.
- **Pause.** Playback state changes only `MediaCardUi.playing`/`MediaStripUi.playing`; it never calls dismiss/request and never restarts the dwell timer. Session `state=none` (or ride end) resets form to FULL, cancels all media jobs, clears the strip request and dismisses the Media resident/displaced copy.

## Verification

**Commands (only `gradlew.bat`):**
- `.\gradlew.bat test` — BUILD SUCCESSFUL; XML counts: `:protocol` 85, `:primary` 288, `:companion` 643 tests, 0 failures, 0 errors, 0 skipped.
- `.\gradlew.bat assembleDebug` — BUILD SUCCESSFUL; both debug APKs built.
- `.\gradlew.bat lint` — BUILD SUCCESSFUL (lintDebug green for both apps).
- `.\gradlew.bat check` — BUILD SUCCESSFUL, including `checkAppCopyParity` and `checkPlatformGuard`.
- `.\gradlew.bat assembleRelease` — BUILD SUCCESSFUL; both release APKs built (debug-only s02 scenarios absent from release).
- `.\gradlew.bat :companion:dependencies` — 6562 lines, 0 matches for `androidx.media`.
- New/updated JVM coverage: `MediaCollapseStripTest` (15 fake-clock tests: timer start at full opacity, 8 s collapse, card body/transport tap reset, strip tap expansion + fresh 8 s, strip button without expansion, pause keeping full/strip form, notification/call hiding both forms, 600 ms restore in both forms, queued notification cancelling restore, fresh 8 s on restored full card, `state=none` hiding strip and cancelling restore, player-button toggle without playback change); `MediaRideSessionTest` (two s01 temporary assertions replaced with s02 behavior); `MediaCardUiTest` (strip model: title/artist, playing/paused, unknown-track/ellipsis, pending); `MediaCardGeometryTest` (strip tokens 56/328/12/16/48/18 and 20/14 typography, 68dp band, 12dp gap above the map, metrics 68dp raise, stage A); `MediaSourceAuditTest` (strip content is on the existing band, only play/pause, no second surface; tap wiring).

**Emulator (Pixel_9 AVD, Android 17/API 37, 945×2185, density 420, serial emulator-5554; debug companion; debug-only scenarios through real `:protocol`/`CompanionRideFeed`):**
- Evidence in `screenshots/`: `e05-s02-full-card.png`/`-ui.xml` (stage B card), `e05-s02-strip.png`/`-ui.xml` (56dp strip, metrics, stage A), `e05-s02-paused-full.png`, `e05-s02-paused-strip.png`, `e05-s02-strip-playing.png`/`e05-s02-strip-paused-after.png` (pause in strip changes only the glyph), `e05-s02-card-tap-reset-still-full.png` (tap at 9 s keeps the card full past the original 11 s collapse) and `e05-s02-card-tap-reset-then-strip.png`, `e05-s02-expanded-from-strip.png`, `e05-s02-expanded-from-player.png`, `e05-s02-strip-from-player-full.png`, `e05-s02-strip-button-pending.png` (strip play/pause shows «Применяется», stays strip, button blocked), `e05-s02-notification-over-full.png` and `e05-s02-notification-over-strip.png` (strip hidden, notification shown), `e05-s02-full-restored.png` and `e05-s02-strip-restored.png` (same form returns), `e05-s02-call-over-full.png`/`e05-s02-full-restored-after-call.png`, `e05-s02-call-over-strip.png`/`e05-s02-call-strip-restored.png`, `e05-s02-strip-before-none.png`/`e05-s02-strip-after-none.png`/`-ui.xml` (strip gone for good), plus `e05-s02-media-bounds.txt` with all measurements.
- Measurements: card [42,1030][903,1545] = 861×515 px = 328.0×196.2 dp; strip [42,1393][903,1540] = 861×147 px = 328.0×56.0 dp; strip bottom 1540 vs map top 1572 = 32 px = 12.19 dp; strip play/pause [745,1404][871,1530] = 126×126 px = 48.0×48.0 dp; player button [498,116][624,242]; metrics visible with strip and speed at the large stage A value; puck [326,1806][620,2100] and attribution [672,2066][924,2103] are below the map top and never covered.
- The 600 ms restore and 8 s dwell deadlines are proved on the fake clock (`MediaCollapseStripTest`); the emulator shows the before/after forms and the strip/notification/call screenshots. The exact mid-transition gap is not claimed from the emulator.
- Open / not claimed: real third-party players, F-4, G7, OKR-5 p95 and OKR-7 pilot remain s03/HITL; the emulator is not a real phone. No HITL in s02. Haptic on the strip button is implemented through the shared transport button and source-audited, not measured on a device.
- E05-REQ-64 constraint note: the strip is hidden at the notification/call request (inside 120 ms); the full card yields via the unchanged E02 arbiter (call exit 120 ms; notification exit 180 ms). Changing the notification exit would rewrite E02's transition, which the story forbids.
- 2026-12-18 — owner accepted the current E05-REQ-64 behavior as is: the full card yields to a notification through the unchanged E02 arbiter in 180 ms (call 120 ms) and the strip hides immediately; no code or E02 change.
