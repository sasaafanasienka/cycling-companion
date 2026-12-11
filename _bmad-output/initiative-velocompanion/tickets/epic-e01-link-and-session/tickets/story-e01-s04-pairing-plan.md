---
title: 'e01-s04 — PIN pairing, Keystore-wrapped pairingKey and a proof-gated stream'
type: feature
ticket: '4'
created: '2026-12-11'
status: built
baseline_revision: 'ef918f0c5a4815723cbedeb9a7d748f4ab9195b9'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 3
context:
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-pairing.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - AGENTS.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-41, E01-REQ-42, E01-REQ-43, E01-REQ-44, E01-REQ-45, E01-REQ-46, E01-REQ-47, E01-REQ-48, E01-REQ-49, E01-REQ-50, E01-REQ-51, E01-REQ-98, E01-REQ-99, E01-REQ-100, E01-REQ-101, INV-6, INV-12, E01-INV-3

**Problem:** The link seam of s03 has no radio behind it and no pairing: nothing declares encrypted-MITM characteristics, derives the PIN-bound `pairingKey`, proves the pair on a new session, or keeps `telemetry`/`position` off the wire until the proof verifies. No device is attached to this machine, so G3 (bond, encryption, two-phone restart) cannot be run here and must not be claimed.

**Approach:** Put the pairing primitives in `:protocol` (P-256 ECDH, `pairingKey`, `pair_request` proof, `pair_reply` confirm — pure JCE, no clocks/randomness), a JVM state machine per role in each app (`PairingCoordinator` on `primary`, `PairingClient` on `companion`) behind interfaces for Keystore, PIN/nonce sources and the transport, and thin Android glue in `link/` + `platform/` that implements `FrameTransport` over GATT with `PERMISSION_*_ENCRYPTED_MITM`, advertising and scanning through the ADR-011 façade.

## Boundaries & Constraints

**Always:** `INV-12` — the OS refuses characteristic access until the link is encrypted, so the gate is declared in permissions and not enforced by application code; `INV-6` — `pairingKey` never leaves the device and exists on disk only wrapped by a non-exportable `AndroidKeyStore` AES/GCM key; `E01-INV-3` — no per-frame AEAD; `hello` stays frozen at 19 bytes and the proof rides in `pair_proof` (`0x32`, payload 28); PIN, `pairingKey`, `proof` and `tag` never reach an audit event, log or journal; `Build.VERSION.SDK_INT` only in `platform/` (ADR-011); versions only in `gradle/libs.versions.toml` (no new dependency is needed); build only through `gradlew.bat`.

**Never:** no full permissions onboarding (s06), no auto-connect/backoff/`time_sync` (s05), no `telemetry`/`position` producer (s08), no `SessionJournal` writer (s09) — the audit seam is an interface with a no-op default; no bond/encryption claim without devices; no change to the s03 seam's API; no per-frame cipher in `:protocol`; no fourth Gradle module.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| REQ-41 | ENCRYPTED_MITM | GATT service built on `primary` | Frame characteristic carries `PERMISSION_READ_ENCRYPTED_MITM \| PERMISSION_WRITE_ENCRYPTED_MITM`; CCCD does too | Pre-bond access refused by the OS (`GATT_INSUFFICIENT_ENCRYPTION`) |
| REQ-42 | DISCOVERY | Version characteristic | Readable without bond, public constants only (no PIN, key, session) | — |
| REQ-43 | SIX_DIGIT_PIN | Rider starts pairing | State carries a six-digit PIN (`000000`–`999999`, leading zeros kept) | — |
| REQ-44 | FIVE_MINUTE_WINDOW | `pair_request` at 4:59 and at 5:00 | Accepted inside, refused `pair_reply(status=2)` at the boundary | Window reopens only on rider action |
| REQ-45 | KEY_DERIVATION | Fixed PIN, ids and ephemeral keys | `pairingKey = HKDF(ecdhShared ‖ PBKDF2(pin), salt = idP ‖ idC)` matches the pinned vector | Wrong PIN yields a different key and no store write |
| REQ-46 | KEYSTORE | Successful pair | Only ciphertext + IV + record in prefs; key wrapped by AndroidKeyStore AES/GCM | Undecryptable blob reads as "no pair", state `PairAgainNeeded` |
| REQ-47 | WRONG_PIN | `pair_request` proof mismatch | `pair_reply(status=1)`, gate stays closed, failure counter grows | — |
| REQ-48 | THREE_STRIKES | Third failed `pair_request`/`pair_proof` | Window closes, next `pair_request` gets `pair_reply(status=2)`, only `startPairing` reopens | — |
| REQ-49 | PAIR_ONCE | Verified `pair_proof` tag in a later session | `ack(status=0)`, gate opens, no PIN asked | — |
| REQ-50 | LOST_BOND | Bond removed, app data kept | `companion` state `PairAgainNeeded`; `primary` gate stays closed | — |
| REQ-51 | PIN_HYGIENE | Any state or audit event | No PIN, key, proof or tag in `describe()`/`toString()` of audit events | Journal stays s09's |
| REQ-98 | PROOF_FRAME | `pair_proof` encode/decode | 32 bytes, payload 28 (`sessionId` 4, `nonce` 8, tag 16) | — |
| REQ-99 | PROOF_AFTER_HELLO | Link goes live with a stored key | Exactly one `pair_proof` after `hello`, then `ack` | No resend after the one allowed retry |
| REQ-100 | STREAM_GATED | Unconfirmed pair, `telemetry`/`position` offered | Not sent; control frames still flow | Gate is checked before transport `send` |
| REQ-101 | BAD_PROOF | Corrupted tag, then `sessionId` ≤ stored | `ack(status=5)`, then `ack(status=6)`; gate closed; replay invalidates the pair | Three negatives → `pair not confirmed`, no retry loop |

</frozen-after-approval>

## Code Map

- `protocol/src/main/kotlin/com/velocompanion/protocol/crypto/` — `Hkdf.kt`, `PinKdf.kt`, `KeyConfirmation.kt` exist and are reused as-is; new `EcdhP256.kt`, `PairingKey.kt`, `PairingTranscript.kt` sit beside them. JCE only (`KeyFactory`, `KeyAgreement`, `Mac`), no randomness, no clocks — `checkProtocolPurity` forbids both.
- `protocol/src/test/kotlin/com/velocompanion/protocol/GoldenVectors.kt`, `FragmentationTest.kt` — house test style and the existing HKDF/PBKDF2/tag vectors (`V14`–`V16`); new vectors are pinned literals produced by an independent Python/`cryptography` implementation, not by the code under test.
- `protocol/src/main/kotlin/com/velocompanion/protocol/payload/PairPayload.kt`, `PairProofPayload.kt`, `AckPayload.kt`, `HelloPayload.kt` — frozen layouts and status constants (`PairReplyStatus`, `AckStatus`); do not change.
- `protocol/src/main/kotlin/com/velocompanion/protocol/Fragmentation.kt` — `BulkFragmenter`/`BulkReassembler` are what the GATT transports call; the 400 ms timeout and the 2-fragment split of `pair_proof` at `attPayload` 20 are already proven.
- `primary/src/main/kotlin/com/velocompanion/primary/ble/FrameTransport.kt`, `FrameQueue.kt` — the seam and queue of s03; `FrameTransport` is implemented, never modified. New non-mirrored files must stay out of `**/ble/`: `AppCopyParityTask` rejects any `.kt` there that is not a byte-identical twin.
- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/AppCopyParity.kt` — add pairs for the files that really are identical in both apps (`pairing/PairingContract.kt`, `link/LinkUuids.kt`); role-specific classes stay unpaired.
- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt`, `ProtocolPurityTask.kt` — where a new `PlatformGuardTask` (ADR-011: `Build.VERSION` outside `platform/`) gets registered on `check` for both apps.
- `primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt`, `companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt` — the whole UI today; PIN display and PIN entry live here, strings in `res/values/strings.xml`.
- `primary/src/test/kotlin/com/velocompanion/primary/ble/LoopbackFrameTransport.kt` (mirrored in `:companion`) — the fake link used by the gate test; test source set only.

## Tasks & Acceptance

**Execution:**
- [x] `protocol/.../crypto/EcdhP256.kt`, `PairingKey.kt`, `PairingTranscript.kt` — P-256 agreement, HKDF key derivation and both pairing transcripts as pure functions over byte arrays — E01-REQ-45 needs a contract-side derivation, not an app one.
- [x] `protocol/src/test/.../PairingCryptoTest.kt`, `PairingVectors.kt` — pinned vectors for public keys, shared secret, PIN key, `pairingKey`, request proof, reply confirm, proof tag, plus negative cases (off-curve point, wrong PIN, mutated transcript) — G2-style proof without devices.
- [x] `build-logic/.../PlatformGuardTask.kt` + registration in `VeloAndroidAppPlugin.kt` — fail `check` when `Build.VERSION` appears outside `platform/` — ADR-011's mechanical half.
- [x] `build-logic/.../AppCopyParity.kt` — pairs for `pairing/PairingContract.kt` and `link/LinkUuids.kt` — the two files that must not drift between the apps.
- [x] `primary/.../pairing/PairingContract.kt`, `PairingState.kt`, `PairingCoordinator.kt`, `ProofGatedSender.kt` — window, PIN, failure counter, key derivation/wrapping, proof verification, replay handling, stream gate — the whole gate is one deterministic class with time as an argument.
- [x] `primary/.../platform/` — `PlatformContract.kt` (paired), `AndroidPlatform.kt` (capabilities, gateway, clock, Bluetooth status), `keystore/AndroidPairingStore.kt` — the only place with `SDK_INT`, `Context` and `AndroidKeyStore`.
- [x] `primary/.../link/BlePrimaryTransport.kt` — advertiser + GATT server with encrypted-MITM characteristics, implementing `FrameTransport` — E01-REQ-41/42 and the real link.
- [x] `primary/.../app/PrimaryPairingGraph.kt`, `ui/PrimaryActivity.kt`, `res/values/strings.xml` — wire coordinator to transport, show PIN/window/degradation inline.
- [x] `companion/.../pairing/PairingContract.kt`, `PairingState.kt`, `PairingClient.kt` — PIN entry, `pair_request`, confirm verification, `pair_proof` on live link, negative-ack counter, pair-again state.
- [x] `companion/.../platform/`, `companion/.../link/BleCompanionTransport.kt`, `app/CompanionPairingGraph.kt`, `ui/CompanionActivity.kt`, `res/values/strings.xml` — scanning through the façade, GATT client, bond state, PIN entry screen.
- [x] both `AndroidManifest.xml` — BLE permissions (advertise/connect on `primary`; scan/connect and pre-31 location on `companion`) — without declarations nothing can advertise or scan.
- [x] `primary/src/test/.../pairing/`, `companion/src/test/.../pairing/` — coordinator/client tests for every matrix row, the audit-hygiene test, the gate test on loopback and the `pair_proof` fragment case.
- [x] Round 2: tag-before-`sessionId` order, idempotent `==`, `ack(7)` + `PairingRecord.peerAddress` in `:protocol`/SCHEMA, identity checks on both ends (`PairingCoordinator`, `PairingClient`), `LinkSlot` + one outbound channel in both graphs, `BondRequired` assignment, `AndroidPairingStore` takes `PlatformCapabilities`, `AppCopyParity` covered prefixes, `PlatformGuardTask` exact package, dead test helpers removed, `nextSessionId` ceiling and PIN/window constants, stand checklist written into `## Verification`.

**Acceptance Criteria:**
- REQ-41: The `primary` shall declare every payload characteristic with `PERMISSION_READ_ENCRYPTED_MITM` and `PERMISSION_WRITE_ENCRYPTED_MITM`.
- REQ-44: WHEN the rider starts pairing, the window shall stay open for 5 minutes and `pair_request` shall be refused as `not-ready` after it.
- REQ-48: WHEN the third pairing or proof attempt fails, the window shall close and only a rider action shall reopen it.
- REQ-49: WHEN a `pair_proof` tag verifies, the `primary` shall confirm the session and open the stream without asking for a PIN.
- REQ-100: WHILE the pair is unconfirmed, no `telemetry` or `position` frame shall reach the transport.
- REQ-51: No audit event shall carry the PIN, `pairingKey`, proof or tag.

## Implementation Notes

- Headless run: checkpoint 1 was auto-approved (no human in the session), the plan was locked and executed directly; no branch, no commit, no push (project rule).
- `:protocol` was touched on purpose: E01-REQ-45 puts `pairingKey` derivation in the contract, and ADR-006 puts the transcripts there too. `EcdhP256` derives the public key arithmetically (JCE cannot build a public key from a private scalar) and uses `KeyAgreement("ECDH")` for the shared secret; no randomness or clocks, so `checkProtocolPurity` stays green.
- **Salt decision.** The 16-byte per-pair salt of AS-2 is realised as `deviceIdPrimary ‖ deviceIdCompanion`, exactly the HKDF salt of AD-6; the same 16 bytes are the PBKDF2 salt. That is why a `hello` exchange precedes `pair_request`: without both 8-byte ids the transcript cannot be built. No field was added; `pair_request` stays 79 bytes and `pair_reply` 78.
- **Session-id rule.** The PIN pairing allocates `previous + 1` on both sides and treats the session as confirmed; the proof of the next session uses `stored + 1`. Per the 2026-12-10 decision, `sessionId` at or below the stored value is a replay and invalidates the pair. Consequence recorded honestly: if the `ack` is lost, the one allowed retry looks like a replay and forces a re-pair — stricter than ADR-006's retry wording, but the decision is later and explicit. **Superseded 2026-12-11** by the round-2 rule below and by ADR-006: the order is peer identity → tag → `sessionId`, `==` is an idempotent `ack(0)`, and only `<` invalidates the pair.
- **Counter.** Both sides count failures; three close the window on `primary` and stop attempts on `companion` (`PairNotConfirmed`), and only rider action reopens it. A new link cycle resets the companion counter — otherwise a restart would leave the wheel screen permanently dead.
- Files stay out of `**/ble/` on purpose: `AppCopyParityTask` requires every `.kt` there to be a byte-identical twin of the other app, and a coordinator is not a mirror of a client. Shared code that really is identical (`pairing/PairingContract.kt`, `platform/PlatformContract.kt`, `link/LinkUuids.kt`) is declared in `AppCopyParity.PAIRS` instead, so drift fails `check`; the `ble/` file-set scan was narrowed to `ble/` for that reason.
- Keystore failures are values: `store.save` runs inside `runCatching`, a failure answers `pair_reply(status=1)`/`ack(5)` (the registry has no better status), sets the explicit state, and the audit records `reason=storage_unavailable`. No exception crosses into a GATT callback (E01-REQ-31).
- No new dependency was added, so `gradle/verification-metadata.xml` was not regenerated; all crypto is JCE available on API 26+.
- Deliberately not built: permission requesting (s06), auto-connect/backoff/MTU/`time_sync` (s05), the `telemetry` producer (s08), the journal writer (s09). `PairingAudit` is the seam s09 plugs into; the transports delete their channels on `Lost` per the s03 contract, and reconnection is s05's.
- **Round 2 (review pass 2).** `pair_proof` verification order is tag-first, then `sessionId`: `<` is replay and invalidates, `==` is an idempotent `ack(0)` on an untouched record, `>` is the normal path — the same order ADR-006 now states. Identity is `deviceId` from `hello` **plus** the peer's BLE address from the link, stored in `PairingRecord.peerAddress` and checked before any tag verification; a mismatch answers `ack(7 peer-identity-mismatch)` and counts towards the three strikes, and the companion never issues a tag for such a peer. `AckStatus.PEER_IDENTITY_MISMATCH` and the record's `peerAddress` are part of the v1 contract now (`protocol/SCHEMA-v1.md`), so the schema doc was updated in the same change.
- **Round 2, lifecycle.** Each app has one `LinkSlot`, one outbound `Channel` and one sender coroutine: the transport is closed and dropped on `Lost`/`Closed`/refusal, and the next rider action creates a new one; frames are serialized, so `hello` cannot be overtaken by `pair_proof`. The graphs no longer report success for a frame the transport never took (`submitPin` returns `false`).
- **Round 2, gates.** `AppCopyParityTask` covers every `src/main` file under `pairing/`, `link/` and `platform/` through pairs or explicit role lists, and `PlatformGuardTask` matches the exact `com/velocompanion/<app>/platform/` package and scans only `src/main`. Both were mutation-proven (a stray file and a decoy `feature/platform/` fail the build).

## Plan Change Log

- 2026-12-11, review pass 2 (`changes_requested`) → this round. **Triggering findings:** F-1 (replay checked before the tag, so an unauthenticated frame erased the pair), F-2 (the replay rule was stricter than the architect's decision), F-10/F-11 (the device checklist lived only in the report and contained unobservable rows; the environment was described wrongly), F-9 (the `ble/`-only file-set check left `pairing/`, `link/`, `platform/` uncovered), F-19 (the platform guard matched any `platform` directory and only scanned `src/main` by accident).
  **Amended:** the Verification section was replaced with an eleven-row stand checklist (id, requirement, pre-warning, exact command, expected observation, cleanup) plus an explicit "environment: no BLE stand, only `emulator-5554`" statement and a list of obligations moved to s08 (stream before/after proof) and s09 (journal lines); Design Notes updated for the gate (icon included, identity-bound), for the idempotent-`==` rule and for the address binding; Implementation Notes extended with the round-2 decisions.
  **Owner-side decisions recorded in the frozen block's spirit:** replay order is tag-first and `==` is idempotent (lead's decision F-2, now also ADR-006); identity is `deviceId` **plus** the peer's BLE address from the link (ADR-006 rule 1, new `ack(7)`); a foreign peer counts towards the three strikes.
  **Known-bad state avoided:** a bond-only attacker erasing the pair with `sessionId=0`; a lost `ack(ok)` forcing a re-pair; a second phone inheriting the stream by presenting its own `hello`; a checklist nobody can run.
  **KEEP:** the tag-then-`sessionId` order; `MessageDigest.isEqual`; the `PairingAudit` metadata-only seam; `LinkSlot` + one outbound channel; the three shared pairs and the covered-prefix scan; the monotonic-clock-only timing.

## Review Triage Log

- 2026-12-11 — the `quick` lens instruction was not launched: this session is a delegated subagent at depth 1 with zero remaining delegation levels, so no reviewer child can be spawned (same constraint as s03). Self-review was performed against the frozen intent, the I/O matrix and the four gate commands; the process gap is recorded here rather than hidden.
  - Self-review findings and resolutions: (1) keystore failure could have thrown into a GATT callback → wrapped in `runCatching`, added `STORAGE_UNAVAILABLE` and three tests; (2) the `ble/` file-set scan rejected the new non-mirrored packages → narrowed the scan to `ble/` and declared the three genuinely mirrored files as pairs; (3) `StrongBoxUnavailableException` broke `NewApi` on `:companion` (min 26) → replaced with the `ProviderException` parent and a silent TEE fallback; (4) the companion counter could never reach three inside one session → negative `ack` now re-sends one proof with a fresh nonce until the third refusal; (5) an unused helper leaked into the coordinator test → removed.
  - Matrix coverage: REQ-43..45, REQ-47..51, REQ-98..101 have JVM-covering tests that ran; REQ-41 and REQ-42 are OS-level (characteristic permissions and an unencrypted discovery read) and are covered only by the device checklist below — no JVM test claims otherwise.
- 2026-12-11, pass 2 (`changes_requested`, 1 blocker, 7 major, 10 minor/nit) — every finding verified against the code before the fix; all accepted, none refuted. Lenses were not launched for the same depth-1 reason as pass 1; the findings below are the reviewer's, the fixes and their tests are this run's.
  - **F-1 blocker** → patch: `onPairProof` now verifies the tag first and only then compares `sessionId`; a forged tag with `sessionId=0` answers `ack(5)` and leaves the record untouched (`an unauthenticated frame cannot erase the pair before the tag is checked`).
  - **F-2 major** (replay rule) → patch: `sessionId == stored` is an idempotent re-`ack(0)` with the record untouched; only `<` is a replay and invalidates (`a proof with the stored session id is an idempotent re-ack`, `an older session id is a replay and invalidates the pair`).
  - **F-3 major** → patch: `PendingProof` remembers the sent `seq`; `onAck` ignores an `ack` whose `ackedSeq` is not that frame (`an ack for another frame does not confirm the proof`, `an ack for the previous attempt does not confirm the retry`).
  - **F-4 major** → patch: identity is checked on both ends — `hello.deviceId` **and** the peer BLE address stored in the record; a foreign peer gets no tag (companion `ForeignPeer`) and `ack(7 peer-identity-mismatch)` from the primary, the record stays (`a hello from a foreign device id is refused and the pair is kept`, `a link from a foreign ble address is refused…`, companion mirrors).
  - **F-5 major** → patch: `LinkSlot` owns the link; `Lost`/`Closed`/refusal release the slot so the next rider action creates a new transport (`LinkSlotTest` in both apps).
  - **F-6 major** → patch: `BondRequired` is now assigned through `onBondRequired` when no record exists; `Required` with a record maps to `PairAgainNeeded` (the state itself is handled, not only the transition), and `submitPin` returns `false` unless the link is `Live` and the frame entered the channel (`bond required is an explicit state`).
  - **F-7 major** → patch: the gate is bound to the confirmed peer (`sessionConfirmed && peerTrusted`, where trust = matching `deviceId` + address); the GATT server refuses a second central while one is connected.
  - **F-8 minor** → patch: `icon` gated; gate test builds a real `IconPayload`.
  - **F-9 minor** → patch: the parity task checks every `src/main` `.kt` under `pairing/`, `link/`, `platform/` against pairs + explicit role lists; proven by a stray-file mutation.
  - **F-12 minor** → patch: `AndroidPairingStore` takes `PlatformCapabilities` and no longer reads `SDK_INT`; the two `ObsoleteSdkInt` warnings are gone.
  - **F-13 minor** → patch: `BondRequired` assigned (see F-6).
  - **F-14 minor** → patch: `FixedNonceSource`, `pairRequestWithRawProof`, `openWindowWithPeer`, `saveCount`, `clearCount` removed.
  - **F-15 minor** → patch: `protocol/SCHEMA-v1.md` now lists the PBKDF2 parameters (function, 210 000, salt = both ids, 32 bytes), both transcripts and the tag/`sessionId` check order.
  - **F-16 minor** → patch: one outbound `Channel` and one sender coroutine per graph; `hello`, `pair_request` and `pair_proof` cannot overtake each other.
  - **F-17 minor** → patch: `nextSessionId()` returns `null` at the u32 ceiling (refusal with `session_exhausted` instead of wrapping to 0); `PIN_MIN`/`PIN_MAX` used; the window minutes come from `PairingLimits`, not from the string.
  - **F-18 minor** → patch: `EcdhP256.publicKeyFromPrivate` renamed to `publicKeyFromPrivateForTests` with an explicit "never for real keys" warning (variable-time scalar multiplication stays out of the production call path).
  - **F-19 minor** → patch: the guard matches the exact package path `com/velocompanion/<app>/platform/` and documents that only `src/main` is scanned; proven by a decoy `feature/platform/` mutation.
  - **F-20 minor** → patch: the pre-`hello` refusal is audited with `reason=peer_unknown`, the keystore refusal keeps `reason=storage_unavailable`, and the foreign peer records `peer_mismatch`; all three are asserted.
  - **F-10/F-11** → patch: the checklist now lives in this plan (11 rows), unobservable rows were removed with explicit obligations to s08/s09, and the environment statement says "no BLE stand, only `emulator-5554`".
  - **ADR-006 alignment:** the architect's parallel update adds `ack(7)` and the address rule; `AckStatus.PEER_IDENTITY_MISMATCH`, `PairingRecord.peerAddress` and the SCHEMA line were added so code and contract agree.

- 2026-12-11, pass 3 (4 functional, several nits) — the pass-2 blocker and all majors were confirmed closed by the reviewer's clean run (209 tests); the remaining items are fixed here.
  - **N-1 major** → patch: `companion` now connects by the address stored in the pair. `PeerSelector` (client-side, JVM-testable) feeds `ScanFilter.setDeviceAddress` and re-checks every result; a foreign result keeps the scan running instead of stopping it. No record → the previous "first found" behaviour. Test: `PeerSelectorTest` (stored address accepted case-insensitively, foreign refused, no record accepts anything).
  - **N-2 major** → patch (plan): D5 rewritten — after the third strike the companion stops attempts until the **link is recreated** («Найти основной телефон»), and the expected result is «Пара подтверждена, сессия N»; the non-existent «Подключиться» button was removed. D11 removed: the idempotent `sessionId ==` path needs a lost `ack(ok)` inside a sub-second window, so it stays a JVM proof (`a proof with the stored session id is an idempotent re-ack`) and the unverifiable stand step is gone.
  - **N-3 major** → patch: the automatic `createBond()` was removed from `BleCompanionTransport`; pairing is initiated by the rider or by s06 onboarding, and `Required` is only reported (`BondRequired` on screen). D7 now expects «Нужно сопряжение снова» with **no** system dialog and no crash.
  - **N-4 major** → patch (plan): D10 split into D10a (clear **primary** → companion shows the foreign-peer line, no tag) and D10b (clear **companion** → primary shows the foreign-peer line, companion shows PIN entry). Both are observable on their own screens.
  - **N-5 minor** → patch: `CompanionPairingGraph.submitPin` checks the link and the `Live` state **before** calling the client, so `false` always means "nothing started" and the screen never shows progress without a link.
  - **N-8 minor** → patch: the duplicated comment was removed from `AppCopyParity.PAIRS`.
  - **N-9 minor** → patch (plan): D2 scans by the service UUID `5f0c1e01-…` (the advertisement carries the adapter name, not the app label); D1 observes the screen line instead of a `dumpsys` absence; Environment no longer names a serial and says «физических телефонов нет; эмулятор может быть подключён, но BLE-радио у него нет».
  - **N-10 minor** → accepted by the owner and left as is (`publicKeyFromPrivateForTests` keeps its KDoc warning).
  - **N-6** (story-file wording) is Sofia's; this build did not touch `story-e01-s04-pairing.md`.

- 2026-12-11, pass 4 (`accept_with_nits`, 4 nits) — three are mine and closed here; the fourth (the REQ-41/42 row in the story file) is Sofia's and untouched.
  - **R-2 functional** → patch: `CompanionPairingGraph.rescan()` now releases a link that is still `LinkState.Connecting` (hung scan) via `LinkSlot.releaseIfStale`, stops it, and opens a new one; that retry scans **without** the address filter, so an unreachable stored address ends in an explicit state instead of an endless «Ищу основной телефон…». A `Live` link is never released. Test: `a hanging scan is released by the next search but a live link is kept` (LinkSlotTest, both apps).
  - **R-1** → patch (plan): D5 no longer claims a tap alone recreates the link; it says to break the link first (`force-stop` primary or switch its Bluetooth off), wait for «Связи нет», then tap «Найти основной телефон».
  - **R-3** → patch (plan): D1's post-bond expectation is now observable — the encryption warning disappears and the companion shows PIN entry (or «Пара подтверждена» when a pair already existed); the claim «the link carries frames» was removed because this story has no frame producer.
  - **R-4** → not mine: `story-e01-s04-pairing.md` is Sofia's file and was not touched.
  - Also added checklist row **D11** for the R-2 recovery path (two taps: hung pinned scan → unpinned retry → explicit state), and `unpinnedScan` resets once a link goes `Live`.
## Design Notes

**Where the salt comes from.** `pair_request` and `pair_reply` are frozen at 79/78 bytes, so the 16-byte per-pair salt cannot be transmitted. AD-6 already names `salt = deviceIdPrimary ‖ deviceIdCompanion`; that same 16-byte value is the PBKDF2 salt (`AS-2`) and the HKDF salt, and both sides learn the two 8-byte ids from `hello` (`0x04`) — which is why a `hello` exchange precedes `pair_request`. There is no extra field and no schema change.

**Role split.** `primary` owns the window and answers: `pair_reply(status=1)` on a bad proof, `status=2` when the window is closed/expired, `status=0` plus reply confirm on success; later sessions it verifies `pair_proof` and answers `ack(0/5/6)`. `companion` owns the PIN entry, sends `pair_request`, verifies the reply confirm, and on a live link sends exactly one `pair_proof` with `sessionId = stored + 1` and a fresh nonce, retrying once after 500 ms with a new nonce, then giving up.

**Gate.** `ProofGatedSender` consults `PairingCoordinator.allowsOutbound`: control frames pass, `telemetry`/`position`/`notification`/`icon`/`media_metadata` pass only for a confirmed session whose `hello` came from the peer recorded in the pair (address + `deviceId`). The seam itself is untouched — a blocked frame never reaches `FrameTransport`.

**Audit seam.** `PairingAudit` receives `PairAuditEvent(status, failures, sessionId, role)`; `describe()` renders only those fields, so the journal of s09 can use it without ever touching the PIN or keys. The default is a no-op.

## Verification

**Environment:** **физических телефонов нет**; эмулятор может быть подключён, но BLE-радио у него нет, поэтому OS-bond, эфир и второй телефон здесь не проверяются. Everything below is split: JVM gates run here, and the stand checklist is for the human with two physical phones (`adb devices` must show both serials before starting).

**Commands (this machine):**
- `.\gradlew.bat check` — expected `BUILD SUCCESSFUL`; `checkProtocolPurity`, `checkPlatformGuard` (exact `platform/` package) and `checkAppCopyParity` (pairs **and** covered prefixes) green.
- `.\gradlew.bat test` — expected `BUILD SUCCESSFUL`; counts from `*/build/test-results/**/*.xml` are reported per module.
- `.\gradlew.bat assembleDebug` — expected two debug APKs.
- `.\gradlew.bat lint` — expected `BUILD SUCCESSFUL`, no `NewApi` errors.

**Stand checklist (two phones, G3).** Substitute `<primary>` / `<companion>` with the serials from `adb devices`; `<req>` refers to story requirement ids. Every row is observable on screen or in `dumpsys` — no sniffers, no telemetry, no journal (journal is s09).

| id | requirement | pre-warning | command | expected observation | cleanup |
|---|---|---|---|---|---|
| D1 | E01-REQ-41, INV-12 | OS bond is the gate; the app never initiates pairing itself | start both apps (`am start -n com.velocompanion.primary/.ui.PrimaryActivity`, same for companion); do **not** open the system Bluetooth UI yet; `adb -s <companion> exec-out screencap -p > pre-bond.png`; then bond the phones through the OS settings and screencap again | `pre-bond.png` shows «Система отклонила запись до шифрования — нужно спаривание» (the app's own subscribe attempt was refused by the OS) and **no** system pairing dialog opened by the app; after the OS bond the screen leaves the encryption warning — the companion shows the PIN entry, and if a pair already existed, «Пара подтверждена» | bond the phones through OS settings |
| D2 | E01-REQ-42 | needs an independent GATT reader (nRF Connect), not the app | in nRF Connect scan by **service UUID** `5f0c1e01-9d7a-4f2e-8b41-2c5a1d3e7a10` (the advertisement carries the phone's Bluetooth name, so searching by «velocompanion-primary» finds nothing), connect **without** bonding: read `5f0c1e03-…`, then try to write `00` to `5f0c1e02-…` | discovery read returns exactly ASCII `velocompanion/1.0`; the frame-characteristic write fails with `GATT_INSUFFICIENT_ENCRYPTION` (8) | disconnect nRF Connect |
| D3 | E01-REQ-43, E01-REQ-44 | full five minutes is really waited, no clock shortcuts | on primary tap «Открыть окно сопряжения»; `adb -s <primary> exec-out screencap -p > pin.png`; enter the PIN on the companion at ~4:50; then again after 5:05 | `pin.png` shows six digits (leading zeros kept); the 4:50 entry pairs; the 5:05 entry is refused and the primary shows «Окно истекло» | tap «Открыть окно» again |
| D4 | E01-REQ-47 | wrong PIN must not erase anything | with the window open enter `000000` on the companion; `adb -s <companion> exec-out screencap -p > wrong-pin.png` | companion shows «PIN не подошёл, осталось попыток: 2»; primary stays in the window; no pair is stored (`D8` still shows no record) | — |
| D5 | E01-REQ-48 | after the third strike the companion stops attempts **until the link is recreated** — that is by design, not a bug; the transport is still `Live`, so a mere tap does nothing while the link is alive | enter a wrong PIN three times; observe «Пара не подтверждена»; then break the link — `adb -s <primary> shell am force-stop com.velocompanion.primary` or switch Bluetooth off on the primary — and wait for «Связи нет» on the companion; tap «Найти основной телефон» on the companion (the slot is now free, so it opens a new link); on primary tap «Открыть окно сопряжения»; enter the correct PIN | after the third strike companion shows «Пара не подтверждена» and further PIN entry is refused; after the link actually dropped, a new search creates a new link, and with the window reopened the correct PIN pairs — «Пара подтверждена, сессия N» | — |
| D6 | E01-REQ-49, E01-REQ-99, E01-REQ-100 | no sniffer: the proof is observed by its effect, not on the wire | `adb -s <primary> shell am force-stop com.velocompanion.primary; adb -s <companion> shell am force-stop com.velocompanion.companion`; start both apps; `adb -s <companion> exec-out screencap -p > restart.png` | no PIN screen: companion goes straight to «Пара подтверждена, сессия N+1» where N is the previous session; exactly one such confirmation per link (no double `ack` loop); `dumpsys bluetooth_manager` shows one encrypted link | — |
| D7 | E01-REQ-50 | the app no longer calls `createBond()`, so the OS dialog must **not** appear | after a successful pair: Settings → Connected devices → previously connected → Forget (either phone); restart both apps; `adb -s <companion> exec-out screencap -p > bond-lost.png` | companion shows «Нужно сопряжение снова: система потеряла спаривание»; the link is not encrypted; **no** system pairing dialog is raised by the app; no crash and no blocking dialog | re-pair through OS settings, then D1 |
| D8 | E01-REQ-46, E01-REQ-51 | debug build only (`run-as`) | `adb -s <primary> shell run-as com.velocompanion.primary cat shared_prefs/velocompanion.pairing.xml`; same on companion | file holds `device_id_*`, `peer_address`, `session_id`, `paired_at`, `schema_version`, and `pairing_key_blob` (base64 of 48 bytes) + `pairing_key_iv`; no 32-byte plaintext key, no PIN, no proof, no tag | `run-as … pm clear` to reset for the next run |
| D9 | E01-REQ-45 (check `Extra check` in the story) | proves no wall-clock dependency | set companion clock +3 h, restart both apps, repeat D6 | identical result to D6 — the window and the 500 ms timeout use the monotonic clock only | reset the clock |
| D10a | ADR-006 identity rule (primary side changed) | `pm clear` on the **primary** changes *its* `deviceId`, while the companion keeps a valid record | after a successful pair: `adb -s <primary> shell pm clear com.velocompanion.primary`; start both apps; `adb -s <companion> exec-out screencap -p > foreign-primary.png` | companion (record present) shows «Отвечает другой основной телефон: доказательство не отправлено, текущая пара сохранена» and sends no tag; its record is untouched | restore by clearing the companion too, then re-pair |
| D10b | ADR-006 identity rule (companion side changed) | `pm clear` on the **companion** wipes *its* record, so it is no longer “foreign” — it simply has no pair | after a successful pair: `adb -s <companion> shell pm clear com.velocompanion.companion`; start both apps; `adb -s <primary> exec-out screencap -p > foreign-companion.png`; `adb -s <companion> exec-out screencap -p > pin-entry.png` | primary (record present, new `deviceId` in `hello`) shows «Подключился другой телефон: доказательство пары от него не принимается, текущая пара сохранена» and sends no frames; companion without a record shows the PIN entry screen («Введите PIN с экрана основного телефона»); the old primary record still has the same `session_id` | restore by clearing the primary too, then re-pair |
| D11 | R-2 recovery, INV-5 | needs a saved pair whose address is no longer reachable (private-address rotation, or a record left by another phone) | with such a record: tap «Найти основной телефон» once and wait; it stays on «Ищу основной телефон…» because the scan is pinned to the stored address; tap it a second time; `adb -s <companion> exec-out screencap -p > rescanned.png` | the second tap releases the hung `Connecting` link and scans without the address filter; the screen leaves «Ищу основной телефон…» and lands in an explicit state — «Отвечает другой основной телефон…» for a wrong peer or the PIN entry for the recorded one; the button is never dead, no app restart needed | — |

**Deliberately not on the stand list, with obligations moved:**
- The stream itself (`telemetry`/`position` appearing after proof, silence before it) is **s08's** obligation: this story has no producer, so the gate is proven on JVM (`ProofGatedSenderTest`) and the stand row belongs to s08.
- Journal lines `pair_result` / `pair_proof_result` are **s09's** obligation: this story exposes `PairingAudit` with metadata-only events and a no-op default.
- The forged-tag and replay cases are **JVM-proven** (`PairingCoordinatorTest`): without a custom GATT client a hand-built 28-byte `pair_proof` cannot be injected from the UI, and adding a debug injector would ship an attack surface. The device checklist therefore checks identity (`D10a`/`D10b`), which *is* observable.
- The idempotent `sessionId ==` case needs a lost `ack(ok)`, which means killing `primary` inside a sub-second window — not reproducible by hand without a sniffer or a debug hook. It is proven on JVM (`a proof with the stored session id is an idempotent re-ack`) and the stand row was removed rather than written as an unverifiable step.
- «Ничего, кроме `hello`, не прошло до тега» is **not observable without a sniffer** and was removed; its effect is checked as "no confirmation and no frames before `ack(0)`" (D3/D4/D5/D6).
