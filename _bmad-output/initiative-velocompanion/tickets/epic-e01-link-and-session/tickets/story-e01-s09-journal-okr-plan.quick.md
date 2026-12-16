# Quick review lens — e01-s09-journal-okr

Standalone prompt for a fresh session (different LLM if possible). The independent
quick lens could not run in the build session because subagents were unavailable at
that delegation depth; this file preserves it for review by the orchestrator.

---

Read the plan below — the plan holding the acceptance criteria and intent — and the files its frontmatter `context:` lists (all inlined below), then the repository agent instructions `AGENTS.md` (inlined below). Then read the unified diff of the change under review (inlined below).

Report unmet requirements, invariants, OKR measurement checks, or legacy acceptance criteria (citing traced IDs when present), broken rules, and bugs. Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list of findings only — no severity, priority, or ranking.

Review by inspection only. Do not modify code, run builds or tests, or invoke quality gates. Do not invoke any skill, and do not spawn subagents of your own — you are the reviewer. Return your findings as text in your final message; do not route them through any findings-reporting tool the host may offer.

=== PLAN: _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s09-journal-okr-plan.md ===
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


=== FILE: AGENTS.md ===
<!-- bmad:context -->
<!-- Verified 2026-12-09 against d9a6a76. Managed by bmad-project-context; edits inside this block are replaced on refresh. Keep anything you want preserved outside the markers. -->

## cycling-companion

Velocompanion: an Android companion app that turns an old phone on the handlebars into a bike computer and remote display for the rider's main phone. Kotlin + Jetpack Compose, two apps in one Gradle build, BLE between them. Planning artifacts live in `_bmad-output/`; BMAD agents read `.agents/skills/` and `_bmad/config.toml`.

## Policy

- Never push to `main` and never force-push it — work on a branch and open a PR. Branch protection cannot be enabled on this plan, so this is on you.
- No telemetry, analytics, or crash reporting: rides, notifications, and settings stay on the device.
- Never commit `debug.keystore`, `local.properties`, `*.jks`, or signing keys.

## Where things are

- Planning artifacts and tickets: `_bmad-output/` — read the initiative or ticket file before starting work.
- Product concept: `docs/product-concept.md`.
- No source tree yet: the first story scaffolds `:primary` (main phone — GPS, internet, notifications, media sessions, BLE server, track recording), `:companion` (handlebar screen, map, notification zone, media remote, BLE client), and `:protocol` (shared BLE frame schema).

## Running and verifying

- No Gradle wrapper exists yet, and neither `java` nor `gradle` is on PATH here: the first story adds `gradlew`/`gradlew.bat` (Kotlin DSL) and every later build goes through the wrapper, never a bare `gradle`.
- TODO until the wrapper lands: `gradlew.bat assembleDebug` to build, `gradlew.bat test`, `gradlew.bat lint`; nothing ships to `companion` without running it on a physical device over `adb`.

## Conventions that differ from defaults

- Name the devices `primary` (in the pocket) and `companion` (on the bars) — not main/child, master/slave.
- BLE is the only link: no cloud relay, WebSocket, or Wi-Fi IPC. Every frame goes through `:protocol` with a schema version, never ad-hoc bytes on a characteristic.
- Audio never crosses devices: `companion` sends transport commands and receives track metadata only; playback and headphones stay on `primary`.
- `companion` shows notifications in its dedicated zone only — never as dialogs or overlays over ride data.
- Runtime permissions (BLE scan/advertise, `NotificationListenerService`, notifications) come through onboarding; every feature degrades to an explicit state when denied instead of blocking the ride screen.
- `minSdk` 26 for `companion`, 29 for `primary`; newer APIs need a guarded path.

<!-- /bmad:context -->

## Corrections verified against the architecture spine

Kept outside the managed block so a context refresh does not silently drop them. Sources: `_bmad-output/arch-velocompanion/` (ADR-010, ADR-012, ADR-013) and the PRD decisions of 2026-12-09.

- `NotificationListenerService` is **special access, not a runtime permission**. There is no `requestPermissions` for it: send the rider to `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` and re-check the enabled listener list on resume. Everything else in the permissions list (BLE scan/advertise, notifications) is a real runtime permission.
- **No `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.** It is a restricted permission; the app opens `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` instead and explains why, without declaring it in the manifest.
- **Tethering is owned by the OS and the rider.** Never call `BluetoothPan`, `TetheringManager`, or raise a hotspot from the app; detect a `TRANSPORT_BLUETOOTH` network and guide the rider to the system setting. `BluetoothProfile.PAN` is not in the public SDK.
- **Map tiles never enter `:protocol`.** `companion` fetches them over its own HTTP with a keyed style URL from `local.properties`; the protocol module carries no tile or network payload.
- **Notifications are not banned from overlapping the map — they are banned from being anywhere else.** The rider screen has one center-stage slot with a priority order (call → notification → media → metrics); a card may overlap the 30% map band by at most 27% of its height and never covers the position puck or the attribution. The old wording "never as overlays over ride data" meant "no dialogs, no toasts, no second place to show things", not "keep the map untouched" (decision 2026-12-11, PRD INV-4/INV-18/INV-19, `_bmad-output/initiative-velocompanion/ux-system-companion-screen/`).
- **One thing at a time in the center.** Notification and media card never appear together; the loser is not shown partially, and the player collapses to a strip after 8 s but never disappears on pause — only an ended session or a removed media notification hides it.
- **The notification filter is set on `primary` only.** `companion` displays the current filter read-only; there is no settings frame in protocol v1 and none gets added silently.
- **Releases go to GitHub Releases and nowhere else** (decision OQ-15, 2026-12-14): a release means everything merged into `main`, `versionCode` and the version bumped in `build-logic/.../VeloBuild.kt`, tag `vX.Y.Z`, both APKs attached, release marked latest. Obtainium is the only delivery channel; riders are never told to build it themselves. Use `scripts/release.ps1 X.Y.Z` — it does all four steps and refuses a dirty tree, a wrong branch, or an existing tag.


=== FILE: _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md ===
---
tracker_id: ""
type: epic
title: "Link and session"
parent: "initiative-velocompanion"
covers: ["E01", "CAP-1", "CAP-2", "INIT-01", "R37", "R38", "R39", "R40", "R41", "R42", "R43", "R44", "R45", "R46", "R47", "R48", "R49", "R50", "R51", "R52"]
okrs: ["OKR-1", "OKR-4"]
invariants: ["INV-1", "INV-2", "INV-5", "INV-6", "INV-7", "INV-11", "INV-12", "INV-13", "INV-20", "E01-INV-1", "E01-INV-2", "E01-INV-3", "E01-INV-4", "E01-INV-5"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md"]
after: []
refined: true
risk: high
---

<!-- Refined epic: Description, Outcome, OKRs, Invariants, 109 EARS Requirements (107 из контракта + 108..109 ADR-015), Story Coverage Matrix на одиннадцать историй, Done when, Boundaries, References, Notes. Полная проза — в prd-epic companion. -->

# E01 — Link and session

## Description

Первый эпик инициативы: он кладёт Gradle-wrapper, три модуля (`:primary`, `:companion`, `:protocol`) и схему кадров v1, сопряжение по PIN с шифрованным линком, онбординг доступа и автоподключение. Когда эпик сделан, `companion` после перезапуска обоих приложений подключается сам, показывает состояние связи и заряд `primary` и получает кадры не реже 1 Гц; при выключенном BLE райдер видит объяснимое состояние, а не пустой экран. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md) и решения [архитектурного хребта](../../../arch-velocompanion/arch-velocompanion.md).

## Outcome

Райдер один раз сопрягает два телефона и дальше видит на руле живые данные первого устройства без ручных переподключений; доля таких поездок — не ниже 80% (OKR-1), первый кадр — не позже 8 с от старта сессии (OKR-4).

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-1 | Доля поездок без ручного переподключения, % | нет продукта | 80% | 92% | 98% | журнал сессии: события reconnect на поездку | e01-s05-auto-connect (первый срез), e01-s09-journal-okr (замер, E01-REQ-96) |
| OKR-4 | Время от запуска сессии до первого кадра на `companion`, с | нет продукта | 8 | 4 | 2 | 20 холодных стартов в журнале сессии | e01-s08-telemetry-stream (первый кадр), e01-s09-journal-okr (замер, E01-REQ-97, E01-REQ-104) |

## Invariants

- **INV-1 — BLE-only link:** The system shall carry every frame between the primary and the companion over one BLE GATT connection.
- **INV-2 — Versioned frames:** WHEN either device receives a frame, the system shall discard the frame without a schema version from `:protocol`.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-6 — Local only:** The system shall keep ride data, notification content, and settings on the two devices.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.
- **INV-11 — Android floor:** IF a device runs below API 26 (companion) or API 29 (primary), THEN onboarding shall stop with an unsupported-device message.
- **INV-12 — Encrypted link:** The system shall encrypt the BLE link between the primary and the companion before the first frame.
- **INV-13 — Primary owns ride metrics:** The companion shall take speed, distance, and session time from the primary.
- **E01-INV-1 — Wrapper only:** The build shall run only through `gradlew.bat` and never through a bare `gradle`.
- **E01-INV-2 — Contract purity:** `:protocol` shall not import `android.*`, `androidx.*`, loggers, I/O, clocks or randomness sources.
- **E01-INV-3 — No per-frame AEAD:** `:protocol` shall expose no per-frame cipher and no application-level frame encryption.
- **E01-INV-4 — No restricted battery permission:** The build shall not declare the restricted permission `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or its request action.
- **E01-INV-5 — Journal outside the contract:** `:protocol` shall contain no journal format, writer or file access.
- **INV-20 — One pairing ceremony:** The system shall not run a second pairing ceremony beside the Android system bond.

## Requirements

Сто девять требований эпика: `E01-REQ-01..107` перенесены дословно из [контракта](prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md), `E01-REQ-108..109` добавлены решением ADR-015 от 2026-12-16; номера выданы один раз и не перенумеровываются. `E01-REQ-17` расширено ADR-015 до одиннадцати типов (десять v2.0 плюс `ride_session` в v2.1). Нормативные раскладки кадров, реестр одиннадцати типов, 18 golden-векторов G2 и таблица «JVM против двух телефонов» живут в контракте и ADR-015, здесь — только сами требования.

### Сборка и тулчейн

- **E01-REQ-01 — Pinned wrapper:** The wrapper shall declare Gradle 9.8.1 with a non-empty `distributionSha256Sum`.
- **E01-REQ-02 — Three modules:** `settings.gradle.kts` shall include exactly `:primary`, `:companion` and `:protocol`.
- **E01-REQ-03 — Version catalog:** WHEN a module declares a dependency, the build shall take its version from `gradle/libs.versions.toml`.
- **E01-REQ-04 — App plugins:** `:primary` and `:companion` shall apply the `com.android.application` plugin.
- **E01-REQ-05 — Contract plugin:** `:protocol` shall apply the `org.jetbrains.kotlin.jvm` plugin.
- **E01-REQ-06 — Companion floor:** `:companion` shall declare `minSdk` 26.
- **E01-REQ-07 — Primary floor:** `:primary` shall declare `minSdk` 29.
- **E01-REQ-08 — SDK ceiling:** Both applications shall declare `compileSdk` 36 and `targetSdk` 36.
- **E01-REQ-09 — Toolchain:** Every module shall compile with a JDK 17 toolchain and JVM target 17.
- **E01-REQ-10 — Shared configuration:** The build shall apply `compileSdk`, `minSdk`, toolchain and test options through the `build-logic` convention plugins.
- **E01-REQ-11 — Secrets excluded:** The build shall keep `local.properties`, `debug.keystore` and `*.jks` out of version control.
- **E01-REQ-12 — Empty build:** WHEN a developer runs `gradlew.bat assembleDebug`, the build shall produce two debug APKs without a connected device.
- **E01-REQ-13 — No app coupling:** `:primary` shall not declare a dependency on `:companion`.
- **E01-REQ-14 — No reverse coupling:** `:companion` shall not declare a dependency on `:primary`.
- **E01-REQ-15 — Implementation-only contract:** Both applications shall consume `:protocol` through `implementation`, never through `api`.

### Каталог кадров v2

- **E01-REQ-16 — Version byte:** WHEN `:protocol` encodes a frame, it shall write the schema version into byte 0 as major and minor nibbles.
- **E01-REQ-17 — Eleven types:** `protocol/SCHEMA-v2.md` shall define exactly eleven frame types with the registry type bytes (the ten v2.0 types plus `ride_session` `0x22`, ADR-015).
- **E01-REQ-18 — Telemetry size:** `:protocol` shall encode every `telemetry` frame in exactly 20 bytes.
- **E01-REQ-19 — Position size:** `:protocol` shall encode every `position` frame in exactly 20 bytes.
- **E01-REQ-20 — Small frames:** `:protocol` shall cap `ack`, `hello`, `time_sync`, `media_command` and `ride_control` at 20 bytes.
- **E01-REQ-21 — Message ceiling:** `:protocol` shall reject every frame or assembled message longer than 180 bytes.
- **E01-REQ-22 — Bulk fragmentation:** WHEN a bulk message exceeds the negotiated ATT payload, `:protocol` shall split it into chunks of `attPayload − 6` bytes.
- **E01-REQ-23 — Fragment identity:** `:protocol` shall mark every fragment of one message with a shared `messageId` and an increasing `fragmentIndex`.
- **E01-REQ-24 — Reassembly key:** WHEN a fragment arrives, the receiver shall assemble fragments by frame type and `messageId`.
- **E01-REQ-25 — Fragment timeout:** IF a fragmented message waits 400 ms without its next fragment, THEN the receiver shall discard the whole message.
- **E01-REQ-26 — No partial payload:** IF a message stays incomplete, THEN the companion shall not render any part of that message.
- **E01-REQ-27 — Unknown type:** WHEN the receiver decodes an unknown type, it shall return `UnknownType` and increment the `unknown_type` counter.
- **E01-REQ-28 — Unknown major:** WHEN the receiver decodes an unknown major version, it shall discard the frame and send at most one `hello` per 5 s.
- **E01-REQ-29 — Missing version:** IF byte 0 is outside `0x2x`, THEN the receiver shall discard the frame before any business logic runs.
- **E01-REQ-30 — Version mismatch:** IF the version ranges do not overlap, THEN the companion shall show the version-mismatch state and keep the ride screen reachable.
- **E01-REQ-31 — Malformed input:** WHEN the receiver decodes malformed bytes, it shall return a `DecodeResult` value and never throw into the GATT callback.
- **E01-REQ-32 — Oversize frame:** WHEN a frame is longer than its declared maximum, the receiver shall discard it and increment the `oversize` counter.
- **E01-REQ-33 — UTF-8 truncation:** WHEN `:protocol` truncates a bulk string, it shall cut at a character boundary.

### Транспортный шов и очередь

- **E01-REQ-34 — Transport seam:** Both applications shall reach the link only through the `FrameTransport` interface.
- **E01-REQ-35 — Loopback:** WHEN a test runs without devices, the applications shall use `LoopbackFrameTransport` with configurable delay, loss and duplicates.
- **E01-REQ-36 — Control priority:** WHILE the queue holds a CONTROL frame, the sender shall transmit it before any STREAM frame.
- **E01-REQ-37 — Stream coalescing:** WHILE two frames of the same STREAM type wait, the sender shall keep only the newest.
- **E01-REQ-38 — Event throttle:** The sender shall transmit at most one EVENT message per 500 ms.
- **E01-REQ-39 — Event overflow:** WHEN the EVENT queue holds five messages, the sender shall overwrite the oldest entry with the newest update.
- **E01-REQ-40 — Stream expiry:** IF a STREAM frame waits longer than 2 s, THEN the sender shall drop it.

### Сопряжение и шифрование

Требования `E01-REQ-43..51` (PIN-церемония) и `E01-REQ-98..101` (`pair_proof`) удалены 2026-12-14 решением OQ-14: церемонию проводит Android. Номера не переиспользуются, вместо них здесь стоят требования PRD `R37..R52` дословно.

- **E01-REQ-41 — Protected characteristics:** The primary shall declare every payload characteristic with `PERMISSION_READ_ENCRYPTED_MITM` and `PERMISSION_WRITE_ENCRYPTED_MITM`.
- **E01-REQ-42 — Discovery characteristic:** The primary shall expose the version characteristic without encryption and with public constants only.
- **R37 — System pairing only:** The system shall pair the two devices only through the Android system bond dialog.
- **R38 — No in-app code:** The system shall not show an in-app pairing code, a code window, or an attempt counter.
- **R39 — Connect on the companion:** WHEN the rider taps Connect on the companion, the companion shall connect to the bonded primary.
- **R40 — Connect on the primary:** WHEN the rider taps Connect on the primary, the primary shall start discovery.
- **R41 — Found device shown:** WHEN discovery finds a device, the primary shall show its name and its address.
- **R42 — Pair from the result:** WHEN the rider taps a found device, the primary shall open the system bond dialog.
- **R43 — Waiting on the bars:** WHILE the primary bonds a device, the companion shall show the waiting-for-confirmation state.
- **R44 — Missing permission:** WHEN the Connect action needs a permission, the system shall request it in the system dialog.
- **R45 — Bluetooth off:** WHEN the Connect action finds Bluetooth off, the system shall show the system enable request.
- **R46 — Denied for good:** IF a permission is denied permanently, THEN the Connect action shall open the app settings screen.
- **R47 — Search progress:** WHILE a discovery runs, the companion shall show the search progress and the elapsed seconds.
- **R48 — No dead button:** WHILE a discovery runs, the companion shall not show a search button that ignores taps.
- **R49 — Search timeout:** WHEN a discovery finds nothing within 30 s, the companion shall show an explicit empty result.
- **R50 — Retry:** WHEN the rider taps Retry, the companion shall start a new discovery.
- **R51 — Auto connect:** WHEN both apps are open and Bluetooth is on, the companion shall connect to the bonded primary without a tap.
- **R52 — Auto restore:** WHILE both apps are open, the companion shall restore a dropped link to the primary without a tap.

### Связка, состояние и часы

- **E01-REQ-52 — Auto-connect:** WHEN the companion starts, it shall connect to the paired primary without rider action.
- **E01-REQ-53 — Backoff:** IF the link drops, THEN the companion shall reconnect with backoff steps of 1, 2, 4, 8 and 15 s.
- **E01-REQ-54 — No scan loop:** WHILE reconnecting, the companion shall rely on `autoConnect` and scan at most 10 s in any 60 s.
- **E01-REQ-55 — Link state:** WHILE a session is active, the companion shall show the link state and the age of the last frame.
- **E01-REQ-56 — Lost without a dialog:** IF the link drops, THEN the companion shall show the lost state without a blocking dialog.
- **E01-REQ-57 — Hello exchange:** WHEN the link connects, both devices shall exchange `hello` with `protoMin`, `protoMax`, role, capability bits and `deviceId`.
- **E01-REQ-58 — Effective version:** WHEN both ranges overlap, the devices shall use the lowest shared major as the effective version.
- **E01-REQ-59 — Time sync cadence:** WHILE a session is live, the companion shall exchange `time_sync` every 30 s and after each reconnect.
- **E01-REQ-60 — Offset choice:** WHEN four `time_sync` exchanges complete, the companion shall take the offset from the lowest round-trip time.
- **E01-REQ-61 — MTU request:** WHEN the companion connects, it shall request MTU 247 once and set `attPayload` to `mtu − 3`.
- **E01-REQ-62 — Radio priority:** WHILE the link is up, both devices shall request `CONNECTION_PRIORITY_BALANCED`.

### Поток телеметрии и позиции

- **E01-REQ-63 — Frame rate:** WHILE a session is active, the primary shall send one `telemetry` frame per second.
- **E01-REQ-64 — Position rate:** WHILE a session is active, the primary shall send one `position` frame per second.
- **E01-REQ-65 — Duplicate on reconnect:** WHEN the link comes back, the primary shall send `telemetry` and `position` before the next tick.
- **E01-REQ-66 — Ride end, stream:** WHEN the primary receives or issues `ride_control(end)`, it shall stop the `telemetry` stream.
- **E01-REQ-67 — Ride end, position:** WHEN the primary receives or issues `ride_control(end)`, it shall stop the `position` stream.
- **E01-REQ-68 — Single source:** The companion shall take speed, distance and elapsed time only from `telemetry` frames.
- **E01-REQ-69 — No fragmentation of stream:** The primary shall never fragment a `telemetry` or `position` frame.
- **E01-REQ-105 — End ride action:** The primary shall offer an `End ride` action in its foreground-service notification while a session is active.
- **E01-REQ-106 — End ride command:** WHEN the rider taps `End ride`, the primary shall send `ride_control` with `action=end` before it stops the stream.
- **E01-REQ-107 — Companion closes the session:** WHEN the companion receives `ride_control(end)`, it shall close its journal session for that `sessionId`.

### Онбординг и деградации

- **E01-REQ-70 — BLE runtime permissions:** WHEN onboarding reaches the link step, the companion shall request scan and advertise permissions through `PermissionGateway`.
- **E01-REQ-71 — Notification permission:** WHEN the primary runs API 33 or newer, it shall request `POST_NOTIFICATIONS` during onboarding.
- **E01-REQ-72 — Special access screen:** WHEN onboarding reaches notifications, the primary shall open `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`.
- **E01-REQ-73 — Re-check on resume:** WHEN the rider returns from that screen, the primary shall re-read the enabled listener list.
- **E01-REQ-74 — No requestPermissions:** The system shall not pass notification-listener access to `requestPermissions`.
- **E01-REQ-75 — Denied state:** IF the rider denies a runtime permission, THEN the companion shall show the denied state on the affected card.
- **E01-REQ-76 — Reachability:** WHILE a permission is denied, the companion shall keep the ride screen one back press away.
- **E01-REQ-77 — No permission dialog:** The system shall not block the ride screen with a dialog for a denied permission.
- **E01-REQ-78 — Reason and action:** The denied state shall name the missing access and offer one settings action.
- **E01-REQ-79 — Device floor:** IF the device runs below API 26 for the companion or API 29 for the primary, THEN onboarding shall stop with an unsupported-device message.
- **E01-REQ-81 — Order:** The onboarding shall request every permission before it shows the ride screen.

### Энергоконверт

- **E01-REQ-82 — Primary service:** The primary shall run `RideSessionService` as a foreground service with type `connectedDevice|location`.
- **E01-REQ-83 — Companion service:** The companion shall run `CompanionLinkService` as a foreground service with type `connectedDevice`.
- **E01-REQ-84 — No dataSync:** Neither application shall declare the `dataSync` foreground service type.
- **E01-REQ-85 — Wakelock budget:** WHEN the primary takes a wakelock, it shall use `PARTIAL` with a timeout of 10 s or less and a `try/finally` release.
- **E01-REQ-86 — No companion wakelock:** The companion shall not take a wakelock.
- **E01-REQ-87 — Battery setting screen:** WHEN onboarding reaches the battery step, the system shall open `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`.
- **E01-REQ-88 — Ongoing notification:** WHILE a service runs, its notification shall stay ongoing on an `IMPORTANCE_LOW` channel.
- **E01-REQ-89 — Vendor text only:** The onboarding shall explain the vendor battery settings as text, without any bypass.

### Журнал и замер OKR

- **E01-REQ-90 — Journal format:** The primary shall write session lines as `ts|event|key=value` into a rotating ring of three 2 MB files.
- **E01-REQ-91 — Metadata only:** The journal shall record frame types, identifiers, delays, link states and drop counters.
- **E01-REQ-92 — Manual export:** WHEN the tester exports a journal, the application shall share its own journal file through a share intent.
- **E01-REQ-93 — Reconnect event:** The primary shall write one `reconnect` event for each manual reconnection in a ride.
- **E01-REQ-94 — Session start mark:** WHEN a cold start begins, the primary shall write a `session_start` mark for the new `sessionId`.
- **E01-REQ-95 — Drop counters:** The primary shall record the `unknown_type`, `bad_version`, `oversize` and `fragment_timeout` counters.
- **E01-REQ-96 (OKR-1) — Passable band:** WHEN the ride log holds 20 rides, the record shall show at least 80% without a manual reconnection.
- **E01-REQ-97 (OKR-4) — Cold-start band:** WHEN the log holds 20 cold starts, the p95 gap from `session_start` to `first_frame` shall not exceed 4 s.
- **E01-REQ-102 — Companion journal:** The companion shall write its own journal in the same `ts|event|key=value` format and rotation as the primary.
- **E01-REQ-103 — One session id:** Both applications shall tag every journal line of one ride with the same `sessionId`.
- **E01-REQ-104 (OKR-4) — First frame mark:** WHEN the first `telemetry` frame arrives, the companion shall write a `first_frame` mark for that `sessionId`.
- **E01-REQ-108 — Ride session announcement:** WHEN a ride session starts or a live link returns mid-ride, the primary shall send `ride_session` carrying the current 64-bit `sessionId` before any telemetry.
- **E01-REQ-109 — Companion adopts the session id:** WHEN the companion receives `ride_session`, it shall tag every ride journal line with that 64-bit `sessionId` and never derive one itself.

## Story Coverage Matrix

Одиннадцать историй с протокольной миграцией `e01-s10-protocol-v2` и кадром `e01-s11-ride-session-frame`, порядок сборки — порядок строк. Каждая история закрывает свой срез требований и не повторяет чужой: `covers` в [tickets.toml](tickets/tickets.toml) перечисляет те же номера поимённо, непокрытых требований нет. Старые редакции `e01-s04-pairing` и `e01-s05-link-session` заменены 2026-12-14 (OQ-14).

| Story | Chunky Vertical Slice | Requirements Covered | Binding Invariants | OKRs Moved | Gate / Level |
| --- | --- | --- | --- | --- | --- |
| [e01-s01-foundation](tickets/story-e01-s01-foundation.md) | Оболочка сборки: wrapper 9.8.1, каталог версий, `build-logic`, три пустых модуля; `assembleDebug`, `test` и `lint` зелёные, F-3 закрыт фактом | E01-REQ-01..15 | E01-INV-1, E01-INV-2, INV-2 | — | G1 / jvm |
| [e01-s02-frame-contract](tickets/story-e01-s02-frame-contract.md) | Формат кадра и кодек: заголовок, 20 байт, bulk-фрагментация 400 мс, границы длин, неизвестные тип и major | E01-REQ-18..33 | INV-2, E01-INV-2 | — | G2 / jvm |
| [e01-s10-protocol-v2](tickets/story-e01-s10-protocol-v2.md) | Схема major 2: три кадра сопряжения удалены, десять типов, `SCHEMA-v2.md`, 17 golden-векторов | E01-REQ-16, E01-REQ-17, R37, R38 | INV-2, INV-20, E01-INV-3 | — | G2 / jvm |
| [e01-s03-transport-queue](tickets/story-e01-s03-transport-queue.md) | Транспортный шов, loopback и очередь: CONTROL обгоняет STREAM, STREAM коалесцируется, EVENT троттлится | E01-REQ-34..40 | INV-1 | — | G1 / jvm |
| [e01-s04-system-pairing](tickets/story-e01-s04-system-pairing.md) | Системное сопряжение и одно нажатие «Подключиться»: поиск с прогрессом, найденное устройство на `primary`, `createBond()`, проверка идентичности по адресу и `deviceId` | E01-REQ-41, E01-REQ-42, R37..R50 | INV-12, INV-6, INV-20, E01-INV-3 | — | G3 / both |
| [e01-s05-auto-connect](tickets/story-e01-s05-auto-connect.md) | Автоподключение после сопряжения: `autoConnect`, расписание 1/2/4/8/15 с с джиттером, скан-резерв, состояние связи, `hello` и `time_sync` | E01-REQ-52..62, R51, R52 | INV-1, INV-2, INV-20 | OKR-1 (первый срез) | OKR-1 / both |
| [e01-s06-onboarding](tickets/story-e01-s06-onboarding.md) | Онбординг доступа и явные состояния отказа; экран поездки достижим при любом отказе | E01-REQ-70..79, E01-REQ-81 | INV-5, INV-11 | — | OKR-4 / both |
| [e01-s07-energy-envelope](tickets/story-e01-s07-energy-envelope.md) | Два foreground-сервиса с правильными типами, wakelock ≤ 10 с только на `primary`, экран батареи | E01-REQ-82..89 | E01-INV-4, E01-INV-1 | — | OKR-1 / both |
| [e01-s08-telemetry-stream](tickets/story-e01-s08-telemetry-stream.md) | Поток `telemetry` и `position` 1 Гц, дубль после реконнекта, «Закончить поездку» в уведомлении и стоп потока | E01-REQ-63..69, E01-REQ-105..107 | INV-13, INV-5 | — | OKR-4 / both |
| [e01-s11-ride-session-frame](tickets/story-e01-s11-ride-session-frame.md) | Кадр `ride_session` (`0x22`) в схеме v2.1: `primary` объявляет 64-битный `sessionId` поездки до первого `telemetry` и на каждом новом `Live`; реестр 11 типов, 18 golden-векторов | E01-REQ-17, E01-REQ-108 | INV-2, INV-20, E01-INV-3 | — | G2 / jvm |
| [e01-s09-journal-okr](tickets/story-e01-s09-journal-okr.md) | Журналы на обоих устройствах и замер `OKR-1`/`OKR-4` на одной выборке 20 поездок и 20 холодных стартов | E01-REQ-90..97, E01-REQ-102..104, E01-REQ-109 | INV-7, INV-6, E01-INV-5 | OKR-1, OKR-4 (замер) | OKR-1 / both |

## Scope from the PRD

Требования, которые эпик обязан закрыть (детализированы в `Requirements` выше как `E01-REQ-*` и `R37..R52`): R1 (пара запоминается и переподключение без действий), R2 (автопереподключение при разрыве), R3 (состояние связи и возраст последнего кадра), R4 (кадры не реже 1 Гц), R5 (кадр телеметрии ≤ 20 байт), R7 (`primary` останавливает поток по концу поездки), R37..R52 (системное сопряжение и автоподключение).

Решения и ограничения, на которые эпик опирается: OQ-14 и INV-20 (единственная церемония — системный bond Android; PIN, окно и счётчик попыток отменены 2026-12-14, OQ-9 и A-1 отменены), A-2 (одна пара и один велосипед на сессию), A-4 (кадр ≤ 20 байт под MTU по умолчанию), OQ-12 и C-1 (исключение из оптимизации батареи только переходом в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, без `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), OQ-6 и INV-11 (`minSdk` 26 / 29), C-3 и AGENTS.md (доступ к уведомлениям — special access, `requestPermissions` для него не существует), AD-5 и решение 2026-12-14 (схема major 2, десять типов, `SCHEMA-v2.md`), ADR-015 от 2026-12-16 (v2.1: одиннадцатый тип `ride_session`, 18 векторов, `hello` 2.0..2.1).

## Done when

- G1: `gradlew.bat assembleDebug`, `gradlew.bat test` и `gradlew.bat lint` зелёные, сборка только через wrapper (ADR-002).
- G2: `:protocol:test` проходит 18 обязательных golden-векторов схемы major 2 (17 v2.0 с первым байтом `0x20` плюс `ride_session` v2.1 с `0x21`), реестр из одиннадцати типов, round-trip и границы длин, включая неизвестный тип и неизвестную версию; `SCHEMA-v2.md` — канонический реестр v2.1 (ADR-003, ADR-004, ADR-005, ADR-015).
- G3: на двух устройствах до bond запись в характеристики кадров и подписка `CCCD` отклоняются ОС, после bond принимаются; «Подключиться» на `primary` находит руль и показывает имя и адрес, тап открывает системный диалог passkey на обоих; приложенческого экрана с PIN нет; чужой адрес или `hello` с чужим `deviceId` даёт `ack(5 peer-identity-mismatch)`; повторное подключение после перезагрузки — без диалогов (ADR-006, INV-12, INV-20).
- OKR-4 «Passable» 8 с и хотя бы «Good» 4 с на 20 холодных стартах стенда A-8; OKR-1 ≥ 80% поездок без ручного переподключения по журналу сессии; выборка одна — 20 поездок и 20 холодных стартов (AD-10, AD-14).
- R3, R4 и R7 подтверждены журналом: состояние связи и возраст кадра видны, `telemetry` приходит не реже 1 Гц на 30-минутной поездке, а «Закончить поездку» из уведомления `primary` останавливает поток и закрывает `sessionId` в обоих журналах.
- INV-5 подтверждён экраном: при отказе в BLE-разрешениях и при отсутствии special access райдер видит явное состояние, а экран поездки остаётся достижимым.

## Boundaries

- Non-goal: показ показателей и профилей — это E02; эпик отвечает за доставку кадров, а не за их вёрстку.
- Non-goal: экранная кнопка конца поездки на `companion`; действие «Закончить поездку» живёт в уведомлении `primary`, и экран E02 этим эпиком не расширяется (решение 2026-12-10).
- Non-goal: карта (E03), уведомления в центральной сцене (E04), пульт плеера (E05), интернет на `companion` (E06).
- Non-goal: запись истории поездок, облако и аккаунт; данные и ключи не покидают два устройства (INV-6).
- Non-goal: per-frame AEAD и полный PAKE (SPAKE2); шифрование даёт системный bond, отдельного ключа и тега приложения нет (ADR-006, INV-20).
- Non-goal: приложенческая церемония сопряжения — PIN, окно на пять минут, счётчик отказов, `pair_request`/`pair_reply`/`pair_proof`, `pairingKey`; отменена 2026-12-14 (OQ-14, R37, R38, INV-20).
- Touch point: Android BLE GATT и системный bonding — ОС владеет стеком, эпик объявляет права характеристики и не обходит их кодом.
- Touch point: Gradle wrapper, `gradle/libs.versions.toml`, три модуля и `build-logic` — кладёт этот эпик, остальные только потребляют (ADR-001, ADR-002).
- Touch point: `:protocol` и `protocol/SCHEMA-v2.md` — канонический реестр кадров принадлежит эпику; правки дальше идут новыми типами (AD-5).
- Touch point: `SessionJournal` на обоих устройствах и формат строки журнала — единственный источник чисел для OKR; журналы сводятся по `sessionId`, в `:protocol` журнала нет, кладёт эпик (AD-14).

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements, Chunky story slice map, Instrumentation
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E01: Link and session
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session (R37..R52)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-20), section Deferred decisions and risks (OQ-14, отменённые OQ-9 и A-1)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-1..AD-6, AD-10, AD-11, AD-14, Frame catalog v2, Автоподключение, Операционный конверт (G1..G3)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- policy — AGENTS.md, sections Policy, Running and verifying, Corrections verified against the architecture spine

## Notes

- Inception: 2026-12-09 — контракт эпика записан в [prd-epic-e01-link-and-session](prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md): двенадцать составляющих (C-1..C-12) с требованием PRD, инвариантом, ADR и гейтом у каждой, 107 требований EARS (`E01-REQ-01..107`), девять историй и матрица покрытия 100%. Первая история — `e01-s01-foundation` (wrapper 9.8.1, `settings.gradle.kts`, каталог версий, `build-logic`, три пустых модуля); она же снимает F-3.
- Update: 2026-12-10 — контракт переведён в `final`, открытых вопросов нет: шесть вопросов закрыты решениями владельца продукта, требования `E01-REQ-98..107` стоят в своих разделах, матрица покрытия обновлена.
- Decision: 2026-12-10 — доказательство пары вынесено из `hello` в отдельный кадр `pair_proof` (тип `0x32`): bulk, payload 28 байт — `sessionId` 4, `nonce` 8, tag 16; один раз на сессию сразу после `hello`, поток не открывается до подтверждения, `hello` остаётся 19 байт (E01-REQ-98..101).
- Decision: 2026-12-10 — `SessionJournal` есть на обоих устройствах, формат один, запись локальная, файлы сводятся по `sessionId`; `OKR-4` меряется по метке `first_frame` из журнала `companion`, в `:protocol` журнала нет (E01-REQ-102..104).
- Decision: 2026-12-10 — реестр v1 содержит тринадцать типов: двенадцать прежних плюс `pair_proof` `0x32`; PRD обновлён в Epic map, E01, и в его перечне кадров.
- Decision: 2026-12-10 — выборка замера одна на оба OKR: 20 поездок и 20 холодных стартов (E01-REQ-96, E01-REQ-97).
- Decision: 2026-12-10 — «Закончить поездку» живёт в уведомлении foreground-сервиса `primary` и шлёт `ride_control(end)`; R7 проверяется внутри E01 без ожидания E02, экран E02 не расширяется (E01-REQ-105..107).
- Decision: 2026-12-09 — E01 идёт первым и без зависимостей: он кладёт wrapper, три модуля и схему кадров v1, без него остальные эпики не начинаются (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — главный риск эпика — BLE и агрессивное энергосбережение на старых Android, поэтому проверка идёт на стенде A-8, а не на эмуляторе (решение A-8, ADR-010).
- Accepted limitation: матрица инструментов на первой сборке (F-3) — дистрибутив Gradle 9.8.1 скачивается первой сборкой, точные версии AndroidX и `kotlinx-coroutines` пинит первая история; F-3 закрывается фактом зелёного G1 (решение владельца 2026-12-10).
- Assumption: риск взят как high, пока не нарезаны истории: без рабочей связки не проверяется ни один другой эпик.
- Decision: 2026-12-10 — контракт эпика принят (adopted) в этот тикет: `E01-REQ-01..107` перенесены в `Requirements` дословно, пять собственных инвариантов `E01-INV-1..5` добавлены в `Invariants`, контракт стоит в `companions:`. Прогон контракта больше не числится в `unadopted_runs`, `refined: true` сохранён.
- Decision: 2026-12-10 — девять историй нарезаны в [tickets.toml](tickets/tickets.toml) с `id` 1..9 и подробно расписаны в `tickets/story-*.md`; покрытие 107 требований полное, без пересечений. Слияний и делений нет: `s03` не сливается с `s02`, потому что очередь и транспорт обязаны жить в приложениях, а `:protocol` запрещает I/O, корутины и `Flow` (`E01-INV-2`, AD-3); `s09` не сливается с `s08`, потому что замер `OKR-1`/`OKR-4` требует полного жизненного цикла сессии и выборки 20 поездок и 20 холодных стартов.
- Decision: 2026-12-14 — церемония сопряжения отменена: единственная церемония — системный bond Android, приложение проверяет идентичность по адресу и `hello.deviceId` (OQ-14, INV-20, R37..R52). PIN, окно на 5 минут, счётчик отказов, `pair_request`/`pair_reply`/`pair_proof`, `pairingKey` и счётчик `sessionId` удалены. Требования `E01-REQ-43..51`, `E01-REQ-80` и `E01-REQ-98..101` сняты и не переиспользуются; вместо них в `Requirements` стоят `R37..R52` дословно.
- Decision: 2026-12-14 — схема `:protocol` переведена в major 2 (первый байт `0x20`): десять типов вместо тринадцати, три кадра сопряжения удалены, `SCHEMA-v2.md` — канонический реестр, 17 обязательных golden-векторов. Миграция выделена отдельной историей `e01-s10-protocol-v2`, которая идёт сразу после `e01-s02` и до сопряжения.
- Decision: 2026-12-14 — истории `e01-s04-pairing` и `e01-s05-link-session` переписаны, а не дополнены: `e01-s04-system-pairing` (системное сопряжение, одно нажатие, поиск с прогрессом, найденное устройство на `primary`, `createBond()`, идентичность) и `e01-s05-auto-connect` (автоподключение и восстановление после сопряжения). Старые планы сборки остаются записью отменённой редакции и на приёмку не опираются.
- Assumption: контракт `prd-epic` в `companions:` остаётся в редакции 2026-12-10 и описывает отменённую PIN-церемонию; этим проходом он не переписан и требует re-derive до следующего refine. Эпик сейчас читает PRD `R37..R52` и ADR-006 редакции 2026-12-14.
- Decision: 2026-12-10 — порядок трёх историй изменён относительно нумерации контракта: `e01-s06-onboarding` → `e01-s07-energy-envelope` → `e01-s08-telemetry-stream`. Причина — зависимость, а не вкус: «Закончить поездку» живёт в уведомлении foreground-сервиса (`E01-REQ-105..107`), тип сервиса и бюджет wakelock объявляет энергоконверт (`E01-REQ-82..89`), а экран батареи — шаг онбординга (`E01-REQ-87`). Срезы остались те же три, изменилось только их место в цепочке.
- Status: 2026-12-10 — истории нарезаны и подробно расписаны, ни одна не начата; план-файла у эпика нет, поэтому поле `status` не заводится и `refined: true` остаётся.
- Decision: 2026-12-16 — вопрос источника общего per-ride `sessionId` после удаления `pair_proof` решён ADR-015: `primary` генерирует случайный 64-битный `sessionId` на старте поездки и объявляет его новым CONTROL-кадром `ride_session` (`0x22`, схема v2.1, 12 байт) до первого `telemetry` и перед дублем на каждом новом `Live`; `companion` принимает его для журнала и никогда не выводит сам. Следствие: `E01-REQ-17` расширено до одиннадцати типов, добавлены `E01-REQ-108/109`, G2 — 18 векторов, `hello` объявляет диапазон 2.0..2.1; новая история `e01-s11-ride-session-frame` (id 14) строится до `e01-s09-journal-okr`, которая теперь ждёт её (`after: [7, 8, 14]`, `covers` включает `E01-REQ-109`).


=== FILE: _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md ===
---
title: "E01 — Link and session"
template: prd-epic
label: "Epic PRD"
version: 1.1.0
status: final
created: 2026-12-09
updated: 2026-12-10
sources:
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/
  - AGENTS.md
---

# E01 — Link and session

## Table of Contents

- [Context](#context)
- [Invariants](#invariants)
- [Journeys and flows](#journeys-and-flows)
- [Requirements](#requirements)
- [Rules, edge cases and failure modes](#rules-edge-cases-and-failure-modes)
- [Instrumentation](#instrumentation)
- [Seams](#seams)
- [Product specifics](#product-specifics)
- [Changes to the parent](#changes-to-the-parent)
- [Chunky story slice map](#chunky-story-slice-map)
- [Open questions](#open-questions)
- [Assumptions](#assumptions)

## Context

Эпик `epic-e01-link-and-session` в [инициативе Velocompanion](../../../initiative-velocompanion.md), вход — [PRD инициативы](../../../../prd-velocompanion/prd-velocompanion.md) и [архитектурный хребет](../../../../arch-velocompanion/arch-velocompanion.md). Задача эпика одной фразой: райдер один раз сопрягает два телефона, дальше `companion` поднимает связку сам и получает кадры не реже 1 Гц.

**Владение.** `E01`, `CAP-1` (device session), открывает `CAP-2` (ride metrics и телеметрия), направление `INIT-01`.

**Целевые полосы.** Связка без ручного переподключения (`OKR-1` → минимум Passable 80%, цель Good 92%); время от старта сессии до первого кадра (`OKR-4` → Passable 8 с, обязательный минимум Good 4 с). Обе полосы снимаются журналом сессии, телеметрии нет (`INV-7`, `A-8`).

**Решения 2026-12-10.** Владелец продукта закрыл шесть вопросов контракта: доказательство пары переехало в кадр `pair_proof`, журнал появился на обоих устройствах, реестр вырос до тринадцати типов, выборка замера зафиксирована как 20 поездок и 20 холодных стартов, конец поездки доступен из уведомления `primary`, а версии AndroidX пинит первая история.

**Связывающие инварианты**, цитируются по имени и номеру, полный текст — в PRD: связь только по BLE (`INV-1`), версия в каждом кадре (`INV-2`), отказ в доступе показан явно и экран поездки остаётся достижимым (`INV-5`), данные не покидают два устройства (`INV-6`), нет телеметрии и crash reporting (`INV-7`), порог API (`INV-11`), шифрование линка до первого кадра (`INV-12`), метрики принадлежат `primary` (`INV-13`).

**Что решает архитектура.** `AD-1` три модуля по [ADR-001](../../../../arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md), `AD-2` закреплённый тулчейн за wrapper'ом по [ADR-002](../../../../arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md), `AD-3` чистота контракта по [ADR-003](../../../../arch-velocompanion/adr/ADR-003-protocol-purity-contract.md), `AD-4` формат кадра и 20 байт по [ADR-004](../../../../arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md), `AD-5` версии и неизвестные кадры по [ADR-005](../../../../arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md), `AD-6` шифрование и PIN по [ADR-006](../../../../arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md), `AD-10` энергоконверт по [ADR-010](../../../../arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md), `AD-11` фасад API-пола по [ADR-011](../../../../arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md), `AD-14` DI, состояния и loopback по [ADR-014](../../../../arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md).

### Что входит и что не входит

Входит: оболочка сборки (wrapper, каталог версий, три модуля, `build-logic`), каталог кадров v1 и его кодек с golden-векторами, фрагментация bulk-кадров и приоритеты очереди, сопряжение по PIN с шифрованным линком и подтверждением пары кадром `pair_proof`, автоподключение и переподключение, состояние связи и возраст кадра, поток `telemetry` и `position` на 1 Гц, действие «Закончить поездку» в уведомлении `primary`, онбординг доступа и явные состояния отказа, энергоконверт двух foreground-сервисов, журнал сессии на обоих устройствах как единственный источник чисел для `OKR-1` и `OKR-4`.

Границы с соседними эпиками — по `Epic map` PRD и `Boundaries` тонкого эпика:

| Не здесь | Где | Почему граница именно такая |
|---|---|---|
| Вёрстка показателей, пять профилей, тёмная тема, контраст, метка stale на значениях | `E02` | Эпик отвечает за доставку кадра, а не за его показ; `INV-8` и `INV-10` — гейты `E02` (G4, G5) |
| Карта, позиция на карте, резервный приёмник `companion`, «нет карты» | `E03` | `position` здесь только передаётся; рендер, кэш тайлов и `INV-14`/`INV-15` — `E03` (G9) |
| Поток уведомлений, фильтры, зона, свёртывание, пропущенные звонки | `E04` | `E01` кладёт только special access в онбординге и типы `notification`/`icon` в реестре; конвейер и зона — `E04` (G6, ADR-009) |
| Карточка плеера, команды `media_command`, `ack` на нажатие, «нет активного плеера» | `E05` | `E01` кладёт тип кадра, канал и доказательство, что команда доходит; селектор сессии — `E05` (G7, ADR-008) |
| Тетеринг, сеть на `companion`, карточка настройки сети | `E06` | `INV-1` запрещает IPC по Wi-Fi; сеть приходит на сетевом уровне (ADR-012) |
| Запись истории поездок, облако, аккаунт, GPX | второй этап (`OQ-5`) | `INV-6`, `A-3` |

## Invariants

Пять правил, которые эпик объявляет сам; родительские `INV-1`..`INV-17` наследуются и здесь не переписываются.

- **E01-INV-1 — Wrapper only:** The build shall run only through `gradlew.bat` and never through a bare `gradle`.
- **E01-INV-2 — Contract purity:** `:protocol` shall not import `android.*`, `androidx.*`, loggers, I/O, clocks or randomness sources.
- **E01-INV-3 — No per-frame AEAD:** `:protocol` shall expose no per-frame cipher and no application-level frame encryption.
- **E01-INV-4 — No restricted battery permission:** The build shall not declare the restricted permission `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or its request action.
- **E01-INV-5 — Journal outside the contract:** `:protocol` shall contain no journal format, writer or file access.

## Journeys and flows

Четыре пути райдера. Протагонист — Аня, собирательный райдер-коммьютер (`A-11`); её основной телефон — `primary`, старый телефон на руле — `companion`.

**E01-UJ-1 — Первый запуск и сопряжение.** Аня поставила оба приложения; связи нет, разрешений нет.
Получает: онбординг, который доводит до рабочей пары и первого кадра, а не до пустого экрана.

1. `companion` на руле проходит онбординг доступа: BLE-разрешения (E01-REQ-70), затем объяснение двух шагов сопряжения (E01-REQ-80); `primary` спрашивает `POST_NOTIFICATIONS` на 33+ (E01-REQ-71) и special access (E01-REQ-72, E01-REQ-73).
2. `primary` по действию райдера показывает шестизначный PIN и открывает окно сопряжения на 5 минут (E01-REQ-43, E01-REQ-44).
3. ОС показывает системный диалог спаривания; `companion` вводит PIN, обменивается `pair_request`/`pair_reply`, и оба устройства выводят и сохраняют `pairingKey` (E01-REQ-41, E01-REQ-45, E01-REQ-46).
4. `hello` объявляет роли и версии, `pair_proof` подтверждает пару, и только после этого открывается поток (E01-REQ-57, E01-REQ-99, E01-REQ-100).
5. Появляется статус связи и первый `telemetry` с зарядом `primary` (E01-REQ-55, E01-REQ-63); журнал `primary` пишет `session_start`, журнал `companion` — `first_frame` (E01-REQ-94, E01-REQ-104).
6. Значимый момент: на руле виден заряд `primary` и «связь есть», хотя райдер всё ещё стоит у стены. Решение: онбординг заканчивается, экран поездки достижим в один back press (E01-REQ-76).

**E01-UJ-2 — Ежедневная поездка.** Аня заводит `primary` в карман, `companion` уже на руле; оба приложения запущены заново.
Получает: связку без действий и живые кадры, пока едет.

1. `companion` поднимает связь сам, без кнопок и без скан-цикла (E01-REQ-52, E01-REQ-54).
2. Обмен `hello` объявляет версии и роли, `pair_proof` подтверждает пару без участия райдера (E01-REQ-57, E01-REQ-58, E01-REQ-99); на `primary` журнал пишет `session_start` (E01-REQ-94).
3. Поток идёт 1 Гц: `telemetry` и `position` (E01-REQ-63, E01-REQ-64), а `companion` показывает состояние связи и возраст последнего кадра (E01-REQ-55).
4. `time_sync` каждые 30 с даёт общие часы для замера задержки (E01-REQ-59, E01-REQ-60).
5. Значимый момент: первый кадр приходит на четвёртой секунде после старта сессии — это `OKR-4` на полосе Good (E01-REQ-97).
6. Поездка закончена: Аня опускает шторку на `primary` и нажимает «Закончить поездку» в уведомлении сервиса; `primary` отправляет `ride_control(end)` и гасит поток, `companion` закрывает свою сессию журнала (E01-REQ-105, E01-REQ-106, E01-REQ-107).

**E01-UJ-3 — Связь пропала.** Аня выехала из зоны действия, `primary` остался в кармане.
Получает: объяснимое состояние и возврат потока без её участия.

1. GATT рвётся; `companion` показывает состояние «связи нет» без блокирующего диалога (E01-REQ-56).
2. `primary` продолжает считать, но перестаёт отдавать кадры; журнал пишет переход и попытку переподключения (E01-REQ-93).
3. `companion` переподключается с backoff 1, 2, 4, 8 и 15 с через `autoConnect` (E01-REQ-53, E01-REQ-54).
4. Связь вернулась: обмен `hello` и `pair_proof` проходит без райдера, затем `primary` отправляет `telemetry` и `position` не дожидаясь тика (E01-REQ-65, E01-REQ-99), связь снова жива.
5. Значимый момент: за поездку не было ни одного ручного переподключения — это `OKR-1` (E01-REQ-96).

**E01-UJ-4 — Доступ отобран или телефон слишком старый.** Аня обновила телефон, отозвала доступ к уведомлениям или поставила приложение на Android 8.0.
Получает: явное состояние и сохранённую поездку, а не диалог и не пустоту.

1. На устройстве ниже порога онбординг останавливается сообщением о неподдерживаемом устройстве (E01-REQ-79).
2. Отказ в BLE-разрешении даёт явное состояние на затронутой карточке с причиной и переходом в настройки (E01-REQ-75, E01-REQ-78).
3. Отзыв special access виден таким же состоянием; `companion` не блокирует экран диалогом (E01-REQ-73, E01-REQ-77).
4. Связка с отсутствующим OS-bond уходит в состояние «нужно сопряжение снова» (E01-REQ-50).
5. Значимый момент: экран поездки остаётся в одном back press при любом отказе — это `INV-5` (E01-REQ-76).

```mermaid
stateDiagram-v2
  [*] --> idle
  idle --> connecting: companion start / ride start
  connecting --> live: hello + pair_proof + first telemetry
  live --> lost: GATT disconnect
  connecting --> lost: connect timeout
  lost --> connecting: backoff 1/2/4/8/15 s, autoConnect
  live --> ended: ride_control(end), from companion or the primary notification
  lost --> ended: ride_control(end)
  ended --> [*]
```

```mermaid
sequenceDiagram
  participant C as companion
  participant OS as Android BLE stack
  participant P as primary
  C->>OS: createBond with passkey (system dialog)
  OS-->>C: encrypted link (LE Secure Connections)
  C->>P: pair_request [ecdh pub, proof = HMAC(pbkdf2(pin), transcript)]
  P-->>C: pair_reply [status, ecdh pub, confirm]
  Note over C,P: pairingKey = HKDF(ecdhShared || PBKDF2(pin, salt)), wrapped by AndroidKeyStore
  C->>P: hello [protoMin, protoMax, role, caps, deviceId]
  P-->>C: hello
  C->>P: pair_proof [sessionId, nonce, tag = HMAC(pairingKey) truncated to 16]
  Note over C,P: the stream stays closed until the tag verifies, once per session
  P-->>C: telemetry (20 B) and position (20 B), 1 Hz
```

## Requirements

Атомарные требования эпика в EARS. Префикс `E01-REQ-` уникален для файла; родительские `R1`..`R29` цитируются в скобках, где требование эпика их уточняет. Номера выданы один раз и не перенумеровываются: решения владельца продукта от 2026-12-10 добавили `E01-REQ-98..107`, поэтому они стоят в своих разделах, а не в конце файла.

### Сборка и тулчейн

- **E01-REQ-01 — Pinned wrapper:** The wrapper shall declare Gradle 9.8.1 with a non-empty `distributionSha256Sum`.
- **E01-REQ-02 — Three modules:** `settings.gradle.kts` shall include exactly `:primary`, `:companion` and `:protocol`.
- **E01-REQ-03 — Version catalog:** WHEN a module declares a dependency, the build shall take its version from `gradle/libs.versions.toml`.
- **E01-REQ-04 — App plugins:** `:primary` and `:companion` shall apply the `com.android.application` plugin.
- **E01-REQ-05 — Contract plugin:** `:protocol` shall apply the `org.jetbrains.kotlin.jvm` plugin.
- **E01-REQ-06 — Companion floor:** `:companion` shall declare `minSdk` 26.
- **E01-REQ-07 — Primary floor:** `:primary` shall declare `minSdk` 29.
- **E01-REQ-08 — SDK ceiling:** Both applications shall declare `compileSdk` 36 and `targetSdk` 36.
- **E01-REQ-09 — Toolchain:** Every module shall compile with a JDK 17 toolchain and JVM target 17.
- **E01-REQ-10 — Shared configuration:** The build shall apply `compileSdk`, `minSdk`, toolchain and test options through the `build-logic` convention plugins.
- **E01-REQ-11 — Secrets excluded:** The build shall keep `local.properties`, `debug.keystore` and `*.jks` out of version control.
- **E01-REQ-12 — Empty build:** WHEN a developer runs `gradlew.bat assembleDebug`, the build shall produce two debug APKs without a connected device.
- **E01-REQ-13 — No app coupling:** `:primary` shall not declare a dependency on `:companion`.
- **E01-REQ-14 — No reverse coupling:** `:companion` shall not declare a dependency on `:primary`.
- **E01-REQ-15 — Implementation-only contract:** Both applications shall consume `:protocol` through `implementation`, never through `api`.

### Каталог кадров v1

- **E01-REQ-16 — Version byte:** WHEN `:protocol` encodes a frame, it shall write the schema version into byte 0 as major and minor nibbles.
- **E01-REQ-17 — Thirteen types:** `protocol/SCHEMA-v1.md` shall define exactly thirteen frame types with the registry type bytes.
- **E01-REQ-18 — Telemetry size:** `:protocol` shall encode every `telemetry` frame in exactly 20 bytes.
- **E01-REQ-19 — Position size:** `:protocol` shall encode every `position` frame in exactly 20 bytes.
- **E01-REQ-20 — Small frames:** `:protocol` shall cap `ack`, `hello`, `time_sync`, `media_command` and `ride_control` at 20 bytes.
- **E01-REQ-21 — Message ceiling:** `:protocol` shall reject every frame or assembled message longer than 180 bytes.
- **E01-REQ-22 — Bulk fragmentation:** WHEN a bulk message exceeds the negotiated ATT payload, `:protocol` shall split it into chunks of `attPayload − 6` bytes.

**Из чего складываются шесть байт.** Четыре байта общего заголовка (`version`, `type`, `seq`, `flags`) и два байта фрагментного заголовка `[messageId][fragmentIndex]` лежат внутри кадра, поэтому при MTU 23 (`attPayload` 20) каждый фрагмент несёт 14 байт данных. Протокол допускает не более 16 фрагментов на сообщение — это 224 байта данных при MTU 23, — а объявленный потолок кадра 180 байт укладывается в 13 фрагментов.
- **E01-REQ-23 — Fragment identity:** `:protocol` shall mark every fragment of one message with a shared `messageId` and an increasing `fragmentIndex`.
- **E01-REQ-24 — Reassembly key:** WHEN a fragment arrives, the receiver shall assemble fragments by frame type and `messageId`.
- **E01-REQ-25 — Fragment timeout:** IF a fragmented message waits 400 ms without its next fragment, THEN the receiver shall discard the whole message.
- **E01-REQ-26 — No partial payload:** IF a message stays incomplete, THEN the companion shall not render any part of that message.
- **E01-REQ-27 — Unknown type:** WHEN the receiver decodes an unknown type, it shall return `UnknownType` and increment the `unknown_type` counter.
- **E01-REQ-28 — Unknown major:** WHEN the receiver decodes an unknown major version, it shall discard the frame and send at most one `hello` per 5 s.
- **E01-REQ-29 — Missing version:** IF byte 0 is outside `0x1x`, THEN the receiver shall discard the frame before any business logic runs.
- **E01-REQ-30 — Version mismatch:** IF the version ranges do not overlap, THEN the companion shall show the version-mismatch state and keep the ride screen reachable.
- **E01-REQ-31 — Malformed input:** WHEN the receiver decodes malformed bytes, it shall return a `DecodeResult` value and never throw into the GATT callback.
- **E01-REQ-32 — Oversize frame:** WHEN a frame is longer than its declared maximum, the receiver shall discard it and increment the `oversize` counter.
- **E01-REQ-33 — UTF-8 truncation:** WHEN `:protocol` truncates a bulk string, it shall cut at a character boundary.

**Реестр тринадцати типов** (нормативные раскладки — в `protocol/SCHEMA-v1.md`):

| Type | Frame | Направление | Размер | Частота | Требование-источник |
|---|---|---|---|---|---|
| `0x01` | `telemetry` | primary → companion | ровно 20 | 1 Гц | R4, R5, E01-REQ-18 |
| `0x02` | `position` | primary → companion | ровно 20 | 1 Гц | R12 (кадр уходит в `E03`) |
| `0x03` | `ack` | оба | 7 | на команду | E05 (потребитель) |
| `0x04` | `hello` | оба | 19 | подключение, смена версии | R1, INV-2 |
| `0x05` | `time_sync` | companion → primary → companion | 12 | 30 с и при реконнекте | R3, OKR-2 |
| `0x10` | `notification` | primary → companion | bulk ≤ 180 | на событие | E04 (потребитель) |
| `0x11` | `icon` | primary → companion | bulk 40 | раз на пакет | E04 (потребитель) |
| `0x12` | `media_metadata` | primary → companion | bulk ≤ 180 | на изменение | E05 (потребитель) |
| `0x20` | `media_command` | companion → primary | 6 | на нажатие | E05 (потребитель) |
| `0x21` | `ride_control` | оба | 5 | на действие | R6, R7 |
| `0x30` | `pair_request` | companion → primary | bulk 79 | один раз | R1, INV-12 |
| `0x31` | `pair_reply` | primary → companion | bulk 78 | один раз | R1, INV-12 |
| `0x32` | `pair_proof` | companion → primary | bulk 32 (payload 28) | один раз на сессию | R1, INV-12, E01-REQ-98 |

Эпик обязан довести до конца шесть типов, которые нужны ему самому (`telemetry`, `position`, `ack`, `hello`, `time_sync`, `ride_control`) и три кадра сопряжения (`pair_request`, `pair_reply`, `pair_proof`); `notification`, `icon`, `media_metadata`, `media_command` объявляются в реестре и проверяются golden-векторами, но их конвейеры — работа `E04` и `E05`.

**Golden-векторы — это G2.** Обязательный набор в `:protocol:test`:

| Вектор | Что доказывает |
|---|---|
| По одному hex-дампу на каждый из тринадцати типов, собранному из фиксированных входов | Байтовая раскладка не поехала; версия, тип, `seq`, `flags` стоят там, где обещает `SCHEMA-v1.md` |
| `pair_proof`: 28 байт payload (`sessionId` 4, `nonce` 8, tag 16) и 32 байта с заголовком | Смещения полей и усечение тега до 16 байт совпадают с реестром (E01-REQ-98) |
| `pair_proof` с испорченным тегом и с чужим `sessionId` | Тег не сходится, сессия отклонена, поток не открыт (E01-REQ-101) |
| `pair_proof` 32 байта (payload 28) при `attPayload` 20 | Payload делится на два чанка по 14 байт, тег проверяется только по собранному сообщению |
| `telemetry` и `position` длиной ровно 20 байт | R5 и `AD-4` выполняются без поднятого MTU, `A-4` верен |
| Round-trip `decode(encode(x)) == x` для каждого типа | Ни одно поле не теряется при кодировании |
| Границы длин: 0 байт полезной нагрузки, ровно 20, 21 для малого кадра, 180 и 181 для bulk | Верхние пределы реестра — не пожелание, а проверка |
| Первый байт `0x00`, `0x20`, `0xFF` | `bad_version`: кадр без версии из `:protocol` не доходит до бизнес-логики (`INV-2`) |
| Неизвестный тип с выставленным зарезервированным битом `flags` | Старый получатель не падает и не логирует полезную нагрузку |
| Неизвестный major `0x20` | Отброс плюс `hello` не чаще одного раза в 5 с |
| Фрагментация bulk 150 байт при `attPayload` 20 и сборка обратно | 11 чанков по 14 байт, `messageId` согласован; MTU 23 не ломает bulk |
| Потеря одного фрагмента | Кадр отбрасывается целиком, половина не собирается (E01-REQ-25, E01-REQ-26) |
| Обрезка строки на кириллице и эмодзи по границе символа | Длины в байтах, а не в символах; UTF-8 не рвётся |
| Векторы HKDF (RFC 5869), PBKDF2 и детерминированный `proof` при фиксированных входах | Криптопримитивы в `:protocol` считают то, что обещает `ADR-006` |
| Импорт-сканер `check`: нет `android.*`/`androidx.*` в `protocol/src/main` | `E01-INV-2` проверяется механически, а не ревью |

### Транспортный шов и очередь

- **E01-REQ-34 — Transport seam:** Both applications shall reach the link only through the `FrameTransport` interface.
- **E01-REQ-35 — Loopback:** WHEN a test runs without devices, the applications shall use `LoopbackFrameTransport` with configurable delay, loss and duplicates.
- **E01-REQ-36 — Control priority:** WHILE the queue holds a CONTROL frame, the sender shall transmit it before any STREAM frame.
- **E01-REQ-37 — Stream coalescing:** WHILE two frames of the same STREAM type wait, the sender shall keep only the newest.
- **E01-REQ-38 — Event throttle:** The sender shall transmit at most one EVENT message per 500 ms.
- **E01-REQ-39 — Event overflow:** WHEN the EVENT queue holds five messages, the sender shall overwrite the oldest entry with the newest update.
- **E01-REQ-40 — Stream expiry:** IF a STREAM frame waits longer than 2 s, THEN the sender shall drop it.

### Сопряжение и шифрование

- **E01-REQ-41 — Protected characteristics:** The primary shall declare every payload characteristic with `PERMISSION_READ_ENCRYPTED_MITM` and `PERMISSION_WRITE_ENCRYPTED_MITM`.
- **E01-REQ-42 — Discovery characteristic:** The primary shall expose the version characteristic without encryption and with public constants only.
- **E01-REQ-43 — Six-digit PIN:** WHEN the rider starts pairing, the primary shall generate a six-digit PIN and show it on screen.
- **E01-REQ-44 — Five-minute window:** WHEN the rider starts pairing, the primary shall keep the pairing window open for 5 minutes.
- **E01-REQ-45 — PIN bound into the key:** `:protocol` shall derive `pairingKey` from the PIN, both ephemeral P-256 keys and both `deviceId` values.
- **E01-REQ-46 — Keystore wrapping:** The primary shall store `pairingKey` wrapped by a non-exportable `AndroidKeyStore` AES/GCM key.
- **E01-REQ-47 — Wrong PIN:** IF the `pair_request` proof does not match, THEN the primary shall answer with `pair_reply(status=1)`.
- **E01-REQ-48 — Three strikes:** WHEN the third pairing or proof attempt fails, the primary shall close the pairing window.
- **E01-REQ-49 — Pair once:** WHEN a `pair_proof` tag verifies against the stored `pairingKey`, the primary shall start the stream without asking for a PIN.
- **E01-REQ-50 — Lost bond:** IF the OS bond is missing, THEN the companion shall show the pair-again state while the primary sends no frame.
- **E01-REQ-51 — PIN hygiene:** The system shall not write the PIN, `pairingKey` or `proof` to the journal or to any log.
- **E01-REQ-98 — Proof frame:** `:protocol` shall define the `pair_proof` frame as type `0x32` with a 28-byte payload.
- **E01-REQ-99 — Proof after hello:** WHEN the link connects, the companion shall send one `pair_proof` immediately after `hello`.
- **E01-REQ-100 — Stream gated by the proof:** WHILE the pair is unconfirmed, the primary shall send no `telemetry` or `position` frame.
- **E01-REQ-101 — Bad proof:** IF the `pair_proof` tag does not verify, THEN the primary shall reject the session and keep the stream closed.

**Что проверяется на двух физических устройствах, а что на loopback.** Шифрование и bond — только устройства: до bond запись в характеристику отклоняется ОС с `GATT_INSUFFICIENT_ENCRYPTION`, после bond принимается, линк числится encrypted в `dumpsys bluetooth_manager`. Вывод ключа, `proof` и `pair_proof`, `confirm`, отказ при неверном PIN — JVM в `:protocol:test` плюс loopback-прогон рукопожатия. Неверный `pair_proof` не открывает поток, верный открывает его без PIN — это проверяется и на loopback (поток молчит до подтверждения), и на устройствах (поток оживает после верного тега). Три отказа и закрытие окна — на устройствах, потому что окно живёт в UI `primary`. Восстановление после перезагрузки обоих телефонов (поток без запроса PIN) — только на устройствах.

### Связка, состояние и часы

- **E01-REQ-52 — Auto-connect:** WHEN the companion starts, it shall connect to the paired primary without rider action.
- **E01-REQ-53 — Backoff:** IF the link drops, THEN the companion shall reconnect with backoff steps of 1, 2, 4, 8 and 15 s.
- **E01-REQ-54 — No scan loop:** WHILE reconnecting, the companion shall rely on `autoConnect` and scan at most 10 s in any 60 s.
- **E01-REQ-55 — Link state:** WHILE a session is active, the companion shall show the link state and the age of the last frame.
- **E01-REQ-56 — Lost without a dialog:** IF the link drops, THEN the companion shall show the lost state without a blocking dialog.
- **E01-REQ-57 — Hello exchange:** WHEN the link connects, both devices shall exchange `hello` with `protoMin`, `protoMax`, role, capability bits and `deviceId`.
- **E01-REQ-58 — Effective version:** WHEN both ranges overlap, the devices shall use the lowest shared major as the effective version.
- **E01-REQ-59 — Time sync cadence:** WHILE a session is live, the companion shall exchange `time_sync` every 30 s and after each reconnect.
- **E01-REQ-60 — Offset choice:** WHEN four `time_sync` exchanges complete, the companion shall take the offset from the lowest round-trip time.
- **E01-REQ-61 — MTU request:** WHEN the companion connects, it shall request MTU 247 once and set `attPayload` to `mtu − 3`.
- **E01-REQ-62 — Radio priority:** WHILE the link is up, both devices shall request `CONNECTION_PRIORITY_BALANCED`.

### Поток телеметрии и позиции

- **E01-REQ-63 — Frame rate:** WHILE a session is active, the primary shall send one `telemetry` frame per second.
- **E01-REQ-64 — Position rate:** WHILE a session is active, the primary shall send one `position` frame per second.
- **E01-REQ-65 — Duplicate on reconnect:** WHEN the link comes back, the primary shall send `telemetry` and `position` before the next tick.
- **E01-REQ-66 — Ride end, stream:** WHEN the primary receives or issues `ride_control(end)`, it shall stop the `telemetry` stream.
- **E01-REQ-67 — Ride end, position:** WHEN the primary receives or issues `ride_control(end)`, it shall stop the `position` stream.
- **E01-REQ-68 — Single source:** The companion shall take speed, distance and elapsed time only from `telemetry` frames.
- **E01-REQ-69 — No fragmentation of stream:** The primary shall never fragment a `telemetry` or `position` frame.
- **E01-REQ-105 — End ride action:** The primary shall offer an `End ride` action in its foreground-service notification while a session is active.
- **E01-REQ-106 — End ride command:** WHEN the rider taps `End ride`, the primary shall send `ride_control` with `action=end` before it stops the stream.
- **E01-REQ-107 — Companion closes the session:** WHEN the companion receives `ride_control(end)`, it shall close its journal session for that `sessionId`.

### Онбординг и деградации

- **E01-REQ-70 — BLE runtime permissions:** WHEN onboarding reaches the link step, the companion shall request scan and advertise permissions through `PermissionGateway`.
- **E01-REQ-71 — Notification permission:** WHEN the primary runs API 33 or newer, it shall request `POST_NOTIFICATIONS` during onboarding.
- **E01-REQ-72 — Special access screen:** WHEN onboarding reaches notifications, the primary shall open `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`.
- **E01-REQ-73 — Re-check on resume:** WHEN the rider returns from that screen, the primary shall re-read the enabled listener list.
- **E01-REQ-74 — No requestPermissions:** The system shall not pass notification-listener access to `requestPermissions`.
- **E01-REQ-75 — Denied state:** IF the rider denies a runtime permission, THEN the companion shall show the denied state on the affected card.
- **E01-REQ-76 — Reachability:** WHILE a permission is denied, the companion shall keep the ride screen one back press away.
- **E01-REQ-77 — No permission dialog:** The system shall not block the ride screen with a dialog for a denied permission.
- **E01-REQ-78 — Reason and action:** The denied state shall name the missing access and offer one settings action.
- **E01-REQ-79 — Device floor:** IF the device runs below API 26 for the companion or API 29 for the primary, THEN onboarding shall stop with an unsupported-device message.
- **E01-REQ-80 — Two pairing steps:** The onboarding shall explain the system pairing dialog and the six-digit PIN as two separate steps.
- **E01-REQ-81 — Order:** The onboarding shall request every permission before it shows the ride screen.

**Что здесь настоящее runtime-разрешение, а что special access.** Настоящие runtime-разрешения: `BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT` (API 31+, до 31 — установочные) и `POST_NOTIFICATIONS` (API 33+); отказ обрабатывается `PermissionGateway` и даёт `Denied(reason)`. Special access: доступ к уведомлениям и исключение из оптимизации батареи — их нельзя запросить через `requestPermissions`, приложение только открывает системный экран и перепроверяет состояние при возврате (E01-REQ-72, E01-REQ-73, E01-REQ-74). Явное состояние отказа — карточка с названием доступа, причиной и одной кнопкой в настройки (E01-REQ-78); экран поездки при этом достижим (E01-REQ-76), диалогов нет (E01-REQ-77). На экране остаётся достижимым всё, что не зависит от отказавшего доступа: связка, показатели с `primary`, состояние связи; недоступной становится только карточка, которой нужен этот доступ.

### Энергоконверт

- **E01-REQ-82 — Primary service:** The primary shall run `RideSessionService` as a foreground service with type `connectedDevice|location`.
- **E01-REQ-83 — Companion service:** The companion shall run `CompanionLinkService` as a foreground service with type `connectedDevice`.
- **E01-REQ-84 — No dataSync:** Neither application shall declare the `dataSync` foreground service type.
- **E01-REQ-85 — Wakelock budget:** WHEN the primary takes a wakelock, it shall use `PARTIAL` with a timeout of 10 s or less and a `try/finally` release.
- **E01-REQ-86 — No companion wakelock:** The companion shall not take a wakelock.
- **E01-REQ-87 — Battery setting screen:** WHEN onboarding reaches the battery step, the system shall open `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`.
- **E01-REQ-88 — Ongoing notification:** WHILE a service runs, its notification shall stay ongoing on an `IMPORTANCE_LOW` channel.
- **E01-REQ-89 — Vendor text only:** The onboarding shall explain the vendor battery settings as text, without any bypass.

**Почему именно так.** Два сервиса, по одному на приложение, типы `connectedDevice` и `connectedDevice|location`; `dataSync` запрещён, потому что с Android 15 он ограничен 6 часами в сутки и вызывает `Service.onTimeout`, а шестичасовая поездка — целевой сценарий `OKR-3`. Экран держит `FLAG_KEEP_SCREEN_ON` на `Activity`, не wakelock; wakelock только `PARTIAL` и только на `primary` в трёх коротких местах. Исключение из оптимизации батареи — переход в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` с объяснением; restricted-разрешение не объявляется (`OQ-12`, `C-1`, `E01-INV-4`). У `E01` нет своего батарейного гейта из `G1..G10`: энергоконверт проверяется структурно (манифест, `dumpsys activity services`, `dumpsys power`), а его пользовательский эффект виден в `OKR-1` и `OKR-4`.

### Журнал и замер OKR

- **E01-REQ-90 — Journal format:** The primary shall write session lines as `ts|event|key=value` into a rotating ring of three 2 MB files.
- **E01-REQ-91 — Metadata only:** The journal shall record frame types, identifiers, delays, link states and drop counters.
- **E01-REQ-92 — Manual export:** WHEN the tester exports a journal, the application shall share its own journal file through a share intent.
- **E01-REQ-93 — Reconnect event:** The primary shall write one `reconnect` event for each manual reconnection in a ride.
- **E01-REQ-94 — Session start mark:** WHEN a cold start begins, the primary shall write a `session_start` mark for the new `sessionId`.
- **E01-REQ-95 — Drop counters:** The primary shall record the `unknown_type`, `bad_version`, `oversize` and `fragment_timeout` counters.
- **E01-REQ-96 (OKR-1) — Passable band:** WHEN the ride log holds 20 rides, the record shall show at least 80% without a manual reconnection.
- **E01-REQ-97 (OKR-4) — Cold-start band:** WHEN the log holds 20 cold starts, the p95 gap from `session_start` to `first_frame` shall not exceed 4 s.
- **E01-REQ-102 — Companion journal:** The companion shall write its own journal in the same `ts|event|key=value` format and rotation as the primary.
- **E01-REQ-103 — One session id:** Both applications shall tag every journal line of one ride with the same `sessionId`.
- **E01-REQ-104 (OKR-4) — First frame mark:** WHEN the first `telemetry` frame arrives, the companion shall write a `first_frame` mark for that `sessionId`.

## Rules, edge cases and failure modes

| Случай | Что делает продукт | Требование |
|---|---|---|
| Райдер отказал в BLE-разрешении | Карточка связи показывает отказ, экран поездки жив, кнопка ведёт в настройки | E01-REQ-75, E01-REQ-78 |
| Отозван доступ к уведомлениям | Явное состояние на карточке; связка и показатели не страдают | E01-REQ-73, E01-REQ-75 |
| Устройство ниже API 26 / 29 | Онбординг останавливается сообщением, дальше не идёт | E01-REQ-79 |
| Неверный PIN | `pair_reply(status=1)`, кадры не идут, счётчик отказов растёт | E01-REQ-47 |
| `pair_proof` не сошёлся | Сессия отклонена, поток не открыт, отказ записан в журнал | E01-REQ-101 |
| Райдер нажал «Закончить поездку» в уведомлении | `ride_control(end)` уходит на `companion`, поток гаснет, оба журнала закрывают `sessionId` | E01-REQ-105, E01-REQ-106, E01-REQ-107 |
| Три неверных PIN подряд | Окно сопряжения закрыто; открыть снова может только райдер на `primary` | E01-REQ-48 |
| Окно сопряжения истекло (5 минут) | `pair_request` отклоняется как `not-ready`; окно открывается заново действием райдера | E01-REQ-44 |
| PIN верный, но bond потерян (сброс Bluetooth, перепрошивка) | `companion` показывает «нужно сопряжение снова», `primary` не отдаёт кадры | E01-REQ-50 |
| Bluetooth выключен на `primary` | `companion` в состоянии «связи нет», переподключение ждёт включения адаптера | E01-REQ-53, E01-REQ-56 |
| Кадр пришёл фрагментом и следующий не пришёл за 400 мс | Сообщение отброшено целиком, `fragment_timeout` в журнале | E01-REQ-25 |
| Кадр неизвестного типа или неизвестного major | Отброс и счётчик; поток продолжает жить | E01-REQ-27, E01-REQ-28 |
| Версии несовместимы | «Версии несовместимы» на `companion`, экран поездки доступен | E01-REQ-30 |
| Очередь EVENT переполнена | Старейшее обновление вытесняется новейшим, дублей на экране нет | E01-REQ-39 |
| STREAM ждёт дольше 2 с | Кадр сброшен, следующий тик придёт свежим | E01-REQ-40 |
| Уведомление сервиса скрыто (`POST_NOTIFICATIONS` отказ) | Сервис работает, райдер видит объяснение, что статуса в шторке не будет | E01-REQ-71, E01-REQ-88 |
| Поездка закончена | `telemetry` и `position` остановлены, оба журнала закрыли `sessionId` | E01-REQ-66, E01-REQ-67, E01-REQ-107 |

## Instrumentation

Все числа снимаются журналами на обоих устройствах, выгружаются вручную и сводятся по `sessionId` (`INV-7`, `A-8`); в приложении нет ни аналитики, ни crash reporting.

| Событие журнала | Что доказывает | Где читается |
|---|---|---|
| `session_start` | `OKR-4`: начало сессии | `primary` |
| `first_frame` | `OKR-4`: первый кадр получен на руле | `companion` |
| `reconnect` | `OKR-1`: ручное переподключение на поездку | `primary` |
| `link_state` переходы `connecting/live/lost/ended` | `R3`: состояние связи видно и меняется по факту | `primary` |
| `frame_age` (раз в 10 с) | `R3`: возраст последнего кадра виден | `companion` |
| `telemetry_rate` (за минуту) | `R4`: не ниже 1 Гц на 30-минутной поездке | `primary` |
| `unknown_type`, `bad_version`, `oversize`, `fragment_timeout` | Совместимость версий и целостность bulk | `primary` и `companion` |
| `pair_result`, `pair_proof_result` без PIN и ключей | `G3`: подтверждение пары и закрытие окна | `primary` |

| Замер | Полоса Passable | Как снимается |
|---|---|---|
| `OKR-1` доля поездок без ручного переподключения | 80% | одна выборка из 20 поездок и 20 холодных стартов (решение 2026-12-10), событие `reconnect` на поездку (E01-REQ-96) |
| `OKR-4` старт сессии до первого кадра | 8 с; обязательный минимум Good 4 с | 20 холодных стартов, `session_start` из журнала `primary` и `first_frame` из журнала `companion`, пересчёт по `time_sync` (E01-REQ-97, E01-REQ-104) |

**Что проверяется на JVM, а что требует двух телефонов.**

| Только JVM или хост-сборка | Только два физических устройства по adb | И то и другое |
|---|---|---|
| `gradlew.bat assembleDebug`, `test`, `lint` (G1) | Bond и шифрование линка, `GATT_INSUFFICIENT_ENCRYPTION` (G3) | Автоподключение и реконнект: loopback в CI, реальный BLE на стенде |
| Golden-векторы, round-trip, границы длин, неизвестные тип и major (G2) | Восстановление пары после перезагрузки обоих телефонов без PIN | Состояние связи и возраст кадра |
| Фрагментация и сборка на loopback, таймаут 400 мс | Три отказа PIN и закрытие окна сопряжения | Поток 1 Гц: тайминг на loopback, реальная частота в журнале |
| Приоритеты очереди (CONTROL обгоняет STREAM) | Отзыв special access на конкретной прошивке | Журнал: формат на JVM, содержимое на стенде |
| Вывод ключа HKDF/PBKDF2, `proof` и `pair_proof` | «Закончить поездку»: `ride_control(end)` и остановка потока; `FLAG_KEEP_SCREEN_ON`, `dumpsys power` без удержанных wakelock'ов | `OKR-1` и `OKR-4` на 20 поездках и 20 холодных стартах, файлы журналов сведены по `sessionId` |
| Скан-сканер запретов `:protocol` и `Build.VERSION` вне `platform/` | Онбординг на Android 8 без крашей на несуществующих API | — |

Ничего не поставляется в `companion` без прогона по чек-листу на физическом устройстве (`AGENTS.md`).

## Seams

| Другая сторона | Что нужно эпику | Кто владеет | Что делает эпик, когда недоступно |
|---|---|---|---|
| `E02` Ride screen | Потребляет `telemetry` и `position`, показывает возраст кадра и состояние конца поездки | `epic-e02-ride-screen` | Эпик отдаёт поток и состояние связи; метка stale, вёрстка и экранная кнопка конца поездки — не его работа |
| `E03` Map and position | Потребляет `position`; резервный приёмник и «нет карты» живут там | `epic-e03-map-and-position` | `position` идёт 1 Гц независимо от того, рисует ли его кто-то |
| `E04` Notification zone | Онбординг special access и типы `notification`/`icon` в реестре | `epic-e04-notification-zone` | Без доступа `primary` просто не создаёт мост уведомлений; связка не страдает |
| `E05` Media remote | Тип `media_command` и `ack` в реестре, канал команд | `epic-e05-media-remote` | Канал и `ack` готовы; селектор сессии — работа `E05` |
| `E06` Companion internet | Ничего: `INV-1` и `INV-16` запрещают сеть в кадре | `epic-e06-companion-internet` | Ничего не деградирует |
| Android BLE GATT и системный bond | Соединение, MTU, подписки, шифрование | ОС | Права характеристики объявлены, кодом не обходятся; при отсутствии шифрования `primary` молчит |
| Android `NotificationListenerService` | Список включённых слушателей | ОС и райдер | Special access показывается как явное состояние |
| Android `MediaSessionManager` | Ничего в этом эпике | ОС и сторонние плееры | Не используется |
| Стенд `A-8` и журналы сессии | Замеры `OKR-1` и `OKR-4` | тестировщик, вручную | Эпик не готов: полосы не сняты |

Контракт `:protocol` публичен внутри сборки и меняется только новым типом кадра в пределах major 1 (`AD-5`, `ADR-005`); смена масштаба поля или переиспользование байта — новый major.

## Product specifics

### Consumer product

Райдер видит приложение впервые в онбординге — на улице, в перчатках, и решает за минуту, доверять ли ему. Эпик задаёт три правила тона, `E02` их наследует: состояние связи называется состоянием связи, а не кодом ошибки; отказ в доступе говорит, что именно райдер теряет («не увидите уведомления»), и что продолжает работать («связка и показатели работают»); сопряжение объясняется двумя шагами заранее (E01-REQ-80), потому что системный диалог и шестизначный PIN — разные экраны с разными кодами.

Платформа одна — Android, iOS вне выреза (`OQ-3`). Монетизации в эпике нет, всё бесплатно (`OQ-4`). Уведомления райдеру приходят только через экраны приложения и ongoing-уведомление сервиса: пуш-уведомлений, маркетинговых сообщений и напоминаний нет.

## Changes to the parent

Решения владельца продукта от 2026-12-10 меняют PRD в четырёх местах; всё остальное он подтверждает без правок.

| Что | Было | Стало | Почему |
|---|---|---|---|
| Каталог кадров в Epic map, E01 | «каталог из 12 типов», последний `pair_reply (0x31)` | «каталог из 13 типов», добавлен `pair_proof (0x32)`: bulk, payload 28 байт — `sessionId` 4, `nonce` 8, tag 16; один раз на сессию сразу после `hello`; поток закрыт до подтверждения | `E01-OQ-1`: доказательство пары не влезает в 19-байтный `hello`, а `ADR-005` запрещает менять длину фиксированного кадра |
| Обоснование состава реестра в Epic map, E01 | «почему типов двенадцать, а не пять», «пара кадров сопряжения» | «почему типов тринадцать, а не пять», три кадра сопряжения | `E01-OQ-1`, `E01-OQ-3` |
| Как снимаются замеры, Problem and users | «журнал сессии на `primary` выгружает тестировщик» | «журналы сессии на обоих устройствах выгружает тестировщик, файлы сводятся по `sessionId`» | `E01-OQ-2`: `OKR-4` меряется меткой с `companion` |
| Список `Saved for this epic` в E01 | кадры, сопряжение, FGS, онбординг, одна пара | добавлены три пункта: `pair_proof` гейтит поток, «Закончить поездку» в уведомлении `primary`, журнал на обоих устройствах | `E01-OQ-1`, `E01-OQ-2`, `E01-OQ-5` |

`updated:` PRD поднят до 2026-12-10; требования `R1`..`R29` и инварианты `INV-1`..`INV-17` остались дословными. Счёт типов теперь задан PRD и контрактом эпика, а не прозой хребта; каталог и прозу хребта правит архитектор под те же тринадцать типов.

## Chunky story slice map

### Компоненты объёма

Каждая составляющая — проверяемый кусок работы, из которого режется история. «Без телефона» значит JVM, хост-сборка или loopback; «с телефоном» — прогон по `adb` на стенде `A-8`.

| ID | Что делается | R | INV | AD / ADR | Гейт | Без второго телефона | С двумя телефонами |
|---|---|---|---|---|---|---|---|
| C-1 | Wrapper, `settings.gradle.kts`, каталог версий, `build-logic`, три пустых модуля | — (открывает все) | INV-2 | AD-1, AD-2, AD-3 / ADR-001, ADR-002, ADR-003 | G1 | `gradlew.bat assembleDebug`, `test`, `lint`; version catalog; скан `:protocol` | Нет |
| C-2 | Каталог кадров v1: заголовок, тринадцать типов, 20 байт, bulk-фрагментация, приоритеты | R5 | INV-2 | AD-4, AD-5 / ADR-003, ADR-004, ADR-005 | G2 | Golden-векторы, round-trip, границы, неизвестные тип и major | Нет |
| C-3 | Совместимость и деградация версий: `hello`, диапазоны, «версии несовместимы» | R3 | INV-2, INV-5 | AD-5 / ADR-005 | G2 | Тест «старый получатель», несовместимые major | Телеметрия идёт между разными сборками |
| C-4 | Фрагментация bulk и сборка по `(type, messageId)` с таймаутом 400 мс | R5 | INV-2 | AD-4 / ADR-004 | G2 | Loopback с MTU 23: 150 байт собирается из 11 чанков по 14, потеря фрагмента отбрасывает кадр | Bulk-кадр в реальном GATT |
| C-5 | `FrameTransport`, `LoopbackFrameTransport`, одна очередь и три класса приоритетов | R4 | INV-1 | AD-4, AD-14 / ADR-004, ADR-014 | G1 | Тест приоритетов и коалесценции на JVM | Порядок кадров в журнале |
| C-6 | Сопряжение PIN и подтверждение пары: `pair_request`/`pair_reply`/`pair_proof`, вывод `pairingKey`, Keystore, гейт потока, три отказа | R1 | INV-12, INV-6 | AD-5, AD-6 / ADR-005, ADR-006 | G3 | Векторы HKDF/PBKDF2, `proof`, `pair_proof` и его отказ | Bond, `GATT_INSUFFICIENT_ENCRYPTION`, неверный PIN и тег, закрытие окна |
| C-7 | Автоподключение, backoff, состояние связи, возраст кадра, `time_sync` | R1, R2, R3 | INV-1 | AD-10, AD-14 / ADR-010, ADR-014 | OKR-1 | Loopback-прогон состояний и backoff | Выход из зоны, возврат, реконнект без действий |
| C-8 | Поток `telemetry` и `position` 1 Гц, дубль после реконнекта, действие «Закончить поездку» в уведомлении, стоп потока | R4, R5, R7 | INV-13 | AD-4, AD-7 / ADR-004, ADR-007 | OKR-4 | Тайминг 1 Гц и стоп на loopback | Реальная частота в журнале, первый кадр, конец поездки из шторки |
| C-9 | Журналы на обоих устройствах: один формат, общий `sessionId`, ротация, счётчики, ручная выгрузка, метки для OKR | — (мера OKR-1, OKR-4) | INV-7, INV-6, E01-INV-5 | AD-14 / ADR-014 | OKR-1 | Формат строки и отсутствие PII | Сводка двух журналов по `sessionId` на стенде |
| C-10 | Онбординг доступа: runtime-разрешения, special access, явные состояния, API-пол | — (INV-5) | INV-5, INV-11 | AD-11 / ADR-011 | OKR-4 | Тест `PermissionGateway` на API 26/29/31/34 | Онбординг на Android 8 и на 36, отзыв доступа |
| C-11 | Энергоконверт: два FGS, типы, wakelock ≤ 10 с, экран батареи, `autoConnect` вместо скана | — (держит OKR-1, OKR-4) | INV-1 | AD-10 / ADR-010 | OKR-1 | Проверка манифеста и lint | `dumpsys` услуг и wakelock'ов, Doze |
| C-12 | `hello`-рукопожатие: диапазоны версий, эффективная версия, проверка пары | R1, R3 | INV-2 | AD-5, AD-6 / ADR-005, ADR-006 | G2 | Декодер на неизвестный major | Поток после реконнекта без PIN |

Гейт `G3` и полосы `OKR-1`/`OKR-4` без двух телефонов не снимаются: loopback доказывает логику, но не ОС и не эфир.

### Первая история — `e01-s01-foundation`

Фундамент кладёт только она: без wrapper'а не запускается ни один гейт, поэтому это отдельная история, а не шаг внутри другой.

Что появляется в репозитории: `gradlew` и `gradlew.bat` с `gradle/wrapper/gradle-wrapper.properties` и `gradle-wrapper.jar`; `settings.gradle.kts` на Kotlin DSL с `pluginManagement { includeBuild("build-logic") }`, `dependencyResolutionManagement` с `repositoriesMode = FAIL_ON_PROJECT_REPOS` и `include(":protocol", ":primary", ":companion")`; `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`; `build-logic/` с тремя convention-плагинами (`velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`); три модуля с пустыми приложениями и общей `VelocompanionTheme`; `.gitignore` с `local.properties`, `*.jks`, `debug.keystore`.

Пины, которые обязаны попасть в каталог с первого коммита (`AD-2`, ADR-002): Gradle 9.8.1, AGP 9.4.1, Kotlin и плагин Compose 2.5.0, Compose BOM 2026.12.00, JDK 17 как toolchain и JVM target, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 у `:companion` и 29 у `:primary`. Версии AndroidX и `kotlinx-coroutines` фиксируются здесь же из результата разрешения зависимостей и попадают в каталог, а не в `build.gradle.kts`.

Состояние машины на 2026-12-09, которое история обязана обойти, а не переоткрывать: `java` и `gradle` не в `PATH`, поэтому все команды идут через `gradlew.bat`; JDK 17 (Temurin 17.0.19) уже лежит в `~/.gradle/jdks`, и `jvmToolchain(17)` разрешается без сети; `JAVA_HOME` указывает на JBR 21.0.10, и демон Gradle 9.x на 21 поддерживается, компиляция идёт toolchain'ом 17; Android SDK содержит platform `android-36` и build-tools 36.0.0, скачивание SDK не нужно; дистрибутива Gradle 9.8.1 в кэше нет, поэтому первая сборка скачивает его из `services.gradle.org`, и это требует сети.

Приёмка истории: `gradlew.bat --version` показывает 9.8.1; `gradlew.bat assembleDebug` собирает два debug APK без устройства; `gradlew.bat test` и `gradlew.bat lint` зелёные, `lint` без ошибок `NewApi`; в репозитории нет вызова `gradle` без `w`; `local.properties` не попал в git. Это и есть проверка `F-3`: тройка 9.8.1 / 9.4.1 / 2.5.0 либо сходится на этой машине, либо расхождение записывается в PR и становится новым решением архитектора.

### Истории

Девять историй; каждая заканчивается проверяемым результатом, а не слоем. Настройка сборки вынесена отдельной первой историей намеренно — без неё не запускается ни один гейт.

| Story | Результат одной строкой | Пути | REQ |
|---|---|---|---|
| `e01-s01-foundation` | Оболочка сборки: wrapper 9.8.1, каталог версий, `build-logic`, три пустых модуля; `assembleDebug`, `test` и `lint` зелёные (закрывает F-3) | подготовка к E01-UJ-1 | E01-REQ-01..15 |
| `e01-s02-frame-contract` | Каталог v1 и кодек в `:protocol`: тринадцать типов, 20 байт, фрагментация, golden-векторы (G2) | E01-UJ-2 (шаг 3) | E01-REQ-16..33 |
| `e01-s03-transport-queue` | Транспортный шов, loopback и очередь приоритетов: CONTROL обгоняет STREAM, STREAM коалесцируется | E01-UJ-3 (шаги 2-3) | E01-REQ-34..40 |
| `e01-s04-pairing` | Сопряжение по PIN и подтверждение пары `pair_proof`: поток открывается только после верного тега, три отказа закрывают окно (G3) | E01-UJ-1 (шаги 2-4), E01-UJ-4 (шаг 4) | E01-REQ-41..51, E01-REQ-98..101 |
| `e01-s05-link-session` | Автоподключение, backoff, состояние связи, возраст кадра, `hello` и `time_sync` | E01-UJ-1 (шаг 4), E01-UJ-2 (шаги 1-4), E01-UJ-3 | E01-REQ-52..62 |
| `e01-s06-telemetry-stream` | Поток `telemetry` и `position` 1 Гц, дубль после реконнекта, действие «Закончить поездку» в уведомлении и стоп потока | E01-UJ-2 (шаги 3-6) | E01-REQ-63..69, E01-REQ-105..107 |
| `e01-s07-onboarding` | Онбординг доступа и явные состояния отказа; экран поездки достижим при любом отказе | E01-UJ-1 (шаг 1), E01-UJ-4 | E01-REQ-70..81 |
| `e01-s08-energy-envelope` | Два foreground-сервиса с правильными типами, wakelock ≤ 10 с только на `primary`, экран батареи | E01-UJ-2, E01-UJ-3 | E01-REQ-82..89 |
| `e01-s09-journal-okr` | Журналы сессии на обоих устройствах и замер `OKR-1`/`OKR-4` на одной выборке 20 поездок и 20 холодных стартов | E01-UJ-2 (шаги 5-6), E01-UJ-3 (шаг 5) | E01-REQ-90..97, E01-REQ-102..104 |

**Матрица покрытия 100%.**

| Story | REQ | `INV` | `OKR` |
|---|---|---|---|
| `e01-s01-foundation` | E01-REQ-01..15 | E01-INV-1, INV-2, E01-INV-2 | — |
| `e01-s02-frame-contract` | E01-REQ-16..33 | INV-2, E01-INV-2 | — |
| `e01-s03-transport-queue` | E01-REQ-34..40 | INV-1 | — |
| `e01-s04-pairing` | E01-REQ-41..51, E01-REQ-98..101 | INV-12, INV-6, E01-INV-3 | — |
| `e01-s05-link-session` | E01-REQ-52..62 | INV-1, INV-2 | — |
| `e01-s06-telemetry-stream` | E01-REQ-63..69, E01-REQ-105..107 | INV-13, INV-5 | — |
| `e01-s07-onboarding` | E01-REQ-70..81 | INV-5, INV-11 | — |
| `e01-s08-energy-envelope` | E01-REQ-82..89 | E01-INV-4, E01-INV-1 | — |
| `e01-s09-journal-okr` | E01-REQ-90..97, E01-REQ-102..104 | INV-7, INV-6, E01-INV-5 | OKR-1 (E01-REQ-96), OKR-4 (E01-REQ-97, E01-REQ-104) |

Непокрытых требований нет: диапазоны `01..97` непрерывны и без пересечений, а решения 2026-12-10 добавили `E01-REQ-98..101` в `s04`, `E01-REQ-102..104` в `s09` и `E01-REQ-105..107` в `s06`; каждый новый номер привязан явно. Каждый связывающий инвариант эпика закреплён за историей: `INV-1` (s03, s05, s08), `INV-2` (s01, s02, s05), `INV-5` (s06, s07), `INV-6` (s04, s09), `INV-7` (s09), `INV-11` (s07), `INV-12` (s04), `INV-13` (s06), `E01-INV-1` (s01, s08), `E01-INV-2` (s01, s02), `E01-INV-3` (s04), `E01-INV-4` (s08), `E01-INV-5` (s09).

Определения готовности, которые София переносит в истории: история закрыта, когда её REQ проходят на своём уровне проверки (`jvm` или `device` из таблицы компонентов), `gradlew.bat test` и `gradlew.bat lint` зелёные через wrapper, новых литеральных версий вне каталога нет, в `:protocol` нет запрещённых импортов и нет журнала, а для `device`-историй в PR приложен вывод `adb` с обоих телефонов и файлы журналов обеих сторон, сведённые по `sessionId`.

## Open questions

Открытых вопросов нет: все шесть вопросов контракта закрыты решениями владельца продукта 2026-12-10.

| ID | Что решали | Решение |
|---|---|---|
| E01-OQ-1 | Где едет доказательство пары, если `hello` ровно 19 байт | Новый кадр `pair_proof` (`0x32`): bulk, payload 28 байт — `sessionId` 4, `nonce` 8, tag 16; один раз на сессию сразу после `hello`; поток закрыт до подтверждения; `hello` остаётся 19 байт (E01-REQ-98..101) |
| E01-OQ-2 | Где живут метки `companion` для `OKR-4` | `SessionJournal` на обоих устройствах, один формат, локальная запись, сводка по `sessionId`; `OKR-4` меряется по `first_frame` из журнала `companion`; в `:protocol` журнала нет (E01-REQ-102..104, `E01-INV-5`) |
| E01-OQ-3 | Одиннадцать или двенадцать типов | Тринадцать: двенадцать плюс `pair_proof` (`0x32`); PRD обновлён |
| E01-OQ-4 | Сколько поездок доказывают `OKR-1` | 20 поездок — та же выборка, что и 20 холодных стартов `OKR-4`; один свод по обоим OKR (E01-REQ-96) |
| E01-OQ-5 | Кто заканчивает поездку до `E02` | Действие «Закончить поездку» в уведомлении foreground-сервиса `primary`: шлёт `ride_control(end)` и гасит поток; экран `E02` не расширяется (E01-REQ-105..107) |
| E01-OQ-6 | Точные версии AndroidX и coroutines | Принято как ограничение: их пинит первая история, первая сборка требует сети для дистрибутива 9.8.1, `F-3` закрывается зелёным `G1` (`E01-AS-7`) |

## Assumptions

- **E01-AS-1 — `distributionSha256Sum` берётся с `services.gradle.org` в момент первой сборки** и прикладывается к PR вместе со строкой лога о загрузке дистрибутива (ADR-002).
- **E01-AS-2 — Первая сборка требует сети:** дистрибутива 9.8.1 нет в кэше, локальная проверка на 9.4.1 допустима, но зелёным гейтом не считается (ADR-002).
- **E01-AS-3 — Онбординг живёт в обоих приложениях:** сообщение о неподдерживаемом устройстве показывается и на `companion`, и на `primary`, по своему порогу API.
- **E01-AS-4 — У энергоконверта нет отдельного гейта в `E01`:** структурная проверка манифеста и `dumpsys` плюс эффект в `OKR-1`/`OKR-4` считаются достаточными, полноценный батарейный замер остаётся `G10` в `E02`, `E03`, `E06`.
- **E01-AS-5 — Девять историй — предложение, а не квота:** `s03` может слиться с `s02`, а `s09` — с `s06`, если София увидит в них один путь; покрытие REQ при этом не меняется.
- **E01-AS-6 — `stop`-состояние связи показывается текстом на карточке состояния,** а не отдельным экраном; конкретная вёрстка карточки — решение `E02` по месту, метка stale на значениях — тоже `E02` (`INV-8`, G4).
- **E01-AS-7 — Версии AndroidX и `kotlinx-coroutines` пинит первая история,** а сборка требует сети для дистрибутива Gradle 9.8.1; `F-3` закрывается фактом зелёного `G1`, отдельного решения по версиям не требуется (решение владельца 2026-12-10).
- **E01-AS-8 — Размер кадра в реестре считается с 4-байтным заголовком,** как у `ack` и `hello`: `pair_proof` — 32 байта при payload 28 байт, и он фрагментируется при `attPayload` меньше 32, на два чанка по `attPayload − 6` байт данных.


=== FILE: _bmad-output/arch-velocompanion/arch-velocompanion.md ===
---
title: "Velocompanion — архитектурный хребет инициативы"
template: arch-spine
label: "Architecture Spine"
version: 1.0.0
status: draft
created: 2026-12-09
updated: 2026-12-14
sources:
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - docs/product-concept.md
  - AGENTS.md
  - _bmad/config.toml
companions:
  - adr/ADR-001-modules-and-pure-protocol.md
  - adr/ADR-002-toolchain-and-wrapper.md
  - adr/ADR-003-protocol-purity-contract.md
  - adr/ADR-004-frame-format-and-20-byte-budget.md
  - adr/ADR-005-versioning-and-unknown-frames.md
  - adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - adr/ADR-007-primary-owns-ride-metrics.md
  - adr/ADR-008-media-session-bound-to-notification.md
  - adr/ADR-009-notification-zone-payload.md
  - adr/ADR-010-energy-and-foreground-services.md
  - adr/ADR-011-api-floor-and-guarded-paths.md
  - adr/ADR-012-tethering-is-os-owned.md
  - adr/ADR-013-map-tiles-over-own-http.md
  - adr/ADR-014-di-state-and-test-seams.md
---

# Velocompanion — архитектурный хребет инициативы

Документ уровня инициативы: он задаёт то, что два независимо собранных эпика могли бы сделать несовместимо, и молчит о том, что решает эпик. Читают: Sofia при нарезке историй E01..E06, разработчик E01 (он же кладёт wrapper и модули), затем E02..E06. Входы — [PRD инициативы](../prd-velocompanion/prd-velocompanion.md) (12 решений A-1..A-12, 11 решений OQ-1..OQ-11, 17 инвариантов, 29 требований), [концепция продукта](../../docs/product-concept.md), [правила репозитория](../../AGENTS.md).

Документ отвечает на десять обязательных вопросов инициативы: модули и сборка, кадры, шифрование, GPS, медиасессии, энергия, minSdk, тетеринг, центральная сцена и уведомления, сквозные вещи. Каждое неочевидное решение оформлено как `AD-n` с правилом и запретом, полное обоснование — в ADR рядом (`adr/ADR-0nn-*.md`). Решения владельца продукта и правки PRD/AGENTS.md учтены: расхождения сведены в [Contradictions and resolutions](#contradictions-and-resolutions), допущения — в [Assumptions](#assumptions). Матрица инструментов подтверждена первой собранной историей E01 (F-3 закрыт, ADR-002 приведён к фактам 2026-12-10). Два вопроса остаются открытыми и снимаются стендом, а не текстом: поведение BLE-PAN на старых прошивках (F-2) и поведение медиа-уведомлений сторонних плееров (F-4). Поэтому статус документа — `draft`, а контракт возврата — `partial`.

## Table of Contents

- [Context and inherited invariants](#context-and-inherited-invariants)
- [Coupling radar](#coupling-radar)
- [Design paradigm and boundaries](#design-paradigm-and-boundaries)
- [Invariants and decisions](#invariants-and-decisions)
- [Frame catalog v2](#frame-catalog-v2)
- [Consistency conventions](#consistency-conventions)
- [Stack](#stack)
- [Structural seed and operations](#structural-seed-and-operations)
- [Contract index](#contract-index)
- [Capability map](#capability-map)
- [Explicitly deferred decisions](#explicitly-deferred-decisions)
- [Contradictions and resolutions](#contradictions-and-resolutions)
- [Assumptions](#assumptions)
- [Open questions](#open-questions)

## Context and inherited invariants

Наследуется без переоткрытия:

| Что | Где | Как используется здесь |
|---|---|---|
| OKR-1 (поездки без ручного переподключения: 80 / 92 / 98 %) | PRD, Objective 1 | AD-10, AD-14: автопереподключение и журнал сессии как единственный источник замера |
| OKR-2 (p95 от сэмпла до отрисовки: 2000 / 1000 / 500 мс) | PRD | AD-4, AD-7: кадр телеметрии несёт `sampledAt`; AD-5: `time_sync` |
| OKR-3 (4 / 6 / 8 ч с включённым экраном, раскладка поездки, тетеринг включён) | PRD | AD-10, AD-12, AD-13 задают весь энергетический конверт |
| OKR-4 (старт до первого кадра: 8 / 4 / 2 с) | PRD | AD-6, AD-10: порядок онбординга, `autoConnect`, отсутствие скан-циклов |
| OKR-5 (p95 команда с руля → применение: 500 / 300 / 150 мс) | PRD | AD-8: путь `tap → GATT write no-response → TransportControls` |
| OKR-6 (p95 уведомление → показ: 3 / 2 / 1 с) | PRD | AD-9: фильтр на `primary`, один кадр на событие |
| INV-1, INV-2, INV-3, INV-4, INV-5, INV-6, INV-7, INV-8, INV-9, INV-10, INV-11, INV-12, INV-13, INV-14, INV-15, INV-16, INV-17 | PRD | Каждый `AD-n` ниже проверен против них; нарушений не найдено, две формулировки PRD требуют уточнения — см. [контракт противоречий](#open-questions) |
| A-1..A-12, OQ-1..OQ-11 | PRD | Считаются решёнными; новое решение не может их отменить молча |
| `minSdk` 26 / 29, BLE-only, имена primary/companion, без телеметрии, без аудио между устройствами | AGENTS.md | AD-2, AD-10, AD-11, AD-14 |

Общие существительные (Ride session, Device link, Telemetry frame, Ride metric, GPS source, Screen profile, Notification event, Media session, Tethering, Map tile, Pairing record) берутся из PRD дословно; ни один `AD-n` не вводит второго имени для того же понятия.

## Coupling radar

Проход по всем `Saved for this epic` из PRD. Выделены только сквозные сигналы — то, что пересекает больше одного эпика и потому не может быть решено внутри эпика.

| Сигнал из PRD | Сквозной шаблон | Где закрыт |
|---|---|---|
| E01: схема `:protocol` v2.1 (одиннадцать типов; v2.0 — десять), блок ≤20 байт, `ride_session` для `sessionId` поездки | Формат кадра, версия, реестр типов | AD-4, AD-5, ADR-015, [Frame catalog](#frame-catalog-v2) |
| E01: сопряжение — системный bond и одно нажатие | Порядок подключения, идентичность пира, автоподключение | AD-6, AD-10 |
| E01: foreground service на обоих, исключение из оптимизации батареи | Энергетический конверт и типы сервисов | AD-10 |
| E01: онбординг разрешений и состояния отказа | Матрица разрешений и деградаций | AD-11, [Consistency conventions](#consistency-conventions) |
| E02: stale через 3 с, одна раскладка и центральная сцена, контраст 7:1 | Политика свежести и правило «экран не блокируется» | AD-7, AD-10 |
| E02/E03: позиция только с `primary`, резерв только в режиме `minimal-fallback` | Владение метриками и изоляция источников | AD-7 |
| E03: векторную карту `companion` тянет сам | Шов style-источника, кэш, вес APK, GPU-риск на старом железе | AD-13 |
| E04: один жилец центральной сцены, 3 с или 8 с для звонка, фильтр только на `primary` | Конвейер уведомлений «фильтр → кадр → сцена» и приоритет сцены | AD-9 |
| E05: одна карточка на активное медиа-уведомление | Селектор сессии без списка | AD-8 |
| E06: BLE-тетеринг, «приложение только просит» | Владение сетью ОС, детект и деградация | AD-12 |
| E01..E06: замеры OKR без телеметрии | Локальный журнал сессии | AD-14 |
| E01..E06: тестирование без двух устройств | Транспортный шов и fake | AD-14 |

## Design paradigm and boundaries

**Парадигма.** Один владелец истины на устройство, однонаправленные кадры, никакой синхронизации состояния. `primary` — источник (поездка, метрики, уведомления, медиасессии); `companion` — рендерер и пульт, который не считает и не хранит ничего, кроме собственного экранного состояния. Общий контракт — единственный модуль, который знают оба, и он не знает ничего. Это не «два приложения с общим API», а «два приложения и словарь между ними»: любое состояние, которое понадобилось обеим сторонам, обязано быть либо в словаре (кадр), либо на одной стороне. Третьего пути нет — иначе появится вторая правда и INV-13/INV-15 развалятся.

Отсюда три границы, которые держат всю конструкцию:

1. **Граница байтов.** `:protocol` — единственное место, где существует кадр. В приложениях нет ни одного `ByteArray` с семантикой кадра: только `Frame` и `FramePayload` из `:protocol`. Характеристика принимает и отдаёт `Frame`, кодирование и раскодирование — в `:protocol`.
2. **Граница владения.** Метрики поездки, уведомления, медиасессии, сеть — `primary`. Раскладка и центральная сцена, карта, пульт — `companion`. Связь принадлежит обоим, но состоянием связи владеет `companion` (он клиент), а `primary` лишь отдаёт факт подписки.
3. **Граница платформы.** Все обращения к API, которых нет на `minSdk`, живут в пакете `platform/` каждого приложения и выходят наружу как возможность (`Capability`) или `Compat`-вызов, а не как `if (SDK_INT >= 33)` в фиче.

| Слой | `:primary` | `:companion` | `:protocol` |
|---|---|---|---|
| Платформа | GATT-сервер, `NotificationListenerService`, `MediaSessionManager`, `FusedLocation`/`LocationManager`, `ConnectivityManager`, FGS | GATT-клиент, `LocationManager` (резерв), MapLibre + HTTP за стилем, FGS | нет платформы |
| Приложение | сессия поездки, расчёт метрик, фильтр уведомлений, медиа-бридж, реконнект | экран, раскладка и центральная сцена, карта, пульт, реконнект | — |
| Контракт | `Frame`, `FrameCodec`, `Version` | то же | владелец |

Вероятностных компонентов (LLM, RAG, ML, статистических классификаторов) в системе нет ни в одном эпике: все решения детерминированы, поэтому раздел о границах AI не применим и не заводится. Это осознанно: фильтр уведомлений — это правила пользователя, а не модель.

```mermaid
flowchart TB
  subgraph P[":primary (app, minSdk 29)"]
    GPS[LocationSource]
    MET[RideSession + Metrics]
    NOTIF[NotificationBridge]
    MEDIA[MediaBridge]
    NET[NetworkProbe]
    SESS[RideSessionService FGS]
    GATT[GattServer + LinkSupervisor]
    JRN[SessionJournal]
  end
  subgraph X[":protocol (pure Kotlin JVM)"]
    FR[Frame + FrameCodec]
    VER[Version + Negotiation]
    CR[Crypto primitives]
  end
  subgraph C[":companion (app, minSdk 26)"]
    CLI[GattClient + LinkSupervisor]
    ST[RideState + CenterStage]
    MAP[MapScreen + MapStyleSource]
    ZONE[NotificationZone]
    REM[MediaRemote]
    FB[OwnFixSource fallback]
    CG[CachedTiles]
  end
  GPS --> MET --> GATT
  NOTIF --> GATT
  MEDIA --> GATT
  SESS --> MET
  MET --> JRN
  NET --> JRN
  GATT --> FR
  FR --> VER
  FR --> CR
  FR --> CLI
  CLI --> ST
  CLI --> ZONE
  CLI --> REM
  CLI --> FB
  ST --> MAP
  MAP --> CG
  MAP -->|HTTP, not :protocol| TILES[(tile server)]
  REM -->|media_command| GATT
```

Стрелка `MAP → tile server` нарисована намеренно вне `:protocol`: INV-16 запрещает тайлы на проводе, и диаграмма это фиксирует.

## Invariants and decisions

Нумерация `AD-1`..`AD-14` принадлежит этому документу; `ADR-0nn` — файлы-обоснования рядом. Ни один `AD-n` не отменяет решение PRD; где PRD требует уточнения, это сказано в тексте и в [Open questions](#open-questions).

### AD-1 — Three Gradle modules, two apps, one pure-Kotlin contract

- **Binds:** `E01` (создаёт), `E02`..`E06` (живут в нём).
- **Prevents:** третий модуль «на всякий случай», Android-типы в контракте, второй способ сериализации кадра, зависимость `:primary` ↔ `:companion`.
- **Rule:** сборка состоит ровно из трёх включаемых модулей: `:primary` — `com.android.application`, `:companion` — `com.android.application`, `:protocol` — `org.jetbrains.kotlin.jvm`. `:primary` и `:companion` не зависят друг от друга и не зависят от `:protocol` через `api`; оба видят его как `implementation`. Любой четвёртый модуль вводится только новым `AD-n`.
- **Why:** `:protocol` как JVM-модуль компилируется и тестируется без Android SDK и без эмулятора — это единственный способ прогнать кодек и криптографию в обычном `test`, а не в instrumented-тесте на двух телефонах.

Полное обоснование: [ADR-001](adr/ADR-001-modules-and-pure-protocol.md).

### AD-2 — Pinned toolchain, wrapper from the first story

- **Binds:** `E01`.
- **Prevents:** «у меня собирается, у тебя нет», второй источник версий Kotlin, сборка голым `gradle`, расхождение `minSdk` между приложениями, зависимость, которая молча требует `compileSdk` 37.
- **Rule:** wrapper Gradle 9.8.1 (`distributionSha256Sum=dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`; хеш `gradle-wrapper.jar` сверен отдельно), AGP 9.4.1 с флагами `android.builtInKotlin=false` и `android.newDsl=false`, Kotlin 2.5.0, плагин Compose 2.5.0, Compose BOM **2026.06.01** (Compose 1.11.4, material3 1.4.0, `minCompileSdk=35` — самый новый BOM, чьи метаданные проверены против 36), `core-ktx` **1.18.0**, `activity-compose` **1.13.0**, JDK 17 (`jvmToolchain(17)`, резолвится foojay 1.0.0 из `settings.gradle.kts`), Build-Tools **36.0.0**, `compileSdk`/`targetSdk` **36**, `minSdk` 26 (`:companion`) и 29 (`:primary`). Версии живут в `gradle/libs.versions.toml` — на 2026-12-10 там всё, что реально подключено (единственное исключение — foojay в `settings.gradle.kts`, см. выше); в `build.gradle.kts` нет ни одной литеральной версии. Остальные пины закрепляет та история, которая подключает зависимость: корутины — s03, настройки (DataStore) — s09, MapLibre — E03; до этого их в каталоге нет. Сборка идёт только через `gradlew`/`gradlew.bat`. **Правило `compileSdk`: 36 держится до отдельного решения; зависимость с `minCompileSdk=37` в AAR-метаданных не берётся.** Оба флага AGP deprecated и уходят в AGP 10 вместе с legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`) — переход на встроенный Kotlin с переездом `:protocol` на KGP от AGP делается отдельным ADR, а не правкой каталога.
- **Why:** Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17 и поддерживает максимум API 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)). Тройка 9.8.1 / 9.4.1 / 2.5.0 — единственная, что попадает в «полностью поддерживаемый» прямоугольник всех трёх. BOM 2026.12.00 и `core-ktx` 1.19.x требуют `compileSdk` 37, поэтому стек подрезан под 36, а не наоборот: владелец продукта 2026-12-10 выбрал реальность вместо гонки за версией. Пара флагов AGP сохраняет KGP 2.5.0 единственным компилятором: встроенный путь принёс бы KGP 2.2.10 и два компилятора в одной сборке.

Полное обоснование, флаги, план выхода на AGP 10 и проверяемая сумма wrapper'а: [ADR-002](adr/ADR-002-toolchain-and-wrapper.md).

### AD-3 — `:protocol` purity contract

- **Binds:** `all`.
- **Prevents:** `android.*` в контракте, чтение часов внутри кодека, логирование из кодека, тест, который нельзя запустить без телефона.
- **Rule:** в `:protocol` запрещены: любые `android.*` и `androidx.*`, файловый и сетевой ввод-вывод, доступ к системе (часы, `Random` без инъекции, `Build`), логирование, `kotlinx.serialization` и любой рефлексивный сериализатор, `suspend`-функции и корутины. Разрешены: `kotlin-stdlib`, `java.nio.ByteBuffer`, `java.security`, `javax.crypto`, `java.util.zip` — всё есть и на JVM, и на Android 26+. Все функции — чистые; время, случайность и байты приходят аргументами и возвращаются значениями.
- **Why:** контракт, который нельзя случайно «улучшить» платформой, остаётся стабильным между двумя приложениями с разными `minSdk`. Плюс это делает `:protocol:test` единственным местом, где проверяется совместимость версий кадров, без устройств.

Полное обоснование: [ADR-003](adr/ADR-003-protocol-purity-contract.md).

### AD-4 — Frame is a 4-byte header plus a bounded payload; telemetry is exactly 20 bytes

- **Binds:** `E01`, `E02`, `E05`, `E06`.
- **Prevents:** кадр «на 300 байт, разберёмся на MTU 517», второй формат для телеметрии, рост кадра без решения, зависимость от поднятого MTU.
- **Rule:** кадр — `[version:1][type:1][seq:1][flags:1][payload:0..N]`, little-endian. `telemetry` и `position` — ровно 20 байт и не зависят от MTU. `media_command`, `ack`, `ride_control`, `hello`, `time_sync`, `ride_session` — до 20 байт. Кадры `notification`, `media_metadata`, `icon` — «bulk»: передаются целиком, если согласованный ATT payload ≥ их длины, иначе режутся на кадры по 20 байт, из которых 6 служебных (4 общего заголовка + 2 фрагментных), то есть 14 байт данных при MTU 23. Ни один кадр не превышает 180 байт.
- **Why:** R5 ограничивает телеметрию 20 байтами (A-4 — «под MTU по умолчанию», то есть ATT payload 20 при MTU 23). Именно 20 байт, а не «примерно», — это ровно бюджет: 4 заголовка + скорость 2 + дистанция 4 + время 4 + `sampledAt` 4 + заряд 1 + статус 1.

Полное обоснование и раскладки: [ADR-004](adr/ADR-004-frame-format-and-20-byte-budget.md), [Frame catalog v2](#frame-catalog-v2).

### AD-5 — Version lives in every frame; unknown type is ignored, unknown major is negotiated

- **Binds:** `E01`, `all`.
- **Prevents:** падение на неизвестном кадре, «тихая» смена семантики поля, вторая версия протокола в одном кадре, разные представления о совместимости у двух приложений.
- **Rule:** `version` — старший ниббл major, младший minor (`0x20` = 2.0, `0x21` = 2.1). В пределах major разрешено только добавлять новые типы, новые значения перечислимых полей и новые биты в `flags`; переиспользовать байт, менять масштаб поля или длину фиксированного кадра запрещено. Отсюда правило: **новый смысл — новый тип, а не выросший старый**. **v2.1 (2026-12-16, ADR-015)** — аддитивное изменение: одиннадцатый тип `ride_session` (`0x22`, 12 байт) с `sessionId` поездки; раскладки v2.0 не изменились, новые сборки объявляют в `hello` диапазон `2.0..2.1`, кадры v2.0 остаются валидными, получатель v2.0 отбрасывает `ride_session` как неизвестный тип. Получатель обязан: неизвестный `type` — отбросить и посчитать; неизвестное значение `event` — трактовать как безопасный дефолт (`posted`); неизвестный major — отбросить кадр и не более одного раза в 5 с отправить `hello` с диапазоном поддерживаемых версий. Если диапазоны не пересекаются, `companion` показывает явное состояние «версии несовместимы» и не блокирует экран поездки (INV-5, INV-9). Кадр без распознанной версии не доходит до бизнес-логики: `FrameCodec.decode` возвращает `UnsupportedVersion`/`UnknownType`, а не бросает исключение в GATT-callback. **V1 (`0x1x`) не поддерживается:** удаление трёх кадров сопряжения — ломающее изменение, поэтому major поднят до 2 (2026-12-14), а не спрятано в minor.
- **Why:** INV-2 требует отбросить кадр без версии; «без версии» и «версия не наша» — один и тот же код решения, поэтому проверка структурная, а не договорная.

Полное обоснование: [ADR-005](adr/ADR-005-versioning-and-unknown-frames.md).

### AD-6 — Pairing is the Android system bond; the app checks identity and never runs a second ceremony

- **Binds:** `E01`, `all`.
- **Prevents:** per-frame AES-GCM, который не влезает в 20 байт; приложенческий PIN поверх системного; окно сопряжения, счётчик попыток и состояния WrongPin/WindowClosed; `pair_request`/`pair_reply`/`pair_proof`; `pairingKey`, ECDH и PBKDF2 в приложении; `createBond()` со стороны `companion` без действия райдера; перезапись существующей записи парой с другим адресом; мёртвая кнопка «ищу».
- **Rule:** единственная аутентификация — LE Secure Connections с bond на уровне ОС (INV-20): характеристики кадров объявлены с `PERMISSION_READ_ENCRYPTED_MITM` / `PERMISSION_WRITE_ENCRYPTED_MITM`, поэтому ОС отказывает в доступе до шифрования (INV-12 выполняется структурно), а ключи живут в стеке Bluetooth и приложению недоступны (INV-6 по построению). Приложение не выводит собственных ключей и не проверяет HMAC. Вместо доказательства — проверка идентичности по фактам, **и это GATT read/write, а не нотификация**: адрес BLE-пира из соединения (identity address после bonding) и `deviceId`, который пир **пишет** в `ANNOUNCE` (`[len][name ≤ 20][deviceId:8][schemaMajor:u8]`), сверяются с записью пары, а вердикт `primary` **отдаёт значением `IDENTITY`** (`[deviceId:8][status:u8][schemaMajor:u8]`: 0 ok, 1 pending, 4 version-mismatch, 5 peer-identity-mismatch), которое `companion` **читает** и проверяет против своей записи. Причина записана в ADR-006: у чтения и записи есть колбэк, статус и системный повтор, у нотификации — нет, а после bond переподписка `CCCD` на части стеков не встаёт: в 0.3.4 это дало симметричный таймаут «не ответил на рукопожатие» на обоих телефонах. Поэтому идентичность и «подключено» не зависят ни от `hello`/`ack`, ни от подписки на кадры; `hello` остаётся кадром согласования версий в потоке данных. Таймаут — на GATT-операцию (write/read/`CCCD`), 5 с и один повтор, затем «Не отвечает» с «Повторить»/«Забыть пару»; не вставшая подписка — отдельное «связь есть, но данные не идут» с кодом и повтором подписки, а не «рукопожатие не прошло». Порядок — **сначала GATT, потом bond**: `primary` рекламируется (service UUID + имя) и держит GATT-сервер; «Подключиться» на любом телефоне запускает поиск с прогрессом и секундами (R39, R40, R47); найденное устройство показывает `primary` с именем и адресом (R41), тап по нему вызывает `createBond()` на стороне `primary` (R42), системный passkey появляется на обоих, `companion` показывает «ждём подтверждения на основном телефоне» (R43). Подписка `CCCD` и запись в характеристики кадров до bond отклоняются ОС — это ожидаемо; после bond `companion` подписывается, а обмен `ANNOUNCE`→`IDENTITY` уже решает идентичность. При существующей записи — `autoConnect` к записанному адресу без диалогов (R51, R52); при её отсутствии запись создаётся из текущего bonded-пира. Незашифрованная поверхность — только `announce` (≤ 20 байт имени + `deviceId`, 1 запись в секунду до bond): она нужна для показа найденного устройства и как носитель фактов идентичности, а сам вердикт отдаётся по шифрованному чтению `IDENTITY`.
- **Why:** второй шестизначный код после системного путает райдера, а окно, счётчик отказов и персистентный `sessionId` дали три круга ревью и ни одной угрозы, которую bond не закрывает. Цена — адресная проверка слабее криптографической: она верит стеку ОС, поэтому подмена адреса (MAC spoof, скомпрометированный стек) не отличима. Для двух личных телефонов, которые райдер сопрягает сам, это приемлемо; при нескольких устройствах на пару или недоверенной ОС ответ — челлендж от `primary`, а не возврат PIN. Второй выбор — read/write вместо нотификации — платит лишним кругом GATT-операций и получает предсказуемость: операция либо ответила статусом, либо истекла по таймауту, и молчания «в эфир» больше нет.

Полное обоснование, таблица «что теряем / что приобретаем» и альтернативы: [ADR-006](adr/ADR-006-link-encryption-and-pin-bound-pairing.md); политика автоподключения — [ADR-010](adr/ADR-010-energy-and-foreground-services.md).

### AD-7 — `primary` owns ride metrics; position is a separate frame; fallback never becomes a metric; the fallback mode never switches itself

- **Binds:** `E02`, `E03`, `E06`.
- **Prevents:** скорость, посчитанная на `companion`; склейка двух источников позиции; автоматическое включение `minimal-fallback`; «прыжок» карты при возврате связи.
- **Rule:** скорость, дистанция и время сессии считаются только на `primary` и приходят в `telemetry`; `companion` их только отображает. Средняя скорость на `companion` — это `distance / elapsed` из принятых кадров, максимум — максимум принятых мгновенных скоростей; оба значения помечены как производные от данных `primary` (это агрегация отображения, а не измерение). Позиция приходит отдельным кадром `position` 1 Гц. Пока связи нет, `companion` показывает собственную позицию только в **режиме деградации `minimal-fallback`** и только как позицию: скорость, время и дистанция остаются помеченными stale, из собственного фикса не выводятся (INV-14, INV-15). Режим не включается автоматически ни при потере связи, ни при её возврате: это состояние райдера, а не сети. `companion` показывает неблокирующую полосу «связи нет · N с» с одной кнопкой «Минимальный + свой GPS»; нажатие включает режим, повторное — выключает.
- **Why:** INV-13/INV-15 запрещают смешивание источников, а автовключение режима сделало бы резервный фикс видимым всегда — то есть превратило бы резерв в основной источник. Полоса вместо диалога держит INV-9; отдельного «профиля экрана» больше нет (R8: одна раскладка плюс настройки райдера), поэтому `minimal-fallback` — именно режим деградации, а не профиль.

Полное обоснование, включая гистерезис и правила «без прыжка»: [ADR-007](adr/ADR-007-primary-owns-ride-metrics.md).

### AD-8 — The media remote controls the session that owns the active media notification, and owns one center-stage slot

- **Binds:** `E05`.
- **Prevents:** список сессий в UI, «выбранный плеер» в настройках, `MediaController` на `companion`, `MediaSessionManager.getActiveSessions` как способ показать варианты, исчезновение плеера от паузы, второй блок плеера рядом с уведомлением.
- **Rule:** `primary` держит `NotificationListenerService` и на каждое медиа-уведомление берёт `Notification.EXTRA_MEDIA_SESSION` → `MediaSession.Token` → `MediaController(context, token)`; контроллер валидируется по `packageName == sbn.packageName` и удерживается открытым с `Callback` до `onSessionDestroyed`. Это единственный «активный» контроллер; `companion` о нём знает только через `media_metadata` и посылает `media_command`, который `primary` применяет через `TransportControls`. `getActiveSessions(listenerComponent)` разрешён только как резолвер контроллера для пакета того же уведомления, когда токен отсутствует, и никогда не влияет на UI. **Видимость определяется активностью сессии, а не воспроизведением:** пока сессия жива, плеер на экране в одной из двух форм — полная карточка или полоска `media-strip`; через 8 с без касания полная карточка сворачивается в полоску (R35), касание полоски разворачивает её на 8 с (R36), пауза меняет только иконку кнопки (R34). Полоска — не жилец центральной сцены: она живёт вместе с метриками и скрывается, когда сцену занимает полноразмерная карточка. Плеер уходит с экрана только при уничтожении сессии или снятии медиа-уведомления; нет сессии — состояние «нет активного плеера» по запросу (R29), кнопки неактивны. Данные для обеих форм — подмножество `media_metadata` (`title`, `artist`, `state`), нового кадра нет.
- **Why:** R28 и INV-17 формулируют одно и то же требование с двух сторон: сессия выбирается не пользователем, а активным уведомлением. Токен из уведомления — единственный публичный способ узнать «ту самую» сессию, не показывая список. R34..R36 и INV-18 добавляют второе измерение: у сцены один слот, поэтому плеер и уведомление не соседствуют, а уступают друг другу целиком.

Полное обоснование, включая задержку, формы и деградацию без доступа: [ADR-008](adr/ADR-008-media-session-bound-to-notification.md).

### AD-9 — The center stage carries one notification at a time: a verdict, a short text and a cached app icon — nothing else

- **Binds:** `E04`.
- **Prevents:** передачу `Notification` целиком, `EXTRA_MESSAGES`, `contentIntent`, `largeIcon`, контактов и картинок; фильтрацию на `companion`; настройку фильтра с руля; отмену уведомления с руля; два элемента в центральной сцене.
- **Rule:** отдельной «зоны уведомлений» нет — уведомление занимает **центральную сцену**, где одновременно стоит ровно один элемент (INV-18): приоритет `call` → `notification`/`missed_call` → `media` → `metrics`, проигравший скрывается целиком. Сцена налезает на полосу карты не больше 27% её высоты и никогда не закрывает точку положения и атрибуцию (INV-19, R14). Фильтр (все приложения / только звонки / избранные) применяется на `primary` до отправки: отфильтрованное не пересекает границу устройств вовсе; на `companion` фильтр **только для чтения** — значение берётся из `verdict` последнего дошедшего кадра, переключателей нет, кадра настроек в v1 нет и не будет (R17). В кадр попадают: тип события (`posted`, `updated`, `removed`, `missed_call`, `call`), вердикт фильтра, `notifId`, `iconId`, отправитель (≤ 20 байт UTF-8) и текст (≤ 96 байт UTF-8), обрезанный по границе code point. Иконка приложения один раз на пакет передаётся кадром `icon` как монохромный битмап 16×16 (32 байта) с `packageDigest`; `companion` кэширует по `(packageDigest, iconId)`, а при отсутствии рисует глиф — первую букву **отправителя** (он есть всегда), при пустом отправителе нейтральный колокол; из `packageDigest` букву не построить. Карточка держится 3 с (R16), следующая встаёт на её место, глубина очереди 5, переполнение — «+N ещё»; пропущенный звонок — 8 с и затем чип в статус-строке (R18, R32). Верхний уровень приоритета (`call`, 900) опирается на аддитивное значение `event = call` (5), добавленное 2026-12-11: раскладка кадра не меняется, major не растёт (AD-5), а читатель, не знающий значения, трактует его как `posted` и показывает карточку на 800 — деградация безопасная. `primary` выставляет `call` только при `category == CATEGORY_CALL` **и** подтверждении (`AudioManager.mode == MODE_RINGTONE` или `fullScreenIntent != null`); при неопределённости остаётся `posted`. `companion` использует `call` только для приоритета 900 и ничего из него не выводит: ни ответа, ни сброса, ни длительности. Пропущенный звонок определяется по категории уведомления (`Notification.CATEGORY_MISSED_CALL`), без `READ_CALL_LOG`. Кадров, отменяющих уведомление на `primary`, в реестре нет: свайп на `companion` локальный (A-5, R19).
- **Why:** INV-4/INV-18/INV-19 — одно правило раскладки: уведомление живёт только в сцене, в сцене никогда не два элемента, сцена не съедает карту. Из этого следует, что `notification`, `icon` и `media_metadata` конкурируют за один слот с приоритетом, а не раскладываются по разным местам — именно поэтому сцена однослотовая в архитектуре, а не только в вёрстке. Минимизация полезной нагрузки решает приватность, эфир (127 байт вместо килобайтов) и предсказуемость (≤ 3 с на p95).

Полное обоснование, включая предел текста (149 байт при потолке 180) и глиф: [ADR-009](adr/ADR-009-notification-zone-payload.md).

### AD-10 — Energy envelope: one foreground service per app, two types, no dataSync, no long wakelocks

- **Binds:** `E01`, `E02`, `E06`.
- **Prevents:** `dataSync`, `PARTIAL_WAKE_LOCK` без таймаута, `SCREEN_BRIGHT_WAKE_LOCK`, непрерывный скан BLE, постоянно включённый GNSS на `companion`.
- **Rule:**

| Что | `primary` | `companion` |
|---|---|---|
| Сервис | `RideSessionService`, FGS | `CompanionLinkService`, FGS |
| `foregroundServiceType` | `connectedDevice|location` | `connectedDevice` (плюс `location` только пока активен резервный фикс) |
| Разрешения FGS (API 34+) | `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_LOCATION` | `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_LOCATION` (guarded) |
| Уведомление сервиса | ongoing, канал `LOW`, состояние поездки и связи, **действие «Закончить поездку»** | ongoing, канал `LOW`, связь и заряд |
| Wakelock | `PARTIAL` ≤ 10 с только на: сброс журнала, серию медиа-команд, первый обмен после подключения | не берётся |
| Экран | — | `FLAG_KEEP_SCREEN_ON` на экране поездки, яркость из настроек |
| Doze | FGS держит сессию; исключение запрашивается переходом в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` не объявляется (решение владельца продукта 2026-12-09) | то же |
| BLE | GATT-сервер + реклама (service UUID + имя) только пока живёт сервис и нет связи; согласования MTU нет — `attPayload` = 20 (история 1.5) | GATT-клиент; `autoConnect=true` по записанному адресу как основной путь; скан — до первого результата; повторные окна 10 с / пауза 60 с — политика истории 1.5 (ADR-010) |
| GNSS | `HIGH_ACCURACY`, интервал 1000 мс, `minUpdateInterval` 500 мс | выключен, кроме режима `minimal-fallback` при отсутствии связи |
| Карта | — | рисуется всегда, полоса 30% (R33); без сети — явное «нет карты» (A-7); 15 fps при движении, 5 fps в покое, стоп при выключенном экране |

**Автоподключение (R51, R52).** Инициатор — `companion` (GATT-клиент). Есть запись пары: `connectGatt(address, autoConnect = true)` сразу, без скана и нажатий. Разрыв: повторы 1, 2, 4, 8, 15 с (потолок 15 с), ±20 % джиттера, одновременно одна попытка. Три неудачи или 30 с без связи — окно скана по service UUID (и адресу, если известен): повторные окна 10 с, пауза 60 с и максимум три окна подряд — **политика истории 1.5**, в текущем транспорте скан идёт до первого результата. Стабильные 30 с сбрасывают расписание на 1 с. Bluetooth выключен — попыток нет, состояние «Bluetooth выключен», на «Подключиться» системный запрос включения (R45), при включении попытка сразу; нет разрешений — «Подключиться» запрашивает их (R44), постоянный отказ ведёт в настройки (R46). Поездка окончена или приложение в фоне дольше 10 минут — попытки останавливаются. Шторм исключается тремя правилами: одна попытка в полёте, скан не запускается вместе с `connectGatt`, бюджет скана ≤ 10 с на 60 с (бюджет — история 1.5). Реклама `primary` включается только пока сервис жив и связи нет, и не чаще одного включения в 15 с.

`dataSync` не используется нигде: с Android 15 этот тип ограничен 6 часами в сутки и вызывает `Service.onTimeout`, а поездка в 6 часов — целевой сценарий OKR-3 ([поведение Android 15](https://developer.android.com/about/versions/15/behavior-changes-15#datasync-timeout)).

**Орган конца поездки в E01.** Кнопка «закончить» появляется только в E02, но R7 требует остановки потока уже в E01. Поэтому `RideSessionService` несёт в своём уведомлении действие «Закончить поездку»: нажатие останавливает поток `telemetry`/`position` на `primary` (R7) и отправляет `ride_control(action=4 end)` на `companion`, чтобы тот очистил живые значения (R6) и не показывал их как stale. Это действие в уведомлении, а не экран: вёрстка E02 его не касается и не обязана его дублировать. Энергоконверт не меняется — новых разрешений, типов сервиса и wakelock'ов не появляется.
- **Why:** бюджет OKR-3 — 4–6 часов с включённым экраном. При батарее 3000 мА·ч (≈ 11,4 Вт·ч) типичный сценарий даёт ≈ 1,7 Вт (6,7 ч), худший — ≈ 2,6 Вт (4,4 ч). Экран 5–5,5″ на 70 % яркости — уже 1,0–1,3 Вт. Значит «Passable» (4 ч) держится даже в худшем случае, а «Good» (6 ч) — только в типичном: отсюда 1 Гц кадры, балансный интервал соединения, выключенный GNSS на `companion`, карта без перерисовки в простое и векторная карта с отдельным замером (AD-13).

Полное обоснование: [ADR-010](adr/ADR-010-energy-and-foreground-services.md).

### AD-11 — One API-floor façade; `SDK_INT` lives only in `platform/`

- **Binds:** `all`.
- **Prevents:** `if (Build.VERSION.SDK_INT >= 33)` в каждом ViewModel, «забыл гард» на API 26, четыре разных способа спросить одно разрешение.
- **Rule:** `Build.VERSION.SDK_INT` и `Build.VERSION_CODES` разрешены только в файлах пакета `platform/` своего приложения. Наружу `platform/` отдаёт: `PlatformCapabilities` (флаги возможностей), `PermissionGateway` (запрос и состояние), `ServiceCompat.startForeground`-обёртку, `NotificationCompat`-билдер, `PendingIntent`-фабрику (`FLAG_IMMUTABLE` всегда). Фича видит `Capability.Granted/Denied(reason)/Unavailable` и не знает, на какой версии она живёт. Границы: 26 — база (`companion`, без гардов), 28 — StrongBox (необязательно), 29 — `startForeground(..., type)`, scoped storage (`primary` база), 31 — runtime `BLUETOOTH_*`, обязательный `FLAG_IMMUTABLE`, 33 — `POST_NOTIFICATIONS`, 34 — обязательный `foregroundServiceType` и permissions, 35 — edge-to-edge по умолчанию, лимит `dataSync`, 36 — целевая.
- **Why:** INV-11 требует остановить онбординг на устройстве ниже порога; если версия размазана по коду, порог проверяется в десяти местах и один раз обязательно неправильно. Один фасад — один тест.

Полное обоснование: [ADR-011](adr/ADR-011-api-floor-and-guarded-paths.md).

### AD-12 — Tethering belongs to the OS and the user; the app only detects and guides

- **Binds:** `E06`, `E03`.
- **Prevents:** `BluetoothPan`/`TetheringManager` через рефлексию, программное включение точки доступа, IPC по Wi-Fi, «тихое» включение тетеринга.
- **Rule:** приложение не вызывает непубличные API (включая `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`) и не поднимает хотспот (R26). Оно делает три вещи: (1) определяет состояние сети через `ConnectivityManager.registerDefaultNetworkCallback` и `NetworkCapabilities` (`TRANSPORT_BLUETOOTH`, `TRANSPORT_WIFI`, `NET_CAPABILITY_VALIDATED`); (2) показывает карточку настройки с переходом в `Settings.ACTION_TETHER_SETTINGS` на `primary` и текстовой инструкцией на `companion`; (3) отображает явные состояния `Unknown / Off / Up / NoUpstream / Dropped` и деградирует карту в «нет карты» (A-7, INV-5). `primary` не передаёт тайлы и не проксирует HTTP: сеть приходит на сетевом уровне, тайлы идут по сети `companion` (R27, INV-16).
- **Why:** в публичном SDK Android нет API, чтобы поднять BLE-тетеринг или инициировать PANU-подключение; `BluetoothPan` и `TetheringManager` — `@hide`/`@SystemApi`. Любой обход — рефлексия в непубличные интерфейсы, что ломается на обновлении и запрещено политикой Play. Значит R25 («выбирает тетеринг первым») выполняется как «предпочитает и объясняет», а не как «включает».

Открытый риск, который кодом не закрывается: поднимается ли PANU на старых прошивках без приложения — [Open questions](#open-questions), F-2. Формулировка R25 («выбирает тетеринг первым») приводится к «предпочитает и объясняет» отдельной правкой PRD; архитектура от этого не меняется (C-2 закрыт внешней правкой). Полное обоснование: [ADR-012](adr/ADR-012-tethering-is-os-owned.md).

### AD-13 — Vector map on MapLibre Native, fetched by the companion's own HTTP

- **Binds:** `E03`, `E06`.
- **Prevents:** тайлы в `:protocol`, ключ провайдера в git, карта, которая вечно грузится при отсутствии сети, «серый экран» вместо явного состояния, `WebView` с веб-картой на старом телефоне.
- **Rule:** рендерер — **MapLibre Native Android** (`org.maplibre.gl:android-sdk` 13.8.0), только в `:companion`. Стиль передаётся **style URL**, а не слоями в коде: шов — `MapStyleSource` (`styleUrl`, `attribution`, `requiresKey`, `cacheLimitMb` = 200) и `MapStyleConfig`, который выбирает dev-источник или prod-источник. Для разработки и тестов — публичный демо-стиль MapLibre (`https://demotiles.maplibre.org/style.json`, проверен 2026-12-09: без ключа и регистрации, векторный источник, но это карта стран и границ, а не улиц — годится для рендера, жестов и позиционирования, не для городской навигации; аттрибуция обязательна). Для продукта — keyed style URL из `local.properties`/окружения в `BuildConfig`, в репозиторий не попадает; провайдер пока не назван (F-1 сужен, не закрыт). Сеть — только своя, на `companion` (R27): не более 2 параллельных запросов, `Cache-Control` уважается, кэш тайлов и глифов — дисковый LRU 200 МБ, при отсутствии сети только кэш, состояния `Ready / NoNetwork / NoKey / QuotaExceeded / NoTile` с последним сохранённым кадром (A-7, INV-5). Аттрибуция видна всегда.
- **Вес и риск.** Закладываем AAR ≈ 17,9 МБ со всеми ABI; при ABI-split ожидается ≤ 6 МБ прироста к APK на один ABI (arm64-v8a, armeabi-v7a), проверка — `apkanalyzer` в первой истории E03. Векторный рендер идёт на GPU, а `companion` — телефон 2017–2019 (AS-6): если замер в E03 не даёт 15 fps при движении или вклад карты превышает 0,45 Вт, включается **резервный растровый слой** (тот же `MapStyleSource`/`TileCache`, растровый источник в style URL) — это резерв с измеримым триггером, а не изначальный план.
- **Why:** INV-16 запрещает тайлы на проводе, R27 требует собственный HTTP, а владелец продукта 2026-12-09 выбрал векторную карту на MapLibre (тот же класс, что `maplibre-gl` 4.7.1 в вебе). Style URL держит стиль данными, а не кодом: смена провайдера или откат на растр не трогают ни транспорт, ни кэш, ни состояния.

Полное обоснование: [ADR-013](adr/ADR-013-map-tiles-over-own-http.md).

### AD-14 — Manual DI, `StateFlow`, sealed degradation states, local journals on both devices, and a loopback transport

- **Binds:** `all`.
- **Prevents:** Hilt/KSP в первом эпике, `LiveData`, диалоги ошибок поверх поездки, тесты, для которых нужны два телефона, логи с текстом уведомлений.
- **Rule:** DI — ручной контейнер `AppGraph` на приложение (конструкторная инъекция, без аннотационных процессоров). Состояние — `StateFlow` из репозиториев в `ViewModel`, один `RideUiState` на экран, события — однонаправленные. Ошибки и деградации — `sealed interface Degradation` с явным состоянием на экране, без блокирующих диалогов (INV-9). Логирование — `SessionJournal` **на обоих устройствах**, формат один и тот же: строка `wall|mono|device|sessionId|event|k=v…`, кольцевой файл 3 × 2 МБ с ротацией, только метаданные (тип кадра, `seq`, задержки, состояния связи, счётчики отбросов), никогда текст уведомлений; выгрузка — вручную через share-intent (INV-7, A-8). Файлы двух устройств сводятся по `sessionId`, а время приводится к одним часам по событиям `time_sync`: без этого OKR-4 («первый кадр получен» — метка на `companion`) и OKR-5 (нажатие на `companion` против применения на `primary`) не измерить. `sessionId` — случайное 64-битное число, которое `primary` выдаёт один раз на поездку и объявляет кадром `ride_session` (`0x22`, v2.1) до первого `telemetry` на каждом живом линке; `companion` его только принимает и не выводит из часов, телеметрии или записи пары (ADR-015). Журнал не переезжает в `:protocol`: он делает I/O и читает часы, а модулю это запрещено (AD-3); вместо переноса держим одну спецификацию `docs/journal-format-v1.md` и общий golden-line тест в обоих модулях. Тестируемость — `FrameTransport` (`send(Frame)`, `incoming: Flow<Frame>`) с двумя реализациями: `BleFrameTransport` и `LoopbackFrameTransport` (два конца, задержка/потери/дубли), поэтому UI и репозитории тестируются без устройств. `:protocol` тестируется golden-векторами (hex-дампы кадров) в обычном `test`.
- **Why:** два приложения и три модуля — это меньше сорока биндингов; Hilt добавил бы KSP, версионную связку с Kotlin и время сборки, не решив ни одной задачи инициативы. Loopback-транспорт — единственный способ проверить stale, реконнект и очередь приоритетов в CI, где телефонов нет.

Полное обоснование: [ADR-014](adr/ADR-014-di-state-and-test-seams.md).

**Проверка решений по числовым OKR.** Ни одно решение не спорит с порогом; в таблице — арифметика, которая это подтверждает, и запас до «Passable».

| `AD-n` | Порог | Арифметика | Запас |
|---|---|---|---|
| AD-4 | OKR-2 p95 ≤ 2000 мс | кадр 20 байт = одна нотификация ≈ 1 интервал соединения (30–50 мс); ожидание тика ≤ 1000 мс; рендер ≤ 32 мс | ~1,1 с против 2 с |
| AD-5 | OKR-1 98 % без ручного переподключения | `hello` — один кадр 19 байт на переподключение, не более одного `hello` в 5 с | разрыв не добавляет шагов пользователю |
| AD-6 | OKR-4 ≤ 8/4/2 с; INV-12 | сопряжение — однократное, в холодный старт не входит; проверка идентичности — 1 обмен ≤ 100 мс, крипто-хендшейка нет | 1900 мс из 2000 свободны |
| AD-7 | OKR-2, INV-13..15 | 1 Гц + немедленный дубль `telemetry`/`position` при реконнекте; худший случай до первого значения ≈ 1 с | 2× до Passable |
| AD-8 | OKR-5 p95 ≤ 500 мс | UI 16 + очередь CONTROL 0 + интервал 50 + binder 40 + `ack` 50 ≈ 156 мс | 3× |
| AD-9 | OKR-6 p95 ≤ 3 с | ≤ 9 фрагментов подряд по 30–50 мс ≈ 0,3–0,5 с + callback (127-байтный `notification` при MTU 23) | 6× |
| AD-10 | OKR-3 4/6/8 ч | 11,4 Вт·ч: типично 1,7 Вт → 6,7 ч, худший случай 2,6 Вт → 4,4 ч | «Passable» в худшем случае, «Good» — в типичном |
| AD-12 | OKR-3 (замер с тетерингом) | PAN 0,2–0,4 Вт уже в бюджете AD-10 | бюджет не пересматривается |
| AD-13 | OKR-3, INV-16 | карта 0,2–0,45 Вт (вектор) уже в бюджете; замер и растровый резерв — в E03 | риск AS-6 с измеримым триггером |
| AD-14 | OKR-1..OKR-6 измеримы | журнал пишется на обоих устройствах; `sessionId` сводит файлы, `time_sync` приводит к одним часам | — |

## Frame catalog v2

Реестр — часть контракта `:protocol` (владелец E01). Раскладки ниже нормативны: смещение, тип, масштаб. Любое изменение — только новым типом (AD-5); длина фиксированного кадра не меняется никогда, поэтому новое поле — это новый тип, а не выросший старый.

С 2026-12-14 схема — **major 2**. v2.0 (первый байт `0x20`) появилась, когда сопряжение переехало на системный bond, три кадра `pair_request`/`pair_reply`/`pair_proof` были удалены, и старые сборки не должны молча разбирать новые. v1 не поддерживается: `hello` даёт явное «версии несовместимы» (INV-5, INV-9), а не тихий простой. V1 никогда не выпускался, поэтому мёртвый код совместимости не нужен. **С 2026-12-16 схема — v2.1** (ADR-015): аддитивно добавлен одиннадцатый тип `ride_session` (`0x22`, версия `0x21`), несущий `sessionId` поездки; раскладки десяти типов v2.0 не изменились, новые сборки объявляют диапазон `2.0..2.1`, чтобы говорить со сборками 0.4.x на эффективной версии 2.0, а получатель v2.0 отбрасывает `ride_session` как неизвестный тип.

Заметка о составе реестра. В PRD (E01, «Saved for this epic») перечислены пять типов: `telemetry`, `notification`, `media_command`, `media_metadata`, `ack`. Реестр v2.0 содержал **десять** типов, v2.1 содержит **одиннадцать**; перечисляю списком, чтобы не считать по тексту:

1. `telemetry` (`0x01`) — метрики поездки, R9, R13;
2. `position` (`0x02`) — позиция на карте, R11, R12;
3. `ack` (`0x03`) — подтверждение команд и проверок;
4. `hello` (`0x04`) — версия, роль, `deviceId`, INV-2, R37;
5. `time_sync` (`0x05`) — общие часы для OKR-2 и OKR-5, R3;
6. `notification` (`0x10`) — центральная сцена, R14–R19;
7. `icon` (`0x11`) — иконка приложения, R15;
8. `media_metadata` (`0x12`) — трек, исполнитель, плеер, R21, R22;
9. `media_command` (`0x20`) — play, pause, next, previous, R20;
10. `ride_control` (`0x21`) — старт, пауза, продолжение, конец, R6, R7;
11. `ride_session` (`0x22`, v2.1) — `sessionId` поездки для журналов и OKR-1/OKR-4, ADR-015.

Пять типов добавлены к пяти из PRD: `position`, `hello`, `time_sync`, `ride_control`, `icon`. Кадров сопряжения больше нет: церемонию проводит Android (R37, R38, INV-20), а `pair_request`/`pair_reply`/`pair_proof` удалены решением OQ-14 от 2026-12-14 вместе со всем, что к ним относилось (PIN, окно, счётчик отказов, `pairingKey`). В v2.1 (2026-12-16, ADR-015) добавлен одиннадцатый тип `ride_session` `0x22`.

### Общий заголовок (4 байта, во всех кадрах)

| Смещение | Поле | Тип | Смысл |
|---|---|---|---|
| 0 | `version` | u8 | старший ниббл — major, младший — minor; v2.0 = `0x20`, v2.1 = `0x21` (v1 не поддерживается) |
| 1 | `type` | u8 | тип кадра из реестра |
| 2 | `seq` | u8 | счётчик отправителя, инкремент на кадр, переполняется |
| 3 | `flags` | u8 | b0 `FRAGMENT_START` (**«этот кадр — фрагмент серии»**, ставится на каждом фрагменте), b1 `FRAGMENT_MORE` (дальше есть данные), b2 `ACK_REQUESTED`, b3 `RESPONSE`, b4 `TRUNCATED` (строковое поле урезано лимитом кадра), b5..b7 зарезервированы (читать как 0, писать 0) |

### Реестр типов

| Type | Имя | Направление | Размер | Частота |
|---|---|---|---|---|
| `0x01` | `telemetry` | primary → companion | ровно 20 | 1 Гц (R4) |
| `0x02` | `position` | primary → companion | ровно 20 | 1 Гц |
| `0x03` | `ack` | оба | 7 | на команду |
| `0x04` | `hello` | оба | 19 | подключение, смена версии |
| `0x05` | `time_sync` | companion → primary → companion | 12 | 30 с и при реконнекте |
| `0x10` | `notification` | primary → companion | bulk ≤ 180 | на событие |
| `0x11` | `icon` | primary → companion | bulk 40 | раз на пакет |
| `0x12` | `media_metadata` | primary → companion | bulk ≤ 180 | на изменение |
| `0x20` | `media_command` | companion → primary | 6 | на нажатие |
| `0x21` | `ride_control` | оба | 5 | на действие |
| `0x22` | `ride_session` | primary → companion | ровно 12 | старт сессии и каждый новый Live (v2.1, ADR-015) |

### `telemetry` (0x01) — 20 байт

| Смещение | Поле | Тип | Масштаб |
|---|---|---|---|
| 4–5 | `speed` | u16 | 0,01 м/с (0…655,35 м/с) |
| 6–9 | `distance` | u32 | метры |
| 10–13 | `elapsed` | u32 | секунды движения (пауза не считается) |
| 14–17 | `sampledAt` | u32 | мс монотонных часов `primary` (переполнение ≈ 49,7 сут) |
| 18 | `batteryPrimary` | u8 | проценты, 255 = неизвестно |
| 19 | `status` | u8 | b0–b1 `gpsFix` (0 нет, 1 2D, 2 3D), b2 `gpsStale`, b3 `rideRunning`, b4–b7 зарезервированы |

Средняя и максимальная скорость в кадр не входят: средняя вычисляется как `distance / elapsed`, максимум — как максимум принятых `speed` (AD-7).

### `position` (0x02) — 20 байт

| Смещение | Поле | Тип | Масштаб |
|---|---|---|---|
| 4–7 | `lat` | i32 | 1e-7 градуса |
| 8–11 | `lon` | i32 | 1e-7 градуса |
| 12–13 | `speed` | u16 | 0,01 м/с |
| 14 | `accuracy` | u8 | дециметры (0…25,5 м) |
| 15 | `flags` | u8 | b0–b1 `fixQuality` (0 нет, 1 2D, 2 3D), b2 `ownFix` (фикс с `companion`), b3 `gapBefore` (перед этой точкой был разрыв) |
| 16–19 | `sampledAt` | u32 | мс |

Высота и курс в v1 не передаются: PRD не требует их ни одним требованием; появятся новым типом (E02/E03 при необходимости).

### Остальные кадры

| Кадр | Payload |
|---|---|
| `ack` (0x03) | `[ackedSeq:u8][status:u8][detail:u8]`; `status` 0 ok, 1 unknown-command, 2 not-ready, 3 rejected-by-state, 4 version-mismatch, 5 peer-identity-mismatch |
| `hello` (0x04) | `[protoMin:u8][protoMax:u8][role:u8][caps:u16][deviceId:8][appVersion:u16]`; `role` 1 primary, 2 companion. Ровно 19 байт, форма заморожена |
| `time_sync` (0x05) | `[t0:u32][t1:u32]`; `companion` шлёт `t0` = свои часы, `primary` возвращает `t0` и `t1` = свои; смещение считается по минимальному RTT из 4 обменов |
| `media_command` (0x20) | `[command:u8][commandId:u8]`; `command` 1 play, 2 pause, 3 next, 4 previous |
| `ride_control` (0x21) | `[action:u8]`; 1 start, 2 pause, 3 resume, 4 end. Направление — оба: `companion` шлёт 1–4 с экрана поездки (E02), `primary` шлёт 4 из действия «Закончить поездку» в уведомлении FGS (R7, E01) |
| `ride_session` (0x22, v2.1) | `[sessionId:u64]`; ровно 12 байт (payload 8), little-endian. Направление — только `primary → companion`. Случайный 64-битный `sessionId` поездки; уходит после подтверждения идентичности до первого `telemetry` на старте сессии и до дубля `telemetry`/`position` на каждом новом живом линке; повтор с тем же значением идемпотентен (ADR-015) |
| `notification` (0x10) | `[event:u8][verdict:u8][notifId:u16][iconId:u8][senderLen:u8][sender…][textLen:u8][text…]`; `event` 1 posted, 2 updated, 3 removed, 4 missed_call, 5 call (входящий звонок, только для приоритета 900); `verdict` — какой фильтр пропустил и единственный источник строки «Фильтр: …» на руле (решение не принимает, оно уже принято на `primary`) |
| `icon` (0x11) | `[iconId:u8][packageDigest:u16][format:u8][32 × 16×16 1bpp]`; `format` 1 |
| `media_metadata` (0x12) | `[state:u8][playerLen:u8][player…][titleLen:u8][title…][artistLen:u8][artist…]`; `state` 1 playing, 2 paused, 3 none; лимиты строк: `player` ≤ 48, `title` ≤ 48, `artist` ≤ 32 байта UTF-8 — кадр 136 байт (арифметика ниже, те же числа в ADR-008) |

Строки — UTF-8, обрезаются по границе символа; длины — в байтах, не в символах.

### Арифметика bulk-кадров: payload, кадр целиком, фрагменты

Потолок 180 байт — это полный кадр, то есть payload ≤ 176; лимит серии — 16 фрагментов, то есть payload ≤ 224 при MTU 23. Считаем все bulk-кадры сразу, чтобы цифры не пересчитывались заново в трёх документах:

| Кадр | Payload | Кадр целиком | Фрагментов при MTU 23 (14 байт данных) | Эфир, байт |
|---|---|---|---|---|
| `media_metadata` | 1 + 1 + 48 + 1 + 48 + 1 + 32 = 132 | **136** | 10 | 200 |
| `notification` | 1 + 1 + 2 + 1 + 1 + 20 + 1 + 96 = 123 | **127** | 9 | 180 |
| `icon` | 1 + 2 + 1 + 32 = 36 | **40** | 3 | 60 |

Все три укладываются и в 180 байт, и в 16 фрагментов. Лимиты строк `media_metadata` — **player ≤ 48, title ≤ 48, artist ≤ 32** (ADR-008): кадр 136, запас 44 байта. Если строка урезана, ставится `b4 TRUNCATED` в `flags` и `companion` дописывает «…»; обрезка не равна отсутствию метаданных: R22 — это `state` есть, `title` пуст, R29 — `state = none`. У `notification` запас 53 байта сознательный: 96 байт текста — предел читаемости на руле, а не предел эфира.

### Порядок подключения и гейт данных

Сопряжение — системный bond, и больше ничего (R37, R38, INV-20, OQ-14). Кадров сопряжения нет: приложение не проводит вторую церемонию и не выводит собственных ключей.

1. `primary` поднимает GATT-сервер и рекламу с service UUID, пока живёт сервис поездки (AD-10). Реклама несёт только service UUID и имя устройства, данных поездки в ней нет.
2. Нажатие «Подключиться» на `companion` (R39) запускает скан с фильтром по service UUID. Скан идёт **до первого результата**, а не окнами; прогресс с секундами и отсутствие мёртвой кнопки — состояние онбординга (R47, R48), 30-секундный таймаут и «Повторить» — там же (R49, R50, `PairingLimits`). Повторные окна по 10 с с паузой 60 с — политика AD-10, её привозит история 1.5; в текущем `BleCompanionTransport` скан просто останавливается на первом совпадении. Нажатие «Подключиться» на `primary` (R40) запускает такой же поиск со своей стороны.
3. Найденное устройство `primary` показывает как «найден телефон на руле: имя, адрес» (R41); тап по нему вызывает `createBond()` **на стороне `primary`** (R42) — системный диалог passkey появляется на обоих, `companion` в это время показывает «ждём подтверждения на основном телефоне» (R43).
4. **Сначала GATT, потом bond** — рабочий порядок: `companion` может поднять GATT-соединение до bond; подписка `CCCD` и запись в характеристики кадров до шифрования отклоняются ОС, это ожидаемо и не считается ошибкой подключения. После bond `companion` повторяет подписку и отправляет `hello`.
5. `primary` проверяет идентичность пира: адрес клиента из соединения (identity address после bonding) и `hello.deviceId` должны совпасть с записью пары; иначе `ack(status=5 peer-identity-mismatch)`, поток не открывается, состояние «это не та пара». Криптографического доказательства нет и не будет: аутентичность даёт bond (INV-12, INV-20).
6. При отсутствии записи она создаётся из текущего bonded-пира после подтверждения райдером; существующая запись парой с другим адресом не перезаписывается — сначала «Забыть пару».
7. Поток открывается после шага 5; до этого ни один STREAM/EVENT кадр не отправляется.

Гейт данных — часть контракта, а не рекомендация: ни `telemetry`, ни `position`, ни `notification`, ни `media_metadata`, ни `icon` не уходят получателю, не подтвердившему идентичность. `icon` гейтится потому, что он — часть уведомления: по иконке видно, какое приложение прислало уведомление и что происходит на телефоне. `ride_session` — CONTROL, но тоже уходит только после подтверждённой идентичности и живого линка: на старте сессии он ставится в очередь раньше первого `telemetry`, на каждом новом `Live` — раньше дубля `telemetry`/`position` (ADR-015). Задержка проверки — один RTT (30–100 мс), в бюджет OKR-4 она не входит: холодный старт меряется от запуска до первого кадра уже после проверки.

### MTU и фрагментация

- Сейчас транспорт фиксирует `attPayload = 20` и **не** вызывает `requestMtu`: согласование MTU — история 1.5 (AD-10). Пока MTU не согласован, все bulk-кадры идут фрагментами по 14 байт данных, и это штатный путь, а не деградация.
- `telemetry`, `position`, `ack`, `hello`, `time_sync`, `media_command`, `ride_control`, `ride_session` — 20 байт и меньше, поэтому проходят при любом MTU, включая дефолтный.
- Bulk-кадры: если `размер ≤ attPayload` — один кадр; иначе нарезка чанками по `attPayload − 6` байт (4 байта общего заголовка + 2 байта фрагментного заголовка `[messageId:u8][fragmentIndex:u8]` внутри кадра, остальное — данные). При MTU 23 чанк данных — 14 байт; `− 2` — неверная арифметика, при ней кадр-фрагмент сам вылезает за `attPayload`. Сборка по `(type, messageId)`, таймаут 400 мс, неполная сборка отбрасывается целиком (никогда не показывается половина уведомления). Максимум 16 фрагментов (≤ 224 байта полезной нагрузки при MTU 23) — самому длинному кадру (136 байт) при MTU 23 нужно 10, запас есть.
- Фрагментные биты: `FRAGMENT_START` = «этот кадр — фрагмент», ставится на **каждом** фрагменте; `FRAGMENT_MORE` = «дальше есть данные», то есть на всех, кроме последнего. Иначе последний фрагмент несёт `flags=0` и побайтно неотличим от целого кадра того же типа, и его фрагментный заголовок будет разобран как полезная нагрузка. Маршрутизация на приёме: `(0,0)` — целый кадр, декодировать; `(1,1)` — добавить и ждать; `(1,0)` — добавить, собрать, декодировать; `(0,1)` — невалидно, отбросить со счётчиком `bad_fragment`. Целый кадр никогда не выставляет `MORE`, фрагмент никогда не приходит с `START=0`.
- Ни один кадр не зависит от MTU больше 23 для телеметрии и позиции — это и есть причина, по которой R5 и A-4 выполнимы на старых телефонах.

### Приоритеты и частота

Три класса, одна очередь отправки на каждой стороне. Классификация канонически живёт в [ADR-004](adr/ADR-004-frame-format-and-20-byte-budget.md); здесь она приведена как вид реестра:

| Класс | Кадры | Правило |
|---|---|---|
| CONTROL (6) | `hello`, `time_sync`, `ack`, `media_command`, `ride_control`, `ride_session` | отправляется немедленно, вне троттлинга, независимо от очереди; FIFO внутри класса, фрагменты одного CONTROL-кадра идут подряд; CONTROL не вытесняется кадрами других классов, а сверх `controlDepth` (32) вход отказывает значением `EnqueueResult.Rejected` — кадр остаётся у вызывающего |
| EVENT (3) | `notification`, `icon`, `media_metadata` | следующий слот после CONTROL; не более одного **логического** сообщения в 500 мс (фрагменты одного сообщения идут подряд), глубина очереди 5, при переполнении обновление на месте |
| STREAM (2) | `telemetry`, `position` | коалесцируется «последний побеждает», не задерживает CONTROL/EVENT больше одного интервала соединения, сбрасывается, если ждёт > 2 с |

`time_sync` — CONTROL: его задержка напрямую кормит RTT, по которому пересчитываются OKR-2 и OKR-5, поэтому троттлинг EVENT (до 500 мс) ему противопоказан. Проверка идентичности в очередь не входит вовсе: это GATT-запись `ANNOUNCE` и чтение `IDENTITY` (ADR-006), а не кадр, поэтому ни один EVENT/STREAM кадр не отправляется до вердикта, и очередь EVENT физически не может задержать гейт данных. `hello` в потоке остаётся CONTROL для согласования версий.

Отказ входа CONTROL (`EnqueueResult.Rejected` при 32 кадрах в очереди) — не потеря: кадр остаётся у продюсера, и дальше поведение зависит от типа. Полная таблица — в ADR-004; кратко: `ack` перегенерировать по текущему состоянию, `ride_control` повторять по состоянию связи (не по таймеру), `ride_session` держать ожидающим и повторять при следующем изменении состояния линка/тике (повтор идемпотентен), `media_command` не повторять вовсе, `hello` — только на новом `Live`, `time_sync` пропустить до планового обмена.

`notification`, `icon` и `media_metadata` — EVENT-класс и одновременно конкуренты за **один слот центральной сцены** (INV-18). Очередь гарантирует порядок доставки, но показывает только победителя по приоритету `call → notification → media → metrics`; проигравший скрывается целиком, а не откладывается в другое место экрана. Поэтому «приоритет» в этой таблице — про эфир и задержку, а «приоритет сцены» — про то, что видит райдер; это два разных механизма, и путать их нельзя.

`telemetry` — не реже 1 Гц (R4); фактическая частота 1 Гц и не повышается: быстрее не нужно ни одному OKR, а эфир и батарея нужны. При реконнекте `primary` отправляет один немедленный дубль `telemetry` + `position`, не дожидаясь тика (OKR-2, OKR-4); перед дублем уходит `ride_session` с текущим `sessionId` поездки (ADR-015).

### Версии и неизвестные кадры

| Вход | Поведение |
|---|---|
| Известный тип, известный major, больший minor | Принять; незнакомые биты `flags` игнорировать |
| Неизвестный тип | Отбросить, инкремент счётчика `unknown_type`, в журнал — только тип |
| Неизвестный major | Отбросить; один `hello` в 5 с; при несовпадении диапазонов — состояние «версии несовместимы», экран поездки остаётся доступным |
| Нет версии (первый байт вне `0x2x`) | Отбросить всегда (INV-2); в схеме v2 другого значения быть не может, проверка страхует от мусора в характеристике и от кадров v1 |
| Кадр длиннее объявленного максимума | Отбросить, счётчик `oversize` |

## Consistency conventions

| Concern | Convention |
|---|---|
| Имена устройств и ролей | `primary` и `companion` везде: в коде, ресурсах, логах, документации. Никогда main/child, master/slave |
| Имена модулей и пакетов | `:primary` → `com.velocompanion.primary`, `:companion` → `com.velocompanion.companion`, `:protocol` → `com.velocompanion.protocol` |
| Пакеты внутри приложения | `app/`, `platform/`, `ble/`, `session/`, `ride/`, `map/`, `notifications/`, `media/`, `settings/`, `ui/` — без вложенности глубже двух уровней |
| Кадры | Тип — `PascalCase` в Kotlin (`Telemetry`), значение — `0xNN` в реестре, документируется только в `protocol/SCHEMA-v2.md` |
| Единицы | СИ внутри контуров: м/с, метры, секунды, мс. Перевод в км/ч — только в UI-слое `companion` |
| Порядок байт | little-endian во всех многобайтных полях; строки UTF-8; длины в байтах |
| Время | Внутри `primary` — `SystemClock.elapsedRealtime()` (монотонные), в кадрах — `sampledAt` по нему. `System.currentTimeMillis()` только для отображения часов |
| Идентификаторы | `notifId` — стабильный локальный id уведомления (не ключ ОС), `iconId` — 1 байт в пределах сессии, `messageId` — 1 байт в пределах кадра, `sessionId` — случайные 64 бита на поездку от `primary`, в журнале 16 строчных hex-цифр (ADR-015) |
| Ошибки | `sealed interface Degradation` в каждом приложении; состояния: `Granted`, `Denied(reason)`, `Unavailable(reason)`; UI-текст — ресурс, не строка в коде |
| Логи | `SessionJournal` на обоих устройствах, одна строка `wall|mono|device|sessionId|event|k=v…`; свод по `sessionId`, часы по `time_sync`; без текста уведомлений, координат и имён контактов; `session=none` только у строк линка вне поездки |
| Настройки | `DataStore` (Preferences) на приложение; один `SettingsRepository`; JSON-схема настроек версионируется полем `schema` |
| Ресурсы Compose | Только темы `VelocompanionTheme`; никаких цветов в коде, только `MaterialTheme.colorScheme` и токены контраста |
| Разрешения | Запрашиваются только через `PermissionGateway`; каждое имеет текст «зачем» и состояние отказа |
| Секреты | Ключ тайл-провайдера, `local.properties`, `*.jks` — вне git; в код попадают только через `BuildConfig` |
| Карта | Рендерер — MapLibre Native (`:companion`); стиль — только style URL через `MapStyleSource`; dev — публичный демо-стиль без ключа, prod — keyed URL; аттрибуция видна всегда |
| Раскладка и сцена | Одна раскладка `ride`: статус-строка, полоса скорости, центральная сцена, полоса карты 30% (R33); в сцене ровно один жилец по приоритету `call → notification → media → metrics` (INV-18), налезание на карту ≤ 27% (INV-19); вёрстка — [`EXPERIENCE.md`](initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md)/[`DESIGN.md`](initiative-velocompanion/ux-system-companion-screen/DESIGN.md), архитектура её не дублирует; фильтр уведомлений только на `primary`, на руле read-only |
| Git | Работа в ветке и PR, `main` не пушить и не force-push'ить (AGENTS.md) |

## Stack

Проверено на момент написания: Gradle — [services.gradle.org/versions/current](https://services.gradle.org/versions/current), AGP — [release notes 9.5](https://developer.android.com/build/releases/gradle-plugin) и [Google Maven](https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml), Kotlin — [таблица совместимости](https://kotlinlang.org/docs/gradle-configure-project.html) и [Maven Central](https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/maven-metadata.xml), Compose BOM — [Google Maven](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/maven-metadata.xml).

| Name | Version | Почему именно эта |
|---|---|---|
| Gradle (wrapper) | 9.8.1 | Верхняя граница полной поддержки KGP 2.5.0; выше 9.8.1 — «работает, но без гарантий» |
| AGP | 9.4.1 | Верхняя граница полной поддержки KGP 2.5.0; 9.5.3 требует Gradle ≥ 9.6.0 и уже вне этой границы |
| Kotlin (KGP) | 2.5.0 | Текущий стабильный; единственная версия, для которой таблица совместимости покрывает выбранные Gradle и AGP |
| Compose compiler plugin | 2.5.0 | Версионируется вместе с Kotlin (с Kotlin 2.0) |
| Compose BOM | **2026.06.01** | Самый новый BOM, чьи AAR-метаданные проверены против `compileSdk` 36 (Compose 1.11.4, material3 1.4.0, `minCompileSdk=35`). Промежуточные 2026.08.00 / 2026.09.00 / 2026.11.01 не проверялись, 2026.12.00 требует 37 |
| Compose UI / Material3 | 1.11.4 / 1.4.0 | Приходят из BOM 2026.06.01, в каталоге не дублируются |
| `androidx.core:core-ktx` | **1.18.0** | 1.19.x требует `minCompileSdk=37` |
| `activity-compose` | **1.13.0** | В каталоге; вне BOM, `minCompileSdk` ≤ 36 |
| `lifecycle` | 2.11.1, **не в каталоге** | Пин закрепляет s09 (настройки) вместе с первым потребителем; до этого записи нет |
| `datastore-preferences` | 1.3.0, **не в каталоге** | Пин закрепляет s09 (настройки); до этого записи нет |
| JDK (toolchain) | 17 | `jvmToolchain(17)` в конвенции; резолвит foojay 1.0.0 из `settings.gradle.kts`, при отсутствии JDK скачивается; `JAVA_HOME` = JBR 21.0.10 — демон на 21, компиляция 17 |
| SDK Build-Tools | 36.0.0 | Минимум AGP 9.5; установлен вместе с platform android-36, подтверждён первой сборкой |
| compileSdk / targetSdk | **36 / 36** | Зафиксировано. 37 — только отдельным ADR; зависимость с `minCompileSdk=37` не берётся |
| minSdk | 26 `:companion`, 29 `:primary` | AGENTS.md, OQ-6, INV-11 |
| JVM target | 17 | Совпадает с toolchain, без desugaring-сюрпризов |
| kotlinx-coroutines | 1.11.0, **не в каталоге** | Пин закрепляет s03 вместе с первым потребителем; до этого записи нет |
| MapLibre Native Android | 13.8.0, **закрепляется в E03** | Решение владельца 2026-12-09: векторная карта на `org.maplibre.gl:android-sdk`; 13.8.0 — последний стабильный в ряду 13.x. Записи в `libs.versions.toml` пока нет: она появляется в E03 вместе с первой картой, только в `:companion` |
| Dev-стиль карты | `https://demotiles.maplibre.org/style.json` | Публичный демо-стиль без ключа (проверен 2026-12-09): векторный, но только страны и границы — для разработки и smoke-тестов, не для улиц |

Kotlin применяется как `org.jetbrains.kotlin.android` (KGP), а не через встроенную поддержку Kotlin в AGP 9: один источник версии Kotlin для всех трёх модулей, включая `:protocol` на `org.jetbrains.kotlin.jvm`. Чтобы AGP 9.4.1 принял внешний KGP, в `gradle.properties` обязательны оба флага — `android.builtInKotlin=false` и `android.newDsl=false`; по отдельности каждый даёт отказ AGP. `newDsl=false` держит сборку на legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`), который объявлен obsolete и удаляется в AGP 10: уходят **три вещи вместе** — оба флага и этот API. Поэтому переход на встроенный Kotlin (с переездом `:protocol` на версию KGP от AGP) — отдельный ADR, а не правка каталога.

Проверено первой историей 2026-12-10: Compose-стек и AndroidX подрезаны под `compileSdk` 36 (BOM 2026.06.01, `core-ktx` 1.18.0), сборка зелёная, `distributionSha256Sum` и хеш `gradle-wrapper.jar` сверены с опубликованными. Toolchain резолвит foojay: на пустом `GRADLE_USER_HOME` JDK 17.0.21.1 скачался с `api.foojay.io` примерно за 11 минут, то есть холодная машина требует сети до `services.gradle.org` и `api.foojay.io`, а офлайн-сборке нужен предустановленный JDK 17 или локальное зеркало. `gradle/verification-metadata.xml` не генерировался: он приезжает в s02 вместе с первой внешней зависимостью (долг `VM-1`, см. операционный конверт).

## Structural seed and operations

### Скелет репозитория

```text
cycling-companion/
├── AGENTS.md
├── docs/
│   ├── product-concept.md
│   └── link-queue-v1.md               ← политика очереди (производна от ADR-004)
├── _bmad-output/
│   ├── initiative-velocompanion/      ← PRD эпика E01 и истории
│   ├── prd-velocompanion/
│   └── arch-velocompanion/            ← этот документ и adr/
├── settings.gradle.kts                  ← foojay 1.0.0 как settings-плагин
├── build.gradle.kts
├── gradle.properties
├── .java-version                        ← 17, подсказка version-manager'ам (Gradle файл не читает)
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/{gradle-wrapper.properties,gradle-wrapper.jar}
├── gradlew, gradlew.bat
├── build-logic/
│   ├── settings.gradle.kts
│   ├── build.gradle.kts                  ← блок gradlePlugin { } регистрирует три плагина
│   └── src/main/kotlin/com/velocompanion/buildlogic/
│       ├── VeloAndroidAppPlugin.kt       ← id "velocompanion.android.app"
│       ├── VeloAndroidComposePlugin.kt   ← id "velocompanion.android.compose"
│       ├── VeloKotlinJvmPlugin.kt        ← id "velocompanion.kotlin.jvm"
│       ├── VeloBuild.kt, VeloAppExtension.kt, Catalog.kt
│       └── AppCopyParityTask.kt, PlatformGuardTask.kt, ProtocolPurityTask.kt
├── protocol/
│   ├── SCHEMA-v2.md                   ← канонический реестр кадров v2 (v2.0; v2.1 — правка ADR-015; SCHEMA-v1.md — история)
│   ├── build.gradle.kts
│   └── src/{main,test}/kotlin/com/velocompanion/protocol/
│       ├── Frame.kt, FrameCodec.kt, FrameType.kt, FrameFlags.kt, Version.kt
│       ├── Fragmentation.kt, Utf8.kt, HelloRateLimiter.kt
│       ├── payload/{Frame,Telemetry,Position,Ack,Hello,TimeSync,Notification,Icon,Media,RideControl}Payload.kt, ByteIo.kt
│       └── (криптослоя нет: `crypto/` удаляется вместе с кадрами сопряжения — ADR-006)
├── primary/
│   ├── build.gradle.kts
│   └── src/main/kotlin/com/velocompanion/primary/
│       ├── app/PrimaryPairingGraph.kt
│       ├── link/{LinkUuids.kt, BlePrimaryTransport.kt}
│       ├── ble/{FrameTransport.kt, FrameQueue.kt}
│       ├── pairing/{PairingContract.kt, PairingCoordinator.kt, PairingState.kt, BondObserver.kt}   ← переписывается под bond-only: ProofGatedSender и proof-кадры уходят
│       ├── platform/{PlatformContract.kt, AndroidPlatform.kt}
│       ├── platform/keystore/AndroidPairingStore.kt
│       ├── ui/PrimaryActivity.kt
│       └── план E02+: session/, journal/, location/, notifications/, media/, network/, settings/
└── companion/
    ├── build.gradle.kts
    └── src/main/kotlin/com/velocompanion/companion/
        ├── app/CompanionPairingGraph.kt
        ├── link/{LinkUuids.kt, BleCompanionTransport.kt, LinkStartResult.kt}
        ├── ble/{FrameTransport.kt, FrameQueue.kt}
        ├── pairing/{PairingContract.kt, PairingClient.kt, CompanionPairingState.kt}
        ├── platform/{PlatformContract.kt, AndroidPlatform.kt}
        ├── platform/keystore/AndroidPairingStore.kt
        ├── ui/CompanionActivity.kt
        └── план E03+: ride/, map/, journal/, notifications/, media/, fallback/, settings/
```

`settings.gradle.kts` — форма, которую кладёт E01:

```kotlin
pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    // settings-плагины резолвятся до каталога — единственный литерал версии вне libs.versions.toml
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "velocompanion"

include(":protocol", ":primary", ":companion")
```

`gradle/libs.versions.toml` — единственное место версий, кроме foojay в `settings.gradle.kts` (см. выше):

```toml
[versions]
agp = "9.4.1"
kotlin = "2.5.0"
composeBom = "2026.06.01"
androidxCore = "1.18.0"
activityCompose = "1.13.0"

[libraries]
compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "androidxCore" }
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-jvm = { id = "org.jetbrains.kotlin.jvm", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
```

Каталог содержит **только то, что сборка реально резолвит**; пустых заготовок в нём нет. Следующие пины приезжают вместе со своей историей: `kotlinx-coroutines` 1.11.0 — s03, `lifecycle` 2.11.1 и `datastore-preferences` 1.3.0 — s09, `org.maplibre.gl:android-sdk` 13.8.0 — E03. Единственный литерал версии вне каталога — foojay 1.0.0 в `settings.gradle.kts`: settings-плагины резолвятся до каталога (ADR-002).

`gradle.properties` — два обязательных флага AGP 9.4.1 (оба deprecated, уходят в AGP 10):

```properties
android.builtInKotlin=false
android.newDsl=false
```

Три convention-плагина в `build-logic` (`velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`) реализованы обычными классами `Plugin<Project>` и зарегистрированы блоком `gradlePlugin {}`, а не precompiled script plugins: `minSdk` и `namespace` приходят параметром расширения, а сеттеры пишут в AGP DSL до его заморозки. Плагины держат общее: `compileSdk` 36, `minSdk` из параметра, toolchain 17, `compileOptions`, `buildFeatures`, `testOptions.unitTests.isReturnDefaultValues`, линт-конфиг. `minSdk` передаётся параметром (`minSdk = 26` / `29`), а не задаётся в двух местах.

### Состояния и потоки

```mermaid
stateDiagram-v2
  [*] --> idle
  idle --> connecting: start ride / app open
  connecting --> live: identity read + подписка на кадры + первый telemetry
  live --> stale: 3 с без telemetry (INV-8)
  stale --> live: принят свежий telemetry
  live --> lost: GATT disconnect
  stale --> lost: GATT disconnect
  lost --> connecting: backoff 1/2/4/8/15 с, autoConnect
  live --> ended: ride_control(end)
  stale --> ended: ride_control(end)
  lost --> ended: ride_control(end) или таймаут 10 мин
  ended --> [*]
```

| Поток | Владелец | Куда течёт |
|---|---|---|
| `LocationSample` (1 Гц) | `primary`/`location` | `MetricCalculator` → `RideSessionRepository` → `FrameQueue` |
| `Frame` (вход) | `FrameTransport` | `LinkSupervisor` → парсер → `RideSessionRepository`/`NotificationZone`/`MediaRemote` |
| `LinkSnapshot` (state, age) | `LinkSupervisor` | `RideUiState`, `SessionJournal` |
| `NotificationEvent` | `NotificationBridge` (после фильтра) | `FrameQueue` |
| `TransportCommand` | `MediaRemote` (UI) | `FrameQueue` → `ack` → UI-подтверждение |
| `Degradation` | `platform/` | `RideUiState`, баннеры, онбординг |

### Журнал сессии: два писателя, один формат

Журнал пишется **на обоих устройствах**, локально и независимо: `primary` фиксирует то, что видит только он, `companion` — то, что видит только он. Один файл на поездку на устройство, кольцо 3 × 2 МБ, ротация, выгрузка вручную через share-intent. Формат строки один и тот же, версия формата — `v1` в имени файла:

```text
wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=8f14e45fceea167a|event=first_frame|sinceStart=1840|rtt=42
```

| Поле | Кто пишет | Смысл |
|---|---|---|
| `wall` | оба | ISO-8601 UTC, только чтобы человеку было удобно открыть файл |
| `mono` | оба | мс монотонных часов устройства (`SystemClock.elapsedRealtime`) — единственное время, по которому что-то измеряется |
| `device` | оба | `primary` или `companion` |
| `session` | оба | `sessionId` сессии поездки — **ключ свода** двух файлов; 16 строчных hex-цифр случайного 64-битного значения, объявленного `ride_session`; `none` только вне поездки (ADR-015) |
| `event` | оба | `first_frame`, `frame_gap`, `stale`, `reconnect`, `tap`, `applied`, `ride_end`, `time_sync`, `bond_created`, `identity_mismatch`, `unknown_type`, `unknown_event`, `oversize`, `bad_fragment`, `filtered` |
| `k=v…` | оба | метрики события: `sinceStart`, `rtt`, `offset`, `cmdId`, `gapMs`, `count` |

Правила свода:

- **Ключ свода — `session`.** Файлы `primary` и `companion` за одну поездку имеют одинаковый `sessionId`; всё остальное — группировка по нему. `sessionId` порождает `primary` случайными 64 битами при старте сессии и объявляет кадром `ride_session` (`0x22`, v2.1) до первого `telemetry` на каждом живом линке; `companion` его только принимает и никогда не выводит из записи пары, `telemetry`, `time_sync` или локального счётчика (ADR-015).
- **Жизненный цикл ключа.** Реконнект в середине поездки и холодный старт `companion` в середине поездки сохраняют тот же `sessionId`: `primary` заново шлёт `ride_session(current)` до дубля потока. Холодный старт `primary` и новая поездка на том же линке (после `ride_control(end)` + `ride_control(start)`) дают новый `sessionId`; `companion` по новому значению закрывает старую сессию (`ride_end`) и открывает новую. Строки поездки без полученного `ride_session` (старый `primary` v2.0) `companion` не пишет — ключ не выдумывается; поток и экран работают. `first_frame` — первый `telemetry` сессии на `companion`; если после холодного старта он появился повторно, свод OKR-4 берёт самый ранний на `sessionId`.
- **Часы.** `mono` у двух устройств разные. `companion` пишет события `time_sync` с `offset` и `rtt`; пересчёт `companion.mono + offset` даёт время в базе `primary`. Для замеров между устройствами берётся `offset` с минимальным `rtt` (обычно 4 обмена, ~30–100 мс).
- **OKR-4** читается как `first_frame.sinceStart` из файла `companion` (метка «первый кадр отрисован» существует только там).
- **OKR-5** читается как пара `tap` (файл `companion`) и `applied` (файл `primary`, то же `cmdId`) после пересчёта по `offset`.
- **Приватность.** В журнал не попадают текст уведомлений, имена контактов, координаты, ключи и любые коды сопряжения (их в системе и нет — церемонию ведёт Android). Это проверяется тестом (ADR-014).
- **Место.** Журнал живёт в приложении, а не в `:protocol`: он делает I/O и читает часы, что контракту запрещено (AD-3). Одна спецификация `docs/journal-format-v1.md` + общий golden-line тест в обоих модулях держат формат от расхождения.

### Энергетический конверт и работа в Doze

Один FGS на приложение, оба типа объявлены в манифесте заранее; тип передаётся в `startForeground` через обёртку `ServiceCompat` (AD-11). Уведомление сервиса — `ongoing`, канал `IMPORTANCE_LOW`, без звука и вибрации; на `primary` оно несёт действие «Закончить поездку» (орган R7 в E01), на `companion` — текущее состояние связи, чтобы райдер видел его в шторке, если экран погас.

Правила, которые обязаны выполняться в каждом эпике:

1. `WakeLock` берётся только `PARTIAL`, всегда с таймаутом ≤ 10 с и `try/finally release`; на `companion` — никогда.
2. Экран держится `FLAG_KEEP_SCREEN_ON` на `Activity`, не wakelock'ом и не `SCREEN_BRIGHT_WAKE_LOCK`.
3. GNSS на `companion` включается только в режиме `minimal-fallback` при отсутствии связи и выключается сразу при возврате связи.
4. Скан BLE — только как резерв (`autoConnect = true` основной путь); повторные окна 10 с не чаще раза в 60 с и `ScanFilter` по service UUID — политика истории 1.5 (в текущем транспорте скан идёт до первого результата).
5. `dataSync` не используется; `mediaProcessing`, `camera`, `microphone`, `phoneCall`, `mediaProjection` не используются вовсе.
6. Исключение из оптимизации батареи запрашивается переходом в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (без `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`): разрешение restricted, и его использование в не-разрешённой категории — риск модерации Play.
7. Все OEM-инструкции (Xiaomi, Huawei, Samsung) — текстом в онбординге; код их не обходит.

Бюджет (оценка, замер — OKR-3 на стенде A-8):

| Потребитель | Оценка | Рычаг |
|---|---|---|
| Экран 5–5,5″ @ 70 % | 1,0–1,3 Вт | яркость, тёмная тема, INV-10 как пол |
| SoC + wakeups при 1 Гц | 0,25–0,4 Вт | 1 Гц кадры, без таймеров чаще 1 Гц |
| BLE (интервал 30–50 мс, 2 кадра/с) | 0,02–0,05 Вт | `BALANCED`, `autoConnect` |
| Тетеринг (PAN) | 0,2–0,4 Вт | только когда нужна карта |
| Карта (вектор MapLibre: рендер + HTTP) | 0,2–0,45 Вт | кэш тайлов и глифов, 15/5 fps, стоп при выключенном экране; замер и растровый резерв в E03 |
| GNSS `companion` | 0 (выключен) / 0,15 Вт (резерв) | INV-14 |

Итого: типично 1,7 Вт → 6,7 ч; худший случай 2,6 Вт → 4,4 ч на 11,4 Вт·ч. «Passable» (4 ч) держится даже в худшем случае, «Good» (6 ч) — только в типичном, и самый волатильный член — векторная карта на старом GPU. Поэтому все рычаги в таблице — обязательные правила, а не советы.

### Операционный конверт, стоимость, гейты проверки

Серверов, аккаунтов, облака и фоновых заданий нет: система целиком на двух телефонах (INV-6). Единственная metered-зависимость — провайдер стиля карты: не больше 2 параллельных запросов, кэш 200 МБ, никакой предзагрузки регионов в MVP, ключ и лимит — на пользователе/разработчике; при исчерпании лимита карта деградирует в «нет карты», а не ретраит бесконечно. Точный потолок запросов на поездку определяется договором с провайдером — F-1 (сужен: рендерер решён, провайдер нет). Вторая цена поставки — вес: MapLibre добавляет ≈5–6 МБ на ABI, поэтому ABI-split обязателен, а прирост проверяется `apkanalyzer` в E03.

**Защита цепочки поставки и долг `VM-1`.** `gradle/verification-metadata.xml` в bootstrap-истории не генерировался. Порядок «сделать до первой истории с новой внешней зависимостью» оказался невыполнимым: следующая же история (s02, golden-векторы) сама добавляет JUnit и `kotlin-test`, которых в каталоге нет. Поэтому metadata приезжает **в s02, в одной истории с первой внешней зависимостью**: добавить зависимости → `gradlew.bat --write-verification-metadata sha256 assembleDebug test` (прогон `help` тестовые конфигурации не разрешает) → закоммитить файл → прогнать G1 с ним. До закрытия `VM-1` каталог правит только та история, которая реально подключает зависимость (сейчас — s02), новых зависимостей вне каталога нет, а защита цепочки держится на каталоге, ревью и сверенных хешах обёртки (дистрибутив и `gradle-wrapper.jar`). Это долг, а не «сделано»; он виден в таблице отложенных решений.

Гейты (без них история не считается сделанной):

| Гейт | Когда | Чем проверяется |
|---|---|---|
| G1 — сборка | E01 | `gradlew.bat assembleDebug`, `gradlew.bat test`, `gradlew.bat lint` зелёные; сборка только через wrapper; `gradlew.bat --version` = 9.8.1; с s02 — и с закоммиченным `gradle/verification-metadata.xml` |
| G2 — контракт | E01 | `:protocol:test`: 18 обязательных golden-векторов (таблица ниже) + round-trip `encode(decode(x)) == x` на каждый тип |
| G3 — сопряжение | E01 | На двух устройствах: до bond запись в характеристики кадров и подписка `CCCD` отклоняются ОС; после bond — принимаются. «Подключиться» на `primary` находит руль и показывает имя+адрес; тап открывает системный диалог на **обоих**; приложенческого экрана с PIN нет. Чужой адрес или `hello` с чужим `deviceId` → `ack(5 peer-identity-mismatch)`. Повторное подключение после перезагрузки — без диалогов |
| G4 — свежесть | E02 | Принудительный разрыв: значения помечаются stale ровно через 3 с (INV-8), экран не блокируется (INV-9) |
| G5 — контраст | E02 | Скриншот high-contrast, измеренный контраст ≥ 7:1 для всех обязательных значений (INV-10) |
| G6 — уведомления | E04 | p95 ≤ 3 с по журналу; ни одного оверлея (скриншот-дифф), фильтр «только звонки» пропускает звонки и молчит про остальное |
| G7 — пульт | E05 | 3 популярных плеера × 4 команды; p95 ≤ 500 мс; нет `MediaController` и аудиофокуса в `companion` (проверка зависимостей и `dumpsys audio`) |
| G8 — сеть | E06 | Тетеринг поднят пользователем → карта грузится; airplane mode → «нет карты» без вечной загрузки; `dumpsys wifi` не показывает SoftAp от приложения |
| G9 — резерв | E03 | В режиме `minimal-fallback` без связи показывается свой фикс; переключение обратно без прыжка > 300 м; INV-15 подтверждён отсутствием пути `ownFix → metrics` |
| G10 — батарея | E02/E03/E06 | Полный разряд от 100 % в раскладке поездки с тетерингом, экран включён (OKR-3) |

**Обязательные golden-векторы G2 — 18 штук (v2.0 — 17, v2.1 добавляет `ride_session`; нумерация 1–17 сохранена, 18-й новый).**

| # | Вектор | Что доказывает |
|---|---|---|
| 1–10 | По одному на каждый тип: `telemetry`, `position`, `ack`, `hello`, `time_sync`, `notification`, `icon`, `media_metadata`, `media_command`, `ride_control` | раскладка полей и масштабы не поехали; длина кадра равна объявленной; первый байт — `0x20` |
| 11 | Кадр `notification` с `event = call (5)` рядом с тем же кадром `event = posted (1)` | новое значение существующего поля аддитивно: отличается ровно один байт, длина и раскладка не меняются (E02-REQ-153, AD-5); читатель, не знающий 5, показывает `posted` на 800 и считает `unknown_event` (ADR-005, ADR-009) |
| 12 | Фрагментация `media_metadata` при MTU 23 (10 фрагментов) | `FRAGMENT_START` на каждом фрагменте, сборка по `(type, messageId)`, неполная серия отбрасывается |
| 13 | Неизвестный тип `0x7F` | отброс без исключения, счётчик `unknown_type` |
| 14 | Кадр v1 (`version = 0x10`) | `UnsupportedVersion`: major 1 не поддерживается, поток не открывается, состояние «версии несовместимы» |
| 15 | Первый байт `0x00` | INV-2: кадр без версии не доходит до бизнес-логики |
| 16 | Кадр длиннее 180 байт | отброс, счётчик `oversize` |
| 17 | Строка ровно на границе символа (кириллица и эмодзи) | обрезка по границе code point, валидный UTF-8 |
| 18 | `ride_session` (`0x22`, версия `0x21`, 12 байт, `sessionId` little-endian) | v2.1 аддитивен: первый байт `0x21`, длина ровно 12; получатель v2.0 отбрасывает `0x22` как `unknown_type`, читатель major 2 декодирует и v2.0-, и v2.1-кадры (ADR-005, ADR-015) |

## Contract index

| Contract | Status | Owning epic | Canonical path |
|---|---|---|---|
| Frame schema v2.1 (11 типов; v2.0 — 10, раскладки v2.0 не меняются, раскладки, масштабы) | v2.0 implemented / v2.1 planned | E01 | `protocol/SCHEMA-v2.md` (создаётся вместе с кодом; v2.1 — правка) + `protocol/src/main/kotlin/com/velocompanion/protocol/` |
| `ride_session` (`0x22`) — `sessionId` поездки и ключ журналов | planned | E01 | `protocol/.../payload/RideSessionPayload.kt`, `protocol/SCHEMA-v2.md`; `primary/.../session`, `companion/.../pairing` (ADR-015) |
| Валидация и версии кадров | implemented | E01 | `protocol/.../FrameCodec.kt`, `Version.kt`, `Fragmentation.kt` |
| Транспортный шов `FrameTransport` | implemented | E01 | `*/ble/FrameTransport.kt` (интерфейс — в каждом приложении, реализация — `*/link/Ble*Transport.kt`) |
| Формат строки журнала сессии | planned | E01 | `docs/journal-format-v1.md` (одна спецификация) + `primary/.../journal/JournalFormat.kt` и `companion/.../journal/JournalFormat.kt` (два писателя, общий golden-line тест) |
| Порядок подключения и проверка идентичности (bond + `ANNOUNCE`/`IDENTITY` read/write) | implemented | E01 | `primary/.../pairing/PairingCoordinator.kt`, `companion/.../pairing/PairingClient.kt`, `*/pairing/IdentityContract.kt`, `*/link/LinkEventLog.kt` |
| Контракт источника карты (`MapStyleSource`) | proposed | E03 | `companion/.../map/MapStyleSource.kt` |
| Раскладка поездки и центральная сцена (один жилец по приоритету, полоса карты 30%) | in UX | E02, E04, E05 | [`EXPERIENCE.md`](initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md) и [`DESIGN.md`](initiative-velocompanion/ux-system-companion-screen/DESIGN.md) — источник правды по вёрстке; архитектура ссылается, а не дублирует |
| Матрица разрешений и деградаций | planned | E01+ | `*/platform/PlatformContract.kt`; гейты добавляются историями, `PermissionGateway` появится с первым запросом разрешения |

## Capability map

| ID | Capability | Где живёт | Правила |
|---|---|---|---|
| CAP-1 | Device session: сопряжение через системный bond, подключение, реконнект, состояние | `primary/pairing`, `companion/pairing`, `*/link` | AD-6, AD-10, AD-14 |
| CAP-2 | Ride metrics и телеметрия | `primary/session`, `protocol` | AD-4, AD-7 |
| CAP-3 | Карта и позиция, резервный приёмник | `companion/map`, `companion/fallback`, `primary/location` | AD-7, AD-13 |
| CAP-4 | Раскладка экрана и читаемость: одна раскладка, центральная сцена, полоса карты 30% | `companion/ride`, `companion/ui` | AD-7, AD-8, AD-9, AD-10 (INV-10, INV-18, INV-19) |
| CAP-5 | Зона уведомлений | `primary/notifications`, `companion/notifications` | AD-9 |
| CAP-6 | Медиапульт | `primary/media`, `companion/media` | AD-8 |
| CAP-7 | Интернет `companion` | `primary/network`, `companion/platform` | AD-12, AD-13 |

## Explicitly deferred decisions

| Что отложено | Кто решает | Триггер возврата |
|---|---|---|
| Провайдер стиля карты и его лицензия (рендерер решён: MapLibre Native) | владелец продукта + E03 | до первой истории E03 (F-1 сужен) |
| Растровый резерв карты, если вектор не держит 15 fps на старом GPU | E03 | замер fps и ватт в первой истории E03 (AS-6, ADR-013) |
| Версии AndroidX, реально подключённые к сборке | **закрыто** 2026-12-10: BOM 2026.06.01, `core-ktx` 1.18.0, `activity-compose` 1.13.0 — всё это есть в каталоге и резолвится | — |
| Пин `kotlinx-coroutines` 1.11.0 | s03 | версия согласована, в каталог приезжает вместе с первым потребителем; до этого записи нет |
| Пин `lifecycle` 2.11.1 и `datastore-preferences` 1.3.0 | s09 | то же: каталог пополняется историей, которая подключает настройки |
| `compileSdk`/`targetSdk` 37 и обновление Compose-стека до BOM новее 2026.06.01 (проверив метаданные 2026.08.00 / 2026.09.00 / 2026.11.01) | архитектор + владелец продукта | отдельным ADR; сейчас 37 запрещён правилом `minCompileSdk ≤ 36`, триггер — нужный API 37 или библиотека, требующая 37 |
| Переход с внешнего KGP на встроенный Kotlin AGP | архитектор | AGP 10: уходят оба флага и legacy variant API, `:protocol` переезжает на версию KGP от AGP; отдельный ADR с оценкой миграции `build-logic`, не правка каталога (ADR-002) |
| `VM-1` — `gradle/verification-metadata.xml` | E01 / история s02 (golden-векторы) | приезжает вместе с первой внешней зависимостью (JUnit, `kotlin-test`), не позже закрытия s02; до этого каталог правит только s02 (ADR-002) |
| Бинарный формат иконки богаче 16×16 1bpp | E04 | запрос от UX или жалоба на неразличимость |
| Догон пропущенных позиций (backfill) после разрыва | E03 | если пилот сообщит о дырах в линии трека |
| Хранение истории поездок, Room, GPX | E02/второй этап | решение OQ-5 |
| Датчики BLE/ANT+, пульс/каденс/мощность | второй этап | центральная сцена получает виджет датчиков после расширения раскладки |
| Громкость и обложка в пульте | E05/второй этап | решение OQ-7 |
| Мультиустройство (вторая пара) | архитектор | после A-2 и стабильной одной пары |
| L2CAP CoC или больший MTU для bulk-кадров | архитектор | если bulk-трафик начнёт задерживать STREAM |
| Hilt и аннотационные процессоры | архитектор | граф превысит ~40 биндингов или появится третий доменный модуль |

## Contradictions and resolutions

Расхождения, найденные при чтении PRD и AGENTS.md, не разрешались молча. Статус на 2026-12-09:

| ID | Что расходилось | Как разрешено | Статус |
|---|---|---|---|
| C-1 | PRD E01 требует «запрос исключения из оптимизации батареи», а `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — restricted-разрешение, и приложение не входит в разрешённые категории Play | Владелец продукта 2026-12-09 выбрал вариант архитектора: разрешение не объявляем, ведём в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` с объяснением. Зафиксировано в AD-10 и [ADR-010](adr/ADR-010-energy-and-foreground-services.md) | **закрыт** 2026-12-09 решением владельца |
| C-2 | R25 буквально требует, чтобы `companion` «выбирал тетеринг» — действие, недоступное публичному Android SDK (`BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN` непубличны) | Внешняя правка: PRD переформулирует R25 в «предпочитает и объясняет». Архитектура AD-12 не меняется ([ADR-012](adr/ADR-012-tethering-is-os-owned.md)) | **закрыт** правкой PRD (Джон) |
| C-3 | AGENTS.md перечислял `NotificationListenerService` среди runtime-разрешений | Внешняя правка: AGENTS.md дополнен разделом «Corrections verified against the architecture spine» — special access через `ACTION_NOTIFICATION_LISTENER_SETTINGS`, а не `requestPermissions`. Архитектура AD-8 и AD-11 не меняется | **закрыт** правкой AGENTS.md |
| C-4 | R5/A-4 (кадр телеметрии ≤ 20 байт) против INV-12 (шифрование связи): 16-байтный GCM-тег не оставляет места данным | Разрешено архитектурно: шифрование на уровне линка (LE SC + bond), per-frame AEAD отвергнут с арифметикой; приложенческого ключа и тега нет (2026-12-14). AD-6, [ADR-006](adr/ADR-006-link-encryption-and-pin-bound-pairing.md) | **закрыт** решением AD-6 |
| C-5 | E01 перечисляет пять типов кадров, реестр содержит десять | Внешняя правка: реестр приводится к десяти типам (список — в [Frame catalog](#frame-catalog-v2)). Расширение обосновано R11/R12, R3, R6/R7, R15; кадры сопряжения удалены решением OQ-14 (2026-12-14) | **закрыт** правкой PRD и схемы (major 2) |
| C-6 | Концепция (§7.1, §14) перечисляет локальный GPS `companion` как самостоятельную функцию MVP, PRD OQ-1/INV-14 сузил её до резерва в режиме `minimal-fallback` без связи | Архитектура следует PRD: AD-7, GNSS `companion` по умолчанию выключен. Концепция пока не обновлена | **открыт** (низкая важность): нужна правка `docs/product-concept.md`, архитектуру не меняет |
| C-8 | ADR-006 в редакции до 2026-12-14 требовал вторую церемонию (PIN 6 цифр, окно 5 минут, счётчик отказов) рядом с системным bond | Внешняя правка: OQ-9 и A-1 отменены 2026-12-14 (OQ-14, INV-20, R37..R52); PIN-церемония, кадры `pair_request`/`pair_reply`/`pair_proof` и `pairingKey` удалены, ADR-006 переписан | **закрыт** решением владельца и переписанным ADR-006 |
| C-7 | ADR-009 и прежний R16 говорили «сворачивание через 20 с» в отдельной зоне уведомлений, а UX-контракт 2026-12-11 требует карточку в центральной сцене на 3 с и пропущенный звонок на 8 с с чипом | Внешняя правка: R16 переформулирован (3 с), R18/R32 добавили 8 с и чип, R14/R23 перенесли обе карточки в центральную сцену. ADR-009 переписан под эти требования; «20 с» осталось только историей в alternatives | **закрыт** правкой PRD и ADR-009 (2026-12-11) |

## Assumptions

Допущения, на которых держатся решения; каждое проверяемо и имеет адрес, где оно живёт.

| ID | Допущение | Что затрагивает |
|---|---|---|
| AS-1 | Стенд по A-8 доступен: старый Android 8–10 для `companion` (BLE 4.2+, GNSS) и современный `primary` | OKR-1, OKR-3, G10, F-2 |
| AS-2 | Сопряжение — системный bond Android с его шестизначным passkey; приложенческого кода нет, райдер нажимает «Подключиться» на одном из телефонов | AD-6, онбординг E01, OKR-4 |
| AS-3 | Обе стороны обновляются вручную одним разработчиком, стор в этой итерации не участвует | AD-2, AD-5, G2/G3 |
| AS-4 | Одна пара и одно BLE-соединение одновременно (PRD A-2) | AD-6, AD-10, AD-14 |
| AS-5 | 1 Гц при интервале соединения 30–50 мс достаточно для OKR-2 с запасом ~2× | AD-4, AD-7, OKR-2 |
| AS-6 | Векторная карта на железе 2017–2019 даёт ≥15 fps и укладывается в 0,45 Вт | E03, AD-13, OKR-3; **проверяется замером в E03, при провале — растровый резерв** |
| AS-7 | Райдер способен сам включить «Bluetooth tethering» в настройках ОС | E06, AD-12, F-2 |
| AS-8 | Публикации в сторе нет, поэтому restricted-разрешения и `targetSdk` 36 не проходят модерацию Play | AD-2, AD-10, C-1 |
| AS-9 | `AndroidKeyStore` с AES/GCM работает на всех целевых API 26+ без StrongBox | AD-6, G3 |
| AS-10 | У трёх целевых плееров есть `EXTRA_MEDIA_SESSION`; иначе работает резолвер по пакету | AD-8, E05, F-4 |

## Open questions

Состояние на 2026-12-10, после первой собранной истории E01.

| ID | Вопрос | Состояние | Где проверяется |
|---|---|---|---|
| F-1 | Провайдер стиля карты, лицензия, ключ, лимиты | **сужен**: рендерер решён — MapLibre Native 13.8.0 + векторные тайлы, шов `MapStyleSource` со style URL; dev-стиль без ключа найден; не назван только продукт-провайдер | E03; шов готов, замена провайдера не трогает остальное ([ADR-013](adr/ADR-013-map-tiles-over-own-http.md)) |
| F-2 | Поднимается ли PANU на `companion` (API 26–29, вендорные ROM) без непубличных API | **открыт**: кодом не закрывается | стенд в E06, до начала E03 |
| F-3 | Матрица инструментов: Gradle/AGP/Kotlin, `compileSdk` 36/37, Compose BOM и AndroidX под `compileSdk` 36 | **закрыт 2026-12-10** первой собранной историей: 9.8.1 / 9.4.1 / 2.5.0 с флагами AGP, BOM 2026.06.01 и `core-ktx` 1.18.0 под `compileSdk` 36, сумма wrapper'а сверена ([ADR-002](adr/ADR-002-toolchain-and-wrapper.md)) | повторяется как G1 на каждой истории |
| F-4 | `EXTRA_MEDIA_SESSION` и видимость медиа-уведомлений у сторонних плееров на Android 13+ | **открыт** | три плеера в E05 (G7) |

F-3 снят фактом сборки; F-1 сужен (решён рендерер, не назван провайдер); F-2 и F-4 остаются открытыми и снимаются только стендом. Пока открыт хотя бы один из них, статус документа — `draft`, а контракт возврата — `partial`.




=== FILE: _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md ===
---
id: ADR-014
title: "Manual DI, StateFlow, sealed degradation states, local journals on both devices and a loopback transport"
status: accepted
date: 2026-12-09
deciders: [architect]
binds: [all]
related: [AD-14, ADR-003, ADR-006]
---

# ADR-014 — Manual DI, StateFlow, sealed degradation states, local journals on both devices and a loopback transport

## Context

INV-7 запрещает телеметрию, аналитику и crash reporting — значит все замеры OKR делаются локальным журналом и выгружаются вручную (A-8). INV-9 запрещает блокирующие диалоги при разрыве, INV-5 требует явного состояния при отказе в разрешении. AGENTS.md: «ничего не поставляется в `companion` без прогона на физическом устройстве по adb» — то есть автотесты должны покрывать всё, что можно покрыть без телефонов, и не притворяться, что покрывают BLE.

## Decision

**DI — ручной контейнер.** `AppGraph` на приложение, конструкторная инъекция, фабрики для сервисов, ноль аннотационных процессоров. `:protocol` не имеет DI вовсе (чистые функции).

**Состояние — `StateFlow`.** Репозиторий отдаёт `StateFlow`/`Flow`, `ViewModel` собирает один `RideUiState` на экран, события — однонаправленные (`onCommand`, `onProfileSelected`). Никаких `LiveData`, никакой мутабельности из UI.

**Ошибки — `sealed interface Degradation`.** Значения: `Granted`, `Denied(reason)`, `Unavailable(reason)`, `VersionMismatch`, `NoActivePlayer`, `NoMap`, `NoBleAdapter`. Каждое имеет ресурс-текст и, где нужно, действие («открыть настройки»). Блокирующих диалогов нет: всё живёт в полосе, центральной сцене или карточке (INV-5, INV-9).

**Журнал — `SessionJournal` на обоих устройствах.** Один формат, два независимых писателя, каждый пишет локально в свой файл: `primary` видит только своё, `companion` — только своё, и никакой общий файл между ними не ездит (BLE для этого не предназначен, а INV-6 запрещает третью сторону). Кольцо 3 × 2 МБ, ротация, выгрузка — share-intent в файл по действию тестировщика.

Формат строки `v1` (спецификация — `docs/journal-format-v1.md`, одна на оба модуля):

```text
wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=8f14e45fceea167a|event=first_frame|sinceStart=1840|rtt=42
```

| Поле | Общее для обоих | Смысл |
|---|---|---|
| `wall` | да | ISO-8601 UTC, только для человека, который открывает файл |
| `mono` | да | мс монотонных часов устройства; единственное время, по которому что-то измеряется |
| `device` | да | `primary` или `companion` |
| `session` | да | `sessionId` сессии поездки — **ключ свода** двух файлов; 16 строчных hex-цифр случайного 64-битного значения, которое `primary` выдаёт при старте сессии и объявляет кадром `ride_session` (ADR-015); `session=none` только для строк линка вне поездки |
| `event` | да | `first_frame`, `frame_gap`, `stale`, `reconnect`, `tap`, `applied`, `ride_end`, `time_sync`, `bond_created`, `identity_mismatch`, `unknown_type`, `unknown_event`, `oversize`, `bad_fragment`, `filtered` |
| `k=v…` | да | метрики события: `sinceStart`, `rtt`, `offset`, `cmdId`, `gapMs`, `count` |

Правила свода и почему это важно:

- **Ключ — `session`.** За одну поездку у обоих файлов одинаковый `sessionId`; всё остальное группируется по нему. Значение не выводится из записи пары, `telemetry`, `time_sync` или локального счётчика: `primary` генерирует его случайным 64-битным при старте сессии, пишет `session_start` и шлёт `ride_session` до первого `telemetry` на каждом живом линке (ADR-015). Реконнект и холодный старт `companion` в середине поездки сохраняют тот же `sessionId`; новая поездка и холодный старт `primary` дают новый. Строки поездки без полученного `ride_session` (старый `primary` v2.0) `companion` не пишет — ключ не выдумывается.
- **Часы.** `mono` у двух устройств разные; `companion` пишет `time_sync` с `offset` и `rtt`, пересчёт `companion.mono + offset` даёт время в базе `primary`. Берётся `offset` с минимальным `rtt`.
- **OKR-4** читается по `first_frame.sinceStart` из файла `companion`: метка «первый кадр отрисован» существует только там.
- **OKR-5** читается как пара `tap` (файл `companion`) и `applied` (файл `primary`, тот же `cmdId`) после пересчёта по `offset`.
- **Приватность.** Никогда: текст уведомлений, имена контактов, координаты, ключи и коды сопряжения (их в системе нет — церемонию ведёт Android). Проверяется тестом.

Журнал **не переезжает в `:protocol`**: он делает I/O и читает часы, а контракту это запрещено (ADR-003). Вместо переноса держим одну спецификацию и общий golden-line тест в обоих модулях — ожидаемая строка одна и та же, поэтому формат не разъедется без красного теста.

**Тестируемость — транспортный шов.** `FrameTransport { suspend fun send(frame: Frame); val incoming: Flow<Frame> }` с двумя реализациями: `BleFrameTransport` (реальная) и `LoopbackFrameTransport` (два конца, настраиваемые задержка, потери, дубли, ограничение MTU). UI, `LinkSupervisor`, `RideSessionRepository` и очередь приоритетов тестируются на loopback без устройств. `:protocol` тестируется golden-векторами.

**Что проверяется только на устройстве** (и это записано, чтобы не имитировать): реальный bonding и шифрование линка, поведение `autoConnect` после выхода из зоны, `NotificationListenerService` на конкретной прошивке, `MediaController` со сторонними плеерами, PAN, расход батареи, контраст на солнце.

## Alternatives considered

1. **Hilt.** Стандарт индустрии, но: KSP-плагин, версионная связка с Kotlin 2.5/AGP 9, время сборки, и всё это ради < 40 биндингов. Отложено; триггер — рост графа.
2. **Koin.** Runtime-резолвинг, ошибки в рантайме вместо компиляции, лишняя зависимость. Отвергнуто.
3. **`LiveData` + `MutableState`.** `StateFlow` уже есть, корутины нужны для BLE/IO; смешивать нечего. Отвергнуто.
4. **Логи через `android.util.Log` + `adb logcat`.** Не выживает после разрыва, не выгружается, не годится как источник OKR. Отвергнуто; `Log` допустим только в debug-сборке для разработки.
5. **Общий модуль `:test-fixtures` с fake-транспортом.** Полезно, но добавляет четвёртый модуль (AD-1). `LoopbackFrameTransport` живёт в `test`-сорсете каждого приложения; дублирование здесь дешевле модуля.
6. **Скриншот-тесты Compose как основной гейт UI.** Полезны для контраста (INV-10), но не заменяют поведенческих тестов на loopback. Используются точечно.

## Consequences

- Сборка быстрая, версии не расходятся, DI виден глазами в одном файле.
- `AppGraph` придётся руками расширять при каждом новом сервисе — осознанная плата.
- Loopback-тесты дают проверку stale, очереди приоритетов и реконнекта в CI; реальные BLE-риски остаются за стендом (A-8), и это честно записано.
- Журнал — не телеметрия: он не покидает устройство без действия пользователя (INV-7).
- Два файла вместо одного означают, что замер OKR требует свода по `session` и пересчёта по `offset`; это ручная операция тестировщика (A-8), а не автоматика. Если она окажется слишком дорогой, появится маленький merge-скрипт — но не раньше первого замера.
- Формат продублирован в двух модулях намеренно: `:protocol` не имеет права на I/O и часы (ADR-003). Расхождение ловится общим golden-line тестом.

## Verification

- `gradlew.bat test` покрывает stale (3 с), приоритеты очереди (CONTROL обгоняет STREAM), отброс дублей/устаревших кадров, деградации.
- Golden-line тест в обоих модулях: одна и та же строка `v1` собирается из одних и тех же входов в `primary` и `companion` и совпадает побайтно; `session` — 16 hex-цифр, одинаковых для `session_start` и `first_frame`.
- Тест ключа сессии на loopback (ADR-015): реконнект и холодный старт `companion` в середине поездки дают тот же `sessionId`; холодный старт `primary` и новая поездка на том же линке — новый; без `ride_session` (`primary` v2.0) строк поездки в журнале `companion` нет.
- Тест свода: два файла с разными `mono` и общим `session` дают корректный порядок событий после пересчёта по `offset`.
- Тест «журнал не содержит PII»: прогон сценария с уведомлением и проверка, что текст сообщения не встречается в файле.
- `grep` по зависимостям: нет `dagger`, `hilt`, `koin`.
- Ручной прогон на устройстве по чек-листу AGENTS.md перед поставкой в `companion`.


=== FILE: _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md ===
---
id: ADR-015
title: "The per-ride sessionId is generated by primary and announced in ride_session; it is never derived from the link"
status: accepted
date: 2026-12-16
deciders: [architect]
binds: [E01, E02]
related: [AD-4, AD-5, AD-14, ADR-004, ADR-005, ADR-006, ADR-014]
---

# ADR-015 — The per-ride `sessionId` is generated by `primary` and announced in `ride_session`; it is never derived from the link

## Context

`E01-REQ-103` требует, чтобы оба приложения помечали каждую строку журнала одной поездки одним и тем же `sessionId`; `E01-REQ-94` пишет `session_start` на `primary`, `E01-REQ-104` — `first_frame` на `companion`, `E01-REQ-107` закрывает сессию на `companion` по `ride_control(end)`. Поле `session` в строке `wall|mono|device|session|event|k=v…` — ключ свода двух локальных файлов и замеров OKR-1/OKR-4.

До OQ-14 (2026-12-14) `sessionId` приходил в `pair_proof`; протокол v2 удалил `pair_proof`, а `PairingRecord` не содержит `sessionId` (ADR-006). В v2 на проводе есть только: `telemetry`/`position` с `sampledAt`, `elapsed`, `distance`; `time_sync` с `t0`/`t1`; `ride_control` с однобайтовым действием; `hello` 19 байт с `deviceId` и диапазоном версий. Кадра начала сессии на `primary` нет, `telemetry.elapsed` считает только движение и округляет до секунд, `sampledAt` — текущий тик, а не момент старта.

Нужен ключ, который одинаков на обоих телефонах и переживает реконнект в середине поездки, холодный старт `companion` в середине поездки, холодный старт `primary`, новую поездку на том же линке и несколько поездок. Журнал остаётся локальным, без PII и секретов, `:protocol` остаётся чистым; второй церемонии сопряжения нет (INV-20).

## Decision

**`sessionId` порождает `primary` в начале сессии поездки и объявляет его `companion` новым кадром `ride_session`. Производные значения и факты пары для этого не годятся.**

### Значение и генерация

- `sessionId` — случайное беззнаковое 64-битное число (8 байт), которое `primary` генерирует один раз при создании сессии поездки. Генерирует приложение (`SecureRandom`), не `:protocol`; число не выводится из `deviceId`, PIN, ключей или часов и не является секретом. Это непрозрачный идентификатор, не токен безопасности: аутентичность даёт системный bond (ADR-006), replay на живом шифрованном линке не нужен.
- Значение создаётся в момент реального старта потока сессии (`syncRideSession` → `RideStreamer.start`): на первом подтверждённом `Live`-линке нового процесса или после `ride_control(start)`, когда предыдущая сессия уже закончена. Подключение BLE само по себе и запуск процесса без линка сессию не начинают.
- В пределах процесса значение не переиспользуется. Холодный старт `primary` (процесс умер/перезапущен) старую сессию не возобновляет: новый процесс начинает новую поездку с новым `sessionId` (история поездок в E01 отложена).

### Кадр

- Новый тип `ride_session` — `0x22`, schema **v2.1** (см. ниже). Направление только `primary → companion`. Кадр фиксированный, **12 байт**: общий заголовок 4 байта + payload 8 байт `[sessionId:u64]` little-endian.
- Класс очереди — **CONTROL**. Отправляется после подтверждённой идентичности и `Live`-линка, но до первого `telemetry` при старте сессии и до дубля `telemetry`/`position` на каждом новом живом линке (реконнекте). В обмен идентичности не входит; до вердикта не уходит.
- Кадр идемпотентен и не требует `ack`: повтор с тем же `sessionId` — no-op. Если очередь CONTROL отказала (`EnqueueResult.Rejected`), `primary` держит объявление ожидающим и повторяет его при следующем изменении состояния линка/тике, а не теряет; `companion` дедуплицирует значение.
- При активной сессии на новом линке порядок: подтверждение идентичности → `ride_session(current)` → дубль `telemetry`+`position` → обычный тик 1 Гц. `ride_session` не заменяет и не задерживает `hello`, `time_sync` или `gating`.

### Отображение в журнал

- Поле `session` строки журнала равно значению 64-битного `sessionId` в виде **16 строчных hex-цифр с ведущими нулями** (старший ниббл первым), например `session=8f14e45fceea167a`. Это единственная каноническая запись; десятичной записи, сокращений и `session=7` больше нет.
- `primary` пишет `session_start` в момент создания сессии с этим `session`; `mono` метки — тот же момент, от которого отсчитывается первый `sampledAt` первого `telemetry`. По `ride_control(end)` (исходящему или входящему) `primary` пишет `ride_end` с тем же `session` и закрывает сессию.
- `companion` открывает сессию журнала по полученному `ride_session` и помечает этим `session` все строки поездки. `first_frame` пишется на первом `telemetry`, применённом для этой сессии; в одном процессе — не более одного на `sessionId`. При холодном старте в середине поездки возможен более поздний повторный `first_frame` в том же файле, если он уже был записан до перезапуска; свод OKR-4 берёт самый ранний `first_frame` на `sessionId` (с пересчётом по `time_sync`). Первый полученный кадр после холодного старта без прежней записи — это честный `first_frame` для замера.
- `companion` закрывает сессию по `ride_control(end)` (`ride_end` с тем же `session`). Если пришёл `ride_session` с другим `sessionId`, пока локальная сессия открыта, старая закрывается (`ride_end`), открывается новая; тот же `sessionId` повторно — no-op.
- Строки уровня линка вне открытой поездки (например, `bond_created`, `identity_mismatch`, состояния линка до старта) пишутся с `session=none` и в свод по поездкам не входят. Все строки, относящиеся к поездке, несут `session=<id>`. Спецификация `docs/journal-format-v1.md` фиксирует это правило и hex-форму.
- `companion` никогда не выдумывает `sessionId` из `telemetry`, часов или записи пары. Если `ride_session` не пришёл (старый `primary` v2.0), экран и приём кадров работают как прежде, но строки поездки в журнал `companion` не пишутся, пока идентификатор неизвестен. Если `telemetry` пришёл раньше `ride_session` (нарушение порядка/старый пир), кадр отображается, но в журнал поездки не попадает; после `ride_session` следующий `telemetry` даёт `first_frame`.

### Жизненный цикл и краевые случаи

| Случай | `sessionId` и журналы |
|---|---|
| Старт сессии на `primary` | Новый случайный `sessionId`; `session_start` в `primary`; `ride_session` уходит до первого `telemetry`. |
| Реконнект в середине поездки | Тот же `sessionId`, нового `session_start` нет. `primary` заново шлёт `ride_session(current)` до дубля `telemetry`/`position`. `reconnect` в `primary` и все строки `companion` — с тем же `session`. |
| Холодный старт `companion` в середине поездки | `primary` жив и держит сессию: после подтверждения идентичности он шлёт `ride_session(current)` до дубля потока. `companion` получает тот же ключ, что и `primary`, и пишет им свои строки. Если `companion` не видел начало поездки, его `first_frame` — первый полученный `telemetry` этой сессии. |
| Холодный старт `primary` | Процесс и сессия потеряны; новый процесс на первом подтверждённом `Live` начинает новую сессию с новым `sessionId`. `companion`, ещё держащий старую сессию, получает новый `ride_session`, закрывает старую (`ride_end`) и открывает новую. |
| Новая поездка на том же линке | После `ride_control(end)` и `ride_control(start)` (или нового процесса `primary`) — новый `sessionId`; старый не переиспользуется. `ride_control(start)` при уже живой сессии новую не создаёт. |
| Несколько поездок | У каждой свой `sessionId`; свод группирует по нему. Сессии без `companion` (он не был подключён) остаются только в журнале `primary`. |

### Версионирование и совместимость

- Добавление типа — аддитивное изменение внутри major 2 (ADR-005). Схема становится **v2.1**; новый кадр несёт версию `0x21`. Раскладки, длины и семантика всех десяти типов v2.0 не меняются; 17 golden-векторов v2.0 остаются валидными как кадры своей версии, к ним добавляется восемнадцатый вектор `ride_session` с `0x21` (если протокольная история перенумерует/перештампует существующие векторы в `0x21`, это лишь тестовая бухгалтерия: layout не меняется).
- Новые сборки объявляют в `hello` диапазон **`2.0..2.1`**, а не `2.1..2.1`: проверка пересечения диапазонов иначе объявит несовместимость со сборками 0.4.x (`2.0..2.0`). Эффективная версия с ними — `2.0`. `primary` v2.1 отправляет `ride_session` только когда согласованный диапазон включает 2.1 (обе стороны обновлены); при пире v2.0 журнал `companion` по этой поездке не ведётся, экран и поток работают.
- Получатель v2.0 принимает major 2 и отбрасывает неизвестный тип `0x22` со счётчиком `unknown_type`; это штатная совместимость ADR-005. Major не поднимается, параллельная поддержка версий не пишется, 0.4.x не ломается. Это изменение схемы не «тихое»: новая версия, новый тип, новая запись в реестре и новый golden-вектор требуют отдельной истории/требований и правки ADR-005/ADR-004.
- Требуемые артефакты: новый ADR-015 (этот), правки ADR-004 (CONTROL 6, малый фиксированный кадр 12 байт, политика продюсера), ADR-005 (схема v2.1, реестр 11 типов, диапазон `2.0..2.1`, 18 векторов), ADR-014 (источник `session` — `ride_session`, не запись пары), хребет (реестр, каталог, журнал, contract index); новое требование `E01-REQ-108` (объявление `sessionId`) и `E01-REQ-109` (принятие `sessionId` на `companion`), правка `E01-REQ-17` (десять → одиннадцать типов) и G2 (17 → 18 векторов); `protocol/SCHEMA-v2.md` и `docs/journal-format-v1.md` — в своих историях сборки. Реализация — отдельной историей `e01-s11-ride-session-frame` перед `e01-s09-journal-okr` (либо в составе 1.9 по решению PO; контракт `:protocol` всё равно меняется явно).

## Alternatives considered

1. **`sessionId` = `sampledAtMillis` первого `telemetry` / выведенный из него.** `companion`, подключившийся к началу, получил бы то же значение, но при холодном старте в середине поездки видит только текущий `sampledAt`; восстановить момент старта по `sampledAt` и `elapsed` нельзя (округление до секунд, паузы, джиттер тика, переполнение u32 через 49,7 суток). Ключи разойдутся — свод разрежет поездку на две, `session_start` и `first_frame` не сольются, OKR-4 потерян. Отвергнуто.
2. **Факты записи пары (`deviceIdPrimary`, `deviceIdCompanion`, `pairedAtMillis`).** Они на пару, а не на поездку: все поездки одной пары слиплись бы в один `session`. Отвергнуто.
3. **`time_sync` (`t0`/`t1`, смещение).** Смещение — отношение часов на текущую загрузку/линк; меняется при перезагрузке и реконнекте и ничего не говорит о поездке. Отвергнуто.
4. **Локальный порядковый номер поездки или «последняя открытая сессия» из файла.** Расходится, если `companion` пропустил поездку или `primary` закончил поездку из уведомления, пока `companion` был офлайн, а затем начал следующую; после холодного старта нельзя отличить прошлую открытую сессию от текущей. Отвергнуто.
5. **Свободные биты `caps`/`appVersion` в `hello` или расширение `hello`.** `hello` заморожен на 19 байтах (ADR-005); 16 бит `caps` — маска возможностей, а не идентификатор поездки, и её семантическое использование — скрытая правка схемы. Отвергнуто.
6. **Расширить `telemetry`/`ride_control`/`time_sync`.** Длина фиксированного кадра не меняется в пределах major; новое поле — новый тип (ADR-005). Отвергнуто.
7. **Отдельная GATT-характеристика вне кадров.** Вторая поверхность рядом с кадрами, свой жизненный цикл и подписка; кадр `ride_session` идёт по уже зашифрованному и проверенному линку и проще. Отвергнуто.

## Consequences

- У `sessionId` один источник истины — `primary`; `companion` только принимает и использует. Ключ свода совпадает всегда, включая холодный старт `companion` в середине поездки.
- Стоимость — 12-байтный CONTROL-кадр на старте сессии и на каждом новом `Live`, до потолка 20 байт и в бюджет OKR-4 не входит; трафик 1 Гц не меняется.
- Журнал по-прежнему локальный и без PII: `sessionId` — случайное число, не связанное с PIN, ключами, `deviceId`, координатами или текстом уведомлений; оно не является секретом.
- Протокол получает 11-й тип и минор v2.1; старые сборки 0.4.x совместимы (major 2, неизвестный тип отбрасывается), но `companion` без v2.1 не пишет журнал поездки. Порядок обновления обеих сторон — как и раньше, вручную (AS-3); без обновления `primary` экран и поток работают, журнал `companion` отсутствует.
- Требуется явная правка контракта (не тихая): новая история, требования E01-REQ-108/109, правка E01-REQ-17/G2, ADR-004/005/014 и `SCHEMA-v2.md`; 17 → 18 golden-векторов.

## Verification

- `:protocol:test`: golden-вектор `ride_session` (`0x22`, версия `0x21`, 12 байт, `sessionId` little-endian) совпадает побайтно; round-trip; получатель v2.0 отбрасывает `0x22` как `UnknownType`; читатель major 2 декодирует v2.0-векторы и v2.1-вектор; длина `hello` остаётся 19; `ride_session` классифицирован как CONTROL и не вытесняется STREAM/EVENT.
- Loopback JVM: реконнект в середине поездки — тот же `sessionId`, `ride_session` приходит раньше дубля `telemetry`; холодный старт `companion` в середине поездки — тот же `sessionId`, что у `primary`; холодный старт `primary` — новый `sessionId`, `companion` закрывает старую сессию; `ride_control(end)` + `ride_control(start)` на одном линке — новый `sessionId`; `ride_control(start)` при живой сессии — без нового; повтор `ride_session` — no-op; пир v2.0 — поток идёт, строк поездки в журнале `companion` нет.
- Журнал: golden-line с `session=<16 hex>` в обоих модулях; `session_start` на `primary` и `first_frame` на `companion` имеют одинаковый `session`; OKR-4 сводит их по `session` и `time_sync`; PII-скан не находит `sessionId` лишних секретов (он не секрет) и не находит PIN/ключей/координат/текста уведомлений.
- Стенд: после обновления обеих сборок 20 поездок и 20 холодных стартов дают два файла на поездку с одним `session` в каждом; холодный старт `companion` в середине поездки продолжает тот же `session`.


=== UNIFIED DIFF ===
diff --git a/companion/src/main/AndroidManifest.xml b/companion/src/main/AndroidManifest.xml
index 577ce8f..52da2de 100644
--- a/companion/src/main/AndroidManifest.xml
+++ b/companion/src/main/AndroidManifest.xml
@@ -91,6 +91,17 @@
             android:name=".app.CompanionLinkService"
             android:exported="false"
             android:foregroundServiceType="connectedDevice" />
+
+        <!-- Manual journal export only (E01-REQ-92, INV-6): app-private cache, not exported. -->
+        <provider
+            android:name="androidx.core.content.FileProvider"
+            android:authorities="${applicationId}.journalfiles"
+            android:exported="false"
+            android:grantUriPermissions="true">
+            <meta-data
+                android:name="android.support.FILE_PROVIDER_PATHS"
+                android:resource="@xml/journal_file_paths" />
+        </provider>
     </application>
 
 </manifest>
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt b/companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt
index 81b4de2..0238b79 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt
@@ -6,7 +6,12 @@ import android.content.Context
 import android.content.Intent
 import android.content.IntentFilter
 import androidx.core.content.ContextCompat
+import com.velocompanion.companion.ble.LinkLossReason
 import com.velocompanion.companion.ble.LinkState
+import com.velocompanion.companion.journal.CompanionJournal
+import com.velocompanion.companion.journal.JournalDevice
+import com.velocompanion.companion.journal.JournalExport
+import com.velocompanion.companion.journal.SessionJournal
 import com.velocompanion.companion.link.AutoConnectCommand
 import com.velocompanion.companion.link.AutoConnectPhase
 import com.velocompanion.companion.link.AutoConnectSnapshot
@@ -38,6 +43,7 @@ import com.velocompanion.companion.platform.DeviceIdentity
 import com.velocompanion.companion.platform.PlatformCapabilities
 import com.velocompanion.companion.platform.PermissionState
 import com.velocompanion.companion.platform.SystemMonotonicClock
+import com.velocompanion.companion.platform.SystemWallClock
 import com.velocompanion.protocol.Frame
 import com.velocompanion.protocol.payload.RideAction
 import com.velocompanion.protocol.payload.RideControlPayload
@@ -53,6 +59,7 @@ import kotlinx.coroutines.flow.StateFlow
 import kotlinx.coroutines.flow.asStateFlow
 import kotlinx.coroutines.isActive
 import kotlinx.coroutines.launch
+import java.io.File
 
 /**
  * Manual container of the `companion` device link (ADR-014).
@@ -90,6 +97,15 @@ class CompanionPairingGraph(context: Context) {
 
     private val localDeviceId: ByteArray = DeviceIdentity(appContext).deviceId()
 
+    /** Local session journal (docs/journal-format-v1.md); never leaves without the tester's share. */
+    private val journal = SessionJournal(
+        directory = File(appContext.filesDir, "journal"),
+        device = JournalDevice.COMPANION,
+        monoClock = clock,
+        wallClock = SystemWallClock,
+    )
+    private val companionJournal = CompanionJournal(journal, clock)
+
     private val linkSlot = LinkSlot<BleCompanionTransport>()
     private val outbound = Channel<Frame>(capacity = OUTBOUND_CAPACITY)
 
@@ -124,6 +140,9 @@ class CompanionPairingGraph(context: Context) {
         localDeviceId = localDeviceId,
         store = store,
         events = events,
+        onTimeSyncSample = { sample ->
+            companionJournal.onTimeSync(sample.offsetMillis, sample.rttMillis)
+        },
     )
 
     /** The pure auto-connect schedule (R51, R52, AD-10). */
@@ -198,6 +217,7 @@ class CompanionPairingGraph(context: Context) {
     fun start() {
         if (started) return
         started = true
+        CompanionRideRuntime.feed.attachJournal(companionJournal)
         startSender()
         refreshNotification(force = true)
         refreshPlatformStatus()
@@ -376,9 +396,14 @@ class CompanionPairingGraph(context: Context) {
     /** The same journal as one text, ready for the clipboard. */
     fun linkEventsText(): String = events.text()
 
+    /** Share this phone's own session journal through the local share sheet (E01-REQ-92). */
+    fun exportJournal(chooserTitle: String): Boolean =
+        JournalExport.exportAndShare(appContext, journal, JournalDevice.COMPANION, SystemWallClock, chooserTitle)
+
     /** Close the link and the scope; the Activity calls this from `onDestroy`. */
     fun stop() {
         started = false
+        CompanionRideRuntime.feed.attachJournal(null)
         CompanionRideRuntime.feed.onLinkDown()
         CompanionLinkService.stop(appContext)
         autoJob?.cancel()
@@ -463,6 +488,7 @@ class CompanionPairingGraph(context: Context) {
                 localDeviceId = localDeviceId,
                 events = events,
                 scanThrottle = scanThrottle,
+                onDrop = { kind -> companionJournal.onDrop(kind) },
             )
             when (val result = start(candidate)) {
                 is LinkStartResult.Refused -> {
@@ -588,6 +614,7 @@ class CompanionPairingGraph(context: Context) {
             launch {
                 link.state.collect { state ->
                     _linkStage.value = state
+                    journalLinkState(state)
                     when (state) {
                         is LinkState.Live -> {
                             sawLive = true
@@ -864,6 +891,25 @@ class CompanionPairingGraph(context: Context) {
         scope.launch { link.close() }
     }
 
+    /** The link state as the journal's metadata vocabulary (`docs/journal-format-v1.md`). */
+    private fun journalLinkState(state: LinkState) {
+        val name = when (state) {
+            LinkState.Idle -> "idle"
+            LinkState.Connecting -> "connecting"
+            is LinkState.Live -> "live"
+            is LinkState.Lost -> "lost"
+            LinkState.Closed -> "closed"
+        }
+        val reason = (state as? LinkState.Lost)?.reason?.let { loss ->
+            when (loss) {
+                LinkLossReason.PEER_CLOSED -> "peer_closed"
+                LinkLossReason.CONNECTION_FAILED -> "connection_failed"
+                LinkLossReason.LINK_ERROR -> "link_error"
+            }
+        }
+        companionJournal.onLinkState(name, reason)
+    }
+
     private fun enqueue(frames: List<Frame>) {
         frames.forEach { outbound.trySend(it) }
     }
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt b/companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt
index 25730f1..a79bfbb 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt
@@ -26,6 +26,8 @@ import com.velocompanion.companion.ble.LinkLossReason
 import com.velocompanion.companion.ble.LinkState
 import com.velocompanion.companion.ble.TransportError
 import com.velocompanion.companion.ble.TransportResult
+import com.velocompanion.companion.journal.DecodeDropWatcher
+import com.velocompanion.companion.journal.DropKind
 import com.velocompanion.companion.pairing.AnnouncePayload
 import com.velocompanion.companion.pairing.GATT_SUCCESS
 import com.velocompanion.companion.pairing.IDENTITY_SCHEMA_MAJOR
@@ -39,6 +41,7 @@ import com.velocompanion.companion.platform.PermissionState
 import com.velocompanion.companion.platform.PlatformCapabilities
 import com.velocompanion.protocol.BulkFragmenter
 import com.velocompanion.protocol.BulkReassembler
+import com.velocompanion.protocol.DecodeCounters
 import com.velocompanion.protocol.DecodeResult
 import com.velocompanion.protocol.Frame
 import com.velocompanion.protocol.FrameCodec
@@ -120,11 +123,15 @@ class BleCompanionTransport(
      * the same one to every attempt.
      */
     private val scanThrottle: ScanThrottle = ScanThrottle(),
+    /** Drop counter observer for the session journal (E01-REQ-95). */
+    private val onDrop: (DropKind) -> Unit = {},
 ) : FrameTransport {
 
     private val appContext: Context = context.applicationContext
     private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
-    private val reassembler = BulkReassembler()
+    private val counters = DecodeCounters()
+    private val drops = DecodeDropWatcher(counters, onDrop)
+    private val reassembler = BulkReassembler(counters = counters)
 
     private val _state = MutableStateFlow<LinkState>(LinkState.Idle)
     override val state: StateFlow<LinkState> = _state.asStateFlow()
@@ -1113,9 +1120,13 @@ class BleCompanionTransport(
     }
 
     private fun acceptFrameBytes(bytes: ByteArray) {
-        val decoded = FrameCodec.decode(bytes)
-        if (decoded !is DecodeResult.Decoded) return
+        val decoded = FrameCodec.decode(bytes, counters)
+        if (decoded !is DecodeResult.Decoded) {
+            drops.afterDecode()
+            return
+        }
         val acceptance = reassembler.accept(decoded.frame, clock.nowMillis())
+        drops.afterDecode()
         val complete = acceptance.result as? ReassemblyResult.Complete ?: return
         incomingChannel.trySend(complete.frame)
     }
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingClient.kt b/companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingClient.kt
index d1b189f..d6d7294 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingClient.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingClient.kt
@@ -63,6 +63,8 @@ class PairingClient(
     private val hellos: HelloRateLimiter = HelloRateLimiter(),
     /** The link journal the screen lists and copies (INV-5). */
     private val events: LinkEventLog = LinkEventLog(),
+    /** Journal hook: one completed `time_sync` exchange for the OKR-4 offset. */
+    private val onTimeSyncSample: (TimeSyncSample) -> Unit = {},
 ) {
 
     init {
@@ -477,7 +479,8 @@ class PairingClient(
 
     /** The primary's answer: compute RTT/offset; a stale `t0` is ignored. */
     private fun onTimeSync(payload: TimeSyncPayload, nowMillis: Long): List<Frame> {
-        timeSync.onResponse(payload, nowMillis)
+        val sample = timeSync.onResponse(payload, nowMillis)
+        if (sample != null) onTimeSyncSample(sample)
         return emptyList()
     }
 
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt b/companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt
index 2cc6b87..9517351 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt
@@ -121,6 +121,11 @@ object SystemMonotonicClock : MonotonicClock {
     override fun nowMillis(): Long = SystemClock.elapsedRealtime()
 }
 
+/** Wall clock for the human-readable journal field only. */
+object SystemWallClock : WallClock {
+    override fun nowEpochMillis(): Long = System.currentTimeMillis()
+}
+
 /** Состояние адаптера как значение; `BluetoothAdapter.getState` не бросает. */
 class AndroidBluetoothStatusSource(private val context: Context) : BluetoothStatusSource {
 
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/platform/PlatformContract.kt b/companion/src/main/kotlin/com/velocompanion/companion/platform/PlatformContract.kt
index e21412d..b764f71 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/platform/PlatformContract.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/platform/PlatformContract.kt
@@ -169,6 +169,16 @@ fun interface MonotonicClock {
     fun nowMillis(): Long
 }
 
+/**
+ * Wall clock for the human-readable `wall` field of the session journal.
+ *
+ * Only the journal reads it; measurements use [MonotonicClock]. It is a seam so
+ * the line format stays byte-deterministic in JVM tests.
+ */
+fun interface WallClock {
+    fun nowEpochMillis(): Long
+}
+
 /** Состояние адаптера — значение, без диалогов и исключений (INV-5). */
 enum class BluetoothStatus {
     ON,
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt b/companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt
index 2256b1a..8fbed7c 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt
@@ -1,5 +1,6 @@
 package com.velocompanion.companion.ride
 
+import com.velocompanion.companion.journal.CompanionJournal
 import com.velocompanion.protocol.Frame
 import com.velocompanion.protocol.payload.PositionPayload
 import com.velocompanion.protocol.payload.RideAction
@@ -69,6 +70,20 @@ class CompanionRideFeed : RideFrameSource {
 
     private var ended: Boolean = false
 
+    /**
+     * The journal of this device (story 1.9), attached by the graph. It sees
+     * only accepted ride facts: `ride_session` adoption, accepted telemetry for
+     * `first_frame`, and `ride_control(end)`; notification/position payloads
+     * never reach it.
+     */
+    @Volatile
+    private var journal: CompanionJournal? = null
+
+    /** Attach the journal writer; `null` detaches it (tests and graph teardown). */
+    fun attachJournal(journal: CompanionJournal?) {
+        this.journal = journal
+    }
+
     /** Линк жив: подключено — точка в строке статуса зелёная. */
     fun onLinkUp() {
         _link.value = _link.value.copy(hasLink = true)
@@ -102,15 +117,18 @@ class CompanionRideFeed : RideFrameSource {
     /**
      * Adopt the primary's id. The same value repeated is a no-op; a different
      * value replaces the exposed id, which is what a cold-started primary or a
-     * new ride looks like on the wire. No journal session is opened here.
+     * new ride looks like on the wire. The journal closes the old session with
+     * `ride_end` and opens the new one; it never derives an id.
      */
     private fun onRideSession(payload: RideSessionPayload) {
         if (_adoptedSessionId.value == payload.sessionId) return
         _adoptedSessionId.value = payload.sessionId
+        journal?.onRideSession(payload.sessionId)
     }
 
     private fun onTelemetry(payload: TelemetryPayload) {
         if (ended) return
+        journal?.onTelemetry()
         _sessionState.value = CompanionSessionState.Live
         _link.value = _link.value.copy(
             hasLink = true,
@@ -140,7 +158,10 @@ class CompanionRideFeed : RideFrameSource {
 
     private fun onRideControl(payload: RideControlPayload) {
         when (payload.action) {
-            RideAction.END -> closeSession()
+            RideAction.END -> {
+                closeSession()
+                journal?.onRideControlEnd()
+            }
             RideAction.START -> openSession()
             else -> Unit
         }
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt b/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
index 519ae0a..9e8f242 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
@@ -182,6 +182,9 @@ class CompanionActivity : ComponentActivity() {
                         } else {
                             null
                         },
+                        onExportJournal = {
+                            graph.exportJournal(getString(R.string.journal_export_chooser))
+                        },
                     )
                 }
             }
@@ -324,6 +327,7 @@ private fun OnboardingScreen(
     onAction: (CompanionAction) -> Unit,
     openDiagnostics: Boolean = false,
     onOpenRide: (() -> Unit)?,
+    onExportJournal: (() -> Unit)? = null,
 ) {
     val colors = LocalVeloColors.current
 
@@ -394,7 +398,9 @@ private fun OnboardingScreen(
 
         // The last row of the screen and the smallest text on it: the
         // diagnostics block is a fact sheet, not a second control panel.
-        (state as? CompanionOnboardingState.Ready)?.let { DiagnosticsBlock(it.diagnostics, openDiagnostics) }
+        (state as? CompanionOnboardingState.Ready)?.let {
+            DiagnosticsBlock(it.diagnostics, openDiagnostics, onExportJournal)
+        }
     }
 }
 
@@ -443,7 +449,11 @@ private fun NoticeLine(notice: CompanionNotice, inProgress: Boolean) {
  * explaining the screen.
  */
 @Composable
-private fun DiagnosticsBlock(diagnostics: PairingDiagnostics, startOpen: Boolean = false) {
+private fun DiagnosticsBlock(
+    diagnostics: PairingDiagnostics,
+    startOpen: Boolean = false,
+    onExportJournal: (() -> Unit)? = null,
+) {
     val colors = LocalVeloColors.current
     var open by remember { mutableStateOf(startOpen) }
     var copied by remember { mutableStateOf(false) }
@@ -507,6 +517,19 @@ private fun DiagnosticsBlock(diagnostics: PairingDiagnostics, startOpen: Boolean
                     )
                 }
             }
+            onExportJournal?.let { export ->
+                OutlinedButton(
+                    onClick = export,
+                    modifier = Modifier.fillMaxWidth(),
+                    border = BorderStroke(VeloDimens.CARD_BORDER_DP.dp, colors.hairline),
+                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
+                ) {
+                    Text(
+                        text = stringResource(R.string.action_export_journal),
+                        style = MaterialTheme.typography.labelSmall,
+                    )
+                }
+            }
         }
     }
 }
diff --git a/companion/src/main/res/values/strings.xml b/companion/src/main/res/values/strings.xml
index 0ef4fd6..8fc6b7b 100644
--- a/companion/src/main/res/values/strings.xml
+++ b/companion/src/main/res/values/strings.xml
@@ -72,6 +72,8 @@
     <string name="action_forget_pair">Забыть пару</string>
     <string name="action_copy_log">Скопировать журнал</string>
     <string name="action_log_copied">Журнал скопирован</string>
+    <string name="action_export_journal">Поделиться журналом</string>
+    <string name="journal_export_chooser">Журнал сеанса</string>
 
     <!-- Диагностика: свёрнутая строка фактов, без logcat и без диалогов (INV-5). -->
     <string name="diagnostics_toggle">Диагностика</string>
diff --git a/primary/src/main/AndroidManifest.xml b/primary/src/main/AndroidManifest.xml
index 89db7f4..f076174 100644
--- a/primary/src/main/AndroidManifest.xml
+++ b/primary/src/main/AndroidManifest.xml
@@ -75,6 +75,17 @@
             android:name=".app.RideSessionService"
             android:exported="false"
             android:foregroundServiceType="connectedDevice|location" />
+
+        <!-- Manual journal export only (E01-REQ-92, INV-6): app-private cache, not exported. -->
+        <provider
+            android:name="androidx.core.content.FileProvider"
+            android:authorities="${applicationId}.journalfiles"
+            android:exported="false"
+            android:grantUriPermissions="true">
+            <meta-data
+                android:name="android.support.FILE_PROVIDER_PATHS"
+                android:resource="@xml/journal_file_paths" />
+        </provider>
     </application>
 
 </manifest>
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt b/primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt
index 72c16f8..004bb68 100644
--- a/primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt
+++ b/primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt
@@ -6,7 +6,12 @@ import android.content.Context
 import android.content.Intent
 import android.content.IntentFilter
 import androidx.core.content.ContextCompat
+import com.velocompanion.primary.journal.JournalDevice
+import com.velocompanion.primary.journal.JournalExport
+import com.velocompanion.primary.journal.PrimaryJournal
+import com.velocompanion.primary.journal.SessionJournal
 import com.velocompanion.primary.ble.LinkState
+import com.velocompanion.primary.ble.LinkLossReason
 import com.velocompanion.primary.link.BlePrimaryTransport
 import com.velocompanion.primary.link.IdentityAuthority
 import com.velocompanion.primary.link.LinkEventLog
@@ -33,6 +38,7 @@ import com.velocompanion.primary.platform.DeviceIdentity
 import com.velocompanion.primary.platform.PlatformCapabilities
 import com.velocompanion.primary.platform.PrimaryWakeLock
 import com.velocompanion.primary.platform.SystemMonotonicClock
+import com.velocompanion.primary.platform.SystemWallClock
 import com.velocompanion.primary.session.RideMetricsEngine
 import com.velocompanion.primary.session.RideSessionController
 import com.velocompanion.primary.session.RideSessionSync
@@ -52,6 +58,7 @@ import kotlinx.coroutines.flow.StateFlow
 import kotlinx.coroutines.flow.asStateFlow
 import kotlinx.coroutines.isActive
 import kotlinx.coroutines.launch
+import java.io.File
 import java.security.SecureRandom
 
 /**
@@ -127,6 +134,15 @@ class PrimaryPairingGraph(context: Context) {
     /** `sessionId` randomness lives in the app, never in `:protocol` (ADR-015). */
     private val secureRandom = SecureRandom()
 
+    /** Local session journal (docs/journal-format-v1.md); never leaves without the tester's share. */
+    private val journal = SessionJournal(
+        directory = File(appContext.filesDir, "journal"),
+        device = JournalDevice.PRIMARY,
+        monoClock = clock,
+        wallClock = SystemWallClock,
+    )
+    private val rideJournal = PrimaryJournal(journal, clock)
+
     /**
      * The only 1 Hz owner of the ride stream and its per-ride id (E01-REQ-108).
      * It starts on a confirmed, negotiated live link, duplicates immediately
@@ -140,6 +156,8 @@ class PrimaryPairingGraph(context: Context) {
         sendStream = ::onStreamFrame,
         enqueueAnnouncement = { frame -> outbound.trySend(frame).isSuccess },
         newSessionId = { secureRandom.nextLong().toULong() },
+        onSessionStarted = { id, monoMillis -> rideJournal.onSessionStarted(id, monoMillis) },
+        onSessionEnded = { id, monoMillis -> rideJournal.onSessionEnded(id, monoMillis) },
     )
 
     private var watchJob: Job? = null
@@ -244,6 +262,7 @@ class PrimaryPairingGraph(context: Context) {
     fun connect(): Boolean {
         refreshPlatformStatus()
         startSender()
+        rideJournal.onManualReconnect(clock.nowMillis())
         val started = coordinator.startSearch(clock.nowMillis())
         if (started) {
             searchOpen = true
@@ -279,6 +298,7 @@ class PrimaryPairingGraph(context: Context) {
     fun retry(): Boolean {
         refreshPlatformStatus()
         startSender()
+        rideJournal.onManualReconnect(clock.nowMillis())
         searchOpen = true
         val link = linkSlot.link
         val live = link != null && link.state.value is LinkState.Live
@@ -349,6 +369,10 @@ class PrimaryPairingGraph(context: Context) {
     /** The same journal as one text, ready for the clipboard. */
     fun linkEventsText(): String = events.text()
 
+    /** Share this phone's own session journal through the local share sheet (E01-REQ-92). */
+    fun exportJournal(chooserTitle: String): Boolean =
+        JournalExport.exportAndShare(appContext, journal, JournalDevice.PRIMARY, SystemWallClock, chooserTitle)
+
     /**
      * Every stream frame goes through the same data gate as the link: a stream
      * frame only leaves with a confirmed identity on a live link. Control
@@ -581,6 +605,7 @@ class PrimaryPairingGraph(context: Context) {
                 clock = clock,
                 localDeviceId = localDeviceId,
                 events = events,
+                onDrop = { kind -> rideJournal.onDrop(kind) },
             )
             when (val result = candidate.start()) {
                 is LinkStartResult.Refused -> {
@@ -630,6 +655,7 @@ class PrimaryPairingGraph(context: Context) {
             launch {
                 link.state.collect { state ->
                     _linkStage.value = state
+                    journalLinkState(state)
                     when (state) {
                         is LinkState.Live -> {
                             val now = clock.nowMillis()
@@ -725,6 +751,25 @@ class PrimaryPairingGraph(context: Context) {
         scope.launch { link.close() }
     }
 
+    /** The link state as the journal's metadata vocabulary (`docs/journal-format-v1.md`). */
+    private fun journalLinkState(state: LinkState) {
+        val name = when (state) {
+            LinkState.Idle -> "idle"
+            LinkState.Connecting -> "connecting"
+            is LinkState.Live -> "live"
+            is LinkState.Lost -> "lost"
+            LinkState.Closed -> "closed"
+        }
+        val reason = (state as? LinkState.Lost)?.reason?.let { loss ->
+            when (loss) {
+                LinkLossReason.PEER_CLOSED -> "peer_closed"
+                LinkLossReason.CONNECTION_FAILED -> "connection_failed"
+                LinkLossReason.LINK_ERROR -> "link_error"
+            }
+        }
+        rideJournal.onLinkState(name, reason)
+    }
+
     private fun enqueue(frames: List<Frame>) {
         frames.forEach { outbound.trySend(it) }
     }
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/link/BlePrimaryTransport.kt b/primary/src/main/kotlin/com/velocompanion/primary/link/BlePrimaryTransport.kt
index 0f09fd1..1da5fad 100644
--- a/primary/src/main/kotlin/com/velocompanion/primary/link/BlePrimaryTransport.kt
+++ b/primary/src/main/kotlin/com/velocompanion/primary/link/BlePrimaryTransport.kt
@@ -26,6 +26,8 @@ import com.velocompanion.primary.ble.LinkLossReason
 import com.velocompanion.primary.ble.LinkState
 import com.velocompanion.primary.ble.TransportError
 import com.velocompanion.primary.ble.TransportResult
+import com.velocompanion.primary.journal.DecodeDropWatcher
+import com.velocompanion.primary.journal.DropKind
 import com.velocompanion.primary.pairing.AnnouncePayload
 import com.velocompanion.primary.pairing.IDENTITY_SCHEMA_MAJOR
 import com.velocompanion.primary.pairing.IdentityPayload
@@ -41,6 +43,7 @@ import com.velocompanion.primary.platform.PermissionState
 import com.velocompanion.primary.platform.PlatformCapabilities
 import com.velocompanion.protocol.BulkFragmenter
 import com.velocompanion.protocol.BulkReassembler
+import com.velocompanion.protocol.DecodeCounters
 import com.velocompanion.protocol.DecodeResult
 import com.velocompanion.protocol.Frame
 import com.velocompanion.protocol.FrameCodec
@@ -96,11 +99,15 @@ class BlePrimaryTransport(
     private val localDeviceId: ByteArray,
     /** The link journal: every fact of this connection, for the screen (INV-5). */
     private val events: LinkEventLog = LinkEventLog(),
+    /** Drop counter observer for the session journal (E01-REQ-95). */
+    private val onDrop: (DropKind) -> Unit = {},
 ) : FrameTransport {
 
     private val appContext: Context = context.applicationContext
     private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
-    private val reassembler = BulkReassembler()
+    private val counters = DecodeCounters()
+    private val drops = DecodeDropWatcher(counters, onDrop)
+    private val reassembler = BulkReassembler(counters = counters)
 
     private val _state = MutableStateFlow<LinkState>(LinkState.Idle)
     override val state: StateFlow<LinkState> = _state.asStateFlow()
@@ -630,9 +637,13 @@ class BlePrimaryTransport(
     }
 
     private fun acceptFrameBytes(bytes: ByteArray): Int {
-        val decoded = FrameCodec.decode(bytes)
-        if (decoded !is DecodeResult.Decoded) return BluetoothGatt.GATT_FAILURE
+        val decoded = FrameCodec.decode(bytes, counters)
+        if (decoded !is DecodeResult.Decoded) {
+            drops.afterDecode()
+            return BluetoothGatt.GATT_FAILURE
+        }
         val acceptance = reassembler.accept(decoded.frame, clock.nowMillis())
+        drops.afterDecode()
         val complete = acceptance.result as? ReassemblyResult.Complete
             ?: return BluetoothGatt.GATT_SUCCESS
         incomingChannel.trySend(complete.frame)
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/platform/AndroidPlatform.kt b/primary/src/main/kotlin/com/velocompanion/primary/platform/AndroidPlatform.kt
index 89e2e5d..de7f1ad 100644
--- a/primary/src/main/kotlin/com/velocompanion/primary/platform/AndroidPlatform.kt
+++ b/primary/src/main/kotlin/com/velocompanion/primary/platform/AndroidPlatform.kt
@@ -118,6 +118,11 @@ object SystemMonotonicClock : MonotonicClock {
     override fun nowMillis(): Long = SystemClock.elapsedRealtime()
 }
 
+/** Wall clock for the human-readable journal field only. */
+object SystemWallClock : WallClock {
+    override fun nowEpochMillis(): Long = System.currentTimeMillis()
+}
+
 /** Состояние адаптера как значение; `BluetoothAdapter.getState` не бросает. */
 class AndroidBluetoothStatusSource(private val context: Context) : BluetoothStatusSource {
 
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/platform/PlatformContract.kt b/primary/src/main/kotlin/com/velocompanion/primary/platform/PlatformContract.kt
index 1e68a1b..268d5d7 100644
--- a/primary/src/main/kotlin/com/velocompanion/primary/platform/PlatformContract.kt
+++ b/primary/src/main/kotlin/com/velocompanion/primary/platform/PlatformContract.kt
@@ -169,6 +169,16 @@ fun interface MonotonicClock {
     fun nowMillis(): Long
 }
 
+/**
+ * Wall clock for the human-readable `wall` field of the session journal.
+ *
+ * Only the journal reads it; measurements use [MonotonicClock]. It is a seam so
+ * the line format stays byte-deterministic in JVM tests.
+ */
+fun interface WallClock {
+    fun nowEpochMillis(): Long
+}
+
 /** Состояние адаптера — значение, без диалогов и исключений (INV-5). */
 enum class BluetoothStatus {
     ON,
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/session/RideSessionController.kt b/primary/src/main/kotlin/com/velocompanion/primary/session/RideSessionController.kt
index f191c20..f8921e2 100644
--- a/primary/src/main/kotlin/com/velocompanion/primary/session/RideSessionController.kt
+++ b/primary/src/main/kotlin/com/velocompanion/primary/session/RideSessionController.kt
@@ -43,6 +43,10 @@ class RideSessionController(
     private val enqueueAnnouncement: (Frame) -> Boolean,
     private val newSessionId: () -> ULong,
     tickMillis: Long = RideStreamer.TICK_MILLIS,
+    /** Journal hook: one call when a new ride id is created, with its start moment. */
+    private val onSessionStarted: (sessionId: ULong, monoMillis: Long) -> Unit = { _, _ -> },
+    /** Journal hook: one call when the open ride closes with `ride_end`. */
+    private val onSessionEnded: (sessionId: ULong, monoMillis: Long) -> Unit = { _, _ -> },
 ) {
 
     private val streamer = RideStreamer(
@@ -117,7 +121,8 @@ class RideSessionController(
         }
 
         streamedLink = link
-        announcer.startSession()
+        val sessionId = announcer.startSession()
+        onSessionStarted(sessionId, nowMillis)
         if (peerSupportsRideSession) {
             announcer.requestAnnouncement()
             announcer.flush()
@@ -146,9 +151,13 @@ class RideSessionController(
     fun end(notifyPeer: Boolean, nowMillis: Long = clock.nowMillis()) {
         rideEnded = true
         streamedLink = null
+        val closingId = announcer.currentSessionId
         if (streamer.isActive) {
             streamer.end(notifyPeer = notifyPeer, nowMillis = nowMillis)
         }
         announcer.endSession()
+        if (closingId != null) {
+            onSessionEnded(closingId, nowMillis)
+        }
     }
 }
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt b/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
index 86cb57a..a1b7482 100644
--- a/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
+++ b/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
@@ -167,6 +167,9 @@ class PrimaryActivity : ComponentActivity() {
                         state = demo?.state ?: pairingScreen(input),
                         startOpen = demo?.openDiagnostics == true,
                         onAction = ::perform,
+                        onExportJournal = {
+                            graph.exportJournal(getString(R.string.journal_export_chooser))
+                        },
                     )
                 }
             }
@@ -292,6 +295,7 @@ private fun PairingScreen(
     state: PairingScreenState,
     startOpen: Boolean = false,
     onAction: (PairingAction) -> Unit,
+    onExportJournal: (() -> Unit)? = null,
 ) {
     val colors = LocalVeloColors.current
 
@@ -340,7 +344,9 @@ private fun PairingScreen(
 
         // The last row and the smallest text on the screen: a fact sheet for the
         // rider, not a second control panel (INV-5).
-        (state as? PairingScreenState.Ready)?.let { DiagnosticsBlock(it.diagnostics, startOpen) }
+        (state as? PairingScreenState.Ready)?.let {
+            DiagnosticsBlock(it.diagnostics, startOpen, onExportJournal)
+        }
     }
 }
 
@@ -387,7 +393,11 @@ private fun NoticeLine(notice: PairingNotice, inProgress: Boolean, searchingSeco
  * instead of explaining the screen.
  */
 @Composable
-private fun DiagnosticsBlock(diagnostics: PairingDiagnostics, startOpen: Boolean = false) {
+private fun DiagnosticsBlock(
+    diagnostics: PairingDiagnostics,
+    startOpen: Boolean = false,
+    onExportJournal: (() -> Unit)? = null,
+) {
     val colors = LocalVeloColors.current
     var open by remember { mutableStateOf(startOpen) }
     var copied by remember { mutableStateOf(false) }
@@ -447,6 +457,19 @@ private fun DiagnosticsBlock(diagnostics: PairingDiagnostics, startOpen: Boolean
                     )
                 }
             }
+            onExportJournal?.let { export ->
+                OutlinedButton(
+                    onClick = export,
+                    modifier = Modifier.fillMaxWidth(),
+                    border = BorderStroke(VeloDimens.CARD_BORDER_DP.dp, colors.hairline),
+                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text),
+                ) {
+                    Text(
+                        text = stringResource(R.string.action_export_journal),
+                        style = MaterialTheme.typography.labelSmall,
+                    )
+                }
+            }
         }
     }
 }
diff --git a/primary/src/main/res/values/strings.xml b/primary/src/main/res/values/strings.xml
index 0385fbb..f9cdd02 100644
--- a/primary/src/main/res/values/strings.xml
+++ b/primary/src/main/res/values/strings.xml
@@ -47,6 +47,8 @@
     <string name="action_forget_pair">Забыть пару</string>
     <string name="action_copy_log">Скопировать журнал</string>
     <string name="action_log_copied">Журнал скопирован</string>
+    <string name="action_export_journal">Поделиться журналом</string>
+    <string name="journal_export_chooser">Журнал сеанса</string>
     <string name="action_request_permissions">Разрешить</string>
     <string name="action_open_app_settings">Открыть настройки приложения</string>
     <string name="action_enable_bluetooth">Включить Bluetooth</string>
diff --git a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s09-journal-okr-plan.md b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s09-journal-okr-plan.md
new file mode 100644
index 0000000..7c5db8e
--- /dev/null
+++ b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s09-journal-okr-plan.md
@@ -0,0 +1,134 @@
+---
+title: 'Session journals and the OKR-1 and OKR-4 measurement'
+type: feature
+ticket: '9'
+created: '2026-12-16'
+status: built
+baseline_revision: '150d74f11f7398c00f12b5fb34b02daf91eb4b80'
+route: full
+route_source: auto
+risk: medium
+review: quick
+review_source: pinned
+lenses_ran: []
+review_loop_iteration: 0
+context:
+  - AGENTS.md
+  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
+  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
+  - _bmad-output/arch-velocompanion/arch-velocompanion.md
+  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
+  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
+---
+
+<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">
+
+## Intent
+
+**Traces:** E01-REQ-90, E01-REQ-91, E01-REQ-92, E01-REQ-93, E01-REQ-94, E01-REQ-95, E01-REQ-96, E01-REQ-97, E01-REQ-102, E01-REQ-103, E01-REQ-104, E01-REQ-109, OKR-1, OKR-4, INV-7, INV-6, E01-INV-5
+
+**Problem:** Neither phone writes a session journal, so there is no local record of session start, first frame, manual reconnects or drop counters, and neither OKR band can be measured from a 20-ride stand sample.
+
+**Approach:** Add one `docs/journal-format-v1.md` for both apps, a tested format/ring/export/counter writer and session lifecycle on each app over the `ride_session` id and `time_sync` offset, plus pure merge/measurement support and JVM tests; the physical-phone 20-ride sample remains an open hitl procedure.
+
+## Boundaries & Constraints
+
+**Always:** INV-7 — no telemetry/analytics/crash reporting; INV-6 — files stay local and leave only through the tester's manual share action; E01-INV-5 — no journal format, writer or I/O in `:protocol`. `session` is the 16-lowercase-hex form of the `ride_session` 64-bit id; `session=none` only for link-level lines outside a ride; the companion never invents an id and writes no ride-scoped lines for a v2.0 primary; telemetry before `ride_session` is displayed but not journaled; `first_frame` is at most once per session per companion process; same `ride_session` is a no-op and a different id closes the old session (`ride_end`) and opens the new; `ride_control(end)` writes `ride_end` on both sides with the same session; `session_start` once on the primary per new session; one `reconnect` per manual reconnect in a ride; primary records `unknown_type`, `bad_version`, `oversize`, `fragment_timeout`; three-file 2 MB ring; every line metadata only; builds only through `gradlew.bat`.
+
+**Never:** no protocol/frame/pairing-record changes, no journal code or format in `:protocol`, no new dependencies or version/version-literal changes, no E02 features beyond the tester export action, no upload/network destination or analytics, no PIN/key/`proof`/tag/notification text/contact names/coordinates in any line, no edits to the ticket file and no `tickets.py pull` or `mark`, no faked stand sample; do not redo story 1.14.
+
+## I/O & Edge-Case Matrix
+
+| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
+|----|----------|--------------|---------------------------|----------------|
+| E01-REQ-90, E01-REQ-91, E01-REQ-95, E01-REQ-102 | recorded session | events on both phones, injected bad frame | one `wall\|mono\|device\|session\|event\|k=v` line per event; ring 3×2 MB; drop counter lines appear | I/O failure never crashes the ride |
+| E01-REQ-92 | export tap | tested taps export | app shares its own journal via `ACTION_SEND`/FileProvider, no upload target | system screen unavailable leaves state |
+| E01-REQ-93, E01-REQ-94, E01-REQ-103, E01-REQ-104 | cold start + manual reconnect in one ride | primary and companion | `session_start` on primary, `first_frame` on companion, one `reconnect` for the manual action, same `session` in both files | no duplicate marks |
+| E01-REQ-103, E01-REQ-109 | reconnect + companion cold start mid-ride | same primary session | same 16-hex session; one `session_start`; at most one `first_frame` per session per process; reconnect same session | no new id derived |
+| E01-REQ-103, E01-REQ-109 | cold-started primary mid-ride | new session id announced | companion writes `ride_end` old session and opens new one | no local derivation |
+| E01-REQ-103, E01-REQ-109 | v2.0 primary, no `ride_session` | telemetry streams | companion displays/streams, writes no ride-scoped lines, invents no id | telemetry before id not journaled |
+| E01-REQ-109 | duplicate `ride_session`, then different id | session open | same id no-op; different id `ride_end` + new open | no extra `first_frame` |
+| link-level | line outside a ride | e.g. bond/identity/link state | `session=none`, excluded from ride merge | — |
+| E01-REQ-96 (OKR-1) | 20 rides | stand sample (open hitl) | ≥80% rides without a `reconnect`; arithmetic reported | sample not faked |
+| E01-REQ-97 (OKR-4) | 20 cold starts | stand sample (open hitl) | p95 `(first_frame.mono+offset)-session_start.mono` ≤4 s, offset from lowest-rtt `time_sync` | sample not faked |
+| PII | notification + pair handshake | sentinel text/coords/ids | no sentinel appears in either file; line keys restricted | test scan fails on leak |
+| extra | ring past three files | long session writes | newest three files exported oldest→newest, readable and ordered | no silent loss of current ride |
+
+</frozen-after-approval>
+
+## Code Map
+
+- `docs/journal-format-v1.md` — new single spec: line grammar, event/metric vocabulary, hex session, 3×2 MB ring file naming, merge/OKR arithmetic, PII rules, tester procedure.
+- `*/.../journal/JournalFormat.kt` (new, both apps) — pure line renderer/parser; canonical golden line `wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=8f14e45fceea167a|event=first_frame|sinceStart=1840|rtt=42`.
+- `*/.../journal/SessionJournal.kt` (new, both apps) — ring append/rotation, `exportText()`, drop recording; uses platform `MonotonicClock` + new `WallClock`.
+- `*/.../journal/PrimaryJournal.kt`, `CompanionJournal.kt` (new) — session lifecycle: primary `session_start`/`ride_end`/`reconnect`/counters/link state; companion adopt id, `first_frame` once/session/process, `time_sync`, close/switch, no id → no ride lines.
+- `*/.../journal/JournalMeasure.kt` (new, both apps) — pure parse/merge by session, time_sync offset (lowest rtt), OKR-1 share and OKR-4 p95.
+- `*/.../journal/JournalExport.kt` (new, both apps) — consolidated cache file + FileProvider `ACTION_SEND` chooser; manifest provider + `res/xml/journal_file_paths.xml`; strings for export action.
+- `primary/.../session/RideSessionController.kt` — add default session-start/end callbacks called once with id and moment; keep id/announce order unchanged.
+- `primary/.../app/PrimaryPairingGraph.kt` — own `PrimaryJournal`; wire callbacks, manual `connect`/`retry` reconnect, link state, drop observer, export method.
+- `primary/.../link/BlePrimaryTransport.kt`, companion `link/BleCompanionTransport.kt` — pass shared `DecodeCounters` to `BulkReassembler`, call optional drop observer on counter deltas.
+- `companion/.../ride/CompanionRideFeed.kt` — optional attached `CompanionJournal`; journal only accepted telemetry, `ride_session` transitions, `ride_control(end/start)`.
+- `companion/.../pairing/PairingClient.kt` — optional `time_sync` sample callback; `CompanionPairingGraph.kt` attaches journal, link state, time_sync and export.
+- `*/.../platform/PlatformContract.kt` (both, identical) + `AndroidPlatform.kt` — add `WallClock`/`SystemWallClock`.
+- `*/src/test/.../journal/*` — golden-line byte-identical test in both modules, ring/rotation/export order, counter lines, lifecycle/loopback, measurement/merge arithmetic, PII scan; `scripts/journal-okr.ps1` + spec for the tester's manual two-file measurement.
+
+## Tasks & Acceptance
+
+**Execution:**
+- [x] `docs/journal-format-v1.md` — write the single format/merge/OKR/PII spec — source of truth for both golden tests.
+- [x] `*/.../platform/PlatformContract.kt` + `AndroidPlatform.kt` — add injectable `WallClock` in both (keep copies byte-identical) — deterministic time in tests.
+- [x] `*/.../journal/JournalFormat.kt` + `SessionJournal.kt` + `JournalExport.kt` + manifest/xml/strings — format, ring, export — E01-REQ-90/91/92/102.
+- [x] `*/.../journal/PrimaryJournal.kt` and `CompanionJournal.kt` — lifecycle, marks, counters — E01-REQ-93/94/95/103/104/109.
+- [x] `primary/.../RideSessionController.kt`, `PrimaryPairingGraph.kt`, transports; companion feed, `PairingClient.kt`, `CompanionPairingGraph.kt` — wire journals without changing protocol/session ordering.
+- [x] `*/.../journal/JournalMeasure.kt` + `scripts/journal-okr.ps1` — merge/offset/bands and tester procedure.
+- [x] JVM tests in both modules: byte-identical golden line, rotation/ordering, counters, loopback session lifecycle, v2.0/no-invent, duplicate/switch, PII scan, measurement — cover every matrix row not requiring phones.
+- [x] Run `gradlew.bat test check lint assembleDebug assembleRelease` plus clean worktree check; commit plan + change on `feat/e01-s09-journal-okr`, push, open PR against `main` (no merge/release/version bump); record stand/OKR stand sample as open with procedure.
+
+**Acceptance Criteria:**
+- E01-REQ-90/91/102: WHEN either app records an event, it writes one `wall|mono|device|session|event|k=v` line into a three-file 2 MB ring.
+- E01-REQ-92: WHEN the tester exports, the app shares its own journal file through a local share intent with no upload destination.
+- E01-REQ-93/94/104: WHEN a ride starts and a manual reconnect occurs, primary writes one `session_start` and one `reconnect`; companion writes `first_frame` on the first telemetry of that session.
+- E01-REQ-95: WHEN a bad frame triggers a drop, the matching `unknown_type`/`bad_version`/`oversize`/`fragment_timeout` line is written.
+- E01-REQ-103/109: every ride line carries the adopted 16-hex `session`; both files merge by it; no id is invented or derived; v2.0 companion writes no ride lines; repeated id is a no-op and a different id closes old with `ride_end` then opens new.
+- E01-REQ-96/97: pure measurement computes share without reconnect and p95 gap via time_sync offset with documented arithmetic; stand bands remain open hitl.
+- INV-6/INV-7/E01-INV-5: local only, no telemetry/upload, no journal in `:protocol`, no PII in any line.
+
+## Implementation Notes
+
+- 2026-12-16 — headless end-to-end build on `feat/e01-s09-journal-okr` from `150d74f11f7398c00f12b5fb34b02daf91eb4b80`; the ticket `hitl: true` stand items stay open and no sample was fabricated.
+- 2026-12-16 — both apps have the same `journal` package (mirrored by hand, package-only differences): `JournalFormat` (fixed order `wall|mono|device|session|event|k=v`, 16-hex session), `SessionJournal` (generation-named `journal-v1-NNNNNN.log` ring, three files, 2 MiB cap, oldest→newest export), `JournalExport` (cache file + FileProvider `ACTION_SEND`, manifest provider, no network permission), `DecodeDropWatcher` and `JournalMeasure`. `docs/journal-format-v1.md` is the single spec; `JournalGoldenLineTest` asserts the identical golden literal in both modules.
+- 2026-12-16 — primary: `RideSessionController` gained default session-start/end callbacks called once with the generated id and its moment; `PrimaryPairingGraph` owns `PrimaryJournal`, writes `session_start`/`ride_end`, one `reconnect` for each rider-initiated primary Connect/Retry in an open ride (automatic restores write none), link-state lines, and drop lines from both transports via the shared `DecodeCounters`/`BulkReassembler`. Companion: `CompanionRideFeed` attaches `CompanionJournal`; it adopts only `ride_session`, writes `first_frame` once per session per process only for accepted telemetry, closes with `ride_end` on `ride_control(end)` or a different id, and writes `time_sync` from `PairingClient`'s completed samples. v2.0 primary leaves no ride lines and invents no id.
+- 2026-12-16 — measured bands on synthetic fixtures only: OKR-1 share and OKR-4 nearest-rank p95 recomputed with the lowest-rtt `time_sync` offset; `scripts/journal-okr.ps1` produced the same arithmetic on a 20-ride temporary fixture (16/20=80.0%, p95=2900 ms at 4 s bar) and was not saved as a stand record.
+- 2026-12-16 — verification so far: `.\gradlew.bat test`, `check`, `lint`, `assembleDebug`, `assembleRelease` = BUILD SUCCESSFUL; new tests in both modules pass; `:protocol` untouched. Final clean-worktree build and PR steps are recorded below.
+- 2026-12-16 — final verification after the review patch: `.\gradlew.bat test check lint assembleDebug assembleRelease` = BUILD SUCCESSFUL (204 tasks). Clean detached worktree at baseline `150d74f` with the 48 changed/untracked source files copied in and `local.properties` copied only for the build: `.\gradlew.bat test assembleDebug assembleRelease` = BUILD SUCCESSFUL (188 tasks); worktree removed afterwards. `pwsh`/Windows PowerShell 5.1 run of `scripts/journal-okr.ps1` on a temporary 20-ride fixture gave 16/20 = 80.0% OKR-1 and p95 2900 ms OKR-4 (fixture only, not saved).
+- 2026-12-16 — emulator evidence (Pixel_9 API 37, debug APKs): both apps launched; diagnostics expanded and the new «Поделиться журналом» action opened the system share chooser with a single content URI (`content://com.velocompanion.primary.journalfiles/journal_export/velocompanion-journal-v1-primary-<UTC>.txt` and the companion equivalent), and `run-as` showed the app-private cache export file. The test journals were empty because the emulator has no BLE peer; two-phone KPI collection remains open.
+- 2026-12-16 — open hitl items: the two-phone stand sample of 20 rides and 20 cold starts, export of both journal files per ride, merge by `session` and the actual OKR-1/OKR-4 bands (procedure in `docs/journal-format-v1.md` §4); no stand record was fabricated. Also unverified on two phones: real BLE drop-counter injection on hardware and the full reconnect/cold-start flows.
+
+## Plan Change Log
+
+## Review Triage Log
+
+- 2026-12-16 — independent quick-review lens was not launched: subagents are unavailable at this delegation depth (`lenses_ran: []`). A standalone quick prompt with the plan, context files, `AGENTS.md` and the full diff inlined was written beside this plan as `story-e01-s09-journal-okr-plan.quick.md` for a fresh session; self-review (quick lens applied by inspection) is recorded below.
+  - `medium` → patch: companion `time_sync` could complete before `ride_session` and be tagged `session=none`, leaving a short cold-start ride with no session-scoped offset for OKR-4. Patched `CompanionJournal.onRideSession` to carry the latest completed `offset`/`rtt` under the newly adopted session, updated the spec and `CompanionJournalTest`, reran tests and full verification.
+  - `low` → patch: the companion golden-line test file comment differed from the primary mirror though the expected literal already matched byte-for-byte. Recopied the exact mirror with only the package changed.
+  - `false` → not changed: automatic link restores might be counted as manual reconnects and fail OKR-1. Verified `PrimaryPairingGraph` calls `rideJournal.onManualReconnect` only from the rider's UI `connect()`/`retry()` paths while a primary-open session exists; `maybeOpenLink` and the auto-connect scheduler do not call it. Loopback test covers one reconnect event for the manual action.
+  - `false` → not changed: a v2.0 primary might cause companion ride lines with an invented id. Verified `CompanionRideFeed` invokes `CompanionJournal` only on accepted `ride_session`/telemetry/end paths and `CompanionJournal` has a null session without an adopted id; `CompanionJournalTest` covers the v2.0 no-lines case.
+  - `false` → not changed: a link-level `session=none` line might enter the ride merge. Verified `JournalMeasure.merge` keeps non-null sessions only in `sessions` and routes `session=none` to `linkLines`; `JournalMeasureTest` covers it.
+
+## Design Notes
+
+- The line is key=value fields in fixed order (`wall`, `mono`, `device`, `session`, `event`, then event metrics in declared order), the `ts|event|key=value` requirement resolved by the story Note. `session` is `id.toString(16).padStart(16,'0')`; rings are generation-named `journal-v1-NNNNNN.log`, at most three newest, 2 MiB each, export concatenates oldest→newest.
+- Manual `reconnect` is written by primary when the rider triggers primary's Connect/Retry while a ride session is open; automatic link restores do not produce it.
+- OKR-4 gap = `(earliest_first_frame.mono + offset) - session_start.mono`, where `offset` is from the session's `time_sync` line with smallest `rtt`; p95 is nearest-rank. This arithmetic matches ADR-015 and is used by both the Kotlin measurement and the tester script.
+
+## Verification
+
+**Commands:**
+- `.\gradlew.bat :primary:test :companion:test :protocol:test` — expected: new journal tests green, protocol untouched.
+- `.\gradlew.bat test check lint assembleDebug assembleRelease` — expected: BUILD SUCCESSFUL, purity/parity/platform guards green.
+- `git diff --check` and `git status --short` — clean tracked diff, no secrets/artifacts.
+- Clean detached worktree build (`.\gradlew.bat test assembleDebug assembleRelease`) — expected success with `local.properties` copied only for the build and removed after.
+- `pwsh scripts/journal-okr.ps1` on synthetic fixture — arithmetic matches `JournalMeasure` tests (not a stand sample).
+
+**Manual checks (hitl, open):**
+- Two-phone stand: 20 rides + 20 cold starts, export both journals per ride, merge by session, record OKR-1 ≥80% and OKR-4 p95 ≤4 s; no stand sample has been fabricated on the JVM.
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/journal/CompanionJournal.kt b/companion/src/main/kotlin/com/velocompanion/companion/journal/CompanionJournal.kt
new file mode 100644
index 0000000..29911e8
--- /dev/null
+++ b/companion/src/main/kotlin/com/velocompanion/companion/journal/CompanionJournal.kt
@@ -0,0 +1,157 @@
+package com.velocompanion.companion.journal
+
+import com.velocompanion.companion.platform.MonotonicClock
+
+/**
+ * Journal lifecycle of `companion` (`docs/journal-format-v1.md`): adopt the id
+ * from `ride_session` and never derive one (E01-REQ-109), write `first_frame`
+ * at most once per session per process, close on `ride_control(end)` or on a
+ * different id, and journal `time_sync`, link state and drop counters.
+ *
+ * With no adopted id (v2.0 primary or telemetry before `ride_session`) ride
+ * lines are not written at all.
+ */
+class CompanionJournal(
+    private val journal: SessionJournal,
+    private val clock: MonotonicClock,
+) {
+
+    /** Ids ever adopted in this process: a repeated `ride_session` is a no-op. */
+    private val seenSessionIds: MutableSet<ULong> = mutableSetOf()
+    private val firstFrameSessions: MutableSet<ULong> = mutableSetOf()
+    private val sessionDropCounts: MutableMap<String, Int> = mutableMapOf()
+    private val outsideDropCounts: MutableMap<String, Int> = mutableMapOf()
+
+    private var currentSessionId: ULong? = null
+    private var sessionOpenedMono: Long? = null
+    private var lastOffsetMillis: Long? = null
+    private var lastRttMillis: Long? = null
+
+    /** The open journal session, or `null` when no id is adopted. */
+    val sessionId: ULong?
+        @Synchronized get() = currentSessionId
+
+    /**
+     * `ride_session` arrived. The same id (or an id already adopted in this
+     * process) is a no-op; a different new id closes the open session with
+     * `ride_end` and opens the new one.
+     */
+    @Synchronized
+    fun onRideSession(id: ULong, monoMillis: Long = clock.nowMillis()) {
+        if (id in seenSessionIds) return
+        seenSessionIds += id
+        currentSessionId?.let { old ->
+            journal.record(
+                session = old,
+                event = JournalEvent.RIDE_END,
+                metrics = sinceStart(monoMillis),
+                monoMillis = monoMillis,
+            )
+        }
+        currentSessionId = id
+        sessionOpenedMono = monoMillis
+        sessionDropCounts.clear()
+        // If a time_sync exchange already completed on this link before the id
+        // arrived, carry that valid offset under the new session so OKR-4 is
+        // measurable even when the ride is shorter than the 30 s cadence.
+        val offset = lastOffsetMillis
+        val rtt = lastRttMillis
+        if (offset != null && rtt != null) {
+            journal.record(
+                session = id,
+                event = JournalEvent.TIME_SYNC,
+                metrics = listOf(
+                    JournalMetric("offset", offset.toString()),
+                    JournalMetric("rtt", rtt.toString()),
+                ),
+                monoMillis = monoMillis,
+            )
+        }
+    }
+
+    /** First `telemetry` applied for the open session: one `first_frame` per process. */
+    @Synchronized
+    fun onTelemetry(monoMillis: Long = clock.nowMillis()) {
+        val id = currentSessionId ?: return
+        if (!firstFrameSessions.add(id)) return
+        val metrics = buildList {
+            addAll(sinceStart(monoMillis))
+            lastRttMillis?.let { add(JournalMetric("rtt", it.toString())) }
+        }
+        journal.record(
+            session = id,
+            event = JournalEvent.FIRST_FRAME,
+            metrics = metrics,
+            monoMillis = monoMillis,
+        )
+    }
+
+    /** `ride_control(end)` arrived: close the open journal session with the same id. */
+    @Synchronized
+    fun onRideControlEnd(monoMillis: Long = clock.nowMillis()) {
+        val id = currentSessionId ?: return
+        journal.record(
+            session = id,
+            event = JournalEvent.RIDE_END,
+            metrics = sinceStart(monoMillis),
+            monoMillis = monoMillis,
+        )
+        currentSessionId = null
+        sessionOpenedMono = null
+    }
+
+    /** One completed `time_sync` exchange; ride-scoped when a session is open. */
+    @Synchronized
+    fun onTimeSync(
+        offsetMillis: Long,
+        rttMillis: Long,
+        monoMillis: Long = clock.nowMillis(),
+    ) {
+        lastOffsetMillis = offsetMillis
+        lastRttMillis = rttMillis
+        journal.record(
+            session = currentSessionId,
+            event = JournalEvent.TIME_SYNC,
+            metrics = listOf(
+                JournalMetric("offset", offsetMillis.toString()),
+                JournalMetric("rtt", rttMillis.toString()),
+            ),
+            monoMillis = monoMillis,
+        )
+    }
+
+    /** A link-state transition; ride-scoped when a journal session is open. */
+    @Synchronized
+    fun onLinkState(state: String, reason: String? = null, monoMillis: Long = clock.nowMillis()) {
+        val metrics = buildList {
+            add(JournalMetric("state", state))
+            if (reason != null) add(JournalMetric("reason", reason))
+        }
+        journal.record(
+            session = currentSessionId,
+            event = JournalEvent.LINK_STATE,
+            metrics = metrics,
+            monoMillis = monoMillis,
+        )
+    }
+
+    /** A dropped frame/fragment; `count` is cumulative for the scope. */
+    @Synchronized
+    fun onDrop(kind: DropKind, monoMillis: Long = clock.nowMillis()) {
+        val event = kind.event
+        val counts = if (currentSessionId != null) sessionDropCounts else outsideDropCounts
+        val count = (counts[event.wire] ?: 0) + 1
+        counts[event.wire] = count
+        journal.record(
+            session = currentSessionId,
+            event = event,
+            metrics = listOf(JournalMetric("count", count.toString())),
+            monoMillis = monoMillis,
+        )
+    }
+
+    private fun sinceStart(monoMillis: Long): List<JournalMetric> {
+        val start = sessionOpenedMono ?: return emptyList()
+        return listOf(JournalMetric("sinceStart", (monoMillis - start).coerceAtLeast(0L).toString()))
+    }
+}
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/journal/DecodeDropWatcher.kt b/companion/src/main/kotlin/com/velocompanion/companion/journal/DecodeDropWatcher.kt
new file mode 100644
index 0000000..2f47538
--- /dev/null
+++ b/companion/src/main/kotlin/com/velocompanion/companion/journal/DecodeDropWatcher.kt
@@ -0,0 +1,30 @@
+﻿package com.velocompanion.companion.journal
+
+import com.velocompanion.protocol.DecodeCounters
+
+/**
+ * Turns protocol drop-counter increments into journal drop events
+ * (E01-REQ-95). The counters stay protocol state; this app-side watcher only
+ * compares the totals after a decode/reassembly step and reports each increase
+ * once as its [DropKind].
+ */
+class DecodeDropWatcher(
+    private val counters: DecodeCounters,
+    private val onDrop: (DropKind) -> Unit,
+) {
+
+    private var previous: Map<String, Int> = counters.totals()
+
+    /** Call after a decode or reassembly step copied the counters. */
+    fun afterDecode() {
+        val current = counters.totals()
+        current.forEach { (name, total) ->
+            val delta = total - (previous[name] ?: 0)
+            if (delta > 0) {
+                val kind = DropKind.fromCounter(name)
+                if (kind != null) repeat(delta) { onDrop(kind) }
+            }
+        }
+        previous = current
+    }
+}
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/journal/JournalExport.kt b/companion/src/main/kotlin/com/velocompanion/companion/journal/JournalExport.kt
new file mode 100644
index 0000000..5d6db46
--- /dev/null
+++ b/companion/src/main/kotlin/com/velocompanion/companion/journal/JournalExport.kt
@@ -0,0 +1,76 @@
+﻿package com.velocompanion.companion.journal
+
+import android.app.Activity
+import android.content.ClipData
+import android.content.Context
+import android.content.Intent
+import androidx.core.content.FileProvider
+import com.velocompanion.companion.platform.WallClock
+import java.io.File
+import java.time.Instant
+import java.time.ZoneOffset
+import java.time.format.DateTimeFormatter
+
+/**
+ * Manual journal export (E01-REQ-92, INV-6): the tester taps the action, the
+ * app writes one consolidated file under its cache and shares that file with
+ * the system share sheet. No upload target is added, no network permission is
+ * used, and nothing leaves the phone until the tester picks a share target.
+ */
+object JournalExport {
+
+    const val EXPORT_DIR: String = "journal-export"
+    const val MIME_TYPE: String = "text/plain"
+
+    private val stampFormatter: DateTimeFormatter =
+        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC)
+
+    /** The authority declared in the manifest provider. */
+    fun authority(packageName: String): String = "$packageName.journalfiles"
+
+    /** Write the ordered ring content into `cacheDir/journal-export/` and return it, or `null`. */
+    fun writeExport(
+        cacheDir: File,
+        journal: SessionJournal,
+        device: JournalDevice,
+        wallClock: WallClock,
+    ): File? {
+        val directory = File(cacheDir, EXPORT_DIR)
+        if (!directory.exists() && !directory.mkdirs()) return null
+        val stamp = stampFormatter.format(Instant.ofEpochMilli(wallClock.nowEpochMillis()))
+        val file = File(directory, "velocompanion-journal-v1-${device.wire}-$stamp.txt")
+        return runCatching {
+            file.writeText(journal.exportText(), Charsets.UTF_8)
+            file
+        }.getOrNull()
+    }
+
+    /** Build the one local share intent; exposed for structural tests. */
+    fun shareIntent(context: Context, file: File, chooserTitle: String): Intent {
+        val uri = FileProvider.getUriForFile(context, authority(context.packageName), file)
+        val send = Intent(Intent.ACTION_SEND).apply {
+            type = MIME_TYPE
+            putExtra(Intent.EXTRA_STREAM, uri)
+            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
+            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
+        }
+        return Intent.createChooser(send, chooserTitle).apply {
+            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
+        }
+    }
+
+    /** Export and open the chooser; `false` when the platform refuses. */
+    fun exportAndShare(
+        context: Context,
+        journal: SessionJournal,
+        device: JournalDevice,
+        wallClock: WallClock,
+        chooserTitle: String,
+    ): Boolean {
+        val file = writeExport(context.cacheDir, journal, device, wallClock) ?: return false
+        return runCatching {
+            context.startActivity(shareIntent(context, file, chooserTitle))
+            true
+        }.getOrDefault(false)
+    }
+}
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/journal/JournalFormat.kt b/companion/src/main/kotlin/com/velocompanion/companion/journal/JournalFormat.kt
new file mode 100644
index 0000000..5a77d2c
--- /dev/null
+++ b/companion/src/main/kotlin/com/velocompanion/companion/journal/JournalFormat.kt
@@ -0,0 +1,175 @@
+﻿package com.velocompanion.companion.journal
+
+import java.time.Instant
+import java.time.ZoneOffset
+import java.time.format.DateTimeFormatter
+
+/** The device that wrote a journal line. */
+enum class JournalDevice(val wire: String) {
+    PRIMARY("primary"),
+    COMPANION("companion"),
+}
+
+/** Event names of `docs/journal-format-v1.md`. */
+enum class JournalEvent(val wire: String) {
+    SESSION_START("session_start"),
+    FIRST_FRAME("first_frame"),
+    FRAME_GAP("frame_gap"),
+    STALE("stale"),
+    RECONNECT("reconnect"),
+    TAP("tap"),
+    APPLIED("applied"),
+    RIDE_END("ride_end"),
+    TIME_SYNC("time_sync"),
+    LINK_STATE("link_state"),
+    BOND_CREATED("bond_created"),
+    IDENTITY_MISMATCH("identity_mismatch"),
+    UNKNOWN_TYPE("unknown_type"),
+    BAD_VERSION("bad_version"),
+    OVERSIZE("oversize"),
+    FRAGMENT_TIMEOUT("fragment_timeout"),
+    BAD_FRAGMENT("bad_fragment"),
+    MALFORMED("malformed"),
+    UNKNOWN_EVENT("unknown_event"),
+    FILTERED("filtered"),
+}
+
+/** Capture drop counters that have a journal line of their own. */
+enum class DropKind(val event: JournalEvent) {
+    UNKNOWN_TYPE(JournalEvent.UNKNOWN_TYPE),
+    BAD_VERSION(JournalEvent.BAD_VERSION),
+    OVERSIZE(JournalEvent.OVERSIZE),
+    FRAGMENT_TIMEOUT(JournalEvent.FRAGMENT_TIMEOUT),
+    BAD_FRAGMENT(JournalEvent.BAD_FRAGMENT),
+    MALFORMED(JournalEvent.MALFORMED);
+
+    companion object {
+        /** `DecodeCounters.totals()` key to its journal event, or `null` if none. */
+        fun fromCounter(name: String): DropKind? = entries.firstOrNull { it.event.wire == name }
+    }
+}
+
+/** One `key=value` metric; keys and values are restricted to metadata. */
+data class JournalMetric(val key: String, val value: String)
+
+/** One parsed journal line. `session` is `null` for `session=none`. */
+data class ParsedJournalLine(
+    val wall: String,
+    val mono: Long,
+    val device: String,
+    val session: String?,
+    val event: String,
+    val metrics: List<JournalMetric>,
+    val raw: String,
+) {
+    fun metric(key: String): String? = metrics.firstOrNull { it.key == key }?.value
+}
+
+/**
+ * Format v1 of the session journal (`docs/journal-format-v1.md`).
+ *
+ * One format for both apps; `:protocol` holds none of it (E01-INV-5). The
+ * renderer is deterministic: the same field inputs produce the same bytes in
+ * both modules, which the golden-line tests assert against one literal.
+ */
+object JournalFormat {
+
+    const val VERSION: String = "v1"
+    const val SESSION_NONE: String = "none"
+    const val FILE_PREFIX: String = "journal-v1-"
+    const val FILE_SUFFIX: String = ".log"
+    const val MAX_FILE_BYTES: Long = 2L * 1024L * 1024L
+    const val MAX_FILES: Int = 3
+
+    /** `wall` is human-readable UTC; measurements use `mono`. */
+    private val wallFormatter: DateTimeFormatter =
+        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
+
+    private val metricKeyPattern = Regex("^[a-z][A-Za-z0-9]*$")
+    private val metricValuePattern = Regex("^[A-Za-z0-9_.:-]+$")
+
+    /** The canonical 16 lowercase hex digits of a 64-bit session id. */
+    fun hex16(id: ULong): String = id.toString(16).lowercase().padStart(16, '0')
+
+    /** The `session` field: 16 hex digits, or `none` outside an open ride. */
+    fun sessionValue(id: ULong?): String = id?.let { hex16(it) } ?: SESSION_NONE
+
+    /** Render one line without the trailing newline. */
+    fun render(
+        wallEpochMillis: Long,
+        monoMillis: Long,
+        device: JournalDevice,
+        session: ULong?,
+        event: JournalEvent,
+        metrics: List<JournalMetric> = emptyList(),
+    ): String {
+        require(monoMillis >= 0L) { "mono must not be negative: $monoMillis" }
+        val builder = StringBuilder(128)
+        builder.append("wall=").append(formatWall(wallEpochMillis))
+        builder.append("|mono=").append(monoMillis)
+        builder.append("|device=").append(device.wire)
+        builder.append("|session=").append(sessionValue(session))
+        builder.append("|event=").append(event.wire)
+        metrics.forEach { metric ->
+            require(metricKeyPattern.matches(metric.key)) { "invalid journal metric key: ${metric.key}" }
+            require(metricValuePattern.matches(metric.value)) {
+                "invalid journal metric value for ${metric.key}"
+            }
+            require(metric.key != "wall" && metric.key != "mono" && metric.key != "device" &&
+                metric.key != "session" && metric.key != "event") {
+                "reserved journal field as metric: ${metric.key}"
+            }
+            builder.append('|').append(metric.key).append('=').append(metric.value)
+        }
+        return builder.toString()
+    }
+
+    /** UTC ISO-8601 with milliseconds, e.g. `2026-12-10T09:14:02.418Z`. */
+    fun formatWall(epochMillis: Long): String = wallFormatter.format(Instant.ofEpochMilli(epochMillis))
+
+    /** Parse one line; malformed or unknown lines return `null` and are ignored by the merge. */
+    fun parse(raw: String): ParsedJournalLine? {
+        val tokens = raw.split('|')
+        if (tokens.size < 5) return null
+        val fields = tokens.map { token ->
+            val equals = token.indexOf('=')
+            if (equals <= 0) return null
+            token.substring(0, equals) to token.substring(equals + 1)
+        }
+        if (fields[0].first != "wall" ||
+            fields[1].first != "mono" ||
+            fields[2].first != "device" ||
+            fields[3].first != "session" ||
+            fields[4].first != "event"
+        ) {
+            return null
+        }
+        val wall = fields[0].second
+        val mono = fields[1].second.toLongOrNull() ?: return null
+        val device = fields[2].second
+        if (device != JournalDevice.PRIMARY.wire && device != JournalDevice.COMPANION.wire) return null
+        val sessionText = fields[3].second
+        val session = if (sessionText == SESSION_NONE) {
+            null
+        } else {
+            if (!Regex("^[0-9a-f]{16}$").matches(sessionText)) return null
+            sessionText
+        }
+        val event = fields[4].second
+        if (event.isEmpty()) return null
+        val metrics = fields.drop(5).map { (key, value) ->
+            if (key.isEmpty() || key in setOf("wall", "mono", "device", "session", "event")) return null
+            JournalMetric(key, value)
+        }
+        if (metrics.map { it.key }.toSet().size != metrics.size) return null
+        return ParsedJournalLine(
+            wall = wall,
+            mono = mono,
+            device = device,
+            session = session,
+            event = event,
+            metrics = metrics,
+            raw = raw,
+        )
+    }
+}
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/journal/JournalMeasure.kt b/companion/src/main/kotlin/com/velocompanion/companion/journal/JournalMeasure.kt
new file mode 100644
index 0000000..b055e76
--- /dev/null
+++ b/companion/src/main/kotlin/com/velocompanion/companion/journal/JournalMeasure.kt
@@ -0,0 +1,233 @@
+﻿package com.velocompanion.companion.journal
+
+/** The chosen `time_sync` offset for one session (smallest RTT). */
+data class OffsetChoice(val offsetMillis: Long, val rttMillis: Long)
+
+/** One session's events ordered on the primary clock. */
+data class MergedSession(val session: String, val events: List<MergedJournalEvent>)
+
+/** One merged event; `primaryMono` is `null` when no offset is known. */
+data class MergedJournalEvent(
+    val session: String,
+    val device: String,
+    val event: String,
+    val monoMillis: Long,
+    val primaryMonoMillis: Long?,
+    val wall: String,
+    val metrics: Map<String, String>,
+)
+
+/** The two files merged by `session`; `session=none` lines stay in [linkLines]. */
+data class MergedJournal(
+    val sessions: Map<String, MergedSession>,
+    val linkLines: List<ParsedJournalLine>,
+    val malformedLineCount: Int,
+    val offsets: Map<String, OffsetChoice>,
+)
+
+data class Okr1Result(
+    val rides: Int,
+    val ridesWithoutManualReconnect: Int,
+    val sharePercent: Double,
+    val passable: Boolean,
+    val requiredRides: Int,
+    val passablePercent: Double,
+)
+
+data class Okr4Result(
+    val gapsMillis: List<Long>,
+    val p95Millis: Long?,
+    val sessionsMeasured: Int,
+    val missingFirstFrameSessions: List<String>,
+    val missingOffsetSessions: List<String>,
+    val passable: Boolean,
+    val requiredSamples: Int,
+    val goodLimitMillis: Long,
+    val passableLimitMillis: Long,
+)
+
+data class JournalMeasurement(
+    val merged: MergedJournal,
+    val okr1: Okr1Result,
+    val okr4: Okr4Result,
+)
+
+/**
+ * Pure merge and OKR arithmetic of `docs/journal-format-v1.md`.
+ *
+ * Merge groups lines by the 16-hex `session` (skipping `session=none`), orders
+ * events after converting companion `mono` to the primary clock with the
+ * lowest-RTT `time_sync` offset of that session, and computes the OKR-1 share
+ * and the OKR-4 nearest-rank p95. No file access, no clocks, no protocol.
+ */
+object JournalMeasure {
+
+    const val REQUIRED_RIDES: Int = 20
+    const val PASSABLE_PERCENT: Double = 80.0
+    const val REQUIRED_SAMPLES: Int = 20
+    const val GOOD_LIMIT_MILLIS: Long = 4_000L
+    const val PASSABLE_LIMIT_MILLIS: Long = 8_000L
+
+    fun measure(primaryText: String, companionText: String): JournalMeasurement {
+        val merged = merge(primaryText, companionText)
+        return JournalMeasurement(
+            merged = merged,
+            okr1 = okr1(merged),
+            okr4 = okr4(merged),
+        )
+    }
+
+    /** Merge two exported journal texts by `session`. */
+    fun merge(primaryText: String, companionText: String): MergedJournal {
+        val primaryLines = parseText(primaryText)
+        val companionLines = parseText(companionText)
+        val malformed = primaryLines.malformed + companionLines.malformed
+        val all = primaryLines.lines + companionLines.lines
+        val linkLines = all.filter { it.session == null }
+
+        val offsets = optimalOffsets(companionLines.lines)
+        val grouped = linkedMapOf<String, MutableList<Pair<ParsedJournalLine, Int>>>()
+        all.filter { it.session != null }.forEachIndexed { index, line ->
+            grouped.getOrPut(checkNotNull(line.session)) { mutableListOf() } += line to index
+        }
+        val sessions = linkedMapOf<String, MergedSession>()
+        grouped.forEach { (session, entries) ->
+            val offset = offsets[session]?.offsetMillis
+            val events = entries.map { (line, index) ->
+                val primaryMono = when (line.device) {
+                    JournalDevice.PRIMARY.wire -> line.mono
+                    else -> offset?.let { line.mono + it }
+                }
+                MergedJournalEvent(
+                    session = session,
+                    device = line.device,
+                    event = line.event,
+                    monoMillis = line.mono,
+                    primaryMonoMillis = primaryMono,
+                    wall = line.wall,
+                    metrics = line.metrics.associate { it.key to it.value },
+                ) to index
+            }.sortedWith(
+                compareBy<Pair<MergedJournalEvent, Int>> { it.first.primaryMonoMillis ?: Long.MAX_VALUE }
+                    .thenBy { it.second },
+            ).map { it.first }
+            sessions[session] = MergedSession(session, events)
+        }
+        return MergedJournal(
+            sessions = sessions,
+            linkLines = linkLines,
+            malformedLineCount = malformed,
+            offsets = offsets,
+        )
+    }
+
+    /** OKR-1: share of rides (primary `session_start`) without a `reconnect`. */
+    fun okr1(merged: MergedJournal): Okr1Result {
+        val rideSessions = rideSessions(merged)
+        var withoutReconnect = 0
+        rideSessions.forEach { session ->
+            val hasReconnect = merged.sessions[session]?.events?.any {
+                it.device == JournalDevice.PRIMARY.wire && it.event == JournalEvent.RECONNECT.wire
+            } == true
+            if (!hasReconnect) withoutReconnect++
+        }
+        val share = if (rideSessions.isEmpty()) 0.0 else {
+            withoutReconnect.toDouble() / rideSessions.size.toDouble() * 100.0
+        }
+        return Okr1Result(
+            rides = rideSessions.size,
+            ridesWithoutManualReconnect = withoutReconnect,
+            sharePercent = share,
+            passable = rideSessions.size >= REQUIRED_RIDES && share >= PASSABLE_PERCENT,
+            requiredRides = REQUIRED_RIDES,
+            passablePercent = PASSABLE_PERCENT,
+        )
+    }
+
+    /**
+     * OKR-4: `gap = (first_frame.mono + offset) - session_start.mono` using the
+     * earliest `first_frame` per session and the session's lowest-RTT offset.
+     */
+    fun okr4(merged: MergedJournal): Okr4Result {
+        val gaps = mutableListOf<Long>()
+        val missingFirstFrame = mutableListOf<String>()
+        val missingOffset = mutableListOf<String>()
+        rideSessions(merged).forEach { session ->
+            val events = merged.sessions[session]?.events.orEmpty()
+            val start = events.firstOrNull {
+                it.device == JournalDevice.PRIMARY.wire && it.event == JournalEvent.SESSION_START.wire
+            } ?: return@forEach
+            val firstFrame = events.filter {
+                it.device == JournalDevice.COMPANION.wire && it.event == JournalEvent.FIRST_FRAME.wire
+            }.minByOrNull { it.monoMillis }
+            if (firstFrame == null) {
+                missingFirstFrame += session
+                return@forEach
+            }
+            val offset = merged.offsets[session]?.offsetMillis
+            if (offset == null) {
+                missingOffset += session
+                return@forEach
+            }
+            gaps += (firstFrame.monoMillis + offset) - start.monoMillis
+        }
+        val sorted = gaps.sorted()
+        val p95 = if (sorted.isEmpty()) {
+            null
+        } else {
+            val rank = (95 * sorted.size + 99) / 100 // nearest-rank ceil(0.95 * n), 1-based
+            sorted[rank - 1]
+        }
+        return Okr4Result(
+            gapsMillis = sorted,
+            p95Millis = p95,
+            sessionsMeasured = sorted.size,
+            missingFirstFrameSessions = missingFirstFrame.sorted(),
+            missingOffsetSessions = missingOffset.sorted(),
+            passable = sorted.size >= REQUIRED_SAMPLES && p95 != null && p95 <= GOOD_LIMIT_MILLIS,
+            requiredSamples = REQUIRED_SAMPLES,
+            goodLimitMillis = GOOD_LIMIT_MILLIS,
+            passableLimitMillis = PASSABLE_LIMIT_MILLIS,
+        )
+    }
+
+    private fun rideSessions(merged: MergedJournal): List<String> =
+        merged.sessions.values
+            .filter { session ->
+                session.events.any {
+                    it.device == JournalDevice.PRIMARY.wire &&
+                        it.event == JournalEvent.SESSION_START.wire
+                }
+            }
+            .map { it.session }
+
+    private fun optimalOffsets(companionLines: List<ParsedJournalLine>): Map<String, OffsetChoice> {
+        val result = linkedMapOf<String, OffsetChoice>()
+        companionLines.forEach { line ->
+            val session = line.session ?: return@forEach
+            if (line.device != JournalDevice.COMPANION.wire) return@forEach
+            if (line.event != JournalEvent.TIME_SYNC.wire) return@forEach
+            val offset = line.metric("offset")?.toLongOrNull() ?: return@forEach
+            val rtt = line.metric("rtt")?.toLongOrNull() ?: return@forEach
+            val current = result[session]
+            if (current == null || rtt < current.rttMillis) {
+                result[session] = OffsetChoice(offset, rtt)
+            }
+        }
+        return result
+    }
+
+    private data class ParsedText(val lines: List<ParsedJournalLine>, val malformed: Int)
+
+    private fun parseText(text: String): ParsedText {
+        val lines = mutableListOf<ParsedJournalLine>()
+        var malformed = 0
+        text.lineSequence().forEach { raw ->
+            val line = raw.trimEnd('\r')
+            if (line.isBlank()) return@forEach
+            val parsed = JournalFormat.parse(line)
+            if (parsed == null) malformed++ else lines += parsed
+        }
+        return ParsedText(lines, malformed)
+    }
+}
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/journal/SessionJournal.kt b/companion/src/main/kotlin/com/velocompanion/companion/journal/SessionJournal.kt
new file mode 100644
index 0000000..bfcfaa9
--- /dev/null
+++ b/companion/src/main/kotlin/com/velocompanion/companion/journal/SessionJournal.kt
@@ -0,0 +1,137 @@
+package com.velocompanion.companion.journal
+
+import com.velocompanion.companion.platform.MonotonicClock
+import com.velocompanion.companion.platform.WallClock
+import java.io.File
+import java.io.FileOutputStream
+import java.io.IOException
+
+/**
+ * Append-only journal ring writer (`docs/journal-format-v1.md`).
+ *
+ * Files are `journal-v1-<generation>.log`, at most three newest generations,
+ * each capped at [JournalFormat.MAX_FILE_BYTES]. Export concatenates them in
+ * ascending generation order. All failures are swallowed so a journal problem
+ * never breaks the ride; nothing here touches the network or `:protocol`.
+ */
+class SessionJournal(
+    private val directory: File,
+    private val device: JournalDevice,
+    private val monoClock: MonotonicClock,
+    private val wallClock: WallClock,
+    private val maxFileBytes: Long = JournalFormat.MAX_FILE_BYTES,
+    private val maxFiles: Int = JournalFormat.MAX_FILES,
+) {
+
+    private val lock = Any()
+    private var currentGeneration: Long
+    private var currentSize: Long
+
+    init {
+        require(maxFileBytes > 0L) { "maxFileBytes must be positive: $maxFileBytes" }
+        require(maxFiles >= 1) { "maxFiles must be positive: $maxFiles" }
+        if (!directory.exists()) directory.mkdirs()
+        val existing = journalFiles()
+        currentGeneration = existing.maxOfOrNull { generationOf(it) } ?: 1L
+        currentSize = fileFor(currentGeneration).let { if (it.exists()) it.length() else 0L }
+        pruneLocked()
+    }
+
+    /**
+     * Append one line. [monoMillis] can be supplied when the event's moment is
+     * already known (the primary's `session_start` shares the moment of the
+     * first telemetry's `sampledAt`).
+     */
+    fun record(
+        session: ULong?,
+        event: JournalEvent,
+        metrics: List<JournalMetric> = emptyList(),
+        monoMillis: Long = monoClock.nowMillis(),
+    ) {
+        val line = runCatching {
+            JournalFormat.render(
+                wallEpochMillis = wallClock.nowEpochMillis(),
+                monoMillis = monoMillis,
+                device = device,
+                session = session,
+                event = event,
+                metrics = metrics,
+            )
+        }.getOrNull() ?: return
+        val bytes = (line + "\n").toByteArray(Charsets.UTF_8)
+        synchronized(lock) {
+            try {
+                if (currentSize > 0L && currentSize + bytes.size > maxFileBytes) rotateLocked()
+                val file = fileFor(currentGeneration)
+                file.parentFile?.mkdirs()
+                FileOutputStream(file, true).use { it.write(bytes) }
+                currentSize += bytes.size
+            } catch (failure: IOException) {
+                // A journal write failure is not allowed to break the ride.
+            }
+        }
+    }
+
+    /** The existing ring files, oldest generation first. */
+    fun files(): List<File> = synchronized(lock) { journalFiles() }
+
+    /** Total bytes currently stored by the ring. */
+    fun sizeBytes(): Long = synchronized(lock) { journalFiles().sumOf { it.length() } }
+
+    /** Concatenated ring content, oldest to newest, for the manual export. */
+    fun exportText(): String = synchronized(lock) {
+        journalFiles().joinToString(separator = "") { file ->
+            runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
+        }
+    }
+
+    private fun rotateLocked() {
+        currentGeneration += 1L
+        currentSize = 0L
+        // Keep room for the new generation file: total must stay at maxFiles.
+        val older = journalFiles().filter { generationOf(it) < currentGeneration }
+        val keep = maxFiles - 1
+        if (older.size > keep) {
+            older.sortedBy { generationOf(it) }
+                .take(older.size - keep)
+                .forEach { file ->
+                    try {
+                        file.delete()
+                    } catch (_: SecurityException) {
+                        // A failed cleanup must not break the ride.
+                    }
+                }
+        }
+    }
+
+    private fun pruneLocked() {
+        val files = journalFiles()
+        if (files.size <= maxFiles) return
+        files.sortedBy { generationOf(it) }
+            .take(files.size - maxFiles)
+            .forEach { file ->
+                try {
+                    file.delete()
+                } catch (_: SecurityException) {
+                    // A failed cleanup must not break the ride.
+                }
+            }
+    }
+
+    private fun journalFiles(): List<File> =
+        directory.listFiles()
+            .orEmpty()
+            .filter { it.isFile && GENERATION_PATTERN.matches(it.name) }
+            .sortedBy { generationOf(it) }
+
+    private fun fileFor(generation: Long): File =
+        File(directory, "${JournalFormat.FILE_PREFIX}${generation.toString().padStart(6, '0')}${JournalFormat.FILE_SUFFIX}")
+
+    private fun generationOf(file: File): Long =
+        GENERATION_PATTERN.matchEntire(file.name)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
+
+    private companion object {
+        val GENERATION_PATTERN: Regex =
+            Regex("^${Regex.escape(JournalFormat.FILE_PREFIX)}(\\d+)${Regex.escape(JournalFormat.FILE_SUFFIX)}$")
+    }
+}
diff --git a/companion/src/main/res/xml/journal_file_paths.xml b/companion/src/main/res/xml/journal_file_paths.xml
new file mode 100644
index 0000000..888704f
--- /dev/null
+++ b/companion/src/main/res/xml/journal_file_paths.xml
@@ -0,0 +1,6 @@
+<?xml version="1.0" encoding="utf-8"?>
+<paths xmlns:android="http://schemas.android.com/apk/res/android">
+    <cache-path
+        name="journal_export"
+        path="journal-export/" />
+</paths>
diff --git a/companion/src/test/kotlin/com/velocompanion/companion/journal/CompanionJournalTest.kt b/companion/src/test/kotlin/com/velocompanion/companion/journal/CompanionJournalTest.kt
new file mode 100644
index 0000000..c3eab3f
--- /dev/null
+++ b/companion/src/test/kotlin/com/velocompanion/companion/journal/CompanionJournalTest.kt
@@ -0,0 +1,329 @@
+package com.velocompanion.companion.journal
+
+import com.velocompanion.companion.platform.MonotonicClock
+import com.velocompanion.companion.platform.WallClock
+import com.velocompanion.companion.ride.CompanionRideFeed
+import com.velocompanion.companion.ride.CompanionSessionState
+import com.velocompanion.protocol.Frame
+import com.velocompanion.protocol.Version
+import com.velocompanion.protocol.payload.NotificationPayload
+import com.velocompanion.protocol.payload.PositionPayload
+import com.velocompanion.protocol.payload.RideAction
+import com.velocompanion.protocol.payload.RideControlPayload
+import com.velocompanion.protocol.payload.RideSessionPayload
+import com.velocompanion.protocol.payload.TelemetryPayload
+import java.io.File
+import java.nio.file.Files
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertFalse
+import kotlin.test.assertNotNull
+import kotlin.test.assertNull
+import kotlin.test.assertTrue
+
+/**
+ * Companion journal lifecycle (E01-REQ-102/103/104/109, ADR-015): adopt the
+ * `ride_session` id, never invent one, one `first_frame` per session per
+ * process, `ride_end` on end or on a different id, v2.0 no ride lines, and no
+ * PII in any line.
+ */
+class CompanionJournalTest {
+
+    private class FixedMono(var now: Long = 0L) : MonotonicClock {
+        override fun nowMillis(): Long = now
+    }
+
+    private class FixedWall(var now: Long = 1_796_894_042_418L) : WallClock {
+        override fun nowEpochMillis(): Long = now
+    }
+
+    private fun newPair(clock: FixedMono = FixedMono()): Triple<File, CompanionJournal, CompanionRideFeed> {
+        val dir: File = Files.createTempDirectory("velo-companion-journal").toFile()
+        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall())
+        val journal = CompanionJournal(sessionJournal, clock)
+        val feed = CompanionRideFeed()
+        feed.attachJournal(journal)
+        return Triple(dir, journal, feed)
+    }
+
+    private fun lines(dir: File): List<ParsedJournalLine> {
+        val sessionJournal = SessionJournal(dir, JournalDevice.COMPANION, FixedMono(), FixedWall())
+        return sessionJournal.exportText().lines().filter { it.isNotBlank() }
+            .map { assertNotNull(JournalFormat.parse(it)) }
+    }
+
+    private val sessionA = 0x8f14e45fceea167aUL
+    private val sessionB = 0x000000000000002aUL
+    private val sessionC = 0xffffffffffffffffUL
+
+    @Test
+    fun `telemetry before ride_session is displayed but not journaled`() {
+        val (dir, _, feed) = newPair()
+        feed.onFrame(telemetry(seq = 1))
+
+        assertEquals(CompanionSessionState.Live, feed.sessionState.value)
+        assertNull(feed.adoptedSessionId.value, "the companion never invents an id")
+        assertEquals("", SessionJournal(dir, JournalDevice.COMPANION, FixedMono(), FixedWall()).exportText())
+        assertTrue(lines(dir).isEmpty())
+    }
+
+    @Test
+    fun `one session id and one first_frame per session per process`() {
+        val clock = FixedMono(1_000L)
+        val (dir, _, feed) = newPair(clock)
+        feed.onFrame(rideSession(sessionA))
+        assertTrue(lines(dir).isEmpty(), "ride_session alone opens the journal state, no mark yet")
+        clock.now = 1_500L
+        feed.onFrame(telemetry(seq = 2))
+        feed.onFrame(telemetry(seq = 3))
+        feed.onFrame(rideSession(sessionA))
+        feed.onFrame(telemetry(seq = 4))
+
+        val parsed = lines(dir)
+        assertEquals(listOf("first_frame"), parsed.map { it.event })
+        assertEquals("8f14e45fceea167a", parsed.single().session)
+        assertEquals("device=companion", "device=${parsed.single().device}")
+        assertEquals("500", parsed.single().metric("sinceStart"))
+        assertNull(parsed.single().metric("rtt"))
+    }
+
+    @Test
+    fun `a different ride_session closes the old session with ride_end and opens the new one`() {
+        val clock = FixedMono(100L)
+        val (dir, _, feed) = newPair(clock)
+        feed.onFrame(rideSession(sessionA))
+        clock.now = 200L
+        feed.onFrame(telemetry(seq = 1))
+        clock.now = 300L
+        feed.onFrame(rideSession(sessionB))
+        clock.now = 400L
+        feed.onFrame(telemetry(seq = 2))
+
+        val parsed = lines(dir)
+        assertEquals(listOf("first_frame", "ride_end", "first_frame"), parsed.map { it.event })
+        assertEquals("8f14e45fceea167a", parsed[0].session)
+        assertEquals("8f14e45fceea167a", parsed[1].session)
+        assertEquals("000000000000002a", parsed[2].session)
+        assertEquals("000000000000002a", parsed.last().session)
+    }
+
+    @Test
+    fun `ride_control end closes with ride_end and later telemetry is ignored until a new id`() {
+        val clock = FixedMono(0L)
+        val (dir, _, feed) = newPair(clock)
+        feed.onFrame(rideSession(sessionA))
+        feed.onFrame(telemetry(seq = 1))
+        clock.now = 50L
+        feed.onFrame(rideControl(RideAction.END))
+        feed.onFrame(rideControl(RideAction.END))
+        feed.onFrame(telemetry(seq = 2))
+        feed.onFrame(rideControl(RideAction.START))
+        feed.onFrame(telemetry(seq = 3))
+        feed.onFrame(rideSession(sessionC))
+        feed.onFrame(telemetry(seq = 4))
+
+        val parsed = lines(dir)
+        assertEquals(
+            listOf("first_frame", "ride_end", "first_frame"),
+            parsed.map { it.event },
+        )
+        assertEquals(
+            listOf("8f14e45fceea167a", "8f14e45fceea167a", "ffffffffffffffff"),
+            parsed.map { it.session },
+        )
+    }
+
+    @Test
+    fun `a cold-started companion writes a second first_frame for the same id and the merge takes the earliest`() {
+        val dir: File = Files.createTempDirectory("velo-companion-cold").toFile()
+        val clock1 = FixedMono(100L)
+        val journal1 = CompanionJournal(SessionJournal(dir, JournalDevice.COMPANION, clock1, FixedWall()), clock1)
+        val feed1 = CompanionRideFeed().apply { attachJournal(journal1) }
+        feed1.onFrame(rideSession(sessionA))
+        clock1.now = 300L
+        feed1.onFrame(telemetry(seq = 1))
+
+        val clock2 = FixedMono(900L)
+        val journal2 = CompanionJournal(SessionJournal(dir, JournalDevice.COMPANION, clock2, FixedWall()), clock2)
+        val feed2 = CompanionRideFeed().apply { attachJournal(journal2) }
+        feed2.onFrame(rideSession(sessionA))
+        clock2.now = 1_000L
+        feed2.onFrame(telemetry(seq = 2))
+
+        val parsed = lines(dir)
+        assertEquals(listOf("first_frame", "first_frame"), parsed.map { it.event })
+        assertEquals(listOf(300L, 1_000L), parsed.map { it.mono })
+        assertTrue(parsed.all { it.session == "8f14e45fceea167a" })
+    }
+
+    @Test
+    fun `a v2 0 primary streams and displays but writes no ride lines`() {
+        val (dir, journal, feed) = newPair()
+        feed.onFrame(telemetry(seq = 1))
+        feed.onFrame(telemetry(seq = 2))
+        feed.onFrame(rideControl(RideAction.END))
+
+        assertNull(feed.adoptedSessionId.value)
+        assertTrue(lines(dir).isEmpty())
+        assertNull(journal.sessionId)
+    }
+
+    @Test
+    fun `time_sync uses the open session or none and first_frame carries the last rtt`() {
+        val clock = FixedMono(10L)
+        val (dir, journal, feed) = newPair(clock)
+        journal.onTimeSync(offsetMillis = -40L, rttMillis = 20L)
+        feed.onFrame(rideSession(sessionA))
+        clock.now = 60L
+        journal.onTimeSync(offsetMillis = 120L, rttMillis = 15L)
+        clock.now = 100L
+        feed.onFrame(telemetry(seq = 1))
+
+        val parsed = lines(dir)
+        assertEquals(listOf("time_sync", "time_sync", "time_sync", "first_frame"), parsed.map { it.event })
+        assertNull(parsed[0].session)
+        assertEquals("-40", parsed[0].metric("offset"))
+        assertEquals("20", parsed[0].metric("rtt"))
+        assertEquals("8f14e45fceea167a", parsed[1].session, "the pre-id sample is carried under the adopted session")
+        assertEquals("-40", parsed[1].metric("offset"))
+        assertEquals("20", parsed[1].metric("rtt"))
+        assertEquals("8f14e45fceea167a", parsed[2].session)
+        assertEquals("120", parsed[2].metric("offset"))
+        assertEquals("15", parsed[2].metric("rtt"))
+        assertEquals("8f14e45fceea167a", parsed[3].session)
+        assertEquals("90", parsed[3].metric("sinceStart"))
+        assertEquals("15", parsed[3].metric("rtt"))
+    }
+
+    @Test
+    fun `no notification text contact name coordinate pin key or tag reaches the file`() {
+        val (dir, journal, feed) = newPair(FixedMono(0L))
+        feed.onFrame(rideSession(sessionA))
+        feed.onFrame(
+            Frame(
+                seq = 5,
+                payload = NotificationPayload(
+                    event = 1,
+                    verdict = 1,
+                    notifId = 7,
+                    iconId = 3,
+                    sender = "SecretContact",
+                    text = "Meet at 55.7558N 37.6173E",
+                ),
+            ),
+        )
+        feed.onFrame(
+            Frame(
+                seq = 6,
+                payload = PositionPayload(
+                    latitudeE7 = 557_558_000,
+                    longitudeE7 = 376_173_000,
+                    speedCentimetersPerSecond = 500,
+                    accuracyDecimeters = 10,
+                    fixQuality = PositionPayload.FIX_3D,
+                    ownFix = false,
+                    gapBefore = false,
+                    sampledAtMillis = 1_000,
+                ),
+            ),
+        )
+        feed.onFrame(telemetry(seq = 7))
+        feed.onFrame(rideControl(RideAction.END))
+        journal.onLinkState("live")
+        journal.onTimeSync(offsetMillis = 110, rttMillis = 12)
+
+        val text = SessionJournal(dir, JournalDevice.COMPANION, FixedMono(), FixedWall()).exportText()
+        listOf(
+            "SecretContact",
+            "Meet at",
+            "55.7558",
+            "37.6173",
+            "557558000",
+            "376173000",
+            "PIN",
+            "proof",
+            "pairingKey",
+        ).forEach { sentinel ->
+            assertFalse(text.contains(sentinel, ignoreCase = true), "journal leaked $sentinel")
+        }
+        val allowedKeys = setOf(
+            "wall", "mono", "device", "session", "event", "sinceStart", "rtt", "offset",
+            "cmdId", "gapMs", "count", "state", "reason",
+        )
+        text.lines().filter { it.isNotBlank() }.forEach { line ->
+            val parsed = assertNotNull(JournalFormat.parse(line))
+            assertTrue(parsed.metrics.all { it.key in allowedKeys }, "unexpected metric key in $line")
+            assertFalse(line.contains("SecretContact"))
+        }
+    }
+
+    @Test
+    fun `companion journal merges with the primary file by the same session id`() {
+        val clock = FixedMono(1_000L)
+        val (dir, journal, feed) = newPair(clock)
+        feed.onFrame(rideSession(sessionA))
+        clock.now = 1_100L
+        journal.onTimeSync(offsetMillis = 500L, rttMillis = 10L)
+        clock.now = 1_200L
+        feed.onFrame(telemetry(seq = 1))
+        feed.onFrame(rideControl(RideAction.END))
+
+        val companionText = SessionJournal(dir, JournalDevice.COMPANION, clock, FixedWall()).exportText()
+        val primaryText = listOf(
+            JournalFormat.render(
+                wallEpochMillis = 1_796_894_042_418L,
+                monoMillis = 1_000L,
+                device = JournalDevice.PRIMARY,
+                session = sessionA,
+                event = JournalEvent.SESSION_START,
+            ),
+            JournalFormat.render(
+                wallEpochMillis = 1_796_894_042_418L,
+                monoMillis = 2_000L,
+                device = JournalDevice.PRIMARY,
+                session = sessionA,
+                event = JournalEvent.RIDE_END,
+                metrics = listOf(JournalMetric("sinceStart", "1000")),
+            ),
+        ).joinToString("\n") + "\n"
+
+        val result = JournalMeasure.measure(primaryText, companionText)
+        assertEquals(1, result.okr1.rides)
+        assertEquals(1, result.okr1.ridesWithoutManualReconnect)
+        assertEquals(1, result.okr4.sessionsMeasured)
+        // first_frame mono 1200 + offset 500 - session_start mono 1000 = 700 ms
+        assertEquals(listOf(700L), result.okr4.gapsMillis)
+        assertEquals("8f14e45fceea167a", result.merged.offsets.keys.single())
+        assertEquals(
+            listOf("8f14e45fceea167a", "8f14e45fceea167a"),
+            result.merged.sessions.values.single().events
+                .filter { it.event == "first_frame" || it.event == "session_start" }
+                .map { it.session },
+        )
+    }
+
+    private fun rideSession(id: ULong, seq: Int = 1): Frame = Frame(
+        version = Version.V2_1,
+        seq = seq,
+        payload = RideSessionPayload(sessionId = id),
+    )
+
+    private fun telemetry(seq: Int): Frame = Frame(
+        seq = seq,
+        payload = TelemetryPayload(
+            speedCentimetersPerSecond = 1_000,
+            distanceMeters = 1_000,
+            elapsedSeconds = 60,
+            sampledAtMillis = 60_000,
+            batteryPercent = 84,
+            gpsFix = TelemetryPayload.GPS_FIX_3D,
+            gpsStale = false,
+            rideRunning = true,
+        ),
+    )
+
+    private fun rideControl(action: Int, seq: Int = 9): Frame = Frame(
+        seq = seq,
+        payload = RideControlPayload(action = action),
+    )
+}
diff --git a/companion/src/test/kotlin/com/velocompanion/companion/journal/DropCountersJournalTest.kt b/companion/src/test/kotlin/com/velocompanion/companion/journal/DropCountersJournalTest.kt
new file mode 100644
index 0000000..7799c5e
--- /dev/null
+++ b/companion/src/test/kotlin/com/velocompanion/companion/journal/DropCountersJournalTest.kt
@@ -0,0 +1,84 @@
+package com.velocompanion.companion.journal
+
+import com.velocompanion.companion.platform.MonotonicClock
+import com.velocompanion.companion.platform.WallClock
+import com.velocompanion.protocol.BulkFragmenter
+import com.velocompanion.protocol.BulkReassembler
+import com.velocompanion.protocol.DecodeCounters
+import com.velocompanion.protocol.Frame
+import com.velocompanion.protocol.FrameCodec
+import com.velocompanion.protocol.payload.NotificationPayload
+import java.nio.file.Files
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertNotNull
+import kotlin.test.assertTrue
+
+/**
+ * E01-REQ-95: a bad frame increments the protocol drop counter and the app
+ * journals that counter as a line with the open session id and cumulative
+ * `count`.
+ */
+class DropCountersJournalTest {
+
+    private class FixedMono(var now: Long = 0L) : MonotonicClock {
+        override fun nowMillis(): Long = now
+    }
+
+    private class FixedWall : WallClock {
+        override fun nowEpochMillis(): Long = 1_796_894_042_418L
+    }
+
+    @Test
+    fun `unknown type bad version oversize and fragment timeout become journal lines`() {
+        val dir = Files.createTempDirectory("velo-drops").toFile()
+        val mono = FixedMono()
+        val session = SessionJournal(dir, JournalDevice.COMPANION, mono, FixedWall())
+        val journal = CompanionJournal(session, mono)
+        val id = 0x8f14e45fceea167aUL
+        journal.onRideSession(id, 0L)
+
+        val counters = DecodeCounters()
+        val reassembler = BulkReassembler(counters = counters)
+        val watcher = DecodeDropWatcher(counters) { kind -> journal.onDrop(kind, 10L) }
+
+        fun decode(bytes: ByteArray) {
+            FrameCodec.decode(bytes, counters)
+            watcher.afterDecode()
+        }
+
+        decode(byteArrayOf(0x20, 0x7F, 0x00, 0x00)) // unknown type
+        decode(byteArrayOf(0x20, 0x7F, 0x00, 0x00)) // second unknown type
+        decode(byteArrayOf(0x10, 0x01, 0x00, 0x00)) // bad version
+        decode(ByteArray(21).also { it[0] = 0x20; it[1] = 0x01 }) // oversize telemetry
+        val bulk = Frame(
+            seq = 1,
+            payload = NotificationPayload(
+                event = 1,
+                verdict = 1,
+                notifId = 1,
+                iconId = 1,
+                sender = "sender",
+                text = "a long notification text that forces bulk fragments",
+            ),
+        )
+        val fragments = BulkFragmenter.fragment(bulk, 20, messageId = 2)
+        assertTrue(fragments.size > 1)
+        assertTrue(reassembler.accept(fragments.first(), 0L).result is com.velocompanion.protocol.ReassemblyResult.Incomplete)
+        assertTrue(reassembler.expire(500L).isNotEmpty())
+        watcher.afterDecode()
+
+        val parsed = session.exportText().lines().filter { it.isNotBlank() }
+            .map { assertNotNull(JournalFormat.parse(it)) }
+        assertEquals(
+            listOf("unknown_type", "unknown_type", "bad_version", "oversize", "fragment_timeout"),
+            parsed.map { it.event },
+            "companion opens the session without a mark; drops belong to the adopted id",
+        )
+        assertTrue(parsed.all { it.session == "8f14e45fceea167a" })
+        assertEquals(listOf("1", "2"), parsed.filter { it.event == "unknown_type" }.map { it.metric("count") })
+        assertEquals("1", parsed.first { it.event == "bad_version" }.metric("count"))
+        assertEquals("1", parsed.first { it.event == "oversize" }.metric("count"))
+        assertEquals("1", parsed.first { it.event == "fragment_timeout" }.metric("count"))
+    }
+}
diff --git a/companion/src/test/kotlin/com/velocompanion/companion/journal/JournalExportContractTest.kt b/companion/src/test/kotlin/com/velocompanion/companion/journal/JournalExportContractTest.kt
new file mode 100644
index 0000000..4870b48
--- /dev/null
+++ b/companion/src/test/kotlin/com/velocompanion/companion/journal/JournalExportContractTest.kt
@@ -0,0 +1,97 @@
+﻿package com.velocompanion.companion.journal
+
+import java.io.File
+import javax.xml.parsers.DocumentBuilderFactory
+import org.junit.Test
+import org.w3c.dom.Element
+import kotlin.test.assertEquals
+import kotlin.test.assertFalse
+import kotlin.test.assertTrue
+
+/**
+ * Structural checks for the manual export (E01-REQ-92, INV-6/INV-7) and for
+ * the journal package staying free of payload/PII types and network access.
+ */
+class JournalExportContractTest {
+
+    private val androidNamespace: String = "http://schemas.android.com/apk/res/android"
+
+    @Test
+    fun `journal sources contain no payload types, pii fields or network access`() {
+        val dir = projectFile("companion/src/main/kotlin/com/velocompanion/companion/journal")
+        val sources = dir.listFiles().orEmpty().filter { it.extension == "kt" }
+        assertTrue(sources.isNotEmpty())
+        val forbidden = listOf(
+            "NotificationPayload",
+            "PositionPayload",
+            "TelemetryPayload",
+            "PairingRecord",
+            "latitude",
+            "longitude",
+            "proof",
+            "pairingKey",
+            "deviceId",
+            "java.net",
+            "http://",
+            "https://",
+            "INTERNET",
+        )
+        sources.forEach { file ->
+            val text = file.readText(Charsets.UTF_8)
+            forbidden.forEach { token ->
+                assertFalse(
+                    text.contains(token),
+                    "journal source ${file.name} must not reference $token",
+                )
+            }
+        }
+    }
+
+    @Test
+    fun `manifest declares the local file provider and no internet permission`() {
+        val manifestFile = projectFile("companion/src/main/AndroidManifest.xml")
+        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
+            .newDocumentBuilder().parse(manifestFile)
+        val permissions = document.getElementsByTagName("uses-permission")
+        val names = (0 until permissions.length).map {
+            (permissions.item(it) as Element).getAttributeNS(androidNamespace, "name")
+        }
+        assertFalse(names.any { it.contains("INTERNET") }, "no upload/network permission is added")
+
+        val providers = document.getElementsByTagName("provider")
+        assertEquals(1, providers.length)
+        val provider = providers.item(0) as Element
+        assertEquals("androidx.core.content.FileProvider", provider.getAttributeNS(androidNamespace, "name"))
+        assertEquals("false", provider.getAttributeNS(androidNamespace, "exported"))
+        assertEquals("true", provider.getAttributeNS(androidNamespace, "grantUriPermissions"))
+        assertTrue(provider.getAttributeNS(androidNamespace, "authorities").endsWith(".journalfiles"))
+
+        val paths = projectFile("companion/src/main/res/xml/journal_file_paths.xml").readText(Charsets.UTF_8)
+        assertTrue(paths.contains("journal-export/"), "the shared cache path is the export directory")
+    }
+
+    @Test
+    fun `share uses ACTION_SEND with a local content URI`() {
+        val source = projectFile(
+            "companion/src/main/kotlin/com/velocompanion/companion/journal/JournalExport.kt",
+        ).readText(Charsets.UTF_8)
+        listOf(
+            "Intent.ACTION_SEND",
+            "Intent.EXTRA_STREAM",
+            "FileProvider.getUriForFile",
+            "FLAG_GRANT_READ_URI_PERMISSION",
+            "Intent.createChooser",
+        ).forEach { token ->
+            assertTrue(source.contains(token), "manual export must use $token")
+        }
+    }
+
+    private fun projectFile(relative: String): File {
+        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
+        while (true) {
+            val candidate = File(dir, relative)
+            if (candidate.exists()) return candidate
+            dir = dir.parentFile ?: error("Could not find $relative above ${System.getProperty("user.dir")}")
+        }
+    }
+}
diff --git a/companion/src/test/kotlin/com/velocompanion/companion/journal/JournalGoldenLineTest.kt b/companion/src/test/kotlin/com/velocompanion/companion/journal/JournalGoldenLineTest.kt
new file mode 100644
index 0000000..72987cc
--- /dev/null
+++ b/companion/src/test/kotlin/com/velocompanion/companion/journal/JournalGoldenLineTest.kt
@@ -0,0 +1,70 @@
+﻿package com.velocompanion.companion.journal
+
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertNull
+
+/**
+ * The byte-identical golden line of `docs/journal-format-v1.md` (E01-REQ-90/91/
+ * 102, ADR-014): the same literal is asserted in the primary and companion
+ * modules, so the two writers cannot drift apart without a red test.
+ */
+class JournalGoldenLineTest {
+
+    private val goldenLine =
+        "wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=8f14e45fceea167a|" +
+            "event=first_frame|sinceStart=1840|rtt=42"
+
+    @Test
+    fun `golden v1 line is byte-identical`() {
+        val line = JournalFormat.render(
+            wallEpochMillis = 1_796_894_042_418L,
+            monoMillis = 813_442L,
+            device = JournalDevice.COMPANION,
+            session = 0x8f14e45fceea167aUL,
+            event = JournalEvent.FIRST_FRAME,
+            metrics = listOf(
+                JournalMetric("sinceStart", "1840"),
+                JournalMetric("rtt", "42"),
+            ),
+        )
+        assertEquals(goldenLine, line)
+        assertEquals(goldenLine, JournalFormat.parse(goldenLine)?.raw)
+    }
+
+    @Test
+    fun `session is 16 lowercase hex with leading zeros`() {
+        assertEquals("0000000000000000", JournalFormat.hex16(0uL))
+        assertEquals("0000000000000007", JournalFormat.hex16(7uL))
+        assertEquals("ffffffffffffffff", JournalFormat.hex16(ULong.MAX_VALUE))
+        assertEquals("8f14e45fceea167a", JournalFormat.hex16(0x8f14e45fceea167aUL))
+        assertEquals("none", JournalFormat.sessionValue(null))
+        assertEquals("000000000000000a", JournalFormat.sessionValue(10uL))
+    }
+
+    @Test
+    fun `a link-level line outside a ride carries session none`() {
+        val line = JournalFormat.render(
+            wallEpochMillis = 1_796_894_042_418L,
+            monoMillis = 12L,
+            device = JournalDevice.PRIMARY,
+            session = null,
+            event = JournalEvent.LINK_STATE,
+            metrics = listOf(JournalMetric("state", "idle")),
+        )
+        assertEquals(
+            "wall=2026-12-10T09:14:02.418Z|mono=12|device=primary|session=none|event=link_state|state=idle",
+            line,
+        )
+    }
+
+    @Test
+    fun `parse rejects malformed session and non-hex fields`() {
+        assertNull(JournalFormat.parse("wall=x|mono=1|device=primary|session=7|event=ride_end"))
+        assertNull(
+            JournalFormat.parse("wall=x|mono=1|device=primary|session=000000000000000A|event=ride_end"),
+        )
+        assertNull(JournalFormat.parse("wall=x|mono=abc|device=primary|session=none|event=ride_end"))
+        assertNull(JournalFormat.parse("mono=1|wall=x|device=primary|session=none|event=ride_end"))
+    }
+}
diff --git a/companion/src/test/kotlin/com/velocompanion/companion/journal/JournalMeasureTest.kt b/companion/src/test/kotlin/com/velocompanion/companion/journal/JournalMeasureTest.kt
new file mode 100644
index 0000000..1bb3cd8
--- /dev/null
+++ b/companion/src/test/kotlin/com/velocompanion/companion/journal/JournalMeasureTest.kt
@@ -0,0 +1,159 @@
+package com.velocompanion.companion.journal
+
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertFalse
+import kotlin.test.assertNotNull
+import kotlin.test.assertTrue
+
+/**
+ * Merge and OKR arithmetic of `docs/journal-format-v1.md` (E01-REQ-96/97,
+ * E01-REQ-103): tests use small synthetic fixtures, not a stand sample.
+ */
+class JournalMeasureTest {
+
+    private val wall = 1_796_894_042_418L
+
+    private fun primaryLine(
+        mono: Long,
+        session: ULong?,
+        event: JournalEvent,
+        metrics: List<JournalMetric> = emptyList(),
+    ): String = JournalFormat.render(wall, mono, JournalDevice.PRIMARY, session, event, metrics)
+
+    private fun companionLine(
+        mono: Long,
+        session: ULong?,
+        event: JournalEvent,
+        metrics: List<JournalMetric> = emptyList(),
+    ): String = JournalFormat.render(wall, mono, JournalDevice.COMPANION, session, event, metrics)
+
+    private fun lineText(lines: List<String>): String = lines.joinToString("\n") + "\n"
+
+    @Test
+    fun `merge groups by session converts companion time with lowest rtt offset and skips none`() {
+        val session = 0x8f14e45fceea167aUL
+        val primary = lineText(
+            listOf(
+                primaryLine(1000, session, JournalEvent.SESSION_START),
+                primaryLine(5000, session, JournalEvent.RIDE_END, listOf(JournalMetric("sinceStart", "4000"))),
+                primaryLine(10, null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle"))),
+            ),
+        )
+        val companion = lineText(
+            listOf(
+                companionLine(100, session, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "500"), JournalMetric("rtt", "20"))),
+                companionLine(250, session, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "700"), JournalMetric("rtt", "5"))),
+                companionLine(400, session, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "300"))),
+                companionLine(20, null, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "1"), JournalMetric("rtt", "1"))),
+            ),
+        )
+
+        val merged = JournalMeasure.merge(primary, companion)
+        val offset = JournalFormat.hex16(session)
+        assertEquals(1, merged.sessions.size)
+        assertEquals(2, merged.linkLines.size)
+        assertEquals(0, merged.malformedLineCount)
+        assertEquals(700L, merged.offsets[offset]?.offsetMillis, "offset with the lowest rtt wins")
+        assertEquals(5L, merged.offsets[offset]?.rttMillis)
+
+        val events = assertNotNull(merged.sessions[offset]).events
+        assertEquals(
+            listOf("time_sync", "time_sync", "session_start", "first_frame", "ride_end"),
+            events.map { it.event },
+        )
+        assertEquals(listOf(800L, 950L, 1000L, 1100L, 5000L), events.map { it.primaryMonoMillis })
+        assertEquals(1100L, events.first { it.event == "first_frame" }.primaryMonoMillis)
+        assertEquals(listOf(10L), merged.linkLines.filter { it.device == "primary" }.map { it.mono })
+        assertEquals(listOf(20L), merged.linkLines.filter { it.device == "companion" }.map { it.mono })
+        assertEquals("8f14e45fceea167a", events.first().session)
+    }
+
+    @Test
+    fun `okr1 and okr4 are computed from one 20 ride sample`() {
+        val ids = (1..20).map { it.toULong() }
+        val primary = ids.mapIndexed { index, id ->
+            buildList {
+                add(primaryLine(10_000, id, JournalEvent.SESSION_START))
+                if (index < 4) add(primaryLine(11_000, id, JournalEvent.RECONNECT, listOf(JournalMetric("sinceStart", "1000"))))
+                add(primaryLine(20_000, id, JournalEvent.RIDE_END, listOf(JournalMetric("sinceStart", "10000"))))
+            }
+        }.flatten()
+        val companion = ids.mapIndexed { index, id ->
+            val gap = 1_000L + index * 100L
+            val offset = 2_000L
+            buildList {
+                add(companionLine(1_000, id, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", offset.toString()), JournalMetric("rtt", "10"))))
+                // primary_time = companion.mono + offset; gap = primary_time - 10_000
+                add(companionLine(10_000 - offset + gap, id, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "500"))))
+            }
+        }.flatten()
+
+        val result = JournalMeasure.measure(lineText(primary), lineText(companion))
+        assertEquals(20, result.okr1.rides)
+        assertEquals(16, result.okr1.ridesWithoutManualReconnect)
+        assertEquals(80.0, result.okr1.sharePercent)
+        assertTrue(result.okr1.passable)
+
+        assertEquals(20, result.okr4.sessionsMeasured)
+        assertEquals((1_000L..2_900L step 100L).toList(), result.okr4.gapsMillis)
+        // nearest-rank p95 for n=20 is rank ceil(0.95*20)=19 -> index 18 = 2800 ms.
+        assertEquals(2_800L, result.okr4.p95Millis)
+        assertTrue(result.okr4.passable)
+    }
+
+    @Test
+    fun `okr bands fail below 80 percent and above the 4s p95 bar`() {
+        val ids = (1..20).map { it.toULong() }
+        val primary = ids.mapIndexed { index, id ->
+            buildList {
+                add(primaryLine(10_000, id, JournalEvent.SESSION_START))
+                if (index < 5) add(primaryLine(11_000, id, JournalEvent.RECONNECT, listOf(JournalMetric("sinceStart", "1000"))))
+            }
+        }.flatten()
+        // 18 gaps at 1000 ms and 2 gaps at 5000 ms: rank 19 is 5000 > 4000.
+        val companion = ids.mapIndexed { index, id ->
+            val gap = if (index < 18) 1_000L else 5_000L
+            buildList {
+                add(companionLine(1_000, id, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "0"), JournalMetric("rtt", "3"))))
+                add(companionLine(10_000 + gap, id, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "1"))))
+            }
+        }.flatten()
+
+        val result = JournalMeasure.measure(lineText(primary), lineText(companion))
+        assertEquals(75.0, result.okr1.sharePercent)
+        assertFalse(result.okr1.passable, "15 of 20 is below the Passable 80% band")
+        assertEquals(5_000L, result.okr4.p95Millis)
+        assertFalse(result.okr4.passable, "p95 above 4 s fails the Good minimum")
+    }
+
+    @Test
+    fun `okr4 uses the earliest first_frame after a cold start and reports missing data`() {
+        val good = 1uL
+        val missingFirst = 2uL
+        val missingOffset = 3uL
+        val primary = lineText(
+            listOf(
+                primaryLine(1_000, good, JournalEvent.SESSION_START),
+                primaryLine(1_000, missingFirst, JournalEvent.SESSION_START),
+                primaryLine(1_000, missingOffset, JournalEvent.SESSION_START),
+            ),
+        )
+        val companion = lineText(
+            listOf(
+                companionLine(10, good, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "500"), JournalMetric("rtt", "10"))),
+                companionLine(1_000, good, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "100"))),
+                companionLine(3_000, good, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "2100"))),
+                companionLine(5_000, missingOffset, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "1"))),
+            ),
+        )
+
+        val result = JournalMeasure.measure(primary, companion)
+        assertEquals(1, result.okr4.sessionsMeasured)
+        // earliest first_frame mono 1000 + offset 500 - session_start 1000 = 500
+        assertEquals(listOf(500L), result.okr4.gapsMillis)
+        assertEquals(listOf("0000000000000002"), result.okr4.missingFirstFrameSessions)
+        assertEquals(listOf("0000000000000003"), result.okr4.missingOffsetSessions)
+        assertFalse(result.okr4.passable, "fewer than 20 measured cold starts is not a passable sample")
+    }
+}
diff --git a/companion/src/test/kotlin/com/velocompanion/companion/journal/SessionJournalTest.kt b/companion/src/test/kotlin/com/velocompanion/companion/journal/SessionJournalTest.kt
new file mode 100644
index 0000000..b66aa4c
--- /dev/null
+++ b/companion/src/test/kotlin/com/velocompanion/companion/journal/SessionJournalTest.kt
@@ -0,0 +1,148 @@
+﻿package com.velocompanion.companion.journal
+
+import com.velocompanion.companion.platform.MonotonicClock
+import com.velocompanion.companion.platform.WallClock
+import java.io.File
+import java.nio.file.Files
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertFalse
+import kotlin.test.assertNotNull
+import kotlin.test.assertTrue
+
+/**
+ * Ring writer of `docs/journal-format-v1.md` (E01-REQ-90/91/102): three 2 MB
+ * files, generation order, rotation past the third file and a readable ordered
+ * export.
+ */
+class SessionJournalTest {
+
+    private class FixedMono(var now: Long = 0L) : MonotonicClock {
+        override fun nowMillis(): Long = now
+    }
+
+    private class FixedWall(var now: Long = 1_796_894_042_418L) : WallClock {
+        override fun nowEpochMillis(): Long = now
+    }
+
+    private fun tempDir(): File = Files.createTempDirectory("velo-journal-test").toFile()
+
+    @Test
+    fun `ring keeps three files and rotates past the third with ordered export`() {
+        val dir = tempDir()
+        val mono = FixedMono()
+        val journal = SessionJournal(
+            directory = dir,
+            device = JournalDevice.PRIMARY,
+            monoClock = mono,
+            wallClock = FixedWall(),
+            maxFileBytes = 200L,
+            maxFiles = 3,
+        )
+        repeat(40) { index ->
+            mono.now = index * 1_000L
+            journal.record(
+                session = null,
+                event = JournalEvent.LINK_STATE,
+                metrics = listOf(JournalMetric("state", "live")),
+            )
+        }
+
+        val files = journal.files()
+        assertEquals(3, files.size, "the ring keeps exactly three files after rotation")
+        assertTrue(files.all { it.length() <= 200L }, "each file stays within its 2 MB cap")
+        assertEquals(files.map { it.name }, files.map { it.name }.sorted(), "oldest to newest")
+        val generations = files.map { it.name.removePrefix("journal-v1-").removeSuffix(".log").toLong() }
+        assertEquals(generations.sorted(), generations)
+        assertTrue(generations.last() > 3L, "rotation went past the third file")
+
+        val exported = journal.exportText()
+        val parsed = exported.lines().filter { it.isNotBlank() }.map { assertNotNull(JournalFormat.parse(it)) }
+        assertEquals(exported.count { it == '\n' }, parsed.size, "every line is newline-terminated")
+        assertTrue(parsed.zipWithNext().all { (a, b) -> a.mono < b.mono }, "export is ordered oldest to newest")
+        assertEquals(39_000L, parsed.last().mono)
+        assertEquals("primary", parsed.last().device)
+        assertTrue(parsed.all { it.session == null && it.event == "link_state" })
+
+        // A new process (new writer on the same directory) appends to the ring
+        // instead of truncating the newest generation.
+        val mono2 = FixedMono(40_000L)
+        val reopened = SessionJournal(
+            directory = dir,
+            device = JournalDevice.PRIMARY,
+            monoClock = mono2,
+            wallClock = FixedWall(),
+            maxFileBytes = 200L,
+            maxFiles = 3,
+        )
+        reopened.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "closed")))
+        val after = reopened.exportText().lines().filter { it.isNotBlank() }.map { assertNotNull(JournalFormat.parse(it)) }
+        assertEquals(40_000L, after.last().mono)
+        assertTrue(after.zipWithNext().all { (a, b) -> a.mono <= b.mono })
+        assertEquals(3, reopened.files().size)
+    }
+
+    @Test
+    fun `a second writer appends without losing the first lines`() {
+        val dir = tempDir()
+        val mono = FixedMono(100L)
+        val first = SessionJournal(dir, JournalDevice.COMPANION, mono, FixedWall())
+        first.record(0x8f14e45fceea167aUL, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "0")))
+        mono.now = 200L
+        val second = SessionJournal(dir, JournalDevice.COMPANION, mono, FixedWall())
+        second.record(0x8f14e45fceea167aUL, JournalEvent.RIDE_END, listOf(JournalMetric("sinceStart", "100")))
+        val lines = second.exportText().lines().filter { it.isNotBlank() }
+        assertEquals(2, lines.size)
+        assertTrue(lines[0].contains("event=first_frame"))
+        assertTrue(lines[1].contains("event=ride_end"))
+        assertEquals("companion", JournalFormat.parse(lines[0])?.device)
+    }
+
+    @Test
+    fun `the explicit mono of a start mark is kept`() {
+        val dir = tempDir()
+        val journal = SessionJournal(dir, JournalDevice.PRIMARY, FixedMono(999L), FixedWall())
+        journal.record(
+            session = 0uL,
+            event = JournalEvent.SESSION_START,
+            monoMillis = 123L,
+        )
+        val line = assertNotNull(JournalFormat.parse(journal.exportText().trimEnd('\n')))
+        assertEquals(123L, line.mono)
+        assertEquals("0000000000000000", line.session)
+        assertFalse(line.raw.contains("sinceStart"))
+    }
+
+    @Test
+    fun `the export file writer produces the ordered text under cache`() {
+        val dir = tempDir()
+        val cache = File(dir, "cache")
+        val journal = SessionJournal(File(dir, "journal"), JournalDevice.PRIMARY, FixedMono(10L), FixedWall())
+        journal.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle")))
+        val exported = assertNotNull(
+            JournalExport.writeExport(cache, journal, JournalDevice.PRIMARY, FixedWall()),
+        )
+        assertTrue(exported.isFile)
+        assertTrue(exported.parentFile?.name == JournalExport.EXPORT_DIR)
+        assertTrue(exported.name.startsWith("velocompanion-journal-v1-primary-"))
+        assertEquals(journal.exportText(), exported.readText(Charsets.UTF_8))
+    }
+
+    @Test
+    fun `an unusable directory swallows the write`() {
+        val dir = tempDir()
+        val blocked = File(dir, "not-a-directory")
+        blocked.writeText("x")
+        val journal = SessionJournal(blocked, JournalDevice.PRIMARY, FixedMono(1L), FixedWall())
+        journal.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle")))
+        assertEquals("", journal.exportText())
+    }
+
+    @Test
+    fun `file names use the v1 prefix and six digit generation`() {
+        val dir = tempDir()
+        val journal = SessionJournal(dir, JournalDevice.PRIMARY, FixedMono(1L), FixedWall())
+        journal.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle")))
+        assertEquals("journal-v1-000001.log", journal.files().single().name)
+    }
+}
diff --git a/docs/journal-format-v1.md b/docs/journal-format-v1.md
new file mode 100644
index 0000000..e75c760
--- /dev/null
+++ b/docs/journal-format-v1.md
@@ -0,0 +1,169 @@
+# Journal format v1 — session journals of `primary` and `companion`
+
+This is the canonical specification of the local session journal written by
+both apps. It lives outside `:protocol` on purpose (`E01-INV-5`): the contract
+module has no format, writer or file access. The same golden line
+(`wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=8f14e45fceea167a|event=first_frame|sinceStart=1840|rtt=42`)
+is asserted byte-for-byte by the tests of both modules, so the two writers
+cannot drift apart without a red test.
+
+The journal records metadata only: event names, identifiers, delays, link
+states, frame types and drop counters. It never records notification text,
+contact names, coordinates, device addresses, PINs, keys, `proof` values,
+tags, player/track metadata or any free text. It is local (INV-6) and is not
+telemetry (INV-7): there is no automatic upload and no network destination;
+the file leaves the phone only through the tester's manual share action.
+
+## 1. Files and rotation
+
+- Directory: app-private `files/journal/` on each phone (no shared storage).
+- File name: `journal-v1-<generation>.log`, `<generation>` is a zero-padded
+  six-digit decimal number starting at `000001`, incrementing by one on every
+  rotation. The format version `v1` is part of the file name.
+- Ring: at most the three newest generation files are kept. Each file is
+  limited to `2 MiB` = `2,097,152` bytes.
+- One line is appended as UTF-8 bytes, terminated by `\n` (LF), no BOM. When
+  the next line would make the current file larger than the limit, a new
+  generation file is started instead; the line goes in full into the new file.
+  When a fourth generation appears, the oldest generation is deleted.
+- A write failure is swallowed: a journal problem must never break the ride.
+- Export (manual, tester action): the app concatenates the existing generation
+  files in ascending generation order (oldest to newest) into one file under
+  the app cache `journal-export/velocompanion-journal-v1-<device>-<UTC>.txt`,
+  then shares that file with `Intent.ACTION_SEND` (`text/plain`,
+  `EXTRA_STREAM` content URI from `FileProvider`) with
+  `FLAG_GRANT_READ_URI_PERMISSION`. No upload target, no `INTERNET` permission,
+  no analytics. The export is ordered and readable after the ring rotated past
+  its third file; it contains the newest three generations.
+
+## 2. Line grammar
+
+```
+wall=<UTC>|mono=<ms>|device=<primary|companion>|session=<16 hex|none>|event=<event>[|k=v...]
+```
+
+- Fields are separated by `|`, each field is `key=value`, with no spaces.
+- The first five fields are always present in this exact order:
+  `wall`, `mono`, `device`, `session`, `event`. Event metrics follow in the
+  order given by the event's definition; keys never repeat in one line.
+- `wall` is UTC ISO-8601 with milliseconds: `yyyy-MM-dd'T'HH:mm:ss.SSS'Z'`.
+  It is for the human reading the file only.
+- `mono` is the device's monotonic clock in milliseconds
+  (`SystemClock.elapsedRealtime()` on Android). It is the only time used for
+  measurement.
+- `device` is `primary` or `companion`.
+- `session` is either:
+  - the `16` lowercase hex digits of the 64-bit `sessionId` announced by
+    `primary` in `ride_session` (zero-padded, high nibble first, e.g.
+    `8f14e45fceea167a`), or
+  - `none`, only for link-level lines outside an open ride. Lines with
+    `session=none` are excluded from the ride merge.
+- `event` and metric values are from the fixed vocabulary below. Values are
+  decimal integers or fixed tokens; no user data, no negative sign except
+  `offset` (time_sync offset may be negative), no whitespace or `|` inside a
+  value. Metric values never contain a newline.
+
+### 2.1 Events and metrics
+
+| `event` | Emitted by | Metrics (in this order) | Meaning |
+|---|---|---|---|
+| `session_start` | primary | — | new ride session and new id; `mono` is the moment the first telemetry's `sampledAt` counts from |
+| `first_frame` | companion | `sinceStart`[, `rtt`] | first `telemetry` of the session on the companion; `sinceStart` = ms since the companion adopted the id; `rtt` = last completed `time_sync` RTT in ms when known |
+| `reconnect` | primary | [`sinceStart`] | one line per manual reconnection in a ride (primary's Connect/Retry action while a session is open); automatic restores write none |
+| `ride_end` | both | [`sinceStart`] | end of the journal session for that id (primary `ride_control(end)` outgoing/incoming or ride action; companion `ride_control(end)` or a different `ride_session`) |
+| `time_sync` | companion | `offset`, `rtt` | one line per completed `time_sync` exchange, plus one carried line per new session when a completed sample from the current link exists before `ride_session`; `offset` = primary clock minus companion clock in ms, `rtt` in ms |
+| `link_state` | both | `state`[, `reason`] | `state` ∈ `idle`, `connecting`, `live`, `lost`, `closed`; `reason` for `lost` ∈ `peer_closed`, `connection_failed`, `link_error` |
+| `unknown_type`, `bad_version`, `oversize`, `fragment_timeout`, `bad_fragment`, `malformed` | both | `count` | one line per drop; `count` is the cumulative number of that drop in the current journal session (reset on `session_start` on the primary, on adopting a new id on the companion) or since process start outside a ride |
+| `frame_gap`, `stale`, `tap`, `applied`, `bond_created`, `identity_mismatch`, `unknown_event`, `filtered` | reserved | as defined by the story that emits them | names reserved by the architecture spine; 1.9 emits no such lines |
+
+`sinceStart` on the primary is `mono - mono(session_start)`; on the companion it
+is `mono - mono(when the id was adopted)`. It is informational; the cross-device
+OKR-4 gap is computed from the two files as described in section 3.
+
+## 3. Session lifecycle and measurement
+
+- `primary` generates a random 64-bit `sessionId` at the start of a ride
+  session (ADR-015), writes `session_start` with that `session` and the same
+  moment as the first `sampledAt`, and announces it in `ride_session` before
+  the first `telemetry` and before every reconnect duplicate. It writes
+  `ride_end` with the same `session` on `ride_control(end)` (incoming or
+  outgoing) and on stopping the ride. A reconnect in the same ride keeps the
+  same `session` and writes no new `session_start`. A new ride, or a
+  cold-started primary, gets a new id.
+- `companion` adopts the id from `ride_session` and never derives it from the
+  pair record, `telemetry`, `time_sync`, clocks or a local counter.
+  - `ride_session` with the current id, or an id already adopted in this
+    process, is a no-op.
+  - `ride_session` with a different new id while a session is open writes
+    `ride_end` for the old `session` and opens the new one.
+  - The first `telemetry` applied for a session writes `first_frame` once per
+    `sessionId` per process. A cold start mid-ride may write a later
+    `first_frame` for the same id in the same file; OKR-4 takes the earliest
+    `first_frame` per session.
+  - When a new id is adopted and the companion already has a completed
+    `time_sync` sample on the current link (the initial exchange can complete
+    before `ride_session` arrives), it writes one `time_sync` line under the
+    new `session` with that latest `offset`/`rtt`; later exchanges write their
+    own lines. This keeps short cold-start rides measurable for OKR-4.
+  - `telemetry` before `ride_session` is displayed and streamed but not
+    journaled; the next telemetry after adopting the id gives `first_frame`.
+  - With a v2.0 primary (no `ride_session`) the companion displays and streams
+    the ride, writes no ride-scoped journal line and invents no id; link-level
+    lines it writes carry `session=none`.
+  - `ride_control(end)` writes `ride_end` with the same `session` and closes
+    the session; later telemetry is ignored. `ride_control(start)` alone opens
+    no journal session; the next new `ride_session` does.
+- A line outside an open ride (for example a link state before the ride or a
+  bond/identity event) carries `session=none` and is not part of the ride
+  merge.
+
+### 3.1 Merge and OKR arithmetic
+
+Merge the two exported files by `session` (ignore `session=none` lines and
+blank lines). A ride is a `session` that has a `primary` `session_start` line.
+Events are ordered after converting `companion` timestamps to the primary
+clock: `primary_time = companion.mono + offset`, where `offset` is taken from
+the companion's `time_sync` line for that session with the **smallest `rtt`**
+(ties: earliest line). `primary` lines already use the primary clock.
+
+- **OKR-1 (rides without a manual reconnect):** a ride counts as having a
+  manual reconnect when the primary file has at least one `reconnect` line
+  with that `session`. `share = ridesWithoutReconnect / rides * 100`.
+  Passable band: at least `80%` when the sample has at least `20` rides.
+- **OKR-4 (cold start to first frame):** for every ride with a primary
+  `session_start` and a companion `first_frame` and a `time_sync` line for
+  that session, use the earliest `first_frame` (smallest companion `mono`):
+  `gap_ms = (first_frame.mono + offset) - session_start.mono`.
+  `p95` is the nearest-rank percentile: sort the `n` gaps ascending and take
+  the value at 1-based rank `ceil(0.95 * n)` (for `n = 20`, the 19th value).
+  Passable band: at least `20` cold starts with `p95 <= 4000 ms` (the Good
+  minimum, which is the story's acceptance bar); report the Passable `8000 ms`
+  band as well. The earliest `first_frame` per session is used after a
+  companion cold start.
+
+The stand sample is the only source of the real bands: 20 rides and 20 cold
+starts on the two-phone stand, exported manually from both apps and merged with
+the procedure in section 4. JVM fixture tests prove the format and arithmetic;
+they are not the stand sample.
+
+## 4. Tester export and measurement procedure
+
+1. On the two-phone stand run the 20-ride / 20-cold-start sample. A manual
+   reconnection counted by OKR-1 is the primary's Connect/Retry action while
+   the ride is active; leave automatic link restores to the companion and do
+   not press primary Retry for them. Keep each ride long enough for at least
+   one `time_sync` exchange to be tagged with the session (30 s cadence; a
+   reconnect forces one), otherwise OKR-4 reports the session as missing an
+   offset.
+2. On each phone open the app's diagnostics block, tap the journal export
+   action and save/share the file with the target of your choice (for example
+   save to the computer; no network upload is built in).
+3. Run:
+
+   ```
+   pwsh scripts/journal-okr.ps1 -PrimaryFile <primary-exported.txt> -CompanionFile <companion-exported.txt>
+   ```
+
+   The script prints the merged session count, the OKR-1 share with its
+   arithmetic, the OKR-4 gaps, the chosen `time_sync` offsets and the nearest-
+   rank p95. File the two exported files per ride and both bands with the PR.
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/journal/DecodeDropWatcher.kt b/primary/src/main/kotlin/com/velocompanion/primary/journal/DecodeDropWatcher.kt
new file mode 100644
index 0000000..478ac41
--- /dev/null
+++ b/primary/src/main/kotlin/com/velocompanion/primary/journal/DecodeDropWatcher.kt
@@ -0,0 +1,30 @@
+package com.velocompanion.primary.journal
+
+import com.velocompanion.protocol.DecodeCounters
+
+/**
+ * Turns protocol drop-counter increments into journal drop events
+ * (E01-REQ-95). The counters stay protocol state; this app-side watcher only
+ * compares the totals after a decode/reassembly step and reports each increase
+ * once as its [DropKind].
+ */
+class DecodeDropWatcher(
+    private val counters: DecodeCounters,
+    private val onDrop: (DropKind) -> Unit,
+) {
+
+    private var previous: Map<String, Int> = counters.totals()
+
+    /** Call after a decode or reassembly step copied the counters. */
+    fun afterDecode() {
+        val current = counters.totals()
+        current.forEach { (name, total) ->
+            val delta = total - (previous[name] ?: 0)
+            if (delta > 0) {
+                val kind = DropKind.fromCounter(name)
+                if (kind != null) repeat(delta) { onDrop(kind) }
+            }
+        }
+        previous = current
+    }
+}
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/journal/JournalExport.kt b/primary/src/main/kotlin/com/velocompanion/primary/journal/JournalExport.kt
new file mode 100644
index 0000000..5323840
--- /dev/null
+++ b/primary/src/main/kotlin/com/velocompanion/primary/journal/JournalExport.kt
@@ -0,0 +1,76 @@
+package com.velocompanion.primary.journal
+
+import android.app.Activity
+import android.content.ClipData
+import android.content.Context
+import android.content.Intent
+import androidx.core.content.FileProvider
+import com.velocompanion.primary.platform.WallClock
+import java.io.File
+import java.time.Instant
+import java.time.ZoneOffset
+import java.time.format.DateTimeFormatter
+
+/**
+ * Manual journal export (E01-REQ-92, INV-6): the tester taps the action, the
+ * app writes one consolidated file under its cache and shares that file with
+ * the system share sheet. No upload target is added, no network permission is
+ * used, and nothing leaves the phone until the tester picks a share target.
+ */
+object JournalExport {
+
+    const val EXPORT_DIR: String = "journal-export"
+    const val MIME_TYPE: String = "text/plain"
+
+    private val stampFormatter: DateTimeFormatter =
+        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC)
+
+    /** The authority declared in the manifest provider. */
+    fun authority(packageName: String): String = "$packageName.journalfiles"
+
+    /** Write the ordered ring content into `cacheDir/journal-export/` and return it, or `null`. */
+    fun writeExport(
+        cacheDir: File,
+        journal: SessionJournal,
+        device: JournalDevice,
+        wallClock: WallClock,
+    ): File? {
+        val directory = File(cacheDir, EXPORT_DIR)
+        if (!directory.exists() && !directory.mkdirs()) return null
+        val stamp = stampFormatter.format(Instant.ofEpochMilli(wallClock.nowEpochMillis()))
+        val file = File(directory, "velocompanion-journal-v1-${device.wire}-$stamp.txt")
+        return runCatching {
+            file.writeText(journal.exportText(), Charsets.UTF_8)
+            file
+        }.getOrNull()
+    }
+
+    /** Build the one local share intent; exposed for structural tests. */
+    fun shareIntent(context: Context, file: File, chooserTitle: String): Intent {
+        val uri = FileProvider.getUriForFile(context, authority(context.packageName), file)
+        val send = Intent(Intent.ACTION_SEND).apply {
+            type = MIME_TYPE
+            putExtra(Intent.EXTRA_STREAM, uri)
+            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
+            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
+        }
+        return Intent.createChooser(send, chooserTitle).apply {
+            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
+        }
+    }
+
+    /** Export and open the chooser; `false` when the platform refuses. */
+    fun exportAndShare(
+        context: Context,
+        journal: SessionJournal,
+        device: JournalDevice,
+        wallClock: WallClock,
+        chooserTitle: String,
+    ): Boolean {
+        val file = writeExport(context.cacheDir, journal, device, wallClock) ?: return false
+        return runCatching {
+            context.startActivity(shareIntent(context, file, chooserTitle))
+            true
+        }.getOrDefault(false)
+    }
+}
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/journal/JournalFormat.kt b/primary/src/main/kotlin/com/velocompanion/primary/journal/JournalFormat.kt
new file mode 100644
index 0000000..fbb386f
--- /dev/null
+++ b/primary/src/main/kotlin/com/velocompanion/primary/journal/JournalFormat.kt
@@ -0,0 +1,175 @@
+package com.velocompanion.primary.journal
+
+import java.time.Instant
+import java.time.ZoneOffset
+import java.time.format.DateTimeFormatter
+
+/** The device that wrote a journal line. */
+enum class JournalDevice(val wire: String) {
+    PRIMARY("primary"),
+    COMPANION("companion"),
+}
+
+/** Event names of `docs/journal-format-v1.md`. */
+enum class JournalEvent(val wire: String) {
+    SESSION_START("session_start"),
+    FIRST_FRAME("first_frame"),
+    FRAME_GAP("frame_gap"),
+    STALE("stale"),
+    RECONNECT("reconnect"),
+    TAP("tap"),
+    APPLIED("applied"),
+    RIDE_END("ride_end"),
+    TIME_SYNC("time_sync"),
+    LINK_STATE("link_state"),
+    BOND_CREATED("bond_created"),
+    IDENTITY_MISMATCH("identity_mismatch"),
+    UNKNOWN_TYPE("unknown_type"),
+    BAD_VERSION("bad_version"),
+    OVERSIZE("oversize"),
+    FRAGMENT_TIMEOUT("fragment_timeout"),
+    BAD_FRAGMENT("bad_fragment"),
+    MALFORMED("malformed"),
+    UNKNOWN_EVENT("unknown_event"),
+    FILTERED("filtered"),
+}
+
+/** Capture drop counters that have a journal line of their own. */
+enum class DropKind(val event: JournalEvent) {
+    UNKNOWN_TYPE(JournalEvent.UNKNOWN_TYPE),
+    BAD_VERSION(JournalEvent.BAD_VERSION),
+    OVERSIZE(JournalEvent.OVERSIZE),
+    FRAGMENT_TIMEOUT(JournalEvent.FRAGMENT_TIMEOUT),
+    BAD_FRAGMENT(JournalEvent.BAD_FRAGMENT),
+    MALFORMED(JournalEvent.MALFORMED);
+
+    companion object {
+        /** `DecodeCounters.totals()` key to its journal event, or `null` if none. */
+        fun fromCounter(name: String): DropKind? = entries.firstOrNull { it.event.wire == name }
+    }
+}
+
+/** One `key=value` metric; keys and values are restricted to metadata. */
+data class JournalMetric(val key: String, val value: String)
+
+/** One parsed journal line. `session` is `null` for `session=none`. */
+data class ParsedJournalLine(
+    val wall: String,
+    val mono: Long,
+    val device: String,
+    val session: String?,
+    val event: String,
+    val metrics: List<JournalMetric>,
+    val raw: String,
+) {
+    fun metric(key: String): String? = metrics.firstOrNull { it.key == key }?.value
+}
+
+/**
+ * Format v1 of the session journal (`docs/journal-format-v1.md`).
+ *
+ * One format for both apps; `:protocol` holds none of it (E01-INV-5). The
+ * renderer is deterministic: the same field inputs produce the same bytes in
+ * both modules, which the golden-line tests assert against one literal.
+ */
+object JournalFormat {
+
+    const val VERSION: String = "v1"
+    const val SESSION_NONE: String = "none"
+    const val FILE_PREFIX: String = "journal-v1-"
+    const val FILE_SUFFIX: String = ".log"
+    const val MAX_FILE_BYTES: Long = 2L * 1024L * 1024L
+    const val MAX_FILES: Int = 3
+
+    /** `wall` is human-readable UTC; measurements use `mono`. */
+    private val wallFormatter: DateTimeFormatter =
+        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
+
+    private val metricKeyPattern = Regex("^[a-z][A-Za-z0-9]*$")
+    private val metricValuePattern = Regex("^[A-Za-z0-9_.:-]+$")
+
+    /** The canonical 16 lowercase hex digits of a 64-bit session id. */
+    fun hex16(id: ULong): String = id.toString(16).lowercase().padStart(16, '0')
+
+    /** The `session` field: 16 hex digits, or `none` outside an open ride. */
+    fun sessionValue(id: ULong?): String = id?.let { hex16(it) } ?: SESSION_NONE
+
+    /** Render one line without the trailing newline. */
+    fun render(
+        wallEpochMillis: Long,
+        monoMillis: Long,
+        device: JournalDevice,
+        session: ULong?,
+        event: JournalEvent,
+        metrics: List<JournalMetric> = emptyList(),
+    ): String {
+        require(monoMillis >= 0L) { "mono must not be negative: $monoMillis" }
+        val builder = StringBuilder(128)
+        builder.append("wall=").append(formatWall(wallEpochMillis))
+        builder.append("|mono=").append(monoMillis)
+        builder.append("|device=").append(device.wire)
+        builder.append("|session=").append(sessionValue(session))
+        builder.append("|event=").append(event.wire)
+        metrics.forEach { metric ->
+            require(metricKeyPattern.matches(metric.key)) { "invalid journal metric key: ${metric.key}" }
+            require(metricValuePattern.matches(metric.value)) {
+                "invalid journal metric value for ${metric.key}"
+            }
+            require(metric.key != "wall" && metric.key != "mono" && metric.key != "device" &&
+                metric.key != "session" && metric.key != "event") {
+                "reserved journal field as metric: ${metric.key}"
+            }
+            builder.append('|').append(metric.key).append('=').append(metric.value)
+        }
+        return builder.toString()
+    }
+
+    /** UTC ISO-8601 with milliseconds, e.g. `2026-12-10T09:14:02.418Z`. */
+    fun formatWall(epochMillis: Long): String = wallFormatter.format(Instant.ofEpochMilli(epochMillis))
+
+    /** Parse one line; malformed or unknown lines return `null` and are ignored by the merge. */
+    fun parse(raw: String): ParsedJournalLine? {
+        val tokens = raw.split('|')
+        if (tokens.size < 5) return null
+        val fields = tokens.map { token ->
+            val equals = token.indexOf('=')
+            if (equals <= 0) return null
+            token.substring(0, equals) to token.substring(equals + 1)
+        }
+        if (fields[0].first != "wall" ||
+            fields[1].first != "mono" ||
+            fields[2].first != "device" ||
+            fields[3].first != "session" ||
+            fields[4].first != "event"
+        ) {
+            return null
+        }
+        val wall = fields[0].second
+        val mono = fields[1].second.toLongOrNull() ?: return null
+        val device = fields[2].second
+        if (device != JournalDevice.PRIMARY.wire && device != JournalDevice.COMPANION.wire) return null
+        val sessionText = fields[3].second
+        val session = if (sessionText == SESSION_NONE) {
+            null
+        } else {
+            if (!Regex("^[0-9a-f]{16}$").matches(sessionText)) return null
+            sessionText
+        }
+        val event = fields[4].second
+        if (event.isEmpty()) return null
+        val metrics = fields.drop(5).map { (key, value) ->
+            if (key.isEmpty() || key in setOf("wall", "mono", "device", "session", "event")) return null
+            JournalMetric(key, value)
+        }
+        if (metrics.map { it.key }.toSet().size != metrics.size) return null
+        return ParsedJournalLine(
+            wall = wall,
+            mono = mono,
+            device = device,
+            session = session,
+            event = event,
+            metrics = metrics,
+            raw = raw,
+        )
+    }
+}
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/journal/JournalMeasure.kt b/primary/src/main/kotlin/com/velocompanion/primary/journal/JournalMeasure.kt
new file mode 100644
index 0000000..dd28216
--- /dev/null
+++ b/primary/src/main/kotlin/com/velocompanion/primary/journal/JournalMeasure.kt
@@ -0,0 +1,233 @@
+package com.velocompanion.primary.journal
+
+/** The chosen `time_sync` offset for one session (smallest RTT). */
+data class OffsetChoice(val offsetMillis: Long, val rttMillis: Long)
+
+/** One session's events ordered on the primary clock. */
+data class MergedSession(val session: String, val events: List<MergedJournalEvent>)
+
+/** One merged event; `primaryMono` is `null` when no offset is known. */
+data class MergedJournalEvent(
+    val session: String,
+    val device: String,
+    val event: String,
+    val monoMillis: Long,
+    val primaryMonoMillis: Long?,
+    val wall: String,
+    val metrics: Map<String, String>,
+)
+
+/** The two files merged by `session`; `session=none` lines stay in [linkLines]. */
+data class MergedJournal(
+    val sessions: Map<String, MergedSession>,
+    val linkLines: List<ParsedJournalLine>,
+    val malformedLineCount: Int,
+    val offsets: Map<String, OffsetChoice>,
+)
+
+data class Okr1Result(
+    val rides: Int,
+    val ridesWithoutManualReconnect: Int,
+    val sharePercent: Double,
+    val passable: Boolean,
+    val requiredRides: Int,
+    val passablePercent: Double,
+)
+
+data class Okr4Result(
+    val gapsMillis: List<Long>,
+    val p95Millis: Long?,
+    val sessionsMeasured: Int,
+    val missingFirstFrameSessions: List<String>,
+    val missingOffsetSessions: List<String>,
+    val passable: Boolean,
+    val requiredSamples: Int,
+    val goodLimitMillis: Long,
+    val passableLimitMillis: Long,
+)
+
+data class JournalMeasurement(
+    val merged: MergedJournal,
+    val okr1: Okr1Result,
+    val okr4: Okr4Result,
+)
+
+/**
+ * Pure merge and OKR arithmetic of `docs/journal-format-v1.md`.
+ *
+ * Merge groups lines by the 16-hex `session` (skipping `session=none`), orders
+ * events after converting companion `mono` to the primary clock with the
+ * lowest-RTT `time_sync` offset of that session, and computes the OKR-1 share
+ * and the OKR-4 nearest-rank p95. No file access, no clocks, no protocol.
+ */
+object JournalMeasure {
+
+    const val REQUIRED_RIDES: Int = 20
+    const val PASSABLE_PERCENT: Double = 80.0
+    const val REQUIRED_SAMPLES: Int = 20
+    const val GOOD_LIMIT_MILLIS: Long = 4_000L
+    const val PASSABLE_LIMIT_MILLIS: Long = 8_000L
+
+    fun measure(primaryText: String, companionText: String): JournalMeasurement {
+        val merged = merge(primaryText, companionText)
+        return JournalMeasurement(
+            merged = merged,
+            okr1 = okr1(merged),
+            okr4 = okr4(merged),
+        )
+    }
+
+    /** Merge two exported journal texts by `session`. */
+    fun merge(primaryText: String, companionText: String): MergedJournal {
+        val primaryLines = parseText(primaryText)
+        val companionLines = parseText(companionText)
+        val malformed = primaryLines.malformed + companionLines.malformed
+        val all = primaryLines.lines + companionLines.lines
+        val linkLines = all.filter { it.session == null }
+
+        val offsets = optimalOffsets(companionLines.lines)
+        val grouped = linkedMapOf<String, MutableList<Pair<ParsedJournalLine, Int>>>()
+        all.filter { it.session != null }.forEachIndexed { index, line ->
+            grouped.getOrPut(checkNotNull(line.session)) { mutableListOf() } += line to index
+        }
+        val sessions = linkedMapOf<String, MergedSession>()
+        grouped.forEach { (session, entries) ->
+            val offset = offsets[session]?.offsetMillis
+            val events = entries.map { (line, index) ->
+                val primaryMono = when (line.device) {
+                    JournalDevice.PRIMARY.wire -> line.mono
+                    else -> offset?.let { line.mono + it }
+                }
+                MergedJournalEvent(
+                    session = session,
+                    device = line.device,
+                    event = line.event,
+                    monoMillis = line.mono,
+                    primaryMonoMillis = primaryMono,
+                    wall = line.wall,
+                    metrics = line.metrics.associate { it.key to it.value },
+                ) to index
+            }.sortedWith(
+                compareBy<Pair<MergedJournalEvent, Int>> { it.first.primaryMonoMillis ?: Long.MAX_VALUE }
+                    .thenBy { it.second },
+            ).map { it.first }
+            sessions[session] = MergedSession(session, events)
+        }
+        return MergedJournal(
+            sessions = sessions,
+            linkLines = linkLines,
+            malformedLineCount = malformed,
+            offsets = offsets,
+        )
+    }
+
+    /** OKR-1: share of rides (primary `session_start`) without a `reconnect`. */
+    fun okr1(merged: MergedJournal): Okr1Result {
+        val rideSessions = rideSessions(merged)
+        var withoutReconnect = 0
+        rideSessions.forEach { session ->
+            val hasReconnect = merged.sessions[session]?.events?.any {
+                it.device == JournalDevice.PRIMARY.wire && it.event == JournalEvent.RECONNECT.wire
+            } == true
+            if (!hasReconnect) withoutReconnect++
+        }
+        val share = if (rideSessions.isEmpty()) 0.0 else {
+            withoutReconnect.toDouble() / rideSessions.size.toDouble() * 100.0
+        }
+        return Okr1Result(
+            rides = rideSessions.size,
+            ridesWithoutManualReconnect = withoutReconnect,
+            sharePercent = share,
+            passable = rideSessions.size >= REQUIRED_RIDES && share >= PASSABLE_PERCENT,
+            requiredRides = REQUIRED_RIDES,
+            passablePercent = PASSABLE_PERCENT,
+        )
+    }
+
+    /**
+     * OKR-4: `gap = (first_frame.mono + offset) - session_start.mono` using the
+     * earliest `first_frame` per session and the session's lowest-RTT offset.
+     */
+    fun okr4(merged: MergedJournal): Okr4Result {
+        val gaps = mutableListOf<Long>()
+        val missingFirstFrame = mutableListOf<String>()
+        val missingOffset = mutableListOf<String>()
+        rideSessions(merged).forEach { session ->
+            val events = merged.sessions[session]?.events.orEmpty()
+            val start = events.firstOrNull {
+                it.device == JournalDevice.PRIMARY.wire && it.event == JournalEvent.SESSION_START.wire
+            } ?: return@forEach
+            val firstFrame = events.filter {
+                it.device == JournalDevice.COMPANION.wire && it.event == JournalEvent.FIRST_FRAME.wire
+            }.minByOrNull { it.monoMillis }
+            if (firstFrame == null) {
+                missingFirstFrame += session
+                return@forEach
+            }
+            val offset = merged.offsets[session]?.offsetMillis
+            if (offset == null) {
+                missingOffset += session
+                return@forEach
+            }
+            gaps += (firstFrame.monoMillis + offset) - start.monoMillis
+        }
+        val sorted = gaps.sorted()
+        val p95 = if (sorted.isEmpty()) {
+            null
+        } else {
+            val rank = (95 * sorted.size + 99) / 100 // nearest-rank ceil(0.95 * n), 1-based
+            sorted[rank - 1]
+        }
+        return Okr4Result(
+            gapsMillis = sorted,
+            p95Millis = p95,
+            sessionsMeasured = sorted.size,
+            missingFirstFrameSessions = missingFirstFrame.sorted(),
+            missingOffsetSessions = missingOffset.sorted(),
+            passable = sorted.size >= REQUIRED_SAMPLES && p95 != null && p95 <= GOOD_LIMIT_MILLIS,
+            requiredSamples = REQUIRED_SAMPLES,
+            goodLimitMillis = GOOD_LIMIT_MILLIS,
+            passableLimitMillis = PASSABLE_LIMIT_MILLIS,
+        )
+    }
+
+    private fun rideSessions(merged: MergedJournal): List<String> =
+        merged.sessions.values
+            .filter { session ->
+                session.events.any {
+                    it.device == JournalDevice.PRIMARY.wire &&
+                        it.event == JournalEvent.SESSION_START.wire
+                }
+            }
+            .map { it.session }
+
+    private fun optimalOffsets(companionLines: List<ParsedJournalLine>): Map<String, OffsetChoice> {
+        val result = linkedMapOf<String, OffsetChoice>()
+        companionLines.forEach { line ->
+            val session = line.session ?: return@forEach
+            if (line.device != JournalDevice.COMPANION.wire) return@forEach
+            if (line.event != JournalEvent.TIME_SYNC.wire) return@forEach
+            val offset = line.metric("offset")?.toLongOrNull() ?: return@forEach
+            val rtt = line.metric("rtt")?.toLongOrNull() ?: return@forEach
+            val current = result[session]
+            if (current == null || rtt < current.rttMillis) {
+                result[session] = OffsetChoice(offset, rtt)
+            }
+        }
+        return result
+    }
+
+    private data class ParsedText(val lines: List<ParsedJournalLine>, val malformed: Int)
+
+    private fun parseText(text: String): ParsedText {
+        val lines = mutableListOf<ParsedJournalLine>()
+        var malformed = 0
+        text.lineSequence().forEach { raw ->
+            val line = raw.trimEnd('\r')
+            if (line.isBlank()) return@forEach
+            val parsed = JournalFormat.parse(line)
+            if (parsed == null) malformed++ else lines += parsed
+        }
+        return ParsedText(lines, malformed)
+    }
+}
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/journal/PrimaryJournal.kt b/primary/src/main/kotlin/com/velocompanion/primary/journal/PrimaryJournal.kt
new file mode 100644
index 0000000..a0eef0d
--- /dev/null
+++ b/primary/src/main/kotlin/com/velocompanion/primary/journal/PrimaryJournal.kt
@@ -0,0 +1,99 @@
+package com.velocompanion.primary.journal
+
+import com.velocompanion.primary.platform.MonotonicClock
+
+/**
+ * Journal lifecycle of `primary` (`docs/journal-format-v1.md`): `session_start`
+ * and `ride_end` for the controller's random session id, one `reconnect` per
+ * manual reconnection in a ride, link-state lines and drop counters. Lines
+ * outside an open ride carry `session=none`; nothing here derives a session id.
+ */
+class PrimaryJournal(
+    private val journal: SessionJournal,
+    private val clock: MonotonicClock,
+) {
+
+    private var currentSessionId: ULong? = null
+    private var sessionStartMono: Long? = null
+    private val sessionDropCounts: MutableMap<String, Int> = mutableMapOf()
+    private val outsideDropCounts: MutableMap<String, Int> = mutableMapOf()
+
+    /** The open ride session, or `null` when no ride is open. */
+    val sessionId: ULong?
+        @Synchronized get() = currentSessionId
+
+    /** The id was generated by the controller: mark the new ride session once. */
+    @Synchronized
+    fun onSessionStarted(id: ULong, monoMillis: Long) {
+        if (currentSessionId == id) return
+        currentSessionId = id
+        sessionStartMono = monoMillis
+        sessionDropCounts.clear()
+        journal.record(
+            session = id,
+            event = JournalEvent.SESSION_START,
+            monoMillis = monoMillis,
+        )
+    }
+
+    /** The ride session closed with `ride_control(end)` or the ride action. */
+    @Synchronized
+    fun onSessionEnded(id: ULong, monoMillis: Long) {
+        if (currentSessionId != id) return
+        journal.record(
+            session = id,
+            event = JournalEvent.RIDE_END,
+            metrics = sinceStart(monoMillis),
+            monoMillis = monoMillis,
+        )
+        currentSessionId = null
+        sessionStartMono = null
+    }
+
+    /** One line for one manual reconnection in the open ride. */
+    @Synchronized
+    fun onManualReconnect(monoMillis: Long = clock.nowMillis()) {
+        val id = currentSessionId ?: return
+        journal.record(
+            session = id,
+            event = JournalEvent.RECONNECT,
+            metrics = sinceStart(monoMillis),
+            monoMillis = monoMillis,
+        )
+    }
+
+    /** A link-state transition; ride-scoped when a journal session is open. */
+    @Synchronized
+    fun onLinkState(state: String, reason: String? = null, monoMillis: Long = clock.nowMillis()) {
+        val metrics = buildList {
+            add(JournalMetric("state", state))
+            if (reason != null) add(JournalMetric("reason", reason))
+        }
+        journal.record(
+            session = currentSessionId,
+            event = JournalEvent.LINK_STATE,
+            metrics = metrics,
+            monoMillis = monoMillis,
+        )
+    }
+
+    /** A dropped frame/fragment; `count` is cumulative for the scope. */
+    @Synchronized
+    fun onDrop(kind: DropKind, monoMillis: Long = clock.nowMillis()) {
+        val event = kind.event
+        val counts = if (currentSessionId != null) sessionDropCounts else outsideDropCounts
+        val count = (counts[event.wire] ?: 0) + 1
+        counts[event.wire] = count
+        journal.record(
+            session = currentSessionId,
+            event = event,
+            metrics = listOf(JournalMetric("count", count.toString())),
+            monoMillis = monoMillis,
+        )
+    }
+
+    private fun sinceStart(monoMillis: Long): List<JournalMetric> {
+        val start = sessionStartMono ?: return emptyList()
+        return listOf(JournalMetric("sinceStart", (monoMillis - start).coerceAtLeast(0L).toString()))
+    }
+}
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/journal/SessionJournal.kt b/primary/src/main/kotlin/com/velocompanion/primary/journal/SessionJournal.kt
new file mode 100644
index 0000000..c10a71f
--- /dev/null
+++ b/primary/src/main/kotlin/com/velocompanion/primary/journal/SessionJournal.kt
@@ -0,0 +1,137 @@
+package com.velocompanion.primary.journal
+
+import com.velocompanion.primary.platform.MonotonicClock
+import com.velocompanion.primary.platform.WallClock
+import java.io.File
+import java.io.FileOutputStream
+import java.io.IOException
+
+/**
+ * Append-only journal ring writer (`docs/journal-format-v1.md`).
+ *
+ * Files are `journal-v1-<generation>.log`, at most three newest generations,
+ * each capped at [JournalFormat.MAX_FILE_BYTES]. Export concatenates them in
+ * ascending generation order. All failures are swallowed so a journal problem
+ * never breaks the ride; nothing here touches the network or `:protocol`.
+ */
+class SessionJournal(
+    private val directory: File,
+    private val device: JournalDevice,
+    private val monoClock: MonotonicClock,
+    private val wallClock: WallClock,
+    private val maxFileBytes: Long = JournalFormat.MAX_FILE_BYTES,
+    private val maxFiles: Int = JournalFormat.MAX_FILES,
+) {
+
+    private val lock = Any()
+    private var currentGeneration: Long
+    private var currentSize: Long
+
+    init {
+        require(maxFileBytes > 0L) { "maxFileBytes must be positive: $maxFileBytes" }
+        require(maxFiles >= 1) { "maxFiles must be positive: $maxFiles" }
+        if (!directory.exists()) directory.mkdirs()
+        val existing = journalFiles()
+        currentGeneration = existing.maxOfOrNull { generationOf(it) } ?: 1L
+        currentSize = fileFor(currentGeneration).let { if (it.exists()) it.length() else 0L }
+        pruneLocked()
+    }
+
+    /**
+     * Append one line. [monoMillis] can be supplied when the event's moment is
+     * already known (the primary's `session_start` shares the moment of the
+     * first telemetry's `sampledAt`).
+     */
+    fun record(
+        session: ULong?,
+        event: JournalEvent,
+        metrics: List<JournalMetric> = emptyList(),
+        monoMillis: Long = monoClock.nowMillis(),
+    ) {
+        val line = runCatching {
+            JournalFormat.render(
+                wallEpochMillis = wallClock.nowEpochMillis(),
+                monoMillis = monoMillis,
+                device = device,
+                session = session,
+                event = event,
+                metrics = metrics,
+            )
+        }.getOrNull() ?: return
+        val bytes = (line + "\n").toByteArray(Charsets.UTF_8)
+        synchronized(lock) {
+            try {
+                if (currentSize > 0L && currentSize + bytes.size > maxFileBytes) rotateLocked()
+                val file = fileFor(currentGeneration)
+                file.parentFile?.mkdirs()
+                FileOutputStream(file, true).use { it.write(bytes) }
+                currentSize += bytes.size
+            } catch (failure: IOException) {
+                // A journal write failure is not allowed to break the ride.
+            }
+        }
+    }
+
+    /** The existing ring files, oldest generation first. */
+    fun files(): List<File> = synchronized(lock) { journalFiles() }
+
+    /** Total bytes currently stored by the ring. */
+    fun sizeBytes(): Long = synchronized(lock) { journalFiles().sumOf { it.length() } }
+
+    /** Concatenated ring content, oldest to newest, for the manual export. */
+    fun exportText(): String = synchronized(lock) {
+        journalFiles().joinToString(separator = "") { file ->
+            runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
+        }
+    }
+
+    private fun rotateLocked() {
+        currentGeneration += 1L
+        currentSize = 0L
+        // Keep room for the new generation file: total must stay at maxFiles.
+        val older = journalFiles().filter { generationOf(it) < currentGeneration }
+        val keep = maxFiles - 1
+        if (older.size > keep) {
+            older.sortedBy { generationOf(it) }
+                .take(older.size - keep)
+                .forEach { file ->
+                    try {
+                        file.delete()
+                    } catch (_: SecurityException) {
+                        // A failed cleanup must not break the ride.
+                    }
+                }
+        }
+    }
+
+    private fun pruneLocked() {
+        val files = journalFiles()
+        if (files.size <= maxFiles) return
+        files.sortedBy { generationOf(it) }
+            .take(files.size - maxFiles)
+            .forEach { file ->
+                try {
+                    file.delete()
+                } catch (_: SecurityException) {
+                    // A failed cleanup must not break the ride.
+                }
+            }
+    }
+
+    private fun journalFiles(): List<File> =
+        directory.listFiles()
+            .orEmpty()
+            .filter { it.isFile && GENERATION_PATTERN.matches(it.name) }
+            .sortedBy { generationOf(it) }
+
+    private fun fileFor(generation: Long): File =
+        File(directory, "${JournalFormat.FILE_PREFIX}${generation.toString().padStart(6, '0')}${JournalFormat.FILE_SUFFIX}")
+
+    private fun generationOf(file: File): Long =
+        GENERATION_PATTERN.matchEntire(file.name)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
+
+    private companion object {
+        val GENERATION_PATTERN: Regex =
+            Regex("^${Regex.escape(JournalFormat.FILE_PREFIX)}(\\d+)${Regex.escape(JournalFormat.FILE_SUFFIX)}$")
+    }
+}
diff --git a/primary/src/main/res/xml/journal_file_paths.xml b/primary/src/main/res/xml/journal_file_paths.xml
new file mode 100644
index 0000000..888704f
--- /dev/null
+++ b/primary/src/main/res/xml/journal_file_paths.xml
@@ -0,0 +1,6 @@
+<?xml version="1.0" encoding="utf-8"?>
+<paths xmlns:android="http://schemas.android.com/apk/res/android">
+    <cache-path
+        name="journal_export"
+        path="journal-export/" />
+</paths>
diff --git a/primary/src/test/kotlin/com/velocompanion/primary/journal/DropCountersJournalTest.kt b/primary/src/test/kotlin/com/velocompanion/primary/journal/DropCountersJournalTest.kt
new file mode 100644
index 0000000..0ab5a47
--- /dev/null
+++ b/primary/src/test/kotlin/com/velocompanion/primary/journal/DropCountersJournalTest.kt
@@ -0,0 +1,83 @@
+package com.velocompanion.primary.journal
+
+import com.velocompanion.primary.platform.MonotonicClock
+import com.velocompanion.primary.platform.WallClock
+import com.velocompanion.protocol.BulkFragmenter
+import com.velocompanion.protocol.BulkReassembler
+import com.velocompanion.protocol.DecodeCounters
+import com.velocompanion.protocol.Frame
+import com.velocompanion.protocol.FrameCodec
+import com.velocompanion.protocol.payload.NotificationPayload
+import java.nio.file.Files
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertNotNull
+import kotlin.test.assertTrue
+
+/**
+ * E01-REQ-95: a bad frame increments the protocol drop counter and the app
+ * journals that counter as a line with the open session id and cumulative
+ * `count`.
+ */
+class DropCountersJournalTest {
+
+    private class FixedMono(var now: Long = 0L) : MonotonicClock {
+        override fun nowMillis(): Long = now
+    }
+
+    private class FixedWall : WallClock {
+        override fun nowEpochMillis(): Long = 1_796_894_042_418L
+    }
+
+    @Test
+    fun `unknown type bad version oversize and fragment timeout become journal lines`() {
+        val dir = Files.createTempDirectory("velo-drops").toFile()
+        val mono = FixedMono()
+        val session = SessionJournal(dir, JournalDevice.PRIMARY, mono, FixedWall())
+        val journal = PrimaryJournal(session, mono)
+        val id = 0x8f14e45fceea167aUL
+        journal.onSessionStarted(id, 0L)
+
+        val counters = DecodeCounters()
+        val reassembler = BulkReassembler(counters = counters)
+        val watcher = DecodeDropWatcher(counters) { kind -> journal.onDrop(kind, 10L) }
+
+        fun decode(bytes: ByteArray) {
+            FrameCodec.decode(bytes, counters)
+            watcher.afterDecode()
+        }
+
+        decode(byteArrayOf(0x20, 0x7F, 0x00, 0x00)) // unknown type
+        decode(byteArrayOf(0x20, 0x7F, 0x00, 0x00)) // second unknown type
+        decode(byteArrayOf(0x10, 0x01, 0x00, 0x00)) // bad version
+        decode(ByteArray(21).also { it[0] = 0x20; it[1] = 0x01 }) // oversize telemetry
+        val bulk = Frame(
+            seq = 1,
+            payload = NotificationPayload(
+                event = 1,
+                verdict = 1,
+                notifId = 1,
+                iconId = 1,
+                sender = "sender",
+                text = "a long notification text that forces bulk fragments",
+            ),
+        )
+        val fragments = BulkFragmenter.fragment(bulk, 20, messageId = 2)
+        assertTrue(fragments.size > 1)
+        assertTrue(reassembler.accept(fragments.first(), 0L).result is com.velocompanion.protocol.ReassemblyResult.Incomplete)
+        assertTrue(reassembler.expire(500L).isNotEmpty())
+        watcher.afterDecode()
+
+        val parsed = session.exportText().lines().filter { it.isNotBlank() }
+            .map { assertNotNull(JournalFormat.parse(it)) }
+        assertEquals(
+            listOf("session_start", "unknown_type", "unknown_type", "bad_version", "oversize", "fragment_timeout"),
+            parsed.map { it.event },
+        )
+        assertTrue(parsed.drop(1).all { it.session == "8f14e45fceea167a" })
+        assertEquals(listOf("1", "2"), parsed.filter { it.event == "unknown_type" }.map { it.metric("count") })
+        assertEquals("1", parsed.first { it.event == "bad_version" }.metric("count"))
+        assertEquals("1", parsed.first { it.event == "oversize" }.metric("count"))
+        assertEquals("1", parsed.first { it.event == "fragment_timeout" }.metric("count"))
+    }
+}
diff --git a/primary/src/test/kotlin/com/velocompanion/primary/journal/JournalExportContractTest.kt b/primary/src/test/kotlin/com/velocompanion/primary/journal/JournalExportContractTest.kt
new file mode 100644
index 0000000..4d2c4e8
--- /dev/null
+++ b/primary/src/test/kotlin/com/velocompanion/primary/journal/JournalExportContractTest.kt
@@ -0,0 +1,97 @@
+package com.velocompanion.primary.journal
+
+import java.io.File
+import javax.xml.parsers.DocumentBuilderFactory
+import org.junit.Test
+import org.w3c.dom.Element
+import kotlin.test.assertEquals
+import kotlin.test.assertFalse
+import kotlin.test.assertTrue
+
+/**
+ * Structural checks for the manual export (E01-REQ-92, INV-6/INV-7) and for
+ * the journal package staying free of payload/PII types and network access.
+ */
+class JournalExportContractTest {
+
+    private val androidNamespace: String = "http://schemas.android.com/apk/res/android"
+
+    @Test
+    fun `journal sources contain no payload types, pii fields or network access`() {
+        val dir = projectFile("primary/src/main/kotlin/com/velocompanion/primary/journal")
+        val sources = dir.listFiles().orEmpty().filter { it.extension == "kt" }
+        assertTrue(sources.isNotEmpty())
+        val forbidden = listOf(
+            "NotificationPayload",
+            "PositionPayload",
+            "TelemetryPayload",
+            "PairingRecord",
+            "latitude",
+            "longitude",
+            "proof",
+            "pairingKey",
+            "deviceId",
+            "java.net",
+            "http://",
+            "https://",
+            "INTERNET",
+        )
+        sources.forEach { file ->
+            val text = file.readText(Charsets.UTF_8)
+            forbidden.forEach { token ->
+                assertFalse(
+                    text.contains(token),
+                    "journal source ${file.name} must not reference $token",
+                )
+            }
+        }
+    }
+
+    @Test
+    fun `manifest declares the local file provider and no internet permission`() {
+        val manifestFile = projectFile("primary/src/main/AndroidManifest.xml")
+        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
+            .newDocumentBuilder().parse(manifestFile)
+        val permissions = document.getElementsByTagName("uses-permission")
+        val names = (0 until permissions.length).map {
+            (permissions.item(it) as Element).getAttributeNS(androidNamespace, "name")
+        }
+        assertFalse(names.any { it.contains("INTERNET") }, "no upload/network permission is added")
+
+        val providers = document.getElementsByTagName("provider")
+        assertEquals(1, providers.length)
+        val provider = providers.item(0) as Element
+        assertEquals("androidx.core.content.FileProvider", provider.getAttributeNS(androidNamespace, "name"))
+        assertEquals("false", provider.getAttributeNS(androidNamespace, "exported"))
+        assertEquals("true", provider.getAttributeNS(androidNamespace, "grantUriPermissions"))
+        assertTrue(provider.getAttributeNS(androidNamespace, "authorities").endsWith(".journalfiles"))
+
+        val paths = projectFile("primary/src/main/res/xml/journal_file_paths.xml").readText(Charsets.UTF_8)
+        assertTrue(paths.contains("journal-export/"), "the shared cache path is the export directory")
+    }
+
+    @Test
+    fun `share uses ACTION_SEND with a local content URI`() {
+        val source = projectFile(
+            "primary/src/main/kotlin/com/velocompanion/primary/journal/JournalExport.kt",
+        ).readText(Charsets.UTF_8)
+        listOf(
+            "Intent.ACTION_SEND",
+            "Intent.EXTRA_STREAM",
+            "FileProvider.getUriForFile",
+            "FLAG_GRANT_READ_URI_PERMISSION",
+            "Intent.createChooser",
+        ).forEach { token ->
+            assertTrue(source.contains(token), "manual export must use $token")
+        }
+    }
+
+    private fun projectFile(relative: String): File {
+        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
+        while (true) {
+            val candidate = File(dir, relative)
+            if (candidate.exists()) return candidate
+            dir = dir.parentFile ?: error("Could not find $relative above ${System.getProperty("user.dir")}")
+        }
+    }
+}
diff --git a/primary/src/test/kotlin/com/velocompanion/primary/journal/JournalGoldenLineTest.kt b/primary/src/test/kotlin/com/velocompanion/primary/journal/JournalGoldenLineTest.kt
new file mode 100644
index 0000000..a664336
--- /dev/null
+++ b/primary/src/test/kotlin/com/velocompanion/primary/journal/JournalGoldenLineTest.kt
@@ -0,0 +1,70 @@
+package com.velocompanion.primary.journal
+
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertNull
+
+/**
+ * The byte-identical golden line of `docs/journal-format-v1.md` (E01-REQ-90/91/
+ * 102, ADR-014): the same literal is asserted in the primary and companion
+ * modules, so the two writers cannot drift apart without a red test.
+ */
+class JournalGoldenLineTest {
+
+    private val goldenLine =
+        "wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=8f14e45fceea167a|" +
+            "event=first_frame|sinceStart=1840|rtt=42"
+
+    @Test
+    fun `golden v1 line is byte-identical`() {
+        val line = JournalFormat.render(
+            wallEpochMillis = 1_796_894_042_418L,
+            monoMillis = 813_442L,
+            device = JournalDevice.COMPANION,
+            session = 0x8f14e45fceea167aUL,
+            event = JournalEvent.FIRST_FRAME,
+            metrics = listOf(
+                JournalMetric("sinceStart", "1840"),
+                JournalMetric("rtt", "42"),
+            ),
+        )
+        assertEquals(goldenLine, line)
+        assertEquals(goldenLine, JournalFormat.parse(goldenLine)?.raw)
+    }
+
+    @Test
+    fun `session is 16 lowercase hex with leading zeros`() {
+        assertEquals("0000000000000000", JournalFormat.hex16(0uL))
+        assertEquals("0000000000000007", JournalFormat.hex16(7uL))
+        assertEquals("ffffffffffffffff", JournalFormat.hex16(ULong.MAX_VALUE))
+        assertEquals("8f14e45fceea167a", JournalFormat.hex16(0x8f14e45fceea167aUL))
+        assertEquals("none", JournalFormat.sessionValue(null))
+        assertEquals("000000000000000a", JournalFormat.sessionValue(10uL))
+    }
+
+    @Test
+    fun `a link-level line outside a ride carries session none`() {
+        val line = JournalFormat.render(
+            wallEpochMillis = 1_796_894_042_418L,
+            monoMillis = 12L,
+            device = JournalDevice.PRIMARY,
+            session = null,
+            event = JournalEvent.LINK_STATE,
+            metrics = listOf(JournalMetric("state", "idle")),
+        )
+        assertEquals(
+            "wall=2026-12-10T09:14:02.418Z|mono=12|device=primary|session=none|event=link_state|state=idle",
+            line,
+        )
+    }
+
+    @Test
+    fun `parse rejects malformed session and non-hex fields`() {
+        assertNull(JournalFormat.parse("wall=x|mono=1|device=primary|session=7|event=ride_end"))
+        assertNull(
+            JournalFormat.parse("wall=x|mono=1|device=primary|session=000000000000000A|event=ride_end"),
+        )
+        assertNull(JournalFormat.parse("wall=x|mono=abc|device=primary|session=none|event=ride_end"))
+        assertNull(JournalFormat.parse("mono=1|wall=x|device=primary|session=none|event=ride_end"))
+    }
+}
diff --git a/primary/src/test/kotlin/com/velocompanion/primary/journal/JournalMeasureTest.kt b/primary/src/test/kotlin/com/velocompanion/primary/journal/JournalMeasureTest.kt
new file mode 100644
index 0000000..f83df3c
--- /dev/null
+++ b/primary/src/test/kotlin/com/velocompanion/primary/journal/JournalMeasureTest.kt
@@ -0,0 +1,159 @@
+package com.velocompanion.primary.journal
+
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertFalse
+import kotlin.test.assertNotNull
+import kotlin.test.assertTrue
+
+/**
+ * Merge and OKR arithmetic of `docs/journal-format-v1.md` (E01-REQ-96/97,
+ * E01-REQ-103): tests use small synthetic fixtures, not a stand sample.
+ */
+class JournalMeasureTest {
+
+    private val wall = 1_796_894_042_418L
+
+    private fun primaryLine(
+        mono: Long,
+        session: ULong?,
+        event: JournalEvent,
+        metrics: List<JournalMetric> = emptyList(),
+    ): String = JournalFormat.render(wall, mono, JournalDevice.PRIMARY, session, event, metrics)
+
+    private fun companionLine(
+        mono: Long,
+        session: ULong?,
+        event: JournalEvent,
+        metrics: List<JournalMetric> = emptyList(),
+    ): String = JournalFormat.render(wall, mono, JournalDevice.COMPANION, session, event, metrics)
+
+    private fun lineText(lines: List<String>): String = lines.joinToString("\n") + "\n"
+
+    @Test
+    fun `merge groups by session converts companion time with lowest rtt offset and skips none`() {
+        val session = 0x8f14e45fceea167aUL
+        val primary = lineText(
+            listOf(
+                primaryLine(1000, session, JournalEvent.SESSION_START),
+                primaryLine(5000, session, JournalEvent.RIDE_END, listOf(JournalMetric("sinceStart", "4000"))),
+                primaryLine(10, null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle"))),
+            ),
+        )
+        val companion = lineText(
+            listOf(
+                companionLine(100, session, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "500"), JournalMetric("rtt", "20"))),
+                companionLine(250, session, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "700"), JournalMetric("rtt", "5"))),
+                companionLine(400, session, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "300"))),
+                companionLine(20, null, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "1"), JournalMetric("rtt", "1"))),
+            ),
+        )
+
+        val merged = JournalMeasure.merge(primary, companion)
+        val offset = JournalFormat.hex16(session)
+        assertEquals(1, merged.sessions.size)
+        assertEquals(2, merged.linkLines.size)
+        assertEquals(0, merged.malformedLineCount)
+        assertEquals(700L, merged.offsets[offset]?.offsetMillis, "offset with the lowest rtt wins")
+        assertEquals(5L, merged.offsets[offset]?.rttMillis)
+
+        val events = assertNotNull(merged.sessions[offset]).events
+        assertEquals(
+            listOf("time_sync", "time_sync", "session_start", "first_frame", "ride_end"),
+            events.map { it.event },
+        )
+        assertEquals(listOf(800L, 950L, 1000L, 1100L, 5000L), events.map { it.primaryMonoMillis })
+        assertEquals(1100L, events.first { it.event == "first_frame" }.primaryMonoMillis)
+        assertEquals(listOf(10L), merged.linkLines.filter { it.device == "primary" }.map { it.mono })
+        assertEquals(listOf(20L), merged.linkLines.filter { it.device == "companion" }.map { it.mono })
+        assertEquals("8f14e45fceea167a", events.first().session)
+    }
+
+    @Test
+    fun `okr1 and okr4 are computed from one 20 ride sample`() {
+        val ids = (1..20).map { it.toULong() }
+        val primary = ids.mapIndexed { index, id ->
+            buildList {
+                add(primaryLine(10_000, id, JournalEvent.SESSION_START))
+                if (index < 4) add(primaryLine(11_000, id, JournalEvent.RECONNECT, listOf(JournalMetric("sinceStart", "1000"))))
+                add(primaryLine(20_000, id, JournalEvent.RIDE_END, listOf(JournalMetric("sinceStart", "10000"))))
+            }
+        }.flatten()
+        val companion = ids.mapIndexed { index, id ->
+            val gap = 1_000L + index * 100L
+            val offset = 2_000L
+            buildList {
+                add(companionLine(1_000, id, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", offset.toString()), JournalMetric("rtt", "10"))))
+                // primary_time = companion.mono + offset; gap = primary_time - 10_000
+                add(companionLine(10_000 - offset + gap, id, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "500"))))
+            }
+        }.flatten()
+
+        val result = JournalMeasure.measure(lineText(primary), lineText(companion))
+        assertEquals(20, result.okr1.rides)
+        assertEquals(16, result.okr1.ridesWithoutManualReconnect)
+        assertEquals(80.0, result.okr1.sharePercent)
+        assertTrue(result.okr1.passable)
+
+        assertEquals(20, result.okr4.sessionsMeasured)
+        assertEquals((1_000L..2_900L step 100L).toList(), result.okr4.gapsMillis)
+        // nearest-rank p95 for n=20 is rank ceil(0.95*20)=19 -> index 18 = 2800 ms.
+        assertEquals(2_800L, result.okr4.p95Millis)
+        assertTrue(result.okr4.passable)
+    }
+
+    @Test
+    fun `okr bands fail below 80 percent and above the 4s p95 bar`() {
+        val ids = (1..20).map { it.toULong() }
+        val primary = ids.mapIndexed { index, id ->
+            buildList {
+                add(primaryLine(10_000, id, JournalEvent.SESSION_START))
+                if (index < 5) add(primaryLine(11_000, id, JournalEvent.RECONNECT, listOf(JournalMetric("sinceStart", "1000"))))
+            }
+        }.flatten()
+        // 18 gaps at 1000 ms and 2 gaps at 5000 ms: rank 19 is 5000 > 4000.
+        val companion = ids.mapIndexed { index, id ->
+            val gap = if (index < 18) 1_000L else 5_000L
+            buildList {
+                add(companionLine(1_000, id, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "0"), JournalMetric("rtt", "3"))))
+                add(companionLine(10_000 + gap, id, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "1"))))
+            }
+        }.flatten()
+
+        val result = JournalMeasure.measure(lineText(primary), lineText(companion))
+        assertEquals(75.0, result.okr1.sharePercent)
+        assertFalse(result.okr1.passable, "15 of 20 is below the Passable 80% band")
+        assertEquals(5_000L, result.okr4.p95Millis)
+        assertFalse(result.okr4.passable, "p95 above 4 s fails the Good minimum")
+    }
+
+    @Test
+    fun `okr4 uses the earliest first_frame after a cold start and reports missing data`() {
+        val good = 1uL
+        val missingFirst = 2uL
+        val missingOffset = 3uL
+        val primary = lineText(
+            listOf(
+                primaryLine(1_000, good, JournalEvent.SESSION_START),
+                primaryLine(1_000, missingFirst, JournalEvent.SESSION_START),
+                primaryLine(1_000, missingOffset, JournalEvent.SESSION_START),
+            ),
+        )
+        val companion = lineText(
+            listOf(
+                companionLine(10, good, JournalEvent.TIME_SYNC, listOf(JournalMetric("offset", "500"), JournalMetric("rtt", "10"))),
+                companionLine(1_000, good, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "100"))),
+                companionLine(3_000, good, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "2100"))),
+                companionLine(5_000, missingOffset, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "1"))),
+            ),
+        )
+
+        val result = JournalMeasure.measure(primary, companion)
+        assertEquals(1, result.okr4.sessionsMeasured)
+        // earliest first_frame mono 1000 + offset 500 - session_start 1000 = 500
+        assertEquals(listOf(500L), result.okr4.gapsMillis)
+        assertEquals(listOf("0000000000000002"), result.okr4.missingFirstFrameSessions)
+        assertEquals(listOf("0000000000000003"), result.okr4.missingOffsetSessions)
+        assertFalse(result.okr4.passable, "fewer than 20 measured cold starts is not a passable sample")
+    }
+}
diff --git a/primary/src/test/kotlin/com/velocompanion/primary/journal/PrimaryJournalLoopbackTest.kt b/primary/src/test/kotlin/com/velocompanion/primary/journal/PrimaryJournalLoopbackTest.kt
new file mode 100644
index 0000000..993971d
--- /dev/null
+++ b/primary/src/test/kotlin/com/velocompanion/primary/journal/PrimaryJournalLoopbackTest.kt
@@ -0,0 +1,130 @@
+package com.velocompanion.primary.journal
+
+import com.velocompanion.primary.ble.loopbackPair
+import com.velocompanion.primary.location.PositionFix
+import com.velocompanion.primary.location.PositionSource
+import com.velocompanion.primary.platform.MonotonicClock
+import com.velocompanion.primary.platform.WallClock
+import com.velocompanion.primary.session.BatterySource
+import com.velocompanion.primary.session.RideMetricsEngine
+import com.velocompanion.primary.session.RideSessionController
+import com.velocompanion.primary.session.RideSessionSync
+import com.velocompanion.protocol.Frame
+import com.velocompanion.protocol.FrameType
+import com.velocompanion.protocol.payload.RideSessionPayload
+import java.nio.file.Files
+import kotlin.random.Random
+import kotlinx.coroutines.ExperimentalCoroutinesApi
+import kotlinx.coroutines.channels.Channel
+import kotlinx.coroutines.launch
+import kotlinx.coroutines.test.TestCoroutineScheduler
+import kotlinx.coroutines.test.UnconfinedTestDispatcher
+import kotlinx.coroutines.test.runCurrent
+import kotlinx.coroutines.test.runTest
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertNotNull
+import kotlin.test.assertTrue
+
+/**
+ * Loopback proof of the primary journal over the real session controller
+ * (E01-REQ-93/94/103/109, ADR-015): one `session_start` per ride, the same id
+ * across a mid-ride reconnect, one manual `reconnect`, `ride_end` on end, and
+ * a new id on the next ride.
+ */
+@OptIn(ExperimentalCoroutinesApi::class)
+class PrimaryJournalLoopbackTest {
+
+    @Test
+    fun `loopback ride writes session start reconnect ride end and a new id on the next ride`() = runTest {
+        val dir = Files.createTempDirectory("velo-primary-loopback").toFile()
+        val clock = VirtualClock(testScheduler)
+        val wall = WallClock { 1_796_894_042_418L }
+        val sessionJournal = SessionJournal(dir, JournalDevice.PRIMARY, clock, wall)
+        val primaryJournal = PrimaryJournal(sessionJournal, clock)
+        val generated = mutableListOf<ULong>()
+        val ids = listOf(42uL, 43uL)
+        var seq = 0
+
+        val (primary, companion) = loopbackPair(random = Random(7))
+        val received = mutableListOf<Frame>()
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
+            companion.incoming.collect { received += it }
+        }
+        val wire = Channel<Frame>(capacity = Channel.UNLIMITED)
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
+            for (frame in wire) primary.send(frame)
+        }
+        val metrics = RideMetricsEngine(
+            clock = clock,
+            positionSource = object : PositionSource {
+                override fun start(sink: (PositionFix) -> Unit) = Unit
+                override fun stop() = Unit
+            },
+            battery = BatterySource { 80 },
+        )
+        val controller = RideSessionController(
+            scope = backgroundScope,
+            clock = clock,
+            metrics = metrics,
+            nextSeq = { seq++ },
+            sendStream = { frame -> wire.trySend(frame) },
+            enqueueAnnouncement = { frame -> wire.trySend(frame).isSuccess },
+            newSessionId = {
+                val id = ids[generated.size]
+                generated += id
+                id
+            },
+            onSessionStarted = { id, mono -> primaryJournal.onSessionStarted(id, mono) },
+            onSessionEnded = { id, mono -> primaryJournal.onSessionEnded(id, mono) },
+        )
+
+        val link1 = Any()
+        assertEquals(
+            RideSessionSync.Started,
+            controller.sync(nowMillis = 0L, link = link1, ready = true, peerSupportsRideSession = true),
+        )
+        runCurrent()
+        assertEquals(42uL, (received.first().payload as RideSessionPayload).sessionId)
+        assertTrue(received.first().type == FrameType.RIDE_SESSION)
+
+        // Mid-ride reconnect: same id, no second session_start, one manual reconnect.
+        controller.onLinkLost()
+        assertEquals(
+            RideSessionSync.Duplicated,
+            controller.sync(nowMillis = 1_000L, link = Any(), ready = true, peerSupportsRideSession = true),
+        )
+        primaryJournal.onManualReconnect(1_200L)
+        runCurrent()
+        assertEquals(42uL, (received.last { it.type == FrameType.RIDE_SESSION }.payload as RideSessionPayload).sessionId)
+        assertEquals(1, generated.size)
+
+        // End ride then start a new one: new random id.
+        controller.end(notifyPeer = true, nowMillis = 2_000L)
+        assertTrue(received.any { it.type == FrameType.RIDE_CONTROL })
+        controller.onStartRequested()
+        assertEquals(
+            RideSessionSync.Started,
+            controller.sync(nowMillis = 3_000L, link = Any(), ready = true, peerSupportsRideSession = true),
+        )
+        runCurrent()
+
+        val lines = sessionJournal.exportText().lines().filter { it.isNotBlank() }
+            .map { assertNotNull(JournalFormat.parse(it)) }
+        assertEquals(
+            listOf("session_start", "reconnect", "ride_end", "session_start"),
+            lines.map { it.event },
+        )
+        assertEquals(
+            listOf("000000000000002a", "000000000000002a", "000000000000002a", "000000000000002b"),
+            lines.map { it.session },
+        )
+        assertEquals(1, lines.count { it.event == "reconnect" })
+        assertEquals(43uL, (received.last { it.type == FrameType.RIDE_SESSION }.payload as RideSessionPayload).sessionId)
+        assertEquals(2, generated.size)
+    }
+
+    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
+        override fun nowMillis(): Long = scheduler.currentTime
+    }
+}
diff --git a/primary/src/test/kotlin/com/velocompanion/primary/journal/PrimaryJournalTest.kt b/primary/src/test/kotlin/com/velocompanion/primary/journal/PrimaryJournalTest.kt
new file mode 100644
index 0000000..58e7bd2
--- /dev/null
+++ b/primary/src/test/kotlin/com/velocompanion/primary/journal/PrimaryJournalTest.kt
@@ -0,0 +1,151 @@
+package com.velocompanion.primary.journal
+
+import com.velocompanion.primary.platform.MonotonicClock
+import com.velocompanion.primary.platform.WallClock
+import java.io.File
+import java.nio.file.Files
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertNotNull
+import kotlin.test.assertNull
+import kotlin.test.assertTrue
+
+/**
+ * Primary-side journal lifecycle (E01-REQ-93/94/95/103, ADR-015): one
+ * `session_start` per new id, one `ride_end`, manual `reconnect`, drop counts,
+ * and link-level lines with `session=none`.
+ */
+class PrimaryJournalTest {
+
+    private class FixedMono(var now: Long = 0L) : MonotonicClock {
+        override fun nowMillis(): Long = now
+    }
+
+    private class FixedWall(var now: Long = 1_796_894_042_418L) : WallClock {
+        override fun nowEpochMillis(): Long = now
+    }
+
+    private fun newJournal(): Pair<SessionJournal, PrimaryJournal> {
+        val dir: File = Files.createTempDirectory("velo-primary-journal").toFile()
+        val mono = FixedMono()
+        val journal = SessionJournal(dir, JournalDevice.PRIMARY, mono, FixedWall())
+        return journal to PrimaryJournal(journal, mono)
+    }
+
+    private fun lines(journal: SessionJournal): List<ParsedJournalLine> =
+        journal.exportText().lines().filter { it.isNotBlank() }.map { assertNotNull(JournalFormat.parse(it)) }
+
+    @Test
+    fun `session start reconnect counters and ride end share the primary id`() {
+        val (session, journal) = newJournal()
+        val id = 0x8f14e45fceea167aUL
+
+        journal.onSessionStarted(id, monoMillis = 1_000L)
+        journal.onSessionStarted(id, monoMillis = 1_001L) // duplicate start is a no-op
+        journal.onManualReconnect(1_500L)
+        journal.onDrop(DropKind.UNKNOWN_TYPE, 1_600L)
+        journal.onDrop(DropKind.UNKNOWN_TYPE, 1_601L)
+        journal.onLinkState("lost", "link_error", 1_700L)
+        journal.onSessionEnded(id, 2_000L)
+        journal.onSessionEnded(id, 2_100L) // already closed
+
+        val parsed = lines(session)
+        assertEquals(6, parsed.size)
+        assertEquals("session_start", parsed[0].event)
+        assertEquals("8f14e45fceea167a", parsed[0].session)
+        assertEquals(1_000L, parsed[0].mono)
+        assertTrue(parsed[0].metrics.isEmpty())
+        assertEquals("reconnect", parsed[1].event)
+        assertEquals("500", parsed[1].metric("sinceStart"))
+        assertEquals("8f14e45fceea167a", parsed[1].session)
+        assertEquals(listOf("unknown_type", "unknown_type"), parsed.subList(2, 4).map { it.event })
+        assertEquals(listOf("1", "2"), parsed.subList(2, 4).map { it.metric("count") })
+        assertEquals("link_state", parsed[4].event)
+        assertEquals("lost", parsed[4].metric("state"))
+        assertEquals("link_error", parsed[4].metric("reason"))
+        assertEquals("ride_end", parsed[5].event)
+        assertEquals("8f14e45fceea167a", parsed[5].session)
+        assertEquals("1000", parsed[5].metric("sinceStart"))
+        assertTrue(parsed.all { it.device == "primary" })
+    }
+
+    @Test
+    fun `outside a ride lines carry session none and manual reconnect writes nothing`() {
+        val (session, journal) = newJournal()
+        journal.onLinkState("idle", monoMillis = 10L)
+        journal.onDrop(DropKind.BAD_VERSION, 20L)
+        journal.onDrop(DropKind.BAD_VERSION, 21L)
+        journal.onManualReconnect(30L)
+        val parsed = lines(session)
+        assertEquals(3, parsed.size)
+        assertTrue(parsed.all { it.session == null })
+        assertEquals(listOf("1", "2"), parsed.filter { it.event == "bad_version" }.map { it.metric("count") })
+        assertNull(journal.sessionId)
+    }
+
+    @Test
+    fun `primary journal merges with the companion file by the same session id`() {
+        val (session, journal) = newJournal()
+        val id = 0x8f14e45fceea167aUL
+        journal.onSessionStarted(id, 1_000L)
+        journal.onManualReconnect(1_500L)
+        journal.onSessionEnded(id, 5_000L)
+
+        val companionText = listOf(
+            JournalFormat.render(
+                wallEpochMillis = 1_796_894_042_418L,
+                monoMillis = 800L,
+                device = JournalDevice.COMPANION,
+                session = id,
+                event = JournalEvent.TIME_SYNC,
+                metrics = listOf(JournalMetric("offset", "300"), JournalMetric("rtt", "9")),
+            ),
+            JournalFormat.render(
+                wallEpochMillis = 1_796_894_042_418L,
+                monoMillis = 900L,
+                device = JournalDevice.COMPANION,
+                session = id,
+                event = JournalEvent.FIRST_FRAME,
+                metrics = listOf(JournalMetric("sinceStart", "800")),
+            ),
+        ).joinToString("\n") + "\n"
+
+        val result = JournalMeasure.measure(session.exportText(), companionText)
+        assertEquals(1, result.okr1.rides)
+        assertEquals(0, result.okr1.ridesWithoutManualReconnect)
+        assertEquals(1, result.okr4.sessionsMeasured)
+        // (900 + 300) - 1000 = 200 ms
+        assertEquals(listOf(200L), result.okr4.gapsMillis)
+        assertEquals("8f14e45fceea167a", result.merged.offsets.keys.single())
+    }
+
+    @Test
+    fun `a new session resets the drop count and opens only with its own id`() {
+        val (session, journal) = newJournal()
+        journal.onSessionStarted(1uL, 0L)
+        journal.onDrop(DropKind.FRAGMENT_TIMEOUT, 1L)
+        journal.onSessionEnded(1uL, 2L)
+        journal.onSessionStarted(2uL, 10L)
+        journal.onDrop(DropKind.FRAGMENT_TIMEOUT, 11L)
+        journal.onSessionEnded(2uL, 12L)
+
+        val parsed = lines(session)
+        assertEquals(
+            listOf("session_start", "fragment_timeout", "ride_end", "session_start", "fragment_timeout", "ride_end"),
+            parsed.map { it.event },
+        )
+        assertEquals(
+            listOf(
+                "0000000000000001",
+                "0000000000000001",
+                "0000000000000001",
+                "0000000000000002",
+                "0000000000000002",
+                "0000000000000002",
+            ),
+            parsed.map { it.session },
+        )
+        val drops = parsed.filter { it.event == "fragment_timeout" }
+        assertEquals(listOf("1", "1"), drops.map { it.metric("count") })
+    }
+}
diff --git a/primary/src/test/kotlin/com/velocompanion/primary/journal/SessionJournalTest.kt b/primary/src/test/kotlin/com/velocompanion/primary/journal/SessionJournalTest.kt
new file mode 100644
index 0000000..e07e3ea
--- /dev/null
+++ b/primary/src/test/kotlin/com/velocompanion/primary/journal/SessionJournalTest.kt
@@ -0,0 +1,148 @@
+package com.velocompanion.primary.journal
+
+import com.velocompanion.primary.platform.MonotonicClock
+import com.velocompanion.primary.platform.WallClock
+import java.io.File
+import java.nio.file.Files
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertFalse
+import kotlin.test.assertNotNull
+import kotlin.test.assertTrue
+
+/**
+ * Ring writer of `docs/journal-format-v1.md` (E01-REQ-90/91/102): three 2 MB
+ * files, generation order, rotation past the third file and a readable ordered
+ * export.
+ */
+class SessionJournalTest {
+
+    private class FixedMono(var now: Long = 0L) : MonotonicClock {
+        override fun nowMillis(): Long = now
+    }
+
+    private class FixedWall(var now: Long = 1_796_894_042_418L) : WallClock {
+        override fun nowEpochMillis(): Long = now
+    }
+
+    private fun tempDir(): File = Files.createTempDirectory("velo-journal-test").toFile()
+
+    @Test
+    fun `ring keeps three files and rotates past the third with ordered export`() {
+        val dir = tempDir()
+        val mono = FixedMono()
+        val journal = SessionJournal(
+            directory = dir,
+            device = JournalDevice.PRIMARY,
+            monoClock = mono,
+            wallClock = FixedWall(),
+            maxFileBytes = 200L,
+            maxFiles = 3,
+        )
+        repeat(40) { index ->
+            mono.now = index * 1_000L
+            journal.record(
+                session = null,
+                event = JournalEvent.LINK_STATE,
+                metrics = listOf(JournalMetric("state", "live")),
+            )
+        }
+
+        val files = journal.files()
+        assertEquals(3, files.size, "the ring keeps exactly three files after rotation")
+        assertTrue(files.all { it.length() <= 200L }, "each file stays within its 2 MB cap")
+        assertEquals(files.map { it.name }, files.map { it.name }.sorted(), "oldest to newest")
+        val generations = files.map { it.name.removePrefix("journal-v1-").removeSuffix(".log").toLong() }
+        assertEquals(generations.sorted(), generations)
+        assertTrue(generations.last() > 3L, "rotation went past the third file")
+
+        val exported = journal.exportText()
+        val parsed = exported.lines().filter { it.isNotBlank() }.map { assertNotNull(JournalFormat.parse(it)) }
+        assertEquals(exported.count { it == '\n' }, parsed.size, "every line is newline-terminated")
+        assertTrue(parsed.zipWithNext().all { (a, b) -> a.mono < b.mono }, "export is ordered oldest to newest")
+        assertEquals(39_000L, parsed.last().mono)
+        assertEquals("primary", parsed.last().device)
+        assertTrue(parsed.all { it.session == null && it.event == "link_state" })
+
+        // A new process (new writer on the same directory) appends to the ring
+        // instead of truncating the newest generation.
+        val mono2 = FixedMono(40_000L)
+        val reopened = SessionJournal(
+            directory = dir,
+            device = JournalDevice.PRIMARY,
+            monoClock = mono2,
+            wallClock = FixedWall(),
+            maxFileBytes = 200L,
+            maxFiles = 3,
+        )
+        reopened.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "closed")))
+        val after = reopened.exportText().lines().filter { it.isNotBlank() }.map { assertNotNull(JournalFormat.parse(it)) }
+        assertEquals(40_000L, after.last().mono)
+        assertTrue(after.zipWithNext().all { (a, b) -> a.mono <= b.mono })
+        assertEquals(3, reopened.files().size)
+    }
+
+    @Test
+    fun `a second writer appends without losing the first lines`() {
+        val dir = tempDir()
+        val mono = FixedMono(100L)
+        val first = SessionJournal(dir, JournalDevice.COMPANION, mono, FixedWall())
+        first.record(0x8f14e45fceea167aUL, JournalEvent.FIRST_FRAME, listOf(JournalMetric("sinceStart", "0")))
+        mono.now = 200L
+        val second = SessionJournal(dir, JournalDevice.COMPANION, mono, FixedWall())
+        second.record(0x8f14e45fceea167aUL, JournalEvent.RIDE_END, listOf(JournalMetric("sinceStart", "100")))
+        val lines = second.exportText().lines().filter { it.isNotBlank() }
+        assertEquals(2, lines.size)
+        assertTrue(lines[0].contains("event=first_frame"))
+        assertTrue(lines[1].contains("event=ride_end"))
+        assertEquals("companion", JournalFormat.parse(lines[0])?.device)
+    }
+
+    @Test
+    fun `the explicit mono of a start mark is kept`() {
+        val dir = tempDir()
+        val journal = SessionJournal(dir, JournalDevice.PRIMARY, FixedMono(999L), FixedWall())
+        journal.record(
+            session = 0uL,
+            event = JournalEvent.SESSION_START,
+            monoMillis = 123L,
+        )
+        val line = assertNotNull(JournalFormat.parse(journal.exportText().trimEnd('\n')))
+        assertEquals(123L, line.mono)
+        assertEquals("0000000000000000", line.session)
+        assertFalse(line.raw.contains("sinceStart"))
+    }
+
+    @Test
+    fun `the export file writer produces the ordered text under cache`() {
+        val dir = tempDir()
+        val cache = File(dir, "cache")
+        val journal = SessionJournal(File(dir, "journal"), JournalDevice.PRIMARY, FixedMono(10L), FixedWall())
+        journal.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle")))
+        val exported = assertNotNull(
+            JournalExport.writeExport(cache, journal, JournalDevice.PRIMARY, FixedWall()),
+        )
+        assertTrue(exported.isFile)
+        assertTrue(exported.parentFile?.name == JournalExport.EXPORT_DIR)
+        assertTrue(exported.name.startsWith("velocompanion-journal-v1-primary-"))
+        assertEquals(journal.exportText(), exported.readText(Charsets.UTF_8))
+    }
+
+    @Test
+    fun `an unusable directory swallows the write`() {
+        val dir = tempDir()
+        val blocked = File(dir, "not-a-directory")
+        blocked.writeText("x")
+        val journal = SessionJournal(blocked, JournalDevice.PRIMARY, FixedMono(1L), FixedWall())
+        journal.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle")))
+        assertEquals("", journal.exportText())
+    }
+
+    @Test
+    fun `file names use the v1 prefix and six digit generation`() {
+        val dir = tempDir()
+        val journal = SessionJournal(dir, JournalDevice.PRIMARY, FixedMono(1L), FixedWall())
+        journal.record(null, JournalEvent.LINK_STATE, listOf(JournalMetric("state", "idle")))
+        assertEquals("journal-v1-000001.log", journal.files().single().name)
+    }
+}
diff --git a/scripts/journal-okr.ps1 b/scripts/journal-okr.ps1
new file mode 100644
index 0000000..043c90a
--- /dev/null
+++ b/scripts/journal-okr.ps1
@@ -0,0 +1,143 @@
+param(
+    [Parameter(Mandatory = $true)][string]$PrimaryFile,
+    [Parameter(Mandatory = $true)][string]$CompanionFile
+)
+
+# Merge two manual journal exports and print the OKR-1 / OKR-4 bands exactly as
+# docs/journal-format-v1.md defines them. This is a local tester tool; it does
+# not upload or alter the exported files.
+
+$ErrorActionPreference = 'Stop'
+$Invariant = [System.Globalization.CultureInfo]::InvariantCulture
+
+function Parse-JournalText {
+    param([string]$Path, [string]$ExpectedDevice)
+    $result = [System.Collections.Generic.List[object]]::new()
+    $malformed = 0
+    $index = 0
+    foreach ($raw in [System.IO.File]::ReadAllLines($Path, [System.Text.Encoding]::UTF8)) {
+        $line = $raw.TrimEnd("`r")
+        if ([string]::IsNullOrWhiteSpace($line)) { continue }
+        $parts = $line.Split('|')
+        if ($parts.Count -lt 5) { $malformed++; continue }
+        $fields = @{}
+        $ok = $true
+        foreach ($part in $parts) {
+            $eq = $part.IndexOf('=')
+            if ($eq -le 0) { $ok = $false; break }
+            $key = $part.Substring(0, $eq)
+            $value = $part.Substring($eq + 1)
+            if ($fields.ContainsKey($key)) { $ok = $false; break }
+            $fields[$key] = $value
+        }
+        if (-not $ok) { $malformed++; continue }
+        if (-not ($fields.ContainsKey('wall') -and $fields.ContainsKey('mono') -and
+                  $fields.ContainsKey('device') -and $fields.ContainsKey('session') -and
+                  $fields.ContainsKey('event'))) { $malformed++; continue }
+        $mono = 0L
+        if (-not [long]::TryParse($fields['mono'], [System.Globalization.NumberStyles]::AllowLeadingSign, $Invariant, [ref]$mono)) {
+            $malformed++; continue
+        }
+        if ($fields['device'] -ne 'primary' -and $fields['device'] -ne 'companion') { $malformed++; continue }
+        if ($ExpectedDevice -and $fields['device'] -ne $ExpectedDevice) { $malformed++; continue }
+        $session = $fields['session']
+        if ($session -ne 'none' -and $session -notmatch '^[0-9a-f]{16}$') { $malformed++; continue }
+        if ([string]::IsNullOrEmpty($fields['event'])) { $malformed++; continue }
+        $metrics = @{}
+        foreach ($key in $fields.Keys) {
+            if ($key -in @('wall', 'mono', 'device', 'session', 'event')) { continue }
+            $metrics[$key] = $fields[$key]
+        }
+        $result.Add([pscustomobject]@{
+            Wall    = $fields['wall']
+            Mono    = $mono
+            Device  = $fields['device']
+            Session = $session
+            Event   = $fields['event']
+            Metrics = $metrics
+            Index   = $index
+        })
+        $index++
+    }
+    return [pscustomobject]@{ Lines = $result; Malformed = $malformed }
+}
+
+$primaryParsed = Parse-JournalText -Path $PrimaryFile -ExpectedDevice 'primary'
+$companionParsed = Parse-JournalText -Path $CompanionFile -ExpectedDevice 'companion'
+$all = @($primaryParsed.Lines) + @($companionParsed.Lines)
+$linkLines = @($all | Where-Object { $_.Session -eq 'none' })
+$rideLines = @($all | Where-Object { $_.Session -ne 'none' })
+$malformed = $primaryParsed.Malformed + $companionParsed.Malformed
+
+# Lowest-rtt time_sync offset per session.
+$offsets = @{}
+foreach ($line in $companionParsed.Lines) {
+    if ($line.Session -eq 'none' -or $line.Event -ne 'time_sync') { continue }
+    if (-not $line.Metrics.ContainsKey('offset') -or -not $line.Metrics.ContainsKey('rtt')) { continue }
+    $offset = 0L
+    $rtt = 0L
+    if (-not [long]::TryParse($line.Metrics['offset'], [System.Globalization.NumberStyles]::AllowLeadingSign, $Invariant, [ref]$offset)) { continue }
+    if (-not [long]::TryParse($line.Metrics['rtt'], [System.Globalization.NumberStyles]::AllowLeadingSign, $Invariant, [ref]$rtt)) { continue }
+    if (-not $offsets.ContainsKey($line.Session) -or $rtt -lt $offsets[$line.Session].Rtt) {
+        $offsets[$line.Session] = [pscustomobject]@{ Offset = $offset; Rtt = $rtt }
+    }
+}
+
+$rideSessions = @(
+    $rideLines |
+        Where-Object { $_.Device -eq 'primary' -and $_.Event -eq 'session_start' } |
+        ForEach-Object { $_.Session } |
+        Sort-Object -Unique
+)
+
+$withoutReconnect = 0
+foreach ($session in $rideSessions) {
+    $hasReconnect = @($rideLines | Where-Object {
+        $_.Session -eq $session -and $_.Device -eq 'primary' -and $_.Event -eq 'reconnect'
+    }).Count -gt 0
+    if (-not $hasReconnect) { $withoutReconnect++ }
+}
+$share = if ($rideSessions.Count -eq 0) { 0.0 } else {
+    [double]$withoutReconnect / [double]$rideSessions.Count * 100.0
+}
+$okr1Pass = ($rideSessions.Count -ge 20) -and ($share -ge 80.0)
+
+$gaps = [System.Collections.Generic.List[long]]::new()
+$missingFirst = [System.Collections.Generic.List[string]]::new()
+$missingOffset = [System.Collections.Generic.List[string]]::new()
+foreach ($session in $rideSessions) {
+    $start = $rideLines | Where-Object {
+        $_.Session -eq $session -and $_.Device -eq 'primary' -and $_.Event -eq 'session_start'
+    } | Select-Object -First 1
+    $first = $rideLines | Where-Object {
+        $_.Session -eq $session -and $_.Device -eq 'companion' -and $_.Event -eq 'first_frame'
+    } | Sort-Object Mono, Index | Select-Object -First 1
+    if ($null -eq $first) { $missingFirst.Add($session); continue }
+    if (-not $offsets.ContainsKey($session)) { $missingOffset.Add($session); continue }
+    $offset = $offsets[$session].Offset
+    $gap = ($first.Mono + $offset) - $start.Mono
+    $gaps.Add([long]$gap)
+}
+$sortedGaps = @($gaps | Sort-Object)
+$p95 = $null
+if ($sortedGaps.Count -gt 0) {
+    $rank = [int][math]::Floor((95 * $sortedGaps.Count + 99) / 100)
+    $p95 = [long]$sortedGaps[$rank - 1]
+}
+$okr4Pass = ($sortedGaps.Count -ge 20) -and ($null -ne $p95) -and ($p95 -le 4000)
+
+Write-Output ("Merged lines: {0} (malformed: {1}, link-level session=none: {2})" -f $all.Count, $malformed, $linkLines.Count)
+Write-Output ("Rides (primary session_start): {0}" -f $rideSessions.Count)
+Write-Output ("OKR-1 rides without manual reconnect: {0}/{1} = {2}% (Passable >= 80% with >= 20 rides): {3}" -f `
+    $withoutReconnect, $rideSessions.Count, $share.ToString('0.0', $Invariant), $(if ($okr1Pass) { 'PASS' } else { 'FAIL' }))
+Write-Output ("OKR-4 measured cold starts: {0} (required >= 20)" -f $sortedGaps.Count)
+Write-Output ("OKR-4 gaps ms (sorted): {0}" -f ($sortedGaps -join ', '))
+if ($null -eq $p95) {
+    Write-Output "OKR-4 p95 (nearest-rank): n/a"
+} else {
+    Write-Output ("OKR-4 p95 (nearest-rank, rank {0} of {1}): {2} ms (Good minimum <= 4000 ms): {3}" -f `
+        [int][math]::Floor((95 * $sortedGaps.Count + 99) / 100), $sortedGaps.Count, $p95, $(if ($okr4Pass) { 'PASS' } else { 'FAIL' }))
+}
+Write-Output ("Offsets chosen (lowest rtt per session): {0}" -f (($offsets.GetEnumerator() | Sort-Object Name | ForEach-Object { "{0}: offset={1} rtt={2}" -f $_.Name, $_.Value.Offset, $_.Value.Rtt }) -join '; '))
+if ($missingFirst.Count -gt 0) { Write-Output ("Missing first_frame for sessions: {0}" -f ($missingFirst -join ', ')) }
+if ($missingOffset.Count -gt 0) { Write-Output ("Missing time_sync offset for sessions: {0}" -f ($missingOffset -join ', ')) }

