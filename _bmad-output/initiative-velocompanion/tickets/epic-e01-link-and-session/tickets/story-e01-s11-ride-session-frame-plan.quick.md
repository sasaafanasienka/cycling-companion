# Quick review lens — e01-s11-ride-session-frame

Standalone prompt for a fresh session (different LLM if possible). The independent
quick lens could not run in the build session because subagents were unavailable at
that delegation depth; this file preserves it for review by the orchestrator.

---

Read the plan below — the plan holding the acceptance criteria and intent — and the files its frontmatter `context:` lists (all inlined below), then the repository agent instructions `AGENTS.md` (inlined below). Then read the unified diff of the change under review (inlined below).

Report unmet requirements, invariants, OKR measurement checks, or legacy acceptance criteria (citing traced IDs when present), broken rules, and bugs. Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list of findings only — no severity, priority, or ranking.

Review by inspection only. Do not modify code, run builds or tests, or invoke quality gates. Do not invoke any skill, and do not spawn subagents of your own — you are the reviewer. Return your findings as text in your final message; do not route them through any findings-reporting tool the host may offer.

=== PLAN: _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s11-ride-session-frame-plan.md ===
---
title: 'Ride session id frame: schema v2.1 with eleven types'
type: feature
ticket: '14'
created: '2026-12-16'
status: built
baseline_revision: 'a7b80581349049101c8de2e34ae733cae0d8cfe1'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
  - protocol/SCHEMA-v2.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-17, E01-REQ-108; INV-2, INV-20, E01-INV-3

**Problem:** The two phones have no shared per-ride `sessionId` because protocol v2 has ten types and `primary` never announces the id; the journal story cannot key its two files without one.

**Approach:** Add the additive `ride_session` frame (`0x22`, version `0x21`, 12 bytes, CONTROL) to schema v2.1 with an eighteenth golden vector and a `hello` range of 2.0..2.1. `primary` generates one random 64-bit id at ride start with an injected `SecureRandom`-backed generator and announces it before the first telemetry and every reconnect duplicate, retrying a refused CONTROL enqueue; `companion` adopts and exposes the id. No journal code or format.

## Boundaries & Constraints

**Always:** INV-2 — every frame carries its schema version; v2.1 receivers read v2.0 and v2.1, v2.0 receivers drop `0x22` as `UnknownType`. INV-20 — the system bond is the only pairing ceremony; no app key, proof or second gate. E01-INV-3 — no per-frame cipher or app-level key in `:protocol`. The ten v2.0 layouts, lengths and semantics stay unchanged; `hello` stays 19 bytes and advertises 2.0..2.1; `ride_session` is primary→companion only, fixed 12 bytes, version `0x21`, payload `[sessionId:u64]` little-endian; `0x30`–`0x32` stay retired. `:protocol` stays free of Android, I/O, clocks, randomness and journal code; builds only through `gradlew.bat`; versions stay in the catalog.

**Never:** no journal (`docs/journal-format-v1.md`, writers, `session=16hex`, `session_start`/`first_frame`, E01-REQ-109 behaviour); no app version bump, new dependency, E02/E01 1.9 work or protocol changes beyond v2.1; do not edit the ticket or planning artifacts outside this plan; never derive the id from the pair record, telemetry, `time_sync`, a clock or a local counter; never push to `main`.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-17 | REGISTRY | `SCHEMA-v2.md` + `FrameType` | exactly 11 types; `ride_session` `0x22`, CONTROL, 12 bytes; schema v2.1; no `0x30`–`0x32` | registry test fails on drift |
| E01-REQ-17 | ENCODE_DECODE | id `0`, `0xFFFF_FFFF_FFFF_FFFF`, golden id | header `0x21`, little-endian payload, vector 18 byte-for-byte, always 12 bytes | malformed length is `Malformed` |
| E01-REQ-17 | COMPAT | v2.0 receiver gets `ride_session`; v2.1 receiver gets v2.0 frames | v2.0 drops as `UnknownType` + `unknown_type`; v2.1 reads both; 17 v2.0 vectors pass | no exception |
| E01-REQ-17 | NEGOTIATION | v2.0/v2.0, v2.0/v2.1, v2.1/v2.1 ranges | effective 2.0, 2.0, 2.1; v2.0 peer receives no `ride_session`; hello still 19 bytes | incompatible state unchanged |
| E01-REQ-108 | RIDE_START | confirmed identity + live link + negotiated hello | random id generated once (injected generator); `ride_session` queued after identity and before first `telemetry` | nothing before identity or `Live` |
| E01-REQ-108 | RECONNECT | mid-ride new `Live` link | same id; `ride_session(current)` before duplicate `telemetry`/`position`; no new `session_start` | no id when v2.0 peer |
| E01-REQ-108 | NEW_RIDE | cold primary; new ride on same link; `start` while active; `end` | new random id on new ride/cold start; active `start` creates nothing; `end` closes; old id not reused | — |
| E01-REQ-108 | REFUSAL | CONTROL enqueue rejected; repeat same value | pending stays and retries on next tick/link; repeated value is a no-op; CONTROL not displaced by STREAM/EVENT | retried, never lost |
| E01-REQ-108 | COMPANION | cold-started companion gets `ride_session`; v2.0 primary sends none | companion adopts and exposes same id; without id streams and displays, invents none | no id derived |
| INV-2, E01-INV-3 | PURITY_SIZES | protocol sources, hello, ten v2.0 lengths | no Android/random/clock/I/O; hello 19 bytes; lengths unchanged; no cipher | purity scanner green |

</frozen-after-approval>

## Code Map

- `protocol/SCHEMA-v2.md` — canonical registry: bump to schema 2.1, 11 rows, `ride_session` section, version/hello wording.
- `protocol/src/main/kotlin/com/velocompanion/protocol/Version.kt` — add `V2_1`; `VersionRange`/`VersionNegotiation` already give effective 2.0 for 2.0..2.1 × 2.0..2.0.
- `protocol/.../FrameType.kt` — add `RIDE_SESSION(0x22, "ride_session", 12, 12, false)`; keep `RETIRED_CODES`.
- `protocol/.../payload/RideSessionPayload.kt` + `ByteIo.kt` — new `sessionId: ULong`, `[u64]` LE; add `putU64`/`getU64`.
- `protocol/.../Frame.kt` — require `RideSessionPayload` carries minor ≥ 1; default version stays `V2_0`.
- `protocol/.../FrameCodec.kt` — decode `RIDE_SESSION` to the new payload; counters/reachability unchanged.
- `protocol/src/test/.../GoldenVectors.kt`, `TestFrames.kt`, `GoldenVectorTest.kt`, `SchemaRegistryTest.kt`, `CodecContractTest.kt` — V18, 18-vector set, 11-type registry, round-trip/LE/compat/negotiation tests; keep V01–V17 literals untouched.
- `primary/.../pairing/PairingCoordinator.kt` — `helloFrame` range 2.0..2.1, `LOCAL_RANGE` 2.0..2.1, store negotiated version from companion `hello`, expose `negotiatedVersion`/`peerSupportsRideSession`, gate `ride_session` by confirmed identity.
- `primary/.../session/RideSessionAnnouncer.kt` — new pure id/announcement state: generate on start, resend on new live, pending on refused enqueue, no-op repeat, clear on end.
- `primary/.../session/RideSessionController.kt` — new pure session driver owning `RideStreamer`: start/new id/announce, reconnect resend+duplicate, retries, end; injected clock/metrics/scope/seq/enqueue/newSessionId.
- `primary/.../app/PrimaryPairingGraph.kt` — construct `SecureRandom`-backed generator, wire controller, require negotiated hello before stream start/duplicate, trigger sync on companion hello and tick, stop/start service, clear id on end/forget, link-loss resets duplicate target.
- `primary/.../ble/FrameQueue.kt` — `RIDE_SESSION` is CONTROL; update canonical class test.
- `companion/.../pairing/PairingClient.kt` — `helloFrame`/`LOCAL_RANGE` 2.0..2.1, expose `negotiatedVersion`.
- `companion/.../ride/CompanionRideFeed.kt` — decode `RideSessionPayload`, expose `adoptedSessionId: StateFlow<ULong?>`, same-value no-op, never invent.
- `companion/.../ble/FrameQueue.kt` — `RIDE_SESSION` is CONTROL; update canonical class test.
- Tests in `primary/src/test/...` and `companion/src/test/...` — announcer/controller loopback, hello negotiation, adoption, queue classification, existing tests updated for 11-type registry and hello range.
- `build-logic/.../ProtocolPurityTask.kt` — no change; purity must stay green as proof no randomness/clock/crypto entered `:protocol`.

## Tasks & Acceptance

**Execution:**
- [x] `protocol/SCHEMA-v2.md` + `Version.kt` + `FrameType.kt` + new `RideSessionPayload.kt`/`ByteIo.kt` + `Frame.kt` + `FrameCodec.kt` — additive v2.1 contract, 12-byte frame, `0x21` version rule — single source of truth.
- [x] Protocol tests: add V18 and update counts/registry assertions; add round-trip for 0/max id, little-endian layout, v2.0-receiver drop, v2.1 cross-version decode, hello range negotiation — prove compatibility matrix without a device.
- [x] `primary/.../RideSessionAnnouncer.kt` + `RideSessionController.kt` + `PrimaryPairingGraph.kt` — generate id once per ride with injected generator, announce before telemetry/duplicate, retry refusal, no id before readiness, new id after end/cold start, keep across reconnect — E01-REQ-108.
- [x] `PairingCoordinator.kt` + companion `PairingClient.kt` — advertise 2.0..2.1; record negotiated version; only 2.1 peer triggers announcement; update hello tests.
- [x] `primary/.../ble/FrameQueue.kt` + `companion/.../ble/FrameQueue.kt` and their canonical class tests — 6 CONTROL + 3 EVENT + 2 STREAM; `ride_session` not displaced.
- [x] `companion/.../ride/CompanionRideFeed.kt` — adopt and expose the id, same-value no-op, v2.0 no-id display path — E01-REQ-108 companion row.
- [x] JVM loopback tests (primary session controller over `loopbackPair`, companion feed adoption) — start order, reconnect, companion cold start, new ride, refusal retry, v2.0 peer.
- [x] Run the full verification through `gradlew.bat`, then commit plan and change, push branch, open PR; no merge.

**Acceptance Criteria:**
- E01-REQ-17: WHEN the protocol contract is read or a `ride_session` is encoded/decoded, the schema shall expose exactly eleven types with `ride_session` type `0x22`, version `0x21`, fixed 12 bytes, CONTROL, and the eighteenth golden vector shall match byte-for-byte.
- E01-REQ-17: WHEN a v2.0 receiver gets `0x22`, it shall drop it as `UnknownType` with the counter; a v2.1 receiver shall decode v2.0 and v2.1 frames; the 17 v2.0 vectors shall remain valid.
- E01-REQ-108: WHEN a ride session starts, `primary` shall generate one random 64-bit id and send `ride_session` after identity/live and before the first telemetry; WHEN the link returns mid-ride it shall resend the same id before the duplicate telemetry/position.
- E01-REQ-108: WHEN a new ride or cold-started primary begins, a new random id shall be generated; an active `ride_control(start)` shall create none; `ride_control(end)` shall close the session; a refused CONTROL enqueue shall stay pending and retry.
- E01-REQ-108: WHEN the companion receives `ride_session`, it shall expose that id for story 1.9; without one it shall stream and display without inventing an id.
- INV-2, INV-20, E01-INV-3: hello shall stay 19 bytes and advertise 2.0..2.1; the ten v2.0 layout/lengths shall stay unchanged; `:protocol` shall stay pure with no cipher or app key.

## Implementation Notes

- 2026-12-16 — headless end-to-end build on `feat/e01-s11-ride-session-frame` from `a7b80581349049101c8de2e34ae733cae0d8cfe1`; the ticket is `hitl: false` and the delegated request authorized the full workflow, so no checkpoint waited for a human.
- 2026-12-16 — protocol: schema v2.1 with `V2_1`, `RIDE_SESSION(0x22, ride_session, 12, 12)`, `RideSessionPayload(sessionId: ULong)` (`[u64]` little-endian via `putU64`/`getU64`), 11-row registry, V18 literal `21220b00efcdab8967452301`, and 18-vector set. V01–V17 literals untouched. `Frame` rejects a `ride_session` below minor 1; the decoder maps that inconsistent wire case to `Malformed` instead of letting the invariant throw.
- 2026-12-16 — primary: `RideSessionAnnouncer` owns id/pending state; `RideSessionController` owns the streamer + id + announcement order (the graph feeds it `SecureRandom` in app code); `PrimaryPairingGraph` now waits for a compatible companion `hello` before starting/duplicating the stream, announces before telemetry and duplicate, and gates ordinary ticks with `isStreamingOn(link)` so they cannot overtake a reconnect announcement. `HelloRateLimiter.reset()` on link reset makes `hello` possible again inside 5 s; ids already issued in the process are redrawn.
- 2026-12-16 — companion: `PairingClient` advertises 2.0..2.1 and exposes the negotiated version; `CompanionRideFeed` adopts `RideSessionPayload` into `adoptedSessionId`, same-value is a no-op, v2.0 leaves it `null` while the ride displays. No journal code or format was added.
- 2026-12-16 — observed verification: `.\gradlew.bat :protocol:test --rerun-tasks` = BUILD SUCCESSFUL with 18 golden vectors, 11-type registry and compatibility tests; `.\gradlew.bat test check lint assembleDebug assembleRelease` = BUILD SUCCESSFUL (204 tasks; includes `checkProtocolPurity`, platform guards, app copy parity, both app unit tests, lint and both APK pairs). `:primary:test` and `:companion:test` included the new announcer/controller/loopback/adoption/queue tests.
- 2026-12-16 — clean checkout: a detached `git worktree` at baseline `a7b8058` with the same changed/untracked source files copied in and `local.properties` copied only for the build ran `.\gradlew.bat test assembleDebug assembleRelease` = BUILD SUCCESSFUL in 22 s (188 tasks; tests restored from the Gradle build cache); four APKs were produced and the worktree was removed after a long-path cleanup. The 17 v2.0 literals and both app builds remained green.
- 2026-12-16 — independent quick review lens was not launched: subagents are unavailable at this delegation depth. A standalone prompt with the plan, `context:` files, AGENTS.md and the full diff inlined was written beside this plan as `story-e01-s11-ride-session-frame-plan.quick.md` for a fresh session; self-review is recorded below.

## Plan Change Log

## Review Triage Log

- 2026-12-16 — self-review (quick lens prompt applied by inspection; no subagent available at this delegation depth):
  - `medium` → patch: `FrameCodec.decode` would have constructed a `ride_session` `Frame` at wire version `0x20`, letting the new `Frame` invariant throw into the GATT callback. Added a codec `Malformed` guard before construction and a regression test (`RideSessionCompatibilityTest`).
  - `medium` → patch: the 5 s `HelloRateLimiter` could suppress the companion `hello` on a reconnect inside 5 s, and the new negotiation gate would then delay the announcement/duplicate until another link. Added `HelloRateLimiter.reset()` on link reset in both pairing state machines plus protocol and app tests.
  - `medium` → patch: regular 1 Hz streamer ticks could overtake `ride_session` on a reconnected link between identity confirmation and the companion `hello`, because the streamer stays active across link loss. Added `RideSessionController.isStreamingOn(link)` and gated `onStreamFrame` on it; a controller test covers the link transition.
  - `low` → patch: a generator repeat could reuse a `sessionId` within the process. Added a bounded redraw guard via `issuedIds` and a unit test.
  - `low` → patch: the same-link retry called `flush()` even when the peer had negotiated v2.0. It now flushes only with 2.1 support; the v2.0 controller test stays green.
  - `maybe-false` → not changed: the primary graph sends through its pre-existing FIFO `Channel` rather than `FrameQueue`; the new `ride_session` is enqueued before telemetry/duplicate by the controller and the queue classification is covered by both apps' `FrameQueueTest`. Wiring the whole outbound path through the priority queue is pre-existing work outside this story — no code patch; re-open if the orchestrator wants that integration in this PR.

## Design Notes

The `sessionId` is generated in the app layer, never in `:protocol`: the primary graph wires a `SecureRandom`-backed `() -> ULong` into the controller, tests inject a sequence. Generation happens on the real streamer start; the controller holds the id across link loss/reconnect, and clears it only on end so a new ride always gets a fresh value. A new live link triggers `requestAnnouncement()` + `flush()` before `duplicateNow()`, and a new session triggers it before `streamer.start()`; a refused enqueue leaves the pending flag set and the next sync tick retries the same frame. The companion feed is the adoption point (`adoptedSessionId`) so story 1.9 can key journal lines without any derivation.

## Verification

**Commands:**
- `.\gradlew.bat :protocol:test --rerun-tasks` — 18 golden vectors, 11-type registry, compat/negotiator tests green.
- `.\gradlew.bat test` — all JVM tests (protocol, primary, companion) green.
- `.\gradlew.bat check` — includes `checkProtocolPurity`, platform guards, app copy parity and tests.
- `.\gradlew.bat lint` — green.
- `.\gradlew.bat assembleDebug` and `.\gradlew.bat assembleRelease` — both app pairs build.
- Clean checkout/worktree at the final commit (local.properties copied only for the build, removed after): `.\gradlew.bat test assembleDebug assembleRelease` — green with 17 v2.0 vectors still valid and no stale generated files.
- Source greps: `protocol/src/main` has no `android.`/random/clock; no `ride_session` journal formatting outside the protocol adoption; `hello` range literals only 2.0..2.1.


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




=== FILE: _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md ===
---
id: ADR-004
title: "A four-byte frame header, a 20-byte telemetry frame, and fragmentation only for bulk frames"
status: accepted
date: 2026-12-09
deciders: [architect]
binds: [E01, E02, E05, E06]
related: [AD-4, AD-5, AD-6]
---

# ADR-004 — A four-byte frame header, a 20-byte telemetry frame, and fragmentation only for bulk frames

## Context

R5: «The protocol shall cap each telemetry frame at 20 bytes». A-4 уточняет: 20 байт — «под MTU по умолчанию», то есть при MTU 23 полезная нагрузка ATT составляет ровно 20 байт. INV-12 требует шифрования до первого кадра. Одновременно кадры уведомлений несут текст, а метаданные трека — три строки, и в 20 байт они не влезают ни при каком дизайне.

Нужен формат, который: (а) укладывает телеметрию в 20 байт всегда, независимо от MTU; (б) не заставляет каждое устройство поднимать MTU, чтобы получить показатели; (в) пропускает большие сообщения без второй схемы.

## Decision

**Заголовок — 4 байта во всех кадрах:** `version:u8`, `type:u8`, `seq:u8`, `flags:u8`. Полезная нагрузка — до конца кадра, little-endian. Флаги: b0 `FRAGMENT_START`, b1 `FRAGMENT_MORE`, b2 `ACK_REQUESTED`, b3 `RESPONSE`, b4 `TRUNCATED` (строковое поле урезано лимитом кадра), b5..b7 зарезервированы.

**Семантика фрагментных битов (исправлено по факту истории 1.2).** Имена битов исторические и вводят в заблуждение: `FRAGMENT_START` означает не «первый фрагмент», а «**этот кадр — фрагмент серии**», и ставится на **каждом** фрагменте. `FRAGMENT_MORE` ставится только там, где дальше есть данные; последний фрагмент несёт `START=1`, `MORE=0`. Причина именно такая: если `START` стоит только на первом фрагменте, последний фрагмент имеет `flags=0` — ровно ту же картину, что и целый кадр того же типа, поэтому получатель не может отличить его от целого кадра и разберёт два байта фрагментного заголовка как полезную нагрузку.

Отсюда правило маршрутизации на приёме, без исключений:

| `START` | `MORE` | Что это | Действие |
|---|---|---|---|
| 0 | 0 | целый кадр | декодировать сразу |
| 1 | 1 | фрагмент, продолжение следует | добавить в сборку `(type, messageId)` |
| 1 | 0 | последний фрагмент | добавить, собрать, декодировать |
| 0 | 1 | невалидная комбинация | отбросить, счётчик `bad_fragment` |

Целый кадр никогда не выставляет `MORE`. Фрагмент никогда не приходит с `START=0`. Серия собирается по `(type, messageId)`, таймаут 400 мс, неполная сборка отбрасывается целиком.

**Классы кадров:**

| Класс | Кадры | Размер | Зависимость от MTU |
|---|---|---|---|
| Фиксированные | `telemetry`, `position` | ровно 20 | нет |
| Малые | `ack` 7, `hello` 19, `ride_control` 5, `time_sync` 12, `media_command` 6, `ride_session` 12 | ≤ 20 | нет |
| Bulk | `notification`, `media_metadata`, `icon` | ≤ 180 | есть: целиком или фрагментами |

**Телеметрия ровно 20 байт:** заголовок 4 + `speed` u16 (0,01 м/с) + `distance` u32 (м) + `elapsed` u32 (с) + `sampledAt` u32 (мс монотонных часов) + `batteryPrimary` u8 + `status` u8. Это все обязательные значения R9/R13 плюс метка времени, без которой OKR-2 не измерить: p95 500 мс требует точности лучше секунды.

**Позиция отдельным кадром, тоже 20 байт:** `lat` i32 + `lon` i32 (1e-7°) + `speed` u16 + `accuracy` u8 (дм) + `flags` u8 + `sampledAt` u32.

**Приоритеты: классификация всех одиннадцати типов (v2.1, ADR-015).** Одна очередь на сторону, три класса. Таблица ниже — **каноническая**: любое изменение класса начинается здесь, а реестр в хребте и `docs/link-queue-v1.md` — производные от неё.

| Класс | Кадры | Правило |
|---|---|---|
| CONTROL (6) | `hello`, `time_sync`, `ack`, `media_command`, `ride_control`, `ride_session` | уходит немедленно, вне троттлинга, FIFO внутри класса; фрагменты одного CONTROL-кадра идут подряд. CONTROL **не вытесняется** кадрами других классов; сверх `controlDepth` (32) вход отказывает значением `EnqueueResult.Rejected`, и кадр остаётся у вызывающего |
| EVENT (3) | `notification`, `icon`, `media_metadata` | следующий слот после CONTROL, не чаще одного **логического** сообщения в 500 мс; серия фрагментов занимает одно место; глубина 5 |
| STREAM (2) | `telemetry`, `position` | коалесцируется «последний побеждает», сбрасывается, если ждёт > 2 с; не задерживает старшие классы и не голодает |

`time_sync` — CONTROL, и это не формальность. Это редкий запрос-ответ (раз в 30 с и на реконнекте), а его задержка напрямую кормит RTT, на котором стоят OKR-2 и OKR-5: смещение часов считается по минимальному RTT из четырёх обменов, и лишние 500 мс троттлинга EVENT попали бы прямо в измеряемую величину. CONTROL не троттлится именно поэтому.

**Проверка идентичности вне троттлинга.** Гейт данных `hello → ack` целиком идёт CONTROL-классом, поэтому EVENT-очередь не может его задержать: до получения `ack(ok)` ни один EVENT или STREAM кадр не отправляется вовсе, и очереди EVENT просто нечего переполнять. Криптографического рукопожатия в схеме нет: аутентичность даёт системный bond (ADR-006), а `hello` только сообщает версию и `deviceId`.

**Что делает продюсер при `Rejected`.** Отказ входа — не потеря, а сигнал «очередь полна, кадр остался у тебя». Дальше поведение зависит от типа, и общего «повторить» нет:

| Кадр | Политика продюсера при `Rejected` |
|---|---|
| `ack` | не копить и не досылать из истории: перегенерировать `ack` после разгрузки очереди по текущему состоянию (подтверждение отражает настоящее, а не прошедшее) |
| `ride_control` | повторять по состоянию связи (после нового `Live` или по следующему событию состояния), а не по таймеру |
| `ride_session` | держать объявление ожидающим и повторять при следующем изменении состояния линка/тике, пока не принято в очередь (ADR-015); повтор с тем же `sessionId` идемпотентен |
| `media_command` | **не повторять вовсе**: лучше потерять нажатие, чем применить его дважды через секунду — двойной play/pause хуже пропуска |
| `hello` | только на новом `Live`; в прежней сессии не досылать |
| `time_sync` | пропустить до следующего планового обмена (30 с) или реконнекта; выборка RTT от пропуска не деградирует |

Полный список политик — здесь; `docs/link-queue-v1.md` описывает механику очереди (что и когда вытесняется, какой результат возвращается) и ссылается на эту таблицу как на источник решений продюсера.

**Фрагментация только для bulk:** при `attPayload = mtu − 3` (при MTU 23 — 20 байт); если кадр больше, он режется на кадры по 20 байт, из которых 6 — служебные: 4 байта общего заголовка и 2 байта фрагментного заголовка `[messageId:u8][fragmentIndex:u8]`. Значит чанк данных = `attPayload − 6` = **14 байт при MTU 23**; `− 2` — неверная арифметика, при которой кадр-фрагмент сам вылезал бы за `attPayload`. Максимум 16 фрагментов (≤ 224 байта payload при MTU 23). Сборка по `(type, messageId)`, таймаут 400 мс, неполная сборка отбрасывается целиком.

**Таблица кадров: payload → кадр целиком → фрагменты.** Потолок 180 байт — это полный кадр, то есть payload ≤ 176; лимит серии — 16 фрагментов, то есть payload ≤ 224 при MTU 23. Считаем все bulk-кадры сразу, чтобы арифметика не пересчитывалась заново в трёх местах:

| Кадр | Payload | Кадр целиком | Фрагментов при MTU 23 (14 байт данных) | Эфир, байт |
|---|---|---|---|---|
| `media_metadata` | 1 `state` + 1 `playerLen` + 48 + 1 `titleLen` + 48 + 1 `artistLen` + 32 = **132** | **136** | 10 | 200 |
| `notification` | 1 `event` + 1 `verdict` + 2 `notifId` + 1 `iconId` + 1 `senderLen` + 20 + 1 `textLen` + 96 = **123** | **127** | 9 | 180 |
| `icon` | 1 `iconId` + 2 `packageDigest` + 1 `format` + 32 = **36** | **40** | 3 | 60 |

Все три укладываются и в 180 байт, и в 16 фрагментов; `media_metadata` — самый длинный (136 байт, 10 фрагментов).

**Лимиты строк `media_metadata` — player ≤ 48, title ≤ 48, artist ≤ 32 байта UTF-8** (это же записано в ADR-008). Максимальный кадр 136 байт, запас до потолка 44 байта — сознательный: layout не должен упираться в 180, иначе любое будущее поле потребует нового типа при нулевом запасе.

**Исторический дефект и его правка (2026-12-10).** Пока код использовал лимиты 64/96/96, полный кадр `media_metadata` давал payload 1 + 1 + 64 + 1 + 96 + 1 + 96 = **260** и **264** байта целиком — выше потолка 180 и 19 фрагментов при лимите 16. Это был дефект реализации, а не альтернативные лимиты. Исправлено: код режет строки до 48/48/32, кадр 136 байт, при обрезке выставляется `TRUNCATED`. Числа 264 и 19 фрагментов остаются в этом ADR как история дефекта, а не как текущее поведение.

**Правило обрезки.** Каждое строковое поле режется **независимо, до своего лимита**, по границе code point UTF-8, на `primary` до кодирования. Общего бюджета на три строки нет: payload 132 = 1 + 1 + 48 + 1 + 48 + 1 + 32 складывается из независимых полей, поэтому «порядок обрезки» (кто первый — `artist`, `title` или `player`) не наблюдаем и не задаётся; формулировка про порядок была бы фикцией. Если хотя бы одно поле урезано, отправитель выставляет бит `b4 TRUNCATED` (`0x10`) в `flags`; `companion` при этом бите дописывает «…» к соответствующей строке. Бит добавлен в зарезервированную зону, поэтому старый получатель его просто игнорирует (ADR-005). Обрезка не превращается в «нет метаданных»: R22 («Неизвестный трек») — это `state` есть, а `title` пуст; R29 («Нет активного плеера») — `state = none`. Обрезанный до 48 байт title остаётся title'ом.

## Alternatives considered

1. **Один кадр «всё в одном»: позиция + метрики.** 4 + 4 + 4 + 2 + 4 + 1 + 1 + 4 = 24 байта минимум, при 20-байтном пределе невозможно без потери `sampledAt` или `distance`. Отвергнуто.
2. **Один тип `telemetry` с TLV-полями внутри.** Гибко, но TLV стоит 2 байта на поле: 6 полей = 12 байт заголовков, и бюджет снова лопается. Отвергнуто.
3. **Опираться на `requestMtu(247)` и делать телеметрию 30–40 байт.** На старых устройствах стенда (A-8) MTU может остаться 23 или подниматься нестабильно, а R5/A-4 этого не разрешают. Отвергнуто.
4. **Per-frame AES-GCM внутри 20 байт.** Тег 16 байт не оставляет места на данные; см. ADR-006.
5. **Фрагментировать всё, включая телеметрию.** Двукратный рост эфира и задержки ради единообразия. Отвергнуто.
6. **JSON/Protobuf вместо бинарной раскладки.** Размер и предсказуемость. Отвергнуто.
7. **`FRAGMENT_START` только на первом фрагменте.** Первоначальная формулировка. Не работает: последний фрагмент несёт `flags=0` и побайтно неотличим от целого кадра того же типа, поэтому приёмник обязан либо угадывать, либо разбирать два байта фрагментного заголовка как данные. Отвергнуто; `START` ставится на каждом фрагменте, `MORE` — на всех, кроме последнего.
8. **Отдельный тип-обёртка `0x7F` для фрагментов.** Тоже устраняет неоднозначность, но добавляет тип и заставляет каждый кадр нести признак «я внутри обёртки». Отвергнуто: текущее правило бесплатно по байтам.
9. **Лимиты `media_metadata` 64/96/96.** Держались в коде до 2026-12-10 и давали payload 260 и кадр 264 байта — 19 фрагментов при лимите 16, то есть нарушение потолка. Отвергнуто и исправлено: приняты 48/48/32 из ADR-008, кадр 136.
10. **Лимиты 32/70/70 «ровно 180».** Альтернатива, которую можно было бы защищать (максимальный кадр заполняет потолок без остатка), но она переопределяет уже опубликованный ADR-008 ради 22 лишних байт title и оставляет нулевой запас на будущее. Отвергнуто в пользу согласия с ADR-008.

## Consequences

- Телеметрия и позиция работают на любом устройстве с MTU 23 без переговоров; это же снимает половину рисков E01 на старых Android.
- Средняя и максимальная скорость не передаются: средняя = `distance / elapsed`, максимум = максимум принятых `speed` (AD-7). Это осознанная агрегация отображения, а не второй источник истины.
- Bulk-кадры требуют честной обработки незавершённой сборки: половина уведомления не показывается никогда.
- 8-битный `seq` переполняется каждые 256 кадров; получатель различает дубли и устаревшие кадры по окну, а не по абсолютному значению.
- Имена фрагментных битов читаются неверно («START = первый»). Это записано здесь явно: `START` — «я фрагмент», `MORE` — «дальше есть данные». Код, который ставит `START` только на первом фрагменте, ломает разбор последнего.
- `media_metadata` — самый длинный bulk-кадр (136 байт, 10 фрагментов при MTU 23), но потолок 180 не заполняет: запас 44 байта оставлен, чтобы layout не был «впритык» и будущее поле не требовало нового типа из-за нулевого остатка.

## Verification

- `:protocol:test`: длина каждого фиксированного кадра равна объявленной; `telemetry` и `position` — ровно 20 байт; golden-векторы совпадают побайтно.
- Round-trip: `encode(decode(x)) == x` для всех типов; обрезка строк не рвёт UTF-8 (тест на кириллице и эмодзи на границе).
- Таблица размеров: `media_metadata` с 48/48/32 = 136 байт, `notification` = 127, `icon` = 40; каждая цифра совпадает с таблицей выше.
- Граница потолка: вручную собранный кадр на 181 байт отвергается с `oversize`. Текущее поведение проверено на собранном jar: `media_metadata` с 200-байтными полями даёт 136 байт и `TRUNCATED`, короткие строки — 26 байт без флага; исторические 264 байта не воспроизводятся, потому что код режет до 48/48/32.
- Обрезка: title ровно 48 байт проходит без флага, 49 байт (кириллица) режется по границе code point и выставляет `b4 TRUNCATED` (`0x10`); `companion` показывает «…»; пустой title при `state != none` даёт «Неизвестный трек» (R22), `state = none` — «Нет активного плеера» (R29). Порядок обрезки полей не проверяется: его нет, поля независимы.
- Флаги: целый кадр (`START=0`,`MORE=0`) декодируется сразу; серия `(1,1) (1,1) (1,0)` собирается и декодируется; комбинация `(0,1)` даёт `bad_fragment` и отбрасывается; потеря среднего фрагмента отбрасывает всю серию.
- Loopback-транспорт с MTU 23: bulk-кадр 136 байт собирается из 10 фрагментов по 14 байт; при потере одного фрагмента кадр отбрасывается целиком.
- Приоритеты: тест покрытия — каждый из одиннадцати типов реестра попадает ровно в один класс (6 + 3 + 2); `time_sync` уходит на первом же опросе очереди, не дожидаясь слота EVENT; проверка идентичности `hello → ack` проходит при непустой EVENT-очереди без задержки; `ride_session` — CONTROL, 12 байт, и на новом `Live` уходит раньше дубля `telemetry`/`position` (ADR-015).
- Граница CONTROL: 33-й кадр при заполненных 32 отвергается `EnqueueResult.Rejected`, стоящие кадры не тронуты; `ack` после отказа перегенерируется по текущему состоянию, а не досылается из истории; повторный `media_command` после отказа не отправляется.
- Журнал сессии на стенде: `telemetry` приходит не реже 1 раза в секунду при 30-минутной поездке (R4).


=== FILE: _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md ===
---
id: ADR-005
title: "The schema version rides in every frame; compatibility is append-only within a major"
status: accepted
date: 2026-12-09
deciders: [architect]
binds: [E01, all]
related: [AD-5, AD-4, AD-6]
---

# ADR-005 — The schema version rides in every frame; compatibility is append-only within a major

## Context

INV-2: кадр без версии схемы из `:protocol` отбрасывается. Приложения обновляются независимо: пользователь может поставить новое `primary` и старое `companion` (или наоборот), и это не должно ни ломать поездку, ни показывать мусор. Одновременно окно обновлений в проекте без стор-публикации большое: вероятнее всего, на стенде будут разные сборки.

Нужно решить три вопроса: где живёт версия, что означает «совместимо», и что делает получатель с незнакомым.

## Decision

**Версия — в каждом кадре, нулевой байт:** старший ниббл major, младший minor. **v2.0 = `0x20`; v2.1 = `0x21`.** V1 (`0x1x`) не поддерживается: 2026-12-14 из схемы удалены три кадра сопряжения, и это ломающее изменение — старые сборки обязаны получить явное «версии несовместимы», а не разобрать новые байты как старые. Пользователей v1 не было, поэтому мёртвый код совместимости не пишется. **v2.1 (2026-12-16, ADR-015)** — аддитивное изменение в пределах major 2: добавлен одиннадцатый тип `ride_session` (`0x22`, 12 байт), несущий `sessionId` поездки; раскладки десяти типов v2.0 не изменились. Новые сборки объявляют в `hello` диапазон `2.0..2.1` (не `2.1..2.1`), иначе пересечение с `2.0..2.0` у сборок 0.4.x не находится и они показывают «версии несовместимы». Кадры v2.0 остаются валидными и читаются сборкой v2.1; получатель v2.0 отбрасывает `ride_session` как неизвестный тип.

**Правила эволюции схемы:**

| Изменение | Разрешено в пределах major 2 | Как читается старым получателем |
|---|---|---|
| Новый тип кадра | да, с повышением minor (v2.1: `ride_session` `0x22`) | отбрасывается как неизвестный |
| Новый бит в `flags` или в `status` | да | игнорируется |
| Новое значение существующего перечислимого поля (`event`, `status`, `command`) | да | трактуется как безопасный дефолт (`event` → `posted`, неизвестный `status` → общий отказ), счётчик `unknown_event` |
| Новое поле в bulk-кадре (в конец) | да, с повышением minor | не читается, длина не ломается |
| Изменение масштаба или смысла существующего поля | нет | — |
| Переиспользование байта/смещения | нет | — |
| Изменение длины фиксированного кадра | нет | — |

Всё, что не влезает в эти правила, — новый major и параллельная поддержка двух версий.

**Правило, из которого выросло `event = call`.** Новый смысл — это новый тип или новое значение существующего перечислимого поля, но не выросший старый кадр. `hello` объявлен ровно в 19 байт и не меняется никогда; `event = call (5)` появился как новое значение уже существующего байта, без изменения длины и раскладки. Так же обязан поступать любой следующий эпик: хотите новое поле в фиксированном кадре — заводите тип.

**Удаление типа — ломающее изменение.** 2026-12-14 из реестра ушли `pair_request` (`0x30`), `pair_reply` (`0x31`) и `pair_proof` (`0x32`) вместе с PIN-церемонией (OQ-14, INV-20, ADR-006). Удаление нельзя сделать аддитивно, поэтому major поднят до 2; номер типа после удаления не переиспользуется.

**Реестр как часть правила.** Схема v2.0 содержала десять типов; **v2.1 содержит одиннадцать** — к десяти v2.0 добавлен `ride_session` (`0x22`, primary → companion, ровно 12 байт: `[sessionId:u64]`). Реестр — единственный источник их номеров: `telemetry` `0x01`, `position` `0x02`, `ack` `0x03`, `hello` `0x04`, `time_sync` `0x05`, `notification` `0x10`, `icon` `0x11`, `media_metadata` `0x12`, `media_command` `0x20`, `ride_control` `0x21`, `ride_session` `0x22`. Номер типа выдаётся один раз и не переиспользуется даже после удаления типа — `0x30..0x32` остаются занятыми историей (ADR-015).

**Обязательный тип и неизвестный тип — разные случаи.** «Неизвестный тип отбрасывается» — правило совместимости: старый получатель не падает на новом кадре. Но если тип обязателен для сессии (`hello`), его отсутствие у пира — не тихий простой, а состояние несовместимости: `primary` не открывает поток без `hello` и совпавшей идентичности, `companion` показывает «пара не подтверждена» (INV-5).

**Определённые биты `flags` (v2.0):** b0 `FRAGMENT_START` (кадр — фрагмент серии, ставится на каждом фрагменте), b1 `FRAGMENT_MORE` (дальше есть данные), b2 `ACK_REQUESTED`, b3 `RESPONSE`, b4 `TRUNCATED` (строковое поле урезано лимитом кадра). b5..b7 зарезервированы: читать как 0, писать 0. Занять зарезервированный бит под новое значение — разрешённое изменение в пределах major, и именно так появился `TRUNCATED`, не потребовав нового типа.

**Поведение получателя:**

| Вход | Действие |
|---|---|
| Известный тип, major совпадает | обработать; незнакомые биты игнорировать |
| Неизвестный тип | отбросить, счётчик `unknown_type`, в журнал только значение типа |
| Неизвестный major | отбросить; не чаще одного раза в 5 с отправить `hello` с диапазоном `protoMin..protoMax` |
| Диапазоны не пересекаются | `companion` показывает «версии несовместимы» и оставляет экран поездки доступным (INV-5, INV-9); `primary` продолжает попытки `hello` при следующем подключении |
| Первый байт вне диапазона `0x2x` | отбросить всегда (INV-2); счётчик `bad_version` |
| Длина больше объявленного максимума типа | отбросить, счётчик `oversize` |

`FrameCodec.decode` возвращает `sealed class DecodeResult` (`Decoded`, `UnknownType`, `UnsupportedVersion`, `Malformed`, `Oversize`) и не бросает исключений: GATT-callback не место для `try/catch` вокруг парсера.

**Согласование:** `hello` несёт `protoMin`, `protoMax`, роль, битовую маску возможностей, 8-байтный `deviceId` и версию приложения. Эффективная версия — `min(свойMax, чужойMax)` в пределах общего major; сборки v2.1 несут диапазон `2.0..2.1`, чтобы говорить с v2.0-пирами на эффективной версии 2.0. Возможности (например, «умею bulk без фрагментации») — биты в `caps`, а не отдельные кадры. `ride_session` отправляется только пиру, чей диапазон включает 2.1 (ADR-015).

## Alternatives considered

1. **Версия только в `hello`, дальше «договорились».** Один потерянный `hello` после реконнекта — и весь поток неверно интерпретирован; плюс INV-2 требует версию в кадре. Отвергнуто.
2. **Версия только в GATT-сервисе (UUID/дескриптор).** Не видна на уровне кадра, не помогает при логировании и при приёме кадра из теста/из журнала. Отвергнуто.
3. **Строгий отказ при любом расхождении minor.** Ломает независимые обновления и ничего не защищает: append-only правила уже безопасны. Отвергнуто.
4. **Полужирная схема TLV с версией на поле.** Дороже по байтам (AD-4) и сложнее в тестах. Отвергнуто.
5. **Отдельный канал «версия протокола» с пересогласованием на каждую сессию.** Дублирует `hello` и добавляет состояние. Отвергнуто.

## Consequences

- Обе стороны обязаны уметь жить с частично незнакомым кадром — это дешевле, чем синхронизировать релизы.
- Журнал получает счётчики `unknown_type`, `unknown_event`, `bad_version`, `oversize`, `fragment_timeout`, `bad_fragment`: без телеметрии это единственный способ увидеть проблему совместимости на стенде.
- Добавление поля в bulk-кадр требует повышения minor и записи в `protocol/SCHEMA-v1.md`; ревью обязано это проверить.
- `pair_request`/`pair_reply`/`pair_proof` удалены вместе с PIN-церемонией: реестр v2.0 — десять типов, `0x30..0x32` заняты историей и не переиспользуются; v2.1 добавляет одиннадцатый тип `ride_session` `0x22`, golden-векторов становится 18.
- Смена major означает, что `:protocol` не содержит ветки «если v1»: `Version` знает только major 2, а любой кадр `0x1x` даёт `UnsupportedVersion` и состояние «версии несовместимы». V2.1 не требует ветки «если v2.0»: получатель проверяет major, а неизвестный тип отбрасывает.

## Verification

- `:protocol:test`: кадр с первым байтом `0x00`, `0x10` (v1) и `0xFF` → `UnsupportedVersion`/`bad_version`, бизнес-логика не вызывается.
- Тест «старый получатель»: декодер v2.1 читает кадр с выставленным зарезервированным битом и неизвестным типом без исключения; `ride_session` (`0x22`, `0x21`) отбрасывается декодером, знающим только десять типов v2.0, как `UnknownType`.
- Тест совместимости v2.0/v2.1: `hello` сборки v2.1 несёт `2.0..2.1` и пересекается с `2.0..2.0` (эффективная 2.0); `ride_session` уходит только при эффективной 2.1; 17 golden-векторов v2.0 и 18-й вектор `ride_session` (v2.1) декодируются читателем major 2.
- Тест «`hello` заморожен»: длина `hello` равна 19 байтам; попытка добавить поле ломает вектор, а не тихо меняет схему.
- Тест «обязательный тип»: без `hello` поток не открывается, состояние «пара не подтверждена» появляется по таймауту.
- Интеграционный тест на стенде: обе сборки — v2, поток идёт; сборка v1 с v2 даёт явное «версии несовместимы» на обеих сторонах и не блокирует экран поездки.
- Тест «несовместимые major»: обе стороны показывают явное состояние, поездка не блокируется.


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


=== FILE: protocol/SCHEMA-v2.md ===
# Protocol schema v2 — BLE frame registry

**Schema version:** major 2, minor 1 (`version` = `0x21` for `ride_session`; the ten v2.0 frames keep `0x20`). v2.1 is additive inside major 2: the eleventh type `ride_session` (`0x22`, 12 bytes) was added, and the ten v2.0 layouts, lengths and semantics did not change (ADR-005, ADR-015). V1 (`0x1x`) is not supported: on 2026-12-14 the pairing frames `pair_request`/`pair_reply`/`pair_proof` were removed, which is a breaking change. Removing a type is not additive, so the major was raised instead of the minor (ADR-005).

**Authentication:** the Android system bond (LE Secure Connections); the frame characteristics are declared `*_ENCRYPTED_MITM`. There is no in-app key, no PIN, no pairing window and no `pair_proof` (ADR-006, OQ-14, INV-20).

**Order:** `primary` is the GATT server, `companion` is the GATT client. Before bonding, a `CCCD` subscription and a write to the frame characteristics are refused by the OS; after the bond `companion` subscribes and sends `hello`. Peer identity is checked by the address from the link and by `hello.deviceId`; a mismatch gives `ack(5 peer-identity-mismatch)`.

## Header (4 bytes, every frame)

| Offset | Field | Type | Meaning |
|---|---|---|---|
| 0 | `version` | u8 | high nibble major, low nibble minor; v2.0 = `0x20`, v2.1 = `0x21` (`ride_session` carries `0x21`; the ten v2.0 frames stay `0x20`) |
| 1 | `type` | u8 | frame type from the registry |
| 2 | `seq` | u8 | sender counter, +1 per frame, wraps |
| 3 | `flags` | u8 | b0 `FRAGMENT_START` (frame is a fragment of a series), b1 `FRAGMENT_MORE` (more data follows), b2 `ACK_REQUESTED`, b3 `RESPONSE`, b4 `TRUNCATED` (a string field was cut at its cap), b5..b7 reserved (read as 0, write 0) |

Multi-byte fields are little-endian. Strings are UTF-8, cut on a code point boundary; lengths are byte counts.

## Registry (11 types)

| Type | Name | Direction | Size | Frequency |
|---|---|---|---|---|
| `0x01` | `telemetry` | primary → companion | exactly 20 | 1 Hz (R4) |
| `0x02` | `position` | primary → companion | exactly 20 | 1 Hz |
| `0x03` | `ack` | both | 7 | per command |
| `0x04` | `hello` | both | 19 | connect, version change |
| `0x05` | `time_sync` | companion → primary → companion | 12 | 30 s and on reconnect |
| `0x10` | `notification` | primary → companion | bulk ≤ 180 | per event |
| `0x11` | `icon` | primary → companion | 40 | once per package |
| `0x12` | `media_metadata` | primary → companion | bulk ≤ 180 | on change |
| `0x20` | `media_command` | companion → primary | 6 | per tap |
| `0x21` | `ride_control` | both | 5 | per action |
| `0x22` | `ride_session` | primary → companion | exactly 12 | start of a ride and every new Live (v2.1, ADR-015) |

The ten v2.0 types keep their version byte `0x20`; `ride_session` is the only v2.1 frame and carries `0x21`. Type bytes `0x30..0x32` are retired with v1 and are never reused. There is no pairing frame: pairing is the Android system bond and happens outside `:protocol`.

## Payloads

### `telemetry` (0x01) — 20 bytes

| Offset | Field | Type | Scale |
|---|---|---|---|
| 4–5 | `speed` | u16 | 0.01 m/s |
| 6–9 | `distance` | u32 | meters |
| 10–13 | `elapsed` | u32 | seconds of moving time |
| 14–17 | `sampledAt` | u32 | ms of the primary monotonic clock |
| 18 | `batteryPrimary` | u8 | percent, 255 = unknown |
| 19 | `status` | u8 | b0–b1 `gpsFix` (0 none, 1 2D, 2 3D), b2 `gpsStale`, b3 `rideRunning`, b4–b7 reserved |

Payload is 16 bytes. Average and maximum speed are not carried: average is `distance / elapsed`, maximum is the maximum received `speed`.

### `position` (0x02) — 20 bytes

| Offset | Field | Type | Scale |
|---|---|---|---|
| 4–7 | `lat` | i32 | 1e-7 degrees |
| 8–11 | `lon` | i32 | 1e-7 degrees |
| 12–13 | `speed` | u16 | 0.01 m/s |
| 14 | `accuracy` | u8 | decimeters |
| 15 | `flags` | u8 | b0–b1 `fixQuality` (0 none, 1 2D, 2 3D), b2 `ownFix`, b3 `gapBefore` |
| 16–19 | `sampledAt` | u32 | ms |

Payload is 16 bytes. Altitude and heading are not carried in v2; adding them is a new type, not a grown `position`.

### `ack` (0x03) — 7 bytes

Payload (3 bytes): `[ackedSeq:u8][status:u8][detail:u8]`.

| `status` | Meaning |
|---|---|
| 0 | ok |
| 1 | unknown-command |
| 2 | not-ready |
| 3 | rejected-by-state |
| 4 | version-mismatch |
| 5 | peer-identity-mismatch: the BLE address or `hello.deviceId` does not match the pair record; the stream stays closed and the record is not touched |

Unknown `status` reads as a generic refusal by the caller. No counter is defined for it: a status is not an event, and `DecodeCounters` counts frames, not ack values.

### `hello` (0x04) — 19 bytes

Payload (15 bytes): `[protoMin:u8][protoMax:u8][role:u8][caps:u16][deviceId:8][appVersion:u16]`; `role` 1 primary, 2 companion. Shape is frozen: a new field means a new type. `hello` carries identity (`deviceId`) and version range only; there is no proof in it or beside it.

### `time_sync` (0x05) — 12 bytes

Payload (8 bytes): `[t0:u32][t1:u32]`; companion sends `t0` = its clock, primary replies with `t0` and `t1` = its clock. Clock offset is taken from the exchange with the smallest RTT out of four.

### `notification` (0x10) — bulk ≤ 180 bytes

Payload: `[event:u8][verdict:u8][notifId:u16][iconId:u8][senderLen:u8][sender…][textLen:u8][text…]`; `event` 1 posted, 2 updated, 3 removed, 4 missed_call, 5 call (unknown value reads as `posted`, counted as `unknown_event`); `verdict` is the filter that let it through and the only source of the read-only filter line. Limits: `sender` ≤ 20 bytes, `text` ≤ 96 bytes UTF-8; maximal payload 123, maximal frame 127.

### `icon` (0x11) — 40 bytes

Payload (36 bytes): `[iconId:u8][packageDigest:u16][format:u8][32 × 16×16 1bpp]`; `format` 1. Sent once per package.

### `media_metadata` (0x12) — bulk ≤ 180 bytes

Payload: `[state:u8][playerLen:u8][player…][titleLen:u8][title…][artistLen:u8][artist…]`; `state` 1 playing, 2 paused, 3 none; limits `player` ≤ 48, `title` ≤ 48, `artist` ≤ 32 bytes UTF-8; maximal payload 132, maximal frame 136.

### `media_command` (0x20) — 6 bytes

Payload (2 bytes): `[command:u8][commandId:u8]`; `command` 1 play, 2 pause, 3 next, 4 previous.

### `ride_control` (0x21) — 5 bytes

Payload (1 byte): `[action:u8]`; 1 start, 2 pause, 3 resume, 4 end. Direction is both: `companion` sends 1–4 from the ride screen, `primary` sends 4 from the foreground-service action "End ride".

### `ride_session` (0x22) — 12 bytes

Payload (8 bytes): `[sessionId:u64]`, little-endian. Version byte is `0x21`. Direction is `primary → companion` only; the queue class is CONTROL and the frame needs no `ack`. `sessionId` is a random unsigned 64-bit value generated once by `primary` at ride-session start (`SecureRandom` in app code, never in `:protocol`); it is not derived from the pair record, telemetry, `time_sync`, a clock or a local counter, and it is not a security token (authentication stays the system bond). It is sent after identity is confirmed and the link is `Live`, before the first `telemetry` of a ride and before the reconnect duplicate `telemetry`/`position` on every new live link. A repeat with the same value is a no-op; a refused CONTROL enqueue stays pending at the producer and is retried. A v2.0 receiver drops `0x22` as an unknown type with `unknown_type`; a v2.1 primary sends it only when the negotiated range includes 2.1. `hello` advertises `2.0..2.1` so v2.0 peers negotiate effective 2.0 and receive no `ride_session`.

## Sizes and fragmentation

Bulk frames and their maximums: `media_metadata` payload 132 / frame 136 / 10 fragments at MTU 23; `notification` payload 123 / frame 127 / 9 fragments; `icon` payload 36 / frame 40 / 3 fragments. No frame exceeds 180 bytes.

Fragmentation: at `attPayload = mtu − 3` (20 at MTU 23), a bulk frame larger than `attPayload` is cut into frames of at most `attPayload` bytes. Six of those bytes are overhead: the 4-byte common header and the 2-byte fragment header `[messageId:u8][fragmentIndex:u8]`; the data chunk is therefore `attPayload − 6` = 14 bytes at MTU 23. `FRAGMENT_START` is set on **every** fragment; `FRAGMENT_MORE` only where more data follows. Reassembly is keyed by `(type, messageId)` with a 400 ms timeout; an incomplete series is dropped whole. At most 16 fragments.

Fragment routing on receive: `(START=0, MORE=0)` is a whole frame, decode it; `(1,1)` add and wait; `(1,0)` add, assemble, decode; `(0,1)` is invalid — drop it and count `bad_fragment`.

## Versions and unknown frames

- `version` is in every frame; a frame whose first byte is not `0x2x` is dropped as `bad_version`/`UnsupportedVersion`.
- Within major 2, new types, new values of enumerable fields and new `flags` bits are additive. v2.1 is such an addition: it adds `ride_session` (`0x22`) and leaves the ten v2.0 frames at `0x20`. A new `event` value reads as `posted`; whether the reader journals that is app-side, the codec defines no counter for it.
- A v2.0 receiver accepts major 2 and drops `ride_session` as an unknown type (`unknown_type`); a v2.1 receiver decodes both v2.0 (`0x20`) and v2.1 (`0x21`) frames. New builds advertise `2.0..2.1` in `hello`; with a v2.0 peer (`2.0..2.0`) the effective version is 2.0 and no `ride_session` is sent.
- An unknown type is dropped and counted as `unknown_type`; an unknown major triggers at most one `hello` per peer per 5 s (the limiter) and then the explicit "versions incompatible" state.
- A removed type is a breaking change: bump the major, keep the type byte retired.

## Drop counters

Every drop is a value, not an exception, and moves exactly one counter of `DecodeCounters`: `unknown_type`, `bad_version`, `oversize`, `malformed`, `fragment_timeout`, `bad_fragment`. A frame never reaches business logic without a recognised version.


=== UNIFIED DIFF ===
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/ble/FrameQueue.kt b/companion/src/main/kotlin/com/velocompanion/companion/ble/FrameQueue.kt
index 9a91e55..85d5ba1 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/ble/FrameQueue.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/ble/FrameQueue.kt
@@ -9,8 +9,8 @@ import com.velocompanion.protocol.payload.FragmentPayload
  *
  * Классы и состав кадров заданы хребтом и не расширяются: четвёртый класс
  * потребовал бы нового ADR, потому что меняет правила эфира. Каноническая
- * таблица классификации всех десяти типов схемы v2 — в ADR-004, раздел
- * «Приоритеты» (5 CONTROL + 3 EVENT + 2 STREAM); здесь только сами классы.
+ * таблица классификации всех одиннадцати типов схемы v2.1 — в ADR-004, раздел
+ * «Приоритеты» (6 CONTROL + 3 EVENT + 2 STREAM); здесь только сами классы.
  */
 enum class FramePriority {
 
@@ -32,6 +32,7 @@ val FrameType.priority: FramePriority
         FrameType.ACK,
         FrameType.MEDIA_COMMAND,
         FrameType.RIDE_CONTROL,
+        FrameType.RIDE_SESSION,
         -> FramePriority.CONTROL
 
         FrameType.NOTIFICATION,
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingClient.kt b/companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingClient.kt
index 0d1513e..d1b189f 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingClient.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingClient.kt
@@ -101,6 +101,9 @@ class PairingClient(
     /** `true` while the frame subscription is in place: only then can data flow. */
     private var linkLive: Boolean = false
 
+    /** Effective schema version negotiated from the primary's `hello`, or `null` before it. */
+    private var peerNegotiated: Version? = null
+
     /** `true` once the OS accepted the frame `CCCD`: data frames can travel. */
     private var subscribed: Boolean = false
 
@@ -137,6 +140,16 @@ class PairingClient(
     /** `true` once the OS accepted the frame `CCCD`. */
     val isSubscribed: Boolean get() = subscribed
 
+    /**
+     * Effective schema version negotiated with the primary's `hello` (ADR-005,
+     * ADR-015); `null` until a compatible primary `hello` arrived on this link.
+     */
+    val negotiatedVersion: Version? get() = peerNegotiated
+
+    /** `true` when the negotiated range includes 2.1, so `ride_session` may arrive. */
+    val peerSupportsRideSession: Boolean
+        get() = peerNegotiated?.let { it.major == Version.CURRENT_MAJOR && it.minor >= 1 } == true
+
     /** Offset adopted from the lowest-RTT `time_sync` exchange, or `null` before four. */
     val adoptedOffsetMillis: Long? get() = timeSync.adoptedOffsetMillis
 
@@ -349,12 +362,17 @@ class PairingClient(
         _state.value = CompanionPairingState.VersionMismatch
     }
 
-    /** `hello` of `companion`: role, schema version and `deviceId` (ADR-005). */
+    /**
+     * `hello` of `companion`: role, schema range and `deviceId` (ADR-005).
+     *
+     * New builds advertise `2.0..2.1`, never `2.1..2.1`, so a v2.0 primary
+     * still finds a common major and negotiates effective 2.0 (ADR-015).
+     */
     fun helloFrame(): Frame = Frame(
         seq = seq.next(),
         payload = HelloPayload(
             protoMin = Version.V2_0,
-            protoMax = Version.V2_0,
+            protoMax = Version.V2_1,
             role = Role.COMPANION,
             caps = CAPABILITIES,
             deviceId = localDeviceId.copyOf(),
@@ -471,7 +489,7 @@ class PairingClient(
      * passed. Control frames pass, or the exchange could never finish.
      */
     fun allowsOutbound(frame: Frame): Boolean =
-        !frame.type.carriesData() || identityConfirmed
+        !frame.type.requiresConfirmedIdentity() || identityConfirmed
 
     /**
      * The link dropped: the answers we were waiting for are gone (story 5 reconnects).
@@ -523,6 +541,8 @@ class PairingClient(
         subscribed = false
         subscriptionFailure = null
         helloSentForLink = false
+        peerNegotiated = null
+        hellos.reset()
         lastVerdict = null
     }
 
@@ -613,10 +633,13 @@ class PairingClient(
     private fun onPeerHello(frame: Frame, payload: HelloPayload): List<Frame> {
         if (payload.role != Role.PRIMARY) return emptyList()
         if (peer == null) return emptyList()
-        if (!speaksOurSchema(payload)) {
+        val negotiated = negotiate(payload)
+        if (negotiated == null) {
+            peerNegotiated = null
             if (!identityConfirmed) _state.value = CompanionPairingState.VersionMismatch
             return listOf(ack(frame, AckStatus.VERSION_MISMATCH))
         }
+        peerNegotiated = negotiated
         return listOf(ack(frame, identityAckStatus()))
     }
 
@@ -628,12 +651,12 @@ class PairingClient(
         IdentityVerdict.Pending, null -> AckStatus.NOT_READY
     }
 
-    /** Is the primary's `hello` range inside schema major 2 (ADR-005)? */
-    private fun speaksOurSchema(payload: HelloPayload): Boolean {
-        if (payload.protoMin.major != payload.protoMax.major) return false
-        if (payload.protoMin.minor > payload.protoMax.minor) return false
+    /** The effective version with the primary's range, or `null` if incompatible (ADR-005). */
+    private fun negotiate(payload: HelloPayload): Version? {
+        if (payload.protoMin.major != payload.protoMax.major) return null
+        if (payload.protoMin.minor > payload.protoMax.minor) return null
         val remote = VersionRange(payload.protoMin, payload.protoMax)
-        return VersionNegotiation.negotiate(LOCAL_RANGE, remote) is NegotiationResult.Compatible
+        return (VersionNegotiation.negotiate(LOCAL_RANGE, remote) as? NegotiationResult.Compatible)?.effective
     }
 
     private fun ack(hello: Frame, status: Int): Frame = Frame(
@@ -648,8 +671,8 @@ class PairingClient(
         /** Application version for `hello`; catalog versions do not belong here. */
         const val APP_VERSION: Int = 1
 
-        /** The only schema this build speaks: major 2, minor 0. */
-        val LOCAL_RANGE: VersionRange = VersionRange(Version.V2_0, Version.V2_0)
+        /** Schema this build speaks: major 2, minors 0..1 (ADR-015). */
+        val LOCAL_RANGE: VersionRange = VersionRange(Version.V2_0, Version.V2_1)
     }
 }
 
@@ -659,12 +682,13 @@ class PairingClient(
  * The list is the one ADR-006 gives: `telemetry`, `position`, `notification`,
  * `icon`, `media_metadata`. Everything else is control and must pass.
  */
-private fun FrameType.carriesData(): Boolean = when (this) {
+private fun FrameType.requiresConfirmedIdentity(): Boolean = when (this) {
     FrameType.TELEMETRY,
     FrameType.POSITION,
     FrameType.NOTIFICATION,
     FrameType.ICON,
     FrameType.MEDIA_METADATA,
+    FrameType.RIDE_SESSION,
     -> true
 
     FrameType.ACK,
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt b/companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt
index d09d4c7..2256b1a 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/ride/CompanionRideFeed.kt
@@ -4,6 +4,7 @@ import com.velocompanion.protocol.Frame
 import com.velocompanion.protocol.payload.PositionPayload
 import com.velocompanion.protocol.payload.RideAction
 import com.velocompanion.protocol.payload.RideControlPayload
+import com.velocompanion.protocol.payload.RideSessionPayload
 import com.velocompanion.protocol.payload.TelemetryPayload
 import kotlinx.coroutines.flow.Flow
 import kotlinx.coroutines.flow.MutableSharedFlow
@@ -53,6 +54,19 @@ class CompanionRideFeed : RideFrameSource {
     /** Наблюдаемое состояние сессии: `Ended` выставляется по `ride_control(end)`. */
     val sessionState: StateFlow<CompanionSessionState> = _sessionState.asStateFlow()
 
+    private val _adoptedSessionId = MutableStateFlow<ULong?>(null)
+
+    /**
+     * The 64-bit `sessionId` adopted from the primary's `ride_session` frame
+     * (E01-REQ-108, ADR-015), or `null` while none has arrived.
+     *
+     * This is the companion's adoption point for story 1.9: the journal uses
+     * this value and never derives one from telemetry, clocks or the pair
+     * record. The feed never invents a value: a v2.0 primary sends no frame, so
+     * the stream and screen keep working with `null` here.
+     */
+    val adoptedSessionId: StateFlow<ULong?> = _adoptedSessionId.asStateFlow()
+
     private var ended: Boolean = false
 
     /** Линк жив: подключено — точка в строке статуса зелёная. */
@@ -80,10 +94,21 @@ class CompanionRideFeed : RideFrameSource {
             is TelemetryPayload -> onTelemetry(payload)
             is PositionPayload -> onPosition()
             is RideControlPayload -> onRideControl(payload)
+            is RideSessionPayload -> onRideSession(payload)
             else -> Unit
         }
     }
 
+    /**
+     * Adopt the primary's id. The same value repeated is a no-op; a different
+     * value replaces the exposed id, which is what a cold-started primary or a
+     * new ride looks like on the wire. No journal session is opened here.
+     */
+    private fun onRideSession(payload: RideSessionPayload) {
+        if (_adoptedSessionId.value == payload.sessionId) return
+        _adoptedSessionId.value = payload.sessionId
+    }
+
     private fun onTelemetry(payload: TelemetryPayload) {
         if (ended) return
         _sessionState.value = CompanionSessionState.Live
diff --git a/companion/src/test/kotlin/com/velocompanion/companion/ble/FrameQueueTest.kt b/companion/src/test/kotlin/com/velocompanion/companion/ble/FrameQueueTest.kt
index 3292e9f..bc5c3bc 100644
--- a/companion/src/test/kotlin/com/velocompanion/companion/ble/FrameQueueTest.kt
+++ b/companion/src/test/kotlin/com/velocompanion/companion/ble/FrameQueueTest.kt
@@ -334,7 +334,7 @@ class FrameQueueTest {
     }
 
     /**
-     * Явная таблица канона ADR-004 (5 CONTROL + 3 EVENT + 2 STREAM): тест ловит
+     * Явная таблица канона ADR-004 (6 CONTROL + 3 EVENT + 2 STREAM): тест ловит
      * переклассификацию любого типа, а не только перечисленных в нём.
      */
     @Test
@@ -345,6 +345,7 @@ class FrameQueueTest {
             FrameType.ACK to FramePriority.CONTROL,
             FrameType.MEDIA_COMMAND to FramePriority.CONTROL,
             FrameType.RIDE_CONTROL to FramePriority.CONTROL,
+            FrameType.RIDE_SESSION to FramePriority.CONTROL,
             FrameType.NOTIFICATION to FramePriority.EVENT,
             FrameType.ICON to FramePriority.EVENT,
             FrameType.MEDIA_METADATA to FramePriority.EVENT,
@@ -355,6 +356,24 @@ class FrameQueueTest {
         assertEquals(canonical, FrameType.entries.associateWith { it.priority })
     }
 
+    /** `ride_session` is CONTROL and is not displaced by queued STREAM/EVENT. */
+    @Test
+    fun rideSessionIsControlAndIsNotDisplacedByLowerClasses() {
+        val queue = FrameQueue()
+        val stream = TestFrames.telemetry(seq = 1)
+        val event = TestFrames.notification(seq = 2)
+        val session = TestFrames.rideSession(seq = 3)
+
+        assertEquals(EnqueueResult.Queued, queue.enqueue(stream, nowMillis = 0))
+        assertEquals(EnqueueResult.Queued, queue.enqueue(event, nowMillis = 0))
+        assertEquals(EnqueueResult.Queued, queue.enqueue(session, nowMillis = 0))
+
+        assertEquals(session, queue.poll(nowMillis = 0).frame, "ride_session leaves first")
+        assertEquals(event, queue.poll(nowMillis = 0).frame, "EVENT follows CONTROL")
+        assertEquals(stream, queue.poll(nowMillis = 0).frame, "STREAM is last")
+        assertTrue(queue.isEmpty)
+    }
+
     /** Класс CONTROL уходит на первом опросе, пока EVENT ждёт свой слот. */
     @Test
     fun controlClassFramesLeaveBeforeAThrottledEvent() {
diff --git a/companion/src/test/kotlin/com/velocompanion/companion/ble/TestFrames.kt b/companion/src/test/kotlin/com/velocompanion/companion/ble/TestFrames.kt
index dc924b3..744682b 100644
--- a/companion/src/test/kotlin/com/velocompanion/companion/ble/TestFrames.kt
+++ b/companion/src/test/kotlin/com/velocompanion/companion/ble/TestFrames.kt
@@ -1,6 +1,7 @@
 package com.velocompanion.companion.ble
 
 import com.velocompanion.protocol.Frame
+import com.velocompanion.protocol.Version
 import com.velocompanion.protocol.payload.AckPayload
 import com.velocompanion.protocol.payload.MediaCommandPayload
 import com.velocompanion.protocol.payload.MediaMetadataPayload
@@ -10,6 +11,7 @@ import com.velocompanion.protocol.payload.NotificationPayload
 import com.velocompanion.protocol.payload.PositionPayload
 import com.velocompanion.protocol.payload.RideAction
 import com.velocompanion.protocol.payload.RideControlPayload
+import com.velocompanion.protocol.payload.RideSessionPayload
 import com.velocompanion.protocol.payload.TelemetryPayload
 import com.velocompanion.protocol.payload.TimeSyncPayload
 
@@ -74,6 +76,13 @@ internal object TestFrames {
         payload = TimeSyncPayload(t0Millis = 0x01020304, t1Millis = 0x05060708),
     )
 
+    /** v2.1 CONTROL frame: the per-ride session announcement (ADR-015). */
+    fun rideSession(seq: Int = 7, sessionId: ULong = 0x0123_4567_89AB_CDEFuL): Frame = Frame(
+        version = Version.V2_1,
+        seq = seq,
+        payload = RideSessionPayload(sessionId = sessionId),
+    )
+
     fun mediaCommand(seq: Int = 9): Frame = Frame(
         seq = seq,
         payload = MediaCommandPayload(command = 1, commandId = 0x42),
diff --git a/companion/src/test/kotlin/com/velocompanion/companion/pairing/PairingClientTest.kt b/companion/src/test/kotlin/com/velocompanion/companion/pairing/PairingClientTest.kt
index c9c93d4..8727344 100644
--- a/companion/src/test/kotlin/com/velocompanion/companion/pairing/PairingClientTest.kt
+++ b/companion/src/test/kotlin/com/velocompanion/companion/pairing/PairingClientTest.kt
@@ -424,11 +424,50 @@ class PairingClientTest {
 
         assertEquals(19, FrameCodec.encode(frame).size)
         assertEquals(Version.V2_0, hello.protoMin)
+        assertEquals(Version.V2_1, hello.protoMax)
         assertEquals(Role.COMPANION, hello.role)
         assertContentEquals(fixture.primary.companionId, hello.deviceId)
         assertTrue(fixture.live().isEmpty(), "второй hello на том же линке не нужен")
     }
 
+    @Test
+    fun `a primary hello range decides the effective version and ride_session support`() {
+        val fixture = PairingClientFixture().bondAndConnect()
+        assertNull(fixture.client.negotiatedVersion, "no primary hello yet")
+
+        fixture.client.onFrame(
+            fixture.primary.hello(protoMin = Version.V2_0, protoMax = Version.V2_0),
+            nowMillis = 30,
+        )
+        assertEquals(Version.V2_0, fixture.client.negotiatedVersion)
+        assertFalse(
+            fixture.client.peerSupportsRideSession,
+            "a v2.0 primary never sends ride_session",
+        )
+
+        fixture.client.onFrame(
+            fixture.primary.hello(protoMin = Version.V2_0, protoMax = Version.V2_1),
+            nowMillis = 40,
+        )
+        assertEquals(Version.V2_1, fixture.client.negotiatedVersion)
+        assertTrue(fixture.client.peerSupportsRideSession)
+    }
+
+    @Test
+    fun `a reconnect inside the hello window sends hello again`() {
+        val fixture = PairingClientFixture().bondAndConnect(nowMillis = 0)
+        assertTrue(fixture.live(nowMillis = 10).isNotEmpty())
+        fixture.client.onLinkLost()
+
+        fixture.found(bonded = true, nowMillis = 100)
+        fixture.answerIdentity(nowMillis = 110)
+        val hello = fixture.live(nowMillis = 120)
+
+        assertEquals(1, hello.size, "a new link gets its hello inside five seconds")
+        assertIs<HelloPayload>(hello.single().payload)
+        assertNull(fixture.client.negotiatedVersion, "the new link still negotiates")
+    }
+
     @Test
     fun `a hello of the peer is answered with the verdict, not with a state change`() {
         val fixture = PairingClientFixture().bondAndConnect()
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt b/primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt
index c014457..72c16f8 100644
--- a/primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt
+++ b/primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt
@@ -34,7 +34,8 @@ import com.velocompanion.primary.platform.PlatformCapabilities
 import com.velocompanion.primary.platform.PrimaryWakeLock
 import com.velocompanion.primary.platform.SystemMonotonicClock
 import com.velocompanion.primary.session.RideMetricsEngine
-import com.velocompanion.primary.session.RideStreamer
+import com.velocompanion.primary.session.RideSessionController
+import com.velocompanion.primary.session.RideSessionSync
 import com.velocompanion.protocol.Frame
 import com.velocompanion.protocol.FrameType
 import com.velocompanion.protocol.payload.RideAction
@@ -51,6 +52,7 @@ import kotlinx.coroutines.flow.StateFlow
 import kotlinx.coroutines.flow.asStateFlow
 import kotlinx.coroutines.isActive
 import kotlinx.coroutines.launch
+import java.security.SecureRandom
 
 /**
  * Manual container of the `primary` device link (ADR-014).
@@ -122,24 +124,24 @@ class PrimaryPairingGraph(context: Context) {
     private val batterySource = AndroidBatterySource(appContext)
     private val metrics = RideMetricsEngine(clock, locationSource, batterySource)
 
+    /** `sessionId` randomness lives in the app, never in `:protocol` (ADR-015). */
+    private val secureRandom = SecureRandom()
+
     /**
-     * The only 1 Hz owner of the ride stream. It starts on a confirmed live
-     * link, duplicates immediately after a reconnect and stops on End ride.
+     * The only 1 Hz owner of the ride stream and its per-ride id (E01-REQ-108).
+     * It starts on a confirmed, negotiated live link, duplicates immediately
+     * after a reconnect and stops on End ride.
      */
-    private val streamer = RideStreamer(
+    private val rideSession = RideSessionController(
         scope = scope,
         clock = clock,
         metrics = metrics,
         nextSeq = { coordinator.nextSeq() },
-        send = ::onStreamFrame,
+        sendStream = ::onStreamFrame,
+        enqueueAnnouncement = { frame -> outbound.trySend(frame).isSuccess },
+        newSessionId = { secureRandom.nextLong().toULong() },
     )
 
-    /** `true` after this side received or issued `ride_control(end)`. */
-    private var rideEnded: Boolean = false
-
-    /** The link the current session already streamed on; a new one needs a duplicate. */
-    private var streamedLink: BlePrimaryTransport? = null
-
     private var watchJob: Job? = null
     private var rideWatchJob: Job? = null
     private var senderJob: Job? = null
@@ -311,7 +313,7 @@ class PrimaryPairingGraph(context: Context) {
     fun forgetPair() {
         refreshPlatformStatus()
         stopRide(notifyPeer = false)
-        rideEnded = false
+        rideSession.onStartRequested()
         coordinator.forgetPair()
         searchOpen = false
         autoAdvertise = false
@@ -361,31 +363,38 @@ class PrimaryPairingGraph(context: Context) {
         val link = linkSlot.link ?: return
         if (link.state.value !is LinkState.Live) return
         if (!coordinator.isIdentityConfirmed || !coordinator.isLinkLive) return
+        // An ordinary tick must not overtake the announcement/duplicate on a
+        // link that has not yet been synced after the peer's hello.
+        if (!rideSession.isStreamingOn(link)) return
         enqueue(listOf(frame))
     }
 
     /**
-     * Starts the ride session on the first confirmed live link, or sends the
-     * immediate duplicate when the session already streams over a new link
-     * (E01-REQ-63..65). A ride ended by `ride_control(end)` never restarts by
-     * itself; a fresh `ride_control(start)` or a new process opens a new one.
+     * Starts the ride session on the first confirmed live link whose peer has
+     * negotiated a compatible schema, or sends the immediate duplicate when the
+     * session already streams over a new link (E01-REQ-63..65, E01-REQ-108).
+     *
+     * The peer's `hello` must have arrived so the effective version is known:
+     * a v2.0 peer gets the stream but no `ride_session`, while v2.1 builds
+     * queue the announcement before the first telemetry or the duplicate. A
+     * ride ended by `ride_control(end)` never restarts by itself; a fresh
+     * `ride_control(start)` or a new process opens a new one.
      */
     @Synchronized
     private fun syncRideSession(nowMillis: Long) {
         val link = linkSlot.link ?: return
         if (link.state.value !is LinkState.Live) return
         if (!coordinator.isIdentityConfirmed || !coordinator.isLinkLive) return
-        if (rideEnded) return
-        if (streamer.isActive) {
-            if (streamedLink !== link) {
-                streamedLink = link
-                streamer.duplicateNow(nowMillis, gapBefore = true)
-            }
-            return
+        if (coordinator.negotiatedVersion == null) return
+        val result = rideSession.sync(
+            nowMillis = nowMillis,
+            link = link,
+            ready = true,
+            peerSupportsRideSession = coordinator.peerSupportsRideSession,
+        )
+        if (result == RideSessionSync.Started) {
+            RideSessionService.start(appContext)
         }
-        streamedLink = link
-        streamer.start(nowMillis)
-        RideSessionService.start(appContext)
     }
 
     /** A frame from the peer that changes the ride lifecycle. */
@@ -394,7 +403,7 @@ class PrimaryPairingGraph(context: Context) {
         when (control.action) {
             RideAction.END -> endRide(notifyPeer = false)
             RideAction.START -> {
-                rideEnded = false
+                rideSession.onStartRequested()
                 syncRideSession(clock.nowMillis())
             }
             // Pause/resume do not stop the stream: the primary remains the
@@ -411,14 +420,12 @@ class PrimaryPairingGraph(context: Context) {
      */
     @Synchronized
     private fun endRide(notifyPeer: Boolean) {
-        rideEnded = true
         stopRide(notifyPeer)
     }
 
     @Synchronized
     private fun stopRide(notifyPeer: Boolean) {
-        streamedLink = null
-        streamer.end(notifyPeer = notifyPeer, nowMillis = clock.nowMillis())
+        rideSession.end(notifyPeer = notifyPeer, nowMillis = clock.nowMillis())
         RideSessionService.stop(appContext)
     }
 
@@ -632,8 +639,8 @@ class PrimaryPairingGraph(context: Context) {
                         is LinkState.Lost -> {
                             // The session stays alive while the link is gone;
                             // a restored link is a new stream target and gets
-                            // the immediate duplicate.
-                            streamedLink = null
+                            // the immediate duplicate with the same id.
+                            rideSession.onLinkLost()
                             coordinator.onPeerDisconnected(clock.nowMillis())
                             // A refused advertise counts as an attempt, or
                             // `maybeOpenLink` would retry it at once in a loop and
@@ -654,6 +661,10 @@ class PrimaryPairingGraph(context: Context) {
                 link.incoming.collect { frame ->
                     handleRideControl(frame)
                     enqueue(coordinator.onFrame(frame, clock.nowMillis()))
+                    // A compatible companion hello decides whether the
+                    // session may announce itself; act on it without waiting
+                    // for the next identity tick.
+                    syncRideSession(clock.nowMillis())
                 }
             }
             launch {
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/ble/FrameQueue.kt b/primary/src/main/kotlin/com/velocompanion/primary/ble/FrameQueue.kt
index 21816d0..a7348af 100644
--- a/primary/src/main/kotlin/com/velocompanion/primary/ble/FrameQueue.kt
+++ b/primary/src/main/kotlin/com/velocompanion/primary/ble/FrameQueue.kt
@@ -9,8 +9,8 @@ import com.velocompanion.protocol.payload.FragmentPayload
  *
  * Классы и состав кадров заданы хребтом и не расширяются: четвёртый класс
  * потребовал бы нового ADR, потому что меняет правила эфира. Каноническая
- * таблица классификации всех десяти типов схемы v2 — в ADR-004, раздел
- * «Приоритеты» (5 CONTROL + 3 EVENT + 2 STREAM); здесь только сами классы.
+ * таблица классификации всех одиннадцати типов схемы v2.1 — в ADR-004, раздел
+ * «Приоритеты» (6 CONTROL + 3 EVENT + 2 STREAM); здесь только сами классы.
  */
 enum class FramePriority {
 
@@ -32,6 +32,7 @@ val FrameType.priority: FramePriority
         FrameType.ACK,
         FrameType.MEDIA_COMMAND,
         FrameType.RIDE_CONTROL,
+        FrameType.RIDE_SESSION,
         -> FramePriority.CONTROL
 
         FrameType.NOTIFICATION,
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingCoordinator.kt b/primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingCoordinator.kt
index cd658f6..8f3e108 100644
--- a/primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingCoordinator.kt
+++ b/primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingCoordinator.kt
@@ -86,6 +86,9 @@ class PairingCoordinator(
     /** `true` while the peer's frame subscription is in place: frames can travel. */
     private var linkLive: Boolean = false
 
+    /** Effective schema version negotiated from the peer's `hello`, or `null` before it. */
+    private var peerNegotiated: Version? = null
+
     /** `true` once the peer's `CCCD` write was accepted. */
     private var subscribed: Boolean = false
 
@@ -133,6 +136,16 @@ class PairingCoordinator(
     /** `true` once the peer's `CCCD` write was accepted. */
     val isSubscribed: Boolean get() = subscribed
 
+    /**
+     * Effective schema version negotiated with the peer's `hello` (ADR-005,
+     * ADR-015); `null` until a compatible companion `hello` arrived on this link.
+     */
+    val negotiatedVersion: Version? get() = peerNegotiated
+
+    /** `true` when the negotiated range includes 2.1, so `ride_session` may be sent. */
+    val peerSupportsRideSession: Boolean
+        get() = peerNegotiated?.let { it.major == Version.CURRENT_MAJOR && it.minor >= 1 } == true
+
     /** The verdict this side serves, for the diagnostics row. */
     val verdict: IdentityVerdict
         get() = when (identityStatus) {
@@ -447,12 +460,17 @@ class PairingCoordinator(
      */
     fun nextSeq(): Int = seq.next()
 
-    /** `hello` of `primary`: role, schema version and `deviceId` (ADR-005). */
+    /**
+     * `hello` of `primary`: role, schema range and `deviceId` (ADR-005).
+     *
+     * New builds advertise `2.0..2.1`, never `2.1..2.1`: a v2.0 peer must still
+     * find a common major and negotiate effective 2.0 (ADR-015).
+     */
     fun helloFrame(): Frame = Frame(
         seq = seq.next(),
         payload = HelloPayload(
             protoMin = Version.V2_0,
-            protoMax = Version.V2_0,
+            protoMax = Version.V2_1,
             role = Role.PRIMARY,
             caps = CAPABILITIES,
             deviceId = localDeviceId.copyOf(),
@@ -515,12 +533,14 @@ class PairingCoordinator(
      * May this frame go out (the data gate of ADR-006)?
      *
      * Before identity is confirmed nothing that carries data leaves the app:
-     * `telemetry`, `position`, `notification`, `icon`, `media_metadata`. Control
-     * frames — `hello`, `ack`, `time_sync`, `ride_control`, `media_command` —
-     * always pass, otherwise the gate could never be opened.
+     * `telemetry`, `position`, `notification`, `icon`, `media_metadata`.
+     * `ride_session` is CONTROL too but carries the ride key, so it waits for
+     * the verdict like a data frame. The other control frames — `hello`, `ack`,
+     * `time_sync`, `ride_control`, `media_command` — always pass, otherwise the
+     * gate could never be opened.
      */
     fun allowsOutbound(frame: Frame): Boolean =
-        !frame.type.carriesData() || identityConfirmed
+        !frame.type.requiresConfirmedIdentity() || identityConfirmed
 
     /**
      * Forget the pair so the next phone may be recorded instead (ADR-006). The
@@ -623,6 +643,8 @@ class PairingCoordinator(
         identityCompletedAtMillis = null
         identityExpired = false
         helloSentForLink = false
+        peerNegotiated = null
+        hellos.reset()
         identityReads = 0
     }
 
@@ -640,13 +662,16 @@ class PairingCoordinator(
         if (peer == null) return emptyList()
         // The schema range decides before identity does: a build that cannot be
         // understood must not become a pair (ADR-005).
-        if (!speaksOurSchema(payload)) {
+        val negotiated = negotiate(payload)
+        if (negotiated == null) {
+            peerNegotiated = null
             if (!identityConfirmed) {
                 identityStatus = IdentityStatus.VERSION_MISMATCH
                 peer?.let { _state.value = PairingState.VersionMismatch(it) }
             }
             return listOf(ack(frame, AckStatus.VERSION_MISMATCH))
         }
+        peerNegotiated = negotiated
         // A `hello` is answered every time it is valid, including a repeat after
         // the peer's «Повторить» on an already open link: silence here would look
         // like a dead peer even though the write path works (R43).
@@ -661,12 +686,12 @@ class PairingCoordinator(
         else -> AckStatus.NOT_READY
     }
 
-    /** Is the companion's `hello` range inside schema major 2 (ADR-005)? */
-    private fun speaksOurSchema(payload: HelloPayload): Boolean {
-        if (payload.protoMin.major != payload.protoMax.major) return false
-        if (payload.protoMin.minor > payload.protoMax.minor) return false
+    /** The effective version with the companion's range, or `null` if incompatible (ADR-005). */
+    private fun negotiate(payload: HelloPayload): Version? {
+        if (payload.protoMin.major != payload.protoMax.major) return null
+        if (payload.protoMin.minor > payload.protoMax.minor) return null
         val remote = VersionRange(payload.protoMin, payload.protoMax)
-        return VersionNegotiation.negotiate(LOCAL_RANGE, remote) is NegotiationResult.Compatible
+        return (VersionNegotiation.negotiate(LOCAL_RANGE, remote) as? NegotiationResult.Compatible)?.effective
     }
 
     private fun ack(hello: Frame, status: Int): Frame = Frame(
@@ -681,8 +706,8 @@ class PairingCoordinator(
         /** Application version for `hello`; catalog versions do not belong here. */
         const val APP_VERSION: Int = 1
 
-        /** The only schema this build speaks: major 2, minor 0. */
-        val LOCAL_RANGE: VersionRange = VersionRange(Version.V2_0, Version.V2_0)
+        /** Schema this build speaks: major 2, minors 0..1 (ADR-015). */
+        val LOCAL_RANGE: VersionRange = VersionRange(Version.V2_0, Version.V2_1)
 
         /** `t0`/`t1` are 32-bit wire milliseconds. */
         const val WIRE_TIME_MASK: Long = 0xFFFF_FFFFL
@@ -697,12 +722,13 @@ class PairingCoordinator(
  * notification: it reveals which app spoke and what is happening on the phone.
  * Everything else is control and must pass, or the gate could never be opened.
  */
-private fun FrameType.carriesData(): Boolean = when (this) {
+private fun FrameType.requiresConfirmedIdentity(): Boolean = when (this) {
     FrameType.TELEMETRY,
     FrameType.POSITION,
     FrameType.NOTIFICATION,
     FrameType.ICON,
     FrameType.MEDIA_METADATA,
+    FrameType.RIDE_SESSION,
     -> true
 
     FrameType.ACK,
diff --git a/primary/src/test/kotlin/com/velocompanion/primary/ble/FrameQueueTest.kt b/primary/src/test/kotlin/com/velocompanion/primary/ble/FrameQueueTest.kt
index 56496dd..f008f95 100644
--- a/primary/src/test/kotlin/com/velocompanion/primary/ble/FrameQueueTest.kt
+++ b/primary/src/test/kotlin/com/velocompanion/primary/ble/FrameQueueTest.kt
@@ -334,7 +334,7 @@ class FrameQueueTest {
     }
 
     /**
-     * Явная таблица канона ADR-004 (5 CONTROL + 3 EVENT + 2 STREAM): тест ловит
+     * Явная таблица канона ADR-004 (6 CONTROL + 3 EVENT + 2 STREAM): тест ловит
      * переклассификацию любого типа, а не только перечисленных в нём.
      */
     @Test
@@ -345,6 +345,7 @@ class FrameQueueTest {
             FrameType.ACK to FramePriority.CONTROL,
             FrameType.MEDIA_COMMAND to FramePriority.CONTROL,
             FrameType.RIDE_CONTROL to FramePriority.CONTROL,
+            FrameType.RIDE_SESSION to FramePriority.CONTROL,
             FrameType.NOTIFICATION to FramePriority.EVENT,
             FrameType.ICON to FramePriority.EVENT,
             FrameType.MEDIA_METADATA to FramePriority.EVENT,
@@ -355,6 +356,24 @@ class FrameQueueTest {
         assertEquals(canonical, FrameType.entries.associateWith { it.priority })
     }
 
+    /** `ride_session` is CONTROL and is not displaced by queued STREAM/EVENT. */
+    @Test
+    fun rideSessionIsControlAndIsNotDisplacedByLowerClasses() {
+        val queue = FrameQueue()
+        val stream = TestFrames.telemetry(seq = 1)
+        val event = TestFrames.notification(seq = 2)
+        val session = TestFrames.rideSession(seq = 3)
+
+        assertEquals(EnqueueResult.Queued, queue.enqueue(stream, nowMillis = 0))
+        assertEquals(EnqueueResult.Queued, queue.enqueue(event, nowMillis = 0))
+        assertEquals(EnqueueResult.Queued, queue.enqueue(session, nowMillis = 0))
+
+        assertEquals(session, queue.poll(nowMillis = 0).frame, "ride_session leaves first")
+        assertEquals(event, queue.poll(nowMillis = 0).frame, "EVENT follows CONTROL")
+        assertEquals(stream, queue.poll(nowMillis = 0).frame, "STREAM is last")
+        assertTrue(queue.isEmpty)
+    }
+
     /** Класс CONTROL уходит на первом опросе, пока EVENT ждёт свой слот. */
     @Test
     fun controlClassFramesLeaveBeforeAThrottledEvent() {
diff --git a/primary/src/test/kotlin/com/velocompanion/primary/ble/TestFrames.kt b/primary/src/test/kotlin/com/velocompanion/primary/ble/TestFrames.kt
index 44df0dc..4760bda 100644
--- a/primary/src/test/kotlin/com/velocompanion/primary/ble/TestFrames.kt
+++ b/primary/src/test/kotlin/com/velocompanion/primary/ble/TestFrames.kt
@@ -1,6 +1,7 @@
 package com.velocompanion.primary.ble
 
 import com.velocompanion.protocol.Frame
+import com.velocompanion.protocol.Version
 import com.velocompanion.protocol.payload.AckPayload
 import com.velocompanion.protocol.payload.MediaCommandPayload
 import com.velocompanion.protocol.payload.MediaMetadataPayload
@@ -10,6 +11,7 @@ import com.velocompanion.protocol.payload.NotificationPayload
 import com.velocompanion.protocol.payload.PositionPayload
 import com.velocompanion.protocol.payload.RideAction
 import com.velocompanion.protocol.payload.RideControlPayload
+import com.velocompanion.protocol.payload.RideSessionPayload
 import com.velocompanion.protocol.payload.TelemetryPayload
 import com.velocompanion.protocol.payload.TimeSyncPayload
 
@@ -74,6 +76,13 @@ internal object TestFrames {
         payload = TimeSyncPayload(t0Millis = 0x01020304, t1Millis = 0x05060708),
     )
 
+    /** v2.1 CONTROL frame: the per-ride session announcement (ADR-015). */
+    fun rideSession(seq: Int = 7, sessionId: ULong = 0x0123_4567_89AB_CDEFuL): Frame = Frame(
+        version = Version.V2_1,
+        seq = seq,
+        payload = RideSessionPayload(sessionId = sessionId),
+    )
+
     fun mediaCommand(seq: Int = 9): Frame = Frame(
         seq = seq,
         payload = MediaCommandPayload(command = 1, commandId = 0x42),
diff --git a/primary/src/test/kotlin/com/velocompanion/primary/pairing/PairingCoordinatorTest.kt b/primary/src/test/kotlin/com/velocompanion/primary/pairing/PairingCoordinatorTest.kt
index c26e39c..fb934ea 100644
--- a/primary/src/test/kotlin/com/velocompanion/primary/pairing/PairingCoordinatorTest.kt
+++ b/primary/src/test/kotlin/com/velocompanion/primary/pairing/PairingCoordinatorTest.kt
@@ -482,7 +482,7 @@ class PairingCoordinatorTest {
     }
 
     @Test
-    fun `hello is nineteen bytes and declares v2 with the primary role`() {
+    fun `hello is nineteen bytes and declares the 2 0 to 2 1 range with the primary role`() {
         val fixture = PairingFixture()
 
         val hello = fixture.coordinator.helloFrame()
@@ -492,10 +492,74 @@ class PairingCoordinatorTest {
         assertEquals(0x20, FrameCodec.encode(hello)[0].toInt() and 0xFF)
         assertEquals(Role.PRIMARY, payload.role)
         assertEquals(Version.V2_0, payload.protoMin)
-        assertEquals(Version.V2_0, payload.protoMax)
+        assertEquals(Version.V2_1, payload.protoMax)
         assertContentEquals(fixture.primaryId, payload.deviceId)
     }
 
+    @Test
+    fun `the companion hello range decides whether ride_session may be sent`() {
+        val fixture = PairingFixture()
+        fixture.connect(bonded = true)
+        fixture.announce(nowMillis = 1_000)
+        assertNull(fixture.coordinator.negotiatedVersion, "no hello yet, no negotiated version")
+        assertFalse(fixture.coordinator.peerSupportsRideSession)
+
+        val oldAnswers = fixture.coordinator.onFrame(
+            fixture.companionHello(protoMin = Version.V2_0, protoMax = Version.V2_0),
+            nowMillis = 1_100,
+        )
+        assertIs<AckPayload>(oldAnswers.single().payload)
+        assertEquals(Version.V2_0, fixture.coordinator.negotiatedVersion)
+        assertFalse(fixture.coordinator.peerSupportsRideSession, "v2.0 peer gets no ride_session")
+
+        val newAnswers = fixture.coordinator.onFrame(
+            fixture.companionHello(protoMin = Version.V2_0, protoMax = Version.V2_1),
+            nowMillis = 1_200,
+        )
+        assertIs<AckPayload>(newAnswers.single().payload)
+        assertEquals(Version.V2_1, fixture.coordinator.negotiatedVersion)
+        assertTrue(fixture.coordinator.peerSupportsRideSession, "v2.1 peer gets ride_session")
+    }
+
+    @Test
+    fun `ride_session waits for the identity verdict like a data frame`() {
+        val fixture = PairingFixture()
+        fixture.connect(bonded = true)
+        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.rideSession()))
+
+        fixture.announce(nowMillis = 0)
+        assertTrue(fixture.coordinator.allowsOutbound(TestFrames.rideSession()))
+
+        fixture.coordinator.onPeerDisconnected(nowMillis = 10_000)
+        assertFalse(fixture.coordinator.allowsOutbound(TestFrames.rideSession()))
+    }
+
+    @Test
+    fun `a reconnect inside the hello window sends hello again and clears the negotiation`() {
+        val fixture = PairingFixture()
+        fixture.connect(bonded = true)
+        fixture.announce(nowMillis = 1_000)
+        assertTrue(fixture.coordinator.onLinkLive(nowMillis = 1_100).isNotEmpty())
+        assertEquals(1, fixture.coordinator.helloSendCount)
+
+        fixture.coordinator.onFrame(
+            fixture.companionHello(protoMin = Version.V2_0, protoMax = Version.V2_1),
+            nowMillis = 1_200,
+        )
+        assertTrue(fixture.coordinator.peerSupportsRideSession)
+
+        fixture.coordinator.onPeerDisconnected(nowMillis = 1_300)
+        assertNull(fixture.coordinator.negotiatedVersion, "a new link negotiates anew")
+        assertFalse(fixture.coordinator.peerSupportsRideSession)
+        fixture.connect(bonded = true, nowMillis = 1_400)
+        fixture.announce(nowMillis = 1_500)
+
+        val hello = fixture.coordinator.onLinkLive(nowMillis = 1_600)
+
+        assertEquals(1, hello.size, "a reconnect inside five seconds still sends hello")
+        assertEquals(2, fixture.coordinator.helloSendCount)
+    }
+
     // --- link loss and forgetting ----------------------------------------
 
     @Test
@@ -664,6 +728,7 @@ class PairingCoordinatorTest {
             FrameType.NOTIFICATION,
             FrameType.ICON,
             FrameType.MEDIA_METADATA,
+            FrameType.RIDE_SESSION,
         )
         FrameType.entries.forEach { type ->
             val frame = when (type) {
@@ -686,6 +751,7 @@ class PairingCoordinatorTest {
                 FrameType.MEDIA_METADATA -> TestFrames.maximalMediaMetadata()
                 FrameType.MEDIA_COMMAND -> TestFrames.mediaCommand()
                 FrameType.RIDE_CONTROL -> TestFrames.rideControlEnd()
+                FrameType.RIDE_SESSION -> TestFrames.rideSession()
             }
             assertEquals(type, frame.type)
             if (type in gatedTypes) {
diff --git a/protocol/SCHEMA-v2.md b/protocol/SCHEMA-v2.md
index 7b915ab..e2b70e0 100644
--- a/protocol/SCHEMA-v2.md
+++ b/protocol/SCHEMA-v2.md
@@ -1,6 +1,6 @@
 # Protocol schema v2 — BLE frame registry
 
-**Schema version:** major 2, minor 0 (`version` = `0x20`). V1 (`0x1x`) is not supported: on 2026-12-14 the pairing frames `pair_request`/`pair_reply`/`pair_proof` were removed, which is a breaking change. Removing a type is not additive, so the major was raised instead of the minor (ADR-005).
+**Schema version:** major 2, minor 1 (`version` = `0x21` for `ride_session`; the ten v2.0 frames keep `0x20`). v2.1 is additive inside major 2: the eleventh type `ride_session` (`0x22`, 12 bytes) was added, and the ten v2.0 layouts, lengths and semantics did not change (ADR-005, ADR-015). V1 (`0x1x`) is not supported: on 2026-12-14 the pairing frames `pair_request`/`pair_reply`/`pair_proof` were removed, which is a breaking change. Removing a type is not additive, so the major was raised instead of the minor (ADR-005).
 
 **Authentication:** the Android system bond (LE Secure Connections); the frame characteristics are declared `*_ENCRYPTED_MITM`. There is no in-app key, no PIN, no pairing window and no `pair_proof` (ADR-006, OQ-14, INV-20).
 
@@ -10,14 +10,14 @@
 
 | Offset | Field | Type | Meaning |
 |---|---|---|---|
-| 0 | `version` | u8 | high nibble major, low nibble minor; v2.0 = `0x20` |
+| 0 | `version` | u8 | high nibble major, low nibble minor; v2.0 = `0x20`, v2.1 = `0x21` (`ride_session` carries `0x21`; the ten v2.0 frames stay `0x20`) |
 | 1 | `type` | u8 | frame type from the registry |
 | 2 | `seq` | u8 | sender counter, +1 per frame, wraps |
 | 3 | `flags` | u8 | b0 `FRAGMENT_START` (frame is a fragment of a series), b1 `FRAGMENT_MORE` (more data follows), b2 `ACK_REQUESTED`, b3 `RESPONSE`, b4 `TRUNCATED` (a string field was cut at its cap), b5..b7 reserved (read as 0, write 0) |
 
 Multi-byte fields are little-endian. Strings are UTF-8, cut on a code point boundary; lengths are byte counts.
 
-## Registry (10 types)
+## Registry (11 types)
 
 | Type | Name | Direction | Size | Frequency |
 |---|---|---|---|---|
@@ -31,8 +31,9 @@ Multi-byte fields are little-endian. Strings are UTF-8, cut on a code point boun
 | `0x12` | `media_metadata` | primary → companion | bulk ≤ 180 | on change |
 | `0x20` | `media_command` | companion → primary | 6 | per tap |
 | `0x21` | `ride_control` | both | 5 | per action |
+| `0x22` | `ride_session` | primary → companion | exactly 12 | start of a ride and every new Live (v2.1, ADR-015) |
 
-Type bytes `0x30..0x32` are retired with v1 and are never reused. There is no pairing frame: pairing is the Android system bond and happens outside `:protocol`.
+The ten v2.0 types keep their version byte `0x20`; `ride_session` is the only v2.1 frame and carries `0x21`. Type bytes `0x30..0x32` are retired with v1 and are never reused. There is no pairing frame: pairing is the Android system bond and happens outside `:protocol`.
 
 ## Payloads
 
@@ -105,6 +106,10 @@ Payload (2 bytes): `[command:u8][commandId:u8]`; `command` 1 play, 2 pause, 3 ne
 
 Payload (1 byte): `[action:u8]`; 1 start, 2 pause, 3 resume, 4 end. Direction is both: `companion` sends 1–4 from the ride screen, `primary` sends 4 from the foreground-service action "End ride".
 
+### `ride_session` (0x22) — 12 bytes
+
+Payload (8 bytes): `[sessionId:u64]`, little-endian. Version byte is `0x21`. Direction is `primary → companion` only; the queue class is CONTROL and the frame needs no `ack`. `sessionId` is a random unsigned 64-bit value generated once by `primary` at ride-session start (`SecureRandom` in app code, never in `:protocol`); it is not derived from the pair record, telemetry, `time_sync`, a clock or a local counter, and it is not a security token (authentication stays the system bond). It is sent after identity is confirmed and the link is `Live`, before the first `telemetry` of a ride and before the reconnect duplicate `telemetry`/`position` on every new live link. A repeat with the same value is a no-op; a refused CONTROL enqueue stays pending at the producer and is retried. A v2.0 receiver drops `0x22` as an unknown type with `unknown_type`; a v2.1 primary sends it only when the negotiated range includes 2.1. `hello` advertises `2.0..2.1` so v2.0 peers negotiate effective 2.0 and receive no `ride_session`.
+
 ## Sizes and fragmentation
 
 Bulk frames and their maximums: `media_metadata` payload 132 / frame 136 / 10 fragments at MTU 23; `notification` payload 123 / frame 127 / 9 fragments; `icon` payload 36 / frame 40 / 3 fragments. No frame exceeds 180 bytes.
@@ -116,7 +121,8 @@ Fragment routing on receive: `(START=0, MORE=0)` is a whole frame, decode it; `(
 ## Versions and unknown frames
 
 - `version` is in every frame; a frame whose first byte is not `0x2x` is dropped as `bad_version`/`UnsupportedVersion`.
-- Within major 2, new types, new values of enumerable fields and new `flags` bits are additive. A new `event` value reads as `posted`; whether the reader journals that is app-side, the codec defines no counter for it.
+- Within major 2, new types, new values of enumerable fields and new `flags` bits are additive. v2.1 is such an addition: it adds `ride_session` (`0x22`) and leaves the ten v2.0 frames at `0x20`. A new `event` value reads as `posted`; whether the reader journals that is app-side, the codec defines no counter for it.
+- A v2.0 receiver accepts major 2 and drops `ride_session` as an unknown type (`unknown_type`); a v2.1 receiver decodes both v2.0 (`0x20`) and v2.1 (`0x21`) frames. New builds advertise `2.0..2.1` in `hello`; with a v2.0 peer (`2.0..2.0`) the effective version is 2.0 and no `ride_session` is sent.
 - An unknown type is dropped and counted as `unknown_type`; an unknown major triggers at most one `hello` per peer per 5 s (the limiter) and then the explicit "versions incompatible" state.
 - A removed type is a breaking change: bump the major, keep the type byte retired.
 
diff --git a/protocol/src/main/kotlin/com/velocompanion/protocol/Frame.kt b/protocol/src/main/kotlin/com/velocompanion/protocol/Frame.kt
index 9c4d007..3ed5804 100644
--- a/protocol/src/main/kotlin/com/velocompanion/protocol/Frame.kt
+++ b/protocol/src/main/kotlin/com/velocompanion/protocol/Frame.kt
@@ -1,6 +1,7 @@
 package com.velocompanion.protocol
 
 import com.velocompanion.protocol.payload.FramePayload
+import com.velocompanion.protocol.payload.RideSessionPayload
 
 /**
  * Schema v2 frame: a four-byte header `version|type|seq|flags` and a payload
@@ -25,6 +26,11 @@ data class Frame(
             "this build knows only major ${Version.CURRENT_MAJOR}: $version"
         }
         require(seq in 0..0xFF) { "seq is outside a byte: $seq" }
+        // v2.1 introduced the type; a ride_session frame must at least carry
+        // that minor. The ten v2.0 frames keep 0x20 (ADR-015).
+        require(payload !is RideSessionPayload || version.minor >= 1) {
+            "ride_session requires schema 2.1: $version"
+        }
     }
 
     val type: FrameType get() = payload.frameType
diff --git a/protocol/src/main/kotlin/com/velocompanion/protocol/FrameCodec.kt b/protocol/src/main/kotlin/com/velocompanion/protocol/FrameCodec.kt
index 97b6ea7..4a49be1 100644
--- a/protocol/src/main/kotlin/com/velocompanion/protocol/FrameCodec.kt
+++ b/protocol/src/main/kotlin/com/velocompanion/protocol/FrameCodec.kt
@@ -10,6 +10,7 @@ import com.velocompanion.protocol.payload.MediaMetadataPayload
 import com.velocompanion.protocol.payload.NotificationPayload
 import com.velocompanion.protocol.payload.PositionPayload
 import com.velocompanion.protocol.payload.RideControlPayload
+import com.velocompanion.protocol.payload.RideSessionPayload
 import com.velocompanion.protocol.payload.TelemetryPayload
 import com.velocompanion.protocol.payload.TimeSyncPayload
 
@@ -181,6 +182,13 @@ object FrameCodec {
         val flags = FrameFlags(bytes[3].toInt() and 0xFF)
         val payloadBytes = bytes.copyOfRange(FrameType.FRAME_HEADER_BYTES, bytes.size)
 
+        // v2.1 introduced ride_session; a 0x22 frame marked 0x20 is inconsistent.
+        // Reject it as a value instead of letting Frame's invariant throw.
+        if (type == FrameType.RIDE_SESSION && version.minor < 1) {
+            counters.recordMalformed()
+            return DecodeResult.Malformed
+        }
+
         if (flags.isFragmented) {
             if (!type.isBulk || payloadBytes.size < FrameType.FRAGMENT_HEADER_BYTES + 1) {
                 counters.recordMalformed()
@@ -233,5 +241,6 @@ object FrameCodec {
         FrameType.MEDIA_METADATA -> MediaMetadataPayload.fromBytes(bytes)
         FrameType.MEDIA_COMMAND -> MediaCommandPayload.fromBytes(bytes)
         FrameType.RIDE_CONTROL -> RideControlPayload.fromBytes(bytes)
+        FrameType.RIDE_SESSION -> RideSessionPayload.fromBytes(bytes)
     }
 }
diff --git a/protocol/src/main/kotlin/com/velocompanion/protocol/FrameType.kt b/protocol/src/main/kotlin/com/velocompanion/protocol/FrameType.kt
index 9fc55d4..a5a4fdd 100644
--- a/protocol/src/main/kotlin/com/velocompanion/protocol/FrameType.kt
+++ b/protocol/src/main/kotlin/com/velocompanion/protocol/FrameType.kt
@@ -11,6 +11,9 @@ package com.velocompanion.protocol
  * (`0x32`) together with the in-app PIN ceremony: pairing is the Android system
  * bond, and the app only checks identity by the BLE address and `hello.deviceId`
  * (ADR-006, OQ-14, INV-20). Those type bytes stay retired and are never reused.
+ *
+ * v2.1 is additive inside major 2: `ride_session` (`0x22`, exactly 12 bytes)
+ * carries the per-ride `sessionId` (ADR-015). The ten v2.0 layouts did not move.
  */
 enum class FrameType(
     val code: Int,
@@ -29,6 +32,7 @@ enum class FrameType(
     MEDIA_METADATA(0x12, "media_metadata", 180, null, true),
     MEDIA_COMMAND(0x20, "media_command", 6, 6, false),
     RIDE_CONTROL(0x21, "ride_control", 5, 5, false),
+    RIDE_SESSION(0x22, "ride_session", 12, 12, false),
     ;
 
     /** Maximum payload: frame length minus the four-byte header. */
diff --git a/protocol/src/main/kotlin/com/velocompanion/protocol/HelloRateLimiter.kt b/protocol/src/main/kotlin/com/velocompanion/protocol/HelloRateLimiter.kt
index 3924555..e87749b 100644
--- a/protocol/src/main/kotlin/com/velocompanion/protocol/HelloRateLimiter.kt
+++ b/protocol/src/main/kotlin/com/velocompanion/protocol/HelloRateLimiter.kt
@@ -23,6 +23,16 @@ class HelloRateLimiter(private val windowMillis: Long = MIN_INTERVAL_MILLIS) {
         return true
     }
 
+    /**
+     * A new link is a new hello window: the 5 s limiter is per link/peer, so a
+     * reconnect must be able to announce the schema range again. Without this
+     * a reconnect inside five seconds would leave the peer without `hello` and
+     * the primary would not know whether `ride_session` (v2.1) is allowed.
+     */
+    fun reset() {
+        lastAllowedMillis = null
+    }
+
     companion object {
         /** Не чаще одного `hello` в 5 с. */
         const val MIN_INTERVAL_MILLIS: Long = 5_000L
diff --git a/protocol/src/main/kotlin/com/velocompanion/protocol/Version.kt b/protocol/src/main/kotlin/com/velocompanion/protocol/Version.kt
index 4326aca..f3101e4 100644
--- a/protocol/src/main/kotlin/com/velocompanion/protocol/Version.kt
+++ b/protocol/src/main/kotlin/com/velocompanion/protocol/Version.kt
@@ -2,8 +2,8 @@ package com.velocompanion.protocol
 
 /**
  * Schema version of a frame (AD-5, ADR-005): high nibble is major, low nibble is
- * minor. v2.0 is the byte `0x20`; minor grows only by adding types, values and
- * flag bits, never by changing an existing layout.
+ * minor. v2.0 is the byte `0x20`, v2.1 is `0x21`; minor grows only by adding
+ * types, values and flag bits, never by changing an existing layout.
  *
  * Major 1 is not supported by this build: schema v2 removed the three pairing
  * frames, which is a breaking change, so a `0x1x` frame decodes to
@@ -28,9 +28,12 @@ data class Version(val major: Int, val minor: Int) {
         /** The only major this build understands. */
         const val CURRENT_MAJOR: Int = 2
 
-        /** Current schema version, the value every frame carries. */
+        /** The ten v2.0 frame layouts carry this version. */
         val V2_0: Version = Version(2, 0)
 
+        /** Additive schema v2.1: the `ride_session` frame carries this version. */
+        val V2_1: Version = Version(2, 1)
+
         /**
          * Retired major 1. No layout of v1 is supported any more; the constant
          * exists so tests and the "versions incompatible" branch can name it.
diff --git a/protocol/src/main/kotlin/com/velocompanion/protocol/payload/ByteIo.kt b/protocol/src/main/kotlin/com/velocompanion/protocol/payload/ByteIo.kt
index 05a2d52..678fa48 100644
--- a/protocol/src/main/kotlin/com/velocompanion/protocol/payload/ByteIo.kt
+++ b/protocol/src/main/kotlin/com/velocompanion/protocol/payload/ByteIo.kt
@@ -26,5 +26,9 @@ internal fun ByteBuffer.putU32(value: Long): ByteBuffer = putInt(value.toInt())
 
 internal fun ByteBuffer.getU32(): Long = int.toLong() and 0xFFFF_FFFFL
 
+internal fun ByteBuffer.putU64(value: ULong): ByteBuffer = putLong(value.toLong())
+
+internal fun ByteBuffer.getU64(): ULong = long.toULong()
+
 internal fun payloadOutOfRange(field: String, value: Long, min: Long, max: Long): Nothing =
     throw IllegalArgumentException("$field вне раскладки: $value (ожидалось $min..$max)")
diff --git a/protocol/src/test/kotlin/com/velocompanion/protocol/CodecContractTest.kt b/protocol/src/test/kotlin/com/velocompanion/protocol/CodecContractTest.kt
index 5915609..7985691 100644
--- a/protocol/src/test/kotlin/com/velocompanion/protocol/CodecContractTest.kt
+++ b/protocol/src/test/kotlin/com/velocompanion/protocol/CodecContractTest.kt
@@ -37,6 +37,7 @@ class CodecContractTest {
             FrameType.ICON to 40,
             FrameType.MEDIA_COMMAND to 6,
             FrameType.RIDE_CONTROL to 5,
+            FrameType.RIDE_SESSION to 12,
         )
         TestFrames.all().forEach { frame ->
             val length = expected[frame.type] ?: return@forEach
@@ -48,10 +49,10 @@ class CodecContractTest {
     }
 
     @Test
-    fun `the registry has exactly ten types and retires the pairing codes`() {
-        assertEquals(10, FrameType.entries.size, "v2 registry")
+    fun `the registry has exactly eleven types and retires the pairing codes`() {
+        assertEquals(11, FrameType.entries.size, "v2.1 registry")
         assertEquals(
-            listOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x10, 0x11, 0x12, 0x20, 0x21),
+            listOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x10, 0x11, 0x12, 0x20, 0x21, 0x22),
             FrameType.entries.map { it.code },
             "type numbers from SCHEMA-v2.md",
         )
@@ -68,6 +69,7 @@ class CodecContractTest {
             FrameType.TIME_SYNC,
             FrameType.MEDIA_COMMAND,
             FrameType.RIDE_CONTROL,
+            FrameType.RIDE_SESSION,
         )
         TestFrames.all().filter { it.type in small }.forEach { frame ->
             assertTrue(FrameCodec.encode(frame).size <= 20, "${frame.type} is longer than 20 bytes")
@@ -82,12 +84,13 @@ class CodecContractTest {
     }
 
     @Test
-    fun `every frame carries schema version 2 0 in its first byte`() {
+    fun `every v2 0 frame keeps its version byte and ride_session carries 0x21`() {
         TestFrames.all().forEach { frame ->
             val bytes = FrameCodec.encode(frame)
-            assertEquals(0x20, bytes[0].toInt() and 0xFF, "первый байт ${frame.type}")
+            val expectedVersion = if (frame.type == FrameType.RIDE_SESSION) Version.V2_1 else Version.V2_0
+            assertEquals(expectedVersion.wireByte, bytes[0].toInt() and 0xFF, "первый байт ${frame.type}")
             val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(bytes))
-            assertEquals(Version.V2_0, decoded.frame.version)
+            assertEquals(expectedVersion, decoded.frame.version)
         }
     }
 
@@ -364,9 +367,12 @@ class CodecContractTest {
     }
 
     @Test
-    fun `hello at most once per five seconds`() {
+    fun `hello at most once per five seconds and a new link resets the window`() {
         val limiter = HelloRateLimiter()
         assertEquals(listOf(true, false, true), listOf(limiter.allow(0), limiter.allow(4_999), limiter.allow(5_000)))
+        assertEquals(false, limiter.allow(5_001))
+        limiter.reset()
+        assertEquals(true, limiter.allow(5_001), "a new link may send hello again")
     }
 
     private fun longMediaMetadata(seq: Int = 1): Frame = Frame(
diff --git a/protocol/src/test/kotlin/com/velocompanion/protocol/GoldenVectorTest.kt b/protocol/src/test/kotlin/com/velocompanion/protocol/GoldenVectorTest.kt
index 4caa9fe..6934811 100644
--- a/protocol/src/test/kotlin/com/velocompanion/protocol/GoldenVectorTest.kt
+++ b/protocol/src/test/kotlin/com/velocompanion/protocol/GoldenVectorTest.kt
@@ -7,10 +7,10 @@ import kotlin.test.assertEquals
 import kotlin.test.assertTrue
 
 /**
- * G2: the seventeen mandatory golden vectors of schema v2. Every case is a fixed
- * input and a fixed expected value; the expected values are not computed by the
- * code under test. The parameterized runner prints all seventeen cases in the
- * `:protocol:test` report.
+ * G2: the eighteen mandatory golden vectors of schema v2 (17 v2.0 + the v2.1
+ * `ride_session`). Every case is a fixed input and a fixed expected value; the
+ * expected values are not computed by the code under test. The parameterized
+ * runner prints all eighteen cases in the `:protocol:test` report.
  */
 @RunWith(Parameterized::class)
 class GoldenVectorTest(private val vector: GoldenVector) {
@@ -28,11 +28,11 @@ class GoldenVectorTest(private val vector: GoldenVector) {
     }
 }
 
-/** The set of exactly seventeen vectors is itself the G2 completeness check. */
+/** The set of exactly eighteen vectors is itself the G2 completeness check. */
 class GoldenVectorSetTest {
 
     @Test
-    fun `exactly seventeen mandatory vectors are declared`() {
+    fun `exactly eighteen mandatory vectors are declared`() {
         val vectors = GoldenVectors.all()
         assertEquals(GoldenVectors.EXPECTED_COUNT, vectors.size, "number of G2 golden vectors")
         assertEquals(
diff --git a/protocol/src/test/kotlin/com/velocompanion/protocol/GoldenVectors.kt b/protocol/src/test/kotlin/com/velocompanion/protocol/GoldenVectors.kt
index 38071f5..00466bc 100644
--- a/protocol/src/test/kotlin/com/velocompanion/protocol/GoldenVectors.kt
+++ b/protocol/src/test/kotlin/com/velocompanion/protocol/GoldenVectors.kt
@@ -16,17 +16,19 @@ data class GoldenVector(
 }
 
 /**
- * The seventeen mandatory contract vectors of schema v2 (G2).
+ * The eighteen mandatory contract vectors of schema v2 (G2): the 17 v2.0
+ * vectors stay valid and v2.1 adds the eighteenth `ride_session` vector.
  *
- * Ten of them are one frame per registry type; the rest pin the additive
+ * Ten of them are one frame per v2.0 registry type; the rest pin the additive
  * `event = call`, fragmentation at MTU 23, an unknown type, a v1 frame, a frame
- * without a version, an oversize frame and UTF-8 truncation.
+ * without a version, an oversize frame and UTF-8 truncation. V18 pins the
+ * additive v2.1 frame and its version byte `0x21`.
  */
 object GoldenVectors {
 
-    const val EXPECTED_COUNT: Int = 17
+    const val EXPECTED_COUNT: Int = 18
 
-    // Every frame below is v2.0: the first byte is `0x20`, not `0x10`.
+    // V01–V17 are v2.0: the first byte is `0x20`, not `0x10`.
     private const val TELEMETRY_HEX = "20010100d20431d40000100e000015cd5b07570a"
     private const val POSITION_HEX = "20020200e07236034ba2a4015203230a16cd5b07"
     private const val ACK_HEX = "200303002a0000"
@@ -48,6 +50,12 @@ object GoldenVectors {
     private const val MEDIA_COMMAND_HEX = "202009000142"
     private const val RIDE_CONTROL_HEX = "20210a0001"
 
+    /**
+     * V18: `ride_session` v2.1 — header `21 22 0b 00`, payload is the id
+     * `0x0123456789ABCDEF` little-endian, so the frame is exactly 12 bytes.
+     */
+    private const val RIDE_SESSION_HEX = "21220b00efcdab8967452301"
+
     /** One byte of the maximal `media_metadata` payload, repeated to its limit. */
     private const val PLAYER_BYTE = "70"
     private const val TITLE_BYTE = "74"
@@ -155,6 +163,7 @@ object GoldenVectors {
                 emoji.toByteArray(Charsets.UTF_8).size == 4
             "$cyrillic|$emoji|validUtf8=$valid"
         },
+        frameVector("V18", "ride_session v2.1 (0x22, version 0x21, 12 bytes)", RIDE_SESSION_HEX, TestFrames.rideSession()),
     )
 
     private fun frameVector(id: String, name: String, expected: String, frame: Frame): GoldenVector =
diff --git a/protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt b/protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt
index 38ab640..950a7d3 100644
--- a/protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt
+++ b/protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt
@@ -23,11 +23,11 @@ class SchemaRegistryTest {
     private val maxSectionBytes = Regex("""bulk\s*≤\s*(\d+)\s+bytes""")
 
     @Test
-    fun `schema lists exactly ten types with registry codes and sizes`() {
+    fun `schema lists exactly eleven types with registry codes and sizes`() {
         val rows = registryRows()
-        assertEquals(10, rows.size, "SCHEMA-v2.md must list exactly ten types")
-        assertEquals(10, rows.map { it.code }.distinct().size, "type codes are unique")
-        assertEquals(10, rows.map { it.name }.distinct().size, "type names are unique")
+        assertEquals(11, rows.size, "SCHEMA-v2.md must list exactly eleven types")
+        assertEquals(11, rows.map { it.code }.distinct().size, "type codes are unique")
+        assertEquals(11, rows.map { it.name }.distinct().size, "type names are unique")
 
         rows.forEach { row ->
             val type = assertNotNull(FrameType.fromCode(row.code), "code ${row.code} is in the codec")
@@ -54,7 +54,7 @@ class SchemaRegistryTest {
                 )
             }
         }
-        assertEquals(10, sections.size, "every type has its own section with a size")
+        assertEquals(11, sections.size, "every type has its own section with a size")
 
         sections.forEach { section ->
             val type = assertNotNull(FrameType.fromCode(section.code), "code ${section.code}")
@@ -84,7 +84,10 @@ class SchemaRegistryTest {
         }
         val text = readText()
         assertTrue(text.contains("0x30..0x32"), "the document names the retired type bytes")
-        assertTrue(text.contains("0x20"), "the document names the v2 wire byte")
+        assertTrue(text.contains("0x20"), "the document names the v2.0 wire byte")
+        assertTrue(text.contains("0x21"), "the document names the v2.1 wire byte")
+        assertTrue(text.contains("Registry (11 types)"), "the document names the eleven-type registry")
+        assertTrue(text.contains("ride_session"), "the document names the v2.1 frame")
     }
 
     @Test
diff --git a/protocol/src/test/kotlin/com/velocompanion/protocol/TestFrames.kt b/protocol/src/test/kotlin/com/velocompanion/protocol/TestFrames.kt
index 946311a..5781821 100644
--- a/protocol/src/test/kotlin/com/velocompanion/protocol/TestFrames.kt
+++ b/protocol/src/test/kotlin/com/velocompanion/protocol/TestFrames.kt
@@ -8,6 +8,7 @@ import com.velocompanion.protocol.payload.MediaMetadataPayload
 import com.velocompanion.protocol.payload.NotificationPayload
 import com.velocompanion.protocol.payload.PositionPayload
 import com.velocompanion.protocol.payload.RideControlPayload
+import com.velocompanion.protocol.payload.RideSessionPayload
 import com.velocompanion.protocol.payload.Role
 import com.velocompanion.protocol.payload.TelemetryPayload
 import com.velocompanion.protocol.payload.TimeSyncPayload
@@ -133,6 +134,19 @@ internal object TestFrames {
         payload = RideControlPayload(action = 1),
     )
 
+    /**
+     * The v2.1 vector frame: `ride_session`, version `0x21`, seq 11, and a
+     * fixed id whose little-endian bytes are `ef cd ab 89 67 45 23 01`.
+     */
+    fun rideSession(
+        seq: Int = 11,
+        sessionId: ULong = 0x0123_4567_89AB_CDEFuL,
+    ): Frame = Frame(
+        version = Version.V2_1,
+        seq = seq,
+        payload = RideSessionPayload(sessionId = sessionId),
+    )
+
     fun all(): List<Frame> = listOf(
         telemetry(),
         position(),
@@ -144,6 +158,7 @@ internal object TestFrames {
         mediaMetadata(),
         mediaCommand(),
         rideControl(),
+        rideSession(),
     )
 }
 
diff --git "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty" b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s11-ride-session-frame-plan.md
index e69de29..4a1e7ce 100644
--- "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty"
+++ b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s11-ride-session-frame-plan.md
@@ -0,0 +1,135 @@
+---
+title: 'Ride session id frame: schema v2.1 with eleven types'
+type: feature
+ticket: '14'
+created: '2026-12-16'
+status: built
+baseline_revision: 'a7b80581349049101c8de2e34ae733cae0d8cfe1'
+route: full
+route_source: auto
+risk: high
+review: quick
+review_source: pinned
+lenses_ran: []
+review_loop_iteration: 0
+context:
+  - AGENTS.md
+  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
+  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
+  - _bmad-output/arch-velocompanion/arch-velocompanion.md
+  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
+  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
+  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
+  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
+  - protocol/SCHEMA-v2.md
+---
+
+<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">
+
+## Intent
+
+**Traces:** E01-REQ-17, E01-REQ-108; INV-2, INV-20, E01-INV-3
+
+**Problem:** The two phones have no shared per-ride `sessionId` because protocol v2 has ten types and `primary` never announces the id; the journal story cannot key its two files without one.
+
+**Approach:** Add the additive `ride_session` frame (`0x22`, version `0x21`, 12 bytes, CONTROL) to schema v2.1 with an eighteenth golden vector and a `hello` range of 2.0..2.1. `primary` generates one random 64-bit id at ride start with an injected `SecureRandom`-backed generator and announces it before the first telemetry and every reconnect duplicate, retrying a refused CONTROL enqueue; `companion` adopts and exposes the id. No journal code or format.
+
+## Boundaries & Constraints
+
+**Always:** INV-2 — every frame carries its schema version; v2.1 receivers read v2.0 and v2.1, v2.0 receivers drop `0x22` as `UnknownType`. INV-20 — the system bond is the only pairing ceremony; no app key, proof or second gate. E01-INV-3 — no per-frame cipher or app-level key in `:protocol`. The ten v2.0 layouts, lengths and semantics stay unchanged; `hello` stays 19 bytes and advertises 2.0..2.1; `ride_session` is primary→companion only, fixed 12 bytes, version `0x21`, payload `[sessionId:u64]` little-endian; `0x30`–`0x32` stay retired. `:protocol` stays free of Android, I/O, clocks, randomness and journal code; builds only through `gradlew.bat`; versions stay in the catalog.
+
+**Never:** no journal (`docs/journal-format-v1.md`, writers, `session=16hex`, `session_start`/`first_frame`, E01-REQ-109 behaviour); no app version bump, new dependency, E02/E01 1.9 work or protocol changes beyond v2.1; do not edit the ticket or planning artifacts outside this plan; never derive the id from the pair record, telemetry, `time_sync`, a clock or a local counter; never push to `main`.
+
+## I/O & Edge-Case Matrix
+
+| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
+|----|----------|--------------|---------------------------|----------------|
+| E01-REQ-17 | REGISTRY | `SCHEMA-v2.md` + `FrameType` | exactly 11 types; `ride_session` `0x22`, CONTROL, 12 bytes; schema v2.1; no `0x30`–`0x32` | registry test fails on drift |
+| E01-REQ-17 | ENCODE_DECODE | id `0`, `0xFFFF_FFFF_FFFF_FFFF`, golden id | header `0x21`, little-endian payload, vector 18 byte-for-byte, always 12 bytes | malformed length is `Malformed` |
+| E01-REQ-17 | COMPAT | v2.0 receiver gets `ride_session`; v2.1 receiver gets v2.0 frames | v2.0 drops as `UnknownType` + `unknown_type`; v2.1 reads both; 17 v2.0 vectors pass | no exception |
+| E01-REQ-17 | NEGOTIATION | v2.0/v2.0, v2.0/v2.1, v2.1/v2.1 ranges | effective 2.0, 2.0, 2.1; v2.0 peer receives no `ride_session`; hello still 19 bytes | incompatible state unchanged |
+| E01-REQ-108 | RIDE_START | confirmed identity + live link + negotiated hello | random id generated once (injected generator); `ride_session` queued after identity and before first `telemetry` | nothing before identity or `Live` |
+| E01-REQ-108 | RECONNECT | mid-ride new `Live` link | same id; `ride_session(current)` before duplicate `telemetry`/`position`; no new `session_start` | no id when v2.0 peer |
+| E01-REQ-108 | NEW_RIDE | cold primary; new ride on same link; `start` while active; `end` | new random id on new ride/cold start; active `start` creates nothing; `end` closes; old id not reused | — |
+| E01-REQ-108 | REFUSAL | CONTROL enqueue rejected; repeat same value | pending stays and retries on next tick/link; repeated value is a no-op; CONTROL not displaced by STREAM/EVENT | retried, never lost |
+| E01-REQ-108 | COMPANION | cold-started companion gets `ride_session`; v2.0 primary sends none | companion adopts and exposes same id; without id streams and displays, invents none | no id derived |
+| INV-2, E01-INV-3 | PURITY_SIZES | protocol sources, hello, ten v2.0 lengths | no Android/random/clock/I/O; hello 19 bytes; lengths unchanged; no cipher | purity scanner green |
+
+</frozen-after-approval>
+
+## Code Map
+
+- `protocol/SCHEMA-v2.md` — canonical registry: bump to schema 2.1, 11 rows, `ride_session` section, version/hello wording.
+- `protocol/src/main/kotlin/com/velocompanion/protocol/Version.kt` — add `V2_1`; `VersionRange`/`VersionNegotiation` already give effective 2.0 for 2.0..2.1 × 2.0..2.0.
+- `protocol/.../FrameType.kt` — add `RIDE_SESSION(0x22, "ride_session", 12, 12, false)`; keep `RETIRED_CODES`.
+- `protocol/.../payload/RideSessionPayload.kt` + `ByteIo.kt` — new `sessionId: ULong`, `[u64]` LE; add `putU64`/`getU64`.
+- `protocol/.../Frame.kt` — require `RideSessionPayload` carries minor ≥ 1; default version stays `V2_0`.
+- `protocol/.../FrameCodec.kt` — decode `RIDE_SESSION` to the new payload; counters/reachability unchanged.
+- `protocol/src/test/.../GoldenVectors.kt`, `TestFrames.kt`, `GoldenVectorTest.kt`, `SchemaRegistryTest.kt`, `CodecContractTest.kt` — V18, 18-vector set, 11-type registry, round-trip/LE/compat/negotiation tests; keep V01–V17 literals untouched.
+- `primary/.../pairing/PairingCoordinator.kt` — `helloFrame` range 2.0..2.1, `LOCAL_RANGE` 2.0..2.1, store negotiated version from companion `hello`, expose `negotiatedVersion`/`peerSupportsRideSession`, gate `ride_session` by confirmed identity.
+- `primary/.../session/RideSessionAnnouncer.kt` — new pure id/announcement state: generate on start, resend on new live, pending on refused enqueue, no-op repeat, clear on end.
+- `primary/.../session/RideSessionController.kt` — new pure session driver owning `RideStreamer`: start/new id/announce, reconnect resend+duplicate, retries, end; injected clock/metrics/scope/seq/enqueue/newSessionId.
+- `primary/.../app/PrimaryPairingGraph.kt` — construct `SecureRandom`-backed generator, wire controller, require negotiated hello before stream start/duplicate, trigger sync on companion hello and tick, stop/start service, clear id on end/forget, link-loss resets duplicate target.
+- `primary/.../ble/FrameQueue.kt` — `RIDE_SESSION` is CONTROL; update canonical class test.
+- `companion/.../pairing/PairingClient.kt` — `helloFrame`/`LOCAL_RANGE` 2.0..2.1, expose `negotiatedVersion`.
+- `companion/.../ride/CompanionRideFeed.kt` — decode `RideSessionPayload`, expose `adoptedSessionId: StateFlow<ULong?>`, same-value no-op, never invent.
+- `companion/.../ble/FrameQueue.kt` — `RIDE_SESSION` is CONTROL; update canonical class test.
+- Tests in `primary/src/test/...` and `companion/src/test/...` — announcer/controller loopback, hello negotiation, adoption, queue classification, existing tests updated for 11-type registry and hello range.
+- `build-logic/.../ProtocolPurityTask.kt` — no change; purity must stay green as proof no randomness/clock/crypto entered `:protocol`.
+
+## Tasks & Acceptance
+
+**Execution:**
+- [x] `protocol/SCHEMA-v2.md` + `Version.kt` + `FrameType.kt` + new `RideSessionPayload.kt`/`ByteIo.kt` + `Frame.kt` + `FrameCodec.kt` — additive v2.1 contract, 12-byte frame, `0x21` version rule — single source of truth.
+- [x] Protocol tests: add V18 and update counts/registry assertions; add round-trip for 0/max id, little-endian layout, v2.0-receiver drop, v2.1 cross-version decode, hello range negotiation — prove compatibility matrix without a device.
+- [x] `primary/.../RideSessionAnnouncer.kt` + `RideSessionController.kt` + `PrimaryPairingGraph.kt` — generate id once per ride with injected generator, announce before telemetry/duplicate, retry refusal, no id before readiness, new id after end/cold start, keep across reconnect — E01-REQ-108.
+- [x] `PairingCoordinator.kt` + companion `PairingClient.kt` — advertise 2.0..2.1; record negotiated version; only 2.1 peer triggers announcement; update hello tests.
+- [x] `primary/.../ble/FrameQueue.kt` + `companion/.../ble/FrameQueue.kt` and their canonical class tests — 6 CONTROL + 3 EVENT + 2 STREAM; `ride_session` not displaced.
+- [x] `companion/.../ride/CompanionRideFeed.kt` — adopt and expose the id, same-value no-op, v2.0 no-id display path — E01-REQ-108 companion row.
+- [x] JVM loopback tests (primary session controller over `loopbackPair`, companion feed adoption) — start order, reconnect, companion cold start, new ride, refusal retry, v2.0 peer.
+- [x] Run the full verification through `gradlew.bat`, then commit plan and change, push branch, open PR; no merge.
+
+**Acceptance Criteria:**
+- E01-REQ-17: WHEN the protocol contract is read or a `ride_session` is encoded/decoded, the schema shall expose exactly eleven types with `ride_session` type `0x22`, version `0x21`, fixed 12 bytes, CONTROL, and the eighteenth golden vector shall match byte-for-byte.
+- E01-REQ-17: WHEN a v2.0 receiver gets `0x22`, it shall drop it as `UnknownType` with the counter; a v2.1 receiver shall decode v2.0 and v2.1 frames; the 17 v2.0 vectors shall remain valid.
+- E01-REQ-108: WHEN a ride session starts, `primary` shall generate one random 64-bit id and send `ride_session` after identity/live and before the first telemetry; WHEN the link returns mid-ride it shall resend the same id before the duplicate telemetry/position.
+- E01-REQ-108: WHEN a new ride or cold-started primary begins, a new random id shall be generated; an active `ride_control(start)` shall create none; `ride_control(end)` shall close the session; a refused CONTROL enqueue shall stay pending and retry.
+- E01-REQ-108: WHEN the companion receives `ride_session`, it shall expose that id for story 1.9; without one it shall stream and display without inventing an id.
+- INV-2, INV-20, E01-INV-3: hello shall stay 19 bytes and advertise 2.0..2.1; the ten v2.0 layout/lengths shall stay unchanged; `:protocol` shall stay pure with no cipher or app key.
+
+## Implementation Notes
+
+- 2026-12-16 — headless end-to-end build on `feat/e01-s11-ride-session-frame` from `a7b80581349049101c8de2e34ae733cae0d8cfe1`; the ticket is `hitl: false` and the delegated request authorized the full workflow, so no checkpoint waited for a human.
+- 2026-12-16 — protocol: schema v2.1 with `V2_1`, `RIDE_SESSION(0x22, ride_session, 12, 12)`, `RideSessionPayload(sessionId: ULong)` (`[u64]` little-endian via `putU64`/`getU64`), 11-row registry, V18 literal `21220b00efcdab8967452301`, and 18-vector set. V01–V17 literals untouched. `Frame` rejects a `ride_session` below minor 1; the decoder maps that inconsistent wire case to `Malformed` instead of letting the invariant throw.
+- 2026-12-16 — primary: `RideSessionAnnouncer` owns id/pending state; `RideSessionController` owns the streamer + id + announcement order (the graph feeds it `SecureRandom` in app code); `PrimaryPairingGraph` now waits for a compatible companion `hello` before starting/duplicating the stream, announces before telemetry and duplicate, and gates ordinary ticks with `isStreamingOn(link)` so they cannot overtake a reconnect announcement. `HelloRateLimiter.reset()` on link reset makes `hello` possible again inside 5 s; ids already issued in the process are redrawn.
+- 2026-12-16 — companion: `PairingClient` advertises 2.0..2.1 and exposes the negotiated version; `CompanionRideFeed` adopts `RideSessionPayload` into `adoptedSessionId`, same-value is a no-op, v2.0 leaves it `null` while the ride displays. No journal code or format was added.
+- 2026-12-16 — observed verification: `.\gradlew.bat :protocol:test --rerun-tasks` = BUILD SUCCESSFUL with 18 golden vectors, 11-type registry and compatibility tests; `.\gradlew.bat test check lint assembleDebug assembleRelease` = BUILD SUCCESSFUL (204 tasks; includes `checkProtocolPurity`, platform guards, app copy parity, both app unit tests, lint and both APK pairs). `:primary:test` and `:companion:test` included the new announcer/controller/loopback/adoption/queue tests.
+- 2026-12-16 — clean checkout: a detached `git worktree` at baseline `a7b8058` with the same changed/untracked source files copied in and `local.properties` copied only for the build ran `.\gradlew.bat test assembleDebug assembleRelease` = BUILD SUCCESSFUL in 22 s (188 tasks; tests restored from the Gradle build cache); four APKs were produced and the worktree was removed after a long-path cleanup. The 17 v2.0 literals and both app builds remained green.
+- 2026-12-16 — independent quick review lens was not launched: subagents are unavailable at this delegation depth. A standalone prompt with the plan, `context:` files, AGENTS.md and the full diff inlined was written beside this plan as `story-e01-s11-ride-session-frame-plan.quick.md` for a fresh session; self-review is recorded below.
+
+## Plan Change Log
+
+## Review Triage Log
+
+- 2026-12-16 — self-review (quick lens prompt applied by inspection; no subagent available at this delegation depth):
+  - `medium` → patch: `FrameCodec.decode` would have constructed a `ride_session` `Frame` at wire version `0x20`, letting the new `Frame` invariant throw into the GATT callback. Added a codec `Malformed` guard before construction and a regression test (`RideSessionCompatibilityTest`).
+  - `medium` → patch: the 5 s `HelloRateLimiter` could suppress the companion `hello` on a reconnect inside 5 s, and the new negotiation gate would then delay the announcement/duplicate until another link. Added `HelloRateLimiter.reset()` on link reset in both pairing state machines plus protocol and app tests.
+  - `medium` → patch: regular 1 Hz streamer ticks could overtake `ride_session` on a reconnected link between identity confirmation and the companion `hello`, because the streamer stays active across link loss. Added `RideSessionController.isStreamingOn(link)` and gated `onStreamFrame` on it; a controller test covers the link transition.
+  - `low` → patch: a generator repeat could reuse a `sessionId` within the process. Added a bounded redraw guard via `issuedIds` and a unit test.
+  - `low` → patch: the same-link retry called `flush()` even when the peer had negotiated v2.0. It now flushes only with 2.1 support; the v2.0 controller test stays green.
+  - `maybe-false` → not changed: the primary graph sends through its pre-existing FIFO `Channel` rather than `FrameQueue`; the new `ride_session` is enqueued before telemetry/duplicate by the controller and the queue classification is covered by both apps' `FrameQueueTest`. Wiring the whole outbound path through the priority queue is pre-existing work outside this story — no code patch; re-open if the orchestrator wants that integration in this PR.
+
+## Design Notes
+
+The `sessionId` is generated in the app layer, never in `:protocol`: the primary graph wires a `SecureRandom`-backed `() -> ULong` into the controller, tests inject a sequence. Generation happens on the real streamer start; the controller holds the id across link loss/reconnect, and clears it only on end so a new ride always gets a fresh value. A new live link triggers `requestAnnouncement()` + `flush()` before `duplicateNow()`, and a new session triggers it before `streamer.start()`; a refused enqueue leaves the pending flag set and the next sync tick retries the same frame. The companion feed is the adoption point (`adoptedSessionId`) so story 1.9 can key journal lines without any derivation.
+
+## Verification
+
+**Commands:**
+- `.\gradlew.bat :protocol:test --rerun-tasks` — 18 golden vectors, 11-type registry, compat/negotiator tests green.
+- `.\gradlew.bat test` — all JVM tests (protocol, primary, companion) green.
+- `.\gradlew.bat check` — includes `checkProtocolPurity`, platform guards, app copy parity and tests.
+- `.\gradlew.bat lint` — green.
+- `.\gradlew.bat assembleDebug` and `.\gradlew.bat assembleRelease` — both app pairs build.
+- Clean checkout/worktree at the final commit (local.properties copied only for the build, removed after): `.\gradlew.bat test assembleDebug assembleRelease` — green with 17 v2.0 vectors still valid and no stale generated files.
+- Source greps: `protocol/src/main` has no `android.`/random/clock; no `ride_session` journal formatting outside the protocol adoption; `hello` range literals only 2.0..2.1.
diff --git "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty" b/companion/src/test/kotlin/com/velocompanion/companion/ride/CompanionRideSessionAdoptionTest.kt
index e69de29..69d6f95 100644
--- "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty"
+++ b/companion/src/test/kotlin/com/velocompanion/companion/ride/CompanionRideSessionAdoptionTest.kt
@@ -0,0 +1,116 @@
+package com.velocompanion.companion.ride
+
+import com.velocompanion.protocol.DecodeResult
+import com.velocompanion.protocol.Frame
+import com.velocompanion.protocol.FrameCodec
+import com.velocompanion.protocol.Version
+import com.velocompanion.protocol.payload.RideSessionPayload
+import com.velocompanion.protocol.payload.TelemetryPayload
+import kotlinx.coroutines.ExperimentalCoroutinesApi
+import kotlinx.coroutines.launch
+import kotlinx.coroutines.test.UnconfinedTestDispatcher
+import kotlinx.coroutines.test.runCurrent
+import kotlinx.coroutines.test.runTest
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertIs
+import kotlin.test.assertNull
+
+/**
+ * Companion adoption point for the primary's `sessionId` (E01-REQ-108,
+ * ADR-015): the id comes only from `ride_session`, the same value repeated is
+ * a no-op, a different value replaces it, and a v2.0 primary leaves it absent
+ * while the ride keeps displaying. Journal writers are story 1.9.
+ */
+@OptIn(ExperimentalCoroutinesApi::class)
+class CompanionRideSessionAdoptionTest {
+
+    @Test
+    fun `ride_session is decoded and exposes the primary id`() {
+        val feed = CompanionRideFeed()
+        val wire = FrameCodec.encode(rideSession(id = 0x0123_4567_89AB_CDEFuL))
+        val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(wire))
+
+        assertNull(feed.adoptedSessionId.value)
+        feed.onFrame(decoded.frame)
+
+        assertEquals(0x0123_4567_89AB_CDEFuL, feed.adoptedSessionId.value)
+        assertEquals(CompanionSessionState.None, feed.sessionState.value, "ride_session alone opens no ride")
+        assertEquals(12, wire.size)
+        assertEquals(0x21, wire[0].toInt() and 0xFF)
+    }
+
+    @Test
+    fun `a repeated id is a no-op and a different id replaces it`() = runTest {
+        val feed = CompanionRideFeed()
+        val seen = mutableListOf<ULong?>()
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
+            feed.adoptedSessionId.collect { seen += it }
+        }
+        runCurrent()
+        seen.clear()
+
+        feed.onFrame(rideSession(id = 7uL))
+        runCurrent()
+        assertEquals(listOf<ULong?>(7uL), seen)
+
+        feed.onFrame(rideSession(id = 7uL))
+        runCurrent()
+        assertEquals(listOf<ULong?>(7uL), seen, "the same value emits no new state")
+
+        feed.onFrame(rideSession(id = 8uL))
+        runCurrent()
+        assertEquals(listOf<ULong?>(7uL, 8uL), seen)
+        assertEquals(8uL, feed.adoptedSessionId.value)
+    }
+
+    @Test
+    fun `a v2 0 primary sends no id and the ride still displays without one`() = runTest {
+        val feed = CompanionRideFeed()
+        val received = mutableListOf<TelemetryFrame>()
+        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
+            feed.telemetry.collect { received += it }
+        }
+
+        feed.onFrame(telemetry(seq = 1))
+        runCurrent()
+
+        assertNull(feed.adoptedSessionId.value, "the companion never invents an id")
+        assertEquals(CompanionSessionState.Live, feed.sessionState.value)
+        assertEquals(1, received.size, "the screen still gets the ride")
+        assertEquals(36, received.single().speedKmh)
+    }
+
+    @Test
+    fun `a cold started companion adopts the same id on the next live link`() {
+        val firstProcess = CompanionRideFeed()
+        firstProcess.onFrame(rideSession(id = 4242uL))
+        assertEquals(4242uL, firstProcess.adoptedSessionId.value)
+
+        val coldProcess = CompanionRideFeed()
+        assertNull(coldProcess.adoptedSessionId.value, "nothing survives in the process")
+        coldProcess.onFrame(rideSession(id = 4242uL))
+        assertEquals(4242uL, coldProcess.adoptedSessionId.value)
+        assertEquals(firstProcess.adoptedSessionId.value, coldProcess.adoptedSessionId.value)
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
+}
diff --git "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty" b/primary/src/main/kotlin/com/velocompanion/primary/session/RideSessionAnnouncer.kt
index e69de29..a870332 100644
--- "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty"
+++ b/primary/src/main/kotlin/com/velocompanion/primary/session/RideSessionAnnouncer.kt
@@ -0,0 +1,106 @@
+package com.velocompanion.primary.session
+
+import com.velocompanion.protocol.Frame
+import com.velocompanion.protocol.Version
+import com.velocompanion.protocol.payload.RideSessionPayload
+
+/**
+ * Owns the per-ride 64-bit `sessionId` of `primary` and its `ride_session`
+ * announcement (E01-REQ-108, ADR-015).
+ *
+ * The random value itself is injected ([newSessionId]); this class only decides
+ * when a new id is created, when the current one is announced again, and what
+ * happens when the CONTROL queue refuses the frame. A refused announcement
+ * stays pending and is retried by the next [flush] — the link-state/tick
+ * retry ADR-004 prescribes — while a repeated flush with nothing pending is a
+ * no-op. The old id is dropped on [endSession], so the next ride starts with a
+ * fresh value from the generator.
+ */
+class RideSessionAnnouncer(
+    private val newSessionId: () -> ULong,
+    private val nextSeq: () -> Int,
+    private val enqueue: (Frame) -> Boolean,
+) {
+
+    private var sessionId: ULong? = null
+    private var active: Boolean = false
+    private var announcementPending: Boolean = false
+
+    /** Ids already issued in this process: a later ride never reuses one (ADR-015). */
+    private val issuedIds: MutableSet<ULong> = mutableSetOf()
+
+    /** The id of the open ride, or `null` when no ride session is active. */
+    val currentSessionId: ULong? get() = sessionId
+
+    /** `true` while a ride session is open; a repeated start does not create a new id. */
+    val isSessionActive: Boolean get() = active
+
+    /** `true` while an announcement was requested but not yet accepted by the queue. */
+    val hasPendingAnnouncement: Boolean get() = announcementPending
+
+    /**
+     * Open a new ride session and generate its id once. Calling this while a
+     * session is already active returns the existing id and creates nothing.
+     */
+    @Synchronized
+    fun startSession(): ULong {
+        if (active) return checkNotNull(sessionId) { "an active session always has an id" }
+        val generated = generateFresh()
+        sessionId = generated
+        active = true
+        announcementPending = false
+        return generated
+    }
+
+    /**
+     * Draw from the injected generator until the id was never issued in this
+     * process. The generator is random in production; the loop only protects
+     * the "never reused within the process" rule against a repeat.
+     */
+    private fun generateFresh(): ULong {
+        repeat(MAX_ID_DRAW_ATTEMPTS) {
+            val candidate = newSessionId()
+            if (issuedIds.add(candidate)) return candidate
+        }
+        error("session id generator repeated $MAX_ID_DRAW_ATTEMPTS ids")
+    }
+
+    /** Ask for a `ride_session` with the current id; repeated requests collapse into one. */
+    @Synchronized
+    fun requestAnnouncement(): Boolean {
+        if (!active) return false
+        announcementPending = true
+        return true
+    }
+
+    /**
+     * Try to enqueue the pending announcement. Returns `true` when nothing is
+     * pending or the queue accepted it; `false` leaves it pending for a retry.
+     */
+    @Synchronized
+    fun flush(): Boolean {
+        if (!announcementPending) return true
+        val id = sessionId ?: return false
+        val frame = Frame(
+            version = Version.V2_1,
+            seq = nextSeq(),
+            payload = RideSessionPayload(sessionId = id),
+        )
+        val accepted = enqueue(frame)
+        if (accepted) announcementPending = false
+        return accepted
+    }
+
+    /** Close the ride: the old id is never reused, and a pending announcement is dropped. */
+    @Synchronized
+    fun endSession() {
+        active = false
+        sessionId = null
+        announcementPending = false
+    }
+
+    private companion object {
+        /** Enough draws for a 64-bit random id without hiding a broken generator forever. */
+        const val MAX_ID_DRAW_ATTEMPTS: Int = 16
+    }
+}
diff --git "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty" b/primary/src/main/kotlin/com/velocompanion/primary/session/RideSessionController.kt
index e69de29..f191c20 100644
--- "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty"
+++ b/primary/src/main/kotlin/com/velocompanion/primary/session/RideSessionController.kt
@@ -0,0 +1,154 @@
+package com.velocompanion.primary.session
+
+import com.velocompanion.primary.platform.MonotonicClock
+import com.velocompanion.protocol.Frame
+import kotlinx.coroutines.CoroutineScope
+
+/** What a call to [RideSessionController.sync] did to the ride stream. */
+enum class RideSessionSync {
+
+    /** Nothing changed: the session is already streaming on this link or is not ready. */
+    None,
+
+    /** A new ride session started with a new id. */
+    Started,
+
+    /** The same ride was restored on a new link with the immediate duplicate. */
+    Duplicated,
+}
+
+/**
+ * Pure ride-session lifecycle for `primary` (E01-REQ-63..67, E01-REQ-108,
+ * ADR-015): one id per ride, the 1 Hz [RideStreamer], the reconnect duplicate
+ * and the ordering of `ride_session` before the first telemetry and before the
+ * duplicate.
+ *
+ * The Android graph only supplies the seams: the injectable id generator, the
+ * shared frame sequence counter, the stream sender and the CONTROL enqueue that
+ * returns whether the queue accepted the frame. The class is JVM-testable over
+ * a loopback transport without a device.
+ *
+ * `ready` means the identity is confirmed, the link is `Live` and the peer's
+ * `hello` has negotiated a compatible schema; until then neither a session nor
+ * a frame starts. `peerSupportsRideSession` is effective version 2.1; with a
+ * v2.0 peer the stream runs and the id is still generated for `primary`'s own
+ * use, but no `ride_session` is queued.
+ */
+class RideSessionController(
+    scope: CoroutineScope,
+    private val clock: MonotonicClock,
+    metrics: RideMetricsEngine,
+    nextSeq: () -> Int,
+    private val sendStream: (Frame) -> Unit,
+    private val enqueueAnnouncement: (Frame) -> Boolean,
+    private val newSessionId: () -> ULong,
+    tickMillis: Long = RideStreamer.TICK_MILLIS,
+) {
+
+    private val streamer = RideStreamer(
+        scope = scope,
+        clock = clock,
+        metrics = metrics,
+        nextSeq = nextSeq,
+        send = sendStream,
+        tickMillis = tickMillis,
+    )
+
+    private val announcer = RideSessionAnnouncer(
+        newSessionId = newSessionId,
+        nextSeq = nextSeq,
+        enqueue = enqueueAnnouncement,
+    )
+
+    private var rideEnded: Boolean = false
+    private var streamedLink: Any? = null
+
+    /** `true` while the ride stream is live. */
+    val isActive: Boolean get() = streamer.isActive
+
+    /**
+     * `true` when the streamer is active and its current link is [link]'s true
+     * identity, i.e. [sync] already announced/deduplicated on that link. The
+     * graph uses this to stop ordinary 1 Hz ticks from overtaking `ride_session`
+     * while a reconnect is still waiting for the peer `hello`.
+     */
+    @Synchronized
+    fun isStreamingOn(link: Any): Boolean = streamer.isActive && streamedLink === link
+
+    /** The id of the open ride, or `null` when none is open. */
+    val currentSessionId: ULong? get() = announcer.currentSessionId
+
+    /** `true` while a `ride_session` waits for the CONTROL queue to accept it. */
+    val hasPendingAnnouncement: Boolean get() = announcer.hasPendingAnnouncement
+
+    /**
+     * Bring the stream in step with the current link facts (called on `Live`,
+     * on a compatible `hello` and on the identity tick).
+     *
+     * A new session creates the id and queues `ride_session` before the
+     * streamer's first telemetry; a new live link of an existing session queues
+     * the same id before the reconnect duplicate. A refused announcement leaves
+     * the pending flag set, so the next tick tries again. An already ended ride
+     * is not restarted until [onStartRequested].
+     */
+    @Synchronized
+    fun sync(
+        nowMillis: Long,
+        link: Any,
+        ready: Boolean,
+        peerSupportsRideSession: Boolean,
+    ): RideSessionSync {
+        if (!ready || rideEnded) return RideSessionSync.None
+
+        if (streamer.isActive) {
+            if (streamedLink !== link) {
+                streamedLink = link
+                if (peerSupportsRideSession) {
+                    announcer.requestAnnouncement()
+                    announcer.flush()
+                }
+                streamer.duplicateNow(nowMillis, gapBefore = true)
+                return RideSessionSync.Duplicated
+            }
+            if (peerSupportsRideSession) {
+                announcer.flush()
+            }
+            return RideSessionSync.None
+        }
+
+        streamedLink = link
+        announcer.startSession()
+        if (peerSupportsRideSession) {
+            announcer.requestAnnouncement()
+            announcer.flush()
+        }
+        streamer.start(nowMillis)
+        return RideSessionSync.Started
+    }
+
+    /** The link dropped: the session and its id survive, the next `Live` duplicates. */
+    @Synchronized
+    fun onLinkLost() {
+        streamedLink = null
+    }
+
+    /** `ride_control(start)` or a fresh pair: a finished ride may open again. */
+    @Synchronized
+    fun onStartRequested() {
+        rideEnded = false
+    }
+
+    /**
+     * End the ride: queue the outgoing `ride_control(end)` before stopping the
+     * stream when [notifyPeer], close the id and refuse to start by itself.
+     */
+    @Synchronized
+    fun end(notifyPeer: Boolean, nowMillis: Long = clock.nowMillis()) {
+        rideEnded = true
+        streamedLink = null
+        if (streamer.isActive) {
+            streamer.end(notifyPeer = notifyPeer, nowMillis = nowMillis)
+        }
+        announcer.endSession()
+    }
+}
diff --git "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty" b/primary/src/test/kotlin/com/velocompanion/primary/session/RideSessionAnnouncerTest.kt
index e69de29..fdd85ff 100644
--- "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty"
+++ b/primary/src/test/kotlin/com/velocompanion/primary/session/RideSessionAnnouncerTest.kt
@@ -0,0 +1,180 @@
+package com.velocompanion.primary.session
+
+import com.velocompanion.protocol.Frame
+import com.velocompanion.protocol.FrameCodec
+import com.velocompanion.protocol.FrameType
+import com.velocompanion.protocol.Version
+import com.velocompanion.protocol.payload.RideSessionPayload
+import org.junit.Test
+import kotlin.test.assertEquals
+import kotlin.test.assertFalse
+import kotlin.test.assertNotEquals
+import kotlin.test.assertNull
+import kotlin.test.assertTrue
+
+/**
+ * Unit contract of the per-ride id and announcement state (E01-REQ-108,
+ * ADR-015): generation once, a fresh id after the ride ends, CONTROL frame
+ * shape, pending retry after a refused enqueue and no-op repeats.
+ */
+class RideSessionAnnouncerTest {
+
+    @Test
+    fun `a session generates its id once and a repeated start keeps it`() {
+        var calls = 0
+        val announcer = RideSessionAnnouncer(
+            newSessionId = {
+                calls++
+                5uL
+            },
+            nextSeq = { 0 },
+            enqueue = { true },
+        )
+
+        assertEquals(5uL, announcer.startSession())
+        assertEquals(5uL, announcer.startSession())
+        assertEquals(1, calls)
+        assertTrue(announcer.isSessionActive)
+        assertEquals(5uL, announcer.currentSessionId)
+    }
+
+    @Test
+    fun `a new ride after end gets a new generated id and the old one is gone`() {
+        val ids = ArrayDeque(listOf(1uL, 2uL))
+        val announcer = RideSessionAnnouncer(
+            newSessionId = { ids.removeFirst() },
+            nextSeq = { 0 },
+            enqueue = { true },
+        )
+
+        assertEquals(1uL, announcer.startSession())
+        announcer.endSession()
+        assertFalse(announcer.isSessionActive)
+        assertNull(announcer.currentSessionId)
+
+        assertEquals(2uL, announcer.startSession())
+        assertNotEquals(1uL, announcer.currentSessionId)
+    }
+
+    @Test
+    fun `an id already issued in this process is redrawn instead of reused`() {
+        val ids = ArrayDeque(listOf(1uL, 1uL, 2uL))
+        var draws = 0
+        val announcer = RideSessionAnnouncer(
+            newSessionId = {
+                draws++
+                ids.removeFirst()
+            },
+            nextSeq = { 0 },
+            enqueue = { true },
+        )
+
+        assertEquals(1uL, announcer.startSession())
+        announcer.endSession()
+        assertEquals(2uL, announcer.startSession())
+        assertEquals(3, draws, "the repeated first draw was rejected")
+    }
+
+    @Test
+    fun `flush queues a 12 byte schema 2 1 ride_session and clears pending`() {
+        val enqueued = mutableListOf<Frame>()
+        val announcer = RideSessionAnnouncer(
+            newSessionId = { 0x0123_4567_89AB_CDEFuL },
+            nextSeq = { 11 },
+            enqueue = { frame ->
+                enqueued += frame
+                true
+            },
+        )
+        announcer.startSession()
+
+        assertTrue(announcer.requestAnnouncement())
+        assertTrue(announcer.flush())
+        assertFalse(announcer.hasPendingAnnouncement)
+        val frame = enqueued.single()
+        assertEquals(FrameType.RIDE_SESSION, frame.type)
+        assertEquals(Version.V2_1, frame.version)
+        assertEquals(11, frame.seq)
+        assertEquals(0x0123_4567_89AB_CDEFuL, (frame.payload as RideSessionPayload).sessionId)
+        assertEquals("21220b00efcdab8967452301", FrameCodec.encode(frame).joinToString("") {
+            "%02x".format(it.toInt() and 0xFF)
+        })
+
+        assertTrue(announcer.flush(), "nothing pending is a successful no-op")
+        assertEquals(1, enqueued.size, "a repeated flush does not queue the same value again")
+    }
+
+    @Test
+    fun `a refused enqueue keeps the announcement pending for retry`() {
+        val enqueued = mutableListOf<Frame>()
+        var attempts = 0
+        val announcer = RideSessionAnnouncer(
+            newSessionId = { 42uL },
+            nextSeq = { 1 },
+            enqueue = { frame ->
+                attempts++
+                if (attempts == 1) {
+                    false
+                } else {
+                    enqueued += frame
+                    true
+                }
+            },
+        )
+        announcer.startSession()
+        announcer.requestAnnouncement()
+
+        assertFalse(announcer.flush())
+        assertTrue(announcer.hasPendingAnnouncement)
+        assertTrue(enqueued.isEmpty())
+
+        assertTrue(announcer.flush())
+        assertFalse(announcer.hasPendingAnnouncement)
+        assertEquals(2, attempts)
+        assertEquals(42uL, (enqueued.single().payload as RideSessionPayload).sessionId)
+    }
+
+    @Test
+    fun `repeated requests before flush collapse into one frame`() {
+        val enqueued = mutableListOf<Frame>()
+        val announcer = RideSessionAnnouncer(
+            newSessionId = { 7uL },
+            nextSeq = { 3 },
+            enqueue = { frame ->
+                enqueued += frame
+                true
+            },
+        )
+        announcer.startSession()
+
+        assertTrue(announcer.requestAnnouncement())
+        assertTrue(announcer.requestAnnouncement())
+        assertTrue(announcer.flush())
+
+        assertEquals(1, enqueued.size)
+        assertEquals(7uL, (enqueued.single().payload as RideSessionPayload).sessionId)
+    }
+
+    @Test
+    fun `requesting before a session and ending with a pending frame queue nothing`() {
+        val enqueued = mutableListOf<Frame>()
+        val announcer = RideSessionAnnouncer(
+            newSessionId = { 9uL },
+            nextSeq = { 0 },
+            enqueue = { frame ->
+                enqueued += frame
+                true
+            },
+        )
+
+        assertFalse(announcer.requestAnnouncement())
+        announcer.startSession()
+        assertTrue(announcer.requestAnnouncement())
+        announcer.endSession()
+        assertFalse(announcer.hasPendingAnnouncement)
+
+        assertTrue(announcer.flush())
+        assertFalse(announcer.requestAnnouncement())
+        assertTrue(enqueued.isEmpty(), "ending the ride drops the pending announcement")
+    }
+}
diff --git "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty" b/primary/src/test/kotlin/com/velocompanion/primary/session/RideSessionControllerTest.kt
index e69de29..868dcc2 100644
--- "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty"
+++ b/primary/src/test/kotlin/com/velocompanion/primary/session/RideSessionControllerTest.kt
@@ -0,0 +1,340 @@
+package com.velocompanion.primary.session
+
+import com.velocompanion.primary.ble.loopbackPair
+import com.velocompanion.primary.location.PositionFix
+import com.velocompanion.primary.location.PositionSource
+import com.velocompanion.primary.platform.MonotonicClock
+import com.velocompanion.protocol.Frame
+import com.velocompanion.protocol.FrameCodec
+import com.velocompanion.protocol.FrameType
+import com.velocompanion.protocol.payload.RideSessionPayload
+import kotlinx.coroutines.ExperimentalCoroutinesApi
+import kotlinx.coroutines.channels.Channel
+import kotlinx.coroutines.launch
+import kotlinx.coroutines.test.TestCoroutineScheduler
+import kotlinx.coroutines.test.TestScope
+import kotlinx.coroutines.test.UnconfinedTestDispatcher
+import kotlinx.coroutines.test.runCurrent
+import kotlinx.coroutines.test.runTest
+import org.junit.Test
+import kotlin.random.Random
+import kotlin.test.assertEquals
+import kotlin.test.assertFalse
+import kotlin.test.assertNotEquals
+import kotlin.test.assertNull
+import kotlin.test.assertTrue
+
+/**
+ * Ride-session id and announcement ordering on the JVM (E01-REQ-108,
+ * ADR-015): one id per ride, `ride_session` before the first telemetry and
+ * before the reconnect duplicate, same id across reconnect and companion cold
+ * start, new id on a new ride, and a refused CONTROL enqueue retried.
+ */
+@OptIn(ExperimentalCoroutinesApi::class)
+class RideSessionControllerTest {
+
+    @Test
+    fun `a refused ride_session stays pending and retries on the next tick`() = runTest {
+        val frames = mutableListOf<Frame>()
+        var attempts = 0
+        val harness = harness(
+            enqueueAnnouncement = { frame ->
+                attempts++
+                if (attempts == 1) {
+                    false
+                } else {
+                    frames += frame
+                    true
+                }
+            },
+            sendStream = { frame -> frames += frame },
+        )
+        val link = Any()
+
+        assertEquals(
+            RideSessionSync.Started,
+            harness.controller.sync(0L, link, ready = true, peerSupportsRideSession = true),
+        )
+        runCurrent()
+        assertTrue(harness.controller.hasPendingAnnouncement, "the first enqueue was refused")
+        assertEquals(1, attempts)
+        assertTrue(frames.any { it.type == FrameType.TELEMETRY })
+        assertTrue(frames.none { it.type == FrameType.RIDE_SESSION })
+
+        assertEquals(
+            RideSessionSync.None,
+            harness.controller.sync(100L, link, ready = true, peerSupportsRideSession = true),
+        )
+        runCurrent()
+        assertFalse(harness.controller.hasPendingAnnouncement, "the tick retried and the queue accepted")
+        assertEquals(2, attempts)
+        val announcement = frames.single { it.type == FrameType.RIDE_SESSION }
+        assertEquals(harness.generated.single(), (announcement.payload as RideSessionPayload).sessionId)
+        assertEquals(12, FrameCodec.encode(announcement).size)
+
+        // A repeated sync with nothing pending is a no-op: no second frame.
+        assertEquals(
+            RideSessionSync.None,
+            harness.controller.sync(200L, link, ready = true, peerSupportsRideSession = true),
+        )
+        assertEquals(1, frames.count { it.type == FrameType.RIDE_SESSION })
+        assertEquals(2, attempts)
+    }
+
+    @Test
+    fun `a v2 0 peer gets the stream but no ride_session`() = runTest {
+        val harness = harness()
+
+        assertEquals(
+            RideSessionSync.Started,
+            harness.controller.sync(0L, Any(), ready = true, peerSupportsRideSession = false),
+        )
+        runCurrent()
+
+        assertTrue(harness.frames.none { it.type == FrameType.RIDE_SESSION })
+        assertEquals(FrameType.TELEMETRY, harness.frames.first().type)
+        assertEquals(1, harness.generated.size, "primary still creates its own id")
+        assertEquals(harness.generated.single(), harness.controller.currentSessionId)
+    }
+
+    @Test
+    fun `nothing starts before the allowed conditions are met`() = runTest {
+        val harness = harness()
+        val link = Any()
+
+        assertEquals(
+            RideSessionSync.None,
+            harness.controller.sync(0L, link, ready = false, peerSupportsRideSession = true),
+        )
+        runCurrent()
+
+        assertTrue(harness.frames.isEmpty())
+        assertTrue(harness.generated.isEmpty(), "no id is created before the ride really starts")
+        assertNull(harness.controller.currentSessionId)
+    }
+
+    @Test
+    fun `an active start creates nothing and end closes the ride`() = runTest {
+        val harness = harness()
+        val link = Any()
+        assertEquals(
+            RideSessionSync.Started,
+            harness.controller.sync(0L, link, ready = true, peerSupportsRideSession = true),
+        )
+        runCurrent()
+        val firstId = harness.generated.single()
+
+        harness.controller.onStartRequested()
+        assertEquals(
+            RideSessionSync.None,
+            harness.controller.sync(100L, link, ready = true, peerSupportsRideSession = true),
+        )
+        assertEquals(1, harness.generated.size, "ride_control(start) while active creates no new id")
+        assertEquals(firstId, harness.controller.currentSessionId)
+
+        harness.controller.end(notifyPeer = false, nowMillis = 200L)
+        assertFalse(harness.controller.isActive)
+        assertNull(harness.controller.currentSessionId, "the ride is closed")
+        assertEquals(
+            RideSessionSync.None,
+            harness.controller.sync(300L, link, ready = true, peerSupportsRideSession = true),
+            "an ended ride does not restart by itself",
+        )
+        assertEquals(1, harness.generated.size)
+
+        harness.controller.onStartRequested()
+        harness.frames.clear()
+        assertEquals(
+            RideSessionSync.Started,
+            harness.controller.sync(400L, link, ready = true, peerSupportsRideSession = true),
+        )
+        runCurrent()
+        assertEquals(2, harness.generated.size)
+        assertNotEquals(firstId, harness.generated.last())
+        assertEquals(FrameType.RIDE_SESSION, harness.frames.first().type)
+        assertEquals(harness.generated.last(), (harness.frames.first().payload as RideSessionPayload).sessionId)
+    }
+
+    @Test
+    fun `a cold started controller has no old id and generates a new one`() = runTest {
+        val ids = listOf(11uL, 22uL)
+        val generated = mutableListOf<ULong>()
+        val first = harness(ids = ids, generated = generated)
+        assertEquals(
+            RideSessionSync.Started,
+            first.controller.sync(0L, Any(), ready = true, peerSupportsRideSession = true),
+        )
+        assertEquals(11uL, first.controller.currentSessionId)
+
+        val cold = harness(ids = ids, generated = generated)
+        assertNull(cold.controller.currentSessionId, "nothing is persisted across a process")
+        assertEquals(
+            RideSessionSync.Started,
+            cold.controller.sync(0L, Any(), ready = true, peerSupportsRideSession = true),
+        )
+        assertEquals(22uL, cold.controller.currentSessionId)
+        assertNotEquals(first.controller.currentSessionId, cold.controller.currentSessionId)
+    }
+
+    @Test
+    fun `a new link is not streaming until sync has announced the session`() = runTest {
+        val harness = harness()
+        val link1 = Any()
+        assertEquals(
+            RideSessionSync.Started,
+            harness.controller.sync(0L, link1, ready = true, peerSupportsRideSession = true),
+        )
+        assertTrue(harness.controller.isStreamingOn(link1))
+
+        harness.controller.onLinkLost()
+        assertFalse(harness.controller.isStreamingOn(link1), "the old link is no longer the stream target")
+        val link2 = Any()
+        assertFalse(harness.controller.isStreamingOn(link2), "ticks wait for the hello and sync")
+
+        assertEquals(
+            RideSessionSync.Duplicated,
+            harness.controller.sync(0L, link2, ready = true, peerSupportsRideSession = true),
+        )
+        assertTrue(harness.controller.isStreamingOn(link2), "after the announcement/duplicate the link streams")
+        assertFalse(harness.controller.isStreamingOn(link1))
+    }
+
+    @Test
+    fun `loopback ride announces before telemetry and keeps the id across reconnect and companion cold start`() =
+        runTest {
+            val (primary, companion) = loopbackPair(random = Random(7))
+            val received = mutableListOf<Frame>()
+            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
+                companion.incoming.collect { received += it }
+            }
+            val wire = Channel<Frame>(capacity = Channel.UNLIMITED)
+            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
+                for (frame in wire) primary.send(frame)
+            }
+            val harness = harness(
+                enqueueAnnouncement = { frame -> wire.trySend(frame).isSuccess },
+                sendStream = { frame -> wire.trySend(frame) },
+            )
+            val link1 = Any()
+
+            assertEquals(
+                RideSessionSync.Started,
+                harness.controller.sync(0L, link1, ready = true, peerSupportsRideSession = true),
+            )
+            runCurrent()
+            assertEquals(
+                listOf(FrameType.RIDE_SESSION, FrameType.TELEMETRY, FrameType.POSITION),
+                received.take(3).map { it.type },
+                "ride_session leaves before the first telemetry",
+            )
+            val firstBytes = FrameCodec.encode(received.first())
+            assertEquals(0x21, firstBytes[0].toInt() and 0xFF, "the frame is schema v2.1")
+            assertEquals(12, firstBytes.size, "ride_session is exactly 12 bytes")
+            val id = (received.first().payload as RideSessionPayload).sessionId
+            assertEquals(harness.generated.single(), id)
+            assertEquals(1, harness.generated.size, "the id is created once")
+
+            // ride_control(start) while active: no new id and no second announcement.
+            harness.controller.onStartRequested()
+            assertEquals(
+                RideSessionSync.None,
+                harness.controller.sync(0L, link1, ready = true, peerSupportsRideSession = true),
+            )
+            runCurrent()
+            assertEquals(1, harness.generated.size)
+            assertEquals(1, received.count { it.type == FrameType.RIDE_SESSION })
+
+            // Mid-ride reconnect: same id, announcement before the duplicate pair.
+            received.clear()
+            harness.controller.onLinkLost()
+            assertEquals(
+                RideSessionSync.Duplicated,
+                harness.controller.sync(0L, Any(), ready = true, peerSupportsRideSession = true),
+            )
+            runCurrent()
+            assertEquals(
+                listOf(FrameType.RIDE_SESSION, FrameType.TELEMETRY, FrameType.POSITION),
+                received.take(3).map { it.type },
+                "ride_session precedes the reconnect duplicate",
+            )
+            assertEquals(id, (received.first().payload as RideSessionPayload).sessionId)
+            assertEquals(1, harness.generated.size)
+
+            // Companion cold start mid-ride: the still-alive primary answers the
+            // new live link with the same id before the duplicate.
+            received.clear()
+            harness.controller.onLinkLost()
+            assertEquals(
+                RideSessionSync.Duplicated,
+                harness.controller.sync(0L, Any(), ready = true, peerSupportsRideSession = true),
+            )
+            runCurrent()
+            assertEquals(id, (received.first().payload as RideSessionPayload).sessionId)
+            assertEquals(1, harness.generated.size)
+
+            // New ride on the same link: end, then start again -> a new id.
+            harness.controller.end(notifyPeer = false, nowMillis = 0L)
+            harness.controller.onStartRequested()
+            received.clear()
+            assertEquals(
+                RideSessionSync.Started,
+                harness.controller.sync(1_000L, Any(), ready = true, peerSupportsRideSession = true),
+            )
+            runCurrent()
+            assertEquals(FrameType.RIDE_SESSION, received.first().type)
+            val newId = (received.first().payload as RideSessionPayload).sessionId
+            assertNotEquals(id, newId)
+            assertEquals(harness.generated.last(), newId)
+            assertEquals(2, harness.generated.size)
+        }
+
+    private fun TestScope.harness(
+        ids: List<ULong> = listOf(101uL, 202uL, 303uL),
+        generated: MutableList<ULong> = mutableListOf(),
+        enqueueAnnouncement: ((Frame) -> Boolean)? = null,
+        sendStream: ((Frame) -> Unit)? = null,
+    ): Harness {
+        val frames = mutableListOf<Frame>()
+        val clock = VirtualClock(testScheduler)
+        val metrics = RideMetricsEngine(
+            clock = clock,
+            positionSource = NoFixSource(),
+            battery = BatterySource { 84 },
+        )
+        var seq = 0
+        val enqueue = enqueueAnnouncement ?: { frame ->
+            frames += frame
+            true
+        }
+        val streamSink = sendStream ?: { frame -> frames += frame }
+        val controller = RideSessionController(
+            scope = backgroundScope,
+            clock = clock,
+            metrics = metrics,
+            nextSeq = { seq++ },
+            sendStream = streamSink,
+            enqueueAnnouncement = enqueue,
+            newSessionId = {
+                val id = ids[generated.size]
+                generated += id
+                id
+            },
+        )
+        return Harness(controller, frames, generated)
+    }
+
+    private data class Harness(
+        val controller: RideSessionController,
+        val frames: MutableList<Frame>,
+        val generated: MutableList<ULong>,
+    )
+
+    private class VirtualClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
+        override fun nowMillis(): Long = scheduler.currentTime
+    }
+
+    private class NoFixSource : PositionSource {
+        override fun start(sink: (PositionFix) -> Unit) = Unit
+        override fun stop() = Unit
+    }
+}
diff --git "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty" b/protocol/src/main/kotlin/com/velocompanion/protocol/payload/RideSessionPayload.kt
index e69de29..4b4dcc8 100644
--- "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty"
+++ b/protocol/src/main/kotlin/com/velocompanion/protocol/payload/RideSessionPayload.kt
@@ -0,0 +1,31 @@
+package com.velocompanion.protocol.payload
+
+import com.velocompanion.protocol.FrameType
+
+/**
+ * `ride_session` (`0x22`, schema v2.1) — 12 байт: `[sessionId:u64]`
+ * (ADR-015). Направление — только `primary → companion`.
+ *
+ * Значение — случайное беззнаковое 64-битное число, которое `primary`
+ * генерирует при старте поездки; кадр его только переносит и ничего не
+ * выводит. `:protocol` не знает о случайности, часах или журнале: id приходит
+ * аргументом, байты уходят little-endian.
+ */
+data class RideSessionPayload(val sessionId: ULong) : FramePayload {
+
+    override val frameType: FrameType get() = FrameType.RIDE_SESSION
+
+    override fun encode(): ByteArray = payloadBuffer(PAYLOAD_BYTES).apply {
+        putU64(sessionId)
+    }.array()
+
+    companion object {
+        /** Payload — ровно 8 байт; с заголовком кадр ровно 12 байт. */
+        const val PAYLOAD_BYTES: Int = 8
+
+        fun fromBytes(bytes: ByteArray): RideSessionPayload? {
+            if (bytes.size != PAYLOAD_BYTES) return null
+            return RideSessionPayload(sessionId = payloadReader(bytes).getU64())
+        }
+    }
+}
diff --git "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty" b/protocol/src/test/kotlin/com/velocompanion/protocol/RideSessionCompatibilityTest.kt
index e69de29..30e7cb0 100644
--- "a/C:\\Users\\SASAAF~1\\AppData\\Local\\Temp\\e01-s11-empty"
+++ b/protocol/src/test/kotlin/com/velocompanion/protocol/RideSessionCompatibilityTest.kt
@@ -0,0 +1,180 @@
+package com.velocompanion.protocol
+
+import com.velocompanion.protocol.payload.RideSessionPayload
+import org.junit.Test
+import kotlin.test.assertContentEquals
+import kotlin.test.assertEquals
+import kotlin.test.assertFailsWith
+import kotlin.test.assertIs
+
+/**
+ * v2.1 compatibility for the additive `ride_session` frame (ADR-015): the
+ * eighteen-vector set stays readable by a v2.1 receiver, a receiver that knows
+ * only the ten v2.0 types drops `0x22` as an unknown type, and the hello range
+ * matrix keeps v2.0 peers on effective 2.0.
+ */
+class RideSessionCompatibilityTest {
+
+    @Test
+    fun `ride_session round trips for zero and the maximum id in twelve bytes`() {
+        listOf(0uL, ULong.MAX_VALUE).forEach { id ->
+            val frame = TestFrames.rideSession(seq = 7, sessionId = id)
+            val bytes = FrameCodec.encode(frame)
+
+            assertEquals(12, bytes.size, "header 4 + payload 8 for id $id")
+            assertEquals(0x21, bytes[0].toInt() and 0xFF)
+            assertEquals(FrameType.RIDE_SESSION.code, bytes[1].toInt() and 0xFF)
+
+            val decoded = assertIs<DecodeResult.Decoded>(FrameCodec.decode(bytes))
+            assertEquals(frame, decoded.frame)
+            assertEquals(id, (decoded.frame.payload as RideSessionPayload).sessionId)
+            assertContentEquals(bytes, FrameCodec.encode(decoded.frame))
+        }
+    }
+
+    @Test
+    fun `sessionId is little endian in the payload`() {
+        val bytes = FrameCodec.encode(TestFrames.rideSession(seq = 1, sessionId = 0x0123_4567_89AB_CDEFuL))
+
+        assertEquals(
+            listOf(0xEF, 0xCD, 0xAB, 0x89, 0x67, 0x45, 0x23, 0x01),
+            bytes.drop(4).map { it.toInt() and 0xFF },
+            "least significant byte first",
+        )
+    }
+
+    @Test
+    fun `a ride_session frame cannot carry schema 2 0`() {
+        assertFailsWith<IllegalArgumentException> {
+            Frame(version = Version.V2_0, seq = 1, payload = RideSessionPayload(1uL))
+        }
+    }
+
+    @Test
+    fun `a ride_session marked 2 0 is malformed and never throws`() {
+        val bytes = FrameCodec.encode(TestFrames.rideSession()).also { it[0] = 0x20 }
+        val counters = DecodeCounters()
+
+        val result = FrameCodec.decode(bytes, counters)
+
+        assertIs<DecodeResult.Malformed>(result)
+        assertEquals(1, counters.malformed)
+        assertEquals(0, counters.badVersion)
+        assertEquals(1, counters.totals().values.sum())
+    }
+
+    @Test
+    fun `a wrong ride_session length is malformed and never throws`() {
+        val bytes = FrameCodec.encode(TestFrames.rideSession())
+        (0 until bytes.size).forEach { length ->
+            val counters = DecodeCounters()
+            val result = FrameCodec.decode(bytes.copyOf(length), counters)
+            if (length == bytes.size) {
+                assertIs<DecodeResult.Decoded>(result)
+                assertEquals(0, counters.totals().values.sum())
+            } else {
+                assertIs<DecodeResult.Malformed>(result, "truncation $length")
+                assertEquals(1, counters.totals().values.sum(), "one counter for truncation $length")
+            }
+        }
+        val tooLong = FrameCodec.decode(bytes + byteArrayOf(0))
+        assertIs<DecodeResult.Oversize>(tooLong)
+    }
+
+    @Test
+    fun `a v2 0 receiver drops ride_session as unknown type`() {
+        val counters = DecodeCounters()
+        val result = V20Receiver.decode(FrameCodec.encode(TestFrames.rideSession()), counters)
+
+        assertIs<DecodeResult.UnknownType>(result)
+        assertEquals(1, counters.unknownType)
+        assertEquals(0, counters.badVersion)
+        assertEquals(0, counters.oversize)
+        assertEquals(0, counters.malformed)
+    }
+
+    @Test
+    fun `v2 0 and v2 1 receivers agree on the ten v2 0 layouts`() {
+        TestFrames.all().filter { it.type != FrameType.RIDE_SESSION }.forEach { frame ->
+            val bytes = FrameCodec.encode(frame)
+            val modern = assertIs<DecodeResult.Decoded>(FrameCodec.decode(bytes))
+            val legacyCounters = DecodeCounters()
+            val legacy = assertIs<DecodeResult.Decoded>(V20Receiver.decode(bytes, legacyCounters))
+            assertEquals(frame, modern.frame, "v2.1 reader ${frame.type}")
+            assertEquals(frame, legacy.frame, "v2.0 reader ${frame.type}")
+            assertEquals(0, legacyCounters.totals().values.sum())
+        }
+    }
+
+    @Test
+    fun `the v2 1 receiver reads all eighteen vectors including v2 0 frames`() {
+        assertEquals(18, GoldenVectors.all().size)
+        GoldenVectors.all().forEach { vector ->
+            // Each vector's actual value is compared with its literal by
+            // GoldenVectorTest; here the v2.1 reader must decode both versions.
+            assertEquals(vector.expected, vector.actual(), vector.id)
+        }
+        TestFrames.all().forEach { frame ->
+            assertIs<DecodeResult.Decoded>(FrameCodec.decode(FrameCodec.encode(frame)))
+        }
+    }
+
+    @Test
+    fun `hello range negotiation covers v2 0 and v2 1 peers`() {
+        val newRange = VersionRange(Version.V2_0, Version.V2_1)
+        val oldRange = VersionRange(Version.V2_0, Version.V2_0)
+
+        assertEquals(
+            NegotiationResult.Compatible(Version.V2_0),
+            VersionNegotiation.negotiate(newRange, oldRange),
+            "v2.1 build against a v2.0 peer",
+        )
+        assertEquals(
+            NegotiationResult.Compatible(Version.V2_1),
+            VersionNegotiation.negotiate(newRange, newRange),
+            "two v2.1 builds",
+        )
+        assertEquals(
+            NegotiationResult.Compatible(Version.V2_0),
+            VersionNegotiation.negotiate(oldRange, oldRange),
+            "two v2.0 builds",
+        )
+        assertEquals(
+            NegotiationResult.Compatible(Version.V2_0),
+            VersionNegotiation.negotiate(oldRange, newRange),
+            "v2.0 build against a v2.1 peer",
+        )
+        assertEquals(Version(2, 1), Version.V2_1)
+        assertContentEquals(byteArrayOf(0x21), byteArrayOf(Version.V2_1.toByte()))
+    }
+
+    /**
+     * What a build that knows only the ten v2.0 types does: it checks major 2,
+     * accepts exactly the v2.0 code set, and otherwise reports `UnknownType`
+     * with the same counter — the compatibility rule of ADR-005, without the
+     * new `0x22` branch.
+     */
+    private object V20Receiver {
+        private val codes = setOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x10, 0x11, 0x12, 0x20, 0x21)
+
+        fun decode(bytes: ByteArray, counters: DecodeCounters): DecodeResult {
+            if (bytes.isEmpty()) {
+                counters.recordMalformed()
+                return DecodeResult.Malformed
+            }
+            if (Version.fromWireByte(bytes[0].toInt() and 0xFF).major != Version.CURRENT_MAJOR) {
+                counters.recordBadVersion()
+                return DecodeResult.UnsupportedVersion
+            }
+            if (bytes.size < FrameType.FRAME_HEADER_BYTES) {
+                counters.recordMalformed()
+                return DecodeResult.Malformed
+            }
+            if ((bytes[1].toInt() and 0xFF) !in codes) {
+                counters.recordUnknownType()
+                return DecodeResult.UnknownType
+            }
+            return FrameCodec.decode(bytes, counters)
+        }
+    }
+}

