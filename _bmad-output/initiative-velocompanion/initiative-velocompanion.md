---
tracker_id: ""
type: initiative
title: "Velocompanion: второй экран на руле"
parent: ""
covers: []
okrs: ["OKR-1", "OKR-2", "OKR-3", "OKR-4", "OKR-5", "OKR-6", "OKR-7"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "docs/product-concept.md", "AGENTS.md", "_bmad/config.toml"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md", "_bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md"]
after: []
risk: high
---

<!-- Контракт контейнера: Outcome, OKRs, Capabilities (E01.., CAP-N, INIT-N), EARS Invariants, Done when, Boundaries, References, Notes. Полная проза PRD и архитектуры остаётся в sources:/companions:. -->

# Velocompanion: второй экран на руле

## Description

Старый Android-телефон на руле становится вторым экраном основного: `:companion` показывает крупные показатели поездки, карту, центральную сцену для уведомлений и пульт плеера, `:primary` в кармане считает метрики, слушает уведомления, держит медиасессии и раздаёт кадры. Когда инициатива завершена, райдер едет всю поездку, не доставая основной телефон: связка поднимается сама, значения честно помечаются при разрыве, уведомление не закрывает карту, музыка управляется с руля, а звук остаётся в наушниках на `primary`. Вход — принятый [PRD инициативы](../prd-velocompanion/prd-velocompanion.md); сквозные решения и энергетический конверт — в [архитектурном хребте](../arch-velocompanion/arch-velocompanion.md).

## Outcome

Райдер-коммьютер с запасным телефоном проводит поездку без остановки ради уведомления и без взгляда в карман, удерживая ≥ 80% поездок без ручного переподключения (OKR-1) и ≥ 4 ч работы `companion` с включённым экраном (OKR-3).

## OKRs

Границы и правила замера — дословно из PRD; телеметрии нет (INV-7), поэтому числа снимает тестировщик с журнала сессии на стенде из двух устройств (решение A-8).

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Children |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-1 | Доля поездок без ручного переподключения, % | нет продукта | 80% | 92% | 98% | журнал сессии: события reconnect на поездку | E01 |
| OKR-2 | p95 задержка от сэмпла позиции или датчика до отрисовки на `companion`, мс | нет продукта | 2000 | 1000 | 500 | журнал сессии: метки сэмпла и отрисовки на одном такте | E01, E02, E03 |
| OKR-3 | Время работы `companion` с включённым экраном на эталонном устройстве, ч | нет продукта | 4 | 6 | 8 | стенд: полный разряд от 100% в раскладке поездки с включённым тетерингом | E02, E03, E06 |
| OKR-4 | Время от запуска сессии до первого кадра на `companion`, с | нет продукта | 8 | 4 | 2 | 20 холодных стартов в журнале сессии | E01, E02 |
| OKR-5 | p95 задержка от нажатия кнопки до применения команды на `primary`, мс | нет продукта | 500 | 300 | 150 | журнал сессии: метка нажатия и метка применения | E05 |
| OKR-6 | p95 задержка от появления уведомления на `primary` до показа в зоне, с | нет продукта | 3 | 2 | 1 | журнал сессии: две метки времени | E04 |
| OKR-7 | Доля поездок пилота хотя бы с одной командой с руля | 0 | 30% | 50% | 70% | 4 недели пилота, 5–8 райдеров, журналы сессий (решение A-10) | E04, E05 |

Контрметрики держатся инвариантами, а не отдельными целями: замороженные значения старше 3 с не показываются как живые (INV-8), частота кадров не ниже 1 Гц (R4), уведомление не перекрывает данные поездки (INV-4), яркость не экономится ниже контраста INV-10, пульт не занимает больше 20% экранного времени (OKR-7 контрметрика).

## Capabilities

Шесть вертикальных срезов из Epic map PRD; ID и названия эпиков не переименовываются, на них ссылаются архитектура и гейты.

| ID | Capability / Workstream | Owning Children | OKRs Moved |
| --- | --- | --- | --- |
| E01 | Link and session: сопряжение, автоподключение, кадры v1, состояние связи, онбординг доступа | epic-e01-link-and-session | OKR-1, OKR-4 |
| E02 | Ride screen: одна раскладка поездки, две ступени скорости, настройки райдера, метка stale | epic-e02-ride-screen | OKR-2, OKR-3, OKR-4 |
| E03 | Map and position: полоса карты 30%, позиция с `primary`, резервный приёмник в `minimal-fallback` | epic-e03-map-and-position | OKR-2, OKR-3 |
| E04 | Notification zone: центральная сцена, тайминги 3 с и 8 с, фильтр на `primary` | epic-e04-notification-zone | OKR-6, OKR-7 |
| E05 | Media remote: команды, метаданные, карточка и полоска плеера в общем слоте | epic-e05-media-remote | OKR-5, OKR-7 |
| E06 | Companion internet: BLE-тетеринг с `primary` на сетевом уровне | epic-e06-companion-internet | OKR-3 |

## Capabilities Matrix

Возможности продукта (`CAP-N`) и направления PRD (`INIT-N`) с владельцами; сопоставление дословное из Capabilities Matrix и Initiatives PRD.

| ID | Capability / Workstream | Owning Children | OKRs Moved |
| --- | --- | --- | --- |
| CAP-1 | Device session: сопряжение, подключение, переподключение, состояние связи | E01 | OKR-1, OKR-4 |
| CAP-2 | Ride metrics and telemetry: показатели и их доставка кадрами | E01, E02 | OKR-2, OKR-4 |
| CAP-3 | Map and position: полоса карты 30%, позиция с `primary`, резервный приёмник в режиме `minimal-fallback` | E03 | OKR-2, OKR-3 |
| CAP-4 | Screen layout and legibility: одна раскладка, настройки райдера, тёмная тема, контраст | E02 | OKR-3 |
| CAP-5 | Notification stage: приём, показ и тайминги уведомлений | E04 | OKR-6 |
| CAP-6 | Media remote: команды, метаданные, карточка и полоска плеера | E05 | OKR-5, OKR-7 |
| CAP-7 | Companion internet: BLE-тетеринг с `primary` на сетевом уровне | E06 | OKR-3 |
| INIT-01 | Ride session: два телефона связаны, передают показатели сами и дают рулю интернет | E01, E02, E06 | OKR-1, OKR-2, OKR-4 |
| INIT-02 | Ride display: крупная скорость, единая раскладка, полоса карты 30%, читаемость на солнце | E02, E03 | OKR-2, OKR-3 |
| INIT-03 | Notification zone: уведомление видно в центральной сцене и не закрывает карту целиком | E04 | OKR-6 |
| INIT-04 | Media remote: музыкой управляют с руля, звук остаётся в наушниках | E05 | OKR-5, OKR-7 |

## Invariants

Дословно из PRD; каждый эпик наследует те, что перечислены в его `invariants`.

- **INV-1 — BLE-only link:** The system shall carry every frame between the primary and the companion over one BLE GATT connection.
- **INV-2 — Versioned frames:** WHEN either device receives a frame, the system shall discard the frame without a schema version from `:protocol`.
- **INV-3 — No audio across devices:** The system shall not transfer audio between the primary and the companion.
- **INV-4 — Notification zone only:** WHEN a notification arrives during a ride, the companion shall render it in the center stage only.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-6 — Local only:** The system shall keep ride data, notification content, and settings on the two devices.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.
- **INV-8 — Stale marked:** WHILE no telemetry frame arrived for 3 s, the companion shall mark every displayed ride value as stale.
- **INV-9 — Ride screen persists:** IF the BLE link drops, THEN the companion shall keep the ride screen visible without a blocking dialog.
- **INV-10 — Sunlight floor:** WHILE high-contrast mode is on, the companion shall render ride values at a contrast ratio of 7:1 or higher.
- **INV-11 — Android floor:** IF a device runs below API 26 (companion) or API 29 (primary), THEN onboarding shall stop with an unsupported-device message.
- **INV-12 — Encrypted link:** The system shall encrypt the BLE link between the primary and the companion before the first frame.
- **INV-13 — Primary owns ride metrics:** The companion shall take speed, distance, and session time from the primary.
- **INV-14 — Fallback position only:** WHILE the BLE link is down, the companion shall show its own position fix only in the rider-confirmed fallback mode.
- **INV-15 — Sources never merged:** The system shall not merge a companion position fix into the ride metrics from the primary.
- **INV-16 — No map data on the wire:** The system shall not carry map tiles or map requests in `:protocol` frames.
- **INV-17 — No player picker:** The companion shall not offer a list of media sessions.
- **INV-18 — One stage item:** The center stage shall show no more than one item at any time.
- **INV-19 — Map floor:** The center stage shall never cover the position puck, the map attribution, or more than 27% of the map band.
- **INV-20 — One pairing ceremony:** The system shall not run a second pairing ceremony beside the Android system bond.

## Requirements

Требования, добавленные и переписанные решениями 2026-12-11 и 2026-12-14, объявлены здесь, потому что их покрывают эпики: остальные `R1..R15`, `R17`, `R19..R29` остаются на уровне PRD и доходят до эпиков через `Epic map` и `covers` их `E0X`-идентификаторов, а не дублируются в контейнере.

- **R16 — Notification timing:** WHEN the companion shows a notification, the companion shall hide it after 3 s.
- **R18 — Missed calls:** WHEN a call is missed, the companion shall show it in the center stage for 8 s.
- **R30 — Speed floor:** WHILE a card occupies the center stage, the companion shall keep the speed at 60sp or larger.
- **R31 — Map tone:** The companion shall apply the rider's map tone setting independently of the system theme.
- **R32 — Missed-call chip:** WHILE a missed call stays unacknowledged, the companion shall show a chip in the status rail.
- **R33 — Map band height:** The companion shall keep the map band at 30% of the content height at every state.
- **R34 — Media card visible:** WHILE the media session is active on the primary, the companion shall keep the media card visible.
- **R35 — Media card collapse:** WHEN the full media card stays for 8 s, the companion shall collapse it to a strip.
- **R36 — Media card expand:** WHEN the rider taps the media strip, the companion shall expand the full media card.
- **R37 — System pairing only:** The system shall pair the two devices only through the Android system bond dialog.
- **R38 — No in-app code:** The system shall not show an in-app pairing code, a code window, or an attempt counter.
- **R39 — Connect on the companion:** WHEN the rider taps Connect on the companion, the companion shall connect to the bonded primary.
- **R40 — Connect on the primary:** WHEN the rider taps Connect on the primary, the primary shall start discovery.
- **R41 — Found device shown:** WHEN discovery finds a device, the primary shall show its name and its address.
- **R42 — Pair from the result:** WHEN the rider taps a found device, the primary shall open the system bond dialog.
- **R43 — Waiting on the bars:** WHILE the primary bonds a device, the companion shall show the waiting-for-confirmation state.
- **R44 — Missing permission:** WHEN the Connect action needs a permission, the system shall request it in the system dialog.
- **R45 — Bluetooth off:** WHEN the Connect action finds Bluetooth off, the system shall show the system enable request.
- **R46 — Denied for good:** IF a permission is denied permanently, THEN the Connect action shall open the app settings screen.
- **R47 — Search progress:** WHILE a discovery runs, the companion shall show the search progress and the elapsed seconds.
- **R48 — No dead button:** WHILE a discovery runs, the companion shall not show a search button that ignores taps.
- **R49 — Search timeout:** WHEN a discovery finds nothing within 30 s, the companion shall show an explicit empty result.
- **R50 — Retry:** WHEN the rider taps Retry, the companion shall start a new discovery.
- **R51 — Auto connect:** WHEN both apps are open and Bluetooth is on, the companion shall connect to the bonded primary without a tap.
- **R52 — Auto restore:** WHILE both apps are open, the companion shall restore a dropped link to the primary without a tap.

## Done when

- Гейты сборки и контракта зелёные: G1 (`gradlew.bat assembleDebug`, `test`, `lint` только через wrapper), G2 (`:protocol:test` golden-векторы всех типов), G3 (шифрование линка и PIN-сопряжение на двух устройствах).
- OKR-4 «Passable» 8 с и хотя бы «Good» 4 с на 20 холодных стартах стенда A-8; OKR-1 ≥ 80% поездок без ручного переподключения по журналу сессии, INV-8 и INV-9 подтверждены гейтом G4.
- OKR-2 p95 ≤ 2000 мс на связке «сэмпл → отрисовка» и OKR-3 ≥ 4 ч полного разряда в раскладке поездки с включённым тетерингом (G10, стенд A-8).
- OKR-5 p95 ≤ 500 мс (G7) и OKR-6 p95 ≤ 3 с (G6); пилот OKR-7 даёт ≥ 30% поездок хотя бы с одной командой с руля (решение A-10).
- INV-16 и INV-17 подтверждены отсутствием кода: в `:protocol` нет тайлов и сетевых запросов, в `:companion` нет списка сессий, `androidx.media` и запроса аудиофокуса.

## Boundaries

- Non-goal: iOS, сервер, аккаунт, облачный релей, WebSocket и Wi-Fi IPC между устройствами; канал только BLE (INV-1).
- Non-goal: телеметрия, аналитика и crash reporting; замеры снимаются локальным журналом сессии (INV-7, AD-14).
- Non-goal: аудиопоток или аудиофокус на `companion`; звук не пересекает границу устройств (INV-3).
- Non-goal: `companion` как самостоятельный велокомпьютер без `primary`, список медиасессий и выбор плеера, полноценный плеер с библиотекой.
- Non-goal: запись трека, GPX и Strava (OQ-5), офлайн-карты, датчики BLE/ANT+, громкость и обложка в пульте (OQ-7), синхронизация настроек — второй этап.
- Touch point: Android BLE GATT (соединение, MTU, bond) — ОС владеет стеком, приложение только объявляет права характеристики; owner: epic-e01-link-and-session.
- Touch point: `NotificationListenerService` — special access, включается райдером в системных настройках; owner: epic-e04-notification-zone (онбординг special access и поток событий); E01 s06 отложил слушатель, строку и перечитывание в E04 (решение 2026-12-13).
- Touch point: `MediaSessionManager` и `MediaController` — ОС и сторонние плееры владеют сессиями; owner: epic-e05-media-remote.
- Touch point: BLE-тетеринг (PAN) — ОС и райдер поднимают сеть, приложение только детектирует и ведёт к системному экрану; owner: epic-e06-companion-internet.
- Touch point: тайл-сервер карты и MapLibre Native — внешний провайдер стиля и рендерер; owner: epic-e03-map-and-position.
- Touch point: Gradle wrapper, каталог версий и три модуля сборки — кладёт первый эпик, дальше только потребляются; owner: epic-e01-link-and-session.

## References

- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, sections OKRs, Invariants, Requirements, Capabilities Matrix, Epic map, Deferred decisions and risks
- companion — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-1..AD-14, Frame catalog v1, Операционный конверт (гейты G1..G10), Contract index
- companion — _bmad-output/arch-velocompanion/adr/, ADR-001..ADR-014
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md, sections Typography, Layout & Spacing, Components
- ux — _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md, sections Screen Bands and Layout, Center Stage, Notification Queue, Media Player, Map Band and Tone
- prd — docs/product-concept.md
- policy — AGENTS.md, sections Policy, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — шесть эпиков взяты дословно из Epic map PRD, один эпик на запись `E01..E06`, без переименования и без нарезки историй; порядок сборки E01 → E02 → E04 → E05 → E06 → E03 взят из PRD и решения OQ-11, поэтому таблицы в `tickets/` идут в порядке сборки, а `id` эпика равен его номеру в PRD.
- Decision: 2026-12-09 — `CAP-1..CAP-7` и `INIT-01..INIT-04` остаются на уровне инициативы и распределены по эпикам дословно по Capabilities Matrix и Initiatives PRD; эпик покрывает и свой `E0X`, и свои `CAP-N`, и свои `INIT-N`, чтобы ни один родительский ID не остался без владельца.
- Decision: 2026-12-09 — карте нужны и экран, и сеть, поэтому E03 идёт последним и ждёт E02 и E06, как записано в Epic map PRD; это порядок сборки, а не рычаг по срокам (OQ-11).
- Decision: 2026-12-14 — сопряжение переписано владельцем: единственная церемония — системный bond Android, одно нажатие «Подключиться» на каждом телефоне, поиск с прогрессом и таймаутом, найденное устройство на `primary`, автоподключение и восстановление без нажатий (OQ-14, INV-20, R37..R52). OQ-9 и A-1 отменены, PIN-церемонии и кадров `pair_request`/`pair_reply`/`pair_proof` больше нет; схема `:protocol` — major 2, десять типов.
- Decision: 2026-12-11 — раскладка экрана `companion` зафиксирована владельцем и проведена в PRD: одна раскладка вместо профилей, две ступени скорости, один жилец центральной сцены, полоса карты 30%, тайминги 3 с и 8 с, карточка плеера 8 с → полоска; добавлены `INV-18`, `INV-19` и `R30..R36`, переписаны `R8`, `R9`, `R11`, `R14..R18`, `R23` (PRD, `ux-system-companion-screen/`). Требования раскладки объявлены в этом контейнере, чтобы `covers` эпиков E02..E05 сходились с родителем.
- Assumption: `id` в `tickets.toml` — целое 1..6 и соответствует `E01..E06`; таблицы идут в порядке сборки, а не по возрастанию `id`, как предписывает схема store.
- Assumption: активная инициатива задана в `_bmad/custom/config.user.toml` (`core.active_initiative`), файл машинный и в git не попадает (`_bmad/custom/.gitignore`).
- Decision: 2026-12-11 — E04 и E05 делят один слот центральной сцены, а не два блока: уведомление вытесняет плеер целиком, и двух жильцов не бывает (R14, R23, INV-18); конфликт кода в одном файле экрана снимается порядком сборки E04 → E05, а на refine E05 добавит `after` на точную запись E04, если истории действительно сойдутся.
