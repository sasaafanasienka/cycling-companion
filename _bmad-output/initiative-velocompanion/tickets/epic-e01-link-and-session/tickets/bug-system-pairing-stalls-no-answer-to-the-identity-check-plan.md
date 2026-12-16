---
title: 'Bugfix 1.11: GATT setup after the bond stalls the identity check'
type: bugfix
ticket: 11
created: '2026-12-15'
status: done
baseline_revision: 'e3b949d7b2e1fb0e3cad8ecf649b09bbce0252e4'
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
  - _bmad-output/initiative-velocompanion/plan-hotfix-0-3-5-gatt-identity.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** INV-5, INV-12, INV-20

**Problem:** On 0.3.8 the system bond exists on both phones, yet the identity exchange never runs. The companion requests MTU 247 and connection priority in the same GATT callback in which it calls `discoverServices()`, so service discovery is refused or gets no callback; the journal stops at `gatt connected`. Without discovered characteristics, the two "ANNOUNCE" mode steps are counted by the model but never reach the primary, `IDENTITY` is never read, and both screens end in «Не отвечает» even after a restart. Primary also resets its own identity state when the peer's announced name arrives as a second peer event.

**Approach:** Serialize the companion's connection setup: request the MTU exchange first, issue `discoverServices()` only after its answer (or a bounded fallback timeout), and retry a refused or unanswered discovery instead of ignoring the boolean. Request the balanced connection priority once services are discovered; identity writes stay gated on discovered characteristics. Primary treats a same-address peer update as a name update, not a new connection, so a confirmed identity survives the announce.

## Boundaries & Constraints

**Always:** INV-5 (a failed setup is an explicit state with «Повторить»/«Забыть пару», never a dialog, dead button or silent wait); INV-12 (the system bond is the only authentication, no app key, no protocol change); INV-20 (one pairing ceremony, `createBond()` only on the primary by a rider tap); ADR-006 (announce/identity are GATT write/read, not frames); ADR-011 (`Build.VERSION` only under `platform/`); builds only through `gradlew.bat`.

**Never:** no change to `:protocol`, the pairing record format or the announce/identity payloads; no version bump; no new dependency; no PIN, pairing window or proof; no `createBond()` on the companion; no telemetry; no change to scan/advertise policy, auto-connect scheduling, subscription retry or the ride stream; no release or push to `main`.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| BUG-01 | fresh bond | passkey confirmed while discovery may still be pending | discovery completes; companion writes `ANNOUNCE` and reads `IDENTITY` without a restart | discovery refused/timed out is retried, then an explicit failure state |
| BUG-02 | existing bond at start | `BOND_BONDED` at GATT connect | MTU → discovery → priority; announce → identity → «Подключено» on both phones | refused discovery is retried; no repeat of the pair ceremony |
| BUG-03 | identity passes | primary serves status 0 and its `deviceId` | both stores hold the pair record and a later launch reconnects | record is not written on mismatch |
| BUG-04 | regression tests | the JVM suite | new setup-order and same-address tests fail on the old behavior and pass on the fix | a failing test blocks the change |
| INV-5 | setup cannot start | discovery keeps being refused, or the link drops | explicit «Не отвечает»/lost state with Retry and Forget; no dialog or dead button | bounded retries, then stop |
| INV-12, INV-20 | identity path | bond present or absent | no identity operation before the encrypted bond; no second ceremony or app code | gate stays closed before the bond |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt` — `onConnectionStateChange:420-442` is the 0.3.7 regression: `requestMtu`, `requestConnectionPriority` and `discoverServices` run back to back and the boolean of `discoverServices()` is ignored. Move connection setup behind a pure state machine; handle `onMtuChanged:502` and `onServicesDiscovered:455` as its transitions; reset on `markLost`/`stop`. Add `refreshBond()` as the missed-broadcast fallback for the fresh-bond transition. Leave the identity loop, `applyBond`, `writeSubscription` and frame paths unchanged.
- `companion/src/main/kotlin/com/velocompanion/companion/link/GattSetup.kt` — new companion-only pure state machine: one accepted operation at a time, discovery retry budget, MTU timeout fallback, priority only after services are ready. Register it in `AppCopyParity.COMPANION_ONLY`.
- `companion/src/test/kotlin/com/velocompanion/companion/link/GattSetupTest.kt` — ordering, refusal retry, timeout fallback, exhaustion and disconnect; model the fresh-bond and existing-bond flows around `PairingClient`.
- `primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingCoordinator.kt` — `onPeerConnected:248` calls `resetIdentity()` on every peer emission; `BlePrimaryTransport.acceptAnnounce:599` republishes the peer with the announced name. A same-address peer call must only update the name/peer and keep the current identity state. Pass the transport's current bond fact into `onPeerAnnounce` so a write that arrives before the bond broadcast is answered `OK`, not `PENDING`.
- `primary/src/main/kotlin/com/velocompanion/primary/link/BlePrimaryTransport.kt` — add `refreshBond()` and use a shared `updateBondState()` from both the broadcast receiver and the ticker; `acceptAnnounce` already supplies `device.bondState` to `IdentityAuthority`. Leave the characteristic payloads untouched.
- `primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt` and `companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt` — call `refreshBond()` from the existing 250 ms identity ticker so a missed bond broadcast cannot hold the screens in confirmation; the primary graph passes `bonded` through `IdentityAuthority`.
- `primary/src/test/kotlin/com/velocompanion/primary/pairing/PairingCoordinatorTest.kt` — add the name-update-after-connected and announce-with-bond-fact regression tests.
- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/AppCopyParity.kt` — add `only("companion", "link/GattSetup.kt")`.
- Do not touch: `:protocol`, `pairing/IdentityContract.kt`, `PairingRecord*`, `LinkUuids`, `BlePrimaryTransport` payload handling, `AutoConnectSupervisor.kt`, `SubscriptionRetry.kt`, pairing UI/strings, version files.

## Tasks & Acceptance

**Execution:**
- [x] `companion/src/main/kotlin/com/velocompanion/companion/link/GattSetup.kt` -- add the pure connection-setup sequence with phases and actions -- makes the GATT serialization rule testable without a phone.
- [x] `companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt` -- drive connect, `onMtuChanged`, `onServicesDiscovered`, timeout and refusal retries through `GattSetup`; check `discoverServices()` and retry with a short delay; reset on loss/stop -- removes the discovery race.
- [x] `primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingCoordinator.kt` -- treat an already-connected same-address peer as a metadata update -- keeps a confirmed identity from being reset by an announce name.
- [x] `companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt`, `primary/src/main/kotlin/com/velocompanion/primary/link/BlePrimaryTransport.kt` -- add the bond re-read fallback and use it from the identity tickers -- lets the passkey confirmation move both screens even if the broadcast is missed.
- [x] `primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingCoordinator.kt` -- use the transport's bond fact in the announce verdict -- closes the write-before-broadcast race.
- [x] `build-logic/src/main/kotlin/com/velocompanion/buildlogic/AppCopyParity.kt` -- register the new companion file -- keeps `checkAppCopyParity` green.
- [x] `companion/src/test/kotlin/com/velocompanion/companion/link/GattSetupTest.kt` -- test ordering, retry, timeout, priority and both bond flows -- BUG-04 regression.
- [x] `primary/src/test/kotlin/com/velocompanion/primary/pairing/PairingCoordinatorTest.kt` -- test the same-address name update and the bonded announce race -- BUG-01/BUG-02 regression.

**Acceptance Criteria:**
- BUG-01: WHEN the rider confirms the system passkey on both phones, the system shall let both apps reach the identity check without a restart, after discovery has completed.
- BUG-02: WHEN both apps start with an existing system bond, the companion shall complete announce → read identity and both screens shall show «Подключено».
- BUG-03: WHEN the identity verdict is ok, both phones shall store the pair record and a later launch shall be able to reconnect.
- BUG-04: WHEN the new tests run, the old setup ordering and the old peer-reset behavior shall fail them, and the fixed behavior shall pass.
- INV-5: IF discovery still cannot start after the bounded retries, THEN the screen shall show an explicit failure state with Retry/Forget and no dialog.
- INV-12: WHEN services are discovered, identity/CCCD operations shall still depend on the bond; no key or protocol change shall appear.
- INV-20: WHEN pairing runs, the system bond shall remain the only ceremony and the companion shall never call `createBond()`.

## Implementation Notes

- 2026-12-15: investigation of 0.3.5..0.3.8 puts the regression in 0.3.7's `onConnectionStateChange` of `BleCompanionTransport`: it called `requestMtu`, `requestConnectionPriority` and `discoverServices` in one callback and ignored the discovery return. A phone answers by never discovering services: companion journal stops at `gatt connected`, the model counts two `WriteAnnounce` attempts that never reach GATT, the primary sees no announce/read, and both screens end in `NoResponse` (`объявлений 2 · чтений 0`, `объявление: нет · чтений 0`).
- 2026-12-15: `discoverServices()` in the Android SDK can return true before the native stack refuses/silently drops a request, so the transport does not rely on the boolean alone: a 1 s discovery watchdog retries an unanswered attempt (plus the refused call retry), and the setup starts discovery from the MTU callback or its 1 s timeout fallback. Retry budget is three discovery attempts, 250 ms apart; exhaustion stops retrying and lets the identity clock show `NoResponse` with Retry/Forget.
- 2026-12-15: the primary's transport republishes `peer` on every announce name, so the graph calls `PairingCoordinator.onPeerConnected` again; it now treats a same-address call as a name update and keeps `identityConfirmed`, the served status and `Connected`/`LinkUpNoData`.
- 2026-12-15: the fresh-bond observation (primary still on the confirmation notice) is also covered defensively: both transports expose `refreshBond()` called from the existing 250 ms identity ticker. It reads `BluetoothDevice.bondState` directly and only acts on a change, so a missed or differently addressed bond broadcast cannot keep either screen waiting. `onPeerAnnounce` now receives the authoritative `bonded` fact from the GATT write so a write racing ahead of the broadcast is answered with status 0, not 1.
- 2026-12-15: no protocol, record-format, payload or version change; `GattSetup.kt` is companion-only and registered in `AppCopyParity`.
- 2026-12-15: review patches: `GattSetup` transitions are `@Synchronized`; a duplicate discovery callback after `ServicesReady` is ignored; the secondary-bond and announce-bond tests cover findings 3 and 4 at the pure-model level, while the Android bond re-read itself is only exercisable on the two-phone stand.

## Plan Change Log

## Review Triage Log

Inline quick-lens pass on 2026-12-15 (delegation depth 1 has no reviewer subagents, so the lens ran in this session against the staged diff including the untracked files; `lenses_ran: ["quick"]`). Verdicts: 0 high, 4 medium, 0 low, 0 false, 0 maybe-false. Each was patched before this entry was written.

| # | Finding | Verdict | Route | Evidence / action |
|---|---------|---------|-------|-------------------|
| 1 | `GattSetup` transitions could be entered from the binder callback, the MTU-timeout coroutine and the identity ticker at once; two callers could both leave `AwaitingMtu` and start discovery twice, and a late failure callback could drop a healthy link | medium | patch | Added `@Synchronized` to every `GattSetup` transition (the phase guard is now atomic); `GattSetupTest` covers repeated and late callbacks. |
| 2 | `BleCompanionTransport.onServicesDiscovered` handled a duplicate watchdog callback after services were already installed; a late non-success callback would call `markLost` on a working link and reinstall characteristics/priority | medium | patch | `onServicesDiscovered` now returns immediately once `setup.phase == ServicesReady`; the duplicate-callback test asserts the setup ignores both a second success and a late failure. |
| 3 | `PairingCoordinator.onPeerAnnounce` dropped the `bonded` fact that `IdentityAuthority` already carried from `device.bondState`; an announce arriving before the bond broadcast was answered `PENDING` and the companion's retry window could expire with «Не отвечает» | medium | patch | `onPeerAnnounce(..., bonded)` records the writer's bond fact before `evaluate()`; `PrimaryPairingGraph` passes it; new test `an announce carrying the bond fact is answered without waiting for the broadcast`. |
| 4 | A missed or address-mismatched `ACTION_BOND_STATE_CHANGED` broadcast could leave the primary on «Подтвердите сопряжение…» (the ticket's fresh-bond observation) after the OS bond already existed | medium | patch | Both transports expose `refreshBond()` (reads the connected device's own `bondState`, only acts on a change) and both graphs call it from the existing 250 ms identity ticker; the primary receiver and the ticker share synchronized `updateBondState()`. |

## Design Notes

**One GATT operation, then the next.** The phone rejects or drops a discovery request while the MTU exchange is still outstanding. The setup therefore starts with `RequestMtu`, moves to `DiscoverServices` only from the MTU callback (or a bounded timeout), and requests the balanced priority after `onServicesDiscovered` succeeds. A refused discovery is retried a bounded number of times with a short delay; a lost link cancels everything.

**Identity is not gated by the name.** `ANNOUNCE` carries the display name and is written after the bond; the primary's transport republishes `peer` on every announce. `onPeerConnected` is a connection event, so the same address must update only the cached peer name and keep `identityConfirmed`, the served status and the state machine untouched.

## Verification

**Commands:**
- `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.link.GattSetupTest"` -- expected: PASS; verify the old ordering fails a setup test.
- `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.pairing.PairingClientTest"` -- expected: PASS.
- `.\gradlew.bat :primary:testDebugUnitTest --tests "com.velocompanion.primary.pairing.PairingCoordinatorTest"` -- expected: PASS.
- `.\gradlew.bat test` -- expected: all modules green.
- `.\gradlew.bat check` -- expected: platform guard, protocol purity, app copy parity and lint green.
- `.\gradlew.bat lint` -- expected: `No issues found.` in both apps.
- `.\gradlew.bat assembleDebug` -- expected: both debug APKs.
- `.\gradlew.bat assembleRelease` -- expected: both release APKs.

**Results (2026-12-15, JVM only):**
- Targeted runs — PASS: `GattSetupTest` 9/9, `PairingClientTest` PASS, `PairingCoordinatorTest` 39/39.
- `.\gradlew.bat test check lint assembleDebug assembleRelease` — PASS: 552 tests, 0 failures, 0 skipped; `checkPlatformGuard`, `checkProtocolPurity`, `checkAppCopyParity` and both lints green; lint reports «No issues found.» in both apps; both debug and release APKs built.
- Old-order mutation — `GattSetup.onConnected()` temporarily made to return `[RequestMtu, RequestBalancedPriority, DiscoverServices]`: 3 `GattSetupTest` tests failed; restored to the fix and they pass.
- The two-phone stand is **not run** here: no physical phones are attached. This is the required human HITL check.

**Manual checks (hitl, two phones):**
- Fresh bond: delete the Android bond on both phones, install the debug APKs from this branch on both, open both apps, tap «Подключиться» on `primary` and `companion`, tap the found companion on `primary`, confirm the system passkey on both. Expected: both apps leave the confirmation state and reach «Подключено» + «Данные идут» without restarting; both diagnostics show a non-empty «Адрес пары»; `primary` journal includes `gatt connected`, `bond`, `write announce ok`, `read identity ok`; `companion` journal includes `gatt connected`, `services discovered`, `write announce ok`, `read identity ok`, `subscribe ok`, `identity ok`.
- Existing bond: with the pair record now present, close and reopen both apps; both must reconnect and show «Подключено» without tapping.
- Extra check: with both apps open, delete the Android bond on both phones, pair again, then close and reopen both; the pair must survive the restart.
- If the fresh-bond flow still stalls, copy both journals with «Скопировать журнал» and record the last journal lines and the «Диагностика» rows; `gatt connected` alone without `services discovered` on companion points back at the setup sequence, while `services discovered` without `write announce` on primary points at the announce/characteristic path.
- 2026-12-16 (rider stand): after updating both phones to 0.4.1 through Obtainium (0.4.1 includes the 1.12 announcement fix), the rider reported that pairing succeeded with the existing Android system bond. The fresh-bond and extra checks above were not repeated separately.
