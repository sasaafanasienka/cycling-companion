# Quick review lens — e01-s10-protocol-v2

Standalone prompt for a fresh session (different LLM if possible). The independent
quick lens could not run in the build session because subagents were unavailable at
that delegation depth; this file preserves it for review before the orchestrator
commits.

---

Read the plan below — the plan holding the acceptance criteria and intent — and the files its frontmatter `context:` lists (all inlined below), then the repository agent instructions `AGENTS.md` (inlined below). Then read the unified diff of the change under review (inlined below).

=== PLAN: _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s10-protocol-v2-plan.md ===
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

=== END PLAN ===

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

=== END FILE ===

=== FILE: _bmad-output/prd-velocompanion/prd-velocompanion.md ===
---
title: "Velocompanion — PRD инициативы"
template: prd
label: "Initiative PRD"
version: 1.5.0
status: final
created: 2026-12-09
updated: 2026-12-11
sources:
  - docs/product-concept.md
  - AGENTS.md
  - _bmad/config.toml
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/
  - _bmad-output/initiative-velocompanion/ux-brief-companion-screen.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
---

# Velocompanion — PRD инициативы

## Table of Contents

- [Problem and users](#problem-and-users)
- [OKRs](#okrs)
- [Scope and non-goals](#scope-and-non-goals)
- [Invariants](#invariants)
- [Shared nouns and seams](#shared-nouns-and-seams)
- [Journeys](#journeys)
- [Initiatives](#initiatives)
- [Requirements](#requirements)
- [Capabilities Matrix](#capabilities-matrix)
- [Epic map](#epic-map)
- [Deferred decisions and risks](#deferred-decisions-and-risks)
- [Assumptions](#assumptions)

## Problem and users

Читают: Sofia (product owner) — режет эпики E01..E06 и цитирует OKR, INV, INIT и CAP; затем архитектор и разработчик первого эпика. Входы: [концепция продукта](../../docs/product-concept.md), [AGENTS.md](../../AGENTS.md), [config.toml](../../_bmad/config.toml). Проза здесь по-русски, идентификаторы и требования EARS — по-английски, чтобы их можно было цитировать без перевода.

**Проблема.** Велосипедисту нужен экран с показателями поездки на руле, и он не хочет вешать дорогой телефон на вибрации, пыль и дождь. Специализированный велокомпьютер стоит дорого и умеет меньше телефона. Старый телефон в роли самостоятельного велокомпьютера быстро разряжается, греется и требует отдельной настройки. Уведомления либо не видны в дороге, либо перекрывают данные всплывающим окном. Музыкой приходится управлять из кармана, что на ходу небезопасно.

**Что это.** Два Android-приложения в одной Gradle-сборке: `:primary` в кармане считает, слушает уведомления, держит медиасессии и раздаёт кадры по BLE; `:companion` на руле показывает крупные показатели, карту и отдельную зону уведомлений, а также работает пультом плеера. Единственная связь — BLE, общий контракт — модуль `:protocol`. Звук между телефонами не ходит никогда.

**Кто страдает сильнее всех.** Райдер — велосипедист за рулём: владелец запасного Android-телефона и основного Android-телефона, который ездит регулярно — коммьютер, турист, владелец датчиков. Он теряет не деньги на велокомпьютер, а саму поездку: остановку ради уведомления, взгляд в карман ради трека, лишний риск на мокрой дороге. Чем дороже основной телефон и чем хуже погода, тем больнее.

**Кому не служит.** Владельцам Garmin и Wahoo с готовым экраном; владельцам одного телефона; тем, кто хочет самостоятельный велокомпьютер без второго устройства; iOS в этой итерации. Продукт не заменяет велокомпьютер, а заменяет второй экран.

## OKRs

Проверяется до сборки: что должно быть доказано, когда инициатива выйдет. Телеметрии нет (INV-7), поэтому каждое число снимается локально: журналы сессии на обоих устройствах выгружает тестировщик и сводит их по `sessionId`, замеры батареи и задержек идут на стенде из двух устройств (решение A-8).

### Objective 1 — Поездка не прерывается

Сессия между двумя телефонами живёт всю поездку, и данные на руле не отстают от реальности.

| OKR | Measure | Baseline | Passable | Good | Excellent | How measured | Epics |
|---|---|---|---|---|---|---|---|
| OKR-1 | Доля поездок без ручного переподключения, % | нет продукта | 80% | 92% | 98% | журнал сессии: события reconnect на поездку | E01 |
| OKR-2 | p95 задержка от сэмпла позиции или датчика до отрисовки на `companion`, мс | нет продукта | 2000 | 1000 | 500 | журнал сессии: метки сэмпла и отрисовки на одном такте | E01, E02, E03 |

### Objective 2 — Экран на руле доживает до конца поездки

Старый телефон не умирает на середине и его видно на солнце.

| OKR | Measure | Baseline | Passable | Good | Excellent | How measured | Epics |
|---|---|---|---|---|---|---|---|
| OKR-3 | Время работы `companion` с включённым экраном на эталонном устройстве, ч | нет продукта | 4 | 6 | 8 | стенд: полный разряд от 100% в раскладке поездки с включённым тетерингом | E02, E03, E06 |
| OKR-4 | Время от запуска сессии до первого кадра на `companion`, с | нет продукта | 8 | 4 | 2 | 20 холодных стартов в журнале сессии | E01, E02 |

### Objective 3 — Пульт и уведомления не отвлекают

Райдер узнаёт о важном и управляет музыкой, не доставая основной телефон.

| OKR | Measure | Baseline | Passable | Good | Excellent | How measured | Epics |
|---|---|---|---|---|---|---|---|
| OKR-5 | p95 задержка от нажатия кнопки до применения команды на `primary`, мс | нет продукта | 500 | 300 | 150 | журнал сессии: метка нажатия и метка применения | E05 |
| OKR-6 | p95 задержка от появления уведомления на `primary` до показа в центральной сцене, с | нет продукта | 3 | 2 | 1 | журнал сессии: две метки времени | E04 |
| OKR-7 | Доля поездок пилота хотя бы с одной командой с руля | 0 | 30% | 50% | 70% | 4 недели пилота, 5–8 райдеров, журналы сессий (решение A-10) | E04, E05 |

**Контрметрики.**

| Keeps honest | Counter-metric | Floor |
|---|---|---|
| OKR-1 | Подключение, при котором значения заморожены: доля кадров старше 3 с, показанных как живые | 0 |
| OKR-2 | Частота кадров: ниже 1 Гц задержка растёт молча | не ниже 1 Гц в раскладке поездки |
| OKR-3 | Читаемость на солнце: экономия яркостью | все обязательные значения проходят INV-10 |
| OKR-4 | Быстрый старт не ценой пустого экрана: сколько времени экран живёт без данных и без заглушки | не выше 1 с |
| OKR-5 | Одно нажатие: доля команд, потребовавших повторного нажатия | не выше 5% |
| OKR-6 | Перекрытие: доля поездок, где уведомление закрыло карту или показатели | 0 (INV-4) |
| OKR-7 | Пульт не съедает экран: видимая часть полосы карты, размер скорости под карточкой и ширина карточки | карта ≥ 73%, скорость ≥ 60sp, карточка ≤ 344dp |

Пространственный порог заменяет прежнюю временную долю (противоречие C-5): порог проверяется по макету и по `uiautomator`-дампу на эталонном экране 360dp, а не секундомером. Карточка — 328dp при экране 360dp и не шире 344dp на широких экранах, то есть потолок решения «не шире 360dp» не достигается ни на одном экране. Временна́я доля центра отдельно наблюдается, но ничего не запрещает: сколько времени центр занят полноразмерной карточкой уведомления. Плеер в это наблюдение не входит — он живёт в центре, пока медиасессия на `primary` активна, и сворачивается в полоску через 8 с (решение 2026-12-11, опыт — [EXPERIENCE.md](../initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md)).

Удержание, NPS и число поездок на пользователя из §15 концепции здесь не стоят: без телеметрии их не измерить внутри приложения, и до публикации остаются отзывы в сторе и опрос пилота (решение A-12).

## Scope and non-goals

**Сейчас.**

- два приложения (`:primary`, `:companion`) и общий `:protocol` в одной Gradle-сборке с wrapper'ом;
- онбординг разрешений и явные состояния отказа вместо блокировки экрана;
- сопряжение один раз системным bond'ом Android, одно нажатие «Подключиться» на каждом телефоне и автоподключение, пока оба приложения открыты;
- экран поездки — одна раскладка: полоса скорости сверху, центральная сцена в середине, полоса карты ровно 30% высоты снизу; тёмная тема и высококонтрастный режим;
- настройки райдера: тональность карты (тёмная или светлая, независимо от системной темы), высокий контраст, яркость;
- метрики в центре, когда он свободен: время поездки, дистанция, средняя скорость; заряды обоих устройств и статус GPS и связи живут в статус-строке;
- скорость с двумя ступенями: 148sp без карточки и 60sp с карточкой;
- карта с текущим положением: позиция приходит с `primary`, тайлы `companion` тянет сам; без связи резервный приёмник работает в режиме `minimal-fallback`, который предлагает кнопка (решения OQ-1, OQ-10);
- интернет на `companion` через BLE-тетеринг, который райдер включает на `primary` в системных настройках; приложение детектирует сеть, предпочитает её и объясняет, что включить (решение OQ-2, ADR-012);
- центральная сцена: уведомление, звонок или карточка плеера — ровно один элемент по приоритету, без оверлеев поверх полос;
- медиапульт: play/pause, следующий и предыдущий трек, название и исполнитель, индикатор плеера, крупные кнопки; полная карточка сворачивается в полоску через 8 с и освобождает центральную сцену;
- честный поиск устройства: прогресс с секундами, таймаут и повтор, найденное устройство показывается на `primary` (решение OQ-14);
- все функции этой итерации бесплатны, платных ограничений внутри нет (решение OQ-4).

**Позже, и что это вводит.**

| Пункт | Условие входа |
|---|---|
| Датчики BLE/ANT+: пульс, каденс, мощность | виджеты датчиков встают в центральную сцену после расширения раскладки; премиум по решению OQ-4 |
| Запись трека, экспорт GPX и Strava | второй этап по решению OQ-5; после стабильной сессии и карты |
| Офлайн-карты | второй этап, премиум по решению OQ-4; опираются на тетеринг из MVP |
| Фильтры уведомлений сверх базовых | базовая сцена E04 в проде, есть запросы |
| Громкость и обложка в медиапульте | второй этап по решению OQ-7; карточка остаётся одна |
| Голосовые подсказки навигации | после офлайн-карт и маршрутов |
| Синхронизация настроек между устройствами | после стабильной раскладки и настроек |

**Никогда в этой инициативе.**

- аудиопоток или аудиофокус на `companion` (INV-3);
- сервер, облачный релей, WebSocket и Wi-Fi IPC между устройствами: канал только BLE (INV-1);
- телеметрия, аналитика, crash reporting (INV-7);
- уведомления диалогами и тостами: уведомление живёт только в центральной сцене и заходит на карту не больше 27% полосы, то есть 64dp на эталонном экране (INV-4, INV-19);
- `companion` как самостоятельный велокомпьютер без `primary`;
- регистрация, аккаунт и вход: базовое использование без учётной записи;
- iOS в первой версии (решение OQ-3);
- список медиасессий и выбор плеера на `companion`: пульт привязан к активному медиа-уведомлению (решение OQ-8, INV-17);
- работа карты без интернета: вместо неё явное состояние «нет карты» (INV-5);
- второй экран сопряжения и счётчик попыток рядом с системным bond'ом (решение OQ-14);
- полноценный плеер с библиотекой, поиском и плейлистами на руле.

**Объём не режем.** Сроков нет (решение OQ-11): E05 остаётся в первом релизе, тетеринг входит в него как предпосылка карты (решения OQ-2 и OQ-10), порядок сборки — в Epic map.

## Invariants

Бинарные правила: каждое либо выполняется, либо нет, и каждый эпик их наследует. Качество, которое можно улучшить, живёт в OKR; где нужен порог, инвариант ссылается на ключевой результат. `primary` и `companion` — имена приложений и устройств, в требованиях они выступают подлежащим.

- **INV-1 — BLE-only link:** The system shall carry every frame between the primary and the companion over one BLE GATT connection.
- **INV-2 — Versioned frames:** WHEN either device receives a frame, the system shall discard the frame without a schema version from `:protocol`.
- **INV-3 — No audio across devices:** The system shall not transfer audio between the primary and the companion.
- **INV-4 — Notification zone only:** WHEN a notification arrives during a ride, the companion shall render it in the center stage only.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-6 — Local only:** The system shall keep ride data, notification content, and settings on the two devices.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.
- **INV-8 — Stale marked:** WHILE no telemetry frame arrived for 3 s, the companion shall mark every displayed ride value as stale.
- **INV-9 — Ride screen persists:** IF the BLE link drops, THEN the companion shall keep the ride screen visible without a blocking dialog.
- **INV-10 — Sunlight floor:** WHILE high-contrast mode is on, the companion shall render ride values at a contrast ratio of 7:1 or higher.
- **INV-11 — Android floor:** IF a device runs below API 26 (companion) or API 29 (primary), THEN onboarding shall stop with an unsupported-device message.
- **INV-12 — Encrypted link:** The system shall encrypt the BLE link between the primary and the companion before the first frame.
- **INV-13 — Primary owns ride metrics:** The companion shall take speed, distance, and session time from the primary.
- **INV-14 — Fallback position only:** WHILE the BLE link is down, the companion shall show its own position fix only in the rider-confirmed fallback mode.
- **INV-15 — Sources never merged:** The system shall not merge a companion position fix into the ride metrics from the primary.
- **INV-16 — No map data on the wire:** The system shall not carry map tiles or map requests in `:protocol` frames.
- **INV-17 — No player picker:** The companion shall not offer a list of media sessions.
- **INV-18 — One stage item:** The center stage shall show no more than one item at any time.
- **INV-19 — Map floor:** The center stage shall never cover the position puck, the map attribution, or more than 27% of the map band.
- **INV-20 — One pairing ceremony:** The system shall not run a second pairing ceremony beside the Android system bond.

INV-8 и INV-9 держат честность OKR-1: связь, которая «есть», но показывает замороженные цифры, не считается стабильной поездкой. INV-13..INV-15 фиксируют решение OQ-1: у поездки один источник правды, резервный приёмник остаётся резервом, а режим `minimal-fallback` не включается автоматически — его предлагает неблокирующая полоса с кнопкой, потому что это состояние райдера, а не сети (ADR-007). INV-16 и INV-17 закрывают две архитектурные ловушки: тайлы и выбор плеера не должны просочиться в `:protocol` и в UI. INV-4, INV-18 и INV-19 — это одно правило раскладки, разложенное на три проверяемых утверждения: уведомление живёт только в центральной сцене, в сцене никогда не два элемента, и сцена не съедает карту, точку положения и атрибуцию (решение 2026-12-11, [EXPERIENCE.md](../initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md)). INV-12 после решения 2026-12-14 опирается на системный bond Android, а не на вторую церемонию приложения; INV-20 запрещает вторую церемонию рядом с системной.

## Shared nouns and seams

| Noun | Что это | Состояния | Владелец записи |
|---|---|---|---|
| Ride session | одна поездка от старта до конца | idle → connecting → live → stale → ended | `primary` |
| Device link | BLE-соединение двух устройств | off → advertising → connected → subscribed → lost | `companion` как клиент, `primary` как сервер |
| Telemetry frame | пакет показателей из `:protocol` | produced → delivered → applied → expired | `primary` производит, `companion` читает |
| Ride metric | скорость, время, расстояние, средняя, максимум, заряд, статус | fresh → stale | `primary` считает, `companion` показывает |
| GPS source | откуда берётся позиция | from-primary → own-fallback (режим `minimal-fallback`, без связи) → unavailable | ride session, по решению OQ-1 |
| Ride layout | одна раскладка экрана: статус-строка, полоса скорости, центральная сцена, полоса карты 30% | настройки райдера: тональность карты, высокий контраст, яркость | `companion` |
| Notification zone = center stage | единый центральный слот между скоростью и картой: старое имя зоны уведомлений теперь указывает сюда | metrics / media / notification / call — ровно один жилец | `companion` |
| Notification event | уведомление приложения на `primary` | posted → updated → filtered → removed | `primary` |
| Notification filter | правило «показывать или нет» | all → calls-only → favourites | `primary`, на `companion` только чтение |
| Media session | активная медиасессия на `primary`, привязанная к активному медиа-уведомлению | active → inactive → gone | `primary` |
| Transport command | команда плееру | queued → sent → applied → rejected | `companion` отправляет, `primary` исполняет |
| Tethering | сетевой доступ `companion` через `primary` (BLE PAN) | off → negotiating → up → dropped | ОС обоих устройств, приложение только просит |
| Map tile | запрошенный `companion` фрагмент карты | requested → fetched → cached → failed | `companion`, источник — внешний тайл-сервер |
| Pairing record | связка двух устройств | unpaired → paired → revoked | оба устройства |

Сопряжение даёт зашифрованную связку (INV-12): кадры между устройствами не ходят в открытом виде, а содержимое уведомлений остаётся на двух телефонах (INV-6). Активная медиасессия — та, которой принадлежит активное медиа-уведомление на `primary`: отдельного «выбранного» плеера нет (решение OQ-8, INV-17). Тайлы карты — не кадр: они идут по сети `companion`, а не через `:protocol` (INV-16). Прежняя «зона уведомлений» — это центральная сцена: отдельного блока уведомлений на экране больше нет (решение 2026-12-11).

```mermaid
flowchart LR
  subgraph P[primary in the pocket]
    N[NotificationListenerService]
    M[MediaSessionManager]
    G[Location provider]
    S[Ride session and metrics]
    BS[BLE GATT server]
  end
  subgraph X[Protocol frame schema v2]
    F[telemetry / notification / media_command / media_metadata]
  end
  subgraph C[companion on the bars]
    BC[BLE GATT client]
    R[Ride screen layout]
    MP[Map band 30%]
    NZ[Center stage]
    MR[Media remote card]
  end
  N --> BS
  M --> BS
  G --> S
  S --> BS
  BS <--> F
  F <--> BC
  BS -.->|BLE tethering, network level| BC
  BC --> R
  BC --> MP
  BC --> NZ
  MR --> BC
```

**Швы.** Каждый шов — чужой контракт, который инициатива не переписывает.

| Seam | Что пересекает | Кто владеет другой стороной |
|---|---|---|
| `:protocol` | схема кадра, версия, типы сообщений | архитектор инициативы, потом E01 |
| Android `NotificationListenerService` | события posted, updated, removed; доступ даёт только пользователь | ОС и разрешение пользователя |
| Android `MediaSessionManager` и `MediaController` | список сессий, transport controls, метаданные | ОС и сторонние плееры |
| Android BLE GATT | соединение, MTU, подписки, разрыв | ОС и настройки энергосбережения вендора |
| Location providers | позиция и её точность | ОС, провайдер GPS |
| Android BLE-тетеринг (PAN) | сетевой доступ `companion`: поднятие, адрес шлюза, разрыв | ОС и настройки пользователя; приложение только просит |
| Тайл-сервер карты | тайлы, ключ доступа, лимиты | внешний сервис карт (выбор — за архитектором) |
| Стенд и журнал сессии | замеры для OKR | тестировщик, вручную |

## Journeys

Персоны иллюстративные: концепция описывает сегменты, а не людей, поэтому Аня — собирательный райдер-коммьютер (решение A-11).

**UJ-1 — Первый запуск и сопряжение.** Аня, коммьютер; старый телефон уже на руле, приложения друг друга не знают.
Получает: связку за одно нажатие на каждом телефоне и первый экран с данными.
Шаги: ставит `companion` и жмёт «Подключиться» — недостающие разрешения и выключенный Bluetooth закрываются системными окнами (E01) → на `primary` жмёт «Подключиться», видит прогресс поиска и найденное устройство с именем и адресом (E01) → тыкает по устройству, Android показывает свой шестизначный код, Аня подтверждает (E01) → на руле всё это время «ждём подтверждения на основном телефоне», затем связка поднялась (E01) → раскладка поездки с показателями (E02).
Если за 30 с ничего не нашлось: явный пустой результат и кнопка «Повторить», а не бесконечный лоадер (E01).

**UJ-2 — Ежедневная поездка.** Аня; 25 минут до работы, телефон в кармане.
Получает: поездку без остановок и без доставания основного телефона.
Шаги: открывает оба приложения — связка поднимается сама, без нажатий (E01) → интернет на руле поднимается тетерингом с `primary`, тайлы карта тянет сама (E06) → скорость, метрики и полоса карты 30% (E02, E03) → сообщение встаёт в центральную сцену на 3 с, полоса карты остаётся видна (E04) → поездка закончена, значения сбрасываются (E02).

**UJ-3 — Уведомление в дороге.** Аня едет, на `primary` приходит сообщение.
Получает: заметный сигнал, который не мешает ехать.
Шаги: `primary` слушает уведомления (E04) → фильтр уже применён на `primary` (E04) → центральная сцена показывает иконку, отправителя и текст (E04) → карточка уходит через 3 с, следующая встаёт на её место (E04).

**UJ-4 — Музыка с руля.** Аня в наушниках, плеер играет на `primary`.
Получает: паузу и переключение трека, не доставая телефон.
Шаги: плеер играет на `primary` (вне продукта) → `companion` показывает карточку сессии, которой принадлежит активное медиа-уведомление, с треком и исполнителем (E05, OQ-8) → нажатие на руле уходит командой и применяется (E05) → карточка сворачивается в полоску через 8 с и разворачивается касанием, пауза её не скрывает (E05) → звук остаётся на `primary` (INV-3).

**UJ-5 — Разрыв связи.** Аня выехала из зоны, BLE порвался.
Получает: экран, который не врёт и не блокируется.
Шаги: значения помечаются stale (E02, INV-8) → экран остаётся на месте без диалога (INV-9) → в режиме `minimal-fallback` позиция берётся с собственного приёмника `companion`, пока связи нет (INV-14) → `companion` переподключается сам (E01) → значения снова приходят с `primary`, резерв гаснет, метка stale снимается (INV-13, INV-15).

## Initiatives

Четыре направления, под которые режутся эпики. Требования ниже сгруппированы по ним же.

| INIT | Направление | Что даёт райдеру | CAP | Epics | OKR |
|---|---|---|---|---|---|
| INIT-01 | Ride session | Два телефона связаны, передают показатели сами и дают рулю интернет | CAP-1, CAP-2, CAP-7 | E01, E02, E06 | OKR-1, OKR-2, OKR-4 |
| INIT-02 | Ride display | Крупная скорость, единая раскладка, полоса карты 30%, читаемость на солнце | CAP-3, CAP-4 | E02, E03 | OKR-2, OKR-3 |
| INIT-03 | Notification zone | Уведомление видно в центральной сцене и не закрывает карту целиком | CAP-5 | E04 | OKR-6 |
| INIT-04 | Media remote | Музыкой управляют с руля, звук остаётся в наушниках | CAP-6 | E05 | OKR-5, OKR-7 |

## Requirements

Контракт уровня инициативы: каждый эпик уточняет своё в `prd-epic`, здесь — то, что обязано держаться на уровне продукта. Формулировки EARS, английский, чтобы Sofia цитировала их без перевода. Номера выданы один раз и не перенумеровываются: решения от 2026-12-09 добавили R25..R29, от 2026-12-11 — R30..R36, от 2026-12-14 — R37..R52 в свои группы.

### INIT-01 — Ride session

Эпики: E01, E02, E06. CAP: CAP-1, CAP-2, CAP-7.

- **R1 — Pair once:** WHEN the rider pairs the two devices, the primary shall store the pairing record for later reconnections.
- **R2 — Auto reconnect:** IF the BLE link drops during a ride, THEN the companion shall reconnect to the primary without user action.
- **R3 — Link state visible:** WHILE a ride session is active, the companion shall show the link state and the age of the last frame.
- **R4 — Frame rate:** WHILE a ride session is active, the primary shall send telemetry frames at 1 Hz or more.
- **R5 — Bounded frame:** The protocol shall cap each telemetry frame at 20 bytes.
- **R6 — Ride end, values:** WHEN the rider ends the ride, the companion shall clear all live values.
- **R7 — Ride end, stream:** WHEN the rider ends the ride, the primary shall stop the telemetry frame stream.
- **R25 — Tethering preferred:** WHEN the primary delivers Bluetooth tethering, the system shall prefer that network over any other transport for map tiles.
- **R26 — No hotspot from the app:** The system shall not start a Wi-Fi hotspot on the primary.
- **R27 — Map tiles from own network:** WHILE the map is shown, the companion shall fetch map tiles over its own network connection.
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

Модель сопряжения (R37..R52, решение OQ-14 от 2026-12-14): одна церемония — системный bond Android; на каждом телефоне она начинается одним нажатием «Подключиться»; нехватка разрешений и выключенный Bluetooth закрываются системными окнами, а не поиском по меню; поиск показывает прогресс и не оставляет мёртвых кнопок; найденное устройство видно на `primary`, руль ждёт подтверждения; после сопряжения связка поднимается и восстанавливается сама, пока оба приложения открыты.

Про R25: это предпочтение и объяснение, а не включение — тетеринг поднимает ОС по действию райдера, приложение только детектирует сеть `TRANSPORT_BLUETOOTH` и ведёт к системному экрану. Публичный Android SDK не даёт поднять PAN из приложения (ADR-012).

### INIT-02 — Ride display

Эпики: E02, E03. CAP: CAP-3, CAP-4.

- **R8 — Ride layout:** The companion shall offer one ride layout with rider settings: map tone, high contrast, and brightness.
- **R9 — Ride values:** WHILE the ride layout is shown, the companion shall show the current speed, the elapsed time, the distance, and the clock.
- **R10 — Theme:** The companion shall offer a dark theme and a high-contrast mode for daylight.
- **R11 — Position on map:** WHILE the ride layout is shown, the companion shall render the current position on the map band.
- **R12 — Position from primary:** WHILE the BLE link is up, the companion shall take its position from the primary.
- **R13 — Device status:** The companion shall show both battery levels and the link and GPS status.
- **R30 — Speed floor:** WHILE a card occupies the center stage, the companion shall keep the speed at 60sp or larger.
- **R31 — Map tone:** The companion shall apply the rider's map tone setting independently of the system theme.
- **R33 — Map band height:** The companion shall keep the map band at 30% of the content height at every state.

### INIT-03 — Notification zone

Эпики: E04. CAP: CAP-5.

- **R14 — Zone placement:** The companion shall render notifications in the single center stage, overlapping the map band by at most 27% of its height.
- **R15 — Zone content:** WHEN the companion shows a notification, the companion shall show the app icon, the sender, and the text.
- **R16 — Notification timing:** WHEN the companion shows a notification, the companion shall hide it after 3 s.
- **R17 — Filters:** The companion shall display three notification filters set on the primary: all apps, calls only, and favourite contacts.
- **R18 — Missed calls:** WHEN a call is missed, the companion shall show it in the center stage for 8 s.
- **R19 — Dismiss scope:** WHEN the rider dismisses a notification on the companion, the primary shall keep the notification.
- **R32 — Missed-call chip:** WHILE a missed call stays unacknowledged, the companion shall show a chip in the status rail.

### INIT-04 — Media remote

Эпики: E05. CAP: CAP-6.

- **R20 — Transport controls:** WHEN the rider taps play, pause, next, or previous on the companion, the primary shall apply the command.
- **R21 — Metadata:** WHILE a media session is active on the primary, the companion shall show the title, the artist, and the player name.
- **R22 — Missing metadata:** IF the media session reports no metadata, THEN the companion shall show the transport controls with an unknown-track label.
- **R23 — Card placement:** The companion shall show the media card in the same center stage, overlapping the map band by at most 27% of its height.
- **R24 — No audio on companion:** The companion shall not hold an audio stream or request audio focus.
- **R28 — Notification-bound session:** The companion shall control the session that owns the active media notification on the primary.
- **R29 — No active player:** IF no media session is active, THEN the companion shall show a no-active-player state.
- **R34 — Media card visible:** WHILE the media session is active and nothing higher occupies center stage, the companion shall keep the media surface visible as card or strip.
- **R35 — Media card collapse:** WHEN the full media card stays for 8 s, the companion shall collapse it to a strip.
- **R36 — Media card expand:** WHEN the rider taps the media strip, the companion shall expand the full media card.

## Capabilities Matrix

| ID | Capability | Owning Epics | OKRs Moved |
|---|---|---|---|
| CAP-1 | Device session: системное сопряжение, одно нажатие «Подключиться», поиск, подключение и переподключение | E01 | OKR-1, OKR-4 |
| CAP-2 | Ride metrics and telemetry: показатели и их доставка кадрами | E01, E02 | OKR-2, OKR-4 |
| CAP-3 | Map and position: полоса карты 30%, позиция с `primary`, резервный приёмник в режиме `minimal-fallback` | E03 | OKR-2, OKR-3 |
| CAP-4 | Screen layout and legibility: одна раскладка, настройки райдера, тёмная тема, контраст | E02 | OKR-3 |
| CAP-5 | Notification stage: приём, показ и тайминги уведомлений | E04 | OKR-6 |
| CAP-6 | Media remote: команды, метаданные, карточка плеера | E05 | OKR-5, OKR-7 |
| CAP-7 | Companion internet: BLE-тетеринг с `primary` на сетевом уровне | E06 | OKR-3 |

## Epic map

Шесть вертикальных срезов: каждый видно работающим сам по себе, опора только на E01. Архитектура и ADR — в [arch-velocompanion](../arch-velocompanion/arch-velocompanion.md).

### E01: Link and session

**CAP:** CAP-1, открывает CAP-2. **Для кого:** для райдера, который ставит оба приложения и хочет увидеть на руле живые данные первого устройства.
**Проверяемый итог:** после установки на оба телефона райдер жмёт «Подключиться» на каждом, видит на `primary` прогресс поиска и найденное устройство с именем и адресом, подтверждает системный код Android — и связка поднимается; при следующем запуске оба приложения сходятся сами, без нажатий, а после разрыва связь восстанавливается сама. После системного сопряжения, выполненного вручную в настройках Android, приложения обязаны найти друг друга.
**OKR:** OKR-1, OKR-4. **Зависит от:** ничего — это первый эпик, он же кладёт wrapper, модули `:primary`, `:companion`, `:protocol` и схему кадров v2.
**Arch:** ADR-001, ADR-002, ADR-004, ADR-005, ADR-006, ADR-010, ADR-011.

**Saved for this epic:**
- схема `:protocol` v2.0 (major 2, `0x20`) — каталог из десяти типов по ADR-004 и ADR-005: telemetry (0x01), position (0x02), ack (0x03), hello (0x04), time_sync (0x05), notification (0x10), icon (0x11), media_metadata (0x12), media_command (0x20), ride_control (0x21); телеметрия и позиция — ровно 20 байт (решения A-4, ADR-004); кадров сопряжения в реестре нет — они удалены вместе с PIN-церемонией (OQ-14, ADR-005), номера `0x30..0x32` заняты историей и не переиспользуются;
- почему типов десять, а не пять: R11 и R12 требуют отдельного кадра позиции, R1 и INV-2 — hello и согласование версии, R3 и OKR-2 — time_sync, R15 — иконку уведомления;
- конец поездки доступен райдеру из уведомления foreground-сервиса `primary` — действие «Закончить поездку» отправляет `ride_control` с командой конца и останавливает поток, поэтому R7 проверяется внутри E01 без экранной кнопки E02 (решение владельца 2026-12-10);
- журнал сессии пишется на обоих устройствах в одном формате и сводится по `sessionId`; OKR-4 меряется по метке «первый кадр получен» из журнала `companion` (решение владельца 2026-12-10);
- сопряжение — единственная церемония системного bond'а Android: своего кода, окна и счётчика попыток приложение не показывает, а зашифрованный канал по INV-12 даёт системный bond (R37, R38, INV-20, решение OQ-14);
- одно нажатие «Подключиться» на каждом телефоне: недостающие разрешения и выключенный Bluetooth закрываются системными окнами, а постоянный отказ ведёт в настройки приложения (R44..R46);
- поиск: прогресс с секундами и без второй кнопки, таймаут 30 с и «Повторить» после пустого результата (R47..R50);
- результат поиска — на `primary` (имя и адрес), тап по устройству открывает системное сопряжение; на руле всё это время «ждём подтверждения на основном телефоне» (R41..R43);
- после сопряжения связка поднимается сама, пока оба приложения открыты, и восстанавливается после разрыва без нажатий (R51, R52);
- foreground service на обоих устройствах; исключение из оптимизации батареи — переход в системный экран `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, без объявления restricted-разрешения `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (решение OQ-12, ADR-010);
- онбординг доступа идёт от кнопки «Подключиться»: BLE scan и advertise, `POST_NOTIFICATIONS` на `primary` — обычные runtime-разрешения; доступ к уведомлениям — special access через `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` с перепроверкой списка включённых слушателей при возврате, потому что `requestPermissions` для него не существует (ADR-011, пометка в `AGENTS.md`); при отказе и для special access показываем явное «нет доступа к уведомлениям», а не диалог (INV-5);
- одна пара устройств и один велосипед на сессию (решение A-2).

### E02: Ride screen

**CAP:** CAP-2, CAP-4. **Для кого:** для райдера, который смотрит на руль, а не на телефон в кармане.
**Проверяемый итог:** на эталонном устройстве раскладка поездки показывает скорость, метрики и полосу карты ровно 30%; центральная сцена держит ровно один элемент по приоритету звонок → уведомление → плеер → метрики, скорость переключается между 148sp и 60sp, значения помечаются stale через 3 с без кадров, а настройки райдера переживают перезапуск.
**OKR:** OKR-2, OKR-3, OKR-4. **Зависит от:** E01.
**Arch:** ADR-007, ADR-010.

**Saved for this epic:**
- одна раскладка `ride`: статус-строка, полоса скорости с двумя ступенями, центральная сцена, полоса карты 30% с растворением верхних 48dp; вёрстка — [DESIGN.md](../initiative-velocompanion/ux-system-companion-screen/DESIGN.md), поведение — [EXPERIENCE.md](../initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md);
- ступени скорости: 148sp, когда центральная сцена свободна или в ней только полоска плеера, и 60sp, когда в сцене полная карточка (C-9, R30);
- настройки райдера: тональность карты (тёмная или светлая, независимо от темы интерфейса), высокий контраст, яркость;
- «Минимальный» — не профиль, а режим деградации `minimal-fallback`: включается кнопкой в полосе «связи нет», автопереключения нет (INV-14, ADR-007);
- тёмная тема всегда; high-contrast снимает прозрачности и утолщает линии, контраст значений держится по INV-10;
- крупные значения, читаемые в перчатках и на солнце; портретная ориентация (решение A-9);
- статус-строка: связь и возраст кадра, заряды обоих устройств, GPS, часы;
- история поездок не хранится (решение A-3).

### E03: Map and position

**CAP:** CAP-3. **Для кого:** для туриста и коммьютера, которым важно, где они, а не только как быстро.
**Проверяемый итог:** позиция на карте двигается вместе с поездкой; карточка центральной сцены налезает на полосу карты не больше 27% её высоты, точка положения и атрибуция видны всегда; при потере связи появляется неблокирующая полоса с кнопкой «Минимальный + свой GPS», режим сам не включается, а без интернета карта показывает явное «нет карты».
**OKR:** OKR-2, OKR-3. **Зависит от:** E02 (место под карту) и E06 (интернет на руле); позиция приходит с `primary` (решение OQ-1).
**Arch:** ADR-013, ADR-007.

**Saved for this epic:**
- полоса карты — ровно 30% высоты контента, без перетаскивания границы и без «туристического» расширения (R33);
- линия текущей поездки из точек сессии, без записи в память;
- позиция только с `primary` (INV-13, INV-15); резервный приёмник `companion` живёт в режиме `minimal-fallback` и только пока связи нет (INV-14);
- режим `minimal-fallback` не включается автоматически: полоса «связи нет · N с» предлагает одну кнопку «Минимальный + свой GPS», решение остаётся за райдером (ADR-007);
- тайлы `companion` тянет сам через тетеринг (R27, INV-16); без интернета — состояние «нет карты» по INV-5 и решению A-7.

### E04: Notification zone

**CAP:** CAP-5. **Для кого:** для райдера, который не должен останавливаться из-за сообщения и не должен терять карту из-за него.
**Проверяемый итог:** сообщение, пришедшее на `primary`, появляется в центральной сцене за время по OKR-6, налезает на полосу карты не больше 27% её высоты, держится 3 с, а пропущенный звонок — 8 с с чипом «!» в статус-строке; следующая карточка встаёт на место предыдущей, двух элементов в центре не бывает.
**OKR:** OKR-6, OKR-7. **Зависит от:** E01 (онбординг доступа к уведомлениям) и E02 (раскладка, в которой живёт сцена).
**Arch:** ADR-009.

**Saved for this epic:**
- одна карточка за раз, 3 с от полной непрозрачности; пропущенный звонок — 8 с и чип «!» в статус-строке до касания (R16, R18, R32);
- очередь до 5 ожидающих, при переполнении отбрасывается самое старое ожидающее, на карточке чип «+N ещё»; свёрнутой строки в первой версии нет (ADR-009);
- налезание на полосу карты — не больше 27% её высоты, то есть 64dp на эталонном экране 780dp (R14, INV-19);
- свёрнутой строки в первой версии нет; повторное появление при обновлении того же уведомления сохраняется (C-7);
- фильтр настраивается только на `primary`; на `companion` он только отображается, кадра настроек в `:protocol` нет и не будет (R17, C-6);
- звонок идёт вне очереди и прерывает текущую карточку;
- сворачивание на `companion` не снимает уведомление на `primary` (решение A-5).

### E05: Media remote

**CAP:** CAP-6. **Для кого:** для райдера в наушниках, которому нужны пауза и переключение трека без остановки.
**Проверяемый итог:** play, pause, следующий и предыдущий трек применяются к сессии активного медиа-уведомления на `primary` за время по OKR-5; медиа-поверхность видна, пока сессия активна и центр не занят элементом выше по приоритету, пауза её не скрывает, а уходит она только когда сессия уничтожена или снято медиа-уведомление; полная карточка живёт 8 с, только она держит ступень B, после чего сворачивается в полоску, которая центр не занимает и разворачивается касанием; на `companion` нет ни аудиопотока, ни аудиофокуса.
**OKR:** OKR-5, OKR-7. **Зависит от:** E01 (канал команд) и E02 (место под карточку). Входит в первый релиз: сроков нет, ничего не режем (решение OQ-11).
**Arch:** ADR-008.

**Saved for this epic:**
- только play, pause, следующий и предыдущий; громкость и обложка — второй этап (решение OQ-7);
- карточка принадлежит сессии активного медиа-уведомления; списка сессий и выбора плеера нет (решение OQ-8, INV-17, R28);
- пауза не скрывает карточку (C-4): уход только при уничтожении сессии или снятии медиа-уведомления (ADR-008);
- полная карточка держит ступень B 8 с, потом сворачивается в полоску; полоска — это видимость плеера, но центральную сцену она не занимает, поэтому скорость возвращается на ступень A 148sp (C-9, решение владельца 2026-12-11);
- уведомление или звонок прячут плеер целиком, без полоски; после очереди плеер возвращается с актуальным треком;
- нет сессии вовсе — «нет активного плеера» показывается по кнопке плеера на 3 с (R29);
- крупные кнопки под перчатки и тактильная отдача;
- понятная надпись при отсутствии метаданных (R22).

### E06: Companion internet

**CAP:** CAP-7. **Для кого:** для райдера, которому на руле нужны карта и данные, а не второй SIM-модуль.
**Проверяемый итог:** при поднятом тетеринге `companion` открывает карту и отдаёт тайлы, после потери сети показывает явное «нет карты» по INV-5, а приложение ни разу не поднимает Wi-Fi-точку доступа (R26).
**OKR:** OKR-3 (замер батареи идёт с включённым тетерингом). **Зависит от:** E01 (связка, разрешения и канал); E03 ждёт E06.
**Arch:** ADR-012, ADR-013.

**Saved for this epic:**
- BLE-тетеринг — основной путь (решение OQ-2); Wi-Fi-точка доступа — ручной резерв, пользователь настраивает её вне приложения, и приложение её не поднимает (R26); по Wi-Fi приложение не пересылает кадры между устройствами, это не IPC (INV-1); тетерингом приложение не управляет — только детектирует сеть и ведёт к системному экрану (ADR-012);
- сеть приходит на сетевом уровне, а не кадрами: тайлов и сетевых запросов в `:protocol` нет и не будет (INV-16, решение OQ-10);
- нет интернета — состояние «нет карты» по INV-5, без пустого экрана и без вечной загрузки;
- замер OKR-3 проводится с тетерингом, чтобы цена сети не спряталась в отчёте.

**Порядок.** Первым берём E01: без него нет остальных эпиков, и он первым проверяет главный риск — BLE на старых Android и агрессивное энергосбережение. Дальше E02, затем E04 и E05, затем E06, последним E03: карте нужны и экран, и сеть. Сроков нет и эпики не режем (решение OQ-11) — это порядок сборки, а не рычаг по срокам. Меньше всего я уверен в E03 (карта поверх тетеринга) и в E05 (совместимость сторонних плееров) — эти два эпика стоит перечитать до нарезки историй.

## Deferred decisions and risks

**Принятые решения.** Все вопросы §16 концепции закрыты владельцем продукта 2026-12-09; ниже — что решено и на что это влияет. Отменённые решения не удалены, а собраны в таблице «Отменённые решения» ниже.

| ID | Решение | Влияет на |
|---|---|---|
| OQ-1 | `primary` — единственный источник правды по поездке: скорость, дистанция, время сессии. Локальный GPS `companion` — опциональный резерв: только режим деградации `minimal-fallback` и только пока связи нет. Источники не смешиваются никогда. Режим не переключается сам: переход предлагается неблокирующей полосой с кнопкой (ADR-007). | INV-13, INV-14, INV-15, R12, E02, E03 |
| OQ-2 | BLE-тетеринг — приоритетный способ интернета на `companion`. Wi-Fi-точка доступа — ручной резерв, пользователь настраивает её вне приложения; приложение её не поднимает. | R25, R26, CAP-7, E06, OKR-3 |
| OQ-3 | Только Android в первой версии; iOS вне выреза. | Scope, «Никогда» |
| OQ-4 | Бесплатно с премиумом: связка, экран, уведомления и медиапульт бесплатны; платными будут будущие расширения — офлайн-карты, датчики, запись трека. Аккаунтов и сервера нет (INV-6). | Scope, риски |
| OQ-5 | GPX и Strava — второй этап, не MVP. | Scope «Позже» |
| OQ-6 | `companion` minSdk 26, `primary` minSdk 29; для API новее — guarded path; более широкого обещания совместимости не даём. | INV-11 |
| OQ-7 | Громкость — второй этап; MVP-пульт остаётся play/pause плюс следующий и предыдущий трек. | R20, E05 |
| OQ-8 | Выбора плеера нет вообще, как на умных часах: `companion` дублирует транспортные кнопки той сессии, которой принадлежит активное медиа-уведомление на `primary` (`NotificationListenerService` и `MediaSessionManager`). Одна карточка, никакого списка сессий и UI выбора; нет сессии — состояние «нет активного плеера» (R29). Это принятое ограничение, а не отложенный вопрос. | INV-17, R28, R29, E05 |
| OQ-10 | Тайлы карта тянет сама через свой интернет; интернет приходит с `primary` на сетевом уровне (OQ-2), а не кадрами в `:protocol`. Тайлов в `:protocol` нет и не будет. Следствие: тетеринг входит в MVP, иначе карта в E03 не работает. | INV-16, R27, CAP-7, E06, E03, A-7 |
| OQ-11 | Сроков нет; ничего не режем и не сдвигаем, E05 остаётся в первом релизе. Порядок E01 → E02 → E04 → E05 → E06 → E03 — это порядок сборки, а не рычаг по срокам. | A-6, Epic map |
| OQ-12 | Исключение из оптимизации батареи: приложение не объявляет restricted-разрешение `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, а ведёт райдера в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (решение владельца продукта 2026-12-09, архитектурное противоречие C-1, ADR-010). | E01, ADR-010 |
| OQ-13 | Layout of the companion screen locked to speed / center stage / 30% map; one item at a time; media card collapses to a strip after 8 s and the strip does not occupy center stage, so the speed returns to 148sp; missed call 8 s + chip; notification filter set on primary only (решения владельца продукта 2026-12-11, [UX-контракт](../initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md), противоречия C-9 и C-10). | INV-4, INV-18, INV-19, R8, R14, R16, R17, R23, R30..R36, OKR-7 |
| OQ-14 | Сопряжение — только системное: одна церемония — Android bond с его кодом, своего PIN, окна и счётчика попыток приложение не имеет. На каждом телефоне одно нажатие «Подключиться»; недостающие разрешения и выключенный Bluetooth закрываются системными окнами, постоянный отказ ведёт в настройки приложения. Поиск показывает прогресс и секунды, мёртвой кнопки нет, таймаут 30 с и повтор. Найденное устройство с именем и адресом видно на `primary`, руль ждёт подтверждения. После сопряжения связка поднимается и восстанавливается сама, пока оба приложения открыты (решение владельца продукта 2026-12-14, по итогам пробы на двух реальных телефонах). | INV-12, INV-20, R1, R2, R37..R52, E01, Journeys |
| OQ-15 | **Канал доставки — только GitHub Releases, читаемые Obtainium.** «Выпустить релиз» значит: вся работа слита в `main`, версия и `versionCode` подняты, поставлен тег `vX.Y.Z`, к релизу приложены оба APK, и релиз помечен latest. Никаких APK «руками», никаких инструкций «соберите сами»: райдер обновляется через Obtainium, другие каналы не поддерживаются. Один запуск `scripts/release.ps1 X.Y.Z` делает все четыре шага и отказывается работать на грязном дереве, не из `main` и при уже существующем теге (решение владельца продукта 2026-12-14). | Все эпики, E01, README, `scripts/release.ps1` |

### Отменённые решения

| ID | Что отменено | Дата | Причина и что вместо |
|---|---|---|---|
| OQ-9 | PIN-код из шести цифр в онбординге приложения; QR не делаем | 2026-12-14 | Дублирует системный код Android и не влиял на подключение: системное сопряжение на железе проходило, а приложения друг друга не видели. Вместо него — системный bond и одно нажатие (OQ-14, R37..R52) |
| A-1 | Сопряжение по шестизначному PIN в MVP, QR позже | 2026-12-14 | Та же причина: церемония приложения отменена, канал шифрует системный bond (INV-12, OQ-14). Строка в Assumptions остаётся с пометкой «отменено» |
| Церемония PIN в ADR-006 | Свой код, окно сопряжения на 5 минут, три отказа, кадры `pair_request`/`pair_reply`/`pair_proof` | 2026-12-14 | Решено 2026-12-14: кадры удалены, схема major 2 (`0x20`), десять типов; номера `0x30..0x32` не переиспользуются (ADR-006, ADR-005) |

**Риски инициативы.**

| Риск | Что затронет | Что делаем |
|---|---|---|
| Тетеринг не поднимается на старых вендорах или молча рвётся | E06, E03, OKR-3 | E06 показывает явное «нет карты» и ведёт к системному экрану тетеринга; проверка PAN на эталонном старом устройстве (ADR-012) |
| Тетеринг тянет батарею `companion` | OKR-3 | замер OKR-3 идёт с тетерингом; режим `minimal-fallback` как резерв |
| BLE рвётся и не поднимается сам на старых Android | OKR-1, вся инициатива | автопереподключение и INV-8/INV-9 в E01; чек-лист настроек энергосбережения |
| Системный диалог сопряжения не показывает устройство или повисает | E01, первый запуск | таймаут поиска 30 с и «Повторить» (R49, R50); путь «Подключиться» на обоих телефонах; проверка на двух реальных телефонах как приёмка E01, вопросы фильтров сканирования — к архитектору |
| Системное сопряжение выполнено, а приложения друг друга не видят | E01, вся инициатива | это уже наблюдалось на железе 2026-12-14; приёмка E01 требует сценарий «bond сделан вручную в настройках Android, приложения сошлись сами»; причина разбирается у архитектора, PRD фиксирует требование, а не протокол |
| `companion` не доживает поездку | OKR-3 | замеры на стенде в E02 и E03, частота кадров и яркость как рычаги |
| Райдер не замечает сворачивания: полоска читается как «плеер пропал», а не как свёрнутое состояние | OKR-7, E05 | проверка на пилоте: читается ли полоска, очевидно ли, что касание разворачивает; микрокопия и вес полоски правятся в E05, ступень A и освобождение центра — уже решение владельца, не вопрос прототипа |
| Фильтр уведомлений меняется только на `primary`, а руль под рукой | R17, E04 | в шторке настроек состояние только для чтения с подсказкой «меняется на основном телефоне»; проверка на пилоте |
| Нет доступа к уведомлениям или он отозван | CAP-5 | онбординг и явное состояние по INV-5, деградация без блокировки |
| Сторонние плееры ведут себя нестандартно | CAP-6 | R22 как запасной путь, тесты на трёх популярных плеерах в E05 |
| Приватность уведомлений | доверие к продукту | INV-6 и INV-7, всё остаётся на двух устройствах |
| Премиум без аккаунта и сервера держится на Play Billing и восстановлении покупки на устройстве | OQ-4, будущий второй этап | по решению OQ-4; проверить восстановление покупки до публикации |

## Assumptions

Двенадцать допущений, которые я домыслил при нарезке. Владелец продукта принял все 2026-12-09, поэтому дальше это решения, а не догадки: эпики ссылаются на них по ID, а тело документа — фразой «решение A-N».

| ID | Решение | Где влияет | Статус |
|---|---|---|---|
| A-1 | Сопряжение по шестизначному PIN в MVP, QR позже | E01, OQ-9 | отменено 2026-12-14: PIN дублировал системный код и не влиял на подключение; работает системный bond (OQ-14) |
| A-2 | Одна пара устройств и один велосипед на сессию | CAP-1, E01 | принято 2026-12-09 |
| A-3 | `companion` не хранит историю поездок в MVP | E02 | принято 2026-12-09 |
| A-4 | Кадр телеметрии не больше 20 байт под MTU по умолчанию | R5, `:protocol`, E01 | принято 2026-12-09 |
| A-5 | Сворачивание уведомления на `companion` не снимает его на `primary` | R19, E04 | принято 2026-12-09 |
| A-6 | E05 остаётся в первом релизе; кандидатов на сдвиг по срокам нет | Epic map, OQ-11 | принято 2026-12-09 |
| A-7 | Карта работает при доступном интернете на `companion`; без него E03 показывает явное «нет карты» по INV-5 | E03, OQ-10 | принято 2026-12-09 |
| A-8 | Стенд для замеров — старый Android 8–10 плюс современный `primary` | все OKR | принято 2026-12-09 |
| A-9 | Экран `companion` портретный, телефонного размера | E02 | принято 2026-12-09 |
| A-10 | Пилот для OKR-7 — 5–8 райдеров на 4 недели | OKR-7 | принято 2026-12-09 |
| A-11 | Аня в Journeys — собирательный райдер, а не исследованная персона | Journeys | принято 2026-12-09 |
| A-12 | Удержание, NPS и счётчики поездок вне OKR: без телеметрии их видно только из стора и опроса | OKRs | принято 2026-12-09 |

=== END FILE ===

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

<!-- Refined epic: Description, Outcome, OKRs, Invariants, 107 EARS Requirements из контракта, Story Coverage Matrix на девять историй, Done when, Boundaries, References, Notes. Полная проза — в prd-epic companion. -->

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

Сто семь требований эпика, перенесённые дословно из [контракта](prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md) (`E01-REQ-01..107`); номера выданы один раз и не перенумеровываются. Нормативные раскладки кадров, реестр тринадцати типов, golden-векторы G2 и таблица «JVM против двух телефонов» живут в контракте, здесь — только сами требования.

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
- **E01-REQ-17 — Ten types:** `protocol/SCHEMA-v2.md` shall define exactly ten frame types with the registry type bytes.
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

## Story Coverage Matrix

Девять историй плюс протокольная миграция `e01-s10-protocol-v2`, порядок сборки — порядок строк. Каждая история закрывает свой срез требований и не повторяет чужой: `covers` в [tickets.toml](tickets/tickets.toml) перечисляет те же номера поимённо, непокрытых требований нет. Старые редакции `e01-s04-pairing` и `e01-s05-link-session` заменены 2026-12-14 (OQ-14).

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
| [e01-s09-journal-okr](tickets/story-e01-s09-journal-okr.md) | Журналы на обоих устройствах и замер `OKR-1`/`OKR-4` на одной выборке 20 поездок и 20 холодных стартов | E01-REQ-90..97, E01-REQ-102..104 | INV-7, INV-6, E01-INV-5 | OKR-1, OKR-4 (замер) | OKR-1 / both |

## Scope from the PRD

Требования, которые эпик обязан закрыть (детализированы в `Requirements` выше как `E01-REQ-*` и `R37..R52`): R1 (пара запоминается и переподключение без действий), R2 (автопереподключение при разрыве), R3 (состояние связи и возраст последнего кадра), R4 (кадры не реже 1 Гц), R5 (кадр телеметрии ≤ 20 байт), R7 (`primary` останавливает поток по концу поездки), R37..R52 (системное сопряжение и автоподключение).

Решения и ограничения, на которые эпик опирается: OQ-14 и INV-20 (единственная церемония — системный bond Android; PIN, окно и счётчик попыток отменены 2026-12-14, OQ-9 и A-1 отменены), A-2 (одна пара и один велосипед на сессию), A-4 (кадр ≤ 20 байт под MTU по умолчанию), OQ-12 и C-1 (исключение из оптимизации батареи только переходом в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, без `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), OQ-6 и INV-11 (`minSdk` 26 / 29), C-3 и AGENTS.md (доступ к уведомлениям — special access, `requestPermissions` для него не существует), AD-5 и решение 2026-12-14 (схема major 2, десять типов, `SCHEMA-v2.md`).

## Done when

- G1: `gradlew.bat assembleDebug`, `gradlew.bat test` и `gradlew.bat lint` зелёные, сборка только через wrapper (ADR-002).
- G2: `:protocol:test` проходит 17 обязательных golden-векторов схемы major 2 (десять типов, первый байт `0x20`), round-trip и границы длин, включая неизвестный тип и неизвестную версию; `SCHEMA-v2.md` — канонический реестр (ADR-003, ADR-004, ADR-005).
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

=== END FILE ===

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
| E01: схема `:protocol` v2 (десять типов), блок ≤20 байт | Формат кадра, версия, реестр типов | AD-4, AD-5, [Frame catalog](#frame-catalog-v2) |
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
- **Rule:** кадр — `[version:1][type:1][seq:1][flags:1][payload:0..N]`, little-endian. `telemetry` и `position` — ровно 20 байт и не зависят от MTU. `media_command`, `ack`, `ride_control`, `hello`, `time_sync` — до 20 байт. Кадры `notification`, `media_metadata`, `icon` — «bulk»: передаются целиком, если согласованный ATT payload ≥ их длины, иначе режутся на кадры по 20 байт, из которых 6 служебных (4 общего заголовка + 2 фрагментных), то есть 14 байт данных при MTU 23. Ни один кадр не превышает 180 байт.
- **Why:** R5 ограничивает телеметрию 20 байтами (A-4 — «под MTU по умолчанию», то есть ATT payload 20 при MTU 23). Именно 20 байт, а не «примерно», — это ровно бюджет: 4 заголовка + скорость 2 + дистанция 4 + время 4 + `sampledAt` 4 + заряд 1 + статус 1.

Полное обоснование и раскладки: [ADR-004](adr/ADR-004-frame-format-and-20-byte-budget.md), [Frame catalog v2](#frame-catalog-v2).

### AD-5 — Version lives in every frame; unknown type is ignored, unknown major is negotiated

- **Binds:** `E01`, `all`.
- **Prevents:** падение на неизвестном кадре, «тихая» смена семантики поля, вторая версия протокола в одном кадре, разные представления о совместимости у двух приложений.
- **Rule:** `version` — старший ниббл major, младший minor (`0x20` = 2.0). В пределах major разрешено только добавлять новые типы, новые значения перечислимых полей и новые биты в `flags`; переиспользовать байт, менять масштаб поля или длину фиксированного кадра запрещено. Отсюда правило: **новый смысл — новый тип, а не выросший старый**. Получатель обязан: неизвестный `type` — отбросить и посчитать; неизвестное значение `event` — трактовать как безопасный дефолт (`posted`); неизвестный major — отбросить кадр и не более одного раза в 5 с отправить `hello` с диапазоном поддерживаемых версий. Если диапазоны не пересекаются, `companion` показывает явное состояние «версии несовместимы» и не блокирует экран поездки (INV-5, INV-9). Кадр без распознанной версии не доходит до бизнес-логики: `FrameCodec.decode` возвращает `UnsupportedVersion`/`UnknownType`, а не бросает исключение в GATT-callback. **V1 (`0x1x`) не поддерживается:** удаление трёх кадров сопряжения — ломающее изменение, поэтому major поднят до 2 (2026-12-14), а не спрятано в minor.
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
- **Rule:** DI — ручной контейнер `AppGraph` на приложение (конструкторная инъекция, без аннотационных процессоров). Состояние — `StateFlow` из репозиториев в `ViewModel`, один `RideUiState` на экран, события — однонаправленные. Ошибки и деградации — `sealed interface Degradation` с явным состоянием на экране, без блокирующих диалогов (INV-9). Логирование — `SessionJournal` **на обоих устройствах**, формат один и тот же: строка `wall|mono|device|sessionId|event|k=v…`, кольцевой файл 3 × 2 МБ с ротацией, только метаданные (тип кадра, `seq`, задержки, состояния связи, счётчики отбросов), никогда текст уведомлений; выгрузка — вручную через share-intent (INV-7, A-8). Файлы двух устройств сводятся по `sessionId`, а время приводится к одним часам по событиям `time_sync`: без этого OKR-4 («первый кадр получен» — метка на `companion`) и OKR-5 (нажатие на `companion` против применения на `primary`) не измерить. Журнал не переезжает в `:protocol`: он делает I/O и читает часы, а модулю это запрещено (AD-3); вместо переноса держим одну спецификацию `docs/journal-format-v1.md` и общий golden-line тест в обоих модулях. Тестируемость — `FrameTransport` (`send(Frame)`, `incoming: Flow<Frame>`) с двумя реализациями: `BleFrameTransport` и `LoopbackFrameTransport` (два конца, задержка/потери/дубли), поэтому UI и репозитории тестируются без устройств. `:protocol` тестируется golden-векторами (hex-дампы кадров) в обычном `test`.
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

С 2026-12-14 схема — **major 2** (первый байт `0x20`). Причина: сопряжение переехало на системный bond, три кадра `pair_request`/`pair_reply`/`pair_proof` удалены, и старые сборки не должны молча разбирать новые. v1 не поддерживается: `hello` даёт явное «версии несовместимы» (INV-5, INV-9), а не тихий простой. V1 никогда не выпускался, поэтому мёртвый код совместимости не нужен.

Заметка о составе реестра. В PRD (E01, «Saved for this epic») перечислены пять типов: `telemetry`, `notification`, `media_command`, `media_metadata`, `ack`. Реестр v2 содержит **десять**; перечисляю списком, чтобы не считать по тексту:

1. `telemetry` (`0x01`) — метрики поездки, R9, R13;
2. `position` (`0x02`) — позиция на карте, R11, R12;
3. `ack` (`0x03`) — подтверждение команд и проверок;
4. `hello` (`0x04`) — версия, роль, `deviceId`, INV-2, R37;
5. `time_sync` (`0x05`) — общие часы для OKR-2 и OKR-5, R3;
6. `notification` (`0x10`) — центральная сцена, R14–R19;
7. `icon` (`0x11`) — иконка приложения, R15;
8. `media_metadata` (`0x12`) — трек, исполнитель, плеер, R21, R22;
9. `media_command` (`0x20`) — play, pause, next, previous, R20;
10. `ride_control` (`0x21`) — старт, пауза, продолжение, конец, R6, R7.

Пять типов добавлены к пяти из PRD: `position`, `hello`, `time_sync`, `ride_control`, `icon`. Кадров сопряжения больше нет: церемонию проводит Android (R37, R38, INV-20), а `pair_request`/`pair_reply`/`pair_proof` удалены решением OQ-14 от 2026-12-14 вместе со всем, что к ним относилось (PIN, окно, счётчик отказов, `pairingKey`).

### Общий заголовок (4 байта, во всех кадрах)

| Смещение | Поле | Тип | Смысл |
|---|---|---|---|
| 0 | `version` | u8 | старший ниббл — major, младший — minor; v2.0 = `0x20` (v1 не поддерживается) |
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

Гейт данных — часть контракта, а не рекомендация: ни `telemetry`, ни `position`, ни `notification`, ни `media_metadata`, ни `icon` не уходят получателю, не подтвердившему идентичность. `icon` гейтится потому, что он — часть уведомления: по иконке видно, какое приложение прислало уведомление и что происходит на телефоне. Задержка проверки — один RTT (30–100 мс), в бюджет OKR-4 она не входит: холодный старт меряется от запуска до первого кадра уже после проверки.

### MTU и фрагментация

- Сейчас транспорт фиксирует `attPayload = 20` и **не** вызывает `requestMtu`: согласование MTU — история 1.5 (AD-10). Пока MTU не согласован, все bulk-кадры идут фрагментами по 14 байт данных, и это штатный путь, а не деградация.
- `telemetry`, `position`, `ack`, `hello`, `time_sync`, `media_command`, `ride_control` — 20 байт и меньше, поэтому проходят при любом MTU, включая дефолтный.
- Bulk-кадры: если `размер ≤ attPayload` — один кадр; иначе нарезка чанками по `attPayload − 6` байт (4 байта общего заголовка + 2 байта фрагментного заголовка `[messageId:u8][fragmentIndex:u8]` внутри кадра, остальное — данные). При MTU 23 чанк данных — 14 байт; `− 2` — неверная арифметика, при ней кадр-фрагмент сам вылезает за `attPayload`. Сборка по `(type, messageId)`, таймаут 400 мс, неполная сборка отбрасывается целиком (никогда не показывается половина уведомления). Максимум 16 фрагментов (≤ 224 байта полезной нагрузки при MTU 23) — самому длинному кадру (136 байт) при MTU 23 нужно 10, запас есть.
- Фрагментные биты: `FRAGMENT_START` = «этот кадр — фрагмент», ставится на **каждом** фрагменте; `FRAGMENT_MORE` = «дальше есть данные», то есть на всех, кроме последнего. Иначе последний фрагмент несёт `flags=0` и побайтно неотличим от целого кадра того же типа, и его фрагментный заголовок будет разобран как полезная нагрузка. Маршрутизация на приёме: `(0,0)` — целый кадр, декодировать; `(1,1)` — добавить и ждать; `(1,0)` — добавить, собрать, декодировать; `(0,1)` — невалидно, отбросить со счётчиком `bad_fragment`. Целый кадр никогда не выставляет `MORE`, фрагмент никогда не приходит с `START=0`.
- Ни один кадр не зависит от MTU больше 23 для телеметрии и позиции — это и есть причина, по которой R5 и A-4 выполнимы на старых телефонах.

### Приоритеты и частота

Три класса, одна очередь отправки на каждой стороне. Классификация канонически живёт в [ADR-004](adr/ADR-004-frame-format-and-20-byte-budget.md); здесь она приведена как вид реестра:

| Класс | Кадры | Правило |
|---|---|---|
| CONTROL (5) | `hello`, `time_sync`, `ack`, `media_command`, `ride_control` | отправляется немедленно, вне троттлинга, независимо от очереди; FIFO внутри класса, фрагменты одного CONTROL-кадра идут подряд; CONTROL не вытесняется кадрами других классов, а сверх `controlDepth` (32) вход отказывает значением `EnqueueResult.Rejected` — кадр остаётся у вызывающего |
| EVENT (3) | `notification`, `icon`, `media_metadata` | следующий слот после CONTROL; не более одного **логического** сообщения в 500 мс (фрагменты одного сообщения идут подряд), глубина очереди 5, при переполнении обновление на месте |
| STREAM (2) | `telemetry`, `position` | коалесцируется «последний побеждает», не задерживает CONTROL/EVENT больше одного интервала соединения, сбрасывается, если ждёт > 2 с |

`time_sync` — CONTROL: его задержка напрямую кормит RTT, по которому пересчитываются OKR-2 и OKR-5, поэтому троттлинг EVENT (до 500 мс) ему противопоказан. Проверка идентичности в очередь не входит вовсе: это GATT-запись `ANNOUNCE` и чтение `IDENTITY` (ADR-006), а не кадр, поэтому ни один EVENT/STREAM кадр не отправляется до вердикта, и очередь EVENT физически не может задержать гейт данных. `hello` в потоке остаётся CONTROL для согласования версий.

Отказ входа CONTROL (`EnqueueResult.Rejected` при 32 кадрах в очереди) — не потеря: кадр остаётся у продюсера, и дальше поведение зависит от типа. Полная таблица — в ADR-004; кратко: `ack` перегенерировать по текущему состоянию, `ride_control` повторять по состоянию связи (не по таймеру), `media_command` не повторять вовсе, `hello` — только на новом `Live`, `time_sync` пропустить до планового обмена.

`notification`, `icon` и `media_metadata` — EVENT-класс и одновременно конкуренты за **один слот центральной сцены** (INV-18). Очередь гарантирует порядок доставки, но показывает только победителя по приоритету `call → notification → media → metrics`; проигравший скрывается целиком, а не откладывается в другое место экрана. Поэтому «приоритет» в этой таблице — про эфир и задержку, а «приоритет сцены» — про то, что видит райдер; это два разных механизма, и путать их нельзя.

`telemetry` — не реже 1 Гц (R4); фактическая частота 1 Гц и не повышается: быстрее не нужно ни одному OKR, а эфир и батарея нужны. При реконнекте `primary` отправляет один немедленный дубль `telemetry` + `position`, не дожидаясь тика (OKR-2, OKR-4).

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
| Идентификаторы | `notifId` — стабильный локальный id уведомления (не ключ ОС), `iconId` — 1 байт в пределах сессии, `messageId` — 1 байт в пределах кадра |
| Ошибки | `sealed interface Degradation` в каждом приложении; состояния: `Granted`, `Denied(reason)`, `Unavailable(reason)`; UI-текст — ресурс, не строка в коде |
| Логи | `SessionJournal` на обоих устройствах, одна строка `wall|mono|device|sessionId|event|k=v…`; свод по `sessionId`, часы по `time_sync`; без текста уведомлений, координат и имён контактов |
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
│   ├── SCHEMA-v2.md                   ← канонический реестр кадров v2 (SCHEMA-v1.md — история)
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
wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=7|event=first_frame|sinceStart=1840|rtt=42
```

| Поле | Кто пишет | Смысл |
|---|---|---|
| `wall` | оба | ISO-8601 UTC, только чтобы человеку было удобно открыть файл |
| `mono` | оба | мс монотонных часов устройства (`SystemClock.elapsedRealtime`) — единственное время, по которому что-то измеряется |
| `device` | оба | `primary` или `companion` |
| `session` | оба | `sessionId` сессии поездки; ключ свода двух файлов |
| `event` | оба | `first_frame`, `frame_gap`, `stale`, `reconnect`, `tap`, `applied`, `ride_end`, `time_sync`, `bond_created`, `identity_mismatch`, `unknown_type`, `unknown_event`, `oversize`, `bad_fragment`, `filtered` |
| `k=v…` | оба | метрики события: `sinceStart`, `rtt`, `offset`, `cmdId`, `gapMs`, `count` |

Правила свода:

- **Ключ свода — `session`.** Файлы `primary` и `companion` за одну поездку имеют одинаковый `sessionId`; всё остальное — группировка по нему.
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
| G2 — контракт | E01 | `:protocol:test`: 23 обязательных golden-вектора (таблица ниже) + round-trip `encode(decode(x)) == x` на каждый тип |
| G3 — сопряжение | E01 | На двух устройствах: до bond запись в характеристики кадров и подписка `CCCD` отклоняются ОС; после bond — принимаются. «Подключиться» на `primary` находит руль и показывает имя+адрес; тап открывает системный диалог на **обоих**; приложенческого экрана с PIN нет. Чужой адрес или `hello` с чужим `deviceId` → `ack(5 peer-identity-mismatch)`. Повторное подключение после перезагрузки — без диалогов |
| G4 — свежесть | E02 | Принудительный разрыв: значения помечаются stale ровно через 3 с (INV-8), экран не блокируется (INV-9) |
| G5 — контраст | E02 | Скриншот high-contrast, измеренный контраст ≥ 7:1 для всех обязательных значений (INV-10) |
| G6 — уведомления | E04 | p95 ≤ 3 с по журналу; ни одного оверлея (скриншот-дифф), фильтр «только звонки» пропускает звонки и молчит про остальное |
| G7 — пульт | E05 | 3 популярных плеера × 4 команды; p95 ≤ 500 мс; нет `MediaController` и аудиофокуса в `companion` (проверка зависимостей и `dumpsys audio`) |
| G8 — сеть | E06 | Тетеринг поднят пользователем → карта грузится; airplane mode → «нет карты» без вечной загрузки; `dumpsys wifi` не показывает SoftAp от приложения |
| G9 — резерв | E03 | В режиме `minimal-fallback` без связи показывается свой фикс; переключение обратно без прыжка > 300 м; INV-15 подтверждён отсутствием пути `ownFix → metrics` |
| G10 — батарея | E02/E03/E06 | Полный разряд от 100 % в раскладке поездки с тетерингом, экран включён (OKR-3) |

**Обязательные golden-векторы G2 — 17 штук (v2, нумерация переиздана).**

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

## Contract index

| Contract | Status | Owning epic | Canonical path |
|---|---|---|---|
| Frame schema v2 (10 типов, раскладки, масштабы) | planned (rewrite) | E01 | `protocol/SCHEMA-v2.md` (создаётся вместе с кодом) + `protocol/src/main/kotlin/com/velocompanion/protocol/` |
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



=== END FILE ===

=== FILE: _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md ===
---
id: ADR-003
title: "The protocol module holds no platform, no I/O, no clock and no logger"
status: accepted
date: 2026-12-09
deciders: [architect]
binds: [all]
related: [AD-3, AD-1, AD-5]
---

# ADR-003 — The protocol module holds no platform, no I/O, no clock and no logger

## Context

`:protocol` — единственный модуль, который знают оба приложения и который переживёт все шесть эпиков. Его главное свойство — предсказуемость: одинаковые байты на входе дают одинаковый результат на любом устройстве, на любой версии Android и в CI без устройств. Любая платформенная зависимость это свойство уничтожает: `Build.VERSION` в кодеке означает разное поведение на двух телефонах, `System.currentTimeMillis()` делает golden-векторы нестабильными, `Log` превращает чистую функцию в побочный эффект.

## Decision

В `:protocol` запрещены:

| Запрет | Причина |
|---|---|
| `android.*`, `androidx.*` | контракт не должен зависеть от версии ОС и от `minSdk` |
| файловый, сетевой, любой I/O | кодек не читает и не пишет ничего, кроме своих аргументов |
| `System.currentTimeMillis()`, `SystemClock`, `Instant.now()` | время приходит аргументом; `sampledAt` заполняет вызывающий |
| `Random`, `SecureRandom.getInstance()` без инъекции | случайность и одноразовые ключи приходят извне (инъекция `SecureRandom` или готовые байты) |
| `android.util.Log`, любой логгер | лог — дело приложения (AD-14) |
| `kotlinx.serialization`, Gson, Moshi, рефлексия | бинарный формат пишется руками; рефлексия ломается под R8 и непредсказуема на старых ART |
| `suspend`-функции, корутины, `Flow` | в контракте нет асинхронности: есть функции «байты → кадр» и «кадр → байты» |

Разрешено: `kotlin-stdlib`, `java.security`, `javax.crypto`, `java.nio.ByteBuffer`, `java.util.zip.CRC32` — всё это есть и на JVM, и на Android 26+.

Время, случайность и идентификаторы передаются аргументами; всё, что нужно сохранить между вызовами, живёт в приложении, а не в модуле.

## Alternatives considered

1. **Разрешить `androidx.annotation` и `Build` ради удобства.** `@IntDef` полезен, но тянет AndroidX в JVM-модуль и открывает дорогу остальному. Отвергнуто; вместо `@IntDef` — `enum class` и `value class`.
2. **Разрешить `kotlinx.serialization` для bulk-кадров.** Даёт читаемый код и меньше ручных байтов, но добавляет плагин компилятора, рантайм и неконтролируемый размер. Ручной кодек на 12 типов — это ~300 строк, зато проверяемых golden-векторами. Отвергнуто.
3. **Разрешить `Flow` в контракте.** Заманчиво для «событий», но превращает словарь в шину. Отвергнуто: кадр — значение, не поток.
4. **Держать `:protocol` как набор файлов внутри каждого приложения (дублирование).** Гарантирует расхождение через месяц. Отвергнуто.

## Consequences

- Golden-векторы (hex-дамп кадра на каждый тип) становятся главным тестом контракта и переживают рефакторинг.
- Разработчику придётся передавать `nowMillis` и `secureRandom` явно — это осознанная плата за детерминизм.
- Примитивов шифрования в `:protocol` больше нет: с 2026-12-14 аутентичность даёт системный bond, а кадры сопряжения удалены (ADR-006). Остались только кодек, реестр типов, версии и фрагментация — их и проверяют golden-векторы.
- Правило проверяемо механически: запрет на импорты в `check`, а не договорённость в ревью.

## Verification

- Скрипт-сканер в `check` падает при импорте `android.`/`androidx.` в `protocol/src/main`.
- `:protocol:test` не требует `connectedAndroidTest`, эмулятора и `minSdk`.
- Два прогона теста с одинаковыми входами дают одинаковые байты (нет скрытого времени/случайности).

=== END FILE ===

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
| Малые | `ack` 7, `hello` 19, `ride_control` 5, `time_sync` 12, `media_command` 6 | ≤ 20 | нет |
| Bulk | `notification`, `media_metadata`, `icon` | ≤ 180 | есть: целиком или фрагментами |

**Телеметрия ровно 20 байт:** заголовок 4 + `speed` u16 (0,01 м/с) + `distance` u32 (м) + `elapsed` u32 (с) + `sampledAt` u32 (мс монотонных часов) + `batteryPrimary` u8 + `status` u8. Это все обязательные значения R9/R13 плюс метка времени, без которой OKR-2 не измерить: p95 500 мс требует точности лучше секунды.

**Позиция отдельным кадром, тоже 20 байт:** `lat` i32 + `lon` i32 (1e-7°) + `speed` u16 + `accuracy` u8 (дм) + `flags` u8 + `sampledAt` u32.

**Приоритеты: классификация всех десяти типов.** Одна очередь на сторону, три класса. Таблица ниже — **каноническая**: любое изменение класса начинается здесь, а реестр в хребте и `docs/link-queue-v1.md` — производные от неё.

| Класс | Кадры | Правило |
|---|---|---|
| CONTROL (5) | `hello`, `time_sync`, `ack`, `media_command`, `ride_control` | уходит немедленно, вне троттлинга, FIFO внутри класса; фрагменты одного CONTROL-кадра идут подряд. CONTROL **не вытесняется** кадрами других классов; сверх `controlDepth` (32) вход отказывает значением `EnqueueResult.Rejected`, и кадр остаётся у вызывающего |
| EVENT (3) | `notification`, `icon`, `media_metadata` | следующий слот после CONTROL, не чаще одного **логического** сообщения в 500 мс; серия фрагментов занимает одно место; глубина 5 |
| STREAM (2) | `telemetry`, `position` | коалесцируется «последний побеждает», сбрасывается, если ждёт > 2 с; не задерживает старшие классы и не голодает |

`time_sync` — CONTROL, и это не формальность. Это редкий запрос-ответ (раз в 30 с и на реконнекте), а его задержка напрямую кормит RTT, на котором стоят OKR-2 и OKR-5: смещение часов считается по минимальному RTT из четырёх обменов, и лишние 500 мс троттлинга EVENT попали бы прямо в измеряемую величину. CONTROL не троттлится именно поэтому.

**Проверка идентичности вне троттлинга.** Гейт данных `hello → ack` целиком идёт CONTROL-классом, поэтому EVENT-очередь не может его задержать: до получения `ack(ok)` ни один EVENT или STREAM кадр не отправляется вовсе, и очереди EVENT просто нечего переполнять. Криптографического рукопожатия в схеме нет: аутентичность даёт системный bond (ADR-006), а `hello` только сообщает версию и `deviceId`.

**Что делает продюсер при `Rejected`.** Отказ входа — не потеря, а сигнал «очередь полна, кадр остался у тебя». Дальше поведение зависит от типа, и общего «повторить» нет:

| Кадр | Политика продюсера при `Rejected` |
|---|---|
| `ack` | не копить и не досылать из истории: перегенерировать `ack` после разгрузки очереди по текущему состоянию (подтверждение отражает настоящее, а не прошедшее) |
| `ride_control` | повторять по состоянию связи (после нового `Live` или по следующему событию состояния), а не по таймеру |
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
- Приоритеты: тест покрытия — каждый из десяти типов реестра попадает ровно в один класс (5 + 3 + 2); `time_sync` уходит на первом же опросе очереди, не дожидаясь слота EVENT; проверка идентичности `hello → ack` проходит при непустой EVENT-очереди без задержки.
- Граница CONTROL: 33-й кадр при заполненных 32 отвергается `EnqueueResult.Rejected`, стоящие кадры не тронуты; `ack` после отказа перегенерируется по текущему состоянию, а не досылается из истории; повторный `media_command` после отказа не отправляется.
- Журнал сессии на стенде: `telemetry` приходит не реже 1 раза в секунду при 30-минутной поездке (R4).

=== END FILE ===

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

**Версия — в каждом кадре, нулевой байт:** старший ниббл major, младший minor. **v2.0 = `0x20`.** V1 (`0x1x`) не поддерживается: 2026-12-14 из схемы удалены три кадра сопряжения, и это ломающее изменение — старые сборки обязаны получить явное «версии несовместимы», а не разобрать новые байты как старые. Пользователей v1 не было, поэтому мёртвый код совместимости не пишется.

**Правила эволюции схемы:**

| Изменение | Разрешено в пределах major 2 | Как читается старым получателем |
|---|---|---|
| Новый тип кадра | да | отбрасывается как неизвестный |
| Новый бит в `flags` или в `status` | да | игнорируется |
| Новое значение существующего перечислимого поля (`event`, `status`, `command`) | да | трактуется как безопасный дефолт (`event` → `posted`, неизвестный `status` → общий отказ), счётчик `unknown_event` |
| Новое поле в bulk-кадре (в конец) | да, с повышением minor | не читается, длина не ломается |
| Изменение масштаба или смысла существующего поля | нет | — |
| Переиспользование байта/смещения | нет | — |
| Изменение длины фиксированного кадра | нет | — |

Всё, что не влезает в эти правила, — новый major и параллельная поддержка двух версий.

**Правило, из которого выросло `event = call`.** Новый смысл — это новый тип или новое значение существующего перечислимого поля, но не выросший старый кадр. `hello` объявлен ровно в 19 байт и не меняется никогда; `event = call (5)` появился как новое значение уже существующего байта, без изменения длины и раскладки. Так же обязан поступать любой следующий эпик: хотите новое поле в фиксированном кадре — заводите тип.

**Удаление типа — ломающее изменение.** 2026-12-14 из реестра ушли `pair_request` (`0x30`), `pair_reply` (`0x31`) и `pair_proof` (`0x32`) вместе с PIN-церемонией (OQ-14, INV-20, ADR-006). Удаление нельзя сделать аддитивно, поэтому major поднят до 2; номер типа после удаления не переиспользуется.

**Реестр как часть правила.** Схема v2.0 содержит десять типов, и реестр — единственный источник их номеров: `telemetry` `0x01`, `position` `0x02`, `ack` `0x03`, `hello` `0x04`, `time_sync` `0x05`, `notification` `0x10`, `icon` `0x11`, `media_metadata` `0x12`, `media_command` `0x20`, `ride_control` `0x21`. Номер типа выдаётся один раз и не переиспользуется даже после удаления типа — `0x30..0x32` остаются занятыми историей.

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

**Согласование:** `hello` несёт `protoMin`, `protoMax`, роль, битовую маску возможностей, 8-байтный `deviceId` и версию приложения. Эффективная версия — `min(свойMax, чужойMax)` в пределах общего major. Возможности (например, «умею bulk без фрагментации») — биты в `caps`, а не отдельные кадры.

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
- `pair_request`/`pair_reply`/`pair_proof` удалены вместе с PIN-церемонией: реестр v2 — десять типов, `0x30..0x32` заняты историей и не переиспользуются.
- Смена major означает, что `:protocol` не содержит ветки «если v1»: `Version` знает только major 2, а любой кадр `0x1x` даёт `UnsupportedVersion` и состояние «версии несовместимы».

## Verification

- `:protocol:test`: кадр с первым байтом `0x00`, `0x10` (v1) и `0xFF` → `UnsupportedVersion`/`bad_version`, бизнес-логика не вызывается.
- Тест «старый получатель»: декодер v2 читает кадр с выставленным зарезервированным битом и неизвестным типом без исключения.
- Тест «`hello` заморожен»: длина `hello` равна 19 байтам; попытка добавить поле ломает вектор, а не тихо меняет схему.
- Тест «обязательный тип»: без `hello` поток не открывается, состояние «пара не подтверждена» появляется по таймауту.
- Интеграционный тест на стенде: обе сборки — v2, поток идёт; сборка v1 с v2 даёт явное «версии несовместимы» на обеих сторонах и не блокирует экран поездки.
- Тест «несовместимые major»: обе стороны показывают явное состояние, поездка не блокируется.

=== END FILE ===

=== FILE: _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md ===
---
id: ADR-006
title: "Pairing is the Android system bond; the app checks identity and never runs a second ceremony"
status: accepted
date: 2026-12-09
updated: 2026-12-14
deciders: [architect, product owner]
binds: [E01, all]
related: [AD-6, AD-10, ADR-004, ADR-005, ADR-010]
---

# ADR-006 — Pairing is the Android system bond; the app checks identity and never runs a second ceremony

## Context

Исходно здесь была двухступенчатая церемония: системное SC-спаривание с passkey **плюс** приложенческий шестизначный PIN, окно сопряжения на 5 минут, кадры `pair_request`/`pair_reply` с ECDH и PBKDF2 от PIN, долговременный `pairingKey` в Keystore и кадр `pair_proof` с HMAC-тегом на каждую сессию, счётчиком отказов и монотонным `sessionId`.

**Отменено 2026-12-14 (OQ-14, INV-20, R37..R52).** Владелец продукта пересмотрел модель: «как на носимых — нажал и подключилось, дальше само». Причина не в эстетике: на двух реальных телефонах системное сопряжение проходило, а приложения друг друга всё равно не видели, и на руле одновременно висели «ищу» и неработающая кнопка. Второй шестизначный код после системного только путал райдера, а окно и счётчик попыток добавляли состояния, которые никто не проверял.

Отсюда решение уровня безопасности, которое надо записать явно: **единственная аутентификация — системный LE Secure Connections + bond**. Приложение не выводит собственных ключей и не проверяет HMAC. От прежней схемы остаётся только проверка идентичности по фактам, которые даёт ОС (адрес из линка) и сам пир (`deviceId`, записанный в `ANNOUNCE` и прочитанный из `IDENTITY`, — с 2026-12-14 и 0.3.5 без участия нотификаций, см. Decision п. 4).

## Decision

**Сопряжение — это bond, и только он (R37, R38, INV-20).**

1. Характеристики кадров объявлены с `PERMISSION_READ_ENCRYPTED_MITM` / `PERMISSION_WRITE_ENCRYPTED_MITM`: пока линк не зашифрован, ОС отклоняет чтение и запись (INV-12 выполняется структурно). Bond создаётся системным диалогом с шестизначным passkey; **никакого приложенческого PIN, окна сопряжения и счётчика попыток нет.**
2. **Нет `pairingKey` и нет `pair_proof`.** Приложение не выводит долговременный ключ, не хранит его в Keystore и не отправляет доказательство. Ключи сессии живут в стеке Bluetooth и приложению недоступны (INV-6 по построению).
3. **Идентичность проверяется фактами, а не криптографией.** `primary` сверяет адрес BLE-пира из соединения (identity address после bonding; на API, где платформа отдаёт его отдельно, — он, на 26–34 — `getAddress()`, см. AD-011) и `deviceId` пира с записью пары. Несовпадение → статус 5 (peer-identity-mismatch), поток не открывается, состояние «это не та пара». При отсутствии записи она создаётся из текущего bonded-пира после подтверждения райдером; существующая запись парой с другим адресом не перезаписывается (сначала «Забыть пару»).
4. **Идентичность — это GATT read/write, а не нотификация (2026-12-14, 0.3.5).** На двух реальных телефонах 0.3.4 системный bond проходил, а затем **оба** экрана одновременно показывали «не ответил на рукопожатие»: `hello`/`ack` — нотификации характеристики кадров, и после bond переподписка `CCCD` на части стеков не встаёт, поэтому ответов нет ни с одной стороны, и каждая ждёт свой дедлайн. Симметричный таймаут — симптом транспорта, а не логики. Решение: `companion` **пишет** свой `deviceId` в `ANNOUNCE` (`[len:u8][name ≤ 20][deviceId:8][schemaMajor:u8]`), `primary` сверяет его с записью и **отдаёт вердикт значением `IDENTITY`** (`[deviceId:8][status:u8][schemaMajor:u8]`, статусы 0 ok, 1 pending, 4 version-mismatch, 5 peer-identity-mismatch), а `companion` **читает** эту характеристику и проверяет обе половины: статус и `deviceId` против собственной записи. У операции чтения и записи есть колбэк и статус, у нотификации — нет; стек ещё и повторяет операцию сам. Поэтому:
   - идентичность и «подключено» не зависят ни от `hello`, ни от `ack`, ни от подписки на кадры; `hello` остаётся кадром согласования версий в потоке данных и никого не открывает;
   - у каждой GATT-операции (write, read, а также `CCCD`) свой таймаут 5 с и один повтор; истёк — «Не отвечает» с «Повторить»/«Забыть пару», а не бесконечное «проверяем связь»;
   - не вставшая подписка на кадры — отдельное состояние «связь есть, но данные не идут» с кодом причины и повтором подписки, а не «рукопожатие не прошло»;
   - на экране живёт журнал последних 8 событий линка с монотонными миллисекундами и кнопкой «Скопировать журнал»: без него обрыв виден только по догадке.
5. Подписка `CCCD` и запись в характеристики кадров до bond отклоняются ОС — это ожидаемо и не считается ошибкой подключения. После bond линк шифруется, `companion` повторяет подписку; идентичность к этому моменту уже решена записью и чтением.
6. `primary` открывает поток по вердикту шага 4. Дальше связка восстанавливается сама: `autoConnect` к записанному адресу без нажатий (R51, R52), политика — в ADR-010.

**Кто кого ищет и где создаётся bond.** Роли BLE не меняются (`primary` — GATT-сервер и advertiser, `companion` — GATT-клиент), меняется порядок и то, кто показывает результат: **сначала GATT, потом bond**, результат поиска — на `primary`.

1. `primary` поднимает GATT-сервер и рекламу с service UUID и именем устройства, пока живёт foreground-сервис поездки (AD-10). Реклама не несёт данных поездки и не требует bond.
2. «Подключиться» на `companion` (R39) запускает поиск: скан с фильтром по service UUID, прогресс и секунды (R47), таймаут 30 с (R49), «Повторить» после пустого результата (R50), мёртвой кнопки нет (R48). «Подключиться» на `primary` (R40) запускает такой же поиск со своей стороны.
3. Соединение устанавливается **незашифрованным**: `primary` видит нового клиента и показывает «найден телефон на руле: имя, адрес» (R41); тап по устройству вызывает `createBond()` **на стороне `primary`** (R42) — системный passkey появляется на **обоих**, `companion` показывает «ждём подтверждения на основном телефоне» (R43).
4. Подписка `CCCD` и запись в характеристики кадров до bond отклоняются ОС — это ожидаемо и не считается ошибкой подключения. После bond линк шифруется, `companion` повторяет подписку, пишет `ANNOUNCE` и читает `IDENTITY`.
5. `primary` открывает поток по вердикту, записанному в `IDENTITY` (шаг 4 выше). Дальше связка восстанавливается сама: `autoConnect` к записанному адресу без нажатий (R51, R52), политика — в ADR-010.

**Характеристики `announce` и `identity` — единственные, что доступны до/после bond.** `announce` — запись, payload `[len:u8][name:UTF-8 ≤ 20][deviceId:8][schemaMajor:u8]`: имя — материал для экрана, `deviceId` — факт идентичности. Не чаще одной записи в секунду для **не**bonded пира (защита от спама именем); после bond ограничения нет, иначе собственная запись идентичности могла бы быть отклонена из-за имени секундой раньше — ровно тот самодельный тупик, который убирает 0.3.5. `identity` — чтение, `PERMISSION_READ_ENCRYPTED_MITM`, значение `[deviceId:8][status:u8][schemaMajor:u8]`, обновляется каждым объявлением и сменой bond. Ни то, ни другое не кадр `:protocol`: версии кадра у них нет, семантика фиксирована, в реестр кадров они не входят. Имя никогда не участвует в идентичности: после bond оно берётся из объявления только для экрана и очищается при отключении.

**Что мы теряем и что приобретаем.**

| | Без `pair_proof` (принято) | С `pair_proof` (было) |
|---|---|---|
| Чужой bonded-сосед | Блокируется проверкой адреса и `deviceId` против записи; сам bond поток не открывает | Блокировался криптографическим тегом |
| Подмена адреса (MAC spoof, скомпрометированный стек) | Не отличима: адрес — единственный факт от ОС | Тег бы не сошёлся: нужен `pairingKey` |
| Replay сессии | Невозможен: линк живой и зашифрованный, старые кадры вставить некуда | Дополнительно закрывался монотонным `sessionId` |
| Церемония и состояния | Нет PIN, окна 5 минут, счётчика отказов, `sessionId`, Keystore-ключа | 3 кадра, окно, счётчик, персистентный счётчик сессий |
| Отказы | Один: «это не та пара» | Плюс wrong-PIN, replay, window-closed, proof-rejected |

Слабость принята осознанно: адресная проверка опирается на стек ОС, а не на секрет. Для двух личных телефонов, которые райдер сопрягает сам нажатием, это приемлемо, а взамен исчезает класс поломок, который стоил трёх кругов ревью. Если когда-нибудь появится несколько устройств на одну пару или недоверенная ОС, правильный ответ — челлендж от `primary` (его `nonce` в ответе), а не возврат PIN-церемонии; это отдельный ADR.

**Чего мы не делаем:** приложенческий PIN; `pair_request`/`pair_reply`/`pair_proof`; `pairingKey`, ECDH и PBKDF2 в приложении; окно сопряжения и счётчик попыток; автоматический `createBond()` со стороны `companion` (диалог появлялся бы на чужом экране без действия райдера); доверие любому bonded-пиру без проверки идентичности.

**Потеря bond'а.** Если ОС забыла пару (`BOND_NONE`, сброс Bluetooth, перепрошивка), `companion` не сопрягается сам: он показывает «нужно сопряжение» и предлагает действие на `primary` (INV-5). Реклама и скан работают, повторное сопряжение — те же шаги 2–5.

## Alternatives considered

1. **Оставить PIN-церемонию как было.** Отвергнуто 2026-12-14: второй код после системного путает, окно и счётчик добавляют состояния, а на стенде церемония ломалась до её начала.
2. **`pairingKey = HKDF(ECDH(ephP‖ephC), salt = deviceIdP‖deviceIdC, info = "velocompanion/pair/v2")`, `pair_proof` оставить.** Криптографически это второй хендшейк поверх уже зашифрованного линка: свои кадры, состояние, порядок проверок — и он выводит секрет, который ОС уже вывела. Тег защитил бы от подмены адреса, но ценой ровно того класса поломок, который мы убираем. Отложено до реальной угрозы.
3. **`pair_proof` без ключа — эхо идентичности.** Это и есть принятая проверка, только упакованная в кадр; кадр не нужен, `hello` уже несёт `deviceId`, адрес даёт линк.
4. **Доверять любому bonded-пиру без проверки идентичности.** Любой сопряжённый телефон мог бы подписаться на поток поездки. Отвергнуто.
5. **`createBond()` со стороны `companion`.** Системный диалог всплывал бы на `primary` без действия райдера; владелец хочет тап на основном телефоне. Отвергнуто.
6. **Шифровать кадры приложением поверх bond.** 20-байтный бюджет телеметрии не оставляет места тегу (ADR-004), а линк уже зашифрован. Отвергнуто.

## Consequences

- Один код на всю связку — системный. Онбординг: «Подключиться» → найдено → «Сопрячь» на `primary` → системный диалог → данные.
- Из `:protocol` уходят три типа кадров и весь криптографический слой приложения: меньше кода, состояний и тестов. Схема становится major 2, v1 не поддерживается (ADR-005).
- Проект больше не хранит собственных долговременных ключей пары: `AndroidKeyStore` остаётся для будущих секретов (ключ тайл-провайдера и т.п.).
- Проверка идентичности слабее криптографической, и это записано в таблице выше: адрес и `deviceId` — факты от ОС, а не результат математики.
- Реклама и скан живут только вокруг сопряжения и восстановления связи; в установившейся сессии их нет (ADR-010).
- `announce` — единственная незашифрованная поверхность: имя ≤ 20 байт и `deviceId` (8 байт, не секрет), ≤ 1 записи в секунду до bond и без ограничения на bonded пире. Идентичность проверяется не этим значением, а ответом `identity`, который читается только по шифрованному линку.

## Verification

- G3: до bond запись в характеристики кадров и подписка `CCCD` отклоняются ОС; после bond — принимаются, поток идёт.
- Системный диалог passkey появляется на **обоих** устройствах после тапа по найденному устройству на `primary`; приложенческого экрана с PIN нет ни на одном шаге.
- Поиск: `primary` показывает имя и адрес найденного руля (R41); `companion` показывает прогресс и секунды (R47), не показывает мёртвой кнопки (R48), за 30 с без результата даёт явный пустой результат и «Повторить» (R49, R50).
- Идентичность (0.3.5): при bond, уже существующем на старте, `companion` пишет `ANNOUNCE` и читает `IDENTITY` без единой нотификации и доходит до «Подключено»; подключение с чужого адреса или чужой `deviceId` в объявлении → статус 5, поток не открывается, состояние «это не та пара»; чужой schema major → статус 4.
- Отказ или молчание GATT-операции: один повтор внутри 5 с, затем «Не отвечает» с «Повторить» и «Забыть пару»; подписка, не вставшая после подтверждённой идентичности, даёт отдельное «связь есть, но данные не идут» с кодом причины.
- Журнал: на экране последние 8 событий линка (`bond`, `gatt connected`, `services discovered`, `write announce ok/fail`, `read identity ok/fail (code)`, `subscribe ok/fail`, `identity ok/mismatch`, `disconnected (code)`) с монотонными миллисекундами и кнопкой «Скопировать журнал».
- Повторное подключение после перезагрузки обоих: `autoConnect` к записанному адресу, без диалогов, первый кадр в пределах OKR-4.
- Потеря bond'а (`BOND_NONE`) → состояние «нужно сопряжение», автоматического `createBond()` нет.
- В журнале нет ни PIN, ни ключей, ни `deviceId`: событий `pair_proof` и `pairingKey` не существует; есть `bond`, `identity ok/mismatch`, `link_up`, `link_lost`.
- `dumpsys bluetooth_manager` показывает encrypted link; в файлах приложений нет долговременного ключа пары.

=== END FILE ===

=== UNIFIED DIFF: baseline 4ae24990172adb6e67ab88752aa58291fcd8e76c -> working tree ===
diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt
index 6f3e535..1cb02de 100644
--- a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt
+++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt
@@ -99,6 +99,14 @@ abstract class ProtocolPurityTask : DefaultTask() {
             // Асинхронность: в контракте её нет.
             Regex("""\bkotlinx\.coroutines\."""),
             Regex("""\bsuspend\s+fun\b"""),
+            // Приложенческий слой сопряжения удалён в v2 (E01-INV-3, ADR-006):
+            // никакой производной ключа, HMAC или подтверждения пары в :protocol.
+            Regex("""\bcom\.velocompanion\.protocol\.crypto\b"""),
+            Regex("""\bjavax\.crypto\.(KeyAgreement|Mac|SecretKeyFactory|Cipher)\b"""),
+            Regex("""\bjavax\.crypto\.spec\.(PBEKeySpec|SecretKeySpec)\b"""),
+            Regex(
+                """\b(Hkdf[A-Za-z0-9]*|HKDF|PinKdf|PBKDF2|Pbkdf2|Hmac|HMAC|Ecdh[A-Za-z0-9]*|ECDH|KeyConfirmation|PairingKey|pairingKey|PairingTranscript)\b""",
+            ),
         )
 
         /**
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt b/companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt
index fccff24..e324a6d 100644
--- a/companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt
+++ b/companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt
@@ -64,7 +64,7 @@ class NotificationResidentReader(
 
     companion object {
 
-        /** Все значения реестра v1.0: 1 posted, 2 updated, 3 removed, 4 missed_call, 5 call. */
+        /** Все значения реестра v2.0: 1 posted, 2 updated, 3 removed, 4 missed_call, 5 call. */
         val DEFAULT_KNOWN: Set<Int> = setOf(
             NotificationEvent.POSTED,
             NotificationEvent.UPDATED,
diff --git a/companion/src/test/kotlin/com/velocompanion/companion/notifications/NotificationResidentReaderTest.kt b/companion/src/test/kotlin/com/velocompanion/companion/notifications/NotificationResidentReaderTest.kt
index 016e6f0..51afe5b 100644
--- a/companion/src/test/kotlin/com/velocompanion/companion/notifications/NotificationResidentReaderTest.kt
+++ b/companion/src/test/kotlin/com/velocompanion/companion/notifications/NotificationResidentReaderTest.kt
@@ -125,13 +125,14 @@ class NotificationResidentReaderTest {
         const val EVENT_PLACEHOLDER = "ee"
 
         /**
-         * `version 20` (schema v2.0), `type 10` (`notification`), `seq 17`,
+         * `version 20` (schema v2.0), `type 10` (`notification`), `seq 06`,
          * `flags 00`, затем payload: `event`, `verdict 02`, `notifId 3412`,
          * `iconId 07`, `senderLen 06` «Аня», `textLen 0c` «Привет». Кадр
-         * совпадает с golden-вектором `V23` `:protocol` посимвольно, кроме
-         * байта `event`; эталоны переведены на v2 вместе со схемой (ADR-005).
+         * совпадает с golden-вектором `V06` `:protocol` при `event = posted (1)`
+         * и с `V11` при `event = call (5)` посимвольно; в этой копии меняется
+         * только байт `event`.
          */
         const val HEADER_AND_BODY =
-            "20101700ee0234120706d090d0bdd18f0cd09fd180d0b8d0b2d0b5d182"
+            "20100600ee0234120706d090d0bdd18f0cd09fd180d0b8d0b2d0b5d182"
     }
 }
diff --git a/protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt b/protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt
index fc1170a..38ab640 100644
--- a/protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt
+++ b/protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt
@@ -87,6 +87,19 @@ class SchemaRegistryTest {
         assertTrue(text.contains("0x20"), "the document names the v2 wire byte")
     }
 
+    @Test
+    fun `retired type bytes are exactly 0x30 to 0x32 and stay absent`() {
+        val retired = setOf(0x30, 0x31, 0x32)
+        assertEquals(retired, FrameType.RETIRED_CODES, "the retired set is pinned literally")
+        val live = FrameType.entries.map { it.code }.toSet()
+        val rows = registryRows().map { it.code }.toSet()
+        retired.forEach { code ->
+            assertTrue(code !in live, "0x${code.toString(16)} is not a live type")
+            assertTrue(code !in rows, "0x${code.toString(16)} has no registry row")
+            assertEquals(null, FrameType.fromCode(code), "0x${code.toString(16)} never decodes")
+        }
+    }
+
     @Test
     fun `documented truncation fragment and identity rules are present`() {
         val text = readText()
diff --git a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s10-protocol-v2-plan.md b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s10-protocol-v2-plan.md
new file mode 100644
index 0000000..efc7d9c
--- /dev/null
+++ b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s10-protocol-v2-plan.md
@@ -0,0 +1,123 @@
+---
+title: 'Protocol schema v2: ten types without the pairing frames'
+type: feature
+ticket: '10'
+created: '2026-12-16'
+status: built
+baseline_revision: '4ae24990172adb6e67ab88752aa58291fcd8e76c'
+route: full
+route_source: auto
+risk: high
+review: quick
+review_source: pinned
+lenses_ran: []
+review_loop_iteration: 0
+context:
+  - AGENTS.md
+  - _bmad-output/prd-velocompanion/prd-velocompanion.md
+  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
+  - _bmad-output/arch-velocompanion/arch-velocompanion.md
+  - _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
+  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
+  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
+  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
+---
+
+<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">
+
+## Intent
+
+**Traces:** E01-REQ-16, E01-REQ-17, R37, R38; INV-2, INV-20, E01-INV-3
+
+**Problem:** `:protocol` already carries schema v2 from the system-bond pairing work merged at 108f92d — ten types, 17 golden vectors, the three pairing frames and the crypto layer gone — but this ticket's acceptance cut was never planned or verified, and two companion references still name the retired v1 schema (`v1.0` in `NotificationResidentReader`, old vector `V23` in its test). Nothing mechanically guards E01-INV-3 against crypto returning to `:protocol`, and the retired bytes are only checked through the list the test itself supplies.
+
+**Approach:** Keep the working v2 contract unchanged: `SCHEMA-v2.md` stays canonical with ten types and byte `0x20`, the 17 golden vectors stay pinned, and pairing frames plus crypto stay absent. Close the residual gaps — pin `0x30`–`0x32` as retired in the registry test, extend `checkProtocolPurity` to reject crypto imports/tokens, and correct the two stale v1 references in `:companion` without changing notification behaviour. Prove G2/G1 on the JVM and both apps.
+
+## Boundaries & Constraints
+
+**Always:** INV-2 — every frame carries `version` in byte 0 as major/minor nibbles; `0x2x` is accepted, anything else is dropped as `UnsupportedVersion`/`bad_version` before business logic. INV-20 — one pairing ceremony only, the Android system bond; no app PIN, window, attempt counter or pairing frames. E01-INV-3 — no per-frame cipher, no application-level frame encryption, no HKDF/PBKDF2/HMAC/ECDH or key-confirmation code in `:protocol`. Must not change: the four-byte header `version, type, seq, flags`, little-endian fields, fixed sizes (`telemetry`/`position` 20, small ≤20, bulk ≤180, `hello` 19, `ack` 7 with statuses 0..5), fragmentation `attPayload − 6`, and the three queue classes with ten-type membership. `:protocol` imports no `android.*`/`androidx.*`, logger, clock, randomness or journal; `SCHEMA-v1.md` stays history and no code reads it; build only through `gradlew.bat`; versions only in the catalog.
+
+**Never:** do not implement E01 1.7/1.9 or E02 2.6–2.8; do not rework E02 2.5 features; do not add dependencies, bump versions or weaken the purity scanner; do not add a v1 compatibility path or reuse `0x30`–`0x32`; do not edit the ticket or `_bmad-output` beyond this plan; do not commit signing/secret files; never push to `main`.
+
+## I/O & Edge-Case Matrix
+
+| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
+|----|----------|--------------|---------------------------|----------------|
+| E01-REQ-16 | HAPPY_PATH | one fixed input per registry type | byte 0 is `0x20`; `Version(2,0)`; vectors V01–V10 | mismatch fails golden vectors |
+| E01-REQ-16 | FOREIGN_INPUT | v1 frame `0x10`, first byte `0x00`, type `0x7F`, 181-byte bulk | `UnsupportedVersion` + `bad_version`, `UnknownType` + `unknown_type`, `Oversize` + `oversize`; one counter each; no business logic | no throw into callback |
+| E01-REQ-17 | REGISTRY | `SCHEMA-v2.md` + `FrameType` | exactly ten types, codes and sections with matching sizes; no pairing frame; `RETIRED_CODES` is exactly `{0x30,0x31,0x32}` and unknown to the codec | registry test fails on drift |
+| E01-REQ-17 | ADDITIVITY | notification `event` posted 1 vs call 5 | same length and layout; only the event byte differs; call round-trips | V11 + `NotificationEventTest` |
+| R37, R38 | CEREMONY_SEARCH | `:protocol` and both app main sources | no `pair_request`/`pair_reply`/`pair_proof`, `pairingKey`, PIN, code window or attempt counter; both apps compile | grep + full build |
+| INV-20 | PAIRING | app sources | no second pairing ceremony; no deleted payload or crypto references | grep + build |
+| E01-INV-3 | CRYPTO_ABSENT | `:protocol` main sources | no crypto package, imports or tokens; `checkProtocolPurity` rejects injected `android.` and crypto tokens | scanner task fails on violation |
+| INV-2 | VERSION_GATE | any v2 frame; foreign first byte | version byte on every frame; foreign major dropped as `UnsupportedVersion`/`bad_version` | V14/V15; header stays four bytes |
+| INV-2 | FROZEN_SHAPES | `hello`, `ack`, telemetry/position, bulk | 19, 7 (statuses 0..5), 20/20, ≤180 bytes; fragmentation `attPayload − 6` | existing contract tests stay green |
+
+</frozen-after-approval>
+
+## Code Map
+
+- `protocol/SCHEMA-v2.md` — canonical v2 registry already present at baseline: ten rows, `0x20`, retired `0x30..0x32`. Keep; no rewrite.
+- `protocol/SCHEMA-v1.md` — history only; no code reads it. Do not edit.
+- `protocol/src/main/kotlin/com/velocompanion/protocol/` — `Version.kt` (`CURRENT_MAJOR = 2`, `V2_0`, `fromWireByte`), `FrameType.kt` (ten entries, `RETIRED_CODES = {0x30, 0x31, 0x32}`), `FrameCodec.kt` (version check first, `DecodeResult` values and counters), `payload/*.kt` (ten payloads only; no `PairPayload`/`PairProofPayload`, no `crypto/`). Already v2; do not edit unless a test exposes drift.
+- `protocol/src/test/kotlin/com/velocompanion/protocol/` — `GoldenVectors.kt` (V01–V17), `GoldenVectorTest.kt`, `CodecContractTest.kt`, `FragmentationTest.kt`, `Utf8Test.kt`, `SchemaRegistryTest.kt`, `NotificationEventTest.kt`. Add only the explicit retired-bytes assertion in `SchemaRegistryTest`.
+- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt` — `FORBIDDEN` regex table; wired to `check` by `VeloKotlinJvmPlugin.kt`. Extend with crypto rules for E01-INV-3; keep existing android/I/O/clock/random/log/serialization/coroutines rules intact.
+- `companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt` — line 67 comment says registry `v1.0`. Comment-only correction to `v2.0`.
+- `companion/src/test/kotlin/com/velocompanion/companion/notifications/NotificationResidentReaderTest.kt` — `HEADER_AND_BODY` hardcodes a v2 frame with `seq 17` and the comment claims old vector `V23`; align to v2 V06/V11 (`seq 06`) and correct the comment. Behavior untouched.
+- `primary`/`companion/src/main/kotlin/.../ble/FrameQueue.kt` and their tests — already ten-type v2 membership (5 CONTROL + 3 EVENT + 2 STREAM); check only, no edit.
+- `gradle/libs.versions.toml` — no new dependency.
+
+## Tasks & Acceptance
+
+**Execution:**
+- [x] `protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt` — assert `FrameType.RETIRED_CODES == setOf(0x30, 0x31, 0x32)` and that those bytes appear in neither the schema rows nor `FrameType.fromCode` — pin the done-when that retired bytes stay retired.
+- [x] `build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt` — add forbidden pairing-crypto patterns (`com.velocompanion.protocol.crypto`, `javax.crypto.KeyAgreement`/`Mac`/`SecretKeyFactory`/`Cipher`/`PBEKeySpec`/`SecretKeySpec`, and HKDF/PBKDF2/HMAC/ECDH/key-confirmation/pairing-key tokens) — make E01-INV-3 mechanical without weakening existing rules or contradicting ADR-003's allowance of generic `java.security`/`javax.crypto` primitives.
+- [x] `companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt` — correct the stale "реестра v1.0" comment to v2.0 — remove the v1 reference while leaving behavior byte-identical.
+- [x] `companion/src/test/kotlin/com/velocompanion/companion/notifications/NotificationResidentReaderTest.kt` — align the hardcoded frame `seq` with V06/V11 and replace the `V23` comment with V06/V11 — remove the last stale golden-vector reference.
+- [x] Run all verification commands plus the scanner injection check and a clean-checkout build; record results in `Verification` and implementation facts in `Implementation Notes` — G2/G1 proof without a device.
+
+**Acceptance Criteria:**
+- E01-REQ-16: WHEN any of the ten types is encoded from its fixed input, byte 0 shall be `0x20` and decoding shall report `Version(2,0)`.
+- E01-REQ-17: `protocol/SCHEMA-v2.md` and `FrameType` shall expose exactly ten types with matching codes and sizes, no pairing frame, and `0x30`–`0x32` retired.
+- R37: The only pairing ceremony shall be the Android system bond; no pairing frames or app-level crypto shall exist in `:protocol` or either app.
+- R38: No in-app pairing code, code window or attempt counter shall exist; a search of `:protocol` and both apps shall find none of the retired ceremony names in code.
+- INV-2: WHEN a frame arrives with a first byte outside `0x2x`, an unregistered type or an oversized length, the receiver shall drop it as `UnsupportedVersion`, `UnknownType` or `Oversize` with the matching counter, never throw, and never reach business logic.
+- INV-20: The system shall expose exactly one pairing ceremony (the system bond); no `pairingKey` or proof path shall exist.
+- E01-INV-3: `:protocol` shall contain no HKDF/PBKDF2/HMAC/ECDH/key-confirmation implementation or crypto imports, and `checkProtocolPurity` shall fail if such a token or an `android.` import is reintroduced.
+- G2/G1: WHEN `:protocol:test`, `check`, `test`, `lint`, `assembleDebug` and `assembleRelease` run through `gradlew.bat`, all shall be green, the 17 v2 vectors shall pass, and both apps shall compile.
+
+## Implementation Notes
+
+- 2026-12-16 — Baseline is `4ae24990172adb6e67ab88752aa58291fcd8e76c`. Inspection confirmed the v2 runtime contract was already delivered in ancestor commit `108f92d` (`feat(E01): system-bond pairing on protocol v2`): `SCHEMA-v2.md`, ten `FrameType` entries, `CURRENT_MAJOR = 2`, 17 golden vectors, and the deletion of pairing frames and crypto. Runtime bytes, header, sizes, fragmentation and queue classes were left untouched.
+- 2026-12-16 — Residual changes: `SchemaRegistryTest` now pins `RETIRED_CODES` literally to `0x30..0x32` and proves those bytes are absent from enum, rows and decoder; `ProtocolPurityTask` now rejects pairing-crypto packages/classes/tokens (`com.velocompanion.protocol.crypto`, `javax.crypto.KeyAgreement/Mac/SecretKeyFactory/Cipher`, `PBEKeySpec/SecretKeySpec`, HKDF/PBKDF2/HMAC/ECDH/key-confirmation/pairing-key) while keeping ADR-003 generic primitives allowed; companion `NotificationResidentReader` comment corrected v1.0→v2.0; its test frame now uses `seq 06` so it is literally V06/V11 modulo event and cites those v2 vectors instead of removed V23.
+- 2026-12-16 — Matrix audit: E01-REQ-16 rows map to `GoldenVectorTest` V01–V10, `CodecContractTest` first-byte/version tests, V13–V16 and the v1/unknown/oversize tests; E01-REQ-17 rows to `SchemaRegistryTest` (5 tests) and `NotificationEventTest`/V11; INV-2 rows to `CodecContractTest` lengths + `FragmentationTest` + `Utf8Test`; R37/R38, INV-20 and E01-INV-3 rows to the recorded greps, `checkProtocolPurity` and full app builds. All listed tests ran and passed.
+- 2026-12-16 — Observed verification: `:protocol:test --rerun-tasks` = BUILD SUCCESSFUL, 73 tests (17 in `GoldenVectorTest`, 5 in `SchemaRegistryTest`); `:protocol:checkProtocolPurity` = BUILD SUCCESSFUL and failed as expected on injected `android.util.Log` and crypto probes (PurityProbe removed after each); `check` = BUILD SUCCESSFUL (78 tasks); `test` = BUILD SUCCESSFUL; `lint` = BUILD SUCCESSFUL; `assembleDebug` and `assembleRelease` = BUILD SUCCESSFUL. After the `Pbkdf2` guard patch, `.\gradlew.bat check test lint assembleDebug assembleRelease` = BUILD SUCCESSFUL (204 tasks; `:protocol:checkProtocolPurity`, app lint, tests, debug and release assemblies in the graph).
+- 2026-12-16 — Clean checkout (high-risk extra check): a detached `git worktree` at baseline `4ae2499` with the same four source-file diffs applied, `local.properties` copied only for the build and the worktree removed afterwards, ran `.\gradlew.bat assembleDebug assembleRelease test` = BUILD SUCCESSFUL in 19s; both debug and both unsigned release APKs were produced, and `:protocol:test`, `:primary:test`, `:companion:test` ran (some from build cache). No stale removed payload classes kept the build alive.
+- 2026-12-16 — Independent quick lens was not launched: subagents are unavailable at this delegation depth; a standalone prompt with plan, context, instructions and diff inlined was written beside this plan as `story-e01-s10-protocol-v2-plan.quick.md` for a fresh session. Self-review is recorded in `Review Triage Log`; `lenses_ran: []`.
+
+## Review Triage Log
+
+- 2026-12-16 — self-review (quick lens prompt applied by inspection, no subagent):
+  - `low` → patch: the first crypto guard matched `PBKDF2`/`HKDF` but missed camel-case `Pbkdf2`; added it to the forbidden token regex. Evidence: the removed `PinKdf` used PBKDF2 and Kotlin naming can reasonably be `Pbkdf2`; without the token a ported implementation could evade the registry-name guard (generic `javax.crypto` imports remain caught). Re-ran the purity task green and the crypto probe still fails.
+  - `false` — grep hits for `pair_request`/`pair_reply`/`pair_proof` in `FrameType` and `pairingKey`/`PIN`/`window` remarks in `PairingContract` are comments that describe the deleted ceremony; the scanner strips comments, no live code path references them, and `SCHEMA-v1.md` is explicitly kept as history. No ceremony code exists in `:protocol` or either app.
+  - `false` — forbidding specific `javax.crypto` classes could conflict with ADR-003's generic allowance; the guard targets only the deleted pairing primitives (`KeyAgreement`, `Mac`, `SecretKeyFactory`, `Cipher`, PBE/SecretKey specs, crypto package/tokens) and leaves generic `java.security`/`javax.crypto` permission otherwise intact, so E01-INV-3 is enforced without rewriting ADR-003.
+  - `defer` — independent quick-lens subagent: unavailable at this delegation depth; standalone prompt saved beside the plan for a fresh session. No code defect; the orchestration can run it against the branch commit.
+
+## Design Notes
+
+- Baseline already contains the v2 runtime contract in commit 108f92d (`feat(E01): system-bond pairing on protocol v2`), an ancestor of the ticket baseline; the implementation therefore does not recreate it. The plan verifies it and hardens the two residual gaps, keeping the runtime bytes and app behavior unchanged.
+- The purity scanner strips comments and strings before matching, so crypto tokens are searched only where they would be real code. Use word-bounded regexes and keep the existing `android.` rule untouched; an injected `import android.util.Log` must still fail `checkProtocolPurity`.
+- The companion test frame has the same version/type/layout as the v2 golden vectors; changing only its `seq` from `17` to `06` makes it literally V06 (`event = posted`) and V11 (`event = call`) modulo the placeholder event byte, so the comment can state the true vector IDs.
+- Registry retired-byte assertion uses the literal set `0x30..0x32` instead of iterating `FrameType.RETIRED_CODES`, so shrinking the production set can no longer hide a reused byte.
+
+## Verification
+
+**Commands:**
+- `.\gradlew.bat :protocol:test --rerun-tasks` — expected: `BUILD SUCCESSFUL`, 17 v2 vectors executed (including V11, V12, V14–V17), registry and fragmentation tests green.
+- `.\gradlew.bat :protocol:checkProtocolPurity` — expected: `BUILD SUCCESSFUL`; with a temporary injected `android.` import or crypto token, expected failure naming the violation, then revert.
+- `.\gradlew.bat check` — expected: `BUILD SUCCESSFUL` with `:protocol:checkProtocolPurity`, `:protocol:test` and both app checks in the graph.
+- `.\gradlew.bat test` — expected: `BUILD SUCCESSFUL` across `:protocol`, `:primary`, `:companion`.
+- `.\gradlew.bat lint` — expected: `BUILD SUCCESSFUL`.
+- `.\gradlew.bat assembleDebug` and `.\gradlew.bat assembleRelease` — expected: `BUILD SUCCESSFUL`, two APKs each.
+- Greps: `Select-String -Path protocol\src,primary\src,companion\src -Include *.kt` for `pair_request|pair_reply|pair_proof|pairingKey|PairPayload|PairProofPayload|Hkdf|PinKdf|KeyConfirmation|EcdhP256`; expected only explicit "no pairingKey" doc comments/history, no ceremony code. `git grep -nE '^import (android|androidx)\.' -- protocol/src/main` expected empty.
+- Clean checkout: a fresh `git worktree` of the branch commit (with untracked `local.properties` copied only for the build, then removed) runs `gradlew.bat assembleDebug assembleRelease test` — expected green with no stale removed payload classes. Record the exact path/result.

=== END DIFF ===

The change is: a literal retired-bytes assertion in `protocol/src/test/kotlin/com/velocompanion/protocol/SchemaRegistryTest.kt`; new crypto-forbidden regexes in `build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt`; a comment-only v1.0->v2.0 correction in `companion/src/main/kotlin/com/velocompanion/companion/notifications/NotificationResidentReader.kt`; a stale V23 vector comment and `seq 17`->`06` alignment in `companion/src/test/kotlin/com/velocompanion/companion/notifications/NotificationResidentReaderTest.kt`; and the new plan file. The v2 runtime schema, golden vectors, SCHEMA-v2.md and pairing removal were already present in the baseline at commit 108f92d and are verified by this story rather than recreated.

Trace each acceptance criterion in the plan's frozen block and each row of its I/O & Edge-Case Matrix against the code, tests and verification evidence. Pay particular attention to:

- The protocol schema v2 contract: ten registry types, byte 0 `0x20`, retired `0x30`–`0x32`, 17 golden vectors, v1 rejection, and the absence of pairing frames and crypto.
- Whether the new purity rules catch pairing crypto without contradicting ADR-003's allowance of generic `java.security`/`javax.crypto` primitives or breaking the existing `android.` rule.
- Whether the companion notification reader frame still matches v2 V06/V11 with only the event byte varying, and that no E02 2.5 behaviour was reworked.
- Scope: no E01 1.7/1.9 or E02 2.6–2.8 work, no dependency or version changes, no schema/layout changes beyond verification.

Report unmet requirements, invariants, OKR measurement checks, or legacy acceptance criteria (citing traced IDs when present), broken rules, and bugs. Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list of findings only — no severity, priority, or ranking.

Review by inspection only. Do not modify code, run builds or tests, or invoke quality gates. Do not invoke any skill, and do not spawn subagents of your own — you are the reviewer. Return your findings as text in your final message; do not route them through any findings-reporting tool the host may offer.

