package com.velocompanion.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Механическая проверка ADR-011: `Build.VERSION.SDK_INT` и `Build.VERSION_CODES`
 * живут только в пакете `platform/` своего приложения (AD-11, ADR-011).
 *
 * Смысл правила — в том, что порог API проверяется один раз и в одном месте.
 * Размазанный по фичам `if (SDK_INT >= 33)` рано или поздно проверен неверно, а
 * lint ловит только забытые гарды, но не лишние ветвления. Эта задача ловит
 * именно место.
 *
 * Точность важна в обе стороны (F-19): разрешён ровно пакет приложения
 * (`com/velocompanion/<app>/platform/`), а не любая вложенная папка с именем
 * `platform`, — иначе `feature/platform/` тихо получил бы право знать номер API.
 * Сканируется `src/main`: тесты вправе изображать разные уровни API и не
 * описывают поведение продукта.
 *
 * Комментарии и строковые литералы вырезаются перед сканом, поэтому
 * «SDK_INT разрешён только в platform/» в KDoc не считается нарушением.
 */
@DisableCachingByDefault(because = "Дешёвый текстовый скан исходников приложения")
abstract class PlatformGuardTask : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    /** `namespace` приложения (`com.velocompanion.primary`). */
    @get:Input
    abstract val appPackage: Property<String>

    @TaskAction
    fun scan() {
        val allowedPath = appPackage.get().replace('.', '/') + "/" + PLATFORM_DIRECTORY + "/"
        val violations = mutableListOf<String>()

        sources.files.sortedBy { it.path }.filter { it.isFile }.forEach { file ->
            val relative = file.invariantSeparatorsPath
            if (relative.contains(allowedPath)) return@forEach
            stripCommentsAndStrings(file.readText()).forEachIndexed { index, line ->
                if (FORBIDDEN.containsMatchIn(line)) {
                    violations += "${relative.substringAfterLast("/")}:${index + 1}: ${line.trim()}"
                }
            }
        }

        if (violations.isNotEmpty()) {
            throw GradleException(
                buildString {
                    appendLine("ADR-011: Build.VERSION разрешён только в '$allowedPath', а найден в фичах:")
                    violations.forEach { appendLine("  $it") }
                    appendLine("  Порог API проверяется через PlatformCapabilities, а не на месте использования.")
                },
            )
        }
    }

    private companion object {

        /** Имя пакета-исключения; ADR-011 разрешает его ровно один на приложение. */
        const val PLATFORM_DIRECTORY: String = "platform"

        /** Оба запрещённых имени ADR-011: и уровень, и коды. */
        val FORBIDDEN: Regex = Regex("""\bBuild\s*\.\s*VERSION(_CODES)?\b""")

        /**
         * Вырезает комментарии и строковые литералы, сохраняя переводы строк,
         * чтобы номера строк отчёта совпадали с исходником. Вложенные блочные
         * комментарии Kotlin учитываются: `/* /* */ */` закрывается один раз.
         */
        fun stripCommentsAndStrings(source: String): List<String> {
            val lines = mutableListOf<String>()
            val current = StringBuilder()
            var index = 0
            while (index < source.length) {
                when {
                    source[index] == '\n' -> {
                        lines += current.toString()
                        current.clear()
                        index++
                    }

                    source[index] == '/' && source.getOrNull(index + 1) == '/' -> {
                        while (index < source.length && source[index] != '\n') index++
                    }

                    source[index] == '/' && source.getOrNull(index + 1) == '*' -> {
                        var depth = 0
                        while (index < source.length) {
                            when {
                                source[index] == '/' && source.getOrNull(index + 1) == '*' -> {
                                    depth++
                                    index += 2
                                }

                                source[index] == '*' && source.getOrNull(index + 1) == '/' -> {
                                    depth--
                                    index += 2
                                    if (depth == 0) break
                                }

                                else -> {
                                    if (source[index] == '\n') {
                                        lines += current.toString()
                                        current.clear()
                                    }
                                    index++
                                }
                            }
                        }
                    }

                    source.startsWith("\"\"\"", index) -> {
                        index += 3
                        while (index < source.length && !source.startsWith("\"\"\"", index)) {
                            if (source[index] == '\n') {
                                lines += current.toString()
                                current.clear()
                            }
                            index++
                        }
                        if (index < source.length) index += 3
                    }

                    source[index] == '"' -> {
                        index++
                        while (index < source.length && source[index] != '"') {
                            if (source[index] == '\\') {
                                index += 2
                            } else {
                                if (source[index] == '\n') {
                                    lines += current.toString()
                                    current.clear()
                                }
                                index++
                            }
                        }
                        if (index < source.length) index++
                    }

                    source[index] == '\'' -> {
                        index++
                        while (index < source.length && source[index] != '\'') {
                            index += if (source[index] == '\\') 2 else 1
                        }
                        if (index < source.length) index++
                    }

                    else -> {
                        current.append(source[index])
                        index++
                    }
                }
            }
            if (current.isNotEmpty()) lines += current.toString()
            return lines
        }
    }
}
