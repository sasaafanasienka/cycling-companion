---
tracker_id: ""
type: epic
title: "Notification zone"
parent: "initiative-velocompanion"
covers: ["E04", "CAP-5", "INIT-03"]
okrs: ["OKR-6", "OKR-7"]
invariants: ["INV-4", "INV-5", "INV-6", "INV-7"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/"]
after: ["epic-e01-link-and-session", "epic-e02-ride-screen"]
refined: false
risk: medium
---

<!-- Тонкий эпик: Description, Outcome, OKRs, Invariants, границы, известные Done when, References. Requirements и Story Coverage Matrix появятся при refine. -->

# E04 — Notification zone

## Description

Уведомление, пришедшее на `primary`, пересекает границу одним коротким кадром и показывается в отдельной зоне `companion`: тип события, вердикт фильтра, отправитель, обрезанный текст и монохромная иконка пакета. Когда эпик сделан, сообщение появляется в зоне за время по OKR-6, не перекрывает карту и показатели, через 20 с сворачивается в одну строку, фильтр «только звонки» пропускает звонки и молчит про остальное, а свёртывание на руле не снимает уведомление на `primary`. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md) и AD-9 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md).

## Outcome

Райдер не останавливается из-за сообщения и не теряет карту из-за него: p95 от появления уведомления до показа в зоне — не выше 3 с (OKR-6), ни одно уведомление не закрывает данные поездки (INV-4), а пилот хотя бы раз за поездку пользуется рулём (OKR-7).

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-6 | p95 задержка от появления уведомления на `primary` до показа в зоне, с | нет продукта | 3 | 2 | 1 | журнал сессии: две метки времени | не нарезаны (тонкий эпик) |
| OKR-7 | Доля поездок пилота хотя бы с одной командой с руля | 0 | 30% | 50% | 70% | 4 недели пилота, 5–8 райдеров, журналы сессий (решение A-10) | не нарезаны (тонкий эпик) |

## Invariants

- **INV-4 — Notification zone only:** WHEN a notification arrives during a ride, the companion shall render it inside the notification zone only.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-6 — Local only:** The system shall keep ride data, notification content, and settings on the two devices.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.

## Scope from the PRD

Требования, которые эпик обязан закрыть (уточняются при refine): R14 (зона вне области карты), R15 (иконка приложения, отправитель и текст), R16 (свёртывание через 20 с и повторное появление при обновлении), R17 (три фильтра: все приложения, только звонки, избранные контакты), R18 (пропущенный звонок в зоне), R19 (снятие на `companion` не снимает уведомление на `primary`).

Решения и ограничения, на которые эпик опирается: A-5 (свёртывание на руле локально, кадра отмены нет), C-3 и AGENTS.md (доступ к уведомлениям — special access через `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`, а не runtime-разрешение), AD-9 (фильтр применяется на `primary` до отправки; `Notification` целиком, `EXTRA_MESSAGES`, `contentIntent` и `largeIcon` не пересекают границу).

## Done when

- G6: p95 ≤ 3 с по журналу (метка `postedAt` на `primary`, `shownAt` на `companion`); скриншот-дифф доказывает отсутствие оверлея над картой (INV-4).
- Фильтр «только звонки»: сообщение не появляется и не отправляется, растёт только счётчик отфильтрованного на `primary`.
- Карточка сворачивается через 20 с в одну строку и разворачивается снова при обновлении того же уведомления (R16).
- «Свернуть» на `companion` оставляет уведомление в шторке `primary` (R19, A-5); пропущенный звонок приходит отдельным типом события (R18).
- Зона не перекрывает карту и карточку плеера ни в одном из пяти профилей (R14, AD-9).
- Доступ отозван: зона показывает явное состояние с переходом в настройки, экран поездки жив (INV-5).

## Boundaries

- Non-goal: показ уведомления диалогом или оверлеем поверх данных поездки (INV-4, PRD «Никогда»).
- Non-goal: передача `Notification` целиком, вложений, `largeIcon`, `contentIntent` и списка людей; границу пересекает только вердикт, отправитель, обрезанный текст и 1-битная иконка (AD-9).
- Non-goal: фильтры сверх трёх базовых и отмена уведомления на `primary` с руля.
- Non-goal: зона занимает место на экране, но не верстает сам экран поездки — это E02.
- Touch point: `NotificationListenerService` — special access даёт райдер в системных настройках; поток событий потребляется здесь, онбординг доступа кладёт E01.
- Touch point: экран поездки и место зоны — владелец E02.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E04: Notification zone
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-03 — Notification zone
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-9, AD-4, Frame catalog v1 (`notification`, `icon`), Операционный конверт (G6)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — эпик ждёт E01 и E02: доступ к уведомлениям приходит из онбординга E01, а зона живёт внутри экрана поездки E02 (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — фильтр применяется на `primary` до отправки кадра; на `companion` фильтрации нет, иначе по эфиру поедет то, что не будет показано (ADR-009).
- Assumption: риск medium: путь уведомлений зависит от прошивки и special access, но не от сторонних плееров и сети, как в E05 и E06.
