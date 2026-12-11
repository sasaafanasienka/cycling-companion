---
title: "E02 — Ride screen"
template: prd-epic
label: "Epic PRD"
version: 1.2.0
status: final
created: 2026-12-11
updated: 2026-12-11
sources:
  - _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/epic-e02-ride-screen.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
  - _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
  - _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
  - _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
  - _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
  - _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
  - AGENTS.md
---

# E02 — Ride screen

## Table of Contents

- [Context](#context)
- [Invariants](#invariants)
- [Journeys and flows](#journeys-and-flows)
- [Requirements](#requirements)
- [Rules, edge cases and failure modes](#rules-edge-cases-and-failure-modes)
- [Instrumentation](#instrumentation)
- [Seams](#seams)
- [Product specifics](#product-specifics)
- [Changes to the parent](#changes-to-the-parent)
- [Chunky story slice map](#chunky-story-slice-map)
- [Open questions](#open-questions)
- [Assumptions](#assumptions)

## Context

Эпик `epic-e02-ride-screen` в [инициативе Velocompanion](../../../initiative-velocompanion.md). Входы: [PRD инициативы](../../../../prd-velocompanion/prd-velocompanion.md), [архитектурный хребет](../../../../arch-velocompanion/arch-velocompanion.md) и [UX-контракт](../../../ux-system-companion-screen/EXPERIENCE.md) — источник правды по вёрстке, состояниям и таймингам ([DESIGN.md](../../../ux-system-companion-screen/DESIGN.md) держит токены, [EXPERIENCE.md](../../../ux-system-companion-screen/EXPERIENCE.md) — поведение). Задача эпика одной фразой: райдер смотрит на руль, а не в телефон в кармане, и центр экрана по очереди отдаётся тому, что важнее.

**Владение.** `E02`, `CAP-2` (потребление метрик и телеметрии), `CAP-4` (раскладка и читаемость), направления `INIT-01` и `INIT-02`.

**Целевые полосы.** Задержка от сэмпла до отрисовки (`OKR-2` → Passable 2000 мс, цель Good 1000 мс), работа с включённым экраном (`OKR-3` → Passable 4 ч, цель Good 6 ч), первый кадр (`OKR-4` → Passable 8 с, Good 4 с). Все числа снимаются локальным журналом сессии, телеметрии нет (`INV-7`, `A-8`).

**Связывающие инварианты**, цитируются по короткому имени и номеру, полный текст — в [PRD, Invariants](../../../../prd-velocompanion/prd-velocompanion.md#invariants): уведомление живёт только в центральной сцене (`INV-4`), отказ в доступе показан явно и экран остаётся достижимым (`INV-5`), stale через 3 с (`INV-8`), экран не блокируется при разрыве (`INV-9`), контраст значений ≥ 7:1 в высоком контрасте (`INV-10`), метрики принадлежат `primary` (`INV-13`), своя позиция только в режиме `minimal-fallback` (`INV-14`), в сцене не больше одного жильца (`INV-18`), сцена не закрывает точку положения, атрибуцию и не больше 27% карты (`INV-19`).

**Что решает архитектура.** `AD-7` — скорость, дистанция и время считаются только на `primary`, средняя и максимум на `companion` суть производные отображения, `minimal-fallback` не включается сам ([ADR-007](../../../../arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md)). `AD-8` — видимость плеера определяется активностью сессии, полная карточка живёт 8 с и сворачивается в полоску, полоска центр не занимает, пауза размер не меняет ([ADR-008](../../../../arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md)). `AD-9` — одна сцена, один жилец, приоритет `call` → `notification` → `media` → `metrics`, фильтр только на `primary` ([ADR-009](../../../../arch-velocompanion/adr/ADR-009-notification-zone-payload.md)). `AD-10` — один foreground-сервис, `FLAG_KEEP_SCREEN_ON` и яркость окна вместо wakelock'а ([ADR-010](../../../../arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md)). `AD-11` — `SDK_INT` живёт только в `platform/` ([ADR-011](../../../../arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md)). `AD-14` — ручной DI, `StateFlow`, sealed-состояния деградации и loopback-транспорт для тестов без телефонов ([ADR-014](../../../../arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md)).

**Решение 2026-12-11 (`OQ-13`).** Раскладка зафиксирована: полоса скорости, центральная сцена, полоса карты 30%. В сцене ровно один элемент по приоритету, проигравший не показывается частично. Полная карточка плеера сворачивается в полоску через 8 с, полоска центр не занимает, поэтому скорость возвращается на 148sp. Пропущенный звонок держится 8 с и уходит в чип. Фильтр уведомлений задаётся только на `primary`.

### Что входит и что не входит

Входит: одна раскладка экрана поездки из четырёх полос, две ступени скорости, центральная сцена как слот с одним жильцом и приоритетом, строка метрик как штатный жилец, полоса карты ровно 30% с растворением, статус-строка с зарядами, связью, GPS, возрастом кадра и слотами под кнопку плеера и чип пропущенного, stale-метки и очистка значений в конце поездки, настройки райдера с переживанием перезапуска, высокий контраст, явные состояния деградации и режим `minimal-fallback` по кнопке, энергоконверт экрана и замеры `OKR-2`/`OKR-4` из журнала.

Границы с соседними эпиками — по [Epic map PRD](../../../../prd-velocompanion/prd-velocompanion.md#epic-map) и `Boundaries` тонкого эпика:

| Не здесь | Где | Почему граница именно такая |
|---|---|---|
| Рендер карты, тайлы, точка положения, атрибуция как содержимое, резервная позиция | `E03` | `E02` держит место, ровно 30%, раствор и зону точки; рендер, сеть и `G9` — `E03` (`ADR-013`) |
| Приём уведомлений, полезная нагрузка, очередь, карточка звонка, тайминги 3 с и 8 с | `E04` | `E02` строит слот, его геометрию и приоритет; конвейер и содержимое — `E04` (`G6`, `ADR-009`) |
| Карточка плеера, полоска, её 8 с, команды и `ack` | `E05` | `E02` резервирует полосу полоски и правило ступени; пульт — `E05` (`G7`, `ADR-008`) |
| Онбординг разрешений, special access, сопряжение | `E01`/`s07` | `E02` показывает только явные состояния отказа (`INV-5`), ни одного запроса разрешения не делает |
| Расчёт скорости, дистанции и времени | `E01`/`s08` | Их считает `primary` (`INV-13`, `AD-7`); `E02` только отображает и не имеет пути `ownFix → metrics` |
| Тетеринг, сеть на руле, состояние «нет карты» как сеть | `E06` | Сеть приходит на сетевом уровне, в кадре её нет (`INV-16`, `ADR-012`) |
| История поездок, Room, GPX, ландшафт и «поверни телефон» | второй этап (`A-3`, `OQ-5`, `A-9`) | Вне объёма: экран портретный по манифесту, история не хранится |

## Invariants

Пять правил, которые эпик объявляет сам; родительские `INV-4`, `INV-5`, `INV-8`, `INV-9`, `INV-10`, `INV-13`, `INV-14`, `INV-18`, `INV-19` наследуются и здесь не переписываются.

- **E02-INV-1 — Map height fixed:** The map band shall equal `floor(0.30 × content height)` in every state, including an expanded status rail.
- **E02-INV-2 — Stage from resident:** The speed stage shall change only with the center-stage resident kind or a three-digit value that does not fit.
- **E02-INV-3 — No companion metrics:** The companion shall not compute speed, distance, or elapsed time from any source other than telemetry frames.
- **E02-INV-4 — Rider enables fallback:** The companion shall enable the minimal-fallback mode only after a rider tap on the status-rail button.
- **E02-INV-5 — Slot source-agnostic:** The center stage shall accept every resident through one request model without detecting its source.

## Journeys and flows

Шесть путей райдера. Протагонист — Аня, собирательный райдер-коммьютер (`A-11`); её основной телефон — `primary`, старый телефон на руле — `companion`. Значимые моменты названы реальными числами.

**E02-UJ-1 — Первый взгляд на руль.** Аня закрепила `companion` на руле и запустила приложение; связи ещё нет, карты ещё нет (`E03`).
Получает: экран, на котором сразу видно, где скорость, где карта и что центр свободен.

1. Статус-строка развёрнута до 72dp и несёт «Связи нет · 3 с» и кнопку «Минимальный + свой GPS»; диалога, тоста и оверлея нет (E02-REQ-10, E02-REQ-86, E02-REQ-97).
2. Полоса скорости показывает `0` на ступени A, строка метрик — `0:00`, `0,0 км` и `0,0 км/ч`; через секунду без кадров значения помечаются «нет данных», а не выдают нули за живые (E02-REQ-26, E02-REQ-12, E02-REQ-135, E02-REQ-136).
3. Полоса карты занимает ровно 30% высоты и показывает честную заглушку: штрихованная подложка, «Нет карты», «Тетеринг на основном телефоне» (E02-REQ-56, E02-REQ-62, E02-REQ-63).
4. Первый кадр телеметрии оживляет цифру, в строке появляются часы, заряд `P 84 · C 61` и GPS 3D (E02-REQ-89, E02-REQ-91, E02-REQ-92, E02-REQ-106).
5. Значимый момент: на скорости 24 км/ч Аня видит цифру `24` в 148sp и карту под ней — и ни одного лишнего элемента (E02-REQ-12, E02-REQ-37).
6. Сбой: кадров нет 3 с → значения становятся stale, размер цифры не меняется (E02-REQ-101, E02-REQ-105).

**E02-UJ-2 — Скорость на ходу.** Аня едет; центр то свободен, то занят полноразмерной карточкой.
Получает: цифру, которая читается с вытянутой руки в обеих ступенях.

1. Центр свободен, цифра 148sp, полоса 260dp (E02-REQ-12).
2. В центре появляется полноразмерная карточка: цифра скачком уходит на 60sp, полоса сжимается до 92dp, метрики скрываются целиком (E02-REQ-13, E02-REQ-17, E02-REQ-85).
3. Карточка ушла: 148sp возвращается, метрики снова на месте (E02-REQ-12, E02-REQ-35).
4. Полоска плеера и чип пропущенного звонка появляются и исчезают — ступень остаётся A (E02-REQ-15, E02-REQ-16).
5. Значимый момент: на 104 км/ч цифра показывает три знака без сокращений, единица «км/ч» на месте и акцентом (E02-REQ-24, E02-REQ-20).
6. Сбой: системный шрифт выше 1.3× — цифра ужимается, но не обрезается и не опускается ниже 60sp (E02-REQ-19, E02-REQ-25, E02-REQ-158).

**E02-UJ-3 — Один жилец в центре.** Уведомление, плеер и звонок претендуют на центр по очереди.
Получает: ровно один элемент в центре и предсказуемый возврат того, что было.

1. Метрики как штатный жилец с приоритетом 100 (E02-REQ-36).
2. Приходит уведомление (800): метрики уходят за 180ms, карточка входит за 120ms (E02-REQ-28, E02-REQ-33, E02-REQ-34).
3. Пока карточка в центре, полная карточка плеера и полоска не видны ни частично, ни «хвостом» (E02-REQ-30, E02-REQ-32).
4. Звонок (900) прерывает текущего жильца за 120ms (E02-REQ-29).
5. После звонка прежний жилец возвращается через 600ms в том размере, в каком был (E02-REQ-35).
6. Значимый момент: на экране всё время ровно один элемент, и Аня ни разу не видит двух карточек рядом (E02-REQ-27, E02-REQ-46).

**E02-UJ-4 — Потеря связи и честные цифры.** Аня выехала из зоны, GATT порвался.
Получает: экран, который не врёт и не блокируется.

1. GATT рвётся: строка разворачивается до 72dp, «Связи нет · N с», карта остаётся на последнем кадре (E02-REQ-86, E02-REQ-67, E02-REQ-108).
2. Через 3 с все значения поездки помечаются stale: цвет, штриховка, чип «УСТАРЕЛО»; кегль не меняется (E02-REQ-101, E02-REQ-102, E02-REQ-103, E02-REQ-104).
3. Верхние 48dp карты продолжают растворяться в фоне, полоса не мигает (E02-REQ-59).
4. Аня нажимает «Минимальный + свой GPS»: режим включён кнопкой, значения остаются stale, своей позиции `E02` не рисует — это `E03` (E02-REQ-138, E02-REQ-139, E02-REQ-140, E02-REQ-68).
5. Значимый момент: связь вернулась — первый же кадр снимает метки, а режим остаётся решением райдера (E02-REQ-106, E02-REQ-139).

**E02-UJ-5 — Солнце, перчатки и настройки.** Аня в перчатках и на солнце открывает шторку настроек.
Получает: читаемость и три настройки, которые переживают перезапуск.

1. Тап по часам открывает шторку: «Карта: тёмная/светлая», «Высокий контраст», «Яркость экрана», фильтр уведомлений только для чтения (E02-REQ-92, E02-REQ-112, E02-REQ-114, E02-REQ-124).
2. «Светлая»: карта меняет тональность кроссфейдом 240ms, интерфейс остаётся тёмным, полосы не переезжают (E02-REQ-116, E02-REQ-117, E02-REQ-118).
3. «Высокий контраст»: прозрачности сняты, линии 2dp, раствор карты 24dp, контраст значений не ниже 7:1 (E02-REQ-60, E02-REQ-119, E02-REQ-127, E02-REQ-129).
4. Яркость 85%: применяется к окну, экран не гаснет; после перезапуска все три настройки на месте (E02-REQ-120, E02-REQ-121, E02-REQ-122, E02-REQ-126).
5. Значимый момент: на солнце Аня читает `37` и «км/ч», не прикрывая экран рукой (E02-REQ-127, E02-REQ-128).

**E02-UJ-6 — Поездка закончена.** Аня опускает шторку `primary` и нажимает «Закончить поездку» в уведомлении сервиса.
Получает: чистый экран, готовый к следующей поездке.

1. `ride_control(end)` приходит на `companion` (орган конца поездки — `E01`).
2. Живые значения очищаются: `0`, `0:00`, `0,0 км`, средняя `0,0`; прошлая поездка как текущая не показывается (E02-REQ-109, E02-REQ-135).
3. Ступень A и строка метрик на месте, stale-метки не остаются (E02-REQ-110, E02-REQ-111).
4. Значимый момент: экран готов к следующей поездке, а не показывает вчерашние 24,8 км (E02-REQ-109).

```mermaid
stateDiagram-v2
  [*] --> metrics
  metrics --> media: media resident 700
  metrics --> notification: notification 800
  metrics --> call: call 900
  media --> notification: notification 800
  media --> call: call 900
  notification --> call: call 900
  notification --> media: previous size after 600 ms
  call --> notification: queue non-empty
  call --> metrics: queue empty
  notification --> metrics: queue and media empty
  media --> metrics: session gone
```

## Requirements

Атомарные требования эпика в EARS. Префикс `E02-REQ-` уникален для файла; родительские `R8`, `R9`, `R10`, `R13`, `R30`, `R33` цитируются в скобках там, где требование эпика их уточняет, а `INV-n` и `ADR-nnn` — где оно их реализует. Вёрстка не пересказывается: размеры и токены берутся из [DESIGN.md](../../../ux-system-companion-screen/DESIGN.md), поведение — из [EXPERIENCE.md](../../../ux-system-companion-screen/EXPERIENCE.md#screen-bands-and-layout). Номера выданы один раз и не перенумеровываются: решения владельца продукта от 2026-12-11 добавили `E02-REQ-153..160`, поэтому они стоят в своих разделах, а не в конце файла.

### Композиция, тема и токены

- **E02-REQ-01 — One ride layout:** The companion shall render one ride layout with a status rail, a speed band, a center stage, and a map band. (R8)
- **E02-REQ-02 — Portrait only:** WHILE the ride layout is visible, the companion shall keep the window in portrait orientation. (A-9)
- **E02-REQ-03 — Edge to edge:** The companion shall draw the ride layout edge to edge and start the status rail below the system status bar.
- **E02-REQ-04 — No scrolling:** The companion shall not scroll, collapse, or drag any of the four ride layout bands.
- **E02-REQ-05 — Screen margin:** The companion shall inset every ride layout element by 16dp from the screen edge.
- **E02-REQ-06 — Band gap:** The companion shall separate the speed band from the center stage by 12dp.
- **E02-REQ-07 — Theme tokens:** The companion shall render every ride layout colour and text size from the Velocompanion theme tokens. (R10)
- **E02-REQ-08 — Single accent:** The companion shall use the accent token only for the speed unit, active controls, and the route line.
- **E02-REQ-09 — Dark theme:** The companion shall use the dark theme regardless of the system light theme. (R10)
- **E02-REQ-10 — No overlays:** IF the ride layout is visible, THEN the companion shall draw no dialog, toast, snackbar, or overlay above its bands. (INV-9)
- **E02-REQ-11 — Speed not tappable:** The companion shall not react to a tap on the speed value.

### Ступени скорости

- **E02-REQ-12 — Stage A:** WHILE no full-size card holds the center stage and the value fits, the companion shall render the speed at 148sp in a 260dp band. (R30)
- **E02-REQ-13 — Stage B:** WHILE a full-size card occupies the center stage, the companion shall render the speed value at 60sp in a 92dp band. (R30)
- **E02-REQ-14 — Resident decides stage:** The companion shall derive the speed stage only from the center-stage resident and the value width. (E02-INV-2)
- **E02-REQ-15 — Strip keeps stage A:** WHILE only the media strip is visible, the companion shall keep the speed at stage A.
- **E02-REQ-16 — Chip keeps stage A:** WHILE only the missed-call chip is visible, the companion shall keep the speed at stage A.
- **E02-REQ-17 — Discrete swap:** WHEN the speed stage changes, the companion shall swap the value by opacity crossfade within 120ms.
- **E02-REQ-18 — Reduce motion:** WHILE the system reports reduce motion, the companion shall change the speed stage without motion.
- **E02-REQ-19 — Speed floor:** The companion shall never render the speed value below 60sp. (R30)
- **E02-REQ-20 — Unit accent:** WHILE the speed value is visible, the companion shall render the unit "км/ч" in the accent token.
- **E02-REQ-21 — Unit size:** The companion shall render the unit at 20sp on stage A and at 14sp on stage B.
- **E02-REQ-22 — Tabular digits:** The companion shall render the speed digits with tabular figures and without leading zeros.
- **E02-REQ-23 — One line:** The companion shall keep the speed value on one line and never clip a digit.
- **E02-REQ-24 — Three digits:** WHEN the speed reaches 100 km/h or more, the companion shall render three digits without shortening the number.
- **E02-REQ-25 — Width fit:** IF three digits exceed the value measure, THEN the companion shall shrink the value and never clip a digit.
- **E02-REQ-26 — Zero:** WHEN the ride starts or the speed is zero, the companion shall render the digit 0 alone.
- **E02-REQ-157 — Stage B by width:** IF the value still does not fit at 60sp, THEN the companion shall apply stage B geometry and keep 60sp.
- **E02-REQ-158 — No clipping:** The companion shall never clip, truncate, or ellipsize a speed value.

### Центральная сцена и арбитраж

- **E02-REQ-27 — One resident:** The companion shall render at most one resident in the center stage at any time. (INV-18)
- **E02-REQ-28 — Priority order:** The companion shall order center-stage residents as call 900, notification 800, media 700, and metrics 100. (ADR-009)
- **E02-REQ-29 — Call preempts:** WHEN a call resident arrives, the companion shall replace the current resident within 120ms.
- **E02-REQ-30 — Notification hides media:** WHEN a notification resident arrives while media is shown, the companion shall hide the full card and the strip. (INV-18, ADR-008)
- **E02-REQ-31 — One transition:** The companion shall run no more than one center-stage transition at a time.
- **E02-REQ-32 — Loser never partial:** WHILE a resident holds the center stage, the companion shall not render the losing resident partially or beside it.
- **E02-REQ-33 — Sequential swap:** WHEN one resident replaces another, the companion shall exit the loser for 180ms and then enter the winner for 120ms (`STAGE_ENTER_MS`).
- **E02-REQ-34 — Card entry without a loser:** WHEN a resident enters the center stage with no departing resident, the companion shall fade it in over 180ms with an 8dp rise (`CARD_ENTER_MS`).
- **E02-REQ-35 — Return in previous size:** WHEN the last higher resident leaves, the companion shall restore the previous resident after 600ms in its previous size.
- **E02-REQ-36 — Metrics by default:** WHILE nothing higher is active, the companion shall render the metrics row in the center stage.
- **E02-REQ-37 — Stage never empty:** The companion shall never render the center stage empty.
- **E02-REQ-38 — Card width:** The companion shall render a full-size card 328dp wide with a 28dp corner radius.
- **E02-REQ-39 — Card material:** The companion shall fill a card with the surface-over-map token at 0.92 opacity and a 1dp hairline border.
- **E02-REQ-40 — Card centre:** The companion shall place the card centre 48dp below the screen centre.
- **E02-REQ-41 — Card max height:** The companion shall cap the card height at 360dp.
- **E02-REQ-42 — Card floor:** The companion shall keep the card bottom no deeper than the overlap limit below the map top.
- **E02-REQ-43 — Card shadow:** The companion shall draw a card shadow of 0 8dp 24dp at 45% black.
- **E02-REQ-44 — Forbidden in stage:** The companion shall not render a dialog, confirmation, banner, or connection error in the center stage. (INV-4)
- **E02-REQ-45 — Settings over call:** WHILE a call resident is shown, the companion shall not open the settings sheet.
- **E02-REQ-46 — Resident shape:** The companion shall describe every resident with a kind, a priority, a size class, and a source.

### Шов расширения сцены

- **E02-REQ-47 — One request model:** The companion shall route every center-stage item through one resident request. (E02-INV-5)
- **E02-REQ-48 — Slot knows no source:** The companion shall keep resident detection outside the center stage. (E02-INV-5)
- **E02-REQ-49 — Strip outside the stage:** The companion shall render the media strip in its own 328dp by 56dp band, 12dp above the map band.
- **E02-REQ-50 — Strip with metrics:** WHILE the strip is visible, the companion shall raise the metrics row by 68dp and keep it visible.
- **E02-REQ-51 — Strip hides:** WHEN a full-size card enters the center stage, the companion shall hide the strip within 120ms.
- **E02-REQ-52 — Unknown kind:** IF a resident request carries an unknown kind, THEN the companion shall ignore it and keep the current resident.
- **E02-REQ-53 — Full-size class:** The companion shall classify only cards, calls, and the full media card as full-size residents.
- **E02-REQ-54 — New kind:** WHEN a new resident kind arrives, the companion shall route it through the same request model.
- **E02-REQ-55 — Metrics resident:** The companion shall render the metrics row as a resident with priority 100 and no source pipeline.

### Признак звонка на проводе

Решение владельца продукта 2026-12-11: признак звонка едет аддитивным значением существующего поля `event`, раскладка кадра и major не меняются; запись в [ADR-009](../../../../arch-velocompanion/adr/ADR-009-notification-zone-payload.md) и в каталог кадров ведёт архитектор. Слот от этого не зависит: `Call` — жилец с приоритетом 900, и откуда он пришёл, решает источник (E02-REQ-47, E02-REQ-48).

- **E02-REQ-153 — Call signal:** WHEN a call rings on the primary, the primary shall set `event` to call (5) in the notification frame. (ADR-009)
- **E02-REQ-154 — Missed signal:** WHEN a call is missed on the primary, the primary shall set `event` to missed_call (4) in the notification frame. (ADR-009)
- **E02-REQ-155 — No guessing:** IF the primary has no reliable call signal, THEN the primary shall send the notification frame with `event` posted.
- **E02-REQ-156 — Safe default priority:** WHEN a notification frame carries `event` posted, the companion shall place the card at priority 800. (ADR-009)

### Полоса карты

- **E02-REQ-56 — Exactly 30%:** The companion shall keep the map band at `floor(0.30 × content height)` in every state. (R33, E02-INV-1)
- **E02-REQ-57 — Reference height:** The companion shall render the map band 234dp high at a 780dp content height.
- **E02-REQ-58 — No handle:** The companion shall not offer a drag handle, a resize gesture, or a map expansion on the map band.
- **E02-REQ-59 — Fade:** The companion shall fade the top 48dp of the map band into the background colour.
- **E02-REQ-60 — Fade high contrast:** WHILE high contrast is on, the companion shall shorten the map fade to 24dp.
- **E02-REQ-61 — No chrome:** The companion shall draw no border, shadow, or corner radius on the map band.
- **E02-REQ-62 — Placeholder:** WHILE no map renderer is installed, the companion shall fill the band with an explicit placeholder state.
- **E02-REQ-63 — Placeholder content:** The companion shall render the placeholder with the sunken surface, a 4% hatch, "Нет карты", and the tethering hint.
- **E02-REQ-64 — Attribution reserved:** The companion shall reserve the bottom-right corner of the map band for attribution above the gesture bar.
- **E02-REQ-65 — Puck zone reserved:** The companion shall reserve a puck zone of radius 56dp centred at 62% of the map band height.
- **E02-REQ-66 — No spinner:** The companion shall not show a loading spinner in the map band for more than 2 s.
- **E02-REQ-67 — Last frame:** IF the link drops, THEN the companion shall keep the last map frame and keep fading its top.
- **E02-REQ-68 — No own position:** The companion shall not draw its own position in the map band outside the minimal-fallback mode. (INV-14)

### Налезание карточки

Один предел, один источник: связывает доля полосы — `floor(0.27 × band height)`. Число 64dp из PRD и EXPERIENCE — округление эталона 780dp, точное значение `234 × 0.27 = 63.18 → 63dp`; самостоятельным лимитом оно не является, поэтому второго предела в контракте нет (E02-REQ-42, E02-REQ-69, E02-REQ-74).

- **E02-REQ-69 — Overlap limit:** The companion shall keep card overlap at or below `floor(0.27 × map band height)`. (INV-19)
- **E02-REQ-70 — Reference overlap:** WHILE the content height is 780dp, the companion shall keep card overlap at the exact floor, 63dp.
- **E02-REQ-71 — Puck never covered:** The companion shall never cover the puck zone with a center-stage resident. (INV-19)
- **E02-REQ-72 — Attribution never covered:** The companion shall never cover the map attribution with a center-stage resident. (INV-19)
- **E02-REQ-73 — Visible map floor:** The companion shall keep at least 73% of the map band visible in every state.
- **E02-REQ-74 — Long text clamp:** WHEN a card text grows, the companion shall clamp the card at the overlap limit.
- **E02-REQ-75 — Overlap at scale:** WHILE the system font scale is above 1.3, the companion shall keep the card overlap within the limit.

### Метрики

«Ширина экрана» здесь и в E02-REQ-82 — ширина окна приложения в dp, а не ширина контента внутри полей 16dp: на экране 360dp контент занимает 328dp, но колонок по-прежнему три, потому что порог 340dp считается от окна.

- **E02-REQ-76 — Three values:** WHILE the metrics row is visible, the companion shall show elapsed time, distance, and average speed.
- **E02-REQ-77 — Labels:** The companion shall label the metrics ВРЕМЯ, ДИСТАНЦИЯ, and СРЕДНЯЯ at 12sp in the secondary text token.
- **E02-REQ-78 — Time format:** The companion shall show the elapsed time as H:MM or HH:MM in 24-hour form.
- **E02-REQ-79 — Distance format:** The companion shall show the distance in kilometres with one decimal and full units.
- **E02-REQ-80 — Average derived:** The companion shall compute the average speed as distance divided by elapsed from primary frames. (AD-7)
- **E02-REQ-81 — Derived marked:** The companion shall mark the average speed as derived in the accessibility semantics.
- **E02-REQ-82 — Two columns:** WHILE the screen width is below 340dp, the companion shall show two columns and drop the average first.
- **E02-REQ-83 — Values from primary:** The companion shall take speed, distance, and elapsed time only from telemetry frames. (INV-13)
- **E02-REQ-84 — No own metrics:** The companion shall not compute distance, speed, or elapsed time from its own sensors. (E02-INV-3)
- **E02-REQ-85 — Metrics hidden:** WHILE a full-size card occupies the center stage, the companion shall hide the metrics row entirely.

### Статус-строка

- **E02-REQ-86 — Rail height:** The companion shall render the status rail 32dp high and expand it to 72dp while the link is down.
- **E02-REQ-87 — Link dot:** The companion shall show the link state as an 8dp dot: green for live frames, amber for stale, red for no link.
- **E02-REQ-88 — Frame age:** WHILE the last frame is 3 s old or older, the companion shall show the frame age in whole seconds.
- **E02-REQ-89 — Batteries:** The companion shall show both battery levels as P nn and C nn. (R13)
- **E02-REQ-90 — Battery danger:** WHEN a battery level is below 15%, the companion shall render that level in the danger token.
- **E02-REQ-91 — GPS:** The companion shall show the GPS state as no fix, 2D, or 3D. (R13)
- **E02-REQ-92 — Clock and settings:** The companion shall show the clock and open the settings sheet on a tap on the clock.
- **E02-REQ-93 — Player button:** WHILE no media pipeline is present, the companion shall not render the 44dp player button.
- **E02-REQ-94 — Chip slot:** The companion shall reserve a 28dp missed-call chip slot with a 44dp touch target left of the clock.
- **E02-REQ-95 — Chip absent:** WHILE no missed call is pending, the companion shall not render the chip in the status rail.
- **E02-REQ-96 — Rail taps:** The companion shall react to taps on the status rail only on the clock, the player button, and the chip.
- **E02-REQ-97 — Expanded rail:** WHILE the link is down, the companion shall show "Связи нет · N с" and one 48dp button "Минимальный + свой GPS".
- **E02-REQ-98 — Rail eats stage:** WHILE the status rail is expanded, the companion shall keep the map band at 30% and take the extra 40dp from the center stage. (E02-INV-1)
- **E02-REQ-99 — Rail never covered:** The companion shall keep the status rail visible and uncovered in every state.
- **E02-REQ-100 — Version mismatch:** WHILE the link reports incompatible versions, the companion shall show "Версии несовместимы" in the status rail.

### Stale и конец поездки

- **E02-REQ-101 — Stale after 3 s:** WHEN no telemetry frame arrives for 3 s, the companion shall mark every displayed ride value stale. (INV-8)
- **E02-REQ-102 — Stale colour:** WHILE a ride value is stale, the companion shall render the last value in the stale token.
- **E02-REQ-103 — Stale hatch:** WHILE a ride value is stale, the companion shall add a 2dp diagonal hatch below the value.
- **E02-REQ-104 — Stale chip:** WHILE ride values are stale, the companion shall show the "УСТАРЕЛО" chip in the status rail.
- **E02-REQ-105 — Not colour only:** The companion shall mark stale values with colour, hatch, and the word together.
- **E02-REQ-106 — Clear on fresh:** WHEN a fresh telemetry frame arrives, the companion shall remove every stale mark.
- **E02-REQ-107 — Keep last value:** WHILE a ride value is stale, the companion shall keep showing the last received value.
- **E02-REQ-108 — No block on drop:** IF the BLE link drops, THEN the companion shall keep the ride layout interactive without a blocking dialog. (INV-9)
- **E02-REQ-109 — End clears values:** WHEN `ride_control(end)` arrives, the companion shall clear every live value and hide the previous ride. (R6)
- **E02-REQ-110 — End state:** WHEN the ride ends, the companion shall keep stage A and the metrics row visible.
- **E02-REQ-111 — End clears stale:** WHEN the ride ends, the companion shall stop marking values stale.

### Настройки и тема

- **E02-REQ-112 — One sheet:** The companion shall open one settings sheet, and only from the clock in the status rail.
- **E02-REQ-113 — Sheet level:** The companion shall keep the settings sheet at one level, closed by a downward swipe or a scrim tap.
- **E02-REQ-114 — Map tone setting:** The companion shall offer the map tone setting with two values, dark and light. (R8)
- **E02-REQ-115 — Tone default:** The companion shall apply the dark map tone by default.
- **E02-REQ-116 — Tone independent:** The companion shall apply the map tone setting independently of the interface theme. (R31)
- **E02-REQ-117 — Tone crossfade:** WHEN the rider changes the map tone, the companion shall crossfade the map style over 240ms.
- **E02-REQ-118 — Tone no reflow:** WHEN the rider changes the map tone, the companion shall not move bands or recreate cards.
- **E02-REQ-119 — Contrast setting:** The companion shall offer a high contrast setting with on and off. (R10)
- **E02-REQ-120 — Brightness range:** The companion shall offer a screen brightness setting from 20% to 100% with 75% as default. (R8)
- **E02-REQ-121 — Brightness window:** The companion shall apply the brightness setting to the window attributes and not to a wakelock. (AD-10)
- **E02-REQ-122 — Settings persist:** The companion shall persist map tone, high contrast, and brightness across restarts. (R8)
- **E02-REQ-123 — No profiles:** The companion shall not offer screen profiles or a profile switcher.
- **E02-REQ-124 — Filter read-only:** The companion shall show the notification filter row read-only with the hint that it changes on the primary. (R17)
- **E02-REQ-125 — Link read-only:** The companion shall show the link row read-only with the link state and the frame age.
- **E02-REQ-126 — Screen on:** WHILE the ride layout is visible, the companion shall keep the screen on with `FLAG_KEEP_SCREEN_ON`. (AD-10)

### Контраст

- **E02-REQ-127 — Contrast floor:** WHILE high contrast is on, the companion shall keep every ride value at a contrast ratio of 7:1 or higher. (INV-10)
- **E02-REQ-128 — Normal mode too:** The companion shall render ride values with token pairs that reach 7:1 in normal mode as well. (INV-10)
- **E02-REQ-129 — No transparency:** WHILE high contrast is on, the companion shall remove transparency under value text.
- **E02-REQ-130 — Stale readable:** The companion shall keep the stale token at 7:1 or higher on the background.
- **E02-REQ-131 — Attribution floor:** The companion shall keep the map attribution at 4.5:1 or higher in both map tones.

### Деградации и minimal-fallback

- **E02-REQ-132 — Denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride layout reachable. (INV-5)
- **E02-REQ-133 — Denied content:** The companion shall name what the rider loses in a denied state and offer one 48dp action.
- **E02-REQ-134 — Unavailable:** IF a capability is unavailable on the device, THEN the companion shall show the reason instead of a dead control.
- **E02-REQ-135 — Zeros before data:** WHEN the ride layout becomes visible, the companion shall show 0, 0:00, and 0,0 km before the first frame.
- **E02-REQ-136 — Awaiting data:** IF no telemetry frame arrives within 1 s, THEN the companion shall render each ride value as an em dash in the muted token.
- **E02-REQ-159 — Never both:** The companion shall never mark one ride value as awaiting data and stale at once.
- **E02-REQ-160 — Plain dash:** The companion shall render the awaiting-data dash without a hatch, a chip, or the stale colour, at 7:1 contrast or higher.
- **E02-REQ-137 — No link at start:** WHILE the link is down at startup, the companion shall show the expanded rail and keep the layout intact.
- **E02-REQ-138 — Fallback offered:** WHILE the link is down longer than 5 s, the companion shall offer the fallback button and not enable the mode. (INV-14, E02-INV-4)
- **E02-REQ-139 — Fallback by tap:** WHEN the rider taps the fallback button, the companion shall toggle the mode and show the state in the status rail. (E02-INV-4)
- **E02-REQ-140 — Fallback no metrics:** WHILE the minimal-fallback mode is on, the companion shall keep every ride value stale. (INV-14, INV-15)
- **E02-REQ-141 — Fallback denied:** IF the location permission is denied, THEN the companion shall disable the fallback button and show the reason.
- **E02-REQ-142 — Fallback label:** The companion shall label the fallback position as "GPS телефона на руле".

### Энергия, первый кадр и замеры

- **E02-REQ-143 — No sub-second timers:** The companion shall not schedule a ride-layout timer more often than once per second. (AD-10)
- **E02-REQ-144 — No redraw when off:** WHILE the screen is off, the companion shall not redraw the map band. (AD-10)
- **E02-REQ-145 — Draw in step:** WHEN a telemetry frame is applied, the companion shall draw the new values within 32ms.
- **E02-REQ-146 — Draw journal:** WHEN a telemetry frame is applied, the companion shall journal one `draw` line with the sample and draw timestamps. (OKR-2)
- **E02-REQ-147 — Pixel latency:** The companion shall keep the p95 sample-to-draw latency at 2000 ms or lower. (OKR-2)
- **E02-REQ-148 — First draw journal:** WHEN the ride screen draws its first ride value, the companion shall journal `first_draw` with `sinceStart`. (OKR-4)
- **E02-REQ-149 — First draw budget:** The companion shall keep `first_draw.sinceStart` at 8 s or lower. (OKR-4)
- **E02-REQ-150 — Stage journal:** WHEN the speed stage changes, the companion shall journal the change with the resident kind.
- **E02-REQ-151 — Journal extension:** The companion shall extend the session journal format with the draw, stage, and settings events and keep the golden-line test green. (ADR-014)
- **E02-REQ-152 — Battery run:** The companion shall hold the ride layout through the G10 discharge run without a wakelock. (OKR-3)

## Rules, edge cases and failure modes

| Случай | Что делает продукт | Требование |
|---|---|---|
| Кадров нет с самого старта | Прочерк «—» в приглушённом цвете, без штриховки и без чипа; нули живут только первую секунду | E02-REQ-135, E02-REQ-136, E02-REQ-160 |
| Кадров нет 3 с посреди поездки | Последнее значение на месте, цвет stale, штриховка, чип «УСТАРЕЛО» в строке статуса | E02-REQ-101, E02-REQ-102, E02-REQ-103, E02-REQ-104 |
| Показатель ждёт данных и устарел одновременно | Невозможно: одно значение несёт ровно одну метку | E02-REQ-159 |
| Разрыв GATT | Строка разворачивается, карта на последнем кадре, диалога нет | E02-REQ-86, E02-REQ-67, E02-REQ-108 |
| Отказ в разрешении на локацию (резерв) | Кнопка резерва неактивна с причиной, экран поездки жив | E02-REQ-132, E02-REQ-141 |
| Режим `minimal-fallback` включён | Значения остаются stale, своя позиция — только `E03` | E02-REQ-140, E02-REQ-68 |
| Скорость 100 км/ч и выше | Три знака без сокращений; при нехватке ширины значение ужимается до 60sp, дальше — геометрия ступени B; цифра не обрезается никогда | E02-REQ-24, E02-REQ-25, E02-REQ-157, E02-REQ-158 |
| Системный шрифт выше 1.3× | Скорость в sp, не ниже 60sp и без обрезки; метрики в две колонки; карточка растёт до 360dp; налезание держится | E02-REQ-19, E02-REQ-41, E02-REQ-75, E02-REQ-82, E02-REQ-158 |
| Уведомление при играющей музыке | Скрыты и полная карточка, и полоска; плеер не ставится на паузу | E02-REQ-30, E02-REQ-32 |
| Жилец выше по приоритету ушёл | Прежний жилец возвращается через 600ms в прежнем размере | E02-REQ-35 |
| Пришёл звонок во время карточки | Вытеснение за 120ms, шторка настроек не открывается | E02-REQ-29, E02-REQ-45 |
| Длинный текст карточки | Карточка не опускается ниже предела налезания — 27% полосы, на эталоне 63dp; точка и атрибуция видны | E02-REQ-42, E02-REQ-69, E02-REQ-74, E02-REQ-71, E02-REQ-72 |
| Налезание: 27% против 64dp из PRD | Связывает формула `floor(0.27 × band)`; 64dp — округление эталона, точное значение на 234dp равно 63dp | E02-REQ-69, E02-REQ-70 |
| Карты ещё нет (до `E03`) | Честная заглушка вместо пустоты; спиннер не дольше 2 с | E02-REQ-62, E02-REQ-63, E02-REQ-66 |
| Неизвестный вид жильца | Запрос отброшен, текущий жилец остаётся | E02-REQ-52 |
| Версии несовместимы | Строка «Версии несовместимы», экран поездки остаётся доступным | E02-REQ-100 |
| Поездка закончена | Значения очищены, прошлая поездка не показывается | E02-REQ-109, E02-REQ-110, E02-REQ-111 |
| Райдер листает шторку при звонке | Шторка не открывается, пока звонок на сцене | E02-REQ-45 |
| Настройка изменена | Применяется сразу, сохраняется и переживает перезапуск | E02-REQ-117, E02-REQ-122 |
| Экран погас | Карта не перерисовывается, таймеров чаще 1 Гц нет | E02-REQ-143, E02-REQ-144 |

## Instrumentation

Все числа снимаются локальным журналом на `companion`, выгружаются вручную и сводятся по `sessionId` (`INV-7`, `A-8`); аналитики и crash reporting нет. События добавляются к формату `docs/journal-format-v1.md` и проходят общий golden-line тест, поэтому формат не разъезжается между модулями (`ADR-014`).

| Событие журнала | Что доказывает | Ключи |
|---|---|---|
| `first_draw` | `OKR-4`: первый кадр отрисован на руле | `sinceStart`, `latencyMs` |
| `draw` | `OKR-2`: путь сэмпл → отрисовка | `sampleAt`, `drawAt`, `latencyMs` |
| `frame_gap` | `INV-8`: возраст кадра | `gapMs` |
| `stale` | `G4`: метки через 3 с | `gapMs`, `values` |
| `stage` | `R30`: смена ступени и её причина | `from`, `to`, `resident` |
| `overlap` | `INV-19`: налезание на карту | `cardBottom`, `navTop`, `ratio` |
| `settings` | `R8`: настройка райдера | `key`, `value` |
| `ride_end` | `R6`: очистка значений | `valuesCleared` |

| Замер | Полоса Passable | Как снимается |
|---|---|---|
| `OKR-2` p95 от сэмпла до отрисовки | 2000 мс, цель Good 1000 мс | `draw.latencyMs` по 20-минутной поездке, `sampleAt` пересчитан по `time_sync` (E02-REQ-146, E02-REQ-147) |
| `OKR-3` работа с включённым экраном | 4 ч, цель Good 6 ч | полный разряд от 100% в раскладке поездки, экран включён, запись в журнал (E02-REQ-152) |
| `OKR-4` старт сессии до первого кадра | 8 с, обязательный минимум Good 4 с | 20 холодных стартов, `first_draw.sinceStart` из журнала `companion` (E02-REQ-148, E02-REQ-149) |

**Что проверяется на JVM, на эмуляторе и только на двух телефонах.** Физического стенда сейчас нет, эмулятор подключается, но BLE у него нет; поэтому кадры в проверках на JVM и эмуляторе приходят от фейкового источника и loopback-транспорта, а эфир, солнце и батарея остаются за двумя телефонами.

| Только JVM | Эмулятор | Только два телефона |
|---|---|---|
| golden-line журнала, `draw`, `stage`, `settings` (E02-REQ-151) | Скриншоты четырёх полос и обеих ступеней (E02-REQ-01, E02-REQ-12, E02-REQ-13) | Реальные 3 с до stale на разрыве, `G4` (E02-REQ-101) |
| Метки «ждём данные» и stale в теме: прочерк в `textMuted`, цвет `#E8C766` без штриховки у прочерка (E02-REQ-136, E02-REQ-160) | Скриншот-тест двух состояний: «—» без штриховки и чипа против последнего значения со штриховкой и чипом «УСТАРЕЛО» в статус-строке (E02-REQ-102, E02-REQ-103, E02-REQ-104, E02-REQ-159) | — |
| Арбитраж слота: приоритеты, вытеснение, возврат через 600ms (E02-REQ-27..E02-REQ-35) | Налезание: `uiautomator`-дамп границ карточки, карты и полосы против `floor(0.27 × band)` (E02-REQ-42, E02-REQ-69, E02-REQ-70, E02-REQ-74) | Контраст на солнце, `G5` (E02-REQ-127, E02-REQ-128) |
| Stale 3 с на инъецированных часах (E02-REQ-101) | Раствор 48dp и 24dp в высоком контрасте (E02-REQ-59, E02-REQ-60) | `OKR-2` p95 на эфире (E02-REQ-147) |
| Формат чисел, средняя, две колонки (E02-REQ-78..E02-REQ-82) | Edge-to-edge и системные жесты (E02-REQ-03) | Первый кадр после холодного старта (E02-REQ-149) |
| Настройки через `DataStore` и перезапуск процесса (E02-REQ-122) | Шторка настроек и её единственный уровень (E02-REQ-112, E02-REQ-113) | `G10`: полный разряд (E02-REQ-152) |
| Деградации и режим резерва на фейковых `Capability` (E02-REQ-132..E02-REQ-141) | Кегль выше 1.3×: значение ужимается до 60sp, затем геометрия ступени B, цифры целиком (E02-REQ-25, E02-REQ-75, E02-REQ-157, E02-REQ-158) | Яркость окна на реальной панели (E02-REQ-121) |

Ничего не поставляется в `companion` без прогона по чек-листу на физическом устройстве (`AGENTS.md`), но истории `E02` закрываются и без стенда — на JVM и эмуляторе; `G4`, `G5`, `G10` и `OKR-2` остаются открытыми до появления двух телефонов.

## Seams

| Другая сторона | Что нужно эпику | Кто владеет | Что делает эпик, когда недоступно |
|---|---|---|---|
| `E01` Link and session | Кадры `telemetry` и `ride_control`, состояние связи и возраст кадра | `epic-e01-link-and-session` | Показывает нули и «Нет данных», затем stale; собственных метрик не считает (`E02-INV-3`) |
| `E03` Map and position | Ничего в этом эпике: место, 30%, раствор и зона точки уже стоят | `epic-e03-map-and-position` | Показывает заглушку «Нет карты» и держит зону точки свободной |
| `E04` Notification zone | Запросы жильцов `Notification`, `MissedCall`, `Call` и значение фильтра | `epic-e04-notification-zone` | Сцена живёт на метриках; уровни 800 и 900 проверяются фейковым источником |
| `E05` Media remote | Запрос жильца `Media` и видимость полоски | `epic-e05-media-remote` | Полоса полоски и правило ступени A стоят пустыми; кнопка плеера скрыта |
| `E06` Companion internet | Ничего: сеть на уровне ОС, в кадре её нет (`INV-16`) | `epic-e06-companion-internet` | Заглушка карты не зависит от сети и не обещает загрузку |
| Android окно и `DataStore` | Яркость окна, `FLAG_KEEP_SCREEN_ON`, хранение настроек | ОС | Явное состояние настройки вместо тихого отказа |
| Стенд `A-8` | `G4`, `G5`, `G10`, `OKR-2` на двух телефонах | тестировщик, вручную | Полосы не сняты: эпик не готов, но истории закрываются на JVM и эмуляторе |

### Шов центральной сцены

Слот не знает, откуда пришёл жилец, и не решает, что важнее по содержанию: он получает готовый запрос и держит одну сцену. Запрос жильца описывается поведением, а не кодом: **вид** (metrics, notification, missed-call, call, media), **приоритет** (100, 700, 800, 900), **класс размера** (inline или full-size), **источник** (какой конвейер его произвёл) и **причина ухода** (истёк таймер, снят источником, вытеснен). Имена типов, пакетов и полей — работа технического дизайна эпика, здесь только контракт поведения.

| Источник | Появится в | Что видит слот | Приоритет | Класс | Что источник обязан дать |
|---|---|---|---|---|---|
| metrics (`E02`) | сразу | Три колонки: время, дистанция, средняя | 100 | inline | Значения из кадров `primary`; ступень не меняет |
| notification (`E04`) | `E04` | Иконка, отправитель, текст, мета | 800 | full-size | Содержимое и таймер 3 с; текст уже обрезан на `primary` |
| missed-call (`E04`) | `E04` | Карточка «Пропущенный звонок» на 8 с, затем чип | 800 | full-size | Признак `missed_call` и переход в чип |
| call (`E04`) | `E04` | Имя, «на основном телефоне», рамка `danger` | 900 | full-size | Признак звонка `event = call` (5) по ADR-009; без надёжного признака — `event` posted и уровень 800 |
| media card (`E05`) | `E05` | Полная карточка 196dp с тремя кнопками | 700 | full-size | Трек, исполнитель, состояние; свои 8 с и сворачивание |
| media strip (`E05`) | `E05` | Отдельная полоса, не жилец | — | полоса | Видимость по активности сессии, не по play/pause |

Три следствия для `E04` и `E05`, чтобы расширение не потребовало переделки слота:

1. **Новый вид — новый запрос, а не новый виджет.** `E04` и `E05` не рисуют свои контейнеры поверх экрана: они отдают запрос, слот сам решает размер, вход, выход и возврат (E02-REQ-47, E02-REQ-54).
2. **Тайминги живут у источника.** Три секунды уведомления, восемь секунд пропущенного и восемь секунд полной карточки плеера считает тот, кто создал жильца; слот получает причину ухода (E02-REQ-46).
3. **Полоска — не жилец.** Она в своей полосе, живёт вместе с метриками и скрывается при полноразмерной карточке, поэтому ступень скорости от неё не зависит (E02-REQ-49, E02-REQ-15).

## Product specifics

### Consumer product

Экран поездки — единственная поверхность продукта, и райдер смотрит на него на скорости. Тон микрокопии наследуется от `E01`: коротко, фактически, без восклицаний и без похвалы. Состояния называются своими именами — «Связи нет · 4 с», «Нет данных», «Устарело», «Нет карты», «Версии несовместимы»; числа пишутся арабскими цифрами, единицы — полностью («24,8 км», «1:12», «37»), время — 24 часа. Ошибка не превращается в диалог: любое состояние живёт в полосе, строке статуса или сцене (INV-5, INV-9).

Платформа одна — Android, iOS вне выреза (OQ-3). Монетизации в эпике нет: раскладка, настройки и контраст бесплатны (OQ-4). Рекламы, баннеров, «потяни, чтобы обновить» и счётчиков непрочитанных на экране нет ни в одном состоянии.

### Embedded and hardware

`companion` — телефон 2017–2019 на руле (`A-8`, `AS-6`), а не приборная панель: экран 5–5,5″, батарея около 3000 мА·ч, солнце и перчатки. Отсюда три жёстких правила эпика: контраст значений не ниже 7:1 (`INV-10`), цели не меньше 44dp и 48dp для нажатий в перчатках, и экран держится `FLAG_KEEP_SCREEN_ON` с яркостью из настроек, а не wakelock'ом (E02-REQ-126, E02-REQ-121). Тёмная тема обязательна: она не украшение, а половина энергоконверта и читаемости. Разогрев и просадка частоты кадров на старом GPU — риск `OKR-3`, поэтому таймеров чаще 1 Гц на экране нет (E02-REQ-143).

## Changes to the parent

Изменений в PRD этот эпик не требует: `R8`, `R9`, `R10`, `R13`, `R30`, `R33`, `INV-4`, `INV-5`, `INV-8`, `INV-9`, `INV-10`, `INV-13`, `INV-14`, `INV-18`, `INV-19` и решение `OQ-13` покрывают всё, что здесь записано. Решения владельца продукта от 2026-12-11 приняты и внесены в контракт; ниже — что из них меняет родительские документы и что не применено на этом прогоне.

| Что | Кому | Почему и что будет, если не принять |
|---|---|---|
| Признак входящего звонка: аддитивное значение `event = call` (5) в кадре `notification`, раскладка кадра и major не меняются; `missed_call` (4) — для пропущенного; без надёжного признака `event` остаётся `posted` и карточка идёт на 800 | архитектор: запись в `AD-9`, [ADR-009](../../../../arch-velocompanion/adr/ADR-009-notification-zone-payload.md) и каталог кадров — **принято владельцем 2026-12-11, ведёт архитектор** | Без значения уровень 900 существует только как контракт слота, а отдельной карточки звонка в `E04` не будет (E02-REQ-153..E02-REQ-156) |
| Предел налезания: PRD `R14`/`R23` и [EXPERIENCE.md](../../../ux-system-companion-screen/EXPERIENCE.md#screen-bands-and-layout) называют «не больше 27%, то есть 64dp на эталоне 780dp» | Джон (PRD) и Sally (UX): 27% от 234dp — это 63dp, поэтому 64dp стоит переписать как округление | 1dp расхождения хватает, чтобы приёмка спорила о числе; контракт связывает 27%, а тест на эталоне проверяет 63dp (E02-REQ-69, E02-REQ-70) |
| Прочерк «Нет данных» рисуется токеном `colors.textMuted`, который обязан появиться в палитре | Sally: в [DESIGN.md](../../../ux-system-companion-screen/DESIGN.md#colors) такого токена нет (есть `text-tertiary` с 4.36:1) | Прочерк стоит на месте значения поездки, поэтому ему нужен токен с контрастом не ниже 7:1, иначе на солнце он исчезнет и райдер не отличит «нет данных» от пустого места (E02-REQ-07, E02-REQ-160) |
| Чип «УСТАРЕЛО» живёт в статус-строке, а не над строкой метрик | Sally: правило в [DESIGN.md](../../../ux-system-companion-screen/DESIGN.md#components) (`stale-mark`) и в [EXPERIENCE.md](../../../ux-system-companion-screen/EXPERIENCE.md#component-patterns) ставит его над строкой метрик — нужно привести к решению | Две разные точки на экране для одной метки; `E02` строит строку статуса, поэтому без правки вёрстка разойдётся с контрактом (E02-REQ-104) |
| Обрезка скорости по ширине запрещена: знаки не режутся никогда, значение ужимается до 60sp, дальше — геометрия ступени B | Sally: [DESIGN.md](../../../ux-system-companion-screen/DESIGN.md#typography) при шрифте выше 1.3× разрешает «обрезку по ширине» — это правило отменяется решением владельца | Обрезанная цифра врёт о скорости, а ступень B посреди свободной сцены останется необъяснённой (E02-REQ-25, E02-REQ-157, E02-REQ-158) |
| Строка в правиле 1 [EXPERIENCE.md](../../../ux-system-companion-screen/EXPERIENCE.md#screen-bands-and-layout): разворот статус-строки до 72dp уносит 40dp из центральной сцены, а не из карты | Sally (UX-контракт) | Сегодня это следует из правила 1, но не сказано словами; без строки София может решить иначе и сломать `R33` (E02-REQ-98) |

## Chunky story slice map

### Компоненты объёма

Тринадцать проверяемых составляющих. «JVM и эмулятор» — обычные тесты, Compose-тесты и скриншоты без BLE; «два телефона» — прогон по `adb` на стенде `A-8`, которого сейчас нет.

| ID | Что делается | R | INV | AD / ADR | Гейт | JVM и эмулятор | Два телефона |
|---|---|---|---|---|---|---|---|
| C-1 | Четыре полосы, тёмная тема и токены DESIGN.md, edge-to-edge, портрет | R8, R9, R10 | INV-5, INV-9, INV-10 | AD-7, AD-10, AD-14 / ADR-010, ADR-014 | G1, V1 | Размеры полос, тема, 16dp и 12dp на JVM; скриншот полос и системных вставок на эмуляторе | Нет |
| C-2 | Полоса скорости: 148sp и 60sp, единица, табличные цифры, три знака, ноль, fit без обрезки | R9, R30 | E02-INV-2 | AD-7 / ADR-014 | V1 | Правило ступени и fit на JVM; обе ступени, три знака и 1.3× на эмуляторе | Нет |
| C-3 | Центральная сцена: один жилец, приоритеты 900/800/700/100, вытеснение и возврат, геометрия карточки | R9, R30 | INV-4, INV-18 | AD-8, AD-9 / ADR-008, ADR-009 | V2 | Арбитраж и геометрия на JVM; карточка-заглушка на эмуляторе | Нет |
| C-4 | Шов расширения: один запрос жильца, класс размера, неизвестный вид, полоса полоски | — | INV-18 | AD-8, AD-9, AD-14 / ADR-008, ADR-009, ADR-014 | V2 | Модель запроса и полоса 56dp на JVM и эмуляторе | Нет |
| C-5 | Полоса карты: ровно 30%, раствор 48dp и 24dp, заглушка, зоны точки и атрибуции | R33 | INV-19, E02-INV-1 | AD-13 / ADR-013 | V3, G1 | Арифметика 30% на JVM; 234dp, раствор и заглушка на эмуляторе | Нет |
| C-6 | Налезание карточки: `floor(0.27 × band)` (63dp на эталоне), точка и атрибуция, 73% видимой карты, кламп текста | R33 | INV-19 | AD-9 / ADR-009 | V3 | Дамп границ через `uiautomator` на эмуляторе | Нет |
| C-7 | Строка метрик: время, дистанция, средняя как производная, две колонки, подъём на 68dp | R9 | INV-13, E02-INV-3 | AD-7 / ADR-007 | V1 | Форматы, средняя и две колонки на JVM; строка на эмуляторе | Нет |
| C-8 | Статус-строка: точка связи, возраст кадра, заряды, GPS, часы, слоты кнопки плеера и чипа | R3, R13 | INV-8, INV-9 | AD-9, AD-11 / ADR-009, ADR-011 | V2, G4 | Состояния и формат возраста на JVM; 32dp и 72dp на эмуляторе | Реальный возраст кадра |
| C-9 | Stale через 3 с и очистка значений в конце поездки | R6 | INV-8, INV-9 | AD-7, AD-14 / ADR-007, ADR-014 | G4, V5 | Порог 3 с на подставных часах и очистка на JVM | Настоящий разрыв связи |
| C-10 | Шторка настроек: тональность, контраст, яркость, переживание перезапуска | R8, R10, R31 | INV-10 | AD-10, AD-14 / ADR-010, ADR-014 | V4 | `DataStore` и перезапуск процесса на JVM; шторка и кроссфейд на эмуляторе | Яркость на живой панели |
| C-11 | Высокий контраст: 0.98, 2dp, раствор 24dp, порог 7:1 | R10 | INV-10 | AD-10 / ADR-010 | G5 | Измеренный контраст по скриншоту на эмуляторе | Солнце и перчатки |
| C-12 | Деградации и режим `minimal-fallback` по кнопке | R8 | INV-5, INV-9, INV-14 | AD-7, AD-11 / ADR-007, ADR-011 | V2, G4 | Фейковые `Capability` и режим на JVM; развёрнутая строка на эмуляторе | Отказ разрешения на живой системе |
| C-13 | Энергоконверт экрана, первый кадр и замеры `OKR-2`/`OKR-4` из журнала | OKR-2, OKR-3, OKR-4 | INV-7 | AD-10, AD-14 / ADR-010, ADR-014 | G10, OKR-2, OKR-4 | Строки журнала и golden-line тест на JVM | `G10`, p95 и первый кадр |

### Первая история — `e02-s01-ride-shell-and-stage`

Композиция кладётся целиком одной историей: без неё ни один скриншот, ни один гейт ступени и ни один замер `OKR-4` не запускается. История проверяема без BLE: кадры приходят от фейкового источника и loopback-транспорта, время — от подставных монотонных часов.

Что появляется в репозитории: `companion/ride/` с состоянием экрана (`RideUiState` из `StateFlow`) и разметкой четырёх полос; `VelocompanionTheme` с токенами DESIGN.md (цвета, типографика, отступы, радиусы, прозрачности); полоса скорости с двумя ступенями и правилом fit; слот центральной сцены с моделью запроса жильца и арбитром приоритетов; строка метрик как жилец по умолчанию; статус-строка с точкой связи, возрастом кадра, зарядами, GPS и часами; карточный каркас для проверки слота; фейковый источник кадров и тестовые скриншоты.

Приёмка истории: `gradlew.bat test` и `gradlew.bat lint` зелёные через wrapper; тест ступени доказывает, что 148sp и 60sp меняются только по виду жильца и по ширине значения, и что полоска и чип ступень не меняют; тест арбитража доказывает приоритеты, вытеснение за 120ms, последовательные 180 + 120ms (вход на смене — 120ms, вход без уходящего — 180ms) и возврат в прежнем размере через 600ms; скриншоты эмулятора показывают обе ступени, три знака скорости, ноль и полное отсутствие обрезки цифры; тест арифметики подтверждает 32 + 260 + 242 + 12 + 234 = 780dp и те же числа при развёрнутой строке. Историю можно разрезать на «полосы и ступени» и «слот и строка», не меняя покрытия (E02-AS-9).

### Истории

Восемь историй; каждая заканчивается проверяемым результатом. Первая история — композиция и слот, потому что без них нет ни одного гейта.

| Story | Результат одной строкой | Пути | REQ |
|---|---|---|---|
| `e02-s01-ride-shell-and-stage` | Экран поездки: четыре полосы, тёмная тема и токены, две ступени скорости, слот с одним жильцом и приоритетом, метрики как штатный жилец, статус-строка; проверяется на JVM и эмуляторе без BLE (V1, V2) | E02-UJ-1, E02-UJ-2, E02-UJ-3 | E02-REQ-01..46, E02-REQ-76..100, E02-REQ-157, E02-REQ-158 |
| `e02-s02-slot-seam` | Шов расширения: один запрос жильца, класс размера, неизвестный вид, признак звонка на проводе и полоса полоски 56dp, которая центр не занимает | E02-UJ-2 (шаг 4), E02-UJ-3 | E02-REQ-47..55, E02-REQ-153..156 |
| `e02-s03-map-band` | Полоса карты ровно 30% с раствором 48dp и 24dp, честная заглушка вместо пустоты, зарезервированные зона точки и атрибуция | E02-UJ-1 (шаг 3), E02-UJ-4 (шаг 3) | E02-REQ-56..68 |
| `e02-s04-overlap-clamp` | Налезание карточки не больше `floor(0.27 × band)` — 63dp на эталоне 780dp: точка положения и атрибуция видны всегда (V3) | E02-UJ-3, E02-UJ-4 | E02-REQ-69..75 |
| `e02-s05-stale-and-ride-end` | Stale ровно через 3 с цветом, штриховкой и словом; конец поездки очищает значения (G4, V5) | E02-UJ-4, E02-UJ-6 | E02-REQ-101..111 |
| `e02-s06-settings-and-contrast` | Шторка настроек: тональность карты независимо от темы, высокий контраст, яркость; всё переживает перезапуск; контраст значений не ниже 7:1 (V4, G5) | E02-UJ-5 | E02-REQ-112..131 |
| `e02-s07-degradations-fallback` | Явные состояния отказа, прочерк «—» вместо нулей без штриховки и чипа, развёрнутая строка и режим `minimal-fallback` по одной кнопке | E02-UJ-1 (шаг 1), E02-UJ-4 (шаг 4) | E02-REQ-132..142, E02-REQ-159, E02-REQ-160 |
| `e02-s08-energy-and-measurement` | Энергоконверт экрана и замеры `OKR-2`/`OKR-4` из журнала; `G10` снят или записан как открытый | E02-UJ-1 (шаг 5), E02-UJ-5 (шаг 4) | E02-REQ-143..152 |

**Матрица покрытия 100%.**

| Story | REQ | `INV` | `OKR` |
|---|---|---|---|
| `e02-s01-ride-shell-and-stage` | E02-REQ-01..46, E02-REQ-76..100, E02-REQ-157, E02-REQ-158 | INV-4, INV-9, INV-13, INV-18, E02-INV-2, E02-INV-3 | — |
| `e02-s02-slot-seam` | E02-REQ-47..55, E02-REQ-153..156 | INV-18, E02-INV-5 | — |
| `e02-s03-map-band` | E02-REQ-56..68 | INV-14, INV-19, E02-INV-1 | — |
| `e02-s04-overlap-clamp` | E02-REQ-69..75 | INV-19 | — |
| `e02-s05-stale-and-ride-end` | E02-REQ-101..111 | INV-8, INV-9 | — |
| `e02-s06-settings-and-contrast` | E02-REQ-112..131 | INV-10 | — |
| `e02-s07-degradations-fallback` | E02-REQ-132..142, E02-REQ-159, E02-REQ-160 | INV-5, INV-9, INV-14, E02-INV-4 | — |
| `e02-s08-energy-and-measurement` | E02-REQ-143..152 | INV-7 | OKR-2 (E02-REQ-146, E02-REQ-147), OKR-3 (E02-REQ-152), OKR-4 (E02-REQ-148, E02-REQ-149) |

Непокрытых требований нет: диапазоны `01..46`, `47..55`, `56..68`, `69..75`, `76..100`, `101..111`, `112..131`, `132..142`, `143..152` непрерывны и не пересекаются, а добавленные решениями 2026-12-11 `153..156` закреплены за `s02` и `157..160` — за `s01` и `s07`. Каждый связывающий инвариант закреплён за историей: `INV-4` и `E02-INV-2` (s01), `INV-5` (s07), `INV-8` (s05), `INV-9` (s01, s05, s07), `INV-10` (s06), `INV-13` (s01), `INV-14` (s03, s07), `INV-18` (s01, s02), `INV-19` (s03, s04), `E02-INV-1` (s03), `E02-INV-3` (s01), `E02-INV-4` (s07), `E02-INV-5` (s02).

Определения готовности, которые София переносит в истории: история закрыта, когда её REQ проходят на своём уровне проверки (JVM и эмулятор из таблицы компонентов, а для `G4`/`G5`/`G10`/`OKR-2` — на двух телефонах, когда стенд появится), `gradlew.bat test` и `gradlew.bat lint` зелёные через wrapper, скриншоты эмулятора приложены к PR, а `E02-REQ-151` подтверждён golden-line тестом журнала.

## Open questions

Открытых вопросов нет: все три вопроса контракта закрыты решениями владельца продукта 2026-12-11 и внесены в текст выше.

| ID | Что решали | Решение |
|---|---|---|
| E02-OQ-1 | Чем `primary` отличает входящий звонок от обычного уведомления | Аддитивное значение `event = call` (5) в существующем поле кадра `notification`; раскладка кадра и major не меняются. `missed_call` (4) — для пропущенного. Без надёжного признака `event` остаётся `posted`, а карточка идёт с приоритетом 800 — безопасный дефолт, а не угадывание. Слот принимает `Call` с приоритетом 900 и от источника не зависит (E02-REQ-153..E02-REQ-156; запись в ADR-009 и каталог ведёт архитектор) |
| E02-OQ-2 | Чем «Нет данных» отличается от «Устарело» | «Нет данных» — прочерк «—» в `colors.textMuted`, без штриховки и чипа. «Устарело» — последнее значение на месте, цвет stale `#E8C766`, диагональная штриховка и чип «УСТАРЕЛО» в статус-строке. На одном показателе эти состояния не встречаются (E02-REQ-102, E02-REQ-103, E02-REQ-104, E02-REQ-136, E02-REQ-159, E02-REQ-160) |
| E02-OQ-3 | Три знака и системный шрифт: обрезать или ужимать | Знаки скорости не обрезаются никогда. При нехватке ширины цифра ужимается до нижней границы 60sp; если не влезает и там — экран переходит в геометрию ступени B и остаётся на 60sp (E02-REQ-12, E02-REQ-14, E02-REQ-25, E02-REQ-157, E02-REQ-158, E02-INV-2) |

## Assumptions

- **E02-AS-1 — Часы инъецируются:** порог 3 с и тайминги сцены проверяются на JVM на подставных монотонных часах; на двух телефонах подтверждается только реальный разрыв (`G4`).
- **E02-AS-2 — Заглушка карточки только для проверки:** карточный каркас (328dp, радиус 28dp, материал, тень, центровка) нужен `E02`, чтобы доказать слот на JVM и эмуляторе; в продуктовой сборке `E02` в центре живут только метрики, а содержимое карточек приходит в `E04` и `E05`.
- **E02-AS-3 — 30% считается от высоты контента после системных вставок,** поэтому разворот статус-строки до 72dp забирает 40dp у центральной сцены, а не у карты: 32 + 260 + 242 + 12 + 234 = 780dp (E02-REQ-98, E02-INV-1).
- **E02-AS-4 — «Полноразмерная карточка» — это жилец класса full-size** (уведомление, звонок, пропущенный, полный плеер); всё остальное, включая метрики, полоску и чип, компактное и ступень не меняет (E02-REQ-53).
- **E02-AS-5 — Физического стенда нет:** `G4`, `G5`, `G10` и `OKR-2` нельзя закрыть на JVM и эмуляторе; истории закрываются по своим уровням проверки, а названные полосы остаются открытыми до появления двух телефонов.
- **E02-AS-6 — Кегль 148sp — номинальный токен ступени:** ужимание идёт только вниз от 148sp и никогда не обрезает цифру; если значение не влезает на 60sp, полоса принимает геометрию ступени B, поэтому размер полосы остаётся производным от ступени, а не от ширины (E02-REQ-25, E02-REQ-157, E02-INV-2).
- **E02-AS-7 — Средняя скорость считается делением дистанции на время движения** из принятых кадров и помечается производной в semantics; отдельного кадра для неё нет и не будет (AD-7).
- **E02-AS-8 — Настройки хранятся в `DataStore` с версией схемы,** поэтому добавление настройки в `E04`/`E05` не ломает чтение существующих значений (`ADR-014`).
- **E02-AS-9 — Восемь историй — предложение, а не квота:** `e02-s01-ride-shell-and-stage` крупная, потому что кладёт всю композицию; её можно разрезать на «полосы и ступени» (E02-REQ-01..26) и «слот, метрики и строка» (E02-REQ-27..46, 76..100), покрытие при этом не меняется.
