package com.velocompanion.buildlogic

import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalogsExtension

/**
 * Доступ к каталогу версий из конвенции: единственное место, где живут версии
 * зависимостей (ADR-002, E01-REQ-03).
 */
internal object Catalog {

    private const val NAME: String = "libs"

    fun library(project: Project, alias: String): MinimalExternalModuleDependency =
        project.extensions.getByType(VersionCatalogsExtension::class.java)
            .named(NAME)
            .findLibrary(alias)
            .orElseThrow {
                IllegalStateException(
                    "В gradle/libs.versions.toml нет библиотеки '$alias' — конвенция без неё не соберётся.",
                )
            }
            .get()

    fun version(project: Project, alias: String): String =
        project.extensions.getByType(VersionCatalogsExtension::class.java)
            .named(NAME)
            .findVersion(alias)
            .orElseThrow {
                IllegalStateException(
                    "В gradle/libs.versions.toml нет версии '$alias' — конвенция без неё не соберётся.",
                )
            }
            .requiredVersion
}
