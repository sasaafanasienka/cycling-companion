---
id: ADR-002
title: "Pinned toolchain behind a Gradle wrapper and a version catalog"
status: accepted
date: 2026-12-09
updated: 2026-12-10
deciders: [architect, product owner]
binds: [E01]
related: [AD-2, AD-11]
---

# ADR-002 — Pinned toolchain behind a Gradle wrapper and a version catalog

## Context

В репозитории не было wrapper'а, ни `java`, ни `gradle` в PATH (AGENTS.md). Версии Gradle, AGP, Kotlin и Compose выбирает архитектор, а кладёт их первая история — E01. Неверная тройка версий проявляется не сразу: сборка «почти работает», падает на lint, KSP или на deprecation в конфигурации, и каждый следующий эпик спорит с первым.

Проверено на 2026-12-09: текущий Gradle — 9.9.3 ([services.gradle.org](https://services.gradle.org/versions/current)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17, Build-Tools 36.0.0, поддерживает API до 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)); Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); на тот момент последним стабильным Compose BOM был 2026.12.00 ([Google Maven](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/maven-metadata.xml)).

**Поправка от 2026-12-10 по факту первой истории.** Два исходных утверждения оказались неверны, и владелец продукта согласился привести ADR к реальности, а не подгонять реальность под ADR:

1. **Compose BOM 2026.12.00 не годится.** Его AAR-метаданные требуют `minCompileSdk=37` (Compose 1.13.1, material3 1.5.0), а `compileSdk` 37 в этом решении отложен. Собрано на BOM **2026.06.01** (Compose 1.11.4, material3 1.4.0, `minCompileSdk=35`) — это самый новый BOM, чьи метаданные проверены; промежуточные 2026.08.00, 2026.09.00 и 2026.11.01 не проверялись (N-5). По тому же правилу `androidx.core:core-ktx` берётся **1.18.0**, а не 1.19.1 (1.19.x требует 37).
2. **AGP 9.4.1 не принимает внешний KGP «как есть».** С встроенным Kotlin — «no longer required since AGP 9.0»; с `android.builtInKotlin=false` без второго флага — «not compatible with AGP's 9.0 new DSL». Собирается только пара флагов `android.builtInKotlin=false` + `android.newDsl=false`.

Обе поправки не меняют архитектуру: `:protocol` по-прежнему на внешнем KGP, схема кадров не тронута, `minSdk` 26/29 не тронуты.

## Decision

### Итоговая таблица версий

| Компонент | Версия | Обоснование |
|---|---|---|
| Gradle (wrapper) | 9.8.1 | верхняя граница полной поддержки KGP 2.5.0 |
| AGP | 9.4.1 | верхняя граница полной поддержки KGP 2.5.0 (9.5.x уже вне неё) |
| Kotlin / KGP | 2.5.0 | единственный компилятор Kotlin в сборке |
| Compose compiler plugin | 2.5.0 | версионируется с Kotlin |
| Compose BOM | **2026.06.01** | самый новый BOM, чьи AAR-метаданные проверены против `compileSdk` 36: Compose 1.11.4, material3 1.4.0, `minCompileSdk=35`. Между ним и 2026.12.00 есть 2026.08.00, 2026.09.00 и 2026.11.01 — их метаданные **не проверялись**; 2026.12.00 требует `compileSdk` 37 |
| `androidx.core:core-ktx` | **1.18.0** | 1.19.x требует `minCompileSdk=37` |
| `androidx.activity:activity-compose` | **1.13.0** | вне BOM, `minCompileSdk` ≤ 36 |
| `androidx.lifecycle` | 2.11.1, **в каталоге нет** | согласовано; запись и подключение приезжают в s09 вместе с настройками |
| `androidx.datastore:datastore-preferences` | 1.3.0, **в каталоге нет** | согласовано; запись и подключение приезжают в s09 |
| `org.jetbrains.kotlinx:kotlinx-coroutines` | 1.11.0, **в каталоге нет** | согласовано; запись и подключение приезжают в s03 вместе с первым потребителем |
| `org.maplibre.gl:android-sdk` | 13.8.0, **закрепляется в E03** | решение владельца 2026-12-09; строки в `gradle/libs.versions.toml` пока **нет** — она появляется в E03 вместе с первой картой, только в `:companion` |
| JDK / toolchain / JVM target | 17 | `jvmToolchain(17)` в конвенции; резолвится foojay-резолвером, при отсутствии JDK — скачивается |
| SDK Build-Tools | **36.0.0** | установлен вместе с platform android-36 |
| `compileSdk` / `targetSdk` | **36 / 36** | зафиксировано; 37 — только отдельным решением |
| `minSdk` | 26 `:companion`, 29 `:primary` | AGENTS.md, OQ-6, INV-11 |

Правило «каталог — единственный источник версий» действует для всего, что каталог содержит; каталог держит только то, что сборка реально резолвит, и пустых заготовок в нём нет. Три строки таблицы — согласованные, но ещё не закреплённые пины (lifecycle, datastore, coroutines): записи появятся в той истории, которая подключит зависимость. MapLibre — то же самое, только с E03.

### Правило `compileSdk` и зависимостей

`compileSdk` держится на **36** вместе с `targetSdk` 36. Зависимость, у которой в AAR-метаданных `minCompileSdk=37` (файл `META-INF/com/android/build/gradle/aar-metadata.properties`), **не берётся**, пока не появится отдельное решение о 37. Это правило, а не предпочтение: AGP падает на такой зависимости с явным сообщением, поэтому «случайно взяли» видно сразу, но ценой красной сборки.

Порядок действий при добавлении или обновлении зависимости:

1. Проверить `minCompileSdk` в AAR-метаданных до правки каталога, а не после красной сборки.
2. Если `minCompileSdk > 36` — либо взять предыдущую версию, либо не брать зависимость вовсе.
3. Исключение возможно только отдельным ADR, который одновременно поднимает `compileSdk`, `targetSdk` и перепроверяет поведенческие изменения API 37.

### Флаги AGP 9.4.1 (известное ограничение)

В `gradle.properties`:

```properties
android.builtInKotlin=false
android.newDsl=false
```

Почему так: без первого флага AGP сам приносит KGP (в этом случае — 2.2.10) и внешний `org.jetbrains.kotlin.android` отвергается как «no longer required since AGP 9.0»; без второго AGP отвергает внешний KGP как «not compatible with AGP's 9.0 new DSL». Пара флагов сохраняет KGP 2.5.0 **единственным** источником версии Kotlin для всех трёх модулей, включая `:protocol` на `org.jetbrains.kotlin.jvm`. Альтернатива — встроенный Kotlin — дала бы два компилятора в одной сборке (2.2.10 для приложений, 2.5.0 для `:protocol`) и расхождение языка.

**Радиус поражения больше, чем «два флага».** `android.newDsl=false` оставляет сборку на legacy variant API: `applicationVariants`, `testVariants`, `unitTestVariants` объявлены obsolete во всех модулях и **удаляются в AGP 10**. Это не косметика: любой код, который читает варианты через эти коллекции, придётся переписать на новый API, а `build-logic` — на новый DSL. Поэтому при переходе на AGP 10 уходят **три вещи одновременно**: `android.builtInKotlin=false`, `android.newDsl=false` и legacy variant API; вместе с ними `:protocol` переезжает на версию KGP, которую приносит AGP. Это миграция, а не «снять два флага».

**План выхода:** при переходе на AGP 10 либо переезжаем на встроенный Kotlin и фиксируем KGP от AGP как единственный (тогда `:protocol` тоже переводится на эту версию, а вариант-API переписывается), либо ждём AGP, который снова разрешит внешний KGP. Решение о переходе — **отдельный ADR** с оценкой миграции `build-logic` и всех обращений к вариантам, а не молчаливая правка версии в каталоге.

### Toolchain: `jvmToolchain(17)`, foojay и `.java-version`

Пин toolchain — **`jvmToolchain(17)`** в convention-плагинах (`velocompanion.android.app`, `velocompanion.kotlin.jvm`). Это единственное место, где задана версия языка; в каталоге её нет и быть не может, потому что toolchain — свойство конвенции, а не зависимость.

Резолвит её **`org.gradle.toolchains.foojay-resolver-convention` 1.0.0**, подключённый как settings-плагин:

```kotlin
// фрагмент settings.gradle.kts: plugins {} идёт после блока pluginManagement
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
```

Это **единственный литерал версии вне `gradle/libs.versions.toml`**, и это обосновано: settings-плагины разрешаются до того, как каталог станет доступен, поэтому положить его в каталог нельзя. Если появится второй такой случай — он проходит через тот же ADR, а не «просто ещё одна строка в settings».

`.java-version` в корне (`17`) — **подсказка локальным version-manager'ам** (asdf, jenv, sdkman и подобным), а не механизм Gradle: Gradle этот файл не читает. Он существует, чтобы разработчик и CI получали один и тот же JDK до запуска сборки, и не должен читаться как «здесь Gradle берёт версию».

**Факт F-1 (закрыт историей 1.1).** На пустом `GRADLE_USER_HOME` сборка скачала JDK **17.0.21.1** с `api.foojay.io` (около 11 минут) и прошла зелёной. То есть пин — это версия языка 17, а не конкретная сборка JDK: локальный кэш машины содержит 17.0.19, чистая машина получит другую patch-сборку, и это нормально, пока выполняется `jvmToolchain(17)`.

**Честное следствие про сеть.** На холодной машине нужны **оба** адреса: `services.gradle.org` (дистрибутив Gradle, проверяется `distributionSha256Sum`) и `api.foojay.io` (JDK, если его нет локально). Офлайн-сборка возможна только с предустановленным JDK 17 — через `org.gradle.java.home`, локальный кэш `~/.gradle/jdks` или внутреннее зеркало toolchain'ов; иначе `assembleDebug` падает на резолве toolchain, а не на коде, и это надо понимать до первого офлайн-прогона.

### Wrapper: что проверено и какие ключи существуют

Bootstrap-генерация обёртки выполнена официальным дистрибутивом 9.8.1: `gradle wrapper --gradle-version 9.8.1 --distribution-type bin` (это опция задачи `wrapper`, а не свойство файла). Дальше — только `gradlew.bat`; bare `gradle` в проекте больше не вызывается.

`gradle-wrapper.properties` содержит только ключи, которые действительно существуют в Gradle:

```properties
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://services.gradle.org/distributions/gradle-9.8.1-bin.zip
distributionSha256Sum=dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f
networkTimeout=10000
validateDistributionUrl=true
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
```

Тип дистрибутива (`bin` или `all`) задаётся **в самом URL** — суффиксом `-bin.zip`; отдельного свойства `distributionType` не существует ни в одной версии Gradle, и добавлять его нельзя. Полный список допустимых ключей: `distributionBase`, `distributionPath`, `distributionUrl`, `distributionSha256Sum`, `networkTimeout`, `validateDistributionUrl`, `zipStoreBase`, `zipStorePath`; всё остальное — выдумка, которая тихо игнорируется.

Проверены две вещи, обе против опубликованных значений на `services.gradle.org`:

| Что | Значение | Итог |
|---|---|---|
| SHA-256 дистрибутива `gradle-9.8.1-bin.zip` | `dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f` | совпал |
| SHA-256 `gradle-wrapper.jar` из официального дистрибутива | `3b8a2577…7ce68e98` (полное значение — в логе bootstrap-истории) | совпал |

Сумма дистрибутива — проверяемое значение: несовпадение означает подмену и останавливает сборку. Хеш `gradle-wrapper.jar` проверяется отдельно, потому что именно jar исполняется при первом запуске и он единственный файл обёртки, который нельзя прочитать глазами.

### Convention-плагины: `Plugin<Project>`, а не precompiled script

В `build-logic` плагины реализованы обычными классами `Plugin<Project>` и зарегистрированы через блок `gradlePlugin {}`, а не precompiled script plugins (`*.gradle.kts` из первоначального скелета). Причина: `minSdk` и `namespace` обязаны приходить параметром расширения, а сеттеры должны писать в AGP DSL до его заморозки — в precompiled script это неудобно и легко получить «cannot change after locked» на первом же модуле с отличающимся `minSdk`.

Идентификаторы плагинов не изменились: `velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`.

### Verification metadata: вместе с первой внешней зависимостью, а не «до неё»

`gradle/verification-metadata.xml` в bootstrap-истории **не генерировался** и в её критерии приёмки не входил. Первоначальная формулировка «отдельная история E01 до первой истории с новой внешней зависимостью» оказалась невыполнимой: следующая история (s02, golden-векторы) сама добавляет тестовые зависимости — JUnit и `kotlin-test`, — которых в каталоге нет. «До» не существует: первая же история с внешней зависимостью и есть та, в которой metadata нужна.

Решение: **verification-metadata приезжает в s02, в одной истории с первой внешней зависимостью.** Порядок внутри истории: добавить `junit`/`kotlin-test` в каталог → сгенерировать `gradle/verification-metadata.xml` прогоном, который разрешает и тестовые конфигурации (`gradlew.bat --write-verification-metadata sha256 assembleDebug test`; прогон только `help` этого не сделает и записей по тестовым зависимостям не даст) → закоммитить файл → прогнать G1 с ним.

**Отслеживаемый пункт (не абзац):**

| Пункт | Что закрывает | Статус | Владелец |
|---|---|---|---|
| `VM-1` — `gradle/verification-metadata.xml` в git, G1 зелёный с ним | защита цепочки поставки для всех зависимостей, включая тестовые | **не выполнено**; откроется в s02 (golden-векторы) | E01 |

**Пока VM-1 не закрыт, действует явное правило:** каталог правит только та история, которая реально подключает зависимость (сейчас это s02), новых зависимостей вне каталога нет, а защита цепочки держится на трёх вещах — каталоге, ревью и сверенных хешах обёртки (дистрибутив и `gradle-wrapper.jar`). Это слабее криптографической проверки зависимостей, и в ADR это записано как долг, а не как «сделано».

## Alternatives considered

1. **`compileSdk` 37 ради BOM 2026.12.00.** Владелец отказался: это тянет поведенческие изменения Android 17 в MVP и расширяет поверхность проверки ради версии библиотеки, которая ничего не даёт продукту. Отвергнуто.
2. **Самые новые версии (Gradle 9.9.3, AGP 9.5.3).** KGP 2.5.0 не гарантирует их; выигрыш нулевой. Отвергнуто.
3. **AGP 8.x.** Уходит с поддержки, а Compose-стек и так уже свернут под `compileSdk` 36. Отвергнуто.
4. **Встроенный Kotlin AGP (`android.builtInKotlin=true`).** Меньше флагов, но два компилятора в одной сборке: 2.2.10 у приложений, 2.5.0 у `:protocol`. Отвергнуто до AGP 10 и отдельного ADR.
5. **Один флаг вместо двух.** Проверено: сборка не проходит ни с `builtInKotlin=false` в одиночку, ни с `newDsl=false` в одиночку. Отвергнуто фактом.
6. **Precompiled script plugins в `build-logic`.** Не дают чисто передать `minSdk`/`namespace` параметром и провоцируют правку DSL после заморозки. Отвергнуто.
7. **Версии в `build.gradle.kts` каждого модуля.** Три места правды. Отвергнуто.

## Consequences

- Тройка 9.8.1 / 9.4.1 / 2.5.0 остаётся единственной точкой, где все три таблицы совместимости говорят «полностью поддерживается»; Compose-стек подрезан под `compileSdk` 36, а не наоборот.
- Стек Compose отстаёт от последнего BOM на несколько минорных версий. Это осознанная плата за `compileSdk` 36; отставание снимается тем же ADR, который поднимет 37.
- Два deprecated-флага AGP — известный технический долг с датой: AGP 10. Вместе с ними уходит legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`), поэтому переход — миграция `build-logic` и перенос `:protocol` на KGP от AGP, а не снятие двух строк из `gradle.properties`. Это записано здесь, чтобы переход не выглядел «внезапной поломкой сборки».
- `:protocol` использует тот же KGP 2.5.0 и не знает ни одного AGP-флага: контракт не зависит от того, как собраны приложения. Переезд `:protocol` на версию KGP от AGP неизбежен только при переходе на AGP 10 — это часть того же ADR о миграции.
- Первая же красная сборка после обновления зависимости объясняется сообщением о `minCompileSdk`, а не «магией версий» — правило одно и проверяемое.
- Каталог пока не покрывает всё: MapLibre (E03), lifecycle и datastore (s09), coroutines (s03) согласованы, но записей нет, пока нет потребителя. Пока это так, утверждение «каталог — единственный источник» верно только для того, что в нём есть, и это честно записано в таблице.
- Verification metadata — открытый долг `VM-1`: до s02 подмена зависимости ловится каталогом, ревью и сверенными хешами обёртки, а не криптографически.

## Состояние машины на 2026-12-10

| Что | Состояние | Следствие |
|---|---|---|
| JDK 17 | Eclipse Adoptium **17.0.19** в `~/.gradle/jdks` — кэш этой машины | локально резолвится без сети; на чистом `GRADLE_USER_HOME` foojay скачивает свою сборку (в F-1 — 17.0.21.1). Пин держит версию языка 17, а не patch-сборку |
| Toolchain-резолвер | foojay 1.0.0 в `settings.gradle.kts`, `.java-version` = 17 | JDK приезжает сам при наличии сети; офлайн нужен предустановленный JDK 17 или зеркало |
| `JAVA_HOME` | JBR **21.0.10** | демон Gradle 9.x на 21, компиляция toolchain'ом 17 — поддерживается |
| Android SDK | platform **android-36**, build-tools **36.0.0** | `compileSdk` 36 и Build-Tools 36.0.0 доступны локально |
| Дистрибутив Gradle | после bootstrap 9.8.1 присутствует в кэше | повторная загрузка не нужна; сумма уже сверена |
| Сборка | `gradlew.bat` bootstrap-истории отработал | ветка `main` не затронута, рабочая ветка истории собрана |

## Verification

- `gradlew.bat --version` показывает Gradle 9.8.1; `distributionSha256Sum` в `gradle-wrapper.properties` равен `dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`, а SHA-256 `gradle-wrapper.jar` совпадает с официальным (`3b8a2577…7ce68e98`).
- В `gradle-wrapper.properties` нет несуществующих ключей: в частности, отсутствует `distributionType` — тип дистрибутива задан суффиксом `-bin.zip` в `distributionUrl`.
- `gradlew.bat assembleDebug`, `gradlew.bat test`, `gradlew.bat lint` зелёные; `lint` без ошибок `NewApi` (это же — гейт AD-11).
- `assembleDebug` не печатает предупреждений об obsolete variant API; если появятся — значит код читает `applicationVariants`/`testVariants`/`unitTestVariants` и его надо переписать до AGP 10.
- В собранных AAR нет зависимости с `minCompileSdk=37`: проверяется чтением `META-INF/com/android/build/gradle/aar-metadata.properties` у Compose-артефактов (ожидаемо 35 по BOM 2026.06.01) и у `core-ktx` 1.18.0 (ожидаемо ≤ 36; точное значение фиксируется в истории, которая его подключает).
- `gradlew.bat buildEnvironment` показывает KGP 2.5.0 и не показывает второго Kotlin-плагина; `:protocol` собирается тем же KGP.
- `settings.gradle.kts` применяет `org.gradle.toolchains.foojay-resolver-convention` 1.0.0, в корне лежит `.java-version` со значением `17`; в конвенции стоит `jvmToolchain(17)`.
- На пустом `GRADLE_USER_HOME` (`gradlew.bat -g <пустая-папка> assembleDebug`) сборка скачивает JDK с `api.foojay.io` и проходит зелёной; в PR приложить версию скачанной сборки (в F-1 — 17.0.21.1).
- Офлайн-прогон (`gradlew.bat --offline assembleDebug`) проходит с предустановленным JDK 17; без него падает на резолве toolchain с понятной ошибкой, а не на компиляции.
- В `gradle/libs.versions.toml` нет записей MapLibre (до E03), lifecycle и datastore (до s09), coroutines (до s03); каталог содержит только то, что сборка резолвит. Когда запись появится — зависимость подключена там, где она нужна (`:companion` для MapLibre).
- В `gradle.properties` присутствуют ровно два AGP-флага (`android.builtInKotlin=false`, `android.newDsl=false`), и в репозитории нет вызовов `gradle` без `w`.
- Плагины `velocompanion.android.app`, `.android.compose`, `.kotlin.jvm` зарегистрированы через `gradlePlugin {}` и разрешаются из `includeBuild("build-logic")`.
