<!--
  Standalone Quick review lens for story-e01-s01-foundation (ticket 1.1).
  Regenerated 2026-12-10 after the accept_with_nits round (N-3..N-6) and the
  N-4 purity-scan fix. Paste the prompt below into a fresh session that shares
  this repository.

  NOTE: the diff also contains the architect's ADR-002 / arch-spine edits
  (F-9, F-17, VM-1 wording). Those are not this story's work — review the
  build shell only.
-->

---

Read `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md` — the plan holding the acceptance criteria, intent and both review rounds — and the files its frontmatter `context:` lists. Read `AGENTS.md` at the repository root; that is the rules. Then read the unified diff appended at the end of this file — it is the change under review.

Report unmet requirements, invariants, OKR measurement checks, or legacy acceptance criteria (citing traced IDs when present), broken rules, and bugs. Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list of findings only — no severity, priority, or ranking.

Review by inspection only. Do not modify code, run builds or tests, or invoke quality gates. Do not invoke any skill, and do not spawn subagents of your own — you are the reviewer. Return your findings as text in your final message.

Already-recorded context you should weigh rather than re-derive: round 1 was `changes_requested` (F-1..F-8, F-10..F-16, F-18) and round 2 was `accept_with_nits` (N-3..N-6); every item is answered in the plan's Implementation Notes and Review Triage Log. Report those only if a fix is wrong, incomplete, or has an unrecorded consequence. `gradle/verification-metadata.xml` (debt `VM-1`, s02), the adaptive launcher icon and the real theme are deliberately deferred and recorded as such.

---

## Unified diff from baseline `2e8e6b010b026f32e636847b04f0564803c4b4d6`
```diff
diff --git a/.gitattributes b/.gitattributes
new file mode 100644
index 0000000..5226eb8
--- /dev/null
+++ b/.gitattributes
@@ -0,0 +1,7 @@
+# Git-атрибуты: переводы строк и бинарные файлы (F-5).
+# Без них gradlew уходит в коммит с CRLF, а обёртка на Unix ломается.
+
+gradlew text eol=lf
+*.sh text eol=lf
+*.bat text eol=crlf
+*.jar binary
diff --git a/.gitignore b/.gitignore
index 2182bca..ae584d6 100644
--- a/.gitignore
+++ b/.gitignore
@@ -44,3 +44,19 @@ desktop.ini
 __pycache__/
 *.py[cod]
 .venv/
+
+# Android / Gradle (E01-REQ-11, AGENTS.md Policy)
+local.properties
+.gradle/
+.kotlin/
+.cxx/
+.externalNativeBuild/
+captures/
+*.jks
+*.keystore
+debug.keystore
+keystore.properties
+signing.properties
+*.iml
+*.apk
+*.aab
diff --git a/.java-version b/.java-version
new file mode 100644
index 0000000..98d9bcb
--- /dev/null
+++ b/.java-version
@@ -0,0 +1 @@
+17
diff --git a/_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md b/_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
index 361abd5..e4e6bd7 100644
--- a/_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
+++ b/_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
@@ -3,7 +3,8 @@ id: ADR-002
 title: "Pinned toolchain behind a Gradle wrapper and a version catalog"
 status: accepted
 date: 2026-12-09
-deciders: [architect]
+updated: 2026-12-10
+deciders: [architect, product owner]
 binds: [E01]
 related: [AD-2, AD-11]
 ---
@@ -12,67 +13,177 @@ related: [AD-2, AD-11]
 
 ## Context
 
-В репозитории нет wrapper'а, ни `java`, ни `gradle` не в PATH (AGENTS.md). Версии Gradle, AGP, Kotlin и Compose выбирает архитектор, а кладёт их первая история — E01. Неверная тройка версий проявится не сразу: сборка «почти работает», падает на lint, KSP или на `Configuration.setVisible` deprecation, и каждый следующий эпик спорит с первым.
+В репозитории не было wrapper'а, ни `java`, ни `gradle` в PATH (AGENTS.md). Версии Gradle, AGP, Kotlin и Compose выбирает архитектор, а кладёт их первая история — E01. Неверная тройка версий проявляется не сразу: сборка «почти работает», падает на lint, KSP или на deprecation в конфигурации, и каждый следующий эпик спорит с первым.
 
-Проверено на 2026-12-09: текущий Gradle — 9.9.3 ([services.gradle.org](https://services.gradle.org/versions/current)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17, Build-Tools 36.0.0, поддерживает API до 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)); Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); последний стабильный Compose BOM — 2026.12.00 ([Google Maven](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/maven-metadata.xml)).
+Проверено на 2026-12-09: текущий Gradle — 9.9.3 ([services.gradle.org](https://services.gradle.org/versions/current)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17, Build-Tools 36.0.0, поддерживает API до 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)); Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); на тот момент последним стабильным Compose BOM был 2026.12.00 ([Google Maven](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/maven-metadata.xml)).
+
+**Поправка от 2026-12-10 по факту первой истории.** Два исходных утверждения оказались неверны, и владелец продукта согласился привести ADR к реальности, а не подгонять реальность под ADR:
+
+1. **Compose BOM 2026.12.00 не годится.** Его AAR-метаданные требуют `minCompileSdk=37` (Compose 1.13.1, material3 1.5.0), а `compileSdk` 37 в этом решении отложен. Собрано на BOM **2026.06.01** (Compose 1.11.4, material3 1.4.0, `minCompileSdk=35`) — это самый новый BOM, чьи метаданные проверены; промежуточные 2026.08.00, 2026.09.00 и 2026.11.01 не проверялись (N-5). По тому же правилу `androidx.core:core-ktx` берётся **1.18.0**, а не 1.19.1 (1.19.x требует 37).
+2. **AGP 9.4.1 не принимает внешний KGP «как есть».** С встроенным Kotlin — «no longer required since AGP 9.0»; с `android.builtInKotlin=false` без второго флага — «not compatible with AGP's 9.0 new DSL». Собирается только пара флагов `android.builtInKotlin=false` + `android.newDsl=false`.
+
+Обе поправки не меняют архитектуру: `:protocol` по-прежнему на внешнем KGP, схема кадров не тронута, `minSdk` 26/29 не тронуты.
 
 ## Decision
 
+### Итоговая таблица версий
+
 | Компонент | Версия | Обоснование |
 |---|---|---|
 | Gradle (wrapper) | 9.8.1 | верхняя граница полной поддержки KGP 2.5.0 |
 | AGP | 9.4.1 | верхняя граница полной поддержки KGP 2.5.0 (9.5.x уже вне неё) |
-| Kotlin / KGP | 2.5.0 | текущий стабильный |
+| Kotlin / KGP | 2.5.0 | единственный компилятор Kotlin в сборке |
 | Compose compiler plugin | 2.5.0 | версионируется с Kotlin |
-| Compose BOM | 2026.12.00 | текущий стабильный |
-| JDK / toolchain / JVM target | 17 | минимум AGP 9.x |
-| Build-Tools | 36.0.0 | минимум AGP 9.5; для 9.4.1 подтверждает E01 |
-| `compileSdk` / `targetSdk` | 36 | 37 доступен в AGP 9.5, вводится отдельным решением |
+| Compose BOM | **2026.06.01** | самый новый BOM, чьи AAR-метаданные проверены против `compileSdk` 36: Compose 1.11.4, material3 1.4.0, `minCompileSdk=35`. Между ним и 2026.12.00 есть 2026.08.00, 2026.09.00 и 2026.11.01 — их метаданные **не проверялись**; 2026.12.00 требует `compileSdk` 37 |
+| `androidx.core:core-ktx` | **1.18.0** | 1.19.x требует `minCompileSdk=37` |
+| `androidx.activity:activity-compose` | **1.13.0** | вне BOM, `minCompileSdk` ≤ 36 |
+| `androidx.lifecycle` | 2.11.1, **в каталоге нет** | согласовано; запись и подключение приезжают в s09 вместе с настройками |
+| `androidx.datastore:datastore-preferences` | 1.3.0, **в каталоге нет** | согласовано; запись и подключение приезжают в s09 |
+| `org.jetbrains.kotlinx:kotlinx-coroutines` | 1.11.0, **в каталоге нет** | согласовано; запись и подключение приезжают в s03 вместе с первым потребителем |
+| `org.maplibre.gl:android-sdk` | 13.8.0, **закрепляется в E03** | решение владельца 2026-12-09; строки в `gradle/libs.versions.toml` пока **нет** — она появляется в E03 вместе с первой картой, только в `:companion` |
+| JDK / toolchain / JVM target | 17 | `jvmToolchain(17)` в конвенции; резолвится foojay-резолвером, при отсутствии JDK — скачивается |
+| SDK Build-Tools | **36.0.0** | установлен вместе с platform android-36 |
+| `compileSdk` / `targetSdk` | **36 / 36** | зафиксировано; 37 — только отдельным решением |
 | `minSdk` | 26 `:companion`, 29 `:primary` | AGENTS.md, OQ-6, INV-11 |
 
-Правила:
+Правило «каталог — единственный источник версий» действует для всего, что каталог содержит; каталог держит только то, что сборка реально резолвит, и пустых заготовок в нём нет. Три строки таблицы — согласованные, но ещё не закреплённые пины (lifecycle, datastore, coroutines): записи появятся в той истории, которая подключит зависимость. MapLibre — то же самое, только с E03.
 
-- Версии существуют только в `gradle/libs.versions.toml`; в `build.gradle.kts` литеральных версий нет.
-- Вся сборка — через `gradlew`/`gradlew.bat`; `gradle` без wrapper'а не используется никогда.
-- Kotlin применяется как `org.jetbrains.kotlin.android` (KGP), а не через встроенную поддержку Kotlin в AGP 9: один источник версии Kotlin для всех трёх модулей.
-- `minSdk` задаётся параметром convention-плагина, а не в двух build-файлах.
-- `:protocol` использует `org.jetbrains.kotlin.jvm` с тем же KGP.
+### Правило `compileSdk` и зависимостей
 
-## Alternatives considered
+`compileSdk` держится на **36** вместе с `targetSdk` 36. Зависимость, у которой в AAR-метаданных `minCompileSdk=37` (файл `META-INF/com/android/build/gradle/aar-metadata.properties`), **не берётся**, пока не появится отдельное решение о 37. Это правило, а не предпочтение: AGP падает на такой зависимости с явным сообщением, поэтому «случайно взяли» видно сразу, но ценой красной сборки.
 
-1. **Самые новые версии (Gradle 9.9.3, AGP 9.5.3).** Соблазнительно, но KGP 2.5.0 не гарантирует их; выигрыш нулевой — ни одна функция AGP 9.5 инициативе не нужна. Отвергнуто.
-2. **AGP 8.x LTS-подобный ряд.** Старее, безопаснее по экосистеме, но AGP 8 уходит с поддержки, а Compose BOM 2026.12.00 требует свежего AGP. Отвергнуто.
-3. **Встроенный Kotlin AGP 9 (`android.builtInKotlin`).** Меньше плагинов, но версия Kotlin тогда живёт в AGP и расходится с `:protocol`. Отвергнуто до отдельного решения.
-4. **Версии в `build.gradle.kts` каждого модуля.** Три места правды. Отвергнуто.
-5. **`compileSdk`/`targetSdk` 37 сразу.** Возможен, но тянет поведенческие изменения Android 17 в MVP без выгоды. Отложено (Explicitly deferred).
+Порядок действий при добавлении или обновлении зависимости:
 
-## Consequences
+1. Проверить `minCompileSdk` в AAR-метаданных до правки каталога, а не после красной сборки.
+2. Если `minCompileSdk > 36` — либо взять предыдущую версию, либо не брать зависимость вовсе.
+3. Исключение возможно только отдельным ADR, который одновременно поднимает `compileSdk`, `targetSdk` и перепроверяет поведенческие изменения API 37.
 
-- Тройка 9.8.1 / 9.4.1 / 2.5.0 — единственная точка, где все три таблицы совместимости говорят «полностью поддерживается».
-- E01 обязан положить `gradle-wrapper.jar`, `gradlew`, `gradlew.bat` и `gradle-wrapper.properties`; без них ни один гейт не запускается.
-- Обновление любой из версий — отдельная история с прогоном G1 и G2.
-- AndroidX-зависимости вне Compose BOM фиксируются при первом разрешении с `--write-verification-metadata`; это делает E01, а не архитектор.
+### Флаги AGP 9.4.1 (известное ограничение)
 
-## Состояние машины на 2026-12-09 (предупреждение, не блокер)
+В `gradle.properties`:
 
-Проверено на рабочей машине перед первой сборкой:
+```properties
+android.builtInKotlin=false
+android.newDsl=false
+```
 
-| Что | Состояние | Следствие |
+Почему так: без первого флага AGP сам приносит KGP (в этом случае — 2.2.10) и внешний `org.jetbrains.kotlin.android` отвергается как «no longer required since AGP 9.0»; без второго AGP отвергает внешний KGP как «not compatible with AGP's 9.0 new DSL». Пара флагов сохраняет KGP 2.5.0 **единственным** источником версии Kotlin для всех трёх модулей, включая `:protocol` на `org.jetbrains.kotlin.jvm`. Альтернатива — встроенный Kotlin — дала бы два компилятора в одной сборке (2.2.10 для приложений, 2.5.0 для `:protocol`) и расхождение языка.
+
+**Радиус поражения больше, чем «два флага».** `android.newDsl=false` оставляет сборку на legacy variant API: `applicationVariants`, `testVariants`, `unitTestVariants` объявлены obsolete во всех модулях и **удаляются в AGP 10**. Это не косметика: любой код, который читает варианты через эти коллекции, придётся переписать на новый API, а `build-logic` — на новый DSL. Поэтому при переходе на AGP 10 уходят **три вещи одновременно**: `android.builtInKotlin=false`, `android.newDsl=false` и legacy variant API; вместе с ними `:protocol` переезжает на версию KGP, которую приносит AGP. Это миграция, а не «снять два флага».
+
+**План выхода:** при переходе на AGP 10 либо переезжаем на встроенный Kotlin и фиксируем KGP от AGP как единственный (тогда `:protocol` тоже переводится на эту версию, а вариант-API переписывается), либо ждём AGP, который снова разрешит внешний KGP. Решение о переходе — **отдельный ADR** с оценкой миграции `build-logic` и всех обращений к вариантам, а не молчаливая правка версии в каталоге.
+
+### Toolchain: `jvmToolchain(17)`, foojay и `.java-version`
+
+Пин toolchain — **`jvmToolchain(17)`** в convention-плагинах (`velocompanion.android.app`, `velocompanion.kotlin.jvm`). Это единственное место, где задана версия языка; в каталоге её нет и быть не может, потому что toolchain — свойство конвенции, а не зависимость.
+
+Резолвит её **`org.gradle.toolchains.foojay-resolver-convention` 1.0.0**, подключённый как settings-плагин:
+
+```kotlin
+// фрагмент settings.gradle.kts: plugins {} идёт после блока pluginManagement
+plugins {
+    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
+}
+```
+
+Это **единственный литерал версии вне `gradle/libs.versions.toml`**, и это обосновано: settings-плагины разрешаются до того, как каталог станет доступен, поэтому положить его в каталог нельзя. Если появится второй такой случай — он проходит через тот же ADR, а не «просто ещё одна строка в settings».
+
+`.java-version` в корне (`17`) — **подсказка локальным version-manager'ам** (asdf, jenv, sdkman и подобным), а не механизм Gradle: Gradle этот файл не читает. Он существует, чтобы разработчик и CI получали один и тот же JDK до запуска сборки, и не должен читаться как «здесь Gradle берёт версию».
+
+**Факт F-1 (закрыт историей 1.1).** На пустом `GRADLE_USER_HOME` сборка скачала JDK **17.0.21.1** с `api.foojay.io` (около 11 минут) и прошла зелёной. То есть пин — это версия языка 17, а не конкретная сборка JDK: локальный кэш машины содержит 17.0.19, чистая машина получит другую patch-сборку, и это нормально, пока выполняется `jvmToolchain(17)`.
+
+**Честное следствие про сеть.** На холодной машине нужны **оба** адреса: `services.gradle.org` (дистрибутив Gradle, проверяется `distributionSha256Sum`) и `api.foojay.io` (JDK, если его нет локально). Офлайн-сборка возможна только с предустановленным JDK 17 — через `org.gradle.java.home`, локальный кэш `~/.gradle/jdks` или внутреннее зеркало toolchain'ов; иначе `assembleDebug` падает на резолве toolchain, а не на коде, и это надо понимать до первого офлайн-прогона.
+
+### Wrapper: что проверено и какие ключи существуют
+
+Bootstrap-генерация обёртки выполнена официальным дистрибутивом 9.8.1: `gradle wrapper --gradle-version 9.8.1 --distribution-type bin` (это опция задачи `wrapper`, а не свойство файла). Дальше — только `gradlew.bat`; bare `gradle` в проекте больше не вызывается.
+
+`gradle-wrapper.properties` содержит только ключи, которые действительно существуют в Gradle:
+
+```properties
+distributionBase=GRADLE_USER_HOME
+distributionPath=wrapper/dists
+distributionUrl=https\://services.gradle.org/distributions/gradle-9.8.1-bin.zip
+distributionSha256Sum=dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f
+networkTimeout=10000
+validateDistributionUrl=true
+zipStoreBase=GRADLE_USER_HOME
+zipStorePath=wrapper/dists
+```
+
+Тип дистрибутива (`bin` или `all`) задаётся **в самом URL** — суффиксом `-bin.zip`; отдельного свойства `distributionType` не существует ни в одной версии Gradle, и добавлять его нельзя. Полный список допустимых ключей: `distributionBase`, `distributionPath`, `distributionUrl`, `distributionSha256Sum`, `networkTimeout`, `validateDistributionUrl`, `zipStoreBase`, `zipStorePath`; всё остальное — выдумка, которая тихо игнорируется.
+
+Проверены две вещи, обе против опубликованных значений на `services.gradle.org`:
+
+| Что | Значение | Итог |
 |---|---|---|
-| JDK 17 | Eclipse Adoptium **17.0.19** уже скачан Gradle'ом в `~/.gradle/jdks` | toolchain 17 разрешается локально, без сети; `jvmToolchain(17)` не потянет загрузку JDK |
-| `JAVA_HOME` | JBR **21.0.10** | демон Gradle 9.x запустится на 21 — это поддерживается; компиляция идёт toolchain'ом 17. Если понадобится жёстко — `org.gradle.java.home` на Temurin 17, но это не требуется |
-| Android SDK | platform **android-36**, build-tools **36.0.0** присутствуют | `compileSdk` 36 и Build-Tools 36.0.0 доступны сразу; скачивание SDK не нужно |
-| Дистрибутив Gradle | в кэше есть **8.14.3** и **9.4.1**, **9.8.1 отсутствует** | первая сборка скачает distribution (~130–150 МБ) из `services.gradle.org`; это требует сети и занимает время, но не является блокером |
+| SHA-256 дистрибутива `gradle-9.8.1-bin.zip` | `dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f` | совпал |
+| SHA-256 `gradle-wrapper.jar` из официального дистрибутива | `3b8a2577…7ce68e98` (полное значение — в логе bootstrap-истории) | совпал |
+
+Сумма дистрибутива — проверяемое значение: несовпадение означает подмену и останавливает сборку. Хеш `gradle-wrapper.jar` проверяется отдельно, потому что именно jar исполняется при первом запуске и он единственный файл обёртки, который нельзя прочитать глазами.
+
+### Convention-плагины: `Plugin<Project>`, а не precompiled script
+
+В `build-logic` плагины реализованы обычными классами `Plugin<Project>` и зарегистрированы через блок `gradlePlugin {}`, а не precompiled script plugins (`*.gradle.kts` из первоначального скелета). Причина: `minSdk` и `namespace` обязаны приходить параметром расширения, а сеттеры должны писать в AGP DSL до его заморозки — в precompiled script это неудобно и легко получить «cannot change after locked» на первом же модуле с отличающимся `minSdk`.
+
+Идентификаторы плагинов не изменились: `velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`.
+
+### Verification metadata: вместе с первой внешней зависимостью, а не «до неё»
+
+`gradle/verification-metadata.xml` в bootstrap-истории **не генерировался** и в её критерии приёмки не входил. Первоначальная формулировка «отдельная история E01 до первой истории с новой внешней зависимостью» оказалась невыполнимой: следующая история (s02, golden-векторы) сама добавляет тестовые зависимости — JUnit и `kotlin-test`, — которых в каталоге нет. «До» не существует: первая же история с внешней зависимостью и есть та, в которой metadata нужна.
+
+Решение: **verification-metadata приезжает в s02, в одной истории с первой внешней зависимостью.** Порядок внутри истории: добавить `junit`/`kotlin-test` в каталог → сгенерировать `gradle/verification-metadata.xml` прогоном, который разрешает и тестовые конфигурации (`gradlew.bat --write-verification-metadata sha256 assembleDebug test`; прогон только `help` этого не сделает и записей по тестовым зависимостям не даст) → закоммитить файл → прогнать G1 с ним.
+
+**Отслеживаемый пункт (не абзац):**
 
-Практические выводы для E01:
+| Пункт | Что закрывает | Статус | Владелец |
+|---|---|---|---|
+| `VM-1` — `gradle/verification-metadata.xml` в git, G1 зелёный с ним | защита цепочки поставки для всех зависимостей, включая тестовые | **не выполнено**; откроется в s02 (golden-векторы) | E01 |
 
-- В `gradle-wrapper.properties` указать `distributionUrl` на 9.8.1 и добавить `distributionSha256Sum` (значение берётся с `services.gradle.org`), чтобы первая же загрузка была проверяемой.
-- Если сеть недоступна, временная работа на 9.4.1 допустима только для локальной проверки конфигурации: компиляция Kotlin 2.5.0 на Gradle 9.4.1 вне заявленного диапазона (8.14–9.8.1) и не считается зелёным гейтом.
-- Не подменять wrapper на локальный `gradle` из кэша: это нарушает AGENTS.md и делает сборку невоспроизводимой.
+**Пока VM-1 не закрыт, действует явное правило:** каталог правит только та история, которая реально подключает зависимость (сейчас это s02), новых зависимостей вне каталога нет, а защита цепочки держится на трёх вещах — каталоге, ревью и сверенных хешах обёртки (дистрибутив и `gradle-wrapper.jar`). Это слабее криптографической проверки зависимостей, и в ADR это записано как долг, а не как «сделано».
+
+## Alternatives considered
+
+1. **`compileSdk` 37 ради BOM 2026.12.00.** Владелец отказался: это тянет поведенческие изменения Android 17 в MVP и расширяет поверхность проверки ради версии библиотеки, которая ничего не даёт продукту. Отвергнуто.
+2. **Самые новые версии (Gradle 9.9.3, AGP 9.5.3).** KGP 2.5.0 не гарантирует их; выигрыш нулевой. Отвергнуто.
+3. **AGP 8.x.** Уходит с поддержки, а Compose-стек и так уже свернут под `compileSdk` 36. Отвергнуто.
+4. **Встроенный Kotlin AGP (`android.builtInKotlin=true`).** Меньше флагов, но два компилятора в одной сборке: 2.2.10 у приложений, 2.5.0 у `:protocol`. Отвергнуто до AGP 10 и отдельного ADR.
+5. **Один флаг вместо двух.** Проверено: сборка не проходит ни с `builtInKotlin=false` в одиночку, ни с `newDsl=false` в одиночку. Отвергнуто фактом.
+6. **Precompiled script plugins в `build-logic`.** Не дают чисто передать `minSdk`/`namespace` параметром и провоцируют правку DSL после заморозки. Отвергнуто.
+7. **Версии в `build.gradle.kts` каждого модуля.** Три места правды. Отвергнуто.
+
+## Consequences
+
+- Тройка 9.8.1 / 9.4.1 / 2.5.0 остаётся единственной точкой, где все три таблицы совместимости говорят «полностью поддерживается»; Compose-стек подрезан под `compileSdk` 36, а не наоборот.
+- Стек Compose отстаёт от последнего BOM на несколько минорных версий. Это осознанная плата за `compileSdk` 36; отставание снимается тем же ADR, который поднимет 37.
+- Два deprecated-флага AGP — известный технический долг с датой: AGP 10. Вместе с ними уходит legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`), поэтому переход — миграция `build-logic` и перенос `:protocol` на KGP от AGP, а не снятие двух строк из `gradle.properties`. Это записано здесь, чтобы переход не выглядел «внезапной поломкой сборки».
+- `:protocol` использует тот же KGP 2.5.0 и не знает ни одного AGP-флага: контракт не зависит от того, как собраны приложения. Переезд `:protocol` на версию KGP от AGP неизбежен только при переходе на AGP 10 — это часть того же ADR о миграции.
+- Первая же красная сборка после обновления зависимости объясняется сообщением о `minCompileSdk`, а не «магией версий» — правило одно и проверяемое.
+- Каталог пока не покрывает всё: MapLibre (E03), lifecycle и datastore (s09), coroutines (s03) согласованы, но записей нет, пока нет потребителя. Пока это так, утверждение «каталог — единственный источник» верно только для того, что в нём есть, и это честно записано в таблице.
+- Verification metadata — открытый долг `VM-1`: до s02 подмена зависимости ловится каталогом, ревью и сверенными хешами обёртки, а не криптографически.
+
+## Состояние машины на 2026-12-10
+
+| Что | Состояние | Следствие |
+|---|---|---|
+| JDK 17 | Eclipse Adoptium **17.0.19** в `~/.gradle/jdks` — кэш этой машины | локально резолвится без сети; на чистом `GRADLE_USER_HOME` foojay скачивает свою сборку (в F-1 — 17.0.21.1). Пин держит версию языка 17, а не patch-сборку |
+| Toolchain-резолвер | foojay 1.0.0 в `settings.gradle.kts`, `.java-version` = 17 | JDK приезжает сам при наличии сети; офлайн нужен предустановленный JDK 17 или зеркало |
+| `JAVA_HOME` | JBR **21.0.10** | демон Gradle 9.x на 21, компиляция toolchain'ом 17 — поддерживается |
+| Android SDK | platform **android-36**, build-tools **36.0.0** | `compileSdk` 36 и Build-Tools 36.0.0 доступны локально |
+| Дистрибутив Gradle | после bootstrap 9.8.1 присутствует в кэше | повторная загрузка не нужна; сумма уже сверена |
+| Сборка | `gradlew.bat` bootstrap-истории отработал | ветка `main` не затронута, рабочая ветка истории собрана |
 
 ## Verification
 
-- `gradlew.bat --version` показывает 9.8.1; `gradlew.bat :protocol:build` и `gradlew.bat assembleDebug` зелёные.
-- `gradlew.bat lint` не содержит ошибок `NewApi` (это же — гейт AD-11).
-- В репозитории нет вызовов `gradle` без `w`; проверяется ревью и CI-скриптом.
-- Первая сборка скачивает distribution 9.8.1 (в кэше машины его нет): в PR E01 приложить строку лога о загрузке и указанный `distributionSha256Sum`, чтобы следующий разработчик не скачивал непроверенное.
+- `gradlew.bat --version` показывает Gradle 9.8.1; `distributionSha256Sum` в `gradle-wrapper.properties` равен `dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`, а SHA-256 `gradle-wrapper.jar` совпадает с официальным (`3b8a2577…7ce68e98`).
+- В `gradle-wrapper.properties` нет несуществующих ключей: в частности, отсутствует `distributionType` — тип дистрибутива задан суффиксом `-bin.zip` в `distributionUrl`.
+- `gradlew.bat assembleDebug`, `gradlew.bat test`, `gradlew.bat lint` зелёные; `lint` без ошибок `NewApi` (это же — гейт AD-11).
+- `assembleDebug` не печатает предупреждений об obsolete variant API; если появятся — значит код читает `applicationVariants`/`testVariants`/`unitTestVariants` и его надо переписать до AGP 10.
+- В собранных AAR нет зависимости с `minCompileSdk=37`: проверяется чтением `META-INF/com/android/build/gradle/aar-metadata.properties` у Compose-артефактов (ожидаемо 35 по BOM 2026.06.01) и у `core-ktx` 1.18.0 (ожидаемо ≤ 36; точное значение фиксируется в истории, которая его подключает).
+- `gradlew.bat buildEnvironment` показывает KGP 2.5.0 и не показывает второго Kotlin-плагина; `:protocol` собирается тем же KGP.
+- `settings.gradle.kts` применяет `org.gradle.toolchains.foojay-resolver-convention` 1.0.0, в корне лежит `.java-version` со значением `17`; в конвенции стоит `jvmToolchain(17)`.
+- На пустом `GRADLE_USER_HOME` (`gradlew.bat -g <пустая-папка> assembleDebug`) сборка скачивает JDK с `api.foojay.io` и проходит зелёной; в PR приложить версию скачанной сборки (в F-1 — 17.0.21.1).
+- Офлайн-прогон (`gradlew.bat --offline assembleDebug`) проходит с предустановленным JDK 17; без него падает на резолве toolchain с понятной ошибкой, а не на компиляции.
+- В `gradle/libs.versions.toml` нет записей MapLibre (до E03), lifecycle и datastore (до s09), coroutines (до s03); каталог содержит только то, что сборка резолвит. Когда запись появится — зависимость подключена там, где она нужна (`:companion` для MapLibre).
+- В `gradle.properties` присутствуют ровно два AGP-флага (`android.builtInKotlin=false`, `android.newDsl=false`), и в репозитории нет вызовов `gradle` без `w`.
+- Плагины `velocompanion.android.app`, `.android.compose`, `.kotlin.jvm` зарегистрированы через `gradlePlugin {}` и разрешаются из `includeBuild("build-logic")`.
diff --git a/_bmad-output/arch-velocompanion/arch-velocompanion.md b/_bmad-output/arch-velocompanion/arch-velocompanion.md
index 1aca1db..24a2795 100644
--- a/_bmad-output/arch-velocompanion/arch-velocompanion.md
+++ b/_bmad-output/arch-velocompanion/arch-velocompanion.md
@@ -32,7 +32,7 @@ companions:
 
 Документ уровня инициативы: он задаёт то, что два независимо собранных эпика могли бы сделать несовместимо, и молчит о том, что решает эпик. Читают: Sofia при нарезке историй E01..E06, разработчик E01 (он же кладёт wrapper и модули), затем E02..E06. Входы — [PRD инициативы](../prd-velocompanion/prd-velocompanion.md) (12 решений A-1..A-12, 11 решений OQ-1..OQ-11, 17 инвариантов, 29 требований), [концепция продукта](../../docs/product-concept.md), [правила репозитория](../../AGENTS.md).
 
-Документ отвечает на десять обязательных вопросов инициативы: модули и сборка, кадры, шифрование, GPS, медиасессии, энергия, minSdk, тетеринг, зона уведомлений, сквозные вещи. Каждое неочевидное решение оформлено как `AD-n` с правилом и запретом, полное обоснование — в ADR рядом (`adr/ADR-0nn-*.md`). Решения владельца продукта от 2026-12-09 и правки PRD/AGENTS.md учтены: расхождения сведены в [Contradictions and resolutions](#contradictions-and-resolutions), допущения — в [Assumptions](#assumptions). Три вопроса остаются открытыми и снимаются фактами, а не текстом: поведение BLE-PAN на старых прошивках (F-2), точная матрица инструментов на первой сборке (F-3) и поведение медиа-уведомлений сторонних плееров (F-4). Поэтому статус документа — `draft`, а контракт возврата — `partial`.
+Документ отвечает на десять обязательных вопросов инициативы: модули и сборка, кадры, шифрование, GPS, медиасессии, энергия, minSdk, тетеринг, зона уведомлений, сквозные вещи. Каждое неочевидное решение оформлено как `AD-n` с правилом и запретом, полное обоснование — в ADR рядом (`adr/ADR-0nn-*.md`). Решения владельца продукта и правки PRD/AGENTS.md учтены: расхождения сведены в [Contradictions and resolutions](#contradictions-and-resolutions), допущения — в [Assumptions](#assumptions). Матрица инструментов подтверждена первой собранной историей E01 (F-3 закрыт, ADR-002 приведён к фактам 2026-12-10). Два вопроса остаются открытыми и снимаются стендом, а не текстом: поведение BLE-PAN на старых прошивках (F-2) и поведение медиа-уведомлений сторонних плееров (F-4). Поэтому статус документа — `draft`, а контракт возврата — `partial`.
 
 ## Table of Contents
 
@@ -170,11 +170,11 @@ flowchart TB
 ### AD-2 — Pinned toolchain, wrapper from the first story
 
 - **Binds:** `E01`.
-- **Prevents:** «у меня собирается, у тебя нет», второй источник версий Kotlin, сборка голым `gradle`, расхождение `minSdk` между приложениями.
-- **Rule:** wrapper Gradle 9.8.1, AGP 9.4.1, Kotlin 2.5.0, плагин Compose 2.5.0, Compose BOM 2026.12.00, JDK 17 (toolchain), SDK Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) и 29 (`:primary`). Версии живут только в `gradle/libs.versions.toml`; в `build.gradle.kts` нет ни одной литеральной версии. Сборка идёт только через `gradlew`/`gradlew.bat`.
-- **Why:** Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17 и поддерживает максимум API 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)). Тройка 9.8.1 / 9.4.1 / 2.5.0 — единственная, что попадает в «полностью поддерживаемый» прямоугольник всех трёх.
+- **Prevents:** «у меня собирается, у тебя нет», второй источник версий Kotlin, сборка голым `gradle`, расхождение `minSdk` между приложениями, зависимость, которая молча требует `compileSdk` 37.
+- **Rule:** wrapper Gradle 9.8.1 (`distributionSha256Sum=dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`; хеш `gradle-wrapper.jar` сверен отдельно), AGP 9.4.1 с флагами `android.builtInKotlin=false` и `android.newDsl=false`, Kotlin 2.5.0, плагин Compose 2.5.0, Compose BOM **2026.06.01** (Compose 1.11.4, material3 1.4.0, `minCompileSdk=35` — самый новый BOM, чьи метаданные проверены против 36), `core-ktx` **1.18.0**, `activity-compose` **1.13.0**, JDK 17 (`jvmToolchain(17)`, резолвится foojay 1.0.0 из `settings.gradle.kts`), Build-Tools **36.0.0**, `compileSdk`/`targetSdk` **36**, `minSdk` 26 (`:companion`) и 29 (`:primary`). Версии живут в `gradle/libs.versions.toml` — на 2026-12-10 там всё, что реально подключено (единственное исключение — foojay в `settings.gradle.kts`, см. выше); в `build.gradle.kts` нет ни одной литеральной версии. Остальные пины закрепляет та история, которая подключает зависимость: корутины — s03, настройки (DataStore) — s09, MapLibre — E03; до этого их в каталоге нет. Сборка идёт только через `gradlew`/`gradlew.bat`. **Правило `compileSdk`: 36 держится до отдельного решения; зависимость с `minCompileSdk=37` в AAR-метаданных не берётся.** Оба флага AGP deprecated и уходят в AGP 10 вместе с legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`) — переход на встроенный Kotlin с переездом `:protocol` на KGP от AGP делается отдельным ADR, а не правкой каталога.
+- **Why:** Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17 и поддерживает максимум API 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)). Тройка 9.8.1 / 9.4.1 / 2.5.0 — единственная, что попадает в «полностью поддерживаемый» прямоугольник всех трёх. BOM 2026.12.00 и `core-ktx` 1.19.x требуют `compileSdk` 37, поэтому стек подрезан под 36, а не наоборот: владелец продукта 2026-12-10 выбрал реальность вместо гонки за версией. Пара флагов AGP сохраняет KGP 2.5.0 единственным компилятором: встроенный путь принёс бы KGP 2.2.10 и два компилятора в одной сборке.
 
-Полное обоснование: [ADR-002](adr/ADR-002-toolchain-and-wrapper.md).
+Полное обоснование, флаги, план выхода на AGP 10 и проверяемая сумма wrapper'а: [ADR-002](adr/ADR-002-toolchain-and-wrapper.md).
 
 ### AD-3 — `:protocol` purity contract
 
@@ -485,18 +485,24 @@ flowchart TB
 | AGP | 9.4.1 | Верхняя граница полной поддержки KGP 2.5.0; 9.5.3 требует Gradle ≥ 9.6.0 и уже вне этой границы |
 | Kotlin (KGP) | 2.5.0 | Текущий стабильный; единственная версия, для которой таблица совместимости покрывает выбранные Gradle и AGP |
 | Compose compiler plugin | 2.5.0 | Версионируется вместе с Kotlin (с Kotlin 2.0) |
-| Compose BOM | 2026.12.00 | Текущий стабильный BOM |
-| JDK (toolchain) | 17 | Минимум AGP 9.x; Temurin 17.0.19 уже лежит в `~/.gradle/jdks`; `JAVA_HOME` = JBR 21.0.10 — демон на 21, компиляция toolchain'ом 17 |
-| SDK Build-Tools | 36.0.0 | Минимум AGP 9.5; на машине установлен вместе с platform android-36, доступен без скачивания |
-| compileSdk / targetSdk | 36 | AGP 9.5 поддерживает до API 37; 36 — сознательный пол, 37 вводится отдельным решением после smoke E01 |
+| Compose BOM | **2026.06.01** | Самый новый BOM, чьи AAR-метаданные проверены против `compileSdk` 36 (Compose 1.11.4, material3 1.4.0, `minCompileSdk=35`). Промежуточные 2026.08.00 / 2026.09.00 / 2026.11.01 не проверялись, 2026.12.00 требует 37 |
+| Compose UI / Material3 | 1.11.4 / 1.4.0 | Приходят из BOM 2026.06.01, в каталоге не дублируются |
+| `androidx.core:core-ktx` | **1.18.0** | 1.19.x требует `minCompileSdk=37` |
+| `activity-compose` | **1.13.0** | В каталоге; вне BOM, `minCompileSdk` ≤ 36 |
+| `lifecycle` | 2.11.1, **не в каталоге** | Пин закрепляет s09 (настройки) вместе с первым потребителем; до этого записи нет |
+| `datastore-preferences` | 1.3.0, **не в каталоге** | Пин закрепляет s09 (настройки); до этого записи нет |
+| JDK (toolchain) | 17 | `jvmToolchain(17)` в конвенции; резолвит foojay 1.0.0 из `settings.gradle.kts`, при отсутствии JDK скачивается; `JAVA_HOME` = JBR 21.0.10 — демон на 21, компиляция 17 |
+| SDK Build-Tools | 36.0.0 | Минимум AGP 9.5; установлен вместе с platform android-36, подтверждён первой сборкой |
+| compileSdk / targetSdk | **36 / 36** | Зафиксировано. 37 — только отдельным ADR; зависимость с `minCompileSdk=37` не берётся |
 | minSdk | 26 `:companion`, 29 `:primary` | AGENTS.md, OQ-6, INV-11 |
 | JVM target | 17 | Совпадает с toolchain, без desugaring-сюрпризов |
-| kotlinx-coroutines | по каталогу, фиксирует E01 | Нужны обоим приложениям; конкретную версию фиксирует первая история через `--write-verification-metadata` |
-| AndroidX (core, lifecycle, activity-compose, datastore) | по каталогу, фиксирует E01 | Не входят в Compose BOM; версии выбираются при первом разрешении зависимостей |
-| MapLibre Native Android | 13.8.0 | Решение владельца 2026-12-09: векторная карта на `org.maplibre.gl:android-sdk`; 13.8.0 — последний стабильный в ряду 13.x (Maven Central, 25.11.2026), AAR ≈ 17,9 МБ со всеми ABI |
+| kotlinx-coroutines | 1.11.0, **не в каталоге** | Пин закрепляет s03 вместе с первым потребителем; до этого записи нет |
+| MapLibre Native Android | 13.8.0, **закрепляется в E03** | Решение владельца 2026-12-09: векторная карта на `org.maplibre.gl:android-sdk`; 13.8.0 — последний стабильный в ряду 13.x. Записи в `libs.versions.toml` пока нет: она появляется в E03 вместе с первой картой, только в `:companion` |
 | Dev-стиль карты | `https://demotiles.maplibre.org/style.json` | Публичный демо-стиль без ключа (проверен 2026-12-09): векторный, но только страны и границы — для разработки и smoke-тестов, не для улиц |
 
-Kotlin применяется как `org.jetbrains.kotlin.android` (KGP), а не через встроенную поддержку Kotlin в AGP 9: один источник версии Kotlin для всех трёх модулей, включая `:protocol` на `org.jetbrains.kotlin.jvm`.
+Kotlin применяется как `org.jetbrains.kotlin.android` (KGP), а не через встроенную поддержку Kotlin в AGP 9: один источник версии Kotlin для всех трёх модулей, включая `:protocol` на `org.jetbrains.kotlin.jvm`. Чтобы AGP 9.4.1 принял внешний KGP, в `gradle.properties` обязательны оба флага — `android.builtInKotlin=false` и `android.newDsl=false`; по отдельности каждый даёт отказ AGP. `newDsl=false` держит сборку на legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`), который объявлен obsolete и удаляется в AGP 10: уходят **три вещи вместе** — оба флага и этот API. Поэтому переход на встроенный Kotlin (с переездом `:protocol` на версию KGP от AGP) — отдельный ADR, а не правка каталога.
+
+Проверено первой историей 2026-12-10: Compose-стек и AndroidX подрезаны под `compileSdk` 36 (BOM 2026.06.01, `core-ktx` 1.18.0), сборка зелёная, `distributionSha256Sum` и хеш `gradle-wrapper.jar` сверены с опубликованными. Toolchain резолвит foojay: на пустом `GRADLE_USER_HOME` JDK 17.0.21.1 скачался с `api.foojay.io` примерно за 11 минут, то есть холодная машина требует сети до `services.gradle.org` и `api.foojay.io`, а офлайн-сборке нужен предустановленный JDK 17 или локальное зеркало. `gradle/verification-metadata.xml` не генерировался: он приезжает в s02 вместе с первой внешней зависимостью (долг `VM-1`, см. операционный конверт).
 
 ## Structural seed and operations
 
@@ -509,19 +515,21 @@ cycling-companion/
 ├── _bmad-output/
 │   ├── prd-velocompanion/
 │   └── arch-velocompanion/            ← этот документ и adr/
-├── settings.gradle.kts
+├── settings.gradle.kts                  ← foojay 1.0.0 как settings-плагин
 ├── build.gradle.kts
 ├── gradle.properties
+├── .java-version                        ← 17, подсказка version-manager'ам (Gradle файл не читает)
 ├── gradle/
 │   ├── libs.versions.toml
 │   └── wrapper/{gradle-wrapper.properties,gradle-wrapper.jar}
 ├── gradlew, gradlew.bat
 ├── build-logic/
 │   ├── settings.gradle.kts
-│   └── src/main/kotlin/
-│       ├── velocompanion.android.app.gradle.kts
-│       ├── velocompanion.android.compose.gradle.kts
-│       └── velocompanion.kotlin.jvm.gradle.kts
+│   ├── build.gradle.kts                  ← блок gradlePlugin { } регистрирует три плагина
+│   └── src/main/kotlin/com/velocompanion/buildlogic/
+│       ├── AndroidAppPlugin.kt           ← id "velocompanion.android.app"
+│       ├── AndroidComposePlugin.kt       ← id "velocompanion.android.compose"
+│       └── KotlinJvmPlugin.kt            ← id "velocompanion.kotlin.jvm"
 ├── protocol/
 │   ├── SCHEMA-v1.md                   ← канонический реестр кадров
 │   ├── build.gradle.kts
@@ -571,6 +579,11 @@ pluginManagement {
     }
 }
 
+plugins {
+    // settings-плагины резолвятся до каталога — единственный литерал версии вне libs.versions.toml
+    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
+}
+
 dependencyResolutionManagement {
     repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
     repositories {
@@ -584,27 +597,20 @@ rootProject.name = "velocompanion"
 include(":protocol", ":primary", ":companion")
 ```
 
-`gradle/libs.versions.toml` — единственное место версий:
+`gradle/libs.versions.toml` — единственное место версий, кроме foojay в `settings.gradle.kts` (см. выше):
 
 ```toml
 [versions]
 agp = "9.4.1"
 kotlin = "2.5.0"
-composeBom = "2026.12.00"
-maplibre = "13.8.0"
-coroutines = "<фиксирует E01>"
-androidxCore = "<фиксирует E01>"
-lifecycle = "<фиксирует E01>"
-datastore = "<фиксирует E01>"
+composeBom = "2026.06.01"
+androidxCore = "1.18.0"
+activityCompose = "1.13.0"
 
 [libraries]
 compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
 androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "androidxCore" }
-lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
-datastore-preferences = { module = "androidx.datastore:datastore-preferences", version.ref = "datastore" }
-maplibre-android = { module = "org.maplibre.gl:android-sdk", version.ref = "maplibre" }
-kotlinx-coroutines-core = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-core", version.ref = "coroutines" }
-kotlinx-coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
+androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
 
 [plugins]
 android-application = { id = "com.android.application", version.ref = "agp" }
@@ -613,7 +619,16 @@ kotlin-jvm = { id = "org.jetbrains.kotlin.jvm", version.ref = "kotlin" }
 kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
 ```
 
-Три convention-плагина в `build-logic` (`velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`) держат общее: `compileSdk`, `minSdk` из параметра, toolchain 17, `compileOptions`, `buildFeatures`, `testOptions.unitTests.isReturnDefaultValues`, линт-конфиг. `minSdk` передаётся параметром (`minSdk = 26` / `29`), а не задаётся в двух местах.
+Каталог содержит **только то, что сборка реально резолвит**; пустых заготовок в нём нет. Следующие пины приезжают вместе со своей историей: `kotlinx-coroutines` 1.11.0 — s03, `lifecycle` 2.11.1 и `datastore-preferences` 1.3.0 — s09, `org.maplibre.gl:android-sdk` 13.8.0 — E03. Единственный литерал версии вне каталога — foojay 1.0.0 в `settings.gradle.kts`: settings-плагины резолвятся до каталога (ADR-002).
+
+`gradle.properties` — два обязательных флага AGP 9.4.1 (оба deprecated, уходят в AGP 10):
+
+```properties
+android.builtInKotlin=false
+android.newDsl=false
+```
+
+Три convention-плагина в `build-logic` (`velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`) реализованы обычными классами `Plugin<Project>` и зарегистрированы блоком `gradlePlugin {}`, а не precompiled script plugins: `minSdk` и `namespace` приходят параметром расширения, а сеттеры пишут в AGP DSL до его заморозки. Плагины держат общее: `compileSdk` 36, `minSdk` из параметра, toolchain 17, `compileOptions`, `buildFeatures`, `testOptions.unitTests.isReturnDefaultValues`, линт-конфиг. `minSdk` передаётся параметром (`minSdk = 26` / `29`), а не задаётся в двух местах.
 
 ### Состояния и потоки
 
@@ -699,11 +714,13 @@ wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=7|event=first
 
 Серверов, аккаунтов, облака и фоновых заданий нет: система целиком на двух телефонах (INV-6). Единственная metered-зависимость — провайдер стиля карты: не больше 2 параллельных запросов, кэш 200 МБ, никакой предзагрузки регионов в MVP, ключ и лимит — на пользователе/разработчике; при исчерпании лимита карта деградирует в «нет карты», а не ретраит бесконечно. Точный потолок запросов на поездку определяется договором с провайдером — F-1 (сужен: рендерер решён, провайдер нет). Вторая цена поставки — вес: MapLibre добавляет ≈5–6 МБ на ABI, поэтому ABI-split обязателен, а прирост проверяется `apkanalyzer` в E03.
 
+**Защита цепочки поставки и долг `VM-1`.** `gradle/verification-metadata.xml` в bootstrap-истории не генерировался. Порядок «сделать до первой истории с новой внешней зависимостью» оказался невыполнимым: следующая же история (s02, golden-векторы) сама добавляет JUnit и `kotlin-test`, которых в каталоге нет. Поэтому metadata приезжает **в s02, в одной истории с первой внешней зависимостью**: добавить зависимости → `gradlew.bat --write-verification-metadata sha256 assembleDebug test` (прогон `help` тестовые конфигурации не разрешает) → закоммитить файл → прогнать G1 с ним. До закрытия `VM-1` каталог правит только та история, которая реально подключает зависимость (сейчас — s02), новых зависимостей вне каталога нет, а защита цепочки держится на каталоге, ревью и сверенных хешах обёртки (дистрибутив и `gradle-wrapper.jar`). Это долг, а не «сделано»; он виден в таблице отложенных решений.
+
 Гейты (без них история не считается сделанной):
 
 | Гейт | Когда | Чем проверяется |
 |---|---|---|
-| G1 — сборка | E01 | `gradlew.bat assembleDebug`, `gradlew.bat test`, `gradlew.bat lint` зелёные; сборка только через wrapper |
+| G1 — сборка | E01 | `gradlew.bat assembleDebug`, `gradlew.bat test`, `gradlew.bat lint` зелёные; сборка только через wrapper; `gradlew.bat --version` = 9.8.1; с s02 — и с закоммиченным `gradle/verification-metadata.xml` |
 | G2 — контракт | E01 | `:protocol:test`: 22 обязательных golden-вектора (таблица ниже) + round-trip `encode(decode(x)) == x` на каждый тип |
 | G3 — шифрование | E01 | На двух устройствах: до bond запись в характеристику кадров отклоняется ОС; после bond — принимается; PIN-неверный `pair_request` отклоняется; `pair_proof` с чужим тегом и с `sessionId` не больше сохранённого отвергается (`ack` 5 и 6, проверяется unit-тестом `PairingCoordinator` и на стенде); три отказа закрывают окно |
 | G4 — свежесть | E02 | Принудительный разрыв: значения помечаются stale ровно через 3 с (INV-8), экран не блокируется (INV-9) |
@@ -761,8 +778,12 @@ wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=7|event=first
 |---|---|---|
 | Провайдер стиля карты и его лицензия (рендерер решён: MapLibre Native) | владелец продукта + E03 | до первой истории E03 (F-1 сужен) |
 | Растровый резерв карты, если вектор не держит 15 fps на старом GPU | E03 | замер fps и ватт в первой истории E03 (AS-6, ADR-013) |
-| Точные версии AndroidX и coroutines | E01 | первая сборка, с `--write-verification-metadata` |
-| `compileSdk` 37 | E01 | smoke-тест после первой зелёной сборки |
+| Версии AndroidX, реально подключённые к сборке | **закрыто** 2026-12-10: BOM 2026.06.01, `core-ktx` 1.18.0, `activity-compose` 1.13.0 — всё это есть в каталоге и резолвится | — |
+| Пин `kotlinx-coroutines` 1.11.0 | s03 | версия согласована, в каталог приезжает вместе с первым потребителем; до этого записи нет |
+| Пин `lifecycle` 2.11.1 и `datastore-preferences` 1.3.0 | s09 | то же: каталог пополняется историей, которая подключает настройки |
+| `compileSdk`/`targetSdk` 37 и обновление Compose-стека до BOM новее 2026.06.01 (проверив метаданные 2026.08.00 / 2026.09.00 / 2026.11.01) | архитектор + владелец продукта | отдельным ADR; сейчас 37 запрещён правилом `minCompileSdk ≤ 36`, триггер — нужный API 37 или библиотека, требующая 37 |
+| Переход с внешнего KGP на встроенный Kotlin AGP | архитектор | AGP 10: уходят оба флага и legacy variant API, `:protocol` переезжает на версию KGP от AGP; отдельный ADR с оценкой миграции `build-logic`, не правка каталога (ADR-002) |
+| `VM-1` — `gradle/verification-metadata.xml` | E01 / история s02 (golden-векторы) | приезжает вместе с первой внешней зависимостью (JUnit, `kotlin-test`), не позже закрытия s02; до этого каталог правит только s02 (ADR-002) |
 | Бинарный формат иконки богаче 16×16 1bpp | E04 | запрос от UX или жалоба на неразличимость |
 | SPAKE2 как полноценный PAKE вместо PIN-обвязки ECDH | архитектор | security review или публичная бета; сейчас избыточен (AD-6) |
 | Догон пропущенных позиций (backfill) после разрыва | E03 | если пилот сообщит о дырах в линии трека |
@@ -805,15 +826,15 @@ wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=7|event=first
 
 ## Open questions
 
-Состояние на 2026-12-09 после решений владельца и правок PRD/AGENTS.md.
+Состояние на 2026-12-10, после первой собранной истории E01.
 
 | ID | Вопрос | Состояние | Где проверяется |
 |---|---|---|---|
 | F-1 | Провайдер стиля карты, лицензия, ключ, лимиты | **сужен**: рендерер решён — MapLibre Native 13.8.0 + векторные тайлы, шов `MapStyleSource` со style URL; dev-стиль без ключа найден; не назван только продукт-провайдер | E03; шов готов, замена провайдера не трогает остальное ([ADR-013](adr/ADR-013-map-tiles-over-own-http.md)) |
 | F-2 | Поднимается ли PANU на `companion` (API 26–29, вендорные ROM) без непубличных API | **открыт**: кодом не закрывается | стенд в E06, до начала E03 |
-| F-3 | Матрица инструментов: минимум Gradle для AGP 9.4.1, `compileSdk` 36/37, Compose BOM | **открыт, риск снижен**: JDK 17 (Temurin 17.0.19), android-36 и build-tools 36.0.0 на машине есть; дистрибутив 9.8.1 отсутствует в кэше и будет скачан первой сборкой ([ADR-002](adr/ADR-002-toolchain-and-wrapper.md)) | первая зелёная сборка E01 (G1) |
+| F-3 | Матрица инструментов: Gradle/AGP/Kotlin, `compileSdk` 36/37, Compose BOM и AndroidX под `compileSdk` 36 | **закрыт 2026-12-10** первой собранной историей: 9.8.1 / 9.4.1 / 2.5.0 с флагами AGP, BOM 2026.06.01 и `core-ktx` 1.18.0 под `compileSdk` 36, сумма wrapper'а сверена ([ADR-002](adr/ADR-002-toolchain-and-wrapper.md)) | повторяется как G1 на каждой истории |
 | F-4 | `EXTRA_MEDIA_SESSION` и видимость медиа-уведомлений у сторонних плееров на Android 13+ | **открыт** | три плеера в E05 (G7) |
 
-F-1 сужен (решён рендерер, не назван провайдер), F-2, F-3 и F-4 остаются открытыми и снимаются фактами со стенда и из первой сборки, а не решением в этом документе. Поэтому статус документа — `draft`, а контракт возврата — `partial`.
+F-3 снят фактом сборки; F-1 сужен (решён рендерер, не назван провайдер); F-2 и F-4 остаются открытыми и снимаются только стендом. Пока открыт хотя бы один из них, статус документа — `draft`, а контракт возврата — `partial`.
 
 
diff --git a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md
new file mode 100644
index 0000000..4ea6b1f
--- /dev/null
+++ b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md
@@ -0,0 +1,182 @@
+---
+title: 'Build shell: pinned wrapper, version catalog and three modules'
+type: feature
+ticket: 1
+created: '2026-12-10'
+status: built
+baseline_revision: '2e8e6b010b026f32e636847b04f0564803c4b4d6'
+route: full
+route_source: auto
+risk: high
+review: quick
+review_source: pinned
+lenses_ran: []
+review_loop_iteration: 2
+context:
+  - AGENTS.md
+  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
+  - _bmad-output/arch-velocompanion/arch-velocompanion.md
+  - _bmad-output/arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md
+  - _bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
+  - _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
+---
+
+<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">
+
+## Intent
+
+**Traces:** E01-REQ-01, E01-REQ-02, E01-REQ-03, E01-REQ-04, E01-REQ-05, E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09, E01-REQ-10, E01-REQ-11, E01-REQ-12, E01-REQ-13, E01-REQ-14, E01-REQ-15; E01-INV-1, E01-INV-2, INV-2
+
+**Problem:** The repository has no build at all: no wrapper, no settings, no modules, and neither `java` nor `gradle` on PATH. Every later gate (G2, G3, OKR runs) needs a green host build, and F-3 (the 9.8.1 / 9.4.1 / 2.5.0 triple) is unproven until one exists.
+
+**Approach:** Lay the ADR-001/ADR-002 shell: wrapper pinned to Gradle 9.8.1 with a verified `distributionSha256Sum`, Kotlin-DSL settings, one version catalog, three modules (`:primary`, `:companion` as apps, `:protocol` as pure JVM) fed by `build-logic` convention plugins, and empty Compose activities so `assembleDebug` yields two runnable APKs.
+
+## Boundaries & Constraints
+
+**Always:** E01-INV-1 — every build command goes through `gradlew.bat`; no bare `gradle`. E01-INV-2 — `:protocol` has no Android, I/O, clock, logger, serialization or coroutine dependency, and the build fails if such an import appears in `protocol/src/main`. AD-1 — exactly three included modules; `:primary` and `:companion` see `:protocol` only through `implementation` and never each other. AD-2 — Gradle 9.8.1, AGP 9.4.1, Kotlin/Compose plugin 2.5.0, Compose BOM 2026.12.00, toolchain and JVM target 17, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) / 29 (`:primary`); dependency versions live only in `gradle/libs.versions.toml`; `minSdk` arrives as a convention-plugin parameter.
+
+**Never:** no fourth Gradle module; no `:primary` ↔ `:companion` dependency; no `api` for `:protocol`; no ride, BLE, pairing, transport, journal or frame code (stories s02..s09); no commit, branch or push; no version substituted silently — if the pinned triple does not resolve, record the fact and stop at `partial`; no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or any runtime permission in these manifests.
+
+## I/O & Edge-Case Matrix
+
+| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
+|----|----------|--------------|---------------------------|----------------|
+| E01-REQ-01 | HAPPY_PATH | `gradlew.bat --version` on a cold cache | Gradle reports 9.8.1 and the download matches `distributionSha256Sum` | Checksum mismatch fails the download, build stops |
+| E01-REQ-02 | HAPPY_PATH | `gradlew.bat projects` | Exactly `:primary`, `:companion`, `:protocol` (plus root and `build-logic`) | Extra project means the story fails |
+| E01-REQ-03 | ERROR_CASE | Grep every `*.gradle.kts` for a version literal | Only `build-logic` holds SDK/toolchain constants; every dependency version is a catalog reference | A literal outside the catalog fails review |
+| E01-REQ-06/07/08 | HAPPY_PATH | `:companion:properties`, `:primary:properties` | `minSdk` 26 / 29, `compileSdk` and `targetSdk` 36 | Wrong floor blocks G1 |
+| E01-REQ-09 | HAPPY_PATH | `:protocol:build` and both app compiles | Toolchain and JVM target 17 everywhere | A 21-target class fails the daemon load |
+| E01-REQ-11 | ERROR_CASE | `local.properties` present, then `git status --porcelain` | Untracked, never listed | Tracked secrets fail the story |
+| E01-REQ-12 | HAPPY_PATH | `gradlew.bat assembleDebug`, no device | Two debug APKs under `primary/build/outputs/apk/debug` and `companion/build/outputs/apk/debug` | Build error blocks G1 |
+| E01-REQ-13/14/15 | ERROR_CASE | `:primary:dependencies`, `:companion:dependencies` | No cross-project app dependency; `:protocol` under `implementation` | `api` or an app-to-app edge fails review |
+| F-3 | ERROR_CASE | `gradlew.bat test` + `lint` on this machine | Both green through the wrapper | A red triple is recorded as a deviation, status `partial` |
+
+</frozen-after-approval>
+
+## Code Map
+
+- `_bmad-output/arch-velocompanion/arch-velocompanion.md` §"Скелет репозитория" — the normative file tree and the exact `settings.gradle.kts` / `libs.versions.toml` shapes to copy.
+- `_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md` §"Состояние машины" — JDK 17 in `~/.gradle/jdks`, SDK android-36 + build-tools 36.0.0 present, no 9.8.1 distribution cached.
+- `_bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md` §Verification — the purity scan lives in `check`, not in review.
+- `.gitignore` — already ignores `build/`, `.idea/`, `*.log`; add the Android/Gradle set without duplicating `build/`.
+- Nothing else in the repo is buildable yet: no `settings.gradle.kts`, no `gradle/`, no source tree. Do not touch `_bmad/`, `_bmad-output/` or `.agents/` except this plan.
+
+## Tasks & Acceptance
+
+**Execution:**
+- [ ] `gradle/wrapper/gradle-wrapper.properties`, `gradle-wrapper.jar`, `gradlew`, `gradlew.bat` — generate with the pinned 9.8.1 distribution, add the published `distributionSha256Sum` — E01-REQ-01.
+- [ ] `gradle/libs.versions.toml` — the single version source: `agp`, `kotlin`, `composeBom`, `androidxCore`, `activityCompose`, plus plugin and library aliases *(as planned — superseded by F-3 below: the `coroutines`, `lifecycle` and `datastore` aliases were dropped, and `junit` + `kotlin-test` added for s02)* — E01-REQ-03.
+- [ ] `settings.gradle.kts` — `pluginManagement { includeBuild("build-logic") }`, `dependencyResolutionManagement` with `FAIL_ON_PROJECT_REPOS`, `include(":protocol", ":primary", ":companion")` — E01-REQ-02.
+- [ ] `build.gradle.kts` — root declares the catalog plugins `apply false` and nothing else — no literal versions.
+- [ ] `gradle.properties` — JVM args, parallel/caching, `android.useAndroidX=true`, `kotlin.code.style=official` — build hygiene.
+- [ ] `build-logic/settings.gradle.kts`, `build-logic/build.gradle.kts` — included build with `kotlin-dsl`, AGP and KGP from the same catalog.
+- [ ] `build-logic/src/main/kotlin/.../VeloAndroidAppPlugin.kt`, `VeloKotlinJvmPlugin.kt`, `VeloComposePlugin.kt`, `VeloAppExtension.kt` — `compileSdk` 36, `targetSdk` 36, Build-Tools 36.0.0, toolchain 17, `testOptions.unitTests.isReturnDefaultValues`, `minSdk`/`namespace` from the extension, purity scan task in `check` for `:protocol` — E01-REQ-05, E01-REQ-09, E01-REQ-10, E01-INV-2.
+- [ ] `primary/build.gradle.kts`, `companion/build.gradle.kts`, `protocol/build.gradle.kts` — convention plugins, `minSdk`+`namespace` parameters, `implementation(project(":protocol"))` for both apps, Compose dependencies for the apps — E01-REQ-04..08, E01-REQ-13..15.
+- [ ] `primary/src/main/AndroidManifest.xml`, `companion/src/main/AndroidManifest.xml` and one Compose activity each under `src/main/kotlin/com/velocompanion/{primary,companion}/` — E01-REQ-12.
+- [ ] `local.properties` — `sdk.dir` for this machine, untracked — E01-REQ-11.
+- [ ] `.gitignore` — add `local.properties`, `.gradle/`, `*.jks`, `debug.keystore`, `.cxx/`, `.kotlin/`, `captures/`, `*.apk` — E01-REQ-11.
+
+**Acceptance Criteria:**
+- E01-REQ-01: WHEN `gradlew.bat --version` runs, the system shall report Gradle 9.8.1 and the wrapper shall carry a non-empty `distributionSha256Sum`.
+- E01-REQ-02: WHEN `gradlew.bat projects` runs, the system shall list exactly `:primary`, `:companion` and `:protocol` as project modules.
+- E01-REQ-04: WHEN either application module is configured, the build shall apply `com.android.application` to it.
+- E01-REQ-05: WHEN `:protocol` is configured, the build shall apply `org.jetbrains.kotlin.jvm` to it.
+- E01-REQ-09: WHEN any module compiles, the build shall use a JDK 17 toolchain and JVM target 17.
+- E01-REQ-11: WHILE `local.properties`, `debug.keystore` or a `*.jks` exists, `git status --porcelain` shall not list it.
+- E01-REQ-12: WHEN `gradlew.bat assembleDebug` runs with no device attached, the build shall produce two debug APKs.
+- E01-REQ-15: WHEN either application resolves `:protocol`, the build shall expose it on the `implementation` configuration only.
+- F-3: WHEN `gradlew.bat check` runs, it shall be green and shall execute `:protocol:checkProtocolPurity`; `test` and `lint` shall be green on their own, and a red result is recorded as a deviation instead of a silent downgrade.
+
+## Design Notes
+
+Convention plugins are plain `Plugin<Project>` classes registered through `gradlePlugin {}` in `build-logic`, not precompiled script plugins, because `minSdk`/`namespace`/`applicationId` must arrive as a parameter. The parameter is an extension whose setter writes straight through to AGP, so the value lands before AGP freezes its DSL:
+
+```kotlin
+velocompanion {
+    namespace = "com.velocompanion.primary"
+    applicationId = "com.velocompanion.primary"
+    minSdk = 29
+}
+```
+
+`:protocol` purity is enforced by a `checkProtocolPurity` task registered by the JVM convention plugin, wired into `check`: it strips comments (nested block comments included) and string/char literals, then matches `protocol/src/main` against the ADR-003 table as regular expressions — `android.`, `androidx.`, `java.io.`, `java.net.`, `java.nio.file.`, `java.nio.channels.`, `java.time.`, `java.text.`, `java.util.logging.`, `org.slf4j.`, `timber.log.`, `kotlinx.coroutines.`, `kotlinx.serialization.`, `kotlin.reflect.`, gson/moshi, `System.currentTimeMillis(`, `System.nanoTime(`, `SystemClock.`, `Instant.now(`, `Thread.sleep(`, `kotlin.random.`, `java.util.Random`, `Random(`, `SecureRandom.getInstance(`, `SecureRandom()`, `android.util.Log`, and `suspend\s+fun`. Fully-qualified uses are caught without an import, and a mention inside a comment or a string neither fails the build nor hides a real violation beside it. On an empty module it passes trivially, which is the point — the guard exists before the code does.
+
+`:primary` and `:companion` stay empty shells: one `ComponentActivity` with a `setContent { Text(stringResource(...)) }` placeholder, no DI graph, no permissions, no services.
+
+## Verification
+
+**Commands:**
+- `.\gradlew.bat --version` — expected: `Gradle 9.8.1` and the download log matching `distributionSha256Sum`.
+- `.\gradlew.bat projects` — expected: exactly `:primary`, `:companion`, `:protocol`.
+- `.\gradlew.bat check` — expected: `BUILD SUCCESSFUL` and `:protocol:checkProtocolPurity` listed among the executed tasks (the gate command: superset of `test` + `lint`, the only entry point that runs the purity guard and `checkDebugAarMetadata`).
+- `.\gradlew.bat assembleDebug` — expected: `BUILD SUCCESSFUL`, two debug APKs on disk.
+- `.\gradlew.bat test` — expected: `BUILD SUCCESSFUL`.
+- `.\gradlew.bat lint` — expected: `BUILD SUCCESSFUL` or only warnings listed and justified in the report.
+- `.\gradlew.bat --stop` then `.\gradlew.bat assembleDebug` — expected: still green from a cold daemon (extra check for high risk).
+- `.\gradlew.bat -q javaToolchains` — expected: the Temurin 17 toolchain, provisioned by the foojay resolver rather than only found in a warm `~/.gradle/jdks`.
+- `%LOCALAPPDATA%\Android\Sdk\build-tools\36.0.0\aapt2.exe dump badging <apk>` — expected: `compileSdkVersion='36'`, `minSdkVersion:'29'`/`'26'`, `targetSdkVersion:'36'`, `versionCode='1'`, `versionName='0.1.0'`, `name='com.velocompanion.primary'`/`'com.velocompanion.companion'`.
+- `git status --porcelain` with `local.properties` present — expected: no `local.properties`, no `*.jks`, no `build/`.
+
+**Observed 2026-12-10 (host build, no device):**
+- `.\gradlew.bat --version` → `Gradle 9.8.1`, distribution downloaded on the first run from `services.gradle.org`; measured `sha256 = dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`, identical to the published `.sha256` and to `distributionSha256Sum`.
+- `.\gradlew.bat projects` → root `velocompanion` with exactly `:companion`, `:primary`, `:protocol`; `build-logic` is an included build, not a fourth module.
+- `.\gradlew.bat check` → `BUILD SUCCESSFUL`, and the task graph contains `> Task :protocol:checkProtocolPurity`.
+- `.\gradlew.bat assembleDebug` → `BUILD SUCCESSFUL`; `primary-debug.apk` (29 179 724 B, `sha256=d117ed97e1e174bbbab16003a1c6afa13b7c72ee3a3a13a6d47095d6c2d50e3b`) and `companion-debug.apk` (11 468 868 B, `sha256=0a4d8b1d852faace021a9babf7e47290e98099a41b0ae5658720f131962abaab`) under each module's `build/outputs/apk/debug/`.
+- `.\gradlew.bat test` → `BUILD SUCCESSFUL`; every test task is `NO-SOURCE` (`:protocol:test`, `:primary:testDebugUnitTest`, `:companion:testDebugUnitTest`) — the shell has no code yet; the first real tests arrive in s02, and JUnit + `kotlin-test` are already on `:protocol`'s test classpath for it.
+- `.\gradlew.bat lint` → `BUILD SUCCESSFUL`, SARIF `results: 0` for both apps.
+- `.\gradlew.bat --stop` then `.\gradlew.bat assembleDebug` → green from a cold daemon.
+- `.\gradlew.bat -q javaToolchains` → `Eclipse Temurin JDK 17`; on the clean home (below) it reads `Detected by: Auto-provisioned by Gradle`.
+- **Clean-environment proof of the toolchain resolver (F-1):** with `GRADLE_USER_HOME` pointed at an empty temp directory, `.\gradlew.bat :companion:assembleDebug` downloaded the 9.8.1 distribution and then fetched **JDK 17.0.21.1** from `https://api.foojay.io/disco/v3.0/...` into `<clean home>/jdks/eclipse_adoptium-17-amd64-windows.2`, ending `BUILD SUCCESSFUL in 11m 12s`. A later `.\gradlew.bat -q javaToolchains` in that same clean home lists `Eclipse Temurin JDK 17 (17.0.21.1+2) … Detected by: Auto-provisioned by Gradle`. The build no longer depends on this machine having JDK 17 pre-seeded in `~/.gradle/jdks`.
+- `aapt2 dump badging` → `package: name='com.velocompanion.primary' versionCode='1' versionName='0.1.0' … compileSdkVersion='36'`, `minSdkVersion:'29'`, `targetSdkVersion:'36'`; the companion reports the same with `minSdkVersion:'26'`.
+- Merged manifests (`build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml`) → `<uses-sdk android:minSdkVersion="29" android:targetSdkVersion="36" />` and `<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36" />`.
+- Compiled classes are `major=61` (Java 17) while the daemon runs on JBR 21.
+- `:primary:dependencies --configuration api` → `No dependencies`; no `project ':companion'` in `:primary` and no `project ':primary'` in `:companion`; `project ':protocol'` appears on `debugCompileClasspath` of both apps.
+- Purity guard proved both ways, including the two loopholes found in round 2: an interpolated template (`"now=${System.currentTimeMillis()}"`) and a callable reference (`System::currentTimeMillis`, `System::nanoTime`) fail with `file:line`; a temporary source calling `System.currentTimeMillis()`, `Random()` and `SecureRandom.getInstance(…)` fails with all three rules named; the same tokens inside `//`, `/* */`, plain strings, raw strings and `$ident` interpolations pass (exit 0). All temporary sources were deleted afterwards.
+- `git status --porcelain` lists no `local.properties`, no `*.jks`/`debug.keystore`/`keystore.properties`, no `build/`; `git check-ignore -v local.properties` → `.gitignore:49`.
+
+## Implementation Notes
+
+- 2026-12-10 — AGP 9.4.1 hard-rejects `org.jetbrains.kotlin.android` twice over: first "no longer required since AGP 9.0", then, with only `android.builtInKotlin=false`, "not compatible with AGP's 9.0 new DSL". The build therefore sets **both** `android.builtInKotlin=false` and `android.newDsl=false`, which is the only combination that keeps KGP 2.5.0 as the single Kotlin version (ADR-002). AGP 9.4.1's built-in Kotlin carries KGP 2.2.10, i.e. a second compiler in one build, so the built-in path was not taken. Both options are reported deprecated and slated for removal in AGP 10 — this is the F-3-shaped fact to hand to the architect.
+- 2026-12-10 — Compose BOM 2026.12.00 is unusable with `compileSdk` 36: it resolves Compose 1.13.1 and material3 1.5.0, whose AAR metadata requires `minCompileSdk=37` (`androidx.core` 1.19.x likewise). `compileSdk` 37 is explicitly deferred by ADR-002, so the catalog pins **Compose BOM 2026.06.01** — the newest BOM whose AAR metadata was actually checked against `compileSdk` 36 (Compose 1.11.4 / material3 1.4.0, `minCompileSdk` 35); BOMs 2026.08.00, 2026.09.00 and 2026.11.01 were never checked, so this is the newest verified one, not the newest existing one — and **core-ktx 1.18.0**, the newest core checked against 36 (`minCompileSdk` 36). `activity-compose` 1.13.0 is used by the Compose convention and checked against 36. *(Superseded: this entry originally also listed lifecycle 2.11.1 and datastore-preferences 1.3.0 as pins; both left the catalog in F-3.)*
+- 2026-12-10 — Convention plugins are ordinary `Plugin<Project>` classes registered through `gradlePlugin {}`, not the precompiled script plugins the spine sketches, because `minSdk`/`namespace` must arrive as a typed parameter: `VeloAppExtension`'s setters write straight into AGP's DSL while the module script is still being evaluated, which avoids an `afterEvaluate` race with AGP's DSL freeze. Plugin ids match the spine: `velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`.
+- 2026-12-10 — `buildTools` went into `libs.versions.toml` rather than a constant in `build-logic`, so that no dotted version literal survives outside the catalog; only SDK levels (36/36) and the toolchain (17) stay in `VeloBuild`.
+- 2026-12-10 — Lint first reported `RedundantLabel`, `DataExtractionRules`, `MissingApplicationIcon` per app; all three were fixed, not justified: activity labels dropped, a stub vector icon added, and both apps now lint at zero findings. *(Superseded on INV-6: the first fix excluded backup twice, through `data_extraction_rules` for API 31+ and `backup_rules` for API 26–30. Both XML files were deleted in the fix round — the final state is one mechanism, `android:allowBackup="false"`, with the `DataExtractionRules` lint warning suppressed by `tools:ignore` and explained in the manifest comment. See F-13 below.)*
+- 2026-12-10 — The wrapper was generated by the official 9.8.1 distribution (`gradle wrapper --gradle-version 9.8.1 --distribution-type bin`) so that no cached 8.14.3/9.4.1 distribution was ever used to build the project; afterwards every command went through `gradlew.bat`. `gradlew` needs `git add --chmod=+x` at commit time, since it is created on Windows.
+- 2026-12-10 — Not done here, on purpose: `gradle/verification-metadata.xml` — that debt is **`VM-1`, owned by s02** (the first story that adds an external test dependency), as ADR-002 and the spine now record; the purity scan covers `:protocol` only, wired into `check`; `AGENTS.md` "Running and verifying" still says no wrapper exists and needs a `bmad-project-context` refresh once this lands.
+- 2026-12-10 — Review: this run had no subagents, so no independent lens ran (`lenses_ran: []`). The self-review against the acceptance criteria is in `## Review Triage Log`; the standalone Quick-lens prompt for a fresh session sits in `story-e01-s01-foundation-plan.quick.md`.
+
+### Fix round after review `changes_requested` (2026-12-10)
+
+- **F-1 (major)** — `settings.gradle.kts` now applies `org.gradle.toolchains.foojay-resolver-convention` 1.0.0, so JDK 17 is provisioned, not merely inherited from this machine's `~/.gradle/jdks`; the pin itself is `jvmToolchain(17)` in the convention plugin, and `.java-version` is only a hint for jenv/asdf/mise (Gradle does not read it, and changing it does not change the build). Proved on an empty `GRADLE_USER_HOME`: Gradle pulled JDK 17.0.21.1 from `api.foojay.io` and `:companion:assembleDebug` finished green in 11m 12s. Its version is the one documented literal outside the catalog, because settings plugins resolve before the version catalog exists.
+- **F-2 (major)** — `gradlew.bat check` is now the gate command in the story's Verification, its `Done when`, and here: it is the only entry point that runs `:protocol:checkProtocolPurity` and `checkDebugAarMetadata`. Confirmed by the executed task list (`> Task :protocol:checkProtocolPurity`) rather than by assumption.
+- **F-3 (minor)** — unused catalog entries removed: `kotlinx-coroutines`, `lifecycle` and `datastore` versions plus the five library aliases nobody resolved. The catalog now holds only what the build uses; the story that first depends on coroutines pins them.
+- **F-4 (minor)** — `versionCode` 1 and `versionName` `0.1.0` come from a single source (`VeloBuild`, one value for both apps, since they ship as a pair), and `applicationId` is declared explicitly in each module beside `namespace` and validated by the convention plugin. `aapt2 dump badging` confirms `versionCode='1' versionName='0.1.0'` and `name='com.velocompanion.primary'` / `'com.velocompanion.companion'`.
+- **F-5 (minor)** — `.gitattributes` added (`gradlew text eol=lf`, `*.sh text eol=lf`, `*.bat text eol=crlf`, `*.jar binary`); the commit still needs `git update-index --add --chmod=+x gradlew`, which is the orchestrator's step.
+- **F-6 (minor)** — the purity scan was rebuilt: comments (nested block comments included) and string/char literals are stripped, the token list now covers the whole ADR-003 table (I/O, `java.time`, `java.text`, randomness, loggers, serialization, reflection, coroutines, `Thread.sleep`) and `suspend` is matched as `suspend\s+fun`. Proven both ways with temporary sources: a real violation fails (exit 1, three rules named with file:line), the same tokens inside comments and a string pass (exit 0).
+- **F-7 (minor)** — the plan and the story state plainly that every test task is `NO-SOURCE` today and that s02 brings the first real tests; JUnit 4.13.2 and `kotlin-test` 2.5.0 are wired as `:protocol` `testImplementation` so s02 has a harness instead of a build task.
+- **F-8 (minor)** — the story's pin table and `Done when` now say Compose BOM 2026.06.01, with a dated Decision in the ticket's Notes; APK sizes and hashes are rewritten from the final tree (`primary-debug.apk` 29 179 724 B / `d117ed97…c50e3b`, `companion-debug.apk` 11 468 868 B / `0a4d8b1d…2abaab`).
+- **F-10 (minor)** — the E01-REQ-06/07/08/09 check method is now the merged manifest plus `aapt2 dump badging`, with the expected strings written out, instead of `:primary:properties`, which prints none of them.
+- **F-11 (nit)** — one source per value: `VeloBuild.SDK_LEVEL` feeds both `compileSdk` and `targetSdk`; `jvmToolchain(17)` is the only JVM-target declaration (the explicit `compilerOptions.jvmTarget` is gone) and `compileOptions` derives from `JavaVersion.toVersion(VeloBuild.JDK_TOOLCHAIN)`.
+- **F-12 (nit)** — the root `plugins { … apply false }` block is kept and labelled as IDE-only: it feeds Android Studio's type-safe accessors and changes nothing for modules, whose plugins come from `build-logic`.
+- **F-13 (nit)** — INV-6 is expressed once: `android:allowBackup="false"`, with `dataExtractionRules`/`fullBackupContent` and their two XML files removed as redundant, and the lint suppression (`tools:ignore="DataExtractionRules"`) explained in the manifest comment.
+- **F-14 (nit)** — the theme difference is now explained where it is declared: `primary` is light (phone in the pocket, viewed in shade), `companion` is dark on purpose (handlebar in sunlight — less glare, less OLED draw, contrast carried by INV-10), and both hand over to `VelocompanionTheme` in E02.
+- **F-15 (nit)** — the placeholder text moved to `strings.xml` (`shell_placeholder`) and is read through `stringResource`; the adaptive-icon question is recorded below as a UX-story note instead of being half-done here.
+- **F-16 (nit)** — `build-logic` documents the embedded-Kotlin ceiling: conventions compile with Gradle's Kotlin 2.4.10, modules with KGP 2.5.0, so convention code must stay inside the embedded language level.
+- **F-18 (nit)** — `.gitignore` gained `keystore.properties`, `signing.properties`, `*.iml` and `.externalNativeBuild/`, per the AGENTS.md rule about keys and the passwords next to them.
+- Still open for other owners: `gradle/verification-metadata.xml` — debt `VM-1`, owned by s02 (the first story that adds an external dependency), not by this one — the adaptive launcher icon and the real theme (UX/E02), and `AGENTS.md` "Running and verifying", which still says no wrapper exists and needs a `bmad-project-context` refresh.
+
+### Fix round after `accept_with_nits` (2026-12-10)
+
+- **N-4 (nit, but a real hole)** — two ways past the purity guard, both proved by the reviewer, are closed: string templates are no longer stripped wholesale — the body of `${…}` (brace-balanced, nested included) is fed back into the scanned text, and simple `$ident` names are preserved — so `fun tmpl(): String = "now=${System.currentTimeMillis()}"` now fails; and method references gained their own rules, `::\s*currentTimeMillis\b` and `::\s*nanoTime\b`, so `fun ref(): () -> Long = System::currentTimeMillis` fails too. Re-proved after the change: both probes exit 1 with `TempLoopholes.kt:4/6/8` and the matching rule; the clean probe (comments, block comments, plain strings, raw strings, `$ident`, a harmless `${if (true) 1 else 2}`) exits 0. Temporary sources deleted; the tree is back to 36 entries under `git status --porcelain -uall`.
+- **N-3 (nit)** — `.java-version` no longer claims to pin anything: the pin is `jvmToolchain(17)` in the convention plus the foojay resolver, and `.java-version` is a hint for jenv/asdf/mise only. Fixed in the story (pin table, `Done when`, Notes fact, Notes decision) and in F-1 above.
+- **N-5 (nit)** — "last BOM under API 36" replaced by "the newest BOM whose AAR metadata was actually checked against `compileSdk` 36", in the story's Decision, in the plan's implementation note, and in the `gradle/libs.versions.toml` comments for both `composeBom` and `androidxCore`. The unchecked BOMs between 2026.06.01 and 2026.12.00 (2026.08.00, 2026.09.00, 2026.11.01) are named. ADR-002 is the architect's file and was left alone.
+- **N-6 (nit)** — the plan's older entries were rewritten in place instead of contradicting the fix log: the BOM/AndroidX note no longer lists `lifecycle 2.11.1` and `datastore-preferences 1.3.0` as pins (marked superseded), the lint note now describes INV-6 as it ended up (one `allowBackup="false"`, the two XML files deleted, `tools:ignore` explained), and `verification-metadata` is recorded as debt **`VM-1` in s02** in both places. `activity-compose` stays in the catalog: it is used by the Compose convention.
+
+## Plan Change Log
+
+## Review Triage Log
+
+- 2026-12-10 — review round 1 (independent reviewer, `changes_requested`): F-1 `high` → patch (toolchain resolver + `.java-version` + clean-home proof); F-2 `high` → patch (`check` in the gate, story and plan); F-3 `medium` → patch (dead catalog entries removed); F-4 `medium` → patch (`versionCode`/`versionName`/`applicationId`); F-5 `medium` → patch (`.gitattributes` + commit-time chmod note); F-6 `medium` → patch (full ADR-003 token table, `suspend\s+fun`, comment/string stripping, proved both ways); F-7 `medium` → patch (NO-SOURCE stated; JUnit + `kotlin-test` wired); F-8 `medium` → patch (story aligned with the catalog, dated Decision, APK sizes and hashes refreshed); F-10 `medium` → patch (merged manifest + `aapt2 dump badging` as the check method); F-11, F-12, F-13, F-14, F-15, F-16, F-18 `low` → patch. Not this change's problem: F-9 and F-17 (ADR-002 wording on `distributionType` and the legacy variant API) go to the architect.
+- 2026-12-10 — earlier headless pass: no independent lens available, self-review only against E01-REQ-01..15 and E01-INV-1/2, no findings. That limitation is now closed by review round 1 above.
+- 2026-12-10 — review round 2 (`accept_with_nits`, all 16 round-1 items confirmed closed): N-4 `medium` → patch (string interpolation and method references are now caught; re-proved both ways); N-3 `low` → patch (`.java-version` described as a version-manager hint, not a pin); N-5 `low` → patch ("newest verified BOM/core", not "newest under API 36", in story, plan and catalog comments); N-6 `low` → patch (stale plan entries rewritten in place, `VM-1` ownership corrected, `activity-compose` confirmed as intentionally kept).
+
diff --git a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.quick.md b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.quick.md
new file mode 100644
index 0000000..f1a9693
--- /dev/null
+++ b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.quick.md
@@ -0,0 +1,3565 @@
+<!--
+  Standalone Quick review lens for story-e01-s01-foundation (ticket 1.1).
+  Regenerated 2026-12-10 after the changes_requested fix round. Independent
+  lenses could not be launched from the build session, so this file stages the
+  whole review: paste the prompt below into a fresh session that shares this
+  repository.
+
+  NOTE: the diff also contains the architect's ADR-002 / arch-spine edits
+  (F-9, F-17). Those are not this story's work — review the build shell only.
+-->
+
+---
+
+Read `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md` — the plan holding the acceptance criteria and intent — and the files its frontmatter `context:` lists. Read `AGENTS.md` at the repository root; that is the rules. Then read the unified diff appended at the end of this file — it is the change under review.
+
+Report unmet requirements, invariants, OKR measurement checks, or legacy acceptance criteria (citing traced IDs when present), broken rules, and bugs. Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list of findings only — no severity, priority, or ranking.
+
+Review by inspection only. Do not modify code, run builds or tests, or invoke quality gates. Do not invoke any skill, and do not spawn subagents of your own — you are the reviewer. Return your findings as text in your final message.
+
+Already-recorded context you should weigh rather than re-derive: review round 1 was `changes_requested` and every finding (F-1..F-8, F-10..F-16, F-18) is answered in the plan's `## Implementation Notes` and `## Review Triage Log`. Report those only if the fix is wrong, incomplete, or has an unrecorded consequence. `gradle/verification-metadata.xml`, the adaptive launcher icon and the real theme are deliberately deferred and recorded as such.
+
+---
+
+## Unified diff from baseline `2e8e6b010b026f32e636847b04f0564803c4b4d6`
+
+```diffdiff --git a/.gitattributes b/.gitattributes
+new file mode 100644
+index 0000000..5226eb8
+--- /dev/null
++++ b/.gitattributes
+@@ -0,0 +1,7 @@
++# Git-атрибуты: переводы строк и бинарные файлы (F-5).
++# Без них gradlew уходит в коммит с CRLF, а обёртка на Unix ломается.
++
++gradlew text eol=lf
++*.sh text eol=lf
++*.bat text eol=crlf
++*.jar binary
+diff --git a/.gitignore b/.gitignore
+index 2182bca..ae584d6 100644
+--- a/.gitignore
++++ b/.gitignore
+@@ -44,3 +44,19 @@ desktop.ini
+ __pycache__/
+ *.py[cod]
+ .venv/
++
++# Android / Gradle (E01-REQ-11, AGENTS.md Policy)
++local.properties
++.gradle/
++.kotlin/
++.cxx/
++.externalNativeBuild/
++captures/
++*.jks
++*.keystore
++debug.keystore
++keystore.properties
++signing.properties
++*.iml
++*.apk
++*.aab
+diff --git a/.java-version b/.java-version
+new file mode 100644
+index 0000000..98d9bcb
+--- /dev/null
++++ b/.java-version
+@@ -0,0 +1 @@
++17
+diff --git a/_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md b/_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
+index 361abd5..decb6d0 100644
+--- a/_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
++++ b/_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
+@@ -3,7 +3,8 @@ id: ADR-002
+ title: "Pinned toolchain behind a Gradle wrapper and a version catalog"
+ status: accepted
+ date: 2026-12-09
+-deciders: [architect]
++updated: 2026-12-10
++deciders: [architect, product owner]
+ binds: [E01]
+ related: [AD-2, AD-11]
+ ---
+@@ -12,67 +13,152 @@ related: [AD-2, AD-11]
+ 
+ ## Context
+ 
+-В репозитории нет wrapper'а, ни `java`, ни `gradle` не в PATH (AGENTS.md). Версии Gradle, AGP, Kotlin и Compose выбирает архитектор, а кладёт их первая история — E01. Неверная тройка версий проявится не сразу: сборка «почти работает», падает на lint, KSP или на `Configuration.setVisible` deprecation, и каждый следующий эпик спорит с первым.
++В репозитории не было wrapper'а, ни `java`, ни `gradle` в PATH (AGENTS.md). Версии Gradle, AGP, Kotlin и Compose выбирает архитектор, а кладёт их первая история — E01. Неверная тройка версий проявляется не сразу: сборка «почти работает», падает на lint, KSP или на deprecation в конфигурации, и каждый следующий эпик спорит с первым.
+ 
+ Проверено на 2026-12-09: текущий Gradle — 9.9.3 ([services.gradle.org](https://services.gradle.org/versions/current)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17, Build-Tools 36.0.0, поддерживает API до 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)); Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); последний стабильный Compose BOM — 2026.12.00 ([Google Maven](https://dl.google.com/dl/android/maven2/androidx/compose/compose-bom/maven-metadata.xml)).
+ 
++**Поправка от 2026-12-10 по факту первой истории.** Два исходных утверждения оказались неверны, и владелец продукта согласился привести ADR к реальности, а не подгонять реальность под ADR:
++
++1. **Compose BOM 2026.12.00 не годится.** Его AAR-метаданные требуют `minCompileSdk=37` (Compose 1.13.1, material3 1.5.0), а `compileSdk` 37 в этом решении отложен. Собрано на BOM **2026.06.01** (Compose 1.11.4, material3 1.4.0, `minCompileSdk=35`). По тому же правилу `androidx.core:core-ktx` берётся **1.18.0**, а не 1.19.1 (1.19.x требует 37).
++2. **AGP 9.4.1 не принимает внешний KGP «как есть».** С встроенным Kotlin — «no longer required since AGP 9.0»; с `android.builtInKotlin=false` без второго флага — «not compatible with AGP's 9.0 new DSL». Собирается только пара флагов `android.builtInKotlin=false` + `android.newDsl=false`.
++
++Обе поправки не меняют архитектуру: `:protocol` по-прежнему на внешнем KGP, схема кадров не тронута, `minSdk` 26/29 не тронуты.
++
+ ## Decision
+ 
++### Итоговая таблица версий
++
+ | Компонент | Версия | Обоснование |
+ |---|---|---|
+ | Gradle (wrapper) | 9.8.1 | верхняя граница полной поддержки KGP 2.5.0 |
+ | AGP | 9.4.1 | верхняя граница полной поддержки KGP 2.5.0 (9.5.x уже вне неё) |
+-| Kotlin / KGP | 2.5.0 | текущий стабильный |
++| Kotlin / KGP | 2.5.0 | единственный компилятор Kotlin в сборке |
+ | Compose compiler plugin | 2.5.0 | версионируется с Kotlin |
+-| Compose BOM | 2026.12.00 | текущий стабильный |
+-| JDK / toolchain / JVM target | 17 | минимум AGP 9.x |
+-| Build-Tools | 36.0.0 | минимум AGP 9.5; для 9.4.1 подтверждает E01 |
+-| `compileSdk` / `targetSdk` | 36 | 37 доступен в AGP 9.5, вводится отдельным решением |
++| Compose BOM | **2026.06.01** | Compose 1.11.4, material3 1.4.0, `minCompileSdk=35` — совместим с `compileSdk` 36 |
++| `androidx.core:core-ktx` | **1.18.0** | 1.19.x требует `minCompileSdk=37` |
++| `androidx.activity:activity-compose` | **1.13.0** | вне BOM, `minCompileSdk` ≤ 36 |
++| `androidx.lifecycle` | **2.11.1** | вне BOM, `minCompileSdk` ≤ 36 |
++| `androidx.datastore:datastore-preferences` | **1.3.0** | вне BOM, `minCompileSdk` ≤ 36 |
++| `org.jetbrains.kotlinx:kotlinx-coroutines` | **1.11.0** | обеим приложениям |
++| `org.maplibre.gl:android-sdk` | 13.8.0, **закрепляется в E03** | решение владельца 2026-12-09; строки в `gradle/libs.versions.toml` пока **нет** — она появляется в E03 вместе с первой картой, только в `:companion` |
++| JDK / toolchain / JVM target | 17 | минимум AGP 9.x; Temurin 17.0.19 уже в `~/.gradle/jdks` |
++| SDK Build-Tools | **36.0.0** | установлен вместе с platform android-36 |
++| `compileSdk` / `targetSdk` | **36 / 36** | зафиксировано; 37 — только отдельным решением |
+ | `minSdk` | 26 `:companion`, 29 `:primary` | AGENTS.md, OQ-6, INV-11 |
+ 
+-Правила:
++Правило «каталог — единственный источник версий» действует для всего, что каталог содержит. Единственное записанное исключение — MapLibre: версия согласована, но записи в каталоге ещё нет, потому что зависимость не подключена ни к одному модулю. Утверждать, что она «закреплена», пока её нет в `libs.versions.toml`, было бы неправдой; поэтому строка помечена «закрепляется в E03».
+ 
+-- Версии существуют только в `gradle/libs.versions.toml`; в `build.gradle.kts` литеральных версий нет.
+-- Вся сборка — через `gradlew`/`gradlew.bat`; `gradle` без wrapper'а не используется никогда.
+-- Kotlin применяется как `org.jetbrains.kotlin.android` (KGP), а не через встроенную поддержку Kotlin в AGP 9: один источник версии Kotlin для всех трёх модулей.
+-- `minSdk` задаётся параметром convention-плагина, а не в двух build-файлах.
+-- `:protocol` использует `org.jetbrains.kotlin.jvm` с тем же KGP.
++### Правило `compileSdk` и зависимостей
+ 
+-## Alternatives considered
++`compileSdk` держится на **36** вместе с `targetSdk` 36. Зависимость, у которой в AAR-метаданных `minCompileSdk=37` (файл `META-INF/com/android/build/gradle/aar-metadata.properties`), **не берётся**, пока не появится отдельное решение о 37. Это правило, а не предпочтение: AGP падает на такой зависимости с явным сообщением, поэтому «случайно взяли» видно сразу, но ценой красной сборки.
+ 
+-1. **Самые новые версии (Gradle 9.9.3, AGP 9.5.3).** Соблазнительно, но KGP 2.5.0 не гарантирует их; выигрыш нулевой — ни одна функция AGP 9.5 инициативе не нужна. Отвергнуто.
+-2. **AGP 8.x LTS-подобный ряд.** Старее, безопаснее по экосистеме, но AGP 8 уходит с поддержки, а Compose BOM 2026.12.00 требует свежего AGP. Отвергнуто.
+-3. **Встроенный Kotlin AGP 9 (`android.builtInKotlin`).** Меньше плагинов, но версия Kotlin тогда живёт в AGP и расходится с `:protocol`. Отвергнуто до отдельного решения.
+-4. **Версии в `build.gradle.kts` каждого модуля.** Три места правды. Отвергнуто.
+-5. **`compileSdk`/`targetSdk` 37 сразу.** Возможен, но тянет поведенческие изменения Android 17 в MVP без выгоды. Отложено (Explicitly deferred).
++Порядок действий при добавлении или обновлении зависимости:
+ 
+-## Consequences
++1. Проверить `minCompileSdk` в AAR-метаданных до правки каталога, а не после красной сборки.
++2. Если `minCompileSdk > 36` — либо взять предыдущую версию, либо не брать зависимость вовсе.
++3. Исключение возможно только отдельным ADR, который одновременно поднимает `compileSdk`, `targetSdk` и перепроверяет поведенческие изменения API 37.
+ 
+-- Тройка 9.8.1 / 9.4.1 / 2.5.0 — единственная точка, где все три таблицы совместимости говорят «полностью поддерживается».
+-- E01 обязан положить `gradle-wrapper.jar`, `gradlew`, `gradlew.bat` и `gradle-wrapper.properties`; без них ни один гейт не запускается.
+-- Обновление любой из версий — отдельная история с прогоном G1 и G2.
+-- AndroidX-зависимости вне Compose BOM фиксируются при первом разрешении с `--write-verification-metadata`; это делает E01, а не архитектор.
++### Флаги AGP 9.4.1 (известное ограничение)
+ 
+-## Состояние машины на 2026-12-09 (предупреждение, не блокер)
++В `gradle.properties`:
+ 
+-Проверено на рабочей машине перед первой сборкой:
++```properties
++android.builtInKotlin=false
++android.newDsl=false
++```
+ 
+-| Что | Состояние | Следствие |
++Почему так: без первого флага AGP сам приносит KGP (в этом случае — 2.2.10) и внешний `org.jetbrains.kotlin.android` отвергается как «no longer required since AGP 9.0»; без второго AGP отвергает внешний KGP как «not compatible with AGP's 9.0 new DSL». Пара флагов сохраняет KGP 2.5.0 **единственным** источником версии Kotlin для всех трёх модулей, включая `:protocol` на `org.jetbrains.kotlin.jvm`. Альтернатива — встроенный Kotlin — дала бы два компилятора в одной сборке (2.2.10 для приложений, 2.5.0 для `:protocol`) и расхождение языка.
++
++**Радиус поражения больше, чем «два флага».** `android.newDsl=false` оставляет сборку на legacy variant API: `applicationVariants`, `testVariants`, `unitTestVariants` объявлены obsolete во всех модулях и **удаляются в AGP 10**. Это не косметика: любой код, который читает варианты через эти коллекции, придётся переписать на новый API, а `build-logic` — на новый DSL. Поэтому при переходе на AGP 10 уходят **три вещи одновременно**: `android.builtInKotlin=false`, `android.newDsl=false` и legacy variant API; вместе с ними `:protocol` переезжает на версию KGP, которую приносит AGP. Это миграция, а не «снять два флага».
++
++**План выхода:** при переходе на AGP 10 либо переезжаем на встроенный Kotlin и фиксируем KGP от AGP как единственный (тогда `:protocol` тоже переводится на эту версию, а вариант-API переписывается), либо ждём AGP, который снова разрешит внешний KGP. Решение о переходе — **отдельный ADR** с оценкой миграции `build-logic` и всех обращений к вариантам, а не молчаливая правка версии в каталоге.
++
++### Wrapper: что проверено и какие ключи существуют
++
++Bootstrap-генерация обёртки выполнена официальным дистрибутивом 9.8.1: `gradle wrapper --gradle-version 9.8.1 --distribution-type bin` (это опция задачи `wrapper`, а не свойство файла). Дальше — только `gradlew.bat`; bare `gradle` в проекте больше не вызывается.
++
++`gradle-wrapper.properties` содержит только ключи, которые действительно существуют в Gradle:
++
++```properties
++distributionBase=GRADLE_USER_HOME
++distributionPath=wrapper/dists
++distributionUrl=https\://services.gradle.org/distributions/gradle-9.8.1-bin.zip
++distributionSha256Sum=dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f
++networkTimeout=10000
++validateDistributionUrl=true
++zipStoreBase=GRADLE_USER_HOME
++zipStorePath=wrapper/dists
++```
++
++Тип дистрибутива (`bin` или `all`) задаётся **в самом URL** — суффиксом `-bin.zip`; отдельного свойства `distributionType` не существует ни в одной версии Gradle, и добавлять его нельзя. Полный список допустимых ключей: `distributionBase`, `distributionPath`, `distributionUrl`, `distributionSha256Sum`, `networkTimeout`, `validateDistributionUrl`, `zipStoreBase`, `zipStorePath`; всё остальное — выдумка, которая тихо игнорируется.
++
++Проверены две вещи, обе против опубликованных значений на `services.gradle.org`:
++
++| Что | Значение | Итог |
+ |---|---|---|
+-| JDK 17 | Eclipse Adoptium **17.0.19** уже скачан Gradle'ом в `~/.gradle/jdks` | toolchain 17 разрешается локально, без сети; `jvmToolchain(17)` не потянет загрузку JDK |
+-| `JAVA_HOME` | JBR **21.0.10** | демон Gradle 9.x запустится на 21 — это поддерживается; компиляция идёт toolchain'ом 17. Если понадобится жёстко — `org.gradle.java.home` на Temurin 17, но это не требуется |
+-| Android SDK | platform **android-36**, build-tools **36.0.0** присутствуют | `compileSdk` 36 и Build-Tools 36.0.0 доступны сразу; скачивание SDK не нужно |
+-| Дистрибутив Gradle | в кэше есть **8.14.3** и **9.4.1**, **9.8.1 отсутствует** | первая сборка скачает distribution (~130–150 МБ) из `services.gradle.org`; это требует сети и занимает время, но не является блокером |
++| SHA-256 дистрибутива `gradle-9.8.1-bin.zip` | `dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f` | совпал |
++| SHA-256 `gradle-wrapper.jar` из официального дистрибутива | `3b8a2577…7ce68e98` (полное значение — в логе bootstrap-истории) | совпал |
++
++Сумма дистрибутива — проверяемое значение: несовпадение означает подмену и останавливает сборку. Хеш `gradle-wrapper.jar` проверяется отдельно, потому что именно jar исполняется при первом запуске и он единственный файл обёртки, который нельзя прочитать глазами.
+ 
+-Практические выводы для E01:
++### Convention-плагины: `Plugin<Project>`, а не precompiled script
+ 
+-- В `gradle-wrapper.properties` указать `distributionUrl` на 9.8.1 и добавить `distributionSha256Sum` (значение берётся с `services.gradle.org`), чтобы первая же загрузка была проверяемой.
+-- Если сеть недоступна, временная работа на 9.4.1 допустима только для локальной проверки конфигурации: компиляция Kotlin 2.5.0 на Gradle 9.4.1 вне заявленного диапазона (8.14–9.8.1) и не считается зелёным гейтом.
+-- Не подменять wrapper на локальный `gradle` из кэша: это нарушает AGENTS.md и делает сборку невоспроизводимой.
++В `build-logic` плагины реализованы обычными классами `Plugin<Project>` и зарегистрированы через блок `gradlePlugin {}`, а не precompiled script plugins (`*.gradle.kts` из первоначального скелета). Причина: `minSdk` и `namespace` обязаны приходить параметром расширения, а сеттеры должны писать в AGP DSL до его заморозки — в precompiled script это неудобно и легко получить «cannot change after locked» на первом же модуле с отличающимся `minSdk`.
++
++Идентификаторы плагинов не изменились: `velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`.
++
++### Verification metadata: вместе с первой внешней зависимостью, а не «до неё»
++
++`gradle/verification-metadata.xml` в bootstrap-истории **не генерировался** и в её критерии приёмки не входил. Первоначальная формулировка «отдельная история E01 до первой истории с новой внешней зависимостью» оказалась невыполнимой: следующая история (s02, golden-векторы) сама добавляет тестовые зависимости — JUnit и `kotlin-test`, — которых в каталоге нет. «До» не существует: первая же история с внешней зависимостью и есть та, в которой metadata нужна.
++
++Решение: **verification-metadata приезжает в s02, в одной истории с первой внешней зависимостью.** Порядок внутри истории: добавить `junit`/`kotlin-test` в каталог → сгенерировать `gradle/verification-metadata.xml` прогоном, который разрешает и тестовые конфигурации (`gradlew.bat --write-verification-metadata sha256 assembleDebug test`; прогон только `help` этого не сделает и записей по тестовым зависимостям не даст) → закоммитить файл → прогнать G1 с ним.
++
++**Отслеживаемый пункт (не абзац):**
++
++| Пункт | Что закрывает | Статус | Владелец |
++|---|---|---|---|
++| `VM-1` — `gradle/verification-metadata.xml` в git, G1 зелёный с ним | защита цепочки поставки для всех зависимостей, включая тестовые | **не выполнено**; откроется в s02 (golden-векторы) | E01 |
++
++**Пока VM-1 не закрыт, действует явное правило:** каталог правит только та история, которая реально подключает зависимость (сейчас это s02), новых зависимостей вне каталога нет, а защита цепочки держится на трёх вещах — каталоге, ревью и сверенных хешах обёртки (дистрибутив и `gradle-wrapper.jar`). Это слабее криптографической проверки зависимостей, и в ADR это записано как долг, а не как «сделано».
++
++## Alternatives considered
++
++1. **`compileSdk` 37 ради BOM 2026.12.00.** Владелец отказался: это тянет поведенческие изменения Android 17 в MVP и расширяет поверхность проверки ради версии библиотеки, которая ничего не даёт продукту. Отвергнуто.
++2. **Самые новые версии (Gradle 9.9.3, AGP 9.5.3).** KGP 2.5.0 не гарантирует их; выигрыш нулевой. Отвергнуто.
++3. **AGP 8.x.** Уходит с поддержки, а Compose-стек и так уже свернут под `compileSdk` 36. Отвергнуто.
++4. **Встроенный Kotlin AGP (`android.builtInKotlin=true`).** Меньше флагов, но два компилятора в одной сборке: 2.2.10 у приложений, 2.5.0 у `:protocol`. Отвергнуто до AGP 10 и отдельного ADR.
++5. **Один флаг вместо двух.** Проверено: сборка не проходит ни с `builtInKotlin=false` в одиночку, ни с `newDsl=false` в одиночку. Отвергнуто фактом.
++6. **Precompiled script plugins в `build-logic`.** Не дают чисто передать `minSdk`/`namespace` параметром и провоцируют правку DSL после заморозки. Отвергнуто.
++7. **Версии в `build.gradle.kts` каждого модуля.** Три места правды. Отвергнуто.
++
++## Consequences
++
++- Тройка 9.8.1 / 9.4.1 / 2.5.0 остаётся единственной точкой, где все три таблицы совместимости говорят «полностью поддерживается»; Compose-стек подрезан под `compileSdk` 36, а не наоборот.
++- Стек Compose отстаёт от последнего BOM на несколько минорных версий. Это осознанная плата за `compileSdk` 36; отставание снимается тем же ADR, который поднимет 37.
++- Два deprecated-флага AGP — известный технический долг с датой: AGP 10. Вместе с ними уходит legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`), поэтому переход — миграция `build-logic` и перенос `:protocol` на KGP от AGP, а не снятие двух строк из `gradle.properties`. Это записано здесь, чтобы переход не выглядел «внезапной поломкой сборки».
++- `:protocol` использует тот же KGP 2.5.0 и не знает ни одного AGP-флага: контракт не зависит от того, как собраны приложения. Переезд `:protocol` на версию KGP от AGP неизбежен только при переходе на AGP 10 — это часть того же ADR о миграции.
++- Первая же красная сборка после обновления зависимости объясняется сообщением о `minCompileSdk`, а не «магией версий» — правило одно и проверяемое.
++- Каталог пока не покрывает всё: MapLibre согласован, но записи нет до E03. Пока это так, утверждение «каталог — единственный источник» верно только для того, что в нём есть, и это честно записано в таблице.
++- Verification metadata — открытый долг `VM-1`: до s02 подмена зависимости ловится каталогом, ревью и сверенными хешами обёртки, а не криптографически.
++
++## Состояние машины на 2026-12-10
++
++| Что | Состояние | Следствие |
++|---|---|---|
++| JDK 17 | Eclipse Adoptium **17.0.19** в `~/.gradle/jdks` | toolchain 17 разрешается без сети |
++| `JAVA_HOME` | JBR **21.0.10** | демон Gradle 9.x на 21, компиляция toolchain'ом 17 — поддерживается |
++| Android SDK | platform **android-36**, build-tools **36.0.0** | `compileSdk` 36 и Build-Tools 36.0.0 доступны локально |
++| Дистрибутив Gradle | после bootstrap 9.8.1 присутствует в кэше | повторная загрузка не нужна; сумма уже сверена |
++| Сборка | `gradlew.bat` bootstrap-истории отработал | ветка `main` не затронута, рабочая ветка истории собрана |
+ 
+ ## Verification
+ 
+-- `gradlew.bat --version` показывает 9.8.1; `gradlew.bat :protocol:build` и `gradlew.bat assembleDebug` зелёные.
+-- `gradlew.bat lint` не содержит ошибок `NewApi` (это же — гейт AD-11).
+-- В репозитории нет вызовов `gradle` без `w`; проверяется ревью и CI-скриптом.
+-- Первая сборка скачивает distribution 9.8.1 (в кэше машины его нет): в PR E01 приложить строку лога о загрузке и указанный `distributionSha256Sum`, чтобы следующий разработчик не скачивал непроверенное.
++- `gradlew.bat --version` показывает Gradle 9.8.1; `distributionSha256Sum` в `gradle-wrapper.properties` равен `dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`, а SHA-256 `gradle-wrapper.jar` совпадает с официальным (`3b8a2577…7ce68e98`).
++- В `gradle-wrapper.properties` нет несуществующих ключей: в частности, отсутствует `distributionType` — тип дистрибутива задан суффиксом `-bin.zip` в `distributionUrl`.
++- `gradlew.bat assembleDebug`, `gradlew.bat test`, `gradlew.bat lint` зелёные; `lint` без ошибок `NewApi` (это же — гейт AD-11).
++- `assembleDebug` не печатает предупреждений об obsolete variant API; если появятся — значит код читает `applicationVariants`/`testVariants`/`unitTestVariants` и его надо переписать до AGP 10.
++- В собранных AAR нет зависимости с `minCompileSdk=37`: проверяется чтением `META-INF/com/android/build/gradle/aar-metadata.properties` у Compose-артефактов (ожидаемо 35 по BOM 2026.06.01) и у `core-ktx` 1.18.0 (ожидаемо ≤ 36; точное значение фиксируется в истории, которая его подключает).
++- `gradlew.bat buildEnvironment` показывает KGP 2.5.0 и не показывает второго Kotlin-плагина; `:protocol` собирается тем же KGP.
++- В `gradle/libs.versions.toml` нет записи MapLibre до E03; когда появится — зависимость подключена только к `:companion`.
++- В `gradle.properties` присутствуют ровно два AGP-флага (`android.builtInKotlin=false`, `android.newDsl=false`), и в репозитории нет вызовов `gradle` без `w`.
++- Плагины `velocompanion.android.app`, `.android.compose`, `.kotlin.jvm` зарегистрированы через `gradlePlugin {}` и разрешаются из `includeBuild("build-logic")`.
+diff --git a/_bmad-output/arch-velocompanion/arch-velocompanion.md b/_bmad-output/arch-velocompanion/arch-velocompanion.md
+index 1aca1db..1dcbadd 100644
+--- a/_bmad-output/arch-velocompanion/arch-velocompanion.md
++++ b/_bmad-output/arch-velocompanion/arch-velocompanion.md
+@@ -32,7 +32,7 @@ companions:
+ 
+ Документ уровня инициативы: он задаёт то, что два независимо собранных эпика могли бы сделать несовместимо, и молчит о том, что решает эпик. Читают: Sofia при нарезке историй E01..E06, разработчик E01 (он же кладёт wrapper и модули), затем E02..E06. Входы — [PRD инициативы](../prd-velocompanion/prd-velocompanion.md) (12 решений A-1..A-12, 11 решений OQ-1..OQ-11, 17 инвариантов, 29 требований), [концепция продукта](../../docs/product-concept.md), [правила репозитория](../../AGENTS.md).
+ 
+-Документ отвечает на десять обязательных вопросов инициативы: модули и сборка, кадры, шифрование, GPS, медиасессии, энергия, minSdk, тетеринг, зона уведомлений, сквозные вещи. Каждое неочевидное решение оформлено как `AD-n` с правилом и запретом, полное обоснование — в ADR рядом (`adr/ADR-0nn-*.md`). Решения владельца продукта от 2026-12-09 и правки PRD/AGENTS.md учтены: расхождения сведены в [Contradictions and resolutions](#contradictions-and-resolutions), допущения — в [Assumptions](#assumptions). Три вопроса остаются открытыми и снимаются фактами, а не текстом: поведение BLE-PAN на старых прошивках (F-2), точная матрица инструментов на первой сборке (F-3) и поведение медиа-уведомлений сторонних плееров (F-4). Поэтому статус документа — `draft`, а контракт возврата — `partial`.
++Документ отвечает на десять обязательных вопросов инициативы: модули и сборка, кадры, шифрование, GPS, медиасессии, энергия, minSdk, тетеринг, зона уведомлений, сквозные вещи. Каждое неочевидное решение оформлено как `AD-n` с правилом и запретом, полное обоснование — в ADR рядом (`adr/ADR-0nn-*.md`). Решения владельца продукта и правки PRD/AGENTS.md учтены: расхождения сведены в [Contradictions and resolutions](#contradictions-and-resolutions), допущения — в [Assumptions](#assumptions). Матрица инструментов подтверждена первой собранной историей E01 (F-3 закрыт, ADR-002 приведён к фактам 2026-12-10). Два вопроса остаются открытыми и снимаются стендом, а не текстом: поведение BLE-PAN на старых прошивках (F-2) и поведение медиа-уведомлений сторонних плееров (F-4). Поэтому статус документа — `draft`, а контракт возврата — `partial`.
+ 
+ ## Table of Contents
+ 
+@@ -170,11 +170,11 @@ flowchart TB
+ ### AD-2 — Pinned toolchain, wrapper from the first story
+ 
+ - **Binds:** `E01`.
+-- **Prevents:** «у меня собирается, у тебя нет», второй источник версий Kotlin, сборка голым `gradle`, расхождение `minSdk` между приложениями.
+-- **Rule:** wrapper Gradle 9.8.1, AGP 9.4.1, Kotlin 2.5.0, плагин Compose 2.5.0, Compose BOM 2026.12.00, JDK 17 (toolchain), SDK Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) и 29 (`:primary`). Версии живут только в `gradle/libs.versions.toml`; в `build.gradle.kts` нет ни одной литеральной версии. Сборка идёт только через `gradlew`/`gradlew.bat`.
+-- **Why:** Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17 и поддерживает максимум API 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)). Тройка 9.8.1 / 9.4.1 / 2.5.0 — единственная, что попадает в «полностью поддерживаемый» прямоугольник всех трёх.
++- **Prevents:** «у меня собирается, у тебя нет», второй источник версий Kotlin, сборка голым `gradle`, расхождение `minSdk` между приложениями, зависимость, которая молча требует `compileSdk` 37.
++- **Rule:** wrapper Gradle 9.8.1 (`distributionSha256Sum=dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`; хеш `gradle-wrapper.jar` сверен отдельно), AGP 9.4.1 с флагами `android.builtInKotlin=false` и `android.newDsl=false`, Kotlin 2.5.0, плагин Compose 2.5.0, Compose BOM **2026.06.01** (Compose 1.11.4, material3 1.4.0, `minCompileSdk=35`), `core-ktx` **1.18.0**, `activity-compose` **1.13.0**, lifecycle **2.11.1**, datastore **1.3.0**, coroutines **1.11.0**, MapLibre **13.8.0** (версия закрепляется в E03 — в каталоге её пока нет, и подключается она только к `:companion`), JDK 17 (toolchain), Build-Tools **36.0.0**, `compileSdk`/`targetSdk` **36**, `minSdk` 26 (`:companion`) и 29 (`:primary`). Версии живут только в `gradle/libs.versions.toml` — на 2026-12-10 там всё, что реально подключено; MapLibre появится там в E03 вместе с первой картой, до этого его в каталоге нет; в `build.gradle.kts` нет ни одной литеральной версии. Сборка идёт только через `gradlew`/`gradlew.bat`. **Правило `compileSdk`: 36 держится до отдельного решения; зависимость с `minCompileSdk=37` в AAR-метаданных не берётся.** Оба флага AGP deprecated и уходят в AGP 10 вместе с legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`) — переход на встроенный Kotlin с переездом `:protocol` на KGP от AGP делается отдельным ADR, а не правкой каталога.
++- **Why:** Kotlin 2.5.0 полностью поддерживает Gradle 8.14–9.8.1 и AGP 8.8.2–9.4.1 ([таблица совместимости KGP](https://kotlinlang.org/docs/gradle-configure-project.html)); AGP 9.5 требует Gradle ≥ 9.6.0, JDK 17 и поддерживает максимум API 37 ([release notes](https://developer.android.com/build/releases/gradle-plugin)). Тройка 9.8.1 / 9.4.1 / 2.5.0 — единственная, что попадает в «полностью поддерживаемый» прямоугольник всех трёх. BOM 2026.12.00 и `core-ktx` 1.19.x требуют `compileSdk` 37, поэтому стек подрезан под 36, а не наоборот: владелец продукта 2026-12-10 выбрал реальность вместо гонки за версией. Пара флагов AGP сохраняет KGP 2.5.0 единственным компилятором: встроенный путь принёс бы KGP 2.2.10 и два компилятора в одной сборке.
+ 
+-Полное обоснование: [ADR-002](adr/ADR-002-toolchain-and-wrapper.md).
++Полное обоснование, флаги, план выхода на AGP 10 и проверяемая сумма wrapper'а: [ADR-002](adr/ADR-002-toolchain-and-wrapper.md).
+ 
+ ### AD-3 — `:protocol` purity contract
+ 
+@@ -485,18 +485,24 @@ flowchart TB
+ | AGP | 9.4.1 | Верхняя граница полной поддержки KGP 2.5.0; 9.5.3 требует Gradle ≥ 9.6.0 и уже вне этой границы |
+ | Kotlin (KGP) | 2.5.0 | Текущий стабильный; единственная версия, для которой таблица совместимости покрывает выбранные Gradle и AGP |
+ | Compose compiler plugin | 2.5.0 | Версионируется вместе с Kotlin (с Kotlin 2.0) |
+-| Compose BOM | 2026.12.00 | Текущий стабильный BOM |
++| Compose BOM | **2026.06.01** | Compose 1.11.4, material3 1.4.0, `minCompileSdk=35`; BOM 2026.12.00 требует `compileSdk` 37 — не берём |
++| Compose UI / Material3 | 1.11.4 / 1.4.0 | Приходят из BOM 2026.06.01, в каталоге не дублируются |
++| `androidx.core:core-ktx` | **1.18.0** | 1.19.x требует `minCompileSdk=37` |
++| `activity-compose` | **1.13.0** | Вне BOM, `minCompileSdk` ≤ 36 |
++| `lifecycle` | **2.11.1** | Вне BOM, `minCompileSdk` ≤ 36 |
++| `datastore-preferences` | **1.3.0** | Вне BOM, `minCompileSdk` ≤ 36 |
+ | JDK (toolchain) | 17 | Минимум AGP 9.x; Temurin 17.0.19 уже лежит в `~/.gradle/jdks`; `JAVA_HOME` = JBR 21.0.10 — демон на 21, компиляция toolchain'ом 17 |
+-| SDK Build-Tools | 36.0.0 | Минимум AGP 9.5; на машине установлен вместе с platform android-36, доступен без скачивания |
+-| compileSdk / targetSdk | 36 | AGP 9.5 поддерживает до API 37; 36 — сознательный пол, 37 вводится отдельным решением после smoke E01 |
++| SDK Build-Tools | 36.0.0 | Минимум AGP 9.5; установлен вместе с platform android-36, подтверждён первой сборкой |
++| compileSdk / targetSdk | **36 / 36** | Зафиксировано. 37 — только отдельным ADR; зависимость с `minCompileSdk=37` не берётся |
+ | minSdk | 26 `:companion`, 29 `:primary` | AGENTS.md, OQ-6, INV-11 |
+ | JVM target | 17 | Совпадает с toolchain, без desugaring-сюрпризов |
+-| kotlinx-coroutines | по каталогу, фиксирует E01 | Нужны обоим приложениям; конкретную версию фиксирует первая история через `--write-verification-metadata` |
+-| AndroidX (core, lifecycle, activity-compose, datastore) | по каталогу, фиксирует E01 | Не входят в Compose BOM; версии выбираются при первом разрешении зависимостей |
+-| MapLibre Native Android | 13.8.0 | Решение владельца 2026-12-09: векторная карта на `org.maplibre.gl:android-sdk`; 13.8.0 — последний стабильный в ряду 13.x (Maven Central, 25.11.2026), AAR ≈ 17,9 МБ со всеми ABI |
++| kotlinx-coroutines | **1.11.0** | Нужны обоим приложениям, версия зафиксирована каталогом |
++| MapLibre Native Android | 13.8.0, **закрепляется в E03** | Решение владельца 2026-12-09: векторная карта на `org.maplibre.gl:android-sdk`; 13.8.0 — последний стабильный в ряду 13.x. Записи в `libs.versions.toml` пока нет: она появляется в E03 вместе с первой картой, только в `:companion` |
+ | Dev-стиль карты | `https://demotiles.maplibre.org/style.json` | Публичный демо-стиль без ключа (проверен 2026-12-09): векторный, но только страны и границы — для разработки и smoke-тестов, не для улиц |
+ 
+-Kotlin применяется как `org.jetbrains.kotlin.android` (KGP), а не через встроенную поддержку Kotlin в AGP 9: один источник версии Kotlin для всех трёх модулей, включая `:protocol` на `org.jetbrains.kotlin.jvm`.
++Kotlin применяется как `org.jetbrains.kotlin.android` (KGP), а не через встроенную поддержку Kotlin в AGP 9: один источник версии Kotlin для всех трёх модулей, включая `:protocol` на `org.jetbrains.kotlin.jvm`. Чтобы AGP 9.4.1 принял внешний KGP, в `gradle.properties` обязательны оба флага — `android.builtInKotlin=false` и `android.newDsl=false`; по отдельности каждый даёт отказ AGP. `newDsl=false` держит сборку на legacy variant API (`applicationVariants`, `testVariants`, `unitTestVariants`), который объявлен obsolete и удаляется в AGP 10: уходят **три вещи вместе** — оба флага и этот API. Поэтому переход на встроенный Kotlin (с переездом `:protocol` на версию KGP от AGP) — отдельный ADR, а не правка каталога.
++
++Проверено первой историей 2026-12-10: Compose-стек и AndroidX подрезаны под `compileSdk` 36 (BOM 2026.06.01, `core-ktx` 1.18.0), сборка зелёная, `distributionSha256Sum` и хеш `gradle-wrapper.jar` сверены с опубликованными. `gradle/verification-metadata.xml` не генерировался: он приезжает в s02 вместе с первой внешней зависимостью (долг `VM-1`, см. операционный конверт).
+ 
+ ## Structural seed and operations
+ 
+@@ -518,10 +524,11 @@ cycling-companion/
+ ├── gradlew, gradlew.bat
+ ├── build-logic/
+ │   ├── settings.gradle.kts
+-│   └── src/main/kotlin/
+-│       ├── velocompanion.android.app.gradle.kts
+-│       ├── velocompanion.android.compose.gradle.kts
+-│       └── velocompanion.kotlin.jvm.gradle.kts
++│   ├── build.gradle.kts                  ← блок gradlePlugin { } регистрирует три плагина
++│   └── src/main/kotlin/com/velocompanion/buildlogic/
++│       ├── AndroidAppPlugin.kt           ← id "velocompanion.android.app"
++│       ├── AndroidComposePlugin.kt       ← id "velocompanion.android.compose"
++│       └── KotlinJvmPlugin.kt            ← id "velocompanion.kotlin.jvm"
+ ├── protocol/
+ │   ├── SCHEMA-v1.md                   ← канонический реестр кадров
+ │   ├── build.gradle.kts
+@@ -590,16 +597,18 @@ include(":protocol", ":primary", ":companion")
+ [versions]
+ agp = "9.4.1"
+ kotlin = "2.5.0"
+-composeBom = "2026.12.00"
++composeBom = "2026.06.01"
+ maplibre = "13.8.0"
+-coroutines = "<фиксирует E01>"
+-androidxCore = "<фиксирует E01>"
+-lifecycle = "<фиксирует E01>"
+-datastore = "<фиксирует E01>"
++coroutines = "1.11.0"
++androidxCore = "1.18.0"
++activityCompose = "1.13.0"
++lifecycle = "2.11.1"
++datastore = "1.3.0"
+ 
+ [libraries]
+ compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
+ androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "androidxCore" }
++androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
+ lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
+ datastore-preferences = { module = "androidx.datastore:datastore-preferences", version.ref = "datastore" }
+ maplibre-android = { module = "org.maplibre.gl:android-sdk", version.ref = "maplibre" }
+@@ -613,7 +622,14 @@ kotlin-jvm = { id = "org.jetbrains.kotlin.jvm", version.ref = "kotlin" }
+ kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
+ ```
+ 
+-Три convention-плагина в `build-logic` (`velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`) держат общее: `compileSdk`, `minSdk` из параметра, toolchain 17, `compileOptions`, `buildFeatures`, `testOptions.unitTests.isReturnDefaultValues`, линт-конфиг. `minSdk` передаётся параметром (`minSdk = 26` / `29`), а не задаётся в двух местах.
++`gradle.properties` — два обязательных флага AGP 9.4.1 (оба deprecated, уходят в AGP 10):
++
++```properties
++android.builtInKotlin=false
++android.newDsl=false
++```
++
++Три convention-плагина в `build-logic` (`velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`) реализованы обычными классами `Plugin<Project>` и зарегистрированы блоком `gradlePlugin {}`, а не precompiled script plugins: `minSdk` и `namespace` приходят параметром расширения, а сеттеры пишут в AGP DSL до его заморозки. Плагины держат общее: `compileSdk` 36, `minSdk` из параметра, toolchain 17, `compileOptions`, `buildFeatures`, `testOptions.unitTests.isReturnDefaultValues`, линт-конфиг. `minSdk` передаётся параметром (`minSdk = 26` / `29`), а не задаётся в двух местах.
+ 
+ ### Состояния и потоки
+ 
+@@ -699,11 +715,13 @@ wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=7|event=first
+ 
+ Серверов, аккаунтов, облака и фоновых заданий нет: система целиком на двух телефонах (INV-6). Единственная metered-зависимость — провайдер стиля карты: не больше 2 параллельных запросов, кэш 200 МБ, никакой предзагрузки регионов в MVP, ключ и лимит — на пользователе/разработчике; при исчерпании лимита карта деградирует в «нет карты», а не ретраит бесконечно. Точный потолок запросов на поездку определяется договором с провайдером — F-1 (сужен: рендерер решён, провайдер нет). Вторая цена поставки — вес: MapLibre добавляет ≈5–6 МБ на ABI, поэтому ABI-split обязателен, а прирост проверяется `apkanalyzer` в E03.
+ 
++**Защита цепочки поставки и долг `VM-1`.** `gradle/verification-metadata.xml` в bootstrap-истории не генерировался. Порядок «сделать до первой истории с новой внешней зависимостью» оказался невыполнимым: следующая же история (s02, golden-векторы) сама добавляет JUnit и `kotlin-test`, которых в каталоге нет. Поэтому metadata приезжает **в s02, в одной истории с первой внешней зависимостью**: добавить зависимости → `gradlew.bat --write-verification-metadata sha256 assembleDebug test` (прогон `help` тестовые конфигурации не разрешает) → закоммитить файл → прогнать G1 с ним. До закрытия `VM-1` каталог правит только та история, которая реально подключает зависимость (сейчас — s02), новых зависимостей вне каталога нет, а защита цепочки держится на каталоге, ревью и сверенных хешах обёртки (дистрибутив и `gradle-wrapper.jar`). Это долг, а не «сделано»; он виден в таблице отложенных решений.
++
+ Гейты (без них история не считается сделанной):
+ 
+ | Гейт | Когда | Чем проверяется |
+ |---|---|---|
+-| G1 — сборка | E01 | `gradlew.bat assembleDebug`, `gradlew.bat test`, `gradlew.bat lint` зелёные; сборка только через wrapper |
++| G1 — сборка | E01 | `gradlew.bat assembleDebug`, `gradlew.bat test`, `gradlew.bat lint` зелёные; сборка только через wrapper; `gradlew.bat --version` = 9.8.1; с s02 — и с закоммиченным `gradle/verification-metadata.xml` |
+ | G2 — контракт | E01 | `:protocol:test`: 22 обязательных golden-вектора (таблица ниже) + round-trip `encode(decode(x)) == x` на каждый тип |
+ | G3 — шифрование | E01 | На двух устройствах: до bond запись в характеристику кадров отклоняется ОС; после bond — принимается; PIN-неверный `pair_request` отклоняется; `pair_proof` с чужим тегом и с `sessionId` не больше сохранённого отвергается (`ack` 5 и 6, проверяется unit-тестом `PairingCoordinator` и на стенде); три отказа закрывают окно |
+ | G4 — свежесть | E02 | Принудительный разрыв: значения помечаются stale ровно через 3 с (INV-8), экран не блокируется (INV-9) |
+@@ -761,8 +779,10 @@ wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=7|event=first
+ |---|---|---|
+ | Провайдер стиля карты и его лицензия (рендерер решён: MapLibre Native) | владелец продукта + E03 | до первой истории E03 (F-1 сужен) |
+ | Растровый резерв карты, если вектор не держит 15 fps на старом GPU | E03 | замер fps и ватт в первой истории E03 (AS-6, ADR-013) |
+-| Точные версии AndroidX и coroutines | E01 | первая сборка, с `--write-verification-metadata` |
+-| `compileSdk` 37 | E01 | smoke-тест после первой зелёной сборки |
++| Версии AndroidX и coroutines до первой истории | **закрыто** 2026-12-10: `core-ktx` 1.18.0, `activity-compose` 1.13.0, lifecycle 2.11.1, datastore 1.3.0, coroutines 1.11.0, BOM 2026.06.01 | — |
++| `compileSdk`/`targetSdk` 37 и обновление Compose-стека до BOM 2026.12.00 | архитектор + владелец продукта | отдельным ADR; сейчас 37 запрещён правилом `minCompileSdk ≤ 36`, триггер — нужный API 37 или библиотека, требующая 37 |
++| Переход с внешнего KGP на встроенный Kotlin AGP | архитектор | AGP 10: уходят оба флага и legacy variant API, `:protocol` переезжает на версию KGP от AGP; отдельный ADR с оценкой миграции `build-logic`, не правка каталога (ADR-002) |
++| `VM-1` — `gradle/verification-metadata.xml` | E01 / история s02 (golden-векторы) | приезжает вместе с первой внешней зависимостью (JUnit, `kotlin-test`), не позже закрытия s02; до этого каталог правит только s02 (ADR-002) |
+ | Бинарный формат иконки богаче 16×16 1bpp | E04 | запрос от UX или жалоба на неразличимость |
+ | SPAKE2 как полноценный PAKE вместо PIN-обвязки ECDH | архитектор | security review или публичная бета; сейчас избыточен (AD-6) |
+ | Догон пропущенных позиций (backfill) после разрыва | E03 | если пилот сообщит о дырах в линии трека |
+@@ -805,15 +825,15 @@ wall=2026-12-10T09:14:02.418Z|mono=813442|device=companion|session=7|event=first
+ 
+ ## Open questions
+ 
+-Состояние на 2026-12-09 после решений владельца и правок PRD/AGENTS.md.
++Состояние на 2026-12-10, после первой собранной истории E01.
+ 
+ | ID | Вопрос | Состояние | Где проверяется |
+ |---|---|---|---|
+ | F-1 | Провайдер стиля карты, лицензия, ключ, лимиты | **сужен**: рендерер решён — MapLibre Native 13.8.0 + векторные тайлы, шов `MapStyleSource` со style URL; dev-стиль без ключа найден; не назван только продукт-провайдер | E03; шов готов, замена провайдера не трогает остальное ([ADR-013](adr/ADR-013-map-tiles-over-own-http.md)) |
+ | F-2 | Поднимается ли PANU на `companion` (API 26–29, вендорные ROM) без непубличных API | **открыт**: кодом не закрывается | стенд в E06, до начала E03 |
+-| F-3 | Матрица инструментов: минимум Gradle для AGP 9.4.1, `compileSdk` 36/37, Compose BOM | **открыт, риск снижен**: JDK 17 (Temurin 17.0.19), android-36 и build-tools 36.0.0 на машине есть; дистрибутив 9.8.1 отсутствует в кэше и будет скачан первой сборкой ([ADR-002](adr/ADR-002-toolchain-and-wrapper.md)) | первая зелёная сборка E01 (G1) |
++| F-3 | Матрица инструментов: Gradle/AGP/Kotlin, `compileSdk` 36/37, Compose BOM и AndroidX под `compileSdk` 36 | **закрыт 2026-12-10** первой собранной историей: 9.8.1 / 9.4.1 / 2.5.0 с флагами AGP, BOM 2026.06.01 и `core-ktx` 1.18.0 под `compileSdk` 36, сумма wrapper'а сверена ([ADR-002](adr/ADR-002-toolchain-and-wrapper.md)) | повторяется как G1 на каждой истории |
+ | F-4 | `EXTRA_MEDIA_SESSION` и видимость медиа-уведомлений у сторонних плееров на Android 13+ | **открыт** | три плеера в E05 (G7) |
+ 
+-F-1 сужен (решён рендерер, не назван провайдер), F-2, F-3 и F-4 остаются открытыми и снимаются фактами со стенда и из первой сборки, а не решением в этом документе. Поэтому статус документа — `draft`, а контракт возврата — `partial`.
++F-3 снят фактом сборки; F-1 сужен (решён рендерер, не назван провайдер); F-2 и F-4 остаются открытыми и снимаются только стендом. Пока открыт хотя бы один из них, статус документа — `draft`, а контракт возврата — `partial`.
+ 
+ 
+diff --git a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md
+new file mode 100644
+index 0000000..0f83dca
+--- /dev/null
++++ b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md
+@@ -0,0 +1,174 @@
++---
++title: 'Build shell: pinned wrapper, version catalog and three modules'
++type: feature
++ticket: 1
++created: '2026-12-10'
++status: built
++baseline_revision: '2e8e6b010b026f32e636847b04f0564803c4b4d6'
++route: full
++route_source: auto
++risk: high
++review: quick
++review_source: pinned
++lenses_ran: []
++review_loop_iteration: 1
++context:
++  - AGENTS.md
++  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
++  - _bmad-output/arch-velocompanion/arch-velocompanion.md
++  - _bmad-output/arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md
++  - _bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
++  - _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
++---
++
++<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">
++
++## Intent
++
++**Traces:** E01-REQ-01, E01-REQ-02, E01-REQ-03, E01-REQ-04, E01-REQ-05, E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09, E01-REQ-10, E01-REQ-11, E01-REQ-12, E01-REQ-13, E01-REQ-14, E01-REQ-15; E01-INV-1, E01-INV-2, INV-2
++
++**Problem:** The repository has no build at all: no wrapper, no settings, no modules, and neither `java` nor `gradle` on PATH. Every later gate (G2, G3, OKR runs) needs a green host build, and F-3 (the 9.8.1 / 9.4.1 / 2.5.0 triple) is unproven until one exists.
++
++**Approach:** Lay the ADR-001/ADR-002 shell: wrapper pinned to Gradle 9.8.1 with a verified `distributionSha256Sum`, Kotlin-DSL settings, one version catalog, three modules (`:primary`, `:companion` as apps, `:protocol` as pure JVM) fed by `build-logic` convention plugins, and empty Compose activities so `assembleDebug` yields two runnable APKs.
++
++## Boundaries & Constraints
++
++**Always:** E01-INV-1 — every build command goes through `gradlew.bat`; no bare `gradle`. E01-INV-2 — `:protocol` has no Android, I/O, clock, logger, serialization or coroutine dependency, and the build fails if such an import appears in `protocol/src/main`. AD-1 — exactly three included modules; `:primary` and `:companion` see `:protocol` only through `implementation` and never each other. AD-2 — Gradle 9.8.1, AGP 9.4.1, Kotlin/Compose plugin 2.5.0, Compose BOM 2026.12.00, toolchain and JVM target 17, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) / 29 (`:primary`); dependency versions live only in `gradle/libs.versions.toml`; `minSdk` arrives as a convention-plugin parameter.
++
++**Never:** no fourth Gradle module; no `:primary` ↔ `:companion` dependency; no `api` for `:protocol`; no ride, BLE, pairing, transport, journal or frame code (stories s02..s09); no commit, branch or push; no version substituted silently — if the pinned triple does not resolve, record the fact and stop at `partial`; no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or any runtime permission in these manifests.
++
++## I/O & Edge-Case Matrix
++
++| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
++|----|----------|--------------|---------------------------|----------------|
++| E01-REQ-01 | HAPPY_PATH | `gradlew.bat --version` on a cold cache | Gradle reports 9.8.1 and the download matches `distributionSha256Sum` | Checksum mismatch fails the download, build stops |
++| E01-REQ-02 | HAPPY_PATH | `gradlew.bat projects` | Exactly `:primary`, `:companion`, `:protocol` (plus root and `build-logic`) | Extra project means the story fails |
++| E01-REQ-03 | ERROR_CASE | Grep every `*.gradle.kts` for a version literal | Only `build-logic` holds SDK/toolchain constants; every dependency version is a catalog reference | A literal outside the catalog fails review |
++| E01-REQ-06/07/08 | HAPPY_PATH | `:companion:properties`, `:primary:properties` | `minSdk` 26 / 29, `compileSdk` and `targetSdk` 36 | Wrong floor blocks G1 |
++| E01-REQ-09 | HAPPY_PATH | `:protocol:build` and both app compiles | Toolchain and JVM target 17 everywhere | A 21-target class fails the daemon load |
++| E01-REQ-11 | ERROR_CASE | `local.properties` present, then `git status --porcelain` | Untracked, never listed | Tracked secrets fail the story |
++| E01-REQ-12 | HAPPY_PATH | `gradlew.bat assembleDebug`, no device | Two debug APKs under `primary/build/outputs/apk/debug` and `companion/build/outputs/apk/debug` | Build error blocks G1 |
++| E01-REQ-13/14/15 | ERROR_CASE | `:primary:dependencies`, `:companion:dependencies` | No cross-project app dependency; `:protocol` under `implementation` | `api` or an app-to-app edge fails review |
++| F-3 | ERROR_CASE | `gradlew.bat test` + `lint` on this machine | Both green through the wrapper | A red triple is recorded as a deviation, status `partial` |
++
++</frozen-after-approval>
++
++## Code Map
++
++- `_bmad-output/arch-velocompanion/arch-velocompanion.md` §"Скелет репозитория" — the normative file tree and the exact `settings.gradle.kts` / `libs.versions.toml` shapes to copy.
++- `_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md` §"Состояние машины" — JDK 17 in `~/.gradle/jdks`, SDK android-36 + build-tools 36.0.0 present, no 9.8.1 distribution cached.
++- `_bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md` §Verification — the purity scan lives in `check`, not in review.
++- `.gitignore` — already ignores `build/`, `.idea/`, `*.log`; add the Android/Gradle set without duplicating `build/`.
++- Nothing else in the repo is buildable yet: no `settings.gradle.kts`, no `gradle/`, no source tree. Do not touch `_bmad/`, `_bmad-output/` or `.agents/` except this plan.
++
++## Tasks & Acceptance
++
++**Execution:**
++- [ ] `gradle/wrapper/gradle-wrapper.properties`, `gradle-wrapper.jar`, `gradlew`, `gradlew.bat` — generate with the pinned 9.8.1 distribution, add the published `distributionSha256Sum` — E01-REQ-01.
++- [ ] `gradle/libs.versions.toml` — the single version source: `agp`, `kotlin`, `composeBom`, `coroutines`, `androidxCore`, `activityCompose`, `lifecycle`, `datastore`, plus plugin and library aliases — E01-REQ-03.
++- [ ] `settings.gradle.kts` — `pluginManagement { includeBuild("build-logic") }`, `dependencyResolutionManagement` with `FAIL_ON_PROJECT_REPOS`, `include(":protocol", ":primary", ":companion")` — E01-REQ-02.
++- [ ] `build.gradle.kts` — root declares the catalog plugins `apply false` and nothing else — no literal versions.
++- [ ] `gradle.properties` — JVM args, parallel/caching, `android.useAndroidX=true`, `kotlin.code.style=official` — build hygiene.
++- [ ] `build-logic/settings.gradle.kts`, `build-logic/build.gradle.kts` — included build with `kotlin-dsl`, AGP and KGP from the same catalog.
++- [ ] `build-logic/src/main/kotlin/.../VeloAndroidAppPlugin.kt`, `VeloKotlinJvmPlugin.kt`, `VeloComposePlugin.kt`, `VeloAppExtension.kt` — `compileSdk` 36, `targetSdk` 36, Build-Tools 36.0.0, toolchain 17, `testOptions.unitTests.isReturnDefaultValues`, `minSdk`/`namespace` from the extension, purity scan task in `check` for `:protocol` — E01-REQ-05, E01-REQ-09, E01-REQ-10, E01-INV-2.
++- [ ] `primary/build.gradle.kts`, `companion/build.gradle.kts`, `protocol/build.gradle.kts` — convention plugins, `minSdk`+`namespace` parameters, `implementation(project(":protocol"))` for both apps, Compose dependencies for the apps — E01-REQ-04..08, E01-REQ-13..15.
++- [ ] `primary/src/main/AndroidManifest.xml`, `companion/src/main/AndroidManifest.xml` and one Compose activity each under `src/main/kotlin/com/velocompanion/{primary,companion}/` — E01-REQ-12.
++- [ ] `local.properties` — `sdk.dir` for this machine, untracked — E01-REQ-11.
++- [ ] `.gitignore` — add `local.properties`, `.gradle/`, `*.jks`, `debug.keystore`, `.cxx/`, `.kotlin/`, `captures/`, `*.apk` — E01-REQ-11.
++
++**Acceptance Criteria:**
++- E01-REQ-01: WHEN `gradlew.bat --version` runs, the system shall report Gradle 9.8.1 and the wrapper shall carry a non-empty `distributionSha256Sum`.
++- E01-REQ-02: WHEN `gradlew.bat projects` runs, the system shall list exactly `:primary`, `:companion` and `:protocol` as project modules.
++- E01-REQ-04: WHEN either application module is configured, the build shall apply `com.android.application` to it.
++- E01-REQ-05: WHEN `:protocol` is configured, the build shall apply `org.jetbrains.kotlin.jvm` to it.
++- E01-REQ-09: WHEN any module compiles, the build shall use a JDK 17 toolchain and JVM target 17.
++- E01-REQ-11: WHILE `local.properties`, `debug.keystore` or a `*.jks` exists, `git status --porcelain` shall not list it.
++- E01-REQ-12: WHEN `gradlew.bat assembleDebug` runs with no device attached, the build shall produce two debug APKs.
++- E01-REQ-15: WHEN either application resolves `:protocol`, the build shall expose it on the `implementation` configuration only.
++- F-3: WHEN `gradlew.bat check` runs, it shall be green and shall execute `:protocol:checkProtocolPurity`; `test` and `lint` shall be green on their own, and a red result is recorded as a deviation instead of a silent downgrade.
++
++## Design Notes
++
++Convention plugins are plain `Plugin<Project>` classes registered through `gradlePlugin {}` in `build-logic`, not precompiled script plugins, because `minSdk`/`namespace`/`applicationId` must arrive as a parameter. The parameter is an extension whose setter writes straight through to AGP, so the value lands before AGP freezes its DSL:
++
++```kotlin
++velocompanion {
++    namespace = "com.velocompanion.primary"
++    applicationId = "com.velocompanion.primary"
++    minSdk = 29
++}
++```
++
++`:protocol` purity is enforced by a `checkProtocolPurity` task registered by the JVM convention plugin, wired into `check`: it strips comments (nested block comments included) and string/char literals, then matches `protocol/src/main` against the ADR-003 table as regular expressions — `android.`, `androidx.`, `java.io.`, `java.net.`, `java.nio.file.`, `java.nio.channels.`, `java.time.`, `java.text.`, `java.util.logging.`, `org.slf4j.`, `timber.log.`, `kotlinx.coroutines.`, `kotlinx.serialization.`, `kotlin.reflect.`, gson/moshi, `System.currentTimeMillis(`, `System.nanoTime(`, `SystemClock.`, `Instant.now(`, `Thread.sleep(`, `kotlin.random.`, `java.util.Random`, `Random(`, `SecureRandom.getInstance(`, `SecureRandom()`, `android.util.Log`, and `suspend\s+fun`. Fully-qualified uses are caught without an import, and a mention inside a comment or a string neither fails the build nor hides a real violation beside it. On an empty module it passes trivially, which is the point — the guard exists before the code does.
++
++`:primary` and `:companion` stay empty shells: one `ComponentActivity` with a `setContent { Text(stringResource(...)) }` placeholder, no DI graph, no permissions, no services.
++
++## Verification
++
++**Commands:**
++- `.\gradlew.bat --version` — expected: `Gradle 9.8.1` and the download log matching `distributionSha256Sum`.
++- `.\gradlew.bat projects` — expected: exactly `:primary`, `:companion`, `:protocol`.
++- `.\gradlew.bat check` — expected: `BUILD SUCCESSFUL` and `:protocol:checkProtocolPurity` listed among the executed tasks (the gate command: superset of `test` + `lint`, the only entry point that runs the purity guard and `checkDebugAarMetadata`).
++- `.\gradlew.bat assembleDebug` — expected: `BUILD SUCCESSFUL`, two debug APKs on disk.
++- `.\gradlew.bat test` — expected: `BUILD SUCCESSFUL`.
++- `.\gradlew.bat lint` — expected: `BUILD SUCCESSFUL` or only warnings listed and justified in the report.
++- `.\gradlew.bat --stop` then `.\gradlew.bat assembleDebug` — expected: still green from a cold daemon (extra check for high risk).
++- `.\gradlew.bat -q javaToolchains` — expected: the Temurin 17 toolchain, provisioned by the foojay resolver rather than only found in a warm `~/.gradle/jdks`.
++- `%LOCALAPPDATA%\Android\Sdk\build-tools\36.0.0\aapt2.exe dump badging <apk>` — expected: `compileSdkVersion='36'`, `minSdkVersion:'29'`/`'26'`, `targetSdkVersion:'36'`, `versionCode='1'`, `versionName='0.1.0'`, `name='com.velocompanion.primary'`/`'com.velocompanion.companion'`.
++- `git status --porcelain` with `local.properties` present — expected: no `local.properties`, no `*.jks`, no `build/`.
++
++**Observed 2026-12-10 (host build, no device):**
++- `.\gradlew.bat --version` → `Gradle 9.8.1`, distribution downloaded on the first run from `services.gradle.org`; measured `sha256 = dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`, identical to the published `.sha256` and to `distributionSha256Sum`.
++- `.\gradlew.bat projects` → root `velocompanion` with exactly `:companion`, `:primary`, `:protocol`; `build-logic` is an included build, not a fourth module.
++- `.\gradlew.bat check` → `BUILD SUCCESSFUL`, and the task graph contains `> Task :protocol:checkProtocolPurity`.
++- `.\gradlew.bat assembleDebug` → `BUILD SUCCESSFUL`; `primary-debug.apk` (29 179 724 B, `sha256=d117ed97e1e174bbbab16003a1c6afa13b7c72ee3a3a13a6d47095d6c2d50e3b`) and `companion-debug.apk` (11 468 868 B, `sha256=0a4d8b1d852faace021a9babf7e47290e98099a41b0ae5658720f131962abaab`) under each module's `build/outputs/apk/debug/`.
++- `.\gradlew.bat test` → `BUILD SUCCESSFUL`; every test task is `NO-SOURCE` (`:protocol:test`, `:primary:testDebugUnitTest`, `:companion:testDebugUnitTest`) — the shell has no code yet; the first real tests arrive in s02, and JUnit + `kotlin-test` are already on `:protocol`'s test classpath for it.
++- `.\gradlew.bat lint` → `BUILD SUCCESSFUL`, SARIF `results: 0` for both apps.
++- `.\gradlew.bat --stop` then `.\gradlew.bat assembleDebug` → green from a cold daemon.
++- `.\gradlew.bat -q javaToolchains` → `Eclipse Temurin JDK 17`; on the clean home (below) it reads `Detected by: Auto-provisioned by Gradle`.
++- **Clean-environment proof of the toolchain resolver (F-1):** with `GRADLE_USER_HOME` pointed at an empty temp directory, `.\gradlew.bat :companion:assembleDebug` downloaded the 9.8.1 distribution and then fetched **JDK 17.0.21.1** from `https://api.foojay.io/disco/v3.0/...` into `<clean home>/jdks/eclipse_adoptium-17-amd64-windows.2`, ending `BUILD SUCCESSFUL in 11m 12s`. A later `.\gradlew.bat -q javaToolchains` in that same clean home lists `Eclipse Temurin JDK 17 (17.0.21.1+2) … Detected by: Auto-provisioned by Gradle`. The build no longer depends on this machine having JDK 17 pre-seeded in `~/.gradle/jdks`.
++- `aapt2 dump badging` → `package: name='com.velocompanion.primary' versionCode='1' versionName='0.1.0' … compileSdkVersion='36'`, `minSdkVersion:'29'`, `targetSdkVersion:'36'`; the companion reports the same with `minSdkVersion:'26'`.
++- Merged manifests (`build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml`) → `<uses-sdk android:minSdkVersion="29" android:targetSdkVersion="36" />` and `<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36" />`.
++- Compiled classes are `major=61` (Java 17) while the daemon runs on JBR 21.
++- `:primary:dependencies --configuration api` → `No dependencies`; no `project ':companion'` in `:primary` and no `project ':primary'` in `:companion`; `project ':protocol'` appears on `debugCompileClasspath` of both apps.
++- Purity guard proved both ways: a temporary `:protocol` source calling `System.currentTimeMillis()`, `Random()` and `SecureRandom.getInstance(…)` fails `:protocol:checkProtocolPurity` (exit 1, the three rules named with file:line); the same tokens inside `//`, `/* */` and a string literal pass (exit 0). The temporary source was deleted afterwards.
++- `git status --porcelain` lists no `local.properties`, no `*.jks`/`debug.keystore`/`keystore.properties`, no `build/`; `git check-ignore -v local.properties` → `.gitignore:49`.
++
++## Implementation Notes
++
++- 2026-12-10 — AGP 9.4.1 hard-rejects `org.jetbrains.kotlin.android` twice over: first "no longer required since AGP 9.0", then, with only `android.builtInKotlin=false`, "not compatible with AGP's 9.0 new DSL". The build therefore sets **both** `android.builtInKotlin=false` and `android.newDsl=false`, which is the only combination that keeps KGP 2.5.0 as the single Kotlin version (ADR-002). AGP 9.4.1's built-in Kotlin carries KGP 2.2.10, i.e. a second compiler in one build, so the built-in path was not taken. Both options are reported deprecated and slated for removal in AGP 10 — this is the F-3-shaped fact to hand to the architect.
++- 2026-12-10 — Compose BOM 2026.12.00 is unusable with `compileSdk` 36: it resolves Compose 1.13.1 and material3 1.5.0, whose AAR metadata requires `minCompileSdk=37` (`androidx.core` 1.19.x likewise). `compileSdk` 37 is explicitly deferred by ADR-002, so the catalog pins **Compose BOM 2026.06.01** (Compose 1.11.4 / material3 1.4.0, `minCompileSdk` 35) and **core-ktx 1.18.0** (`minCompileSdk` 36). Every other AndroidX pin was chosen from the same rule and checked in the AAR metadata: activity-compose 1.13.0 (36), lifecycle 2.11.1 (34), datastore-preferences 1.3.0.
++- 2026-12-10 — Convention plugins are ordinary `Plugin<Project>` classes registered through `gradlePlugin {}`, not the precompiled script plugins the spine sketches, because `minSdk`/`namespace` must arrive as a typed parameter: `VeloAppExtension`'s setters write straight into AGP's DSL while the module script is still being evaluated, which avoids an `afterEvaluate` race with AGP's DSL freeze. Plugin ids match the spine: `velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`.
++- 2026-12-10 — `buildTools` went into `libs.versions.toml` rather than a constant in `build-logic`, so that no dotted version literal survives outside the catalog; only SDK levels (36/36) and the toolchain (17) stay in `VeloBuild`.
++- 2026-12-10 — Lint first reported `RedundantLabel`, `DataExtractionRules`, `MissingApplicationIcon` per app. Fixed rather than justified: activity labels dropped, a stub vector icon added, and backup excluded twice (`data_extraction_rules` for API 31+, `backup_rules` for API 26–30) so INV-6 is explicit in the manifest. Both apps now lint at zero findings.
++- 2026-12-10 — The wrapper was generated by the official 9.8.1 distribution (`gradle wrapper --gradle-version 9.8.1 --distribution-type bin`) so that no cached 8.14.3/9.4.1 distribution was ever used to build the project; afterwards every command went through `gradlew.bat`. `gradlew` needs `git add --chmod=+x` at commit time, since it is created on Windows.
++- 2026-12-10 — Not done here, on purpose: `gradle/verification-metadata.xml` (ADR-002 assigns dependency-verification metadata to epic E01); the purity scan currently covers `:protocol` only, wired into `check`; `AGENTS.md` "Running and verifying" still says no wrapper exists and needs a `bmad-project-context` refresh once this lands.
++- 2026-12-10 — Review: this run had no subagents, so no independent lens ran (`lenses_ran: []`). The self-review against the acceptance criteria is in `## Review Triage Log`; the standalone Quick-lens prompt for a fresh session sits in `story-e01-s01-foundation-plan.quick.md`.
++
++### Fix round after review `changes_requested` (2026-12-10)
++
++- **F-1 (major)** — `settings.gradle.kts` now applies `org.gradle.toolchains.foojay-resolver-convention` 1.0.0 and `.java-version` pins 17, so JDK 17 is provisioned, not merely inherited from this machine's `~/.gradle/jdks`. Proved on an empty `GRADLE_USER_HOME`: Gradle pulled JDK 17.0.21.1 from `api.foojay.io` and `:companion:assembleDebug` finished green in 11m 12s. Its version is the one documented literal outside the catalog, because settings plugins resolve before the version catalog exists.
++- **F-2 (major)** — `gradlew.bat check` is now the gate command in the story's Verification, its `Done when`, and here: it is the only entry point that runs `:protocol:checkProtocolPurity` and `checkDebugAarMetadata`. Confirmed by the executed task list (`> Task :protocol:checkProtocolPurity`) rather than by assumption.
++- **F-3 (minor)** — unused catalog entries removed: `kotlinx-coroutines`, `lifecycle` and `datastore` versions plus the five library aliases nobody resolved. The catalog now holds only what the build uses; the story that first depends on coroutines pins them.
++- **F-4 (minor)** — `versionCode` 1 and `versionName` `0.1.0` come from a single source (`VeloBuild`, one value for both apps, since they ship as a pair), and `applicationId` is declared explicitly in each module beside `namespace` and validated by the convention plugin. `aapt2 dump badging` confirms `versionCode='1' versionName='0.1.0'` and `name='com.velocompanion.primary'` / `'com.velocompanion.companion'`.
++- **F-5 (minor)** — `.gitattributes` added (`gradlew text eol=lf`, `*.sh text eol=lf`, `*.bat text eol=crlf`, `*.jar binary`); the commit still needs `git update-index --add --chmod=+x gradlew`, which is the orchestrator's step.
++- **F-6 (minor)** — the purity scan was rebuilt: comments (nested block comments included) and string/char literals are stripped, the token list now covers the whole ADR-003 table (I/O, `java.time`, `java.text`, randomness, loggers, serialization, reflection, coroutines, `Thread.sleep`) and `suspend` is matched as `suspend\s+fun`. Proven both ways with temporary sources: a real violation fails (exit 1, three rules named with file:line), the same tokens inside comments and a string pass (exit 0).
++- **F-7 (minor)** — the plan and the story state plainly that every test task is `NO-SOURCE` today and that s02 brings the first real tests; JUnit 4.13.2 and `kotlin-test` 2.5.0 are wired as `:protocol` `testImplementation` so s02 has a harness instead of a build task.
++- **F-8 (minor)** — the story's pin table and `Done when` now say Compose BOM 2026.06.01, with a dated Decision in the ticket's Notes; APK sizes and hashes are rewritten from the final tree (`primary-debug.apk` 29 179 724 B / `d117ed97…c50e3b`, `companion-debug.apk` 11 468 868 B / `0a4d8b1d…2abaab`).
++- **F-10 (minor)** — the E01-REQ-06/07/08/09 check method is now the merged manifest plus `aapt2 dump badging`, with the expected strings written out, instead of `:primary:properties`, which prints none of them.
++- **F-11 (nit)** — one source per value: `VeloBuild.SDK_LEVEL` feeds both `compileSdk` and `targetSdk`; `jvmToolchain(17)` is the only JVM-target declaration (the explicit `compilerOptions.jvmTarget` is gone) and `compileOptions` derives from `JavaVersion.toVersion(VeloBuild.JDK_TOOLCHAIN)`.
++- **F-12 (nit)** — the root `plugins { … apply false }` block is kept and labelled as IDE-only: it feeds Android Studio's type-safe accessors and changes nothing for modules, whose plugins come from `build-logic`.
++- **F-13 (nit)** — INV-6 is expressed once: `android:allowBackup="false"`, with `dataExtractionRules`/`fullBackupContent` and their two XML files removed as redundant, and the lint suppression (`tools:ignore="DataExtractionRules"`) explained in the manifest comment.
++- **F-14 (nit)** — the theme difference is now explained where it is declared: `primary` is light (phone in the pocket, viewed in shade), `companion` is dark on purpose (handlebar in sunlight — less glare, less OLED draw, contrast carried by INV-10), and both hand over to `VelocompanionTheme` in E02.
++- **F-15 (nit)** — the placeholder text moved to `strings.xml` (`shell_placeholder`) and is read through `stringResource`; the adaptive-icon question is recorded below as a UX-story note instead of being half-done here.
++- **F-16 (nit)** — `build-logic` documents the embedded-Kotlin ceiling: conventions compile with Gradle's Kotlin 2.4.10, modules with KGP 2.5.0, so convention code must stay inside the embedded language level.
++- **F-18 (nit)** — `.gitignore` gained `keystore.properties`, `signing.properties`, `*.iml` and `.externalNativeBuild/`, per the AGENTS.md rule about keys and the passwords next to them.
++- Still open for other owners: `gradle/verification-metadata.xml` (ADR-002, epic E01), the adaptive launcher icon and the real theme (UX/E02), and `AGENTS.md` "Running and verifying", which still says no wrapper exists and needs a `bmad-project-context` refresh.
++
++## Plan Change Log
++
++## Review Triage Log
++
++- 2026-12-10 — review round 1 (independent reviewer, `changes_requested`): F-1 `high` → patch (toolchain resolver + `.java-version` + clean-home proof); F-2 `high` → patch (`check` in the gate, story and plan); F-3 `medium` → patch (dead catalog entries removed); F-4 `medium` → patch (`versionCode`/`versionName`/`applicationId`); F-5 `medium` → patch (`.gitattributes` + commit-time chmod note); F-6 `medium` → patch (full ADR-003 token table, `suspend\s+fun`, comment/string stripping, proved both ways); F-7 `medium` → patch (NO-SOURCE stated; JUnit + `kotlin-test` wired); F-8 `medium` → patch (story aligned with the catalog, dated Decision, APK sizes and hashes refreshed); F-10 `medium` → patch (merged manifest + `aapt2 dump badging` as the check method); F-11, F-12, F-13, F-14, F-15, F-16, F-18 `low` → patch. Not this change's problem: F-9 and F-17 (ADR-002 wording on `distributionType` and the legacy variant API) go to the architect.
++- 2026-12-10 — earlier headless pass: no independent lens available, self-review only against E01-REQ-01..15 and E01-INV-1/2, no findings. That limitation is now closed by review round 1 above.
++
+diff --git a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.quick.md b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.quick.md
+new file mode 100644
+index 0000000..2603244
+--- /dev/null
++++ b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.quick.md
+@@ -0,0 +1,1484 @@
++<!--
++  Standalone Quick review lens for story-e01-s01-foundation (ticket 1.1).
++  Generated 2026-12-10 by the headless bmad-build run, which had no subagent
++  capability and therefore could not launch an independent reviewer.
++  Run this in a fresh session: paste the prompt below (everything after the
++  horizontal rule) into an agent that shares this repository, with the diff
++  body that follows it. Review only; do not modify code.
++-->
++
++---
++
++Read `_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md` — the plan holding the acceptance criteria and intent — and the files its frontmatter `context:` lists. Read the agent instruction files (`AGENTS.md` and the `Corrections verified against the architecture spine` section below it) at the repository root and in the directories the diff touches; those are the rules. Then read the unified diff appended at the end of this file — it is the change under review.
++
++Report unmet requirements, invariants, OKR measurement checks, or legacy acceptance criteria (citing traced IDs when present), broken rules, and bugs. Each finding: the location, what goes wrong, and evidence checked against the surrounding code. Output a Markdown list of findings only — no severity, priority, or ranking.
++
++Review by inspection only. Do not modify code, run builds or tests, or invoke quality gates. Do not invoke any skill, and do not spawn subagents of your own — you are the reviewer. Return your findings as text in your final message.
++
++Known context you should weigh, not re-derive: the run had no subagent capability, so this is the first independent review; the two `android.*` Gradle flags and the Compose BOM substitution are already recorded in the plan's `## Implementation Notes` as deviations awaiting an architect decision, so report them only if the plan's own account is wrong or a further consequence is unrecorded.
++
++---
++
++## Unified diff from baseline `2e8e6b010b026f32e636847b04f0564803c4b4d6`
++
++```diffdiff --git a/.gitignore b/.gitignore
++index 2182bca..f42d32f 100644
++--- a/.gitignore
+++++ b/.gitignore
++@@ -44,3 +44,15 @@ desktop.ini
++ __pycache__/
++ *.py[cod]
++ .venv/
+++
+++# Android / Gradle (E01-REQ-11, AGENTS.md Policy)
+++local.properties
+++.gradle/
+++.kotlin/
+++.cxx/
+++captures/
+++*.jks
+++*.keystore
+++debug.keystore
+++*.apk
+++*.aab
++diff --git a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md
++new file mode 100644
++index 0000000..462d8e1
++--- /dev/null
+++++ b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation-plan.md
++@@ -0,0 +1,145 @@
+++---
+++title: 'Build shell: pinned wrapper, version catalog and three modules'
+++type: feature
+++ticket: 1
+++created: '2026-12-10'
+++status: built
+++baseline_revision: '2e8e6b010b026f32e636847b04f0564803c4b4d6'
+++route: full
+++route_source: auto
+++risk: high
+++review: quick
+++review_source: pinned
+++lenses_ran: []
+++review_loop_iteration: 0
+++context:
+++  - AGENTS.md
+++  - _bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/epic-e01-link-and-session.md
+++  - _bmad-output/arch-velocompanion/arch-velocompanion.md
+++  - _bmad-output/arch-velocompanion/adr/ADR-001-modules-and-pure-protocol.md
+++  - _bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md
+++  - _bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md
+++---
+++
+++<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">
+++
+++## Intent
+++
+++**Traces:** E01-REQ-01, E01-REQ-02, E01-REQ-03, E01-REQ-04, E01-REQ-05, E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09, E01-REQ-10, E01-REQ-11, E01-REQ-12, E01-REQ-13, E01-REQ-14, E01-REQ-15; E01-INV-1, E01-INV-2, INV-2
+++
+++**Problem:** The repository has no build at all: no wrapper, no settings, no modules, and neither `java` nor `gradle` on PATH. Every later gate (G2, G3, OKR runs) needs a green host build, and F-3 (the 9.8.1 / 9.4.1 / 2.5.0 triple) is unproven until one exists.
+++
+++**Approach:** Lay the ADR-001/ADR-002 shell: wrapper pinned to Gradle 9.8.1 with a verified `distributionSha256Sum`, Kotlin-DSL settings, one version catalog, three modules (`:primary`, `:companion` as apps, `:protocol` as pure JVM) fed by `build-logic` convention plugins, and empty Compose activities so `assembleDebug` yields two runnable APKs.
+++
+++## Boundaries & Constraints
+++
+++**Always:** E01-INV-1 — every build command goes through `gradlew.bat`; no bare `gradle`. E01-INV-2 — `:protocol` has no Android, I/O, clock, logger, serialization or coroutine dependency, and the build fails if such an import appears in `protocol/src/main`. AD-1 — exactly three included modules; `:primary` and `:companion` see `:protocol` only through `implementation` and never each other. AD-2 — Gradle 9.8.1, AGP 9.4.1, Kotlin/Compose plugin 2.5.0, Compose BOM 2026.12.00, toolchain and JVM target 17, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) / 29 (`:primary`); dependency versions live only in `gradle/libs.versions.toml`; `minSdk` arrives as a convention-plugin parameter.
+++
+++**Never:** no fourth Gradle module; no `:primary` ↔ `:companion` dependency; no `api` for `:protocol`; no ride, BLE, pairing, transport, journal or frame code (stories s02..s09); no commit, branch or push; no version substituted silently — if the pinned triple does not resolve, record the fact and stop at `partial`; no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or any runtime permission in these manifests.
+++
+++## I/O & Edge-Case Matrix
+++
+++| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
+++|----|----------|--------------|---------------------------|----------------|
+++| E01-REQ-01 | HAPPY_PATH | `gradlew.bat --version` on a cold cache | Gradle reports 9.8.1 and the download matches `distributionSha256Sum` | Checksum mismatch fails the download, build stops |
+++| E01-REQ-02 | HAPPY_PATH | `gradlew.bat projects` | Exactly `:primary`, `:companion`, `:protocol` (plus root and `build-logic`) | Extra project means the story fails |
+++| E01-REQ-03 | ERROR_CASE | Grep every `*.gradle.kts` for a version literal | Only `build-logic` holds SDK/toolchain constants; every dependency version is a catalog reference | A literal outside the catalog fails review |
+++| E01-REQ-06/07/08 | HAPPY_PATH | `:companion:properties`, `:primary:properties` | `minSdk` 26 / 29, `compileSdk` and `targetSdk` 36 | Wrong floor blocks G1 |
+++| E01-REQ-09 | HAPPY_PATH | `:protocol:build` and both app compiles | Toolchain and JVM target 17 everywhere | A 21-target class fails the daemon load |
+++| E01-REQ-11 | ERROR_CASE | `local.properties` present, then `git status --porcelain` | Untracked, never listed | Tracked secrets fail the story |
+++| E01-REQ-12 | HAPPY_PATH | `gradlew.bat assembleDebug`, no device | Two debug APKs under `primary/build/outputs/apk/debug` and `companion/build/outputs/apk/debug` | Build error blocks G1 |
+++| E01-REQ-13/14/15 | ERROR_CASE | `:primary:dependencies`, `:companion:dependencies` | No cross-project app dependency; `:protocol` under `implementation` | `api` or an app-to-app edge fails review |
+++| F-3 | ERROR_CASE | `gradlew.bat test` + `lint` on this machine | Both green through the wrapper | A red triple is recorded as a deviation, status `partial` |
+++
+++</frozen-after-approval>
+++
+++## Code Map
+++
+++- `_bmad-output/arch-velocompanion/arch-velocompanion.md` §"Скелет репозитория" — the normative file tree and the exact `settings.gradle.kts` / `libs.versions.toml` shapes to copy.
+++- `_bmad-output/arch-velocompanion/adr/ADR-002-toolchain-and-wrapper.md` §"Состояние машины" — JDK 17 in `~/.gradle/jdks`, SDK android-36 + build-tools 36.0.0 present, no 9.8.1 distribution cached.
+++- `_bmad-output/arch-velocompanion/adr/ADR-003-protocol-purity-contract.md` §Verification — the purity scan lives in `check`, not in review.
+++- `.gitignore` — already ignores `build/`, `.idea/`, `*.log`; add the Android/Gradle set without duplicating `build/`.
+++- Nothing else in the repo is buildable yet: no `settings.gradle.kts`, no `gradle/`, no source tree. Do not touch `_bmad/`, `_bmad-output/` or `.agents/` except this plan.
+++
+++## Tasks & Acceptance
+++
+++**Execution:**
+++- [ ] `gradle/wrapper/gradle-wrapper.properties`, `gradle-wrapper.jar`, `gradlew`, `gradlew.bat` — generate with the pinned 9.8.1 distribution, add the published `distributionSha256Sum` — E01-REQ-01.
+++- [ ] `gradle/libs.versions.toml` — the single version source: `agp`, `kotlin`, `composeBom`, `coroutines`, `androidxCore`, `activityCompose`, `lifecycle`, `datastore`, plus plugin and library aliases — E01-REQ-03.
+++- [ ] `settings.gradle.kts` — `pluginManagement { includeBuild("build-logic") }`, `dependencyResolutionManagement` with `FAIL_ON_PROJECT_REPOS`, `include(":protocol", ":primary", ":companion")` — E01-REQ-02.
+++- [ ] `build.gradle.kts` — root declares the catalog plugins `apply false` and nothing else — no literal versions.
+++- [ ] `gradle.properties` — JVM args, parallel/caching, `android.useAndroidX=true`, `kotlin.code.style=official` — build hygiene.
+++- [ ] `build-logic/settings.gradle.kts`, `build-logic/build.gradle.kts` — included build with `kotlin-dsl`, AGP and KGP from the same catalog.
+++- [ ] `build-logic/src/main/kotlin/.../VeloAndroidAppPlugin.kt`, `VeloKotlinJvmPlugin.kt`, `VeloComposePlugin.kt`, `VeloAppExtension.kt` — `compileSdk` 36, `targetSdk` 36, Build-Tools 36.0.0, toolchain 17, `testOptions.unitTests.isReturnDefaultValues`, `minSdk`/`namespace` from the extension, purity scan task in `check` for `:protocol` — E01-REQ-05, E01-REQ-09, E01-REQ-10, E01-INV-2.
+++- [ ] `primary/build.gradle.kts`, `companion/build.gradle.kts`, `protocol/build.gradle.kts` — convention plugins, `minSdk`+`namespace` parameters, `implementation(project(":protocol"))` for both apps, Compose dependencies for the apps — E01-REQ-04..08, E01-REQ-13..15.
+++- [ ] `primary/src/main/AndroidManifest.xml`, `companion/src/main/AndroidManifest.xml` and one Compose activity each under `src/main/kotlin/com/velocompanion/{primary,companion}/` — E01-REQ-12.
+++- [ ] `local.properties` — `sdk.dir` for this machine, untracked — E01-REQ-11.
+++- [ ] `.gitignore` — add `local.properties`, `.gradle/`, `*.jks`, `debug.keystore`, `.cxx/`, `.kotlin/`, `captures/`, `*.apk` — E01-REQ-11.
+++
+++**Acceptance Criteria:**
+++- E01-REQ-01: WHEN `gradlew.bat --version` runs, the system shall report Gradle 9.8.1 and the wrapper shall carry a non-empty `distributionSha256Sum`.
+++- E01-REQ-02: WHEN `gradlew.bat projects` runs, the system shall list exactly `:primary`, `:companion` and `:protocol` as project modules.
+++- E01-REQ-04: WHEN either application module is configured, the build shall apply `com.android.application` to it.
+++- E01-REQ-05: WHEN `:protocol` is configured, the build shall apply `org.jetbrains.kotlin.jvm` to it.
+++- E01-REQ-09: WHEN any module compiles, the build shall use a JDK 17 toolchain and JVM target 17.
+++- E01-REQ-11: WHILE `local.properties`, `debug.keystore` or a `*.jks` exists, `git status --porcelain` shall not list it.
+++- E01-REQ-12: WHEN `gradlew.bat assembleDebug` runs with no device attached, the build shall produce two debug APKs.
+++- E01-REQ-15: WHEN either application resolves `:protocol`, the build shall expose it on the `implementation` configuration only.
+++- F-3: WHEN `gradlew.bat test` and `gradlew.bat lint` run, both shall be green; a red result is recorded as a deviation instead of a silent downgrade.
+++
+++## Design Notes
+++
+++Convention plugins are plain `Plugin<Project>` classes registered through `gradlePlugin {}` in `build-logic`, not precompiled script plugins, because `minSdk`/`namespace` must arrive as a parameter. The parameter is an extension whose setter writes straight through to AGP, so the value lands before AGP freezes its DSL:
+++
+++```kotlin
+++velocompanion {
+++    namespace = "com.velocompanion.primary"
+++    minSdk = 29
+++}
+++```
+++
+++`:protocol` purity is enforced by a `checkProtocolPurity` task registered by the JVM convention plugin, wired into `check`: it scans `protocol/src/main/kotlin` for `android.`, `androidx.`, `java.io.`, `java.nio.file.`, `kotlinx.coroutines`, `kotlinx.serialization`, `System.currentTimeMillis`, `Log.` and `suspend fun`. On an empty module it passes trivially, which is the point — the guard exists before the code does.
+++
+++`:primary` and `:companion` stay empty shells: one `ComponentActivity` with a `setContent { Text(...) }` placeholder, no DI graph, no permissions, no services.
+++
+++## Verification
+++
+++**Commands:**
+++- `.\gradlew.bat --version` — expected: `Gradle 9.8.1` and the download log matching `distributionSha256Sum`.
+++- `.\gradlew.bat projects` — expected: exactly `:primary`, `:companion`, `:protocol`.
+++- `.\gradlew.bat assembleDebug` — expected: `BUILD SUCCESSFUL`, two debug APKs on disk.
+++- `.\gradlew.bat test` — expected: `BUILD SUCCESSFUL`.
+++- `.\gradlew.bat lint` — expected: `BUILD SUCCESSFUL` or only warnings listed and justified in the report.
+++- `.\gradlew.bat --stop` then `.\gradlew.bat assembleDebug` — expected: still green from a cold daemon (extra check for high risk).
+++- `git status --porcelain` with `local.properties` present — expected: no `local.properties`, no `*.jks`, no `build/`.
+++
+++**Observed 2026-12-10 (host build, no device):**
+++- `.\gradlew.bat --version` → `Gradle 9.8.1`, distribution downloaded on the first run from `services.gradle.org`; measured `sha256 = dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f`, identical to the published `.sha256` and to `distributionSha256Sum`.
+++- `.\gradlew.bat projects` → root `velocompanion` with exactly `:companion`, `:primary`, `:protocol`; `build-logic` is an included build, not a fourth module.
+++- `.\gradlew.bat assembleDebug` → `BUILD SUCCESSFUL`; `primary-debug.apk` (29 178 690 B) and `companion-debug.apk` (11 467 830 B) under each module's `build/outputs/apk/debug/`. One benign line: `Unable to strip libandroidx.graphics.path.so` (no NDK strip tool) — the library is packaged as-is.
+++- `.\gradlew.bat test` → `BUILD SUCCESSFUL`; every test task is `NO-SOURCE` (the shell has no code yet, by design).
+++- `.\gradlew.bat lint` → `BUILD SUCCESSFUL`, SARIF `results: 0` for both apps.
+++- `.\gradlew.bat --stop` then `.\gradlew.bat assembleDebug` → green from a cold daemon.
+++- `.\gradlew.bat :protocol:check` runs `:protocol:checkProtocolPurity`; `:protocol:dependencies --configuration compileClasspath` → `org.jetbrains.kotlin:kotlin-stdlib:2.5.0` only.
+++- `:primary:dependencies --configuration api` → `No dependencies`; no `project ':companion'` in `:primary` and no `project ':primary'` in `:companion`; `project ':protocol'` appears on `debugCompileClasspath` of both apps.
+++- Merged manifests: `minSdkVersion="29" android:targetSdkVersion="36"` (`:primary`), `minSdkVersion="26" android:targetSdkVersion="36"` (`:companion`).
+++- Compiled classes are `major=61` (Java 17) while the daemon runs on JBR 21; `:protocol:javaToolchains` detects `Eclipse Temurin JDK 17 (17.0.19+10)` in `~/.gradle/jdks`, used as the toolchain with no download.
+++- `git status --porcelain` lists no `local.properties`, no `*.jks`/`debug.keystore`, no `build/`; `git check-ignore -v local.properties` → `.gitignore:49`.
+++
+++## Implementation Notes
+++
+++- 2026-12-10 — AGP 9.4.1 hard-rejects `org.jetbrains.kotlin.android` twice over: first "no longer required since AGP 9.0", then, with only `android.builtInKotlin=false`, "not compatible with AGP's 9.0 new DSL". The build therefore sets **both** `android.builtInKotlin=false` and `android.newDsl=false`, which is the only combination that keeps KGP 2.5.0 as the single Kotlin version (ADR-002). AGP 9.4.1's built-in Kotlin carries KGP 2.2.10, i.e. a second compiler in one build, so the built-in path was not taken. Both options are reported deprecated and slated for removal in AGP 10 — this is the F-3-shaped fact to hand to the architect.
+++- 2026-12-10 — Compose BOM 2026.12.00 is unusable with `compileSdk` 36: it resolves Compose 1.13.1 and material3 1.5.0, whose AAR metadata requires `minCompileSdk=37` (`androidx.core` 1.19.x likewise). `compileSdk` 37 is explicitly deferred by ADR-002, so the catalog pins **Compose BOM 2026.06.01** (Compose 1.11.4 / material3 1.4.0, `minCompileSdk` 35) and **core-ktx 1.18.0** (`minCompileSdk` 36). Every other AndroidX pin was chosen from the same rule and checked in the AAR metadata: activity-compose 1.13.0 (36), lifecycle 2.11.1 (34), datastore-preferences 1.3.0.
+++- 2026-12-10 — Convention plugins are ordinary `Plugin<Project>` classes registered through `gradlePlugin {}`, not the precompiled script plugins the spine sketches, because `minSdk`/`namespace` must arrive as a typed parameter: `VeloAppExtension`'s setters write straight into AGP's DSL while the module script is still being evaluated, which avoids an `afterEvaluate` race with AGP's DSL freeze. Plugin ids match the spine: `velocompanion.android.app`, `velocompanion.android.compose`, `velocompanion.kotlin.jvm`.
+++- 2026-12-10 — `buildTools` went into `libs.versions.toml` rather than a constant in `build-logic`, so that no dotted version literal survives outside the catalog; only SDK levels (36/36) and the toolchain (17) stay in `VeloBuild`.
+++- 2026-12-10 — Lint first reported `RedundantLabel`, `DataExtractionRules`, `MissingApplicationIcon` per app. Fixed rather than justified: activity labels dropped, a stub vector icon added, and backup excluded twice (`data_extraction_rules` for API 31+, `backup_rules` for API 26–30) so INV-6 is explicit in the manifest. Both apps now lint at zero findings.
+++- 2026-12-10 — The wrapper was generated by the official 9.8.1 distribution (`gradle wrapper --gradle-version 9.8.1 --distribution-type bin`) so that no cached 8.14.3/9.4.1 distribution was ever used to build the project; afterwards every command went through `gradlew.bat`. `gradlew` needs `git add --chmod=+x` at commit time, since it is created on Windows.
+++- 2026-12-10 — Not done here, on purpose: `gradle/verification-metadata.xml` (ADR-002 assigns dependency-verification metadata to epic E01); the purity scan currently covers `:protocol` only, wired into `check`; `AGENTS.md` "Running and verifying" still says no wrapper exists and needs a `bmad-project-context` refresh once this lands.
+++- 2026-12-10 — Review: this run had no subagents, so no independent lens ran (`lenses_ran: []`). The self-review against the acceptance criteria is in `## Review Triage Log`; the standalone Quick-lens prompt for a fresh session sits in `story-e01-s01-foundation-plan.quick.md`.
+++
+++## Plan Change Log
+++
+++## Review Triage Log
+++
+++- 2026-12-10 — no independent lens available (headless run, no subagent capability). Self-review only: every E01-REQ-01..15 and E01-INV-1/2 checked against the artifacts above; no findings. Independent Quick lens still owed and its prompt is staged beside this plan.
+++
++diff --git a/build-logic/build.gradle.kts b/build-logic/build.gradle.kts
++new file mode 100644
++index 0000000..ba38e3f
++--- /dev/null
+++++ b/build-logic/build.gradle.kts
++@@ -0,0 +1,29 @@
+++plugins {
+++    `kotlin-dsl`
+++}
+++
+++group = "com.velocompanion.buildlogic"
+++
+++dependencies {
+++    implementation(libs.android.gradle.plugin)
+++    implementation(libs.kotlin.gradle.plugin)
+++    implementation(libs.compose.compiler.gradle.plugin)
+++}
+++
+++// Три конвенции ADR-002: приложение, Compose-слой и чистый JVM-модуль контракта.
+++gradlePlugin {
+++    plugins {
+++        create("veloAndroidApp") {
+++            id = "velocompanion.android.app"
+++            implementationClass = "com.velocompanion.buildlogic.VeloAndroidAppPlugin"
+++        }
+++        create("veloAndroidCompose") {
+++            id = "velocompanion.android.compose"
+++            implementationClass = "com.velocompanion.buildlogic.VeloAndroidComposePlugin"
+++        }
+++        create("veloKotlinJvm") {
+++            id = "velocompanion.kotlin.jvm"
+++            implementationClass = "com.velocompanion.buildlogic.VeloKotlinJvmPlugin"
+++        }
+++    }
+++}
++diff --git a/build-logic/settings.gradle.kts b/build-logic/settings.gradle.kts
++new file mode 100644
++index 0000000..a21adde
++--- /dev/null
+++++ b/build-logic/settings.gradle.kts
++@@ -0,0 +1,25 @@
+++import org.gradle.api.initialization.resolve.RepositoriesMode
+++
+++pluginManagement {
+++    repositories {
+++        google()
+++        mavenCentral()
+++        gradlePluginPortal()
+++    }
+++}
+++
+++dependencyResolutionManagement {
+++    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
+++    repositories {
+++        google()
+++        mavenCentral()
+++    }
+++    // Каталог версий один на весь репозиторий, включая эту включаемую сборку.
+++    versionCatalogs {
+++        create("libs") {
+++            from(files("../gradle/libs.versions.toml"))
+++        }
+++    }
+++}
+++
+++rootProject.name = "build-logic"
++diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/Catalog.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/Catalog.kt
++new file mode 100644
++index 0000000..9efac8e
++--- /dev/null
+++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/Catalog.kt
++@@ -0,0 +1,36 @@
+++package com.velocompanion.buildlogic
+++
+++import org.gradle.api.Project
+++import org.gradle.api.artifacts.MinimalExternalModuleDependency
+++import org.gradle.api.artifacts.VersionCatalogsExtension
+++
+++/**
+++ * Доступ к каталогу версий из конвенции: единственное место, где живут версии
+++ * зависимостей (ADR-002, E01-REQ-03).
+++ */
+++internal object Catalog {
+++
+++    private const val NAME: String = "libs"
+++
+++    fun library(project: Project, alias: String): MinimalExternalModuleDependency =
+++        project.extensions.getByType(VersionCatalogsExtension::class.java)
+++            .named(NAME)
+++            .findLibrary(alias)
+++            .orElseThrow {
+++                IllegalStateException(
+++                    "В gradle/libs.versions.toml нет библиотеки '$alias' — конвенция без неё не соберётся.",
+++                )
+++            }
+++            .get()
+++
+++    fun version(project: Project, alias: String): String =
+++        project.extensions.getByType(VersionCatalogsExtension::class.java)
+++            .named(NAME)
+++            .findVersion(alias)
+++            .orElseThrow {
+++                IllegalStateException(
+++                    "В gradle/libs.versions.toml нет версии '$alias' — конвенция без неё не соберётся.",
+++                )
+++            }
+++            .requiredVersion
+++}
++diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt
++new file mode 100644
++index 0000000..b8620df
++--- /dev/null
+++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt
++@@ -0,0 +1,67 @@
+++package com.velocompanion.buildlogic
+++
+++import org.gradle.api.DefaultTask
+++import org.gradle.api.GradleException
+++import org.gradle.api.file.ConfigurableFileCollection
+++import org.gradle.api.tasks.InputFiles
+++import org.gradle.api.tasks.PathSensitive
+++import org.gradle.api.tasks.PathSensitivity
+++import org.gradle.api.tasks.TaskAction
+++import org.gradle.work.DisableCachingByDefault
+++
+++/**
+++ * Механическая проверка контракта `:protocol` (ADR-003, E01-INV-2).
+++ *
+++ * Кадр — чистая функция «байты → кадр» и «кадр → байты»: ни платформы, ни
+++ * ввода-вывода, ни часов, ни логов, ни корутин. На пустом модуле задача
+++ * проходит тривиально — смысл в том, что запрет существует раньше кода.
+++ */
+++@DisableCachingByDefault(because = "Дешёвый текстовый скан исходников")
+++abstract class ProtocolPurityTask : DefaultTask() {
+++
+++    @get:InputFiles
+++    @get:PathSensitive(PathSensitivity.RELATIVE)
+++    abstract val sources: ConfigurableFileCollection
+++
+++    @TaskAction
+++    fun scan() {
+++        val violations = mutableListOf<String>()
+++        sources.files.sortedBy { it.path }.filter { it.isFile }.forEach { file ->
+++            file.readLines().forEachIndexed { index, line ->
+++                val token = FORBIDDEN.firstOrNull { line.contains(it) }
+++                if (token != null) {
+++                    violations += "${file.name}:${index + 1}: $token"
+++                }
+++            }
+++        }
+++        if (violations.isNotEmpty()) {
+++            throw GradleException(
+++                buildString {
+++                    appendLine(":protocol нарушает ADR-003 — платформа, ввод-вывод, часы, логгер или корутины:")
+++                    violations.forEach { appendLine("  $it") }
+++                },
+++            )
+++        }
+++    }
+++
+++    private companion object {
+++        /**
+++         * Запрещённые маркеры. Строки, а не разбор AST: контракт пишется руками,
+++         * и грубый скан ловит именно то, что запрещено, не мешая остальному.
+++         */
+++        val FORBIDDEN: List<String> = listOf(
+++            "import android.",
+++            "import androidx.",
+++            "import java.io.",
+++            "import java.net.",
+++            "import java.nio.file.",
+++            "import kotlinx.coroutines",
+++            "import kotlinx.serialization",
+++            "import android.util.Log",
+++            "System.currentTimeMillis(",
+++            "SystemClock.",
+++            "Instant.now(",
+++            "suspend fun ",
+++        )
+++    }
+++}
++diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt
++new file mode 100644
++index 0000000..9af5d24
++--- /dev/null
+++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt
++@@ -0,0 +1,53 @@
+++package com.velocompanion.buildlogic
+++
+++import com.android.build.api.dsl.ApplicationExtension
+++import org.gradle.api.JavaVersion
+++import org.gradle.api.Plugin
+++import org.gradle.api.Project
+++import org.jetbrains.kotlin.gradle.dsl.JvmTarget
+++import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension
+++
+++/**
+++ * Конвенция Android-приложения (`velocompanion.android.app`).
+++ *
+++ * Держит всё, что у `:primary` и `:companion` совпадает: плагины, `compileSdk`,
+++ * `targetSdk`, Build-Tools, toolchain и JVM target 17, тестовые опции.
+++ * `minSdk` и `namespace` приходят параметром — см. [VeloAppExtension].
+++ */
+++class VeloAndroidAppPlugin : Plugin<Project> {
+++
+++    override fun apply(project: Project) {
+++        project.pluginManager.apply("com.android.application")
+++        project.pluginManager.apply("org.jetbrains.kotlin.android")
+++
+++        val android = project.extensions.getByType(ApplicationExtension::class.java)
+++        android.compileSdk = VeloBuild.COMPILE_SDK
+++        android.buildToolsVersion = Catalog.version(project, "buildTools")
+++        android.defaultConfig.targetSdk = VeloBuild.TARGET_SDK
+++        android.compileOptions.sourceCompatibility = JavaVersion.VERSION_17
+++        android.compileOptions.targetCompatibility = JavaVersion.VERSION_17
+++        android.testOptions.unitTests.isReturnDefaultValues = true
+++
+++        project.extensions.getByType(KotlinAndroidProjectExtension::class.java).run {
+++            jvmToolchain(VeloBuild.JDK_TOOLCHAIN)
+++            compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
+++        }
+++
+++        project.extensions.create("velocompanion", VeloAppExtension::class.java, android)
+++
+++        project.dependencies.add(
+++            "implementation",
+++            Catalog.library(project, "androidx-core-ktx"),
+++        )
+++
+++        project.afterEvaluate {
+++            val missing = buildList {
+++                if (android.namespace == null) add("namespace")
+++                if (android.defaultConfig.minSdk == null) add("minSdk")
+++            }
+++            check(missing.isEmpty()) {
+++                "Модуль '${project.path}' не задал ${missing.joinToString()} в блоке 'velocompanion { }'."
+++            }
+++        }
+++    }
+++}
++diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidComposePlugin.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidComposePlugin.kt
++new file mode 100644
++index 0000000..85c171f
++--- /dev/null
+++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidComposePlugin.kt
++@@ -0,0 +1,30 @@
+++package com.velocompanion.buildlogic
+++
+++import com.android.build.api.dsl.ApplicationExtension
+++import org.gradle.api.Plugin
+++import org.gradle.api.Project
+++
+++/**
+++ * Конвенция Compose-слоя (`velocompanion.android.compose`): компилятор Compose
+++ * версионируется вместе с Kotlin, а сами библиотеки — из BOM (ADR-002).
+++ *
+++ * Применяется после [VeloAndroidAppPlugin]: ей нужен уже настроенный Android-модуль.
+++ */
+++class VeloAndroidComposePlugin : Plugin<Project> {
+++
+++    override fun apply(project: Project) {
+++        project.pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
+++
+++        project.extensions.getByType(ApplicationExtension::class.java)
+++            .buildFeatures.compose = true
+++
+++        val dependencies = project.dependencies
+++        dependencies.add(
+++            "implementation",
+++            dependencies.platform(Catalog.library(project, "compose-bom")),
+++        )
+++        listOf("compose-ui", "compose-material3", "androidx-activity-compose").forEach { alias ->
+++            dependencies.add("implementation", Catalog.library(project, alias))
+++        }
+++    }
+++}
++diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAppExtension.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAppExtension.kt
++new file mode 100644
++index 0000000..d8dc3eb
++--- /dev/null
+++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAppExtension.kt
++@@ -0,0 +1,33 @@
+++package com.velocompanion.buildlogic
+++
+++import com.android.build.api.dsl.ApplicationExtension
+++
+++/**
+++ * Параметры приложения, которые конвенция знать заранее не может:
+++ * `namespace` и `minSdk` (26 у `:companion`, 29 у `:primary` — ADR-002).
+++ *
+++ * Сеттеры пишут прямо в AGP DSL, поэтому значение попадает туда во время
+++ * вычисления build-файла — до того, как AGP зафиксирует DSL в `afterEvaluate`.
+++ * Так `minSdk` остаётся параметром конвенции, а не повтором в двух местах.
+++ *
+++ * ```kotlin
+++ * velocompanion {
+++ *     namespace = "com.velocompanion.primary"
+++ *     minSdk = 29
+++ * }
+++ * ```
+++ */
+++open class VeloAppExtension(private val android: ApplicationExtension) {
+++
+++    var namespace: String?
+++        get() = android.namespace
+++        set(value) {
+++            android.namespace = value
+++        }
+++
+++    var minSdk: Int?
+++        get() = android.defaultConfig.minSdk
+++        set(value) {
+++            android.defaultConfig.minSdk = value
+++        }
+++}
++diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt
++new file mode 100644
++index 0000000..3fb28f0
++--- /dev/null
+++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt
++@@ -0,0 +1,14 @@
+++package com.velocompanion.buildlogic
+++
+++/**
+++ * Числа, которые по ADR-002 задаёт сборка, а не модуль.
+++ *
+++ * Версии зависимостей и Build-Tools живут в `gradle/libs.versions.toml`.
+++ * SDK-уровни и версия JDK — это параметры конвенции (E01-REQ-08, E01-REQ-09),
+++ * поэтому они собраны в одном месте, а не размазаны по трём build-файлам.
+++ */
+++internal object VeloBuild {
+++    const val COMPILE_SDK: Int = 36
+++    const val TARGET_SDK: Int = 36
+++    const val JDK_TOOLCHAIN: Int = 17
+++}
++diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloKotlinJvmPlugin.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloKotlinJvmPlugin.kt
++new file mode 100644
++index 0000000..896632f
++--- /dev/null
+++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloKotlinJvmPlugin.kt
++@@ -0,0 +1,37 @@
+++package com.velocompanion.buildlogic
+++
+++import org.gradle.api.Plugin
+++import org.gradle.api.Project
+++import org.jetbrains.kotlin.gradle.dsl.JvmTarget
+++import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
+++
+++/**
+++ * Конвенция чистого Kotlin-модуля (`velocompanion.kotlin.jvm`) — это `:protocol`.
+++ *
+++ * Кроме toolchain 17 она вешает на `check` скан чистоты: ADR-003 запрещает
+++ * контракту Android, ввод-вывод, часы, логгеры, рефлексивную сериализацию и
+++ * корутины. Правило проверяется механически, а не договорённостью на ревью.
+++ */
+++class VeloKotlinJvmPlugin : Plugin<Project> {
+++
+++    override fun apply(project: Project) {
+++        project.pluginManager.apply("org.jetbrains.kotlin.jvm")
+++
+++        project.extensions.getByType(KotlinJvmProjectExtension::class.java).run {
+++            jvmToolchain(VeloBuild.JDK_TOOLCHAIN)
+++            compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
+++        }
+++
+++        val protocolSources = project.fileTree(project.layout.projectDirectory.dir("src/main"))
+++        protocolSources.include("**/*.kt", "**/*.java")
+++
+++        val purity = project.tasks.register("checkProtocolPurity", ProtocolPurityTask::class.java)
+++        purity.configure {
+++            group = "verification"
+++            description = "Скан :protocol на запрещённые ADR-003 импорты и вызовы."
+++            sources.from(protocolSources)
+++        }
+++
+++        project.tasks.named("check").configure { dependsOn(purity) }
+++    }
+++}
++diff --git a/build.gradle.kts b/build.gradle.kts
++new file mode 100644
++index 0000000..6127ab8
++--- /dev/null
+++++ b/build.gradle.kts
++@@ -0,0 +1,9 @@
+++// Корневой проект ничего не собирает: плагины и их версии приходят из
+++// `gradle/libs.versions.toml`, а общая конфигурация модулей — из `build-logic`.
+++// Объявление `apply false` здесь фиксирует единый classpath плагинов для IDE.
+++plugins {
+++    alias(libs.plugins.android.application) apply false
+++    alias(libs.plugins.kotlin.android) apply false
+++    alias(libs.plugins.kotlin.jvm) apply false
+++    alias(libs.plugins.kotlin.compose) apply false
+++}
++diff --git a/companion/build.gradle.kts b/companion/build.gradle.kts
++new file mode 100644
++index 0000000..5954f3d
++--- /dev/null
+++++ b/companion/build.gradle.kts
++@@ -0,0 +1,14 @@
+++plugins {
+++    id("velocompanion.android.app")
+++    id("velocompanion.android.compose")
+++}
+++
+++velocompanion {
+++    namespace = "com.velocompanion.companion"
+++    minSdk = 26
+++}
+++
+++dependencies {
+++    // Контракт виден только через implementation (E01-REQ-15).
+++    implementation(project(":protocol"))
+++}
++diff --git a/companion/src/main/AndroidManifest.xml b/companion/src/main/AndroidManifest.xml
++new file mode 100644
++index 0000000..3efaba8
++--- /dev/null
+++++ b/companion/src/main/AndroidManifest.xml
++@@ -0,0 +1,27 @@
+++<?xml version="1.0" encoding="utf-8"?>
+++<manifest xmlns:android="http://schemas.android.com/apk/res/android">
+++
+++    <!--
+++      Пустая оболочка `companion`: только запускаемая activity.
+++      Связка, карта и зона уведомлений объявляют истории s05..s09, не эта.
+++    -->
+++    <application
+++        android:allowBackup="false"
+++        android:dataExtractionRules="@xml/data_extraction_rules"
+++        android:fullBackupContent="@xml/backup_rules"
+++        android:icon="@drawable/ic_launcher"
+++        android:label="@string/app_name"
+++        android:supportsRtl="true"
+++        android:theme="@android:style/Theme.Material.NoActionBar">
+++
+++        <activity
+++            android:name=".ui.CompanionActivity"
+++            android:exported="true">
+++            <intent-filter>
+++                <action android:name="android.intent.action.MAIN" />
+++                <category android:name="android.intent.category.LAUNCHER" />
+++            </intent-filter>
+++        </activity>
+++    </application>
+++
+++</manifest>
++diff --git a/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt b/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
++new file mode 100644
++index 0000000..229ff9e
++--- /dev/null
+++++ b/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
++@@ -0,0 +1,34 @@
+++package com.velocompanion.companion.ui
+++
+++import android.os.Bundle
+++import androidx.activity.ComponentActivity
+++import androidx.activity.compose.setContent
+++import androidx.compose.foundation.layout.Box
+++import androidx.compose.foundation.layout.fillMaxSize
+++import androidx.compose.material3.MaterialTheme
+++import androidx.compose.material3.Surface
+++import androidx.compose.material3.Text
+++import androidx.compose.ui.Alignment
+++import androidx.compose.ui.Modifier
+++
+++/**
+++ * Оболочка `companion` — экран на руле.
+++ *
+++ * На этой истории экран только доказывает, что приложение собирается и
+++ * запускается: связка, карта и зона уведомлений приходят в s05..s09.
+++ */
+++class CompanionActivity : ComponentActivity() {
+++
+++    override fun onCreate(savedInstanceState: Bundle?) {
+++        super.onCreate(savedInstanceState)
+++        setContent {
+++            MaterialTheme {
+++                Surface(modifier = Modifier.fillMaxSize()) {
+++                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
+++                        Text(text = "companion")
+++                    }
+++                }
+++            }
+++        }
+++    }
+++}
++diff --git a/companion/src/main/res/drawable/ic_launcher.xml b/companion/src/main/res/drawable/ic_launcher.xml
++new file mode 100644
++index 0000000..5978937
++--- /dev/null
+++++ b/companion/src/main/res/drawable/ic_launcher.xml
++@@ -0,0 +1,15 @@
+++<?xml version="1.0" encoding="utf-8"?>
+++<!-- Заглушка иконки `companion`: осознанно временная, брендинг придёт с UX-историей. -->
+++<vector xmlns:android="http://schemas.android.com/apk/res/android"
+++    android:width="108dp"
+++    android:height="108dp"
+++    android:viewportWidth="108"
+++    android:viewportHeight="108">
+++
+++    <path
+++        android:fillColor="#0D47A1"
+++        android:pathData="M0,0 L108,0 L108,108 L0,108 Z" />
+++    <path
+++        android:fillColor="#FFFFFF"
+++        android:pathData="M34,34 L48,74 L54,74 L68,34 L60,34 L51,62 L42,34 Z" />
+++</vector>
++diff --git a/companion/src/main/res/values/strings.xml b/companion/src/main/res/values/strings.xml
++new file mode 100644
++index 0000000..00b0113
++--- /dev/null
+++++ b/companion/src/main/res/values/strings.xml
++@@ -0,0 +1,4 @@
+++<?xml version="1.0" encoding="utf-8"?>
+++<resources>
+++    <string name="app_name">Velocompanion companion</string>
+++</resources>
++diff --git a/companion/src/main/res/xml/backup_rules.xml b/companion/src/main/res/xml/backup_rules.xml
++new file mode 100644
++index 0000000..a0b6967
++--- /dev/null
+++++ b/companion/src/main/res/xml/backup_rules.xml
++@@ -0,0 +1,9 @@
+++<?xml version="1.0" encoding="utf-8"?>
+++<!-- API 30 и ниже: тот же запрет на резервное копирование, что и в data_extraction_rules (INV-6). -->
+++<full-backup-content>
+++    <exclude domain="root" path="." />
+++    <exclude domain="file" path="." />
+++    <exclude domain="database" path="." />
+++    <exclude domain="sharedpref" path="." />
+++    <exclude domain="external" path="." />
+++</full-backup-content>
++diff --git a/companion/src/main/res/xml/data_extraction_rules.xml b/companion/src/main/res/xml/data_extraction_rules.xml
++new file mode 100644
++index 0000000..3c2b234
++--- /dev/null
+++++ b/companion/src/main/res/xml/data_extraction_rules.xml
++@@ -0,0 +1,21 @@
+++<?xml version="1.0" encoding="utf-8"?>
+++<!--
+++  Поездки, настройки и ключи остаются на устройстве (INV-6), поэтому
+++  резервное копирование и перенос выключены полностью.
+++-->
+++<data-extraction-rules>
+++    <cloud-backup>
+++        <exclude domain="root" path="." />
+++        <exclude domain="file" path="." />
+++        <exclude domain="database" path="." />
+++        <exclude domain="sharedpref" path="." />
+++        <exclude domain="external" path="." />
+++    </cloud-backup>
+++    <device-transfer>
+++        <exclude domain="root" path="." />
+++        <exclude domain="file" path="." />
+++        <exclude domain="database" path="." />
+++        <exclude domain="sharedpref" path="." />
+++        <exclude domain="external" path="." />
+++    </device-transfer>
+++</data-extraction-rules>
++diff --git a/gradle.properties b/gradle.properties
++new file mode 100644
++index 0000000..77f6746
++--- /dev/null
+++++ b/gradle.properties
++@@ -0,0 +1,21 @@
+++# Сборка идёт только через wrapper (E01-INV-1); bare `gradle` не используется.
+++org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8
+++org.gradle.parallel=true
+++org.gradle.caching=true
+++
+++# AndroidX обязателен для Compose.
+++android.useAndroidX=true
+++
+++# AGP 9 по умолчанию включает встроенную поддержку Kotlin и новый DSL, которые
+++# несовместимы с org.jetbrains.kotlin.android. ADR-002 выбрал именно KGP: один
+++# источник версии Kotlin (2.5.0) для всех трёх модулей, включая :protocol на
+++# org.jetbrains.kotlin.jvm. Встроенная поддержка AGP 9.4.1 несёт KGP 2.2.10,
+++# то есть второй компилятор в сборке, поэтому она выключена вместе с новым DSL.
+++android.builtInKotlin=false
+++android.newDsl=false
+++
+++kotlin.code.style=official
+++
+++# Компиляция всегда toolchain'ом 17, чем бы ни был запущен демон (здесь JBR 21).
+++# JDK 17 ищется автоопределением Gradle; при необходимости путь задаётся
+++# локально через -Porg.gradle.java.installations.paths, а не в этом файле.
++diff --git a/gradle/libs.versions.toml b/gradle/libs.versions.toml
++new file mode 100644
++index 0000000..b6a5639
++--- /dev/null
+++++ b/gradle/libs.versions.toml
++@@ -0,0 +1,45 @@
+++# Единственное место версий в репозитории (ADR-002, E01-REQ-03).
+++# Любая зависимость модуля ссылается сюда; литералов версий в *.gradle.kts нет.
+++
+++[versions]
+++agp = "9.4.1"
+++kotlin = "2.5.0"
+++# Build-Tools — тоже версия, поэтому живёт здесь, а не в build-logic (ADR-002).
+++buildTools = "36.0.0"
+++# Не 2026.12.00: Compose 1.13.x/material3 1.5.0 требуют compileSdk 37,
+++# а ADR-002 держит compileSdk 36. 2026.06.01 — последний BOM под API 36.
+++composeBom = "2026.06.01"
+++coroutines = "1.11.0"
+++# 1.19.x требует compileSdk 37; 1.18.0 — последний core под API 36.
+++androidxCore = "1.18.0"
+++activityCompose = "1.13.0"
+++lifecycle = "2.11.1"
+++datastore = "1.3.0"
+++
+++[libraries]
+++# Плагины, которые нужны самой `build-logic` на её classpath.
+++android-gradle-plugin = { module = "com.android.tools.build:gradle", version.ref = "agp" }
+++kotlin-gradle-plugin = { module = "org.jetbrains.kotlin:kotlin-gradle-plugin", version.ref = "kotlin" }
+++compose-compiler-gradle-plugin = { module = "org.jetbrains.kotlin:compose-compiler-gradle-plugin", version.ref = "kotlin" }
+++
+++# AndroidX вне Compose BOM — версии пинит первая история (E01).
+++androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "androidxCore" }
+++androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
+++androidx-lifecycle-runtime-ktx = { module = "androidx.lifecycle:lifecycle-runtime-ktx", version.ref = "lifecycle" }
+++androidx-lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
+++androidx-datastore-preferences = { module = "androidx.datastore:datastore-preferences", version.ref = "datastore" }
+++
+++# Compose: версии приходят из BOM.
+++compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
+++compose-ui = { module = "androidx.compose.ui:ui" }
+++compose-material3 = { module = "androidx.compose.material3:material3" }
+++
+++# Корутины нужны обоим приложениям; версию фиксирует та же история.
+++kotlinx-coroutines-core = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-core", version.ref = "coroutines" }
+++kotlinx-coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
+++
+++[plugins]
+++android-application = { id = "com.android.application", version.ref = "agp" }
+++kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
+++kotlin-jvm = { id = "org.jetbrains.kotlin.jvm", version.ref = "kotlin" }
+++kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
++diff --git a/gradle/wrapper/gradle-wrapper.jar b/gradle/wrapper/gradle-wrapper.jar
++new file mode 100644
++index 0000000..9fa7f28
++Binary files /dev/null and b/gradle/wrapper/gradle-wrapper.jar differ
++diff --git a/gradle/wrapper/gradle-wrapper.properties b/gradle/wrapper/gradle-wrapper.properties
++new file mode 100644
++index 0000000..a4818a2
++--- /dev/null
+++++ b/gradle/wrapper/gradle-wrapper.properties
++@@ -0,0 +1,10 @@
+++distributionBase=GRADLE_USER_HOME
+++distributionPath=wrapper/dists
+++distributionUrl=https\://services.gradle.org/distributions/gradle-9.8.1-bin.zip
+++distributionSha256Sum=dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f
+++networkTimeout=10000
+++retries=0
+++retryBackOffMs=500
+++validateDistributionUrl=true
+++zipStoreBase=GRADLE_USER_HOME
+++zipStorePath=wrapper/dists
++diff --git a/gradlew b/gradlew
++new file mode 100644
++index 0000000..249efbb
++--- /dev/null
+++++ b/gradlew
++@@ -0,0 +1,248 @@
+++#!/bin/sh
+++
+++#
+++# Copyright © 2015 the original authors.
+++#
+++# Licensed under the Apache License, Version 2.0 (the "License");
+++# you may not use this file except in compliance with the License.
+++# You may obtain a copy of the License at
+++#
+++#      https://www.apache.org/licenses/LICENSE-2.0
+++#
+++# Unless required by applicable law or agreed to in writing, software
+++# distributed under the License is distributed on an "AS IS" BASIS,
+++# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
+++# See the License for the specific language governing permissions and
+++# limitations under the License.
+++#
+++# SPDX-License-Identifier: Apache-2.0
+++#
+++
+++##############################################################################
+++#
+++#   gradlew start up script for POSIX generated by Gradle.
+++#
+++#   Important for running:
+++#
+++#   (1) You need a POSIX-compliant shell to run this script. If your /bin/sh is
+++#       noncompliant, but you have some other compliant shell such as ksh or
+++#       bash, then to run this script, type that shell name before the whole
+++#       command line, like:
+++#
+++#           ksh gradlew
+++#
+++#       Busybox and similar reduced shells will NOT work, because this script
+++#       requires all of these POSIX shell features:
+++#         * functions;
+++#         * expansions «$var», «${var}», «${var:-default}», «${var+SET}»,
+++#           «${var#prefix}», «${var%suffix}», and «$( cmd )»;
+++#         * compound commands having a testable exit status, especially «case»;
+++#         * various built-in commands including «command», «set», and «ulimit».
+++#
+++#   Important for patching:
+++#
+++#   (2) This script targets any POSIX shell, so it avoids extensions provided
+++#       by Bash, Ksh, etc; in particular arrays are avoided.
+++#
+++#       The "traditional" practice of packing multiple parameters into a
+++#       space-separated string is a well documented source of bugs and security
+++#       problems, so this is (mostly) avoided, by progressively accumulating
+++#       options in "$@", and eventually passing that to Java.
+++#
+++#       Where the inherited environment variables (DEFAULT_JVM_OPTS, JAVA_OPTS,
+++#       and GRADLE_OPTS) rely on word-splitting, this is performed explicitly;
+++#       see the in-line comments for details.
+++#
+++#       There are tweaks for specific operating systems such as AIX, CygWin,
+++#       Darwin, MinGW, and NonStop.
+++#
+++#   (3) This script is generated from the Groovy template
+++#       https://github.com/gradle/gradle/blob/3d91ce3b8caaf77ad09f381f43615b715b53f72c/platforms/jvm/plugins-application/src/main/resources/org/gradle/api/internal/plugins/unixStartScript.txt
+++#       within the Gradle project.
+++#
+++#       You can find Gradle at https://github.com/gradle/gradle/.
+++#
+++##############################################################################
+++
+++# Attempt to set APP_HOME
+++
+++# Resolve links: $0 may be a link
+++app_path=$0
+++
+++# Need this for daisy-chained symlinks.
+++while
+++    APP_HOME=${app_path%"${app_path##*/}"}  # leaves a trailing /; empty if no leading path
+++    [ -h "$app_path" ]
+++do
+++    ls=$( ls -ld "$app_path" )
+++    link=${ls#*' -> '}
+++    case $link in             #(
+++      /*)   app_path=$link ;; #(
+++      *)    app_path=$APP_HOME$link ;;
+++    esac
+++done
+++
+++# This is normally unused
+++# shellcheck disable=SC2034
+++APP_BASE_NAME=${0##*/}
+++# Discard cd standard output in case $CDPATH is set (https://github.com/gradle/gradle/issues/25036)
+++APP_HOME=$( cd -P "${APP_HOME:-./}" > /dev/null && printf '%s\n' "$PWD" ) || exit
+++
+++# Use the maximum available, or set MAX_FD != -1 to use that value.
+++MAX_FD=maximum
+++
+++warn () {
+++    echo "$*"
+++} >&2
+++
+++die () {
+++    echo
+++    echo "$*"
+++    echo
+++    exit 1
+++} >&2
+++
+++# OS specific support (must be 'true' or 'false').
+++cygwin=false
+++msys=false
+++darwin=false
+++nonstop=false
+++case "$( uname )" in                #(
+++  CYGWIN* )         cygwin=true  ;; #(
+++  Darwin* )         darwin=true  ;; #(
+++  MSYS* | MINGW* )  msys=true    ;; #(
+++  NONSTOP* )        nonstop=true ;;
+++esac
+++
+++
+++
+++# Determine the Java command to use to start the JVM.
+++if [ -n "$JAVA_HOME" ] ; then
+++    if [ -x "$JAVA_HOME/jre/sh/java" ] ; then
+++        # IBM's JDK on AIX uses strange locations for the executables
+++        JAVACMD=$JAVA_HOME/jre/sh/java
+++    else
+++        JAVACMD=$JAVA_HOME/bin/java
+++    fi
+++    if [ ! -x "$JAVACMD" ] ; then
+++        die "ERROR: JAVA_HOME is set to an invalid directory: $JAVA_HOME
+++
+++Please set the JAVA_HOME variable in your environment to match the
+++location of your Java installation."
+++    fi
+++else
+++    JAVACMD=java
+++    if ! command -v java >/dev/null 2>&1
+++    then
+++        die "ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.
+++
+++Please set the JAVA_HOME variable in your environment to match the
+++location of your Java installation."
+++    fi
+++fi
+++
+++# Increase the maximum file descriptors if we can.
+++if ! "$cygwin" && ! "$darwin" && ! "$nonstop" ; then
+++    case $MAX_FD in #(
+++      max*)
+++        # In POSIX sh, ulimit -H is undefined. That's why the result is checked to see if it worked.
+++        # shellcheck disable=SC2039,SC3045
+++        MAX_FD=$( ulimit -H -n ) ||
+++            warn "Could not query maximum file descriptor limit"
+++    esac
+++    case $MAX_FD in  #(
+++      '' | soft) :;; #(
+++      *)
+++        # In POSIX sh, ulimit -n is undefined. That's why the result is checked to see if it worked.
+++        # shellcheck disable=SC2039,SC3045
+++        ulimit -n "$MAX_FD" ||
+++            warn "Could not set maximum file descriptor limit to $MAX_FD"
+++    esac
+++fi
+++
+++# Collect all arguments for the java command, stacking in reverse order:
+++#   * args from the command line
+++#   * the main class name
+++#   * -classpath
+++#   * -D...appname settings
+++#   * --module-path (only if needed)
+++#   * DEFAULT_JVM_OPTS, JAVA_OPTS, and GRADLE_OPTS environment variables.
+++
+++# For Cygwin or MSYS, switch paths to Windows format before running java
+++if "$cygwin" || "$msys" ; then
+++    APP_HOME=$( cygpath --path --mixed "$APP_HOME" )
+++
+++    JAVACMD=$( cygpath --unix "$JAVACMD" )
+++
+++    # Now convert the arguments - kludge to limit ourselves to /bin/sh
+++    for arg do
+++        if
+++            case $arg in                                #(
+++              -*)   false ;;                            # don't mess with options #(
+++              /?*)  t=${arg#/} t=/${t%%/*}              # looks like a POSIX filepath
+++                    [ -e "$t" ] ;;                      #(
+++              *)    false ;;
+++            esac
+++        then
+++            arg=$( cygpath --path --ignore --mixed "$arg" )
+++        fi
+++        # Roll the args list around exactly as many times as the number of
+++        # args, so each arg winds up back in the position where it started, but
+++        # possibly modified.
+++        #
+++        # NB: a `for` loop captures its iteration list before it begins, so
+++        # changing the positional parameters here affects neither the number of
+++        # iterations, nor the values presented in `arg`.
+++        shift                   # remove old arg
+++        set -- "$@" "$arg"      # push replacement arg
+++    done
+++fi
+++
+++
+++# Add default JVM options here. You can also use JAVA_OPTS and GRADLE_OPTS to pass JVM options to this script.
+++DEFAULT_JVM_OPTS='"-Xmx64m" "-Xms64m"'
+++
+++# Collect all arguments for the java command:
+++#   * DEFAULT_JVM_OPTS, JAVA_OPTS, and optsEnvironmentVar are not allowed to contain shell fragments,
+++#     and any embedded shellness will be escaped.
+++#   * For example: A user cannot expect ${Hostname} to be expanded, as it is an environment variable and will be
+++#     treated as '${Hostname}' itself on the command line.
+++
+++set -- \
+++        "-Dorg.gradle.appname=$APP_BASE_NAME" \
+++        -jar "$APP_HOME/gradle/wrapper/gradle-wrapper.jar" \
+++        "$@"
+++
+++# Stop when "xargs" is not available.
+++if ! command -v xargs >/dev/null 2>&1
+++then
+++    die "xargs is not available"
+++fi
+++
+++# Use "xargs" to parse quoted args.
+++#
+++# With -n1 it outputs one arg per line, with the quotes and backslashes removed.
+++#
+++# In Bash we could simply go:
+++#
+++#   readarray ARGS < <( xargs -n1 <<<"$var" ) &&
+++#   set -- "${ARGS[@]}" "$@"
+++#
+++# but POSIX shell has neither arrays nor command substitution, so instead we
+++# post-process each arg (as a line of input to sed) to backslash-escape any
+++# character that might be a shell metacharacter, then use eval to reverse
+++# that process (while maintaining the separation between arguments), and wrap
+++# the whole thing up as a single "set" statement.
+++#
+++# This will of course break if any of these variables contains a newline or
+++# an unmatched quote.
+++#
+++
+++eval "set -- $(
+++        printf '%s\n' "$DEFAULT_JVM_OPTS $JAVA_OPTS $GRADLE_OPTS" |
+++        xargs -n1 |
+++        sed ' s~[^-[:alnum:]+,./:=@_]~\\&~g; ' |
+++        tr '\n' ' '
+++    )" '"$@"'
+++
+++exec "$JAVACMD" "$@"
++diff --git a/gradlew.bat b/gradlew.bat
++new file mode 100644
++index 0000000..3185a43
++--- /dev/null
+++++ b/gradlew.bat
++@@ -0,0 +1,112 @@
+++@rem
+++@rem Copyright 2015 the original author or authors.
+++@rem
+++@rem Licensed under the Apache License, Version 2.0 (the "License");
+++@rem you may not use this file except in compliance with the License.
+++@rem You may obtain a copy of the License at
+++@rem
+++@rem      https://www.apache.org/licenses/LICENSE-2.0
+++@rem
+++@rem Unless required by applicable law or agreed to in writing, software
+++@rem distributed under the License is distributed on an "AS IS" BASIS,
+++@rem WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
+++@rem See the License for the specific language governing permissions and
+++@rem limitations under the License.
+++@rem
+++@rem SPDX-License-Identifier: Apache-2.0
+++@rem
+++
+++@if "%DEBUG%"=="" @echo off
+++@rem ##########################################################################
+++@rem
+++@rem  gradlew startup script for Windows
+++@rem
+++@rem ##########################################################################
+++
+++@rem Set local scope for the variables, and ensure extensions are enabled
+++setlocal EnableExtensions
+++
+++@rem Catch executions from older scripts and ensure they exit cleanly.
+++@rem This can be removed once we can be reasonably confident that few people
+++@rem will be migrating directly to this new wrapper.
+++goto afterSafetyNet
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+++goto exitWithErrorLevel
+++:afterSafetyNet
+++
+++set DIRNAME=%~dp0
+++if "%DIRNAME%"=="" set DIRNAME=.
+++@rem This is normally unused
+++set APP_BASE_NAME=%~n0
+++set APP_HOME=%DIRNAME%
+++
+++@rem Resolve any "." and ".." in APP_HOME to make it shorter.
+++for %%i in ("%APP_HOME%") do set APP_HOME=%%~fi
+++
+++@rem Add default JVM options here. You can also use JAVA_OPTS and GRADLE_OPTS to pass JVM options to this script.
+++set DEFAULT_JVM_OPTS="-Xmx64m" "-Xms64m"
+++
+++@rem Find java.exe
+++if defined JAVA_HOME goto findJavaFromJavaHome
+++
+++set JAVA_EXE=java.exe
+++%JAVA_EXE% -version >NUL 2>&1
+++if %ERRORLEVEL% equ 0 goto execute
+++
+++1>&2 echo.
+++1>&2 echo ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.
+++1>&2 echo.
+++1>&2 echo Please set the JAVA_HOME variable in your environment to match the
+++1>&2 echo location of your Java installation.
+++
+++"%COMSPEC%" /c exit 1
+++goto exitWithErrorLevel
+++
+++:findJavaFromJavaHome
+++set JAVA_HOME=%JAVA_HOME:"=%
+++set JAVA_EXE=%JAVA_HOME%/bin/java.exe
+++
+++if exist "%JAVA_EXE%" goto execute
+++
+++1>&2 echo.
+++1>&2 echo ERROR: JAVA_HOME is set to an invalid directory: %JAVA_HOME%
+++1>&2 echo.
+++1>&2 echo Please set the JAVA_HOME variable in your environment to match the
+++1>&2 echo location of your Java installation.
+++
+++"%COMSPEC%" /c exit 1
+++goto exitWithErrorLevel
+++
+++:execute
+++@rem Setup the command line
+++
+++
+++
+++@rem Execute gradlew
+++@rem endlocal doesn't take effect until after the line is parsed and variables are expanded
+++@rem which allows us to clear the local environment before executing the java command
+++endlocal & "%JAVA_EXE%" %DEFAULT_JVM_OPTS% %JAVA_OPTS% %GRADLE_OPTS% "-Dorg.gradle.appname=%APP_BASE_NAME%" -jar "%APP_HOME%\gradle\wrapper\gradle-wrapper.jar" %* & call :exitWithErrorLevel & goto exitWithErrorLevel
+++
+++@rem This label must not be changed. We rely on old scripts being able to jump to this point.
+++:exitWithErrorLevel
+++@rem Use "%COMSPEC%" /c exit to allow operators to work properly in scripts
+++"%COMSPEC%" /c exit %ERRORLEVEL%
++diff --git a/primary/build.gradle.kts b/primary/build.gradle.kts
++new file mode 100644
++index 0000000..d2b03a9
++--- /dev/null
+++++ b/primary/build.gradle.kts
++@@ -0,0 +1,14 @@
+++plugins {
+++    id("velocompanion.android.app")
+++    id("velocompanion.android.compose")
+++}
+++
+++velocompanion {
+++    namespace = "com.velocompanion.primary"
+++    minSdk = 29
+++}
+++
+++dependencies {
+++    // Контракт виден только через implementation (E01-REQ-15).
+++    implementation(project(":protocol"))
+++}
++diff --git a/primary/src/main/AndroidManifest.xml b/primary/src/main/AndroidManifest.xml
++new file mode 100644
++index 0000000..e200209
++--- /dev/null
+++++ b/primary/src/main/AndroidManifest.xml
++@@ -0,0 +1,27 @@
+++<?xml version="1.0" encoding="utf-8"?>
+++<manifest xmlns:android="http://schemas.android.com/apk/res/android">
+++
+++    <!--
+++      Пустая оболочка `primary`: только запускаемая activity.
+++      Сервисы, разрешения и BLE объявляют истории s04..s09, не эта.
+++    -->
+++    <application
+++        android:allowBackup="false"
+++        android:dataExtractionRules="@xml/data_extraction_rules"
+++        android:fullBackupContent="@xml/backup_rules"
+++        android:icon="@drawable/ic_launcher"
+++        android:label="@string/app_name"
+++        android:supportsRtl="true"
+++        android:theme="@android:style/Theme.Material.Light.NoActionBar">
+++
+++        <activity
+++            android:name=".ui.PrimaryActivity"
+++            android:exported="true">
+++            <intent-filter>
+++                <action android:name="android.intent.action.MAIN" />
+++                <category android:name="android.intent.category.LAUNCHER" />
+++            </intent-filter>
+++        </activity>
+++    </application>
+++
+++</manifest>
++diff --git a/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt b/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
++new file mode 100644
++index 0000000..1a9abd7
++--- /dev/null
+++++ b/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
++@@ -0,0 +1,34 @@
+++package com.velocompanion.primary.ui
+++
+++import android.os.Bundle
+++import androidx.activity.ComponentActivity
+++import androidx.activity.compose.setContent
+++import androidx.compose.foundation.layout.Box
+++import androidx.compose.foundation.layout.fillMaxSize
+++import androidx.compose.material3.MaterialTheme
+++import androidx.compose.material3.Surface
+++import androidx.compose.material3.Text
+++import androidx.compose.ui.Alignment
+++import androidx.compose.ui.Modifier
+++
+++/**
+++ * Оболочка `primary` — телефон в кармане.
+++ *
+++ * На этой истории экран только доказывает, что приложение собирается и
+++ * запускается: поездка, связь, уведомления и журнал приходят в s02..s09.
+++ */
+++class PrimaryActivity : ComponentActivity() {
+++
+++    override fun onCreate(savedInstanceState: Bundle?) {
+++        super.onCreate(savedInstanceState)
+++        setContent {
+++            MaterialTheme {
+++                Surface(modifier = Modifier.fillMaxSize()) {
+++                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
+++                        Text(text = "primary")
+++                    }
+++                }
+++            }
+++        }
+++    }
+++}
++diff --git a/primary/src/main/res/drawable/ic_launcher.xml b/primary/src/main/res/drawable/ic_launcher.xml
++new file mode 100644
++index 0000000..f0f9690
++--- /dev/null
+++++ b/primary/src/main/res/drawable/ic_launcher.xml
++@@ -0,0 +1,15 @@
+++<?xml version="1.0" encoding="utf-8"?>
+++<!-- Заглушка иконки `primary`: осознанно временная, брендинг придёт с UX-историей. -->
+++<vector xmlns:android="http://schemas.android.com/apk/res/android"
+++    android:width="108dp"
+++    android:height="108dp"
+++    android:viewportWidth="108"
+++    android:viewportHeight="108">
+++
+++    <path
+++        android:fillColor="#1B5E20"
+++        android:pathData="M0,0 L108,0 L108,108 L0,108 Z" />
+++    <path
+++        android:fillColor="#FFFFFF"
+++        android:pathData="M34,34 L48,74 L54,74 L68,34 L60,34 L51,62 L42,34 Z" />
+++</vector>
++diff --git a/primary/src/main/res/values/strings.xml b/primary/src/main/res/values/strings.xml
++new file mode 100644
++index 0000000..ec95a02
++--- /dev/null
+++++ b/primary/src/main/res/values/strings.xml
++@@ -0,0 +1,4 @@
+++<?xml version="1.0" encoding="utf-8"?>
+++<resources>
+++    <string name="app_name">Velocompanion primary</string>
+++</resources>
++diff --git a/primary/src/main/res/xml/backup_rules.xml b/primary/src/main/res/xml/backup_rules.xml
++new file mode 100644
++index 0000000..a0b6967
++--- /dev/null
+++++ b/primary/src/main/res/xml/backup_rules.xml
++@@ -0,0 +1,9 @@
+++<?xml version="1.0" encoding="utf-8"?>
+++<!-- API 30 и ниже: тот же запрет на резервное копирование, что и в data_extraction_rules (INV-6). -->
+++<full-backup-content>
+++    <exclude domain="root" path="." />
+++    <exclude domain="file" path="." />
+++    <exclude domain="database" path="." />
+++    <exclude domain="sharedpref" path="." />
+++    <exclude domain="external" path="." />
+++</full-backup-content>
++diff --git a/primary/src/main/res/xml/data_extraction_rules.xml b/primary/src/main/res/xml/data_extraction_rules.xml
++new file mode 100644
++index 0000000..3c2b234
++--- /dev/null
+++++ b/primary/src/main/res/xml/data_extraction_rules.xml
++@@ -0,0 +1,21 @@
+++<?xml version="1.0" encoding="utf-8"?>
+++<!--
+++  Поездки, настройки и ключи остаются на устройстве (INV-6), поэтому
+++  резервное копирование и перенос выключены полностью.
+++-->
+++<data-extraction-rules>
+++    <cloud-backup>
+++        <exclude domain="root" path="." />
+++        <exclude domain="file" path="." />
+++        <exclude domain="database" path="." />
+++        <exclude domain="sharedpref" path="." />
+++        <exclude domain="external" path="." />
+++    </cloud-backup>
+++    <device-transfer>
+++        <exclude domain="root" path="." />
+++        <exclude domain="file" path="." />
+++        <exclude domain="database" path="." />
+++        <exclude domain="sharedpref" path="." />
+++        <exclude domain="external" path="." />
+++    </device-transfer>
+++</data-extraction-rules>
++diff --git a/protocol/build.gradle.kts b/protocol/build.gradle.kts
++new file mode 100644
++index 0000000..f2c4a5f
++--- /dev/null
+++++ b/protocol/build.gradle.kts
++@@ -0,0 +1,8 @@
+++plugins {
+++    id("velocompanion.kotlin.jvm")
+++}
+++
+++// Кадры, версии, кодирование и криптопримитивы приходят в s02.
+++// Модуль обязан оставаться чистым: ни Android, ни ввода-вывода, ни часов,
+++// ни логгера, ни сериализации, ни корутин (ADR-003). Это проверяет
+++// `checkProtocolPurity` из конвенции, а не ревью.
++diff --git a/settings.gradle.kts b/settings.gradle.kts
++new file mode 100644
++index 0000000..80063ce
++--- /dev/null
+++++ b/settings.gradle.kts
++@@ -0,0 +1,25 @@
+++import org.gradle.api.initialization.resolve.RepositoriesMode
+++
+++pluginManagement {
+++    // Конвенции сборки живут в отдельной включаемой сборке `build-logic`.
+++    includeBuild("build-logic")
+++    repositories {
+++        google()
+++        mavenCentral()
+++        gradlePluginPortal()
+++    }
+++}
+++
+++dependencyResolutionManagement {
+++    // Репозитории объявлены один раз здесь: модули своих не заводят.
+++    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
+++    repositories {
+++        google()
+++        mavenCentral()
+++    }
+++}
+++
+++rootProject.name = "velocompanion"
+++
+++// Ровно три модуля (ADR-001). Четвёртый вводится только новым ADR.
+++include(":protocol", ":primary", ":companion")
++
++```
++
++## Verbatim intent block of the plan
++
++```markdown<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">
++
++## Intent
++
++**Traces:** E01-REQ-01, E01-REQ-02, E01-REQ-03, E01-REQ-04, E01-REQ-05, E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09, E01-REQ-10, E01-REQ-11, E01-REQ-12, E01-REQ-13, E01-REQ-14, E01-REQ-15; E01-INV-1, E01-INV-2, INV-2
++
++**Problem:** The repository has no build at all: no wrapper, no settings, no modules, and neither `java` nor `gradle` on PATH. Every later gate (G2, G3, OKR runs) needs a green host build, and F-3 (the 9.8.1 / 9.4.1 / 2.5.0 triple) is unproven until one exists.
++
++**Approach:** Lay the ADR-001/ADR-002 shell: wrapper pinned to Gradle 9.8.1 with a verified `distributionSha256Sum`, Kotlin-DSL settings, one version catalog, three modules (`:primary`, `:companion` as apps, `:protocol` as pure JVM) fed by `build-logic` convention plugins, and empty Compose activities so `assembleDebug` yields two runnable APKs.
++
++## Boundaries & Constraints
++
++**Always:** E01-INV-1 — every build command goes through `gradlew.bat`; no bare `gradle`. E01-INV-2 — `:protocol` has no Android, I/O, clock, logger, serialization or coroutine dependency, and the build fails if such an import appears in `protocol/src/main`. AD-1 — exactly three included modules; `:primary` and `:companion` see `:protocol` only through `implementation` and never each other. AD-2 — Gradle 9.8.1, AGP 9.4.1, Kotlin/Compose plugin 2.5.0, Compose BOM 2026.12.00, toolchain and JVM target 17, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) / 29 (`:primary`); dependency versions live only in `gradle/libs.versions.toml`; `minSdk` arrives as a convention-plugin parameter.
++
++**Never:** no fourth Gradle module; no `:primary` ↔ `:companion` dependency; no `api` for `:protocol`; no ride, BLE, pairing, transport, journal or frame code (stories s02..s09); no commit, branch or push; no version substituted silently — if the pinned triple does not resolve, record the fact and stop at `partial`; no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or any runtime permission in these manifests.
++
++## I/O & Edge-Case Matrix
++
++| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
++|----|----------|--------------|---------------------------|----------------|
++| E01-REQ-01 | HAPPY_PATH | `gradlew.bat --version` on a cold cache | Gradle reports 9.8.1 and the download matches `distributionSha256Sum` | Checksum mismatch fails the download, build stops |
++| E01-REQ-02 | HAPPY_PATH | `gradlew.bat projects` | Exactly `:primary`, `:companion`, `:protocol` (plus root and `build-logic`) | Extra project means the story fails |
++| E01-REQ-03 | ERROR_CASE | Grep every `*.gradle.kts` for a version literal | Only `build-logic` holds SDK/toolchain constants; every dependency version is a catalog reference | A literal outside the catalog fails review |
++| E01-REQ-06/07/08 | HAPPY_PATH | `:companion:properties`, `:primary:properties` | `minSdk` 26 / 29, `compileSdk` and `targetSdk` 36 | Wrong floor blocks G1 |
++| E01-REQ-09 | HAPPY_PATH | `:protocol:build` and both app compiles | Toolchain and JVM target 17 everywhere | A 21-target class fails the daemon load |
++| E01-REQ-11 | ERROR_CASE | `local.properties` present, then `git status --porcelain` | Untracked, never listed | Tracked secrets fail the story |
++| E01-REQ-12 | HAPPY_PATH | `gradlew.bat assembleDebug`, no device | Two debug APKs under `primary/build/outputs/apk/debug` and `companion/build/outputs/apk/debug` | Build error blocks G1 |
++| E01-REQ-13/14/15 | ERROR_CASE | `:primary:dependencies`, `:companion:dependencies` | No cross-project app dependency; `:protocol` under `implementation` | `api` or an app-to-app edge fails review |
++| F-3 | ERROR_CASE | `gradlew.bat test` + `lint` on this machine | Both green through the wrapper | A red triple is recorded as a deviation, status `partial` |
++
++</frozen-after-approval>
++
++**Acceptance Criteria:**
++- E01-REQ-01: WHEN `gradlew.bat --version` runs, the system shall report Gradle 9.8.1 and the wrapper shall carry a non-empty `distributionSha256Sum`.
++- E01-REQ-02: WHEN `gradlew.bat projects` runs, the system shall list exactly `:primary`, `:companion` and `:protocol` as project modules.
++- E01-REQ-04: WHEN either application module is configured, the build shall apply `com.android.application` to it.
++- E01-REQ-05: WHEN `:protocol` is configured, the build shall apply `org.jetbrains.kotlin.jvm` to it.
++- E01-REQ-09: WHEN any module compiles, the build shall use a JDK 17 toolchain and JVM target 17.
++- E01-REQ-11: WHILE `local.properties`, `debug.keystore` or a `*.jks` exists, `git status --porcelain` shall not list it.
++- E01-REQ-12: WHEN `gradlew.bat assembleDebug` runs with no device attached, the build shall produce two debug APKs.
++- E01-REQ-15: WHEN either application resolves `:protocol`, the build shall expose it on the `implementation` configuration only.
++- F-3: WHEN `gradlew.bat test` and `gradlew.bat lint` run, both shall be green; a red result is recorded as a deviation instead of a silent downgrade.
++
++
++```
+diff --git a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation.md b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation.md
+index 0622b58..2b79a61 100644
+--- a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation.md
++++ b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation.md
+@@ -47,27 +47,30 @@ The repository gains the build shell every later gate needs: `gradlew`/`gradlew.
+ 
+ ## Verification
+ 
+-Gate **G1**, level **jvm** (host build, no device). Pin table (ADR-002): Gradle 9.8.1, AGP 9.4.1, Kotlin and Compose plugin 2.5.0, Compose BOM 2026.12.00, JDK toolchain 17, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) and 29 (`:primary`).
++Gate **G1**, level **jvm** (host build, no device). The gate command is `gradlew.bat check`: it is a superset of `test` and `lint` and the only command that runs `:protocol:checkProtocolPurity` (the ADR-003 purity guard) and `checkDebugAarMetadata` (the `minCompileSdk` check of every dependency). `assembleDebug`, `test` and `lint` stay listed as the individual facts behind it, not as a replacement for it.
++
++Pin table (ADR-002): Gradle 9.8.1, AGP 9.4.1, Kotlin and Compose plugin 2.5.0, Compose BOM 2026.06.01, JDK toolchain 17 resolved through the foojay toolchain resolver (`.java-version` pins 17), Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) and 29 (`:primary`). The BOM line is a recorded deviation from ADR-002's 2026.12.00: that BOM resolves Compose 1.13.x and material3 1.5.0, whose AAR metadata requires `compileSdk` 37, and 37 is deferred by the ADR (see Notes, Decision 2026-12-10).
+ 
+ | Case / ID | Input / Condition | Expected Observable Output | Check Method |
+ | --- | --- | --- | --- |
+ | E01-REQ-01, E01-REQ-12 | `gradlew.bat --version`, then `gradlew.bat assembleDebug` with no device attached | Gradle reports 9.8.1 after the first download, and two debug APKs appear | CLI through the wrapper; `distributionSha256Sum` compared with the download log |
+ | E01-REQ-02, E01-REQ-04, E01-REQ-05 | `gradlew.bat projects`, then read `settings.gradle.kts` | Exactly `:primary`, `:companion`, `:protocol`; two apps use `com.android.application`, the contract uses `org.jetbrains.kotlin.jvm` | CLI + file read |
+-| E01-REQ-03, E01-REQ-10 | Search every `build.gradle.kts` and the convention plugins for version literals | No version literal outside `gradle/libs.versions.toml`; SDK levels, toolchain and test options come from `build-logic` | CLI search |
+-| E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09 | `gradlew.bat :companion:properties`, `:primary:properties`, `:protocol:build` | `minSdk` 26 and 29, `compileSdk` and `targetSdk` 36, JDK 17 toolchain and JVM target 17 in all three modules | CLI + `lint` with zero `NewApi` errors |
+-| E01-REQ-11 | `local.properties` present, then `git status --porcelain` | `local.properties`, `*.jks` and `debug.keystore` stay untracked | git check |
++| E01-REQ-03, E01-REQ-10 | Search every `build.gradle.kts` and the convention plugins for version literals | No version literal outside `gradle/libs.versions.toml` (one documented exception: the settings-only toolchain-resolver plugin version, which cannot read the catalog); SDK levels, toolchain and test options come from `build-logic` | CLI search |
++| E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09 | `gradlew.bat :primary:assembleDebug :companion:assembleDebug`, then read `primary/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml` and the companion copy (or `aapt2 dump badging <apk>`) | `primary` merges to `<uses-sdk android:minSdkVersion="29" android:targetSdkVersion="36" />`, `companion` to `...minSdkVersion="26" android:targetSdkVersion="36"`; Kotlin classes are `major=61` (JVM 17) and `gradlew.bat -q javaToolchains` lists the Temurin 17 toolchain | CLI + merged manifest + `aapt2 dump badging` |
++| E01-REQ-11 | `local.properties` present, then `git status --porcelain` | `local.properties`, `*.jks`, `keystore.properties` and `debug.keystore` stay untracked | git check |
+ | E01-REQ-13, E01-REQ-14, E01-REQ-15 | `gradlew.bat :primary:dependencies`, `gradlew.bat :companion:dependencies` | No `project :companion` in `:primary` and none in reverse; `:protocol` sits under `implementation` | CLI |
+-| F-3 fact | `gradlew.bat test` and `gradlew.bat lint` on this machine | Both green through the wrapper; the triple resolves or the mismatch is written into the PR | CLI run |
++| F-3 fact | `gradlew.bat check`, then `gradlew.bat assembleDebug`, `test` and `lint` separately | All green through the wrapper; `check` executes `:protocol:checkProtocolPurity`; the triple resolves or the mismatch is written into the PR | CLI run |
+ 
+-Verify: on this machine `gradlew.bat assembleDebug`, `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, `gradlew.bat --version` prints 9.8.1, and a `local.properties` never appears in `git status` — that green G1 is what closes F-3.
++Verify: on this machine `gradlew.bat check` is green and runs `:protocol:checkProtocolPurity`, `gradlew.bat assembleDebug` produces two debug APKs, `gradlew.bat test` and `gradlew.bat lint` are green on their own, `gradlew.bat --version` prints 9.8.1, and a `local.properties` never appears in `git status` — that green G1 is what closes F-3.
+ 
+ **Done when**
+ 
+ - `gradlew.bat --version` prints 9.8.1 and `gradlew.bat assembleDebug` builds two debug APKs with no device.
+-- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no `NewApi` errors.
+-- The repository contains no `gradle` call without the `w`, and no version literal outside `gradle/libs.versions.toml`.
+-- `local.properties`, `debug.keystore` and `*.jks` are ignored and never staged.
+-- F-3 is recorded: the pinned triple is either green here or written up in the PR as a decision for the architect.
++- `gradlew.bat check` is green through the wrapper and actually executes `:protocol:checkProtocolPurity`; `gradlew.bat test` and `gradlew.bat lint` are green on their own, with no `NewApi` errors. The purity guard is part of G1, not a task next to it.
++- JDK 17 is reproducible off this machine: `.java-version` pins 17 and `settings.gradle.kts` applies the foojay toolchain resolver, so a clone without JDK 17 provisions it instead of failing at `jvmToolchain(17)`.
++- The repository contains no `gradle` call without the `w`, and no version literal outside `gradle/libs.versions.toml` apart from the documented settings-plugin exception.
++- `local.properties`, `debug.keystore`, `*.jks` and `keystore.properties` are ignored and never staged.
++- F-3 is recorded: the pinned triple is green here, and the two pinned-version substitutions (Compose BOM, `androidx.core`) are written into Notes as dated decisions for the architect.
+ 
+ ## References
+ 
+@@ -79,8 +82,13 @@ Verify: on this machine `gradlew.bat assembleDebug`, `gradlew.bat test` and `gra
+ 
+ ## Notes
+ 
+-- Fact: `java` and `gradle` are absent from `PATH`; JDK 17 (Temurin 17.0.19) already sits in `~/.gradle/jdks`, `JAVA_HOME` points at JBR 21.0.10, and Android platform `android-36` with build-tools 36.0.0 is installed.
++- Fact: `java` and `gradle` are absent from `PATH`; on this machine JDK 17 (Temurin 17.0.19) sits in `~/.gradle/jdks` and `JAVA_HOME` points at JBR 21.0.10, but the build no longer depends on either: `.java-version` pins 17 and the foojay resolver provisions it on a clean machine (verified on a fresh `GRADLE_USER_HOME`: JDK 17.0.21.1 was fetched from `api.foojay.io` and `:companion:assembleDebug` finished green). Android platform `android-36` with build-tools 36.0.0 is installed.
+ - Assumption: the first build downloads the 9.8.1 distribution (~130–150 MB) from `services.gradle.org` and needs network; the `distributionSha256Sum` comes from the same source and is attached to the PR.
+-- Assumption: AndroidX and `kotlinx-coroutines` versions are pinned here from the first dependency resolution; F-3 closes on a green G1 rather than on a version decision.
++- Assumption: AndroidX versions are pinned here from the first dependency resolution, and the catalog holds only what the build uses; `kotlinx-coroutines` is pinned by the story that first depends on it (s03), JUnit and `kotlin-test` are already wired as `:protocol` test dependencies for s02. F-3 closes on a green G1 rather than on a version decision.
+ - Decision: 2026-12-10 — F-3 is accepted as a limitation closed by fact: a yellow lint, a version literal or a bare `gradle` call fails this story instead of being explained away.
++- Decision: 2026-12-10 — G1 runs `gradlew.bat check`, not only `test` + `lint`. `check` is a superset and is the only entry point that executes `:protocol:checkProtocolPurity` (ADR-003, E01-INV-2) and `checkDebugAarMetadata`; the purity guard therefore sits inside the gate rather than beside it. `assembleDebug`, `test` and `lint` remain listed as its component facts.
++- Decision: 2026-12-10 — Compose BOM **2026.06.01** and `androidx.core` **1.18.0** replace ADR-002's 2026.12.00 / latest: AAR metadata of Compose 1.13.x, material3 1.5.0 and core 1.19.x declares `minCompileSdk=37`, and `compileSdk` 37 is explicitly deferred by ADR-002. 2026.06.01 is the last BOM under API 36 (Compose 1.11.4 / material3 1.4.0, `minCompileSdk` 35); the choice is a dated deviation for the architect, recorded here instead of a silent substitution.
++- Decision: 2026-12-10 — AGP 9.4.1 refuses `org.jetbrains.kotlin.android` unless both `android.builtInKotlin=false` and `android.newDsl=false` are set. That pair is what keeps KGP 2.5.0 the only Kotlin compiler in the build; AGP 9.4.1's built-in Kotlin would add KGP 2.2.10. Both options are deprecated and removed in AGP 10 — a second decision for the architect, not something a later story should discover.
++- Decision: 2026-12-10 — the catalog only holds entries the build actually uses (project rule recorded in ADR-002): the unused `kotlinx-coroutines`, `lifecycle` and `datastore` pins were dropped, and JUnit plus `kotlin-test` are wired as `:protocol` test dependencies so s02 lands tests against a ready harness.
++- Decision: 2026-12-10 — JDK 17 is reproducible from the repository, not from this machine's `~/.gradle/jdks`: `.java-version` pins 17 and `settings.gradle.kts` applies `org.gradle.toolchains.foojay-resolver-convention` 1.0.0, so a clean clone provisions the toolchain. That version is the one documented exception to "versions live only in the catalog", because settings plugins resolve before the catalog exists.
+ - Extra check beyond the criteria (high risk): rerun `gradlew.bat --stop` and then `gradlew.bat assembleDebug` from a cold daemon, so the green G1 does not depend on a warm JVM.
+diff --git a/build-logic/build.gradle.kts b/build-logic/build.gradle.kts
+new file mode 100644
+index 0000000..0b40c34
+--- /dev/null
++++ b/build-logic/build.gradle.kts
+@@ -0,0 +1,34 @@
++plugins {
++    `kotlin-dsl`
++}
++
++group = "com.velocompanion.buildlogic"
++
++// Потолок языка для этого модуля задаёт не ADR-002, а сам Gradle: `kotlin-dsl`
++// компилирует `build-logic` встроенным Kotlin (2.4.10 в Gradle 9.8.1), тогда как
++// модули проекта собираются KGP 2.5.0. Код конвенций должен оставаться в рамках
++// языка встроенного Kotlin — синтаксис, появившийся только в 2.5, здесь не
++// скомпилируется, и это ограничение, а не ошибка настройки.
++dependencies {
++    implementation(libs.android.gradle.plugin)
++    implementation(libs.kotlin.gradle.plugin)
++    implementation(libs.compose.compiler.gradle.plugin)
++}
++
++// Три конвенции ADR-002: приложение, Compose-слой и чистый JVM-модуль контракта.
++gradlePlugin {
++    plugins {
++        create("veloAndroidApp") {
++            id = "velocompanion.android.app"
++            implementationClass = "com.velocompanion.buildlogic.VeloAndroidAppPlugin"
++        }
++        create("veloAndroidCompose") {
++            id = "velocompanion.android.compose"
++            implementationClass = "com.velocompanion.buildlogic.VeloAndroidComposePlugin"
++        }
++        create("veloKotlinJvm") {
++            id = "velocompanion.kotlin.jvm"
++            implementationClass = "com.velocompanion.buildlogic.VeloKotlinJvmPlugin"
++        }
++    }
++}
+diff --git a/build-logic/settings.gradle.kts b/build-logic/settings.gradle.kts
+new file mode 100644
+index 0000000..a21adde
+--- /dev/null
++++ b/build-logic/settings.gradle.kts
+@@ -0,0 +1,25 @@
++import org.gradle.api.initialization.resolve.RepositoriesMode
++
++pluginManagement {
++    repositories {
++        google()
++        mavenCentral()
++        gradlePluginPortal()
++    }
++}
++
++dependencyResolutionManagement {
++    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
++    repositories {
++        google()
++        mavenCentral()
++    }
++    // Каталог версий один на весь репозиторий, включая эту включаемую сборку.
++    versionCatalogs {
++        create("libs") {
++            from(files("../gradle/libs.versions.toml"))
++        }
++    }
++}
++
++rootProject.name = "build-logic"
+diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/Catalog.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/Catalog.kt
+new file mode 100644
+index 0000000..9efac8e
+--- /dev/null
++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/Catalog.kt
+@@ -0,0 +1,36 @@
++package com.velocompanion.buildlogic
++
++import org.gradle.api.Project
++import org.gradle.api.artifacts.MinimalExternalModuleDependency
++import org.gradle.api.artifacts.VersionCatalogsExtension
++
++/**
++ * Доступ к каталогу версий из конвенции: единственное место, где живут версии
++ * зависимостей (ADR-002, E01-REQ-03).
++ */
++internal object Catalog {
++
++    private const val NAME: String = "libs"
++
++    fun library(project: Project, alias: String): MinimalExternalModuleDependency =
++        project.extensions.getByType(VersionCatalogsExtension::class.java)
++            .named(NAME)
++            .findLibrary(alias)
++            .orElseThrow {
++                IllegalStateException(
++                    "В gradle/libs.versions.toml нет библиотеки '$alias' — конвенция без неё не соберётся.",
++                )
++            }
++            .get()
++
++    fun version(project: Project, alias: String): String =
++        project.extensions.getByType(VersionCatalogsExtension::class.java)
++            .named(NAME)
++            .findVersion(alias)
++            .orElseThrow {
++                IllegalStateException(
++                    "В gradle/libs.versions.toml нет версии '$alias' — конвенция без неё не соберётся.",
++                )
++            }
++            .requiredVersion
++}
+diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt
+new file mode 100644
+index 0000000..3a23062
+--- /dev/null
++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt
+@@ -0,0 +1,183 @@
++package com.velocompanion.buildlogic
++
++import org.gradle.api.DefaultTask
++import org.gradle.api.GradleException
++import org.gradle.api.file.ConfigurableFileCollection
++import org.gradle.api.tasks.InputFiles
++import org.gradle.api.tasks.PathSensitive
++import org.gradle.api.tasks.PathSensitivity
++import org.gradle.api.tasks.TaskAction
++import org.gradle.work.DisableCachingByDefault
++
++/**
++ * Механическая проверка контракта `:protocol` (ADR-003, E01-INV-2).
++ *
++ * Кадр — чистая функция «байты → кадр» и «кадр → байты»: ни платформы, ни
++ * ввода-вывода, ни часов, ни случайности без инъекции, ни логов, ни
++ * сериализации, ни корутин. На пустом модуле задача проходит тривиально —
++ * смысл в том, что запрет существует раньше кода.
++ *
++ * Комментарии и строковые литералы из исходников вырезаются перед сканом:
++ * упоминание `System.currentTimeMillis(` в комментарии не должно ни падать,
++ * ни прятать настоящее нарушение рядом.
++ */
++@DisableCachingByDefault(because = "Дешёвый текстовый скан исходников")
++abstract class ProtocolPurityTask : DefaultTask() {
++
++    @get:InputFiles
++    @get:PathSensitive(PathSensitivity.RELATIVE)
++    abstract val sources: ConfigurableFileCollection
++
++    @TaskAction
++    fun scan() {
++        val violations = mutableListOf<String>()
++        sources.files.sortedBy { it.path }.filter { it.isFile }.forEach { file ->
++            stripCommentsAndStrings(file.readText()).forEachIndexed { index, line ->
++                val rule = FORBIDDEN.firstOrNull { it.containsMatchIn(line) }
++                if (rule != null) {
++                    violations += "${file.name}:${index + 1}: ${rule.pattern}"
++                }
++            }
++        }
++        if (violations.isNotEmpty()) {
++            throw GradleException(
++                buildString {
++                    appendLine(":protocol нарушает ADR-003 — платформа, ввод-вывод, часы, случайность, логгер, сериализация или корутины:")
++                    violations.forEach { appendLine("  $it") }
++                },
++            )
++        }
++    }
++
++    private companion object {
++
++        /**
++         * Таблица запретов ADR-003 в виде регулярок. Импорты ловятся по полному
++         * имени пакета, поэтому полностью квалифицированный вызов без импорта
++         * тоже виден.
++         */
++        val FORBIDDEN: List<Regex> = listOf(
++            // Платформа.
++            Regex("""\bandroid\."""),
++            Regex("""\bandroidx\."""),
++            // Ввод-вывод: файлы, сеть, каналы, сокеты.
++            Regex("""\bjava\.io\."""),
++            Regex("""\bjava\.net\."""),
++            Regex("""\bjava\.nio\.file\."""),
++            Regex("""\bjava\.nio\.channels\."""),
++            Regex("""\b(RandomAccessFile|FileInputStream|FileOutputStream|FileReader|FileWriter|Socket|ServerSocket)\b"""),
++            // Часы и время: время приходит аргументом.
++            Regex("""\bSystem\.currentTimeMillis\s*\("""),
++            Regex("""\bSystem\.nanoTime\s*\("""),
++            Regex("""\bSystemClock\."""),
++            Regex("""\bInstant\.now\s*\("""),
++            Regex("""\bjava\.time\."""),
++            Regex("""\bThread\.sleep\s*\("""),
++            // Случайность без инъекции.
++            Regex("""\bkotlin\.random\."""),
++            Regex("""\bjava\.util\.Random\b"""),
++            Regex("""\bRandom\s*\("""),
++            Regex("""\bSecureRandom\.getInstance\s*\("""),
++            Regex("""\bSecureRandom\s*\(\s*\)"""),
++            // Логирование: лог — дело приложения (AD-14).
++            Regex("""\bandroid\.util\.Log\b"""),
++            Regex("""\bjava\.util\.logging\."""),
++            Regex("""\borg\.slf4j\."""),
++            Regex("""\btimber\.log\."""),
++            // Сериализация и рефлексия.
++            Regex("""\bkotlinx\.serialization\."""),
++            Regex("""\bcom\.google\.gson\."""),
++            Regex("""\bcom\.squareup\.moshi\."""),
++            Regex("""\bkotlin\.reflect\."""),
++            // Форматирование, зависящее от локали и платформы.
++            Regex("""\bjava\.text\."""),
++            // Асинхронность: в контракте её нет.
++            Regex("""\bkotlinx\.coroutines\."""),
++            Regex("""\bsuspend\s+fun\b"""),
++        )
++
++        /**
++         * Вырезает комментарии (включая вложенные блочные, как в Kotlin) и
++         * строковые/символьные литералы, заменяя их пробелами. Переводы строк
++         * сохраняются, поэтому номера строк в отчёте совпадают с исходником.
++         */
++        fun stripCommentsAndStrings(source: String): List<String> {
++            val out = StringBuilder(source.length)
++            var index = 0
++            while (index < source.length) {
++                val ch = source[index]
++                val next = source.getOrNull(index + 1)
++                when {
++                    ch == '/' && next == '/' -> {
++                        while (index < source.length && source[index] != '\n') {
++                            out.append(' ')
++                            index++
++                        }
++                    }
++
++                    ch == '/' && next == '*' -> {
++                        var depth = 0
++                        while (index < source.length) {
++                            if (source[index] == '/' && source.getOrNull(index + 1) == '*') {
++                                depth++
++                                out.append("  ")
++                                index += 2
++                            } else if (source[index] == '*' && source.getOrNull(index + 1) == '/') {
++                                depth--
++                                out.append("  ")
++                                index += 2
++                                if (depth == 0) break
++                            } else {
++                                out.append(if (source[index] == '\n') '\n' else ' ')
++                                index++
++                            }
++                        }
++                    }
++
++                    ch == '"' && next == '"' && source.getOrNull(index + 2) == '"' -> {
++                        // Сырая строка: до закрывающих трёх кавычек.
++                        out.append("   ")
++                        index += 3
++                        while (index < source.length) {
++                            val closing = source[index] == '"' &&
++                                source.getOrNull(index + 1) == '"' &&
++                                source.getOrNull(index + 2) == '"'
++                            if (closing) {
++                                out.append("   ")
++                                index += 3
++                                break
++                            }
++                            out.append(if (source[index] == '\n') '\n' else ' ')
++                            index++
++                        }
++                    }
++
++                    ch == '"' || ch == '\'' -> {
++                        val quote = ch
++                        out.append(' ')
++                        index++
++                        while (index < source.length && source[index] != quote) {
++                            if (source[index] == '\\' && index + 1 < source.length) {
++                                out.append("  ")
++                                index += 2
++                            } else {
++                                out.append(if (source[index] == '\n') '\n' else ' ')
++                                index++
++                            }
++                        }
++                        if (index < source.length) {
++                            out.append(' ')
++                            index++
++                        }
++                    }
++
++                    else -> {
++                        out.append(ch)
++                        index++
++                    }
++                }
++            }
++            return out.toString().lines()
++        }
++    }
++}
+diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt
+new file mode 100644
+index 0000000..6c20141
+--- /dev/null
++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt
+@@ -0,0 +1,56 @@
++package com.velocompanion.buildlogic
++
++import com.android.build.api.dsl.ApplicationExtension
++import org.gradle.api.JavaVersion
++import org.gradle.api.Plugin
++import org.gradle.api.Project
++import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension
++
++/**
++ * Конвенция Android-приложения (`velocompanion.android.app`).
++ *
++ * Держит всё, что у `:primary` и `:companion` совпадает: плагины, `compileSdk`,
++ * `targetSdk`, Build-Tools, `versionCode`/`versionName`, toolchain и JVM target 17,
++ * тестовые опции. `namespace`, `applicationId` и `minSdk` приходят параметром —
++ * см. [VeloAppExtension].
++ */
++class VeloAndroidAppPlugin : Plugin<Project> {
++
++    override fun apply(project: Project) {
++        project.pluginManager.apply("com.android.application")
++        project.pluginManager.apply("org.jetbrains.kotlin.android")
++
++        val android = project.extensions.getByType(ApplicationExtension::class.java)
++        android.compileSdk = VeloBuild.SDK_LEVEL
++        android.buildToolsVersion = Catalog.version(project, "buildTools")
++        android.compileOptions.sourceCompatibility = JavaVersion.toVersion(VeloBuild.JDK_TOOLCHAIN)
++        android.compileOptions.targetCompatibility = JavaVersion.toVersion(VeloBuild.JDK_TOOLCHAIN)
++        android.testOptions.unitTests.isReturnDefaultValues = true
++        android.defaultConfig.targetSdk = VeloBuild.SDK_LEVEL
++        android.defaultConfig.versionCode = VeloBuild.VERSION_CODE
++        android.defaultConfig.versionName = VeloBuild.VERSION_NAME
++
++        // Toolchain — единственный источник JVM target: Kotlin берёт 17 из неё,
++        // отдельного `compilerOptions.jvmTarget` нет, чтобы значение не жило дважды.
++        project.extensions.getByType(KotlinAndroidProjectExtension::class.java)
++            .jvmToolchain(VeloBuild.JDK_TOOLCHAIN)
++
++        project.extensions.create("velocompanion", VeloAppExtension::class.java, android)
++
++        project.dependencies.add(
++            "implementation",
++            Catalog.library(project, "androidx-core-ktx"),
++        )
++
++        project.afterEvaluate {
++            val missing = buildList {
++                if (android.namespace == null) add("namespace")
++                if (android.defaultConfig.applicationId == null) add("applicationId")
++                if (android.defaultConfig.minSdk == null) add("minSdk")
++            }
++            check(missing.isEmpty()) {
++                "Модуль '${project.path}' не задал ${missing.joinToString()} в блоке 'velocompanion { }'."
++            }
++        }
++    }
++}
+diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidComposePlugin.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidComposePlugin.kt
+new file mode 100644
+index 0000000..85c171f
+--- /dev/null
++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidComposePlugin.kt
+@@ -0,0 +1,30 @@
++package com.velocompanion.buildlogic
++
++import com.android.build.api.dsl.ApplicationExtension
++import org.gradle.api.Plugin
++import org.gradle.api.Project
++
++/**
++ * Конвенция Compose-слоя (`velocompanion.android.compose`): компилятор Compose
++ * версионируется вместе с Kotlin, а сами библиотеки — из BOM (ADR-002).
++ *
++ * Применяется после [VeloAndroidAppPlugin]: ей нужен уже настроенный Android-модуль.
++ */
++class VeloAndroidComposePlugin : Plugin<Project> {
++
++    override fun apply(project: Project) {
++        project.pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
++
++        project.extensions.getByType(ApplicationExtension::class.java)
++            .buildFeatures.compose = true
++
++        val dependencies = project.dependencies
++        dependencies.add(
++            "implementation",
++            dependencies.platform(Catalog.library(project, "compose-bom")),
++        )
++        listOf("compose-ui", "compose-material3", "androidx-activity-compose").forEach { alias ->
++            dependencies.add("implementation", Catalog.library(project, alias))
++        }
++    }
++}
+diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAppExtension.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAppExtension.kt
+new file mode 100644
+index 0000000..bb9859c
+--- /dev/null
++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAppExtension.kt
+@@ -0,0 +1,45 @@
++package com.velocompanion.buildlogic
++
++import com.android.build.api.dsl.ApplicationExtension
++
++/**
++ * Параметры приложения, которые конвенция знать заранее не может:
++ * `namespace`, `applicationId` и `minSdk` (26 у `:companion`, 29 у `:primary` — ADR-002).
++ *
++ * Сеттеры пишут прямо в AGP DSL, поэтому значение попадает туда во время
++ * вычисления build-файла — до того, как AGP зафиксирует DSL в `afterEvaluate`.
++ * Так `minSdk` остаётся параметром конвенции, а не повтором в двух местах.
++ *
++ * ```kotlin
++ * velocompanion {
++ *     namespace = "com.velocompanion.primary"
++ *     applicationId = "com.velocompanion.primary"
++ *     minSdk = 29
++ * }
++ * ```
++ */
++open class VeloAppExtension(private val android: ApplicationExtension) {
++
++    var namespace: String?
++        get() = android.namespace
++        set(value) {
++            android.namespace = value
++        }
++
++    /**
++     * `applicationId` объявляется явно, хотя совпадает с `namespace`: это два
++     * разных контракта, и молчаливое наследование одного от другого ломает
++     * установку рядом двух приложений при первом же рефакторинге пакетов.
++     */
++    var applicationId: String?
++        get() = android.defaultConfig.applicationId
++        set(value) {
++            android.defaultConfig.applicationId = value
++        }
++
++    var minSdk: Int?
++        get() = android.defaultConfig.minSdk
++        set(value) {
++            android.defaultConfig.minSdk = value
++        }
++}
+diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt
+new file mode 100644
+index 0000000..f507d29
+--- /dev/null
++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt
+@@ -0,0 +1,26 @@
++package com.velocompanion.buildlogic
++
++/**
++ * Числа, которые по ADR-002 задаёт сборка, а не модуль.
++ *
++ * Версии зависимостей и Build-Tools живут в `gradle/libs.versions.toml`.
++ * SDK-уровни, версия JDK и версия приложений — параметры конвенции
++ * (E01-REQ-08, E01-REQ-09), поэтому у каждого из них здесь одно место.
++ */
++internal object VeloBuild {
++
++    /**
++     * `compileSdk` и `targetSdk` держатся на одном уровне осознанно (ADR-002):
++     * 36 — согласованный потолок, 37 вводится отдельным решением.
++     */
++    const val SDK_LEVEL: Int = 36
++
++    const val JDK_TOOLCHAIN: Int = 17
++
++    /**
++     * Одна версия на оба приложения: они ставятся парой, рукопожатятся по BLE
++     * и должны обновляться вместе (INV-2 — кадры версионируются, сборки тоже).
++     */
++    const val VERSION_CODE: Int = 1
++    const val VERSION_NAME: String = "0.1.0"
++}
+diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloKotlinJvmPlugin.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloKotlinJvmPlugin.kt
+new file mode 100644
+index 0000000..4c83543
+--- /dev/null
++++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloKotlinJvmPlugin.kt
+@@ -0,0 +1,40 @@
++package com.velocompanion.buildlogic
++
++import org.gradle.api.Plugin
++import org.gradle.api.Project
++import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
++
++/**
++ * Конвенция чистого Kotlin-модуля (`velocompanion.kotlin.jvm`) — это `:protocol`.
++ *
++ * Кроме toolchain 17 она вешает на `check` скан чистоты: ADR-003 запрещает
++ * контракту Android, ввод-вывод, часы, логгеры, рефлексивную сериализацию и
++ * корутины. Правило проверяется механически, а не договорённостью на ревью.
++ * Тестовая опора (JUnit + kotlin-test) объявлена здесь же: первые настоящие
++ * тесты приходят в s02, но `:protocol:test` уже готов их принять.
++ */
++class VeloKotlinJvmPlugin : Plugin<Project> {
++
++    override fun apply(project: Project) {
++        project.pluginManager.apply("org.jetbrains.kotlin.jvm")
++
++        // Toolchain — единственный источник JVM target (17), как и в приложениях.
++        project.extensions.getByType(KotlinJvmProjectExtension::class.java)
++            .jvmToolchain(VeloBuild.JDK_TOOLCHAIN)
++
++        project.dependencies.add("testImplementation", Catalog.library(project, "junit"))
++        project.dependencies.add("testImplementation", Catalog.library(project, "kotlin-test"))
++
++        val protocolSources = project.fileTree(project.layout.projectDirectory.dir("src/main"))
++        protocolSources.include("**/*.kt", "**/*.java")
++
++        val purity = project.tasks.register("checkProtocolPurity", ProtocolPurityTask::class.java)
++        purity.configure {
++            group = "verification"
++            description = "Скан :protocol на запрещённые ADR-003 импорты и вызовы."
++            sources.from(protocolSources)
++        }
++
++        project.tasks.named("check").configure { dependsOn(purity) }
++    }
++}
+diff --git a/build.gradle.kts b/build.gradle.kts
+new file mode 100644
+index 0000000..55ce2e1
+--- /dev/null
++++ b/build.gradle.kts
+@@ -0,0 +1,12 @@
++// Корневой проект ничего не собирает: общая конфигурация модулей приходит из
++// `build-logic`, а версии — из `gradle/libs.versions.toml`.
++//
++// Блок ниже — только для IDE: он даёт Android Studio единый classpath плагинов
++// и type-safe accessors в каталоге версий, но ничего не применяет. Включённые
++// модули получают плагины из `build-logic`, а не отсюда (F-12).
++plugins {
++    alias(libs.plugins.android.application) apply false
++    alias(libs.plugins.kotlin.android) apply false
++    alias(libs.plugins.kotlin.jvm) apply false
++    alias(libs.plugins.kotlin.compose) apply false
++}
+diff --git a/companion/build.gradle.kts b/companion/build.gradle.kts
+new file mode 100644
+index 0000000..85088ba
+--- /dev/null
++++ b/companion/build.gradle.kts
+@@ -0,0 +1,15 @@
++plugins {
++    id("velocompanion.android.app")
++    id("velocompanion.android.compose")
++}
++
++velocompanion {
++    namespace = "com.velocompanion.companion"
++    applicationId = "com.velocompanion.companion"
++    minSdk = 26
++}
++
++dependencies {
++    // Контракт виден только через implementation (E01-REQ-15).
++    implementation(project(":protocol"))
++}
+diff --git a/companion/src/main/AndroidManifest.xml b/companion/src/main/AndroidManifest.xml
+new file mode 100644
+index 0000000..a266795
+--- /dev/null
++++ b/companion/src/main/AndroidManifest.xml
+@@ -0,0 +1,37 @@
++<?xml version="1.0" encoding="utf-8"?>
++<manifest xmlns:android="http://schemas.android.com/apk/res/android"
++    xmlns:tools="http://schemas.android.com/tools">
++
++    <!--
++      Пустая оболочка `companion`: только запускаемая activity.
++      Связка, карта и зона уведомлений объявляют истории s05..s09, не эта.
++
++      INV-6 держится одним механизмом: android:allowBackup="false" выключает
++      резервное копирование целиком. dataExtractionRules/fullBackupContent не
++      дублируются — их исключения избыточны при запрете бэкапа, а настоящая
++      политика выгрузки появится вместе с настройками (s09). Предупреждение
++      lint о паре правил подавлено осознанно, а не по недосмотру.
++
++      Тема тёмная намеренно: `companion` висит на руле под солнцем, тёмный фон
++      даёт меньше блика и меньше расхода OLED, а читаемость держится на
++      контрасте текста (INV-10). Настоящая тема (VelocompanionTheme) — в E02.
++    -->
++    <application
++        android:allowBackup="false"
++        android:icon="@drawable/ic_launcher"
++        android:label="@string/app_name"
++        android:supportsRtl="true"
++        android:theme="@android:style/Theme.Material.NoActionBar"
++        tools:ignore="DataExtractionRules">
++
++        <activity
++            android:name=".ui.CompanionActivity"
++            android:exported="true">
++            <intent-filter>
++                <action android:name="android.intent.action.MAIN" />
++                <category android:name="android.intent.category.LAUNCHER" />
++            </intent-filter>
++        </activity>
++    </application>
++
++</manifest>
+diff --git a/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt b/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
+new file mode 100644
+index 0000000..57f8ee5
+--- /dev/null
++++ b/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
+@@ -0,0 +1,37 @@
++package com.velocompanion.companion.ui
++
++import android.os.Bundle
++import androidx.activity.ComponentActivity
++import androidx.activity.compose.setContent
++import androidx.compose.foundation.layout.Box
++import androidx.compose.foundation.layout.fillMaxSize
++import androidx.compose.material3.MaterialTheme
++import androidx.compose.material3.Surface
++import androidx.compose.material3.Text
++import androidx.compose.ui.Alignment
++import androidx.compose.ui.Modifier
++import androidx.compose.ui.res.stringResource
++import com.velocompanion.companion.R
++
++/**
++ * Оболочка `companion` — экран на руле.
++ *
++ * На этой истории экран только доказывает, что приложение собирается и
++ * запускается: связка, карта и зона уведомлений приходят в s05..s09.
++ * Текст берётся из ресурсов, а не из кода: строки локализуются с первого дня.
++ */
++class CompanionActivity : ComponentActivity() {
++
++    override fun onCreate(savedInstanceState: Bundle?) {
++        super.onCreate(savedInstanceState)
++        setContent {
++            MaterialTheme {
++                Surface(modifier = Modifier.fillMaxSize()) {
++                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
++                        Text(text = stringResource(R.string.shell_placeholder))
++                    }
++                }
++            }
++        }
++    }
++}
+diff --git a/companion/src/main/res/drawable/ic_launcher.xml b/companion/src/main/res/drawable/ic_launcher.xml
+new file mode 100644
+index 0000000..5978937
+--- /dev/null
++++ b/companion/src/main/res/drawable/ic_launcher.xml
+@@ -0,0 +1,15 @@
++<?xml version="1.0" encoding="utf-8"?>
++<!-- Заглушка иконки `companion`: осознанно временная, брендинг придёт с UX-историей. -->
++<vector xmlns:android="http://schemas.android.com/apk/res/android"
++    android:width="108dp"
++    android:height="108dp"
++    android:viewportWidth="108"
++    android:viewportHeight="108">
++
++    <path
++        android:fillColor="#0D47A1"
++        android:pathData="M0,0 L108,0 L108,108 L0,108 Z" />
++    <path
++        android:fillColor="#FFFFFF"
++        android:pathData="M34,34 L48,74 L54,74 L68,34 L60,34 L51,62 L42,34 Z" />
++</vector>
+diff --git a/companion/src/main/res/values/strings.xml b/companion/src/main/res/values/strings.xml
+new file mode 100644
+index 0000000..277df02
+--- /dev/null
++++ b/companion/src/main/res/values/strings.xml
+@@ -0,0 +1,6 @@
++<?xml version="1.0" encoding="utf-8"?>
++<resources>
++    <string name="app_name">Velocompanion companion</string>
++    <!-- Заглушка экрана-оболочки; настоящие строки поездки приходят с E02. -->
++    <string name="shell_placeholder">companion</string>
++</resources>
+diff --git a/gradle.properties b/gradle.properties
+new file mode 100644
+index 0000000..77f6746
+--- /dev/null
++++ b/gradle.properties
+@@ -0,0 +1,21 @@
++# Сборка идёт только через wrapper (E01-INV-1); bare `gradle` не используется.
++org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8
++org.gradle.parallel=true
++org.gradle.caching=true
++
++# AndroidX обязателен для Compose.
++android.useAndroidX=true
++
++# AGP 9 по умолчанию включает встроенную поддержку Kotlin и новый DSL, которые
++# несовместимы с org.jetbrains.kotlin.android. ADR-002 выбрал именно KGP: один
++# источник версии Kotlin (2.5.0) для всех трёх модулей, включая :protocol на
++# org.jetbrains.kotlin.jvm. Встроенная поддержка AGP 9.4.1 несёт KGP 2.2.10,
++# то есть второй компилятор в сборке, поэтому она выключена вместе с новым DSL.
++android.builtInKotlin=false
++android.newDsl=false
++
++kotlin.code.style=official
++
++# Компиляция всегда toolchain'ом 17, чем бы ни был запущен демон (здесь JBR 21).
++# JDK 17 ищется автоопределением Gradle; при необходимости путь задаётся
++# локально через -Porg.gradle.java.installations.paths, а не в этом файле.
+diff --git a/gradle/libs.versions.toml b/gradle/libs.versions.toml
+new file mode 100644
+index 0000000..6e25861
+--- /dev/null
++++ b/gradle/libs.versions.toml
+@@ -0,0 +1,42 @@
++# Единственное место версий в репозитории (ADR-002, E01-REQ-03).
++# Любая зависимость модуля ссылается сюда; литералов версий в *.gradle.kts нет.
++# Каталог правит только та история, которая объявляет зависимость: записи,
++# которых никто не использует, здесь не живут (ADR-002).
++
++[versions]
++agp = "9.4.1"
++kotlin = "2.5.0"
++# Build-Tools — тоже версия, поэтому живёт здесь, а не в build-logic (ADR-002).
++buildTools = "36.0.0"
++# Не 2026.12.00: Compose 1.13.x/material3 1.5.0 требуют compileSdk 37,
++# а ADR-002 держит compileSdk 36. 2026.06.01 — последний BOM под API 36.
++composeBom = "2026.06.01"
++# 1.19.x требует compileSdk 37; 1.18.0 — последний core под API 36.
++androidxCore = "1.18.0"
++activityCompose = "1.13.0"
++junit = "4.13.2"
++
++[libraries]
++# Плагины, которые нужны самой `build-logic` на её classpath.
++android-gradle-plugin = { module = "com.android.tools.build:gradle", version.ref = "agp" }
++kotlin-gradle-plugin = { module = "org.jetbrains.kotlin:kotlin-gradle-plugin", version.ref = "kotlin" }
++compose-compiler-gradle-plugin = { module = "org.jetbrains.kotlin:compose-compiler-gradle-plugin", version.ref = "kotlin" }
++
++# AndroidX вне Compose BOM — версии пинит первая история (E01).
++androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "androidxCore" }
++androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
++
++# Compose: версии приходят из BOM.
++compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
++compose-ui = { module = "androidx.compose.ui:ui" }
++compose-material3 = { module = "androidx.compose.material3:material3" }
++
++# Тестовая опора `:protocol` для s02: кодек проверяется на JVM без устройств.
++junit = { module = "junit:junit", version.ref = "junit" }
++kotlin-test = { module = "org.jetbrains.kotlin:kotlin-test", version.ref = "kotlin" }
++
++[plugins]
++android-application = { id = "com.android.application", version.ref = "agp" }
++kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
++kotlin-jvm = { id = "org.jetbrains.kotlin.jvm", version.ref = "kotlin" }
++kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
+diff --git a/gradle/wrapper/gradle-wrapper.jar b/gradle/wrapper/gradle-wrapper.jar
+new file mode 100644
+index 0000000..9fa7f28
+Binary files /dev/null and b/gradle/wrapper/gradle-wrapper.jar differ
+diff --git a/gradle/wrapper/gradle-wrapper.properties b/gradle/wrapper/gradle-wrapper.properties
+new file mode 100644
+index 0000000..a4818a2
+--- /dev/null
++++ b/gradle/wrapper/gradle-wrapper.properties
+@@ -0,0 +1,10 @@
++distributionBase=GRADLE_USER_HOME
++distributionPath=wrapper/dists
++distributionUrl=https\://services.gradle.org/distributions/gradle-9.8.1-bin.zip
++distributionSha256Sum=dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f
++networkTimeout=10000
++retries=0
++retryBackOffMs=500
++validateDistributionUrl=true
++zipStoreBase=GRADLE_USER_HOME
++zipStorePath=wrapper/dists
+diff --git a/gradlew b/gradlew
+new file mode 100644
+index 0000000..249efbb
+--- /dev/null
++++ b/gradlew
+@@ -0,0 +1,248 @@
++#!/bin/sh
++
++#
++# Copyright © 2015 the original authors.
++#
++# Licensed under the Apache License, Version 2.0 (the "License");
++# you may not use this file except in compliance with the License.
++# You may obtain a copy of the License at
++#
++#      https://www.apache.org/licenses/LICENSE-2.0
++#
++# Unless required by applicable law or agreed to in writing, software
++# distributed under the License is distributed on an "AS IS" BASIS,
++# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
++# See the License for the specific language governing permissions and
++# limitations under the License.
++#
++# SPDX-License-Identifier: Apache-2.0
++#
++
++##############################################################################
++#
++#   gradlew start up script for POSIX generated by Gradle.
++#
++#   Important for running:
++#
++#   (1) You need a POSIX-compliant shell to run this script. If your /bin/sh is
++#       noncompliant, but you have some other compliant shell such as ksh or
++#       bash, then to run this script, type that shell name before the whole
++#       command line, like:
++#
++#           ksh gradlew
++#
++#       Busybox and similar reduced shells will NOT work, because this script
++#       requires all of these POSIX shell features:
++#         * functions;
++#         * expansions «$var», «${var}», «${var:-default}», «${var+SET}»,
++#           «${var#prefix}», «${var%suffix}», and «$( cmd )»;
++#         * compound commands having a testable exit status, especially «case»;
++#         * various built-in commands including «command», «set», and «ulimit».
++#
++#   Important for patching:
++#
++#   (2) This script targets any POSIX shell, so it avoids extensions provided
++#       by Bash, Ksh, etc; in particular arrays are avoided.
++#
++#       The "traditional" practice of packing multiple parameters into a
++#       space-separated string is a well documented source of bugs and security
++#       problems, so this is (mostly) avoided, by progressively accumulating
++#       options in "$@", and eventually passing that to Java.
++#
++#       Where the inherited environment variables (DEFAULT_JVM_OPTS, JAVA_OPTS,
++#       and GRADLE_OPTS) rely on word-splitting, this is performed explicitly;
++#       see the in-line comments for details.
++#
++#       There are tweaks for specific operating systems such as AIX, CygWin,
++#       Darwin, MinGW, and NonStop.
++#
++#   (3) This script is generated from the Groovy template
++#       https://github.com/gradle/gradle/blob/3d91ce3b8caaf77ad09f381f43615b715b53f72c/platforms/jvm/plugins-application/src/main/resources/org/gradle/api/internal/plugins/unixStartScript.txt
++#       within the Gradle project.
++#
++#       You can find Gradle at https://github.com/gradle/gradle/.
++#
++##############################################################################
++
++# Attempt to set APP_HOME
++
++# Resolve links: $0 may be a link
++app_path=$0
++
++# Need this for daisy-chained symlinks.
++while
++    APP_HOME=${app_path%"${app_path##*/}"}  # leaves a trailing /; empty if no leading path
++    [ -h "$app_path" ]
++do
++    ls=$( ls -ld "$app_path" )
++    link=${ls#*' -> '}
++    case $link in             #(
++      /*)   app_path=$link ;; #(
++      *)    app_path=$APP_HOME$link ;;
++    esac
++done
++
++# This is normally unused
++# shellcheck disable=SC2034
++APP_BASE_NAME=${0##*/}
++# Discard cd standard output in case $CDPATH is set (https://github.com/gradle/gradle/issues/25036)
++APP_HOME=$( cd -P "${APP_HOME:-./}" > /dev/null && printf '%s\n' "$PWD" ) || exit
++
++# Use the maximum available, or set MAX_FD != -1 to use that value.
++MAX_FD=maximum
++
++warn () {
++    echo "$*"
++} >&2
++
++die () {
++    echo
++    echo "$*"
++    echo
++    exit 1
++} >&2
++
++# OS specific support (must be 'true' or 'false').
++cygwin=false
++msys=false
++darwin=false
++nonstop=false
++case "$( uname )" in                #(
++  CYGWIN* )         cygwin=true  ;; #(
++  Darwin* )         darwin=true  ;; #(
++  MSYS* | MINGW* )  msys=true    ;; #(
++  NONSTOP* )        nonstop=true ;;
++esac
++
++
++
++# Determine the Java command to use to start the JVM.
++if [ -n "$JAVA_HOME" ] ; then
++    if [ -x "$JAVA_HOME/jre/sh/java" ] ; then
++        # IBM's JDK on AIX uses strange locations for the executables
++        JAVACMD=$JAVA_HOME/jre/sh/java
++    else
++        JAVACMD=$JAVA_HOME/bin/java
++    fi
++    if [ ! -x "$JAVACMD" ] ; then
++        die "ERROR: JAVA_HOME is set to an invalid directory: $JAVA_HOME
++
++Please set the JAVA_HOME variable in your environment to match the
++location of your Java installation."
++    fi
++else
++    JAVACMD=java
++    if ! command -v java >/dev/null 2>&1
++    then
++        die "ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.
++
++Please set the JAVA_HOME variable in your environment to match the
++location of your Java installation."
++    fi
++fi
++
++# Increase the maximum file descriptors if we can.
++if ! "$cygwin" && ! "$darwin" && ! "$nonstop" ; then
++    case $MAX_FD in #(
++      max*)
++        # In POSIX sh, ulimit -H is undefined. That's why the result is checked to see if it worked.
++        # shellcheck disable=SC2039,SC3045
++        MAX_FD=$( ulimit -H -n ) ||
++            warn "Could not query maximum file descriptor limit"
++    esac
++    case $MAX_FD in  #(
++      '' | soft) :;; #(
++      *)
++        # In POSIX sh, ulimit -n is undefined. That's why the result is checked to see if it worked.
++        # shellcheck disable=SC2039,SC3045
++        ulimit -n "$MAX_FD" ||
++            warn "Could not set maximum file descriptor limit to $MAX_FD"
++    esac
++fi
++
++# Collect all arguments for the java command, stacking in reverse order:
++#   * args from the command line
++#   * the main class name
++#   * -classpath
++#   * -D...appname settings
++#   * --module-path (only if needed)
++#   * DEFAULT_JVM_OPTS, JAVA_OPTS, and GRADLE_OPTS environment variables.
++
++# For Cygwin or MSYS, switch paths to Windows format before running java
++if "$cygwin" || "$msys" ; then
++    APP_HOME=$( cygpath --path --mixed "$APP_HOME" )
++
++    JAVACMD=$( cygpath --unix "$JAVACMD" )
++
++    # Now convert the arguments - kludge to limit ourselves to /bin/sh
++    for arg do
++        if
++            case $arg in                                #(
++              -*)   false ;;                            # don't mess with options #(
++              /?*)  t=${arg#/} t=/${t%%/*}              # looks like a POSIX filepath
++                    [ -e "$t" ] ;;                      #(
++              *)    false ;;
++            esac
++        then
++            arg=$( cygpath --path --ignore --mixed "$arg" )
++        fi
++        # Roll the args list around exactly as many times as the number of
++        # args, so each arg winds up back in the position where it started, but
++        # possibly modified.
++        #
++        # NB: a `for` loop captures its iteration list before it begins, so
++        # changing the positional parameters here affects neither the number of
++        # iterations, nor the values presented in `arg`.
++        shift                   # remove old arg
++        set -- "$@" "$arg"      # push replacement arg
++    done
++fi
++
++
++# Add default JVM options here. You can also use JAVA_OPTS and GRADLE_OPTS to pass JVM options to this script.
++DEFAULT_JVM_OPTS='"-Xmx64m" "-Xms64m"'
++
++# Collect all arguments for the java command:
++#   * DEFAULT_JVM_OPTS, JAVA_OPTS, and optsEnvironmentVar are not allowed to contain shell fragments,
++#     and any embedded shellness will be escaped.
++#   * For example: A user cannot expect ${Hostname} to be expanded, as it is an environment variable and will be
++#     treated as '${Hostname}' itself on the command line.
++
++set -- \
++        "-Dorg.gradle.appname=$APP_BASE_NAME" \
++        -jar "$APP_HOME/gradle/wrapper/gradle-wrapper.jar" \
++        "$@"
++
++# Stop when "xargs" is not available.
++if ! command -v xargs >/dev/null 2>&1
++then
++    die "xargs is not available"
++fi
++
++# Use "xargs" to parse quoted args.
++#
++# With -n1 it outputs one arg per line, with the quotes and backslashes removed.
++#
++# In Bash we could simply go:
++#
++#   readarray ARGS < <( xargs -n1 <<<"$var" ) &&
++#   set -- "${ARGS[@]}" "$@"
++#
++# but POSIX shell has neither arrays nor command substitution, so instead we
++# post-process each arg (as a line of input to sed) to backslash-escape any
++# character that might be a shell metacharacter, then use eval to reverse
++# that process (while maintaining the separation between arguments), and wrap
++# the whole thing up as a single "set" statement.
++#
++# This will of course break if any of these variables contains a newline or
++# an unmatched quote.
++#
++
++eval "set -- $(
++        printf '%s\n' "$DEFAULT_JVM_OPTS $JAVA_OPTS $GRADLE_OPTS" |
++        xargs -n1 |
++        sed ' s~[^-[:alnum:]+,./:=@_]~\\&~g; ' |
++        tr '\n' ' '
++    )" '"$@"'
++
++exec "$JAVACMD" "$@"
+diff --git a/gradlew.bat b/gradlew.bat
+new file mode 100644
+index 0000000..3185a43
+--- /dev/null
++++ b/gradlew.bat
+@@ -0,0 +1,112 @@
++@rem
++@rem Copyright 2015 the original author or authors.
++@rem
++@rem Licensed under the Apache License, Version 2.0 (the "License");
++@rem you may not use this file except in compliance with the License.
++@rem You may obtain a copy of the License at
++@rem
++@rem      https://www.apache.org/licenses/LICENSE-2.0
++@rem
++@rem Unless required by applicable law or agreed to in writing, software
++@rem distributed under the License is distributed on an "AS IS" BASIS,
++@rem WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
++@rem See the License for the specific language governing permissions and
++@rem limitations under the License.
++@rem
++@rem SPDX-License-Identifier: Apache-2.0
++@rem
++
++@if "%DEBUG%"=="" @echo off
++@rem ##########################################################################
++@rem
++@rem  gradlew startup script for Windows
++@rem
++@rem ##########################################################################
++
++@rem Set local scope for the variables, and ensure extensions are enabled
++setlocal EnableExtensions
++
++@rem Catch executions from older scripts and ensure they exit cleanly.
++@rem This can be removed once we can be reasonably confident that few people
++@rem will be migrating directly to this new wrapper.
++goto afterSafetyNet
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
++goto exitWithErrorLevel
++:afterSafetyNet
++
++set DIRNAME=%~dp0
++if "%DIRNAME%"=="" set DIRNAME=.
++@rem This is normally unused
++set APP_BASE_NAME=%~n0
++set APP_HOME=%DIRNAME%
++
++@rem Resolve any "." and ".." in APP_HOME to make it shorter.
++for %%i in ("%APP_HOME%") do set APP_HOME=%%~fi
++
++@rem Add default JVM options here. You can also use JAVA_OPTS and GRADLE_OPTS to pass JVM options to this script.
++set DEFAULT_JVM_OPTS="-Xmx64m" "-Xms64m"
++
++@rem Find java.exe
++if defined JAVA_HOME goto findJavaFromJavaHome
++
++set JAVA_EXE=java.exe
++%JAVA_EXE% -version >NUL 2>&1
++if %ERRORLEVEL% equ 0 goto execute
++
++1>&2 echo.
++1>&2 echo ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.
++1>&2 echo.
++1>&2 echo Please set the JAVA_HOME variable in your environment to match the
++1>&2 echo location of your Java installation.
++
++"%COMSPEC%" /c exit 1
++goto exitWithErrorLevel
++
++:findJavaFromJavaHome
++set JAVA_HOME=%JAVA_HOME:"=%
++set JAVA_EXE=%JAVA_HOME%/bin/java.exe
++
++if exist "%JAVA_EXE%" goto execute
++
++1>&2 echo.
++1>&2 echo ERROR: JAVA_HOME is set to an invalid directory: %JAVA_HOME%
++1>&2 echo.
++1>&2 echo Please set the JAVA_HOME variable in your environment to match the
++1>&2 echo location of your Java installation.
++
++"%COMSPEC%" /c exit 1
++goto exitWithErrorLevel
++
++:execute
++@rem Setup the command line
++
++
++
++@rem Execute gradlew
++@rem endlocal doesn't take effect until after the line is parsed and variables are expanded
++@rem which allows us to clear the local environment before executing the java command
++endlocal & "%JAVA_EXE%" %DEFAULT_JVM_OPTS% %JAVA_OPTS% %GRADLE_OPTS% "-Dorg.gradle.appname=%APP_BASE_NAME%" -jar "%APP_HOME%\gradle\wrapper\gradle-wrapper.jar" %* & call :exitWithErrorLevel & goto exitWithErrorLevel
++
++@rem This label must not be changed. We rely on old scripts being able to jump to this point.
++:exitWithErrorLevel
++@rem Use "%COMSPEC%" /c exit to allow operators to work properly in scripts
++"%COMSPEC%" /c exit %ERRORLEVEL%
+diff --git a/primary/build.gradle.kts b/primary/build.gradle.kts
+new file mode 100644
+index 0000000..3b11ad8
+--- /dev/null
++++ b/primary/build.gradle.kts
+@@ -0,0 +1,15 @@
++plugins {
++    id("velocompanion.android.app")
++    id("velocompanion.android.compose")
++}
++
++velocompanion {
++    namespace = "com.velocompanion.primary"
++    applicationId = "com.velocompanion.primary"
++    minSdk = 29
++}
++
++dependencies {
++    // Контракт виден только через implementation (E01-REQ-15).
++    implementation(project(":protocol"))
++}
+diff --git a/primary/src/main/AndroidManifest.xml b/primary/src/main/AndroidManifest.xml
+new file mode 100644
+index 0000000..0a2cc45
+--- /dev/null
++++ b/primary/src/main/AndroidManifest.xml
+@@ -0,0 +1,36 @@
++<?xml version="1.0" encoding="utf-8"?>
++<manifest xmlns:android="http://schemas.android.com/apk/res/android"
++    xmlns:tools="http://schemas.android.com/tools">
++
++    <!--
++      Пустая оболочка `primary`: только запускаемая activity.
++      Сервисы, разрешения и BLE объявляют истории s04..s09, не эта.
++
++      INV-6 держится одним механизмом: android:allowBackup="false" выключает
++      резервное копирование целиком. dataExtractionRules/fullBackupContent не
++      дублируются — их исключения избыточны при запрете бэкапа, а настоящая
++      политика выгрузки появится вместе с настройками (s09). Предупреждение
++      lint о паре правил подавлено осознанно, а не по недосмотру.
++
++      Тема светлая: `primary` живёт в кармане, на экран смотрят в тени.
++      Настоящая тема (VelocompanionTheme) приходит с E02.
++    -->
++    <application
++        android:allowBackup="false"
++        android:icon="@drawable/ic_launcher"
++        android:label="@string/app_name"
++        android:supportsRtl="true"
++        android:theme="@android:style/Theme.Material.Light.NoActionBar"
++        tools:ignore="DataExtractionRules">
++
++        <activity
++            android:name=".ui.PrimaryActivity"
++            android:exported="true">
++            <intent-filter>
++                <action android:name="android.intent.action.MAIN" />
++                <category android:name="android.intent.category.LAUNCHER" />
++            </intent-filter>
++        </activity>
++    </application>
++
++</manifest>
+diff --git a/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt b/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
+new file mode 100644
+index 0000000..39b1ad4
+--- /dev/null
++++ b/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
+@@ -0,0 +1,37 @@
++package com.velocompanion.primary.ui
++
++import android.os.Bundle
++import androidx.activity.ComponentActivity
++import androidx.activity.compose.setContent
++import androidx.compose.foundation.layout.Box
++import androidx.compose.foundation.layout.fillMaxSize
++import androidx.compose.material3.MaterialTheme
++import androidx.compose.material3.Surface
++import androidx.compose.material3.Text
++import androidx.compose.ui.Alignment
++import androidx.compose.ui.Modifier
++import androidx.compose.ui.res.stringResource
++import com.velocompanion.primary.R
++
++/**
++ * Оболочка `primary` — телефон в кармане.
++ *
++ * На этой истории экран только доказывает, что приложение собирается и
++ * запускается: поездка, связь, уведомления и журнал приходят в s02..s09.
++ * Текст берётся из ресурсов, а не из кода: строки локализуются с первого дня.
++ */
++class PrimaryActivity : ComponentActivity() {
++
++    override fun onCreate(savedInstanceState: Bundle?) {
++        super.onCreate(savedInstanceState)
++        setContent {
++            MaterialTheme {
++                Surface(modifier = Modifier.fillMaxSize()) {
++                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
++                        Text(text = stringResource(R.string.shell_placeholder))
++                    }
++                }
++            }
++        }
++    }
++}
+diff --git a/primary/src/main/res/drawable/ic_launcher.xml b/primary/src/main/res/drawable/ic_launcher.xml
+new file mode 100644
+index 0000000..f0f9690
+--- /dev/null
++++ b/primary/src/main/res/drawable/ic_launcher.xml
+@@ -0,0 +1,15 @@
++<?xml version="1.0" encoding="utf-8"?>
++<!-- Заглушка иконки `primary`: осознанно временная, брендинг придёт с UX-историей. -->
++<vector xmlns:android="http://schemas.android.com/apk/res/android"
++    android:width="108dp"
++    android:height="108dp"
++    android:viewportWidth="108"
++    android:viewportHeight="108">
++
++    <path
++        android:fillColor="#1B5E20"
++        android:pathData="M0,0 L108,0 L108,108 L0,108 Z" />
++    <path
++        android:fillColor="#FFFFFF"
++        android:pathData="M34,34 L48,74 L54,74 L68,34 L60,34 L51,62 L42,34 Z" />
++</vector>
+diff --git a/primary/src/main/res/values/strings.xml b/primary/src/main/res/values/strings.xml
+new file mode 100644
+index 0000000..e652ee3
+--- /dev/null
++++ b/primary/src/main/res/values/strings.xml
+@@ -0,0 +1,6 @@
++<?xml version="1.0" encoding="utf-8"?>
++<resources>
++    <string name="app_name">Velocompanion primary</string>
++    <!-- Заглушка экрана-оболочки; настоящие строки поездки приходят с E02. -->
++    <string name="shell_placeholder">primary</string>
++</resources>
+diff --git a/protocol/build.gradle.kts b/protocol/build.gradle.kts
+new file mode 100644
+index 0000000..f2c4a5f
+--- /dev/null
++++ b/protocol/build.gradle.kts
+@@ -0,0 +1,8 @@
++plugins {
++    id("velocompanion.kotlin.jvm")
++}
++
++// Кадры, версии, кодирование и криптопримитивы приходят в s02.
++// Модуль обязан оставаться чистым: ни Android, ни ввода-вывода, ни часов,
++// ни логгера, ни сериализации, ни корутин (ADR-003). Это проверяет
++// `checkProtocolPurity` из конвенции, а не ревью.
+diff --git a/settings.gradle.kts b/settings.gradle.kts
+new file mode 100644
+index 0000000..06ffdfd
+--- /dev/null
++++ b/settings.gradle.kts
+@@ -0,0 +1,33 @@
++import org.gradle.api.initialization.resolve.RepositoriesMode
++
++pluginManagement {
++    // Конвенции сборки живут в отдельной включаемой сборке `build-logic`.
++    includeBuild("build-logic")
++    repositories {
++        google()
++        mavenCentral()
++        gradlePluginPortal()
++    }
++}
++
++// Резолвер toolchain'ов (F-1): JDK 17 больше не «найдётся, если он есть в
++// ~/.gradle/jdks» — если нужного JDK на машине нет, Gradle скачает его сам.
++// Версия плагина — единственный литерал вне `gradle/libs.versions.toml`:
++// settings-плагины резолвятся до каталога версий и прочитать его не могут.
++plugins {
++    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
++}
++
++dependencyResolutionManagement {
++    // Репозитории объявлены один раз здесь: модули своих не заводят.
++    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
++    repositories {
++        google()
++        mavenCentral()
++    }
++}
++
++rootProject.name = "velocompanion"
++
++// Ровно три модуля (ADR-001). Четвёртый вводится только новым ADR.
++include(":protocol", ":primary", ":companion")
+
+```
+
+## Verbatim intent block of the plan
+
+```markdown<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">
+
+## Intent
+
+**Traces:** E01-REQ-01, E01-REQ-02, E01-REQ-03, E01-REQ-04, E01-REQ-05, E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09, E01-REQ-10, E01-REQ-11, E01-REQ-12, E01-REQ-13, E01-REQ-14, E01-REQ-15; E01-INV-1, E01-INV-2, INV-2
+
+**Problem:** The repository has no build at all: no wrapper, no settings, no modules, and neither `java` nor `gradle` on PATH. Every later gate (G2, G3, OKR runs) needs a green host build, and F-3 (the 9.8.1 / 9.4.1 / 2.5.0 triple) is unproven until one exists.
+
+**Approach:** Lay the ADR-001/ADR-002 shell: wrapper pinned to Gradle 9.8.1 with a verified `distributionSha256Sum`, Kotlin-DSL settings, one version catalog, three modules (`:primary`, `:companion` as apps, `:protocol` as pure JVM) fed by `build-logic` convention plugins, and empty Compose activities so `assembleDebug` yields two runnable APKs.
+
+## Boundaries & Constraints
+
+**Always:** E01-INV-1 — every build command goes through `gradlew.bat`; no bare `gradle`. E01-INV-2 — `:protocol` has no Android, I/O, clock, logger, serialization or coroutine dependency, and the build fails if such an import appears in `protocol/src/main`. AD-1 — exactly three included modules; `:primary` and `:companion` see `:protocol` only through `implementation` and never each other. AD-2 — Gradle 9.8.1, AGP 9.4.1, Kotlin/Compose plugin 2.5.0, Compose BOM 2026.12.00, toolchain and JVM target 17, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) / 29 (`:primary`); dependency versions live only in `gradle/libs.versions.toml`; `minSdk` arrives as a convention-plugin parameter.
+
+**Never:** no fourth Gradle module; no `:primary` ↔ `:companion` dependency; no `api` for `:protocol`; no ride, BLE, pairing, transport, journal or frame code (stories s02..s09); no commit, branch or push; no version substituted silently — if the pinned triple does not resolve, record the fact and stop at `partial`; no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or any runtime permission in these manifests.
+
+## I/O & Edge-Case Matrix
+
+| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
+|----|----------|--------------|---------------------------|----------------|
+| E01-REQ-01 | HAPPY_PATH | `gradlew.bat --version` on a cold cache | Gradle reports 9.8.1 and the download matches `distributionSha256Sum` | Checksum mismatch fails the download, build stops |
+| E01-REQ-02 | HAPPY_PATH | `gradlew.bat projects` | Exactly `:primary`, `:companion`, `:protocol` (plus root and `build-logic`) | Extra project means the story fails |
+| E01-REQ-03 | ERROR_CASE | Grep every `*.gradle.kts` for a version literal | Only `build-logic` holds SDK/toolchain constants; every dependency version is a catalog reference | A literal outside the catalog fails review |
+| E01-REQ-06/07/08 | HAPPY_PATH | `:companion:properties`, `:primary:properties` | `minSdk` 26 / 29, `compileSdk` and `targetSdk` 36 | Wrong floor blocks G1 |
+| E01-REQ-09 | HAPPY_PATH | `:protocol:build` and both app compiles | Toolchain and JVM target 17 everywhere | A 21-target class fails the daemon load |
+| E01-REQ-11 | ERROR_CASE | `local.properties` present, then `git status --porcelain` | Untracked, never listed | Tracked secrets fail the story |
+| E01-REQ-12 | HAPPY_PATH | `gradlew.bat assembleDebug`, no device | Two debug APKs under `primary/build/outputs/apk/debug` and `companion/build/outputs/apk/debug` | Build error blocks G1 |
+| E01-REQ-13/14/15 | ERROR_CASE | `:primary:dependencies`, `:companion:dependencies` | No cross-project app dependency; `:protocol` under `implementation` | `api` or an app-to-app edge fails review |
+| F-3 | ERROR_CASE | `gradlew.bat test` + `lint` on this machine | Both green through the wrapper | A red triple is recorded as a deviation, status `partial` |
+
+</frozen-after-approval>
+
+**Acceptance Criteria:**
+- E01-REQ-01: WHEN `gradlew.bat --version` runs, the system shall report Gradle 9.8.1 and the wrapper shall carry a non-empty `distributionSha256Sum`.
+- E01-REQ-02: WHEN `gradlew.bat projects` runs, the system shall list exactly `:primary`, `:companion` and `:protocol` as project modules.
+- E01-REQ-04: WHEN either application module is configured, the build shall apply `com.android.application` to it.
+- E01-REQ-05: WHEN `:protocol` is configured, the build shall apply `org.jetbrains.kotlin.jvm` to it.
+- E01-REQ-09: WHEN any module compiles, the build shall use a JDK 17 toolchain and JVM target 17.
+- E01-REQ-11: WHILE `local.properties`, `debug.keystore` or a `*.jks` exists, `git status --porcelain` shall not list it.
+- E01-REQ-12: WHEN `gradlew.bat assembleDebug` runs with no device attached, the build shall produce two debug APKs.
+- E01-REQ-15: WHEN either application resolves `:protocol`, the build shall expose it on the `implementation` configuration only.
+- F-3: WHEN `gradlew.bat check` runs, it shall be green and shall execute `:protocol:checkProtocolPurity`; `test` and `lint` shall be green on their own, and a red result is recorded as a deviation instead of a silent downgrade.
+
+
+```
diff --git a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation.md b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation.md
index 0622b58..4982ade 100644
--- a/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation.md
+++ b/_bmad-output/initiative-velocompanion/tickets/epic-e01-link-and-session/tickets/story-e01-s01-foundation.md
@@ -47,27 +47,30 @@ The repository gains the build shell every later gate needs: `gradlew`/`gradlew.
 
 ## Verification
 
-Gate **G1**, level **jvm** (host build, no device). Pin table (ADR-002): Gradle 9.8.1, AGP 9.4.1, Kotlin and Compose plugin 2.5.0, Compose BOM 2026.12.00, JDK toolchain 17, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) and 29 (`:primary`).
+Gate **G1**, level **jvm** (host build, no device). The gate command is `gradlew.bat check`: it is a superset of `test` and `lint` and the only command that runs `:protocol:checkProtocolPurity` (the ADR-003 purity guard) and `checkDebugAarMetadata` (the `minCompileSdk` check of every dependency). `assembleDebug`, `test` and `lint` stay listed as the individual facts behind it, not as a replacement for it.
+
+Pin table (ADR-002): Gradle 9.8.1, AGP 9.4.1, Kotlin and Compose plugin 2.5.0, Compose BOM 2026.06.01, JDK toolchain 17 pinned by `jvmToolchain(17)` in the convention and provisioned through the foojay toolchain resolver (`.java-version` is only a hint for local version managers, not a build input), Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) and 29 (`:primary`). The BOM line is a recorded deviation from ADR-002's 2026.12.00: that BOM resolves Compose 1.13.x and material3 1.5.0, whose AAR metadata requires `compileSdk` 37, and 37 is deferred by the ADR (see Notes, Decision 2026-12-10).
 
 | Case / ID | Input / Condition | Expected Observable Output | Check Method |
 | --- | --- | --- | --- |
 | E01-REQ-01, E01-REQ-12 | `gradlew.bat --version`, then `gradlew.bat assembleDebug` with no device attached | Gradle reports 9.8.1 after the first download, and two debug APKs appear | CLI through the wrapper; `distributionSha256Sum` compared with the download log |
 | E01-REQ-02, E01-REQ-04, E01-REQ-05 | `gradlew.bat projects`, then read `settings.gradle.kts` | Exactly `:primary`, `:companion`, `:protocol`; two apps use `com.android.application`, the contract uses `org.jetbrains.kotlin.jvm` | CLI + file read |
-| E01-REQ-03, E01-REQ-10 | Search every `build.gradle.kts` and the convention plugins for version literals | No version literal outside `gradle/libs.versions.toml`; SDK levels, toolchain and test options come from `build-logic` | CLI search |
-| E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09 | `gradlew.bat :companion:properties`, `:primary:properties`, `:protocol:build` | `minSdk` 26 and 29, `compileSdk` and `targetSdk` 36, JDK 17 toolchain and JVM target 17 in all three modules | CLI + `lint` with zero `NewApi` errors |
-| E01-REQ-11 | `local.properties` present, then `git status --porcelain` | `local.properties`, `*.jks` and `debug.keystore` stay untracked | git check |
+| E01-REQ-03, E01-REQ-10 | Search every `build.gradle.kts` and the convention plugins for version literals | No version literal outside `gradle/libs.versions.toml` (one documented exception: the settings-only toolchain-resolver plugin version, which cannot read the catalog); SDK levels, toolchain and test options come from `build-logic` | CLI search |
+| E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09 | `gradlew.bat :primary:assembleDebug :companion:assembleDebug`, then read `primary/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml` and the companion copy (or `aapt2 dump badging <apk>`) | `primary` merges to `<uses-sdk android:minSdkVersion="29" android:targetSdkVersion="36" />`, `companion` to `...minSdkVersion="26" android:targetSdkVersion="36"`; Kotlin classes are `major=61` (JVM 17) and `gradlew.bat -q javaToolchains` lists the Temurin 17 toolchain | CLI + merged manifest + `aapt2 dump badging` |
+| E01-REQ-11 | `local.properties` present, then `git status --porcelain` | `local.properties`, `*.jks`, `keystore.properties` and `debug.keystore` stay untracked | git check |
 | E01-REQ-13, E01-REQ-14, E01-REQ-15 | `gradlew.bat :primary:dependencies`, `gradlew.bat :companion:dependencies` | No `project :companion` in `:primary` and none in reverse; `:protocol` sits under `implementation` | CLI |
-| F-3 fact | `gradlew.bat test` and `gradlew.bat lint` on this machine | Both green through the wrapper; the triple resolves or the mismatch is written into the PR | CLI run |
+| F-3 fact | `gradlew.bat check`, then `gradlew.bat assembleDebug`, `test` and `lint` separately | All green through the wrapper; `check` executes `:protocol:checkProtocolPurity`; the triple resolves or the mismatch is written into the PR | CLI run |
 
-Verify: on this machine `gradlew.bat assembleDebug`, `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, `gradlew.bat --version` prints 9.8.1, and a `local.properties` never appears in `git status` — that green G1 is what closes F-3.
+Verify: on this machine `gradlew.bat check` is green and runs `:protocol:checkProtocolPurity`, `gradlew.bat assembleDebug` produces two debug APKs, `gradlew.bat test` and `gradlew.bat lint` are green on their own, `gradlew.bat --version` prints 9.8.1, and a `local.properties` never appears in `git status` — that green G1 is what closes F-3.
 
 **Done when**
 
 - `gradlew.bat --version` prints 9.8.1 and `gradlew.bat assembleDebug` builds two debug APKs with no device.
-- `gradlew.bat test` and `gradlew.bat lint` are green through the wrapper, with no `NewApi` errors.
-- The repository contains no `gradle` call without the `w`, and no version literal outside `gradle/libs.versions.toml`.
-- `local.properties`, `debug.keystore` and `*.jks` are ignored and never staged.
-- F-3 is recorded: the pinned triple is either green here or written up in the PR as a decision for the architect.
+- `gradlew.bat check` is green through the wrapper and actually executes `:protocol:checkProtocolPurity`; `gradlew.bat test` and `gradlew.bat lint` are green on their own, with no `NewApi` errors. The purity guard is part of G1, not a task next to it.
+- JDK 17 is reproducible off this machine: the pin is `jvmToolchain(17)` in the convention plugin, and `settings.gradle.kts` applies the foojay toolchain resolver, so a clone without JDK 17 provisions it instead of failing at `jvmToolchain(17)`. `.java-version` only tells jenv/asdf/mise which JDK shell tooling should use — Gradle does not read it, and editing it changes nothing in the build.
+- The repository contains no `gradle` call without the `w`, and no version literal outside `gradle/libs.versions.toml` apart from the documented settings-plugin exception.
+- `local.properties`, `debug.keystore`, `*.jks` and `keystore.properties` are ignored and never staged.
+- F-3 is recorded: the pinned triple is green here, and the two pinned-version substitutions (Compose BOM, `androidx.core`) are written into Notes as dated decisions for the architect.
 
 ## References
 
@@ -79,8 +82,13 @@ Verify: on this machine `gradlew.bat assembleDebug`, `gradlew.bat test` and `gra
 
 ## Notes
 
-- Fact: `java` and `gradle` are absent from `PATH`; JDK 17 (Temurin 17.0.19) already sits in `~/.gradle/jdks`, `JAVA_HOME` points at JBR 21.0.10, and Android platform `android-36` with build-tools 36.0.0 is installed.
+- Fact: `java` and `gradle` are absent from `PATH`; on this machine JDK 17 (Temurin 17.0.19) sits in `~/.gradle/jdks` and `JAVA_HOME` points at JBR 21.0.10, but the build no longer depends on either: the pin is `jvmToolchain(17)` in the convention plugin and the foojay resolver provisions the JDK on a clean machine (verified on a fresh `GRADLE_USER_HOME`: JDK 17.0.21.1 was fetched from `api.foojay.io` and `:companion:assembleDebug` finished green). `.java-version` is a hint for jenv/asdf/mise only — Gradle never reads it, and changing it does not change the build. Android platform `android-36` with build-tools 36.0.0 is installed.
 - Assumption: the first build downloads the 9.8.1 distribution (~130–150 MB) from `services.gradle.org` and needs network; the `distributionSha256Sum` comes from the same source and is attached to the PR.
-- Assumption: AndroidX and `kotlinx-coroutines` versions are pinned here from the first dependency resolution; F-3 closes on a green G1 rather than on a version decision.
+- Assumption: AndroidX versions are pinned here from the first dependency resolution, and the catalog holds only what the build uses; `kotlinx-coroutines` is pinned by the story that first depends on it (s03), JUnit and `kotlin-test` are already wired as `:protocol` test dependencies for s02. F-3 closes on a green G1 rather than on a version decision.
 - Decision: 2026-12-10 — F-3 is accepted as a limitation closed by fact: a yellow lint, a version literal or a bare `gradle` call fails this story instead of being explained away.
+- Decision: 2026-12-10 — G1 runs `gradlew.bat check`, not only `test` + `lint`. `check` is a superset and is the only entry point that executes `:protocol:checkProtocolPurity` (ADR-003, E01-INV-2) and `checkDebugAarMetadata`; the purity guard therefore sits inside the gate rather than beside it. `assembleDebug`, `test` and `lint` remain listed as its component facts.
+- Decision: 2026-12-10 — Compose BOM **2026.06.01** and `androidx.core` **1.18.0** replace ADR-002's 2026.12.00 / latest: AAR metadata of Compose 1.13.x, material3 1.5.0 and core 1.19.x declares `minCompileSdk=37`, and `compileSdk` 37 is explicitly deferred by ADR-002. 2026.06.01 is the **newest BOM whose AAR metadata was actually checked against `compileSdk` 36** (Compose 1.11.4 / material3 1.4.0, `minCompileSdk` 35); the BOMs between it and 2026.12.00 (2026.08.00, 2026.09.00, 2026.11.01) were not checked, so this is the newest verified one, not the newest existing one. The choice is a dated deviation for the architect, recorded here instead of a silent substitution.
+- Decision: 2026-12-10 — AGP 9.4.1 refuses `org.jetbrains.kotlin.android` unless both `android.builtInKotlin=false` and `android.newDsl=false` are set. That pair is what keeps KGP 2.5.0 the only Kotlin compiler in the build; AGP 9.4.1's built-in Kotlin would add KGP 2.2.10. Both options are deprecated and removed in AGP 10 — a second decision for the architect, not something a later story should discover.
+- Decision: 2026-12-10 — the catalog only holds entries the build actually uses (project rule recorded in ADR-002): the unused `kotlinx-coroutines`, `lifecycle` and `datastore` pins were dropped, and JUnit plus `kotlin-test` are wired as `:protocol` test dependencies so s02 lands tests against a ready harness.
+- Decision: 2026-12-10 — JDK 17 is reproducible from the repository, not from this machine's `~/.gradle/jdks`: the pin is `jvmToolchain(17)` in `build-logic`, and `settings.gradle.kts` applies `org.gradle.toolchains.foojay-resolver-convention` 1.0.0, so a clean clone provisions the toolchain. `.java-version` is only a hint for jenv/asdf/mise; Gradle does not read it and it carries no build meaning. That plugin version is the one documented exception to "versions live only in the catalog", because settings plugins resolve before the catalog exists.
 - Extra check beyond the criteria (high risk): rerun `gradlew.bat --stop` and then `gradlew.bat assembleDebug` from a cold daemon, so the green G1 does not depend on a warm JVM.
diff --git a/build-logic/build.gradle.kts b/build-logic/build.gradle.kts
new file mode 100644
index 0000000..0b40c34
--- /dev/null
+++ b/build-logic/build.gradle.kts
@@ -0,0 +1,34 @@
+plugins {
+    `kotlin-dsl`
+}
+
+group = "com.velocompanion.buildlogic"
+
+// Потолок языка для этого модуля задаёт не ADR-002, а сам Gradle: `kotlin-dsl`
+// компилирует `build-logic` встроенным Kotlin (2.4.10 в Gradle 9.8.1), тогда как
+// модули проекта собираются KGP 2.5.0. Код конвенций должен оставаться в рамках
+// языка встроенного Kotlin — синтаксис, появившийся только в 2.5, здесь не
+// скомпилируется, и это ограничение, а не ошибка настройки.
+dependencies {
+    implementation(libs.android.gradle.plugin)
+    implementation(libs.kotlin.gradle.plugin)
+    implementation(libs.compose.compiler.gradle.plugin)
+}
+
+// Три конвенции ADR-002: приложение, Compose-слой и чистый JVM-модуль контракта.
+gradlePlugin {
+    plugins {
+        create("veloAndroidApp") {
+            id = "velocompanion.android.app"
+            implementationClass = "com.velocompanion.buildlogic.VeloAndroidAppPlugin"
+        }
+        create("veloAndroidCompose") {
+            id = "velocompanion.android.compose"
+            implementationClass = "com.velocompanion.buildlogic.VeloAndroidComposePlugin"
+        }
+        create("veloKotlinJvm") {
+            id = "velocompanion.kotlin.jvm"
+            implementationClass = "com.velocompanion.buildlogic.VeloKotlinJvmPlugin"
+        }
+    }
+}
diff --git a/build-logic/settings.gradle.kts b/build-logic/settings.gradle.kts
new file mode 100644
index 0000000..a21adde
--- /dev/null
+++ b/build-logic/settings.gradle.kts
@@ -0,0 +1,25 @@
+import org.gradle.api.initialization.resolve.RepositoriesMode
+
+pluginManagement {
+    repositories {
+        google()
+        mavenCentral()
+        gradlePluginPortal()
+    }
+}
+
+dependencyResolutionManagement {
+    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
+    repositories {
+        google()
+        mavenCentral()
+    }
+    // Каталог версий один на весь репозиторий, включая эту включаемую сборку.
+    versionCatalogs {
+        create("libs") {
+            from(files("../gradle/libs.versions.toml"))
+        }
+    }
+}
+
+rootProject.name = "build-logic"
diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/Catalog.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/Catalog.kt
new file mode 100644
index 0000000..9efac8e
--- /dev/null
+++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/Catalog.kt
@@ -0,0 +1,36 @@
+package com.velocompanion.buildlogic
+
+import org.gradle.api.Project
+import org.gradle.api.artifacts.MinimalExternalModuleDependency
+import org.gradle.api.artifacts.VersionCatalogsExtension
+
+/**
+ * Доступ к каталогу версий из конвенции: единственное место, где живут версии
+ * зависимостей (ADR-002, E01-REQ-03).
+ */
+internal object Catalog {
+
+    private const val NAME: String = "libs"
+
+    fun library(project: Project, alias: String): MinimalExternalModuleDependency =
+        project.extensions.getByType(VersionCatalogsExtension::class.java)
+            .named(NAME)
+            .findLibrary(alias)
+            .orElseThrow {
+                IllegalStateException(
+                    "В gradle/libs.versions.toml нет библиотеки '$alias' — конвенция без неё не соберётся.",
+                )
+            }
+            .get()
+
+    fun version(project: Project, alias: String): String =
+        project.extensions.getByType(VersionCatalogsExtension::class.java)
+            .named(NAME)
+            .findVersion(alias)
+            .orElseThrow {
+                IllegalStateException(
+                    "В gradle/libs.versions.toml нет версии '$alias' — конвенция без неё не соберётся.",
+                )
+            }
+            .requiredVersion
+}
diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt
new file mode 100644
index 0000000..6f3e535
--- /dev/null
+++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/ProtocolPurityTask.kt
@@ -0,0 +1,265 @@
+package com.velocompanion.buildlogic
+
+import org.gradle.api.DefaultTask
+import org.gradle.api.GradleException
+import org.gradle.api.file.ConfigurableFileCollection
+import org.gradle.api.tasks.InputFiles
+import org.gradle.api.tasks.PathSensitive
+import org.gradle.api.tasks.PathSensitivity
+import org.gradle.api.tasks.TaskAction
+import org.gradle.work.DisableCachingByDefault
+
+/**
+ * Механическая проверка контракта `:protocol` (ADR-003, E01-INV-2).
+ *
+ * Кадр — чистая функция «байты → кадр» и «кадр → байты»: ни платформы, ни
+ * ввода-вывода, ни часов, ни случайности без инъекции, ни логов, ни
+ * сериализации, ни корутин. На пустом модуле задача проходит тривиально —
+ * смысл в том, что запрет существует раньше кода.
+ *
+ * Комментарии и строковые литералы из исходников вырезаются перед сканом:
+ * упоминание `System.currentTimeMillis(` в комментарии не должно ни падать,
+ * ни прятать настоящее нарушение рядом. При этом тело интерполяции
+ * (`"${...}"` и `$ident`) сохраняется в тексте — оно исполняется, значит
+ * подчиняется тем же правилам, что и обычный код.
+ */
+@DisableCachingByDefault(because = "Дешёвый текстовый скан исходников")
+abstract class ProtocolPurityTask : DefaultTask() {
+
+    @get:InputFiles
+    @get:PathSensitive(PathSensitivity.RELATIVE)
+    abstract val sources: ConfigurableFileCollection
+
+    @TaskAction
+    fun scan() {
+        val violations = mutableListOf<String>()
+        sources.files.sortedBy { it.path }.filter { it.isFile }.forEach { file ->
+            stripCommentsAndStrings(file.readText()).forEachIndexed { index, line ->
+                val rule = FORBIDDEN.firstOrNull { it.containsMatchIn(line) }
+                if (rule != null) {
+                    violations += "${file.name}:${index + 1}: ${rule.pattern}"
+                }
+            }
+        }
+        if (violations.isNotEmpty()) {
+            throw GradleException(
+                buildString {
+                    appendLine(":protocol нарушает ADR-003 — платформа, ввод-вывод, часы, случайность, логгер, сериализация или корутины:")
+                    violations.forEach { appendLine("  $it") }
+                },
+            )
+        }
+    }
+
+    private companion object {
+
+        /**
+         * Таблица запретов ADR-003 в виде регулярок. Импорты ловятся по полному
+         * имени пакета, поэтому полностью квалифицированный вызов без импорта
+         * тоже виден. Ссылки на методы (`System::currentTimeMillis`) ловятся
+         * отдельно: у них нет скобки вызова.
+         */
+        val FORBIDDEN: List<Regex> = listOf(
+            // Платформа.
+            Regex("""\bandroid\."""),
+            Regex("""\bandroidx\."""),
+            // Ввод-вывод: файлы, сеть, каналы, сокеты.
+            Regex("""\bjava\.io\."""),
+            Regex("""\bjava\.net\."""),
+            Regex("""\bjava\.nio\.file\."""),
+            Regex("""\bjava\.nio\.channels\."""),
+            Regex("""\b(RandomAccessFile|FileInputStream|FileOutputStream|FileReader|FileWriter|Socket|ServerSocket)\b"""),
+            // Часы и время: время приходит аргументом.
+            Regex("""\bSystem\.currentTimeMillis\s*\("""),
+            Regex("""\bSystem\.nanoTime\s*\("""),
+            Regex("""::\s*currentTimeMillis\b"""),
+            Regex("""::\s*nanoTime\b"""),
+            Regex("""\bSystemClock\."""),
+            Regex("""\bInstant\.now\s*\("""),
+            Regex("""\bjava\.time\."""),
+            Regex("""\bThread\.sleep\s*\("""),
+            // Случайность без инъекции.
+            Regex("""\bkotlin\.random\."""),
+            Regex("""\bjava\.util\.Random\b"""),
+            Regex("""\bRandom\s*\("""),
+            Regex("""\bSecureRandom\.getInstance\s*\("""),
+            Regex("""\bSecureRandom\s*\(\s*\)"""),
+            // Логирование: лог — дело приложения (AD-14).
+            Regex("""\bandroid\.util\.Log\b"""),
+            Regex("""\bjava\.util\.logging\."""),
+            Regex("""\borg\.slf4j\."""),
+            Regex("""\btimber\.log\."""),
+            // Сериализация и рефлексия.
+            Regex("""\bkotlinx\.serialization\."""),
+            Regex("""\bcom\.google\.gson\."""),
+            Regex("""\bcom\.squareup\.moshi\."""),
+            Regex("""\bkotlin\.reflect\."""),
+            // Форматирование, зависящее от локали и платформы.
+            Regex("""\bjava\.text\."""),
+            // Асинхронность: в контракте её нет.
+            Regex("""\bkotlinx\.coroutines\."""),
+            Regex("""\bsuspend\s+fun\b"""),
+        )
+
+        /**
+         * Вырезает комментарии (включая вложенные блочные, как в Kotlin) и
+         * строковые/символьные литералы, но сохраняет тела интерполяций:
+         * `"${System.currentTimeMillis()}"` — это вызов часов, а не текст.
+         * Переводы строк сохраняются, поэтому номера строк в отчёте совпадают
+         * с исходником.
+         */
+        fun stripCommentsAndStrings(source: String): List<String> {
+            val lines = mutableListOf<String>()
+            val current = StringBuilder()
+
+            fun flushLine() {
+                lines += current.toString()
+                current.clear()
+            }
+
+            fun appendInterpolationBody(body: String) {
+                body.forEach { ch ->
+                    if (ch == '\n') flushLine() else current.append(ch)
+                }
+            }
+
+            var index = 0
+            while (index < source.length) {
+                when {
+                    source[index] == '\n' -> {
+                        flushLine()
+                        index++
+                    }
+
+                    source[index] == '/' && source.getOrNull(index + 1) == '/' -> {
+                        while (index < source.length && source[index] != '\n') index++
+                    }
+
+                    source[index] == '/' && source.getOrNull(index + 1) == '*' -> {
+                        var depth = 0
+                        while (index < source.length) {
+                            when {
+                                source[index] == '/' && source.getOrNull(index + 1) == '*' -> {
+                                    depth++
+                                    index += 2
+                                }
+
+                                source[index] == '*' && source.getOrNull(index + 1) == '/' -> {
+                                    depth--
+                                    index += 2
+                                    if (depth == 0) break
+                                }
+
+                                else -> {
+                                    if (source[index] == '\n') flushLine()
+                                    index++
+                                }
+                            }
+                        }
+                    }
+
+                    source.startsWith("\"\"\"", index) -> {
+                        index += 3
+                        while (index < source.length) {
+                            when {
+                                source.startsWith("\"\"\"", index) -> {
+                                    index += 3
+                                    break
+                                }
+
+                                source[index] == '$' && source.getOrNull(index + 1) == '{' -> {
+                                    val (next, body) = interpolation(source, index)
+                                    appendInterpolationBody(body)
+                                    index = next
+                                }
+
+                                else -> {
+                                    if (source[index] == '\n') flushLine()
+                                    index++
+                                }
+                            }
+                        }
+                    }
+
+                    source[index] == '"' -> {
+                        index++
+                        while (index < source.length && source[index] != '"') {
+                            when {
+                                source[index] == '\\' -> index += 2
+
+                                source[index] == '\n' -> {
+                                    flushLine()
+                                    index++
+                                }
+
+                                source[index] == '$' && source.getOrNull(index + 1) == '{' -> {
+                                    val (next, body) = interpolation(source, index)
+                                    appendInterpolationBody(body)
+                                    index = next
+                                }
+
+                                source[index] == '$' && source.getOrNull(index + 1).isIdentifierStart() -> {
+                                    index++
+                                    val start = index
+                                    while (index < source.length && source[index].isIdentifierPart()) index++
+                                    current.append(' ').append(source, start, index)
+                                }
+
+                                else -> index++
+                            }
+                        }
+                        if (index < source.length) index++
+                    }
+
+                    source[index] == '\'' -> {
+                        index++
+                        while (index < source.length && source[index] != '\'') {
+                            index += if (source[index] == '\\') 2 else 1
+                        }
+                        if (index < source.length) index++
+                    }
+
+                    else -> {
+                        current.append(source[index])
+                        index++
+                    }
+                }
+            }
+            if (current.isNotEmpty()) flushLine()
+            return lines
+        }
+
+        /** Тело `${...}` без вырезания: границы ищутся по балансу скобок. */
+        fun interpolation(source: String, start: Int): Pair<Int, String> {
+            var index = start + 2
+            var depth = 1
+            val body = StringBuilder()
+            while (index < source.length) {
+                when (source[index]) {
+                    '{' -> {
+                        depth++
+                        body.append('{')
+                        index++
+                    }
+
+                    '}' -> {
+                        depth--
+                        index++
+                        if (depth == 0) break
+                        body.append('}')
+                    }
+
+                    else -> {
+                        body.append(source[index])
+                        index++
+                    }
+                }
+            }
+            return index to body.toString()
+        }
+
+        fun Char?.isIdentifierStart(): Boolean = this != null && (this == '_' || this.isLetter())
+
+        fun Char.isIdentifierPart(): Boolean = this == '_' || this.isLetterOrDigit()
+    }
+}
diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt
new file mode 100644
index 0000000..6c20141
--- /dev/null
+++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidAppPlugin.kt
@@ -0,0 +1,56 @@
+package com.velocompanion.buildlogic
+
+import com.android.build.api.dsl.ApplicationExtension
+import org.gradle.api.JavaVersion
+import org.gradle.api.Plugin
+import org.gradle.api.Project
+import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension
+
+/**
+ * Конвенция Android-приложения (`velocompanion.android.app`).
+ *
+ * Держит всё, что у `:primary` и `:companion` совпадает: плагины, `compileSdk`,
+ * `targetSdk`, Build-Tools, `versionCode`/`versionName`, toolchain и JVM target 17,
+ * тестовые опции. `namespace`, `applicationId` и `minSdk` приходят параметром —
+ * см. [VeloAppExtension].
+ */
+class VeloAndroidAppPlugin : Plugin<Project> {
+
+    override fun apply(project: Project) {
+        project.pluginManager.apply("com.android.application")
+        project.pluginManager.apply("org.jetbrains.kotlin.android")
+
+        val android = project.extensions.getByType(ApplicationExtension::class.java)
+        android.compileSdk = VeloBuild.SDK_LEVEL
+        android.buildToolsVersion = Catalog.version(project, "buildTools")
+        android.compileOptions.sourceCompatibility = JavaVersion.toVersion(VeloBuild.JDK_TOOLCHAIN)
+        android.compileOptions.targetCompatibility = JavaVersion.toVersion(VeloBuild.JDK_TOOLCHAIN)
+        android.testOptions.unitTests.isReturnDefaultValues = true
+        android.defaultConfig.targetSdk = VeloBuild.SDK_LEVEL
+        android.defaultConfig.versionCode = VeloBuild.VERSION_CODE
+        android.defaultConfig.versionName = VeloBuild.VERSION_NAME
+
+        // Toolchain — единственный источник JVM target: Kotlin берёт 17 из неё,
+        // отдельного `compilerOptions.jvmTarget` нет, чтобы значение не жило дважды.
+        project.extensions.getByType(KotlinAndroidProjectExtension::class.java)
+            .jvmToolchain(VeloBuild.JDK_TOOLCHAIN)
+
+        project.extensions.create("velocompanion", VeloAppExtension::class.java, android)
+
+        project.dependencies.add(
+            "implementation",
+            Catalog.library(project, "androidx-core-ktx"),
+        )
+
+        project.afterEvaluate {
+            val missing = buildList {
+                if (android.namespace == null) add("namespace")
+                if (android.defaultConfig.applicationId == null) add("applicationId")
+                if (android.defaultConfig.minSdk == null) add("minSdk")
+            }
+            check(missing.isEmpty()) {
+                "Модуль '${project.path}' не задал ${missing.joinToString()} в блоке 'velocompanion { }'."
+            }
+        }
+    }
+}
diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidComposePlugin.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidComposePlugin.kt
new file mode 100644
index 0000000..85c171f
--- /dev/null
+++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAndroidComposePlugin.kt
@@ -0,0 +1,30 @@
+package com.velocompanion.buildlogic
+
+import com.android.build.api.dsl.ApplicationExtension
+import org.gradle.api.Plugin
+import org.gradle.api.Project
+
+/**
+ * Конвенция Compose-слоя (`velocompanion.android.compose`): компилятор Compose
+ * версионируется вместе с Kotlin, а сами библиотеки — из BOM (ADR-002).
+ *
+ * Применяется после [VeloAndroidAppPlugin]: ей нужен уже настроенный Android-модуль.
+ */
+class VeloAndroidComposePlugin : Plugin<Project> {
+
+    override fun apply(project: Project) {
+        project.pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
+
+        project.extensions.getByType(ApplicationExtension::class.java)
+            .buildFeatures.compose = true
+
+        val dependencies = project.dependencies
+        dependencies.add(
+            "implementation",
+            dependencies.platform(Catalog.library(project, "compose-bom")),
+        )
+        listOf("compose-ui", "compose-material3", "androidx-activity-compose").forEach { alias ->
+            dependencies.add("implementation", Catalog.library(project, alias))
+        }
+    }
+}
diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAppExtension.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAppExtension.kt
new file mode 100644
index 0000000..bb9859c
--- /dev/null
+++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloAppExtension.kt
@@ -0,0 +1,45 @@
+package com.velocompanion.buildlogic
+
+import com.android.build.api.dsl.ApplicationExtension
+
+/**
+ * Параметры приложения, которые конвенция знать заранее не может:
+ * `namespace`, `applicationId` и `minSdk` (26 у `:companion`, 29 у `:primary` — ADR-002).
+ *
+ * Сеттеры пишут прямо в AGP DSL, поэтому значение попадает туда во время
+ * вычисления build-файла — до того, как AGP зафиксирует DSL в `afterEvaluate`.
+ * Так `minSdk` остаётся параметром конвенции, а не повтором в двух местах.
+ *
+ * ```kotlin
+ * velocompanion {
+ *     namespace = "com.velocompanion.primary"
+ *     applicationId = "com.velocompanion.primary"
+ *     minSdk = 29
+ * }
+ * ```
+ */
+open class VeloAppExtension(private val android: ApplicationExtension) {
+
+    var namespace: String?
+        get() = android.namespace
+        set(value) {
+            android.namespace = value
+        }
+
+    /**
+     * `applicationId` объявляется явно, хотя совпадает с `namespace`: это два
+     * разных контракта, и молчаливое наследование одного от другого ломает
+     * установку рядом двух приложений при первом же рефакторинге пакетов.
+     */
+    var applicationId: String?
+        get() = android.defaultConfig.applicationId
+        set(value) {
+            android.defaultConfig.applicationId = value
+        }
+
+    var minSdk: Int?
+        get() = android.defaultConfig.minSdk
+        set(value) {
+            android.defaultConfig.minSdk = value
+        }
+}
diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt
new file mode 100644
index 0000000..f507d29
--- /dev/null
+++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt
@@ -0,0 +1,26 @@
+package com.velocompanion.buildlogic
+
+/**
+ * Числа, которые по ADR-002 задаёт сборка, а не модуль.
+ *
+ * Версии зависимостей и Build-Tools живут в `gradle/libs.versions.toml`.
+ * SDK-уровни, версия JDK и версия приложений — параметры конвенции
+ * (E01-REQ-08, E01-REQ-09), поэтому у каждого из них здесь одно место.
+ */
+internal object VeloBuild {
+
+    /**
+     * `compileSdk` и `targetSdk` держатся на одном уровне осознанно (ADR-002):
+     * 36 — согласованный потолок, 37 вводится отдельным решением.
+     */
+    const val SDK_LEVEL: Int = 36
+
+    const val JDK_TOOLCHAIN: Int = 17
+
+    /**
+     * Одна версия на оба приложения: они ставятся парой, рукопожатятся по BLE
+     * и должны обновляться вместе (INV-2 — кадры версионируются, сборки тоже).
+     */
+    const val VERSION_CODE: Int = 1
+    const val VERSION_NAME: String = "0.1.0"
+}
diff --git a/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloKotlinJvmPlugin.kt b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloKotlinJvmPlugin.kt
new file mode 100644
index 0000000..4c83543
--- /dev/null
+++ b/build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloKotlinJvmPlugin.kt
@@ -0,0 +1,40 @@
+package com.velocompanion.buildlogic
+
+import org.gradle.api.Plugin
+import org.gradle.api.Project
+import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
+
+/**
+ * Конвенция чистого Kotlin-модуля (`velocompanion.kotlin.jvm`) — это `:protocol`.
+ *
+ * Кроме toolchain 17 она вешает на `check` скан чистоты: ADR-003 запрещает
+ * контракту Android, ввод-вывод, часы, логгеры, рефлексивную сериализацию и
+ * корутины. Правило проверяется механически, а не договорённостью на ревью.
+ * Тестовая опора (JUnit + kotlin-test) объявлена здесь же: первые настоящие
+ * тесты приходят в s02, но `:protocol:test` уже готов их принять.
+ */
+class VeloKotlinJvmPlugin : Plugin<Project> {
+
+    override fun apply(project: Project) {
+        project.pluginManager.apply("org.jetbrains.kotlin.jvm")
+
+        // Toolchain — единственный источник JVM target (17), как и в приложениях.
+        project.extensions.getByType(KotlinJvmProjectExtension::class.java)
+            .jvmToolchain(VeloBuild.JDK_TOOLCHAIN)
+
+        project.dependencies.add("testImplementation", Catalog.library(project, "junit"))
+        project.dependencies.add("testImplementation", Catalog.library(project, "kotlin-test"))
+
+        val protocolSources = project.fileTree(project.layout.projectDirectory.dir("src/main"))
+        protocolSources.include("**/*.kt", "**/*.java")
+
+        val purity = project.tasks.register("checkProtocolPurity", ProtocolPurityTask::class.java)
+        purity.configure {
+            group = "verification"
+            description = "Скан :protocol на запрещённые ADR-003 импорты и вызовы."
+            sources.from(protocolSources)
+        }
+
+        project.tasks.named("check").configure { dependsOn(purity) }
+    }
+}
diff --git a/build.gradle.kts b/build.gradle.kts
new file mode 100644
index 0000000..55ce2e1
--- /dev/null
+++ b/build.gradle.kts
@@ -0,0 +1,12 @@
+// Корневой проект ничего не собирает: общая конфигурация модулей приходит из
+// `build-logic`, а версии — из `gradle/libs.versions.toml`.
+//
+// Блок ниже — только для IDE: он даёт Android Studio единый classpath плагинов
+// и type-safe accessors в каталоге версий, но ничего не применяет. Включённые
+// модули получают плагины из `build-logic`, а не отсюда (F-12).
+plugins {
+    alias(libs.plugins.android.application) apply false
+    alias(libs.plugins.kotlin.android) apply false
+    alias(libs.plugins.kotlin.jvm) apply false
+    alias(libs.plugins.kotlin.compose) apply false
+}
diff --git a/companion/build.gradle.kts b/companion/build.gradle.kts
new file mode 100644
index 0000000..85088ba
--- /dev/null
+++ b/companion/build.gradle.kts
@@ -0,0 +1,15 @@
+plugins {
+    id("velocompanion.android.app")
+    id("velocompanion.android.compose")
+}
+
+velocompanion {
+    namespace = "com.velocompanion.companion"
+    applicationId = "com.velocompanion.companion"
+    minSdk = 26
+}
+
+dependencies {
+    // Контракт виден только через implementation (E01-REQ-15).
+    implementation(project(":protocol"))
+}
diff --git a/companion/src/main/AndroidManifest.xml b/companion/src/main/AndroidManifest.xml
new file mode 100644
index 0000000..a266795
--- /dev/null
+++ b/companion/src/main/AndroidManifest.xml
@@ -0,0 +1,37 @@
+<?xml version="1.0" encoding="utf-8"?>
+<manifest xmlns:android="http://schemas.android.com/apk/res/android"
+    xmlns:tools="http://schemas.android.com/tools">
+
+    <!--
+      Пустая оболочка `companion`: только запускаемая activity.
+      Связка, карта и зона уведомлений объявляют истории s05..s09, не эта.
+
+      INV-6 держится одним механизмом: android:allowBackup="false" выключает
+      резервное копирование целиком. dataExtractionRules/fullBackupContent не
+      дублируются — их исключения избыточны при запрете бэкапа, а настоящая
+      политика выгрузки появится вместе с настройками (s09). Предупреждение
+      lint о паре правил подавлено осознанно, а не по недосмотру.
+
+      Тема тёмная намеренно: `companion` висит на руле под солнцем, тёмный фон
+      даёт меньше блика и меньше расхода OLED, а читаемость держится на
+      контрасте текста (INV-10). Настоящая тема (VelocompanionTheme) — в E02.
+    -->
+    <application
+        android:allowBackup="false"
+        android:icon="@drawable/ic_launcher"
+        android:label="@string/app_name"
+        android:supportsRtl="true"
+        android:theme="@android:style/Theme.Material.NoActionBar"
+        tools:ignore="DataExtractionRules">
+
+        <activity
+            android:name=".ui.CompanionActivity"
+            android:exported="true">
+            <intent-filter>
+                <action android:name="android.intent.action.MAIN" />
+                <category android:name="android.intent.category.LAUNCHER" />
+            </intent-filter>
+        </activity>
+    </application>
+
+</manifest>
diff --git a/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt b/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
new file mode 100644
index 0000000..57f8ee5
--- /dev/null
+++ b/companion/src/main/kotlin/com/velocompanion/companion/ui/CompanionActivity.kt
@@ -0,0 +1,37 @@
+package com.velocompanion.companion.ui
+
+import android.os.Bundle
+import androidx.activity.ComponentActivity
+import androidx.activity.compose.setContent
+import androidx.compose.foundation.layout.Box
+import androidx.compose.foundation.layout.fillMaxSize
+import androidx.compose.material3.MaterialTheme
+import androidx.compose.material3.Surface
+import androidx.compose.material3.Text
+import androidx.compose.ui.Alignment
+import androidx.compose.ui.Modifier
+import androidx.compose.ui.res.stringResource
+import com.velocompanion.companion.R
+
+/**
+ * Оболочка `companion` — экран на руле.
+ *
+ * На этой истории экран только доказывает, что приложение собирается и
+ * запускается: связка, карта и зона уведомлений приходят в s05..s09.
+ * Текст берётся из ресурсов, а не из кода: строки локализуются с первого дня.
+ */
+class CompanionActivity : ComponentActivity() {
+
+    override fun onCreate(savedInstanceState: Bundle?) {
+        super.onCreate(savedInstanceState)
+        setContent {
+            MaterialTheme {
+                Surface(modifier = Modifier.fillMaxSize()) {
+                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
+                        Text(text = stringResource(R.string.shell_placeholder))
+                    }
+                }
+            }
+        }
+    }
+}
diff --git a/companion/src/main/res/drawable/ic_launcher.xml b/companion/src/main/res/drawable/ic_launcher.xml
new file mode 100644
index 0000000..5978937
--- /dev/null
+++ b/companion/src/main/res/drawable/ic_launcher.xml
@@ -0,0 +1,15 @@
+<?xml version="1.0" encoding="utf-8"?>
+<!-- Заглушка иконки `companion`: осознанно временная, брендинг придёт с UX-историей. -->
+<vector xmlns:android="http://schemas.android.com/apk/res/android"
+    android:width="108dp"
+    android:height="108dp"
+    android:viewportWidth="108"
+    android:viewportHeight="108">
+
+    <path
+        android:fillColor="#0D47A1"
+        android:pathData="M0,0 L108,0 L108,108 L0,108 Z" />
+    <path
+        android:fillColor="#FFFFFF"
+        android:pathData="M34,34 L48,74 L54,74 L68,34 L60,34 L51,62 L42,34 Z" />
+</vector>
diff --git a/companion/src/main/res/values/strings.xml b/companion/src/main/res/values/strings.xml
new file mode 100644
index 0000000..277df02
--- /dev/null
+++ b/companion/src/main/res/values/strings.xml
@@ -0,0 +1,6 @@
+<?xml version="1.0" encoding="utf-8"?>
+<resources>
+    <string name="app_name">Velocompanion companion</string>
+    <!-- Заглушка экрана-оболочки; настоящие строки поездки приходят с E02. -->
+    <string name="shell_placeholder">companion</string>
+</resources>
diff --git a/gradle.properties b/gradle.properties
new file mode 100644
index 0000000..77f6746
--- /dev/null
+++ b/gradle.properties
@@ -0,0 +1,21 @@
+# Сборка идёт только через wrapper (E01-INV-1); bare `gradle` не используется.
+org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8
+org.gradle.parallel=true
+org.gradle.caching=true
+
+# AndroidX обязателен для Compose.
+android.useAndroidX=true
+
+# AGP 9 по умолчанию включает встроенную поддержку Kotlin и новый DSL, которые
+# несовместимы с org.jetbrains.kotlin.android. ADR-002 выбрал именно KGP: один
+# источник версии Kotlin (2.5.0) для всех трёх модулей, включая :protocol на
+# org.jetbrains.kotlin.jvm. Встроенная поддержка AGP 9.4.1 несёт KGP 2.2.10,
+# то есть второй компилятор в сборке, поэтому она выключена вместе с новым DSL.
+android.builtInKotlin=false
+android.newDsl=false
+
+kotlin.code.style=official
+
+# Компиляция всегда toolchain'ом 17, чем бы ни был запущен демон (здесь JBR 21).
+# JDK 17 ищется автоопределением Gradle; при необходимости путь задаётся
+# локально через -Porg.gradle.java.installations.paths, а не в этом файле.
diff --git a/gradle/libs.versions.toml b/gradle/libs.versions.toml
new file mode 100644
index 0000000..cb00cef
--- /dev/null
+++ b/gradle/libs.versions.toml
@@ -0,0 +1,44 @@
+# Единственное место версий в репозитории (ADR-002, E01-REQ-03).
+# Любая зависимость модуля ссылается сюда; литералов версий в *.gradle.kts нет.
+# Каталог правит только та история, которая объявляет зависимость: записи,
+# которых никто не использует, здесь не живут (ADR-002).
+
+[versions]
+agp = "9.4.1"
+kotlin = "2.5.0"
+# Build-Tools — тоже версия, поэтому живёт здесь, а не в build-logic (ADR-002).
+buildTools = "36.0.0"
+# Не 2026.12.00: Compose 1.13.x/material3 1.5.0 проверены и требуют compileSdk 37,
+# а ADR-002 держит compileSdk 36. 2026.06.01 — самый новый BOM, чьи AAR-метаданные
+# проверены против compileSdk 36; версии между ним и 2026.12.00 не проверялись.
+composeBom = "2026.06.01"
+# 1.19.x проверен и требует compileSdk 37; 1.18.0 — самый новый core, чьи
+# AAR-метаданные проверены против compileSdk 36.
+androidxCore = "1.18.0"
+activityCompose = "1.13.0"
+junit = "4.13.2"
+
+[libraries]
+# Плагины, которые нужны самой `build-logic` на её classpath.
+android-gradle-plugin = { module = "com.android.tools.build:gradle", version.ref = "agp" }
+kotlin-gradle-plugin = { module = "org.jetbrains.kotlin:kotlin-gradle-plugin", version.ref = "kotlin" }
+compose-compiler-gradle-plugin = { module = "org.jetbrains.kotlin:compose-compiler-gradle-plugin", version.ref = "kotlin" }
+
+# AndroidX вне Compose BOM — версии пинит первая история (E01).
+androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "androidxCore" }
+androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
+
+# Compose: версии приходят из BOM.
+compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
+compose-ui = { module = "androidx.compose.ui:ui" }
+compose-material3 = { module = "androidx.compose.material3:material3" }
+
+# Тестовая опора `:protocol` для s02: кодек проверяется на JVM без устройств.
+junit = { module = "junit:junit", version.ref = "junit" }
+kotlin-test = { module = "org.jetbrains.kotlin:kotlin-test", version.ref = "kotlin" }
+
+[plugins]
+android-application = { id = "com.android.application", version.ref = "agp" }
+kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
+kotlin-jvm = { id = "org.jetbrains.kotlin.jvm", version.ref = "kotlin" }
+kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
diff --git a/gradle/wrapper/gradle-wrapper.jar b/gradle/wrapper/gradle-wrapper.jar
new file mode 100644
index 0000000..9fa7f28
Binary files /dev/null and b/gradle/wrapper/gradle-wrapper.jar differ
diff --git a/gradle/wrapper/gradle-wrapper.properties b/gradle/wrapper/gradle-wrapper.properties
new file mode 100644
index 0000000..a4818a2
--- /dev/null
+++ b/gradle/wrapper/gradle-wrapper.properties
@@ -0,0 +1,10 @@
+distributionBase=GRADLE_USER_HOME
+distributionPath=wrapper/dists
+distributionUrl=https\://services.gradle.org/distributions/gradle-9.8.1-bin.zip
+distributionSha256Sum=dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f
+networkTimeout=10000
+retries=0
+retryBackOffMs=500
+validateDistributionUrl=true
+zipStoreBase=GRADLE_USER_HOME
+zipStorePath=wrapper/dists
diff --git a/gradlew b/gradlew
new file mode 100644
index 0000000..249efbb
--- /dev/null
+++ b/gradlew
@@ -0,0 +1,248 @@
+#!/bin/sh
+
+#
+# Copyright © 2015 the original authors.
+#
+# Licensed under the Apache License, Version 2.0 (the "License");
+# you may not use this file except in compliance with the License.
+# You may obtain a copy of the License at
+#
+#      https://www.apache.org/licenses/LICENSE-2.0
+#
+# Unless required by applicable law or agreed to in writing, software
+# distributed under the License is distributed on an "AS IS" BASIS,
+# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
+# See the License for the specific language governing permissions and
+# limitations under the License.
+#
+# SPDX-License-Identifier: Apache-2.0
+#
+
+##############################################################################
+#
+#   gradlew start up script for POSIX generated by Gradle.
+#
+#   Important for running:
+#
+#   (1) You need a POSIX-compliant shell to run this script. If your /bin/sh is
+#       noncompliant, but you have some other compliant shell such as ksh or
+#       bash, then to run this script, type that shell name before the whole
+#       command line, like:
+#
+#           ksh gradlew
+#
+#       Busybox and similar reduced shells will NOT work, because this script
+#       requires all of these POSIX shell features:
+#         * functions;
+#         * expansions «$var», «${var}», «${var:-default}», «${var+SET}»,
+#           «${var#prefix}», «${var%suffix}», and «$( cmd )»;
+#         * compound commands having a testable exit status, especially «case»;
+#         * various built-in commands including «command», «set», and «ulimit».
+#
+#   Important for patching:
+#
+#   (2) This script targets any POSIX shell, so it avoids extensions provided
+#       by Bash, Ksh, etc; in particular arrays are avoided.
+#
+#       The "traditional" practice of packing multiple parameters into a
+#       space-separated string is a well documented source of bugs and security
+#       problems, so this is (mostly) avoided, by progressively accumulating
+#       options in "$@", and eventually passing that to Java.
+#
+#       Where the inherited environment variables (DEFAULT_JVM_OPTS, JAVA_OPTS,
+#       and GRADLE_OPTS) rely on word-splitting, this is performed explicitly;
+#       see the in-line comments for details.
+#
+#       There are tweaks for specific operating systems such as AIX, CygWin,
+#       Darwin, MinGW, and NonStop.
+#
+#   (3) This script is generated from the Groovy template
+#       https://github.com/gradle/gradle/blob/3d91ce3b8caaf77ad09f381f43615b715b53f72c/platforms/jvm/plugins-application/src/main/resources/org/gradle/api/internal/plugins/unixStartScript.txt
+#       within the Gradle project.
+#
+#       You can find Gradle at https://github.com/gradle/gradle/.
+#
+##############################################################################
+
+# Attempt to set APP_HOME
+
+# Resolve links: $0 may be a link
+app_path=$0
+
+# Need this for daisy-chained symlinks.
+while
+    APP_HOME=${app_path%"${app_path##*/}"}  # leaves a trailing /; empty if no leading path
+    [ -h "$app_path" ]
+do
+    ls=$( ls -ld "$app_path" )
+    link=${ls#*' -> '}
+    case $link in             #(
+      /*)   app_path=$link ;; #(
+      *)    app_path=$APP_HOME$link ;;
+    esac
+done
+
+# This is normally unused
+# shellcheck disable=SC2034
+APP_BASE_NAME=${0##*/}
+# Discard cd standard output in case $CDPATH is set (https://github.com/gradle/gradle/issues/25036)
+APP_HOME=$( cd -P "${APP_HOME:-./}" > /dev/null && printf '%s\n' "$PWD" ) || exit
+
+# Use the maximum available, or set MAX_FD != -1 to use that value.
+MAX_FD=maximum
+
+warn () {
+    echo "$*"
+} >&2
+
+die () {
+    echo
+    echo "$*"
+    echo
+    exit 1
+} >&2
+
+# OS specific support (must be 'true' or 'false').
+cygwin=false
+msys=false
+darwin=false
+nonstop=false
+case "$( uname )" in                #(
+  CYGWIN* )         cygwin=true  ;; #(
+  Darwin* )         darwin=true  ;; #(
+  MSYS* | MINGW* )  msys=true    ;; #(
+  NONSTOP* )        nonstop=true ;;
+esac
+
+
+
+# Determine the Java command to use to start the JVM.
+if [ -n "$JAVA_HOME" ] ; then
+    if [ -x "$JAVA_HOME/jre/sh/java" ] ; then
+        # IBM's JDK on AIX uses strange locations for the executables
+        JAVACMD=$JAVA_HOME/jre/sh/java
+    else
+        JAVACMD=$JAVA_HOME/bin/java
+    fi
+    if [ ! -x "$JAVACMD" ] ; then
+        die "ERROR: JAVA_HOME is set to an invalid directory: $JAVA_HOME
+
+Please set the JAVA_HOME variable in your environment to match the
+location of your Java installation."
+    fi
+else
+    JAVACMD=java
+    if ! command -v java >/dev/null 2>&1
+    then
+        die "ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.
+
+Please set the JAVA_HOME variable in your environment to match the
+location of your Java installation."
+    fi
+fi
+
+# Increase the maximum file descriptors if we can.
+if ! "$cygwin" && ! "$darwin" && ! "$nonstop" ; then
+    case $MAX_FD in #(
+      max*)
+        # In POSIX sh, ulimit -H is undefined. That's why the result is checked to see if it worked.
+        # shellcheck disable=SC2039,SC3045
+        MAX_FD=$( ulimit -H -n ) ||
+            warn "Could not query maximum file descriptor limit"
+    esac
+    case $MAX_FD in  #(
+      '' | soft) :;; #(
+      *)
+        # In POSIX sh, ulimit -n is undefined. That's why the result is checked to see if it worked.
+        # shellcheck disable=SC2039,SC3045
+        ulimit -n "$MAX_FD" ||
+            warn "Could not set maximum file descriptor limit to $MAX_FD"
+    esac
+fi
+
+# Collect all arguments for the java command, stacking in reverse order:
+#   * args from the command line
+#   * the main class name
+#   * -classpath
+#   * -D...appname settings
+#   * --module-path (only if needed)
+#   * DEFAULT_JVM_OPTS, JAVA_OPTS, and GRADLE_OPTS environment variables.
+
+# For Cygwin or MSYS, switch paths to Windows format before running java
+if "$cygwin" || "$msys" ; then
+    APP_HOME=$( cygpath --path --mixed "$APP_HOME" )
+
+    JAVACMD=$( cygpath --unix "$JAVACMD" )
+
+    # Now convert the arguments - kludge to limit ourselves to /bin/sh
+    for arg do
+        if
+            case $arg in                                #(
+              -*)   false ;;                            # don't mess with options #(
+              /?*)  t=${arg#/} t=/${t%%/*}              # looks like a POSIX filepath
+                    [ -e "$t" ] ;;                      #(
+              *)    false ;;
+            esac
+        then
+            arg=$( cygpath --path --ignore --mixed "$arg" )
+        fi
+        # Roll the args list around exactly as many times as the number of
+        # args, so each arg winds up back in the position where it started, but
+        # possibly modified.
+        #
+        # NB: a `for` loop captures its iteration list before it begins, so
+        # changing the positional parameters here affects neither the number of
+        # iterations, nor the values presented in `arg`.
+        shift                   # remove old arg
+        set -- "$@" "$arg"      # push replacement arg
+    done
+fi
+
+
+# Add default JVM options here. You can also use JAVA_OPTS and GRADLE_OPTS to pass JVM options to this script.
+DEFAULT_JVM_OPTS='"-Xmx64m" "-Xms64m"'
+
+# Collect all arguments for the java command:
+#   * DEFAULT_JVM_OPTS, JAVA_OPTS, and optsEnvironmentVar are not allowed to contain shell fragments,
+#     and any embedded shellness will be escaped.
+#   * For example: A user cannot expect ${Hostname} to be expanded, as it is an environment variable and will be
+#     treated as '${Hostname}' itself on the command line.
+
+set -- \
+        "-Dorg.gradle.appname=$APP_BASE_NAME" \
+        -jar "$APP_HOME/gradle/wrapper/gradle-wrapper.jar" \
+        "$@"
+
+# Stop when "xargs" is not available.
+if ! command -v xargs >/dev/null 2>&1
+then
+    die "xargs is not available"
+fi
+
+# Use "xargs" to parse quoted args.
+#
+# With -n1 it outputs one arg per line, with the quotes and backslashes removed.
+#
+# In Bash we could simply go:
+#
+#   readarray ARGS < <( xargs -n1 <<<"$var" ) &&
+#   set -- "${ARGS[@]}" "$@"
+#
+# but POSIX shell has neither arrays nor command substitution, so instead we
+# post-process each arg (as a line of input to sed) to backslash-escape any
+# character that might be a shell metacharacter, then use eval to reverse
+# that process (while maintaining the separation between arguments), and wrap
+# the whole thing up as a single "set" statement.
+#
+# This will of course break if any of these variables contains a newline or
+# an unmatched quote.
+#
+
+eval "set -- $(
+        printf '%s\n' "$DEFAULT_JVM_OPTS $JAVA_OPTS $GRADLE_OPTS" |
+        xargs -n1 |
+        sed ' s~[^-[:alnum:]+,./:=@_]~\\&~g; ' |
+        tr '\n' ' '
+    )" '"$@"'
+
+exec "$JAVACMD" "$@"
diff --git a/gradlew.bat b/gradlew.bat
new file mode 100644
index 0000000..3185a43
--- /dev/null
+++ b/gradlew.bat
@@ -0,0 +1,112 @@
+@rem
+@rem Copyright 2015 the original author or authors.
+@rem
+@rem Licensed under the Apache License, Version 2.0 (the "License");
+@rem you may not use this file except in compliance with the License.
+@rem You may obtain a copy of the License at
+@rem
+@rem      https://www.apache.org/licenses/LICENSE-2.0
+@rem
+@rem Unless required by applicable law or agreed to in writing, software
+@rem distributed under the License is distributed on an "AS IS" BASIS,
+@rem WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
+@rem See the License for the specific language governing permissions and
+@rem limitations under the License.
+@rem
+@rem SPDX-License-Identifier: Apache-2.0
+@rem
+
+@if "%DEBUG%"=="" @echo off
+@rem ##########################################################################
+@rem
+@rem  gradlew startup script for Windows
+@rem
+@rem ##########################################################################
+
+@rem Set local scope for the variables, and ensure extensions are enabled
+setlocal EnableExtensions
+
+@rem Catch executions from older scripts and ensure they exit cleanly.
+@rem This can be removed once we can be reasonably confident that few people
+@rem will be migrating directly to this new wrapper.
+goto afterSafetyNet
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
+goto exitWithErrorLevel
+:afterSafetyNet
+
+set DIRNAME=%~dp0
+if "%DIRNAME%"=="" set DIRNAME=.
+@rem This is normally unused
+set APP_BASE_NAME=%~n0
+set APP_HOME=%DIRNAME%
+
+@rem Resolve any "." and ".." in APP_HOME to make it shorter.
+for %%i in ("%APP_HOME%") do set APP_HOME=%%~fi
+
+@rem Add default JVM options here. You can also use JAVA_OPTS and GRADLE_OPTS to pass JVM options to this script.
+set DEFAULT_JVM_OPTS="-Xmx64m" "-Xms64m"
+
+@rem Find java.exe
+if defined JAVA_HOME goto findJavaFromJavaHome
+
+set JAVA_EXE=java.exe
+%JAVA_EXE% -version >NUL 2>&1
+if %ERRORLEVEL% equ 0 goto execute
+
+1>&2 echo.
+1>&2 echo ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.
+1>&2 echo.
+1>&2 echo Please set the JAVA_HOME variable in your environment to match the
+1>&2 echo location of your Java installation.
+
+"%COMSPEC%" /c exit 1
+goto exitWithErrorLevel
+
+:findJavaFromJavaHome
+set JAVA_HOME=%JAVA_HOME:"=%
+set JAVA_EXE=%JAVA_HOME%/bin/java.exe
+
+if exist "%JAVA_EXE%" goto execute
+
+1>&2 echo.
+1>&2 echo ERROR: JAVA_HOME is set to an invalid directory: %JAVA_HOME%
+1>&2 echo.
+1>&2 echo Please set the JAVA_HOME variable in your environment to match the
+1>&2 echo location of your Java installation.
+
+"%COMSPEC%" /c exit 1
+goto exitWithErrorLevel
+
+:execute
+@rem Setup the command line
+
+
+
+@rem Execute gradlew
+@rem endlocal doesn't take effect until after the line is parsed and variables are expanded
+@rem which allows us to clear the local environment before executing the java command
+endlocal & "%JAVA_EXE%" %DEFAULT_JVM_OPTS% %JAVA_OPTS% %GRADLE_OPTS% "-Dorg.gradle.appname=%APP_BASE_NAME%" -jar "%APP_HOME%\gradle\wrapper\gradle-wrapper.jar" %* & call :exitWithErrorLevel & goto exitWithErrorLevel
+
+@rem This label must not be changed. We rely on old scripts being able to jump to this point.
+:exitWithErrorLevel
+@rem Use "%COMSPEC%" /c exit to allow operators to work properly in scripts
+"%COMSPEC%" /c exit %ERRORLEVEL%
diff --git a/primary/build.gradle.kts b/primary/build.gradle.kts
new file mode 100644
index 0000000..3b11ad8
--- /dev/null
+++ b/primary/build.gradle.kts
@@ -0,0 +1,15 @@
+plugins {
+    id("velocompanion.android.app")
+    id("velocompanion.android.compose")
+}
+
+velocompanion {
+    namespace = "com.velocompanion.primary"
+    applicationId = "com.velocompanion.primary"
+    minSdk = 29
+}
+
+dependencies {
+    // Контракт виден только через implementation (E01-REQ-15).
+    implementation(project(":protocol"))
+}
diff --git a/primary/src/main/AndroidManifest.xml b/primary/src/main/AndroidManifest.xml
new file mode 100644
index 0000000..0a2cc45
--- /dev/null
+++ b/primary/src/main/AndroidManifest.xml
@@ -0,0 +1,36 @@
+<?xml version="1.0" encoding="utf-8"?>
+<manifest xmlns:android="http://schemas.android.com/apk/res/android"
+    xmlns:tools="http://schemas.android.com/tools">
+
+    <!--
+      Пустая оболочка `primary`: только запускаемая activity.
+      Сервисы, разрешения и BLE объявляют истории s04..s09, не эта.
+
+      INV-6 держится одним механизмом: android:allowBackup="false" выключает
+      резервное копирование целиком. dataExtractionRules/fullBackupContent не
+      дублируются — их исключения избыточны при запрете бэкапа, а настоящая
+      политика выгрузки появится вместе с настройками (s09). Предупреждение
+      lint о паре правил подавлено осознанно, а не по недосмотру.
+
+      Тема светлая: `primary` живёт в кармане, на экран смотрят в тени.
+      Настоящая тема (VelocompanionTheme) приходит с E02.
+    -->
+    <application
+        android:allowBackup="false"
+        android:icon="@drawable/ic_launcher"
+        android:label="@string/app_name"
+        android:supportsRtl="true"
+        android:theme="@android:style/Theme.Material.Light.NoActionBar"
+        tools:ignore="DataExtractionRules">
+
+        <activity
+            android:name=".ui.PrimaryActivity"
+            android:exported="true">
+            <intent-filter>
+                <action android:name="android.intent.action.MAIN" />
+                <category android:name="android.intent.category.LAUNCHER" />
+            </intent-filter>
+        </activity>
+    </application>
+
+</manifest>
diff --git a/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt b/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
new file mode 100644
index 0000000..39b1ad4
--- /dev/null
+++ b/primary/src/main/kotlin/com/velocompanion/primary/ui/PrimaryActivity.kt
@@ -0,0 +1,37 @@
+package com.velocompanion.primary.ui
+
+import android.os.Bundle
+import androidx.activity.ComponentActivity
+import androidx.activity.compose.setContent
+import androidx.compose.foundation.layout.Box
+import androidx.compose.foundation.layout.fillMaxSize
+import androidx.compose.material3.MaterialTheme
+import androidx.compose.material3.Surface
+import androidx.compose.material3.Text
+import androidx.compose.ui.Alignment
+import androidx.compose.ui.Modifier
+import androidx.compose.ui.res.stringResource
+import com.velocompanion.primary.R
+
+/**
+ * Оболочка `primary` — телефон в кармане.
+ *
+ * На этой истории экран только доказывает, что приложение собирается и
+ * запускается: поездка, связь, уведомления и журнал приходят в s02..s09.
+ * Текст берётся из ресурсов, а не из кода: строки локализуются с первого дня.
+ */
+class PrimaryActivity : ComponentActivity() {
+
+    override fun onCreate(savedInstanceState: Bundle?) {
+        super.onCreate(savedInstanceState)
+        setContent {
+            MaterialTheme {
+                Surface(modifier = Modifier.fillMaxSize()) {
+                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
+                        Text(text = stringResource(R.string.shell_placeholder))
+                    }
+                }
+            }
+        }
+    }
+}
diff --git a/primary/src/main/res/drawable/ic_launcher.xml b/primary/src/main/res/drawable/ic_launcher.xml
new file mode 100644
index 0000000..f0f9690
--- /dev/null
+++ b/primary/src/main/res/drawable/ic_launcher.xml
@@ -0,0 +1,15 @@
+<?xml version="1.0" encoding="utf-8"?>
+<!-- Заглушка иконки `primary`: осознанно временная, брендинг придёт с UX-историей. -->
+<vector xmlns:android="http://schemas.android.com/apk/res/android"
+    android:width="108dp"
+    android:height="108dp"
+    android:viewportWidth="108"
+    android:viewportHeight="108">
+
+    <path
+        android:fillColor="#1B5E20"
+        android:pathData="M0,0 L108,0 L108,108 L0,108 Z" />
+    <path
+        android:fillColor="#FFFFFF"
+        android:pathData="M34,34 L48,74 L54,74 L68,34 L60,34 L51,62 L42,34 Z" />
+</vector>
diff --git a/primary/src/main/res/values/strings.xml b/primary/src/main/res/values/strings.xml
new file mode 100644
index 0000000..e652ee3
--- /dev/null
+++ b/primary/src/main/res/values/strings.xml
@@ -0,0 +1,6 @@
+<?xml version="1.0" encoding="utf-8"?>
+<resources>
+    <string name="app_name">Velocompanion primary</string>
+    <!-- Заглушка экрана-оболочки; настоящие строки поездки приходят с E02. -->
+    <string name="shell_placeholder">primary</string>
+</resources>
diff --git a/protocol/build.gradle.kts b/protocol/build.gradle.kts
new file mode 100644
index 0000000..f2c4a5f
--- /dev/null
+++ b/protocol/build.gradle.kts
@@ -0,0 +1,8 @@
+plugins {
+    id("velocompanion.kotlin.jvm")
+}
+
+// Кадры, версии, кодирование и криптопримитивы приходят в s02.
+// Модуль обязан оставаться чистым: ни Android, ни ввода-вывода, ни часов,
+// ни логгера, ни сериализации, ни корутин (ADR-003). Это проверяет
+// `checkProtocolPurity` из конвенции, а не ревью.
diff --git a/settings.gradle.kts b/settings.gradle.kts
new file mode 100644
index 0000000..06ffdfd
--- /dev/null
+++ b/settings.gradle.kts
@@ -0,0 +1,33 @@
+import org.gradle.api.initialization.resolve.RepositoriesMode
+
+pluginManagement {
+    // Конвенции сборки живут в отдельной включаемой сборке `build-logic`.
+    includeBuild("build-logic")
+    repositories {
+        google()
+        mavenCentral()
+        gradlePluginPortal()
+    }
+}
+
+// Резолвер toolchain'ов (F-1): JDK 17 больше не «найдётся, если он есть в
+// ~/.gradle/jdks» — если нужного JDK на машине нет, Gradle скачает его сам.
+// Версия плагина — единственный литерал вне `gradle/libs.versions.toml`:
+// settings-плагины резолвятся до каталога версий и прочитать его не могут.
+plugins {
+    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
+}
+
+dependencyResolutionManagement {
+    // Репозитории объявлены один раз здесь: модули своих не заводят.
+    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
+    repositories {
+        google()
+        mavenCentral()
+    }
+}
+
+rootProject.name = "velocompanion"
+
+// Ровно три модуля (ADR-001). Четвёртый вводится только новым ADR.
+include(":protocol", ":primary", ":companion")

```

## Verbatim intent block of the plan

```markdown
<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Traces:** E01-REQ-01, E01-REQ-02, E01-REQ-03, E01-REQ-04, E01-REQ-05, E01-REQ-06, E01-REQ-07, E01-REQ-08, E01-REQ-09, E01-REQ-10, E01-REQ-11, E01-REQ-12, E01-REQ-13, E01-REQ-14, E01-REQ-15; E01-INV-1, E01-INV-2, INV-2

**Problem:** The repository has no build at all: no wrapper, no settings, no modules, and neither `java` nor `gradle` on PATH. Every later gate (G2, G3, OKR runs) needs a green host build, and F-3 (the 9.8.1 / 9.4.1 / 2.5.0 triple) is unproven until one exists.

**Approach:** Lay the ADR-001/ADR-002 shell: wrapper pinned to Gradle 9.8.1 with a verified `distributionSha256Sum`, Kotlin-DSL settings, one version catalog, three modules (`:primary`, `:companion` as apps, `:protocol` as pure JVM) fed by `build-logic` convention plugins, and empty Compose activities so `assembleDebug` yields two runnable APKs.

## Boundaries & Constraints

**Always:** E01-INV-1 — every build command goes through `gradlew.bat`; no bare `gradle`. E01-INV-2 — `:protocol` has no Android, I/O, clock, logger, serialization or coroutine dependency, and the build fails if such an import appears in `protocol/src/main`. AD-1 — exactly three included modules; `:primary` and `:companion` see `:protocol` only through `implementation` and never each other. AD-2 — Gradle 9.8.1, AGP 9.4.1, Kotlin/Compose plugin 2.5.0, Compose BOM 2026.12.00, toolchain and JVM target 17, Build-Tools 36.0.0, `compileSdk`/`targetSdk` 36, `minSdk` 26 (`:companion`) / 29 (`:primary`); dependency versions live only in `gradle/libs.versions.toml`; `minSdk` arrives as a convention-plugin parameter.

**Never:** no fourth Gradle module; no `:primary` ↔ `:companion` dependency; no `api` for `:protocol`; no ride, BLE, pairing, transport, journal or frame code (stories s02..s09); no commit, branch or push; no version substituted silently — if the pinned triple does not resolve, record the fact and stop at `partial`; no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` or any runtime permission in these manifests.

## I/O & Edge-Case Matrix

| ID | Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----|----------|--------------|---------------------------|----------------|
| E01-REQ-01 | HAPPY_PATH | `gradlew.bat --version` on a cold cache | Gradle reports 9.8.1 and the download matches `distributionSha256Sum` | Checksum mismatch fails the download, build stops |
| E01-REQ-02 | HAPPY_PATH | `gradlew.bat projects` | Exactly `:primary`, `:companion`, `:protocol` (plus root and `build-logic`) | Extra project means the story fails |
| E01-REQ-03 | ERROR_CASE | Grep every `*.gradle.kts` for a version literal | Only `build-logic` holds SDK/toolchain constants; every dependency version is a catalog reference | A literal outside the catalog fails review |
| E01-REQ-06/07/08 | HAPPY_PATH | `:companion:properties`, `:primary:properties` | `minSdk` 26 / 29, `compileSdk` and `targetSdk` 36 | Wrong floor blocks G1 |
| E01-REQ-09 | HAPPY_PATH | `:protocol:build` and both app compiles | Toolchain and JVM target 17 everywhere | A 21-target class fails the daemon load |
| E01-REQ-11 | ERROR_CASE | `local.properties` present, then `git status --porcelain` | Untracked, never listed | Tracked secrets fail the story |
| E01-REQ-12 | HAPPY_PATH | `gradlew.bat assembleDebug`, no device | Two debug APKs under `primary/build/outputs/apk/debug` and `companion/build/outputs/apk/debug` | Build error blocks G1 |
| E01-REQ-13/14/15 | ERROR_CASE | `:primary:dependencies`, `:companion:dependencies` | No cross-project app dependency; `:protocol` under `implementation` | `api` or an app-to-app edge fails review |
| F-3 | ERROR_CASE | `gradlew.bat test` + `lint` on this machine | Both green through the wrapper | A red triple is recorded as a deviation, status `partial` |

</frozen-after-approval>

**Acceptance Criteria:**
- E01-REQ-01: WHEN `gradlew.bat --version` runs, the system shall report Gradle 9.8.1 and the wrapper shall carry a non-empty `distributionSha256Sum`.
- E01-REQ-02: WHEN `gradlew.bat projects` runs, the system shall list exactly `:primary`, `:companion` and `:protocol` as project modules.
- E01-REQ-04: WHEN either application module is configured, the build shall apply `com.android.application` to it.
- E01-REQ-05: WHEN `:protocol` is configured, the build shall apply `org.jetbrains.kotlin.jvm` to it.
- E01-REQ-09: WHEN any module compiles, the build shall use a JDK 17 toolchain and JVM target 17.
- E01-REQ-11: WHILE `local.properties`, `debug.keystore` or a `*.jks` exists, `git status --porcelain` shall not list it.
- E01-REQ-12: WHEN `gradlew.bat assembleDebug` runs with no device attached, the build shall produce two debug APKs.
- E01-REQ-15: WHEN either application resolves `:protocol`, the build shall expose it on the `implementation` configuration only.
- F-3: WHEN `gradlew.bat check` runs, it shall be green and shall execute `:protocol:checkProtocolPurity`; `test` and `lint` shall be green on their own, and a red result is recorded as a deviation instead of a silent downgrade.


```
