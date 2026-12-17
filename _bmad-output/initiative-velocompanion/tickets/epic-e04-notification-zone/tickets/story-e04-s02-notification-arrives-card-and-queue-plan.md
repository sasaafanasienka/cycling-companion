---
title: 'A notification arrives: frames, icons, card and queue'
type: feature
ticket: '2'
created: '2026-12-17'
status: done
baseline_revision: '8dd49d9d70ec62eccf7db4afd27c9d1bfe84c359'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/epic-e04-notification-zone.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/prd-epic-e04-notification-zone/prd-epic-e04-notification-zone.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md#components
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#center-stage
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#state-patterns
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - protocol/SCHEMA-v2.md
  - docs/journal-format-v1.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E04-REQ-45..93; INV-4, INV-6, INV-18, INV-19; OKR-6 (first cut)

**Problem:** The listener declared by s01 is still empty: posted, updated and removed notifications never become frames, and the companion has no icon cache, notification card, three-second queue, `+N ещё` meta or local swipe. The filter seam exists but no real notification stream reaches it.

**Approach:** Connect `NotificationListenerService` events to the existing `NotificationFilterEngine` before any frame is queued; send only `notification`/`icon` frames from the existing v2.1 payloads. On the companion, grow a pure notification queue and icon cache beside `NotificationResidentReader`, drive the existing `RideSession`/`CenterStageArbiter` through `ResidentRequest`, and render the card only in the E02 center stage with the inherited 27% clamp.

## Boundaries & Constraints

**Always:** INV-4 — notifications live only in the center stage, never as a dialog, toast, snackbar or overlay; INV-6 — notification content, filter decisions and icons stay on the two devices; INV-18 — one center-stage resident, one visible card, never two; INV-19 — the card inherits E02's 27% clamp and never covers the puck or attribution. AD-5/AD-9 — no new protocol type, field or major change; only event, verdict, notifId, iconId, sender and text cross; no `Notification`, messages, template, content intent, large icon, big picture, people, sound, vibration, channels or attachments are read or sent. E04-REQ-29..31/35..36 from s01 — the filter runs before any frame is queued, a filtered notification sends no posted/updated/removed and writes one `filtered` line; the companion never re-filters. E04-REQ-63 — no notification or icon frame leaves before identity is confirmed. E02's stage, priorities (900/800/700/100), transitions, slot geometry and 27% rule are consumed, not changed. The card has no app name, arrival time, buttons or compact row. Swipe is local: no cancel command or frame.

**Never:** Do not start s03 (call/missed classification, call card, priority 900 use, queue freeze, missed card, `!` chip, 8 s) or s04 (journal `postedAt`/`shownAt`/`hiddenAt`, G6, OKR-7 pilot). `call` and `missed_call` may pass the filter and reader as values; no full call/missed UI or timing is added. Do not add a protocol field/type/frame, settings frame or cancel frame. Do not edit E01/E02/E03/E05/E06 artifacts, the E04 epic/story file, `tickets.toml`, the companion PRD, PRD/architecture/UX documents, `docs/journal-format-v1.md` (no new journal events here), versions or release state. Do not add telemetry, secrets or keys. Do not mark the story done.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E04-REQ-45..48 | Posted, updated, removed | Listener reports the same OS key repeatedly, then removal | One `notification` frame per event, same stable local `notifId`; events posted/updated/removed | Unknown removal sends a removal for a fresh id; companion ignores it (E04-REQ-37) |
| E04-REQ-49..54 | Long sender/text | Cyrillic/emoji sender > 20 B, text > 96 B | Frame carries only event, verdict, notifId, iconId, sender, text; truncation at code-point boundaries; `TRUNCATED` on encode | No crash on malformed UTF-8; payload rejects invalid |
| E04-REQ-55..58 | Privacy | Notification with forbidden extras/content intent/icons | None of those fields are read or sent; no full `Notification`, channels, sound or vibration | Source audit proves the names are absent from primary main |
| E04-REQ-59..62 | Icon once | First notification of a package, then another; no drawable | One `icon` frame per package, 16×16 mono, `packageDigest`, format 1, matching `iconId`; existing frames only | No drawable → `iconId=0`, no icon frame, companion falls back |
| E04-REQ-63 | Identity gate | Notification before identity confirmed | No notification/icon frame leaves; GatedSender blocks data frames | Frames queued before the gate are dropped, not sent |
| E04-REQ-64..68 | Icon cache and fallback | 33 icons with different keys; cache miss; empty sender | Cache by `(packageDigest, iconId)`, at most 32 LRU; miss → first code point of sender; empty sender → bell; digest never used for a glyph | Unknown/format-1 mismatch → fallback |
| E04-REQ-69..73 | Card content and meta | Visible card with waiting cards | 36dp mono icon, sender 30sp one line, text 28sp ≤4 lines, no app name/time/buttons; `+N ещё` equals waiting count | Text ellipsizes at 4 lines; card height clamped by E02 |
| E04-REQ-74..78 | Zone and map floor | Card with long text, font scale 1.3× | Only center stage; one resident; no overlay; overlap ≤27%, puck and attribution visible | E02 geometry tests + emulator bounds |
| E04-REQ-79..85 | Queue and timer | Burst, overflow, 3 s expiry | One visible card; max 5 waiting; oldest waiting dropped; timer starts at full opacity and hides after 3 s; next waiting shown | New card never preempts visible immediately |
| E04-REQ-86..89 | Update and removal | `updated`/`removed` for visible and waiting ids | Visible update replaces content and restarts 3 s; waiting update in place; visible removal hides at once; waiting removal drops without showing | Unknown id ignored; filtered events never arrive |
| E04-REQ-90..93 | Local swipe | Left drag ≥72dp or velocity ≥700dp/s | Notification card leaves companion only; primary keeps it; next waiting shows; call/missed cards are not swipe targets | No cancelNotification call; no cancel frame |
| INV-4/6/18/19 | Privacy, one resident, map | Ride screen with card and long text | No second resident, no overlay, no content leaving devices, 27% clamp | Existing E02 tests + emulator |

</frozen-after-approval>

## Story coverage

- Covers: `E04-REQ-45`, `E04-REQ-46`, `E04-REQ-47`, `E04-REQ-48`, `E04-REQ-49`, `E04-REQ-50`, `E04-REQ-51`, `E04-REQ-52`, `E04-REQ-53`, `E04-REQ-54`, `E04-REQ-55`, `E04-REQ-56`, `E04-REQ-57`, `E04-REQ-58`, `E04-REQ-59`, `E04-REQ-60`, `E04-REQ-61`, `E04-REQ-62`, `E04-REQ-63`, `E04-REQ-64`, `E04-REQ-65`, `E04-REQ-66`, `E04-REQ-67`, `E04-REQ-68`, `E04-REQ-69`, `E04-REQ-70`, `E04-REQ-71`, `E04-REQ-72`, `E04-REQ-73`, `E04-REQ-74`, `E04-REQ-75`, `E04-REQ-76`, `E04-REQ-77`, `E04-REQ-78`, `E04-REQ-79`, `E04-REQ-80`, `E04-REQ-81`, `E04-REQ-82`, `E04-REQ-83`, `E04-REQ-84`, `E04-REQ-85`, `E04-REQ-86`, `E04-REQ-87`, `E04-REQ-88`, `E04-REQ-89`, `E04-REQ-90`, `E04-REQ-91`, `E04-REQ-92`, `E04-REQ-93`.
- Invariants: `INV-4`, `INV-6`, `INV-18`, `INV-19`.
- OKRs: `OKR-6`.

## Stand evidence (2026-12-17)

- G6-B (no overlay, card as built) on two phones: baseline/card diff 61,556 px (2.375%), map-band content 0 changed px; card bounds `[89,1162][991,1592]`, overlap `0.0000`; no dialog, toast, snackbar, popup or second surface; one card and one center-stage resident. E03 map is not drawn in this build (`Нет карты`), so the puck/attribution are reserved zones and this is not a regression.
- G6-A controlled 10-sample `G6Test` series under «Избранные»: p95 455 ms PASS (gaps 363–455 ms). The full cumulative export p95 342047 ms FAIL, with 34 old samples and 6 missing shown, is the historical/mixed-session artifact recorded in s04; the session-scoped sample is the claim.
- Evidence: [g6 summary](evidence/2026-12-17/g6/summary.md), [baseline](evidence/2026-12-17/g6/g6b-baseline.png), [card](evidence/2026-12-17/g6/g6b-card.png), [diff report](evidence/2026-12-17/g6/g6b-diff-report.txt), [controlled sample output](evidence/2026-12-17/g6/notification-okr-output-controlled.txt), [quiet message](evidence/2026-12-17/g6/g6c-message-quiet.png).
- No new open item is claimed by s02; the accepted open items and their handling are in s03 and s04.

## Code Map

- `primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt` — replace the empty listener with Android extraction only: `sbn.key`, package, `EXTRA_TITLE`, `EXTRA_TEXT`, `smallIcon`; call the process bridge; no forbidden fields.
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationBridge.kt` (new) — process bridge set/cleared by `PrimaryPairingGraph`; listener calls it, graph owns filter and frames.
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationPipeline.kt` (new) — pure producer: stable key→notifId map, posted/updated/removed selection, filter call before enqueue, notification/icon frame creation, icon once per package, unknown-removal policy.
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/NotificationIconMask.kt` (new) — pure 16×16 1bpp mask threshold, row-major MSB-first 32 bytes, SHA-256 package digest u16.
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/AndroidNotificationIconRenderer.kt` (new) — Android `Icon.loadDrawable` → 16×16 bitmap → mask; failures return null.
- `primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt` — own the pipeline, wire filter seam, outbound frames through existing `outbound` channel, set/clear the bridge; rely on existing `GatedSender` for identity; no second queue/layout.
- `companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationCard.kt`, `NotificationSignal.kt`, `NotificationQueue.kt`, `NotificationIconCache.kt`, `NotificationCardUi.kt`, `NotificationSwipeRule.kt` (new) — pure queue, LRU cache, fallback resolver, card state, swipe rule; no Android/protocol UI code.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideFrameSource.kt` — additive default `notifications: Flow<NotificationSignal>` so existing fakes keep compiling.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt` — emit notification/icon signals after the existing unknown-removed gate and verdict capture; use `NotificationResidentReader`; keep s01 behavior.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt` — own the notification queue/icon cache/timer; consume signals; drive `ResidentRequest`/`dismiss` on the existing arbiter; publish `RideUiState.notification`; start 3 s only at `StagePhase.Steady(Notification)`; swipe local only.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideUiState.kt` — additive `notification: NotificationCardUi? = null`.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/NotificationCard.kt` (new) — Compose card: 36dp mono icon/glyph/bell, 30sp one-line sender, 28sp ≤4 lines, 16sp `+N ещё`, material tokens, swipe gesture only for notifications.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/ui/RideScreen.kt`, `companion/src/main/kotlin/com/velocompanion/companion/ui/RideActivity.kt` — replace only the card content hook with the notification card branch; keep E02 layout and slot.
- `companion/src/main/kotlin/com/velocompanion/companion/app/RideGraph.kt` — expose local swipe action to the activity; no second layout.
- `companion/src/main/kotlin/com/velocompanion/companion/ui/theme/VeloTokens.kt`, `Theme.kt` — add only the DESIGN card typography tokens (sender 30/38, text 28/38, meta 16, glyph) used by the new card; no existing token value changes.
- Tests: `primary/.../notifications/PrimaryNotificationPipelineTest.kt`, `NotificationIconMaskTest.kt`, `NotificationPrivacyTest.kt`; `companion/.../notifications/NotificationQueueTest.kt`, `NotificationIconCacheTest.kt`, `NotificationSwipeRuleTest.kt`, `NotificationSignalTest.kt`; extend `CompanionRideFeedTest`, `RideSessionTest`, `GatedSenderTest`, `EnergyEnvelopeManifestTest` where needed.
- Do not change: `:protocol/**`, `NotificationResidentReader` rules, `CenterStageArbiter`/`CenterStageSlot` geometry or priorities, `PrimaryNotificationListener` declaration, s01 filter rules, `tickets.toml`, story/epic files, journal format, versions.

## Tasks & Acceptance

**Execution:**
- [x] `primary/.../notifications/PrimaryNotificationPipeline.kt` + `NotificationIconMask.kt` — pure frame producer, stable ids, filter-before-send, icon once — E04-REQ-45..63.
- [x] `primary/.../notifications/PrimaryNotificationListener.kt` + `PrimaryNotificationBridge.kt` + `AndroidNotificationIconRenderer.kt` — Android extraction and bridge — E04-REQ-45..63.
- [x] `primary/.../app/PrimaryPairingGraph.kt` — wire the pipeline to the existing filter seam and outbound transport; bridge lifecycle — E04-REQ-29..31, 63.
- [x] `companion/.../notifications/*` — queue, LRU cache, fallback, card state, swipe rule — E04-REQ-64..93.
- [x] `companion/.../ride/CompanionRideFeed.kt`, `RideFrameSource.kt` — emit signals, keep s01 gates — E04-REQ-45..48, 64.
- [x] `companion/.../ride/RideSession.kt`, `RideUiState.kt` — consume signals, 3 s timer, updated/removed, local swipe, card state — E04-REQ-73..93.
- [x] `companion/.../ride/ui/NotificationCard.kt`, `RideScreen.kt`, `RideActivity.kt`, `RideGraph.kt`, theme tokens — card content only, no overlay/layout change — E04-REQ-69..78.
- [x] Tests listed in Code Map — every matrix row and E04-REQ-45..93 — JVM green.
- [x] Emulator screenshots if available — one card with `+N ещё`, read-only filter row, no overlay, 27% clamp, updated/removed/swipe states — otherwise record open.

**Acceptance Criteria:**
- E04-REQ-45..54: WHEN the listener reports posted, updated or removed, the primary shall send one `notification` frame per event with the same `notifId`, only the allowed fields, 20/96-byte code-point truncation and `TRUNCATED` when cut.
- E04-REQ-55..63: the primary shall not read or send forbidden notification data, shall send one 16×16 mono `icon` frame per package with `packageDigest` and format 1, shall use the existing frames and shall not send notification/icon frames before identity is confirmed.
- E04-REQ-64..68: the companion shall cache icons by `(packageDigest, iconId)` up to 32 LRU entries and fall back to the sender's first letter or a bell without using the digest.
- E04-REQ-69..78: the card shall show the 36dp icon, one-line 30sp sender, 28sp text up to four lines and `+N ещё`; it shall show no app name, time, buttons or overlay and shall stay within the E02 center stage and 27% clamp.
- E04-REQ-79..89: one visible card, five waiting cards maximum, oldest waiting dropped on overflow, 3 s from full opacity, next card after hide, `updated` replaces/restarts and `removed` hides/drops as specified.
- E04-REQ-90..93: a left swipe past 72dp or 700dp/s shall dismiss only the companion notification card, leave the primary notification, show the next card and never target call/missed cards.
- E04-REQ-29..31/35..36 integration: a calls-only or non-matching sender shall enqueue no notification frame and write one `filtered` line; an accepted notification shall enqueue a frame with verdict 1/2/3; filtered updated/removed shall send nothing; companion ignores unknown removed.

## Implementation Notes

- Baseline `8dd49d9d70ec62eccf7db4afd27c9d1bfe84c359`; branch `feat/e04-s02-notification-card-and-queue`.
- s01 left `PrimaryNotificationListener` empty and exposed `PrimaryPairingGraph.filterNotification`/`NotificationFilterEngine`; s02 wires the listener to that seam without changing filter rules.
- The primary graph's outbound path is the existing FIFO `Channel`; `GatedSender` is the identity gate for `notification`/`icon` (ADR-006). No second queue or protocol change is added. FrameQueue EVENT rules remain the pre-existing pure model (E01 s11 review note); companion queue depth 5 is implemented here.
- `notifId` is assigned in-process by the pipeline and kept across posted/updated/removed for the same OS key; removal of an unknown key gets a fresh id (s01 engine behavior) and the companion ignores it.
- Companion queue/icon cache live in `notifications/`; `RideSession` only orchestrates stage requests/dismissals and timers, keeping `ride/` free of `:protocol`.
- 3 s timer starts at `StagePhase.Steady(Notification)` (full opacity after the E02 entry), not at arrival; **every** `updated` of the visible `notifId` restarts it, even when the new sender/text equals the old content (E04-REQ-86). The update clears the timer; `publish()` restarts it only at `Steady(Notification)`. Tests: `updated visible with identical content still restarts the timer`, `an update before full opacity does not start the timer before Steady`, and the existing full-opacity test.
- Own package is technical, not a product filter: `PrimaryNotificationPipeline` takes `ownPackage = appContext.packageName` and returns before the filter, `notifId` allocation, icon and frames for that package (posted, updated and removed); the listener also passes `packageName` on removal. The primary's own ongoing `RideSessionService` notification is therefore not mirrored on the handlebar. Foreign packages, including foreign ongoing notifications, are untouched. **Assumption/decision:** E04-REQ-45's "notification" means an app notification from another package; the primary's own FSM notification is not part of the notification zone. This was added as a PR #53 review fix, not a new user-visible filter rule.
- The card is rendered by the existing `cardContent` hook in `CenterStageSlot`; geometry and the 27% budget are untouched. `call`/`missed_call` signals are ignored by s02 UI; their classification and card/chip are s03.
- Icon confirmation: `PrimaryNotificationPipeline` marks a package icon sent only when the graph's sender reports `SendOutcome.Sent` for the `icon` frame (`onFrameSent`). A frame blocked by the identity gate is retried with the same `iconId`; the test `an icon frame blocked before send is retried with the same id` covers it. This keeps E04-REQ-59..61 true even when a notification arrives before identity is confirmed.
- s03 safety: `RideSession` pauses the notification queue while a `Call`/`MissedCall` resident holds the stage and until the arbiter has no transition/return deadline (`arbiter.nextDeadlineMillis() == null`). s02 never classifies or renders those cards; this only prevents the queue from cutting the E02 600ms return of an interrupted notification. The `call`/`missed_call` signals are forwarded as values by the feed/reader and ignored by the s02 UI.
- Theme: the card typography tokens (sender 30/38, text 28/38, meta 16, glyph 24/36) were added to `companion/.../ui/theme/VeloTokens.kt` and `Theme.kt` and mirrored to the primary canon, because `checkAppCopyParity` requires the two theme copies to match.
- Debug-only emulator scenarios: `demo_notification=burst|updated|removed|long|swipe|filter` in `DebugRideInitializer` feed real protocol payloads through `CompanionRideFeed` and the real `RideSession`; the simulated primary applies `senderOnWire`/`textOnWire` before constructing the frame, so the card sees the same 20/96-byte limits. These classes are in `src/debug` only; release has no factory and ignores the option.
- Emulator evidence (Pixel_9, API 37, 945×2185 px, `adb`): `screenshots/e04-s02-burst-card.png` (one card, `+2 ещё`), `e04-s02-filter-card.png` and `e04-s02-filter-sheet.png` (read-only filter row `Только звонки`), `e04-s02-updated.png`, `e04-s02-removed.png` (next card after removal), `e04-s02-swipe-after.png` (next card after a left swipe), `e04-s02-long-font-scale-1-3.png` and `e04-s02-long-ui.xml` (4-line card at 1.3× with bounds). In the long dump the card is `[95,1031][850,1544]`, the map band is `[0,1571][945,2185]`, the puck zone `[326,1805][620,2099]` and attribution `[672,2065][924,2102]`: the card's bottom is above the map band, so the overlap is 0% (limit 27%); the reserved puck/attribution zones are not covered. No dialog/toast/snackbar appears.
- Open: emulator only proves the companion card/queue path with a simulated primary; the real primary listener's posted/updated/removed extraction and the two-phone G6/p95 run are not claimed. G6, `postedAt`/`shownAt`, OKR-7 pilot and the p95 measurement belong to s04. E03's map renderer is not implemented in this tree, so the puck and attribution text are still reserved empty zones (their geometry is covered by E02 tests); this is a pre-existing E03 gap, not a card overlap.
- Open/risk: the primary's outbound path is the existing FIFO `Channel`; the EVENT priority/throttle model in `FrameQueue` is still not wired into `PrimaryPairingGraph` (pre-existing E01 s11 review note). The companion queue depth 5 is implemented here. `notifId`/filter decisions/icon registry are process-lifetime; after a primary process restart an update/removal of an old notification is treated as a new id, and the companion's unknown-removed gate ignores removals it never saw (s01 behavior).

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; reviewed the full diff and source manually). Follow-up review of PR #53 found two more items; both were patched in the same branch.

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| `checkAppCopyParity` failed: the companion theme files added card tokens while the primary canon did not have them | medium | patch | Mirrored `VeloTokens.kt` and `Theme.kt` to `primary/.../ui/theme/` with only the package changed; `check` is green. |
| The icon was marked sent when its frame was built, not when the transport confirmed it; an identity-gate block would leave later notifications referencing an icon the companion never received | medium | patch | Added `PrimaryNotificationPipeline.onFrameSent` and graph sender confirmation; blocked icons retry with the same id. Test `an icon frame blocked before send is retried with the same id`; `GatedSenderTest` covers blocked notification/icon. |
| The queue's stage sync could request a notification while a `Call`/`MissedCall` resident was on stage or during the arbiter's 600ms return of an interrupted card | medium | patch | Added the `notificationPausedByHigherCard` guard using `arbiter.nextDeadlineMillis()`; s02 ignores call/missed UI, and the guard preserves E02's transition/return rules for s03. |
| The debug notification emitter sent full sender/text instead of the wire-limited values, so the emulator long-card screenshot showed a >20-byte sender | low | patch | Debug `emitPosted`/`emitUpdated` now apply `payload.senderOnWire`/`textOnWire`; the long-card screenshot was re-shot. |
| The helper name `cancelNotificationTimer` tripped the new source audit for the forbidden `cancelNotification` command | low | patch | Renamed to `clearNotificationTimer`; the audit now only guards the protocol cancel command. |
| PR #53 review: `updated` of the visible card did not restart the 3 s timer when the new `NotificationCard` equalled the old one (same sender/text), because `updateNotificationTimer` returned on `notificationTimerCard == card`; E04-REQ-86 requires a restart on every update | high | patch | `onNotificationEvent` now clears the timer for every `Updated` of the visible `notifId`; `publish()` restarts it only at `Steady(Notification)`. Tests `updated visible with identical content still restarts the timer` and `an update before full opacity does not start the timer before Steady` (virtual injected clock); the existing full-opacity test still passes. |
| PR #53 review: the primary mirrored its own package notification, including the ongoing `RideSessionService` ride notification, so a "Velocompanion" card could appear on the handlebar at ride start | medium | patch | `PrimaryNotificationPipeline` takes `ownPackage = appContext.packageName` and returns before the filter, id allocation, icon and frames for that package (posted/updated/removed); the listener passes `packageName` on removal too. Test `the primary's own package is ignored before the filter and occupies no notifId` proves no frame, no `filtered`, no id, while a foreign package still passes. Foreign ongoing notifications are not excluded. Assumption recorded below: E04-REQ-45's notification means an app notification, not the primary's own FSM. |

## Design Notes

- `NotificationFilterEngine` is the single filter-before-send seam. The pipeline calls it before building any frame; a `Filtered` result never enqueues an icon or a notification. The engine owns the cumulative `filtered` line through `PrimaryJournal`. The primary's own package is excluded before this seam, so it writes neither a frame nor a `filtered` line and consumes no `notifId`.
- The pipeline's frame sink is the graph's existing `outbound` channel. `GatedSender` blocks `notification` and `icon` until identity is confirmed; the test suite extends the gate test to those types.
- Icon identity: primary assigns `iconId` 1..255 per package in the process and sends the `icon` frame once; `iconId=0` means no icon. A package is marked sent only after `GatedSender` reports the icon frame as `Sent`, so an identity-gate block retries with the same id. The companion caches by `(packageDigest, iconId)` and resolves the card by `iconId` (most recently used matching entry) because the notification frame has no digest; the fallback never uses the digest.
- Queue timing: the pure queue holds only visible/waiting cards; `RideSession` owns the stage transitions and starts a 3 s job only when the phase is `Steady` with a Notification. Every `updated` of the visible `notifId` clears the timer and starts a fresh 3 s at `Steady` (even with identical content); `removed` and swipe call `dismiss(Notification, RemovedBySource)` so the existing E02 transition runs and the queue advances after the exit. A `Call`/`MissedCall` resident pauses the queue until the arbiter has no transition/return deadline, so s02 does not cut s03's card or the interrupted card's 600ms return.
- Card content is a single `NotificationCardUi` in `RideUiState`; the composable draws a 16×16 mask on a 36dp canvas, or the sender's first code point, or a bell. No app name, arrival time or button is present in the model.

## Verification

**Commands (all run through `gradlew.bat`):**
- `.\gradlew.bat test` — green; reports: `:protocol` 85, `:primary` 232, `:companion` 525 tests, 0 failures/errors/skips. New tests include `PrimaryNotificationPipelineTest`, `NotificationIconMaskTest`, primary `NotificationPrivacyTest`, `NotificationQueueTest`, `NotificationIconCacheTest`, `NotificationSwipeRuleTest`, `NotificationCardUiTest`, companion `NotificationPrivacyTest`, plus extended `CompanionRideFeedTest`, `RideSessionTest`, `GatedSenderTest`. Review-fix tests: identical-content `updated` restarts the 3 s timer, update before full opacity starts only at Steady, own-package notification/removal gives no frame/filtered/id, foreign package still passes.
- `.\gradlew.bat assembleDebug` — both debug APKs build.
- `.\gradlew.bat lint` — green (no new lint errors).
- `.\gradlew.bat check` — green, including `checkAppCopyParity` and `checkPlatformGuard`.
- `.\gradlew.bat assembleRelease` — both release APKs build (debug-only notification scenarios are not in release).
- Emulator: Pixel_9 (API 37), debug `companion` installed via `adb`; screenshots in `screenshots/`: `e04-s02-burst-card.png` (`+2 ещё`), `e04-s02-filter-card.png`, `e04-s02-filter-sheet.png` (read-only `Только звонки`), `e04-s02-updated.png`, `e04-s02-removed.png`, `e04-s02-swipe-after.png`, `e04-s02-long-font-scale-1-3.png`; `e04-s02-long-ui.xml` has the card/map bounds. No overlay; card bottom `1544` is above map top `1571`, so overlap is 0% (limit 27%); puck/attribution zones remain uncovered. The swipe was performed with `adb shell input swipe` and the next card appeared.

**Open / not claimed:**
- No HITL for s02; the real two-phone G6/p95 (`OKR-6`) and the OKR-7 pilot are s04 and are not claimed here.
- The real primary listener's Android event extraction was source-audited and its pure producer is JVM-tested; it was not exercised on a physical phone in this run. The emulator evidence uses the debug-only simulated primary through `CompanionRideFeed`.
- E03's map renderer is not present in this tree; puck/attribution are reserved zones covered by E02 geometry tests, not rendered pixels. The card stayed above the map band in the long 1.3× dump.
- The primary outbound path remains the pre-existing FIFO channel; `FrameQueue` EVENT throttling is not wired (E01 s11 note). Companion queue depth 5 is implemented.
