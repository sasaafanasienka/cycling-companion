---
tracker_id: ""
type: epic
title: "Link and session"
parent: "initiative-velocompanion"
status: done
covers: ["E01", "CAP-1", "CAP-2", "INIT-01", "R37", "R38", "R39", "R40", "R41", "R42", "R43", "R44", "R45", "R46", "R47", "R48", "R49", "R50", "R51", "R52"]
okrs: ["OKR-1", "OKR-4"]
invariants: ["INV-1", "INV-2", "INV-5", "INV-6", "INV-7", "INV-11", "INV-12", "INV-13", "INV-20", "E01-INV-1", "E01-INV-2", "E01-INV-3", "E01-INV-4", "E01-INV-5"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/", "_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md"]
after: []
refined: true
risk: high
---

<!-- Refined epic: Description, Outcome, OKRs, Invariants, 109 EARS Requirements (107 из контракта + 108..109 ADR-015), Story Coverage Matrix на одиннадцать историй, Done when, Boundaries, References, Notes. Полная проза — в prd-epic companion. -->

# E01 — Link and session

## Description

Первый эпик инициативы: он кладёт Gradle-wrapper, три модуля (`:primary`, `:companion`, `:protocol`) и схему кадров v1, сопряжение по PIN с шифрованным линком, онбординг доступа и автоподключение. Когда эпик сделан, `companion` после перезапуска обоих приложений подключается сам, показывает состояние связи и заряд `primary` и получает кадры не реже 1 Гц; при выключенном BLE райдер видит объяснимое состояние, а не пустой экран. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md) и решения [архитектурного хребта](../../../arch-velocompanion/arch-velocompanion.md).

## Outcome

Райдер один раз сопрягает два телефона и дальше видит на руле живые данные первого устройства без ручных переподключений; доля таких поездок — не ниже 80% (OKR-1), первый кадр — не позже 8 с от старта сессии (OKR-4).

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-1 | Доля поездок без ручного переподключения, % | нет продукта | 80% | 92% | 98% | журнал сессии: события reconnect на поездку | e01-s05-auto-connect (первый срез), e01-s09-journal-okr (замер, E01-REQ-96) |
| OKR-4 | Время от запуска сессии до первого кадра на `companion`, с | нет продукта | 8 | 4 | 2 | 20 холодных стартов в журнале сессии | e01-s08-telemetry-stream (первый кадр), e01-s09-journal-okr (замер, E01-REQ-97, E01-REQ-104) |

## Invariants

- **INV-1 — BLE-only link:** The system shall carry every frame between the primary and the companion over one BLE GATT connection.
- **INV-2 — Versioned frames:** WHEN either device receives a frame, the system shall discard the frame without a schema version from `:protocol`.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-6 — Local only:** The system shall keep ride data, notification content, and settings on the two devices.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.
- **INV-11 — Android floor:** IF a device runs below API 26 (companion) or API 29 (primary), THEN onboarding shall stop with an unsupported-device message.
- **INV-12 — Encrypted link:** The system shall encrypt the BLE link between the primary and the companion before the first frame.
- **INV-13 — Primary owns ride metrics:** The companion shall take speed, distance, and session time from the primary.
- **E01-INV-1 — Wrapper only:** The build shall run only through `gradlew.bat` and never through a bare `gradle`.
- **E01-INV-2 — Contract purity:** `:protocol` shall not import `android.*`, `androidx.*`, loggers, I/O, clocks or randomness sources.
- **E01-INV-3 — No per-frame AEAD:** `:protocol` shall expose no per-frame cipher and no application-level frame encryption.
- **E01-INV-4 — No restricted battery permission:** The build shall not declare the restricted permission `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or its request action.
- **E01-INV-5 — Journal outside the contract:** `:protocol` shall contain no journal format, writer or file access.
- **INV-20 — One pairing ceremony:** The system shall not run a second pairing ceremony beside the Android system bond.

## Requirements

Сто девять требований эпика: `E01-REQ-01..107` перенесены дословно из [контракта](prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md), `E01-REQ-108..109` добавлены решением ADR-015 от 2026-12-16; номера выданы один раз и не перенумеровываются. `E01-REQ-17` расширено ADR-015 до одиннадцати типов (десять v2.0 плюс `ride_session` в v2.1). Нормативные раскладки кадров, реестр одиннадцати типов, 18 golden-векторов G2 и таблица «JVM против двух телефонов» живут в контракте и ADR-015, здесь — только сами требования.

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

### Каталог кадров v2

- **E01-REQ-16 — Version byte:** WHEN `:protocol` encodes a frame, it shall write the schema version into byte 0 as major and minor nibbles.
- **E01-REQ-17 — Eleven types:** `protocol/SCHEMA-v2.md` shall define exactly eleven frame types with the registry type bytes (the ten v2.0 types plus `ride_session` `0x22`, ADR-015).
- **E01-REQ-18 — Telemetry size:** `:protocol` shall encode every `telemetry` frame in exactly 20 bytes.
- **E01-REQ-19 — Position size:** `:protocol` shall encode every `position` frame in exactly 20 bytes.
- **E01-REQ-20 — Small frames:** `:protocol` shall cap `ack`, `hello`, `time_sync`, `media_command` and `ride_control` at 20 bytes.
- **E01-REQ-21 — Message ceiling:** `:protocol` shall reject every frame or assembled message longer than 180 bytes.
- **E01-REQ-22 — Bulk fragmentation:** WHEN a bulk message exceeds the negotiated ATT payload, `:protocol` shall split it into chunks of `attPayload − 6` bytes.
- **E01-REQ-23 — Fragment identity:** `:protocol` shall mark every fragment of one message with a shared `messageId` and an increasing `fragmentIndex`.
- **E01-REQ-24 — Reassembly key:** WHEN a fragment arrives, the receiver shall assemble fragments by frame type and `messageId`.
- **E01-REQ-25 — Fragment timeout:** IF a fragmented message waits 400 ms without its next fragment, THEN the receiver shall discard the whole message.
- **E01-REQ-26 — No partial payload:** IF a message stays incomplete, THEN the companion shall not render any part of that message.
- **E01-REQ-27 — Unknown type:** WHEN the receiver decodes an unknown type, it shall return `UnknownType` and increment the `unknown_type` counter.
- **E01-REQ-28 — Unknown major:** WHEN the receiver decodes an unknown major version, it shall discard the frame and send at most one `hello` per 5 s.
- **E01-REQ-29 — Missing version:** IF byte 0 is outside `0x2x`, THEN the receiver shall discard the frame before any business logic runs.
- **E01-REQ-30 — Version mismatch:** IF the version ranges do not overlap, THEN the companion shall show the version-mismatch state and keep the ride screen reachable.
- **E01-REQ-31 — Malformed input:** WHEN the receiver decodes malformed bytes, it shall return a `DecodeResult` value and never throw into the GATT callback.
- **E01-REQ-32 — Oversize frame:** WHEN a frame is longer than its declared maximum, the receiver shall discard it and increment the `oversize` counter.
- **E01-REQ-33 — UTF-8 truncation:** WHEN `:protocol` truncates a bulk string, it shall cut at a character boundary.

### Транспортный шов и очередь

- **E01-REQ-34 — Transport seam:** Both applications shall reach the link only through the `FrameTransport` interface.
- **E01-REQ-35 — Loopback:** WHEN a test runs without devices, the applications shall use `LoopbackFrameTransport` with configurable delay, loss and duplicates.
- **E01-REQ-36 — Control priority:** WHILE the queue holds a CONTROL frame, the sender shall transmit it before any STREAM frame.
- **E01-REQ-37 — Stream coalescing:** WHILE two frames of the same STREAM type wait, the sender shall keep only the newest.
- **E01-REQ-38 — Event throttle:** The sender shall transmit at most one EVENT message per 500 ms.
- **E01-REQ-39 — Event overflow:** WHEN the EVENT queue holds five messages, the sender shall overwrite the oldest entry with the newest update.
- **E01-REQ-40 — Stream expiry:** IF a STREAM frame waits longer than 2 s, THEN the sender shall drop it.

### Сопряжение и шифрование

Требования `E01-REQ-43..51` (PIN-церемония) и `E01-REQ-98..101` (`pair_proof`) удалены 2026-12-14 решением OQ-14: церемонию проводит Android. Номера не переиспользуются, вместо них здесь стоят требования PRD `R37..R52` дословно.

- **E01-REQ-41 — Protected characteristics:** The primary shall declare every payload characteristic with `PERMISSION_READ_ENCRYPTED_MITM` and `PERMISSION_WRITE_ENCRYPTED_MITM`.
- **E01-REQ-42 — Discovery characteristic:** The primary shall expose the version characteristic without encryption and with public constants only.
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
- **E01-REQ-81 — Order:** The onboarding shall request every permission before it shows the ride screen.

### Энергоконверт

- **E01-REQ-82 — Primary service:** The primary shall run `RideSessionService` as a foreground service with type `connectedDevice|location`.
- **E01-REQ-83 — Companion service:** The companion shall run `CompanionLinkService` as a foreground service with type `connectedDevice`.
- **E01-REQ-84 — No dataSync:** Neither application shall declare the `dataSync` foreground service type.
- **E01-REQ-85 — Wakelock budget:** WHEN the primary takes a wakelock, it shall use `PARTIAL` with a timeout of 10 s or less and a `try/finally` release.
- **E01-REQ-86 — No companion wakelock:** The companion shall not take a wakelock.
- **E01-REQ-87 — Battery setting screen:** WHEN onboarding reaches the battery step, the system shall open `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`.
- **E01-REQ-88 — Ongoing notification:** WHILE a service runs, its notification shall stay ongoing on an `IMPORTANCE_LOW` channel.
- **E01-REQ-89 — Vendor text only:** The onboarding shall explain the vendor battery settings as text, without any bypass.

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
- **E01-REQ-108 — Ride session announcement:** WHEN a ride session starts or a live link returns mid-ride, the primary shall send `ride_session` carrying the current 64-bit `sessionId` before any telemetry.
- **E01-REQ-109 — Companion adopts the session id:** WHEN the companion receives `ride_session`, it shall tag every ride journal line with that 64-bit `sessionId` and never derive one itself.

## Story Coverage Matrix

Одиннадцать историй с протокольной миграцией `e01-s10-protocol-v2` и кадром `e01-s11-ride-session-frame`, порядок сборки — порядок строк. Каждая история закрывает свой срез требований и не повторяет чужой: `covers` в [tickets.toml](tickets/tickets.toml) перечисляет те же номера поимённо, непокрытых требований нет. Старые редакции `e01-s04-pairing` и `e01-s05-link-session` заменены 2026-12-14 (OQ-14).

| Story | Chunky Vertical Slice | Requirements Covered | Binding Invariants | OKRs Moved | Gate / Level |
| --- | --- | --- | --- | --- | --- |
| [e01-s01-foundation](tickets/story-e01-s01-foundation.md) | Оболочка сборки: wrapper 9.8.1, каталог версий, `build-logic`, три пустых модуля; `assembleDebug`, `test` и `lint` зелёные, F-3 закрыт фактом | E01-REQ-01..15 | E01-INV-1, E01-INV-2, INV-2 | — | G1 / jvm |
| [e01-s02-frame-contract](tickets/story-e01-s02-frame-contract.md) | Формат кадра и кодек: заголовок, 20 байт, bulk-фрагментация 400 мс, границы длин, неизвестные тип и major | E01-REQ-18..33 | INV-2, E01-INV-2 | — | G2 / jvm |
| [e01-s10-protocol-v2](tickets/story-e01-s10-protocol-v2.md) | Схема major 2: три кадра сопряжения удалены, десять типов, `SCHEMA-v2.md`, 17 golden-векторов | E01-REQ-16, E01-REQ-17, R37, R38 | INV-2, INV-20, E01-INV-3 | — | G2 / jvm |
| [e01-s03-transport-queue](tickets/story-e01-s03-transport-queue.md) | Транспортный шов, loopback и очередь: CONTROL обгоняет STREAM, STREAM коалесцируется, EVENT троттлится | E01-REQ-34..40 | INV-1 | — | G1 / jvm |
| [e01-s04-system-pairing](tickets/story-e01-s04-system-pairing.md) | Системное сопряжение и одно нажатие «Подключиться»: поиск с прогрессом, найденное устройство на `primary`, `createBond()`, проверка идентичности по адресу и `deviceId` | E01-REQ-41, E01-REQ-42, R37..R50 | INV-12, INV-6, INV-20, E01-INV-3 | — | G3 / both |
| [e01-s05-auto-connect](tickets/story-e01-s05-auto-connect.md) | Автоподключение после сопряжения: `autoConnect`, расписание 1/2/4/8/15 с с джиттером, скан-резерв, состояние связи, `hello` и `time_sync` | E01-REQ-52..62, R51, R52 | INV-1, INV-2, INV-20 | OKR-1 (первый срез) | OKR-1 / both |
| [e01-s06-onboarding](tickets/story-e01-s06-onboarding.md) | Онбординг доступа и явные состояния отказа; экран поездки достижим при любом отказе | E01-REQ-70..79, E01-REQ-81 | INV-5, INV-11 | — | OKR-4 / both |
| [e01-s07-energy-envelope](tickets/story-e01-s07-energy-envelope.md) | Два foreground-сервиса с правильными типами, wakelock ≤ 10 с только на `primary`, экран батареи | E01-REQ-82..89 | E01-INV-4, E01-INV-1 | — | OKR-1 / both |
| [e01-s08-telemetry-stream](tickets/story-e01-s08-telemetry-stream.md) | Поток `telemetry` и `position` 1 Гц, дубль после реконнекта, «Закончить поездку» в уведомлении и стоп потока | E01-REQ-63..69, E01-REQ-105..107 | INV-13, INV-5 | — | OKR-4 / both |
| [e01-s11-ride-session-frame](tickets/story-e01-s11-ride-session-frame.md) | Кадр `ride_session` (`0x22`) в схеме v2.1: `primary` объявляет 64-битный `sessionId` поездки до первого `telemetry` и на каждом новом `Live`; реестр 11 типов, 18 golden-векторов | E01-REQ-17, E01-REQ-108 | INV-2, INV-20, E01-INV-3 | — | G2 / jvm |
| [e01-s09-journal-okr](tickets/story-e01-s09-journal-okr.md) | Журналы на обоих устройствах и замер `OKR-1`/`OKR-4` на одной выборке 20 поездок и 20 холодных стартов | E01-REQ-90..97, E01-REQ-102..104, E01-REQ-109 | INV-7, INV-6, E01-INV-5 | OKR-1, OKR-4 (замер) | OKR-1 / both |

## Scope from the PRD

Требования, которые эпик обязан закрыть (детализированы в `Requirements` выше как `E01-REQ-*` и `R37..R52`): R1 (пара запоминается и переподключение без действий), R2 (автопереподключение при разрыве), R3 (состояние связи и возраст последнего кадра), R4 (кадры не реже 1 Гц), R5 (кадр телеметрии ≤ 20 байт), R7 (`primary` останавливает поток по концу поездки), R37..R52 (системное сопряжение и автоподключение).

Решения и ограничения, на которые эпик опирается: OQ-14 и INV-20 (единственная церемония — системный bond Android; PIN, окно и счётчик попыток отменены 2026-12-14, OQ-9 и A-1 отменены), A-2 (одна пара и один велосипед на сессию), A-4 (кадр ≤ 20 байт под MTU по умолчанию), OQ-12 и C-1 (исключение из оптимизации батареи только переходом в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, без `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), OQ-6 и INV-11 (`minSdk` 26 / 29), C-3 и AGENTS.md (доступ к уведомлениям — special access, `requestPermissions` для него не существует), AD-5 и решение 2026-12-14 (схема major 2, десять типов, `SCHEMA-v2.md`), ADR-015 от 2026-12-16 (v2.1: одиннадцатый тип `ride_session`, 18 векторов, `hello` 2.0..2.1).

## Done when

- G1: `gradlew.bat assembleDebug`, `gradlew.bat test` и `gradlew.bat lint` зелёные, сборка только через wrapper (ADR-002).
- G2: `:protocol:test` проходит 18 обязательных golden-векторов схемы major 2 (17 v2.0 с первым байтом `0x20` плюс `ride_session` v2.1 с `0x21`), реестр из одиннадцати типов, round-trip и границы длин, включая неизвестный тип и неизвестную версию; `SCHEMA-v2.md` — канонический реестр v2.1 (ADR-003, ADR-004, ADR-005, ADR-015).
- G3: на двух устройствах до bond запись в характеристики кадров и подписка `CCCD` отклоняются ОС, после bond принимаются; «Подключиться» на `primary` находит руль и показывает имя и адрес, тап открывает системный диалог passkey на обоих; приложенческого экрана с PIN нет; чужой адрес или `hello` с чужим `deviceId` даёт `ack(5 peer-identity-mismatch)`; повторное подключение после перезагрузки — без диалогов (ADR-006, INV-12, INV-20).
- OKR-4 «Passable» 8 с и хотя бы «Good» 4 с на 20 холодных стартах стенда A-8; OKR-1 ≥ 80% поездок без ручного переподключения по журналу сессии; выборка одна — 20 поездок и 20 холодных стартов (AD-10, AD-14).
- R3, R4 и R7 подтверждены журналом: состояние связи и возраст кадра видны, `telemetry` приходит не реже 1 Гц на 30-минутной поездке, а «Закончить поездку» из уведомления `primary` останавливает поток и закрывает `sessionId` в обоих журналах.
- INV-5 подтверждён экраном: при отказе в BLE-разрешениях и при отсутствии special access райдер видит явное состояние, а экран поездки остаётся достижимым.

## Boundaries

- Non-goal: показ показателей и профилей — это E02; эпик отвечает за доставку кадров, а не за их вёрстку.
- Non-goal: экранная кнопка конца поездки на `companion`; действие «Закончить поездку» живёт в уведомлении `primary`, и экран E02 этим эпиком не расширяется (решение 2026-12-10).
- Non-goal: карта (E03), уведомления в центральной сцене (E04), пульт плеера (E05), интернет на `companion` (E06).
- Non-goal: запись истории поездок, облако и аккаунт; данные и ключи не покидают два устройства (INV-6).
- Non-goal: per-frame AEAD и полный PAKE (SPAKE2); шифрование даёт системный bond, отдельного ключа и тега приложения нет (ADR-006, INV-20).
- Non-goal: приложенческая церемония сопряжения — PIN, окно на пять минут, счётчик отказов, `pair_request`/`pair_reply`/`pair_proof`, `pairingKey`; отменена 2026-12-14 (OQ-14, R37, R38, INV-20).
- Touch point: Android BLE GATT и системный bonding — ОС владеет стеком, эпик объявляет права характеристики и не обходит их кодом.
- Touch point: Gradle wrapper, `gradle/libs.versions.toml`, три модуля и `build-logic` — кладёт этот эпик, остальные только потребляют (ADR-001, ADR-002).
- Touch point: `:protocol` и `protocol/SCHEMA-v2.md` — канонический реестр кадров принадлежит эпику; правки дальше идут новыми типами (AD-5).
- Touch point: `SessionJournal` на обоих устройствах и формат строки журнала — единственный источник чисел для OKR; журналы сводятся по `sessionId`, в `:protocol` журнала нет, кладёт эпик (AD-14).

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md, sections Requirements, Chunky story slice map, Instrumentation
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E01: Link and session
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session (R37..R52)
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Invariants (INV-20), section Deferred decisions and risks (OQ-14, отменённые OQ-9 и A-1)
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-1..AD-6, AD-10, AD-11, AD-14, Frame catalog v2, Автоподключение, Операционный конверт (G1..G3)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md, sections Decision, Verification
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- policy — AGENTS.md, sections Policy, Running and verifying, Corrections verified against the architecture spine

## Notes

- Inception: 2026-12-09 — контракт эпика записан в [prd-epic-e01-link-and-session](prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md): двенадцать составляющих (C-1..C-12) с требованием PRD, инвариантом, ADR и гейтом у каждой, 107 требований EARS (`E01-REQ-01..107`), девять историй и матрица покрытия 100%. Первая история — `e01-s01-foundation` (wrapper 9.8.1, `settings.gradle.kts`, каталог версий, `build-logic`, три пустых модуля); она же снимает F-3.
- Update: 2026-12-10 — контракт переведён в `final`, открытых вопросов нет: шесть вопросов закрыты решениями владельца продукта, требования `E01-REQ-98..107` стоят в своих разделах, матрица покрытия обновлена.
- Decision: 2026-12-10 — доказательство пары вынесено из `hello` в отдельный кадр `pair_proof` (тип `0x32`): bulk, payload 28 байт — `sessionId` 4, `nonce` 8, tag 16; один раз на сессию сразу после `hello`, поток не открывается до подтверждения, `hello` остаётся 19 байт (E01-REQ-98..101).
- Decision: 2026-12-10 — `SessionJournal` есть на обоих устройствах, формат один, запись локальная, файлы сводятся по `sessionId`; `OKR-4` меряется по метке `first_frame` из журнала `companion`, в `:protocol` журнала нет (E01-REQ-102..104).
- Decision: 2026-12-10 — реестр v1 содержит тринадцать типов: двенадцать прежних плюс `pair_proof` `0x32`; PRD обновлён в Epic map, E01, и в его перечне кадров.
- Decision: 2026-12-10 — выборка замера одна на оба OKR: 20 поездок и 20 холодных стартов (E01-REQ-96, E01-REQ-97).
- Decision: 2026-12-10 — «Закончить поездку» живёт в уведомлении foreground-сервиса `primary` и шлёт `ride_control(end)`; R7 проверяется внутри E01 без ожидания E02, экран E02 не расширяется (E01-REQ-105..107).
- Decision: 2026-12-09 — E01 идёт первым и без зависимостей: он кладёт wrapper, три модуля и схему кадров v1, без него остальные эпики не начинаются (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — главный риск эпика — BLE и агрессивное энергосбережение на старых Android, поэтому проверка идёт на стенде A-8, а не на эмуляторе (решение A-8, ADR-010).
- Accepted limitation: матрица инструментов на первой сборке (F-3) — дистрибутив Gradle 9.8.1 скачивается первой сборкой, точные версии AndroidX и `kotlinx-coroutines` пинит первая история; F-3 закрывается фактом зелёного G1 (решение владельца 2026-12-10).
- Assumption: риск взят как high, пока не нарезаны истории: без рабочей связки не проверяется ни один другой эпик.
- Decision: 2026-12-10 — контракт эпика принят (adopted) в этот тикет: `E01-REQ-01..107` перенесены в `Requirements` дословно, пять собственных инвариантов `E01-INV-1..5` добавлены в `Invariants`, контракт стоит в `companions:`. Прогон контракта больше не числится в `unadopted_runs`, `refined: true` сохранён.
- Decision: 2026-12-10 — девять историй нарезаны в [tickets.toml](tickets/tickets.toml) с `id` 1..9 и подробно расписаны в `tickets/story-*.md`; покрытие 107 требований полное, без пересечений. Слияний и делений нет: `s03` не сливается с `s02`, потому что очередь и транспорт обязаны жить в приложениях, а `:protocol` запрещает I/O, корутины и `Flow` (`E01-INV-2`, AD-3); `s09` не сливается с `s08`, потому что замер `OKR-1`/`OKR-4` требует полного жизненного цикла сессии и выборки 20 поездок и 20 холодных стартов.
- Decision: 2026-12-14 — церемония сопряжения отменена: единственная церемония — системный bond Android, приложение проверяет идентичность по адресу и `hello.deviceId` (OQ-14, INV-20, R37..R52). PIN, окно на 5 минут, счётчик отказов, `pair_request`/`pair_reply`/`pair_proof`, `pairingKey` и счётчик `sessionId` удалены. Требования `E01-REQ-43..51`, `E01-REQ-80` и `E01-REQ-98..101` сняты и не переиспользуются; вместо них в `Requirements` стоят `R37..R52` дословно.
- Decision: 2026-12-14 — схема `:protocol` переведена в major 2 (первый байт `0x20`): десять типов вместо тринадцати, три кадра сопряжения удалены, `SCHEMA-v2.md` — канонический реестр, 17 обязательных golden-векторов. Миграция выделена отдельной историей `e01-s10-protocol-v2`, которая идёт сразу после `e01-s02` и до сопряжения.
- Decision: 2026-12-14 — истории `e01-s04-pairing` и `e01-s05-link-session` переписаны, а не дополнены: `e01-s04-system-pairing` (системное сопряжение, одно нажатие, поиск с прогрессом, найденное устройство на `primary`, `createBond()`, идентичность) и `e01-s05-auto-connect` (автоподключение и восстановление после сопряжения). Старые планы сборки остаются записью отменённой редакции и на приёмку не опираются.
- Assumption: контракт `prd-epic` в `companions:` остаётся в редакции 2026-12-10 и описывает отменённую PIN-церемонию; этим проходом он не переписан и требует re-derive до следующего refine. Эпик сейчас читает PRD `R37..R52` и ADR-006 редакции 2026-12-14.
- Decision: 2026-12-10 — порядок трёх историй изменён относительно нумерации контракта: `e01-s06-onboarding` → `e01-s07-energy-envelope` → `e01-s08-telemetry-stream`. Причина — зависимость, а не вкус: «Закончить поездку» живёт в уведомлении foreground-сервиса (`E01-REQ-105..107`), тип сервиса и бюджет wakelock объявляет энергоконверт (`E01-REQ-82..89`), а экран батареи — шаг онбординга (`E01-REQ-87`). Срезы остались те же три, изменилось только их место в цепочке.
- Status: 2026-12-10 — истории нарезаны и подробно расписаны, ни одна не начата; план-файла у эпика нет, поэтому поле `status` не заводится и `refined: true` остаётся.
- Decision: 2026-12-16 — вопрос источника общего per-ride `sessionId` после удаления `pair_proof` решён ADR-015: `primary` генерирует случайный 64-битный `sessionId` на старте поездки и объявляет его новым CONTROL-кадром `ride_session` (`0x22`, схема v2.1, 12 байт) до первого `telemetry` и перед дублем на каждом новом `Live`; `companion` принимает его для журнала и никогда не выводит сам. Следствие: `E01-REQ-17` расширено до одиннадцати типов, добавлены `E01-REQ-108/109`, G2 — 18 векторов, `hello` объявляет диапазон 2.0..2.1; новая история `e01-s11-ride-session-frame` (id 14) строится до `e01-s09-journal-okr`, которая теперь ждёт её (`after: [7, 8, 14]`, `covers` включает `E01-REQ-109`).
- Decision: 2026-12-17 — владелец закончил стендовые проверки и подтвердил закрытие E01 на текущем уровне доказательств. Оставшиеся проверки приняты открытыми, а не пройденными: 20-поездочный сэмпл OKR-1/OKR-4 (1.9), полный 30-минутный журнальный прогон R3/R4/R7 (включая End-ride), живой экран отказа прав (INV-5) и непройденные пункты стенда 1.7. Ретроспектива не запускалась.
- Decision: 2026-12-17 — два найденных на двухтелефонном стенде блокера — потеря целых BLE-кадров на приёме (bulk-реассемблер отбрасывал `not a fragment`) и отсутствие session `hello`, когда личность подтвердилась после link-live, — исправлены и выпущены в 0.5.1 (PR #48). После установки 0.5.1 на двух телефонах проверены `hello` 2.1, `ride_session`, `telemetry`, `time_sync`, `first_frame`/`draw`. `1.13` остаётся отдельным черновиком в `backlog/` и в закрытие не входит. Известные открытые наблюдения (ручной Connect после Bluetooth-off, новый `sessionId` вместо продолжения поездки, потеря системной пары при обновлении поверх активной связи) записаны в [stand-checks.md](../../stand-checks.md) и проверенными не считаются.
- Decision: 2026-12-17 — после чистой перепаровки на 0.6.0 открыты два новых P1 bug-тикета: [15 — телеметрия и time_sync замирают на живом линке](tickets/bug-ride-telemetry-and-time-sync-freeze-while-the-link-is-live.md) и [16 — автоподключение ломается после смены RPA у пира](tickets/bug-auto-connect-fails-after-the-peer-rpa-changes.md). Эпик возвращён в `in-progress`, потому что под ним снова есть открытая работа; закрытые истории и принятые открытые стендовые пункты не переоткрываются. Стендовые факты и ссылки на evidence — в [stand-checks.md](../../stand-checks.md) и bug-тикетах.
- Decision: 2026-12-18 — владелец закрыл bug 15 и bug 16 на текущем уровне доказательств по стенду на fixes-сборке 0.6.0 (versionCode 17, debug; PR #60/#61, `main` `e277c2d`); E01 снова `done`. **Bug 15 PASS:** свежая live-сессия `b558418c08634661`, 300 с мониторинга (20:37:44Z–20:43:10Z): `draw` 24→337 (~1/с), `time_sync` 4→15 (~30 с), `link_state=live`, GATT/foreground живы, EATT/GATT ошибок 0; после окна связка жила ещё >12 минут (draw=625/time_sync=25), замирания на 151 с нет; уведомления после повторного `allow_listener` дошли (notifIds 1/3/5/7) при идущих draw/time_sync. **Bug 16 PASS** по миграции 2→3, identity-autoConnect (logcat: `connect(auto:true)` к identity-адресу) и восстановлению без «Забыть пару»/re-pair (после BT off/on + relaunch и после чистой перезагрузки/разблокировки). **Принятое открытое ограничение:** фактическая смена RPA не воспроизведена — LE/RPA-адреса оставались прежними 25+ минут live, после BT off/on, перезапусков и reboot; BUG-01/BUG-02 в части смены RPA не считаются пройденными, нужен отдельный способ/стенд для ротации RPA. Evidence: [summary](tickets/evidence/2026-12-18-bug15-16/summary.md), [stability checkpoints](tickets/evidence/2026-12-18-bug15-16/stability-checkpoints.txt), [identity](tickets/evidence/2026-12-18-bug15-16/identity-evidence.txt), [RPA rotation](tickets/evidence/2026-12-18-bug15-16/rpa-rotation/summary.md). Отдельные наблюдения: после `adb install -r` система отвязала `PrimaryNotificationListener` до повторного `allow_listener` (special access оставался; после выдачи Live listeners=11); после reboot `primary` требовал PIN, пользователь разблокировал — это не дефект приложения. Закрытые истории и принятые ранее открытые пункты не переписываются.
