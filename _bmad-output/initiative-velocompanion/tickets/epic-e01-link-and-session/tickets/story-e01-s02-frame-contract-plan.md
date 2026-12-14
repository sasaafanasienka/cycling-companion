---
title: 'Frame contract v1: thirteen types, codec and golden vectors'
type: feature
ticket: 2
created: '2026-12-10'
status: built
baseline_revision: 'babf6770d2a07e2c3414b6f4566f3d5985c7b9b1'
route: full
route_source: auto
risk: high
review: quick
review_source: pinned
lenses_ran: []
review_loop_iteration: 0
context:
  - AGENTS.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/prd-epic-e01-link-and-session/prd-epic-e01-link-and-session.md
  - _bmad-output/arch-velocompanion/arch-velocompanion.md
  - _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
  - _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
  - _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
  - _bmad-output/arch-velocompanion/adr/ADR-008-media-session-bound-to-notification.md
  - _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
  - _bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-16, E01-REQ-17, E01-REQ-18, E01-REQ-19, E01-REQ-20, E01-REQ-21, E01-REQ-22, E01-REQ-23, E01-REQ-24, E01-REQ-25, E01-REQ-26, E01-REQ-27, E01-REQ-28, E01-REQ-29, E01-REQ-30, E01-REQ-31, E01-REQ-32, E01-REQ-33; INV-2, E01-INV-2

**Problem:** `:protocol` пуст: у сборки есть только пустой модуль, поэтому нет ни реестра тринадцати кадров, ни кодека, ни фрагментации, ни криптопримитивов, и G2 нечем проверять. Все последующие истории E01..E06 пишут и читают кадры, которых пока не существует.

**Approach:** Положить в `:protocol` канонический `SCHEMA-v1.md`, типы `Version`/`FrameType`/`Frame`/`FrameCodec`, раскладки тринадцати payload-ов, bulk-фрагментатор со сборкой по `(type, messageId)` и таймаутом 400 мс, криптопримитивы HKDF/PBKDF2/`pair_proof.tag`; закрепить байты 22 golden-векторами (13 по типу + 3 крипто + 6 граничных) с фиксированными hex-дампами и включить `gradle/verification-metadata.xml` (долг VM-1).

## Boundaries & Constraints

**Always:** E01-INV-2 — `:protocol` не импортирует `android.*`/`androidx.*`, ввод-вывод, часы, логгеры, случайность, сериализацию и корутины; время, случайность и MTU приходят аргументами, `checkProtocolPurity` остаётся зелёной и не ослабляется. AD-4 — заголовок 4 байта `version|type|seq|flags`, little-endian, `telemetry`/`position` ровно 20, `hello` ровно 19, bulk ≤ 180. AD-5 — версия в каждом кадре (`0x10`), новый смысл — новый тип, неизвестный тип игнорируется, неизвестный major отбрасывается. AD-6 — `pair_proof` payload 28 (`sessionId` 4 + `nonce` 8 + `tag` 16), кадр 32. ADR-002 — версии только в `gradle/libs.versions.toml`, сборка только через `gradlew.bat`.

**Never:** не писать код сопряжения, транспорта, очереди, журнала и приложений (s03..s09); не писать `docs/journal-format-v1.md` (s09); не менять `build-logic`, `:primary`, `:companion`, `settings.gradle.kts`, `gradle.properties`; не ослаблять сканер чистоты; не коммитить, не создавать ветки и не пушить.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-16 | HAPPY_PATH | любой кадр на кодирование | байт 0 = `0x10` (major 1, minor 0) | — |
| E01-REQ-17 | HAPPY_PATH | `SCHEMA-v1.md` и реестр кодека | ровно 13 типов, коды `0x01..0x32`, каждый кодируется и декодируется | расхождение ломает тест реестра |
| E01-REQ-18/19 | HAPPY_PATH | `telemetry`, `position` | ровно 20 байт при любом MTU | 19 или 21 → `Malformed`/`Oversize` |
| E01-REQ-20 | HAPPY_PATH | `ack`, `hello`, `time_sync`, `media_command`, `ride_control` | 7/19/12/6/5 байт, не больше 20 | 21 байт малого кадра → `Oversize` |
| E01-REQ-21 | ERROR_CASE | bulk 181 байт | отброс | `Oversize`, счётчик `oversize` |
| E01-REQ-22 | HAPPY_PATH | bulk 150 байт при `attPayload` 20 | 11 фрагментов по 14 байт данных | `attPayload` < 7 → отказ |
| E01-REQ-23 | HAPPY_PATH | фрагменты одного сообщения | общий `messageId`, растущий `fragmentIndex` | > 16 фрагментов → отказ |
| E01-REQ-24 | HAPPY_PATH | сборка по `(type, messageId)` | исходный кадр восстанавливается | разные `messageId` не склеиваются |
| E01-REQ-25 | ERROR_CASE | пропущен фрагмент, часы +400 мс | всё сообщение отброшено | `TimedOut`, `fragmentTimeout` |
| E01-REQ-26 | ERROR_CASE | неполная сборка | `Complete` не возвращается, половины нет | — |
| E01-REQ-27 | ERROR_CASE | тип `0x7F` | `UnknownType` | `unknownType` +1, без исключения |
| E01-REQ-28/29 | ERROR_CASE | major `0x20`, первый байт `0x00`/`0xFF` | `UnsupportedVersion`, кадр не доходит до логики | `badVersion` +1; `hello` ≤ 1 / 5 с |
| E01-REQ-30 | ERROR_CASE | диапазоны версий не пересекаются | явное `Incompatible` | — |
| E01-REQ-31 | ERROR_CASE | обрезанные/битые байты | `Malformed` | ни одного `throw` наружу |
| E01-REQ-32 | ERROR_CASE | кадр длиннее объявленного максимума | отброс | `Oversize` + счётчик |
| E01-REQ-33 | HAPPY_PATH | кириллица и эмодзи на границе | обрезка по code point, валидный UTF-8 | — |

</frozen-after-approval>

## Code Map

- `protocol/SCHEMA-v1.md` — новый канонический реестр: заголовок, 13 строк типов, раскладки, фрагментация, версии. Его читает тест реестра.
- `protocol/build.gradle.kts` — не менять: `testImplementation` уже приходит из `VeloKotlinJvmPlugin` (`junit`, `kotlin-test`).
- `build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt` — таблица запретов, которую новый `src/main` обязан не задеть; сканер не трогать.
- `gradle/libs.versions.toml` — `junit = 4.13.2`, `kotlin-test = 2.5.0` уже есть; правок не требует, каталог не расширять.
- `protocol/src/main/kotlin/com/velocompanion/protocol/` — новый код: `Version.kt`, `FrameType.kt`, `FrameFlags.kt`, `Frame.kt`, `FrameCodec.kt`, `Fragmentation.kt`, `HelloRateLimiter.kt`, `Utf8.kt`, `payload/*.kt`, `crypto/{Hkdf,PinKdf,KeyConfirmation}.kt`.
- `protocol/src/test/kotlin/com/velocompanion/protocol/` — новые тесты: `GoldenVectorTest.kt` (13+3+6 векторов), `CodecContractTest.kt` (round-trip, границы, malformed), `FragmentationTest.kt`, `Utf8Test.kt`, `SchemaRegistryTest.kt`.
- `.gitignore` не трогать; `gradle/verification-metadata.xml` — новый файл, генерируется wrapper'ом.
- Не трогать: `_bmad/`, `_bmad-output/` кроме этого плана, `settings.gradle.kts`, `gradle.properties`, `:primary`, `:companion`.

## Tasks & Acceptance

**Execution:**
- [x] `protocol/SCHEMA-v1.md` — реестр тринадцати типов, заголовок, раскладки, правила версий, MTU и фрагментации — E01-REQ-16, E01-REQ-17, E01-REQ-22.
- [x] `protocol/src/main/kotlin/com/velocompanion/protocol/Version.kt`, `FrameType.kt`, `FrameFlags.kt`, `Frame.kt` — типы контракта, 13 кодов, флаги, неизменяемый `Frame` — E01-REQ-16..20.
- [x] `.../payload/*.kt` — 13 раскладок с little-endian полями и точными длинами — E01-REQ-17..20, E01-REQ-33.
- [x] `.../FrameCodec.kt` — encode/decode, `DecodeResult`, `DecodeCounters`, проверки версии/типа/длины, без исключений на decode — E01-REQ-21, E01-REQ-27..32.
- [x] `.../Fragmentation.kt` — нарезка по `attPayload − 6`, ≤ 16 фрагментов, сборка по `(type, messageId)`, таймаут 400 мс — E01-REQ-22..26.
- [x] `.../HelloRateLimiter.kt` — не более одного `hello` в 5 с на инъекции времени — E01-REQ-28.
- [x] `.../Utf8.kt` — длины в байтах и обрезка по границе code point — E01-REQ-33.
- [x] `.../crypto/{Hkdf,PinKdf,KeyConfirmation}.kt` — HKDF-SHA256, PBKDF2-HMAC-SHA256, `pair_proof.tag` с constant-time сравнением — E01-REQ-17 (вектор `pair_proof`).
- [x] `protocol/src/test/.../GoldenVectorTest.kt` — 22 фиксированных hex-вектора, ни один не вычисляется из кода под тестом — G2.
- [x] `protocol/src/test/.../{CodecContractTest,FragmentationTest,Utf8Test,SchemaRegistryTest}.kt` — round-trip всех типов, границы 0/20/21/180/181, malformed, SST.
- [x] `gradle/verification-metadata.xml` — сгенерировать `.\gradlew.bat --write-verification-metadata sha256 assembleDebug test`, затем прогнать G1 с включённой верификацией — VM-1.

**Acceptance Criteria:**
- E01-REQ-16: WHEN кадр кодируется, byte 0 shall быть `0x10`.
- E01-REQ-17: WHEN тест читает `SCHEMA-v1.md` и реестр, both shall перечислять ровно 13 типов с теми же кодами.
- E01-REQ-18/19: WHEN кодируются `telemetry` и `position`, each shall быть ровно 20 байт.
- E01-REQ-20: WHEN кодируются пять малых кадров, each shall быть не длиннее 20 байт.
- E01-REQ-21: WHEN кадр или собранное сообщение длиннее 180 байт, `:protocol` shall отказать.
- E01-REQ-22..25: WHEN bulk-сообщение больше `attPayload`, `:protocol` shall резать по `attPayload − 6`, маркировать `messageId`/`fragmentIndex` и отбрасывать неполную сборку через 400 мс.
- E01-REQ-27/28/29/31/32: WHEN декодер видит неизвестный тип, неизвестный major, первый байт вне `0x1x`, битые байты или oversize, it shall вернуть значение `DecodeResult` и увеличить счётчик, не бросая исключение.
- E01-REQ-30: WHEN диапазоны версий не пересекаются, согласование shall вернуть `Incompatible`.
- E01-REQ-33: WHEN строка обрезается, граница shall приходиться на code point.
- G2: WHEN `.\gradlew.bat :protocol:test` запускается, it shall исполнить 22 вектора и round-trip, а не показать `NO-SOURCE`.
- VM-1: WHEN `.\gradlew.bat check`, `assembleDebug` и `test` запускаются с `gradle/verification-metadata.xml`, all shall быть зелёными.

## Design Notes

- Раскладки — руками на `java.nio.ByteBuffer` с `LITTLE_ENDIAN`; никакой рефлексии и сериализации. Каждый payload сам знает свою длину и validates её в конструкторе; `FrameCodec` только склеивает заголовок и payload.
- `FramePayload` — `sealed interface` с `frameType` и `encode()`; фрагмент — отдельный `FragmentPayload` (`messageId`, `fragmentIndex`, `data`), поэтому фрагмент никогда не притворяется целым `notification`/`pair_proof`.
- `decode` сначала проверяет длину ≥ 4, потом версию, потом тип, потом верхнюю границу типа; неизвестный тип не разбирается вовсе. `DecodeResult` — `sealed interface` из `Decoded`/`UnknownType`/`UnsupportedVersion`/`Malformed`/`Oversize`.
- `BulkFragmenter.fragment(frame, attPayload, messageId)` использует `frame.seq` как первый `seq` и инкрементирует его на каждом фрагменте; чанк — `attPayload − 6`, `FRAGMENT_START` — признак фрагмента на всех фрагментах, `FRAGMENT_MORE` — только там, где есть продолжение. `BulkReassembler.accept(frame, nowMillis)` собирает по `(type, messageId)`, `expire(nowMillis)` отдаёт `TimedOut` через 400 мс и очищает состояние; `Complete` отдаёт кадр только после полной сборки.
- `KeyConfirmation.pairProofTag` = `HMAC-SHA256(pairingKey, "vc/proof/v1" ‖ sessionId:u32le ‖ nonce:8 ‖ major:u8 ‖ minor:u8)[0..15]`; сравнение — `MessageDigest.isEqual`, не `==`.
- Векторные hex-дампы получены независимой реализацией (Python `hashlib`/ручная упаковка) и вписаны в тест литералами; при расхождении правится код, а не вектор.

## Verification

**Commands:**
- `.\gradlew.bat :protocol:test` — expected: `BUILD SUCCESSFUL`, тесты исполнены (не `NO-SOURCE`), 22 вектора зелёные.
- `.\gradlew.bat check` — expected: `BUILD SUCCESSFUL`, `:protocol:checkProtocolPurity` и `:protocol:test` в графе задач.
- `.\gradlew.bat assembleDebug` — expected: `BUILD SUCCESSFUL`, два APK.
- `.\gradlew.bat test` — expected: `BUILD SUCCESSFUL`, `:protocol:test` исполняет тесты.
- `.\gradlew.bat --write-verification-metadata sha256 assembleDebug test` затем повторные `check`/`assembleDebug`/`test` — expected: зелёные с проверкой зависимостей.

**Observed 2026-12-10 (после правок ревью):**
- `.\gradlew.bat :protocol:test --rerun-tasks` → `> Task :protocol:test`, `BUILD SUCCESSFUL in 27s`; JUnit XML: `tests=69 failures=0 errors=0` (`GoldenVectorTest` 22, `CodecContractTest` 23, `FragmentationTest` 12, `Utf8Test` 6, `SchemaRegistryTest` 3, `DecoderFuzzTest` 2, `GoldenVectorSetTest` 1).
- `.\gradlew.bat check` → `> Task :protocol:checkProtocolPurity`, `> Task :protocol:test`, `> Task :protocol:check`, `BUILD SUCCESSFUL in 18s`.
- `.\gradlew.bat lint` → `BUILD SUCCESSFUL`.
- `.\gradlew.bat assembleDebug` → `BUILD SUCCESSFUL`; `primary-debug.apk` 29 351 322 B, `companion-debug.apk` 11 543 042 B.
- `.\gradlew.bat test` → `BUILD SUCCESSFUL`; `:protocol:test` в графе, `:primary:testDebugUnitTest`/`:companion:testDebugUnitTest` — `NO-SOURCE` (тестов приложений нет).
- С включённой верификацией все команды зелёные; подмена sha256 `junit-4.13.2.jar` даёт `Dependency verification failed for configuration ':protocol:detachedConfiguration2'`, то есть проверка действительно включена.

**Наблюдаемое первой редакции (до правок ревью):** `:protocol:test` — 59 тестов; лимиты `media_metadata` 64/96/96 и `CodecContractTest` 17 — заменено правками ниже.

## Implementation Notes

- 2026-12-10 — Реализовано ровно то, что в плане: `Version`, `FrameType`, `FrameFlags`, `Frame`, `FrameCodec`, `Fragmentation`, `HelloRateLimiter`, `Utf8`, тринадцать payload-ов, `crypto/{Hkdf,PinKdf,KeyConfirmation}` и `protocol/SCHEMA-v1.md`. `build.gradle.kts` и `build-logic` не тронуты: `junit` и `kotlin-test` уже стояли в каталоге и на тестовом classpath.
- 2026-12-10 — **Семантика фрагментных битов.** `FRAGMENT_START` стоит на каждом фрагменте, а `FRAGMENT_MORE` — только там, где есть продолжение. Иначе последний фрагмент (без обоих битов) неотличим от целого кадра того же типа, и кодек не может его разобрать. ADR-004 фиксирует это правило и маршрутизацию `(0,1)` → `bad_fragment`; записано также в `SCHEMA-v1.md`, `FrameFlags` и `Fragmentation`.
- 2026-12-10 — **Требование исправлено, расхождение закрыто.** `E01-REQ-22` приведён к `attPayload − 6`: четыре байта общего заголовка плюс двухбайтный фрагментный заголовок лежат внутри кадра, поэтому при MTU 23 фрагмент несёт 14 байт данных, сообщение — не более 16 фрагментов, при потолке кадра 180 байт. Контракт эпика, тикет истории и код теперь говорят одно; формулировка `− 2` больше нигде не встречается.
- 2026-12-10 — Лимиты строк `media_metadata` — **player ≤ 48, title ≤ 48, artist ≤ 32** байта UTF-8 (ADR-008): payload 132, кадр 136, запас 44 байта до потолка 180. Прежние 64/96/96 из первой редакции давали payload 260 и кадр 264 — это было нарушение потолка, а не альтернативные лимиты. `encode()` теперь тотален: поля режутся по границе code point в порядке artist → title → player, сумма структурно ≤ 132, и при любой обрезке выставляется `b4 TRUNCATED`.
- 2026-12-10 — Golden-векторы V01..V13 и V17 получены независимой упаковкой на Python, V14 — RFC 5869 test case 1, V15 — `hashlib.pbkdf2_hmac`, V16 — `hmac`. Ожидаемые значения вписаны в тест литералами; ни один вектор не вычисляется кодеком под тестом.
- 2026-12-10 — `gradle/verification-metadata.xml` сгенерирован командой `.\gradlew.bat --write-verification-metadata sha256 assembleDebug test` (386 компонентов, включая `junit` 4.13.2, `kotlin-test` 2.5.0 и `kotlin-test-junit` 2.5.0).
- 2026-12-10 — Обзор: независимый quick-lens не запускался, субагенты на этой глубине недоступны (`lenses_ran: []`). Самопроверка — в Review Triage Log; prompt для свежей сессии лежит рядом: `story-e01-s02-frame-contract-plan.quick.md`.

## Review Triage Log

- 2026-12-10 — self-review (quick, без субагента): проверены `E01-REQ-16..33`, `INV-2`/`E01-INV-2`, 22 вектора и матрица I/O.
  - `medium` → patch: последний фрагмент нельзя пометить «первым» по ADR-004 и одновременно отличить от целого кадра; `FRAGMENT_START` стал признаком фрагмента на всех фрагментах, `FRAGMENT_MORE` — признаком продолжения; записано в трёх местах. Known-bad state: последний фрагмент декодировался как `Malformed`, сообщение не собиралось.
  - `low` → patch: лимиты строк `media_metadata` были выдуманы; после второго ревью заменены на нормативные 48/48/32 из ADR-008 (кадр 136), а граница 180/181 стала честно синтетической.
  - `false` — `E01-REQ-22` «`attPayload − 2`»: закрыто правкой требования 2026-12-10 — текст теперь `attPayload − 6`, как в ADR-004 и в коде; тикет, контракт и реализация согласованы.
  - `false` — «`FrameCodec.decode` может бросить на фрагменте с большими данными»: порядок проверок (длина кадра → фрагментные флаги → размер данных → `FragmentPayload`) закрывает путь; тест `fragment payload longer than its type allows is rejected` проверяет конструктор.
  - `defer` — независимый обзор другой моделью: субагенты недоступны в этом запуске, prompt вынесен в `story-e01-s02-frame-contract-plan.quick.md`.

- 2026-12-10 — review round 2 (`changes_requested`, 1 blocker + 1 major + minor). Golden-векторы подтверждены независимым пересчётом на Python и не менялись.
  - **F-1 `blocker` → patch.** `media_metadata` 64/96/96 давали payload 260 и кадр 264 — выше потолка 180. Поставлены нормативные ADR-008 лимиты 48/48/32: payload 132, кадр 136; SCHEMA, план и тесты обновлены.
  - **F-2 `major` → patch.** `encode()` бросал `IllegalArgumentException` на реальных длинных метаданных. Обрезка artist → title → player по границе code point сделана структурной, сумма ≤ 132, `encode()` тотален для любых строк; тест «over-limit media strings always fit and never throw».
  - **F-2/F-6 `major` → patch.** Добавлен b4 `TRUNCATED` в `FrameFlags`, `KNOWN_BITS`, `SCHEMA`, и он автоматически выставляется кодеком при обрезке media/notification; тесты 136/127 байт с флагом.
  - **F-3 `minor` → patch.** `(START=0, MORE=1)` теперь `Malformed` + `DecodeCounters.badFragment`; reassembler тоже отбрасывает фрагмент без START. Тест `start zero more one is bad fragment`, счётчик в `totals()` и SCHEMA.
  - **F-4 `minor` → patch.** `SchemaRegistryTest` парсит колонку размера реестра и размеры кадра/payload из потиповых секций и сверяет все 13 строк с `FrameType`; замена 40→36 в SCHEMA теперь ломает тест.
  - **F-5 `minor` → patch.** `DecoderFuzzTest`: 5 000 детерминированных массивов (seed 20261210), инвариант «успех — ноль счётчиков, отброс — ровно один»; пустой `assertNotNull` убран.
  - **F-7 `minor` → patch.** Один `FrameType.FRAGMENT_HEADER_BYTES` на `FragmentPayload`/`BulkFragmenter`/`FrameCodec`; транскрипт `KeyConfirmation` собран через `SESSION_ID_BYTES`/`NONCE_BYTES`/`VERSION_BYTES`.
  - **F-8 `minor` → patch.** Implementation Notes и Observed исправлены: 48/48/32 вместо ложной арифметики, числа тестов взяты из JUnit XML (68; `CodecContractTest` 22).
  - **F-10 `minor` → patch.** `accept()` возвращает `ReassemblyAcceptance(expired, result)`; `Discarded` несёт `DiscardReason` (`NOT_A_FRAGMENT`, `ORPHAN`, `OUT_OF_ORDER`, `OVERSIZED`, `MALFORMED`).
  - **F-11 `minor` → patch.** Биты уровня сообщения (`ACK_REQUESTED`, `RESPONSE`, `TRUNCATED`) несёт только первый фрагмент и собранный кадр; тест `message bits are carried once by the first fragment`.
  - **F-12 `minor` → patch.** Тесты 150/180 заменены на документированную максимальную форму 136 байт (10 фрагментов); граница 180/181 названа синтетической и проверяет только длину.
  - **F-13 `minor` → patch.** После тотального `encode()` сравнение и `hashCode` кадров с переполненным payload не бросают; тест на это есть.

- 2026-12-10 — review round 3 (`accept_with_nits`): закрыты четыре нита.
  - **N-2 → patch.** `SCHEMA-v1.md` больше не обещает «читать как 0» для b5–b7: получатель сохраняет эти биты и не придаёт им смысла — ровно как в `FrameFlags` и в тесте `0xE0`.
  - **N-6 → patch.** Строка `bad_fragment` в SCHEMA расширена на все три случая: нет `START`, `fragmentIndex ≥ 16`, данные фрагмента длиннее payload типа.
  - **N-4 → patch.** `TRUNCATED` объявлен производным битом: `Frame.equals`/`hashCode` сравнивают `flags` без него, поэтому кадр с переполненным payload равен своему `decode(encode())`; тест `over-limit media frame equals its decoded form` это фиксирует.
  - **N-5 → patch.** Тест детерминизма seed больше не проверяет `kotlin.random.Random`: два прогона одного seed дают одинаковую последовательность `DecodeResult` (хеш кодированных кадров), то есть проверяется кодек.
  - Устаревший абзац плана «в коде сейчас 64/96/96, расхождение не закрыто» удалён: в Implementation Notes осталось одно утверждение — 48/48/32.
