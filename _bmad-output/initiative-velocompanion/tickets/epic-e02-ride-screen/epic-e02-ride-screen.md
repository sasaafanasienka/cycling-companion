---
tracker_id: ""
type: epic
title: "Ride screen"
parent: "initiative-velocompanion"
covers: ["E02", "CAP-2", "CAP-4", "INIT-01", "INIT-02", "R30", "R33"]
okrs: ["OKR-2", "OKR-3", "OKR-4"]
invariants: ["INV-5", "INV-8", "INV-9", "INV-10", "INV-13", "INV-18", "INV-19"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md"]
after: ["epic-e01-link-and-session"]
refined: false
risk: medium
---

<!-- Тонкий эпик: Description, Outcome, OKRs, Invariants, границы, известные Done when, References. Requirements и Story Coverage Matrix появятся при refine. -->

# E02 — Ride screen

## Description

Экран поездки на руле — одна раскладка вместо профилей: статус-строка, полоса скорости с двумя ступенями (148sp, пока центр свободен, и 60sp, пока его занимает полноразмерная карточка), центральная сцена с ровно одним жильцом и полоса карты ровно 30% высоты снизу, с растворением верхних 48dp. У райдера три настройки — тональность карты независимо от темы интерфейса, высокий контраст и яркость; «Минимальный» приходит не профилем, а режимом деградации `minimal-fallback`, который предлагает полоса «связи нет» с одной кнопкой. Когда эпик сделан, скорость читается с вытянутой руки в перчатке, значения помечаются stale через 3 с без кадров, экран при разрыве не блокируется, а обязательные значения держат контраст не ниже 7:1. Вёрстка — [DESIGN.md](../../ux-system-companion-screen/DESIGN.md), поведение — [EXPERIENCE.md](../../ux-system-companion-screen/EXPERIENCE.md); опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md) и AD-7, AD-10 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md).

## Outcome

Райдер смотрит на руль, а не в телефон в кармане: показатели поездки видны крупно и честно, p95 от сэмпла до отрисовки — не выше 2000 мс (OKR-2), а `companion` держит хотя бы 4 ч с включённым экраном (OKR-3).

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-2 | p95 задержка от сэмпла позиции или датчика до отрисовки на `companion`, мс | нет продукта | 2000 | 1000 | 500 | журнал сессии: метки сэмпла и отрисовки на одном такте | не нарезаны (тонкий эпик) |
| OKR-3 | Время работы `companion` с включённым экраном на эталонном устройстве, ч | нет продукта | 4 | 6 | 8 | стенд: полный разряд от 100% в раскладке поездки с включённым тетерингом | не нарезаны (тонкий эпик) |
| OKR-4 | Время от запуска сессии до первого кадра на `companion`, с | нет продукта | 8 | 4 | 2 | 20 холодных стартов в журнале сессии | не нарезаны (тонкий эпик) |

## Invariants

- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-8 — Stale marked:** WHILE no telemetry frame arrived for 3 s, the companion shall mark every displayed ride value as stale.
- **INV-9 — Ride screen persists:** IF the BLE link drops, THEN the companion shall keep the ride screen visible without a blocking dialog.
- **INV-10 — Sunlight floor:** WHILE high-contrast mode is on, the companion shall render ride values at a contrast ratio of 7:1 or higher.
- **INV-13 — Primary owns ride metrics:** The companion shall take speed, distance, and session time from the primary.
- **INV-18 — One stage item:** The center stage shall show no more than one item at any time.
- **INV-19 — Map floor:** The center stage shall never cover the position puck, the map attribution, or more than 27% of the map band.

## Scope from the PRD

Требования, которые эпик обязан закрыть (уточняются при refine): R6 (конец поездки очищает живые значения), R8 (одна раскладка поездки с настройками райдера: тональность карты, высокий контраст, яркость), R9 (скорость, время, расстояние и часы в раскладке), R10 (тёмная тема и высококонтрастный режим), R13 (заряд обоих устройств, статус связи и GPS), R30 (скорость не ниже 60sp, пока центр занят карточкой), R33 (полоса карты ровно 30% высоты контента в любом состоянии).

Решения и ограничения, на которые эпик опирается: решение владельца 2026-12-11 и UX-контракт (одна раскладка, две ступени скорости, один жилец центра, карта 30%, INV-18, INV-19); A-3 (история поездок не хранится), A-9 (портретный экран телефонного размера), OQ-1 и AD-7 (средняя и максимальная скорость — производные отображения от данных `primary`, не второй источник истины; `minimal-fallback` не включается автоматически), OQ-11 (эпик остаётся в первом релизе, сроков нет).

## Done when

- G4: принудительный разрыв — значения помечаются stale ровно через 3 с (INV-8), экран не блокируется (INV-9).
- G5: скриншот high-contrast, измеренный контраст ≥ 7:1 для всех обязательных значений (INV-10).
- G10: полный разряд от 100% в раскладке поездки с включённым тетерингом и включённым экраном; OKR-3 «Passable» 4 ч достигнут, результат записан в журнал.
- OKR-2 p95 ≤ 2000 мс по журналу сессии; OKR-4 первый кадр ≤ 8 с, «Good» — ≤ 4 с.
- Две ступени скорости работают: 148sp, пока центр свободен (метрики, полоска плеера, чип), 60sp, пока центр занят полноразмерной карточкой; переключение скачком, ниже 60sp цифра не опускается (R30).
- Полоса карты — ровно `floor(0.30 × contentHeight)` в любом состоянии, без ручки перетаскивания и без расширения; карточка налезает на неё не больше 27% высоты, точка положения и атрибуция видны всегда (R33, INV-19).
- Центральная сцена держит ровно одного жильца по приоритету звонок → уведомление → плеер → метрики; проигравший не показывается ни частично, ни «хвостом» (INV-18).
- Настройки райдера (тональность карты, высокий контраст, яркость) выбираются райдером и переживают перезапуск; `minimal-fallback` включается только кнопкой в полосе «связи нет» (INV-14, AD-7).
- R6 подтверждён: конец поездки очищает живые значения, экран не показывает прошлую поездку как текущую.

## Boundaries

- Non-goal: профили экрана; их больше нет — одна раскладка и три настройки райдера (решение 2026-12-11).
- Non-goal: рендер карты, тайлы, точка положения и атрибуция — E03; здесь место полосы в раскладке, её 30% и раствор верхних 48dp.
- Non-goal: содержимое, очередь и тайминги карточки уведомления — E04; карточка плеера, полоска и её 8 секунд — E05; здесь один слот, его геометрия и приоритет.
- Non-goal: хранение истории поездок, Room и экспорт GPX (решение A-3, OQ-5).
- Non-goal: пересчёт метрик на `companion`; скорость, дистанция и время приходят с `primary` (INV-13, AD-7).
- Non-goal: автоматическое включение `minimal-fallback` при потере связи: райдеру предлагается полоса с кнопкой, решение за ним (AD-7).
- Touch point: поток `telemetry` и расчёт метрик на `primary` — владелец E01, здесь только потребляется.
- Touch point: `FLAG_KEEP_SCREEN_ON` и яркость окна — платформенный приём, не wakelock (AD-10).
- Touch point: DESIGN.md и EXPERIENCE.md — UX-контракт инициативы; экран сверяется с ним и не переписывает его.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E02: Ride screen
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-02 — Ride display (R8, R9, R10, R13, R30, R33)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-18, INV-19)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Typography, Layout & Spacing, Components
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#screen-bands-and-layout, #speed-stages, #center-stage, #settings
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-10, AD-11, AD-14, Энергетический конверт, Операционный конверт (G4, G5, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- policy — AGENTS.md, section Running and verifying

## Notes

- Decision: 2026-12-09 — эпик идёт сразу после E01 и ждёт именно его: экрану нужны кадры v1 и живая связка, а не готовая карта или уведомления (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — средняя и максимальная скорость считаются на `companion` из принятых кадров и помечаются как производные; отдельного кадра для них нет (ADR-004, ADR-007).
- Decision: 2026-12-11 — профили экрана отменены: экран — одна раскладка (статус-строка, две ступени скорости, центральная сцена с одним жильцом, полоса карты 30%) и три настройки райдера; «Минимальный» стал режимом деградации `minimal-fallback` с полосой и кнопкой (R8, INV-14, DESIGN.md, EXPERIENCE.md).
- Decision: 2026-12-11 — `covers` расширен на R30 и R33, `invariants` — на INV-18 и INV-19: центр показывает одного жильца, а карта не теряет точку положения, атрибуцию и не закрывается больше чем на 27% (решение владельца 2026-12-11).
- Assumption: риск medium: экран и его настройки проверяются на стенде без сетевых и сторонних зависимостей, в отличие от E03 и E05.
