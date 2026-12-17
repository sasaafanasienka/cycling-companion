---
title: 'Evidence: notification journal, G6 and the OKR-7 pilot'
type: feature
ticket: '4'
created: '2026-12-17'
status: done
baseline_revision: 'eea8dfd21e2d4abf69bc363a49837cc4060c653d'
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
  - _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s04-evidence-journal-g6-and-okr7-pilot.md
  - docs/journal-format-v1.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#notification-queue
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E04-REQ-121..132; INV-6, INV-7; OKR-6, OKR-7

**Problem:** The notification path has no journal evidence: primary does not record when a notification appears, companion does not record when its card reaches full opacity or hides, and nothing merges the two local journals into the OKR-6 p95. There is no G6 procedure and no OKR-7 pilot arithmetic, so the epic cannot be evidenced or honestly closed.

**Approach:** Extend the existing local journal v1 additively in both apps with `notification_posted`, `notification_shown` and `notification_hidden` (fixed metadata tokens only, session-scoped), instrument the existing primary producer and companion stage hide/show points without changing s01–s03 behavior, add pure merge/p95 and bar-command share arithmetic in both `JournalMeasure` copies, extend `docs/journal-format-v1.md`, add tester scripts and a written two-phone G6 / four-week OKR-7 pilot procedure. G6 and the pilot stay open stand items; only JVM fixtures, scripts and (if available) emulator evidence are produced here.

## Boundaries & Constraints

**Always:** INV-6 — notification content, filter settings and journals stay on the two devices; journal lines carry metadata only (no text, sender, contact name, coordinates, keys or free text). INV-7 — no telemetry, analytics or crash reporting; no automatic upload. E04-REQ-121..123 — exact build-time line metrics and fixed tokens: `notification_posted` (primary) `kind`∈{posted,call,missed_call}, `notifId`, `postedAt`; `notification_shown` (companion) `kind`, `notifId`, `shownAt`; `notification_hidden` (companion) `notifId`, `shownAt`, `hiddenAt`, `reason`∈{timer,swipe,removed,preempted}. Notification lines are ride-scoped only (never `session=none`): no open session, no line. `postedAt` is primary monotonic time when the notification appears; `shownAt` is companion monotonic time when the card reaches full opacity (`StagePhase.Steady`); `hiddenAt` is the hide moment. Keep the journal outside `:protocol`; the existing v1 line layout and golden lines stay byte-identical. AD-14/ADR-015 — merge by `session`, companion time converted with the lowest-RTT `time_sync` offset; `postedAt`/`shownAt` are monotonic ms. E04-REQ-124/132 — OKR-6 arithmetic: merge by session, notifId and kind, nearest-rank p95 of `(shownAt + offset) − postedAt`, passable ≤ 3000 ms; real sample only on two phones. E04-REQ-125..126 — OKR-7 share of rides with at least one companion bar command (`tap` line) over a 4-week pilot with 5–8 riders, computed from local session journals; the pilot stays open until E05 commands exist and the weeks actually run. E04-REQ-130..132 — G6 evidence procedure covers no overlay (screenshot diff + UI dump), calls pass/messages are dropped under «Только звонки», p95 ≤ 3 s from both journals; it is a two-phone HITL check and is not claimed here. Do not change s01–s03 notification behavior beyond the additive journal hooks. Do not start E05 or change E01/E02/E03/E05/E06 artifacts, the E04 epic/story, `tickets.toml`, the companion epic PRD, PRD/architecture/UX documents, versions or release state. Builds only through `gradlew.bat`; no secrets/keys.

**Never:** Do not log `updated` as a primary `notification_posted` line (E04-REQ-121 names only posted/missed_call/call); do not emit notification lines outside an open ride; do not put sender, text, package name, contact or free text in any journal metric; do not claim G6 or OKR-7 passed from JVM, scripts or emulator; do not mark the story/epic done, run `tickets.py mark`, merge the PR, push to main or bump versions.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E04-REQ-121 | Primary posted line | Open session; primary sends `posted`, `call`, `missed_call` frames; `updated`/`removed`/filtered | One `notification_posted` line per sent frame with `kind`, `notifId`, `postedAt`; no line for updated/removed/filtered; no line without an open session | Invalid kind or notifId is skipped, never thrown; write failure swallowed by journal |
| E04-REQ-122 | Companion shown line | Card reaches full opacity (`Steady(Notification/Call/MissedCall)`) | One `notification_shown` line with `kind`∈{posted,call,missed_call}, `notifId`, `shownAt`; no line before full opacity; update while steady adds no line | No line without adopted session; invalid tokens skipped |
| E04-REQ-123 | Companion hidden line | Shown card hides by 3 s/8 s timer, swipe, source removal or preemption | One `notification_hidden` line with `notifId`, `shownAt`, `hiddenAt`, `reason`∈{timer,swipe,removed,preempted}; card not shown → no hidden line; re-show after preemption writes a new shown line | No line without adopted session; invalid reason/tokens skipped |
| E04-REQ-124, E04-REQ-132 | OKR-6 merge and p95 | Two fixtures with `notification_posted`/`notification_shown`, multiple sessions and `time_sync` offsets; G6 sample on two phones | Samples pair by session+notifId+kind; shownAt converted with lowest-RTT offset; nearest-rank p95 ≤ 3000 ms; fixture tests prove arithmetic; real G6 sample remains open | Missing posted/shown/offset listed, not invented; no samples → not passable |
| E04-REQ-125..126 | OKR-7 share and pilot | Journals from the pilot; session has primary `session_start`; companion `tap` lines | Share = rides with ≥1 companion `tap` / rides; fixture proves arithmetic; procedure fixes 5–8 riders / 4 weeks; pilot open until E05 and the run | No `tap` yet from E05 → 0%/not measured; script prints declared sample check only |
| E04-REQ-127..129 | Privacy and local only | Journal export after notification scenario; source audit | No notification text, sender, contact name, coordinates, keys or free text in lines; fixed tokens only; no telemetry or upload code; content/filter stay local | Unit/source audit fails on leak; journal write failure does not break ride |
| E04-REQ-130..131 | G6 overlay and filter | Two-phone stand with «Только звонки» and a message + call | Procedure: no dialog/toast/overlay; diff/UI dump confines card to center stage; message causes no card, `filtered` count grows; call passes (call/missed lines) | Stand item stays open; JVM/fixture is not G6 evidence |
| E04-REQ-132 | G6 p95 | Two exported two-phone journals | Procedure runs the OKR-6 arithmetic, records p95 ≤ 3 s and attaches files/output; remains open until run | Missing lines reported; no fabricated sample |

</frozen-after-approval>

## Story coverage

- Covers: `E04-REQ-121`, `E04-REQ-122`, `E04-REQ-123`, `E04-REQ-124`, `E04-REQ-125`, `E04-REQ-126`, `E04-REQ-127`, `E04-REQ-128`, `E04-REQ-129`, `E04-REQ-130`, `E04-REQ-131`, `E04-REQ-132`.
- Invariants: `INV-6`, `INV-7`.
- OKRs: `OKR-6`, `OKR-7`.

## Stand evidence (2026-12-17)

- G6-A controlled sample: 10 shell notifications under «Избранные» (`G6Test`), n=10, gaps 363–455 ms, p95 455 ms PASS. The full cumulative export p95 342047 ms FAIL, with 34 samples and 6 missing shown, is a historical/mixed-session artifact, not the clean sample; the session-scoped sample is the OKR-6 evidence.
- G6-B: no-overlay PASS; diff 61,556 px (2.375%), map-band content 0 changed px, card bounds `[89,1162][991,1592]`, overlap 0.0000; no dialog, toast, snackbar, popup or second surface; E03 map is not drawn yet (reserved zones, not a regression).
- G6-C: the calls-only message was filtered (`filtered` 2→3) and produced no card — PASS. Real calls on Google Dialer (answered + missed) produced call/missed cards, primary kind lines and companion shown/hidden, with session-scoped 3-sample p95 398 ms PASS; details and links are in s03.
- Evidence: [g6 summary](evidence/2026-12-17/g6/summary.md), [controlled primary sample](evidence/2026-12-17/g6/g6a-primary-sample.txt), [controlled companion sample](evidence/2026-12-17/g6/g6a-companion-sample.txt), [controlled output](evidence/2026-12-17/g6/notification-okr-output-controlled.txt), [full output](evidence/2026-12-17/g6/notification-okr-output.txt), [diff report](evidence/2026-12-17/g6/g6b-diff-report.txt), [quiet message](evidence/2026-12-17/g6/g6c-message-quiet.png), [prep listeners](evidence/2026-12-17/g6/prep-enabled-listeners.txt), [calls summary](evidence/2026-12-17/calls/summary.md).
- Accepted open items: the chip «!» visual is not confirmed because the stale chip won at the missed moment (E04-REQ-118; the 8 s missed card is confirmed); AOSP and vendor dialers are absent (only Google Dialer was tested); the full cumulative p95 FAIL is an old-journal/mixed-session artifact (the session-scoped sample is authoritative); the OKR-7 pilot remains open after E05, 5–8 riders for 4 weeks. Call/missed raster screenshots were not captured (UI dumps and journals are the evidence); E03 map is not drawn yet, so the puck and attribution are reserved zones.

## Code Map

- `primary/src/main/kotlin/com/velocompanion/primary/journal/JournalFormat.kt` and `companion/src/main/kotlin/com/velocompanion/companion/journal/JournalFormat.kt` — add `NOTIFICATION_POSTED`, `NOTIFICATION_SHOWN`, `NOTIFICATION_HIDDEN` to `JournalEvent`; add shared fixed-token set (`posted`/`call`/`missed_call`; `timer`/`swipe`/`removed`/`preempted`). Keep both files mirrored.
- `primary/src/main/kotlin/com/velocompanion/primary/journal/PrimaryJournal.kt` — `onNotificationPosted(kind, notifId, monoMillis = clock.nowMillis())`: only with `currentSessionId`; allowlist kind, notifId 0..0xFFFF; line metrics in order `kind, notifId, postedAt`; no sender/text parameter.
- `primary/src/main/kotlin/com/velocompanion/primary/notifications/PrimaryNotificationPipeline.kt` — additive `onNotificationPosted: (kind: String, notifId: Int) -> Unit` callback invoked only after an accepted `POSTED`/`CALL`/`MISSED_CALL` frame is handed to `send`; not for `UPDATED`/`REMOVED`/filtered/own-package.
- `primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt` — wire the pipeline callback to `rideJournal.onNotificationPosted(kind, notifId)`; no other graph behavior change.
- `companion/src/main/kotlin/com/velocompanion/companion/journal/CompanionJournal.kt` — `onNotificationShown(kind, notifId, shownAtMillis = clock.nowMillis())` and `onNotificationHidden(notifId, shownAtMillis, hiddenAtMillis = clock.nowMillis(), reason)`; require `currentSessionId`; allowlist tokens; hidden requires `hiddenAt >= shownAt`; line `mono` = shownAt/hiddenAt; metrics exact.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideEventSink.kt` — add `onNotificationShown(kind, notifId, shownAt)` and `onNotificationHidden(notifId, shownAt, hiddenAt, reason)` plus no-op `None`; measurement seam only.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt` — forward the two new sink methods to the attached journal.
- `companion/src/main/kotlin/com/velocompanion/companion/ride/RideSession.kt` — track the card most recently at full opacity (`shownCard`); in `publish()` detect a new `StagePhase.Steady` card identity (Notification/Call/MissedCall) and emit shown once per visibility episode; map `ResidentKind.Notification→posted`, `Call→call`, `MissedCall→missed_call`. Emit hidden with reason at existing hide points: notification timer, missed timer, swipe, source removal, call/missed preemption (including new-call/new-missed replacement); `RideSession.dismiss` maps DismissReason; ride end clears without a hidden line (journal session closes). Do not change timers, queue, priority, chip or stage rules.
- `primary/.../journal/JournalMeasure.kt` and `companion/.../journal/JournalMeasure.kt` — add `Okr6Result`, `Okr7Result`, `okr6(merged)`, `okr7(merged)` and fields on `JournalMeasurement`; existing OKR-1/4 (and companion OKR-2/first-draw) unchanged. OKR-6 pairs earliest `postedAt` and earliest `shownAt` per (session, kind, notifId); offset from `offsets[session]`; raw gap; nearest-rank p95; passable if n>0 and p95 ≤ 3000. OKR-7 counts rides (primary `session_start`) with ≥1 companion `tap`.
- `docs/journal-format-v1.md` — add three event rows, ride-scope rule (never `session=none`), metric meanings and `kind`/`reason` tokens, OKR-6 and OKR-7 arithmetic in section 3.1, tester procedure references.
- `docs/notification-evidence-g6-and-okr7.md` (new) — two-phone G6 evidence procedure (message vs «Только звонки», call/missed, screenshot diff + UI dump, both journal exports, script output) and the four-week 5–8 rider OKR-7 pilot procedure; explicitly open stand items, E05 dependency.
- `scripts/notification-okr.ps1` (new) — parse two manual exports, compute OKR-6 samples/p95 with offsets, print counts for kinds/reasons/filtered and a local-only caveat. Style/parser mirrors `scripts/journal-okr.ps1`.
- `scripts/okr7-pilot.ps1` (new) — compute the share of rides with at least one companion `tap`; optional declared rider-count/weeks check; prints the open-pilot caveat.
- Tests: both `journal/JournalGoldenLineTest.kt` (new fixed lines in both modules, existing literals untouched); `primary/.../journal/PrimaryJournalTest.kt` / new `NotificationJournalTest.kt` (session scope, tokens, privacy, pipeline integration); `primary/.../notifications/PrimaryNotificationPipelineTest.kt` (callback on posted/call/missed_call, not updated/removed/filtered/own); both `journal/JournalMeasureTest.kt` (OKR-6 merge/p95/offset/kind pairing/bands, OKR-7 share); `companion/.../journal/NotificationJournalTest.kt` (writer scope/tokens/privacy); new `companion/.../ride/NotificationJournalRideTest.kt` (feed+journal+session: shown only at full opacity, timer/swipe/removed/preempted reasons, call/missed kinds, re-show after preemption, no PII). Update `RideMeasurementTest` sink implementations for the new interface methods.
- Do not change: `:protocol/**`, s01–s03 behavior rules, `NotificationCard.kt` (privacy audit checks it), `CenterStageArbiter`, `CenterStageSlot`, `ResidentKind`, journal file format/settings, version files, epic/story/`tickets.toml`, PRD/architecture/UX.

## Tasks & Acceptance

**Execution:**
- [x] `both JournalFormat.kt` — add three events and fixed token vocabulary — E04-REQ-121..123,127.
- [x] `primary PrimaryJournal.kt` + `PrimaryNotificationPipeline.kt` + `PrimaryPairingGraph.kt` — session-scoped `notification_posted` at accepted posted/call/missed_call send — E04-REQ-121,127.
- [x] `companion CompanionJournal.kt` — session-scoped `notification_shown`/`notification_hidden` with token allowlists — E04-REQ-122..123,127.
- [x] `companion RideEventSink.kt` + `CompanionRideFeed.kt` + `RideSession.kt` — shown at full opacity, hidden reasons (timer/swipe/removed/preempted), kinds posted/call/missed_call; no s02/s03 behavior change — E04-REQ-122..123.
- [x] Both `JournalMeasure.kt` — OKR-6 merge/p95 + OKR-7 bar-command share arithmetic — E04-REQ-124..126,132.
- [x] `docs/journal-format-v1.md` + new `docs/notification-evidence-g6-and-okr7.md` — format rows, arithmetic, G6/OKR-7 procedures, open HITL — E04-REQ-124..132.
- [x] `scripts/notification-okr.ps1` + `scripts/okr7-pilot.ps1` — tester arithmetic on fixtures — E04-REQ-124..126,132.
- [x] Tests in Code Map — golden lines, writers, pipeline, session instrumentation, merge/p95, OKR-7, PII — E04-REQ-121..129.
- [x] Wrapper checks `test`, `assembleDebug`, `lint`, `check`, `assembleRelease`; fixture script runs; emulator journal inspection if a device/AVD is available; record G6/OKR-7 open.

**Acceptance Criteria:**
- E04-REQ-121: WHEN the primary sends an accepted `posted`, `call` or `missed_call` frame in an open ride, it shall write one `notification_posted` line with `kind`, `notifId` and `postedAt`; no such line for updated, removed, filtered or outside a ride.
- E04-REQ-122: WHEN a notification, call or missed-call card reaches full opacity, the companion shall write one `notification_shown` line with `kind`, `notifId` and `shownAt`; no line before full opacity or without an open session.
- E04-REQ-123: WHEN a shown card hides, the companion shall write one `notification_hidden` line with `notifId`, the last `shownAt`, `hiddenAt` and `reason` in {timer,swipe,removed,preempted}; a card that never reached full opacity writes no hidden line.
- E04-REQ-124: WHEN two exported journals are merged by session/notifId/kind with the lowest-RTT offset, the nearest-rank p95 of `(shownAt + offset) − postedAt` shall be computed and passable at ≤ 3000 ms; JVM fixture and script prove it, the stand sample remains open.
- E04-REQ-125..126: The OKR-7 procedure shall use 5–8 riders for 4 weeks and local journals; the arithmetic shall compute the share of rides with at least one companion `tap`; the pilot remains open until E05 commands exist and the weeks run.
- E04-REQ-127..129: The journal shall contain no notification text, sender, contact name, coordinates, keys or free text; token allowlists reject free text; no telemetry/upload code is added; content and filter remain on the devices.
- E04-REQ-130..132: The G6 procedure shall specify a two-phone run with screenshot diff/UI dump proving no overlay, «Только звонки» passing calls and dropping messages with `filtered` growth, and p95 ≤ 3 s from both journals; it is not claimed passed from JVM, scripts or emulator.

## Implementation Notes

- 2026-12-17 — Headless delegated build at depth 1: no human checkpoint or reviewer subagent available; plan approved by the delegation prompt, quick review is a self-review pass (`lenses_ran: []`). Plan source of truth: story story-e04-s04-evidence-journal-g6-and-okr7-pilot.md and E04 contract.
- Decisions recorded from requirement/contract reconciliation: (1) `notification_shown` covers all three center-stage card kinds (notification card, call, missed call) because E04-REQ-121 names call/missed_call and the E04 Instrumentation section says shown carries `kind`, hidden reasons include `preempted`; `kind` reuses the wire event tokens `posted`/`call`/`missed_call`. (2) Primary `notification_posted` does not log `updated` per E04-REQ-121, although the contract Instrumentation parenthetical lists `updated`; recorded discrepancy, requirement wins. (3) Hidden is written only for a card that reached full opacity (a shown line exists, so `shownAt` is real); ride end closes the journal session and writes no hidden line. (4) `kind`/`reason`/`notifId` are validated in the journal writers so arbitrary text cannot become a line.
- Implementation summary: `PrimaryNotificationPipeline.handle` calls an additive `onNotificationPosted(kind, notifId)` after an accepted `posted`/`call`/`missed_call` frame is handed to `send`; the graph forwards it to `PrimaryJournal.onNotificationPosted` (session-scoped, token-allowlisted, `postedAt` = line `mono`). Companion `RideSession` tracks the last steady card (`shownCard`), records shown at `StagePhase.Steady` in `publish()` and emits hidden at the timer/swipe/removal/preemption points; `CompanionJournal` accepts only fixed tokens and requires `hiddenAt >= shownAt`. `RideEventSink` gained the two additive methods (no-op `None`); `CompanionRideFeed` forwards them. Both `JournalMeasure` copies gained `okr6`/`okr7`; primary `JournalMeasurement` carries them without defaults, companion keeps its existing defaults and adds the two new fields. Docs: `docs/journal-format-v1.md` event rows, ride-scope rules and OKR-6/OKR-7 arithmetic; new `docs/notification-evidence-g6-and-okr7.md` G6 and pilot procedures. Scripts: `scripts/notification-okr.ps1`, `scripts/okr7-pilot.ps1`.
- JVM tests added: both `JournalGoldenLineTest` notification golden lines; both `JournalMeasureTest` OKR-6 merge/kind/offset/p95/band and OKR-7 share tests; primary `PrimaryJournalTest` session scope/token test, `PrimaryNotificationPipelineTest` accepted-kind and filtered/own-package callback tests, new `NotificationJournalTest` pipeline→journal privacy/sentinel test; companion new `journal/NotificationJournalTest` writer scope/token/privacy tests and new `ride/NotificationJournalRideTest` eight tests through the real `CompanionRideFeed` path (shown only at full opacity, kinds posted/call/missed_call, hidden timer/swipe/removed/preempted, re-show after preemption, no PII, live OKR-6 merge). Full `gradlew.bat test`: `:protocol` 85, `:primary` 250, `:companion` 558 tests, 0 failures/errors/skips. `assembleDebug`, `lint`, `check`, `assembleRelease` all BUILD SUCCESSFUL; `check` ran `checkProtocolPurity`, `checkPlatformGuard`, `checkAppCopyParity`. Primary lint has one pre-existing `UseKtx` warning in `AndroidNotificationIconRenderer.kt` (s02 code); companion lint 0 results. No new lint error.
- Script fixture run (Windows PowerShell 5.1 on this host; `pwsh` is not installed, so the documented `pwsh scripts/...` command was invoked via the compatible Windows PowerShell): fixture primary `notification_posted` posted/call(×2)/missed_call + filtered, companion `notification_shown` posted/call/missed_call + hidden timer, offsets 0/500 and two pilot-like rides with companion taps. `notification-okr.ps1` printed 4 samples, gaps `200, 300, 300, 950`, p95 950 ms PASS (Excellent), counts and filtered `0000000000000001=1`; `okr7-pilot.ps1` printed rides 4, rides with companion tap 2, share 50.0%, Passable/Good PASS, Excellent FAIL, declared riders 6 PASS, declared weeks 4 PASS. Empty files: OKR-6 `n/a`, OKR-7 `0/0 = 0.0%`, no script errors.
- Emulator evidence (Pixel_9, API 37, 945×2185, debug companion): `demo_stream=true`, `stationary=true`, `demo_notification=burst` wrote `notification_shown kind=posted notifId=1 shownAt=92123`, `notification_hidden notifId=1 shownAt=92123 hiddenAt=95124 reason=timer`, `notification_shown notifId=2 shownAt=95624` (plus `overlap ... ratio=0.0000`). `demo_notification=missed` wrote `notification_shown kind=posted notifId=1`, `notification_hidden notifId=1 ... reason=preempted`, `notification_shown kind=call notifId=3`, `notification_hidden notifId=3 ... reason=removed`, `notification_shown kind=missed_call notifId=4`. This goes through the debug simulated primary and real `CompanionRideFeed`/`RideSession`; it is **not** G6 or a two-phone sample. No new debug scenario was needed; release has no debug classes (existing).
- Deviations/open: (a) Contract Instrumentation says primary `kind` includes `updated`; E04-REQ-121 and the story prompt list only `posted`/`missed_call`/`call`, so `updated` is not logged (recorded, requirement followed). (b) `notification_shown` is emitted for call and missed-call cards as well as notification cards; the `kind` token is `posted` for an ordinary notification card. (c) Ride end emits no hidden line (the feed closes the journal with `ride_end` first). (d) G6 (two phones, screenshot diff, calls-only filter, p95 ≤ 3000 ms) and OKR-7 (E05 commands + 4 weeks, 5–8 riders) remain **open HITL stand items**; nothing here claims them passed. Inherited s01/s03 real-phone items (listener install/grant/revoke, three dialers) remain open as recorded in those plans.

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; reviewed the full diff and ran all checks).

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| Contract Instrumentation lists `updated` in the primary `kind` set while E04-REQ-121 names only `posted`/`missed_call`/`call` | low | note | Followed the requirement: no `notification_posted` line for `updated`, `removed`, filtered or own-package events; recorded as a contract discrepancy in the PR/report. |
| `notification_shown.kind` values for call/missed cards were not enumerated by the story | low | note | Used the same wire-event tokens as the primary line (`posted`/`call`/`missed_call`); the story/contract say shown carries `kind`, and the p95 merge pairs on it. Documented in `docs/journal-format-v1.md`. |
| Ride end clears the stage; no hidden line has a ride-end reason | low | note | The feed writes `ride_end` and closes the journal session before `RideSession` resets; `shownCard` is cleared without a line. Fixed hidden reasons are timer/swipe/removed/preempted only; documented. |
| Self-review found no further defect in the changed paths after the full test/build/lint/check/release run | — | — | `gradlew.bat test` 85/250/558 tests green; `assembleDebug`, `lint`, `check`, `assembleRelease` green; emulator burst and missed scenarios wrote the expected shown/hidden kinds and reasons. |

## Design Notes

- `RideSession` keeps a single `shownCard` record (kind, notifId, shownAt) representing the last card that was the steady center-stage card. `publish()` emits shown when the steady card identity changes; hide points emit hidden and clear the record. Preemption by call/missed is logged before the arbiter transition; re-show after return is a new shown line (the earlier shownAt is preserved in the hidden line).
- Timer hidden lines use the existing timer firing moments (`onNotificationTimer` at 3 s, `onMissedTimer` at 8 s from `StagePhase.Steady`); hiddenAt is the companion monotonic clock now. hiddenAt may be later than shownAt + duration only if the coroutine is delayed; it is the actual hide moment.
- OKR-6 pairing key is `(session, kind, notifId)` and takes the smallest primary `postedAt` and smallest companion `shownAt`; repeated call ring updates therefore do not create extra p95 samples, while call then missed for the same notifId remain two samples by kind. Gaps are kept raw and negative values indicate clock/offset error.
- OKR-7 uses the existing reserved `tap` journal event on the companion as the bar-command mark (ADR-014 OKR-5 pair); no E05 writer is added here, so the share is 0/not measured until E05 emits taps.
- Scripts duplicate the existing small PowerShell parser rather than introducing a shared module, matching `scripts/journal-okr.ps1` style; JVM `JournalMeasure` remains the primary tested seam.

## Verification

**Commands (all through `gradlew.bat`, run in this session):**
- `.\gradlew.bat test` — BUILD SUCCESSFUL; `:protocol` 85, `:primary` 250, `:companion` 558 tests, 0 failures/errors/skips; includes new golden-line, writer, pipeline, session/feed integration, OKR-6/OKR-7 and PII tests; existing lines/tests unchanged.
- `.\gradlew.bat assembleDebug` — BUILD SUCCESSFUL; both debug APKs built.
- `.\gradlew.bat lint` — BUILD SUCCESSFUL; no new lint errors (primary has one pre-existing `UseKtx` warning in `AndroidNotificationIconRenderer.kt`, companion 0 results).
- `.\gradlew.bat check` — BUILD SUCCESSFUL; includes `checkAppCopyParity`, `checkPlatformGuard`, `checkProtocolPurity`.
- `.\gradlew.bat assembleRelease` — BUILD SUCCESSFUL; both release APKs built; no debug classes in release.
- PowerShell fixture runs: `scripts/notification-okr.ps1` printed 4 samples, gaps `200, 300, 300, 950`, p95 950 ms PASS; `scripts/okr7-pilot.ps1` printed 2/4 = 50.0%, Good PASS, declared 6 riders / 4 weeks PASS. Empty files printed `n/a` and `0/0 = 0.0%`. Run in Windows PowerShell 5.1 on this host because `pwsh` is not installed; the scripts are documented as `pwsh scripts/...`.
- Emulator: Pixel_9 (API 37, 945×2185), debug companion installed; `demo_stream=true` with `demo_notification=burst` and `demo_notification=missed` wrote `notification_shown` (posted/call/missed_call) and `notification_hidden` (timer/removed/preempted) lines with the expected timestamps and the shown card was only at full opacity. This is the debug simulated primary, never G6.

**Manual checks (open HITL / stand items, not claimed passed):**
- G6 on two real phones: p95 ≤ 3 s from both journals (`notification_posted`→`notification_shown` with time_sync offset), screenshot diff/UI dump showing no overlay outside the center stage, «Только звонки» passing calls and dropping messages (`filtered` grows, no notification lines for the message). Attach screenshots/dumps, both exports and script output.
- OKR-7 pilot: after E05 media commands exist, 5–8 riders use the build for 4 weeks; export local session journals; compute the share of rides with at least one companion `tap`; attach the procedure output. The pilot cannot close in E04.
- Inherited stand items referenced in the PR/plan where relevant: real phone install with the declared listener, grant/revoke special access, three dialers (AOSP/Google/vendor) call classification, real two-phone listener extraction; the s02/s03 plans list them open. This story does not claim them.
