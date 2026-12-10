package com.velocompanion.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

/**
 * Конвенция чистого Kotlin-модуля (`velocompanion.kotlin.jvm`) — это `:protocol`.
 *
 * Кроме toolchain 17 она вешает на `check` скан чистоты: ADR-003 запрещает
 * контракту Android, ввод-вывод, часы, логгеры, рефлексивную сериализацию и
 * корутины. Правило проверяется механически, а не договорённостью на ревью.
 * Тестовая опора (JUnit + kotlin-test) объявлена здесь же: первые настоящие
 * тесты приходят в s02, но `:protocol:test` уже готов их принять.
 */
class VeloKotlinJvmPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        project.pluginManager.apply("org.jetbrains.kotlin.jvm")

        // Toolchain — единственный источник JVM target (17), как и в приложениях.
        project.extensions.getByType(KotlinJvmProjectExtension::class.java)
            .jvmToolchain(VeloBuild.JDK_TOOLCHAIN)

        project.dependencies.add("testImplementation", Catalog.library(project, "junit"))
        project.dependencies.add("testImplementation", Catalog.library(project, "kotlin-test"))

        val protocolSources = project.fileTree(project.layout.projectDirectory.dir("src/main"))
        protocolSources.include("**/*.kt", "**/*.java")

        val purity = project.tasks.register("checkProtocolPurity", ProtocolPurityTask::class.java)
        purity.configure {
            group = "verification"
            description = "Скан :protocol на запрещённые ADR-003 импорты и вызовы."
            sources.from(protocolSources)
        }

        project.tasks.named("check").configure { dependsOn(purity) }
    }
}
