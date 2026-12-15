---
title: 'Hotfix 0.3.5: frame subscription retries itself and the screen stops claiming data'
type: bugfix
ticket: ''
created: '2026-12-15'
status: built
baseline_revision: 'cbaada80f4a4391f54cf7c453578037209b1b35f'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: ["quick"]
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s05-auto-connect.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** On real phones running 0.3.5 the bond and identity check pass, but the frame `CCCD` subscription does not take on the first write; the rider has to tap «Повторить подписку» (or reconnect) to get data, and the screen shows the data error while step 6 «Подключено» still reads as finished.

**Approach:** after a confirmed identity the companion retries the frame `CCCD` write by itself with a bounded backoff (500 ms, 1 s, 2 s, 3 s, at most four attempts, inside 8 s), only on the same live link and only with a bond; the server records the subscription and its removal in `onDescriptorWriteRequest` and the pairing state reacts at once; both pairing screens gain a separate «Данные идут» step that closes only on the subscription, so «Подключено» never claims data while `LinkUpNoData` is shown.

**Success signal:** on two phones, after identity, a missed first `CCCD` write becomes a subscription without any tap; both screens show «Данные идут» as the open step while data is missing, and the manual «Повторить подписку» remains after the automatic attempts run out.

## Boundaries & Constraints

**Always:** INV-5 (one state and one action, no dialog over the screen, no dead button); INV-12 and ADR-006 (the bond is the only authentication, `CCCD` is written only with a bond, no key or secret); identity read/write, its 5 s windows, its one retry and the event journal stay exactly as they are; ADR-011 (`Build.VERSION` only under `platform/`); rider text in Russian; new `:companion` files under `pairing/`, `link/` or `platform/` are registered in `AppCopyParity`.

**Never:** no protocol frame or schema change, no record-format change, no version bump, no new dependency, no `createBond()` on the companion, no change to scan/advertise policy, no automatic retry without a bond or after the link is gone, no release or commit.

</frozen-after-approval>

## Code Map

- `companion/.../link/BleCompanionTransport.kt` — `resubscribe:257` and `writeSubscription:658`: the transport writes the `CCCD`; add one guarded automatic retry entry point and keep the rider's manual path working.
- `companion/.../app/CompanionPairingGraph.kt` — `identityResults` collector and `startIdentityTicker:419`: a pure retry policy is started on a confirmed identity, ticked with the link clock, stopped on `Live`/`Lost` and the manual action.
- `companion/.../pairing/PairingClient.kt` — `onSubscriptionChanged:374`, `onTick:405`: current data-state rules; do not touch identity methods.
- `primary/.../link/BlePrimaryTransport.kt` — `onDescriptorWriteRequest:504` publishes `subscribed`/`subscriptionFailure`; `BlePrimaryTransport` already joins `LinkState.Live` there. Extract the `CCCD` value decision into a pure value for the JVM suite.
- `primary/.../app/PrimaryPairingGraph.kt` — `link.subscribed.collect:417` feeds `coordinator.onSubscriptionChanged`.
- `primary/.../pairing/PairingCoordinator.kt` — `onSubscriptionChanged:352` already moves `LinkUpNoData`↔`Connected`; add regression tests that no tick is needed.
- `companion/.../onboarding/CompanionOnboarding.kt` and `primary/.../pairing/PrimaryPairingScreen.kt` — `currentStep`, `stepViews`, `noticeFor`, `buttonsFor`; `LinkUpNoData` currently lands on step 6 `Connected`.
- `companion/.../ui/CompanionActivity.kt` and `primary/.../ui/PrimaryActivity.kt` — `stepTitle` maps; add the new step string in both `res/values/strings.xml`.
- `build-logic/.../AppCopyParity.kt` — register new companion-only/primary-only files.

## Tasks & Acceptance

**Execution:**
- [x] `companion/.../link/SubscriptionRetry.kt` (new, companion-only) — bounded backoff value (`500`, `1000`, `2000`, `3000` ms; 8 s window; 4 attempts) that returns `Write` only while the link is live and bonded, and stops on success or link loss — makes the retry schedule JVM-testable.
- [x] `companion/.../link/BleCompanionTransport.kt` — add `retrySubscription()` that writes the `CCCD` again only on an alive, bonded, still-unsubscribed link; make manual `resubscribe()` respect the real bond — no retry after a lost link, no write without bond.
- [x] `companion/.../app/CompanionPairingGraph.kt` — drive the policy from the identity/clock collector and stop it on subscription success, `Lost`, forget and manual resubscribe — automatic retries reach the transport without the rider.
- [x] `primary/.../link/CccdSubscription.kt` (new, primary-only) + `BlePrimaryTransport.onDescriptorWriteRequest` — pure `CCCD` enabled/disabled decision used by the server callback, so both facts are explicit and tested.
- [x] `companion/.../onboarding/CompanionOnboarding.kt` and `primary/.../pairing/PrimaryPairingScreen.kt` — add step 7 «Данные идут»; in `LinkUpNoData` it is Current and step 6 `Connected` is Pending (never Done), so the error sits under the data step; `Connected` keeps all steps Done; update notice/button branches.
- [x] both `ui/*Activity.kt` and both `res/values/strings.xml` — wire the step title and keep the existing error text.
- [x] `build-logic/.../AppCopyParity.kt` — register the new link/pairing files so `checkAppCopyParity` stays green.
- [x] tests: new `SubscriptionRetryTest` (backoff boundaries, max 4, stop on success, stop on link loss, no bond), `PrimaryPairingScreenTest`/`CompanionOnboardingTest` (`LinkUpNoData` leaves `Connected` not Done and `Data` Current, `Connected` all Done, 7 steps), new `CccdSubscriptionTest` or coordinator tests for instant `onDescriptorWriteRequest` state changes.

**Acceptance Criteria:**
- R43/INV-5: WHEN identity is confirmed and the frame subscription is missing, the app shall retry the `CCCD` write automatically at 500 ms, 1.5 s, 3.5 s and 6.5 s, four attempts at most, inside 8 s, and stop on subscription success or link loss.
- R43/INV-5: WHILE there is no bond or the link is not live, the app shall not attempt an automatic subscription write.
- R43/INV-5: WHEN the server receives a `CCCD` write enabling notifications, pairing shall become `Connected` immediately; WHEN it receives a write disabling them, it shall become `LinkUpNoData` immediately, without waiting for the identity clock.
- INV-5: WHILE pairing is `LinkUpNoData`, the step «Подключено» shall not be Done and the error shall be shown under the open «Данные идут» step; WHEN the subscription arrives, all steps become Done.
- INV-5: the manual «Повторить подписку» remains available in `LinkUpNoData` after automatic attempts are exhausted.

## Implementation Notes

- 2026-12-15: automatic retry lives in a pure companion `SubscriptionRetry` value driven by the existing identity ticker; transport writes stay guarded by live link + bond, and the identity exchange code is not changed.
- 2026-12-15: the primary `onDescriptorWriteRequest` already published `subscribed`/`subscriptionFailure` and the graph already fed them to `PairingCoordinator`; the CCCD value read is now a pure `CccdSubscription` value and coordinator tests prove both enable and disable reach `Connected`/`LinkUpNoData` without an `onTick`.
- 2026-12-15: the automatic write from `retrySubscription()` disables the transport's short in-call retry (`allowImmediateRetry = false`), so the four scheduled attempts stay the real maximum; the manual and post-bond paths keep the short retry.
- 2026-12-15: the screen adds step 7 «Данные идут». In `LinkUpNoData` step 7 is Current and step 6 «Подключено» stays Pending (not Done); in `Connected` every step is Done.

## Plan Change Log

- none

## Review Triage Log

Headless run at delegation depth 1: reviewer subagents cannot be launched, so the quick lens was run inline against `git diff` since `cbaada80f4a4391f54cf7c453578037209b1b35f` (untracked files read directly). Findings and actions:

| # | Finding | Verdict | Route | Evidence / action |
|---|---------|---------|-------|-------------------|
| 1 | `retrySubscription()` could trigger the transport's 250 ms in-call retry in addition to the four scheduled attempts, making more than four actual writes | medium | patch | `writeSubscription(allowImmediateRetry = false)` on the automatic path; the manual and post-bond paths keep the short retry; `SubscriptionRetryTest` still proves the four-attempt schedule |
| 2 | A separate «Данные идут» step alone would leave step 6 `Connected` Done while `LinkUpNoData` shows the error | medium | patch | `stepViews` keeps `Connected` Pending when `dataMissing`; both screen tests assert `Connected != Done` and `Data == Current` in that state |

## Design Notes

The backoff is a value, not a coroutine in the transport, because the 0.3.5 failure was a write that never completed and only the phone could prove it. The schedule is cumulative: attempt 1 at +500 ms, 2 at +1.5 s, 3 at +3.5 s, 4 at +6.5 s; 6.5 s is inside the 8 s window. A missing bond pauses the schedule without spending an attempt; a lost link or a successful subscription finishes it permanently.

A separate step 7 «Данные идут» is chosen over reusing step 6 because «Подключено» is true as soon as identity is confirmed — the bond and identity really are done — while data is still missing. In `LinkUpNoData` step 6 is left Pending (the rider still has no working connection), step 7 is Current, and the red sentence sits under it.

## Verification

**Commands:**
- `gradlew.bat check` — PASS, including `checkPlatformGuard`, `checkProtocolPurity`, `checkAppCopyParity` and lint
- `gradlew.bat test` — PASS: 480 tests, 0 failures (companion 296, primary 112, protocol 72)
- `gradlew.bat assembleDebug` — PASS
- `gradlew.bat assembleRelease` — PASS
- `gradlew.bat lint` — PASS, both `lint-results-debug.txt` say «No issues found.»
- emulator screenshots on `Pixel_9` (debug APKs, demo scenarios): `companion-link-up-no-data-fixed.png`, `primary-link-up-no-data-fixed.png` — step 6 «Подключено потом», step 7 «Данные идут сейчас», error below; `companion-connected-fixed.png`, `primary-connected-fixed.png` — all seven steps «готово»
