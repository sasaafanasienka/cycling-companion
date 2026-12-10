---
title: "E01 — Link and session"
template: prd-epic
label: "Epic PRD"
version: 1.1.0
status: final
created: 2026-12-09
updated: 2026-12-10
sources:
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/
  - AGENTS.md
---

# E01 — Link and session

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

Эпик `epic-e01-link-and-session` в [инициативе Velocompanion](../../../initiative-velocompanion.md), вход — [PRD инициативы](../../../../prd-velocompanion/prd-velocompanion.md) и [архитектурный хребет](../../../../arch-velocompanion/arch-velocompanion.md). Задача эпика одной фразой: райдер один раз сопрягает два телефона, дальше `companion` поднимает связку сам и получает кадры не реже 1 Гц.

**Владение.** `E01`, `CAP-1` (device session), открывает `CAP-2` (ride metrics и телеметрия), направление `INIT-01`.

**Целевые полосы.** Связка без ручного переподключения (`OKR-1` → минимум Passable 80%, цель Good 92%); время от старта сессии до первого кадра (`OKR-4` → Passable 8 с, обязательный минимум Good 4 с). Обе полосы снимаются журналом сессии, телеметрии нет (`INV-7`, `A-8`).

**Решения 2026-12-10.** Владелец продукта закрыл шесть вопросов контракта: доказательство пары переехало в кадр `pair_proof`, журнал появился на обоих устройствах, реестр вырос до тринадцати типов, выборка замера зафиксирована как 20 поездок и 20 холодных стартов, конец поездки доступен из уведомления `primary`, а версии AndroidX пинит первая история.

**Связывающие инварианты**, цитируются по имени и номеру, полный текст — в PRD: связь только по BLE (`INV-1`), версия в каждом кадре (`INV-2`), отказ в доступе показан явно и экран поездки остаётся достижимым (`INV-5`), данные не покидают два устройства (`INV-6`), нет телеметрии и crash reporting (`INV-7`), порог API (`INV-11`), шифрование линка до первого кадра (`INV-12`), метрики принадлежат `primary` (`INV-13`).

**Что решает архитектура.** `AD-1` три модуля по [ADR-001](../../../../arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md), `AD-2` закреплённый тулчейн за wrapper'ом по [ADR-002](../../../../arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md), `AD-3` чистота контракта по [ADR-003](../../../../arch-velocompanion/adr/ADR-003-protocol-purity-contract.md), `AD-4` формат кадра и 20 байт по [ADR-004](../../../../arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md), `AD-5` версии и неизвестные кадры по [ADR-005](../../../../arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md), `AD-6` шифрование и PIN по [ADR-006](../../../../arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md), `AD-10` энергоконверт по [ADR-010](../../../../arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md), `AD-11` фасад API-пола по [ADR-011](../../../../arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md), `AD-14` DI, состояния и loopback по [ADR-014](../../../../arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md).

### Что входит и что не входит

Входит: оболочка сборки (wrapper, каталог версий, три модуля, `build-logic`), каталог кадров v1 и его кодек с golden-векторами, фрагментация bulk-кадров и приоритеты очереди, сопряжение по PIN с шифрованным линком и подтверждением пары кадром `pair_proof`, автоподключение и переподключение, состояние связи и возраст кадра, поток `telemetry` и `position` на 1 Гц, действие «Закончить поездку» в уведомлении `primary`, онбординг доступа и явные состояния отказа, энергоконверт двух foreground-сервисов, журнал сессии на обоих устройствах как единственный источник чисел для `OKR-1` и `OKR-4`.

Границы с соседними эпиками — по `Epic map` PRD и `Boundaries` тонкого эпика:

| Не здесь | Где | Почему граница именно такая |
|---|---|---|
| Вёрстка показателей, пять профилей, тёмная тема, контраст, метка stale на значениях | `E02` | Эпик отвечает за доставку кадра, а не за его показ; `INV-8` и `INV-10` — гейты `E02` (G4, G5) |
| Карта, позиция на карте, резервный приёмник `companion`, «нет карты» | `E03` | `position` здесь только передаётся; рендер, кэш тайлов и `INV-14`/`INV-15` — `E03` (G9) |
| Поток уведомлений, фильтры, зона, свёртывание, пропущенные звонки | `E04` | `E01` кладёт только special access в онбординге и типы `notification`/`icon` в реестре; конвейер и зона — `E04` (G6, ADR-009) |
| Карточка плеера, команды `media_command`, `ack` на нажатие, «нет активного плеера» | `E05` | `E01` кладёт тип кадра, канал и доказательство, что команда доходит; селектор сессии — `E05` (G7, ADR-008) |
| Тетеринг, сеть на `companion`, карточка настройки сети | `E06` | `INV-1` запрещает IPC по Wi-Fi; сеть приходит на сетевом уровне (ADR-012) |
| Запись истории поездок, облако, аккаунт, GPX | второй этап (`OQ-5`) | `INV-6`, `A-3` |

## Invariants

Пять правил, которые эпик объявляет сам; родительские `INV-1`..`INV-17` наследуются и здесь не переписываются.

- **E01-INV-1 — Wrapper only:** The build shall run only through `gradlew.bat` and never through a bare `gradle`.
- **E01-INV-2 — Contract purity:** `:protocol` shall not import `android.*`, `androidx.*`, loggers, I/O, clocks or randomness sources.
- **E01-INV-3 — No per-frame AEAD:** `:protocol` shall expose no per-frame cipher and no application-level frame encryption.
- **E01-INV-4 — No restricted battery permission:** The build shall not declare the restricted permission `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or its request action.
- **E01-INV-5 — Journal outside the contract:** `:protocol` shall contain no journal format, writer or file access.

## Journeys and flows

Четыре пути райдера. Протагонист — Аня, собирательный райдер-коммьютер (`A-11`); её основной телефон — `primary`, старый телефон на руле — `companion`.

**E01-UJ-1 — Первый запуск и сопряжение.** Аня поставила оба приложения; связи нет, разрешений нет.
Получает: онбординг, который доводит до рабочей пары и первого кадра, а не до пустого экрана.

1. `companion` на руле проходит онбординг доступа: BLE-разрешения (E01-REQ-70), затем объяснение двух шагов сопряжения (E01-REQ-80); `primary` спрашивает `POST_NOTIFICATIONS` на 33+ (E01-REQ-71) и special access (E01-REQ-72, E01-REQ-73).
2. `primary` по действию райдера показывает шестизначный PIN и открывает окно сопряжения на 5 минут (E01-REQ-43, E01-REQ-44).
3. ОС показывает системный диалог спаривания; `companion` вводит PIN, обменивается `pair_request`/`pair_reply`, и оба устройства выводят и сохраняют `pairingKey` (E01-REQ-41, E01-REQ-45, E01-REQ-46).
4. `hello` объявляет роли и версии, `pair_proof` подтверждает пару, и только после этого открывается поток (E01-REQ-57, E01-REQ-99, E01-REQ-100).
5. Появляется статус связи и первый `telemetry` с зарядом `primary` (E01-REQ-55, E01-REQ-63); журнал `primary` пишет `session_start`, журнал `companion` — `first_frame` (E01-REQ-94, E01-REQ-104).
6. Значимый момент: на руле виден заряд `primary` и «связь есть», хотя райдер всё ещё стоит у стены. Решение: онбординг заканчивается, экран поездки достижим в один back press (E01-REQ-76).

**E01-UJ-2 — Ежедневная поездка.** Аня заводит `primary` в карман, `companion` уже на руле; оба приложения запущены заново.
Получает: связку без действий и живые кадры, пока едет.

1. `companion` поднимает связь сам, без кнопок и без скан-цикла (E01-REQ-52, E01-REQ-54).
2. Обмен `hello` объявляет версии и роли, `pair_proof` подтверждает пару без участия райдера (E01-REQ-57, E01-REQ-58, E01-REQ-99); на `primary` журнал пишет `session_start` (E01-REQ-94).
3. Поток идёт 1 Гц: `telemetry` и `position` (E01-REQ-63, E01-REQ-64), а `companion` показывает состояние связи и возраст последнего кадра (E01-REQ-55).
4. `time_sync` каждые 30 с даёт общие часы для замера задержки (E01-REQ-59, E01-REQ-60).
5. Значимый момент: первый кадр приходит на четвёртой секунде после старта сессии — это `OKR-4` на полосе Good (E01-REQ-97).
6. Поездка закончена: Аня опускает шторку на `primary` и нажимает «Закончить поездку» в уведомлении сервиса; `primary` отправляет `ride_control(end)` и гасит поток, `companion` закрывает свою сессию журнала (E01-REQ-105, E01-REQ-106, E01-REQ-107).

**E01-UJ-3 — Связь пропала.** Аня выехала из зоны действия, `primary` остался в кармане.
Получает: объяснимое состояние и возврат потока без её участия.

1. GATT рвётся; `companion` показывает состояние «связи нет» без блокирующего диалога (E01-REQ-56).
2. `primary` продолжает считать, но перестаёт отдавать кадры; журнал пишет переход и попытку переподключения (E01-REQ-93).
3. `companion` переподключается с backoff 1, 2, 4, 8 и 15 с через `autoConnect` (E01-REQ-53, E01-REQ-54).
4. Связь вернулась: обмен `hello` и `pair_proof` проходит без райдера, затем `primary` отправляет `telemetry` и `position` не дожидаясь тика (E01-REQ-65, E01-REQ-99), связь снова жива.
5. Значимый момент: за поездку не было ни одного ручного переподключения — это `OKR-1` (E01-REQ-96).

**E01-UJ-4 — Доступ отобран или телефон слишком старый.** Аня обновила телефон, отозвала доступ к уведомлениям или поставила приложение на Android 8.0.
Получает: явное состояние и сохранённую поездку, а не диалог и не пустоту.

1. На устройстве ниже порога онбординг останавливается сообщением о неподдерживаемом устройстве (E01-REQ-79).
2. Отказ в BLE-разрешении даёт явное состояние на затронутой карточке с причиной и переходом в настройки (E01-REQ-75, E01-REQ-78).
3. Отзыв special access виден таким же состоянием; `companion` не блокирует экран диалогом (E01-REQ-73, E01-REQ-77).
4. Связка с отсутствующим OS-bond уходит в состояние «нужно сопряжение снова» (E01-REQ-50).
5. Значимый момент: экран поездки остаётся в одном back press при любом отказе — это `INV-5` (E01-REQ-76).

```mermaid
stateDiagram-v2
  [*] --> idle
  idle --> connecting: companion start / ride start
  connecting --> live: hello + pair_proof + first telemetry
  live --> lost: GATT disconnect
  connecting --> lost: connect timeout
  lost --> connecting: backoff 1/2/4/8/15 s, autoConnect
  live --> ended: ride_control(end), from companion or the primary notification
  lost --> ended: ride_control(end)
  ended --> [*]
```

```mermaid
sequenceDiagram
  participant C as companion
  participant OS as Android BLE stack
  participant P as primary
  C->>OS: createBond with passkey (system dialog)
  OS-->>C: encrypted link (LE Secure Connections)
  C->>P: pair_request [ecdh pub, proof = HMAC(pbkdf2(pin), transcript)]
  P-->>C: pair_reply [status, ecdh pub, confirm]
  Note over C,P: pairingKey = HKDF(ecdhShared || PBKDF2(pin, salt)), wrapped by AndroidKeyStore
  C->>P: hello [protoMin, protoMax, role, caps, deviceId]
  P-->>C: hello
  C->>P: pair_proof [sessionId, nonce, tag = HMAC(pairingKey) truncated to 16]
  Note over C,P: the stream stays closed until the tag verifies, once per session
  P-->>C: telemetry (20 B) and position (20 B), 1 Hz
```

## Requirements

Атомарные требования эпика в EARS. Префикс `E01-REQ-` уникален для файла; родительские `R1`..`R29` цитируются в скобках, где требование эпика их уточняет. Номера выданы один раз и не перенумеровываются: решения владельца продукта от 2026-12-10 добавили `E01-REQ-98..107`, поэтому они стоят в своих разделах, а не в конце файла.

### Сборка и тулчейн

- **E01-REQ-01 — Pinned wrapper:** The wrapper shall declare Gradle 9.8.1 with a non-empty `distributionSha256Sum`.
- **E01-REQ-02 — Three modules:** `settings.gradle.kts` shall include exactly `:primary`, `:companion` and `:protocol`.
- **E01-REQ-03 — Version catalog:** WHEN a module declares a dependency, the build shall take its version from `gradle/libs.versions.toml`.
- **E01-REQ-04 — App plugins:** `:primary` and `:companion` shall apply the `com.android.application` plugin.
- **E01-REQ-05 — Contract plugin:** `:protocol` shall apply the `org.jetbrains.kotlin.jvm` plugin.
- **E01-REQ-06 — Companion floor:** `:companion` shall declare `minSdk` 26.
- **E01-REQ-07 — Primary floor:** `:primary` shall declare `minSdk` 29.
- **E01-REQ-08 — SDK ceiling:** Both applications shall declare `compileSdk` 36 and `targetSdk` 36.
- **E01-REQ-09 — Toolchain:** Every module shall compile with a JDK 17 toolchain and JVM target 17.
- **E01-REQ-10 — Shared configuration:** The build shall apply `compileSdk`, `minSdk`, toolchain and test options through the `build-logic` convention plugins.
- **E01-REQ-11 — Secrets excluded:** The build shall keep `local.properties`, `debug.keystore` and `*.jks` out of version control.
- **E01-REQ-12 — Empty build:** WHEN a developer runs `gradlew.bat assembleDebug`, the build shall produce two debug APKs without a connected device.
- **E01-REQ-13 — No app coupling:** `:primary` shall not declare a dependency on `:companion`.
- **E01-REQ-14 — No reverse coupling:** `:companion` shall not declare a dependency on `:primary`.
- **E01-REQ-15 — Implementation-only contract:** Both applications shall consume `:protocol` through `implementation`, never through `api`.

### Каталог кадров v1

- **E01-REQ-16 — Version byte:** WHEN `:protocol` encodes a frame, it shall write the schema version into byte 0 as major and minor nibbles.
- **E01-REQ-17 — Thirteen types:** `protocol/SCHEMA-v1.md` shall define exactly thirteen frame types with the registry type bytes.
- **E01-REQ-18 — Telemetry size:** `:protocol` shall encode every `telemetry` frame in exactly 20 bytes.
- **E01-REQ-19 — Position size:** `:protocol` shall encode every `position` frame in exactly 20 bytes.
- **E01-REQ-20 — Small frames:** `:protocol` shall cap `ack`, `hello`, `time_sync`, `media_command` and `ride_control` at 20 bytes.
- **E01-REQ-21 — Message ceiling:** `:protocol` shall reject every frame or assembled message longer than 180 bytes.
- **E01-REQ-22 — Bulk fragmentation:** WHEN a bulk message exceeds the negotiated ATT payload, `:protocol` shall split it into chunks of `attPayload − 6` bytes.

**Из чего складываются шесть байт.** Четыре байта общего заголовка (`version`, `type`, `seq`, `flags`) и два байта фрагментного заголовка `[messageId][fragmentIndex]` лежат внутри кадра, поэтому при MTU 23 (`attPayload` 20) каждый фрагмент несёт 14 байт данных. Протокол допускает не более 16 фрагментов на сообщение — это 224 байта данных при MTU 23, — а объявленный потолок кадра 180 байт укладывается в 13 фрагментов.
- **E01-REQ-23 — Fragment identity:** `:protocol` shall mark every fragment of one message with a shared `messageId` and an increasing `fragmentIndex`.
- **E01-REQ-24 — Reassembly key:** WHEN a fragment arrives, the receiver shall assemble fragments by frame type and `messageId`.
- **E01-REQ-25 — Fragment timeout:** IF a fragmented message waits 400 ms without its next fragment, THEN the receiver shall discard the whole message.
- **E01-REQ-26 — No partial payload:** IF a message stays incomplete, THEN the companion shall not render any part of that message.
- **E01-REQ-27 — Unknown type:** WHEN the receiver decodes an unknown type, it shall return `UnknownType` and increment the `unknown_type` counter.
- **E01-REQ-28 — Unknown major:** WHEN the receiver decodes an unknown major version, it shall discard the frame and send at most one `hello` per 5 s.
- **E01-REQ-29 — Missing version:** IF byte 0 is outside `0x1x`, THEN the receiver shall discard the frame before any business logic runs.
- **E01-REQ-30 — Version mismatch:** IF the version ranges do not overlap, THEN the companion shall show the version-mismatch state and keep the ride screen reachable.
- **E01-REQ-31 — Malformed input:** WHEN the receiver decodes malformed bytes, it shall return a `DecodeResult` value and never throw into the GATT callback.
- **E01-REQ-32 — Oversize frame:** WHEN a frame is longer than its declared maximum, the receiver shall discard it and increment the `oversize` counter.
- **E01-REQ-33 — UTF-8 truncation:** WHEN `:protocol` truncates a bulk string, it shall cut at a character boundary.

**Реестр тринадцати типов** (нормативные раскладки — в `protocol/SCHEMA-v1.md`):

| Type | Frame | Направление | Размер | Частота | Требование-источник |
|---|---|---|---|---|---|
| `0x01` | `telemetry` | primary → companion | ровно 20 | 1 Гц | R4, R5, E01-REQ-18 |
| `0x02` | `position` | primary → companion | ровно 20 | 1 Гц | R12 (кадр уходит в `E03`) |
| `0x03` | `ack` | оба | 7 | на команду | E05 (потребитель) |
| `0x04` | `hello` | оба | 19 | подключение, смена версии | R1, INV-2 |
| `0x05` | `time_sync` | companion → primary → companion | 12 | 30 с и при реконнекте | R3, OKR-2 |
| `0x10` | `notification` | primary → companion | bulk ≤ 180 | на событие | E04 (потребитель) |
| `0x11` | `icon` | primary → companion | bulk 40 | раз на пакет | E04 (потребитель) |
| `0x12` | `media_metadata` | primary → companion | bulk ≤ 180 | на изменение | E05 (потребитель) |
| `0x20` | `media_command` | companion → primary | 6 | на нажатие | E05 (потребитель) |
| `0x21` | `ride_control` | оба | 5 | на действие | R6, R7 |
| `0x30` | `pair_request` | companion → primary | bulk 79 | один раз | R1, INV-12 |
| `0x31` | `pair_reply` | primary → companion | bulk 78 | один раз | R1, INV-12 |
| `0x32` | `pair_proof` | companion → primary | bulk 32 (payload 28) | один раз на сессию | R1, INV-12, E01-REQ-98 |

Эпик обязан довести до конца шесть типов, которые нужны ему самому (`telemetry`, `position`, `ack`, `hello`, `time_sync`, `ride_control`) и три кадра сопряжения (`pair_request`, `pair_reply`, `pair_proof`); `notification`, `icon`, `media_metadata`, `media_command` объявляются в реестре и проверяются golden-векторами, но их конвейеры — работа `E04` и `E05`.

**Golden-векторы — это G2.** Обязательный набор в `:protocol:test`:

| Вектор | Что доказывает |
|---|---|
| По одному hex-дампу на каждый из тринадцати типов, собранному из фиксированных входов | Байтовая раскладка не поехала; версия, тип, `seq`, `flags` стоят там, где обещает `SCHEMA-v1.md` |
| `pair_proof`: 28 байт payload (`sessionId` 4, `nonce` 8, tag 16) и 32 байта с заголовком | Смещения полей и усечение тега до 16 байт совпадают с реестром (E01-REQ-98) |
| `pair_proof` с испорченным тегом и с чужим `sessionId` | Тег не сходится, сессия отклонена, поток не открыт (E01-REQ-101) |
| `pair_proof` 32 байта (payload 28) при `attPayload` 20 | Payload делится на два чанка по 14 байт, тег проверяется только по собранному сообщению |
| `telemetry` и `position` длиной ровно 20 байт | R5 и `AD-4` выполняются без поднятого MTU, `A-4` верен |
| Round-trip `decode(encode(x)) == x` для каждого типа | Ни одно поле не теряется при кодировании |
| Границы длин: 0 байт полезной нагрузки, ровно 20, 21 для малого кадра, 180 и 181 для bulk | Верхние пределы реестра — не пожелание, а проверка |
| Первый байт `0x00`, `0x20`, `0xFF` | `bad_version`: кадр без версии из `:protocol` не доходит до бизнес-логики (`INV-2`) |
| Неизвестный тип с выставленным зарезервированным битом `flags` | Старый получатель не падает и не логирует полезную нагрузку |
| Неизвестный major `0x20` | Отброс плюс `hello` не чаще одного раза в 5 с |
| Фрагментация bulk 150 байт при `attPayload` 20 и сборка обратно | 11 чанков по 14 байт, `messageId` согласован; MTU 23 не ломает bulk |
| Потеря одного фрагмента | Кадр отбрасывается целиком, половина не собирается (E01-REQ-25, E01-REQ-26) |
| Обрезка строки на кириллице и эмодзи по границе символа | Длины в байтах, а не в символах; UTF-8 не рвётся |
| Векторы HKDF (RFC 5869), PBKDF2 и детерминированный `proof` при фиксированных входах | Криптопримитивы в `:protocol` считают то, что обещает `ADR-006` |
| Импорт-сканер `check`: нет `android.*`/`androidx.*` в `protocol/src/main` | `E01-INV-2` проверяется механически, а не ревью |

### Транспортный шов и очередь

- **E01-REQ-34 — Transport seam:** Both applications shall reach the link only through the `FrameTransport` interface.
- **E01-REQ-35 — Loopback:** WHEN a test runs without devices, the applications shall use `LoopbackFrameTransport` with configurable delay, loss and duplicates.
- **E01-REQ-36 — Control priority:** WHILE the queue holds a CONTROL frame, the sender shall transmit it before any STREAM frame.
- **E01-REQ-37 — Stream coalescing:** WHILE two frames of the same STREAM type wait, the sender shall keep only the newest.
- **E01-REQ-38 — Event throttle:** The sender shall transmit at most one EVENT message per 500 ms.
- **E01-REQ-39 — Event overflow:** WHEN the EVENT queue holds five messages, the sender shall overwrite the oldest entry with the newest update.
- **E01-REQ-40 — Stream expiry:** IF a STREAM frame waits longer than 2 s, THEN the sender shall drop it.

### Сопряжение и шифрование

- **E01-REQ-41 — Protected characteristics:** The primary shall declare every payload characteristic with `PERMISSION_READ_ENCRYPTED_MITM` and `PERMISSION_WRITE_ENCRYPTED_MITM`.
- **E01-REQ-42 — Discovery characteristic:** The primary shall expose the version characteristic without encryption and with public constants only.
- **E01-REQ-43 — Six-digit PIN:** WHEN the rider starts pairing, the primary shall generate a six-digit PIN and show it on screen.
- **E01-REQ-44 — Five-minute window:** WHEN the rider starts pairing, the primary shall keep the pairing window open for 5 minutes.
- **E01-REQ-45 — PIN bound into the key:** `:protocol` shall derive `pairingKey` from the PIN, both ephemeral P-256 keys and both `deviceId` values.
- **E01-REQ-46 — Keystore wrapping:** The primary shall store `pairingKey` wrapped by a non-exportable `AndroidKeyStore` AES/GCM key.
- **E01-REQ-47 — Wrong PIN:** IF the `pair_request` proof does not match, THEN the primary shall answer with `pair_reply(status=1)`.
- **E01-REQ-48 — Three strikes:** WHEN the third pairing or proof attempt fails, the primary shall close the pairing window.
- **E01-REQ-49 — Pair once:** WHEN a `pair_proof` tag verifies against the stored `pairingKey`, the primary shall start the stream without asking for a PIN.
- **E01-REQ-50 — Lost bond:** IF the OS bond is missing, THEN the companion shall show the pair-again state while the primary sends no frame.
- **E01-REQ-51 — PIN hygiene:** The system shall not write the PIN, `pairingKey` or `proof` to the journal or to any log.
- **E01-REQ-98 — Proof frame:** `:protocol` shall define the `pair_proof` frame as type `0x32` with a 28-byte payload.
- **E01-REQ-99 — Proof after hello:** WHEN the link connects, the companion shall send one `pair_proof` immediately after `hello`.
- **E01-REQ-100 — Stream gated by the proof:** WHILE the pair is unconfirmed, the primary shall send no `telemetry` or `position` frame.
- **E01-REQ-101 — Bad proof:** IF the `pair_proof` tag does not verify, THEN the primary shall reject the session and keep the stream closed.

**Что проверяется на двух физических устройствах, а что на loopback.** Шифрование и bond — только устройства: до bond запись в характеристику отклоняется ОС с `GATT_INSUFFICIENT_ENCRYPTION`, после bond принимается, линк числится encrypted в `dumpsys bluetooth_manager`. Вывод ключа, `proof` и `pair_proof`, `confirm`, отказ при неверном PIN — JVM в `:protocol:test` плюс loopback-прогон рукопожатия. Неверный `pair_proof` не открывает поток, верный открывает его без PIN — это проверяется и на loopback (поток молчит до подтверждения), и на устройствах (поток оживает после верного тега). Три отказа и закрытие окна — на устройствах, потому что окно живёт в UI `primary`. Восстановление после перезагрузки обоих телефонов (поток без запроса PIN) — только на устройствах.

### Связка, состояние и часы

- **E01-REQ-52 — Auto-connect:** WHEN the companion starts, it shall connect to the paired primary without rider action.
- **E01-REQ-53 — Backoff:** IF the link drops, THEN the companion shall reconnect with backoff steps of 1, 2, 4, 8 and 15 s.
- **E01-REQ-54 — No scan loop:** WHILE reconnecting, the companion shall rely on `autoConnect` and scan at most 10 s in any 60 s.
- **E01-REQ-55 — Link state:** WHILE a session is active, the companion shall show the link state and the age of the last frame.
- **E01-REQ-56 — Lost without a dialog:** IF the link drops, THEN the companion shall show the lost state without a blocking dialog.
- **E01-REQ-57 — Hello exchange:** WHEN the link connects, both devices shall exchange `hello` with `protoMin`, `protoMax`, role, capability bits and `deviceId`.
- **E01-REQ-58 — Effective version:** WHEN both ranges overlap, the devices shall use the lowest shared major as the effective version.
- **E01-REQ-59 — Time sync cadence:** WHILE a session is live, the companion shall exchange `time_sync` every 30 s and after each reconnect.
- **E01-REQ-60 — Offset choice:** WHEN four `time_sync` exchanges complete, the companion shall take the offset from the lowest round-trip time.
- **E01-REQ-61 — MTU request:** WHEN the companion connects, it shall request MTU 247 once and set `attPayload` to `mtu − 3`.
- **E01-REQ-62 — Radio priority:** WHILE the link is up, both devices shall request `CONNECTION_PRIORITY_BALANCED`.

### Поток телеметрии и позиции

- **E01-REQ-63 — Frame rate:** WHILE a session is active, the primary shall send one `telemetry` frame per second.
- **E01-REQ-64 — Position rate:** WHILE a session is active, the primary shall send one `position` frame per second.
- **E01-REQ-65 — Duplicate on reconnect:** WHEN the link comes back, the primary shall send `telemetry` and `position` before the next tick.
- **E01-REQ-66 — Ride end, stream:** WHEN the primary receives or issues `ride_control(end)`, it shall stop the `telemetry` stream.
- **E01-REQ-67 — Ride end, position:** WHEN the primary receives or issues `ride_control(end)`, it shall stop the `position` stream.
- **E01-REQ-68 — Single source:** The companion shall take speed, distance and elapsed time only from `telemetry` frames.
- **E01-REQ-69 — No fragmentation of stream:** The primary shall never fragment a `telemetry` or `position` frame.
- **E01-REQ-105 — End ride action:** The primary shall offer an `End ride` action in its foreground-service notification while a session is active.
- **E01-REQ-106 — End ride command:** WHEN the rider taps `End ride`, the primary shall send `ride_control` with `action=end` before it stops the stream.
- **E01-REQ-107 — Companion closes the session:** WHEN the companion receives `ride_control(end)`, it shall close its journal session for that `sessionId`.

### Онбординг и деградации

- **E01-REQ-70 — BLE runtime permissions:** WHEN onboarding reaches the link step, the companion shall request scan and advertise permissions through `PermissionGateway`.
- **E01-REQ-71 — Notification permission:** WHEN the primary runs API 33 or newer, it shall request `POST_NOTIFICATIONS` during onboarding.
- **E01-REQ-72 — Special access screen:** WHEN onboarding reaches notifications, the primary shall open `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`.
- **E01-REQ-73 — Re-check on resume:** WHEN the rider returns from that screen, the primary shall re-read the enabled listener list.
- **E01-REQ-74 — No requestPermissions:** The system shall not pass notification-listener access to `requestPermissions`.
- **E01-REQ-75 — Denied state:** IF the rider denies a runtime permission, THEN the companion shall show the denied state on the affected card.
- **E01-REQ-76 — Reachability:** WHILE a permission is denied, the companion shall keep the ride screen one back press away.
- **E01-REQ-77 — No permission dialog:** The system shall not block the ride screen with a dialog for a denied permission.
- **E01-REQ-78 — Reason and action:** The denied state shall name the missing access and offer one settings action.
- **E01-REQ-79 — Device floor:** IF the device runs below API 26 for the companion or API 29 for the primary, THEN onboarding shall stop with an unsupported-device message.
- **E01-REQ-80 — Two pairing steps:** The onboarding shall explain the system pairing dialog and the six-digit PIN as two separate steps.
- **E01-REQ-81 — Order:** The onboarding shall request every permission before it shows the ride screen.

**Что здесь настоящее runtime-разрешение, а что special access.** Настоящие runtime-разрешения: `BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT` (API 31+, до 31 — установочные) и `POST_NOTIFICATIONS` (API 33+); отказ обрабатывается `PermissionGateway` и даёт `Denied(reason)`. Special access: доступ к уведомлениям и исключение из оптимизации батареи — их нельзя запросить через `requestPermissions`, приложение только открывает системный экран и перепроверяет состояние при возврате (E01-REQ-72, E01-REQ-73, E01-REQ-74). Явное состояние отказа — карточка с названием доступа, причиной и одной кнопкой в настройки (E01-REQ-78); экран поездки при этом достижим (E01-REQ-76), диалогов нет (E01-REQ-77). На экране остаётся достижимым всё, что не зависит от отказавшего доступа: связка, показатели с `primary`, состояние связи; недоступной становится только карточка, которой нужен этот доступ.

### Энергоконверт

- **E01-REQ-82 — Primary service:** The primary shall run `RideSessionService` as a foreground service with type `connectedDevice|location`.
- **E01-REQ-83 — Companion service:** The companion shall run `CompanionLinkService` as a foreground service with type `connectedDevice`.
- **E01-REQ-84 — No dataSync:** Neither application shall declare the `dataSync` foreground service type.
- **E01-REQ-85 — Wakelock budget:** WHEN the primary takes a wakelock, it shall use `PARTIAL` with a timeout of 10 s or less and a `try/finally` release.
- **E01-REQ-86 — No companion wakelock:** The companion shall not take a wakelock.
- **E01-REQ-87 — Battery setting screen:** WHEN onboarding reaches the battery step, the system shall open `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`.
- **E01-REQ-88 — Ongoing notification:** WHILE a service runs, its notification shall stay ongoing on an `IMPORTANCE_LOW` channel.
- **E01-REQ-89 — Vendor text only:** The onboarding shall explain the vendor battery settings as text, without any bypass.

**Почему именно так.** Два сервиса, по одному на приложение, типы `connectedDevice` и `connectedDevice|location`; `dataSync` запрещён, потому что с Android 15 он ограничен 6 часами в сутки и вызывает `Service.onTimeout`, а шестичасовая поездка — целевой сценарий `OKR-3`. Экран держит `FLAG_KEEP_SCREEN_ON` на `Activity`, не wakelock; wakelock только `PARTIAL` и только на `primary` в трёх коротких местах. Исключение из оптимизации батареи — переход в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` с объяснением; restricted-разрешение не объявляется (`OQ-12`, `C-1`, `E01-INV-4`). У `E01` нет своего батарейного гейта из `G1..G10`: энергоконверт проверяется структурно (манифест, `dumpsys activity services`, `dumpsys power`), а его пользовательский эффект виден в `OKR-1` и `OKR-4`.

### Журнал и замер OKR

- **E01-REQ-90 — Journal format:** The primary shall write session lines as `ts|event|key=value` into a rotating ring of three 2 MB files.
- **E01-REQ-91 — Metadata only:** The journal shall record frame types, identifiers, delays, link states and drop counters.
- **E01-REQ-92 — Manual export:** WHEN the tester exports a journal, the application shall share its own journal file through a share intent.
- **E01-REQ-93 — Reconnect event:** The primary shall write one `reconnect` event for each manual reconnection in a ride.
- **E01-REQ-94 — Session start mark:** WHEN a cold start begins, the primary shall write a `session_start` mark for the new `sessionId`.
- **E01-REQ-95 — Drop counters:** The primary shall record the `unknown_type`, `bad_version`, `oversize` and `fragment_timeout` counters.
- **E01-REQ-96 (OKR-1) — Passable band:** WHEN the ride log holds 20 rides, the record shall show at least 80% without a manual reconnection.
- **E01-REQ-97 (OKR-4) — Cold-start band:** WHEN the log holds 20 cold starts, the p95 gap from `session_start` to `first_frame` shall not exceed 4 s.
- **E01-REQ-102 — Companion journal:** The companion shall write its own journal in the same `ts|event|key=value` format and rotation as the primary.
- **E01-REQ-103 — One session id:** Both applications shall tag every journal line of one ride with the same `sessionId`.
- **E01-REQ-104 (OKR-4) — First frame mark:** WHEN the first `telemetry` frame arrives, the companion shall write a `first_frame` mark for that `sessionId`.

## Rules, edge cases and failure modes

| Случай | Что делает продукт | Требование |
|---|---|---|
| Райдер отказал в BLE-разрешении | Карточка связи показывает отказ, экран поездки жив, кнопка ведёт в настройки | E01-REQ-75, E01-REQ-78 |
| Отозван доступ к уведомлениям | Явное состояние на карточке; связка и показатели не страдают | E01-REQ-73, E01-REQ-75 |
| Устройство ниже API 26 / 29 | Онбординг останавливается сообщением, дальше не идёт | E01-REQ-79 |
| Неверный PIN | `pair_reply(status=1)`, кадры не идут, счётчик отказов растёт | E01-REQ-47 |
| `pair_proof` не сошёлся | Сессия отклонена, поток не открыт, отказ записан в журнал | E01-REQ-101 |
| Райдер нажал «Закончить поездку» в уведомлении | `ride_control(end)` уходит на `companion`, поток гаснет, оба журнала закрывают `sessionId` | E01-REQ-105, E01-REQ-106, E01-REQ-107 |
| Три неверных PIN подряд | Окно сопряжения закрыто; открыть снова может только райдер на `primary` | E01-REQ-48 |
| Окно сопряжения истекло (5 минут) | `pair_request` отклоняется как `not-ready`; окно открывается заново действием райдера | E01-REQ-44 |
| PIN верный, но bond потерян (сброс Bluetooth, перепрошивка) | `companion` показывает «нужно сопряжение снова», `primary` не отдаёт кадры | E01-REQ-50 |
| Bluetooth выключен на `primary` | `companion` в состоянии «связи нет», переподключение ждёт включения адаптера | E01-REQ-53, E01-REQ-56 |
| Кадр пришёл фрагментом и следующий не пришёл за 400 мс | Сообщение отброшено целиком, `fragment_timeout` в журнале | E01-REQ-25 |
| Кадр неизвестного типа или неизвестного major | Отброс и счётчик; поток продолжает жить | E01-REQ-27, E01-REQ-28 |
| Версии несовместимы | «Версии несовместимы» на `companion`, экран поездки доступен | E01-REQ-30 |
| Очередь EVENT переполнена | Старейшее обновление вытесняется новейшим, дублей на экране нет | E01-REQ-39 |
| STREAM ждёт дольше 2 с | Кадр сброшен, следующий тик придёт свежим | E01-REQ-40 |
| Уведомление сервиса скрыто (`POST_NOTIFICATIONS` отказ) | Сервис работает, райдер видит объяснение, что статуса в шторке не будет | E01-REQ-71, E01-REQ-88 |
| Поездка закончена | `telemetry` и `position` остановлены, оба журнала закрыли `sessionId` | E01-REQ-66, E01-REQ-67, E01-REQ-107 |

## Instrumentation

Все числа снимаются журналами на обоих устройствах, выгружаются вручную и сводятся по `sessionId` (`INV-7`, `A-8`); в приложении нет ни аналитики, ни crash reporting.

| Событие журнала | Что доказывает | Где читается |
|---|---|---|
| `session_start` | `OKR-4`: начало сессии | `primary` |
| `first_frame` | `OKR-4`: первый кадр получен на руле | `companion` |
| `reconnect` | `OKR-1`: ручное переподключение на поездку | `primary` |
| `link_state` переходы `connecting/live/lost/ended` | `R3`: состояние связи видно и меняется по факту | `primary` |
| `frame_age` (раз в 10 с) | `R3`: возраст последнего кадра виден | `companion` |
| `telemetry_rate` (за минуту) | `R4`: не ниже 1 Гц на 30-минутной поездке | `primary` |
| `unknown_type`, `bad_version`, `oversize`, `fragment_timeout` | Совместимость версий и целостность bulk | `primary` и `companion` |
| `pair_result`, `pair_proof_result` без PIN и ключей | `G3`: подтверждение пары и закрытие окна | `primary` |

| Замер | Полоса Passable | Как снимается |
|---|---|---|
| `OKR-1` доля поездок без ручного переподключения | 80% | одна выборка из 20 поездок и 20 холодных стартов (решение 2026-12-10), событие `reconnect` на поездку (E01-REQ-96) |
| `OKR-4` старт сессии до первого кадра | 8 с; обязательный минимум Good 4 с | 20 холодных стартов, `session_start` из журнала `primary` и `first_frame` из журнала `companion`, пересчёт по `time_sync` (E01-REQ-97, E01-REQ-104) |

**Что проверяется на JVM, а что требует двух телефонов.**

| Только JVM или хост-сборка | Только два физических устройства по adb | И то и другое |
|---|---|---|
| `gradlew.bat assembleDebug`, `test`, `lint` (G1) | Bond и шифрование линка, `GATT_INSUFFICIENT_ENCRYPTION` (G3) | Автоподключение и реконнект: loopback в CI, реальный BLE на стенде |
| Golden-векторы, round-trip, границы длин, неизвестные тип и major (G2) | Восстановление пары после перезагрузки обоих телефонов без PIN | Состояние связи и возраст кадра |
| Фрагментация и сборка на loopback, таймаут 400 мс | Три отказа PIN и закрытие окна сопряжения | Поток 1 Гц: тайминг на loopback, реальная частота в журнале |
| Приоритеты очереди (CONTROL обгоняет STREAM) | Отзыв special access на конкретной прошивке | Журнал: формат на JVM, содержимое на стенде |
| Вывод ключа HKDF/PBKDF2, `proof` и `pair_proof` | «Закончить поездку»: `ride_control(end)` и остановка потока; `FLAG_KEEP_SCREEN_ON`, `dumpsys power` без удержанных wakelock'ов | `OKR-1` и `OKR-4` на 20 поездках и 20 холодных стартах, файлы журналов сведены по `sessionId` |
| Скан-сканер запретов `:protocol` и `Build.VERSION` вне `platform/` | Онбординг на Android 8 без крашей на несуществующих API | — |

Ничего не поставляется в `companion` без прогона по чек-листу на физическом устройстве (`AGENTS.md`).

## Seams

| Другая сторона | Что нужно эпику | Кто владеет | Что делает эпик, когда недоступно |
|---|---|---|---|
| `E02` Ride screen | Потребляет `telemetry` и `position`, показывает возраст кадра и состояние конца поездки | `epic-e02-ride-screen` | Эпик отдаёт поток и состояние связи; метка stale, вёрстка и экранная кнопка конца поездки — не его работа |
| `E03` Map and position | Потребляет `position`; резервный приёмник и «нет карты» живут там | `epic-e03-map-and-position` | `position` идёт 1 Гц независимо от того, рисует ли его кто-то |
| `E04` Notification zone | Онбординг special access и типы `notification`/`icon` в реестре | `epic-e04-notification-zone` | Без доступа `primary` просто не создаёт мост уведомлений; связка не страдает |
| `E05` Media remote | Тип `media_command` и `ack` в реестре, канал команд | `epic-e05-media-remote` | Канал и `ack` готовы; селектор сессии — работа `E05` |
| `E06` Companion internet | Ничего: `INV-1` и `INV-16` запрещают сеть в кадре | `epic-e06-companion-internet` | Ничего не деградирует |
| Android BLE GATT и системный bond | Соединение, MTU, подписки, шифрование | ОС | Права характеристики объявлены, кодом не обходятся; при отсутствии шифрования `primary` молчит |
| Android `NotificationListenerService` | Список включённых слушателей | ОС и райдер | Special access показывается как явное состояние |
| Android `MediaSessionManager` | Ничего в этом эпике | ОС и сторонние плееры | Не используется |
| Стенд `A-8` и журналы сессии | Замеры `OKR-1` и `OKR-4` | тестировщик, вручную | Эпик не готов: полосы не сняты |

Контракт `:protocol` публичен внутри сборки и меняется только новым типом кадра в пределах major 1 (`AD-5`, `ADR-005`); смена масштаба поля или переиспользование байта — новый major.

## Product specifics

### Consumer product

Райдер видит приложение впервые в онбординге — на улице, в перчатках, и решает за минуту, доверять ли ему. Эпик задаёт три правила тона, `E02` их наследует: состояние связи называется состоянием связи, а не кодом ошибки; отказ в доступе говорит, что именно райдер теряет («не увидите уведомления»), и что продолжает работать («связка и показатели работают»); сопряжение объясняется двумя шагами заранее (E01-REQ-80), потому что системный диалог и шестизначный PIN — разные экраны с разными кодами.

Платформа одна — Android, iOS вне выреза (`OQ-3`). Монетизации в эпике нет, всё бесплатно (`OQ-4`). Уведомления райдеру приходят только через экраны приложения и ongoing-уведомление сервиса: пуш-уведомлений, маркетинговых сообщений и напоминаний нет.

## Changes to the parent

Решения владельца продукта от 2026-12-10 меняют PRD в четырёх местах; всё остальное он подтверждает без правок.

| Что | Было | Стало | Почему |
|---|---|---|---|
| Каталог кадров в Epic map, E01 | «каталог из 12 типов», последний `pair_reply (0x31)` | «каталог из 13 типов», добавлен `pair_proof (0x32)`: bulk, payload 28 байт — `sessionId` 4, `nonce` 8, tag 16; один раз на сессию сразу после `hello`; поток закрыт до подтверждения | `E01-OQ-1`: доказательство пары не влезает в 19-байтный `hello`, а `ADR-005` запрещает менять длину фиксированного кадра |
| Обоснование состава реестра в Epic map, E01 | «почему типов двенадцать, а не пять», «пара кадров сопряжения» | «почему типов тринадцать, а не пять», три кадра сопряжения | `E01-OQ-1`, `E01-OQ-3` |
| Как снимаются замеры, Problem and users | «журнал сессии на `primary` выгружает тестировщик» | «журналы сессии на обоих устройствах выгружает тестировщик, файлы сводятся по `sessionId`» | `E01-OQ-2`: `OKR-4` меряется меткой с `companion` |
| Список `Saved for this epic` в E01 | кадры, сопряжение, FGS, онбординг, одна пара | добавлены три пункта: `pair_proof` гейтит поток, «Закончить поездку» в уведомлении `primary`, журнал на обоих устройствах | `E01-OQ-1`, `E01-OQ-2`, `E01-OQ-5` |

`updated:` PRD поднят до 2026-12-10; требования `R1`..`R29` и инварианты `INV-1`..`INV-17` остались дословными. Счёт типов теперь задан PRD и контрактом эпика, а не прозой хребта; каталог и прозу хребта правит архитектор под те же тринадцать типов.

## Chunky story slice map

### Компоненты объёма

Каждая составляющая — проверяемый кусок работы, из которого режется история. «Без телефона» значит JVM, хост-сборка или loopback; «с телефоном» — прогон по `adb` на стенде `A-8`.

| ID | Что делается | R | INV | AD / ADR | Гейт | Без второго телефона | С двумя телефонами |
|---|---|---|---|---|---|---|---|
| C-1 | Wrapper, `settings.gradle.kts`, каталог версий, `build-logic`, три пустых модуля | — (открывает все) | INV-2 | AD-1, AD-2, AD-3 / ADR-001, ADR-002, ADR-003 | G1 | `gradlew.bat assembleDebug`, `test`, `lint`; version catalog; скан `:protocol` | Нет |
| C-2 | Каталог кадров v1: заголовок, тринадцать типов, 20 байт, bulk-фрагментация, приоритеты | R5 | INV-2 | AD-4, AD-5 / ADR-003, ADR-004, ADR-005 | G2 | Golden-векторы, round-trip, границы, неизвестные тип и major | Нет |
| C-3 | Совместимость и деградация версий: `hello`, диапазоны, «версии несовместимы» | R3 | INV-2, INV-5 | AD-5 / ADR-005 | G2 | Тест «старый получатель», несовместимые major | Телеметрия идёт между разными сборками |
| C-4 | Фрагментация bulk и сборка по `(type, messageId)` с таймаутом 400 мс | R5 | INV-2 | AD-4 / ADR-004 | G2 | Loopback с MTU 23: 150 байт собирается из 11 чанков по 14, потеря фрагмента отбрасывает кадр | Bulk-кадр в реальном GATT |
| C-5 | `FrameTransport`, `LoopbackFrameTransport`, одна очередь и три класса приоритетов | R4 | INV-1 | AD-4, AD-14 / ADR-004, ADR-014 | G1 | Тест приоритетов и коалесценции на JVM | Порядок кадров в журнале |
| C-6 | Сопряжение PIN и подтверждение пары: `pair_request`/`pair_reply`/`pair_proof`, вывод `pairingKey`, Keystore, гейт потока, три отказа | R1 | INV-12, INV-6 | AD-5, AD-6 / ADR-005, ADR-006 | G3 | Векторы HKDF/PBKDF2, `proof`, `pair_proof` и его отказ | Bond, `GATT_INSUFFICIENT_ENCRYPTION`, неверный PIN и тег, закрытие окна |
| C-7 | Автоподключение, backoff, состояние связи, возраст кадра, `time_sync` | R1, R2, R3 | INV-1 | AD-10, AD-14 / ADR-010, ADR-014 | OKR-1 | Loopback-прогон состояний и backoff | Выход из зоны, возврат, реконнект без действий |
| C-8 | Поток `telemetry` и `position` 1 Гц, дубль после реконнекта, действие «Закончить поездку» в уведомлении, стоп потока | R4, R5, R7 | INV-13 | AD-4, AD-7 / ADR-004, ADR-007 | OKR-4 | Тайминг 1 Гц и стоп на loopback | Реальная частота в журнале, первый кадр, конец поездки из шторки |
| C-9 | Журналы на обоих устройствах: один формат, общий `sessionId`, ротация, счётчики, ручная выгрузка, метки для OKR | — (мера OKR-1, OKR-4) | INV-7, INV-6, E01-INV-5 | AD-14 / ADR-014 | OKR-1 | Формат строки и отсутствие PII | Сводка двух журналов по `sessionId` на стенде |
| C-10 | Онбординг доступа: runtime-разрешения, special access, явные состояния, API-пол | — (INV-5) | INV-5, INV-11 | AD-11 / ADR-011 | OKR-4 | Тест `PermissionGateway` на API 26/29/31/34 | Онбординг на Android 8 и на 36, отзыв доступа |
| C-11 | Энергоконверт: два FGS, типы, wakelock ≤ 10 с, экран батареи, `autoConnect` вместо скана | — (держит OKR-1, OKR-4) | INV-1 | AD-10 / ADR-010 | OKR-1 | Проверка манифеста и lint | `dumpsys` услуг и wakelock'ов, Doze |
| C-12 | `hello`-рукопожатие: диапазоны версий, эффективная версия, проверка пары | R1, R3 | INV-2 | AD-5, AD-6 / ADR-005, ADR-006 | G2 | Декодер на неизвестный major | Поток после реконнекта без PIN |

Гейт `G3` и полосы `OKR-1`/`OKR-4` без двух телефонов не снимаются: loopback доказывает логику, но не ОС и не эфир.

### Первая история — `e01-s01-foundation`

Фундамент кладёт только она: без wrapper'а не запускается ни один гейт, поэтому это отдельная история, а не шаг внутри другой.

Что появляется в репозитории: `gradlew` и `gradlew.bat` с `gradle/wrapper/gradle-wrapper.properties` и `gradle-wrapper.jar`; `settings.gradle.kts` на Kotlin DSL с `pluginManagement { includeBuild("build-logic") }`, `dependencyResolutionManagement` с `repositoriesMode = FAIL_ON_PROJECT_REPOS` и `include(":protocol", ":primary", ":companion")`; `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`; `build-logic/` с тремя convention-плагинами (`velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`); три модуля с пустыми приложениями и общей `VelocompanionTheme`; `.gitignore` с `local.properties`, `*.jks`, `debug.keystore`.

Пины, которые обязаны попасть в каталог с первого коммита (`AD-2`, ADR-002): Gradle 9.8.1, AGP 9.4.1, Kotlin и плагин Compose 2.5.0, Compose BOM 2026.12.00, JDK 17 как toolchain и JVM target, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 у `:companion` и 29 у `:primary`. Версии AndroidX и `kotlinx-coroutines` фиксируются здесь же из результата разрешения зависимостей и попадают в каталог, а не в `build.gradle.kts`.

Состояние машины на 2026-12-09, которое история обязана обойти, а не переоткрывать: `java` и `gradle` не в `PATH`, поэтому все команды идут через `gradlew.bat`; JDK 17 (Temurin 17.0.19) уже лежит в `~/.gradle/jdks`, и `jvmToolchain(17)` разрешается без сети; `JAVA_HOME` указывает на JBR 21.0.10, и демон Gradle 9.x на 21 поддерживается, компиляция идёт toolchain'ом 17; Android SDK содержит platform `android-36` и build-tools 36.0.0, скачивание SDK не нужно; дистрибутива Gradle 9.8.1 в кэше нет, поэтому первая сборка скачивает его из `services.gradle.org`, и это требует сети.

Приёмка истории: `gradlew.bat --version` показывает 9.8.1; `gradlew.bat assembleDebug` собирает два debug APK без устройства; `gradlew.bat test` и `gradlew.bat lint` зелёные, `lint` без ошибок `NewApi`; в репозитории нет вызова `gradle` без `w`; `local.properties` не попал в git. Это и есть проверка `F-3`: тройка 9.8.1 / 9.4.1 / 2.5.0 либо сходится на этой машине, либо расхождение записывается в PR и становится новым решением архитектора.

### Истории

Девять историй; каждая заканчивается проверяемым результатом, а не слоем. Настройка сборки вынесена отдельной первой историей намеренно — без неё не запускается ни один гейт.

| Story | Результат одной строкой | Пути | REQ |
|---|---|---|---|
| `e01-s01-foundation` | Оболочка сборки: wrapper 9.8.1, каталог версий, `build-logic`, три пустых модуля; `assembleDebug`, `test` и `lint` зелёные (закрывает F-3) | подготовка к E01-UJ-1 | E01-REQ-01..15 |
| `e01-s02-frame-contract` | Каталог v1 и кодек в `:protocol`: тринадцать типов, 20 байт, фрагментация, golden-векторы (G2) | E01-UJ-2 (шаг 3) | E01-REQ-16..33 |
| `e01-s03-transport-queue` | Транспортный шов, loopback и очередь приоритетов: CONTROL обгоняет STREAM, STREAM коалесцируется | E01-UJ-3 (шаги 2-3) | E01-REQ-34..40 |
| `e01-s04-pairing` | Сопряжение по PIN и подтверждение пары `pair_proof`: поток открывается только после верного тега, три отказа закрывают окно (G3) | E01-UJ-1 (шаги 2-4), E01-UJ-4 (шаг 4) | E01-REQ-41..51, E01-REQ-98..101 |
| `e01-s05-link-session` | Автоподключение, backoff, состояние связи, возраст кадра, `hello` и `time_sync` | E01-UJ-1 (шаг 4), E01-UJ-2 (шаги 1-4), E01-UJ-3 | E01-REQ-52..62 |
| `e01-s06-telemetry-stream` | Поток `telemetry` и `position` 1 Гц, дубль после реконнекта, действие «Закончить поездку» в уведомлении и стоп потока | E01-UJ-2 (шаги 3-6) | E01-REQ-63..69, E01-REQ-105..107 |
| `e01-s07-onboarding` | Онбординг доступа и явные состояния отказа; экран поездки достижим при любом отказе | E01-UJ-1 (шаг 1), E01-UJ-4 | E01-REQ-70..81 |
| `e01-s08-energy-envelope` | Два foreground-сервиса с правильными типами, wakelock ≤ 10 с только на `primary`, экран батареи | E01-UJ-2, E01-UJ-3 | E01-REQ-82..89 |
| `e01-s09-journal-okr` | Журналы сессии на обоих устройствах и замер `OKR-1`/`OKR-4` на одной выборке 20 поездок и 20 холодных стартов | E01-UJ-2 (шаги 5-6), E01-UJ-3 (шаг 5) | E01-REQ-90..97, E01-REQ-102..104 |

**Матрица покрытия 100%.**

| Story | REQ | `INV` | `OKR` |
|---|---|---|---|
| `e01-s01-foundation` | E01-REQ-01..15 | E01-INV-1, INV-2, E01-INV-2 | — |
| `e01-s02-frame-contract` | E01-REQ-16..33 | INV-2, E01-INV-2 | — |
| `e01-s03-transport-queue` | E01-REQ-34..40 | INV-1 | — |
| `e01-s04-pairing` | E01-REQ-41..51, E01-REQ-98..101 | INV-12, INV-6, E01-INV-3 | — |
| `e01-s05-link-session` | E01-REQ-52..62 | INV-1, INV-2 | — |
| `e01-s06-telemetry-stream` | E01-REQ-63..69, E01-REQ-105..107 | INV-13, INV-5 | — |
| `e01-s07-onboarding` | E01-REQ-70..81 | INV-5, INV-11 | — |
| `e01-s08-energy-envelope` | E01-REQ-82..89 | E01-INV-4, E01-INV-1 | — |
| `e01-s09-journal-okr` | E01-REQ-90..97, E01-REQ-102..104 | INV-7, INV-6, E01-INV-5 | OKR-1 (E01-REQ-96), OKR-4 (E01-REQ-97, E01-REQ-104) |

Непокрытых требований нет: диапазоны `01..97` непрерывны и без пересечений, а решения 2026-12-10 добавили `E01-REQ-98..101` в `s04`, `E01-REQ-102..104` в `s09` и `E01-REQ-105..107` в `s06`; каждый новый номер привязан явно. Каждый связывающий инвариант эпика закреплён за историей: `INV-1` (s03, s05, s08), `INV-2` (s01, s02, s05), `INV-5` (s06, s07), `INV-6` (s04, s09), `INV-7` (s09), `INV-11` (s07), `INV-12` (s04), `INV-13` (s06), `E01-INV-1` (s01, s08), `E01-INV-2` (s01, s02), `E01-INV-3` (s04), `E01-INV-4` (s08), `E01-INV-5` (s09).

Определения готовности, которые София переносит в истории: история закрыта, когда её REQ проходят на своём уровне проверки (`jvm` или `device` из таблицы компонентов), `gradlew.bat test` и `gradlew.bat lint` зелёные через wrapper, новых литеральных версий вне каталога нет, в `:protocol` нет запрещённых импортов и нет журнала, а для `device`-историй в PR приложен вывод `adb` с обоих телефонов и файлы журналов обеих сторон, сведённые по `sessionId`.

## Open questions

Открытых вопросов нет: все шесть вопросов контракта закрыты решениями владельца продукта 2026-12-10.

| ID | Что решали | Решение |
|---|---|---|
| E01-OQ-1 | Где едет доказательство пары, если `hello` ровно 19 байт | Новый кадр `pair_proof` (`0x32`): bulk, payload 28 байт — `sessionId` 4, `nonce` 8, tag 16; один раз на сессию сразу после `hello`; поток закрыт до подтверждения; `hello` остаётся 19 байт (E01-REQ-98..101) |
| E01-OQ-2 | Где живут метки `companion` для `OKR-4` | `SessionJournal` на обоих устройствах, один формат, локальная запись, сводка по `sessionId`; `OKR-4` меряется по `first_frame` из журнала `companion`; в `:protocol` журнала нет (E01-REQ-102..104, `E01-INV-5`) |
| E01-OQ-3 | Одиннадцать или двенадцать типов | Тринадцать: двенадцать плюс `pair_proof` (`0x32`); PRD обновлён |
| E01-OQ-4 | Сколько поездок доказывают `OKR-1` | 20 поездок — та же выборка, что и 20 холодных стартов `OKR-4`; один свод по обоим OKR (E01-REQ-96) |
| E01-OQ-5 | Кто заканчивает поездку до `E02` | Действие «Закончить поездку» в уведомлении foreground-сервиса `primary`: шлёт `ride_control(end)` и гасит поток; экран `E02` не расширяется (E01-REQ-105..107) |
| E01-OQ-6 | Точные версии AndroidX и coroutines | Принято как ограничение: их пинит первая история, первая сборка требует сети для дистрибутива 9.8.1, `F-3` закрывается зелёным `G1` (`E01-AS-7`) |

## Assumptions

- **E01-AS-1 — `distributionSha256Sum` берётся с `services.gradle.org` в момент первой сборки** и прикладывается к PR вместе со строкой лога о загрузке дистрибутива (ADR-002).
- **E01-AS-2 — Первая сборка требует сети:** дистрибутива 9.8.1 нет в кэше, локальная проверка на 9.4.1 допустима, но зелёным гейтом не считается (ADR-002).
- **E01-AS-3 — Онбординг живёт в обоих приложениях:** сообщение о неподдерживаемом устройстве показывается и на `companion`, и на `primary`, по своему порогу API.
- **E01-AS-4 — У энергоконверта нет отдельного гейта в `E01`:** структурная проверка манифеста и `dumpsys` плюс эффект в `OKR-1`/`OKR-4` считаются достаточными, полноценный батарейный замер остаётся `G10` в `E02`, `E03`, `E06`.
- **E01-AS-5 — Девять историй — предложение, а не квота:** `s03` может слиться с `s02`, а `s09` — с `s06`, если София увидит в них один путь; покрытие REQ при этом не меняется.
- **E01-AS-6 — `stop`-состояние связи показывается текстом на карточке состояния,** а не отдельным экраном; конкретная вёрстка карточки — решение `E02` по месту, метка stale на значениях — тоже `E02` (`INV-8`, G4).
- **E01-AS-7 — Версии AndroidX и `kotlinx-coroutines` пинит первая история,** а сборка требует сети для дистрибутива Gradle 9.8.1; `F-3` закрывается фактом зелёного `G1`, отдельного решения по версиям не требуется (решение владельца 2026-12-10).
- **E01-AS-8 — Размер кадра в реестре считается с 4-байтным заголовком,** как у `ack` и `hello`: `pair_proof` — 32 байта при payload 28 байт, и он фрагментируется при `attPayload` меньше 32, на два чанка по `attPayload − 6` байт данных.
