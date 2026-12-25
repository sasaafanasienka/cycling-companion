---
title: 'Media widget follow-ups: three strip controls, no notification echo, smooth updates'
type: feature
ticket: '4'
created: '2026-12-18'
status: done
baseline_revision: '8ae6493ef88dece3cada0f92672cf7fd9a82150d'
route: full
route_source: auto
risk: high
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
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - protocol/SCHEMA-v2.md
  - docs/journal-format-v1.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E05-REQ-83, E05-REQ-84, E05-REQ-85, E05-REQ-86, E05-REQ-87, E05-REQ-88, E05-REQ-89, E05-REQ-90, E05-REQ-91, E05-REQ-92, E05-REQ-93, E05-REQ-94, E05-REQ-95, E05-REQ-96, E05-REQ-97, E05-REQ-98, E05-REQ-99, E05-REQ-100, E05-REQ-101, E05-REQ-102, E05-REQ-103, E05-REQ-104, E05-REQ-105, E05-REQ-106, E05-REQ-107, E05-REQ-108; INV-3, INV-5, INV-17, INV-18, INV-19

**Problem:** The player's own media notification is echoed into the E04 zone as an ordinary card, so pause and track change make the widget vanish and reappear; metadata changes replace the surface instead of updating it in place; the 56dp strip has only one play/pause control; and form, strip, metrics and content changes are hard cuts.

**Approach:** Route each notification classified as media (`CATEGORY_TRANSPORT` or `EXTRA_MEDIA_SESSION`) only to the existing E05 media bridge, before any E04 filter, id, frame or journal line; give a removed media notification a short replacement grace window on `primary` so a track-change re-post never sends `state = none`; update the existing companion surface in place; put previous/play-pause/next with 48dp targets on the unchanged 328×56dp strip (all blocked while pending); and animate the media band, metrics lift and in-place content with existing E02 timings or short tokens ≤240ms, zero under reduce motion. Update `DESIGN.md` and `EXPERIENCE.md#media-player` for the new strip/motion contract.

## Boundaries & Constraints

**Always:** INV-3 (no audio across devices), INV-5 (explicit denied state, ride screen reachable), INV-17 (no player picker), INV-18 (one stage item; strip stays a non-resident band), INV-19 (27% map floor, puck and attribution clear); the full card stays 328×196dp with 3×64dp transport buttons and 12dp gaps; the strip stays 56dp high, 328dp wide, 12dp above the map, metrics +68dp, stage A and the 8s/600ms/1.5s timers; E02 priorities, one-resident rule and 120/180/600ms timings unchanged; no protocol/schema/version/manifest/dependency/audio/access-UI/journal-format/OKR-script change; media is `CATEGORY_TRANSPORT` or carries `EXTRA_MEDIA_SESSION`; non-media notifications (including music-app messages), calls and missed calls keep the E04 path; minSdk/guarded API reads stay in `platform/`.

**Never:** No new command/frame, volume/album art/library/player picker; do not rewrite E01/E02/E04 production behavior or their story/plan/epic/`stand-checks.md` files; do not edit s01–s03 story/plan files or the epic/`tickets.toml`; do not mark tickets or merge the PR; do not change `VeloBuild.kt`, versions or release; do not claim real-phone acceptance (open HITL on owner's two phones with Yandex Music and Spotify); leave G7/F-4/OKR-7 open.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E05-REQ-83..89 | Media vs non-media routing | `CATEGORY_TRANSPORT`, `EXTRA_MEDIA_SESSION`, ordinary message from a music app, normal message, call, missed call, filter all/calls-only | Media only to media bridge: no E04 frame/icon/`notification_posted`/filter/`filtered`/queue; update and removal still reach media bridge; non-media, calls and missed calls keep the E04 path unchanged | No media event allocates a notifId; own package and access gates unchanged |
| E05-REQ-90 | No E04 card for media on companion | Media notifications never produce E04 frames; companion receives only `media_metadata` | No notification card or queue entry for media; ride media surface only | `state=none` only ends the surface |
| E05-REQ-91..95 | In-place updates and replacement | Pause/play, title/artist/player change, re-post/replace notification during active session, final removal/session destroy | Same title/artist/player/icon surface updates in place with form preserved; replacement sends no `state=none` and is one update; final removal or session destroy hides the surface | Removal grace is not a hidden new session; destroy cancels grace and sends none once |
| E05-REQ-96..101 | Three-control strip | Strip after 8s; taps prev/play-pause/next; command pending; full card | Strip 56dp/328dp outside center, track + artist + three 48dp buttons; each tap sends 1..4 without expanding; all three blocked while pending with «Применяется»; full card stays 3×64dp | No second command while pending; tap on button never expands; strip tap expands |
| E05-REQ-102..108 | Motion and reduce motion | Card↔strip, strip appear/disappear, metrics lift, text/icon/pending change, notification/call preemption, reduce motion on | Band size/content, strip appearance, 68dp metrics lift and in-place text/pending/icon changes animate and finish ≤240ms; preemption uses E02 120/180/600ms; reduce motion is 0ms; E02 priorities/INV-18/27% floor unchanged | No sharp jump; no surface hide/recreate on content update; no E04 rework |

</frozen-after-approval>

## Code Map

- `primary/src/main/kotlin/com/velocompanion/primary/notifications/NotificationRouting.kt` (new) — pure E05-REQ-83 classification (`category == "transport"` or media-session extra) and media/E04 destination; no Android imports so JVM can test it.
- `primary/.../platform/NotificationListenerAccess.kt` — `isMediaNotification()` delegates to the pure classification; token read stays here.
- `primary/.../notifications/PrimaryNotificationBridge.kt` — `Sink.onPosted`/`onRemoved` gains the listener's `isMedia` flag; media still goes through `onMediaPosted`/`onMediaRemoved`.
- `primary/.../notifications/PrimaryNotificationListener.kt` — compute `isMedia` once per posted/removed event, pass it to the E04 sink, and keep media token/removal delivery to the media bridge; replay only media.
- `primary/.../notifications/PrimaryNotificationPipeline.kt` — early-return media before own-package/filter/id allocation and before `onNotificationPosted`; transport category guarded even if the flag is absent; removal path guarded too.
- `primary/.../app/PrimaryPairingGraph.kt` — pass `isMedia` to the pipeline; give `PrimaryMediaBridge` a coroutine scheduler for the replacement grace; no other sink behavior change.
- `primary/.../media/PrimaryMediaBridge.kt` — injectable `RemovalTimer`; removal keeps the binding during a short grace window, cancels on replacement/post/destroy/access loss, and emits `state=none` only at the end or on session destroy; publish old removal tests updated.
- `primary/src/test/.../notifications/` — pure routing test; pipeline tests for media/transport exclusions and preserved calls/missed/ordinary; media/missed source audit updates.
- `primary/src/test/.../media/PrimaryMediaBridgeTest.kt` — fake timer; replacement, re-post same key, destroy during grace, final removal, no duplicate none.
- `companion/.../media/MediaModels.kt` — `MediaStripUi.buttonsEnabled` for all three strip controls (pending blocks them); keep title/artist/unknown/ellipsis fallbacks.
- `companion/.../media/MediaMotion.kt` (new) — pure duration rule: `0` under reduce motion, otherwise clamp to `VeloTimings` token ≤240ms.
- `companion/.../media/MediaStripLayout.kt` (new) — pure progress arithmetic: strip 68dp, stage −68dp, metrics lift 68dp.
- `companion/.../ride/ui/MediaStripContent.kt` — two-line track/artist, no note glyph, previous/play-pause/next 48dp buttons with content descriptions and tags; pending label replaces the secondary line; pending disables all three.
- `companion/.../ride/ui/MediaCard.kt` — in-place Crossfade for player/title/artist/pending label and play/pause glyph; shared `TransportButton` gets the same crossfade and reduce motion; geometry unchanged.
- `companion/.../ride/ui/MediaStripBand.kt` — keep 328×56/12dp geometry and whole-strip expand target; content stays in `content`.
- `companion/.../ride/ui/RideScreen.kt` — animate the E02 strip band: strip height 68·progress, stage height 242−68·progress (metrics lift exactly 68dp), strip fade/slide; reduce motion instant; map height unchanged.
- `companion/.../ride/ui/Motion.kt` — keep `rememberReduceMotion()`; UI consumes it for all new animations.
- `companion/.../ride/RideSession.kt` + `RideUiState.kt` — confirm metadata/pause updates keep the same form/visibility, and replacement (metadata only) never hides/recreates; no form/timer/pending semantics change.
- `companion/.../ui/theme/VeloTokens.kt` + `primary/.../ui/theme/VeloTokens.kt` — add short media motion tokens in both identical copies (copy parity).
- `companion/src/debug/.../DebugRideInitializer.kt` — debug-only s04 scenarios for in-place track change (full and strip) and pause on the three-button strip; release untouched.
- `companion/src/test/.../media/MediaCardUiTest.kt`, `ride/MediaCardGeometryTest.kt`, `media/MediaSourceAuditTest.kt`, `ride/MediaCollapseStripTest.kt`, `ride/MediaMotionTest.kt` (new) — update old one-button assertions with dated notes, add three-button/pending/geometry/token/reduce-motion/in-place tests.
- `_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md` — Media strip/card components, Layout & Spacing, motion tokens for three controls and micro-animations.
- `_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player` — strip buttons, in-place updates/replacement, no E04 echo, micro-animations/reduce motion.
- Do not change: `CenterStageArbiter`, `ResidentKind`, `BandLayout` arithmetic, `CardOverlap`, `SpeedStage`, E02/E04 card/queue/timer logic, `MediaStripBand` geometry, protocol/journal/OKR/versions/tickets.

## Tasks & Acceptance

**Execution:**
- [x] Primary routing: pure classifier and `isMedia` flow through bridge/listener/pipeline; media stops before E04 filter/frames/`notification_posted`/`filtered`; non-media/calls/missed unchanged; tests.
- [x] Primary replacement: injectable removal timer and grace window in `PrimaryMediaBridge`; graph scheduler; replacement/re-post/destroy/final-removal tests.
- [x] Companion strip: three 48dp controls, track/artist, pending blocks all three, tags/content descriptions, back to 56/328; update old one-button tests and geometry/token tests.
- [x] Companion motion: strip/band/metrics animation in `RideScreen`, in-place Crossfade in card/strip, reduce-motion zero-duration rule, motion tests/source audit.
- [x] Developer docs: `DESIGN.md` and `EXPERIENCE.md#media-player` updated; debug-only mock scenario for in-place update.
- [x] Verification: JVM suites, `assembleDebug`, `lint`, `check`, `assembleRelease`, `:companion:dependencies`; Pixel_9 debug emulator evidence for three buttons, in-place update, no extra card, transitions and reduce motion; leave real-phone HITL open.

**Acceptance Criteria:**
- E05-REQ-83..89: WHEN a notification is `CATEGORY_TRANSPORT` or carries `EXTRA_MEDIA_SESSION`, the primary shall route it only to the media bridge, send no E04 notification/icon frame, write no `notification_posted` and no filter/`filtered`; non-media, calls and missed calls keep E04.
- E05-REQ-90: the companion shall show no E04 card/queue entry for a media notification.
- E05-REQ-91..95: WHEN metadata or playback changes, the same surface updates title/artist/player/icon in place without hide/collapse/expand; WHEN a player replaces its media notification during an active session, no `state=none` is sent and the same surface updates; final removal or session destroy hides it.
- E05-REQ-96..101: the strip shall show prev/play-pause/next, each 48dp, with track and artist, keeping 56dp/328dp; each button sends its command without expanding; all three block while pending; full card stays 3×64dp.
- E05-REQ-102..108: card↔strip, strip appear/disappear, 68dp metrics lift and in-place text/icon/pending changes animate in ≤240ms; reduce motion applies 0ms; preemption uses E02 transitions and does not change E02 priorities, INV-18 or the 27% floor.
- Manual/HITL: real-phone acceptance on two phones with Yandex Music and Spotify stays open, as do G7/F-4/OKR-7.

## Implementation Notes

- 2026-12-18 — Headless delegated build at depth 1: no human checkpoint and no reviewer subagent available; the plan is approved by the delegation prompt and review is a self-review pass (`lenses_ran: []`). Branch `feat/e05-s04-media-widget-followups`, baseline `8ae6493ef88dece3cada0f92672cf7fd9a82150d`. Only primary/companion runtime, debug source set, tests, UX docs and screenshots changed; no protocol/version/manifest/dependency/journal/OKR/E01/E02/E04 artifact and no s01–s03 story/plan/epic/`tickets.toml` edit.
- Routing (A): new pure `NotificationRouting` classifies `CATEGORY_TRANSPORT` or the media-session extra; `platform/NotificationListenerAccess.isMediaNotification()` delegates to it. The listener computes `isMedia` once and passes it to the E04 sink; the pipeline refuses media before own-package/filter/id/icon/`notification_posted`; a transport category is a second guard. Removal classification uses `removed.notification?.isMediaNotification() == true`. The graph forwards the flag; media updates/removals still reach the media bridge. Non-media, calls and missed calls keep the E04 path.
- Replacement (B): `PrimaryMediaBridge` takes a required `RemovalTimer`; a media removal arms `REMOVAL_GRACE_MS = 400` while keeping the binding, a same-key re-post or a successfully bound replacement cancels it, a failed replacement resolution leaves it, and session destruction/release cancels it and sends `state=none` at once. The graph schedules the timer with `scope.launch { delay; action }`. The old s01 removal test now exercises the grace (fake timer); the companion surface/timers are untouched and metadata/pause updates already keep the form.
- Strip (C): `MediaStripContent` has two text lines (title 20/24, artist 14/18), no note glyph, and three 48dp `TransportButton`s with 4dp gaps, tags and content descriptions; the 152dp text column keeps the 328dp width, 56dp height and 68dp band. `MediaStripUi.buttonsEnabled` blocks all three while pending; the pending label replaces the artist line in accent. Old one-button assertions were replaced in `MediaSourceAuditTest`, `MediaCardUiTest` and `MediaCollapseStripTest` (s02 story/plan untouched).
- Motion (D): `MediaMotion.durationMs` returns 0 under reduce motion and clamps to 240ms; new mirrored tokens `MEDIA_STRIP_APPEAR_MS`/`MEDIA_CONTENT_FADE_MS` = 120 in both `VeloTokens.kt`. `RideScreen` animates the strip band with one progress (strip height 68×p, stage 242−68×p, strip fade/slide) through the pure `MediaStripLayout` height rule, so the map stays fixed and the metrics row lifts 68dp; text/pending lines use `Crossfade`, the play/pause glyph a manual two-glyph alpha crossfade. Card entry/exit and preemption remain E02's 120/180/600ms. `rememberReduceMotion()` is read in every new animation.
- Accessibility discovery: `Crossfade` inside the clickable `TransportButton` removed the button's accessibility role and contentDescription (uiautomator saw `android.view.View`, empty desc instead of `android.widget.Button` + description). Replaced the glyph with `AnimatedTransportGlyph` inside the same Box and added explicit `disabled()` semantics while disabled; final dumps show the Button class and the three descriptions.
- Debug-only: `demo_media=card_track` and `strip_track` emit a metadata/player change for the full card and the strip through real protocol frames; release has none. Existing scenarios unchanged.
- Emulator evidence (Pixel_9 AVD emulator-5564, API 37, 945×2185, debug companion, debug simulated primary): `screenshots/e05-s04-*` — full card [42,1030][903,1545] = 328×196dp; strip [42,1393][903,1540] = 328×56dp, three 126×126px = 48dp buttons with descriptions; strip text changed in place (Плот/Земфира → Второй трек/Другой исполнитель) with identical bounds; full card changed in place (Spotify/Плот/Земфира → Яндекс Музыка/Второй трек/Другой исполнитель) with identical bounds and no notification-card node in dumps; pending screenshot shows «Применяется» with grey/disabled glyphs and the tap journal shows delta=1 for two back-to-back taps; reduce-motion screenshots with `animator_duration_scale=0`; `e05-s04-motion.mp4` (screenrecord, 22s) covers collapse, tap-expand and collapse again. Bounds/scenario summary in `screenshots/e05-s04-media-bounds.txt`. Emulator is not a real phone; the owner's phones were untouched.
- Open/HITL: real-phone acceptance on two phones with Yandex Music and Spotify (three strip buttons, no extra cards/flicker on pause/track change, micro-animations, reduce motion) was not run; G7, F-4 and OKR-7 remain open. Primary routing was JVM/source-audited and not exercised with a real listener and third-party players on the emulator.

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; read the complete diff and ran the plan's verification commands). No intent_gap or bad_plan loopback was needed. Verdict counts after fix: high 0, medium 1, low 1, false 0, maybe-false 0.

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| `Crossfade` inside the clickable `TransportButton` removed the button role and contentDescription from the accessibility tree | medium | patch | Emulator dump showed `android.view.View` with empty content-desc where s01/s02 had `android.widget.Button` + description. Replaced the glyph crossfade with `AnimatedTransportGlyph` inside the same Box and added explicit `disabled()` semantics; final dumps show Button with descriptions for the three strip controls and the full card. |
| The s01 removal test and s02 one-button source assertions pinned pre-s04 behavior | low | patch | Updated the removal test to the grace timer and replaced the one-button assertions with three-button/pending/title-artist assertions; s01/s02 story/plan files untouched. |
| Emulator uiautomator dumps of the pending state are timing-sensitive because the 1.5s ack timeout can expire while the dump runs | low | keep | No code defect: blocking is proved by the tap journal (two back-to-back taps → one new `tap` line) and the pending screenshot; JVM tests prove `buttonsEnabled=false`; explicit `disabled()` semantics is in the source. |

## Design Notes

- Media is decided once at the Android listener with the existing `isMediaNotification()` predicate and passed onward as a plain flag; the pipeline checks it before anything allocates an id or calls the filter, so a media notification can never create E04 state fetches, even if a future caller forgets the branch. The pure classifier keeps that decision JVM-testable without Robolectric.
- Replacement is a notification lifecycle fact, so the grace lives on `primary`: a media-notification removal arms a short one-shot timer (injectable `RemovalTimer`, coroutine scheduler in the graph) while keeping the binding; any media post for the active binding, a new binding, access loss or session destruction cancels it. Only the timer firing or `onSessionDestroyed` releases the controller and sends `state=none`. This makes track-change cancel+notify a metadata update, not an end. Companion form/timers are untouched.
- Strip content is rearranged for width: the note glyph goes away, title and artist get their own lines (title 20/24, artist 14/18), and three 48dp buttons sit at the right with a 4dp gap; the total 328dp is unchanged and the text column keeps 152dp. Pending is `!buttonsEnabled` for all three and replaces the artist line with «Применяется» in accent.
- Motion uses one animated progress for the strip band: strip height `68 × progress`, stage height `242 − 68 × progress` in the fixed-height column, so the map never moves and the metrics row lifts exactly 68dp with the stage. Card exit remains E02's 180ms; strip/band/content use the short 120ms token (within both the 120ms preemption limit and the 240ms cap), zero under `rememberReduceMotion()`. Text/icon changes use `Crossfade` on the same composable identity, so the surface is never recreated.
- `MediaMotion.durationMs` is the single pure decision used by every new animation and tested on the JVM; all new timing values live in both `VeloTokens.kt` copies.
- The play/pause glyph crossfades with a manual two-Canvas alpha blend inside the button, not `Crossfade`: a nested `Crossfade` in this clickable Box was observed to drop `Role.Button` and the contentDescription from the accessibility tree. Text fields can keep `Crossfade` because they are not merged into a clickable; the emulator dump confirmed the button role and descriptions returned.

## Verification

**Commands:**
- `.\gradlew.bat test` — all modules green; record `:protocol`, `:primary`, `:companion` test counts.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat lint`, `.\gradlew.bat check`, `.\gradlew.bat assembleRelease` — BUILD SUCCESSFUL; `check` includes `checkAppCopyParity`.
- `.\gradlew.bat :companion:dependencies` — 0 matches for `androidx.media`.
- Pixel_9 emulator (debug companion; debug-only scenarios): three-button 56×328dp strip with 48dp targets, track/artist, in-place title/icon update after collapse, pending label/all-buttons blocked, no notification card, smooth transitions and reduce-motion screenshot/dump; real phones untouched.
- Open HITL: two real phones with Yandex Music and Spotify (three buttons, no extra cards/flicker, micro-animations, reduce motion); G7, F-4, OKR-7 remain open.

**Results (2026-12-18, final tree):**
- `.\gradlew.bat test` — BUILD SUCCESSFUL; XML counts: `:protocol` 85, `:primary` 308, `:companion` 664 tests, 0 failures, 0 errors, 0 skipped.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat lint`, `.\gradlew.bat check`, `.\gradlew.bat assembleRelease` — all BUILD SUCCESSFUL; primary lint 0 errors / 1 pre-existing `UseKtx` warning (`AndroidNotificationIconRenderer.kt`), companion lint 0 issues; `check` includes `checkAppCopyParity` and `checkPlatformGuard`.
- `.\gradlew.bat :companion:dependencies` — 6562 output lines, 0 matches for `androidx.media`.
- New/updated JVM coverage: `PrimaryNotificationRoutingTest`, media/non-media pipeline tests, `PrimaryMediaSourceTest` media-flag audit, `PrimaryMediaBridgeTest` fake-timer replacement/grace/removal tests, `MediaMotionTest`, `MediaStripLayoutTest` band/stage/metrics progress rule, `MediaCollapseStripTest` in-place and four-command strip tests, `MediaCardGeometryTest` three-button/geometry/motion assertions, `MediaCardUiTest`, `MediaSourceAuditTest` three-button/pending/semantic-source assertions, `VeloTokensTest` new tokens.
- Emulator (Pixel_9 AVD emulator-5564, API 37, 945×2185 px, density 420, debug companion, debug-only scenarios): evidence as in Implementation Notes and `tickets/screenshots/e05-s04-media-bounds.txt`; `e05-s04-motion.mp4` is a screenrecord of collapse + tap-expand + collapse; reduce-motion screenshots were taken with `animator_duration_scale=0`. No real phone was touched; the physical device attached during the run was not used.
- Open / not claimed: real-phone acceptance on two phones with Yandex Music and Spotify (HITL in this story), G7 (three players × four commands), F-4, OKR-7 pilot, and real third-party player behavior through `PrimaryNotificationListener` were not run. The emulator is not a real phone. No ticket/tree edit, no main push, no PR merge.
- Decision 2026-12-25 — владелец закрыл E05/s04: живая проверка на двух телефонах 2026-12-24/25 (debug из main): полоска 56dp/328dp с тремя кнопками 48dp, play/pause/next работают, pause/смена трека обновляют виджет на месте, лишняя E04-карточка медиа-уведомления не появляется (Яндекс Музыка; ранее Spotify); микроанимации подтверждены эмулятором (видео) и JVM, покадрово на телефоне не измерялись. G7/F-4/OKR-7 остаются открытыми HITL, приняты как зафиксированные (G7: проверены 2 из 3 плееров; OKR-7 отложен до весны 2027). Релиз 0.7.1 уже выпущен; этот PR только закрывает тикеты.
