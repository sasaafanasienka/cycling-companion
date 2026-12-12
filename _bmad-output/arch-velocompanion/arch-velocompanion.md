---
title: "Velocompanion — архитектурный хребет инициативы"
template: arch-spine
label: "Architecture Spine"
version: 1.0.0
status: draft
created: 2026-12-09
updated: 2026-12-11
sources:
  - _bmad-output/prd-velocompanion/prd-velocompanion.md
  - docs/product-concept.md
  - AGENTS.md
  - _bmad/config.toml
companions:
  - adr/ADR-001-modules-and-pure-protocol.md
  - adr/ADR-002-toolchain-and-wrapper.md
  - adr/ADR-003-protocol-purity-contract.md
  - adr/ADR-004-frame-format-and-20-byte-budget.md
  - adr/ADR-005-versioning-and-unknown-frames.md
  - adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - adr/ADR-007-primary-owns-ride-metrics.md
  - adr/ADR-008-media-session-bound-to-notification.md
  - adr/ADR-009-notification-zone-payload.md
  - adr/ADR-010-energy-and-foreground-services.md
  - adr/ADR-011-api-floor-and-guarded-paths.md
  - adr/ADR-012-tethering-is-os-owned.md
  - adr/ADR-013-map-tiles-over-own-http.md
  - adr/ADR-014-di-state-and-test-seams.md
---

# Velocompanion — архитектурный хребет инициативы

Документ уровня инициативы: он задаёт то, что два независимо собранных эпика могли бы сделать несовместимо, и молчит о том, что решает эпик. Читают: Sofia при нарезке историй E01..E06, разработчик E01 (он же кладёт wrapper и модули), затем E02..E06. Входы — [PRD инициативы](../prd-velocompanion/prd-velocompanion.md) (12 решений A-1..A-12, 11 решений OQ-1..OQ-11, 17 инвариантов, 29 требований), [концепция продукта](../../docs/product-concept.md), [правила репозитория](../../AGENTS.md).

Документ отвечает на десять обязательных вопросов инициативы: модули и сборка, кадры, шифрование, GPS, медиасессии, энергия, minSdk, тетеринг, центральная сцена и уведомления, сквозные вещи. Каждое неочевидное решение оформлено как `AD-n` с правилом и запретом, полное обоснование — в ADR рядом (`adr/ADR-0nn-*.md`). Решения владельца продукта и правки PRD/AGENTS.md учтены: расхождения сведены в [Contradictions and resolutions](#contradictions-and-resolutions), допущения — в [Assumptions](#assumptions). Матрица инструментов подтверждена первой собранной историей E01 (F-3 закрыт, ADR-002 приведён к фактам 2026-12-10). Два вопроса остаются открытыми и снимаются стендом, а не текстом: поведение BLE-PAN на старых прошивках (F-2) и поведение медиа-уведомлений сторонних плееров (F-4). Поэтому статус документа — `draft`, а контракт возврата — `partial`.

## Table of Contents

- [Context and inherited invariants](#context-and-inherited-invariants)
- [Coupling radar](#coupling-radar)
- [Design paradigm and boundaries](#design-paradigm-and-boundaries)
- [Invariants and decisions](#invariants-and-decisions)
- [Frame catalog v1](#frame-catalog-v1)
- [Consistency conventions](#consistency-conventions)
- [Stack](#stack)
- [Structural seed and operations](#structural-seed-and-operations)
- [Contract index](#contract-index)
- [Capability map](#capability-map)
- [Explicitly deferred decisions](#explicitly-deferred-decisions)
- [Contradictions and resolutions](#contradictions-and-resolutions)
- [Assumptions](#assumptions)
- [Open questions](#open-questions)

## Context and inherited invariants

Наследуется без переоткрытия:

| Что | Где | Как используется здесь |
|---|---|---|
| OKR-1 (поездки без ручного переподключения: 80 / 92 / 98 %) | PRD, Objective 1 | AD-10, AD-14: автопереподключение и журнал сессии как единственный источник замера |
| OKR-2 (p95 от сэмпла до отрисовки: 2000 / 1000 / 500 мс) | PRD | AD-4, AD-7: кадр телеметрии несёт `sampledAt`; AD-5: `time_sync` |
| OKR-3 (4 / 6 / 8 ч с включённым экраном, раскладка поездки, тетеринг включён) | PRD | AD-10, AD-12, AD-13 задают весь энергетический конверт |
| OKR-4 (старт до первого кадра: 8 / 4 / 2 с) | PRD | AD-6, AD-10: порядок онбординга, `autoConnect`, отсутствие скан-циклов |
| OKR-5 (p95 команда с руля → применение: 500 / 300 / 150 мс) | PRD | AD-8: путь `tap → GATT write no-response → TransportControls` |
| OKR-6 (p95 уведомление → показ: 3 / 2 / 1 с) | PRD | AD-9: фильтр на `primary`, один кадр на событие |
| INV-1, INV-2, INV-3, INV-4, INV-5, INV-6, INV-7, INV-8, INV-9, INV-10, INV-11, INV-12, INV-13, INV-14, INV-15, INV-16, INV-17 | PRD | Каждый `AD-n` ниже проверен против них; нарушений не найдено, две формулировки PRD требуют уточнения — см. [контракт противоречий](#open-questions) |
| A-1..A-12, OQ-1..OQ-11 | PRD | Считаются решёнными; новое решение не может их отменить молча |
| `minSdk` 26 / 29, BLE-only, имена primary/companion, без телеметрии, без аудио между устройствами | AGENTS.md | AD-2, AD-10, AD-11, AD-14 |

Общие существительные (Ride session, Device link, Telemetry frame, Ride metric, GPS source, Screen profile, Notification event, Media session, Tethering, Map tile, Pairing record) берутся из PRD дословно; ни один `AD-n` не вводит второго имени для того же понятия.

## Coupling radar

Проход по всем `Saved for this epic` из PRD. Выделены только сквозные сигналы — то, что пересекает больше одного эпика и потому не может быть решено внутри эпика.

| Сигнал из PRD | Сквозной шаблон | Где закрыт |
|---|---|---|
| E01: схема `:protocol` v1, пять типов кадров в PRD (в реестре v1 — тринадцать), ≤20 байт | Формат кадра, версия, реестр типов | AD-4, AD-5, [Frame catalog](#frame-catalog-v1) |
| E01: PIN в онбординге, ключи не покидают два устройства | Рукопожатие и долговременный Pairing record | AD-6 |
| E01: foreground service на обоих, исключение из оптимизации батареи | Энергетический конверт и типы сервисов | AD-10 |
| E01: онбординг разрешений и состояния отказа | Матрица разрешений и деградаций | AD-11, [Consistency conventions](#consistency-conventions) |
| E02: stale через 3 с, одна раскладка и центральная сцена, контраст 7:1 | Политика свежести и правило «экран не блокируется» | AD-7, AD-10 |
| E02/E03: позиция только с `primary`, резерв только в режиме `minimal-fallback` | Владение метриками и изоляция источников | AD-7 |
| E03: векторную карту `companion` тянет сам | Шов style-источника, кэш, вес APK, GPU-риск на старом железе | AD-13 |
| E04: один жилец центральной сцены, 3 с или 8 с для звонка, фильтр только на `primary` | Конвейер уведомлений «фильтр → кадр → сцена» и приоритет сцены | AD-9 |
| E05: одна карточка на активное медиа-уведомление | Селектор сессии без списка | AD-8 |
| E06: BLE-тетеринг, «приложение только просит» | Владение сетью ОС, детект и деградация | AD-12 |
| E01..E06: замеры OKR без телеметрии | Локальный журнал сессии | AD-14 |
| E01..E06: тестирование без двух устройств | Транспортный шов и fake | AD-14 |

## Design paradigm and boundaries

**Парадигма.** Один владелец истины на устройство, однонаправленные кадры, никакой синхронизации состояния. `primary` — источник (поездка, метрики, уведомления, медиасессии); `companion` — рендерер и пульт, который не считает и не хранит ничего, кроме собственного экранного состояния. Общий контракт — единственный модуль, который знают оба, и он не знает ничего. Это не «два приложения с общим API», а «два приложения и словарь между ними»: любое состояние, которое понадобилось обеим сторонам, обязано быть либо в словаре (кадр), либо на одной стороне. Третьего пути нет — иначе появится вторая правда и INV-13/INV-15 развалятся.

Отсюда три границы, которые держат всю конструкцию:

1. **Граница байтов.** `:protocol` — единственное место, где существует кадр. В приложениях нет ни одного `ByteArray` с семантикой кадра: только `Frame` и `FramePayload` из `:protocol`. Характеристика принимает и отдаёт `Frame`, кодирование и раскодирование — в `:protocol`.
2. **Граница владения.** Метрики поездки, уведомления, медиасессии, сеть — `primary`. Раскладка и центральная сцена, карта, пульт — `companion`. Связь принадлежит обоим, но состоянием связи владеет `companion` (он клиент), а `primary` лишь отдаёт факт подписки.
3. **Граница платформы.** Все обращения к API, которых нет на `minSdk`, живут в пакете `platform/` каждого приложения и выходят наружу как возможность (`Capability`) или `Compat`-вызов, а не как `if (SDK_INT >= 33)` в фиче.

| Слой | `:primary` | `:companion` | `:protocol` |
|---|---|---|---|
| Платформа | GATT-сервер, `NotificationListenerService`, `MediaSessionManager`, `FusedLocation`/`LocationManager`, `ConnectivityManager`, FGS | GATT-клиент, `LocationManager` (резерв), MapLibre + HTTP за стилем, FGS | нет платформы |
| Приложение | сессия поездки, расчёт метрик, фильтр уведомлений, медиа-бридж, реконнект | экран, раскладка и центральная сцена, карта, пульт, реконнект | — |
| Контракт | `Frame`, `FrameCodec`, `Version`, `Crypto` | то же | владелец |

Вероятностных компонентов (LLM, RAG, ML, статистических классификаторов) в системе нет ни в одном эпике: все решения детерминированы, поэтому раздел о границах AI не применим и не заводится. Это осознанно: фильтр уведомлений — это правила пользователя, а не модель.

```mermaid
flowchart TB
  subgraph P[":primary (app, minSdk 29)"]
    GPS[LocationSource]
    MET[RideSession + Metrics]
    NOTIF[NotificationBridge]
    MEDIA[MediaBridge]
    NET[NetworkProbe]
    SESS[RideSessionService FGS]
    GATT[GattServer + LinkSupervisor]
    JRN[SessionJournal]
  end
  subgraph X[":protocol (pure Kotlin JVM)"]
    FR[Frame + FrameCodec]
    VER[Version + Negotiation]
    CR[Crypto primitives]
  end
  subgraph C[":companion (app, minSdk 26)"]
    CLI[GattClient + LinkSupervisor]
    ST[RideState + CenterStage]
    MAP[MapScreen + MapStyleSource]
    ZONE[NotificationZone]
    REM[MediaRemote]
    FB[OwnFixSource fallback]
    CG[CachedTiles]
  end
  GPS --> MET --> GATT
  NOTIF --> GATT
  MEDIA --> GATT
  SESS --> MET
  MET --> JRN
  NET --> JRN
  GATT --> FR
  FR --> VER
  FR --> CR
  FR --> CLI
  CLI --> ST
  CLI --> ZONE
  CLI --> REM
  CLI --> FB
  ST --> MAP
  MAP --> CG
  MAP -->|HTTP, not :protocol| TILES[(tile server)]
  REM -->|media_command| GATT
```

Стрелка `MAP → tile server` нарисована намеренно вне `:protocol`: INV-16 запрещает тайлы на проводе, и диаграмма это фиксирует.

## Invariants and decisions

Нумерация `AD-1`..`AD-14` принадлежит этому документу; `ADR-0nn` — файлы-обоснования рядом. Ни один `AD-n` не отменяет решение PRD; где PRD требует уточнения, это сказано в тексте и в [Open questions](#open-questions).

### AD-1 — Three Gradle modules, two apps, one pure-Kotlin contract

- **Binds:** `E01` (создаёт), `E02`..`E06` (живут в нём).
- **Prevents:** третий модуль «на всякий случай», Android-типы в контракте, второй способ сериализации кадра, зависимость `:primary` ↔ `:companion`.
- **Rule:** сборка состоит ровно из трёх включаемых модулей: `:primary` — `com.android.application`, `:companion` — `com.android.application`, `:protocol` — `org.jetbrains.kotlin.jvm`. `:primary` и `:companion` не зависят друг от друга и не зависят от `:protocol` через `api`; оба видят его как `implementation`. Любой четвёртый модуль вводится только новым `AD-n`.
- **Why:** `:protocol` как JVM-модуль компилируется и тестируется без Android SDK и без эмулятора — это единственный способ прогнать кодек и криптографию в обычном `test`, а не в instrumented-тесте на двух телефонах.

Полное обоснование: [ADR-001](adr/ADR-001-modules-and-pure-protocol.md).

### AD-2 — Pinned toolchain, wrapper from the first story

- **Binds:** `E01`.
- **Prevents:** «у меня собирается, у тебя нет», второй источник версий Kotlin, сборка голым `gradle`, расхождение `minSdk` между приложениями, зависимость, которая молча требует `compileSdk` 37.
- **Rule:** wrapper Gradle 9.8.1 (`distributionSha256Sum=dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`; хеш `gradle-wrapper.jar` сверен отдельно), AGP 9.4.1 с флагами `android.builtInKotlin=false` и `android.newDsl=false`, Kotlin 2.5.0, плагин Compose 2.5.0, Compose BOM **2026.06.01** (Compose 1.11.4, material3 1.4.0, `minCompileSdk=35` — самый новый BOM, чьи метаданные проверены против 36), `core-ktx` **1.18.0**, `activity-compose` **1.13.0**, JDK 17 (`jvmToolchain(17)`, резолвится foojay 1.0.0 из `settings.gradle.kts`), Build-Tools **36.0.0**, `compileSdk`/`targetSdk` **36**, `minSdk` 26 (`:companion`) и 29 (`:primary`). Версии живут в `gradle/libs.versions.toml` — на 2026-12-10 там всё, что реально подключено (единственное исключение — foojay в `settings.gradle.kts`, см. выше); в `build.gradle.kts` нет ни одной литеральной версии. Остальные пины закрепляет та история, которая подключает зависимость: корутины — s03, настройки (DataStore) — s09, MapLibre — E03; до этого их в каталоге нет. Сборка идёт только через `gradlew`/`gradlew.bat`. **Правило `compileSdk`: 36 держится до отдельного решения; зависимость с `minCompileSdk=37` в AAR-метаданных не берётся.** Оба флага AGP deprecated и уходят в AGP 10 вместе с legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`) — переход на встроенный Kotlin с переездом `:protocol` на KGP от AGP делается отдельным ADR, а не правкой каталога.
- **Why:** Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17 и поддерживает максимум API 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)). Тройка 9.8.1 / 9.4.1 / 2.5.0 — единственная, что попадает в «полностью поддерживаемый» прямоугольник всех трёх. BOM 2026.12.00 и `core-ktx` 1.19.x требуют `compileSdk` 37, поэтому стек подрезан под 36, а не наоборот: владелец продукта 2026-12-10 выбрал реальность вместо гонки за версией. Пара флагов AGP сохраняет KGP 2.5.0 единственным компилятором: встроенный путь принёс бы KGP 2.2.10 и два компилятора в одной сборке.

Полное обоснование, флаги, план выхода на AGP 10 и проверяемая сумма wrapper'а: [ADR-002](adr/ADR-002-toolchain-and-wrapper.md).

### AD-3 — `:protocol` purity contract

- **Binds:** `all`.
- **Prevents:** `android.*` в контракте, чтение часов внутри кодека, логирование из кодека, тест, который нельзя запустить без телефона.
- **Rule:** в `:protocol` запрещены: любые `android.*` и `androidx.*`, файловый и сетевой ввод-вывод, доступ к системе (часы, `Random` без инъекции, `Build`), логирование, `kotlinx.serialization` и любой рефлексивный сериализатор, `suspend`-функции и корутины. Разрешены: `kotlin-stdlib`, `java.nio.ByteBuffer`, `java.security`, `javax.crypto`, `java.util.zip` — всё есть и на JVM, и на Android 26+. Все функции — чистые; время, случайность и байты приходят аргументами и возвращаются значениями.
- **Why:** контракт, который нельзя случайно «улучшить» платформой, остаётся стабильным между двумя приложениями с разными `minSdk`. Плюс это делает `:protocol:test` единственным местом, где проверяется совместимость версий кадров, без устройств.

Полное обоснование: [ADR-003](adr/ADR-003-protocol-purity-contract.md).

### AD-4 — Frame is a 4-byte header plus a bounded payload; telemetry is exactly 20 bytes

- **Binds:** `E01`, `E02`, `E05`, `E06`.
- **Prevents:** кадр «на 300 байт, разберёмся на MTU 517», второй формат для телеметрии, рост кадра без решения, зависимость от поднятого MTU.
- **Rule:** кадр — `[version:1][type:1][seq:1][flags:1][payload:0..N]`, little-endian. `telemetry` и `position` — ровно 20 байт и не зависят от MTU. `media_command`, `ack`, `ride_control`, `hello`, `time_sync` — до 20 байт. Кадры `notification`, `media_metadata`, `icon`, `pair_request`, `pair_reply`, `pair_proof` — «bulk»: передаются целиком, если согласованный ATT payload ≥ их длины, иначе режутся на кадры по 20 байт, из которых 6 служебных (4 общего заголовка + 2 фрагментных), то есть 14 байт данных при MTU 23. Ни один кадр не превышает 180 байт.
- **Why:** R5 ограничивает телеметрию 20 байтами (A-4 — «под MTU по умолчанию», то есть ATT payload 20 при MTU 23). Именно 20 байт, а не «примерно», — это ровно бюджет: 4 заголовка + скорость 2 + дистанция 4 + время 4 + `sampledAt` 4 + заряд 1 + статус 1.

Полное обоснование и раскладки: [ADR-004](adr/ADR-004-frame-format-and-20-byte-budget.md), [Frame catalog v1](#frame-catalog-v1).

### AD-5 — Version lives in every frame; unknown type is ignored, unknown major is negotiated

- **Binds:** `E01`, `all`.
- **Prevents:** падение на неизвестном кадре, «тихая» смена семантики поля, вторая версия протокола в одном кадре, разные представления о совместимости у двух приложений.
- **Rule:** `version` — старший ниббл major, младший minor (`0x10` = 1.0). В пределах major 1 разрешено только добавлять новые типы и новые биты в `flags`; переиспользовать байт, менять масштаб поля или длину фиксированного кадра запрещено. Отсюда правило: **новый смысл — новый тип, а не выросший старый**. Именно поэтому доказательство пары живёт в отдельном кадре `pair_proof` (`0x32`), а `hello` остаётся ровно 19 байт. Получатель обязан: неизвестный `type` — отбросить и посчитать; неизвестный старший minor — принять, игнорируя незнакомые биты `flags`; неизвестный major — отбросить кадр и не более одного раза в 5 с отправить `hello` с диапазоном поддерживаемых версий. Если диапазоны не пересекаются, `companion` показывает явное состояние «версии несовместимы» и не блокирует экран поездки (INV-5, INV-9). Кадр без распознанной версии не доходит до бизнес-логики: `FrameCodec.decode` возвращает `UnsupportedVersion`/`UnknownType`, а не бросает исключение в GATT-callback. `pair_proof` — обязательный кадр v1.0, и v1.0 ещё не выпущен, поэтому это не расширение версии, а часть первой схемы; после выпуска такой же обязательный тип потребовал бы повышения minor и явного правила «обязательный тип, которого нет у пира, — это состояние несовместимости, а не тихий простой».
- **Why:** INV-2 требует отбросить кадр без версии; «без версии» и «версия не наша» — один и тот же код решения, поэтому проверка структурная, а не договорная.

Полное обоснование: [ADR-005](adr/ADR-005-versioning-and-unknown-frames.md).

### AD-6 — Encryption is the BLE link, not each frame; the PIN binds the pairing, not the byte stream

- **Binds:** `E01`, `all`.
- **Prevents:** per-frame AES-GCM, который не влезает в 20 байт; PIN, который «где-то проверяется» без вывода ключа; ключи в SharedPreferences в открытом виде; второй PIN (системный и приложенческий), который пользователь не отличит.
- **Rule:** конфиденциальность и целостность провода даёт LE Secure Connections с bond на уровне ОС: характеристики кадров объявлены с `PERMISSION_READ_ENCRYPTED_MITM` / `PERMISSION_WRITE_ENCRYPTED_MITM`, поэтому ОС отказывает в доступе до шифрования — обойти это кодом нельзя (INV-12 выполняется структурно). Поверх связи `:protocol` выполняет рукопожатие: `pair_request`/`pair_reply` несут одноразовые ECDH-ключи P-256, а PIN участвует в выводе долговременного `pairingKey = HKDF-SHA256(ecdhShared ‖ PBKDF2-HMAC-SHA256(pin, salt), salt = deviceIdPrimary ‖ deviceIdCompanion, info = "velocompanion/pair/v1")`. `pairingKey` хранится обёрнутым ключом Android Keystore (`AndroidKeyStore`, AES/GCM, non-exportable) на обоих устройствах и никогда не покидает их (INV-6). Повторные сессии PIN не спрашивают: после `hello` `companion` отправляет отдельный кадр `pair_proof` (`0x32`, payload `[sessionId:u32][nonce:8][tag:16]`, `tag` — усечённый HMAC-SHA256 долговременного `pairingKey`), и `primary` открывает поток только после успешной проверки (R1 «pair once», INV-12). Проверки идут строго по порядку: сначала идентичность пира (адрес из линка и `deviceId` из `hello` совпадают с записью пары, иначе `ack(7 peer-identity-mismatch)`), затем `tag` за постоянное время (`ack(5)` при неверном), и только потом `sessionId`: `>` — принять и сохранить, `==` — идемпотентно переотправить `ack(0)` без инвалидации (восстановление после потерянного `ack`), `<` — `ack(6 replay)` и инвалидация пары. Три отказа (тег, `<`, чужой пир) в открытом окне сопряжения закрывают окно; идемпотентный повтор отказом не считается. **Требование к реализации:** при существующей записи `companion` пинит скан к `peerAddress` из записи и не подключается к первому найденному сервису; при отсутствии записи (первое сопряжение) — прежнее поведение, выбор из найденных устройств. Per-frame AEAD не применяется.
- **Why:** 20-байтный кадр телеметрии физически не может нести 16-байтный GCM-тег (12 байт полезной нагрузки + 16 тега = 28 > 20), а урезанный 4-байтный тег добавил бы эфирное время, не добавив модели угроз поверх уже аутентифицированного SC-канала. PIN при этом не декоративен: он входит в вывод долговременного ключа, а не в сравнение строк, и его перебор невозможен офлайн — обмен идёт внутри зашифрованной SC-связи.
- **Граница minSdk 26:** доступно без guarded path — `KeyPairGenerator("EC")` с `secp256r1`, `KeyAgreement("ECDH")`, `Mac("HmacSHA256")`, `Cipher("AES/GCM/NoPadding")`, `SecretKeyFactory("PBKDF2WithHmacSHA256")` (именно с API 26), `AndroidKeyStore`. Guarded: `setIsStrongBoxBacked` (API 28+, необязателен), `KeyProperties.SECURITY_LEVEL` (API 34+, только для журнала). HKDF реализуется в `:protocol` на HMAC — `KDF`-API не нужен и не guarded.

Полное обоснование: [ADR-006](adr/ADR-006-link-encryption-and-pin-bound-pairing.md).

### AD-7 — `primary` owns ride metrics; position is a separate frame; fallback never becomes a metric; the fallback mode never switches itself

- **Binds:** `E02`, `E03`, `E06`.
- **Prevents:** скорость, посчитанная на `companion`; склейка двух источников позиции; автоматическое включение `minimal-fallback`; «прыжок» карты при возврате связи.
- **Rule:** скорость, дистанция и время сессии считаются только на `primary` и приходят в `telemetry`; `companion` их только отображает. Средняя скорость на `companion` — это `distance / elapsed` из принятых кадров, максимум — максимум принятых мгновенных скоростей; оба значения помечены как производные от данных `primary` (это агрегация отображения, а не измерение). Позиция приходит отдельным кадром `position` 1 Гц. Пока связи нет, `companion` показывает собственную позицию только в **режиме деградации `minimal-fallback`** и только как позицию: скорость, время и дистанция остаются помеченными stale, из собственного фикса не выводятся (INV-14, INV-15). Режим не включается автоматически ни при потере связи, ни при её возврате: это состояние райдера, а не сети. `companion` показывает неблокирующую полосу «связи нет · N с» с одной кнопкой «Минимальный + свой GPS»; нажатие включает режим, повторное — выключает.
- **Why:** INV-13/INV-15 запрещают смешивание источников, а автовключение режима сделало бы резервный фикс видимым всегда — то есть превратило бы резерв в основной источник. Полоса вместо диалога держит INV-9; отдельного «профиля экрана» больше нет (R8: одна раскладка плюс настройки райдера), поэтому `minimal-fallback` — именно режим деградации, а не профиль.

Полное обоснование, включая гистерезис и правила «без прыжка»: [ADR-007](adr/ADR-007-primary-owns-ride-metrics.md).

### AD-8 — The media remote controls the session that owns the active media notification, and owns one center-stage slot

- **Binds:** `E05`.
- **Prevents:** список сессий в UI, «выбранный плеер» в настройках, `MediaController` на `companion`, `MediaSessionManager.getActiveSessions` как способ показать варианты, исчезновение плеера от паузы, второй блок плеера рядом с уведомлением.
- **Rule:** `primary` держит `NotificationListenerService` и на каждое медиа-уведомление берёт `Notification.EXTRA_MEDIA_SESSION` → `MediaSession.Token` → `MediaController(context, token)`; контроллер валидируется по `packageName == sbn.packageName` и удерживается открытым с `Callback` до `onSessionDestroyed`. Это единственный «активный» контроллер; `companion` о нём знает только через `media_metadata` и посылает `media_command`, который `primary` применяет через `TransportControls`. `getActiveSessions(listenerComponent)` разрешён только как резолвер контроллера для пакета того же уведомления, когда токен отсутствует, и никогда не влияет на UI. **Видимость определяется активностью сессии, а не воспроизведением:** пока сессия жива, плеер на экране в одной из двух форм — полная карточка или полоска `media-strip`; через 8 с без касания полная карточка сворачивается в полоску (R35), касание полоски разворачивает её на 8 с (R36), пауза меняет только иконку кнопки (R34). Полоска — не жилец центральной сцены: она живёт вместе с метриками и скрывается, когда сцену занимает полноразмерная карточка. Плеер уходит с экрана только при уничтожении сессии или снятии медиа-уведомления; нет сессии — состояние «нет активного плеера» по запросу (R29), кнопки неактивны. Данные для обеих форм — подмножество `media_metadata` (`title`, `artist`, `state`), нового кадра нет.
- **Why:** R28 и INV-17 формулируют одно и то же требование с двух сторон: сессия выбирается не пользователем, а активным уведомлением. Токен из уведомления — единственный публичный способ узнать «ту самую» сессию, не показывая список. R34..R36 и INV-18 добавляют второе измерение: у сцены один слот, поэтому плеер и уведомление не соседствуют, а уступают друг другу целиком.

Полное обоснование, включая задержку, формы и деградацию без доступа: [ADR-008](adr/ADR-008-media-session-bound-to-notification.md).

### AD-9 — The center stage carries one notification at a time: a verdict, a short text and a cached app icon — nothing else

- **Binds:** `E04`.
- **Prevents:** передачу `Notification` целиком, `EXTRA_MESSAGES`, `contentIntent`, `largeIcon`, контактов и картинок; фильтрацию на `companion`; настройку фильтра с руля; отмену уведомления с руля; два элемента в центральной сцене.
- **Rule:** отдельной «зоны уведомлений» нет — уведомление занимает **центральную сцену**, где одновременно стоит ровно один элемент (INV-18): приоритет `call` → `notification`/`missed_call` → `media` → `metrics`, проигравший скрывается целиком. Сцена налезает на полосу карты не больше 27% её высоты и никогда не закрывает точку положения и атрибуцию (INV-19, R14). Фильтр (все приложения / только звонки / избранные) применяется на `primary` до отправки: отфильтрованное не пересекает границу устройств вовсе; на `companion` фильтр **только для чтения** — значение берётся из `verdict` последнего дошедшего кадра, переключателей нет, кадра настроек в v1 нет и не будет (R17). В кадр попадают: тип события (`posted`, `updated`, `removed`, `missed_call`, `call`), вердикт фильтра, `notifId`, `iconId`, отправитель (≤ 20 байт UTF-8) и текст (≤ 96 байт UTF-8), обрезанный по границе code point. Иконка приложения один раз на пакет передаётся кадром `icon` как монохромный битмап 16×16 (32 байта) с `packageDigest`; `companion` кэширует по `(packageDigest, iconId)`, а при отсутствии рисует глиф — первую букву **отправителя** (он есть всегда), при пустом отправителе нейтральный колокол; из `packageDigest` букву не построить. Карточка держится 3 с (R16), следующая встаёт на её место, глубина очереди 5, переполнение — «+N ещё»; пропущенный звонок — 8 с и затем чип в статус-строке (R18, R32). Верхний уровень приоритета (`call`, 900) опирается на аддитивное значение `event = call` (5), добавленное 2026-12-11: раскладка кадра не меняется, major не растёт (AD-5), а читатель, не знающий значения, трактует его как `posted` и показывает карточку на 800 — деградация безопасная. `primary` выставляет `call` только при `category == CATEGORY_CALL` **и** подтверждении (`AudioManager.mode == MODE_RINGTONE` или `fullScreenIntent != null`); при неопределённости остаётся `posted`. `companion` использует `call` только для приоритета 900 и ничего из него не выводит: ни ответа, ни сброса, ни длительности. Пропущенный звонок определяется по категории уведомления (`Notification.CATEGORY_MISSED_CALL`), без `READ_CALL_LOG`. Кадров, отменяющих уведомление на `primary`, в реестре нет: свайп на `companion` локальный (A-5, R19).
- **Why:** INV-4/INV-18/INV-19 — одно правило раскладки: уведомление живёт только в сцене, в сцене никогда не два элемента, сцена не съедает карту. Из этого следует, что `notification`, `icon` и `media_metadata` конкурируют за один слот с приоритетом, а не раскладываются по разным местам — именно поэтому сцена однослотовая в архитектуре, а не только в вёрстке. Минимизация полезной нагрузки решает приватность, эфир (127 байт вместо килобайтов) и предсказуемость (≤ 3 с на p95).

Полное обоснование, включая предел текста (149 байт при потолке 180) и глиф: [ADR-009](adr/ADR-009-notification-zone-payload.md).

### AD-10 — Energy envelope: one foreground service per app, two types, no dataSync, no long wakelocks

- **Binds:** `E01`, `E02`, `E06`.
- **Prevents:** `dataSync`, `PARTIAL_WAKE_LOCK` без таймаута, `SCREEN_BRIGHT_WAKE_LOCK`, непрерывный скан BLE, постоянно включённый GNSS на `companion`.
- **Rule:**

| Что | `primary` | `companion` |
|---|---|---|
| Сервис | `RideSessionService`, FGS | `CompanionLinkService`, FGS |
| `foregroundServiceType` | `connectedDevice|location` | `connectedDevice` (плюс `location` только пока активен резервный фикс) |
| Разрешения FGS (API 34+) | `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_LOCATION` | `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `FOREGROUND_SERVICE_LOCATION` (guarded) |
| Уведомление сервиса | ongoing, канал `LOW`, состояние поездки и связи, **действие «Закончить поездку»** | ongoing, канал `LOW`, связь и заряд |
| Wakelock | `PARTIAL` ≤ 10 с только на: сброс журнала, серию медиа-команд, рукопожатие | не берётся |
| Экран | — | `FLAG_KEEP_SCREEN_ON` на экране поездки, яркость из настроек |
| Doze | FGS держит сессию; исключение запрашивается переходом в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` не объявляется (решение владельца продукта 2026-12-09) | то же |
| BLE | `requestMtu(247)` один раз, `CONNECTION_PRIORITY_BALANCED` | `autoConnect=true` + `requestConnectionPriority(BALANCED)`; скан только как резерв (окно 10 с раз в 60 с) |
| GNSS | `HIGH_ACCURACY`, интервал 1000 мс, `minUpdateInterval` 500 мс | выключен, кроме режима `minimal-fallback` при отсутствии связи |
| Карта | — | рисуется всегда, полоса 30% (R33); без сети — явное «нет карты» (A-7); 15 fps при движении, 5 fps в покое, стоп при выключенном экране |

`dataSync` не используется нигде: с Android 15 этот тип ограничен 6 часами в сутки и вызывает `Service.onTimeout`, а поездка в 6 часов — целевой сценарий OKR-3 ([поведение Android 15](https://developer.android.com/about/versions/15/behavior-changes-15#datasync-timeout)).

**Орган конца поездки в E01.** Кнопка «закончить» появляется только в E02, но R7 требует остановки потока уже в E01. Поэтому `RideSessionService` несёт в своём уведомлении действие «Закончить поездку»: нажатие останавливает поток `telemetry`/`position` на `primary` (R7) и отправляет `ride_control(action=4 end)` на `companion`, чтобы тот очистил живые значения (R6) и не показывал их как stale. Это действие в уведомлении, а не экран: вёрстка E02 его не касается и не обязана его дублировать. Энергоконверт не меняется — новых разрешений, типов сервиса и wakelock'ов не появляется.
- **Why:** бюджет OKR-3 — 4–6 часов с включённым экраном. При батарее 3000 мА·ч (≈ 11,4 Вт·ч) типичный сценарий даёт ≈ 1,7 Вт (6,7 ч), худший — ≈ 2,6 Вт (4,4 ч). Экран 5–5,5″ на 70 % яркости — уже 1,0–1,3 Вт. Значит «Passable» (4 ч) держится даже в худшем случае, а «Good» (6 ч) — только в типичном: отсюда 1 Гц кадры, балансный интервал соединения, выключенный GNSS на `companion`, карта без перерисовки в простое и векторная карта с отдельным замером (AD-13).

Полное обоснование: [ADR-010](adr/ADR-010-energy-and-foreground-services.md).

### AD-11 — One API-floor façade; `SDK_INT` lives only in `platform/`

- **Binds:** `all`.
- **Prevents:** `if (Build.VERSION.SDK_INT >= 33)` в каждом ViewModel, «забыл гард» на API 26, четыре разных способа спросить одно разрешение.
- **Rule:** `Build.VERSION.SDK_INT` и `Build.VERSION_CODES` разрешены только в файлах пакета `platform/` своего приложения. Наружу `platform/` отдаёт: `PlatformCapabilities` (флаги возможностей), `PermissionGateway` (запрос и состояние), `ServiceCompat.startForeground`-обёртку, `NotificationCompat`-билдер, `PendingIntent`-фабрику (`FLAG_IMMUTABLE` всегда). Фича видит `Capability.Granted/Denied(reason)/Unavailable` и не знает, на какой версии она живёт. Границы: 26 — база (`companion`, без гардов), 28 — StrongBox (необязательно), 29 — `startForeground(..., type)`, scoped storage (`primary` база), 31 — runtime `BLUETOOTH_*`, обязательный `FLAG_IMMUTABLE`, 33 — `POST_NOTIFICATIONS`, 34 — обязательный `foregroundServiceType` и permissions, 35 — edge-to-edge по умолчанию, лимит `dataSync`, 36 — целевая.
- **Why:** INV-11 требует остановить онбординг на устройстве ниже порога; если версия размазана по коду, порог проверяется в десяти местах и один раз обязательно неправильно. Один фасад — один тест.

Полное обоснование: [ADR-011](adr/ADR-011-api-floor-and-guarded-paths.md).

### AD-12 — Tethering belongs to the OS and the user; the app only detects and guides

- **Binds:** `E06`, `E03`.
- **Prevents:** `BluetoothPan`/`TetheringManager` через рефлексию, программное включение точки доступа, IPC по Wi-Fi, «тихое» включение тетеринга.
- **Rule:** приложение не вызывает непубличные API (включая `BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN`) и не поднимает хотспот (R26). Оно делает три вещи: (1) определяет состояние сети через `ConnectivityManager.registerDefaultNetworkCallback` и `NetworkCapabilities` (`TRANSPORT_BLUETOOTH`, `TRANSPORT_WIFI`, `NET_CAPABILITY_VALIDATED`); (2) показывает карточку настройки с переходом в `Settings.ACTION_TETHER_SETTINGS` на `primary` и текстовой инструкцией на `companion`; (3) отображает явные состояния `Unknown / Off / Up / NoUpstream / Dropped` и деградирует карту в «нет карты» (A-7, INV-5). `primary` не передаёт тайлы и не проксирует HTTP: сеть приходит на сетевом уровне, тайлы идут по сети `companion` (R27, INV-16).
- **Why:** в публичном SDK Android нет API, чтобы поднять BLE-тетеринг или инициировать PANU-подключение; `BluetoothPan` и `TetheringManager` — `@hide`/`@SystemApi`. Любой обход — рефлексия в непубличные интерфейсы, что ломается на обновлении и запрещено политикой Play. Значит R25 («выбирает тетеринг первым») выполняется как «предпочитает и объясняет», а не как «включает».

Открытый риск, который кодом не закрывается: поднимается ли PANU на старых прошивках без приложения — [Open questions](#open-questions), F-2. Формулировка R25 («выбирает тетеринг первым») приводится к «предпочитает и объясняет» отдельной правкой PRD; архитектура от этого не меняется (C-2 закрыт внешней правкой). Полное обоснование: [ADR-012](adr/ADR-012-tethering-is-os-owned.md).

### AD-13 — Vector map on MapLibre Native, fetched by the companion's own HTTP

- **Binds:** `E03`, `E06`.
- **Prevents:** тайлы в `:protocol`, ключ провайдера в git, карта, которая вечно грузится при отсутствии сети, «серый экран» вместо явного состояния, `WebView` с веб-картой на старом телефоне.
- **Rule:** рендерер — **MapLibre Native Android** (`org.maplibre.gl:android-sdk` 13.8.0), только в `:companion`. Стиль передаётся **style URL**, а не слоями в коде: шов — `MapStyleSource` (`styleUrl`, `attribution`, `requiresKey`, `cacheLimitMb` = 200) и `MapStyleConfig`, который выбирает dev-источник или prod-источник. Для разработки и тестов — публичный демо-стиль MapLibre (`https://demotiles.maplibre.org/style.json`, проверен 2026-12-09: без ключа и регистрации, векторный источник, но это карта стран и границ, а не улиц — годится для рендера, жестов и позиционирования, не для городской навигации; аттрибуция обязательна). Для продукта — keyed style URL из `local.properties`/окружения в `BuildConfig`, в репозиторий не попадает; провайдер пока не назван (F-1 сужен, не закрыт). Сеть — только своя, на `companion` (R27): не более 2 параллельных запросов, `Cache-Control` уважается, кэш тайлов и глифов — дисковый LRU 200 МБ, при отсутствии сети только кэш, состояния `Ready / NoNetwork / NoKey / QuotaExceeded / NoTile` с последним сохранённым кадром (A-7, INV-5). Аттрибуция видна всегда.
- **Вес и риск.** Закладываем AAR ≈ 17,9 МБ со всеми ABI; при ABI-split ожидается ≤ 6 МБ прироста к APK на один ABI (arm64-v8a, armeabi-v7a), проверка — `apkanalyzer` в первой истории E03. Векторный рендер идёт на GPU, а `companion` — телефон 2017–2019 (AS-6): если замер в E03 не даёт 15 fps при движении или вклад карты превышает 0,45 Вт, включается **резервный растровый слой** (тот же `MapStyleSource`/`TileCache`, растровый источник в style URL) — это резерв с измеримым триггером, а не изначальный план.
- **Why:** INV-16 запрещает тайлы на проводе, R27 требует собственный HTTP, а владелец продукта 2026-12-09 выбрал векторную карту на MapLibre (тот же класс, что `maplibre-gl` 4.7.1 в вебе). Style URL держит стиль данными, а не кодом: смена провайдера или откат на растр не трогают ни транспорт, ни кэш, ни состояния.

Полное обоснование: [ADR-013](adr/ADR-013-map-tiles-over-own-http.md).

### AD-14 — Manual DI, `StateFlow`, sealed degradation states, local journals on both devices, and a loopback transport

- **Binds:** `all`.
- **Prevents:** Hilt/KSP в первом эпике, `LiveData`, диалоги ошибок поверх поездки, тесты, для которых нужны два телефона, логи с текстом уведомлений.
- **Rule:** DI — ручной контейнер `AppGraph` на приложение (конструкторная инъекция, без аннотационных процессоров). Состояние — `StateFlow` из репозиториев в `ViewModel`, один `RideUiState` на экран, события — однонаправленные. Ошибки и деградации — `sealed interface Degradation` с явным состоянием на экране, без блокирующих диалогов (INV-9). Логирование — `SessionJournal` **на обоих устройствах**, формат один и тот же: строка `wall|mono|device|sessionId|event|k=v…`, кольцевой файл 3 × 2 МБ с ротацией, только метаданные (тип кадра, `seq`, задержки, состояния связи, счётчики отбросов), никогда текст уведомлений; выгрузка — вручную через share-intent (INV-7, A-8). Файлы двух устройств сводятся по `sessionId`, а время приводится к одним часам по событиям `time_sync`: без этого OKR-4 («первый кадр получен» — метка на `companion`) и OKR-5 (нажатие на `companion` против применения на `primary`) не измерить. Журнал не переезжает в `:protocol`: он делает I/O и читает часы, а модулю это запрещено (AD-3); вместо переноса держим одну спецификацию `docs/journal-format-v1.md` и общий golden-line тест в обоих модулях. Тестируемость — `FrameTransport` (`send(Frame)`, `incoming: Flow<Frame>`) с двумя реализациями: `BleFrameTransport` и `LoopbackFrameTransport` (два конца, задержка/потери/дубли), поэтому UI и репозитории тестируются без устройств. `:protocol` тестируется golden-векторами (hex-дампы кадров) в обычном `test`.
- **Why:** два приложения и три модуля — это меньше сорока биндингов; Hilt добавил бы KSP, версионную связку с Kotlin и время сборки, не решив ни одной задачи инициативы. Loopback-транспорт — единственный способ проверить stale, реконнект и очередь приоритетов в CI, где телефонов нет.

Полное обоснование: [ADR-014](adr/ADR-014-di-state-and-test-seams.md).

**Проверка решений по числовым OKR.** Ни одно решение не спорит с порогом; в таблице — арифметика, которая это подтверждает, и запас до «Passable».

| `AD-n` | Порог | Арифметика | Запас |
|---|---|---|---|
| AD-4 | OKR-2 p95 ≤ 2000 мс | кадр 20 байт = одна нотификация ≈ 1 интервал соединения (30–50 мс); ожидание тика ≤ 1000 мс; рендер ≤ 32 мс | ~1,1 с против 2 с |
| AD-5 | OKR-1 98 % без ручного переподключения | `hello` — один кадр 19 байт на переподключение, не более одного `hello` в 5 с | разрыв не добавляет шагов пользователю |
| AD-6 | OKR-4 ≤ 8/4/2 с; INV-12 | сопряжение — однократное, в холодный старт не входит; проверка пары — 1 обмен ≤ 100 мс | 1900 мс из 2000 свободны |
| AD-7 | OKR-2, INV-13..15 | 1 Гц + немедленный дубль `telemetry`/`position` при реконнекте; худший случай до первого значения ≈ 1 с | 2× до Passable |
| AD-8 | OKR-5 p95 ≤ 500 мс | UI 16 + очередь CONTROL 0 + интервал 50 + binder 40 + `ack` 50 ≈ 156 мс | 3× |
| AD-9 | OKR-6 p95 ≤ 3 с | ≤ 9 фрагментов подряд по 30–50 мс ≈ 0,3–0,5 с + callback (127-байтный `notification` при MTU 23) | 6× |
| AD-10 | OKR-3 4/6/8 ч | 11,4 Вт·ч: типично 1,7 Вт → 6,7 ч, худший случай 2,6 Вт → 4,4 ч | «Passable» в худшем случае, «Good» — в типичном |
| AD-12 | OKR-3 (замер с тетерингом) | PAN 0,2–0,4 Вт уже в бюджете AD-10 | бюджет не пересматривается |
| AD-13 | OKR-3, INV-16 | карта 0,2–0,45 Вт (вектор) уже в бюджете; замер и растровый резерв — в E03 | риск AS-6 с измеримым триггером |
| AD-14 | OKR-1..OKR-6 измеримы | журнал пишется на обоих устройствах; `sessionId` сводит файлы, `time_sync` приводит к одним часам | — |

## Frame catalog v1

Реестр — часть контракта `:protocol` (владелец E01). Раскладки ниже нормативны: смещение, тип, масштаб. Любое изменение — только новым типом (AD-5); длина фиксированного кадра не меняется никогда, поэтому новое поле — это новый тип, а не выросший старый.

Заметка о составе реестра. В PRD (E01, «Saved for this epic») перечислены пять типов: `telemetry`, `notification`, `media_command`, `media_metadata`, `ack`. Реестр v1 содержит **тринадцать**; перечисляю списком, чтобы не считать по тексту:

1. `telemetry` (`0x01`) — метрики поездки, R9, R13;
2. `position` (`0x02`) — позиция на карте, R11, R12;
3. `ack` (`0x03`) — подтверждение команд и рукопожатия;
4. `hello` (`0x04`) — версия, роль, возможности, R1, INV-2;
5. `time_sync` (`0x05`) — общие часы для OKR-2 и OKR-5, R3;
6. `notification` (`0x10`) — центральная сцена, R14–R19;
7. `icon` (`0x11`) — иконка приложения, R15;
8. `media_metadata` (`0x12`) — трек, исполнитель, плеер, R21, R22;
9. `media_command` (`0x20`) — play, pause, next, previous, R20;
10. `ride_control` (`0x21`) — старт, пауза, продолжение, конец, R6, R7;
11. `pair_request` (`0x30`) — PIN и одноразовый ключ, OQ-9;
12. `pair_reply` (`0x31`) — ответ и подтверждение ключа, OQ-9;
13. `pair_proof` (`0x32`) — доказательство пары на сессию, INV-12, R1.

Восемь типов добавлены к пяти из PRD: `position`, `hello`, `time_sync`, `ride_control`, `icon`, `pair_request`, `pair_reply`, `pair_proof`. Это уточнение перечня, а не отмена: ни одно требование не обойдено, ни одно решение PRD не пересмотрено. Если владелец продукта считает список из пяти закрытым, спор идёт о восьми типах, а не о схеме целиком.

`pair_proof` существует потому, что `hello` — фиксированные 19 байт без места под nonce и тег, а растить фиксированный кадр запрещено (AD-5). Доказательство пары — отдельный тип, а не поле в `hello`.

### Общий заголовок (4 байта, во всех кадрах)

| Смещение | Поле | Тип | Смысл |
|---|---|---|---|
| 0 | `version` | u8 | старший ниббл — major, младший — minor; v1.0 = `0x10` |
| 1 | `type` | u8 | тип кадра из реестра |
| 2 | `seq` | u8 | счётчик отправителя, инкремент на кадр, переполняется |
| 3 | `flags` | u8 | b0 `FRAGMENT_START` (**«этот кадр — фрагмент серии»**, ставится на каждом фрагменте), b1 `FRAGMENT_MORE` (дальше есть данные), b2 `ACK_REQUESTED`, b3 `RESPONSE`, b4 `TRUNCATED` (строковое поле урезано лимитом кадра), b5..b7 зарезервированы (читать как 0, писать 0) |

### Реестр типов

| Type | Имя | Направление | Размер | Частота |
|---|---|---|---|---|
| `0x01` | `telemetry` | primary → companion | ровно 20 | 1 Гц (R4) |
| `0x02` | `position` | primary → companion | ровно 20 | 1 Гц |
| `0x03` | `ack` | оба | 7 | на команду |
| `0x04` | `hello` | оба | 19 | подключение, смена версии |
| `0x05` | `time_sync` | companion → primary → companion | 12 | 30 с и при реконнекте |
| `0x10` | `notification` | primary → companion | bulk ≤ 180 | на событие |
| `0x11` | `icon` | primary → companion | bulk 40 | раз на пакет |
| `0x12` | `media_metadata` | primary → companion | bulk ≤ 180 | на изменение |
| `0x20` | `media_command` | companion → primary | 6 | на нажатие |
| `0x21` | `ride_control` | оба | 5 | на действие |
| `0x30` | `pair_request` | companion → primary | bulk 79 | один раз |
| `0x31` | `pair_reply` | primary → companion | bulk 78 | один раз |
| `0x32` | `pair_proof` | companion → primary | bulk 32 (payload 28) | один раз на сессию, сразу после `hello` |

### `telemetry` (0x01) — 20 байт

| Смещение | Поле | Тип | Масштаб |
|---|---|---|---|
| 4–5 | `speed` | u16 | 0,01 м/с (0…655,35 м/с) |
| 6–9 | `distance` | u32 | метры |
| 10–13 | `elapsed` | u32 | секунды движения (пауза не считается) |
| 14–17 | `sampledAt` | u32 | мс монотонных часов `primary` (переполнение ≈ 49,7 сут) |
| 18 | `batteryPrimary` | u8 | проценты, 255 = неизвестно |
| 19 | `status` | u8 | b0–b1 `gpsFix` (0 нет, 1 2D, 2 3D), b2 `gpsStale`, b3 `rideRunning`, b4–b7 зарезервированы |

Средняя и максимальная скорость в кадр не входят: средняя вычисляется как `distance / elapsed`, максимум — как максимум принятых `speed` (AD-7).

### `position` (0x02) — 20 байт

| Смещение | Поле | Тип | Масштаб |
|---|---|---|---|
| 4–7 | `lat` | i32 | 1e-7 градуса |
| 8–11 | `lon` | i32 | 1e-7 градуса |
| 12–13 | `speed` | u16 | 0,01 м/с |
| 14 | `accuracy` | u8 | дециметры (0…25,5 м) |
| 15 | `flags` | u8 | b0–b1 `fixQuality` (0 нет, 1 2D, 2 3D), b2 `ownFix` (фикс с `companion`), b3 `gapBefore` (перед этой точкой был разрыв) |
| 16–19 | `sampledAt` | u32 | мс |

Высота и курс в v1 не передаются: PRD не требует их ни одним требованием; появятся новым типом (E02/E03 при необходимости).

### Остальные кадры

| Кадр | Payload |
|---|---|
| `ack` (0x03) | `[ackedSeq:u8][status:u8][detail:u8]`; `status` 0 ok, 1 unknown-command, 2 not-ready, 3 rejected-by-state, 4 version-mismatch, 5 proof-rejected, 6 replay, 7 peer-identity-mismatch |
| `hello` (0x04) | `[protoMin:u8][protoMax:u8][role:u8][caps:u16][deviceId:8][appVersion:u16]`; `role` 1 primary, 2 companion. Ровно 19 байт, форма заморожена |
| `time_sync` (0x05) | `[t0:u32][t1:u32]`; `companion` шлёт `t0` = свои часы, `primary` возвращает `t0` и `t1` = свои; смещение считается по минимальному RTT из 4 обменов |
| `media_command` (0x20) | `[command:u8][commandId:u8]`; `command` 1 play, 2 pause, 3 next, 4 previous |
| `ride_control` (0x21) | `[action:u8]`; 1 start, 2 pause, 3 resume, 4 end. Направление — оба: `companion` шлёт 1–4 с экрана поездки (E02), `primary` шлёт 4 из действия «Закончить поездку» в уведомлении FGS (R7, E01) |
| `notification` (0x10) | `[event:u8][verdict:u8][notifId:u16][iconId:u8][senderLen:u8][sender…][textLen:u8][text…]`; `event` 1 posted, 2 updated, 3 removed, 4 missed_call, 5 call (входящий звонок, только для приоритета 900); `verdict` — какой фильтр пропустил и единственный источник строки «Фильтр: …» на руле (решение не принимает, оно уже принято на `primary`) |
| `icon` (0x11) | `[iconId:u8][packageDigest:u16][format:u8][32 × 16×16 1bpp]`; `format` 1 |
| `media_metadata` (0x12) | `[state:u8][playerLen:u8][player…][titleLen:u8][title…][artistLen:u8][artist…]`; `state` 1 playing, 2 paused, 3 none; лимиты строк: `player` ≤ 48, `title` ≤ 48, `artist` ≤ 32 байта UTF-8 — кадр 136 байт (арифметика ниже, те же числа в ADR-008) |
| `pair_request` (0x30) | `[protoMin:u8][protoMax:u8][ephemeralPub:65][proof:8]`: `proof = HMAC-SHA256(pbkdf2(pin), transcript)[0..7]` |
| `pair_reply` (0x31) | `[status:u8][ephemeralPub:65][confirm:8]`; `status` 0 ok, 1 proof-rejected, 2 window-closed |
| `pair_proof` (0x32) | `[sessionId:u32][nonce:8][tag:16]` = payload 28, кадр 32 байта; `tag = HMAC-SHA256(pairingKey, "vc/proof/v1" ‖ sessionId ‖ nonce ‖ protoMajor ‖ protoMinor)[0..15]` |

Строки — UTF-8, обрезаются по границе символа; длины — в байтах, не в символах.

### Арифметика bulk-кадров: payload, кадр целиком, фрагменты

Потолок 180 байт — это полный кадр, то есть payload ≤ 176; лимит серии — 16 фрагментов, то есть payload ≤ 224 при MTU 23. Считаем все bulk-кадры сразу, чтобы цифры не пересчитывались заново в трёх документах:

| Кадр | Payload | Кадр целиком | Фрагментов при MTU 23 (14 байт данных) | Эфир, байт |
|---|---|---|---|---|
| `media_metadata` | 1 + 1 + 48 + 1 + 48 + 1 + 32 = 132 | **136** | 10 | 200 |
| `notification` | 1 + 1 + 2 + 1 + 1 + 20 + 1 + 96 = 123 | **127** | 9 | 180 |
| `icon` | 1 + 2 + 1 + 32 = 36 | **40** | 3 | 60 |
| `pair_request` | 1 + 1 + 65 + 8 = 75 | **79** | 6 | 120 |
| `pair_reply` | 1 + 65 + 8 = 74 | **78** | 6 | 120 |
| `pair_proof` | 4 + 8 + 16 = 28 | **32** | 2 | 40 |

Все шесть укладываются и в 180 байт, и в 16 фрагментов. Лимиты строк `media_metadata` — **player ≤ 48, title ≤ 48, artist ≤ 32** (те же числа, что в ADR-008): 4 + 1 + 1 + 48 + 1 + 48 + 1 + 32 = 136, запас 44 байта. Исторический дефект: до 2026-12-10 код держал 64/96/96 и давал 264 байта и 19 фрагментов; исправлено — 48/48/32, кадр 136, при обрезке TRUNCATED. Если строка урезана, ставится `b4 TRUNCATED` в `flags` и `companion` дописывает «…»; обрезка не равна отсутствию метаданных: R22 — это `state` есть, `title` пуст, R29 — `state = none`. У `notification` запас 53 байта сознательный: 96 байт текста — предел читаемости на руле, а не предел эфира.

### Порядок сессии и гейт данных

1. `companion` подключается, читает характеристику обнаружения, отправляет `hello`.
2. `primary` отвечает `hello` (ровно 19 байт) и **не отправляет ни одного STREAM/EVENT кадра**.
3. `companion` до отправки доказательства проверяет, что подключённый GATT-сервер — записанный `primary`: адрес из соединения (identity address после bonding) и `hello.deviceId` совпадают с записью пары. При существующей записи скан пиннится к `peerAddress` из неё; при отсутствии записи (первое сопряжение) — прежнее поведение, выбор из найденных устройств. Не совпало — доказательство не отправляется, состояние «это не та пара».
4. `companion` отправляет `pair_proof`: `sessionId` из записи пары (новая сессия — +1; повтор после потерянного `ack` — тот же номер) и случайный `nonce`.
5. `primary` проверяет строго в этом порядке: **(а)** идентичность пира — адрес клиента и `hello.deviceId` из записи, иначе `ack(status=7 peer-identity-mismatch)`; **(б)** `tag` за постоянное время, иначе `ack(status=5 proof-rejected)`; **(в)** `sessionId`: `>` — принять и сохранить, `==` — идемпотентно переотправить `ack(status=0)` и не трогать запись, `<` — `ack(status=6 replay)` и инвалидация пары. Поток открывается только на `ack(0)`.
6. Отказы (5, 6, 7) считаются: три в одном окне сопряжения — окно закрыто (`pair_reply(status=2)` при попытке нового `pair_request`), нужно действие райдера на `primary`. Идемпотентный повтор отказом не считается и счётчик не двигает. После `<` пара недействительна — только повторное сопряжение по PIN.

Гейт данных — часть контракта, а не рекомендация: ни `telemetry`, ни `position`, ни `notification`, ни `media_metadata`, ни `icon` не уходят получателю, не подтвердившему пару. `icon` гейтится потому, что он — часть уведомления: по иконке видно, какое приложение прислало уведомление и что происходит на телефоне, то есть это ровно тот класс данных, который до подтверждения пары границу пересекать не должен. Задержка рукопожатия — один RTT (30–100 мс), в бюджет OKR-4 она не входит: холодный старт меряется от запуска до первого кадра уже после подтверждённой пары.

### MTU и фрагментация

- При подключении `companion` вызывает `requestMtu(247)` и запоминает `attPayload = mtu − 3` (по умолчанию 20).
- `telemetry`, `position`, `ack`, `hello`, `time_sync`, `media_command`, `ride_control` — 20 байт и меньше, поэтому проходят при любом MTU, включая дефолтный.
- `pair_proof` — 32 байта (payload 28 + заголовок 4): при MTU 23 это ровно два фрагмента. Проверка `tag` выполняется только по собранному сообщению, по кадру-фрагменту — никогда.
- Bulk-кадры: если `размер ≤ attPayload` — один кадр; иначе нарезка чанками по `attPayload − 6` байт (4 байта общего заголовка + 2 байта фрагментного заголовка `[messageId:u8][fragmentIndex:u8]` внутри кадра, остальное — данные). При MTU 23 чанк данных — 14 байт; `− 2` — неверная арифметика, при ней кадр-фрагмент сам вылезает за `attPayload`. Сборка по `(type, messageId)`, таймаут 400 мс, неполная сборка отбрасывается целиком (никогда не показывается половина уведомления). Максимум 16 фрагментов (≤ 224 байта полезной нагрузки при MTU 23) — самому длинному кадру (136 байт) при MTU 23 нужно 10, запас есть.
- Фрагментные биты: `FRAGMENT_START` = «этот кадр — фрагмент», ставится на **каждом** фрагменте; `FRAGMENT_MORE` = «дальше есть данные», то есть на всех, кроме последнего. Иначе последний фрагмент несёт `flags=0` и побайтно неотличим от целого кадра того же типа, и его фрагментный заголовок будет разобран как полезная нагрузка. Маршрутизация на приёме: `(0,0)` — целый кадр, декодировать; `(1,1)` — добавить и ждать; `(1,0)` — добавить, собрать, декодировать; `(0,1)` — невалидно, отбросить со счётчиком `bad_fragment`. Целый кадр никогда не выставляет `MORE`, фрагмент никогда не приходит с `START=0`.
- Ни один кадр не зависит от MTU больше 23 для телеметрии и позиции — это и есть причина, по которой R5 и A-4 выполнимы на старых телефонах.

### Приоритеты и частота

Три класса, одна очередь отправки на каждой стороне. Классификация канонически живёт в [ADR-004](adr/ADR-004-frame-format-and-20-byte-budget.md); здесь она приведена как вид реестра:

| Класс | Кадры | Правило |
|---|---|---|
| CONTROL (8) | `hello`, `time_sync`, `ack`, `pair_request`, `pair_reply`, `pair_proof`, `media_command`, `ride_control` | отправляется немедленно, вне троттлинга, независимо от очереди; FIFO внутри класса, фрагменты одного CONTROL-кадра идут подряд; CONTROL не вытесняется кадрами других классов, а сверх `controlDepth` (32) вход отказывает значением `EnqueueResult.Rejected` — кадр остаётся у вызывающего |
| EVENT (3) | `notification`, `icon`, `media_metadata` | следующий слот после CONTROL; не более одного **логического** сообщения в 500 мс (фрагменты одного сообщения идут подряд), глубина очереди 5, при переполнении обновление на месте |
| STREAM (2) | `telemetry`, `position` | коалесцируется «последний побеждает», не задерживает CONTROL/EVENT больше одного интервала соединения, сбрасывается, если ждёт > 2 с |

`time_sync` — CONTROL: его задержка напрямую кормит RTT, по которому пересчитываются OKR-2 и OKR-5, поэтому троттлинг EVENT (до 500 мс) ему противопоказан. Рукопожатие `hello → pair_proof → ack` тоже CONTROL и идёт **вне троттлинга**: до `ack(ok)` ни один EVENT/STREAM кадр не отправляется, так что очередь EVENT физически не может задержать гейт данных.

Отказ входа CONTROL (`EnqueueResult.Rejected` при 32 кадрах в очереди) — не потеря: кадр остаётся у продюсера, и дальше поведение зависит от типа. Полная таблица — в ADR-004; кратко: `ack` перегенерировать по текущему состоянию, `ride_control` повторять по состоянию связи (не по таймеру), `media_command` не повторять вовсе, `hello`/`pair_proof` — только на новом `Live`, `time_sync` пропустить до планового обмена.

`notification`, `icon` и `media_metadata` — EVENT-класс и одновременно конкуренты за **один слот центральной сцены** (INV-18). Очередь гарантирует порядок доставки, но показывает только победителя по приоритету `call → notification → media → metrics`; проигравший скрывается целиком, а не откладывается в другое место экрана. Поэтому «приоритет» в этой таблице — про эфир и задержку, а «приоритет сцены» — про то, что видит райдер; это два разных механизма, и путать их нельзя.

`telemetry` — не реже 1 Гц (R4); фактическая частота 1 Гц и не повышается: быстрее не нужно ни одному OKR, а эфир и батарея нужны. При реконнекте `primary` отправляет один немедленный дубль `telemetry` + `position`, не дожидаясь тика (OKR-2, OKR-4).

### Версии и неизвестные кадры

| Вход | Поведение |
|---|---|
| Известный тип, известный major, больший minor | Принять; незнакомые биты `flags` игнорировать |
| Неизвестный тип | Отбросить, инкремент счётчика `unknown_type`, в журнал — только тип |
| Неизвестный major | Отбросить; один `hello` в 5 с; при несовпадении диапазонов — состояние «версии несовместимы», экран поездки остаётся доступным |
| Нет версии (первый байт вне `0x1x`) | Отбросить всегда (INV-2); в v1 другого значения быть не может, проверка страхует от мусора в характеристике |
| Кадр длиннее объявленного максимума | Отбросить, счётчик `oversize` |

## Consistency conventions

| Concern | Convention |
|---|---|
| Имена устройств и ролей | `primary` и `companion` везде: в коде, ресурсах, логах, документации. Никогда main/child, master/slave |
| Имена модулей и пакетов | `:primary` → `com.velocompanion.primary`, `:companion` → `com.velocompanion.companion`, `:protocol` → `com.velocompanion.protocol` |
| Пакеты внутри приложения | `app/`, `platform/`, `ble/`, `session/`, `ride/`, `map/`, `notifications/`, `media/`, `settings/`, `ui/` — без вложенности глубже двух уровней |
| Кадры | Тип — `PascalCase` в Kotlin (`Telemetry`), значение — `0xNN` в реестре, документируется только в `protocol/SCHEMA-v1.md` |
| Единицы | СИ внутри контуров: м/с, метры, секунды, мс. Перевод в км/ч — только в UI-слое `companion` |
| Порядок байт | little-endian во всех многобайтных полях; строки UTF-8; длины в байтах |
| Время | Внутри `primary` — `SystemClock.elapsedRealtime()` (монотонные), в кадрах — `sampledAt` по нему. `System.currentTimeMillis()` только для отображения часов |
| Идентификаторы | `notifId` — стабильный локальный id уведомления (не ключ ОС), `iconId` — 1 байт в пределах сессии, `messageId` — 1 байт в пределах кадра |
| Ошибки | `sealed interface Degradation` в каждом приложении; состояния: `Granted`, `Denied(reason)`, `Unavailable(reason)`; UI-текст — ресурс, не строка в коде |
| Логи | `SessionJournal` на обоих устройствах, одна строка `wall|mono|device|sessionId|event|k=v…`; свод по `sessionId`, часы по `time_sync`; без текста уведомлений, координат и имён контактов |
| Настройки | `DataStore` (Preferences) на приложение; один `SettingsRepository`; JSON-схема настроек версионируется полем `schema` |
| Ресурсы Compose | Только темы `VelocompanionTheme`; никаких цветов в коде, только `MaterialTheme.colorScheme` и токены контраста |
| Разрешения | Запрашиваются только через `PermissionGateway`; каждое имеет текст «зачем» и состояние отказа |
| Секреты | Ключ тайл-провайдера, `local.properties`, `*.jks` — вне git; в код попадают только через `BuildConfig` |
| Карта | Рендерер — MapLibre Native (`:companion`); стиль — только style URL через `MapStyleSource`; dev — публичный демо-стиль без ключа, prod — keyed URL; аттрибуция видна всегда |
| Раскладка и сцена | Одна раскладка `ride`: статус-строка, полоса скорости, центральная сцена, полоса карты 30% (R33); в сцене ровно один жилец по приоритету `call → notification → media → metrics` (INV-18), налезание на карту ≤ 27% (INV-19); вёрстка — [`EXPERIENCE.md`](initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md)/[`DESIGN.md`](initiative-velocompanion/ux-system-companion-screen/DESIGN.md), архитектура её не дублирует; фильтр уведомлений только на `primary`, на руле read-only |
| Git | Работа в ветке и PR, `main` не пушить и не force-push'ить (AGENTS.md) |

## Stack

Проверено на момент написания: Gradle — [services.gradle.org/versions/current](https://services.gradle.org/versions/current), AGP — [release notes 9.5](https://developer.android.com/build/releases/gradle-plugin) и [Google Maven](https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml), Kotlin — [таблица совместимости](https://kotlinlang.org/docs/gradle-configure-project.html) и [Maven Central](https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/maven-metadata.xml), Compose BOM — [Google Maven](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/maven-metadata.xml).

| Name | Version | Почему именно эта |
|---|---|---|
| Gradle (wrapper) | 9.8.1 | Верхняя граница полной поддержки KGP 2.5.0; выше 9.8.1 — «работает, но без гарантий» |
| AGP | 9.4.1 | Верхняя граница полной поддержки KGP 2.5.0; 9.5.3 требует Gradle ≥ 9.6.0 и уже вне этой границы |
| Kotlin (KGP) | 2.5.0 | Текущий стабильный; единственная версия, для которой таблица совместимости покрывает выбранные Gradle и AGP |
| Compose compiler plugin | 2.5.0 | Версионируется вместе с Kotlin (с Kotlin 2.0) |
| Compose BOM | **2026.06.01** | Самый новый BOM, чьи AAR-метаданные проверены против `compileSdk` 36 (Compose 1.11.4, material3 1.4.0, `minCompileSdk=35`). Промежуточные 2026.08.00 / 2026.09.00 / 2026.11.01 не проверялись, 2026.12.00 требует 37 |
| Compose UI / Material3 | 1.11.4 / 1.4.0 | Приходят из BOM 2026.06.01, в каталоге не дублируются |
| `androidx.core:core-ktx` | **1.18.0** | 1.19.x требует `minCompileSdk=37` |
| `activity-compose` | **1.13.0** | В каталоге; вне BOM, `minCompileSdk` ≤ 36 |
| `lifecycle` | 2.11.1, **не в каталоге** | Пин закрепляет s09 (настройки) вместе с первым потребителем; до этого записи нет |
| `datastore-preferences` | 1.3.0, **не в каталоге** | Пин закрепляет s09 (настройки); до этого записи нет |
| JDK (toolchain) | 17 | `jvmToolchain(17)` в конвенции; резолвит foojay 1.0.0 из `settings.gradle.kts`, при отсутствии JDK скачивается; `JAVA_HOME` = JBR 21.0.10 — демон на 21, компиляция 17 |
| SDK Build-Tools | 36.0.0 | Минимум AGP 9.5; установлен вместе с platform android-36, подтверждён первой сборкой |
| compileSdk / targetSdk | **36 / 36** | Зафиксировано. 37 — только отдельным ADR; зависимость с `minCompileSdk=37` не берётся |
| minSdk | 26 `:companion`, 29 `:primary` | AGENTS.md, OQ-6, INV-11 |
| JVM target | 17 | Совпадает с toolchain, без desugaring-сюрпризов |
| kotlinx-coroutines | 1.11.0, **не в каталоге** | Пин закрепляет s03 вместе с первым потребителем; до этого записи нет |
| MapLibre Native Android | 13.8.0, **закрепляется в E03** | Решение владельца 2026-12-09: векторная карта на `org.maplibre.gl:android-sdk`; 13.8.0 — последний стабильный в ряду 13.x. Записи в `libs.versions.toml` пока нет: она появляется в E03 вместе с первой картой, только в `:companion` |
| Dev-стиль карты | `https://demotiles.maplibre.org/style.json` | Публичный демо-стиль без ключа (проверен 2026-12-09): векторный, но только страны и границы — для разработки и smoke-тестов, не для улиц |

Kotlin применяется как `org.jetbrains.kotlin.android` (KGP), а не через встроенную поддержку Kotlin в AGP 9: один источник версии Kotlin для всех трёх модулей, включая `:protocol` на `org.jetbrains.kotlin.jvm`. Чтобы AGP 9.4.1 принял внешний KGP, в `gradle.properties` обязательны оба флага — `android.builtInKotlin=false` и `android.newDsl=false`; по отдельности каждый даёт отказ AGP. `newDsl=false` держит сборку на legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`), который объявлен obsolete и удаляется в AGP 10: уходят **три вещи вместе** — оба флага и этот API. Поэтому переход на встроенный Kotlin (с переездом `:protocol` на версию KGP от AGP) — отдельный ADR, а не правка каталога.

Проверено первой историей 2026-12-10: Compose-стек и AndroidX подрезаны под `compileSdk` 36 (BOM 2026.06.01, `core-ktx` 1.18.0), сборка зелёная, `distributionSha256Sum` и хеш `gradle-wrapper.jar` сверены с опубликованными. Toolchain резолвит foojay: на пустом `GRADLE_USER_HOME` JDK 17.0.21.1 скачался с `api.foojay.io` примерно за 11 минут, то есть холодная машина требует сети до `services.gradle.org` и `api.foojay.io`, а офлайн-сборке нужен предустановленный JDK 17 или локальное зеркало. `gradle/verification-metadata.xml` не генерировался: он приезжает в s02 вместе с первой внешней зависимостью (долг `VM-1`, см. операционный конверт).

## Structural seed and operations

### Скелет репозитория

```text
cycling-companion/
├── AGENTS.md
├── docs/
│   ├── product-concept.md
│   └── link-queue-v1.md               ← политика очереди (производна от ADR-004)
├── _bmad-output/
│   ├── initiative-velocompanion/      ← PRD эпика E01 и истории
│   ├── prd-velocompanion/
│   └── arch-velocompanion/            ← этот документ и adr/
├── settings.gradle.kts                  ← foojay 1.0.0 как settings-плагин
├── build.gradle.kts
├── gradle.properties
├── .java-version                        ← 17, подсказка version-manager'ам (Gradle файл не читает)
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/{gradle-wrapper.properties,gradle-wrapper.jar}
├── gradlew, gradlew.bat
├── build-logic/
│   ├── settings.gradle.kts
│   ├── build.gradle.kts                  ← блок gradlePlugin { } регистрирует три плагина
│   └── src/main/kotlin/com/velocompanion/buildlogic/
│       ├── VeloAndroidAppPlugin.kt       ← id "velocompanion.android.app"
│       ├── VeloAndroidComposePlugin.kt   ← id "velocompanion.android.compose"
│       ├── VeloKotlinJvmPlugin.kt        ← id "velocompanion.kotlin.jvm"
│       ├── VeloBuild.kt, VeloAppExtension.kt, Catalog.kt
│       └── AppCopyParityTask.kt, PlatformGuardTask.kt, ProtocolPurityTask.kt
├── protocol/
│   ├── SCHEMA-v1.md                   ← канонический реестр кадров
│   ├── build.gradle.kts
│   └── src/{main,test}/kotlin/com/velocompanion/protocol/
│       ├── Frame.kt, FrameCodec.kt, FrameType.kt, FrameFlags.kt, Version.kt
│       ├── Fragmentation.kt, Utf8.kt, HelloRateLimiter.kt
│       ├── payload/{Frame,Telemetry,Position,Ack,Hello,TimeSync,Notification,Icon,Media,RideControl,Pair,PairProof}Payload.kt, ByteIo.kt
│       └── crypto/{EcdhP256.kt, Hkdf.kt, PinKdf.kt, PairingKey.kt, PairingTranscript.kt, KeyConfirmation.kt}
├── primary/
│   ├── build.gradle.kts
│   └── src/main/kotlin/com/velocompanion/primary/
│       ├── app/PrimaryPairingGraph.kt
│       ├── link/{LinkUuids.kt, BlePrimaryTransport.kt}
│       ├── ble/{FrameTransport.kt, FrameQueue.kt}
│       ├── pairing/{PairingContract.kt, PairingCoordinator.kt, PairingState.kt, ProofGatedSender.kt}
│       ├── platform/{PlatformContract.kt, AndroidPlatform.kt}
│       ├── platform/keystore/AndroidPairingStore.kt
│       ├── ui/PrimaryActivity.kt
│       └── план E02+: session/, journal/, location/, notifications/, media/, network/, settings/
└── companion/
    ├── build.gradle.kts
    └── src/main/kotlin/com/velocompanion/companion/
        ├── app/CompanionPairingGraph.kt
        ├── link/{LinkUuids.kt, BleCompanionTransport.kt, LinkStartResult.kt}
        ├── ble/{FrameTransport.kt, FrameQueue.kt}
        ├── pairing/{PairingContract.kt, PairingClient.kt, CompanionPairingState.kt}
        ├── platform/{PlatformContract.kt, AndroidPlatform.kt}
        ├── platform/keystore/AndroidPairingStore.kt
        ├── ui/CompanionActivity.kt
        └── план E03+: ride/, map/, journal/, notifications/, media/, fallback/, settings/
```

`settings.gradle.kts` — форма, которую кладёт E01:

```kotlin
pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    // settings-плагины резолвятся до каталога — единственный литерал версии вне libs.versions.toml
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "velocompanion"

include(":protocol", ":primary", ":companion")
```

`gradle/libs.versions.toml` — единственное место версий, кроме foojay в `settings.gradle.kts` (см. выше):

```toml
[versions]
agp = "9.4.1"
kotlin = "2.5.0"
composeBom = "2026.06.01"
androidxCore = "1.18.0"
activityCompose = "1.13.0"

[libraries]
compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "androidxCore" }
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-jvm = { id = "org.jetbrains.kotlin.jvm", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
```

Каталог содержит **только то, что сборка реально резолвит**; пустых заготовок в нём нет. Следующие пины приезжают вместе со своей историей: `kotlinx-coroutines` 1.11.0 — s03, `lifecycle` 2.11.1 и `datastore-preferences` 1.3.0 — s09, `org.maplibre.gl:android-sdk` 13.8.0 — E03. Единственный литерал версии вне каталога — foojay 1.0.0 в `settings.gradle.kts`: settings-плагины резолвятся до каталога (ADR-002).

`gradle.properties` — два обязательных флага AGP 9.4.1 (оба deprecated, уходят в AGP 10):

```properties
android.builtInKotlin=false
android.newDsl=false
```

Три convention-плагина в `build-logic` (`velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`) реализованы обычными классами `Plugin<Project>` и зарегистрированы блоком `gradlePlugin {}`, а не precompiled script plugins: `minSdk` и `namespace` приходят параметром расширения, а сеттеры пишут в AGP DSL до его заморозки. Плагины держат общее: `compileSdk` 36, `minSdk` из параметра, toolchain 17, `compileOptions`, `buildFeatures`, `testOptions.unitTests.isReturnDefaultValues`, линт-конфиг. `minSdk` передаётся параметром (`minSdk = 26` / `29`), а не задаётся в двух местах.

### Состояния и потоки

```mermaid
stateDiagram-v2
  [*] --> idle
  idle --> connecting: start ride / app open
  connecting --> live: hello + pair_proof подтверждён + первый telemetry
  live --> stale: 3 с без telemetry (INV-8)
  stale --> live: принят свежий telemetry
  live --> lost: GATT disconnect
  stale --> lost: GATT disconnect
  lost --> connecting: backoff 1/2/4/8/15 с, autoConnect
  live --> ended: ride_control(end)
  stale --> ended: ride_control(end)
  lost --> ended: ride_control(end) или таймаут 10 мин
  ended --> [*]
```

| Поток | Владелец | Куда течёт |
|---|---|---|
| `LocationSample` (1 Гц) | `primary`/`location` | `MetricCalculator` → `RideSessionRepository` → `FrameQueue` |
| `Frame` (вход) | `FrameTransport` | `LinkSupervisor` → парсер → `RideSessionRepository`/`NotificationZone`/`MediaRemote` |
| `LinkSnapshot` (state, age) | `LinkSupervisor` | `RideUiState`, `SessionJournal` |
| `NotificationEvent` | `NotificationBridge` (после фильтра) | `FrameQueue` |
| `TransportCommand` | `MediaRemote` (UI) | `FrameQueue` → `ack` → UI-подтверждение |
| `Degradation` | `platform/` | `RideUiState`, баннеры, онбординг |

### Журнал сессии: два писателя, один формат

Журнал пишется **на обоих устройствах**, локально и независимо: `primary` фиксирует то, что видит только он, `companion` — то, что видит только он. Один файл на поездку на устройство, кольцо 3 × 2 МБ, ротация, выгрузка вручную через share-intent. Формат строки один и тот же, версия формата — `v1` в имени файла:

```text
wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=7|event=first_frame|sinceStart=1840|rtt=42
```

| Поле | Кто пишет | Смысл |
|---|---|---|
| `wall` | оба | ISO-8601 UTC, только чтобы человеку было удобно открыть файл |
| `mono` | оба | мс монотонных часов устройства (`SystemClock.elapsedRealtime`) — единственное время, по которому что-то измеряется |
| `device` | оба | `primary` или `companion` |
| `session` | оба | `sessionId` сессии (тот же, что в `pair_proof`); ключ свода двух файлов |
| `event` | оба | `first_frame`, `frame_gap`, `stale`, `reconnect`, `tap`, `applied`, `ride_end`, `time_sync`, `pair_proof`, `unknown_type`, `unknown_event`, `oversize`, `bad_fragment`, `filtered` |
| `k=v…` | оба | метрики события: `sinceStart`, `rtt`, `offset`, `cmdId`, `gapMs`, `count` |

Правила свода:

- **Ключ свода — `session`.** Файлы `primary` и `companion` за одну поездку имеют одинаковый `sessionId`; всё остальное — группировка по нему.
- **Часы.** `mono` у двух устройств разные. `companion` пишет события `time_sync` с `offset` и `rtt`; пересчёт `companion.mono + offset` даёт время в базе `primary`. Для замеров между устройствами берётся `offset` с минимальным `rtt` (обычно 4 обмена, ~30–100 мс).
- **OKR-4** читается как `first_frame.sinceStart` из файла `companion` (метка «первый кадр отрисован» существует только там).
- **OKR-5** читается как пара `tap` (файл `companion`) и `applied` (файл `primary`, то же `cmdId`) после пересчёта по `offset`.
- **Приватность.** В журнал не попадают текст уведомлений, имена контактов, координаты, PIN, ключи и `tag` доказательства. Это проверяется тестом (ADR-014).
- **Место.** Журнал живёт в приложении, а не в `:protocol`: он делает I/O и читает часы, что контракту запрещено (AD-3). Одна спецификация `docs/journal-format-v1.md` + общий golden-line тест в обоих модулях держат формат от расхождения.

### Энергетический конверт и работа в Doze

Один FGS на приложение, оба типа объявлены в манифесте заранее; тип передаётся в `startForeground` через обёртку `ServiceCompat` (AD-11). Уведомление сервиса — `ongoing`, канал `IMPORTANCE_LOW`, без звука и вибрации; на `primary` оно несёт действие «Закончить поездку» (орган R7 в E01), на `companion` — текущее состояние связи, чтобы райдер видел его в шторке, если экран погас.

Правила, которые обязаны выполняться в каждом эпике:

1. `WakeLock` берётся только `PARTIAL`, всегда с таймаутом ≤ 10 с и `try/finally release`; на `companion` — никогда.
2. Экран держится `FLAG_KEEP_SCREEN_ON` на `Activity`, не wakelock'ом и не `SCREEN_BRIGHT_WAKE_LOCK`.
3. GNSS на `companion` включается только в режиме `minimal-fallback` при отсутствии связи и выключается сразу при возврате связи.
4. Скан BLE — только как резерв (`autoConnect = true` основной путь), окно 10 с не чаще раза в 60 с, с `ScanFilter` по service UUID.
5. `dataSync` не используется; `mediaProcessing`, `camera`, `microphone`, `phoneCall`, `mediaProjection` не используются вовсе.
6. Исключение из оптимизации батареи запрашивается переходом в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (без `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`): разрешение restricted, и его использование в не-разрешённой категории — риск модерации Play.
7. Все OEM-инструкции (Xiaomi, Huawei, Samsung) — текстом в онбординге; код их не обходит.

Бюджет (оценка, замер — OKR-3 на стенде A-8):

| Потребитель | Оценка | Рычаг |
|---|---|---|
| Экран 5–5,5″ @ 70 % | 1,0–1,3 Вт | яркость, тёмная тема, INV-10 как пол |
| SoC + wakeups при 1 Гц | 0,25–0,4 Вт | 1 Гц кадры, без таймеров чаще 1 Гц |
| BLE (интервал 30–50 мс, 2 кадра/с) | 0,02–0,05 Вт | `BALANCED`, `autoConnect` |
| Тетеринг (PAN) | 0,2–0,4 Вт | только когда нужна карта |
| Карта (вектор MapLibre: рендер + HTTP) | 0,2–0,45 Вт | кэш тайлов и глифов, 15/5 fps, стоп при выключенном экране; замер и растровый резерв в E03 |
| GNSS `companion` | 0 (выключен) / 0,15 Вт (резерв) | INV-14 |

Итого: типично 1,7 Вт → 6,7 ч; худший случай 2,6 Вт → 4,4 ч на 11,4 Вт·ч. «Passable» (4 ч) держится даже в худшем случае, «Good» (6 ч) — только в типичном, и самый волатильный член — векторная карта на старом GPU. Поэтому все рычаги в таблице — обязательные правила, а не советы.

### Операционный конверт, стоимость, гейты проверки

Серверов, аккаунтов, облака и фоновых заданий нет: система целиком на двух телефонах (INV-6). Единственная metered-зависимость — провайдер стиля карты: не больше 2 параллельных запросов, кэш 200 МБ, никакой предзагрузки регионов в MVP, ключ и лимит — на пользователе/разработчике; при исчерпании лимита карта деградирует в «нет карты», а не ретраит бесконечно. Точный потолок запросов на поездку определяется договором с провайдером — F-1 (сужен: рендерер решён, провайдер нет). Вторая цена поставки — вес: MapLibre добавляет ≈5–6 МБ на ABI, поэтому ABI-split обязателен, а прирост проверяется `apkanalyzer` в E03.

**Защита цепочки поставки и долг `VM-1`.** `gradle/verification-metadata.xml` в bootstrap-истории не генерировался. Порядок «сделать до первой истории с новой внешней зависимостью» оказался невыполнимым: следующая же история (s02, golden-векторы) сама добавляет JUnit и `kotlin-test`, которых в каталоге нет. Поэтому metadata приезжает **в s02, в одной истории с первой внешней зависимостью**: добавить зависимости → `gradlew.bat --write-verification-metadata sha256 assembleDebug test` (прогон `help` тестовые конфигурации не разрешает) → закоммитить файл → прогнать G1 с ним. До закрытия `VM-1` каталог правит только та история, которая реально подключает зависимость (сейчас — s02), новых зависимостей вне каталога нет, а защита цепочки держится на каталоге, ревью и сверенных хешах обёртки (дистрибутив и `gradle-wrapper.jar`). Это долг, а не «сделано»; он виден в таблице отложенных решений.

Гейты (без них история не считается сделанной):

| Гейт | Когда | Чем проверяется |
|---|---|---|
| G1 — сборка | E01 | `gradlew.bat assembleDebug`, `gradlew.bat test`, `gradlew.bat lint` зелёные; сборка только через wrapper; `gradlew.bat --version` = 9.8.1; с s02 — и с закоммиченным `gradle/verification-metadata.xml` |
| G2 — контракт | E01 | `:protocol:test`: 23 обязательных golden-вектора (таблица ниже) + round-trip `encode(decode(x)) == x` на каждый тип |
| G3 — шифрование | E01 | На двух устройствах: до bond запись в характеристику кадров отклоняется ОС; после bond — принимается; PIN-неверный `pair_request` отклоняется; `pair_proof` с чужим тегом → `ack(5)`, с меньшим `sessionId` → `ack(6)` и инвалидация пары, с равным `sessionId` и верным тегом → `ack(0)` идемпотентно без инвалидации; чужой пир (адрес или `deviceId`) → `ack(7)`; три отказа закрывают окно (unit-тесты `PairingCoordinator`/`PairingClient` плюс прогон на стенде) |
| G4 — свежесть | E02 | Принудительный разрыв: значения помечаются stale ровно через 3 с (INV-8), экран не блокируется (INV-9) |
| G5 — контраст | E02 | Скриншот high-contrast, измеренный контраст ≥ 7:1 для всех обязательных значений (INV-10) |
| G6 — уведомления | E04 | p95 ≤ 3 с по журналу; ни одного оверлея (скриншот-дифф), фильтр «только звонки» пропускает звонки и молчит про остальное |
| G7 — пульт | E05 | 3 популярных плеера × 4 команды; p95 ≤ 500 мс; нет `MediaController` и аудиофокуса в `companion` (проверка зависимостей и `dumpsys audio`) |
| G8 — сеть | E06 | Тетеринг поднят пользователем → карта грузится; airplane mode → «нет карты» без вечной загрузки; `dumpsys wifi` не показывает SoftAp от приложения |
| G9 — резерв | E03 | В режиме `minimal-fallback` без связи показывается свой фикс; переключение обратно без прыжка > 300 м; INV-15 подтверждён отсутствием пути `ownFix → metrics` |
| G10 — батарея | E02/E03/E06 | Полный разряд от 100 % в раскладке поездки с тетерингом, экран включён (OKR-3) |

**Обязательные golden-векторы G2 — 23 штуки.**

| # | Вектор | Что доказывает |
|---|---|---|
| 1–13 | По одному на каждый тип: `telemetry`, `position`, `ack`, `hello`, `time_sync`, `notification`, `icon`, `media_metadata`, `media_command`, `ride_control`, `pair_request`, `pair_reply`, `pair_proof` | раскладка полей и масштабы не поехали; длина кадра равна объявленной |
| 14 | HKDF-SHA256, вектор из RFC 5869 | вывод `pairingKey` |
| 15 | PBKDF2-HMAC-SHA256 при фиксированных pin, salt, iterations | вывод PIN-ключа |
| 16 | `pair_proof.tag` при фиксированных `pairingKey`, `sessionId`, `nonce` | тег считается ровно так, как его проверяет `primary` |
| 17 | Фрагментация `pair_proof` при MTU 23 (два фрагмента) | проверка тега только по собранному сообщению; неполная сборка отбрасывается |
| 18 | Неизвестный тип `0x7F` | отброс без исключения, счётчик `unknown_type` |
| 19 | Неизвестный major `0x20` | `UnsupportedVersion`, не более одного `hello` в 5 с |
| 20 | Первый байт `0x00` | INV-2: кадр без версии не доходит до бизнес-логики |
| 21 | Кадр длиннее 180 байт | отброс, счётчик `oversize` |
| 22 | Строка ровно на границе символа (кириллица и эмодзи) | обрезка по границе символа, валидный UTF-8 |
| 23 | Кадр `notification` с `event = call (5)` рядом с тем же кадром `event = posted (1)` | новое значение существующего поля аддитивно: отличается ровно один байт, длина и раскладка не меняются (E02-REQ-153, AD-5); читатель, не знающий 5, показывает `posted` на 800 и считает `unknown_event` (ADR-005, ADR-009) |

## Contract index

| Contract | Status | Owning epic | Canonical path |
|---|---|---|---|
| Frame schema v1 (реестр типов, раскладки, масштабы) | implemented | E01 | `protocol/SCHEMA-v1.md` + `protocol/src/main/kotlin/com/velocompanion/protocol/` |
| Валидация и версии кадров | implemented | E01 | `protocol/.../FrameCodec.kt`, `Version.kt`, `Fragmentation.kt` |
| Криптопримитивы и вывод ключей | implemented | E01 | `protocol/.../crypto/` (`Hkdf`, `PinKdf`, `PairingKey`, `PairingTranscript`, `KeyConfirmation`, `EcdhP256`) |
| Транспортный шов `FrameTransport` | implemented | E01 | `*/ble/FrameTransport.kt` (интерфейс — в каждом приложении, реализация — `*/link/Ble*Transport.kt`) |
| Формат строки журнала сессии | planned | E01 | `docs/journal-format-v1.md` (одна спецификация) + `primary/.../journal/JournalFormat.kt` и `companion/.../journal/JournalFormat.kt` (два писателя, общий golden-line тест) |
| Гейт рукопожатия (`pair_proof`, счётчик отказов, проверка идентичности пира) | implemented | E01 | `primary/.../pairing/PairingCoordinator.kt`, `companion/.../pairing/PairingClient.kt` |
| Контракт источника карты (`MapStyleSource`) | proposed | E03 | `companion/.../map/MapStyleSource.kt` |
| Раскладка поездки и центральная сцена (один жилец по приоритету, полоса карты 30%) | in UX | E02, E04, E05 | [`EXPERIENCE.md`](initiative-velocompanion/ux-system-companion-screen/EXPERIENCE.md) и [`DESIGN.md`](initiative-velocompanion/ux-system-companion-screen/DESIGN.md) — источник правды по вёрстке; архитектура ссылается, а не дублирует |
| Матрица разрешений и деградаций | planned | E01+ | `*/platform/PlatformContract.kt`; гейты добавляются историями, `PermissionGateway` появится с первым запросом разрешения |

## Capability map

| ID | Capability | Где живёт | Правила |
|---|---|---|---|
| CAP-1 | Device session: сопряжение, подключение, реконнект, состояние | `primary/ble`, `companion/ble` | AD-6, AD-10, AD-14 |
| CAP-2 | Ride metrics и телеметрия | `primary/session`, `protocol` | AD-4, AD-7 |
| CAP-3 | Карта и позиция, резервный приёмник | `companion/map`, `companion/fallback`, `primary/location` | AD-7, AD-13 |
| CAP-4 | Раскладка экрана и читаемость: одна раскладка, центральная сцена, полоса карты 30% | `companion/ride`, `companion/ui` | AD-7, AD-8, AD-9, AD-10 (INV-10, INV-18, INV-19) |
| CAP-5 | Зона уведомлений | `primary/notifications`, `companion/notifications` | AD-9 |
| CAP-6 | Медиапульт | `primary/media`, `companion/media` | AD-8 |
| CAP-7 | Интернет `companion` | `primary/network`, `companion/platform` | AD-12, AD-13 |

## Explicitly deferred decisions

| Что отложено | Кто решает | Триггер возврата |
|---|---|---|
| Провайдер стиля карты и его лицензия (рендерер решён: MapLibre Native) | владелец продукта + E03 | до первой истории E03 (F-1 сужен) |
| Растровый резерв карты, если вектор не держит 15 fps на старом GPU | E03 | замер fps и ватт в первой истории E03 (AS-6, ADR-013) |
| Версии AndroidX, реально подключённые к сборке | **закрыто** 2026-12-10: BOM 2026.06.01, `core-ktx` 1.18.0, `activity-compose` 1.13.0 — всё это есть в каталоге и резолвится | — |
| Пин `kotlinx-coroutines` 1.11.0 | s03 | версия согласована, в каталог приезжает вместе с первым потребителем; до этого записи нет |
| Пин `lifecycle` 2.11.1 и `datastore-preferences` 1.3.0 | s09 | то же: каталог пополняется историей, которая подключает настройки |
| `compileSdk`/`targetSdk` 37 и обновление Compose-стека до BOM новее 2026.06.01 (проверив метаданные 2026.08.00 / 2026.09.00 / 2026.11.01) | архитектор + владелец продукта | отдельным ADR; сейчас 37 запрещён правилом `minCompileSdk ≤ 36`, триггер — нужный API 37 или библиотека, требующая 37 |
| Переход с внешнего KGP на встроенный Kotlin AGP | архитектор | AGP 10: уходят оба флага и legacy variant API, `:protocol` переезжает на версию KGP от AGP; отдельный ADR с оценкой миграции `build-logic`, не правка каталога (ADR-002) |
| `VM-1` — `gradle/verification-metadata.xml` | E01 / история s02 (golden-векторы) | приезжает вместе с первой внешней зависимостью (JUnit, `kotlin-test`), не позже закрытия s02; до этого каталог правит только s02 (ADR-002) |
| Бинарный формат иконки богаче 16×16 1bpp | E04 | запрос от UX или жалоба на неразличимость |
| SPAKE2 как полноценный PAKE вместо PIN-обвязки ECDH | архитектор | security review или публичная бета; сейчас избыточен (AD-6) |
| Догон пропущенных позиций (backfill) после разрыва | E03 | если пилот сообщит о дырах в линии трека |
| Хранение истории поездок, Room, GPX | E02/второй этап | решение OQ-5 |
| Датчики BLE/ANT+, пульс/каденс/мощность | второй этап | центральная сцена получает виджет датчиков после расширения раскладки |
| Громкость и обложка в пульте | E05/второй этап | решение OQ-7 |
| Мультиустройство (вторая пара) | архитектор | после A-2 и стабильной одной пары |
| L2CAP CoC или больший MTU для bulk-кадров | архитектор | если bulk-трафик начнёт задерживать STREAM |
| Hilt и аннотационные процессоры | архитектор | граф превысит ~40 биндингов или появится третий доменный модуль |

## Contradictions and resolutions

Расхождения, найденные при чтении PRD и AGENTS.md, не разрешались молча. Статус на 2026-12-09:

| ID | Что расходилось | Как разрешено | Статус |
|---|---|---|---|
| C-1 | PRD E01 требует «запрос исключения из оптимизации батареи», а `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — restricted-разрешение, и приложение не входит в разрешённые категории Play | Владелец продукта 2026-12-09 выбрал вариант архитектора: разрешение не объявляем, ведём в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` с объяснением. Зафиксировано в AD-10 и [ADR-010](adr/ADR-010-energy-and-foreground-services.md) | **закрыт** 2026-12-09 решением владельца |
| C-2 | R25 буквально требует, чтобы `companion` «выбирал тетеринг» — действие, недоступное публичному Android SDK (`BluetoothPan`, `TetheringManager`, `BluetoothProfile.PAN` непубличны) | Внешняя правка: PRD переформулирует R25 в «предпочитает и объясняет». Архитектура AD-12 не меняется ([ADR-012](adr/ADR-012-tethering-is-os-owned.md)) | **закрыт** правкой PRD (Джон) |
| C-3 | AGENTS.md перечислял `NotificationListenerService` среди runtime-разрешений | Внешняя правка: AGENTS.md дополнен разделом «Corrections verified against the architecture spine» — special access через `ACTION_NOTIFICATION_LISTENER_SETTINGS`, а не `requestPermissions`. Архитектура AD-8 и AD-11 не меняется | **закрыт** правкой AGENTS.md |
| C-4 | R5/A-4 (кадр телеметрии ≤ 20 байт) против INV-12 (шифрование связи): 16-байтный GCM-тег не оставляет места данным | Разрешено архитектурно, не отложено: шифрование на уровне линка (LE SC + bond), PIN связывает пару; per-frame AEAD отвергнут с арифметикой. AD-6, [ADR-006](adr/ADR-006-link-encryption-and-pin-bound-pairing.md) | **закрыт** решением AD-6 |
| C-5 | E01 перечисляет пять типов кадров, реестр v1 содержит тринадцать | Внешняя правка: реестр кадров в E01 приводится к тринадцати типам (список — в [Frame catalog](#frame-catalog-v1)). Расширение обосновано R11/R12, R3, R1, R6/R7, R15, OQ-9 и INV-12 (`pair_proof` существует потому, что `hello` фиксирован в 19 байтах) | **закрыт** правкой PRD (Джон) |
| C-6 | Концепция (§7.1, §14) перечисляет локальный GPS `companion` как самостоятельную функцию MVP, PRD OQ-1/INV-14 сузил её до резерва в режиме `minimal-fallback` без связи | Архитектура следует PRD: AD-7, GNSS `companion` по умолчанию выключен. Концепция пока не обновлена | **открыт** (низкая важность): нужна правка `docs/product-concept.md`, архитектуру не меняет |
| C-7 | ADR-009 и прежний R16 говорили «сворачивание через 20 с» в отдельной зоне уведомлений, а UX-контракт 2026-12-11 требует карточку в центральной сцене на 3 с и пропущенный звонок на 8 с с чипом | Внешняя правка: R16 переформулирован (3 с), R18/R32 добавили 8 с и чип, R14/R23 перенесли обе карточки в центральную сцену. ADR-009 переписан под эти требования; «20 с» осталось только историей в alternatives | **закрыт** правкой PRD и ADR-009 (2026-12-11) |

## Assumptions

Допущения, на которых держатся решения; каждое проверяемо и имеет адрес, где оно живёт.

| ID | Допущение | Что затрагивает |
|---|---|---|
| AS-1 | Стенд по A-8 доступен: старый Android 8–10 для `companion` (BLE 4.2+, GNSS) и современный `primary` | OKR-1, OKR-3, G10, F-2 |
| AS-2 | PIN — 6 цифр; PBKDF2-HMAC-SHA256 210 000 итераций, 16-байтная соль на пару; райдер принимает двухшаговое сопряжение | AD-6, онбординг E01, OKR-4 |
| AS-3 | Обе стороны обновляются вручную одним разработчиком, стор в этой итерации не участвует | AD-2, AD-5, G2/G3 |
| AS-4 | Одна пара и одно BLE-соединение одновременно (PRD A-2) | AD-6, AD-10, AD-14 |
| AS-5 | 1 Гц при интервале соединения 30–50 мс достаточно для OKR-2 с запасом ~2× | AD-4, AD-7, OKR-2 |
| AS-6 | Векторная карта на железе 2017–2019 даёт ≥15 fps и укладывается в 0,45 Вт | E03, AD-13, OKR-3; **проверяется замером в E03, при провале — растровый резерв** |
| AS-7 | Райдер способен сам включить «Bluetooth tethering» в настройках ОС | E06, AD-12, F-2 |
| AS-8 | Публикации в сторе нет, поэтому restricted-разрешения и `targetSdk` 36 не проходят модерацию Play | AD-2, AD-10, C-1 |
| AS-9 | `AndroidKeyStore` с AES/GCM работает на всех целевых API 26+ без StrongBox | AD-6, G3 |
| AS-10 | У трёх целевых плееров есть `EXTRA_MEDIA_SESSION`; иначе работает резолвер по пакету | AD-8, E05, F-4 |

## Open questions

Состояние на 2026-12-10, после первой собранной истории E01.

| ID | Вопрос | Состояние | Где проверяется |
|---|---|---|---|
| F-1 | Провайдер стиля карты, лицензия, ключ, лимиты | **сужен**: рендерер решён — MapLibre Native 13.8.0 + векторные тайлы, шов `MapStyleSource` со style URL; dev-стиль без ключа найден; не назван только продукт-провайдер | E03; шов готов, замена провайдера не трогает остальное ([ADR-013](adr/ADR-013-map-tiles-over-own-http.md)) |
| F-2 | Поднимается ли PANU на `companion` (API 26–29, вендорные ROM) без непубличных API | **открыт**: кодом не закрывается | стенд в E06, до начала E03 |
| F-3 | Матрица инструментов: Gradle/AGP/Kotlin, `compileSdk` 36/37, Compose BOM и AndroidX под `compileSdk` 36 | **закрыт 2026-12-10** первой собранной историей: 9.8.1 / 9.4.1 / 2.5.0 с флагами AGP, BOM 2026.06.01 и `core-ktx` 1.18.0 под `compileSdk` 36, сумма wrapper'а сверена ([ADR-002](adr/ADR-002-toolchain-and-wrapper.md)) | повторяется как G1 на каждой истории |
| F-4 | `EXTRA_MEDIA_SESSION` и видимость медиа-уведомлений у сторонних плееров на Android 13+ | **открыт** | три плеера в E05 (G7) |

F-3 снят фактом сборки; F-1 сужен (решён рендерер, не назван провайдер); F-2 и F-4 остаются открытыми и снимаются только стендом. Пока открыт хотя бы один из них, статус документа — `draft`, а контракт возврата — `partial`.


