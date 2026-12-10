package com.velocompanion.buildlogic

import org.gradle.api.Project

/**
 * Декларация пар «канон → копия» для сверки двух приложений (ADR-014).
 *
 * Канон — `:primary`, копия — `:companion`: очередь и транспортный шов обязаны
 * вести себя одинаково на обеих сторонах, иначе `ack`, `ride_control` и
 * `time_sync` поедут по разным правилам. Пары перечислены явно, а не сканом
 * каталога: сверять надо ровно то, что обещано продублировать, и новый файл
 * должен попасть сюда осознанно, а не автоматически.
 */
internal object AppCopyParity {

    /** Модуль, который является копией; задача вешается на его `check`. */
    const val MIRRORED_MODULE: String = ":companion"

    private const val TASK_NAME: String = "checkAppCopyParity"

    private const val PRIMARY_ROOT: String = "primary/src"
    private const val COMPANION_ROOT: String = "companion/src"

    private const val PRIMARY_PACKAGE: String = "main/kotlin/com/velocompanion/primary"
    private const val COMPANION_PACKAGE: String = "main/kotlin/com/velocompanion/companion"
    private const val PRIMARY_TEST_PACKAGE: String = "test/kotlin/com/velocompanion/primary"
    private const val COMPANION_TEST_PACKAGE: String = "test/kotlin/com/velocompanion/companion"

    /** Пути от корня сборки: канон и его зеркало. */
    val PAIRS: List<Pair<String, String>> = listOf(
        pair("ble/FrameTransport.kt", testSource = false),
        pair("ble/FrameQueue.kt", testSource = false),
        pair("ble/LoopbackFrameTransport.kt", testSource = true),
        pair("ble/TestFrames.kt", testSource = true),
        pair("ble/FrameQueueTest.kt", testSource = true),
        pair("ble/LoopbackFrameTransportTest.kt", testSource = true),
    )

    fun register(project: Project) {
        val root = project.rootProject
        val inputs = project.objects.fileCollection()
        PAIRS.forEach { (canonical, mirrored) ->
            inputs.from(root.file(canonical), root.file(mirrored))
        }

        val parity = project.tasks.register(TASK_NAME, AppCopyParityTask::class.java) {
            group = "verification"
            description = "Сверка копий :companion с каноном :primary: множество и содержимое."
            pairs.set(PAIRS.map { (canonical, mirrored) -> "$canonical$SEPARATOR$mirrored" })
            files.from(inputs)
            canonicalSrc.set(root.layout.projectDirectory.dir("$PRIMARY_ROOT"))
            mirroredSrc.set(root.layout.projectDirectory.dir("$COMPANION_ROOT"))
            rootDir.set(root.layout.projectDirectory)
        }
        project.tasks.named("check").configure { dependsOn(parity) }
    }

    private fun pair(file: String, testSource: Boolean): Pair<String, String> {
        val canonicalPackage = if (testSource) PRIMARY_TEST_PACKAGE else PRIMARY_PACKAGE
        val mirroredPackage = if (testSource) COMPANION_TEST_PACKAGE else COMPANION_PACKAGE
        return "$PRIMARY_ROOT/$canonicalPackage/$file" to "$COMPANION_ROOT/$mirroredPackage/$file"
    }

    private const val SEPARATOR: Char = '|'
}
