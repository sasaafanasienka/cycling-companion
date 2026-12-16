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
