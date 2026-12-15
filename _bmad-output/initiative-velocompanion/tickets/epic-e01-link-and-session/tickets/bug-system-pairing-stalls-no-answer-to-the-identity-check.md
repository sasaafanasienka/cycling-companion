---
id: 11
type: bug
title: "System pairing stalls: no answer to the identity check"
parent: epic-e01-link-and-session
covers: []
invariants: ["INV-5", "INV-12", "INV-20"]
context: ["AGENTS.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md", "_bmad-output/prd-velocompanion/prd-velocompanion.md", "_bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md", "_bmad-output/initiative-velocompanion/plan-hotfix-0-3-5-gatt-identity.md"]
after: []
refined: true
hitl: true
risk: high
severity: P1
---

# System pairing stalls: no answer to the identity check

## Description

On 0.3.8 the two phones — `primary` on Android 14 (advertising; its error names Redmi Note 11) and `companion` on Android 13 (scanning; its error names Xiaomi 12 Lite) — complete the Android system bond, but the app-level pair never comes up. After the passkey is confirmed on both phones `primary` still shows «Подтвердите сопряжение на обоих телефонах: код покажет Android.», and after both apps are reopened both screens show «Не отвечает: … не ответил на проверку» with «Повторить» and «Забыть пару». The bond is present on both phones, the pair record is never written, and no frames flow. A person runs the two-phone stand.

## Reproduction

Both phones run 0.3.8. The successful pairing episode was on 0.3.5 (rider's report).

1. Before this run the phones already share an Android system bond from earlier attempts, and the app holds no pair record (`Адрес пары: нет` on both).
2. Delete that system bond between the phones in Android Bluetooth settings on both phones.
3. Open both apps. Tap «Подключиться» on `primary` (advertising starts) and on `companion` (scan starts). On `primary`, tap the found Redmi Note 11 to start the Android bond.
4. Android shows the six-digit passkey on both phones; confirm it on both.
5. Actual: `primary` keeps showing «Подтвердите сопряжение на обоих телефонах: код покажет Android.», and neither screen reaches «Подключено». Android Bluetooth settings now shows the phones as paired.
6. Close both apps and open them again. Tap «Подключиться» on both if the check does not start by itself.
7. Actual after reopening: `primary` shows «Не отвечает: Redmi Note 11 не ответил на проверку. Нажмите «Повторить» или «Забыть пару».» and `companion` shows «Не отвечает: Xiaomi 12 Lite не ответил на проверку. Связь есть, ответа нет — нажмите «Повторить» или «Забыть пару».». Steps 6 «Подключено» and 7 «Данные идут» stay «потом».
8. Expected: at step 5 both apps leave the confirmation state and the identity check runs without a restart; at step 7 both apps pass the identity check, show «Подключено», and the pair record is written.

Observed on 2026-12-15, both phones:

- `primary` diagnostics: `Версия Android: 14 (API 34) · Bluetooth: включён · Разрешения: выданы · Реклама: идёт · Identity: нет ответа · объявление: нет · чтений 0 · bond: есть · подписка на кадры: нет · Адрес пары: нет · Код последней ошибки: нет`; event journal: `148605779 мс gatt connected`.
- `companion` diagnostics: `Версия Android: 13 (API 33) · Bluetooth: включён · Разрешения: выданы · Поиск: идёт · Identity: нет ответа · объявлений 2 · чтений 0 · bond: есть · подписка на кадры: нет · Автоподключение: автоподключение не запущено · Адрес пары: нет · Код последней ошибки: нет`; event journal: `156294519 мс gatt connected`.
- Screenshots: `bug-0-3-8-pairing-primary.png` and `bug-0-3-8-pairing-companion.png` in `tickets/epic-e01-link-and-session/tickets/screenshots/`.

## Cause Hypothesis

The bond exists on both phones, so the failure is after the OS bond. The companion reports two `ANNOUNCE` writes and no `IDENTITY` read; the primary reports no announcement and no read. The announcement therefore never reaches the primary, and the primary's identity window expires with the same "no answer" on both sides. The identity exchange worked on 0.3.5 (the one successful episode), so the likely location is the link setup or the pairing graph that changed between 0.3.5 and 0.3.8 — the GATT connection setup (the new MTU request and connection-priority call before discovery in 0.3.8), the automatic subscription retry, or the auto-connect link lifecycle. `primary` staying in «Подтвердите сопряжение…» after the passkey points at the same transition between the OS bond and the start of the identity exchange.

## Acceptance Criteria

- **BUG-01 — Fresh bond arrives without a restart:** WHEN the rider confirms the system passkey on both phones, both apps shall reach the identity check without a restart.
- **BUG-02 — Existing bond completes the check:** WHEN the apps start with a system bond already present, the companion shall complete the identity check with «Подключено» on both screens.
- **BUG-03 — Pair record written:** WHEN the identity check passes, both phones shall store the pair record so later launches reconnect.
- **BUG-04 — Regression tests:** WHEN the test suite runs, new regression tests shall fail without the fix and pass for the fresh-bond and existing-bond cases.
- **BUG-05 — No-change proof:** IF the reproduction passes on current code, THEN the implementer shall record proof in `Notes` (superseding BUG-01 to BUG-03).

## References

- parent — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md, section Requirements (R37..R50), Boundaries
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session (R37..R52)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md, sections Decision, Verification
- story — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s04-system-pairing.md, sections Requirements, Verification
- hotfix — _bmad-output/initiative-velocompanion/plan-hotfix-0-3-5-gatt-identity.md, section Verification (last successful identity build)
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/screenshots/bug-0-3-8-pairing-primary.png
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/screenshots/bug-0-3-8-pairing-companion.png
- logs — the rider will paste the copied event journal from both phones; the screenshots show the rows quoted above.

## Notes

- Decision: 2026-12-15 — the bug is placed first in the E01 build order because no stand flow can pass until the pair comes up again; the successful episode was on 0.3.5, so 0.3.6–0.3.8 is the regression window (rider's report).
- The identity contract (ANNOUNCE write, then IDENTITY read) is not new; it is the 0.3.5 design. This bug is a regression, not a redesign.
- Extra check beyond the criteria (high risk): delete the Android bond on both phones while both apps stay open, pair again, then close and reopen both apps; the pair must come up and survive the restart.
- Assumption: the device names in the screenshots (Xiaomi 12 Lite, Redmi Note 11) are the two phones of this stand; the role of each is read from its diagnostics (`Реклама: идёт` on primary, `Поиск: идёт` on companion).
