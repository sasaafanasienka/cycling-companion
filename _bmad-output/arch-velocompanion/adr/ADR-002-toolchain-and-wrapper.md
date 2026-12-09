---
id: ADR-002
title: "Pinned toolchain behind a Gradle wrapper and a version catalog"
status: accepted
date: 2026-12-09
deciders: [architect]
binds: [E01]
related: [AD-2, AD-11]
---

# ADR-002 — Pinned toolchain behind a Gradle wrapper and a version catalog

## Context

В репозитории нет wrapper'а, ни `java`, ни `gradle` не в PATH (AGENTS.md). Версии Gradle, AGP, Kotlin и Compose выбирает архитектор, а кладёт их первая история — E01. Неверная тройка версий проявится не сразу: сборка «почти работает», падает на lint, KSP или на `Configuration.setVisible` deprecation, и каждый следующий эпик спорит с первым.

Проверено на 2026-12-09: текущий Gradle — 9.9.3 ([services.gradle.org](https://services.gradle.org/versions/current)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17, Build-Tools 36.0.0, поддерживает API до 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)); Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); последний стабильный Compose BOM — 2026.12.00 ([Google Maven](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/maven-metadata.xml)).

## Decision

| Компонент | Версия | Обоснование |
|---|---|---|
| Gradle (wrapper) | 9.8.1 | верхняя граница полной поддержки KGP 2.5.0 |
| AGP | 9.4.1 | верхняя граница полной поддержки KGP 2.5.0 (9.5.x уже вне неё) |
| Kotlin / KGP | 2.5.0 | текущий стабильный |
| Compose compiler plugin | 2.5.0 | версионируется с Kotlin |
| Compose BOM | 2026.12.00 | текущий стабильный |
| JDK / toolchain / JVM target | 17 | минимум AGP 9.x |
| Build-Tools | 36.0.0 | минимум AGP 9.5; для 9.4.1 подтверждает E01 |
| `compileSdk` / `targetSdk` | 36 | 37 доступен в AGP 9.5, вводится отдельным решением |
| `minSdk` | 26 `:companion`, 29 `:primary` | AGENTS.md, OQ-6, INV-11 |

Правила:

- Версии существуют только в `gradle/libs.versions.toml`; в `build.gradle.kts` литеральных версий нет.
- Вся сборка — через `gradlew`/`gradlew.bat`; `gradle` без wrapper'а не используется никогда.
- Kotlin применяется как `org.jetbrains.kotlin.android` (KGP), а не через встроенную поддержку Kotlin в AGP 9: один источник версии Kotlin для всех трёх модулей.
- `minSdk` задаётся параметром convention-плагина, а не в двух build-файлах.
- `:protocol` использует `org.jetbrains.kotlin.jvm` с тем же KGP.

## Alternatives considered

1. **Самые новые версии (Gradle 9.9.3, AGP 9.5.3).** Соблазнительно, но KGP 2.5.0 не гарантирует их; выигрыш нулевой — ни одна функция AGP 9.5 инициативе не нужна. Отвергнуто.
2. **AGP 8.x LTS-подобный ряд.** Старее, безопаснее по экосистеме, но AGP 8 уходит с поддержки, а Compose BOM 2026.12.00 требует свежего AGP. Отвергнуто.
3. **Встроенный Kotlin AGP 9 (`android.builtInKotlin`).** Меньше плагинов, но версия Kotlin тогда живёт в AGP и расходится с `:protocol`. Отвергнуто до отдельного решения.
4. **Версии в `build.gradle.kts` каждого модуля.** Три места правды. Отвергнуто.
5. **`compileSdk`/`targetSdk` 37 сразу.** Возможен, но тянет поведенческие изменения Android 17 в MVP без выгоды. Отложено (Explicitly deferred).

## Consequences

- Тройка 9.8.1 / 9.4.1 / 2.5.0 — единственная точка, где все три таблицы совместимости говорят «полностью поддерживается».
- E01 обязан положить `gradle-wrapper.jar`, `gradlew`, `gradlew.bat` и `gradle-wrapper.properties`; без них ни один гейт не запускается.
- Обновление любой из версий — отдельная история с прогоном G1 и G2.
- AndroidX-зависимости вне Compose BOM фиксируются при первом разрешении с `--write-verification-metadata`; это делает E01, а не архитектор.

## Состояние машины на 2026-12-09 (предупреждение, не блокер)

Проверено на рабочей машине перед первой сборкой:

| Что | Состояние | Следствие |
|---|---|---|
| JDK 17 | Eclipse Adoptium **17.0.19** уже скачан Gradle'ом в `~/.gradle/jdks` | toolchain 17 разрешается локально, без сети; `jvmToolchain(17)` не потянет загрузку JDK |
| `JAVA_HOME` | JBR **21.0.10** | демон Gradle 9.x запустится на 21 — это поддерживается; компиляция идёт toolchain'ом 17. Если понадобится жёстко — `org.gradle.java.home` на Temurin 17, но это не требуется |
| Android SDK | platform **android-36**, build-tools **36.0.0** присутствуют | `compileSdk` 36 и Build-Tools 36.0.0 доступны сразу; скачивание SDK не нужно |
| Дистрибутив Gradle | в кэше есть **8.14.3** и **9.4.1**, **9.8.1 отсутствует** | первая сборка скачает distribution (~130–150 МБ) из `services.gradle.org`; это требует сети и занимает время, но не является блокером |

Практические выводы для E01:

- В `gradle-wrapper.properties` указать `distributionUrl` на 9.8.1 и добавить `distributionSha256Sum` (значение берётся с `services.gradle.org`), чтобы первая же загрузка была проверяемой.
- Если сеть недоступна, временная работа на 9.4.1 допустима только для локальной проверки конфигурации: компиляция Kotlin 2.5.0 на Gradle 9.4.1 вне заявленного диапазона (8.14–9.8.1) и не считается зелёным гейтом.
- Не подменять wrapper на локальный `gradle` из кэша: это нарушает AGENTS.md и делает сборку невоспроизводимой.

## Verification

- `gradlew.bat --version` показывает 9.8.1; `gradlew.bat :protocol:build` и `gradlew.bat assembleDebug` зелёные.
- `gradlew.bat lint` не содержит ошибок `NewApi` (это же — гейт AD-11).
- В репозитории нет вызовов `gradle` без `w`; проверяется ревью и CI-скриптом.
- Первая сборка скачивает distribution 9.8.1 (в кэше машины его нет): в PR E01 приложить строку лога о загрузке и указанный `distributionSha256Sum`, чтобы следующий разработчик не скачивал непроверенное.
