// Корневой проект ничего не собирает: общая конфигурация модулей приходит из
// `build-logic`, а версии — из `gradle/libs.versions.toml`.
//
// Блок ниже — только для IDE: он даёт Android Studio единый classpath плагинов
// и type-safe accessors в каталоге версий, но ничего не применяет. Включённые
// модули получают плагины из `build-logic`, а не отсюда (F-12).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
