---
id: 12
type: bug
title: "Pairing still stalls: no announcement reaches the primary"
parent: epic-e01-link-and-session
covers: []
invariants: ["INV-5", "INV-12", "INV-20"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/bug-system-pairing-stalls-no-answer-to-the-identity-check.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/bug-system-pairing-stalls-no-answer-to-the-identity-check-plan.md", "_bmad-output/initiative-velocompanion/plan-hotfix-0-3-5-gatt-identity.md"]
after: [11]
refined: true
hitl: true
risk: high
severity: P1
---

# Pairing still stalls: no announcement reaches the primary

## Description

On 0.3.9 the GATT setup and the frame subscription now succeed, but the companion's announcement never reaches the primary, so the identity exchange never starts and both screens end in «Не отвечает: … не ответил на проверку». The rider reports that «Подключено» appears and the companion's error follows within the same second, while the primary shows the same error about five seconds later. The Android system bond already exists on both phones, the app pair record does not, and the bond is not deleted. A person runs the two-phone stand.

## Reproduction

Both phones run 0.3.9 (updated through Obtainium). The Android system bond already exists between them; the app holds no pair record (`Адрес пары: нет`).

1. Open both apps. Tap «Подключиться» on `primary` (advertising) and on `companion` (scan). On `primary`, tap the found Redmi Note 11.
2. Actual: the companion's journal shows `bond`, `gatt connected`, `services discovered`, `subscribe ok`; the primary's journal shows `gatt connected` and `subscribe ok`. Both diagnostics show `bond: есть` and `подписка на кадры: есть`.
3. Actual: the companion diagnostics show `Identity: нет ответа · объявлений 4 · чтений 0`; the primary shows `Identity: нет ответа · объявление: нет · чтений 0`. Neither journal contains an announce line, and no identity read occurs. Both screens end in «Не отвечает: … не ответил на проверку» with «Повторить» and «Забыть пару». The companion error follows the brief «Подключено» within the same second; the primary error appears about five seconds later.
4. Expected: the companion's announcement reaches the primary, the companion reads the identity, both screens show «Подключено», and the pair record is written. The existing system bond is enough and is not deleted.

Observed on 2026-12-15, both phones:

- `companion` (Android 13, API 33): `Поиск: связь есть · Identity: нет ответа · объявлений 4 · чтений 0 · bond: есть · подписка на кадры: есть · Автоподключение: автоподключение не запущено · Адрес пары: нет`; journal: `177779995 мс bond`, `177781040 мс gatt connected`, `177781686 мс services discovered`, `177781809 мс subscribe ok`, `177819575 мс bond`, `177819805 мс gatt connected`, `177823349 мс services discovered`, `177823433 мс subscribe ok`.
- `primary` (Android 14, API 34) at 19:07: `Реклама: связь есть · Identity: нет ответа · объявление: нет · чтений 0 · bond: есть · подписка на кадры: есть · Адрес пары: нет`; journal: `7619373 мс gatt connected`, `7620076 мс subscribe ok`.
- A later `primary` screenshot at 19:09 shows step 3 «Подключиться и ждать руль» with «Ищем руль... 20 с», `bond: нет`, and this journal tail: `7658168 мс gatt connected`, `7661749 мс subscribe ok`, `7706634 мс disconnected (0)`.
- Screenshots: `bug-0-3-9-pairing-companion.png`, `bug-0-3-9-pairing-primary.png`, `bug-0-3-9-pairing-primary-later.png` in `tickets/epic-e01-link-and-session/tickets/screenshots/`.

For contrast, the 0.3.8 run stopped after `gatt connected` and never discovered services; 0.3.9 fixed discovery and the subscription and moved the failure to the announcement.

## Cause Hypothesis

The failure is after discovery and subscription, not in the setup. The companion's journal shows `services discovered` and `subscribe ok` but no announce line; its model counts two `ANNOUNCE` attempts per link with zero `IDENTITY` reads, and the primary records no announcement. The likely place is the companion's GATT client: the identity `ANNOUNCE` write is issued while the `CCCD` descriptor write that follows discovery is still outstanding. Android allows one GATT request at a time, so the characteristic write is refused; the transport reports that refusal as a failed attempt without a journal entry, and the model's immediate retry collides with the same outstanding descriptor write and gives up. The `writeLock` covers characteristic writes but not the descriptor write, and it releases when the call returns, not when the callback arrives. The primary's error about five seconds later is its own identity window expiring without an announcement.

## Acceptance Criteria

- **BUG-01 — Existing bond reaches the primary:** WHEN the rider taps Connect on both phones with an existing Android bond, the primary shall receive the companion's announcement.
- **BUG-02 — Identity read follows:** WHEN the primary receives the announcement, the companion shall complete the identity read.
- **BUG-03 — Both screens connected:** WHEN the identity read succeeds, both screens shall show «Подключено».
- **BUG-04 — Regression tests:** WHEN the test suite runs, new regression tests shall fail on the 0.3.9 operation collision and pass after the fix.
- **BUG-05 — No-change proof:** IF the reproduction passes on current code, THEN the implementer shall record proof in `Notes` (superseding BUG-01 to BUG-03).

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, section Requirements (R37..R52), Boundaries
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session (R37..R52)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md, sections Decision, Verification
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md, sections Requirements, Verification
- previous bug — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/bug-system-pairing-stalls-no-answer-to-the-identity-check.md, sections Description, Verification
- previous plan — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/bug-system-pairing-stalls-no-answer-to-the-identity-check-plan.md, sections Intent, Implementation Notes, Verification
- hotfix — _bmad-output/initiative-velocompanion/plan-hotfix-0-3-5-gatt-identity.md, section Verification
- release — https://github.com/sasaafanasienka/cycling-companion/releases/tag/v0.3.9, the build under test
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/screenshots/bug-0-3-9-pairing-companion.png
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/screenshots/bug-0-3-9-pairing-primary.png
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/screenshots/bug-0-3-9-pairing-primary-later.png

## Notes

- Decision: 2026-12-15 — the existing Android bond must stay; the rider explicitly rejected deleting it, and the fix must work with it.
- Follow-up to bug 1.11: the 0.3.9 fix got service discovery and the frame subscription working and exposed this announcement failure. Bug 1.11 stays in review; this bug is the next build.
- Extra check beyond the criteria (high risk): close and reopen both apps with the bond present after the fix; the pair must come up and survive the restart.
- Open question: the 19:09 `primary` state shows `bond: нет` and a disconnect after two connect/subscribe cycles; the rider did not say what happened between the 19:07 and 19:09 screenshots. The 19:07/19:08 evidence is the reproduction; confirm the later state if it recurs.
