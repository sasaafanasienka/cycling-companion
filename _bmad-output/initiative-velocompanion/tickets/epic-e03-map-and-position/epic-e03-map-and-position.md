---
tracker_id: ""
type: epic
title: "Map and position"
parent: "initiative-velocompanion"
covers: ["E03", "CAP-3", "INIT-02", "R31", "R33"]
okrs: ["OKR-2", "OKR-3"]
invariants: ["INV-5", "INV-13", "INV-14", "INV-15", "INV-16", "INV-19"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md"]
after: ["epic-e02-ride-screen", "epic-e06-companion-internet"]
refined: false
risk: high
---

<!-- Тонкий эпик: Description, Outcome, OKRs, Invariants, границы, известные Done when, References. Requirements и Story Coverage Matrix появятся при refine. -->

# E03 — Map and position

## Description

Карта на руле — нижняя полоса ровно 30% высоты контента, во всю ширину, без радиуса и без рамки: верхние 48dp растворяются в фоне, ручки перетаскивания и «расширения на весь экран» нет. Позиция приходит отдельным кадром с `primary`, тайлы `companion` тянет сам через свой интернет, а точка положения и атрибуция видны при любом жильце центральной сцены. Тональность карты (тёмная или светлая, независимо от темы интерфейса) — настройка, которую райдер выбирает на экране E02, а применяет к карте этот эпик. Когда эпик сделан, позиция двигается вместе с поездкой, карточка налезает на карту не больше 27% её высоты, при потере связи появляется полоса «связи нет · N с» с кнопкой «Минимальный + свой GPS», режим сам не включается, а без интернета карта показывает явное «нет карты». Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md), AD-7 и AD-13 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md) и на [EXPERIENCE.md#map-band-and-tone](../../ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone).

## Outcome

Турист и коммьютер видят, где они, а не только как быстро: p95 от сэмпла позиции до отрисовки — не выше 2000 мс (OKR-2), а карта остаётся в энергетическом конверте OKR-3 и не ломает бюджет батареи.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-2 | p95 задержка от сэмпла позиции или датчика до отрисовки на `companion`, мс | нет продукта | 2000 | 1000 | 500 | журнал сессии: метки сэмпла и отрисовки на одном такте | не нарезаны (тонкий эпик) |
| OKR-3 | Время работы `companion` с включённым экраном на эталонном устройстве, ч | нет продукта | 4 | 6 | 8 | стенд: полный разряд от 100% в раскладке поездки с включённым тетерингом | не нарезаны (тонкий эпик) |

## Invariants

- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-13 — Primary owns ride metrics:** The companion shall take speed, distance, and session time from the primary.
- **INV-14 — Fallback position only:** WHILE the BLE link is down, the companion shall show its own position fix only in the rider-confirmed fallback mode.
- **INV-15 — Sources never merged:** The system shall not merge a companion position fix into the ride metrics from the primary.
- **INV-16 — No map data on the wire:** The system shall not carry map tiles or map requests in `:protocol` frames.
- **INV-19 — Map floor:** The center stage shall never cover the position puck, the map attribution, or more than 27% of the map band.

## Scope from the PRD

Требования, которые эпик обязан закрыть (уточняются при refine): R11 (позиция на карте в раскладке поездки), R12 (позиция с `primary`, пока связь есть), R31 (настройка тональности карты применяется независимо от темы интерфейса), R33 (полоса карты ровно 30% высоты контента в любом состоянии), R27 (тайлы идут по собственной сети `companion`).

Решения и ограничения, на которые эпик опирается: решение владельца 2026-12-11 (полоса фиксирована, карта растворяется кверху, тональность — настройка райдера, INV-19); OQ-1 и AD-7 (у поездки один источник правды; резервный приёмник — только `minimal-fallback` и только без связи; режим не включается сам), A-7 и INV-5 (без интернета — «нет карты», не пустой экран и не вечная загрузка), OQ-10 и INV-16 (тайлов в `:protocol` нет), F-1 и ADR-013 (рендерер — MapLibre Native, стиль — style URL из `MapStyleSource`, провайдер ещё не назван).

## Done when

- G9: `minimal-fallback` без связи показывает свой фикс; при возврате связи резерв гаснет, значения оживают, прыжок больше 300 м не анимируется, а путь «свой фикс → метрики» отсутствует в коде (INV-14, INV-15).
- G8: airplane mode → «нет карты» с последним сохранённым кадром и кэшем; сеть вернулась → тайлы догружаются (A-7, INV-5).
- Полоса карты — ровно `floor(0.30 × contentHeight)` при любом жильце центральной сцены, верхние 48dp растворены; в high-contrast mode раствор укорачивается до 24dp, высота полосы не меняется (R33).
- Тональность карты переключается настройкой E02 кроссфейдом и не следует теме интерфейса; интерфейс при этом остаётся тёмным (R31).
- Карточка любой высоты налезает на карту не больше 27% её высоты и никогда не закрывает точку положения и атрибуцию (INV-19, R14, R23).
- Замер AS-6 на эталонном старом устройстве: fps при движении ≥ 15 и вклад карты ≤ 0,45 Вт за 30 минут; иначе включается резервный растровый слой, и решение фиксируется в эпике (ADR-013).
- `apkanalyzer` показывает ≤ 6 МБ прироста к APK на один ABI; нативные библиотеки только для `arm64-v8a` и `armeabi-v7a` (ADR-013).
- G10: полный разряд с включённым тетерингом; OKR-3 «Passable» 4 ч держится вместе с картой.
- В `:protocol` нет ни одного кадра или поля с картой (INV-16).

## Boundaries

- Non-goal: перетаскиваемая граница, полноэкранная карта и «расширение по выбору райдера»; полоса фиксирована на 30% (R33, решение 2026-12-11).
- Non-goal: работа карты без интернета и офлайн-карты — второй этап; вместо этого явное «нет карты» (INV-5, PRD Scope).
- Non-goal: пересчёт скорости, времени и дистанции из собственного фикса; резерв показывает только позицию (INV-14, INV-15, AD-7).
- Non-goal: автоматическое включение `minimal-fallback` и обратное переключение; райдеру предлагается полоса с одной кнопкой (AD-7).
- Non-goal: прокси тайлов через `primary` и любые сетевые запросы в `:protocol` (INV-16, R27).
- Non-goal: догон пропущенных позиций после разрыва (отложено в хребте), навигационные подсказки и маршруты.
- Non-goal: вёрстка раскладки поездки и строка «Карта: тёмная / светлая» в настройках — это E02; здесь карта исполняет выбранную тональность.
- Touch point: MapLibre Native и keyed style URL — рендерер и внешний провайдер стиля, ключ из `local.properties`, в git не попадает (ADR-013).
- Touch point: кадр `position` с `primary` — производит E01, здесь только потребляется.
- Touch point: интернет на `companion` и состояние сети — владелец E06; место под полосу карты и настройка тональности — владелец E02.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E03: Map and position
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-02 — Ride display (R11, R12, R27, R31, R33)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-14, INV-19)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Layout & Spacing, Elevation & Depth, Components (Nav band)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone, #screen-bands-and-layout, #center-stage
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-13, Frame catalog v1 (`position`), Энергетический конверт, Операционный конверт (G8, G9, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — эпик идёт последним и ждёт E02 и E06: карте нужны и место на экране, и интернет; это порядок сборки из PRD, а не рычаг по срокам (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — рендерер и шов зафиксированы (MapLibre Native, `MapStyleSource`, `TileCache`), но провайдер стиля не назван; откат на растр — резерв с измеримым триггером, а не изначальный план (ADR-013).
- Decision: 2026-12-11 — полоса карты фиксирована: ровно 30% высоты контента, растворение верхних 48dp, ни ручки перетаскивания, ни расширения; тональность — настройка E02, применяемая здесь; `covers` расширен на R31 и R33, `invariants` — на INV-19 (решение владельца 2026-12-11).
- Open question: провайдер стиля карты, его лицензия, ключ и лимиты (F-1); рендерер решён, вопрос сужен и снимается до первой истории эпика, владелец — владелец продукта и эпик.
- Assumption: риск high: карта поверх тетеринга на железе 2017–2019 — одна из двух зон, в которых PRD меньше всего уверен (AS-6).
