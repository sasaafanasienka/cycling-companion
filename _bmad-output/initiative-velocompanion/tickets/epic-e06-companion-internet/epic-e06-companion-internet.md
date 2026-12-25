---
tracker_id: ""
type: epic
title: "Companion internet"
parent: "initiative-velocompanion"
status: done
covers: ["E06", "CAP-7", "INIT-01"]
okrs: ["OKR-3"]
invariants: ["INV-1", "INV-5", "INV-6", "INV-7", "INV-9", "INV-16"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md"]
after: ["epic-e01-link-and-session"]
refined: true
risk: high
---

<!-- Refined epic: Description, Outcome, OKRs, Invariants, 48 EARS Requirements (E06-REQ-01..48), Story Coverage Matrix на две истории, Done when, Boundaries, References, Notes. Граница с E03 зафиксирована решением 2026-12-25: E06 владеет сетью, детектом, состояниями, инструкциями и наблюдаемостью; рендер карты, тайлы, позиция, последний кадр и кэш — E03. -->

# E06 — Companion internet

## Description

Интернет на руле без второго SIM: `companion` получает сеть через BLE-тетеринг `primary` на сетевом уровне, детектирует её через `ConnectivityManager` и предпочитает `TRANSPORT_BLUETOOTH` любой другой сети. Когда эпик сделан, `companion` публикует явное состояние сети (`Unknown / Off / Up / NoUpstream / Dropped`) и вердикт доступности тайлов для карты, `primary` показывает карточку «Интернет для руля» с переходом в `Settings.ACTION_TETHER_SETTINGS`, а приложение ни разу не поднимает точку доступа и не вызывает непубличные API. Рендер карты, загрузка тайлов, последний кадр, кэш и явное «нет карты» на полосе — E03, который потребляет состояние E06. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md) и AD-12, AD-13 в [архитектурном хребте](../../../arch-velocompanion/arch-velocompanion.md).

## Outcome

Райдеру на руле нужны карта и данные, а не второй модем: сеть приходит с `primary` на сетевом уровне, приложение только предпочитает и объясняет её, а замер OKR-3 идёт с включённым тетерингом, чтобы цена сети не спряталась в отчёте.

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-3 | Время работы `companion` с включённым экраном на эталонном устройстве, ч | нет продукта | 4 | 6 | 8 | стенд: полный разряд от 100% в раскладке поездки с включённым тетерингом | S1 (сеть, предпочтение, журнал), S2 (G10/OKR-3 стенд) |

## Invariants

- **INV-1 — BLE-only link:** The system shall carry every frame between the primary and the companion over one BLE GATT connection.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-6 — Local only:** The system shall keep ride data, notification content, and settings on the two devices.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.
- **INV-9 — Ride screen persists:** IF the BLE link drops, THEN the companion shall keep the ride screen visible without a blocking dialog.
- **INV-16 — No map data on the wire:** The system shall not carry map tiles or map requests in `:protocol` frames.

## Requirements

### Состояние сети и предпочтение транспорта (`companion`)

- **E06-REQ-01 — Unknown before first report:** The companion shall publish the network state Unknown until the platform reports a network. (ADR-012)
- **E06-REQ-02 — Callback-driven state:** The companion shall update the network state only from platform network callbacks, never from a polling timer. (ADR-012, AD-10)
- **E06-REQ-03 — Validated Bluetooth:** WHEN the platform reports a validated `TRANSPORT_BLUETOOTH` network, the companion shall publish the network state Up. (R25, C-2, ADR-012)
- **E06-REQ-04 — Wi-Fi fallback:** WHEN only a validated `TRANSPORT_WIFI` network exists, the companion shall publish the network state Up. (OQ-2, ADR-012)
- **E06-REQ-05 — Off without network:** WHEN the platform reports no network with internet capability, the companion shall publish the network state Off. (A-7, ADR-012)
- **E06-REQ-06 — No upstream:** WHEN the platform reports a network without validated internet capability, the companion shall publish the network state NoUpstream. (ADR-012, A-7)
- **E06-REQ-07 — Dropped:** WHEN a network published as Up is lost, the companion shall publish the network state Dropped. (ADR-012)
- **E06-REQ-08 — Recovery:** WHEN a validated network returns after Off or Dropped, the companion shall publish the network state Up. (A-7)
- **E06-REQ-09 — Preference:** WHEN validated Bluetooth and Wi-Fi networks coexist, the companion shall report Bluetooth tethering as the preferred network. (R25, C-2, ADR-012)
- **E06-REQ-10 — Stale preference guard:** The companion shall not report Bluetooth as preferred while no validated Bluetooth network exists. (R25, ADR-012)
- **E06-REQ-11 — Wi-Fi accepted as reserve:** IF no validated Bluetooth network exists and a validated Wi-Fi network exists, THEN the companion shall accept Wi-Fi as the internet path. (OQ-2, ADR-012)
- **E06-REQ-12 — No Wi-Fi prompt while tethering up:** WHILE validated Bluetooth tethering is available, the companion shall not prompt the rider to enable Wi-Fi. (R25, ADR-012)
- **E06-REQ-13 — State for the map feature:** The companion shall expose the network state and preferred transport to the map feature. (R27, ADR-012)
- **E06-REQ-14 — Diagnostics line:** The companion diagnostics shall show the current network state and transport. (AD-12, ADR-014)
- **E06-REQ-15 — Tile access unavailable off Up:** WHILE the network state is not Up, the companion shall mark map tile access unavailable. (A-7, INV-5)
- **E06-REQ-16 — Tile access available in Up:** WHILE the network state is Up, the companion shall mark map tile access available. (R27, A-7)
- **E06-REQ-17 — No waiting state:** WHILE map tile access is unavailable, the companion shall not hold a loading or waiting state. (A-7, INV-5)
- **E06-REQ-18 — No network payloads on the wire:** The apps shall not send map tiles, map requests, or network payloads over `:protocol`. (INV-16, R27, OQ-10)
- **E06-REQ-19 — Primary no proxy:** The primary shall not fetch, proxy, or relay map tiles or HTTP for the companion. (INV-16, R27)
- **E06-REQ-20 — No runtime permission:** The companion shall observe the network state without requesting a runtime permission. (ADR-011, ADR-012)
- **E06-REQ-21 — Explicit unavailable state:** IF the platform refuses network observation, THEN the companion shall publish an explicit unavailable state and keep the ride screen reachable. (INV-5, INV-9)
- **E06-REQ-22 — No non-public APIs:** The primary and companion shall not call `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, or reflection into them. (R26, ADR-012)
- **E06-REQ-23 — No hotspot:** The primary and companion shall not start a Wi-Fi hotspot or SoftAp. (R26, ADR-012)
- **E06-REQ-24 — No radio toggle:** The companion shall not enable or disable Wi-Fi or Bluetooth radios to obtain internet. (ADR-012)
- **E06-REQ-25 — No tethering control:** The primary and companion shall not enable, disable, or otherwise control tethering. (R26, ADR-012)

### Журнал, диагностика и инструкции

- **E06-REQ-26 — Network change journal:** WHEN the network state or preferred transport changes, the companion shall write one `network` journal line. (OKR-3, AD-14)
- **E06-REQ-27 — Journal fields:** The `network` journal line shall carry the state and transport only. (OKR-3, INV-7)
- **E06-REQ-28 — Additive journal:** The `network` journal line shall extend journal format v1 additively without changing existing lines. (AD-14)
- **E06-REQ-29 — Primary card:** The primary shall show an internet-for-the-handlebars card that explains enabling Bluetooth tethering on the primary. (ADR-012)
- **E06-REQ-30 — Primary action:** WHEN the rider taps the card action, the primary shall open `Settings.ACTION_TETHER_SETTINGS`. (ADR-012)
- **E06-REQ-31 — Firmware fallback:** IF `Settings.ACTION_TETHER_SETTINGS` is unavailable, THEN the primary shall open `Settings.ACTION_WIRELESS_SETTINGS`. (ADR-012)
- **E06-REQ-32 — Card changes nothing:** The primary card shall not enable tethering or change any network setting. (R26, ADR-012)
- **E06-REQ-33 — Companion no-map instruction:** The companion shall show a tethering instruction in its no-map state that names the primary. (ADR-012, E02-REQ-63)
- **E06-REQ-34 — Instruction text:** The companion shall use the text «Тетеринг на основном телефоне» for that instruction. (DESIGN.md, E02-REQ-63)
- **E06-REQ-35 — No enabling action:** The companion shall offer no action that enables tethering or opens a tethering setting. (ADR-012, R26)

### Стендовые доказательства (HITL)

- **E06-REQ-36 — G8 tethering Up:** The G8 stand check shall show the companion network state Up after the rider enables Bluetooth tethering on the primary. (G8, OKR-3)
- **E06-REQ-37 — G8 airplane mode:** The G8 stand check shall show the companion network state Off or Dropped in airplane mode. (G8, A-7)
- **E06-REQ-38 — G8 SoftAp:** The G8 stand check shall show no application-started SoftAp in `adb shell dumpsys wifi`. (R26, ADR-012)
- **E06-REQ-39 — G8 API scan:** The G8 check shall report zero matches for `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`, and `getDeclaredMethod`. (R26, ADR-012)
- **E06-REQ-40 — G8 guidance on phones:** The G8 stand check shall open the tethering settings from the primary card and show the companion instruction. (ADR-012)
- **E06-REQ-41 — G8 evidence only:** The G8 result shall come from the two-phone stand run, not JVM or emulator tests. (G8)
- **E06-REQ-42 — F-2 stand question:** The E06 stand check shall answer whether PANU comes up on API 26–29 vendor ROMs without non-public APIs. (F-2, ADR-012)
- **E06-REQ-43 — F-2 stays open:** The F-2 question shall stay open until the stand records its answer. (F-2)
- **E06-REQ-44 — G10 run:** The G10 battery run shall discharge the companion from 100% with the screen on, the ride layout, and tethering active. (OKR-3, G10)
- **E06-REQ-45 — OKR-3 comparison:** The G10 run shall record the shutdown time and compare it with the OKR-3 Passable floor of 4 hours. (OKR-3)
- **E06-REQ-46 — G10 network share:** The G10 run shall keep the `network` journal lines so the tethering share of the drain is visible. (OKR-3, G10)
- **E06-REQ-47 — OKR-3 evidence only:** The OKR-3 result shall come only from the G10 stand run, not JVM or emulator tests. (OKR-3)
- **E06-REQ-48 — Stand record:** A person shall record the E06 stand results with the story plan, including `dumpsys` output and journal exports. (G8, G10)

## Story Coverage Matrix

Две истории; покрытие непрерывное и без пересечений — `E06-REQ-01..48`. Каждая история — Refined Story в [tickets/tickets.toml](tickets/tickets.toml) и своим файлом, с явными `covers`, своим уровнем проверки и своим `after`. Порядок строк — порядок сборки.

| Story | Refined Story | Level | Requirements Covered | Binding Invariants | OKRs Moved |
| --- | --- | --- | --- | --- | --- |
| `e06-s01-network-tethering-and-guidance` | [story](tickets/story-e06-s01-network-tethering-and-guidance.md) | both (jvm + emulator) | E06-REQ-01..35 | INV-1, INV-5, INV-6, INV-7, INV-9, INV-16 | OKR-3 (сеть, предпочтение, журнал) |
| `e06-s02-evidence-g8-f2-and-okr3-stand` | [story](tickets/story-e06-s02-evidence-g8-f2-and-okr3-stand.md) | device (HITL) | E06-REQ-36..48 | INV-1, INV-5, INV-7, INV-16 | OKR-3 (G10, стенд) |

Первая история — `e06-s01-network-tethering-and-guidance`: она первой доказывает рискованный путь — сеть приходит на сетевом уровне, `companion` различает `TRANSPORT_BLUETOOTH` и `TRANSPORT_WIFI`, публикует явные состояния `Unknown / Off / Up / NoUpstream / Dropped` и вердикт доступности тайлов, `primary` показывает карточку «Интернет для руля», а `companion` — текстовую инструкцию без действия; там же аддитивная строка журнала и диагностика. Вторая — `e06-s02-evidence-g8-f2-and-okr3-stand`: человек на двух реальных телефонах прогоняет G8 (тетеринг поднят → `Up`, airplane mode → `Off`/`Dropped`, нет SoftAp, нет непубличных API, карточка открывает системный экран), отвечает на F-2 про PANU на API 26–29 и выполняет G10/OKR-3 с включённым тетерингом.

Уровни: `both` — JVM и эмулятор; `device` — два телефона/реальный стенд. G8, G10/OKR-3 и ответ на F-2 остаются открытыми HITL-пунктами до реального прогона и не закрываются JVM/эмулятором.

## Scope from the PRD

Требования, которые эпик обязан закрыть: R25 (тетеринг `primary` предпочитается любой другой сети для тайлов — в прочтении «предпочитает и объясняет», C-2), R26 (приложение не поднимает Wi-Fi-точку доступа и не управляет тетерингом), R27 (тайлы карты `companion` тянет сам по собственной сети; тайлы и сетевые запросы не входят в `:protocol` — INV-16, OQ-10).

Решения и ограничения, на которые эпик опирается: OQ-2 (BLE-тетеринг — приоритетный путь, Wi-Fi-точка — ручной резерв райдера вне приложения), OQ-10 и INV-16 (интернет приходит на сетевом уровне, тайлов и сетевых запросов в `:protocol` нет и не будет), A-7 (без интернета — явное «нет карты», без пустого экрана и вечной загрузки), C-2 и ADR-012 (R25 — «предпочитает и объясняет»; никаких `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN` и рефлексии), ADR-013 (рендерер, тайлы, кэш, последний кадр и явное «нет карты» на полосе — E03; E06 поставляет состояние сети и вердикт доступности тайлов), AD-10/ADR-010 (энергоконверт, замер OKR-3 с включённым тетерингом), AD-14/ADR-015 (журнал; строка `network` аддитивна), AD-12 (состояние сети видно в диагностике).

## Done when

- G8 (часть E06): райдер включает «Bluetooth tethering» на `primary` → `companion` публикует сеть `Up` и предпочитает `TRANSPORT_BLUETOOTH`; airplane mode → `Off`/`Dropped`; `adb shell dumpsys wifi` не показывает SoftAp, поднятый приложением; grep по `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN` и `getDeclaredMethod` даёт ноль совпадений (R25, R26, ADR-012).
- G8 (часть карты, E03): загрузка тайлов при `Up` и явное «нет карты» с последним сохранённым кадром и кэшем, без вечной загрузки, проверяются в E03, который потребляет состояние сети и вердикт доступности тайлов E06; E06 не рисует карту, тайлы и позицию (A-7, INV-5, INV-16, ADR-013, Decision 2026-12-25).
- `NetworkProbe` на фейковых `NetworkCapabilities` даёт явные состояния `Unknown / Off / Up / NoUpstream / Dropped` и порядок предпочтения BLUETOOTH → WIFI → нет сети; `companion` не ждёт таймаута, чтобы пометить тайлы недоступными (R25, A-7, ADR-012).
- Карточка настройки на `primary` ведёт в `Settings.ACTION_TETHER_SETTINGS` (резерв — `Settings.ACTION_WIRELESS_SETTINGS`) и объясняет, что включить; на `companion` — текстовая инструкция «Тетеринг на основном телефоне» в состоянии «нет карты» без попыток что-то включить (ADR-012).
- Журнал: аддитивная строка `network` со состоянием и транспортом, без прочих полей; диагностика `companion` показывает состояние сети и транспорт; формат v1 и существующие строки не меняются (OKR-3, AD-14, INV-7).
- В `:protocol` нет ни одного типа или поля с картой, тайлами или сетевыми запросами; реестр `protocol/SCHEMA-v2.md` (v2.1) не меняется; `:protocol`, версии и `VeloBuild.kt` не трогаются (INV-16, AD-5, ADR-015).
- G10/OKR-3: полный разряд `companion` от 100% в раскладке поездки, экран включён, тетеринг активен; зафиксированное время сравнивается с «Passable» 4 ч, вклад сети виден в `network`-строках журнала; результат остаётся открытым HITL-пунктом до прогона на стенде (OKR-3, G10).
- F-2 остаётся открытым стендовым вопросом: поднимается ли PANU на `companion` (API 26–29, вендорные ROM) без непубличных API; кодом и допущением не закрывается (F-2, ADR-012).
- G8, G10/OKR-3, F-2 и приёмка на двух реальных телефонах остаются открытыми HITL-пунктами до реального прогона; JVM и эмулятор их не закрывают (G8, G10, F-2).

## Boundaries

- Non-goal: поднятие точки доступа, вызовы непубличных API и рефлексия в них; тетеринг — конфигурация ОС и райдера, приложение только детектирует сеть, предпочитает её и ведёт к системному экрану (R25, R26, ADR-012).
- Non-goal: прокси HTTP на `primary` и передача тайлов, сетевых запросов или состояния сети кадрами (INV-16, R27, OQ-10).
- Non-goal: рендер карты, загрузка тайлов, позиция, точка положения, атрибуция, последний кадр, кэш и явное «нет карты» на полосе — E03, который потребляет вердикт доступности тайлов E06; полоса E02 и её заглушка не переписываются (A-7, ADR-013, Decision 2026-12-25).
- Non-goal: предзагрузка регионов и офлайн-карты — второй этап (PRD Scope).
- Non-goal: IPC по Wi-Fi между устройствами; кадры идут только по BLE (INV-1).
- Non-goal: включение/выключение радио, управление тетерингом, запрос Wi-Fi или точки доступа приложением (ADR-012, R26).
- Non-goal: новые runtime-разрешения; для наблюдения сети `companion` объявляет только установочное `ACCESS_NETWORK_STATE`; `INTERNET`, тайлы и ключ стиля — E03 (ADR-011, ADR-013).
- Non-goal: менять `:protocol`, `SCHEMA-v2.md`, версии, `VeloBuild.kt`, журнал v1, скрипты, E01–E05 и `stand-checks.md`; этот PO-срез артефакты не меняет.
- Touch point: `ConnectivityManager` / `NetworkCapabilities` — платформенный источник состояния сети; приложение только читает через `platform/` (ADR-011, ADR-012); `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN` не вызываются.
- Touch point: карточка `primary` и текстовая инструкция `companion` живут в существующих онбординг/настроечных поверхностях приложений; системный экран тетеринга открывает ОС.
- Touch point: тайл-сервер, keyed style URL, кэш и рендерер — внешний провайдер и E03 (ADR-013).
- Touch point: связка, разрешения и журнал — владелец E01; здоровье BLE-линка и экраны — E02; здесь только потребляются.

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E06: Companion internet
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session (R25..R27)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section OKRs (OKR-3), Invariants (INV-1, INV-5, INV-6, INV-7, INV-9, INV-16), Deferred decisions and risks (OQ-2, OQ-10, A-7)
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Components (Nav band), Layout & Spacing
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md#map-band-and-tone, #state-patterns, #voice-and-tone
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-10, AD-11, AD-12, AD-13, AD-14, Энергетический конверт, Операционный конверт (G8, G10)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-012-tethering-is-os-owned.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-013-map-tiles-over-own-http.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-015-ride-session-id-and-journal-key.md
- contract — protocol/SCHEMA-v2.md, sections Registry, version 2.1
- contract — docs/journal-format-v1.md, section 2.1 Events and metrics
- evidence — _bmad-output/initiative-velocompanion/stand-checks.md
- policy — AGENTS.md, section Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — эпик ждёт только E01: сети нужны связка, разрешения и канал; E03, наоборот, ждёт этого эпика, потому что карте нужен интернет (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — R25 выполняется как «предпочитает и объясняет»: приложение не поднимает PAN и не просит Wi-Fi, пока тетеринг не признан недоступным (C-2, ADR-012).
- Decision: 2026-12-25 — граница E06/E03 разведена существующими решениями: E06 владеет детектом сети, предпочтением транспорта, явными состояниями сети, вердиктом доступности тайлов, инструкциями и наблюдаемостью (`network`-строка, диагностика); рендер карты, загрузка тайлов, позиция, последний кадр, кэш и явное «нет карты» на полосе — E03, который потребляет вердикт E06 (E03 Touch point: сеть — владелец E06; A-7, ADR-013, INV-5, INV-16). Строки `Done when` про загрузку тайлов и «нет карты с последним кадром» читаются как проверка E03 после E06; продуктовый выбор не требуется.
- Decision: 2026-12-25 — PRD judgment gate пройден: PRD (Epic map E06, R25–R27, OQ-2, OQ-10, A-7), архитектурный хребет (AD-12, AD-13, AD-10, G8, G10), ADR-010/011/012/013/014/015, UX-контракт и сохранённые заметки эпика уже задают поведение райдера, правила, failure paths и доказательства; отдельный `prd-epic` не нужен. F-2 — стендовый вопрос, а не продуктовая или UX-разработка; UX Q-5 записан открытым и нарезку не блокирует (текущий UX-контракт говорит об одном состоянии).
- Decision: 2026-12-25 — нарезка: две Refined Stories `s01 → s02`; s01 покрывает E06-REQ-01..35 (состояние сети и предпочтение, вердикт доступности тайлов, журнал и диагностика, карточка `primary` и инструкция `companion`), s02 — E06-REQ-36..48 (G8, F-2, G10/OKR-3, HITL). `after`: s01 — `epic-e01-link-and-session` (гейт эпика), s02 — `[1]`; `hitl=true` только у s02.
- Decision: 2026-12-25 — сеть наблюдается через `ConnectivityManager`/`NetworkCapabilities`; `companion` объявляет только установочное `ACCESS_NETWORK_STATE` (runtime-разрешения не добавляются), `primary` карточка меняет только навигацию; `Settings.ACTION_TETHER_SETTINGS` с резервом `Settings.ACTION_WIRELESS_SETTINGS`; `INTERNET`, тайлы, keyed style URL и `MapStyleSource` остаются E03.
- Decision: 2026-12-25 — журнал: строка `network` (состояние + транспорт) аддитивна к v1; существующие строки, golden-line тесты и экспорт не меняются; билдер обновляет `docs/journal-format-v1.md`, golden-line тесты и измерение OKR-3; этот PO-срез документы, скрипты и код не меняет.
- Decision: 2026-12-25 — ссылка тонкого `Done when` на `protocol/SCHEMA-v1.md` заменена действующим `protocol/SCHEMA-v2.md` (v2.1, ADR-015); проверка — отсутствие типов и полей карты/сети в реестре v2.1, `:protocol` не меняется.
- Open question: F-2 — поднимается ли PANU на `companion` (API 26–29, вендорные ROM) без непубличных API? Стендовый вопрос, снимается в s02 до начала E03; кодом и допущением не закрывается.
- Open question: UX Q-5 — показывать ли в статус-строке иконку «нет интернета» отдельно от «нет карты»? Текущий UX-контракт (`map-no-tiles`) говорит об одном состоянии; владелец — владелец продукта; на нарезку не влияет, состояние сети и транспорт E06 уже публикует.
- Open question: HITL — G8, G10/OKR-3 и приёмка на двух реальных телефонах ещё не прогнаны; JVM и эмулятор их не закрывают, владелец — s02.
- Assumption: риск high: успех эпика зависит от прошивок стенда (F-2) и от того, поднимается ли PANU на старых ROM; проверка сверх критериев s01 — стенд s02.
- Decision: 2026-12-25 — G8 принят с условиями: сетевой слой E06 принят. На проверенной паре (Xiaomi 2203129G, Android 14 + Redmi 2201117TG, Android 13, MIUI) для PANU/Bluetooth-тетеринга нужно классическое системное BR/EDR-сопряжение: штатный LE-first поток приложения давал BR/EDR-бонд, на котором PANU стабильно падал (`BNEP 0x3`, на `primary` — `SECURITY_COMPLETE_NEG`), в том числе после чистой перепары; классическое сопряжение дало рабочий бонд. На `companion` должен быть включён переключатель «Доступ да інтэрнэту»; после airplane mode он сбрасывается, его нужно включить снова, а BLE-связке приложений нужен ручной retry/перезапуск. При включённом Wi‑Fi на `companion` ОС выбирает Wi‑Fi и убирает Bluetooth-сеть; приложение честно показывает `up · wifi`; это принято как поведение ОС (R25 — предпочтение среди сетей, которые ОС реально отдаёт; ADR-012 не меняется). G8 HITL-задача остаётся `[x]`; F-2 и G10/OKR-3 остаются `[ ]`. Отдельный PRD/UX-тикет на R25 не создаётся: инструкция райдеру входит в follow-up по сопряжению/инструкции. Evidence: `evidence/2026-12-25-classic-pair/summary.md`, `evidence/2026-12-25-stand-run/summary.md`.
- Decision: 2026-12-25 — F-2 принят как открытое ограничение для закрытия E06: подходящего устройства (API 26–29, вендорный ROM) нет; вопрос не закрыт кодом или допущением; поддерживать старые устройства как проверенные нельзя. Follow-up: `_bmad-output/backlog/` ticket 3 — стенд PANU на API 26–29.
- Decision: 2026-12-25 — G10/OKR-3 принят как открытое ограничение для закрытия E06: полный разряд с активным тетерингом переносится на E03/отдельный стенд вместе с картой; OKR-3 не заявляется достигнутым. Follow-up: `_bmad-output/backlog/` ticket 4 — G10/OKR-3.
- Decision: 2026-12-25 — UX Q-5 (отдельная иконка «нет интернета» vs «нет карты») отложен до E03; текущий UX-контракт об одном состоянии сохраняется.
- Decision: 2026-12-25 — follow-up по сопряжению/инструкции создан в backlog: ticket 2 — clean-slate проверка «классическое системное сопряжение → чистые записи приложения → онбординг», решение/реализация (менять ли поток сопряжения E01 или достаточно инструкции/подсказок) и инструкция райдеру (классическое сопряжение, «Доступ да інтэрнэту» на companion, Wi-Fi off на companion для Bluetooth-пути, ручное восстановление после airplane mode) со ссылками на evidence. E01 и ADR-012 сейчас не меняются.
- Decision: 2026-12-25 — релиз отложен до E03; версия остаётся 0.7.1 / 20; bump, теги и релизы не делаются. Эпик и истории 6.1/6.2 закрыты как `done` по решению владельца: G8 принят с условиями, F-2 и G10/OKR-3 — открытые ограничения, Q-5 — в E03; follow-up-тикеты 2–4 в `_bmad-output/backlog/`.
