---
title: 'Hotfix 0.3.5: identity is a GATT read and write, never a notification'
type: bugfix
ticket: ''
created: '2026-12-14'
status: built
baseline_revision: '668cb940222608f7d39198f97fd09dcef8cf846a'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: ["quick"]
review_loop_iteration: 1
context:
  - AGENTS.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** R37, R38, R43, R50, E01-REQ-41, E01-REQ-42, E01-REQ-43, INV-5, INV-12, INV-20

**Problem:** On two real phones (0.3.4) the system bond is confirmed on both ends
and then **both** screens show «не ответил на рукопожатие» at the same moment.
A symmetric timeout means the wait is not the bug: the transport is. Identity
hangs on the frame `CCCD` — after a bond some stacks never re-establish the
subscription, `ack` is never delivered, and each side waits out its own
deadline. The screen shows no evidence of where it broke.

**Approach:** identity becomes ordinary GATT reads and writes, which have
per-operation callbacks and system retries: `companion` writes its `deviceId`
into `ANNOUNCE`, then reads `IDENTITY` (`deviceId:8 | status:u8 | schemaMajor:u8`)
and compares it with the record; `primary` computes that status from the written
`deviceId` and serves it from the characteristic. Frames keep flowing over
notifications, but connecting no longer depends on them: a missing subscription
is its own state («связь есть, но данные не идут»), never «рукопожатие не
прошло». Every GATT operation gets 5 s and one retry; the screen keeps the last
8 events of the link with monotonic milliseconds and a «Скопировать журнал»
button. Success signal: on two phones, bond → «Подключено» without any
notification; the JVM suite proves bond-at-start → announce → identity →
connected, a foreign `deviceId` → mismatch with no data, a refused write/read →
«Не отвечает» with Retry, and a failed subscription → the data state.

## Boundaries & Constraints

**Always:** INV-5 (a state and one action, never a dialog over the ride screen,
never a dead button); INV-12 and ADR-006 (bond is the only authentication, GATT
before bond, no app-level key, record format untouched, `announce` carries no
secret); INV-20 (BLE address stays an identity check); ADR-005 (`hello` stays a
`hello` in the data stream, restamped only for schema negotiation); ADR-003
(`:protocol` stays pure, no Android and no coroutines); ADR-011 (`Build.VERSION`
only under `platform/`); Russian rider-facing text without jargon; every new
`.kt` under `pairing/`, `link/` or `platform/` is registered in
`AppCopyParity`, mirrors byte for byte (`package` line aside) and is written
without BOM; the event log is capped at 8 entries and holds no secrets.

**Never:** no new blocking dialog, toast or overlay; no `createBond()` on the
companion; no frame-schema change (`:protocol` untouched) and no new frame type;
no record-format change; no version bump (the release is the human's); no
rework of the scan/advertise policy of 0.3.1; no notification-dependent
handshake deadline anywhere; no dependency added; PRD untouched.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| R43 | bond exists at connect | GATT up, `BOND_BONDED` at once | write `ANNOUNCE` → read `IDENTITY` → `Connected`, record written if none | op retried once, then «Не отвечает» |
| R43 | bond completes after connect | pre-bond name write, then `BOND_BONDED` | `ANNOUNCE` re-written with identity, `IDENTITY` read, `Connected` | same 5 s window |
| INV-20 | foreign `deviceId` in the record | record holds another `deviceId` | status 5, `IdentityMismatch`, record kept, no data frame | gate stays closed |
| ADR-005 | other schema major | `schemaMajor != 2` in `ANNOUNCE`/`IDENTITY` | status 4, `VersionMismatch` | no record written |
| R43 | write or read refused | GATT failure status | one retry, then `NoResponse` with «Повторить»/«Забыть пару» | event `... fail (<code>)` |
| R43 | operation never answers | no callback inside 5 s | one retry, then `NoResponse` | spinner gone |
| INV-5 | subscription did not come up | identity ok, `CCCD` refused/absent | `LinkUpNoData` with the code and «Повторить подписку» | never «рукопожатие не прошло» |
| INV-5 | diagnostics opened | any state | last 8 events with monotonic ms, «Скопировать журнал» | text copied, no dialog |

</frozen-after-approval>

## Code Map

- `companion/.../pairing/PairingClient.kt` — identity machine to rewrite:
  `onPeerFound:191`, `onBondReady:286`, `onLinkLive:257`, `onTick:345`,
  `onPeerHello:420`, `onAck:461`, `openLink:505`, `startHandshake:547`. Identity
  leaves `hello`/`ack`; keep `helloFrame`/`onFrame` for schema only.
- `primary/.../pairing/PairingCoordinator.kt` — `onPeerHello:452` writes the
  record and sets `Connected`; that moves to `onPeerAnnounce`; `onTick:351`
  becomes the identity deadline; add `identityValue()`/`onPeerBond`.
- `companion/.../link/BleCompanionTransport.kt` — `onServicesDiscovered:318`,
  `onDescriptorWrite:345`, `bondReceiver:401`, `applyBond:516`,
  `writeSubscription:538`, `startAnnouncing:456`, `writeOne:577`: add the
  `IDENTITY`/`ANNOUNCE` op queue, the read callback, `subscribed` +
  `subscriptionFailure` flows, and the event log.
- `primary/.../link/BlePrimaryTransport.kt` — `buildService:274` (no `IDENTITY`
  yet, `ANNOUNCE` is no-response), `onCharacteristicReadRequest:372`,
  `onCharacteristicWriteRequest:393`, `bondReceiver:142`,
  `onDescriptorWriteRequest:415`: add `IDENTITY` (read, encrypted), decode the
  announced `deviceId`, serve the computed status, log events.
- `companion/.../app/CompanionPairingGraph.kt` / `primary/.../app/PrimaryPairingGraph.kt`
  — `openLink:259`/`openLink:305` collectors: add the op results, the identity
  ticker, subscription facts, the shared `LinkEventLog`.
- `companion/.../onboarding/CompanionOnboarding.kt` (`CompanionNotice`,
  `buttonsFor:481`, `currentStep:457`, `DiagnosticHandshake:99`) and
  `primary/.../pairing/PrimaryPairingScreen.kt` (same at `:203`, `:493`,
  `:414`, `:89`) — notices, actions, diagnostics facts.
- `companion/.../ui/CompanionActivity.kt` (`DiagnosticsBlock:405`) and
  `primary/.../ui/PrimaryActivity.kt` (`DiagnosticsBlock:376`) — event list and
  the copy button; demo plumbing at `EXTRA_DEMO`.
- `build-logic/.../AppCopyParity.kt` — register `pairing/IdentityContract.kt`
  and `link/LinkEventLog.kt` in `PAIRS`; `primary/link` role file stays declared.
- Do not touch: `:protocol`, `ble/FrameTransport.kt`, `FrameQueue.kt`,
  `PeerSelector`, `ScanThrottle`, `BondSubscription`, the record format, the
  search window, advertising policy.

## Tasks & Acceptance

**Execution:**
- [x] `pairing/IdentityContract.kt` (new, mirrored) — `IDENTITY` value codec
      (`deviceId:8|status:u8|schemaMajor:u8`), `ANNOUNCE` payload codec
      (`[len][name][deviceId:8][schemaMajor]`), statuses 0/1/4/5, pure verdicts
      against `PairingRecord`, and `IdentityStep` (`WriteAnnounce`/`ReadIdentity`).
- [x] `link/LinkEventLog.kt` (new, mirrored) — ring of 8 `(ms, text)` lines,
      `record`, `lines`, `text`, event names exactly as the rider sees them.
- [x] `link/LinkUuids.kt` — add `IDENTITY` UUID and document the new payloads.
- [x] `pairing/PairingContract.kt` — replace the hello deadline with
      `identityOpTimeoutMillis = 5_000` and `identityOpRetries = 1`.
- [x] `PairingClient` / `PairingCoordinator` — identity from read/write only;
  `CheckingIdentity` and `LinkUpNoData` states; deadline on the operation, not
  on a notification.
- [x] Both transports — serve/read `IDENTITY`, write `ANNOUNCE` with the
  `deviceId`, publish subscription facts, log events.
- [x] Both graphs — drive the steps, tick the deadline, feed subscription
  facts, expose the journal.
- [x] Both UI models/activities/strings — «Проверяем связь… N с»,
  «Связь есть, но данные не идут», journal list, «Скопировать журнал»,
  «Повторить подписку»; demo scenarios `no_data`, `events`, `connected`.
- [x] Tests — `PairingClientTest`, `PairingCoordinatorTest` (identity paths),
  new `IdentityContractTest`, new `LinkEventLogTest`, `CompanionOnboardingTest`,
  `PrimaryPairingScreenTest`, both `PairingFakes`.
- [x] `ADR-006` + arch spine AD-6 + the four diagnostics strings in both apps.

**Acceptance Criteria:**
- R43: WHEN the phones are already bonded at connect, the companion shall write
  `ANNOUNCE` and read `IDENTITY` and reach «Подключено» without any notification.
- R43: WHEN a GATT write or read neither succeeds nor fails within 5 seconds,
  the app shall retry it once and then show «Не отвечает» with Retry and Forget.
- INV-20: WHEN `IDENTITY.deviceId` or `ANNOUNCE.deviceId` is not in the record,
  the app shall show the stranger state and send no data frame.
- INV-5: WHILE identity is confirmed but the frame subscription is not, the
  screen shall say «связь есть, но данные не идут» and offer to retry it.
- INV-5: the diagnostics block shall list the last 8 link events with
  monotonic milliseconds and copy them to the clipboard on one tap.

## Implementation Notes

- 2026-12-14: identity moved off the frame characteristic in one step on both
  ends. `hello`/`ack` stay in the code for schema negotiation in the data stream
  and are answered with the verdict, but nothing about identity or "connected"
  reads them any more; `helloFrame()` is sent once per link on `Live` only after
  the verdict, so it is never a gate either.
- 2026-12-14: the announce payload grew from `[len][name]` to
  `[len][name][deviceId:8][schemaMajor:u8]`. A 0.3.4-shaped announce decodes to
  `null` and `primary` answers it with status 4 (version mismatch) instead of
  guessing who wrote it — a mixed-version pair is incompatible on purpose.
- 2026-12-14: the one-write-per-second announce limit now applies only to a peer
  that is **not** bonded. Without that, the bonded peer's identity write could be
  refused because its pre-bond name write was 300 ms earlier — a self-inflicted
  stall of exactly the kind this hotfix removes. Recorded in ADR-006.
- 2026-12-14: `primary` serves identity from the GATT callback synchronously
  (`IdentityAuthority` installed by the graph), because the client's read follows
  its write immediately and a coroutine hop would answer the first read with a
  stale `PENDING`.
- 2026-12-14: the companion transport waits for `ANNOUNCE`/`IDENTITY` to appear
  (40 × 50 ms) before the first operation: the peer is reported on connection and
  discovery finishes right after, so the first write otherwise raced discovery
  and burned the retry budget into a false «Не отвечает».
- 2026-12-14: the subscription failure code is stored before the `subscribed`
  flag, so the graph's collector cannot read `false` with no reason and lose the
  code the data state is supposed to show.
- 2026-12-14: the event log is one instance per graph, shared by the transport and
  the pairing machine (`@Synchronized` ring of 8). `primary` has no
  `services discovered` event because a GATT server does not discover.

## Plan Change Log

## Review Triage Log

Headless run at delegation depth 0: reviewer subagents cannot be launched, so the
quick lens was run inline against the staged diff (`git diff` since `668cb94`,
untracked files included, written to `%TEMP%\velo-identity-diff.txt`). Every
finding below was found during that pass and inside `## Verification`; each was
fixed before this entry was written.

| # | Finding | Verdict | Route | Evidence / action |
|---|---------|---------|-------|-------------------|
| 1 | `BleCompanionTransport` set `_subscribed = false` before `_subscriptionFailure = status`; the graph's collector reads both when the flag changes, so a refused `CCCD` could reach the model with no code and the data state would say «связь есть, но данные не идут» without the reason the rider needs | medium | patch | The code is now written first, then the flag; the state keeps its `(код 133)` on the screen |
| 2 | The identity exchange could start before service discovery finished (the peer is reported in `onConnectionStateChange`, discovery runs after), so the first `ANNOUNCE` write saw a null characteristic, returned `GATT_FAILURE`, consumed the single retry and produced a false «Не отвечает» | high | patch | `identityLoop` now waits for both characteristics inside the operation window (40 × 50 ms), and only then performs the step; a stack that never discovers them still fails into the retry path |
| 3 | `LinkEvent.log` built `"write announce ${state()}$codeSuffix()"`, which Kotlin reads as the property `codeSuffix` followed by `()`; the code never reached the line | low | patch | Found by `LinkEventLogTest` before the review pass; interpolated as `"${codeSuffix()}"` in the canonical file and mirrored |

## Design Notes

**Why a read is better than a notification here.** A notification delivery is
fire-and-forget for the sender: if the peer's `CCCD` is missing, the bytes go
nowhere and nothing on either side learns it. A GATT read has a callback with a
status, the stack retries it internally, and the value is stored by the server,
so it can be read again. The decision, in one line: **identity is a GATT
read/write, not a notification, because a lost subscription must not be
indistinguishable from a silent peer.**

**Frame ownership.** `primary` owns the value: `ANNOUNCE` carries the facts,
`IDENTITY` carries the verdict. `companion` never computes the status it is
judged by, and never trusts a status alone — it re-checks `deviceId` against its
own record, so a wrong server cannot talk it into a pair.

**One clock for every operation.** `identityOpTimeoutMillis` covers the write,
the read and the subscription; the retry is emitted from the model, not from a
transport callback, so a stack that never calls back is still handled in the
JVM tests with a fake clock.

## Verification

**Commands:**
- `gradlew.bat test` — PASS: 471 tests, 0 failures (companion 291, primary 108,
  protocol 72; baseline 443 — 28 new tests, none dropped).
- `gradlew.bat check` — PASS, including `checkPlatformGuard` and
  `checkAppCopyParity` (`IdentityContract.kt` and `LinkEventLog.kt` are mirrored
  byte for byte).
- `gradlew.bat assembleDebug` and `gradlew.bat assembleRelease` — PASS.
- `gradlew.bat lint` — PASS, `lint-results-debug.txt`: «No issues found.» in both
  apps.
- `adb install -r` both debug APKs on `emulator-5554` — PASS.

**Manual checks:**
- Demo scenarios on `emulator-5554` (`am start --es demo …`), screenshots in
  `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/screenshots/`:
  - `companion-event-log.png`, `primary-event-log.png` — expanded «Диагностика»
    with the «Identity» row and the eight journal lines (`bond`, `gatt connected`,
    `services discovered`, `write announce ok`, `read identity ok`,
    `subscribe ok`, `identity ok`) plus «Скопировать журнал».
  - `companion-link-up-no-data.png`, `primary-link-up-no-data.png` — «Связь есть,
    но данные не идут… (код 133)» with «Повторить подписку» on the bars and
    «Повторить» on the pocket phone; no «рукопожатие не прошло».
  - `companion-identity-connected.png` — «Подключено: Pixel 9», every step done.
- Not verified on two physical phones (none attached): the radio path is covered
  by the JVM suite and the transport code by inspection only.
