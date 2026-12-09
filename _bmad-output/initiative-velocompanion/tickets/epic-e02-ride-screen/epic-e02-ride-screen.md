---
tracker_id: ""
type: epic
title: "Ride screen"
parent: "initiative-velocompanion"
covers: ["E02", "CAP-2", "CAP-4", "INIT-01", "INIT-02"]
okrs: ["OKR-2", "OKR-3", "OKR-4"]
invariants: ["INV-5", "INV-8", "INV-9", "INV-10", "INV-13"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/"]
after: ["epic-e01-link-and-session"]
refined: false
risk: medium
---

<!-- Тонкий эпик: Description, Outcome, OKRs, Invariants, границы, известные Done when, References. Requirements и Story Coverage Matrix появятся при refine. -->

# E02 — Ride screen

## Description

Экран поездки на руле: скорость, время, расстояние, часы, заряд обоих устройств и статус GPS, пять профилей, тёмная тема и высококонтрастный режим, метка stale через 3 с без кадров. Когда эпик сделан, профиль «Город» обновляется не реже 1 Гц, при разрыве связи значения помечаются старыми, экран остаётся на месте без блокирующего диалога, а на солнце обязательные значения читаются в контрасте не ниже 7:1. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md) и AD-7, AD-10 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md).

## Outcome

Райдер смотрит на руль, а не в телефон в кармане: показатели поездки видны крупно и честно, p95 от сэмпла до отрисовки — не выше 2000 мс (OKR-2), а `companion` держит хотя бы 4 ч с включённым экраном (OKR-3).

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-2 | p95 задержка от сэмпла позиции или датчика до отрисовки на `companion`, мс | нет продукта | 2000 | 1000 | 500 | журнал сессии: метки сэмпла и отрисовки на одном такте | не нарезаны (тонкий эпик) |
| OKR-3 | Время работы `companion` с включённым экраном на эталонном устройстве, ч | нет продукта | 4 | 6 | 8 | стенд: полный разряд от 100% при профиле «Город» с включённым тетерингом | не нарезаны (тонкий эпик) |
| OKR-4 | Время от запуска сессии до первого кадра на `companion`, с | нет продукта | 8 | 4 | 2 | 20 холодных стартов в журнале сессии | не нарезаны (тонкий эпик) |

## Invariants

- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-8 — Stale marked:** WHILE no telemetry frame arrived for 3 s, the companion shall mark every displayed ride value as stale.
- **INV-9 — Ride screen persists:** IF the BLE link drops, THEN the companion shall keep the ride screen visible without a blocking dialog.
- **INV-10 — Sunlight floor:** WHILE high-contrast mode is on, the companion shall render ride values at a contrast ratio of 7:1 or higher.
- **INV-13 — Primary owns ride metrics:** The companion shall take speed, distance, and session time from the primary.

## Scope from the PRD

Требования, которые эпик обязан закрыть (уточняются при refine): R6 (конец поездки очищает живые значения), R8 (пять профилей: City, Training, Touring, Music, Minimal), R9 (City показывает скорость, время, расстояние и часы), R10 (тёмная тема и высококонтрастный режим), R13 (заряд обоих устройств, статус связи и GPS).

Решения и ограничения, на которые эпик опирается: A-3 (история поездок не хранится), A-9 (портретный экран телефонного размера), OQ-1 и AD-7 (средняя и максимальная скорость — производные отображения от данных `primary`, не второй источник истины), OQ-11 (эпик остаётся в первом релизе, сроков нет).

## Done when

- G4: принудительный разрыв — значения помечаются stale ровно через 3 с (INV-8), экран не блокируется (INV-9).
- G5: скриншот high-contrast, измеренный контраст ≥ 7:1 для всех обязательных значений (INV-10).
- G10: полный разряд от 100% по профилю «Город» с включённым тетерингом и включённым экраном; OKR-3 «Passable» 4 ч достигнут, результат записан в журнал.
- OKR-2 p95 ≤ 2000 мс по журналу сессии; OKR-4 первый кадр ≤ 8 с, «Good» — ≤ 4 с.
- Все пять профилей выбираются райдером и переживают перезапуск приложения; профиль не переключается автоматически (AD-7).
- R6 подтверждён: конец поездки очищает живые значения, экран не показывает прошлую поездку как текущую.

## Boundaries

- Non-goal: карта и позиция — E03; зона уведомлений — E04; карточка плеера — E05.
- Non-goal: хранение истории поездок, Room и экспорт GPX (решение A-3, OQ-5).
- Non-goal: пересчёт метрик на `companion`; скорость, дистанция и время приходят с `primary` (INV-13, AD-7).
- Non-goal: автоматическое переключение профиля в «Минимальный» при потере связи: райдеру предлагается полоса с кнопкой, решение за ним (AD-7).
- Touch point: поток `telemetry` и расчёт метрик на `primary` — владелец E01, здесь только потребляется.
- Touch point: `FLAG_KEEP_SCREEN_ON` и яркость окна — платформенный приём, не wakelock (AD-10).

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E02: Ride screen
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-02 — Ride display
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-10, AD-11, AD-14, Энергетический конверт, Операционный конверт (G4, G5, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- policy — AGENTS.md, section Running and verifying

## Notes

- Decision: 2026-12-09 — эпик идёт сразу после E01 и ждёт именно его: экрану нужны кадры v1 и живая связка, а не готовая карта или уведомления (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — средняя и максимальная скорость считаются на `companion` из принятых кадров и помечаются как производные; отдельного кадра для них нет (ADR-004, ADR-007).
- Assumption: риск medium: экран и профили проверяются на стенде без сетевых и сторонних зависимостей, в отличие от E03 и E05.
