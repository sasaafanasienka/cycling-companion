---
title: "Velocompanion — PRD инициативы"
template: prd
label: "Initiative PRD"
version: 1.5.0
status: final
created: 2026-12-09
updated: 2026-12-11
sources:
  - docs/product-concept.md
  - AGENTS.md
  - _bmad/config.toml
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/
  - _bmad-output/initiative-velocompanion/ux-brief-companion-screen.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/DESIGN.md
  - _bmad-output/initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md
---

# Velocompanion — PRD инициативы

## Table of Contents

- [Problem and users](#problem-and-users)
- [OKRs](#okrs)
- [Scope and non-goals](#scope-and-non-goals)
- [Invariants](#invariants)
- [Shared nouns and seams](#shared-nouns-and-seams)
- [Journeys](#journeys)
- [Initiatives](#initiatives)
- [Requirements](#requirements)
- [Capabilities Matrix](#capabilities-matrix)
- [Epic map](#epic-map)
- [Deferred decisions and risks](#deferred-decisions-and-risks)
- [Assumptions](#assumptions)

## Problem and users

Читают: Sofia (product owner) — режет эпики E01..E06 и цитирует OKR, INV, INIT и CAP; затем архитектор и разработчик первого эпика. Входы: [концепция продукта](../../docs/product-concept.md), [AGENTS.md](../../AGENTS.md), [config.toml](../../_bmad/config.toml). Проза здесь по-русски, идентификаторы и требования EARS — по-английски, чтобы их можно было цитировать без перевода.

**Проблема.** Велосипедисту нужен экран с показателями поездки на руле, и он не хочет вешать дорогой телефон на вибрации, пыль и дождь. Специализированный велокомпьютер стоит дорого и умеет меньше телефона. Старый телефон в роли самостоятельного велокомпьютера быстро разряжается, греется и требует отдельной настройки. Уведомления либо не видны в дороге, либо перекрывают данные всплывающим окном. Музыкой приходится управлять из кармана, что на ходу небезопасно.

**Что это.** Два Android-приложения в одной Gradle-сборке: `:primary` в кармане считает, слушает уведомления, держит медиасессии и раздаёт кадры по BLE; `:companion` на руле показывает крупные показатели, карту и отдельную зону уведомлений, а также работает пультом плеера. Единственная связь — BLE, общий контракт — модуль `:protocol`. Звук между телефонами не ходит никогда.

**Кто страдает сильнее всех.** Райдер — велосипедист за рулём: владелец запасного Android-телефона и основного Android-телефона, который ездит регулярно — коммьютер, турист, владелец датчиков. Он теряет не деньги на велокомпьютер, а саму поездку: остановку ради уведомления, взгляд в карман ради трека, лишний риск на мокрой дороге. Чем дороже основной телефон и чем хуже погода, тем больнее.

**Кому не служит.** Владельцам Garmin и Wahoo с готовым экраном; владельцам одного телефона; тем, кто хочет самостоятельный велокомпьютер без второго устройства; iOS в этой итерации. Продукт не заменяет велокомпьютер, а заменяет второй экран.

## OKRs

Проверяется до сборки: что должно быть доказано, когда инициатива выйдет. Телеметрии нет (INV-7), поэтому каждое число снимается локально: журналы сессии на обоих устройствах выгружает тестировщик и сводит их по `sessionId`, замеры батареи и задержек идут на стенде из двух устройств (решение A-8).

### Objective 1 — Поездка не прерывается

Сессия между двумя телефонами живёт всю поездку, и данные на руле не отстают от реальности.

| OKR | Measure | Baseline | Passable | Good | Excellent | How measured | Epics |
|---|---|---|---|---|---|---|---|
| OKR-1 | Доля поездок без ручного переподключения, % | нет продукта | 80% | 92% | 98% | журнал сессии: события reconnect на поездку | E01 |
| OKR-2 | p95 задержка от сэмпла позиции или датчика до отрисовки на `companion`, мс | нет продукта | 2000 | 1000 | 500 | журнал сессии: метки сэмпла и отрисовки на одном такте | E01, E02, E03 |

### Objective 2 — Экран на руле доживает до конца поездки

Старый телефон не умирает на середине и его видно на солнце.

| OKR | Measure | Baseline | Passable | Good | Excellent | How measured | Epics |
|---|---|---|---|---|---|---|---|
| OKR-3 | Время работы `companion` с включённым экраном на эталонном устройстве, ч | нет продукта | 4 | 6 | 8 | стенд: полный разряд от 100% в раскладке поездки с включённым тетерингом | E02, E03, E06 |
| OKR-4 | Время от запуска сессии до первого кадра на `companion`, с | нет продукта | 8 | 4 | 2 | 20 холодных стартов в журнале сессии | E01, E02 |

### Objective 3 — Пульт и уведомления не отвлекают

Райдер узнаёт о важном и управляет музыкой, не доставая основной телефон.

| OKR | Measure | Baseline | Passable | Good | Excellent | How measured | Epics |
|---|---|---|---|---|---|---|---|
| OKR-5 | p95 задержка от нажатия кнопки до применения команды на `primary`, мс | нет продукта | 500 | 300 | 150 | журнал сессии: метка нажатия и метка применения | E05 |
| OKR-6 | p95 задержка от появления уведомления на `primary` до показа в центральной сцене, с | нет продукта | 3 | 2 | 1 | журнал сессии: две метки времени | E04 |
| OKR-7 | Доля поездок пилота хотя бы с одной командой с руля | 0 | 30% | 50% | 70% | 4 недели пилота, 5–8 райдеров, журналы сессий (решение A-10) | E04, E05 |

**Контрметрики.**

| Keeps honest | Counter-metric | Floor |
|---|---|---|
| OKR-1 | Подключение, при котором значения заморожены: доля кадров старше 3 с, показанных как живые | 0 |
| OKR-2 | Частота кадров: ниже 1 Гц задержка растёт молча | не ниже 1 Гц в раскладке поездки |
| OKR-3 | Читаемость на солнце: экономия яркостью | все обязательные значения проходят INV-10 |
| OKR-4 | Быстрый старт не ценой пустого экрана: сколько времени экран живёт без данных и без заглушки | не выше 1 с |
| OKR-5 | Одно нажатие: доля команд, потребовавших повторного нажатия | не выше 5% |
| OKR-6 | Перекрытие: доля поездок, где уведомление закрыло карту или показатели | 0 (INV-4) |
| OKR-7 | Пульт не съедает экран: видимая часть полосы карты, размер скорости под карточкой и ширина карточки | карта ≥ 73%, скорость ≥ 60sp, карточка ≤ 344dp |

Пространственный порог заменяет прежнюю временную долю (противоречие C-5): порог проверяется по макету и по `uiautomator`-дампу на эталонном экране 360dp, а не секундомером. Карточка — 328dp при экране 360dp и не шире 344dp на широких экранах, то есть потолок решения «не шире 360dp» не достигается ни на одном экране. Временна́я доля центра отдельно наблюдается, но ничего не запрещает: сколько времени центр занят полноразмерной карточкой уведомления. Плеер в это наблюдение не входит — он живёт в центре, пока медиасессия на `primary` активна, и сворачивается в полоску через 8 с (решение 2026-12-11, опыт — [EXPERIENCE.md](../initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md)).

Удержание, NPS и число поездок на пользователя из §15 концепции здесь не стоят: без телеметрии их не измерить внутри приложения, и до публикации остаются отзывы в сторе и опрос пилота (решение A-12).

## Scope and non-goals

**Сейчас.**

- два приложения (`:primary`, `:companion`) и общий `:protocol` в одной Gradle-сборке с wrapper'ом;
- онбординг разрешений и явные состояния отказа вместо блокировки экрана;
- сопряжение один раз системным bond'ом Android, одно нажатие «Подключиться» на каждом телефоне и автоподключение, пока оба приложения открыты;
- экран поездки — одна раскладка: полоса скорости сверху, центральная сцена в середине, полоса карты ровно 30% высоты снизу; тёмная тема и высококонтрастный режим;
- настройки райдера: тональность карты (тёмная или светлая, независимо от системной темы), высокий контраст, яркость;
- метрики в центре, когда он свободен: время поездки, дистанция, средняя скорость; заряды обоих устройств и статус GPS и связи живут в статус-строке;
- скорость с двумя ступенями: 148sp без карточки и 60sp с карточкой;
- карта с текущим положением: позиция приходит с `primary`, тайлы `companion` тянет сам; без связи резервный приёмник работает в режиме `minimal-fallback`, который предлагает кнопка (решения OQ-1, OQ-10);
- интернет на `companion` через BLE-тетеринг, который райдер включает на `primary` в системных настройках; приложение детектирует сеть, предпочитает её и объясняет, что включить (решение OQ-2, ADR-012);
- центральная сцена: уведомление, звонок или карточка плеера — ровно один элемент по приоритету, без оверлеев поверх полос;
- медиапульт: play/pause, следующий и предыдущий трек, название и исполнитель, индикатор плеера, крупные кнопки; полная карточка сворачивается в полоску через 8 с и освобождает центральную сцену;
- честный поиск устройства: прогресс с секундами, таймаут и повтор, найденное устройство показывается на `primary` (решение OQ-14);
- все функции этой итерации бесплатны, платных ограничений внутри нет (решение OQ-4).

**Позже, и что это вводит.**

| Пункт | Условие входа |
|---|---|
| Датчики BLE/ANT+: пульс, каденс, мощность | виджеты датчиков встают в центральную сцену после расширения раскладки; премиум по решению OQ-4 |
| Запись трека, экспорт GPX и Strava | второй этап по решению OQ-5; после стабильной сессии и карты |
| Офлайн-карты | второй этап, премиум по решению OQ-4; опираются на тетеринг из MVP |
| Фильтры уведомлений сверх базовых | базовая сцена E04 в проде, есть запросы |
| Громкость и обложка в медиапульте | второй этап по решению OQ-7; карточка остаётся одна |
| Голосовые подсказки навигации | после офлайн-карт и маршрутов |
| Синхронизация настроек между устройствами | после стабильной раскладки и настроек |

**Никогда в этой инициативе.**

- аудиопоток или аудиофокус на `companion` (INV-3);
- сервер, облачный релей, WebSocket и Wi-Fi IPC между устройствами: канал только BLE (INV-1);
- телеметрия, аналитика, crash reporting (INV-7);
- уведомления диалогами и тостами: уведомление живёт только в центральной сцене и заходит на карту не больше 27% полосы, то есть 64dp на эталонном экране (INV-4, INV-19);
- `companion` как самостоятельный велокомпьютер без `primary`;
- регистрация, аккаунт и вход: базовое использование без учётной записи;
- iOS в первой версии (решение OQ-3);
- список медиасессий и выбор плеера на `companion`: пульт привязан к активному медиа-уведомлению (решение OQ-8, INV-17);
- работа карты без интернета: вместо неё явное состояние «нет карты» (INV-5);
- второй экран сопряжения и счётчик попыток рядом с системным bond'ом (решение OQ-14);
- полноценный плеер с библиотекой, поиском и плейлистами на руле.

**Объём не режем.** Сроков нет (решение OQ-11): E05 остаётся в первом релизе, тетеринг входит в него как предпосылка карты (решения OQ-2 и OQ-10), порядок сборки — в Epic map.

## Invariants

Бинарные правила: каждое либо выполняется, либо нет, и каждый эпик их наследует. Качество, которое можно улучшить, живёт в OKR; где нужен порог, инвариант ссылается на ключевой результат. `primary` и `companion` — имена приложений и устройств, в требованиях они выступают подлежащим.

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

INV-8 и INV-9 держат честность OKR-1: связь, которая «есть», но показывает замороженные цифры, не считается стабильной поездкой. INV-13..INV-15 фиксируют решение OQ-1: у поездки один источник правды, резервный приёмник остаётся резервом, а режим `minimal-fallback` не включается автоматически — его предлагает неблокирующая полоса с кнопкой, потому что это состояние райдера, а не сети (ADR-007). INV-16 и INV-17 закрывают две архитектурные ловушки: тайлы и выбор плеера не должны просочиться в `:protocol` и в UI. INV-4, INV-18 и INV-19 — это одно правило раскладки, разложенное на три проверяемых утверждения: уведомление живёт только в центральной сцене, в сцене никогда не два элемента, и сцена не съедает карту, точку положения и атрибуцию (решение 2026-12-11, [EXPERIENCE.md](../initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md)). INV-12 после решения 2026-12-14 опирается на системный bond Android, а не на вторую церемонию приложения; INV-20 запрещает вторую церемонию рядом с системной.

## Shared nouns and seams

| Noun | Что это | Состояния | Владелец записи |
|---|---|---|---|
| Ride session | одна поездка от старта до конца | idle → connecting → live → stale → ended | `primary` |
| Device link | BLE-соединение двух устройств | off → advertising → connected → subscribed → lost | `companion` как клиент, `primary` как сервер |
| Telemetry frame | пакет показателей из `:protocol` | produced → delivered → applied → expired | `primary` производит, `companion` читает |
| Ride metric | скорость, время, расстояние, средняя, максимум, заряд, статус | fresh → stale | `primary` считает, `companion` показывает |
| GPS source | откуда берётся позиция | from-primary → own-fallback (режим `minimal-fallback`, без связи) → unavailable | ride session, по решению OQ-1 |
| Ride layout | одна раскладка экрана: статус-строка, полоса скорости, центральная сцена, полоса карты 30% | настройки райдера: тональность карты, высокий контраст, яркость | `companion` |
| Notification zone = center stage | единый центральный слот между скоростью и картой: старое имя зоны уведомлений теперь указывает сюда | metrics / media / notification / call — ровно один жилец | `companion` |
| Notification event | уведомление приложения на `primary` | posted → updated → filtered → removed | `primary` |
| Notification filter | правило «показывать или нет» | all → calls-only → favourites | `primary`, на `companion` только чтение |
| Media session | активная медиасессия на `primary`, привязанная к активному медиа-уведомлению | active → inactive → gone | `primary` |
| Transport command | команда плееру | queued → sent → applied → rejected | `companion` отправляет, `primary` исполняет |
| Tethering | сетевой доступ `companion` через `primary` (BLE PAN) | off → negotiating → up → dropped | ОС обоих устройств, приложение только просит |
| Map tile | запрошенный `companion` фрагмент карты | requested → fetched → cached → failed | `companion`, источник — внешний тайл-сервер |
| Pairing record | связка двух устройств | unpaired → paired → revoked | оба устройства |

Сопряжение даёт зашифрованную связку (INV-12): кадры между устройствами не ходят в открытом виде, а содержимое уведомлений остаётся на двух телефонах (INV-6). Активная медиасессия — та, которой принадлежит активное медиа-уведомление на `primary`: отдельного «выбранного» плеера нет (решение OQ-8, INV-17). Тайлы карты — не кадр: они идут по сети `companion`, а не через `:protocol` (INV-16). Прежняя «зона уведомлений» — это центральная сцена: отдельного блока уведомлений на экране больше нет (решение 2026-12-11).

```mermaid
flowchart LR
  subgraph P[primary in the pocket]
    N[NotificationListenerService]
    M[MediaSessionManager]
    G[Location provider]
    S[Ride session and metrics]
    BS[BLE GATT server]
  end
  subgraph X[Protocol frame schema v2]
    F[telemetry / notification / media_command / media_metadata]
  end
  subgraph C[companion on the bars]
    BC[BLE GATT client]
    R[Ride screen layout]
    MP[Map band 30%]
    NZ[Center stage]
    MR[Media remote card]
  end
  N --> BS
  M --> BS
  G --> S
  S --> BS
  BS <--> F
  F <--> BC
  BS -.->|BLE tethering, network level| BC
  BC --> R
  BC --> MP
  BC --> NZ
  MR --> BC
```

**Швы.** Каждый шов — чужой контракт, который инициатива не переписывает.

| Seam | Что пересекает | Кто владеет другой стороной |
|---|---|---|
| `:protocol` | схема кадра, версия, типы сообщений | архитектор инициативы, потом E01 |
| Android `NotificationListenerService` | события posted, updated, removed; доступ даёт только пользователь | ОС и разрешение пользователя |
| Android `MediaSessionManager` и `MediaController` | список сессий, transport controls, метаданные | ОС и сторонние плееры |
| Android BLE GATT | соединение, MTU, подписки, разрыв | ОС и настройки энергосбережения вендора |
| Location providers | позиция и её точность | ОС, провайдер GPS |
| Android BLE-тетеринг (PAN) | сетевой доступ `companion`: поднятие, адрес шлюза, разрыв | ОС и настройки пользователя; приложение только просит |
| Тайл-сервер карты | тайлы, ключ доступа, лимиты | внешний сервис карт (выбор — за архитектором) |
| Стенд и журнал сессии | замеры для OKR | тестировщик, вручную |

## Journeys

Персоны иллюстративные: концепция описывает сегменты, а не людей, поэтому Аня — собирательный райдер-коммьютер (решение A-11).

**UJ-1 — Первый запуск и сопряжение.** Аня, коммьютер; старый телефон уже на руле, приложения друг друга не знают.
Получает: связку за одно нажатие на каждом телефоне и первый экран с данными.
Шаги: ставит `companion` и жмёт «Подключиться» — недостающие разрешения и выключенный Bluetooth закрываются системными окнами (E01) → на `primary` жмёт «Подключиться», видит прогресс поиска и найденное устройство с именем и адресом (E01) → тыкает по устройству, Android показывает свой шестизначный код, Аня подтверждает (E01) → на руле всё это время «ждём подтверждения на основном телефоне», затем связка поднялась (E01) → раскладка поездки с показателями (E02).
Если за 30 с ничего не нашлось: явный пустой результат и кнопка «Повторить», а не бесконечный лоадер (E01).

**UJ-2 — Ежедневная поездка.** Аня; 25 минут до работы, телефон в кармане.
Получает: поездку без остановок и без доставания основного телефона.
Шаги: открывает оба приложения — связка поднимается сама, без нажатий (E01) → интернет на руле поднимается тетерингом с `primary`, тайлы карта тянет сама (E06) → скорость, метрики и полоса карты 30% (E02, E03) → сообщение встаёт в центральную сцену на 3 с, полоса карты остаётся видна (E04) → поездка закончена, значения сбрасываются (E02).

**UJ-3 — Уведомление в дороге.** Аня едет, на `primary` приходит сообщение.
Получает: заметный сигнал, который не мешает ехать.
Шаги: `primary` слушает уведомления (E04) → фильтр уже применён на `primary` (E04) → центральная сцена показывает иконку, отправителя и текст (E04) → карточка уходит через 3 с, следующая встаёт на её место (E04).

**UJ-4 — Музыка с руля.** Аня в наушниках, плеер играет на `primary`.
Получает: паузу и переключение трека, не доставая телефон.
Шаги: плеер играет на `primary` (вне продукта) → `companion` показывает карточку сессии, которой принадлежит активное медиа-уведомление, с треком и исполнителем (E05, OQ-8) → нажатие на руле уходит командой и применяется (E05) → карточка сворачивается в полоску через 8 с и разворачивается касанием, пауза её не скрывает (E05) → звук остаётся на `primary` (INV-3).

**UJ-5 — Разрыв связи.** Аня выехала из зоны, BLE порвался.
Получает: экран, который не врёт и не блокируется.
Шаги: значения помечаются stale (E02, INV-8) → экран остаётся на месте без диалога (INV-9) → в режиме `minimal-fallback` позиция берётся с собственного приёмника `companion`, пока связи нет (INV-14) → `companion` переподключается сам (E01) → значения снова приходят с `primary`, резерв гаснет, метка stale снимается (INV-13, INV-15).

## Initiatives

Четыре направления, под которые режутся эпики. Требования ниже сгруппированы по ним же.

| INIT | Направление | Что даёт райдеру | CAP | Epics | OKR |
|---|---|---|---|---|---|
| INIT-01 | Ride session | Два телефона связаны, передают показатели сами и дают рулю интернет | CAP-1, CAP-2, CAP-7 | E01, E02, E06 | OKR-1, OKR-2, OKR-4 |
| INIT-02 | Ride display | Крупная скорость, единая раскладка, полоса карты 30%, читаемость на солнце | CAP-3, CAP-4 | E02, E03 | OKR-2, OKR-3 |
| INIT-03 | Notification zone | Уведомление видно в центральной сцене и не закрывает карту целиком | CAP-5 | E04 | OKR-6 |
| INIT-04 | Media remote | Музыкой управляют с руля, звук остаётся в наушниках | CAP-6 | E05 | OKR-5, OKR-7 |

## Requirements

Контракт уровня инициативы: каждый эпик уточняет своё в `prd-epic`, здесь — то, что обязано держаться на уровне продукта. Формулировки EARS, английский, чтобы Sofia цитировала их без перевода. Номера выданы один раз и не перенумеровываются: решения от 2026-12-09 добавили R25..R29, от 2026-12-11 — R30..R36, от 2026-12-14 — R37..R52 в свои группы.

### INIT-01 — Ride session

Эпики: E01, E02, E06. CAP: CAP-1, CAP-2, CAP-7.

- **R1 — Pair once:** WHEN the rider pairs the two devices, the primary shall store the pairing record for later reconnections.
- **R2 — Auto reconnect:** IF the BLE link drops during a ride, THEN the companion shall reconnect to the primary without user action.
- **R3 — Link state visible:** WHILE a ride session is active, the companion shall show the link state and the age of the last frame.
- **R4 — Frame rate:** WHILE a ride session is active, the primary shall send telemetry frames at 1 Hz or more.
- **R5 — Bounded frame:** The protocol shall cap each telemetry frame at 20 bytes.
- **R6 — Ride end, values:** WHEN the rider ends the ride, the companion shall clear all live values.
- **R7 — Ride end, stream:** WHEN the rider ends the ride, the primary shall stop the telemetry frame stream.
- **R25 — Tethering preferred:** WHEN the primary delivers Bluetooth tethering, the system shall prefer that network over any other transport for map tiles.
- **R26 — No hotspot from the app:** The system shall not start a Wi-Fi hotspot on the primary.
- **R27 — Map tiles from own network:** WHILE the map is shown, the companion shall fetch map tiles over its own network connection.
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

Модель сопряжения (R37..R52, решение OQ-14 от 2026-12-14): одна церемония — системный bond Android; на каждом телефоне она начинается одним нажатием «Подключиться»; нехватка разрешений и выключенный Bluetooth закрываются системными окнами, а не поиском по меню; поиск показывает прогресс и не оставляет мёртвых кнопок; найденное устройство видно на `primary`, руль ждёт подтверждения; после сопряжения связка поднимается и восстанавливается сама, пока оба приложения открыты.

Про R25: это предпочтение и объяснение, а не включение — тетеринг поднимает ОС по действию райдера, приложение только детектирует сеть `TRANSPORT_BLUETOOTH` и ведёт к системному экрану. Публичный Android SDK не даёт поднять PAN из приложения (ADR-012).

### INIT-02 — Ride display

Эпики: E02, E03. CAP: CAP-3, CAP-4.

- **R8 — Ride layout:** The companion shall offer one ride layout with rider settings: map tone, high contrast, and brightness.
- **R9 — Ride values:** WHILE the ride layout is shown, the companion shall show the current speed, the elapsed time, the distance, and the clock.
- **R10 — Theme:** The companion shall offer a dark theme and a high-contrast mode for daylight.
- **R11 — Position on map:** WHILE the ride layout is shown, the companion shall render the current position on the map band.
- **R12 — Position from primary:** WHILE the BLE link is up, the companion shall take its position from the primary.
- **R13 — Device status:** The companion shall show both battery levels and the link and GPS status.
- **R30 — Speed floor:** WHILE a card occupies the center stage, the companion shall keep the speed at 60sp or larger.
- **R31 — Map tone:** The companion shall apply the rider's map tone setting independently of the system theme.
- **R33 — Map band height:** The companion shall keep the map band at 30% of the content height at every state.

### INIT-03 — Notification zone

Эпики: E04. CAP: CAP-5.

- **R14 — Zone placement:** The companion shall render notifications in the single center stage, overlapping the map band by at most 27% of its height.
- **R15 — Zone content:** WHEN the companion shows a notification, the companion shall show the app icon, the sender, and the text.
- **R16 — Notification timing:** WHEN the companion shows a notification, the companion shall hide it after 3 s.
- **R17 — Filters:** The companion shall display three notification filters set on the primary: all apps, calls only, and favourite contacts.
- **R18 — Missed calls:** WHEN a call is missed, the companion shall show it in the center stage for 8 s.
- **R19 — Dismiss scope:** WHEN the rider dismisses a notification on the companion, the primary shall keep the notification.
- **R32 — Missed-call chip:** WHILE a missed call stays unacknowledged, the companion shall show a chip in the status rail.

### INIT-04 — Media remote

Эпики: E05. CAP: CAP-6.

- **R20 — Transport controls:** WHEN the rider taps play, pause, next, or previous on the companion, the primary shall apply the command.
- **R21 — Metadata:** WHILE a media session is active on the primary, the companion shall show the title, the artist, and the player name.
- **R22 — Missing metadata:** IF the media session reports no metadata, THEN the companion shall show the transport controls with an unknown-track label.
- **R23 — Card placement:** The companion shall show the media card in the same center stage, overlapping the map band by at most 27% of its height.
- **R24 — No audio on companion:** The companion shall not hold an audio stream or request audio focus.
- **R28 — Notification-bound session:** The companion shall control the session that owns the active media notification on the primary.
- **R29 — No active player:** IF no media session is active, THEN the companion shall show a no-active-player state.
- **R34 — Media card visible:** WHILE the media session is active and nothing higher occupies center stage, the companion shall keep the media surface visible as card or strip.
- **R35 — Media card collapse:** WHEN the full media card stays for 8 s, the companion shall collapse it to a strip.
- **R36 — Media card expand:** WHEN the rider taps the media strip, the companion shall expand the full media card.

## Capabilities Matrix

| ID | Capability | Owning Epics | OKRs Moved |
|---|---|---|---|
| CAP-1 | Device session: системное сопряжение, одно нажатие «Подключиться», поиск, подключение и переподключение | E01 | OKR-1, OKR-4 |
| CAP-2 | Ride metrics and telemetry: показатели и их доставка кадрами | E01, E02 | OKR-2, OKR-4 |
| CAP-3 | Map and position: полоса карты 30%, позиция с `primary`, резервный приёмник в режиме `minimal-fallback` | E03 | OKR-2, OKR-3 |
| CAP-4 | Screen layout and legibility: одна раскладка, настройки райдера, тёмная тема, контраст | E02 | OKR-3 |
| CAP-5 | Notification stage: приём, показ и тайминги уведомлений | E04 | OKR-6 |
| CAP-6 | Media remote: команды, метаданные, карточка плеера | E05 | OKR-5, OKR-7 |
| CAP-7 | Companion internet: BLE-тетеринг с `primary` на сетевом уровне | E06 | OKR-3 |

## Epic map

Шесть вертикальных срезов: каждый видно работающим сам по себе, опора только на E01. Архитектура и ADR — в [arch-velocompanion](../arch-velocompanion/arch-velocompanion.md).

### E01: Link and session

**CAP:** CAP-1, открывает CAP-2. **Для кого:** для райдера, который ставит оба приложения и хочет увидеть на руле живые данные первого устройства.
**Проверяемый итог:** после установки на оба телефона райдер жмёт «Подключиться» на каждом, видит на `primary` прогресс поиска и найденное устройство с именем и адресом, подтверждает системный код Android — и связка поднимается; при следующем запуске оба приложения сходятся сами, без нажатий, а после разрыва связь восстанавливается сама. После системного сопряжения, выполненного вручную в настройках Android, приложения обязаны найти друг друга.
**OKR:** OKR-1, OKR-4. **Зависит от:** ничего — это первый эпик, он же кладёт wrapper, модули `:primary`, `:companion`, `:protocol` и схему кадров v2.
**Arch:** ADR-001, ADR-002, ADR-004, ADR-005, ADR-006, ADR-010, ADR-011.

**Saved for this epic:**
- схема `:protocol` v2.0 (major 2, `0x20`) — каталог из десяти типов по ADR-004 и ADR-005: telemetry (0x01), position (0x02), ack (0x03), hello (0x04), time_sync (0x05), notification (0x10), icon (0x11), media_metadata (0x12), media_command (0x20), ride_control (0x21); телеметрия и позиция — ровно 20 байт (решения A-4, ADR-004); кадров сопряжения в реестре нет — они удалены вместе с PIN-церемонией (OQ-14, ADR-005), номера `0x30..0x32` заняты историей и не переиспользуются;
- почему типов десять, а не пять: R11 и R12 требуют отдельного кадра позиции, R1 и INV-2 — hello и согласование версии, R3 и OKR-2 — time_sync, R15 — иконку уведомления;
- конец поездки доступен райдеру из уведомления foreground-сервиса `primary` — действие «Закончить поездку» отправляет `ride_control` с командой конца и останавливает поток, поэтому R7 проверяется внутри E01 без экранной кнопки E02 (решение владельца 2026-12-10);
- журнал сессии пишется на обоих устройствах в одном формате и сводится по `sessionId`; OKR-4 меряется по метке «первый кадр получен» из журнала `companion` (решение владельца 2026-12-10);
- сопряжение — единственная церемония системного bond'а Android: своего кода, окна и счётчика попыток приложение не показывает, а зашифрованный канал по INV-12 даёт системный bond (R37, R38, INV-20, решение OQ-14);
- одно нажатие «Подключиться» на каждом телефоне: недостающие разрешения и выключенный Bluetooth закрываются системными окнами, а постоянный отказ ведёт в настройки приложения (R44..R46);
- поиск: прогресс с секундами и без второй кнопки, таймаут 30 с и «Повторить» после пустого результата (R47..R50);
- результат поиска — на `primary` (имя и адрес), тап по устройству открывает системное сопряжение; на руле всё это время «ждём подтверждения на основном телефоне» (R41..R43);
- после сопряжения связка поднимается сама, пока оба приложения открыты, и восстанавливается после разрыва без нажатий (R51, R52);
- foreground service на обоих устройствах; исключение из оптимизации батареи — переход в системный экран `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, без объявления restricted-разрешения `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (решение OQ-12, ADR-010);
- онбординг доступа идёт от кнопки «Подключиться»: BLE scan и advertise, `POST_NOTIFICATIONS` на `primary` — обычные runtime-разрешения; доступ к уведомлениям — special access через `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` с перепроверкой списка включённых слушателей при возврате, потому что `requestPermissions` для него не существует (ADR-011, пометка в `AGENTS.md`); при отказе и для special access показываем явное «нет доступа к уведомлениям», а не диалог (INV-5);
- одна пара устройств и один велосипед на сессию (решение A-2).

### E02: Ride screen

**CAP:** CAP-2, CAP-4. **Для кого:** для райдера, который смотрит на руль, а не на телефон в кармане.
**Проверяемый итог:** на эталонном устройстве раскладка поездки показывает скорость, метрики и полосу карты ровно 30%; центральная сцена держит ровно один элемент по приоритету звонок → уведомление → плеер → метрики, скорость переключается между 148sp и 60sp, значения помечаются stale через 3 с без кадров, а настройки райдера переживают перезапуск.
**OKR:** OKR-2, OKR-3, OKR-4. **Зависит от:** E01.
**Arch:** ADR-007, ADR-010.

**Saved for this epic:**
- одна раскладка `ride`: статус-строка, полоса скорости с двумя ступенями, центральная сцена, полоса карты 30% с растворением верхних 48dp; вёрстка — [DESIGN.md](../initiative-velocompanion/ux-system-companion-screen/DESIGN.md), поведение — [EXPERIENCE.md](../initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md);
- ступени скорости: 148sp, когда центральная сцена свободна или в ней только полоска плеера, и 60sp, когда в сцене полная карточка (C-9, R30);
- настройки райдера: тональность карты (тёмная или светлая, независимо от темы интерфейса), высокий контраст, яркость;
- «Минимальный» — не профиль, а режим деградации `minimal-fallback`: включается кнопкой в полосе «связи нет», автопереключения нет (INV-14, ADR-007);
- тёмная тема всегда; high-contrast снимает прозрачности и утолщает линии, контраст значений держится по INV-10;
- крупные значения, читаемые в перчатках и на солнце; портретная ориентация (решение A-9);
- статус-строка: связь и возраст кадра, заряды обоих устройств, GPS, часы;
- история поездок не хранится (решение A-3).

### E03: Map and position

**CAP:** CAP-3. **Для кого:** для туриста и коммьютера, которым важно, где они, а не только как быстро.
**Проверяемый итог:** позиция на карте двигается вместе с поездкой; карточка центральной сцены налезает на полосу карты не больше 27% её высоты, точка положения и атрибуция видны всегда; при потере связи появляется неблокирующая полоса с кнопкой «Минимальный + свой GPS», режим сам не включается, а без интернета карта показывает явное «нет карты».
**OKR:** OKR-2, OKR-3. **Зависит от:** E02 (место под карту) и E06 (интернет на руле); позиция приходит с `primary` (решение OQ-1).
**Arch:** ADR-013, ADR-007.

**Saved for this epic:**
- полоса карты — ровно 30% высоты контента, без перетаскивания границы и без «туристического» расширения (R33);
- линия текущей поездки из точек сессии, без записи в память;
- позиция только с `primary` (INV-13, INV-15); резервный приёмник `companion` живёт в режиме `minimal-fallback` и только пока связи нет (INV-14);
- режим `minimal-fallback` не включается автоматически: полоса «связи нет · N с» предлагает одну кнопку «Минимальный + свой GPS», решение остаётся за райдером (ADR-007);
- тайлы `companion` тянет сам через тетеринг (R27, INV-16); без интернета — состояние «нет карты» по INV-5 и решению A-7.

### E04: Notification zone

**CAP:** CAP-5. **Для кого:** для райдера, который не должен останавливаться из-за сообщения и не должен терять карту из-за него.
**Проверяемый итог:** сообщение, пришедшее на `primary`, появляется в центральной сцене за время по OKR-6, налезает на полосу карты не больше 27% её высоты, держится 3 с, а пропущенный звонок — 8 с с чипом «!» в статус-строке; следующая карточка встаёт на место предыдущей, двух элементов в центре не бывает.
**OKR:** OKR-6, OKR-7. **Зависит от:** E01 (онбординг доступа к уведомлениям) и E02 (раскладка, в которой живёт сцена).
**Arch:** ADR-009.

**Saved for this epic:**
- одна карточка за раз, 3 с от полной непрозрачности; пропущенный звонок — 8 с и чип «!» в статус-строке до касания (R16, R18, R32);
- очередь до 5 ожидающих, при переполнении отбрасывается самое старое ожидающее, на карточке чип «+N ещё»; свёрнутой строки в первой версии нет (ADR-009);
- налезание на полосу карты — не больше 27% её высоты, то есть 64dp на эталонном экране 780dp (R14, INV-19);
- свёрнутой строки в первой версии нет; повторное появление при обновлении того же уведомления сохраняется (C-7);
- фильтр настраивается только на `primary`; на `companion` он только отображается, кадра настроек в `:protocol` нет и не будет (R17, C-6);
- звонок идёт вне очереди и прерывает текущую карточку;
- сворачивание на `companion` не снимает уведомление на `primary` (решение A-5).

### E05: Media remote

**CAP:** CAP-6. **Для кого:** для райдера в наушниках, которому нужны пауза и переключение трека без остановки.
**Проверяемый итог:** play, pause, следующий и предыдущий трек применяются к сессии активного медиа-уведомления на `primary` за время по OKR-5; медиа-поверхность видна, пока сессия активна и центр не занят элементом выше по приоритету, пауза её не скрывает, а уходит она только когда сессия уничтожена или снято медиа-уведомление; полная карточка живёт 8 с, только она держит ступень B, после чего сворачивается в полоску, которая центр не занимает и разворачивается касанием; на `companion` нет ни аудиопотока, ни аудиофокуса.
**OKR:** OKR-5, OKR-7. **Зависит от:** E01 (канал команд) и E02 (место под карточку). Входит в первый релиз: сроков нет, ничего не режем (решение OQ-11).
**Arch:** ADR-008.

**Saved for this epic:**
- только play, pause, следующий и предыдущий; громкость и обложка — второй этап (решение OQ-7);
- карточка принадлежит сессии активного медиа-уведомления; списка сессий и выбора плеера нет (решение OQ-8, INV-17, R28);
- пауза не скрывает карточку (C-4): уход только при уничтожении сессии или снятии медиа-уведомления (ADR-008);
- полная карточка держит ступень B 8 с, потом сворачивается в полоску; полоска — это видимость плеера, но центральную сцену она не занимает, поэтому скорость возвращается на ступень A 148sp (C-9, решение владельца 2026-12-11);
- уведомление или звонок прячут плеер целиком, без полоски; после очереди плеер возвращается с актуальным треком;
- нет сессии вовсе — «нет активного плеера» показывается по кнопке плеера на 3 с (R29);
- крупные кнопки под перчатки и тактильная отдача;
- понятная надпись при отсутствии метаданных (R22).

### E06: Companion internet

**CAP:** CAP-7. **Для кого:** для райдера, которому на руле нужны карта и данные, а не второй SIM-модуль.
**Проверяемый итог:** при поднятом тетеринге `companion` открывает карту и отдаёт тайлы, после потери сети показывает явное «нет карты» по INV-5, а приложение ни разу не поднимает Wi-Fi-точку доступа (R26).
**OKR:** OKR-3 (замер батареи идёт с включённым тетерингом). **Зависит от:** E01 (связка, разрешения и канал); E03 ждёт E06.
**Arch:** ADR-012, ADR-013.

**Saved for this epic:**
- BLE-тетеринг — основной путь (решение OQ-2); Wi-Fi-точка доступа — ручной резерв, пользователь настраивает её вне приложения, и приложение её не поднимает (R26); по Wi-Fi приложение не пересылает кадры между устройствами, это не IPC (INV-1); тетерингом приложение не управляет — только детектирует сеть и ведёт к системному экрану (ADR-012);
- сеть приходит на сетевом уровне, а не кадрами: тайлов и сетевых запросов в `:protocol` нет и не будет (INV-16, решение OQ-10);
- нет интернета — состояние «нет карты» по INV-5, без пустого экрана и без вечной загрузки;
- замер OKR-3 проводится с тетерингом, чтобы цена сети не спряталась в отчёте.

**Порядок.** Первым берём E01: без него нет остальных эпиков, и он первым проверяет главный риск — BLE на старых Android и агрессивное энергосбережение. Дальше E02, затем E04 и E05, затем E06, последним E03: карте нужны и экран, и сеть. Сроков нет и эпики не режем (решение OQ-11) — это порядок сборки, а не рычаг по срокам. Меньше всего я уверен в E03 (карта поверх тетеринга) и в E05 (совместимость сторонних плееров) — эти два эпика стоит перечитать до нарезки историй.

## Deferred decisions and risks

**Принятые решения.** Все вопросы §16 концепции закрыты владельцем продукта 2026-12-09; ниже — что решено и на что это влияет. Отменённые решения не удалены, а собраны в таблице «Отменённые решения» ниже.

| ID | Решение | Влияет на |
|---|---|---|
| OQ-1 | `primary` — единственный источник правды по поездке: скорость, дистанция, время сессии. Локальный GPS `companion` — опциональный резерв: только режим деградации `minimal-fallback` и только пока связи нет. Источники не смешиваются никогда. Режим не переключается сам: переход предлагается неблокирующей полосой с кнопкой (ADR-007). | INV-13, INV-14, INV-15, R12, E02, E03 |
| OQ-2 | BLE-тетеринг — приоритетный способ интернета на `companion`. Wi-Fi-точка доступа — ручной резерв, пользователь настраивает её вне приложения; приложение её не поднимает. | R25, R26, CAP-7, E06, OKR-3 |
| OQ-3 | Только Android в первой версии; iOS вне выреза. | Scope, «Никогда» |
| OQ-4 | Бесплатно с премиумом: связка, экран, уведомления и медиапульт бесплатны; платными будут будущие расширения — офлайн-карты, датчики, запись трека. Аккаунтов и сервера нет (INV-6). | Scope, риски |
| OQ-5 | GPX и Strava — второй этап, не MVP. | Scope «Позже» |
| OQ-6 | `companion` minSdk 26, `primary` minSdk 29; для API новее — guarded path; более широкого обещания совместимости не даём. | INV-11 |
| OQ-7 | Громкость — второй этап; MVP-пульт остаётся play/pause плюс следующий и предыдущий трек. | R20, E05 |
| OQ-8 | Выбора плеера нет вообще, как на умных часах: `companion` дублирует транспортные кнопки той сессии, которой принадлежит активное медиа-уведомление на `primary` (`NotificationListenerService` и `MediaSessionManager`). Одна карточка, никакого списка сессий и UI выбора; нет сессии — состояние «нет активного плеера» (R29). Это принятое ограничение, а не отложенный вопрос. | INV-17, R28, R29, E05 |
| OQ-10 | Тайлы карта тянет сама через свой интернет; интернет приходит с `primary` на сетевом уровне (OQ-2), а не кадрами в `:protocol`. Тайлов в `:protocol` нет и не будет. Следствие: тетеринг входит в MVP, иначе карта в E03 не работает. | INV-16, R27, CAP-7, E06, E03, A-7 |
| OQ-11 | Сроков нет; ничего не режем и не сдвигаем, E05 остаётся в первом релизе. Порядок E01 → E02 → E04 → E05 → E06 → E03 — это порядок сборки, а не рычаг по срокам. | A-6, Epic map |
| OQ-12 | Исключение из оптимизации батареи: приложение не объявляет restricted-разрешение `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, а ведёт райдера в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (решение владельца продукта 2026-12-09, архитектурное противоречие C-1, ADR-010). | E01, ADR-010 |
| OQ-13 | Layout of the companion screen locked to speed / center stage / 30% map; one item at a time; media card collapses to a strip after 8 s and the strip does not occupy center stage, so the speed returns to 148sp; missed call 8 s + chip; notification filter set on primary only (решения владельца продукта 2026-12-11, [UX-контракт](../initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md), противоречия C-9 и C-10). | INV-4, INV-18, INV-19, R8, R14, R16, R17, R23, R30..R36, OKR-7 |
| OQ-14 | Сопряжение — только системное: одна церемония — Android bond с его кодом, своего PIN, окна и счётчика попыток приложение не имеет. На каждом телефоне одно нажатие «Подключиться»; недостающие разрешения и выключенный Bluetooth закрываются системными окнами, постоянный отказ ведёт в настройки приложения. Поиск показывает прогресс и секунды, мёртвой кнопки нет, таймаут 30 с и повтор. Найденное устройство с именем и адресом видно на `primary`, руль ждёт подтверждения. После сопряжения связка поднимается и восстанавливается сама, пока оба приложения открыты (решение владельца продукта 2026-12-14, по итогам пробы на двух реальных телефонах). | INV-12, INV-20, R1, R2, R37..R52, E01, Journeys |
| OQ-15 | **Канал доставки — только GitHub Releases, читаемые Obtainium.** «Выпустить релиз» значит: вся работа слита в `main`, версия и `versionCode` подняты, поставлен тег `vX.Y.Z`, к релизу приложены оба APK, и релиз помечен latest. Никаких APK «руками», никаких инструкций «соберите сами»: райдер обновляется через Obtainium, другие каналы не поддерживаются. Один запуск `scripts/release.ps1 X.Y.Z` делает все четыре шага и отказывается работать на грязном дереве, не из `main` и при уже существующем теге (решение владельца продукта 2026-12-14). | Все эпики, E01, README, `scripts/release.ps1` |

### Отменённые решения

| ID | Что отменено | Дата | Причина и что вместо |
|---|---|---|---|
| OQ-9 | PIN-код из шести цифр в онбординге приложения; QR не делаем | 2026-12-14 | Дублирует системный код Android и не влиял на подключение: системное сопряжение на железе проходило, а приложения друг друга не видели. Вместо него — системный bond и одно нажатие (OQ-14, R37..R52) |
| A-1 | Сопряжение по шестизначному PIN в MVP, QR позже | 2026-12-14 | Та же причина: церемония приложения отменена, канал шифрует системный bond (INV-12, OQ-14). Строка в Assumptions остаётся с пометкой «отменено» |
| Церемония PIN в ADR-006 | Свой код, окно сопряжения на 5 минут, три отказа, кадры `pair_request`/`pair_reply`/`pair_proof` | 2026-12-14 | Решено 2026-12-14: кадры удалены, схема major 2 (`0x20`), десять типов; номера `0x30..0x32` не переиспользуются (ADR-006, ADR-005) |

**Риски инициативы.**

| Риск | Что затронет | Что делаем |
|---|---|---|
| Тетеринг не поднимается на старых вендорах или молча рвётся | E06, E03, OKR-3 | E06 показывает явное «нет карты» и ведёт к системному экрану тетеринга; проверка PAN на эталонном старом устройстве (ADR-012) |
| Тетеринг тянет батарею `companion` | OKR-3 | замер OKR-3 идёт с тетерингом; режим `minimal-fallback` как резерв |
| BLE рвётся и не поднимается сам на старых Android | OKR-1, вся инициатива | автопереподключение и INV-8/INV-9 в E01; чек-лист настроек энергосбережения |
| Системный диалог сопряжения не показывает устройство или повисает | E01, первый запуск | таймаут поиска 30 с и «Повторить» (R49, R50); путь «Подключиться» на обоих телефонах; проверка на двух реальных телефонах как приёмка E01, вопросы фильтров сканирования — к архитектору |
| Системное сопряжение выполнено, а приложения друг друга не видят | E01, вся инициатива | это уже наблюдалось на железе 2026-12-14; приёмка E01 требует сценарий «bond сделан вручную в настройках Android, приложения сошлись сами»; причина разбирается у архитектора, PRD фиксирует требование, а не протокол |
| `companion` не доживает поездку | OKR-3 | замеры на стенде в E02 и E03, частота кадров и яркость как рычаги |
| Райдер не замечает сворачивания: полоска читается как «плеер пропал», а не как свёрнутое состояние | OKR-7, E05 | проверка на пилоте: читается ли полоска, очевидно ли, что касание разворачивает; микрокопия и вес полоски правятся в E05, ступень A и освобождение центра — уже решение владельца, не вопрос прототипа |
| Фильтр уведомлений меняется только на `primary`, а руль под рукой | R17, E04 | в шторке настроек состояние только для чтения с подсказкой «меняется на основном телефоне»; проверка на пилоте |
| Нет доступа к уведомлениям или он отозван | CAP-5 | онбординг и явное состояние по INV-5, деградация без блокировки |
| Сторонние плееры ведут себя нестандартно | CAP-6 | R22 как запасной путь, тесты на трёх популярных плеерах в E05 |
| Приватность уведомлений | доверие к продукту | INV-6 и INV-7, всё остаётся на двух устройствах |
| Премиум без аккаунта и сервера держится на Play Billing и восстановлении покупки на устройстве | OQ-4, будущий второй этап | по решению OQ-4; проверить восстановление покупки до публикации |

## Assumptions

Двенадцать допущений, которые я домыслил при нарезке. Владелец продукта принял все 2026-12-09, поэтому дальше это решения, а не догадки: эпики ссылаются на них по ID, а тело документа — фразой «решение A-N».

| ID | Решение | Где влияет | Статус |
|---|---|---|---|
| A-1 | Сопряжение по шестизначному PIN в MVP, QR позже | E01, OQ-9 | отменено 2026-12-14: PIN дублировал системный код и не влиял на подключение; работает системный bond (OQ-14) |
| A-2 | Одна пара устройств и один велосипед на сессию | CAP-1, E01 | принято 2026-12-09 |
| A-3 | `companion` не хранит историю поездок в MVP | E02 | принято 2026-12-09 |
| A-4 | Кадр телеметрии не больше 20 байт под MTU по умолчанию | R5, `:protocol`, E01 | принято 2026-12-09 |
| A-5 | Сворачивание уведомления на `companion` не снимает его на `primary` | R19, E04 | принято 2026-12-09 |
| A-6 | E05 остаётся в первом релизе; кандидатов на сдвиг по срокам нет | Epic map, OQ-11 | принято 2026-12-09 |
| A-7 | Карта работает при доступном интернете на `companion`; без него E03 показывает явное «нет карты» по INV-5 | E03, OQ-10 | принято 2026-12-09 |
| A-8 | Стенд для замеров — старый Android 8–10 плюс современный `primary` | все OKR | принято 2026-12-09 |
| A-9 | Экран `companion` портретный, телефонного размера | E02 | принято 2026-12-09 |
| A-10 | Пилот для OKR-7 — 5–8 райдеров на 4 недели | OKR-7 | принято 2026-12-09 |
| A-11 | Аня в Journeys — собирательный райдер, а не исследованная персона | Journeys | принято 2026-12-09 |
| A-12 | Удержание, NPS и счётчики поездок вне OKR: без телеметрии их видно только из стора и опроса | OKRs | принято 2026-12-09 |
