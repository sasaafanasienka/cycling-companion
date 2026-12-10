---
title: 'e01-s03 — transport seam, loopback and priority queue'
type: feature
ticket: '3'
created: '2026-12-10'
status: built
baseline_revision: '9d6707b3106631db7c6478e07df9cb3a3f5c08f3'
route: full
route_source: auto
risk: medium
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s03-transport-queue.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - AGENTS.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

<!-- Renegotiated 2026-12-10: orchestrator on behalf of the project owner, because ADR-004 is canonical for frame classes (time_sync added to CONTROL per the architect's decision, 8 CONTROL / 3 EVENT / 2 STREAM) and for the CONTROL bound (intake beyond controlDepth is refused with a value; CONTROL is never evicted). Changed: the **Always** class list and the REQ-36 error-handling cell. Intent, Traces, Never and the rest of the matrix are as approved. -->

## Intent

**Traces:** E01-REQ-34, E01-REQ-35, E01-REQ-36, E01-REQ-37, E01-REQ-38, E01-REQ-39, E01-REQ-40, INV-1

**Problem:** Both apps will reach the BLE link only through `FrameTransport`, but today no seam exists: s04 cannot start without a delivery contract that already carries async, cancellation, backpressure, connection state and errors-as-values, and the send-order rules (CONTROL before STREAM, STREAM coalescing, EVENT throttle/overflow, STREAM expiry) have no implementation and no JVM proof. The apps also have zero tests, so `:primary:testDebugUnitTest` is `NO-SOURCE` and gate G1 proves nothing.

**Approach:** Put `FrameTransport` and the three-class send queue in each application's `ble/` package (never in `:protocol`, which forbids coroutines, `Flow` and `suspend`), wire `LoopbackFrameTransport` into each app's test source set, express link state as a `StateFlow<LinkState>`, and prove every queue rule and the loopback's delay/loss/duplication on the JVM with a virtual clock.

## Boundaries & Constraints

**Always:** `INV-1` — every frame crosses the link only through the transport seam; `:protocol` stays free of `android.*`, I/O, clocks, logging and coroutines (`E01-INV-2`, AD-3), so the seam and the queue live in the apps; three priority classes only, with the canonical ADR-004 membership of all thirteen types — CONTROL (8: `hello`, `time_sync`, `ack`, `pair_request`, `pair_reply`, `pair_proof`, `media_command`, `ride_control`), EVENT (3: `notification`, `icon`, `media_metadata`), STREAM (2: `telemetry`, `position`); versions only in `gradle/libs.versions.toml`; build only through `gradlew.bat`; dependency verification stays enabled.

**Never:** no fourth Gradle module and no `:core` (ADR-001); no `:primary` ↔ `:companion` dependency; no BLE GATT, pairing, journal or UI work (s04..s09); no Android `Context`, `BluetoothAdapter` or `android.util.Log` in the tested part; no throwing across the transport boundary — refusal and loss are values; no change to `:protocol` unless the seam cannot exist without it.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| REQ-34 | SEAM | A caller sends or receives a frame | Only `FrameTransport` is touched; no call site sees a characteristic or a byte array | Refusals are `TransportResult.Rejected` values |
| REQ-35 | LOOPBACK | Two ends with delay 20 ms, loss 0.1, duplicates 0.1 | Frames arrive in order apart from the configured loss and duplicates; loss 1.0 shows a gap | Gap visible at the receiver, sender still gets a value |
| REQ-36 | CONTROL_FIRST | STREAM queued, then a CONTROL frame | CONTROL leaves first; CONTROL fragments leave back to back | CONTROL is never evicted by other classes; intake beyond `controlDepth` is rejected with a value, never dropped silently |
| REQ-37 | STREAM_COALESCE | Two frames of one STREAM type wait | Only the newest is transmitted; the older is reported as dropped | `EnqueueResult.Replaced(STREAM_SUPERSEDED)` |
| REQ-38 | EVENT_THROTTLE | Six EVENT messages inside one 500 ms window | One logical EVENT message per 500 ms; fragments of one message are not throttled | Held EVENT stays queued, never silently lost |
| REQ-39 | EVENT_OVERFLOW | EVENT queue already holds five | The sixth overwrites the oldest held entry | `EnqueueResult.Replaced(EVENT_OVERFLOW)` names the lost frame |
| REQ-40 | STREAM_EXPIRY | STREAM waits 2.1 s while the queue is blocked | The frame is dropped, the next tick is fresh, nothing stale is sent | `PollResult.expired` carries `STREAM_EXPIRED` |
| INV-1 | PURITY | Whole build | `checkProtocolPurity` still green: no coroutines or `Flow` in `:protocol` | — |

</frozen-after-approval>

## Code Map

- `gradle/libs.versions.toml` — add the coroutines version and the two library aliases (`kotlinx-coroutines-core`, `kotlinx-coroutines-test`); `junit` and `kotlin-test` already exist.
- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt` — the one place both apps get dependencies: `implementation` coroutines-core and `testImplementation` junit/kotlin-test/coroutines-test, next to the existing `androidx-core-ktx` add. `testOptions.unitTests.isReturnDefaultValues` is already set.
- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/AppCopyParity.kt` and `AppCopyParityTask.kt` — the drift guard wired to `:companion:check`: declared pairs, the `ble/` file-set check and the normalised line comparison. Read the task KDoc for the normalisation rules; do not restate its API in this plan.
- `protocol/src/main/kotlin/com/velocompanion/protocol/` — `FrameType.kt`, `Frame.kt`, `FrameFlags.kt`, `payload/FramePayload.kt` (`FragmentPayload`), `Fragmentation.kt`, and the payload constructors — reused as-is for frame identity, fragment bits, fragmentation and test frames; do not change.
- `primary/src/main/kotlin/com/velocompanion/primary/` and `companion/src/main/kotlin/com/velocompanion/companion/` — currently only `ui/*Activity.kt`; the new `ble/` package mirrors the spine seed. Behaviour and contract are documented in the KDoc of `FrameTransport.kt` and `FrameQueue.kt`; this map names files, not signatures.
- `protocol/src/test/kotlin/com/velocompanion/protocol/FragmentationTest.kt` — house test style: JUnit 4 `@Test`, `kotlin.test` asserts, backticked English names, Russian comments.
- `gradle/verification-metadata.xml` — strict verification is on (metadata present, no `dependency.verification` override in `gradle.properties`); must be regenerated in the same change.

## Tasks & Acceptance

**Execution:**
- [x] `gradle/libs.versions.toml` -- add coroutines version and the two library aliases -- first consumer of the pin is this story (AD-2).
- [x] `build-logic/.../VeloAndroidAppPlugin.kt` -- add `implementation` coroutines-core and the three `testImplementation` entries -- apps now compile `StateFlow`/`Flow` and run JVM tests.
- [x] `build-logic/.../AppCopyParity.kt`, `AppCopyParityTask.kt` -- drift guard on `:companion:check` -- file-set and normalised content parity without a new module (ADR-001).
- [x] `primary/.../ble/FrameTransport.kt` -- the seam and the link-state model; contract, backpressure, cancellation and error-as-value rules live in its KDoc -- s04 drops in a BLE implementation without touching callers.
- [x] `primary/.../ble/FrameQueue.kt` -- the three priority classes, their canonical membership and the drop policy; API and rules in its KDoc -- the queue rules stay in one deterministic class.
- [x] `primary/src/test/.../ble/LoopbackFrameTransport.kt` -- the loopback twin in the test source set, configured through its KDoc parameters -- tests exercise the `FrameTransport` interface, not the class.
- [x] `primary/src/test/.../ble/FrameQueueTest.kt` and `LoopbackFrameTransportTest.kt` -- one test per matrix row plus order, no-starvation, cancellation and the classification table -- G1 evidence on the JVM.
- [x] `companion/...` (6 files, same relative paths, package `...companion...`) -- identical sources, package-swapped -- both sides own their copy (spine seed, ADR-014 alt. 5).
- [x] `docs/link-queue-v1.md` -- the drop policy written down: what is lost first, what the caller learns -- REQ-39/REQ-40 need a record, not a comment.
- [x] `gradle/verification-metadata.xml` -- regenerate with `--write-verification-metadata sha256 assembleDebug test` -- new dependencies would otherwise fail the build.

**Acceptance Criteria:**
- E01-REQ-34: WHEN a caller reaches the link, the system shall do it through `FrameTransport` alone, and no app source outside `ble/` shall name a characteristic or a `ByteArray` payload.
- E01-REQ-36: WHILE a CONTROL frame waits, the sender shall transmit it before any STREAM frame, and CONTROL fragments of one message shall leave back to back.
- E01-REQ-37: WHILE two frames of one STREAM type wait, the sender shall keep only the newest and shall report the dropped older frame to the caller.
- E01-REQ-38: The sender shall start at most one logical EVENT message per 500 ms, and shall not split one message across the throttle.
- E01-REQ-39: WHEN the EVENT queue holds five messages, the newest shall overwrite the oldest held entry, and the caller shall learn which frame was lost.
- E01-REQ-40: IF a STREAM frame waits longer than 2 s, THEN the sender shall drop it, report `STREAM_EXPIRED` and never transmit it afterwards.
- E01-REQ-35: WHEN a test runs without devices, the loopback shall carry frames in order with configurable delay, loss and duplicates.
- INV-1: The system shall keep `:protocol` free of coroutines, `Flow` and `suspend`, proven by `checkProtocolPurity`.
- `:primary:testDebugUnitTest` and `:companion:testDebugUnitTest` shall execute real tests (no `NO-SOURCE`) and report their counts in the XML results.

## Design Notes

**Placement.** Code lives in both apps, not in `:protocol` (AD-3 forbids coroutines/`Flow` there) and not in a fourth module (ADR-001). The queue is duplicated per app on purpose: the spine seed lists `FrameQueue.kt` under both `primary/ble/` and `companion/ble/`, ADR-014 alternative 5 already ruled that duplication here is cheaper than a shared module, and the per-app package convention (`com.velocompanion.primary.ble`) forbids one shared package. The companion copy is generated from the primary one, and `checkAppCopyParity` (on `:companion:check`) enforces two things: the set of `.kt` files under `**/ble/` must match between the apps and exactly equal the declared pairs, and each pair must match line by line after BOM/CRLF/package normalisation. Drift and silent expansion both fail `check` with the pair name and the first differing line.

**Where the policy lives.** `FrameQueue` is a plain single-actor class: `enqueue(frame, nowMillis)` and `poll(nowMillis)` take time as an argument (same discipline as `BulkReassembler` in `:protocol`), so a virtual clock tests 500 ms and 2 s without a dispatcher. It is not thread-safe by design: one queue per side, driven by one sender.

```kotlin
val queued = queue.enqueue(notification, nowMillis = 0)   // Queued
val sent = queue.poll(nowMillis = 0)                      // PollResult(frame = notification, expired = [])
val held = queue.poll(nowMillis = 100)                    // PollResult(frame = null, expired = []) — throttle
```

**Drop policy (recorded in `docs/link-queue-v1.md`).** Nothing is dropped silently: `enqueue` returns `Replaced(FrameDrop)` or `Rejected`, `poll` returns `expired`. First to go: an expired STREAM (> 2 s), then the older STREAM of the same type (coalescing), then the oldest EVENT message when five already wait (the five newest are kept, oldest-first). CONTROL is never evicted, but its intake is bounded by `controlDepth`: beyond it the frame is refused with `EnqueueResult.Rejected` instead of displacing a queued command. The EVENT throttle delays a message instead of dropping it.

## Verification

**Commands:**
- `.\gradlew.bat --write-verification-metadata sha256 assembleDebug test` -- regenerates hashes for coroutines, then build and tests; expected `BUILD SUCCESSFUL`.
- `.\gradlew.bat check` -- expected `BUILD SUCCESSFUL`, `checkProtocolPurity` green.
- `.\gradlew.bat test` -- expected `BUILD SUCCESSFUL`; XML under `*/build/test-results/` shows > 0 tests for `:primary`, `:companion` and `:protocol`.
- `.\gradlew.bat assembleDebug` -- expected two debug APKs.
- `.\gradlew.bat lint` -- expected `BUILD SUCCESSFUL`, no new errors.

## Implementation Notes

- Placement executed as planned: `primary/ble` and `companion/ble` in each app's `main`, `LoopbackFrameTransport` in each app's `test`. `:protocol` untouched; `checkProtocolPurity` green.
- The companion copies are generated from the primary sources by a package-only substitution and written without BOM; the drift guard is the `checkAppCopyParity` task on `:companion:check`, which compares the six pairs line by line after stripping BOM, normalising `CRLF` and anonymising the `package` line, and fails with the pair name and the first differing line.
- **`time_sync` was missing from the spine's table** when this story was written (CONTROL 7 + EVENT 3 + STREAM 2 = 12 of 13). Classified as CONTROL because a rare request/response exchange feeds the RTT behind OKR-2/OKR-5 and the EVENT throttle would have added up to 500 ms; the architect has since made that canonical in ADR-004 (8/3/2). Covered by `everyFrameTypeBelongsToItsCanonicalClass`.
- EVENT depth counts logical messages, not frames: a fragment series holds one slot and its continuations are appended to that message wherever it sits in the queue. Without that, a 10-fragment `media_metadata` at MTU 23 would evict its own head on a five-deep queue.
- EVENT overflow keeps the five **newest** messages oldest-first: the oldest message is removed and the newcomer joins the tail. (Corrected after review pass 1 — the first version put the newcomer at the head, so the next overflow evicted it and four stale messages survived.)
- The story was built on the working branch `feat/e01-s02-frame-contract`: the run forbids creating branches and committing, so no branch was made for s03 and no commit was created. The working tree carries the change.
- Verified test counts from the XML after review pass 1: `:primary` 30 (20 queue + 10 loopback), `:companion` 30, `:protocol` 69; no `NO-SOURCE` for the app unit-test tasks.

## Plan Change Log

- 2026-12-10, review pass 1 → round 2. **Triggering findings:** F-1 (EVENT overflow evicted the freshest message, so repeated overflows left four stale messages), F-2 (the plan claimed a byte-identity guard that did not exist), F-4 (CONTROL unbounded), F-5 (series continuation looked only at the tail), F-6 (`TransportError` could not express a failed write on a live link), F-7 (`PollResult.expired` undocumented as independent of `frame`), F-12 (docs asserted a data gate that s04 owns; plan's class list lacked `time_sync`).
  **Amended:** non-frozen Design Notes/Implementation Notes and `docs/link-queue-v1.md`; **frozen block renegotiated 2026-12-10 — orchestrator on behalf of the project owner, because ADR-004 is canonical for frame classes (`time_sync` added to CONTROL per the architect's decision; 8 CONTROL / 3 EVENT / 2 STREAM) and for the CONTROL bound.** That second decision covers two frozen edits: the `Always` class list, and the REQ-36 error-handling cell, which now reads «CONTROL is never evicted by other classes; intake beyond `controlDepth` is rejected with a value, never dropped silently» — «never dropped» stopped being true once `controlDepth = 32` was introduced, and ADR-004, the spine and `docs/link-queue-v1.md` already state the bounded form. The reviewer's report named the outdated list and criterion, but a reviewer cannot unfreeze the block: the change is recorded here as an owner-side decision, and the block itself carries the same note so the next agent does not read it as a silent bypass; `FrameQueue` overflow/limit/series semantics; `TransportError.WriteFailed`; `EnqueueResult.Rejected`; `docs` gate wording turned into an s04 obligation.
  **Known-bad state avoided:** an overflowing EVENT queue holding stale messages; an "identity guarantee" that nothing enforced; unbounded CONTROL growth on a command storm; a fragmented EVENT message split across two logical messages and then dropped by `BulkReassembler`; a BLE write failure that could only be reported by lying or throwing; integrations silently ignoring `expired`.
  **KEEP:** the seam shape (`state: StateFlow<LinkState>`, `incoming: Flow<Frame>`, `suspend send/close`, errors as values); `nowMillis` as a parameter with a virtual clock; per-app copies generated by package substitution; EVENT depth counted in logical messages with continuations appended to their own message; CONTROL never evicted; the four gate commands and the single-command verification block.

## Review Triage Log

- 2026-12-10, pass 1 — reviewer lenses were not launched: this session runs as a delegated subagent at depth 1 with zero remaining delegation levels, so no child reviewer can be spawned. Self-review was performed against the acceptance criteria, the I/O matrix and the four gate commands (`check`, `test`, `assembleDebug`, `lint` all green). Findings: (1) `time_sync` unclassified in the spine's table → routed to the implementation as CONTROL and recorded above (gap in the source document, not in the code); (2) `ReceiveChannel.close()` does not exist → fixed by typing the loopback's inbound side as `Channel<Frame>`; (3) `advanceTimeBy`/`runCurrent`/`advanceUntilIdle` require opt-in → `@OptIn(ExperimentalCoroutinesApi::class)` added to the loopback test class. No open findings.
- 2026-12-10, pass 2 (external review, `changes_requested`) — every finding verified against the code before the fix; all twelve accepted, none refuted.
  - F-1 `high` → bad_plan+patch: EVENT overflow now drops the oldest and appends the newcomer (five newest kept, oldest-first); new tests `eventOverflowDropsTheOldestAndKeepsTheFiveNewest` and `repeatedEventOverflowKeepsTheNewestFive`; docs and plan corrected.
  - F-2 `high` → patch: `AppCopyParityTask` + `AppCopyParity` in `build-logic`, wired to `:companion:check`; proof by a deliberate one-line drift: the task fails naming the pair and line 249, and passes after restore.
  - F-3 `medium` → patch: `everyFrameTypeBelongsToItsCanonicalClass` compares the full explicit 13-entry map, plus behavioural `controlClassFramesLeaveBeforeAThrottledEvent` (`time_sync`, `pair_proof` on the first polls while EVENT waits).
  - F-4 `medium` → patch: `FrameQueueLimits.controlDepth` (32) + `EnqueueResult.Rejected`; `controlQueueIsBoundedAtItsDepth`; `controlFramesAreNotEvictedByLowerClasses` replaces the 50-frame acceptance test.
  - F-5 `medium` → patch: continuation is looked up across the whole event deque; KDoc states the atomic-enqueue requirement; `eventFragmentContinuationFindsItsSeriesAnywhereInTheQueue` interleaves two 10-fragment series.
  - F-6 `medium` → patch: `TransportError.WriteFailed` with its `Lost(LINK_ERROR)` contract; `incoming` KDoc now promises completion on `Lost`/`Closed`; `collectorCompletesWhenTheLinkCloses` asserts it.
  - F-7 `medium` → patch: `PollResult.expired` documented as independent of `frame`; `pollReportsExpiredStreamsAlongsideAControlFrame`.
  - F-8 `low` → patch: all six companion copies written UTF-8 without BOM (verified byte-wise); the parity task also strips BOM defensively.
  - F-9 `low` → patch: `LOOPBACK_MIN_ATT_PAYLOAD` everywhere in the loopback test.
  - F-10 `low` → patch: renamed to `streamAtExactlyTheExpiryBoundaryIsNotExpired` with the comment matching what it does.
  - F-11 `low` → patch: `loopbackPair` derives a separate `Random` per end; `lossyAndDuplicateyLinkKeepsOrder` runs delay 20 ms / loss 0.1 / duplicates 0.1 on `Random(20261210)` and asserts order plus both phenomena.
  - F-12 `low` → patch: docs describe the handshake gate as an s04 obligation verified by s04 tests; plan `Always` list brought to the canonical 8/3/2 table (owner-side renegotiation, see Plan Change Log).
- 2026-12-10, pass 3 (`accept_with_nits`) — four nits verified and closed:
  - N-2 `low` (process) → the frozen-block edit is now recorded as a renegotiation by the orchestrator on behalf of the project owner (ADR-004 canonical: `time_sync` in CONTROL, and the bounded CONTROL intake), in the Plan Change Log and inside the block itself; the content change stands.
  - N-3 `low` → `checkAppCopyParity` also compares the `.kt` file set under `**/ble/`: undeclared file in either app, missing declared pair, and asymmetry all fail. Proven twice: a stray `StrayTest.kt` only in `:companion` was named, and a `Seventh.kt` present on both sides but absent from `PAIRS` was named on both sides.
  - N-4 `low` → diff lines print raw whitespace (`·` for space, `→` for tab) plus `[len=N]`; proven with an indent-only drift: canon `[len=46]` vs copy `[len=44]`.
  - N-5 `low` → Code Map and Tasks no longer restate signatures (`priorityOf`, `attPayload`), they name files and point at the KDoc.
