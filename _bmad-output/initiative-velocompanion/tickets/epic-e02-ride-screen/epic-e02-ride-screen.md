---
tracker_id: ""
type: epic
title: "Ride screen"
parent: "initiative-velocompanion"
status: done
covers: ["E02", "CAP-2", "CAP-4", "INIT-01", "INIT-02", "R30", "R33"]
okrs: ["OKR-2", "OKR-3", "OKR-4"]
invariants: ["INV-4", "INV-5", "INV-8", "INV-9", "INV-10", "INV-13", "INV-14", "INV-18", "INV-19", "E02-INV-1", "E02-INV-2", "E02-INV-3", "E02-INV-4", "E02-INV-5"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md", "_bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md"]
after: []
refined: true
risk: medium
---

<!-- Refined epic: Description, Outcome, OKRs, Invariants, 160 EARS Requirements из контракта, Story Coverage Matrix на восемь историй, Done when, Boundaries, References, Notes. Полная проза, шов центральной сцены и таблица проверок — в prd-epic companion. -->

# E02 — Ride screen

## Description

Экран поездки на руле — одна раскладка вместо профилей: статус-строка, полоса скорости с двумя ступенями (148sp, пока центр свободен, и 60sp, пока его занимает полноразмерная карточка), центральная сцена с ровно одним жильцом и полоса карты ровно 30% высоты снизу, с растворением верхних 48dp. У райдера три настройки — тональность карты независимо от темы интерфейса, высокий контраст и яркость; «Минимальный» приходит не профилем, а режимом деградации `minimal-fallback`, который предлагает полоса «связи нет» с одной кнопкой. Когда эпик сделан, скорость читается с вытянутой руки в перчатке, значения помечаются stale через 3 с без кадров, экран при разрыве не блокируется, а обязательные значения держат контраст не ниже 7:1. Вёрстка — [DESIGN.md](../../ux-system-companion-screen/DESIGN.md), поведение — [EXPERIENCE.md](../../ux-system-companion-screen/EXPERIENCE.md); опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md) и AD-7, AD-10 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md).

## Outcome

Райдер смотрит на руль, а не в телефон в кармане: показатели поездки видны крупно и честно, p95 от сэмпла до отрисовки — не выше 2000 мс (OKR-2), а `companion` держит хотя бы 4 ч с включённым экраном (OKR-3).

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-2 | p95 задержка от сэмпла позиции или датчика до отрисовки на `companion`, мс | нет продукта | 2000 | 1000 | 500 | журнал сессии: метки сэмпла и отрисовки на одном такте | e02-s01-ride-shell-and-stage (ступени и сцена), e02-s08-energy-and-measurement (замер, E02-REQ-146, E02-REQ-147) |
| OKR-3 | Время работы `companion` с включённым экраном на эталонном устройстве, ч | нет продукта | 4 | 6 | 8 | стенд: полный разряд от 100% в раскладке поездки с включённым тетерингом | e02-s08-energy-and-measurement (G10, E02-REQ-152) |
| OKR-4 | Время от запуска сессии до первого кадра на `companion`, с | нет продукта | 8 | 4 | 2 | 20 холодных стартов в журнале сессии | e02-s01-ride-shell-and-stage (первый кадр), e02-s08-energy-and-measurement (замер, E02-REQ-148, E02-REQ-149) |

## Invariants

- **INV-4 — Notification zone only:** WHEN a notification arrives during a ride, the companion shall render it in the center stage only.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-8 — Stale marked:** WHILE no telemetry frame arrived for 3 s, the companion shall mark every displayed ride value as stale.
- **INV-9 — Ride screen persists:** IF the BLE link drops, THEN the companion shall keep the ride screen visible without a blocking dialog.
- **INV-10 — Sunlight floor:** WHILE high-contrast mode is on, the companion shall render ride values at a contrast ratio of 7:1 or higher.
- **INV-13 — Primary owns ride metrics:** The companion shall take speed, distance, and session time from the primary.
- **INV-14 — Fallback position only:** WHILE the BLE link is down, the companion shall show its own position fix only in the rider-confirmed fallback mode.
- **INV-18 — One stage item:** The center stage shall show no more than one item at any time.
- **INV-19 — Map floor:** The center stage shall never cover the position puck, the map attribution, or more than 27% of the map band.
- **E02-INV-1 — Map height fixed:** The map band shall equal `floor(0.30 × content height)` in every state, including an expanded status rail.
- **E02-INV-2 — Stage from resident:** The speed stage shall change only with the center-stage resident kind or a three-digit value that does not fit.
- **E02-INV-3 — No companion metrics:** The companion shall not compute speed, distance, or elapsed time from any source other than telemetry frames.
- **E02-INV-4 — Rider enables fallback:** The companion shall enable the minimal-fallback mode only after a rider tap on the status-rail button.
- **E02-INV-5 — Slot source-agnostic:** The center stage shall accept every resident through one request model without detecting its source.

## Requirements

Атомарные требования эпика в EARS. Префикс `E02-REQ-` уникален для файла; родительские `R8`, `R9`, `R10`, `R13`, `R30`, `R33` цитируются в скобках там, где требование эпика их уточняет, а `INV-n` и `ADR-nnn` — где оно их реализует. Вёрстка не пересказывается: размеры и токены берутся из [DESIGN.md](../../ux-system-companion-screen/DESIGN.md), поведение — из [EXPERIENCE.md](../../ux-system-companion-screen/EXPERIENCE.md#screen-bands-and-layout). Номера выданы один раз и не перенумеровываются: решения владельца продукта от 2026-12-11 добавили `E02-REQ-153..160`, поэтому они стоят в своих разделах, а не в конце файла.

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

Решение владельца продукта 2026-12-11: признак звонка едет аддитивным значением существующего поля `event`, раскладка кадра и major не меняются; запись в [ADR-009](../../../arch-velocompanion/adr/ADR-009-notification-zone-payload.md) и в каталог кадров ведёт архитектор. Слот от этого не зависит: `Call` — жилец с приоритетом 900, и откуда он пришёл, решает источник (E02-REQ-47, E02-REQ-48).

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

- **E02-REQ-69 — Overlap limit:** The companion shall keep card overlap at or below `floor(0.27 × map band height)`. (INV-19)
- **E02-REQ-70 — Reference overlap:** WHILE the content height is 780dp, the companion shall keep card overlap at the exact floor, 63dp.
- **E02-REQ-71 — Puck never covered:** The companion shall never cover the puck zone with a center-stage resident. (INV-19)
- **E02-REQ-72 — Attribution never covered:** The companion shall never cover the map attribution with a center-stage resident. (INV-19)
- **E02-REQ-73 — Visible map floor:** The companion shall keep at least 73% of the map band visible in every state.
- **E02-REQ-74 — Long text clamp:** WHEN a card text grows, the companion shall clamp the card at the overlap limit.
- **E02-REQ-75 — Overlap at scale:** WHILE the system font scale is above 1.3, the companion shall keep the card overlap within the limit.

### Метрики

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

## Story Coverage Matrix

Восемь историй; покрытие непрерывное и без пересечений — `E02-REQ-01..152` плюс добавленные решениями 2026-12-11 `E02-REQ-153..160`. Каждая история — Refined Story в `tickets/tickets.toml` и своим файлом, с явными `covers` (без диапазонов), своим уровнем проверки и своим `after`.

| Story | Refined Story | Уровень | REQ | INV | OKR |
|---|---|---|---|---|---|
| `e02-s01-ride-shell-and-stage` | [story](tickets/story-e02-s01-ride-shell-and-stage.md) | both | E02-REQ-01..46, E02-REQ-76..100, E02-REQ-157, E02-REQ-158 | INV-4, INV-9, INV-13, INV-18, E02-INV-2, E02-INV-3 | — |
| `e02-s02-slot-seam` | [story](tickets/story-e02-s02-slot-seam.md) | both | E02-REQ-47..55, E02-REQ-153..156 | INV-18, E02-INV-5 | — |
| `e02-s03-map-band` | [story](tickets/story-e02-s03-map-band.md) | both | E02-REQ-56..68 | INV-14, INV-19, E02-INV-1 | — |
| `e02-s04-overlap-clamp` | [story](tickets/story-e02-s04-overlap-clamp.md) | emulator | E02-REQ-69..75 | INV-19 | — |
| `e02-s05-stale-and-ride-end` | [story](tickets/story-e02-s05-stale-and-ride-end.md) | both | E02-REQ-101..111 | INV-8, INV-9 | — |
| `e02-s06-settings-and-contrast` | [story](tickets/story-e02-s06-settings-and-contrast.md) | both | E02-REQ-112..131 | INV-10 | — |
| `e02-s07-degradations-fallback` | [story](tickets/story-e02-s07-degradations-fallback.md) | both | E02-REQ-132..142, E02-REQ-159, E02-REQ-160 | INV-5, INV-9, INV-14, E02-INV-4 | — |
| `e02-s08-energy-and-measurement` | [story](tickets/story-e02-s08-energy-and-measurement.md) | both | E02-REQ-143..152 | INV-7 | OKR-2 (E02-REQ-146, E02-REQ-147), OKR-3 (E02-REQ-152), OKR-4 (E02-REQ-148, E02-REQ-149) |

Первая история — `e02-s01-ride-shell-and-stage`: композиция экрана (четыре полосы, тема и токены DESIGN.md, две ступени скорости, слот с одним жильцом и приоритетом, метрики как штатный жилец, статус-строка), проверяемая без BLE на JVM и эмуляторе с фейковыми данными.

Уровни: `both` — JVM и эмулятор, `emulator` — только эмулятор, `jvm` — только JVM. Пока истории стоят в `tickets.toml` и ждут гейт `epic-e01-link-and-session`; `G4`, `G5`, `G10`, `OKR-2` и `OKR-4` остаются открытыми до двух телефонов (`E02-AS-5`) и записаны так в `Done when` каждой истории, которая их касается, — как ожидание стенда, а не как проверенный факт.

## Scope from the PRD

Требования, которые эпик обязан закрыть (закрыты контрактом эпика, `E02-REQ-01..160`): R6 (конец поездки очищает живые значения), R8 (одна раскладка поездки с настройками райдера: тональность карты, высокий контраст, яркость), R9 (скорость, время, расстояние и часы в раскладке), R10 (тёмная тема и высококонтрастный режим), R13 (заряд обоих устройств, статус связи и GPS), R30 (скорость не ниже 60sp, пока центр занят карточкой), R33 (полоса карты ровно 30% высоты контента в любом состоянии).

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
- V1: обе ступени, три знака скорости и ноль подтверждены скриншотами эмулятора, а правило ступени — тестом (E02-REQ-12..E02-REQ-26).
- V2: арбитраж сцены подтверждён тестом — приоритеты, вытеснение за 120ms, последовательные 180 + 120ms (вход на смене — 120ms, `STAGE_ENTER_MS`; вход без уходящего — 180ms, `CARD_ENTER_MS`), возврат в прежнем размере через 600ms (E02-REQ-27..E02-REQ-35).
- V3: налезание и полоса 30% подтверждены дампом границ на эмуляторе (E02-REQ-56, E02-REQ-69).
- V4: три настройки райдера переживают перезапуск процесса (E02-REQ-122).
- V5: скорость никогда не обрезается, а прочерк «Нет данных» и метка «Устарело» различимы в скриншот-тесте (E02-REQ-136, E02-REQ-158, E02-REQ-159, E02-REQ-160).
- Истории закрываются на своём уровне проверки; `G4`, `G5`, `G10` и `OKR-2` остаются открытыми до появления двух телефонов (E02-AS-5).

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

- contract — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/prd-epic-e02-ride-screen/prd-epic-e02-ride-screen.md, sections Requirements, Seams (шов центральной сцены), Instrumentation
- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E02: Ride screen
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-02 — Ride display (R8, R9, R10, R13, R30, R33)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-4, INV-5, INV-8, INV-9, INV-10, INV-13, INV-14, INV-18, INV-19)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Typography, Layout & Spacing, Colors, Components
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#screen-bands-and-layout, #speed-stages, #center-stage, #map-band-and-tone, #settings
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-8, AD-9, AD-10, AD-11, AD-14, Энергетический конверт, Операционный конверт (G4, G5, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-009-notification-zone-payload.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- policy — AGENTS.md, section Running and verifying

## Notes

- Decision: 2026-12-09 — эпик идёт сразу после E01 и ждёт именно его: экрану нужны кадры v1 и живая связка, а не готовая карта или уведомления (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — средняя и максимальная скорость считаются на `companion` из принятых кадров и помечаются как производные; отдельного кадра для них нет (ADR-004, ADR-007).
- Decision: 2026-12-11 — профили экрана отменены: экран — одна раскладка (статус-строка, две ступени скорости, центральная сцена с одним жильцом, полоса карты 30%) и три настройки райдера; «Минимальный» стал режимом деградации `minimal-fallback` с полосой и кнопкой (R8, INV-14, DESIGN.md, EXPERIENCE.md).
- Decision: 2026-12-11 — `covers` расширен на R30 и R33, `invariants` — на INV-18 и INV-19: центр показывает одного жильца, а карта не теряет точку положения, атрибуцию и не закрывается больше чем на 27% (решение владельца 2026-12-11).
- Assumption: риск medium: экран и его настройки проверяются на стенде без сетевых и сторонних зависимостей, в отличие от E03 и E05.
- Decision: 2026-12-11 — эпик нарезан на восемь историй; первая кладёт композицию и слот, потому что без неё не запускается ни один гейт ступени и ни один замер.
- Decision: 2026-12-11 — истории записаны Refined Story в `tickets/` с явными `covers` без диапазонов, уровнем проверки (`both` — JVM и эмулятор, `emulator` — только эмулятор) и своим `after`: s02 и s03 после s01, s04 и s06 после s03, s07 после s05, s08 после s01. Порядок сборки — порядок таблиц в `tickets.toml`; `after` называет только настоящую зависимость, а не повторяет порядок.
- Decision: 2026-12-11 — `E02-REQ-153..156` доказываются на проводе: `call (5)` входит в `NotificationEvent`, схема и вектор V23 держат байты, читатель отображает 4 → 800, 5 → 900 и любое другое значение → 800. Отправитель, который ставит `event` на живом звонке, живёт в конвейере уведомлений `E04` (граница эпика), поэтому s02 отдаёт значение, читателя и безопасный дефолт, а `E04` подключает вызов и проверяет отправляющую половину.
- Decision: 2026-12-12 — у требований о признаке звонка две стороны, и они проверяются в разных эпиках: `E02-REQ-153` и `E02-REQ-154` в s02 доказываются на проводе (объявленное значение, строка схемы, вектор, отображение в жильца), а их отправляющая половина и всё требование `E02-REQ-155` (без надёжного признака `primary` отправляет `posted`) проверяются в `E04`, где живёт конвейер уведомлений. Безопасная деградация старого читателя (неизвестное значение → `posted` на 800 плюс `unknown_event`) — это свойство ADR-005/ADR-009 и доказательство аддитивности, а не проверка `E02-REQ-155`.
- Decision: 2026-12-11 — `OKR-2` и `OKR-4` измеряет s08, хотя таблица OKR называет владельцем поведения s01: s01 пишет те же события `stage` и первый кадр, поэтому покрытие OKR не расходится, а число снимается один раз и в одном месте.
- Assumption: s08 (замеры) опирается на журнал сессии, который появляется в `E01` (story 9); гейт эпика уже держит все истории E02 за `epic-e01-link-and-session`, отдельной строкой `after` это не дублируется.
- Decision: 2026-12-11 — вход карточки разведён на два случая и оба токена DESIGN.md (`motion.card-enter` 180ms, `motion.stage-swap` 120ms) теперь названы: без уходящего жильца — 180ms (`CARD_ENTER_MS`, E02-REQ-34), на смене жильца после выхода 180ms — 120ms (`STAGE_ENTER_MS`, E02-REQ-33). Раньше E02-REQ-34 читалось как «вход всегда 180ms» и спорило с E02-REQ-33; UJ-3 и приёмка первой истории приведены к одной формулировке.
- Decision: 2026-12-11 — в приёмке первой истории `E02-REQ-92` (часы открывают шторку) и `E02-REQ-97` (кнопка «Минимальный + свой GPS») помечены как «размещено, не связано»: цели рисуются только при живом обработчике, а обработчики приезжают в s06 и s07. Требование остаётся за историей, но её приёмка больше не заявляет эти два поведения проверенными.
- Decision: 2026-12-11 — сцена принимает жильцов одним запросом, поэтому `E04` и `E05` добавляют карточки без переделки слота; тайминги 3 с и 8 с считает источник, а не сцена.
- Decision: 2026-12-11 — E02-OQ-1 закрыт: `event = call` (5) аддитивно в существующем поле кадра `notification`, раскладка и major не меняются; `missed_call` (4) для пропущенного; без надёжного признака `event` остаётся `posted` и карточка идёт на 800. Запись в ADR-009 и каталог ведёт архитектор (E02-REQ-153..156).
- Decision: 2026-12-11 — E02-OQ-2 закрыт: «Нет данных» — прочерк «—» в `colors.textMuted` без штриховки и чипа; «Устарело» — последнее значение, stale `#E8C766`, штриховка и чип в статус-строке; на одном показателе не встречаются (E02-REQ-136, E02-REQ-159, E02-REQ-160).
- Decision: 2026-12-11 — E02-OQ-3 закрыт: знаки скорости не обрезаются никогда; ужимание до 60sp, затем геометрия ступени B на 60sp (E02-REQ-25, E02-REQ-157, E02-REQ-158, E02-INV-2).
- Open questions закрыты: три решения владельца внесены в контракт, раздел открытых вопросов больше не содержит вопросов.
- Assumption: E02-AS-5 — физического стенда нет, поэтому `G4`, `G5`, `G10` и `OKR-2` остаются открытыми, а истории проверяются на JVM и эмуляторе.
- Decision: 2026-12-16 (исправлено) — владелец уточнил, что просил E02, будучи уверен в завершённости E01; на деле в E01 остались 1.10 (схема v2), 1.7 (энергия) и 1.9 (журналы, после 1.7). Поэтому эпик-гейт `epic-e01-link-and-session` восстановлен: сначала добираем E01 (1.10 → 1.7 → 1.9), затем оставшиеся s06–s08 E02. Уже начатая s05 доведена и влита (PR #34) как исключение; s08 после снятия гейта снова ждёт журнал E01 story 9 через гейт эпика.
- Decision: 2026-12-16 (E01 собран) — все исходные истории E01 собраны и влиты в `main` (1.1–1.8, 1.10, 1.14 — протокол v2.1 с `ride_session`, 1.7 — энергоконверт, 1.9 — журналы и замеры); эпик-гейт E02 снят, потому что код-зависимости E02 готовы. Открытые стендовые проверки E01 (`dumpsys` в 1.7, выборка 20 поездок/20 холодных стартов и полосы OKR в 1.9) остаются открытыми и E02 не блокируют. Следующие: s06 → s07 → s08.
- Decision: 2026-12-17 — владелец закончил стендовые проверки и подтвердил закрытие E02 на текущем уровне доказательств. Открытыми и непройденными приняты: G5 (high-contrast/солнце), G10/OKR-3 (полный разряд), полный 20-минутный OKR-2 p95, 20-холодных-стартов OKR-4, живой отказ прав/включение fallback (2.7) и точное 3-секундное окно G4. На 0.5.1 на двух телефонах проверены сервисы и их типы, канал BLE-кадров, stale без диалога, появление кнопки fallback после >5 с и поток `first_frame`/`draw`/`time_sync`; G5 и G10 не имитировались. Известные открытые наблюдения (ручной Connect после Bluetooth-off, новый `sessionId` вместо продолжения поездки, потеря системной пары при обновлении поверх активной связи) записаны в [stand-checks.md](../../stand-checks.md) и проверенными не считаются. Ретроспектива не запускалась.
