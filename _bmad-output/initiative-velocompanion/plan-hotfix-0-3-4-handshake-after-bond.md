---
title: 'Hotfix 0.3.4: the handshake starts when the pair is ready, and forget really forgets'
type: bugfix
ticket: ''
created: '2026-12-14'
status: built
baseline_revision: 'f55447fa36190d58814d1a659bc8b3b0b16f523a'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: ["quick"]
review_loop_iteration: 1
context:
  - AGENTS.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-frame-contract-and-schema-versioning.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** R37, R38, R43, R50, E01-REQ-41, E01-REQ-42, E01-REQ-43, INV-5, INV-12, INV-20

**Problem:** On two real phones (0.3.3) the system passkey is confirmed on both
ends and then nothing happens: `hello` is only sent on the transition to
`LinkState.Live`, but GATT is up before the bond, so a link that is already live
never produces a second event and neither `hello` leaves. Both ends wait forever;
a restart shows "связь есть, рукопожатие не прошло" again, "Забыть пару" starts a
fresh handshake on the live link and lands in the same six-second dead end, and
the screen never shows that anything is in progress.

**Approach:** Treat the OS bond as the second trigger: on `BOND_BONDED` (and on an
existing bond at connect) re-subscribe the frame `CCCD`, arm the handshake
deadline at once and send `hello` if the link is live — exactly one `hello` per
attempt, repeats only through `HelloRateLimiter`, the six-second deadline counted
from the actual send. "Забыть пару" stops being a retry: it closes the link,
clears every wait and returns to `Idle`, and only the rider's tap starts again.
The wait shows «Сопряжено. Проверяем связь… N с» with a spinner and the
diagnostics block gains a «Рукопожатие» row. Success signal: on the emulator both
pairing screens show the progress line with its seconds, then either «Подключено»
or «Не отвечает» with «Повторить» and «Забыть пару», and the JVM suite proves
`hello` after bond on an already-live link, the `CCCD` re-subscription, and
`forgetPair()` → `Idle` with nothing starting by itself in ten seconds.

## Boundaries & Constraints

**Always:** INV-5 (states and one action, never a dialog or a blocked ride
screen); INV-12 and ADR-006 (bond semantics, GATT-before-bond, no app-level key,
the record format is untouched); INV-20 (the address stays an identity check);
ADR-005 (`hello` at most once per peer per five seconds through
`HelloRateLimiter`); ADR-011 (`Build.VERSION` only in `platform/`); Russian
rider-facing text without jargon; every new pure file under `pairing/`, `link/` or
`platform/` is registered in `AppCopyParity`.

**Never:** no new blocking dialog, toast or overlay; no `createBond()` on the
companion; no auto-reconnect after "Забыть пару" (that is story 5); no frame
schema, `:protocol` or record-format change; no version bump (the release is the
human's); no rework of the scan/advertise policy of hotfix 0.3.1; no dependency
added.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| R43 | bond completes while the link is already live | `BOND_BONDED`, `linkLive = true`, handshake not yet in flight | `CCCD` re-written, one `hello` leaves, deadline counted from that send | repeat stays with the limiter; no second `hello` |
| R43 | bond completes before the subscription | `BOND_BONDED`, descriptor not yet known | subscription deferred until services are discovered, then written once and `Live` sends `hello` | deferred once, never dropped |
| R43 | reconnect to an already bonded peer | connect, `bond = BONDED` at first report | subscribe, `Live`, `hello` — no second pairing, no second `hello` | same attempt guard |
| R43 | link is live, bond is missing | `Live` before any bond | `hello` goes out on `Live` as today | — |
| R43 | peer stays silent after the bond | no `hello`, no `ack` for 6 s | `NoResponse`, screen «Не отвечает», buttons «Повторить» and «Забыть пару» | spinner gone, no loop |
| R50 | forget on a live link | `forgetPair()` | record cleared, link closed, all waits cancelled, `Idle`, step «Подключиться», zero frames sent | nothing starts for 10 s |
| INV-5 | handshake in flight | `Bonded` + armed deadline | «Сопряжено. Проверяем связь… N с» with `CircularProgressIndicator`, seconds grow | seconds are `null` in every error state |
| INV-5 | diagnostics opened | any pairing state | «Рукопожатие» row: `hello отправлен N раз`, `ack`, `bond`, `подписка на кадры` | collapsed block, one small row |

</frozen-after-approval>

## Code Map

- `companion/.../pairing/PairingClient.kt` — `onLinkLive:216` is the only handshake
  trigger; `startHandshake:452` resets the deadline; `forgetPair:312` starts a new
  handshake on a live link; `onTick:258` counts from `helloSentAtMillis` only;
  `linkLive:82` is set on `Live` and only reset in `onLinkLost`.
- `primary/.../pairing/PairingCoordinator.kt` — the mirror: `onLinkLive:232`,
  `startHandshake:267`, `forgetPair:322`, `onTick:244`; `peerBonded:73` is the
  only fact that lets `onPeerHello:334` write a record.
- `companion/.../link/BleCompanionTransport.kt` — `bondReceiver:384` re-subscribes
  on `BOND_BONDED` but silently returns when the descriptor is not known yet and
  ignores a refused `writeDescriptor`; `onDescriptorWrite:337` is the only place
  that becomes `Live`.
- `primary/.../link/BlePrimaryTransport.kt` — `Live` only from the peer's `CCCD`
  write (`onDescriptorWriteRequest:415`); `bondReceiver:142` publishes the bond
  and nothing else.
- `*/app/*Graph.kt` — `link.state` → `onLinkLive`, `link.bond` → `onBondChanged`
  and nothing else; `forgetPair` enqueues the model's frames
  (`CompanionPairingGraph:181`, `PrimaryPairingGraph:175`).
- `companion/.../onboarding/CompanionOnboarding.kt` — `CompanionNotice.Bonded`,
  `buttonsFor:412`, `noticeFor:485`, `searchingSeconds:366`, `Ready:248`.
- `primary/.../pairing/PrimaryPairingScreen.kt` — `PairingNotice.CheckingIdentity`,
  `buttonsFor:423` (Retry is not offered at `Bond`), `Ready:219`.
- `companion/.../ui/CompanionActivity.kt`, `primary/.../ui/PrimaryActivity.kt` —
  the composables, `noticeText`, `DiagnosticsBlock`; the demo extra lives only on
  the companion today (`OnboardingDemo`, `DebugOnboardingScenario`).
- `build-logic/.../AppCopyParity.kt` — every new `.kt` under `pairing/`, `link/`
  or `platform/` must be listed in `PRIMARY_ONLY`/`COMPANION_ONLY`.

## Tasks & Acceptance

**Execution:**
- [x] `companion/.../pairing/PairingClient.kt` — `onBondReady(now)` arms the
      handshake (a deferred `Live` later sends, an in-flight attempt is not
      restarted), `hello` exactly once per attempt, deadline from the send or
      from the bond when nothing was sent, `helloSendCount`/`isLinkLive`/
      `handshakeSeconds`, and `forgetPair()` → `Idle` with no frames.
- [x] `primary/.../pairing/PairingCoordinator.kt` — the same contract on the
      server side plus `restartHandshake(now)` for «Повторить» on a live link.
- [x] `companion/.../link/BondSubscription.kt` (new, registered) — which bond event
      needs a `CCCD` write, as a pure value the JVM can check.
- [x] `companion/.../link/BleCompanionTransport.kt` — use it, defer a subscription
      that arrives before service discovery, retry a refused `writeDescriptor`
      once, and never treat a failed write as a silent success.
- [x] `*/app/*Graph.kt` — collect `link.bond` into `onBondReady`, and make
      `forgetPair()` close the link, cancel the watcher and the deadline, and open
      nothing.
- [x] `companion/.../onboarding/CompanionOnboarding.kt`,
      `primary/.../pairing/PrimaryPairingScreen.kt` — `handshakeSeconds` input,
      `Ready.handshakeInProgress`, seconds in the checking notice, «Повторить» and
      «Забыть пару» after the deadline, the `handshake` diagnostics facts.
- [x] `*/ui/*Activity.kt` — spinner + seconds line, no spinner in error states,
      the «Рукопожатие» diagnostics row; a debug scenario on `primary` too.
- [x] `*/res/values/strings.xml` — the progress text with seconds, «Не отвечает»,
      the diagnostics labels; Russian, no jargon.
- [x] Tests: `PairingClientTest`, `PairingCoordinatorTest`, `BondSubscriptionTest`,
      `CompanionOnboardingTest`, `PrimaryPairingScreenTest`, demo scenario parity.

**Acceptance Criteria:**
- R43: WHEN the OS reports `BOND_BONDED` on an already-live link, the app shall
  re-subscribe the frame characteristic and send exactly one `hello`.
- R43: WHEN the bond is reported before service discovery, the subscription shall
  happen once discovery completes, not be dropped.
- R43: WHEN no `hello` or `ack` arrives within six seconds of the handshake
  starting, the screen shall show «Не отвечает» with «Повторить» and «Забыть пару».
- R50: WHEN the rider taps «Забыть пару», the record shall be gone, the link
  closed, the state `Idle`, and no frame shall be sent within ten seconds.
- INV-5: WHILE `hello` is unanswered, the screen shall show a spinner and growing
  seconds, and both shall disappear in every error state.
- INV-5: the diagnostics block shall name how many `hello` were sent, whether the
  handshake was answered, whether the bond exists and whether the frame
  subscription exists.

## Implementation Notes

- 2026-12-14: the trigger is now a pair — `onLinkLive` and `onBondReady` — with
  one guard (`helloSentAtMillis != null`) between them. On the companion a bond
  that arrives before the subscription arms the deadline without sending; the
  following `Live` sends the one `hello`. On the primary the same shape, with
  `Live` coming from the peer's `CCCD` write.
- 2026-12-14: the primary used to ignore a second valid `hello` once
  `identityConfirmed` was set; with Retry repeating the handshake that silence
  was a six-second loop, so every valid `hello` is answered with `ack(ok)` now.
- 2026-12-14: «Повторить» on the primary used to run the Connect path, which
  restarted the search window over a live link and changed nothing. It now
  repeats the handshake on a live link (`restartHandshake`) and reopens the radio
  only when there is no link.
- 2026-12-14: `forgetPair()` no longer returns frames: both graphs clear the
  record, close the transport, cancel the watcher and the handshake clock, and
  set `_linkStage` to `Closed`. On the primary `searchOpen` goes false, so the
  advertising policy of AD-10 cannot restart the radio by itself.
- 2026-12-14: the 「Рукопожатие」 text is assembled in the model, not in the
  composable, so the plural («1 раз / 2 раза / 5 раз») and the four values are
  JVM-testable. `diagnostics` stays a per-app type pair; the two are already
  duplicated by design and not part of `checkAppCopyParity`.
- 2026-12-14: the primary had no debug scenario, so its progress and error states
  could not be photographed at all. Added `PairingDemo` (main) plus
  `DebugPairingScenario`/`DebugPairingInitializer` (debug) and a debug manifest
  provider, mirroring the companion's wiring. `pairing/PairingDemo.kt` is
  registered in `PRIMARY_ONLY`.

## Plan Change Log

## Review Triage Log

Headless run at delegation depth 0: reviewer subagents cannot be launched, so the
quick lens was run inline against the staged diff (`git diff` since `f55447f`,
untracked files included). Every finding below was found during that pass and
inside `## Verification`, and each was fixed before this entry was written.

| # | Finding | Verdict | Route | Evidence / action |
|---|---------|---------|-------|-------------------|
| 1 | `BleCompanionTransport.onDescriptorWrite` reported `GATT_INSUFFICIENT_ENCRYPTION` and only refreshed the bond state; a stack that reports "not encrypted" together with "bonded" never wrote the `CCCD` again, so no `Live` and no `hello` | medium | patch | The branch now re-runs `applyBond(bond)` with the freshly read bond, which subscribes when the descriptor is known and does nothing pre-bond |
| 2 | `PairingClient.onBondReady` relied on `onBondChanged` having run first to leave `WaitingForBond`; a caller that reached it first (or a future one) sent `hello` while the screen still said "waiting" | low | patch | `onBondReady` moves `WaitingForBond` → `Bonded` itself; one JVM test (`a bond before the subscription…`) fails without it |
| 3 | `PairingClientTest` kept an import that no test used after the forget tests were rewritten | low | patch | `assertNotEquals` removed |

## Design Notes

**Why the bond arms the deadline even before `hello` can leave.** The companion
cannot write the encrypted `CCCD` before the bond, and the primary can only send
on a live link; a deadline that waited for the send would hide exactly the stall
the rider reported. So the attempt clock starts at the bond, and the actual send
re-bases it:

```kotlin
fun onBondReady(now: Long): List<Frame> = beginHandshake(now) // arms, sends only if linkLive
private fun startHandshake(now: Long): List<Frame> {           // the one real send
    handshakeStartedAtMillis = now; helloSentAtMillis = now; helloSendCount++
    return listOf(helloFrame())
}
```

**Why "one hello per attempt" is a guard, not a counter.** `Live` and
`BOND_BONDED` arrive in both orders on real phones. The single rule —
`if (helloSentAtMillis != null) return emptyList()` — makes the second event a
no-op instead of a duplicate frame the limiter would refuse anyway.

**Why "forget" closes the link.** Restarting the handshake over a stale link kept
the diagnosis that forget was supposed to clear. Closing it puts both screens back
at step 3 and leaves the next move to the rider, which is also what makes the
button visibly do something.

## Verification

**Commands:**
- `gradlew.bat check` — PASS (platform guard, app-copy parity, lint on both apps).
- `gradlew.bat test` — PASS: companion 270, primary 101, protocol 72 — 443 tests,
  0 failures (baseline 423; the three rewritten forget tests were replaced by the
  new semantics, none dropped).
- `gradlew.bat assembleDebug assembleRelease` — PASS.
- `gradlew.bat lint` — PASS, `lint-results-debug.txt`: «No issues found» in both
  apps.
- `adb install -r` both debug APKs on `emulator-5554` — PASS.

**Screenshots** (both screens, demo scenarios, no radio on the emulator):
- `companion-handshake-progress.png`, `primary-handshake-progress.png` —
  «Сопряжено. Проверяем связь… 3 с» with the spinner.
- `companion-handshake-no-response.png`, `primary-handshake-no-response.png` —
  «Не отвечает: …» with «Повторить» and «Забыть пару», no spinner.
- `companion-diagnostics-handshake.png`, `primary-diagnostics-handshake.png` —
  the expanded «Диагностика» block with
  «Рукопожатие: hello отправлен 2 раза · ack нет · bond: есть · подписка на кадры: есть».
  All six live in
  `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/screenshots/`.
