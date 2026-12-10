import org.gradle.api.initialization.resolve.RepositoriesMode

pluginManagement {
    // Конвенции сборки живут в отдельной включаемой сборке `build-logic`.
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

// Резолвер toolchain'ов (F-1): JDK 17 больше не «найдётся, если он есть в
// ~/.gradle/jdks» — если нужного JDK на машине нет, Gradle скачает его сам.
// Версия плагина — единственный литерал вне `gradle/libs.versions.toml`:
// settings-плагины резолвятся до каталога версий и прочитать его не могут.
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    // Репозитории объявлены один раз здесь: модули своих не заводят.
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "velocompanion"

// Ровно три модуля (ADR-001). Четвёртый вводится только новым ADR.
include(":protocol", ":primary", ":companion")
