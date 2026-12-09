---
tracker_id: ""
type: epic
title: "Link and session"
parent: "initiative-velocompanion"
covers: ["E01", "CAP-1", "CAP-2", "INIT-01"]
okrs: ["OKR-1", "OKR-4"]
invariants: ["INV-1", "INV-2", "INV-5", "INV-6", "INV-7", "INV-11", "INV-12", "INV-13"]
sources: ["_bmad-output/prd-velocompanion/prd-velocompanion.md", "AGENTS.md"]
companions: ["_bmad-output/arch-velocompanion/arch-velocompanion.md", "_bmad-output/arch-velocompanion/adr/"]
after: []
refined: false
risk: high
---

<!-- Тонкий эпик: Description, Outcome, OKRs, Invariants, границы, известные Done when, References. Requirements и Story Coverage Matrix появятся при refine. -->

# E01 — Link and session

## Description

Первый эпик инициативы: он кладёт Gradle-wrapper, три модуля (`:primary`, `:companion`, `:protocol`) и схему кадров v1, сопряжение по PIN с шифрованным линком, онбординг доступа и автоподключение. Когда эпик сделан, `companion` после перезапуска обоих приложений подключается сам, показывает состояние связи и заряд `primary` и получает кадры не реже 1 Гц; при выключенном BLE райдер видит объяснимое состояние, а не пустой экран. Опирается на [Epic map PRD](../../../prd-velocompanion/prd-velocompanion.md) и решения [архитектурного хребта](../../../arch-velocompanion/arch-velocompanion.md).

## Outcome

Райдер один раз сопрягает два телефона и дальше видит на руле живые данные первого устройства без ручных переподключений; доля таких поездок — не ниже 80% (OKR-1), первый кадр — не позже 8 с от старта сессии (OKR-4).

## OKRs

| ID | Measure | Baseline | Passable | Good | Excellent | How Measured | Owning Stories |
| --- | --- | --- | --- | --- | --- | --- | --- |
| OKR-1 | Доля поездок без ручного переподключения, % | нет продукта | 80% | 92% | 98% | журнал сессии: события reconnect на поездку | не нарезаны (тонкий эпик) |
| OKR-4 | Время от запуска сессии до первого кадра на `companion`, с | нет продукта | 8 | 4 | 2 | 20 холодных стартов в журнале сессии | не нарезаны (тонкий эпик) |

## Invariants

- **INV-1 — BLE-only link:** The system shall carry every frame between the primary and the companion over one BLE GATT connection.
- **INV-2 — Versioned frames:** WHEN either device receives a frame, the system shall discard the frame without a schema version from `:protocol`.
- **INV-5 — Explicit denied state:** IF a runtime permission is denied, THEN the companion shall show the denied state and keep the ride screen reachable.
- **INV-6 — Local only:** The system shall keep ride data, notification content, and settings on the two devices.
- **INV-7 — No telemetry:** The system shall not include telemetry, analytics, or crash reporting.
- **INV-11 — Android floor:** IF a device runs below API 26 (companion) or API 29 (primary), THEN onboarding shall stop with an unsupported-device message.
- **INV-12 — Encrypted link:** The system shall encrypt the BLE link between the primary and the companion before the first frame.
- **INV-13 — Primary owns ride metrics:** The companion shall take speed, distance, and session time from the primary.

## Scope from the PRD

Требования, которые эпик обязан закрыть (уточняются и детализируются при refine, не сейчас): R1 (пара запоминается и переподключение без действий), R2 (автопереподключение при разрыве), R3 (состояние связи и возраст последнего кадра), R4 (кадры не реже 1 Гц), R5 (кадр телеметрии ≤ 20 байт), R7 (`primary` останавливает поток по концу поездки).

Решения и ограничения, на которые эпик опирается: A-1 и OQ-9 (шестизначный PIN в онбординге, QR не делаем), A-2 (одна пара и один велосипед на сессию), A-4 (кадр ≤ 20 байт под MTU по умолчанию), OQ-12 и C-1 (исключение из оптимизации батареи только переходом в `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, без `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), OQ-6 и INV-11 (`minSdk` 26 / 29), C-3 и AGENTS.md (доступ к уведомлениям — special access, `requestPermissions` для него не существует), C-5 (реестр кадров v1 — двенадцать типов, а не пять).

## Done when

- G1: `gradlew.bat assembleDebug`, `gradlew.bat test` и `gradlew.bat lint` зелёные, сборка только через wrapper (ADR-002).
- G2: `:protocol:test` проходит golden-векторы всех двенадцати типов, round-trip и границы длин, включая неизвестный тип и неизвестную версию (ADR-003, ADR-004, ADR-005).
- G3: на двух устройствах до bond запись в характеристику кадров отклоняется ОС, после bond принимается, неверный PIN отклоняется и три отказа закрывают окно сопряжения (ADR-006, INV-12).
- OKR-4 «Passable» 8 с и хотя бы «Good» 4 с на 20 холодных стартах стенда A-8; OKR-1 ≥ 80% поездок без ручного переподключения по журналу сессии (AD-10, AD-14).
- R3 и R4 подтверждены журналом: состояние связи и возраст кадра видны, `telemetry` приходит не реже 1 Гц на 30-минутной поездке.
- INV-5 подтверждён экраном: при отказе в BLE-разрешениях и при отсутствии special access райдер видит явное состояние, а экран поездки остаётся достижимым.

## Boundaries

- Non-goal: показ показателей и профилей — это E02; эпик отвечает за доставку кадров, а не за их вёрстку.
- Non-goal: карта (E03), зона уведомлений (E04), пульт плеера (E05), интернет на `companion` (E06).
- Non-goal: запись истории поездок, облако и аккаунт; данные и ключи не покидают два устройства (INV-6).
- Non-goal: per-frame AEAD и полный PAKE (SPAKE2); шифрование даёт линк, PIN связывает пару (ADR-006, отложено в хребте).
- Touch point: Android BLE GATT и системный bonding — ОС владеет стеком, эпик объявляет права характеристики и не обходит их кодом.
- Touch point: Gradle wrapper, `gradle/libs.versions.toml`, три модуля и `build-logic` — кладёт этот эпик, остальные только потребляют (ADR-001, ADR-002).
- Touch point: `:protocol` и `protocol/SCHEMA-v1.md` — канонический реестр кадров принадлежит эпику; правки дальше идут новыми типами (AD-5).
- Touch point: `SessionJournal` и формат строки журнала — единственный источник чисел для OKR, кладёт эпик (AD-14).

## References

- parent — _bmad-output/initiative-velocompanion/initiative-velocompanion.md, section Capabilities
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Epic map, E01: Link and session
- prd — _bmad-output/prd-velocompanion/prd-velocompanion.md, section Requirements, INIT-01 — Ride session
- architecture — _bmad-output/arch-velocompanion/arch-velocompanion.md, sections AD-1..AD-6, AD-10, AD-11, AD-14, Frame catalog v1, Операционный конверт (G1..G3)
- architecture — _bmad-output/arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-004-frame-format-and-20-byte-budget.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-005-versioning-and-unknown-frames.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-006-link-encryption-and-pin-bound-pairing.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-010-energy-and-foreground-services.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-011-api-floor-and-guarded-paths.md
- architecture — _bmad-output/arch-velocompanion/adr/ADR-014-di-state-and-test-seams.md
- policy — AGENTS.md, sections Policy, Running and verifying, Corrections verified against the architecture spine

## Notes

- Decision: 2026-12-09 — E01 идёт первым и без зависимостей: он кладёт wrapper, три модуля и схему кадров v1, без него остальные эпики не начинаются (Epic map PRD, OQ-11).
- Decision: 2026-12-09 — главный риск эпика — BLE и агрессивное энергосбережение на старых Android, поэтому проверка идёт на стенде A-8, а не на эмуляторе (решение A-8, ADR-010).
- Open question: матрица инструментов на первой сборке (F-3) — совпадут ли Gradle 9.8.1, AGP 9.4.1 и Kotlin 2.5.0 с установленным JDK 17; снимается фактом зелёной сборки, владелец — первая история эпика.
- Assumption: риск взят как high, пока не нарезаны истории: без рабочей связки не проверяется ни один другой эпик.
