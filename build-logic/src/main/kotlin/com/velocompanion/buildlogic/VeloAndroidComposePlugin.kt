package com.velocompanion.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Конвенция Compose-слоя (`velocompanion.android.compose`): компилятор Compose
 * версионируется вместе с Kotlin, а сами библиотеки — из BOM (ADR-002).
 *
 * Применяется после [VeloAndroidAppPlugin]: ей нужен уже настроенный Android-модуль.
 */
class VeloAndroidComposePlugin : Plugin<Project> {

    override fun apply(project: Project) {
        project.pluginManager.apply("org.jetbrains.kotlin.plugin.compose")

        project.extensions.getByType(ApplicationExtension::class.java)
            .buildFeatures.compose = true

        val dependencies = project.dependencies
        dependencies.add(
            "implementation",
            dependencies.platform(Catalog.library(project, "compose-bom")),
        )
        listOf("compose-ui", "compose-material3", "androidx-activity-compose").forEach { alias ->
            dependencies.add("implementation", Catalog.library(project, alias))
        }
    }
}
