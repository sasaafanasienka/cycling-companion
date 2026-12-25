---
title: 'Evidence: command journal, G7 and the OKR-7 pilot'
type: feature
ticket: '3'
created: '2026-12-18'
status: done
baseline_revision: '82c82e3db8f0d53d617c58016c74359b7dc14c24'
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
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#media-player
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
  - docs/journal-format-v1.md
  - docs/notification-evidence-g6-and-okr7.md
  - scripts/journal-okr.ps1
  - scripts/notification-okr.ps1
  - scripts/okr7-pilot.ps1
  - _bmad-output/initiative-velocompanion/tickets/epic-e04-notification-zone/tickets/story-e04-s04-evidence-journal-g6-and-okr7-pilot-plan.md
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - protocol/SCHEMA-v2.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E05-REQ-73..82; INV-3; OKR-5, OKR-7

**Problem:** Neither journal writes the command path, so OKR-5 has no `tap`/`applied` pair and no p95; the companion has no `tap` writer for the OKR-7 pilot, and there is no G7 procedure that a person can run on two phones.

**Approach:** Extend journal v1 additively in both apps with ride-scoped, metadata-only `tap` (companion, after the outbound queue accepts a `media_command`) and `applied` (primary, only after a command is really applied to the notification-bound controller and ACKed OK), both with `cmdId`. Add OKR-5 pairing/p95 arithmetic to both `JournalMeasure` copies and a tester script, update the journal contract, and add the G7 / OKR-5 procedure plus an addendum for the still-open four-week OKR-7 pilot. G7 and the pilot remain open HITL items.

## Boundaries & Constraints

**Always:** INV-3 (no audio across devices); `tap`/`applied` are ride-scoped and never carry `session=none`; only fixed metadata (`cmdId`, 0..255), never title/artist/player/package/notification text or free text; existing v1 lines, field order, golden lines, file ring, rotation and export stay byte-identical; the merge converts companion time with the session's lowest-RTT `time_sync` offset; G7 and the 4-week 5–8 rider pilot are not closed by JVM, emulator, fixture or script output.

**Never:** `:protocol`/`SCHEMA-v2.md`, versions/`VeloBuild.kt`/release, manifests/permissions, `androidx.media`/audio focus/audio stream/session list, s01/s02 behavior or plans, E01/E02/E04 story/epic/plan/evidence/`stand-checks.md`, E05 story/epic/`tickets.toml`, E06/E03; do not invent a missing `applied` or `tap`, mark a ticket done, merge the PR or touch main.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E05-REQ-73 | Companion tap | Open adopted `ride_session`; rider sends transport command; outbound queue accepts | Exactly one `tap` line with `cmdId`, same session, companion `mono` | Queue rejection, pending command block, no adopted session or after `ride_end`: no line; invalid `cmdId` skipped |
| E05-REQ-74 | Primary applied | Open primary session; bound notification-owned controller applies command and ACK is OK | Exactly one `applied` line with the same `cmdId`, primary `mono` | Unknown command, unbound/foreign controller, refused transport call, missing access or outside a ride: no line |
| E05-REQ-75 | Additive format | Existing v1 fixtures plus new events | Existing lines and golden literals unchanged; `tap`/`applied` append metric `cmdId` after the five fixed fields | Rotation/export/ring behavior unchanged; no version bump |
| E05-REQ-76 | OKR-5 arithmetic | Two exports, pairs `(session, cmdId)`, lowest-RTT `time_sync` offset | Nearest-rank p95 of `applied.mono - (tap.mono + offset)`; Passable ≤500, Good ≤300, Excellent ≤150 ms | Missing `tap`, missing `applied` or missing offset reported, never invented; wrong device / `session=none` ignored; empty sample not passable |
| E05-REQ-77..79 | G7 stand (HITL) | Two real phones, three popular players × four commands; `dumpsys audio`; dependency graph | Procedure records p95 ≤500 ms by journal, no companion audio-focus request, no `androidx.media`; stays open until a person runs it | JVM/emulator/script cannot close it |
| E05-REQ-80..82 | OKR-7 pilot (HITL) | 5–8 riders, 4 weeks, local journals; tester declares count/weeks | Share of rides with a primary `session_start` and at least one companion `tap`; procedure/script prints the arithmetic; pilot stays open | Fixtures prove arithmetic only; lines carry `cmdId` metadata only |

</frozen-after-approval>

## Story coverage

- Covers: `E05-REQ-73`, `E05-REQ-74`, `E05-REQ-75`, `E05-REQ-76`, `E05-REQ-77`, `E05-REQ-78`, `E05-REQ-79`, `E05-REQ-80`, `E05-REQ-81`, `E05-REQ-82`.
- Invariants: `INV-3`.
- OKRs: `OKR-5`, `OKR-7`.

## Code Map

- `primary/.../journal/JournalFormat.kt` + `companion/.../journal/JournalFormat.kt` — `TAP`/`APPLIED` enum entries already exist; add a fixed metadata token helper for the decimal `cmdId` range (0..255) and keep both copies mirrored.
- Both `.../journal/SessionJournal.kt` — guard the new ride-scoped events against `session=null` at the writer; ring, rotation, export and existing calls unchanged.
- `primary/.../journal/PrimaryJournal.kt` — `onMediaApplied(cmdId, monoMillis = clock.nowMillis())`: only with `currentSessionId`, valid `cmdId`, one `applied` line with `cmdId`, `mono` = apply moment; no session=none.
- `companion/.../journal/CompanionJournal.kt` — `onMediaTap(cmdId, monoMillis = clock.nowMillis())`: only with an adopted session, valid `cmdId`, one `tap` line with `cmdId`, `mono` = send moment; no session=none.
- `companion/.../ride/RideEventSink.kt` — additive `onMediaTap(cmdId, tappedAtMillis)` plus no-op `None`; measurement seam only.
- `companion/.../ride/CompanionRideFeed.kt` — forward `onMediaTap` to the attached journal; no media/notification behavior change.
- `companion/.../ride/RideSession.kt` — in `onMediaCommand`, after `sendMediaCommand` returns true, call `events.onMediaTap(commandId, clock.nowMillis())`; rejected enqueue, pending block and `mediaMetadata == null` still write nothing. Existing s01/s02 behavior untouched.
- `primary/.../media/PrimaryMediaBridge.kt` — additive `onApplied: (commandId: Int) -> Unit = {}`; invoke only inside the `applied` OK path, before the OK `ack`, never on unknown/unbound/refused/access-missing paths.
- `primary/.../app/PrimaryPairingGraph.kt` — wire `onApplied = { commandId -> rideJournal.onMediaApplied(commandId) }` into the lazily created bridge; no other graph behavior change.
- Both `.../journal/JournalMeasure.kt` — add `Okr5Result`, `okr5(merged)` and `JournalMeasurement.okr5`; pair by `(session, cmdId)` with earliest tap/applied, lowest-RTT offset, nearest-rank p95, missing lists and 500/300/150 bands; leave OKR-1/2/4/6/7 unchanged.
- `docs/journal-format-v1.md` — dedicated `tap`/`applied` rows, metric meanings, ride-scope and metadata-only rule, OKR-5 arithmetic in 3.1, OKR-7 note, tester export step.
- `docs/media-remote-evidence-g7-and-okr5.md` (new) — G7 and OKR-5 two-phone procedure, `dumpsys audio`, `:companion:dependencies`, evidence block, open OKR-7 reminder.
- `docs/notification-evidence-g6-and-okr7.md` — only an additive dated note that E05 now writes `tap` and that the pilot remains open; G6 history untouched.
- `scripts/okr5-journal.ps1` (new) — local-only parser of two exports, pairs/p95/bands, missing and offsets; style mirrors `notification-okr.ps1`.
- `scripts/okr7-pilot.ps1` — wording-only disclaimer that `tap` now may be written; arithmetic untouched.
- Tests: both `journal/JournalGoldenLineTest.kt` (new literals only); both `journal/JournalMeasureTest.kt` (OKR-5 pairs/offset/p95/bands/missing/privacy scope); primary `media/PrimaryMediaBridgeTest.kt` (callback only on OK apply); primary/companion new `journal/MediaJournalTest.kt` (session scope, validation, no PII); companion new `ride/MediaJournalRideTest.kt` (real feed→session→sink→journal, accepted tap, rejected/no-session/after-end, OKR-5 merge); update `ride/RideMeasurementTest.kt` sinks.
- Do not change: protocol, preferences, center-stage/strip behavior, `MediaCard`/`MediaStripBand`, notification pipeline, OKR scripts' existing arithmetic, version files, ticket tree.

## Tasks & Acceptance

**Execution:**
- [x] Both journal format writers and `SessionJournal` guards — `tap`/`applied` ride-scoped with fixed `cmdId` metadata — E05-REQ-73..75, 82.
- [x] `PrimaryJournal.onMediaApplied` + `PrimaryMediaBridge.onApplied` + graph wiring — one `applied` only on real OK apply in an open ride — E05-REQ-74.
- [x] `CompanionJournal.onMediaTap` + `RideEventSink`/feed/RideSession hook — one `tap` only after queue acceptance in an open adopted session — E05-REQ-73.
- [x] Both `JournalMeasure.okr5` — pair/p95/offset/missing/bands — E05-REQ-76.
- [x] Golden-line, writer, bridge, ride-journal and measure tests — JVM proof without changing existing literals — E05-REQ-73..76, 82.
- [x] `docs/journal-format-v1.md`, new G7/OKR-5 procedure, E04 doc additive note, `scripts/okr5-journal.ps1`, `okr7-pilot.ps1` disclaimer — evidence contract and tester tools — E05-REQ-77..82.
- [x] Run wrapper `test`, `assembleDebug`, `lint`, `check`, `assembleRelease`, `:companion:dependencies` grep; run script fixtures; record G7/OKR-7 as open HITL.

**Acceptance Criteria:**
- E05-REQ-73: WHEN the rider sends a transport command in an open ride and the queue accepts it, the companion shall write one `tap` line with that `cmdId`.
- E05-REQ-74: WHEN the primary applies a media command to the bound controller in an open ride, it shall write one `applied` line with the same `cmdId`.
- E05-REQ-75: The new events shall extend v1 additively and leave existing lines, order, golden literals, ring and export unchanged.
- E05-REQ-76: The OKR-5 measurement shall compute nearest-rank p95 from companion `tap` to primary `applied` by `cmdId` with the session's lowest-RTT `time_sync` offset and report missing data.
- E05-REQ-77..79: The G7 procedure shall specify three players × four commands at p95 ≤500 ms, `dumpsys audio` with no companion audio focus and no `androidx.media` dependency; the story does not claim it passed.
- E05-REQ-80..81: The pilot procedure/script shall count only 4-week rider journals (5–8 riders) and not close from fixtures.
- E05-REQ-82: `tap`/`applied` lines shall contain `cmdId` and v1 metadata only, no title, artist, player or free text.

## Implementation Notes

- 2026-12-18 — Headless delegated build at depth 1: no human checkpoint and no reviewer subagent available; the plan is approved by the delegation prompt and the review is a self-review pass (`lenses_ran: []`). Branch `feat/e05-s03-command-journal-g7-and-okr7-pilot`, baseline `82c82e3db8f0d53d617c58016c74359b7dc14c24`.
- Decisions recorded from requirement/contract reconciliation: (1) `tap`/`applied` carry only `cmdId` (the protocol `commandId` byte, `0..255`); no separate command code was added because the story requires `cmdId` and the pair is measured by it. (2) OKR-5 pairs on `(session, cmdId)` and uses the earliest `tap` and earliest `applied` of that key, mirroring OKR-6's earliest posted/shown rule; a repeated key or companion cold start does not multiply samples. (3) A tap with no applied, an applied with no tap and a complete pair in a session without a `time_sync` offset are reported as missing; wrong-device and `session=none` lines are ignored; an empty sample is not passable. (4) The journal writers reject a `session=null` line for both events and `SessionJournal` repeats that guard; existing events/ring/export do not change. (5) The primary journal seam is additive `onApplied` in the bridge, invoked in its single successful-apply branch before the OK `ack`; it is wrapped so a journal failure cannot prevent the ack. (6) The companion `tap` is recorded after `sendMediaCommand` returns true, i.e. only after the outbound queue accepted the frame; rejected/blocked/no-metadata/no-session/after-end paths write nothing.
- Implementation summary: both `JournalFormat.kt` gained `MediaJournalTokens` (`validCmdId`, 0..255); both `SessionJournal.kt` gained the ride-scope guard; `PrimaryJournal.onMediaApplied` and `CompanionJournal.onMediaTap` write `applied`/`tap` with `cmdId` only; `PrimaryMediaBridge` gained the `onApplied` callback and `PrimaryPairingGraph` wires it to `rideJournal`; `RideEventSink` gained `onMediaTap`, `CompanionRideFeed` forwards it, and `RideSession.onMediaCommand` calls it on an accepted send. Both `JournalMeasure.kt` copies gained `Okr5Result`, `okr5(merged)` and `JournalMeasurement.okr5` (500/300/150 ms bands, missing lists). `docs/journal-format-v1.md` got dedicated event rows, metadata/ride-scope text, OKR-5 arithmetic, the OKR-7 update and the tester export step; new `docs/media-remote-evidence-g7-and-okr5.md` carries the G7/OKR-5 two-phone procedure and open OKR-7 reminder; `docs/notification-evidence-g6-and-okr7.md` got only a dated addendum and a script-list bullet. New `scripts/okr5-journal.ps1`; `scripts/okr7-pilot.ps1` wording only.
- Tests added/updated: both `JournalGoldenLineTest` (new `tap`/`applied` literals, existing literals untouched); both `JournalMeasureTest` (OKR-5 pair/offset/p95/missing/bands/device scope); both new `journal/MediaJournalTest.kt` (writer session scope, `cmdId` validation, `SessionJournal` guard, no PII); new `companion/.../ride/MediaJournalRideTest.kt` (real feed→session→sink→journal: accepted tap, rejected/blocked/no-metadata/no-session/after-end, OKR-5 merge); `PrimaryMediaBridgeTest` (callback on all four OK applies and not on unbound/foreign/unknown/refused/no-access); `RideMeasurementTest` sink stubs.
- Verification results (final tree): `.\gradlew.bat test` — BUILD SUCCESSFUL; `:protocol` 85, `:primary` 295, `:companion` 653 tests, 0 failures/errors/skips. `.\gradlew.bat assembleDebug`, `.\gradlew.bat lint`, `.\gradlew.bat check`, `.\gradlew.bat assembleRelease` — BUILD SUCCESSFUL; `:primary` lint has the one pre-existing `UseKtx` warning in `AndroidNotificationIconRenderer.kt` (E04 s02 code), `:companion` lint has 0 results; no new lint error. `.\gradlew.bat :companion:dependencies` — 0 `androidx.media` matches in 6710 output lines.
- Script fixture run (Windows PowerShell 5.1 because `pwsh` is not installed on this host; the documented `pwsh` command was invoked with `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/...`): synthetic exports with sessions `1111…/2222…/3333…`, six complete pairs, one missing tap, one missing applied, one session without offset, wrong-device and `session=none` lines and one malformed line. `okr5-journal.ps1` printed `Merged lines: 29 (malformed: 1, link-level session=none: 3)`, `OKR-5 command pairs (session+cmdId): 6`, gaps `100, 120, 180, 250, 400, 400`, `p95 400 ms (Passable <= 500 ms): PASS; band: Passable (<= 500 ms)`, `Good <= 300 ms: FAIL; Excellent <= 150 ms: FAIL`, offsets `1111…: offset=50 rtt=20; 2222…: offset=-100 rtt=10`, missing `1111…:7` tap, `1111…:6` applied, missing offset session `3333…`. Empty files printed `n/a`/no pairs and no errors. `okr7-pilot.ps1` on the same fixture printed 3 rides, 3 with companion `tap`, `3/3 = 100.0%`, declared 6 riders / 4 weeks PASS (arithmetic unchanged).
- Emulator evidence (debug simulated primary only; **not** G7 or OKR-7): Pixel_9 AVD, API 37, 945×2185, companion debug 0.6.1/18; launched `RideActivity` with `demo_stream=true`, `demo_media=card`, waited for the card to collapse, tapped `media-strip-play-pause` at `[745,1404][871,1530]`; the real `CompanionRideFeed`→`RideSession`→`RideEventSink`→`CompanionJournal` path wrote `wall=2026-12-18T09:17:04.708Z|mono=731895|device=companion|session=f91424229b0c43d3|event=tap|cmdId=1`. Saved in `screenshots/e05-s03-emulator-tap.txt`. The emulated primary has no real player and no primary journal, so no `applied` line and no G7 claim.
- Deviations/open: no product-code deviation found. G7 (three players × four commands, p95 ≤ 500 ms by journal, `dumpsys audio` without companion audio focus, dependency graph without `androidx.media`) and the OKR-7 pilot (5–8 riders × 4 weeks from local journals) remain **open HITL items**; no physical phones were attached at the run (`adb devices` showed only the emulator started for this evidence). F-4 remains open for the G7 stand. No ticket marked, no main push, no PR merge.

## Plan Change Log

## Review Triage Log

Self-review pass (no reviewer subagents available at this delegation depth — `lenses_ran: []`; read the complete diff, including new files, and ran the plan's verification commands). No intent_gap or bad_plan loopback was needed. Verdict counts: high 0, medium 0, low 1, false 0, maybe-false 0.

| Finding | Verdict | Route | Evidence / action |
| --- | --- | --- | --- |
| Matrix audit: the bridge's foreign-package controller path was covered for binding rejection but had no explicit assertion that the new `onApplied` seam stays silent there | low | patch | Added the foreign-controller path to `PrimaryMediaBridgeTest` (still no applied callback, no transport call); `:primary:test` rerun green. |
| Self-review found no further defect in the changed paths after the full diff, tests, lint, check, release build, dependency scan, script fixtures and emulator tap run | — | — | `:protocol` 85 / `:primary` 295 / `:companion` 653 tests green; no new lint warning; G7 and OKR-7 recorded open. |

## Design Notes

- Pair `(session, cmdId)` is the OKR-5 key. Within a key the earliest companion `tap` and earliest primary `applied` form one sample, mirroring OKR-6's earliest posted/shown rule, so duplicate/replayed lines and a companion cold start cannot multiply samples; a key with only one side is reported as missing, a complete pair without a session offset is reported as missing offset. Gaps stay raw; a negative gap signals a clock/offset problem.
- `tap` is recorded after `sendMediaCommand` returns true, which is the same acceptance decision that sets the pending state; a rejected queue entry or blocked second tap is never journaled. `applied` is recorded inside the bridge's single successful-apply branch before its OK ack, so unknown, unbound, refused and access-missing commands cannot produce it.
- Both journals reject a `session=null` line for the new events, and `SessionJournal` repeats that guard as the last line of defence. Existing event rows are not touched.
- OKR-5 arithmetic lives in both `JournalMeasure` copies and in the local PowerShell script; the script duplicates the small parser by the established style instead of adding a shared module.

## Verification

**Commands:**
- `.\gradlew.bat test` — all modules green; report protocol/primary/companion counts.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat lint`, `.\gradlew.bat check`, `.\gradlew.bat assembleRelease` — BUILD SUCCESSFUL; no new lint failure.
- `.\gradlew.bat :companion:dependencies` — no `androidx.media` entry.
- Windows PowerShell fixture run of `scripts/okr5-journal.ps1` (pwsh absent on this host, so invoke with `powershell`) — print pairs/p95/bands/missing; `scripts/okr7-pilot.ps1` fixture unchanged arithmetic; attach output.

**Results (2026-12-18):**
- `test`: `:protocol` 85, `:primary` 295, `:companion` 653 tests, 0 failures/errors/skips.
- `assembleDebug`, `lint`, `check`, `assembleRelease`: BUILD SUCCESSFUL; primary has one pre-existing `UseKtx` warning (`AndroidNotificationIconRenderer.kt`), companion 0 lint results.
- `:companion:dependencies`: 0 `androidx.media` matches (6710 lines).
- Script fixture: 6 pairs, gaps `100, 120, 180, 250, 400, 400`, p95 400 ms Passable PASS, missing tap/applied/offset reported; empty `n/a`; OKR-7 fixture still 3/3 = 100.0%, declared 6 riders/4 weeks PASS.
- Emulator (debug simulated primary): companion `tap|cmdId=1` written on `media-strip-play-pause`; saved in `screenshots/e05-s03-emulator-tap.txt`; not G7/OKR-7.

**2026-12-18 — real-phone check (debug builds from main):**
- Both phones had release 0.6.1 (versionCode 18, Obtainium) installed; its APK contains no E05 classes (`PrimaryMediaBridge`/`MediaCard`/`onMediaTap` absent in the installed dex), so Yandex Music and Spotify could not work. This was not about mail or messages.
- Current main debug builds (`primary-debug.apk`, `companion-debug.apk`, version 0.6.1/18, with E05) were installed on both phones; special access was re-granted after `adb install -r` (MIUI detaches the listener) and Bluetooth was restarted; the link came up with a live ride/session.
- On the companion the media card/strip appeared: Yandex Music showed the card with player, track, artist and transport buttons; pause and play applied. Spotify took over the card and its commands applied, with the track changing. The journals contain `tap`/`applied` pairs.
- Real `scripts/okr5-journal.ps1` run over the exported journals: 12 pairs, p95 = 79 ms (Excellent ≤150 ms, Passable ≤500 ms); preliminary sample, not G7.
- Companion `dumpsys audio` contains no `com.velocompanion.companion` audio focus; `:companion:dependencies` has no `androidx.media`.
- The first run after reinstall hit the known E01/E04 stand observation (primary→companion GATT frames froze after a few minutes live; Bluetooth reset/reconnect restored the link); this is not a new E05 code finding.
- G7 remains open: only Yandex Music and Spotify were checked functionally; no third popular player and no formal three players × four commands run.

**Manual checks (open HITL, not claimed passed):**
- G7 on two real phones: three players × four commands, journal p95 ≤500 ms, `dumpsys audio` no companion audio focus, `:companion:dependencies` without `androidx.media`. Still open after the 2026-12-18 check: two players functional only, third player and formal 3×4 run absent.
- OKR-7: 5–8 riders × 4 weeks of local journals; owner decision 2026-12-18 postponed the pilot until at least spring 2027. It remains open, not closed and not passed.
- Decision 2026-12-25 — владелец закрыл E05/s03 с принятием открытых HITL как зафиксированных: G7/F-4 формально не выполнен (функционально проверены 2 плеера; 12 пар OKR-5, p95 79 мс), пилот OKR-7 отложен минимум до весны 2027; код журнала/скрипты уже в релизе 0.7.1.
