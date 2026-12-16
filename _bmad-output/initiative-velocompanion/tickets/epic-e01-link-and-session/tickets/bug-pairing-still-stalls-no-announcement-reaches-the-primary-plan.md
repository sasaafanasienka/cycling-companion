---
title: 'Bugfix 1.12: serialize the announce write behind the CCCD descriptor write'
type: bugfix
ticket: 12
created: '2026-12-15'
status: done
baseline_revision: 'ce8ee45b108d6a8aae91c950762ee14be2fe22a6'
route: 'full'
route_source: 'auto'
risk: 'high'
review: 'quick'
review_source: 'pinned'
lenses_ran: ['quick']
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/bug-system-pairing-stalls-no-answer-to-the-identity-check.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/bug-system-pairing-stalls-no-answer-to-the-identity-check-plan.md
  - _bmad-output/initiative-velocompanion/plan-hotfix-0-3-5-gatt-identity.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** INV-5, INV-12, INV-20

**Problem:** On 0.3.9 with the Android system bond already present, service discovery and the frame subscription succeed, but the companion's `ANNOUNCE` write never reaches the primary, so the identity exchange never starts. The ticket's cause hypothesis is confirmed by the code: `writeSubscription()` issues the `CCCD` descriptor write outside `writeLock` and returns before its callback, while `writeAnnounceAwait()` issues the characteristic write under a lock that is released as soon as the call returns. Android allows one GATT request at a time, so the announce call is refused while the descriptor write is outstanding; the refusal has no callback and no journal line, the model retries immediately, collides again, and both screens reach «Не отвечает».

**Approach:** Serialize every companion GATT request through one operation gate that stays held until that request's callback arrives (or a bounded timeout expires), including the `CCCD` descriptor write, the `ANNOUNCE` write, the `IDENTITY` read, frame writes and the pre-bond announce. The announce therefore queues behind the outstanding descriptor write and is issued once it completes or fails, without making identity depend on the subscription being successful. Keep payloads, protocol, record format and the 1.11 setup ordering untouched.

## Boundaries & Constraints

**Always:** INV-5 (a refused/timed-out operation is an explicit «Не отвечает» state with «Повторить» and «Забыть пару», no dialog and no dead button); INV-12 (identity and `CCCD` operations stay behind the encrypted system bond; no app key or protocol change); INV-20 (the Android system bond remains the only ceremony, the companion never calls `createBond()`); ADR-006 (identity is a GATT write of `ANNOUNCE` followed by a read of `IDENTITY`, not a notification); the existing Android bond must stay — nothing in the fix or the stand instructions requires deleting the bond or the app pair record; builds run only through `gradlew.bat`.

**Never:** no change to `:protocol`, the pairing record format, the `ANNOUNCE`/`IDENTITY` payloads, `LinkUuids`, or the 1.11 `GattSetup` ordering; no change to scan/advertise policy, auto-connect scheduling, subscription retry policy, pairing UI or strings, version files; no new dependency; no `createBond()` on the companion; no telemetry; no release, version bump, merge or push to `main`.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| BUG-01 | existing bond, descriptor write in flight | bond `BONDED`; `onServicesDiscovered` starts the `CCCD` write; the identity model has queued `WriteAnnounce` | the announce call is not issued until the descriptor callback (success, refusal or timeout) releases the gate; the primary then receives the announcement | a refused announce is reported once, then its normal retry runs behind the same gate |
| BUG-02 | identity read follows | primary serves `OK` with its `deviceId`; companion has no record | companion reads `IDENTITY`, confirms the verdict, saves the pair record, and reports `Connected` | read refusal/timeout leaves the identity window to retry once and then show «Не отвечает» |
| BUG-03 | both screens connected | identity confirmed on companion and primary | both screens show «Подключено»; the existing bond and the new pair record are kept | a missing subscription after identity is the separate «связь есть, но данные не идут» state |
| BUG-04 | regression tests | JVM suite | gate tests prove that a second operation never starts before the first operation's block finishes; the identity-flow test drives `PairingClient` through a fake one-request GATT phone and reaches `Connected` with the descriptor write outstanding | a test fails if the gate is bypassed and the old overlapping order can occur |
| BUG-05 | no-change proof | current 0.3.9 code with an existing bond | if the reproduction passed without code changes, record proof in the ticket Notes and supersede BUG-01..03 | not expected: the journal shows no announce and `объявлений 4 · чтений 0` |
| INV-5 | operation cannot finish | descriptor or identity request refused/times out repeatedly | explicit NoResponse with Retry/Forget; no blocking dialog | bounded by the existing identity window and descriptor retry budget |
| INV-12, INV-20 | identity path | bond present or absent | no identity/CCCD operation before the encrypted bond; no second ceremony or companion `createBond()`; payloads and protocol unchanged | the gate does not bypass the bond checks |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt` — `writeLock:153` only wraps the call; `writeSubscription():875-892` issues the `CCCD` write outside it and returns before the callback; `writeAnnounceAwait():946-966`, `readIdentityAwait():975-990` and `writeOne():1013-1031` release the lock before awaiting their completion; `writeAnnounceName():821-826` writes pre-bond without waiting; `onServicesDiscovered():548-602` calls `applyBond()`/`writeSubscription()` while the identity loop may issue `WriteAnnounce`; `onDescriptorWrite():620-662` applies the status; `onCharacteristicWrite():664-690` completes announce/frame completions; `onCharacteristicRead():700-712` completes the read. Replace `writeLock` and these wrappers with a gate that spans call → callback → timeout; make `writeSubscription()` launch a coroutine and apply its status after the gate is released; reset the in-flight flag and pending completions on loss/stop. Keep `GattSetup`, payloads, event names, bond checks and all state transitions unchanged.
- `companion/src/main/kotlin/com/velocompanion/companion/link/GattOperationGate.kt` — new companion-only pure class: one suspend operation at a time, with a bounded timeout that releases the gate; no Android imports. This is the mechanism the transport uses and the JVM tests exercise.
- `companion/src/test/kotlin/com/velocompanion/companion/link/GattOperationGateTest.kt` — new tests: serialization of descriptor write vs announce write, timeout/cancellation release, and the identity flow through `PairingClient` with a fake one-request GATT phone whose descriptor write is outstanding. Reuse `PairingClientFixture` and `PairingFakes`; the fake refuses a second call while one is in flight, matching the Android client.
- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/AppCopyParity.kt` — add `only("companion", "link/GattOperationGate.kt")` so `checkAppCopyParity` accepts the new companion-only file.
- Do not touch: `:protocol`, `pairing/IdentityContract.kt`, `PairingRecord*`, `LinkUuids`, `GattSetup.kt`, `PairingClient.kt`, `SubscriptionRetry.kt`, `BondSubscription.kt`, `BlePrimaryTransport.kt`, `PairingCoordinator.kt`, pairing UI/strings, version files.

## Tasks & Acceptance

**Execution:**
- [x] `companion/src/main/kotlin/com/velocompanion/companion/link/GattOperationGate.kt` — add the pure serializing gate with a timeout result — makes the one-request rule testable without Android.
- [x] `companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt` — route descriptor writes, identity announce/read, frame writes and pre-bond announces through the gate; hold it until the callback or timeout; make `writeSubscription()` coroutine-driven and apply the descriptor status after release; reset pending state on stop/loss — removes the 0.3.9 collision without changing the identity or setup logic.
- [x] `build-logic/src/main/kotlin/com/velocompanion/buildlogic/AppCopyParity.kt` — register the new companion-only file — keeps `checkAppCopyParity` green.
- [x] `companion/src/test/kotlin/com/velocompanion/companion/link/GattOperationGateTest.kt` — test ordering, release on timeout/cancel, and the full announce → read → `Connected` flow while the CCCD write is outstanding — BUG-04 regression.
- [x] Run the verification commands below, including a temporary old-order mutation that bypasses the gate and demonstrates the regression test/flow fails, then restore — proves the test is not vacuous.
- [x] Record the exact two-phone expected observations for the next Obtainium release (existing bond, no deletion) — HITL handoff.

**Acceptance Criteria:**
- BUG-01: WHEN the companion has an existing Android bond and has discovered services while the frame `CCCD` write is outstanding, the transport shall issue the `ANNOUNCE` write only after that descriptor operation is completed or released, so the primary receives the announcement.
- BUG-02: WHEN the primary accepts the companion's announcement, the companion shall read `IDENTITY`, confirm the verdict, store the pair record and reach «Подключено» without requiring a new bond or app pair record.
- BUG-03: WHEN the identity verdict is ok, both phones shall keep the existing system bond and show «Подключено».
- BUG-04: WHEN the JVM regression tests run, they shall prove that no second GATT operation starts before the first callback/timeout and that the identity flow completes with a descriptor write in flight.
- BUG-05: IF the reproduction passed on 0.3.9 without a code change, THEN the implementer shall record proof in Notes and supersede BUG-01..03.
- INV-5: IF the descriptor or identity operation is refused or times out, THEN the screens shall show the explicit «Не отвечает» state with «Повторить»/«Забыть пару» and no dialog.
- INV-12: WHEN identity or `CCCD` operations run, they shall remain gated by the existing system bond; no app key, protocol, payload or record-format change shall appear.
- INV-20: WHEN pairing runs, the Android system bond shall remain the only ceremony and the companion shall never call `createBond()`.

## Implementation Notes

- 2026-12-15: root cause verified against the baseline `ce8ee45b108d6a8aae91c950762ee14be2fe22a6`. In `BleCompanionTransport`, `writeSubscription()` issued the frame `CCCD` descriptor write outside `writeLock` and returned before its callback. `writeAnnounceAwait()` took `writeLock` only around the call and released it before `completion.await()`. With the existing bond, `onServicesDiscovered()` started the descriptor write and the identity loop issued `ANNOUNCE` in the same window; Android refused the characteristic write, no `onCharacteristicWrite` callback or journal line followed, and the model's immediate retry collided again. That matches the 0.3.9 evidence: `services discovered` then `subscribe ok` 123 ms later, no announce line, `объявлений 4` and `чтений 0`, and the primary at `объявление: нет`.
- 2026-12-15: added `GattOperationGate`, a pure serializing gate whose operation block covers the Android call and the callback wait; timeout or cancellation releases the slot. `BleCompanionTransport` now routes the `CCCD` descriptor write, identity `ANNOUNCE`/`IDENTITY`, frame writes and the pre-bond name through it. `writeSubscription()` is coroutine-driven and applies the descriptor status after the gate is released; refusal still uses the existing bounded retry, and a failed descriptor releases the gate so identity is not blocked by the subscription.
- 2026-12-15: the pre-bond announce loop now waits for the name-write callback behind the same gate. On bond, stopping the loop sets a flag instead of cancelling an in-flight write, so that write can release the gate through its own callback; link loss/stop cancels it, as no further operation runs on that link. The 1.11 `GattSetup` order, `:protocol`, payloads, record format, UI, primary transport/coordinator and version files are unchanged.
- 2026-12-15: registered `link/GattOperationGate.kt` in `AppCopyParity` as companion-only.
- 2026-12-15: review patches: the descriptor coroutine clears `subscriptionWriteInFlight` in a catch/finally path on cancellation or a stack exception, and a descriptor callback that arrives after the 5 s wait applies its status directly through `onSubscriptionWritten` instead of being dropped.

## Plan Change Log

## Review Triage Log

Inline quick-lens pass on 2026-12-15 (delegation depth 1 has no reviewer subagents, so the lens ran in this session against the staged diff including the untracked files; `lenses_ran: ["quick"]`). Verdicts: 0 high, 2 medium, 0 low, 0 false, 0 maybe-false. Both were patched before this entry was written.

| # | Finding | Verdict | Route | Evidence / action |
|---|---------|---------|-------|-------------------|
| 1 | `writeSubscription` could leave `subscriptionWriteInFlight = true` when its coroutine was cancelled or the stack threw while waiting, silently blocking every later `CCCD` write on that link although no request was in flight | medium | patch | The gate run is wrapped in catch/finally that clears the flag under `subscriptionLock` and rethrows; `stop()` and `markLost()` also clear it. |
| 2 | A descriptor callback arriving after the 5 s gate timeout found `descriptorCompletion` already cleared, so a subscription that actually succeeded was never applied and the link stayed not Live | medium | patch | `onDescriptorWrite` takes the pending completion when one waits; otherwise it applies the status directly through `onSubscriptionWritten(connection, status)`, so exactly one path applies each answer. |

## Design Notes

**One GATT request in flight, released by its callback.** The 0.3.9 `writeLock` serialized only the call statement, so the descriptor write and the announce write could overlap. The gate now holds a mutex across the whole operation, including the callback wait, with a bounded timeout so a lost callback cannot freeze the identity exchange forever. A descriptor status of refusal or `GATT_INSUFFICIENT_ENCRYPTION` releases the gate exactly like success: the announce is then allowed to run even when the subscription is still missing, keeping ADR-006's rule that identity does not depend on the CCCD subscription.

Golden flow:
```
onServicesDiscovered(bonded) -> launch CCCD write (gate held)
identity loop's WriteAnnounce -> waits on gate
onDescriptorWrite(ok or refusal) -> gate released
ANNOUNCE issued -> onCharacteristicWrite(ok)
PairingClient -> ReadIdentity -> gate -> onCharacteristicRead -> Connected
```
A plain retry delay in `PairingClient` was rejected: it would make the pairing depend on timing instead of the one-request contract.

## Verification

**Commands:**
- `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.link.GattOperationGateTest"` -- expected: PASS; covers gate ordering, timeout release and identity flow.
- `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.link.GattSetupTest"` -- expected: PASS; the 1.11 setup behavior is unchanged.
- `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.pairing.PairingClientTest"` -- expected: PASS.
- `.\gradlew.bat :primary:testDebugUnitTest --tests "com.velocompanion.primary.pairing.PairingCoordinatorTest"` -- expected: PASS; the primary's announce → record → `Connected` path is unchanged.
- `.\gradlew.bat test` -- expected: all modules green.
- `.\gradlew.bat check` -- expected: platform guard, protocol purity, app copy parity and lint green.
- `.\gradlew.bat lint` -- expected: `No issues found.` in both apps.
- `.\gradlew.bat assembleDebug` -- expected: both debug APKs.
- `.\gradlew.bat assembleRelease` -- expected: both release APKs.
- Temporary mutation: make the descriptor write or announce write bypass the gate while keeping the rest; `GattOperationGateTest` shall fail its ordering/identity-flow assertion; restore the fix and rerun green.

**Results (2026-12-15, JVM only):**
- Targeted runs — PASS: `GattOperationGateTest` 6/6, `GattSetupTest` 9/9, `PairingClientTest`, `PairingCoordinatorTest` green.
- `.\gradlew.bat test check lint assembleDebug assembleRelease` — PASS: 558 tests, 0 failures, 0 skipped; `checkProtocolPurity`, `checkPlatformGuard`, `checkAppCopyParity` and both lints green; lint reports «No issues found.» in both apps; both debug and release APKs built.
- Old-order mutation — `GattOperationGate.run()` temporarily used no mutex: 3 `GattOperationGateTest` tests failed (the ordering test and both identity-flow tests); restored to the mutex and all 6 pass.
- The two-phone stand is **not run** here: no physical phones are attached. This is the required human HITL check after the next Obtainium release.

**Manual checks (hitl, two phones, next Obtainium release):**
- Do NOT delete the Android system bond or the app pair record. Update both phones through Obtainium to the release containing this fix. Open both apps, tap «Подключиться» on `primary` and `companion`, tap the found companion on `primary`.
- Expected after the release: companion `Адрес пары` becomes filled, journal shows `gatt connected`, `services discovered`, `write announce ok`, `read identity ok`, `subscribe ok` (subscription and announce may interleave, but announce must be present), diagnostics `Identity: ok` / «Подключено»; primary journal shows `write announce ok`, `read identity ok`, `identity ok`; both screens show «Подключено» and data starts. No «Не отвечает».
- Extra check: close and reopen both apps with the bond present; the pair must come up automatically and survive the restart.
- If it still fails, copy both journals with «Скопировать журнал» and both diagnostics rows; absence of `write announce` with `services discovered` points at the operation gate, while `write announce fail (…)` points at the returned GATT code.
- 2026-12-16 (rider stand): the rider updated both phones to 0.4.1 through Obtainium and reported that pairing succeeded with the existing Android bond; the fix works with the bond kept, no deletion.
