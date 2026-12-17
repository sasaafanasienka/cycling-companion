---
title: 'Auto-connect fails after the peer RPA changes'
type: bugfix
ticket: '16'
created: '2026-12-17'
status: done
baseline_revision: 'b9311d1db0726866c92e48650d71647c20ce4978'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: ['quick']
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s08-telemetry-stream.md
  - _bmad-output/initiative-velocompanion/stand-checks.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/summary.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/bond-removal-evidence.txt
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/final-state.txt
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** BUG-01, BUG-02, BUG-03, BUG-04, BUG-05, BUG-06, BUG-07; INV-1, INV-5, INV-6, INV-12, INV-20

**Problem:** after a clean pair on 0.6.0 both pair records store the peer's LE address observed on the link (`peer_address`), and the evidence shows those are the RPAs used during pairing (`54:77:…` on companion for primary, `62:AF:…` on primary for companion). After the RPA rotates, `connectGatt(autoConnect=true)` to the stored address ends in `connection_failed`, the fallback scan cannot match the peer's new address against the record, and only manual «Забыть пару» plus a new pair recovers the link. The phones still share one system bond (one BR/EDR and one LE record per side), so the failure is address resolution, not a lost or duplicate bond.

**Approach:** record the peer's stable public identity address (the system-bonded dual-mode identity, e.g. the BR/EDR public address of the same phone) beside the last LE address observed at pairing, and accept both addresses as the recorded peer. Auto-connect prefers the stable identity address; the fallback scan accepts either address; identity is still checked strictly against the recorded addresses plus `deviceId`, the bond and the single pairing ceremony stay as they are, and legacy schema-2 records still load (their identity is resolved from the system bond when possible). A pure, JVM-tested resolution function and an Android resolver over `BluetoothAdapter.getBondedDevices()` separate the OS fact from the policy.

## Boundaries & Constraints

**Always:** the Android system bond remains the only pairing ceremony; the companion never calls `createBond()`; identity still requires a recorded BLE address and `hello`/`IDENTITY` `deviceId` match (a foreign address or foreign `deviceId` still yields `ack(5 peer-identity-mismatch)`); no new protocol frame, characteristic or schema change in `:protocol`; a pair record stores facts only (no keys); existing record schema 2 still loads and keeps working (best-effort identity migration), schema 3 adds only the optional identity address; auto-connect schedule, scan budget, link states and UI wording stay unchanged.

**Never:** fix bug 15 (already merged) or touch its streamer; add an app-level key, PIN ceremony or second pairing path; call `createBond()` on the companion; change `tickets.toml`, the bug file, the epic file, version or release metadata; accept an unrecorded address merely because the device is bonded or announces a matching `deviceId`; mark the ticket or epic done; use adb or touch the phones.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| BUG-01, BUG-07 | peer RPA changes after clean pair | record has `peerAddress=<rpa>` and resolved `peerIdentityAddress=<identity>`; connection/scan reports `<identity>` | record accepts both addresses; companion auto-connect/scan reaches the same paired peer and identity check confirms | no manual Forget pair / re-pair needed |
| BUG-01 | RPA rotates but the OS reports the old bonded address | record has `<rpa>` + `<identity>`; scan/connection reports `<rpa>` | record still matches `<rpa>`; link restores | no address expansion needed |
| BUG-03 | link returns after RPA change | `ANNOUNCE` with recorded companion `deviceId` from the identity address, bond present | `IDENTITY` serves status 0; companion verdict is `Ok`, stream gate opens | Pending stays Pending until bond/announce |
| BUG-04 | foreign address | recorded addresses `{rpa, identity}`, connection announces from `AA:…:99` | `onPeerFound`/`onPeerConnected` mark `IdentityMismatch`, no identity exchange, record untouched | `ack(5 peer-identity-mismatch)` |
| BUG-04, INV-20 | foreign `deviceId` at a recorded address | bond present, announce `deviceId` differs from record | status 5; no data frame; record not rewritten | `IdentityVerdict.PeerMismatch` |
| BUG-05, INV-20 | bond missing | OS reports `BOND_NONE` for the recorded addresses | companion shows «нужно сопряжение», never calls `createBond()` | no auto bond |
| BUG-06 | system bonds after recovery | one BR/EDR + one LE record per side | fix creates no bond and no second ceremony | no duplicate bond records |
| BUG-07, migration | legacy schema 2 record | prefs `schema_version=2` with `peer_address=<rpa>`, no identity key | record loads (schema 3, identity null), direct `<rpa>` match works; runtime resolver adds identity when the system bond exposes it | unresolved identity keeps old behavior; no data loss |
| BUG-07, storage | new record with identity | record saved with `peerAddress=<rpa>`, `peerIdentityAddress=<identity>` | prefs contain both facts; reload matches both, ignores a foreign address | malformed/blank identity is not accepted |
| INV-5 | permission missing / malformed bond list | no `BLUETOOTH_CONNECT` or malformed address | identity resolution returns null; pairing/auto-connect falls back to the recorded LE address | no crash, no blocking dialog |

</frozen-after-approval>

## Code Map

- `companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingContract.kt` and `primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingContract.kt` — mirrored verbatim (package line differs). `PairingRecord` currently stores only `peerAddress`; add optional `peerIdentityAddress`, make `matchesAddress` accept either, expose `autoConnectAddress`/`knownAddresses`/`withIdentityAddress`, bump `SCHEMA_VERSION` to 3 with schema-2 load compatibility. Add pure `BondedPeer`/`BondedTransport` and `identityAddressFor(linkAddress, linkName, bonded)` policy: a unique bonded BR/EDR (public identity) device of the same system name, different from the link address, resolves the peer's stable identity (a unique DUAL candidate is the fallback when no BR/EDR candidate exists); ambiguous/incomplete input returns `null` (fail closed).
- `companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt` and `primary/src/main/kotlin/com/velocompanion/primary/platform/AndroidPlatform.kt` — `AndroidPairingRecordStore` currently reads one schema and the five keys; accept schema 2 and 3, read/write optional `peer_identity_address` (omit when null, remove on save with null), keep schema-1 records "not paired". Add `AndroidPeerIdentityResolver` over `BluetoothAdapter.getBondedDevices()` / `getRemoteDevice(address).name` mapped to the pure policy, wrapped for missing permission/malformed input. No API-36 privileged identity API is usable (needs `BLUETOOTH_PRIVILEGED` and does not exist on the API 33/34 phones).
- `companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingClient.kt` — `complete()` creates the record from `current.address`; add an optional `resolveIdentityAddress: (String) -> String? = { null }` dependency and store the resolved identity beside the link address. Keep the strict relation and deviceId verdicts.
- `primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingCoordinator.kt` — `evaluate()` creates the record from the announced address; add the same optional resolver and store the identity. Keep `onPeerConnected` strict against `record.matchesAddress`.
- `companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt` — wire `AndroidPeerIdentityResolver` into the client, pass both addresses to the transport scan selector, use `record.autoConnectAddress` for `auto.update`/`bondState`/live checks, and resolve/migrate legacy records when the identity is still missing (start/refresh + once per confirmed link).
- `primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt` — wire the resolver into the coordinator and add the same legacy-record identity migration on start/refresh/confirmed link; `recordedAddress()` shows the stable address when present.
- `companion/src/main/kotlin/com/velocompanion/companion/link/PeerSelector.kt` — accept an optional additional recorded address (identity) beside the primary expected address; `scanAddress` stays `null` (never pin the scan to an address); matching remains per result.
- `companion/src/main/kotlin/com/velocompanion/companion/link/BleCompanionTransport.kt` — pass the record's second address to `PeerSelector`; no change to GATT, bond, identity or frame paths.
- Tests: `companion/src/test/kotlin/com/velocompanion/companion/platform/AndroidPairingRecordStoreTest.kt` (schema 2/3 load, identity key, clear), a new pure resolution/flow regression test in each pairing test package, and `companion/src/test/kotlin/com/velocompanion/companion/link/PeerSelectorTest.kt` (identity alias accepted immediately). Existing pairing/identity tests (`PairingClientTest`, `PairingCoordinatorTest`, `IdentityContractTest`, `AutoConnectSupervisorTest`) stay green: a record constructed without identity still rejects a foreign address, and the resolver defaults to no-op in old fixtures.
- Evidence (read-only): `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/evidence/2026-12-17-link-stability/` and external `C:\DIY\cycling-companion-stand-evidence\link-stability\`, `pair-fix\` — logcat 17:34 shows the single system pair created both `50:DA:… [BR/EDR]` and `62:AF:… [LE]` on primary (and `E4:84:… [BR/EDR]` + `54:77:… [DUAL]` on companion), while records stored `62:AF:…`/`54:77:…`.

## Tasks & Acceptance

**Execution:**
- [x] `companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingContract.kt` + `primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingContract.kt` — add optional identity address to `PairingRecord`, schema 3 compatibility helpers and the pure identity-address resolution policy; mirror both files.
- [x] `companion/src/main/kotlin/com/velocompanion/companion/platform/AndroidPlatform.kt` + `primary/src/main/kotlin/com/velocompanion/primary/platform/AndroidPlatform.kt` — upgrade both record stores (schema 2→3, optional identity key) and add the Android bond-list identity resolver.
- [x] `companion/src/main/kotlin/com/velocompanion/companion/pairing/PairingClient.kt` and `primary/src/main/kotlin/com/velocompanion/primary/pairing/PairingCoordinator.kt` — accept the optional resolver and write the resolved identity with the new record; keep verdicts and record immutability on mismatches.
- [x] `companion/src/main/kotlin/com/velocompanion/companion/app/CompanionPairingGraph.kt`, `primary/src/main/kotlin/com/velocompanion/primary/app/PrimaryPairingGraph.kt` — wire the resolver, auto-connect on the stable address, pass both addresses to the scan selector, migrate legacy records best-effort.
- [x] `companion/src/main/kotlin/com/velocompanion/companion/link/PeerSelector.kt` + `BleCompanionTransport.kt` — accept the recorded identity alias during scanning without pinning the scan filter.
- [x] `companion/src/test/kotlin/com/velocompanion/companion/platform/AndroidPairingRecordStoreTest.kt` + new regression tests in both pairing packages/`PeerSelectorTest.kt` — cover matrix rows: resolution, storage, schema-2 migration, changed-RPA reconnect, foreign address/deviceId rejection, old record compatibility.
- [x] Run focused JVM tests, then `gradlew.bat test`, `assembleDebug`, `lint`, `check`, `assembleRelease`; prove the new regression fails on the baseline in a temporary worktree and record results in Implementation Notes; remove the temporary worktree.
- [x] Set this plan to `in-review` with review results, commit, push the branch and open a PR to `main` (never merge, never push `main`); leave the tree clean.

**Acceptance Criteria:**
- BUG-01/BUG-02: WHEN the paired peer's LE RPA changes and the system bond exposes the peer's stable identity address, the companion shall auto-connect or fall back to the bounded scan and restore the live link without manual «Забыть пару», a rider tap, or re-pair.
- BUG-03: WHEN the link returns after the RPA change, the existing identity check (`ANNOUNCE`/`IDENTITY` `deviceId` plus the recorded address) shall confirm the paired primary and open the stream gate.
- BUG-04: IF a connection or announcement comes from an address not recorded for the pair or with a foreign `deviceId`, THEN the existing identity check shall reject it (`IdentityMismatch`/status 5) and leave the record untouched.
- BUG-05/BUG-06: the fix shall not call `createBond()` on the companion, add a pairing ceremony, or create/alter system bonds; one BR/EDR + one LE bond remains the system bond.
- BUG-07: new JVM tests shall cover pair-record address storage and resolution (changed RPA resolving to the same paired peer, schema-2 record compatibility, foreign peer rejection) and shall be red on the baseline commit and green on the fix.
- INV-5/INV-12/INV-20: no new blocking UI or permission dialog, no new protocol frame/key, encrypted link and the single system-bond pairing remain intact.

## Implementation Notes

- 2026-12-17 — Plan started at baseline `b9311d1db0726866c92e48650d71647c20ce4978` on branch `fix/e01-bug16-rpa-auto-connect` (created from `main`).
- 2026-12-17 — `PairingContract.kt` (mirrored verbatim in both apps; `checkAppCopyParity` green): `PairingRecord` gained optional `peerIdentityAddress`, schema 3 (`OLDEST_READABLE_SCHEMA = 2`), `matchesAddress` accepts either recorded address, `autoConnectAddress` prefers the stable identity, plus `knownAddresses`/`withIdentityAddress`. Pure `BondedPeer`/`BondedTransport`/`identityAddressFor` resolves a unique bonded **Classic** public identity of the same system device name (or, only when no Classic candidate exists, a unique `DUAL` candidate); missing/ambiguous facts return `null` (fail closed). Name is only used to correlate the OS bond records, never as an identity fact; the identity address still has to match the record.
- 2026-12-17 — `AndroidPairingRecordStore` in both `platform/AndroidPlatform.kt` reads schema 2 or 3 (schema 3 written; identity key `peer_identity_address` optional, removed when null, schema 1 still "not paired") and adds `AndroidPeerIdentityResolver` over public `BluetoothAdapter.getBondedDevices()` + `getRemoteDevice(address).name`; permission/disabled-adapter/malformed-address failures return `null`. It does not use the API-36 privileged identity API (requires `BLUETOOTH_PRIVILEGED` and is absent on API 33/34).
- 2026-12-17 — `PairingClient.complete()` and `PairingCoordinator.evaluate()` store the raw LE address plus the resolved stable identity on a new record; `onPeerFound`/`onPeerConnected`/`evaluate` also accept a raw new RPA that the resolver maps to the recorded identity. Existing strict address/deviceId rules stay: a foreign address that does not resolve to a recorded address (or a foreign `deviceId`) still yields `IdentityMismatch` / `status 5`; an existing record is never rewritten on reconnect.
- 2026-12-17 — `CompanionPairingGraph`/`PrimaryPairingGraph` wire the resolver, run one best-effort migration of legacy records on start/refresh and after the identity is first confirmed, show the stable address in diagnostics and use `autoConnectAddress` for `bondState`/`connectGatt(autoConnect=true)`. `PeerSelector` accepts the recorded identity alias and a resolver-mapped rotated RPA immediately (the scan filter still has no address); `BleCompanionTransport` passes both records + resolver. No change to `:protocol`, frames, UI wording, pairing ceremony, auto-connect schedule or scan budget; `createBond()` remains only on `primary`; bug 15 file untouched.
- 2026-12-17 — Focused JVM tests green: companion `PeerIdentityResolutionTest` (15 tests), `PairingClientTest`, `IdentityContractTest`, `PeerSelectorTest`, `AndroidPairingRecordStoreTest` (10); primary `PeerIdentityResolutionTest` (7), `PairingCoordinatorTest`, `AndroidPairingRecordStoreTest` (4). Existing pairing/identity/auto-connect tests were not modified in expectation (only fixtures gained an optional resolver parameter and PeerSelector/Store tests gained cases).
- 2026-12-17 — Baseline proof: detached worktree at `b9311d1db0726866c92e48650d71647c20ce4978`, only a temporary `BaselineRpaProofTest` added (schema-2 record with `peer_address=54:77:E2:22:B6:21` and `peer_identity_address=E4:84:D3:F2:A6:35`, asserts `matchesAddress("E4:84:D3:F2:A6:35")`). `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.platform.BaselineRpaProofTest"` FAILED at `BaselineRpaProofTest.kt:26` with `java.lang.AssertionError` (the baseline store ignores the identity fact, so the rotated RPA does not match the record); the equivalent test on the fixed branch (`AndroidPairingRecordStoreTest > a stored identity key resolves the RPA even on a schema 2 record`) PASSES. The full new test source also does not compile on the baseline because the record identity API is new. The temporary worktree was removed; external log `C:\DIY\cycling-companion-stand-evidence\bug16-baseline-failure.txt`.
- 2026-12-17 — Full verification on the branch: `.\gradlew.bat test` PASS — 926 JVM tests (primary 262, companion 579, protocol 85), 0 failures, 0 skipped; `.\gradlew.bat assembleDebug` PASS; `.\gradlew.bat lint` PASS; `.\gradlew.bat check` PASS (parity/guards included); `.\gradlew.bat assembleRelease` PASS. Logs: `C:\DIY\cycling-companion-stand-evidence\bug16-gradle-test.txt`, `bug16-gradle-verify.txt`.
- 2026-12-17 — Two-phone HITL stand: NOT RUN. Phones are disconnected by the user's instruction; no adb/BLE/stand action was taken, no APK installed or pair state changed. The fix is not claimed as stand-verified; the plan records the open HITL checks under Manual checks.
- 2026-12-17 — Residual risk (not a test failure): the real-phone resolver depends on the OEM bond list exposing the peer's Classic/public record with the same system name as the LE record (present in the 2026-12-17 stand evidence: `50:DA… [BR/EDR]` beside `62:AF… [LE]`, `E4:84… [BR/EDR]` beside `54:77… [DUAL]`). If a future stack reports only the old RPA and no public bond record / no name, resolution stays `null` and the old single-address path applies; the stand checklist must confirm both OS outcomes (resolved identity or old bonded address).

## Plan Change Log

## Review Triage Log

Inline quick-lens pass on 2026-12-17 (no reviewer subagents available at this delegation depth; the quick lens was run in this session against the full working-tree diff including untracked files). Verdicts: 0 high, 0 medium, 0 low, 0 false, 0 maybe-false. No patch or deferral was needed.

| # | Finding | Verdict | Route | Evidence / action |
|---|---------|---------|-------|-------------------|
| — | none | — | — | — |

## Review

Inline quick-lens pass on 2026-12-17 against the working-tree diff since `b9311d1db0726866c92e48650d71647c20ce4978`. Scope: `PairingContract` mirror (record schema 3 + identity policy), both record stores and bond-list resolver, `PairingClient`/`PairingCoordinator` resolver wiring and strict verdicts, both pairing graphs, scan selector/transport, and all new/updated tests. No unmet frozen requirement, invariant, OKR or legacy acceptance criterion was found; the record still stores facts only, the single system bond remains the only ceremony, `createBond()` is never called on the companion, no `:protocol` change was made, and foreign address/`deviceId` tests remain green. The only residual constraints are the documented OEM bond-list assumption and the not-run two-phone HITL stand; neither is a code finding.

## Design Notes

The fix keeps the system bond as the authority and splits facts from policy:

- The pair record keeps the LE address seen on the link (`peerAddress`) and adds the peer's stable public identity address (`peerIdentityAddress`) resolved from the system bond list. `matchesAddress` accepts either recorded address; `autoConnectAddress` prefers the identity address and falls back to the link address for legacy/non-dual-mode cases. A foreign address is still rejected because it is in neither recorded address.
- Resolution policy is pure and mirrored in `PairingContract`: among system-bonded devices, a unique `BR_EDR` (Classic/public identity) device with the same system device name as the linked peer and a different address is the peer's identity; when no Classic candidate exists, a unique `DUAL` candidate is accepted; LE entries (RPAs) are never chosen and ambiguity or missing name returns `null`, leaving the old single-address behavior. The name only correlates OS bond records, never substitutes for the address check. On the test phones this maps `54:77:… (DUAL)` to `E4:84:… [BR_EDR]` on companion and `62:AF:… [LE]` to `50:DA:… [BR_EDR]` on primary, matching the stand evidence.
- The Android implementation reads only public `BluetoothAdapter.getBondedDevices()`/`BluetoothDevice` facts (permission failures and malformed addresses degrade to `null`); it does not use the API-36 `getIdentityAddressWithType()` because it requires `BLUETOOTH_PRIVILEGED` and the stand phones run API 33/34.
- Record schema 3 adds the optional `peer_identity_address` preference; schema 2 records (the 0.6.0 records in the field) still load and gain the identity through the graph's migration/refresh when the system bond exposes it. Old readers would treat schema 3 as not paired, which is the same deliberate upgrade rule schema 2 used for the retired PIN record; existing schema-2 records are never turned into "not paired" by the new build.
- Auto-connect uses the identity address for `bondState`/`connectGatt(autoConnect=true)`; the bounded scan accepts both recorded addresses immediately and also accepts a raw rotated RPA that the bond resolver maps to the recorded identity (no 10 s grace race), so whichever address the OS reports for the bonded peer (the identity, the old bonded address, or a resolvable new RPA), the scan connects and the identity exchange confirms. Incoming connections/announces on either side likewise check the recorded addresses or the resolved identity; foreign addresses and foreign `deviceId` still fail before any data gate opens.

## Verification

**Commands:**
- `.\gradlew.bat test` — PASS; 926 JVM tests (primary 262, companion 579, protocol 85), 0 failures, 0 skipped.
- `.\gradlew.bat assembleDebug` — PASS; both debug APKs build.
- `.\gradlew.bat lint` — PASS; no lint errors (including no restricted/privileged API use).
- `.\gradlew.bat check` — PASS; unit tests, copy-parity and guard checks green.
- `.\gradlew.bat assembleRelease` — PASS; both release APKs build.
- Focused runs: `.\gradlew.bat :companion:testDebugUnitTest --tests "com.velocompanion.companion.pairing.PeerIdentityResolutionTest" --tests "com.velocompanion.companion.pairing.PairingClientTest" --tests "com.velocompanion.companion.pairing.IdentityContractTest" --tests "com.velocompanion.companion.link.PeerSelectorTest" --tests "com.velocompanion.companion.platform.AndroidPairingRecordStoreTest"` — PASS (companion new 15 + existing pairing/identity/selector/store); `.\gradlew.bat :primary:testDebugUnitTest --tests "com.velocompanion.primary.pairing.PeerIdentityResolutionTest" --tests "com.velocompanion.primary.pairing.PairingCoordinatorTest" --tests "com.velocompanion.primary.platform.AndroidPairingRecordStoreTest"` — PASS (primary new 7 + existing coordinator/store).
- Baseline proof in a detached worktree at `b9311d1db0726866c92e48650d71647c20ce4978` with only the temporary `BaselineRpaProofTest` copied — FAILED as required (`java.lang.AssertionError` at `BaselineRpaProofTest.kt:26`; baseline store ignores the stored identity so the rotated RPA does not match); fixed branch PASSES the equivalent test (`AndroidPairingRecordStoreTest > a stored identity key resolves the RPA even on a schema 2 record`).

**Manual checks (if no CLI):**
- Not run: two-phone stand (phones disconnected by request). See Manual checks.

## Manual checks

- **Two-phone HITL stand (required by the ticket, `hitl: true`): NOT RUN.** The lead/user disconnected the phones and forbade adb/BLE/stand actions. No APK was installed, no app was restarted, no Bluetooth or pair state was changed or queried.
- **What must run when phones are allowed again:** install 0.6.1 debug on both phones over the existing pair (do not Forget pair first), confirm the existing record migrates and shows the identity address in diagnostics; confirm `link_state=live`; change the peer RPA (wait for rotation or toggle Bluetooth/restart as in the reproduction); with both apps open and Bluetooth on, confirm the companion auto-connects via autoConnect or the bounded scan without a rider tap/«Забыть пару»/new pair; confirm `IDENTITY` is ok, one BR/EDR + one LE system bond per side, no second pairing prompt, and the stream returns to `live`. Then repeat the RPA change a second time (second toggle/restart) and confirm auto-connect still restores; test a foreign peer cannot open the link with the stored record.

## Stand evidence (2026-12-18)

- Fixes build 0.6.0 (versionCode 17, debug; PR #60/#61 merged into `main` at `e277c2d`) installed with `adb install -r` on both phones: **Success**; data and pair preserved. Pair records migrated **schema 2→3** on both sides: `peer_identity_address` added (primary: bonded BR/EDR identity of the companion; companion: bonded BR/EDR identity of the primary); the old RPA stays in `peer_address`; `device_id`/`paired_at` unchanged. **Migration PASS.**
- **Identity autoConnect PASS:** companion logcat shows `connect(auto:true)` to the identity address, then the fallback scan to the old RPA; the link came up `live` after migration. Without «Забыть пару», bond removal or re-pair, Bluetooth off/on + `am force-stop`/relaunch restored the link (`live`, IDENTITY/Connected, `draw`/`time_sync`). After a clean reboot of both phones (primary unlocked by the user) and app launch, the link restored again without re-pair; the LE addresses stayed unchanged.
- **Accepted open limitation — actual RPA rotation is not reproduced.** On this stand the LE/RPA addresses stayed the same for 25+ minutes of live link, after Bluetooth off/on, after app restarts and after a clean reboot; `rpa-monitor` shows 11 checks with unchanged addresses. Therefore the BUG-01/BUG-02 part about a real peer RPA change remains **unverified / INCONCLUSIVE**, not PASS; a separate way or stand to force RPA rotation is needed. PASS is claimed only for migration 2→3, identity-based autoConnect, recovery without re-pair and the JVM regression.
- Evidence: [summary](evidence/2026-12-18-bug15-16/summary.md), [identity/migration](evidence/2026-12-18-bug15-16/identity-evidence.txt), [RPA rotation summary](evidence/2026-12-18-bug15-16/rpa-rotation/summary.md), [RPA monitor](evidence/2026-12-18-bug15-16/rpa-rotation/rpa-monitor.txt), [connect logcat](evidence/2026-12-18-bug15-16/rpa-rotation/logcat-connect-excerpt.txt), [reboot summary](evidence/2026-12-18-bug15-16/rpa-rotation/reboot/summary.md), [reboot final state](evidence/2026-12-18-bug15-16/rpa-rotation/reboot/final-state.txt), [post-reboot connect logcat](evidence/2026-12-18-bug15-16/rpa-rotation/reboot/logcat-connect-after-reboot.txt), pairing before/after XML and install logs in the same evidence folder.
- The earlier Manual checks note «NOT RUN» is superseded by this stand evidence for bug 16; the code map, Implementation Notes and Verification sections are unchanged, and the closed E01 history and accepted open points are not rewritten.
