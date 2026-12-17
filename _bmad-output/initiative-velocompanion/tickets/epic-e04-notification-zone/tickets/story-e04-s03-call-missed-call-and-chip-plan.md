---
title: 'Calls, missed calls and the missed-call chip'
type: feature
ticket: '3'
created: '2026-12-17'
status: done
baseline_revision: 'fe96df2b577b24822768f7f3e1a01e69f7bedf7f'
route: full
route_source: auto
risk: high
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
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - protocol/SCHEMA-v2.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E04-REQ-94..120; INV-4, INV-6, INV-7, INV-18, INV-19

**Problem:** The primary listener still passes every notification as a normal card, so a ringing call never becomes `event=call` and a missed call never becomes `event=missed_call`; the companion ignores those two values. The call card at priority 900, the frozen queue with the interrupted card returned to its head, the 8 s missed-call card and the persistent «!» chip in the status rail do not exist.

**Approach:** Extend the listener -> bridge -> pure `PrimaryNotificationPipeline` seam with the three public call facts (`notification.category`, `AudioManager.mode == MODE_RINGTONE`, `notification.fullScreenIntent != null`) and a pure ADR-009 classifier: confirmed `CATEGORY_CALL` -> `call`, unconfirmed category-call -> `posted`, `CATEGORY_MISSED_CALL` -> `missed_call`, ringing updates stay `call`, a ringing call that ends or is removed sends `removed`; the s01 filter runs unchanged. On the companion, consume the existing `call`/`missed_call` signals through the existing E02 stage (`ResidentKind.Call` 900, `ResidentKind.MissedCall` 800): preempt within 120 ms, cancel the queue timer, let E02 restore the interrupted resident, time the missed card for 8 s at full opacity, keep only the last missed call as a chip driven by the existing status rail, and reopen it on chip tap. No new frame, field, permission or telephony API.

## Boundaries & Constraints

**Always:** INV-4 — call, missed and notification live only in the E02 center stage, never as a dialog/toast/overlay. INV-6/INV-7 — call content stays on the two devices; no telemetry. INV-18/INV-19 — one stage winner, E02 slot geometry and the 27% map clamp unchanged. AD-5/AD-9 — `call` is the existing event value 5 and `missed_call` value 4; no protocol change. E04-REQ-94..100 — `event=call` only on `CATEGORY_CALL` plus `MODE_RINGTONE` or `fullScreenIntent`; otherwise `posted`; `missed_call` on `CATEGORY_MISSED_CALL`; updates of a ringing `notifId` stay `call`; a ringing call that ends or is removed sends `removed`; no `READ_CALL_LOG`, `READ_PHONE_STATE`, `TelecomManager`, dialer role or call log. E04-REQ-25 — the existing filter still passes `call`/`missed_call` under every filter; the filter rules are not changed. E04-REQ-101..120 — call card shows «ЗВОНОК», sender and «на основном телефоне»; missed card shows «ПРОПУЩЕННЫЙ ЗВОНОК» and sender; no answer/reject/callback, no duration, no swipe on call/missed; 900 preemption within 120 ms; queue timer frozen and no auto-advance under a call; interrupted card back at the head with a fresh 3 s; missed 8 s then the «!» chip 28dp/44dp left of the clock; chip until tap or a new call; only the last missed, no counter; chip not a stage resident and does not change the speed stage; stale chip wins while stale and the missed chip returns with the first fresh frame; queue continues after the missed card. Owner decisions 2026-12-17 still bind (special access primary-only, no companion access-denied card/chip, filter and favourites primary-only). The delegation prompt pre-authorizes this story scope for this branch.

**Never:** Do not start s04 (`notification_posted`/`notification_shown`/`notification_hidden`, `postedAt`/`shownAt`, G6, OKR-7 pilot) or E05 (media card/strip/commands). Do not change `:protocol` v2.1, add frames/fields, or edit E01/E02/E03/E05/E06 artifacts, the E04 epic/story file, `tickets.toml`, the companion PRD, PRD/architecture/UX documents, `docs/journal-format-v1.md`, versions or release state. Do not rewrite `CenterStageArbiter`, `CenterStageSlot`, `ResidentKind.Call`/`MissedCall` priorities, slot geometry or the 27% rule; send `ResidentRequest` and use the slot/card hook. Do not add telemetry, secrets, keys or a raw `gradle` call. Do not mark the story/epic `done`, do not run `tickets.py mark`, do not merge the PR.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E04-REQ-94..95 | Confirmed vs unconfirmed call | `CATEGORY_CALL` with `MODE_RINGTONE` or `fullScreenIntent`; `CATEGORY_CALL` with neither; other category with confirmation | Confirmed -> `event=call`; otherwise first event `posted` (updates normal `updated`) | Uncertainty resolves to `posted`, never a guessed `call` |
| E04-REQ-96,99 | Missed call | `CATEGORY_MISSED_CALL`; ringing call then missed category | `event=missed_call`; same-notifId transform sends `missed_call`, not `call`/`removed` | No `READ_CALL_LOG`; misses are only the public category |
| E04-REQ-97..98 | Ring updates and end | Confirmed call, then updates of the same `notifId`; then removal or loss of the ringing confirmation | Updates stay `event=call` with the same `notifId`; end/removal sends `removed` | Ended ring frees the key; a later notification is a new `posted` |
| E04-REQ-100,25 | No telephony permission and filter seam | Calls/missed under all-apps/calls-only/favourites; source audit | `call`/`missed_call` pass every filter with the active verdict; no call-log/phone-state/TelecomManager/dialer API | Unconfirmed category-call is an ordinary `posted` and obeys the filter |
| E04-REQ-101..103,120 | Call and missed card content | Call frame; missed frame; source/UI audit | «ЗВОНОК», sender, «на основном телефоне»; missed «ПРОПУЩЕННЫЙ ЗВОНОК» + sender; no answer/reject/callback, no duration/telecom, no swipe/buttons | Card content only; call value is used only for the 900 priority |
| E04-REQ-104..108 | Call during a queue | Notification A visible and counting 3 s, B waiting; `call` arrives; call ends | A leaves the stage within 120 ms; call at 900; queue timer cancelled and B never auto-advances; call holds until end; on end A returns to the head through E02 with a fresh 3 s | No stage timer for the call; removal/end is the only call exit |
| E04-REQ-109..110 | Missed card to chip | Call becomes missed; no interaction; 8 s pass from full opacity | Missed card at 800 for 8 s, then hidden; rail chip becomes «!» | If a call was pending, the missed card starts after the call ends; meanwhile the chip is not shown |
| E04-REQ-111..114 | Chip presence, tap and lifetime | Chip visible; rider taps; or a new call starts | Chip 28dp visual / 44dp target left of the clock stays across ticks; tap hides it, reopens the last missed card for 8 s, then chip returns; a new call hides it | Tapping while not pending/while a call is active does nothing |
| E04-REQ-115..116 | Last missed and new ring | Two missed calls; a new call starts | Only the latest sender is stored, no count; new call clears chip/pending; a new missed replaces the stored one | Old missed removal frame never clears the chip |
| E04-REQ-117..118 | Chip is not a stage resident; stale precedence | Chip pending, centre free; then values stale; then a fresh frame | Speed stays A and metrics stay; stale chip replaces the missed chip; first fresh frame restores the missed chip | Missed event not lost while stale |
| E04-REQ-119 | Queue continues | A and B were waiting; missed card hides into the chip | Queue resumes with A (fresh 3 s) then B | Missed card and chip never hold the notification queue forever |
| INV-4,6,7,18,19 | Layout and privacy | Call/missed cards on the E02 slot with long sender; source audit | One painted resident; card clamped by the existing 27% budget; no overlay/telemetry/cancel frame; call content local | Existing E02 geometry tests stay green |

</frozen-after-approval>

## Story coverage

- Covers: `E04-REQ-94`, `E04-REQ-95`, `E04-REQ-96`, `E04-REQ-97`, `E04-REQ-98`, `E04-REQ-99`, `E04-REQ-100`, `E04-REQ-101`, `E04-REQ-102`, `E04-REQ-103`, `E04-REQ-104`, `E04-REQ-105`, `E04-REQ-106`, `E04-REQ-107`, `E04-REQ-108`, `E04-REQ-109`, `E04-REQ-110`, `E04-REQ-111`, `E04-REQ-112`, `E04-REQ-113`, `E04-REQ-114`, `E04-REQ-115`, `E04-REQ-116`, `E04-REQ-117`, `E04-REQ-118`, `E04-REQ-119`, `E04-REQ-120`.
- Invariants: `INV-4`, `INV-6`, `INV-7`, `INV-18`, `INV-19`.
- OKRs: none.

## Stand evidence (2026-12-17)

- Real incoming calls on Google Dialer (answered and missed) with a live session `1b5baddf7b81994e`: primary `notification_posted|kind=call|notifId=12` (13:17:22Z), `kind=call|notifId=14` (13:18:04Z), `kind=missed_call|notifId=16` (13:18:11Z); the companion has matching `notification_shown` for 12/14/16, hidden `reason=removed` for 12/14 and `reason=timer` for 16; the missed card was hidden after 8.001 s. UI dumps contain `ЗВОНОК` / `на основном телефоне` and `ПРОПУЩЕННЫЙ ЗВОНОК` (caller `[REDACTED]`).
- Session-scoped 3-sample p95 is 398 ms PASS. The calls-only message was filtered (`filtered` 2→3) and produced no card (G6-C message from the same build).
- Evidence: [calls summary](evidence/2026-12-17/calls/summary.md), [primary journal](evidence/2026-12-17/calls/primary-calls-journal.txt), [companion journal](evidence/2026-12-17/calls/companion-calls-journal.txt), [notification-okr output](evidence/2026-12-17/calls/notification-okr-calls-output.txt), [session slices](evidence/2026-12-17/calls/primary-call-session-slice.txt), [ring dump](evidence/2026-12-17/calls/ep01-ring-161718-01.xml), [answered dump](evidence/2026-12-17/calls/ep01-answered-161728-02.xml), [second ring dump](evidence/2026-12-17/calls/ep02-ring-161801-05.xml), [missed dump](evidence/2026-12-17/calls/ep02-missed-161808-06.xml), [chip dump](evidence/2026-12-17/calls/ep02-chip-161821-07.xml).
- Accepted open items: the chip «!» visual is not confirmed — at the missed moment the telemetry was stale and E04-REQ-118 showed the stale chip «УСТАРЕЛО · N с» (UI dumps 90/104 s); the 8 s missed card is confirmed. AOSP and vendor dialers are absent on the phones (only Google Dialer was tested). The full cumulative p95 is 342047 ms FAIL (historical/mixed-session artifact); the session-scoped 3-sample p95 398 ms is the evidence. The OKR-7 pilot remains open after E05.

## Code Map

- `primary/src/main/kotlin/com/velocompanion/primary/notifications/CallSignal.kt` (new) — pure `CallSignalFacts` (category, `modeRingtone`, `hasFullScreenIntent`), `CallSignalDecision` and `CallSignalClassifier` implementing E04-REQ-94..99 (confirmed call, ordinary posted, ringing update, ended, missed).
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationListener.kt` — in `onNotificationPosted` read only `notification.category`, `AudioManager.mode == MODE_RINGTONE` and `notification.fullScreenIntent != null` in addition to the s02 title/text/icon; pass the facts through the bridge. No `READ_CALL_LOG`, `READ_PHONE_STATE`, `TelecomManager` or dialer APIs.
- `primary/.../notifications/PrimaryNotificationBridge.kt` — carry `CallSignalFacts` on `onPosted`.
- `primary/.../notifications/PrimaryNotificationPipeline.kt` — per-key ringing state; `onPosted` classifies via `CallSignalClassifier`: Ringing -> `CALL` (same id), Missed -> `MISSED_CALL`, Ended -> removal of the ringing key, Ordinary -> existing posted/updated; keep keys/icons/filter/own-package rules and `onFrameSent`; explicit `onNotification` keeps working for tests.
- `primary/.../app/PrimaryPairingGraph.kt` — forward the facts from the bridge sink to the pipeline; do not change the filter, outbound channel or identity gate.
- `companion/.../notifications/CallCardsUi.kt` (new) — pure `CallCardUi(notifId, sender)` and `MissedCallCardUi(notifId, sender)`; no duration, telecom or action fields.
- `companion/.../ride/RideMetrics.kt` (`RideCopy`) — add exact labels `ЗВОНОК`, `на основном телефоне`, `ПРОПУЩЕННЫЙ ЗВОНОК`.
- `companion/.../ride/RideSession.kt` — consume `NotificationSignalKind.Call`/`MissedCall`: request `Call` through the existing arbiter (900, preemption and queue pause already in E02), cancel timers under the call, keep the call until `removed`/same-id missed; on end let E02 restore the interrupted resident and keep the queue paused through its deadlines; request `MissedCall` at 800, start the 8 s timer at `Steady(MissedCall)`, move it to a chip flag after 8 s, store only the last missed, add chip-tap reopen, clear missed state on a new call, and pass `missedCallPending` to `StatusRailRules.chip` (stale precedence already there). Clean the display models at ride end.
- `companion/.../ride/RideUiState.kt` — additive `call: CallCardUi?`, `missedCall: MissedCallCardUi?`.
- `companion/.../ride/RideGraph.kt` — wire `RideActions.onChipClick` to the session's chip-tap action (existing `onChipClick` slot; no second layout).
- `companion/.../ride/ui/CallCard.kt` (new) — Compose call and missed-card content only: 328×196 dp, 2dp danger border, label, caller 32sp, «на основном телефоне» 20sp secondary for the call; missed label and caller; no buttons, draggable or clickable modifiers. Wired only through `cardContent`.
- `companion/.../ui/RideActivity.kt` — add `Call`/`MissedCall` branches to the existing `cardContent` hook; keep `Notification` branch.
- `companion/.../ui/theme/VeloTokens.kt` + `Theme.kt` (and the mirrored `primary/.../ui/theme/` copies for `checkAppCopyParity`) — add the DESIGN caller 32/38, call-subline 20/26, call-card height 196 and 2dp danger-border tokens only; no existing value changes.
- Debug only: `companion/src/debug/.../DebugRideInitializer.kt` — add call/missed emulator scenarios (`call` during a queue, `missed` card then chip) through the real protocol/feed path; release has no factory.
- Tests: primary `NotificationCallSignalTest.kt` (truth table, pipeline ring/update/end/missed, filter pass, privacy audit additions in `NotificationPrivacyTest.kt`); companion `CallCardUiTest.kt`/copy-and-source audit, extend `RideSessionTest.kt` for every E04-REQ-101..120 behavior (replace the s02 placeholder test `call and missed call signals are values only in s02` with s03 expectations), extend `CompanionRideFeedTest.kt` if needed for missed mapping, keep `StatusRailTest` chip/stale rules green.
- Do not change: `:protocol/**`, `CenterStageArbiter`, `CenterStageSlot`, `ResidentKind` priorities, `NotificationFilterEngine` rules, s01 listener declaration/access, journal format, E02 manifest/geometry, tickets/epic/story files, versions.

## Tasks & Acceptance

**Execution:**
- [x] `primary/.../notifications/CallSignal.kt` — pure ADR-009 classification and facts — E04-REQ-94..99.
- [x] `primary/.../notifications/PrimaryNotificationListener.kt`, `PrimaryNotificationBridge.kt`, `PrimaryNotificationPipeline.kt`, `app/PrimaryPairingGraph.kt` — pass public call facts and implement ring state/events — E04-REQ-94..100.
- [x] `companion/.../notifications/CallCardsUi.kt`, `ride/RideMetrics.kt` (`RideCopy`), `ride/RideUiState.kt` — call/missed models and exact copy — E04-REQ-101..102.
- [x] `companion/.../ride/RideSession.kt` — call 900 preemption, frozen queue, held call, E02 return, missed 8 s, chip lifecycle/tap, stale precedence, queue continuation — E04-REQ-104..119.
- [x] `companion/.../ride/RideGraph.kt`, `ride/ui/CallCard.kt`, `ui/RideActivity.kt`, theme tokens (+ primary mirror) — render call/missed cards only through the E02 slot and wire the chip tap — E04-REQ-101..103,111..114,117,120.
- [x] Primary and companion tests listed in the Code Map — every matrix row and E04-REQ-94..120 covered, including source audit for no call-log/telecom APIs — E04-REQ-94..120.
- [x] Debug emulator scenarios and screenshots — call card, missed card, chip (see Implementation Notes).

**Acceptance Criteria:**
- E04-REQ-94..100: WHEN the listener posts a `CATEGORY_CALL` notification, the primary shall send `call` only when `MODE_RINGTONE` or `fullScreenIntent` confirms it, otherwise `posted`; a `CATEGORY_MISSED_CALL` notification shall send `missed_call`; updates of a ringing `notifId` shall remain `call`; a ringing call that ends or is removed shall send `removed`; no `READ_CALL_LOG`/phone-state/TelecomManager/dialer API shall be used.
- E04-REQ-101..103,120: the call card shall show «ЗВОНОК», the sender and «на основном телефоне»; the missed card shall show «ПРОПУЩЕННЫЙ ЗВОНОК» and the sender; neither shall have answer/reject/callback, duration, telecom data or swipe.
- E04-REQ-104..108: a call shall win the stage at 900 and displace the current card within 120 ms; the queue timer shall be cancelled; no queue auto-advance shall happen while the call is shown; the call shall stay until it ends; the interrupted card shall return to the head with a fresh 3 s.
- E04-REQ-109..114: a missed call shall show its card for 8 s from full opacity, then the 28dp/44dp «!» chip left of the clock; the chip shall persist across ticks, disappear on tap or a new call, and a tap shall reopen the last missed card for 8 s.
- E04-REQ-115..119: only the latest missed shall be stored without a counter; a new missed shall replace it; the chip shall not occupy the center or change the speed stage; while values are stale the stale chip shall win and the missed chip shall return with the first fresh frame; the queue shall resume after the missed card.
- INV-4/6/7/18/19: one stage item, only through the E02 slot with the 27% clamp, no overlay, local content, no telemetry.

## Implementation Notes

- Baseline `fe96df2b577b24822768f7f3e1a01e69f7bedf7f`; branch `feat/e04-s03-calls-missed-chip`.
- The classifier is pure JVM code in the notifications package; the Android listener only reads the three public facts. `notification.category` is the public string (`"call"` / `"missed_call"`); `AudioManager.mode` and `notification.fullScreenIntent` are public reads, no permission needed. Explicit per-key ringing state makes E04-REQ-97 testable and lets a confirmation loss end the ring.
- Primary mapping: `CATEGORY_CALL` + (`MODE_RINGTONE` or `fullScreenIntent`) -> `CALL`; a new category-call without confirmation -> `POSTED` (ordinary filter rules); `CATEGORY_MISSED_CALL` -> `MISSED_CALL`; while the OS key rings its updates stay `CALL`; a ringing key that loses confirmation or is removed goes through the removal path -> `REMOVED` and frees the key. The s01 filter engine is unchanged; calls/missed still pass every filter. Source audits assert no `READ_CALL_LOG`, `READ_PHONE_STATE`, `TelecomManager`, `CallLog`, dialer role or telephony mode constants in primary main.
- A same-`notifId` missed-call frame ends the ring (a dialer that transforms the incoming notification in place) and shows the missed card; a different-id missed frame waits for the call's removal before showing, so the 8 s card never is cut by the 900 call. Both orders have JVM tests.
- A direct missed frame over a visible notification releases that notification at the same 800 level (E02 rejects equal-priority requests); the notification stays the queue head and returns after the missed card. E05 media is not present in this tree, so no media state is involved.
- The call has no timer and holds until `removed` or a same-id missed frame. The s02 notification timer is canceled by the existing publish path while a call/missed card holds the stage; the s02 `notificationPausedByHigherCard` guard keeps the queue from requesting while the call, missed card, its exit or E02's restore deadline owns the stage. On the answered call the arbiter's displaced-resident restore brings the interrupted notification back; the 3 s timer starts at the new `Steady(Notification)` and is a fresh full 3 s. The queue continues after the missed card into the chip.
- Call/missed timers are separate from the notification 3 s timer; missed is 8 s from `StagePhase.Steady(MissedCall)` (same full-opacity rule as the 3 s card). Chip appears when the 8 s timer fires; stale precedence remains the existing `StatusRailRules.chip` priority. Only `lastMissed` + a pending flag are stored, no counter. A chip tap goes through the same `showMissedCard` path as a missed frame; a new call clears the missed state and a new missed call replaces it, including while the old card is visible (fresh 8 s).
- The missed card follows E04-REQ-102 and the story prompt (label + sender). The mockup also paints the call subline «на основном телефоне» on the missed card; the story contract lists only the label and sender for missed, so the subline is call-only. Recorded as a minor mockup/contract discrepancy, not blocking.
- Tests: `.\gradlew.bat test` reports `:protocol` 85, `:primary` 240, `:companion` 543 tests, 0 failures/errors/skips. New primary tests are `NotificationCallSignalTest` (truth table, ring updates, end/removal, missed in place and after removal, filter pass for calls/missed) and the call-privacy audit in `NotificationPrivacyTest`. New companion tests are `CallCardUiTest`, call/missed source and chip-dimension audits in `NotificationPrivacyTest`, and 14 call/missed/chip tests in `RideSessionTest` (plus the VeloTokensTest token assertions). The s02 placeholder test `call and missed call signals are values only in s02` was intentionally replaced by the s03 behavior tests.
- Emulator evidence (Pixel_9, API 37, 945×2185 px, font scale 1.0, `adb`): debug `companion` installed; scenarios go through the real `:protocol` parser and `CompanionRideFeed` with the debug simulated primary. `demo_stream=true`, `demo_notification=call` and `demo_notification=missed` were added in `DebugRideInitializer` (debug only; release has no factory). Screenshots/dumps in `screenshots/`: `e04-s03-call-card.png` (call card, bounds [42,1030][903,1545] = 328×196dp, map band top 1571, no overlap), `e04-s03-missed-card.png` (missed card, bounds [42,1051][903,1566], bottom above map top 1571, 0% overlap), `e04-s03-missed-chip.png` (`!` glyph [693,158][703,201] left of clock [793,158][888,201]; the queue continues and a notification card is shown). UI dumps `e04-s03-call-ui.xml`, `e04-s03-missed-ui.xml`, `e04-s03-chip-ui.xml`. The debug scenario posts A/B to the queue before the call, so the call card is shown while the queue waits; the chip shot shows the resumed queue. E03's map renderer is still absent (reserved placeholder/puck/attribution zones), a pre-existing gap, not a s03 regression. The 28dp/44dp chip dimensions are pinned by `VeloTokensTest`, the existing `StatusRailTest` target geometry and the source audit, not by pixel measurement of the dump.
- Open HITL/stand items (not claimed as passed): real incoming, answered and missed calls on AOSP, Google and a vendor dialer on two phones, including whether a dialer keeps the ringing confirmation after answer, how it transforms the ringing notification for a missed call, and the absence of call-log access on a real device. The emulator/JVM evidence proves classification, the 900 priority, queue freeze, interrupted-card return, 8 s to chip, chip interaction and stale precedence only. The two-phone G6/p95 and OKR-7 pilot remain s04; E05 media remains a later epic.

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; reviewed the full diff and source manually).

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| A chip tap at the instant the 8 s timer fires could miss the reopen because `showMissedCard` skipped the request while the old missed card was still painted during its 180ms exit | medium | patch | `showMissedCard` now keys the request on the arbiter holder (not the exiting visible resident); test `the chip tap reopens the last missed card for eight seconds and returns to the chip` covers the immediate tap. |
| A same-`notifId` missed frame would leave the ringing call in place if only the removal path ended it | medium | patch | `onMissedCall` ends the active call for the same id, then shows the missed card; test `a missed call with the ringing notif id ends the call and shows the missed card`; a different-id miss waits for removal and has its own test. |
| Source-audit tokens (`TelecomManager`, `clickable`, `draggable`) appeared in explanatory comments and tripped the new source-audit tests | low | patch | Reworded comments in `CallSignal.kt`, `PrimaryNotificationListener.kt` and `CallCard.kt`; the audit now passes and code/behavior is unchanged. |
| The mockup shows «на основном телефоне» on the missed card too, while E04-REQ-102 and the story prompt list only label and sender | low | note | Followed E04-REQ-102/story (call subline is call-only); recorded as a mockup/contract discrepancy in Implementation Notes. |

## Design Notes

- `PrimaryNotificationPipeline` keeps the s02 invariants (own package before the filter, stable id per OS key, icon once, filter before every frame). The new `CallSignalClassifier` returns one of four decisions; `Ended` reuses the removal path so the filter engine sees `REMOVED` and the companion removes the call card. `wasRinging` is stored only for the OS key while it is ringing.
- `RideSession` does not invent a new queue: the E04 s02 `NotificationQueue` still owns waiting cards, and the E02 arbiter's `displaced`/restore mechanism returns the interrupted notification after the call. The session only cancels the notification timer while a higher resident holds the stage (the s02 pause guard), and lets `updateNotificationTimer` start a fresh 3 s after E02 returns to `Steady(Notification)`.
- The missed card is a separate resident kind (`ResidentKind.MissedCall`, 800) and has its own timer job; the chip is a boolean pending state plus `lastMissed`, surfaced by the existing `StatusRailRules.chip(staleSeconds, missedCallPending)`. Tapping the chip calls the same "show missed" path used by a missed frame, so the card and chip cannot diverge.
- The call/missed cards have no clickable or draggable modifier; the existing swipe action still targets only a steady `Notification` resident.

## Verification

**Commands (all through the wrapper, all run in this session):**
- `.\gradlew.bat test` — green: `:protocol` 85, `:primary` 240, `:companion` 543 tests, 0 failures/errors/skips. Includes new primary `NotificationCallSignalTest` (6 tests) + call privacy audit and companion `CallCardUiTest` (3 tests), `RideSessionTest` call/missed/chip coverage (14 new tests), `NotificationPrivacyTest` call/missed/chip audits, `VeloTokensTest` call tokens; existing E02/E04 golden-line tests stay green.
- `.\gradlew.bat assembleDebug` — both debug APKs built.
- `.\gradlew.bat lint` — green, no new lint errors.
- `.\gradlew.bat check` — green, including `checkAppCopyParity`, `checkPlatformGuard` and `checkProtocolPurity`.
- `.\gradlew.bat assembleRelease` — both release APKs built; debug call/missed scenarios are not in release.
- Emulator Pixel_9 (API 37), debug `companion` via `adb`: `demo_stream=true` with `demo_notification=call` / `missed` through the real `:protocol` parser/feed; `screenshots/e04-s03-call-card.png`, `e04-s03-missed-card.png`, `e04-s03-missed-chip.png` and their UI dumps captured (bounds in Implementation Notes). This is emulator evidence with a simulated primary, not a real-phone/dialer result.

**Manual checks (open HITL / stand item):**
- On two real phones, install the debug primary/companion, grant special access, and verify real incoming, answered and missed calls on AOSP, Google and a vendor dialer: `event=call` only with the ADR-009 signal, `removed` when the ring ends/is answered, `missed_call` on a missed call, the call card at 900, the 8 s missed card and the chip. Do not represent these as JVM/emulator results.
- The two-phone G6/p95 run and the OKR-7 pilot are s04 and are not claimed here.
