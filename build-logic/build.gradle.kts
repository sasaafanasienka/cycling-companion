plugins {
    `kotlin-dsl`
}

group = "com.velocompanion.buildlogic"

// Потолок языка для этого модуля задаёт не ADR-002, а сам Gradle: `kotlin-dsl`
// компилирует `build-logic` встроенным Kotlin (2.4.10 в Gradle 9.8.1), тогда как
// модули проекта собираются KGP 2.5.0. Код конвенций должен оставаться в рамках
// языка встроенного Kotlin — синтаксис, появившийся только в 2.5, здесь не
// скомпилируется, и это ограничение, а не ошибка настройки.
dependencies {
    implementation(libs.android.gradle.plugin)
    implementation(libs.kotlin.gradle.plugin)
    implementation(libs.compose.compiler.gradle.plugin)
}

// Три конвенции ADR-002: приложение, Compose-слой и чистый JVM-модуль контракта.
gradlePlugin {
    plugins {
        create("veloAndroidApp") {
            id = "velocompanion.android.app"
            implementationClass = "com.velocompanion.buildlogic.VeloAndroidAppPlugin"
        }
        create("veloAndroidCompose") {
            id = "velocompanion.android.compose"
            implementationClass = "com.velocompanion.buildlogic.VeloAndroidComposePlugin"
        }
        create("veloKotlinJvm") {
            id = "velocompanion.kotlin.jvm"
            implementationClass = "com.velocompanion.buildlogic.VeloKotlinJvmPlugin"
        }
    }
}
