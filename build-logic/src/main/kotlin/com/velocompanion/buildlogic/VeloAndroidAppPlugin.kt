package com.velocompanion.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

/**
 * Конвенция Android-приложения (`velocompanion.android.app`).
 *
 * Держит всё, что у `:primary` и `:companion` совпадает: плагины, `compileSdk`,
 * `targetSdk`, Build-Tools, `versionCode`/`versionName`, toolchain и JVM target 17,
 * тестовые опции. `namespace`, `applicationId` и `minSdk` приходят параметром —
 * см. [VeloAppExtension].
 */
class VeloAndroidAppPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        project.pluginManager.apply("com.android.application")
        project.pluginManager.apply("org.jetbrains.kotlin.android")

        val android = project.extensions.getByType(ApplicationExtension::class.java)
        android.compileSdk = VeloBuild.SDK_LEVEL
        android.buildToolsVersion = Catalog.version(project, "buildTools")
        android.compileOptions.sourceCompatibility = JavaVersion.toVersion(VeloBuild.JDK_TOOLCHAIN)
        android.compileOptions.targetCompatibility = JavaVersion.toVersion(VeloBuild.JDK_TOOLCHAIN)
        android.testOptions.unitTests.isReturnDefaultValues = true
        android.defaultConfig.targetSdk = VeloBuild.SDK_LEVEL
        android.defaultConfig.versionCode = VeloBuild.VERSION_CODE
        android.defaultConfig.versionName = VeloBuild.VERSION_NAME

        // Toolchain — единственный источник JVM target: Kotlin берёт 17 из неё,
        // отдельного `compilerOptions.jvmTarget` нет, чтобы значение не жило дважды.
        project.extensions.getByType(KotlinAndroidProjectExtension::class.java)
            .jvmToolchain(VeloBuild.JDK_TOOLCHAIN)

        project.extensions.create("velocompanion", VeloAppExtension::class.java, android)

        project.dependencies.add(
            "implementation",
            Catalog.library(project, "androidx-core-ktx"),
        )

        project.afterEvaluate {
            val missing = buildList {
                if (android.namespace == null) add("namespace")
                if (android.defaultConfig.applicationId == null) add("applicationId")
                if (android.defaultConfig.minSdk == null) add("minSdk")
            }
            check(missing.isEmpty()) {
                "Модуль '${project.path}' не задал ${missing.joinToString()} в блоке 'velocompanion { }'."
            }
        }
    }
}
