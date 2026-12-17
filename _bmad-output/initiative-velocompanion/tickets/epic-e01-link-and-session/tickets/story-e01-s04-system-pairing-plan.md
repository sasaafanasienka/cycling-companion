---
title: 'Companion pairing on the Android system bond'
type: feature
ticket: '4'
created: '2026-12-14'
status: done
baseline_revision: '754c3703b0f0de4feb4c2219bff31c769ce4baa4'
route: full
route_source: auto
risk: high
review: ''
review_source: ''
lenses_ran: []
review_loop_iteration: 0
context:
  - '_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md'
  - '_bmad-output/arch-velocompanion/arch-velocompanion.md'
  - '_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md'
  - '_bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md'
  - 'protocol/SCHEMA-v2.md'
  - '_bmad-output/prd-velocompanion/prd-velocompanion.md'
  - '_bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md'
  - 'AGENTS.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-41, E01-REQ-42, R37, R38, R39, R40, R41, R42, R43, R44, R45, R46, R47, R48, R49, R50, INV-12, INV-6, INV-20, E01-INV-3

**Problem:** `:protocol` is v2 and `:primary` is already bond-only, but `:companion` still runs the retired PIN ceremony (`pair_request`/`pair_reply`/`pair_proof`, Keystore key, PIN screen) against frames that no longer exist, so the module does not compile and the rider cannot pair the two phones at all.

**Approach:** Rewrite the handlebar app as the GATT client of the bond-only model: mirror `primary`'s `PairingContract`/`FrameQueue`/`LinkUuids` byte for byte, replace the PIN client with a bond-and-identity client (search → found → wait for the primary's bond → subscribe → `hello` → `ack`), store the pair record in plain preferences, and rebuild the screen around one Connect tap.

## Boundaries & Constraints

**Always:** INV-12 (no frame before an encrypted link — the OS enforces it through `*_ENCRYPTED_MITM`), INV-6 (no app-level key, no second ceremony), INV-20 (one ceremony: the system bond), E01-INV-3 (no per-frame AEAD, no `pairingKey`). Identity is the link address plus `hello.deviceId` against the record; a mismatch answers `ack(5)` and never touches the record. `announce` is `[len][name ≤ 20]`, at most one write per second, never identity. Version literals live only in `:protocol` and the catalog.

**Never:** a PIN field, code window, attempt counter, `pair_request`/`pair_reply`/`pair_proof`, ECDH/PBKDF2/Keystore in either app; `createBond()` from `companion`; rewriting the primary's record; touching `primary/` or `:protocol/` sources; changing the ride screen (E02); auto-connect and backoff (story 5); onboarding special access (story 6).

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| R39, R51 | CONNECT_TAP | BLE permissions granted, Bluetooth on, paired primary in range | Search starts, device is found, GATT connects, subscription and `hello` follow | No dialog over the screen (INV-5) |
| R43 | WAITING | `primary` bonding a first-time peer | «Ждём подтверждения на основном телефоне», no search button | OS passkey dialog only |
| R39, R51 | ALREADY_BONDED | Bond made by hand in Android settings | Found device is already bonded: subscribe and `hello` without a second pairing | No `createBond()` call from `companion` |
| R47, R48 | SEARCHING | Search running | «Ищем… N с», no search button at all | Server-side 30 s window |
| R49, R50 | EMPTY_RESULT | 30 s with nothing found | Explicit empty result and «Повторить» | Retry starts a new search |
| INV-20 | FOREIGN_PEER | Link address or `hello.deviceId` differs from the record | `ack(5)` path, «это другой телефон», record untouched | Explicit state, no overwrite |
| E01-REQ-41 | UNBONDED_LINK | Write to the frame characteristic before bond | OS refuses; app treats it as expected and waits | No error state |
| R44, R45, R46 | PLATFORM_BLOCKED | Missing permission / Bluetooth off / permanent denial | System permission dialog, system enable request, app settings | Explicit state, never a dead button |

</frozen-after-approval>

## Code Map

- `primary/.../pairing/PairingContract.kt` — canon for the mirrored contract (limits 30 s/15 s, `PairingRecord`, `PairingRecordStore`, `PeerBond`, `SeqCounter`).
- `primary/.../pairing/PairingCoordinator.kt`, `PrimaryPairingScreen.kt` — the opposite end; same order and vocabulary, its own state machine.
- `primary/.../link/BlePrimaryTransport.kt`, `LinkUuids.kt` — `announce`, `DISCOVERY` `velocompanion/2.0`, `requestBond`; the client mirrors the UUIDs.
- `primary/.../ble/FrameQueue.kt`, `test/.../ble/{TestFrames,FrameQueueTest}.kt` — canon for three mirrored files.
- `primary/.../platform/AndroidPlatform.kt` — `AndroidPairingRecordStore` on plain preferences and `DeviceIdentity`.
- `build-logic/.../AppCopyParity.kt` — pairs and `COMPANION_ONLY`; the Keystore pair is already gone.
- `companion/.../pairing/{PairingClient,PairingContract,CompanionPairingState}.kt` — rewritten.
- `companion/.../link/BleCompanionTransport.kt` — GATT client: announce, bond read-only, subscribe after bond, `hello`.
- `companion/.../app/CompanionPairingGraph.kt` — wiring; `platform/AndroidPlatform.kt` gains the record store.
- `companion/.../onboarding/{CompanionOnboarding,OnboardingDemo}.kt`, `ui/CompanionActivity.kt`, `res/values/strings.xml` — steps, notices, one Connect tap.
- `companion/src/debug/.../DebugOnboardingScenario.kt` — screenshot scenarios `searching`, `waiting`, `connected`, `identity`, `version`.

## Tasks & Acceptance

**Execution:**
- [ ] Mirror `PairingContract.kt`, `FrameQueue.kt`, `LinkUuids.kt`, `PlatformContract.kt`, `test/ble/TestFrames.kt`, `test/ble/FrameQueueTest.kt` from `primary` — parity is the contract.
- [ ] Rewrite `PairingClient.kt` and `CompanionPairingState.kt` — bond-only client; `PairingRecordStore` in memory of the JVM tests.
- [ ] Rewrite `BleCompanionTransport.kt` — GATT → bond → subscribe → `hello`; announce write ≤ 1/s, cleared on disconnect; no `createBond()`.
- [ ] Rewrite `CompanionPairingGraph.kt`, add `AndroidPairingRecordStore` to `companion/.../platform/AndroidPlatform.kt`, delete `platform/keystore/AndroidPairingStore.kt`.
- [ ] Rewrite `CompanionOnboarding.kt`, `OnboardingDemo.kt`, `CompanionActivity.kt`, `strings.xml`, `DebugOnboardingScenario.kt` — one tap, seconds, timeout, retry, waiting, connected, mismatch, version mismatch.
- [ ] Rewrite `PairingClientTest.kt`, `PairingFakes.kt`, `CompanionOnboardingTest.kt`.

**Acceptance Criteria:**
- E01-REQ-41: WHEN a frame characteristic is written before the bond, the OS shall refuse it and the app shall treat that as expected.
- R37, R38: WHEN the rider pairs, the only code shown shall be the Android system passkey dialog on both phones.
- R39: WHEN the rider taps Connect on `companion`, the app shall connect to the bonded primary without asking for a code.
- R42: WHEN the rider taps the found device on `primary`, `companion` shall not call `createBond()` itself.
- R43: WHILE `primary` bonds, `companion` shall show «Ждём подтверждения на основном телефоне».
- R47, R48: WHILE a search runs, `companion` shall show elapsed seconds and no search button.
- R49, R50: WHEN 30 s pass with nothing found, `companion` shall show the empty result and a working Retry.
- INV-20: WHEN the address or `hello.deviceId` differs from the record, the app shall keep the record and show «это другой телефон».
- E01-REQ-42: WHEN a client reads the discovery characteristic unpaired, it shall get `velocompanion/2.0` and nothing else.
- INV-6: WHEN the app's files are inspected, no long-lived pair key shall exist.

## Implementation Notes

- Mirrored byte for byte from `primary` (only the `package`/import prefix differs): `pairing/PairingContract.kt`, `ble/FrameQueue.kt`, `link/LinkUuids.kt`, `platform/PlatformContract.kt`, `test/ble/TestFrames.kt`, `test/ble/FrameQueueTest.kt`. `:companion:checkAppCopyParity` is green.
- Deleted `companion/.../platform/keystore/AndroidPairingStore.kt`; the record lives in `AndroidPairingRecordStore` inside `companion/.../platform/AndroidPlatform.kt` on plain preferences, exactly like the primary's.
- `PairingClient` writes the record only on `ack(ok)` and only when none exists; a stranger's `ack(ok)` for a non-matching address or `deviceId` keeps the gate closed.
- The client also answers `ack(5)`/`ack(4)` to a foreign `hello`, so both ends speak the same language.
- `BleCompanionTransport` never calls `createBond()`. It writes `announce` (`[len][name ≤ 20]`, one write per second, `Build.MODEL` cut on a code-point boundary) from service discovery until the bond, stops it on `BOND_BONDED`/`Live`/disconnect, and subscribes only after the bond — or immediately when the bond already exists (the Android-settings path).
- Two stale leftovers from the previous agents' v1 era were fixed because `:companion:test` has to be green: the golden vector in `NotificationResidentReaderTest` moved from `0x10` to `0x20`, and this plan's own `PairingContract`/`PlatformContract` copies came from the current `primary`, not the PIN-era text.
- Debug scenarios for the screenshots: `searching`, `waiting`, `connected`, `identity`, `version` (`am start --es demo <name>`).
- Lint: 0 errors, 0 warnings in `:companion` after switching to `mutableLongStateOf` and the KTX `SharedPreferences.edit`.
- Review fixes: `PairingLimits` gained `handshakeTimeoutMillis` (6 s) and `handshakeRepeatMillis` (5 s) — the repeat must not be shorter than `HelloRateLimiter.MIN_INTERVAL_MILLIS`, or the schema's "at most one `hello` per peer per 5 s" would be broken by our own retry. Both ends repeat once at 5 s and report `NoResponse` at 6 s.
- `primary` now checks the peer's schema range with `VersionNegotiation` before identity, and starts advertising only from `connect()` (R40 and the step-3 text were promising exactly that).
- "Forget pair" exists on both screens; on a live link it answers with a fresh `hello`, so the pair comes back without restarting either app.
- `AndroidPairingRecordStore` takes a `SharedPreferences` internally, so `AndroidPairingRecordStoreTest` verifies the stored keys on the JVM: five fact keys, nothing that looks like a key.

## Plan Change Log

- Review pass 1 (`changes_requested`) → plan amended in place: every dead end gets an explicit state plus an action, and the handshake gets a deadline on both ends.

## Review Triage Log

- Pass 1: blocker F-1 (both `IdentityMismatch` paths were unreachable exits) — patched: `CompanionAction.ForgetPair`, `retryAction` policy, re-handshake after `forgetPair` on both apps. Major F-2 (one-shot handshake without a deadline) — patched: 6 s deadline, one repeat at 5 s through `HelloRateLimiter`, `NoResponse` on both ends. Major F-3 (`primary` accepted any schema range) — patched: `VersionNegotiation`, `ack(4)`, `PairingState.VersionMismatch`, no record. Minors F-7 (limits injected), F-8 (advertising starts on the tap), F-10 (broken KDoc), F-11 (dead `retry`/`enabled`/`supportsStrongBox`/`ADVERTISED_NAME` removed), F-12 (real preferences test), F-13 (unused imports), F-14 (parity comments), F-15 (screenshots moved into the ticket folder) — all patched.

## Design Notes

The companion is a client, so its states are the client's half of ADR-006, not a copy of `PairingCoordinator`: `Idle → Searching → WaitingForBond (record absent) → Bonded → Connected`, with `BondMissing` when a record exists but the OS has no bond, and `IdentityMismatch`/`VersionMismatch` as sticky diagnoses. The record is written only after `ack(ok)` and only when none exists, so a stranger can never replace the pair.

## Verification

**Commands:**
- `.\gradlew.bat :companion:checkAppCopyParity` -- expected: BUILD SUCCESSFUL
- `.\gradlew.bat test` -- expected: all three modules green
- `.\gradlew.bat check assembleDebug assembleRelease lint` -- expected: BUILD SUCCESSFUL
- `adb install -r companion/build/outputs/apk/debug/companion-debug.apk` and the same for `primary`, then `am start` with `--es demo searching|waiting|connected|identity` -- expected: the four screenshots
