---
id: ADR-001
title: "Two application modules and one pure-Kotlin protocol module"
status: accepted
date: 2026-12-09
deciders: [architect]
binds: [E01, E02, E03, E04, E05, E06]
related: [AD-1, AD-2, AD-3]
---

# ADR-001 — Two application modules and one pure-Kotlin protocol module

## Context

Инициатива — два приложения в одной Gradle-сборке (AGENTS.md), единственная связь — BLE, контракт — `:protocol`. Исходного кода ещё нет: модули создаёт E01. Соблазн brownfield-решений (общий `:core`, `:ui-kit`, `:data`) отсутствует, зато есть реальный риск: Android-типы протекут в контракт, и тогда оба приложения окажутся связаны через модуль, который нельзя протестировать без телефона.

## Decision

Ровно три включаемых модуля:

| Модуль | Плагин | `minSdk` | Что это |
|---|---|---|---|
| `:primary` | `com.android.application` | 29 | телефон в кармане: GPS, сеть, уведомления, медиасессии, GATT-сервер, сессия поездки |
| `:companion` | `com.android.application` | 26 | экран на руле: раскладка и центральная сцена, карта, пульт, GATT-клиент |
| `:protocol` | `org.jetbrains.kotlin.jvm` | — | кадры, версии, кодирование, фрагментация (без криптографии: её даёт системный bond, ADR-006) |

`settings.gradle.kts` содержит `include(":protocol", ":primary", ":companion")`. Зависимости: `:primary` и `:companion` видят `:protocol` через `implementation` (не `api`), друг друга — не видят вовсе. `:protocol` не зависит ни от чего, кроме `kotlin-stdlib`.

## Alternatives considered

1. **`:protocol` как `com.android.library`.** Даёт доступ к `Parcelable`, `Build`, `Log` — и этим ломает тестируемость: любой тест кодека становится instrumented. Отвергнуто.
2. **Kotlin Multiplatform `:protocol` с `androidMain`/`jvmMain`.** Позволяет разное поведение по платформам, а контракт должен вести себя одинаково на обоих телефонах. Лишняя структура для нулевой выгоды. Отвергнуто; вернуться при появлении iOS (OQ-3).
3. **Четвёртый модуль `:core` с общими настройками/логированием.** Общие вещи у приложений разные (журнал хоть и одного формата, но пишется локально в каждом приложении и требует своих часов и файлов), а платформенный код нельзя шарить без `android.library`. Отложено до появления реального дублирования.
4. **Один модуль `:app` с двумя flavor'ами.** Смешивает два `minSdk` и делает невозможным «ничего не поставлять в `companion` без проверки на устройстве» (AGENTS.md). Отвергнуто.

## Consequences

- `:protocol:test` работает на JVM без Android SDK и эмулятора — это основной гейт совместимости кадров (G2).
- Кодек нельзя «быстро поправить» через `Build.VERSION` или `Log` — придётся менять контракт осознанно.
- Дублирование кода между приложениями возможно и допустимо: два `FrameTransport`, две `PlatformCapabilities`. Общий код появляется только в `:protocol`.
- Сборка из трёх модулей остаётся быстрой (нет аннотационных процессоров, AD-14).

## Verification

- `gradlew.bat :protocol:test` проходит без подключённого устройства.
- `gradlew.bat :primary:dependencies` не содержит `project :companion`, и наоборот.
- В `protocol/src/main` нет импортов `android.*`/`androidx.*` (проверяется скриптом-сканером в `check`).
