---
tracker_id: ""
type: epic
title: "Map and position"
parent: "initiative-velocompanion"
covers: ["E03", "CAP-3", "INIT-02", "R31", "R33"]
okrs: ["OKR-2", "OKR-3"]
invariants: ["INV-5", "INV-7", "INV-9", "INV-13", "INV-14", "INV-15", "INV-16", "INV-19"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md"]
after: ["epic-e02-ride-screen", "epic-e06-companion-internet"]
refined: true
risk: high
---

<!-- Refined epic: Description, Outcome, OKRs, Invariants, EARS Requirements E03-REQ-01..124, Story Coverage Matrix на шесть записей (S1..S5 и spike F-2), Done when, Boundaries, References, Notes. Полная вёрстка, состояния и замеры — в DESIGN.md, EXPERIENCE.md и ADR-013/ADR-007; здесь только контракт, без планов сборки. -->

# E03 — Map and position

## Description

Карта на руле — нижняя полоса ровно 30% высоты контента, во всю ширину, без радиуса и без рамки: верхние 48dp растворяются в фоне, ручки перетаскивания и «расширения на весь экран» нет. Позиция приходит отдельным кадром с `primary`, тайлы `companion` тянет сам через свой интернет, а точка положения и атрибуция видны при любом жильце центральной сцены. Тональность карты (тёмная или светлая, независимо от темы интерфейса) — настройка, которую райдер выбирает на экране E02, а применяет к карте этот эпик. Когда эпик сделан, позиция двигается вместе с поездкой, карточка налезает на карту не больше 27% её высоты, при потере связи появляется полоса «связи нет · N с» с кнопкой «Минимальный + свой GPS», режим сам не включается, а без интернета карта показывает явное «нет карты». Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md), AD-7 и AD-13 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md) и на [EXPERIENCE.md#map-band-and-tone](../../ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone).

## Outcome

Турист и коммьютер видят, где они, а не только как быстро: p95 от сэмпла позиции до отрисовки — не выше 2000 мс (OKR-2), а карта остаётся в энергетическом конверте OKR-3 и не ломает бюджет батареи.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-2 | p95 задержка от сэмпла позиции или датчика до отрисовки на `companion`, мс | нет продукта | 2000 | 1000 | 500 | журнал сессии: метки сэмпла и отрисовки на одном такте | S2 (position_draw и p95), S4 (замер на стенде) |
| OKR-3 | Время работы `companion` с включённым экраном на эталонном устройстве, ч | нет продукта | 4 | 6 | 8 | стенд: полный разряд от 100% в раскладке поездки с включённым тетерингом | S1 (энергоконверт карты), S4 (AS-6), S5 (G10) |

## Invariants

- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.
- **INV-9 — Ride screen persists:** IF the BLE link drops, THEN the companion shall keep the ride screen visible without a blocking dialog.
- **INV-13 — Primary owns ride metrics:** The companion shall take speed, distance, and session time from the primary.
- **INV-14 — Fallback position only:** WHILE the BLE link is down, the companion shall show its own position fix only in the rider-confirmed fallback mode.
- **INV-15 — Sources never merged:** The system shall not merge a companion position fix into the ride metrics from the primary.
- **INV-16 — No map data on the wire:** The system shall not carry map tiles or map requests in `:protocol` frames.
- **INV-19 — Map floor:** The center stage shall never cover the position puck, the map attribution, or more than 27% of the map band.

## Requirements

### Карта, стиль, тональность и атрибуция (S1)

- **E03-REQ-01 — Map in band:** WHILE the ride layout is shown, the companion shall render the map inside the fixed 30% map band. (R11, R33)
- **E03-REQ-02 — Band height:** WHEN the renderer is installed, the companion shall keep the map band at `floor(0.30 × content height)`. (R33, E02-REQ-56)
- **E03-REQ-03 — Band chrome:** The companion shall not add a drag handle, resize gesture, map expansion, border, shadow, or corner radius to the map band. (R33, E02-REQ-58)
- **E03-REQ-04 — Renderer:** The companion shall render the map with the MapLibre Native renderer. (ADR-013)
- **E03-REQ-05 — Style URL:** The companion shall load the map style from the URL supplied by the map style source. (ADR-013)
- **E03-REQ-06 — Style config:** The companion shall select the dev or prod style source through the map style config. (ADR-013)
- **E03-REQ-07 — Style fields:** The companion shall read style URL, attribution, key requirement, and cache limit from the map style source. (ADR-013)
- **E03-REQ-08 — Dev style:** The companion shall use the public MapLibre demo style URL in development builds. (F-1, ADR-013)
- **E03-REQ-09 — Prod style:** The companion shall use the keyed style URL from the build configuration in production builds. (F-1, ADR-013)
- **E03-REQ-10 — Key safe:** The companion shall not store the style key in source code, resources, or version control. (ADR-013, AGENTS.md)
- **E03-REQ-11 — NoKey:** IF the production build has no style key, THEN the companion shall show the NoKey state. (ADR-013)
- **E03-REQ-12 — Tone applied:** The companion shall apply the rider's map tone setting to the map. (R31)
- **E03-REQ-13 — Tone independence:** The companion shall apply the map tone independently of the system theme. (R31, E02-REQ-116)
- **E03-REQ-14 — Tone crossfade:** WHEN the rider changes the map tone, the companion shall crossfade the map style over 240ms. (R31, E02-REQ-117)
- **E03-REQ-15 — Tone no reflow:** WHEN the rider changes the map tone, the companion shall keep the band heights and the cards unchanged. (R31, E02-REQ-118)
- **E03-REQ-16 — Attribution:** The companion shall show the style attribution in the reserved map corner at all times. (ADR-013, E02-REQ-64)
- **E03-REQ-17 — Attribution contrast:** The companion shall render the map attribution at a contrast ratio of 4.5:1 or higher in both tones. (E02-REQ-131)
- **E03-REQ-18 — Gestures:** The companion shall disable map gestures in the ride layout. (UX, Map Band and Tone)
- **E03-REQ-19 — No controls:** The companion shall show no zoom, compass, or my-location controls on the map. (UX, Map Band and Tone)
- **E03-REQ-20 — Renderer module:** The map renderer shall exist only in the companion module. (ADR-013)
- **E03-REQ-21 — Three modules:** The build shall keep the three-module structure. (AD-1)
- **E03-REQ-22 — Map screen lifecycle:** The companion shall own the map view lifecycle in the map screen. (ADR-013)
- **E03-REQ-23 — Fade:** The companion shall keep the map band's top fade at 48dp, or 24dp in high contrast. (R33, E02-REQ-59, E02-REQ-60)
- **E03-REQ-24 — Reserved zones:** The companion shall keep the reserved puck zone and attribution corner. (E02-REQ-64, E02-REQ-65)

### Тайлы, сеть и доступность (S1)

- **E03-REQ-25 — Own HTTP:** The companion shall fetch map tiles, glyphs, and sprites over its own HTTP connection. (R27, ADR-013)
- **E03-REQ-26 — No protocol:** The system shall not carry map tiles or map requests in `:protocol` frames. (INV-16, R27)
- **E03-REQ-27 — Primary no proxy:** The primary shall not fetch, proxy, or relay map tiles. (INV-16, R27)
- **E03-REQ-28 — E06 state:** The companion shall read the network state and tile-access verdict from E06 for map availability. (E06-REQ-13, E06-REQ-15)
- **E03-REQ-29 — No wait:** The companion shall not wait for a timeout to show the no-map state when E06 marks tile access unavailable. (E06-REQ-17, A-7)
- **E03-REQ-30 — NoNetwork:** WHILE the network state is not Up, the companion shall show the explicit «Нет карты» state. (A-7, INV-5)
- **E03-REQ-31 — No-map copy:** The companion shall show «Нет карты» and «Тетеринг на основном телефоне» in the no-map state. (E06-REQ-33, E06-REQ-34)
- **E03-REQ-32 — No-map preserve:** WHILE the network is unavailable, the companion shall preserve the last saved map frame and the tile cache. (A-7, ADR-013)
- **E03-REQ-33 — Recovery:** WHEN the network state returns to Up, the companion shall resume tile loading without a rider action. (G8)
- **E03-REQ-34 — MapAvailability:** The companion shall expose map availability as Ready, NoNetwork, NoKey, QuotaExceeded, or NoTile. (ADR-013)
- **E03-REQ-35 — Quota:** IF the provider reports quota exceeded, THEN the companion shall show the no-map state and stop retrying. (ADR-013)
- **E03-REQ-36 — NoTile:** IF no tile is available and no cached tile exists, THEN the companion shall show the no-map state. (ADR-013)
- **E03-REQ-37 — Ready:** WHILE map availability is Ready, the companion shall show the map with the current style. (ADR-013)
- **E03-REQ-38 — Cache limit:** The companion shall store tiles and glyphs in a disk LRU cache of at most 200 MB. (ADR-013)
- **E03-REQ-39 — Cache keys:** The companion shall use z/x/y keys in files without a database. (ADR-013)
- **E03-REQ-40 — Concurrency:** The companion shall run at most two concurrent tile requests. (ADR-013)
- **E03-REQ-41 — Cache-Control:** The companion shall respect the provider's Cache-Control header. (ADR-013)
- **E03-REQ-42 — Offline cache:** WHILE the network is unavailable, the companion shall serve only cached map data. (ADR-013)
- **E03-REQ-43 — No preload:** The companion shall not preload map regions. (ADR-013)
- **E03-REQ-44 — INTERNET:** The companion shall declare the INTERNET permission for its own tile HTTP. (R27)
- **E03-REQ-45 — No runtime permission:** The companion shall not request a new runtime permission for map tiles. (ADR-011)
- **E03-REQ-46 — No spinner:** The companion shall not hold a loading state while availability is NoNetwork, NoKey, QuotaExceeded, or NoTile. (E02-REQ-66)
- **E03-REQ-47 — Renderer failure:** IF the map renderer cannot start, THEN the companion shall show the no-map state. (INV-5, ADR-013)
- **E03-REQ-48 — No WebView:** The companion shall not use a WebView for the map. (ADR-013)

### Энергия, вес и платформа (S1)

- **E03-REQ-49 — 15 fps:** WHILE the rider moves, the companion shall render the map at 15 fps or higher. (AD-10, AS-6, OKR-3)
- **E03-REQ-50 — 5 fps:** WHILE the rider is stationary, the companion shall render the map at 5 fps or lower. (AD-10, OKR-3)
- **E03-REQ-51 — Screen off:** WHILE the screen is off, the companion shall stop map redraws. (AD-10, OKR-3)
- **E03-REQ-52 — Raster support:** The companion shall support a raster map style through the same style source. (ADR-013)
- **E03-REQ-53 — Raster same:** The raster fallback shall use the same style source, tile cache, and availability states. (ADR-013)
- **E03-REQ-54 — APK growth:** The companion APK shall grow by at most 6 MB per ABI after the map renderer is added. (ADR-013)
- **E03-REQ-55 — ABIs:** The companion APK shall contain native map libraries only for arm64-v8a and armeabi-v7a. (ADR-013)
- **E03-REQ-56 — apkanalyzer:** A person shall verify the APK growth and native ABIs with apkanalyzer. (ADR-013)

### Позиция с primary и линия поездки (S2)

- **E03-REQ-57 — Position source:** WHILE the BLE link is up, the companion shall take its position only from the primary's position frame. (R12, INV-13)
- **E03-REQ-58 — Position update:** WHEN an accepted position frame arrives, the companion shall update the puck. (R11)
- **E03-REQ-59 — Puck zone:** WHILE a position is known, the companion shall draw the puck in the reserved puck zone. (R11, E02-REQ-65)
- **E03-REQ-60 — Camera:** WHILE a position is known, the companion shall center the map on the position without user action. (R11, UX)
- **E03-REQ-61 — Card floor:** WHILE a card occupies the center stage, the companion shall keep the puck and attribution visible. (INV-19)
- **E03-REQ-62 — Last position:** WHILE no new position arrives, the companion shall keep the puck at the last known position. (A-7)
- **E03-REQ-63 — No-map puck:** WHILE the no-map state is shown, the companion shall keep the puck at the last known position. (UX map-no-tiles)
- **E03-REQ-64 — Line memory:** The companion shall draw the current ride line from received position samples in memory only. (A-3)
- **E03-REQ-65 — Line style:** The companion shall draw the ride line 2dp wide in the map tone's route colour. (UX)
- **E03-REQ-66 — Gap:** WHEN a position frame carries gapBefore, the companion shall draw a dashed gap from the previous point. (ADR-007)
- **E03-REQ-67 — Ride end:** WHEN the ride ends, the companion shall clear the ride line and keep the map. (R6)
- **E03-REQ-68 — Link drop frame:** IF the BLE link drops, THEN the companion shall keep the last rendered map frame. (E02-REQ-67, INV-9)
- **E03-REQ-69 — Link drop no-map:** IF the BLE link drops, THEN the companion shall not replace the map with the no-map state. (INV-9)
- **E03-REQ-70 — Link drop line:** WHILE the BLE link is down, the companion shall not append points to the ride line. (ADR-007)
- **E03-REQ-71 — No metrics:** The companion shall not derive speed, distance, time, or average from position frames. (INV-15)
- **E03-REQ-72 — Position draw:** WHEN the companion draws an accepted position frame, it shall write position_draw with sample and draw timestamps. (OKR-2)
- **E03-REQ-73 — Journal additive:** The position_draw line shall extend journal format v1 additively without changing existing lines. (ADR-014)
- **E03-REQ-74 — Journal privacy:** The position_draw line shall not carry coordinates. (INV-6, ADR-014)
- **E03-REQ-75 — Journal scoping:** The position_draw line shall be ride-scoped like draw, never carrying session=none. (ADR-014)
- **E03-REQ-76 — Position time:** The companion shall convert the position sample time with the latest time_sync offset. (OKR-2, ADR-014)
- **E03-REQ-77 — OKR-2 p95:** The companion shall keep p95 position sample-to-draw latency at 2000 ms or lower. (OKR-2)

### Minimal-fallback по кнопке райдера (S3)

- **E03-REQ-78 — Own fix start:** WHILE minimal-fallback is active and the BLE link is down, the companion shall start its own GNSS. (INV-14, ADR-007)
- **E03-REQ-79 — Mode by tap:** The companion shall start minimal-fallback only after a rider tap on the status-rail button. (AD-7, E02-REQ-139)
- **E03-REQ-80 — Mode no auto off:** The companion shall not turn minimal-fallback off when the BLE link returns. (E02-INV-4)
- **E03-REQ-81 — Own fix stop:** WHEN the BLE link is up and a newer primary position arrives, the companion shall stop the own-fix source. (INV-14, ADR-007)
- **E03-REQ-82 — Primary resumes:** WHILE the BLE link is up, the companion shall take position from the primary's position frame even while the mode is on. (R12, INV-14)
- **E03-REQ-83 — Stale:** WHILE minimal-fallback is active, the companion shall keep speed, distance, and time stale. (INV-14, INV-15, E02-REQ-140)
- **E03-REQ-84 — No merge:** The companion shall not merge an own fix into speed, distance, time, or average. (INV-15)
- **E03-REQ-85 — No path:** The companion shall contain no ownFix-to-metrics path. (INV-15, G9)
- **E03-REQ-86 — GNSS only:** The companion shall run GNSS only while minimal-fallback is active and the BLE link is down. (AD-10, ADR-010)
- **E03-REQ-87 — FGS type:** WHILE minimal-fallback is active, the companion shall include the location foreground-service type. (AD-10, ADR-010)
- **E03-REQ-88 — Denied:** IF location permission is denied, THEN the companion shall keep the fallback button disabled with the reason. (INV-5, E02-REQ-141)
- **E03-REQ-89 — Label:** WHILE the own fix is shown, the companion shall label it «GPS телефона на руле». (E02-REQ-142)
- **E03-REQ-90 — Toggle off:** WHEN the rider taps the active fallback button, the companion shall turn off the mode and stop the own fix. (E02-REQ-139)
- **E03-REQ-91 — No own outside:** The companion shall not render its own position outside minimal-fallback. (INV-14, E02-REQ-68)
- **E03-REQ-92 — OwnFix flag:** The companion shall use the position frame's ownFix flag to mark own-fix positions. (ADR-007)
- **E03-REQ-93 — 300m:** WHEN the first primary position after fallback is over 300m from the shown position, the companion shall center instantly and show «позиция обновлена». (ADR-007, G9)
- **E03-REQ-94 — No mixing:** WHILE minimal-fallback is active, the companion shall not append own-fix points to the ride line. (INV-15)
- **E03-REQ-95 — Off mode last position:** WHILE minimal-fallback is off and the BLE link is down, the companion shall keep the puck at the last primary position. (INV-14, E02-REQ-140)

### Стендовые доказательства G8, G9 и AS-6 (S4)

- **E03-REQ-96 — G9 run:** A person shall run the G9 fallback check on two real phones. (G9)
- **E03-REQ-97 — G9 own fix:** The G9 run shall show the own fix moving on the map while the link is down. (G9)
- **E03-REQ-98 — G9 stale:** The G9 run shall show speed, distance, and time stale while the fallback is active. (G9)
- **E03-REQ-99 — G9 return:** The G9 run shall show the own fix stop and primary values resume after link return. (G9)
- **E03-REQ-100 — G9 jump:** The G9 run shall show no animated jump greater than 300m on link return. (G9)
- **E03-REQ-101 — G9 no path:** The G9 run shall confirm the absence of an ownFix-to-metrics path. (G9, INV-15)
- **E03-REQ-102 — G9 mode:** The G9 run shall confirm the mode stays under rider control after link return. (G9, E02-INV-4)
- **E03-REQ-103 — G8 map run:** A person shall run the G8 map check on two real phones. (G8)
- **E03-REQ-104 — G8 tethering:** The G8 map run shall use Bluetooth tethering as its network path. (G8)
- **E03-REQ-105 — G8 airplane:** The G8 map run shall show «Нет карты» with the last frame and cache in airplane mode. (G8)
- **E03-REQ-106 — G8 return:** The G8 map run shall show tiles loading after the network returns. (G8)
- **E03-REQ-107 — G8 no wait:** The G8 map run shall show no waiting state while the network is unavailable. (G8)
- **E03-REQ-108 — AS-6 measure:** A person shall measure map frame rate and map power on the reference old device. (AS-6, OKR-3)
- **E03-REQ-109 — AS-6 record:** The AS-6 record shall state whether the vector map holds 15 fps in motion and 0.45 W over 30 minutes. (AS-6, OKR-3)
- **E03-REQ-110 — AS-6 fail:** IF the vector map fails either AS-6 threshold, THEN the companion shall select the raster fallback. (AS-6, ADR-013)
- **E03-REQ-111 — AS-6 notes:** The AS-6 record shall state the raster-fallback decision in the E03 Notes. (AS-6)
- **E03-REQ-112 — OKR-2 measure:** A person shall measure OKR-2 p95 from position_draw lines of a ride journal. (OKR-2)
- **E03-REQ-113 — OKR-2 pass:** The OKR-2 sample shall show p95 at 2000 ms or lower, or record the shortfall. (OKR-2)
- **E03-REQ-114 — Evidence record:** A person shall record the G8, G9, AS-6, and OKR-2 evidence with the plan. (G8, G9, AS-6, OKR-2)
- **E03-REQ-115 — HITL only:** JVM and emulator results shall not close G8, G9, AS-6, OKR-2, G10, or F-2. (G8, G9, G10, F-2)

### G10 и OKR-3 (S5)

- **E03-REQ-116 — G10 run:** A person shall run the G10 full discharge with the map and Bluetooth tethering active. (OKR-3)
- **E03-REQ-117 — G10 layout:** The G10 run shall keep the ride layout, map, screen on, and tethering active during the discharge. (OKR-3)
- **E03-REQ-118 — G10 compare:** The G10 record shall compare the shutdown time with the 4-hour OKR-3 Passable floor. (OKR-3)
- **E03-REQ-119 — G10 network:** The G10 record shall keep the network journal lines so the tethering share is visible. (OKR-3)
- **E03-REQ-120 — G10 wakelock:** The G10 record shall show no held wake lock. (OKR-3)
- **E03-REQ-121 — G10 evidence only:** The OKR-3 result shall come only from the G10 stand run, not JVM or emulator. (OKR-3)
- **E03-REQ-122 — G10 record:** A person shall record the result with device model, Android version, battery and dumpsys output, and journal exports. (OKR-3)
- **E03-REQ-123 — G10 shortfall:** IF the shutdown time is under 4 hours, THEN the record shall state the shortfall and not claim OKR-3 Passable. (OKR-3)
- **E03-REQ-124 — G10 map:** The G10 run shall use the E03 map renderer in the ride layout. (OKR-3)

## Story Coverage Matrix

| Story | Refined Story | Chunky Vertical Slice | Requirements Covered | Binding Invariants | OKRs Moved |
| --- | --- | --- | --- | --- | --- |
| **S1** | [e03-s01](tickets/story-e03-s01-map-band-renderer-and-network.md) | Карта появляется в полосе 30% через MapLibre и style URL: dev-стиль без ключа, prod-ключ из конфигурации, тональность райдера, атрибуция, тайлы и кэш 200 МБ только своим HTTP, явные состояния `MapAvailability` и «Нет карты» при недоступной сети, вес APK и энергоконфорт | E03-REQ-01..E03-REQ-56 | INV-5, INV-16, INV-19 | OKR-3 (энергоконверт карты) |
| **S2** | [e03-s02](tickets/story-e03-s02-position-from-primary-and-ride-line.md) | Позиция с `primary` двигает точку и карту, линия поездки живёт только в памяти, разрыв связи оставляет последний кадр и даёт пунктир на `gapBefore`, а `position_draw` измеряет OKR-2 | E03-REQ-57..E03-REQ-77 | INV-7, INV-9, INV-13, INV-15, INV-19 | OKR-2 (position_draw и p95) |
| **S3** | [e03-s03](tickets/story-e03-s03-minimal-fallback-own-gps.md) | `minimal-fallback` по кнопке райдера включает свой GNSS только без связи; фикс изображается как позиция и не попадает в метрики; связь вернулась — свой фикс гаснет без `ownFix → metrics`, режим остаётся за райдером | E03-REQ-78..E03-REQ-95 | INV-5, INV-9, INV-13, INV-14, INV-15 | — |
| **S4** | [e03-s04](tickets/story-e03-s04-evidence-g8-g9-and-as6.md) | Человек на двух телефонах закрывает G9, G8-карту и AS-6 (15 fps и 0,45 Вт на эталонном старом устройстве), замеряет OKR-2 по `position_draw` и фиксирует решение о растровом резерве | E03-REQ-96..E03-REQ-115 | INV-5, INV-7, INV-9, INV-14, INV-15 | OKR-2 (замер), OKR-3 (AS-6) |
| **S5** | [G10 story](tickets/story-g10-full-companion-discharge-with-tethering-and-the-map.md) | Перенесённый из backlog G10: полный разряд `companion` от 100% в раскладке поездки с картой E03, включённым экраном и Bluetooth-тетерингом; время сравнивается с 4 ч, `network`-строки сохраняются | E03-REQ-116..E03-REQ-124 | INV-1, INV-5, INV-7, INV-16 | OKR-3 (G10) |
| **S6** | [F-2 spike](tickets/spike-does-panu-tethering-come-up-on-api-2629-vendor-rom-companion.md) | Перенесённый из backlog spike: поднимается ли PANU на API 26–29 vendor-ROM companion без непубличных API; ответ решает, поддерживаются ли старые companion для карты или им положено явное «нет карты» | F-2 (spike, без E03-REQ) | INV-5 (через no-map) | — |

Покрытие: `E03-REQ-01..124` распределены без пересечений; S1 56 требований (карта, сеть, доступность, вес), S2 21 (позиция и журнал), S3 18 (резерв), S4 20 (стенд G8/G9/AS-6 и OKR-2), S5 9 (G10). S6 — spike без `E03-REQ`: его собственные Acceptance Criteria в файле. `OKR-2` покрыт S2 и S4, `OKR-3` — S1, S4 и S5. `INV-7` и `INV-9` добавлены в `invariants` эпика, потому что E03 отвечает за локальный журнал позиции без координат и за карту при разрыве связи.

## Done when

- G9: `minimal-fallback` включается только кнопкой райдера, без связи показывает свой фикс, метрики остаются stale; при возврате связи свой фикс гаснет, значения оживают, прыжок больше 300 м не анимируется, а путь «свой фикс → метрики» отсутствует в коде (INV-14, INV-15). Режим остаётся под управлением райдера (E02-INV-4).
- G8-карта: airplane mode → «Нет карты» с последним сохранённым кадром и кэшем, без вечной загрузки; сеть вернулась → тайлы догружаются; разрыв BLE-связи при живой сети оставляет последний кадр карты, а не заглушку (A-7, INV-5, INV-9).
- Полоса карты — ровно `floor(0.30 × contentHeight)` при любом жильце центральной сцены, верхние 48dp растворены; в high-contrast mode раствор укорачивается до 24dp, высота полосы не меняется; точка положения и атрибуция видны всегда, карточка не налезает больше 27% (R33, INV-19, E02-REQ-56, E02-REQ-69..75).
- Тональность карты переключается настройкой E02 кроссфейдом 240ms и не следует теме интерфейса; интерфейс остаётся тёмным (R31).
- Карта рисуется MapLibre Native через `MapStyleSource`/`MapStyleConfig`: dev-стиль без ключа, prod-ключ из `local.properties`/BuildConfig и никогда из git; `MapAvailability` даёт Ready/NoNetwork/NoKey/QuotaExceeded/NoTile, кэш 200 МБ, не больше двух запросов; в `:protocol` нет ни одного кадра или поля с картой (INV-16, R27, OQ-10, ADR-013).
- Замер AS-6 на эталонном старом устройстве: fps при движении ≥ 15 и вклад карты ≤ 0,45 Вт за 30 минут; иначе включается резервный растровый слой, и решение фиксируется в эпике (ADR-013).
- `apkanalyzer` показывает ≤ 6 МБ прироста к APK на один ABI; нативные библиотеки только для `arm64-v8a` и `armeabi-v7a` (ADR-013).
- G10: полный разряд с включённым тетерингом и картой E03; OKR-3 «Passable» 4 ч держится; при меньшем времени фиксируется нехватка, а не достижение (OKR-3).
- OKR-2: p95 от сэмпла позиции до отрисовки ≤ 2000 мс по `position_draw`-строкам журнала; замер идёт на стенде, JVM и эмулятор его не закрывают (OKR-2).
- F-2: ответ стенда на spike S6 записан в E03 Notes или принят владельцем как открытое ограничение; до ответа старые companion API 26–29 не заявляются поддерживаемыми для карты, а без валидированной сети любой companion показывает явное «нет карты» (F-2, INV-5).

## Boundaries

- Non-goal: перетаскиваемая граница, полноэкранная карта и «расширение по выбору райдера»; полоса фиксирована на 30% (R33, решение 2026-12-11).
- Non-goal: работа карты без интернета и офлайн-карты — второй этап; вместо этого явное «нет карты» (INV-5, PRD Scope).
- Non-goal: пересчёт скорости, времени и дистанции из собственного фикса; резерв показывает только позицию (INV-14, INV-15, AD-7).
- Non-goal: автоматическое включение `minimal-fallback` и автоматическое выключение режима при возврате связи; райдеру предлагается полоса с одной кнопкой, режим остаётся за ним (AD-7, E02-INV-4).
- Non-goal: прокси тайлов через `primary` и любые сетевые запросы в `:protocol` (INV-16, R27).
- Non-goal: догон пропущенных позиций после разрыва, навигационные подсказки и маршруты; полоса остаётся картой и позицией (Q-4 открыт, PRD маршрутов не содержит).
- Non-goal: вёрстка раскладки поездки и строка «Карта: тёмная / светлая» в настройках — это E02; здесь карта исполняет выбранную тональность (R31).
- Non-goal: отдельная иконка «нет интернета» в статус-строке помимо «нет карты»; текущий UX-контракт — одно состояние, Q-5 остаётся открытым у владельца продукта.
- Non-goal: изменение потока сопряжения и инструкций райдера по тетерингу — это backlog bug 2 (E01/E06); E03 потребляет сеть E06 и не переписывает тетеринг.
- Non-goal: непубличные API, `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, рефлексия и поднятие точки доступа; F-2 spike только фиксирует ответ (ADR-012).
- Non-goal: изменение версии, `VeloBuild.kt`, `:protocol`, `SCHEMA-v2.md`, релиз, планы сборки и закрытые артефакты E01/E02/E04/E05/E06; закрытие и релиз E03 — отдельные решения.
- Touch point: MapLibre Native и keyed style URL — рендерер и внешний провайдер стиля, ключ из `local.properties`/переменной окружения, в git не попадает; владелец E03, провайдер — F-1 (ADR-013).
- Touch point: кадр `position` с `primary` — производит E01, здесь только потребляется (R12).
- Touch point: интернет на `companion`, `NetworkState` и `TileAccess` — владелец E06; E03 потребляет и не запрашивает сеть сам (E06-REQ-13..17).
- Touch point: место под полосу карты, настройка тональности, зоны точки/атрибуции и налезание карточки — владелец E02; E03 заполняет слот, не меняя раскладку.
- Touch point: `position_draw` в журнале v1 — аддитивное расширение; спецификация `docs/journal-format-v1.md`, golden-line тесты и скрипт замера обновляет история, которая его вводит (ADR-014).
- Touch point: G10/OKR-3 — перенесён из backlog (ticket 4) в S5; F-2 — перенесён из backlog (spike 3) в S6; backlog bug 2 остаётся standalone.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E03: Map and position
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-02 — Ride display (R11, R12, R31, R33)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session (R27)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-5, INV-7, INV-9, INV-13..INV-16, INV-19)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections OKRs (OKR-2, OKR-3), Deferred decisions and risks (OQ-1, OQ-10, A-7), Assumptions (A-3, A-9, A-12)
- concept — docs/product-concept.md, sections 7.1 and 9 (superseded where PRD/UX differ; see Notes)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Layout & Spacing, Elevation & Depth, Components (Nav band)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone, #screen-bands-and-layout, #center-stage, #state-patterns
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md, section Open Questions (Q-4, Q-5)
- stand — _bmad-output/initiative-velocompanion/stand-checks.md, sections 3 and 5
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-7, AD-13, AD-10, AD-11, AD-14, Frame catalog v2 (`position`), Энергетический конверт, Операционный конверт (G8, G9, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-007-primary-owns-ride-metrics.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
- contract — protocol/SCHEMA-v2.md, sections Registry, `position` (0x02), version 2.1
- contract — docs/journal-format-v1.md, sections 2.1 Events and metrics, 3 Session lifecycle and measurement
- contract — _bmad-output/initiative-velocompanion/tickets/epic-e03-map-and-position/tickets/tickets.toml
- story — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s03-map-band.md
- story — _bmad-output/initiative-velocompanion/tickets/epic-e02-ride-screen/tickets/story-e02-s07-degradations-fallback.md
- story — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s01-network-tethering-and-guidance.md
- story — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md
- evidence — _bmad-output/initiative-velocompanion/tickets/epic-e06-companion-internet/tickets/evidence/2026-12-25-classic-pair/summary.md
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — эпик идёт последним и ждёт E02 и E06: карте нужны и место на экране, и интернет; это порядок сборки из PRD, а не рычаг по срокам (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — рендерер и шов зафиксированы (MapLibre Native, `MapStyleSource`, `TileCache`), но провайдер стиля не назван; откат на растр — резерв с измеримым триггером, а не изначальный план (ADR-013).
- Decision: 2026-12-11 — полоса карты фиксирована: ровно 30% высоты контента, растворение верхних 48dp, ни ручки перетаскивания, ни расширения; тональность — настройка E02, применяемая здесь; `covers` расширен на R31 и R33, `invariants` — на INV-19 (решение владельца 2026-12-11).
- Decision: 2026-12-25 — PRD judgment gate пройден: PRD (Epic map E03, R11/R12/R27/R31/R33, OQ-1/OQ-10, A-7), архитектурный хребет (AD-7, AD-10, AD-13, G8/G9/G10), ADR-007/010/011/012/013/014/015, UX-контракт и сохранённые решения E02/E06 уже задают поведение, failure paths и доказательства; отдельный `prd-epic`/`arch-epic` не нужны. Это личный проект, и новые UX/архитектурные сессии не запрашиваются; шов и состояния уже названы.
- Decision: 2026-12-25 — нарезка: S1 (MapLibre, style URL, тональность, тайлы/сеть/`MapAvailability`, вес APK), S2 (позиция с `primary`, линия поездки, `position_draw`, OKR-2), S3 (`minimal-fallback` и свой GNSS), S4 (стенд G8/G9/AS-6/OKR-2), S5 (G10/OKR-3 из backlog ticket 4), S6 (F-2 spike из backlog ticket 3). S1 первой доказывает рискованный путь — рендерер, вес и сеть; S2 и S3 — отдельные домены отказа; S4-S6 — HITL. `after`: S1 — `[epic-e02-ride-screen, epic-e06-companion-internet]`; S2 — `[1]`; S3 — `[1, 2]`; S4 — `[1, 2, 3]`; S5 — `[1, 2]`; S6 — `[]`.
- Decision: 2026-12-25 — граница E02/E03/E06: E02 владеет полосой 30%, слотом, настройками, налезанием, зоной точки/атрибуции и заглушкой; E06 — детектом сети, предпочтением транспорта, состояниями сети и вердиктом `TileAccess`; E03 — рендерером, стилем/тональностью, тайлами и кэшем, `MapAvailability`, позицией, линией, своим фиксом и стендовыми доказательствами. E03 не переписывает E02/E06.
- Decision: 2026-12-25 — F-1 остаётся открытым у владельца продукта (провайдер, лицензия, ключ, лимиты), но нарезку не блокирует: dev идёт на публичном демо-стиле без ключа, prod — на keyed style URL из `local.properties`/BuildConfig; без ключа prod показывает `NoKey`. Ключ не коммитится; провайдер должен быть назван до продуктового релиза.
- Decision: 2026-12-25 — Q-5 (отдельная иконка «нет интернета» в статус-строке) остаётся открытым у владельца продукта; E03 исполняет текущий UX-контракт с одним состоянием `map-no-tiles` и не добавляет второй индикатор. Если владелец захочет отдельную иконку, это отдельное UX/PRD-решение, а не часть этого refine.
- Decision: 2026-12-25 — Q-4 (подсказки маршрута в полосе) остаётся открытым; PRD маршрутов не содержит, поэтому E03 рисует карту, позицию и линию поездки, но не навигационные подсказки.
- Decision: 2026-12-25 — F-2 перенесён из backlog spike 3 в E03 как S6 (HITL): ответ решает, поддерживаются ли старые API 26–29 companion для карты. До ответа старые устройства не заявляются поддерживаемыми; при отсутствии валидированной сети любой companion показывает явное «нет карты». Код не обходит непубличные API.
- Decision: 2026-12-25 — G10/OKR-3 перенесён из backlog ticket 4 в E03 как S5 (HITL). G10 идёт по существующему пути тетеринга E06 (классическое системное сопряжение на проверенной паре, «Доступ да інтэрнэту» на companion, Wi-Fi выключен для Bluetooth-пути); отчёт называет устройство и версию Android. Успех не заявляется при недоборе.
- Decision: 2026-12-25 — backlog bug 2 (сопряжение/инструкция) остаётся standalone вне E03: это E01/E06-путь. E03 не меняет поток сопряжения, не добавляет инструкций по тетерингу и не поднимает сеть.
- Decision: 2026-12-25 — `position_draw` добавляется в журнал v1 аддитивно (sample/draw timestamps, без координат и без `session=none`), чтобы OKR-2 измерялся по позиции так же, как E02 измеряет `draw` по телеметрии; существующие строки, golden-line тесты и экспорт не меняются. Спецификацию, тесты и скрипт обновляет история S2.
- Decision: 2026-12-25 — R11/R12/R27 перечислены в требованиях E03 и цитируются в `E03-REQ`, но не добавлены в `covers` эпика: инициатива объявляет в своём `Requirements` только R16, R18, R30..R52; R11/R12/R27 доходят через её `E03` и Epic map. Добавление их в `covers` создало бы dangling covers на уровне инициативы. R31/R33 остаются в `covers`, как объявленные в контейнере.
- Source conflict: ADR-007 говорит «Резерв гаснет, когда связь жива ≥ 2 с и принята позиция primary с sampledAt новее последней показанной»; E02-REQ-138..140, E02-INV-4, `stand-checks.md` и ограничение владельца говорят, что режим не выключается сам. E03 читает ADR-007 как «гаснет источник собственного фикса», а флаг режима остаётся за райдером до повторного касания. Это записано в E03-REQ-80/81/82; поправка формулировки ADR-007 предлагается архитектору.
- Source conflict: `docs/product-concept.md` §7.1/§9 всё ещё перечисляет профили экрана, офлайн-карты и локальный GPS как MVP; PRD 2026-12-11 и архитектурный хребет (C-6) их отменили: одна раскладка, профилей нет, свой GPS — только `minimal-fallback`, офлайн-карты — второй этап. E03 следует PRD/UX; концепция не переписывается этим срезом.
- Open question: провайдер стиля карты, его лицензия, ключ и лимиты (F-1); рендерер решён, вопрос сужен и снимается до продуктового релиза; владелец — владелец продукта и эпик; нарезку не блокирует.
- Open question: Q-5 — показывать ли в статус-строке иконку «нет интернета» отдельно от «нет карты»? Текущий UX-контракт — одно состояние; владелец — владелец продукта; нарезку не блокирует.
- Open question: F-2 — поднимается ли PANU на API 26–29 vendor-ROM companion без непубличных API? Стендовый вопрос перенесён в S6; до ответа старые companion не заявляются поддерживаемыми; кодом и допущением не закрывается.
- Open question: HITL — G8-карта, G9, AS-6, OKR-2, G10 и F-2 ещё не прогнаны; JVM и эмулятор их не закрывают; владелец — S4, S5, S6.
- Assumption: риск high: карта поверх тетеринга на железе 2017–2019 — одна из двух зон, в которых PRD меньше всего уверен (AS-6); поэтому S1 идёт первой и проверяет вес/рендерер, а AS-6 и G10 остаются HITL.
- Assumption: Q-5/F-1/F-2 являются открытыми вопросами, но не блокируют нарезку: текущий UX-контракт, dev-стиль и шов стиля дают исполнимый путь, а F-2 изолирован в S6 как HITL-риск. Если владелец хочет изменить это до сборки, вопрос возвращается до старта соответствующей истории.
