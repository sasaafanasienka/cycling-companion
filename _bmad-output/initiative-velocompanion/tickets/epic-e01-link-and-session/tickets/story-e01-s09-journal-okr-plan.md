---
title: 'Session journals and the OKR-1 and OKR-4 measurement'
type: feature
ticket: '9'
created: '2026-12-16'
status: built
baseline_revision: '150d74f11f7398c00f12b5fb34b02daf91eb4b80'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-90, E01-REQ-91, E01-REQ-92, E01-REQ-93, E01-REQ-94, E01-REQ-95, E01-REQ-96, E01-REQ-97, E01-REQ-102, E01-REQ-103, E01-REQ-104, E01-REQ-109, OKR-1, OKR-4, INV-7, INV-6, E01-INV-5

**Problem:** Neither phone writes a session journal, so there is no local record of session start, first frame, manual reconnects or drop counters, and neither OKR band can be measured from a 20-ride stand sample.

**Approach:** Add one `docs/journal-format-v1.md` for both apps, a tested format/ring/export/counter writer and session lifecycle on each app over the `ride_session` id and `time_sync` offset, plus pure merge/measurement support and JVM tests; the physical-phone 20-ride sample remains an open hitl procedure.

## Boundaries & Constraints

**Always:** INV-7 — no telemetry/analytics/crash reporting; INV-6 — files stay local and leave only through the tester's manual share action; E01-INV-5 — no journal format, writer or I/O in `:protocol`. `session` is the 16-lowercase-hex form of the `ride_session` 64-bit id; `session=none` only for link-level lines outside a ride; the companion never invents an id and writes no ride-scoped lines for a v2.0 primary; telemetry before `ride_session` is displayed but not journaled; `first_frame` is at most once per session per companion process; same `ride_session` is a no-op and a different id closes the old session (`ride_end`) and opens the new; `ride_control(end)` writes `ride_end` on both sides with the same session; `session_start` once on the primary per new session; one `reconnect` per manual reconnect in a ride; primary records `unknown_type`, `bad_version`, `oversize`, `fragment_timeout`; three-file 2 MB ring; every line metadata only; builds only through `gradlew.bat`.

**Never:** no protocol/frame/pairing-record changes, no journal code or format in `:protocol`, no new dependencies or version/version-literal changes, no E02 features beyond the tester export action, no upload/network destination or analytics, no PIN/key/`proof`/tag/notification text/contact names/coordinates in any line, no edits to the ticket file and no `tickets.py pull` or `mark`, no faked stand sample; do not redo story 1.14.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-90, E01-REQ-91, E01-REQ-95, E01-REQ-102 | recorded session | events on both phones, injected bad frame | one `wall\|mono\|device\|session\|event\|k=v` line per event; ring 3×2 MB; drop counter lines appear | I/O failure never crashes the ride |
| E01-REQ-92 | export tap | tested taps export | app shares its own journal via `ACTION_SEND`/FileProvider, no upload target | system screen unavailable leaves state |
| E01-REQ-93, E01-REQ-94, E01-REQ-103, E01-REQ-104 | cold start + manual reconnect in one ride | primary and companion | `session_start` on primary, `first_frame` on companion, one `reconnect` for the manual action, same `session` in both files | no duplicate marks |
| E01-REQ-103, E01-REQ-109 | reconnect + companion cold start mid-ride | same primary session | same 16-hex session; one `session_start`; at most one `first_frame` per session per process; reconnect same session | no new id derived |
| E01-REQ-103, E01-REQ-109 | cold-started primary mid-ride | new session id announced | companion writes `ride_end` old session and opens new one | no local derivation |
| E01-REQ-103, E01-REQ-109 | v2.0 primary, no `ride_session` | telemetry streams | companion displays/streams, writes no ride-scoped lines, invents no id | telemetry before id not journaled |
| E01-REQ-109 | duplicate `ride_session`, then different id | session open | same id no-op; different id `ride_end` + new open | no extra `first_frame` |
| link-level | line outside a ride | e.g. bond/identity/link state | `session=none`, excluded from ride merge | — |
| E01-REQ-96 (OKR-1) | 20 rides | stand sample (open hitl) | ≥80% rides without a `reconnect`; arithmetic reported | sample not faked |
| E01-REQ-97 (OKR-4) | 20 cold starts | stand sample (open hitl) | p95 `(first_frame.mono+offset)-session_start.mono` ≤4 s, offset from lowest-rtt `time_sync` | sample not faked |
| PII | notification + pair handshake | sentinel text/coords/ids | no sentinel appears in either file; line keys restricted | test scan fails on leak |
| extra | ring past three files | long session writes | newest three files exported oldest→newest, readable and ordered | no silent loss of current ride |

</frozen-after-approval>

## Code Map

- `docs/journal-format-v1.md` — new single spec: line grammar, event/metric vocabulary, hex session, 3×2 MB ring file naming, merge/OKR arithmetic, PII rules, tester procedure.
- `*/.../journal/JournalFormat.kt` (new, both apps) — pure line renderer/parser; canonical golden line `wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=8f14e45fceea167a|event=first_frame|sinceStart=1840|rtt=42`.
- `*/.../journal/SessionJournal.kt` (new, both apps) — ring append/rotation, `exportText()`, drop recording; uses platform `MonotonicClock` + new `WallClock`.
- `*/.../journal/PrimaryJournal.kt`, `CompanionJournal.kt` (new) — session lifecycle: primary `session_start`/`ride_end`/`reconnect`/counters/link state; companion adopt id, `first_frame` once/session/process, `time_sync`, close/switch, no id → no ride lines.
- `*/.../journal/JournalMeasure.kt` (new, both apps) — pure parse/merge by session, time_sync offset (lowest rtt), OKR-1 share and OKR-4 p95.
- `*/.../journal/JournalExport.kt` (new, both apps) — consolidated cache file + FileProvider `ACTION_SEND` chooser; manifest provider + `res/xml/journal_file_paths.xml`; strings for export action.
- `primary/.../session/RideSessionController.kt` — add default session-start/end callbacks called once with id and moment; keep id/announce order unchanged.
- `primary/.../app/PrimaryPairingGraph.kt` — own `PrimaryJournal`; wire callbacks, manual `connect`/`retry` reconnect, link state, drop observer, export method.
- `primary/.../link/BlePrimaryTransport.kt`, companion `link/BleCompanionTransport.kt` — pass shared `DecodeCounters` to `BulkReassembler`, call optional drop observer on counter deltas.
- `companion/.../ride/CompanionRideFeed.kt` — optional attached `CompanionJournal`; journal only accepted telemetry, `ride_session` transitions, `ride_control(end/start)`.
- `companion/.../pairing/PairingClient.kt` — optional `time_sync` sample callback; `CompanionPairingGraph.kt` attaches journal, link state, time_sync and export.
- `*/.../platform/PlatformContract.kt` (both, identical) + `AndroidPlatform.kt` — add `WallClock`/`SystemWallClock`.
- `*/src/test/.../journal/*` — golden-line byte-identical test in both modules, ring/rotation/export order, counter lines, lifecycle/loopback, measurement/merge arithmetic, PII scan; `scripts/journal-okr.ps1` + spec for the tester's manual two-file measurement.

## Tasks & Acceptance

**Execution:**
- [x] `docs/journal-format-v1.md` — write the single format/merge/OKR/PII spec — source of truth for both golden tests.
- [x] `*/.../platform/PlatformContract.kt` + `AndroidPlatform.kt` — add injectable `WallClock` in both (keep copies byte-identical) — deterministic time in tests.
- [x] `*/.../journal/JournalFormat.kt` + `SessionJournal.kt` + `JournalExport.kt` + manifest/xml/strings — format, ring, export — E01-REQ-90/91/92/102.
- [x] `*/.../journal/PrimaryJournal.kt` and `CompanionJournal.kt` — lifecycle, marks, counters — E01-REQ-93/94/95/103/104/109.
- [x] `primary/.../RideSessionController.kt`, `PrimaryPairingGraph.kt`, transports; companion feed, `PairingClient.kt`, `CompanionPairingGraph.kt` — wire journals without changing protocol/session ordering.
- [x] `*/.../journal/JournalMeasure.kt` + `scripts/journal-okr.ps1` — merge/offset/bands and tester procedure.
- [x] JVM tests in both modules: byte-identical golden line, rotation/ordering, counters, loopback session lifecycle, v2.0/no-invent, duplicate/switch, PII scan, measurement — cover every matrix row not requiring phones.
- [x] Run `gradlew.bat test check lint assembleDebug assembleRelease` plus clean worktree check; commit plan + change on `feat/e01-s09-journal-okr`, push, open PR against `main` (no merge/release/version bump); record stand/OKR stand sample as open with procedure.

**Acceptance Criteria:**
- E01-REQ-90/91/102: WHEN either app records an event, it writes one `wall|mono|device|session|event|k=v` line into a three-file 2 MB ring.
- E01-REQ-92: WHEN the tester exports, the app shares its own journal file through a local share intent with no upload destination.
- E01-REQ-93/94/104: WHEN a ride starts and a manual reconnect occurs, primary writes one `session_start` and one `reconnect`; companion writes `first_frame` on the first telemetry of that session.
- E01-REQ-95: WHEN a bad frame triggers a drop, the matching `unknown_type`/`bad_version`/`oversize`/`fragment_timeout` line is written.
- E01-REQ-103/109: every ride line carries the adopted 16-hex `session`; both files merge by it; no id is invented or derived; v2.0 companion writes no ride lines; repeated id is a no-op and a different id closes old with `ride_end` then opens new.
- E01-REQ-96/97: pure measurement computes share without reconnect and p95 gap via time_sync offset with documented arithmetic; stand bands remain open hitl.
- INV-6/INV-7/E01-INV-5: local only, no telemetry/upload, no journal in `:protocol`, no PII in any line.

## Implementation Notes

- 2026-12-16 — headless end-to-end build on `feat/e01-s09-journal-okr` from `150d74f11f7398c00f12b5fb34b02daf91eb4b80`; the ticket `hitl: true` stand items stay open and no sample was fabricated.
- 2026-12-16 — both apps have the same `journal` package (mirrored by hand, package-only differences): `JournalFormat` (fixed order `wall|mono|device|session|event|k=v`, 16-hex session), `SessionJournal` (generation-named `journal-v1-NNNNNN.log` ring, three files, 2 MiB cap, oldest→newest export), `JournalExport` (cache file + FileProvider `ACTION_SEND`, manifest provider, no network permission), `DecodeDropWatcher` and `JournalMeasure`. `docs/journal-format-v1.md` is the single spec; `JournalGoldenLineTest` asserts the identical golden literal in both modules.
- 2026-12-16 — primary: `RideSessionController` gained default session-start/end callbacks called once with the generated id and its moment; `PrimaryPairingGraph` owns `PrimaryJournal`, writes `session_start`/`ride_end`, one `reconnect` for each rider-initiated primary Connect/Retry in an open ride (automatic restores write none), link-state lines, and drop lines from both transports via the shared `DecodeCounters`/`BulkReassembler`. Companion: `CompanionRideFeed` attaches `CompanionJournal`; it adopts only `ride_session`, writes `first_frame` once per session per process only for accepted telemetry, closes with `ride_end` on `ride_control(end)` or a different id, and writes `time_sync` from `PairingClient`'s completed samples. v2.0 primary leaves no ride lines and invents no id.
- 2026-12-16 — measured bands on synthetic fixtures only: OKR-1 share and OKR-4 nearest-rank p95 recomputed with the lowest-rtt `time_sync` offset; `scripts/journal-okr.ps1` produced the same arithmetic on a 20-ride temporary fixture (16/20=80.0%, p95=2900 ms at 4 s bar) and was not saved as a stand record.
- 2026-12-16 — verification so far: `.\gradlew.bat test`, `check`, `lint`, `assembleDebug`, `assembleRelease` = BUILD SUCCESSFUL; new tests in both modules pass; `:protocol` untouched. Final clean-worktree build and PR steps are recorded below.
- 2026-12-16 — final verification after the review patch: `.\gradlew.bat test check lint assembleDebug assembleRelease` = BUILD SUCCESSFUL (204 tasks). Clean detached worktree at baseline `150d74f` with the 48 changed/untracked source files copied in and `local.properties` copied only for the build: `.\gradlew.bat test assembleDebug assembleRelease` = BUILD SUCCESSFUL (188 tasks); worktree removed afterwards. `pwsh`/Windows PowerShell 5.1 run of `scripts/journal-okr.ps1` on a temporary 20-ride fixture gave 16/20 = 80.0% OKR-1 and p95 2900 ms OKR-4 (fixture only, not saved).
- 2026-12-16 — emulator evidence (Pixel_9 API 37, debug APKs): both apps launched; diagnostics expanded and the new «Поделиться журналом» action opened the system share chooser with a single content URI (`content://com.velocompanion.primary.journalfiles/journal_export/velocompanion-journal-v1-primary-<UTC>.txt` and the companion equivalent), and `run-as` showed the app-private cache export file. The test journals were empty because the emulator has no BLE peer; two-phone KPI collection remains open.
- 2026-12-16 — open hitl items: the two-phone stand sample of 20 rides and 20 cold starts, export of both journal files per ride, merge by `session` and the actual OKR-1/OKR-4 bands (procedure in `docs/journal-format-v1.md` §4); no stand record was fabricated. Also unverified on two phones: real BLE drop-counter injection on hardware and the full reconnect/cold-start flows.

## Plan Change Log

## Review Triage Log

- 2026-12-16 — independent quick-review lens was not launched: subagents are unavailable at this delegation depth (`lenses_ran: []`). A standalone quick prompt with the plan, context files, `AGENTS.md` and the full diff inlined was written beside this plan as `story-e01-s09-journal-okr-plan.quick.md` for a fresh session; self-review (quick lens applied by inspection) is recorded below.
  - `medium` → patch: companion `time_sync` could complete before `ride_session` and be tagged `session=none`, leaving a short cold-start ride with no session-scoped offset for OKR-4. Patched `CompanionJournal.onRideSession` to carry the latest completed `offset`/`rtt` under the newly adopted session, updated the spec and `CompanionJournalTest`, reran tests and full verification.
  - `low` → patch: the companion golden-line test file comment differed from the primary mirror though the expected literal already matched byte-for-byte. Recopied the exact mirror with only the package changed.
  - `false` → not changed: automatic link restores might be counted as manual reconnects and fail OKR-1. Verified `PrimaryPairingGraph` calls `rideJournal.onManualReconnect` only from the rider's UI `connect()`/`retry()` paths while a primary-open session exists; `maybeOpenLink` and the auto-connect scheduler do not call it. Loopback test covers one reconnect event for the manual action.
  - `false` → not changed: a v2.0 primary might cause companion ride lines with an invented id. Verified `CompanionRideFeed` invokes `CompanionJournal` only on accepted `ride_session`/telemetry/end paths and `CompanionJournal` has a null session without an adopted id; `CompanionJournalTest` covers the v2.0 no-lines case.
  - `false` → not changed: a link-level `session=none` line might enter the ride merge. Verified `JournalMeasure.merge` keeps non-null sessions only in `sessions` and routes `session=none` to `linkLines`; `JournalMeasureTest` covers it.

## Design Notes

- The line is key=value fields in fixed order (`wall`, `mono`, `device`, `session`, `event`, then event metrics in declared order), the `ts|event|key=value` requirement resolved by the story Note. `session` is `id.toString(16).padStart(16,'0')`; rings are generation-named `journal-v1-NNNNNN.log`, at most three newest, 2 MiB each, export concatenates oldest→newest.
- Manual `reconnect` is written by primary when the rider triggers primary's Connect/Retry while a ride session is open; automatic link restores do not produce it.
- OKR-4 gap = `(earliest_first_frame.mono + offset) - session_start.mono`, where `offset` is from the session's `time_sync` line with smallest `rtt`; p95 is nearest-rank. This arithmetic matches ADR-015 and is used by both the Kotlin measurement and the tester script.

## Verification

**Commands:**
- `.\gradlew.bat :primary:test :companion:test :protocol:test` — expected: new journal tests green, protocol untouched.
- `.\gradlew.bat test check lint assembleDebug assembleRelease` — expected: BUILD SUCCESSFUL, purity/parity/platform guards green.
- `git diff --check` and `git status --short` — clean tracked diff, no secrets/artifacts.
- Clean detached worktree build (`.\gradlew.bat test assembleDebug assembleRelease`) — expected success with `local.properties` copied only for the build and removed after.
- `pwsh scripts/journal-okr.ps1` on synthetic fixture — arithmetic matches `JournalMeasure` tests (not a stand sample).

**Manual checks (hitl, open):**
- Two-phone stand: 20 rides + 20 cold starts, export both journals per ride, merge by session, record OKR-1 ≥80% and OKR-4 p95 ≤4 s; no stand sample has been fabricated on the JVM.
