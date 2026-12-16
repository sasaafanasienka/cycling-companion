---
title: 'Protocol schema v2: ten types without the pairing frames'
type: feature
ticket: '10'
created: '2026-12-16'
status: built
baseline_revision: '4ae24990172adb6e67ab88752aa58291fcd8e76c'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-16, E01-REQ-17, R37, R38; INV-2, INV-20, E01-INV-3

**Problem:** `:protocol` already carries schema v2 from the system-bond pairing work merged at 108f92d — ten types, 17 golden vectors, the three pairing frames and the crypto layer gone — but this ticket's acceptance cut was never planned or verified, and two companion references still name the retired v1 schema (`v1.0` in `NotificationResidentReader`, old vector `V23` in its test). Nothing mechanically guards E01-INV-3 against crypto returning to `:protocol`, and the retired bytes are only checked through the list the test itself supplies.

**Approach:** Keep the working v2 contract unchanged: `SCHEMA-v2.md` stays canonical with ten types and byte `0x20`, the 17 golden vectors stay pinned, and pairing frames plus crypto stay absent. Close the residual gaps — pin `0x30`–`0x32` as retired in the registry test, extend `checkProtocolPurity` to reject crypto imports/tokens, and correct the two stale v1 references in `:companion` without changing notification behaviour. Prove G2/G1 on the JVM and both apps.

## Boundaries & Constraints

**Always:** INV-2 — every frame carries `version` in byte 0 as major/minor nibbles; `0x2x` is accepted, anything else is dropped as `UnsupportedVersion`/`bad_version` before business logic. INV-20 — one pairing ceremony only, the Android system bond; no app PIN, window, attempt counter or pairing frames. E01-INV-3 — no per-frame cipher, no application-level frame encryption, no HKDF/PBKDF2/HMAC/ECDH or key-confirmation code in `:protocol`. Must not change: the four-byte header `version, type, seq, flags`, little-endian fields, fixed sizes (`telemetry`/`position` 20, small ≤20, bulk ≤180, `hello` 19, `ack` 7 with statuses 0..5), fragmentation `attPayload − 6`, and the three queue classes with ten-type membership. `:protocol` imports no `android.*`/`androidx.*`, logger, clock, randomness or journal; `SCHEMA-v1.md` stays history and no code reads it; build only through `gradlew.bat`; versions only in the catalog.

**Never:** do not implement E01 1.7/1.9 or E02 2.6–2.8; do not rework E02 2.5 features; do not add dependencies, bump versions or weaken the purity scanner; do not add a v1 compatibility path or reuse `0x30`–`0x32`; do not edit the ticket or `_bmad-output` beyond this plan; do not commit signing/secret files; never push to `main`.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-16 | HAPPY_PATH | one fixed input per registry type | byte 0 is `0x20`; `Version(2,0)`; vectors V01–V10 | mismatch fails golden vectors |
| E01-REQ-16 | FOREIGN_INPUT | v1 frame `0x10`, first byte `0x00`, type `0x7F`, 181-byte bulk | `UnsupportedVersion` + `bad_version`, `UnknownType` + `unknown_type`, `Oversize` + `oversize`; one counter each; no business logic | no throw into callback |
| E01-REQ-17 | REGISTRY | `SCHEMA-v2.md` + `FrameType` | exactly ten types, codes and sections with matching sizes; no pairing frame; `RETIRED_CODES` is exactly `{0x30,0x31,0x32}` and unknown to the codec | registry test fails on drift |
| E01-REQ-17 | ADDITIVITY | notification `event` posted 1 vs call 5 | same length and layout; only the event byte differs; call round-trips | V11 + `NotificationEventTest` |
| R37, R38 | CEREMONY_SEARCH | `:protocol` and both app main sources | no `pair_request`/`pair_reply`/`pair_proof`, `pairingKey`, PIN, code window or attempt counter; both apps compile | grep + full build |
| INV-20 | PAIRING | app sources | no second pairing ceremony; no deleted payload or crypto references | grep + build |
| E01-INV-3 | CRYPTO_ABSENT | `:protocol` main sources | no crypto package, imports or tokens; `checkProtocolPurity` rejects injected `android.` and crypto tokens | scanner task fails on violation |
| INV-2 | VERSION_GATE | any v2 frame; foreign first byte | version byte on every frame; foreign major dropped as `UnsupportedVersion`/`bad_version` | V14/V15; header stays four bytes |
| INV-2 | FROZEN_SHAPES | `hello`, `ack`, telemetry/position, bulk | 19, 7 (statuses 0..5), 20/20, ≤180 bytes; fragmentation `attPayload − 6` | existing contract tests stay green |

</frozen-after-approval>

## Code Map

- `protocol/SCHEMA-v2.md` — canonical v2 registry already present at baseline: ten rows, `0x20`, retired `0x30..0x32`. Keep; no rewrite.
- `protocol/SCHEMA-v1.md` — history only; no code reads it. Do not edit.
- `protocol/src/main/kotlin/com/velocompanion/protocol/` — `Version.kt` (`CURRENT_MAJOR = 2`, `V2_0`, `fromWireByte`), `FrameType.kt` (ten entries, `RETIRED_CODES = {0x30, 0x31, 0x32}`), `FrameCodec.kt` (version check first, `DecodeResult` values and counters), `payload/*.kt` (ten payloads only; no `PairPayload`/`PairProofPayload`, no `crypto/`). Already v2; do not edit unless a test exposes drift.
- `protocol/src/test/kotlin/com/velocompanion/protocol/` — `GoldenVectors.kt` (V01–V17), `GoldenVectorTest.kt`, `CodecContractTest.kt`, `FragmentationTest.kt`, `Utf8Test.kt`, `SchemaRegistryTest.kt`, `NotificationEventTest.kt`. Add only the explicit retired-bytes assertion in `SchemaRegistryTest`.
- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt` — `FORBIDDEN` regex table; wired to `check` by `VeloKotlinJvmPlugin.kt`. Extend with crypto rules for E01-INV-3; keep existing android/I/O/clock/random/log/serialization/coroutines rules intact.
- `companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt` — line 67 comment says registry `v1.0`. Comment-only correction to `v2.0`.
- `companion/src/test/kotlin/com/velocompanion/companion/notifications/NotificationResidentReaderTest.kt` — `HEADER_AND_BODY` hardcodes a v2 frame with `seq 17` and the comment claims old vector `V23`; align to v2 V06/V11 (`seq 06`) and correct the comment. Behavior untouched.
- `primary`/`companion/src/main/kotlin/.../ble/FrameQueue.kt` and their tests — already ten-type v2 membership (5 CONTROL + 3 EVENT + 2 STREAM); check only, no edit.
- `gradle/libs.versions.toml` — no new dependency.

## Tasks & Acceptance

**Execution:**
- [x] `protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt` — assert `FrameType.RETIRED_CODES == setOf(0x30, 0x31, 0x32)` and that those bytes appear in neither the schema rows nor `FrameType.fromCode` — pin the done-when that retired bytes stay retired.
- [x] `build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt` — add forbidden pairing-crypto patterns (`com.velocompanion.protocol.crypto`, `javax.crypto.KeyAgreement`/`Mac`/`SecretKeyFactory`/`Cipher`/`PBEKeySpec`/`SecretKeySpec`, and HKDF/PBKDF2/HMAC/ECDH/key-confirmation/pairing-key tokens) — make E01-INV-3 mechanical without weakening existing rules or contradicting ADR-003's allowance of generic `java.security`/`javax.crypto` primitives.
- [x] `companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt` — correct the stale "реестра v1.0" comment to v2.0 — remove the v1 reference while leaving behavior byte-identical.
- [x] `companion/src/test/kotlin/com/velocompanion/companion/notifications/NotificationResidentReaderTest.kt` — align the hardcoded frame `seq` with V06/V11 and replace the `V23` comment with V06/V11 — remove the last stale golden-vector reference.
- [x] Run all verification commands plus the scanner injection check and a clean-checkout build; record results in `Verification` and implementation facts in `Implementation Notes` — G2/G1 proof without a device.

**Acceptance Criteria:**
- E01-REQ-16: WHEN any of the ten types is encoded from its fixed input, byte 0 shall be `0x20` and decoding shall report `Version(2,0)`.
- E01-REQ-17: `protocol/SCHEMA-v2.md` and `FrameType` shall expose exactly ten types with matching codes and sizes, no pairing frame, and `0x30`–`0x32` retired.
- R37: The only pairing ceremony shall be the Android system bond; no pairing frames or app-level crypto shall exist in `:protocol` or either app.
- R38: No in-app pairing code, code window or attempt counter shall exist; a search of `:protocol` and both apps shall find none of the retired ceremony names in code.
- INV-2: WHEN a frame arrives with a first byte outside `0x2x`, an unregistered type or an oversized length, the receiver shall drop it as `UnsupportedVersion`, `UnknownType` or `Oversize` with the matching counter, never throw, and never reach business logic.
- INV-20: The system shall expose exactly one pairing ceremony (the system bond); no `pairingKey` or proof path shall exist.
- E01-INV-3: `:protocol` shall contain no HKDF/PBKDF2/HMAC/ECDH/key-confirmation implementation or crypto imports, and `checkProtocolPurity` shall fail if such a token or an `android.` import is reintroduced.
- G2/G1: WHEN `:protocol:test`, `check`, `test`, `lint`, `assembleDebug` and `assembleRelease` run through `gradlew.bat`, all shall be green, the 17 v2 vectors shall pass, and both apps shall compile.

## Implementation Notes

- 2026-12-16 — Baseline is `4ae24990172adb6e67ab88752aa58291fcd8e76c`. Inspection confirmed the v2 runtime contract was already delivered in ancestor commit `108f92d` (`feat(E01): system-bond pairing on protocol v2`): `SCHEMA-v2.md`, ten `FrameType` entries, `CURRENT_MAJOR = 2`, 17 golden vectors, and the deletion of pairing frames and crypto. Runtime bytes, header, sizes, fragmentation and queue classes were left untouched.
- 2026-12-16 — Residual changes: `SchemaRegistryTest` now pins `RETIRED_CODES` literally to `0x30..0x32` and proves those bytes are absent from enum, rows and decoder; `ProtocolPurityTask` now rejects pairing-crypto packages/classes/tokens (`com.velocompanion.protocol.crypto`, `javax.crypto.KeyAgreement/Mac/SecretKeyFactory/Cipher`, `PBEKeySpec/SecretKeySpec`, HKDF/PBKDF2/HMAC/ECDH/key-confirmation/pairing-key) while keeping ADR-003 generic primitives allowed; companion `NotificationResidentReader` comment corrected v1.0→v2.0; its test frame now uses `seq 06` so it is literally V06/V11 modulo event and cites those v2 vectors instead of removed V23.
- 2026-12-16 — Matrix audit: E01-REQ-16 rows map to `GoldenVectorTest` V01–V10, `CodecContractTest` first-byte/version tests, V13–V16 and the v1/unknown/oversize tests; E01-REQ-17 rows to `SchemaRegistryTest` (5 tests) and `NotificationEventTest`/V11; INV-2 rows to `CodecContractTest` lengths + `FragmentationTest` + `Utf8Test`; R37/R38, INV-20 and E01-INV-3 rows to the recorded greps, `checkProtocolPurity` and full app builds. All listed tests ran and passed.
- 2026-12-16 — Observed verification: `:protocol:test --rerun-tasks` = BUILD SUCCESSFUL, 73 tests (17 in `GoldenVectorTest`, 5 in `SchemaRegistryTest`); `:protocol:checkProtocolPurity` = BUILD SUCCESSFUL and failed as expected on injected `android.util.Log` and crypto probes (PurityProbe removed after each); `check` = BUILD SUCCESSFUL (78 tasks); `test` = BUILD SUCCESSFUL; `lint` = BUILD SUCCESSFUL; `assembleDebug` and `assembleRelease` = BUILD SUCCESSFUL. After the `Pbkdf2` guard patch, `.\gradlew.bat check test lint assembleDebug assembleRelease` = BUILD SUCCESSFUL (204 tasks; `:protocol:checkProtocolPurity`, app lint, tests, debug and release assemblies in the graph).
- 2026-12-16 — Clean checkout (high-risk extra check): a detached `git worktree` at baseline `4ae2499` with the same four source-file diffs applied, `local.properties` copied only for the build and the worktree removed afterwards, ran `.\gradlew.bat assembleDebug assembleRelease test` = BUILD SUCCESSFUL in 19s; both debug and both unsigned release APKs were produced, and `:protocol:test`, `:primary:test`, `:companion:test` ran (some from build cache). No stale removed payload classes kept the build alive.
- 2026-12-16 — Independent quick lens was not launched: subagents are unavailable at this delegation depth; a standalone prompt with plan, context, instructions and diff inlined was written beside this plan as `story-e01-s10-protocol-v2-plan.quick.md` for a fresh session. Self-review is recorded in `Review Triage Log`; `lenses_ran: []`.

## Review Triage Log

- 2026-12-16 — self-review (quick lens prompt applied by inspection, no subagent):
  - `low` → patch: the first crypto guard matched `PBKDF2`/`HKDF` but missed camel-case `Pbkdf2`; added it to the forbidden token regex. Evidence: the removed `PinKdf` used PBKDF2 and Kotlin naming can reasonably be `Pbkdf2`; without the token a ported implementation could evade the registry-name guard (generic `javax.crypto` imports remain caught). Re-ran the purity task green and the crypto probe still fails.
  - `false` — grep hits for `pair_request`/`pair_reply`/`pair_proof` in `FrameType` and `pairingKey`/`PIN`/`window` remarks in `PairingContract` are comments that describe the deleted ceremony; the scanner strips comments, no live code path references them, and `SCHEMA-v1.md` is explicitly kept as history. No ceremony code exists in `:protocol` or either app.
  - `false` — forbidding specific `javax.crypto` classes could conflict with ADR-003's generic allowance; the guard targets only the deleted pairing primitives (`KeyAgreement`, `Mac`, `SecretKeyFactory`, `Cipher`, PBE/SecretKey specs, crypto package/tokens) and leaves generic `java.security`/`javax.crypto` permission otherwise intact, so E01-INV-3 is enforced without rewriting ADR-003.
  - `defer` — independent quick-lens subagent: unavailable at this delegation depth; standalone prompt saved beside the plan for a fresh session. No code defect; the orchestration can run it against the branch commit.

## Design Notes

- Baseline already contains the v2 runtime contract in commit 108f92d (`feat(E01): system-bond pairing on protocol v2`), an ancestor of the ticket baseline; the implementation therefore does not recreate it. The plan verifies it and hardens the two residual gaps, keeping the runtime bytes and app behavior unchanged.
- The purity scanner strips comments and strings before matching, so crypto tokens are searched only where they would be real code. Use word-bounded regexes and keep the existing `android.` rule untouched; an injected `import android.util.Log` must still fail `checkProtocolPurity`.
- The companion test frame has the same version/type/layout as the v2 golden vectors; changing only its `seq` from `17` to `06` makes it literally V06 (`event = posted`) and V11 (`event = call`) modulo the placeholder event byte, so the comment can state the true vector IDs.
- Registry retired-byte assertion uses the literal set `0x30..0x32` instead of iterating `FrameType.RETIRED_CODES`, so shrinking the production set can no longer hide a reused byte.

## Verification

**Commands:**
- `.\gradlew.bat :protocol:test --rerun-tasks` — expected: `BUILD SUCCESSFUL`, 17 v2 vectors executed (including V11, V12, V14–V17), registry and fragmentation tests green.
- `.\gradlew.bat :protocol:checkProtocolPurity` — expected: `BUILD SUCCESSFUL`; with a temporary injected `android.` import or crypto token, expected failure naming the violation, then revert.
- `.\gradlew.bat check` — expected: `BUILD SUCCESSFUL` with `:protocol:checkProtocolPurity`, `:protocol:test` and both app checks in the graph.
- `.\gradlew.bat test` — expected: `BUILD SUCCESSFUL` across `:protocol`, `:primary`, `:companion`.
- `.\gradlew.bat lint` — expected: `BUILD SUCCESSFUL`.
- `.\gradlew.bat assembleDebug` and `.\gradlew.bat assembleRelease` — expected: `BUILD SUCCESSFUL`, two APKs each.
- Greps: `Select-String -Path protocol\src,primary\src,companion\src -Include *.kt` for `pair_request|pair_reply|pair_proof|pairingKey|PairPayload|PairProofPayload|Hkdf|PinKdf|KeyConfirmation|EcdhP256`; expected only explicit "no pairingKey" doc comments/history, no ceremony code. `git grep -nE '^import (android|androidx)\.' -- protocol/src/main` expected empty.
- Clean checkout: a fresh `git worktree` of the branch commit (with untracked `local.properties` copied only for the build, then removed) runs `gradlew.bat assembleDebug assembleRelease test` — expected green with no stale removed payload classes. Record the exact path/result.
