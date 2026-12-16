package com.velocompanion.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Механическая проверка контракта `:protocol` (ADR-003, E01-INV-2).
 *
 * Кадр — чистая функция «байты → кадр» и «кадр → байты»: ни платформы, ни
 * ввода-вывода, ни часов, ни случайности без инъекции, ни логов, ни
 * сериализации, ни корутин. На пустом модуле задача проходит тривиально —
 * смысл в том, что запрет существует раньше кода.
 *
 * Комментарии и строковые литералы из исходников вырезаются перед сканом:
 * упоминание `System.currentTimeMillis(` в комментарии не должно ни падать,
 * ни прятать настоящее нарушение рядом. При этом тело интерполяции
 * (`"${...}"` и `$ident`) сохраняется в тексте — оно исполняется, значит
 * подчиняется тем же правилам, что и обычный код.
 */
@DisableCachingByDefault(because = "Дешёвый текстовый скан исходников")
abstract class ProtocolPurityTask : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @TaskAction
    fun scan() {
        val violations = mutableListOf<String>()
        sources.files.sortedBy { it.path }.filter { it.isFile }.forEach { file ->
            stripCommentsAndStrings(file.readText()).forEachIndexed { index, line ->
                val rule = FORBIDDEN.firstOrNull { it.containsMatchIn(line) }
                if (rule != null) {
                    violations += "${file.name}:${index + 1}: ${rule.pattern}"
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException(
                buildString {
                    appendLine(":protocol нарушает ADR-003 — платформа, ввод-вывод, часы, случайность, логгер, сериализация или корутины:")
                    violations.forEach { appendLine("  $it") }
                },
            )
        }
    }

    private companion object {

        /**
         * Таблица запретов ADR-003 в виде регулярок. Импорты ловятся по полному
         * имени пакета, поэтому полностью квалифицированный вызов без импорта
         * тоже виден. Ссылки на методы (`System::currentTimeMillis`) ловятся
         * отдельно: у них нет скобки вызова.
         */
        val FORBIDDEN: List<Regex> = listOf(
            // Платформа.
            Regex("""\bandroid\."""),
            Regex("""\bandroidx\."""),
            // Ввод-вывод: файлы, сеть, каналы, сокеты.
            Regex("""\bjava\.io\."""),
            Regex("""\bjava\.net\."""),
            Regex("""\bjava\.nio\.file\."""),
            Regex("""\bjava\.nio\.channels\."""),
            Regex("""\b(RandomAccessFile|FileInputStream|FileOutputStream|FileReader|FileWriter|Socket|ServerSocket)\b"""),
            // Часы и время: время приходит аргументом.
            Regex("""\bSystem\.currentTimeMillis\s*\("""),
            Regex("""\bSystem\.nanoTime\s*\("""),
            Regex("""::\s*currentTimeMillis\b"""),
            Regex("""::\s*nanoTime\b"""),
            Regex("""\bSystemClock\."""),
            Regex("""\bInstant\.now\s*\("""),
            Regex("""\bjava\.time\."""),
            Regex("""\bThread\.sleep\s*\("""),
            // Случайность без инъекции.
            Regex("""\bkotlin\.random\."""),
            Regex("""\bjava\.util\.Random\b"""),
            Regex("""\bRandom\s*\("""),
            Regex("""\bSecureRandom\.getInstance\s*\("""),
            Regex("""\bSecureRandom\s*\(\s*\)"""),
            // Логирование: лог — дело приложения (AD-14).
            Regex("""\bandroid\.util\.Log\b"""),
            Regex("""\bjava\.util\.logging\."""),
            Regex("""\borg\.slf4j\."""),
            Regex("""\btimber\.log\."""),
            // Сериализация и рефлексия.
            Regex("""\bkotlinx\.serialization\."""),
            Regex("""\bcom\.google\.gson\."""),
            Regex("""\bcom\.squareup\.moshi\."""),
            Regex("""\bkotlin\.reflect\."""),
            // Форматирование, зависящее от локали и платформы.
            Regex("""\bjava\.text\."""),
            // Асинхронность: в контракте её нет.
            Regex("""\bkotlinx\.coroutines\."""),
            Regex("""\bsuspend\s+fun\b"""),
            // Приложенческий слой сопряжения удалён в v2 (E01-INV-3, ADR-006):
            // никакой производной ключа, HMAC или подтверждения пары в :protocol.
            Regex("""\bcom\.velocompanion\.protocol\.crypto\b"""),
            Regex("""\bjavax\.crypto\.(KeyAgreement|Mac|SecretKeyFactory|Cipher)\b"""),
            Regex("""\bjavax\.crypto\.spec\.(PBEKeySpec|SecretKeySpec)\b"""),
            Regex(
                """\b(Hkdf[A-Za-z0-9]*|HKDF|PinKdf|PBKDF2|Pbkdf2|Hmac|HMAC|Ecdh[A-Za-z0-9]*|ECDH|KeyConfirmation|PairingKey|pairingKey|PairingTranscript)\b""",
            ),
        )

        /**
         * Вырезает комментарии (включая вложенные блочные, как в Kotlin) и
         * строковые/символьные литералы, но сохраняет тела интерполяций:
         * `"${System.currentTimeMillis()}"` — это вызов часов, а не текст.
         * Переводы строк сохраняются, поэтому номера строк в отчёте совпадают
         * с исходником.
         */
        fun stripCommentsAndStrings(source: String): List<String> {
            val lines = mutableListOf<String>()
            val current = StringBuilder()

            fun flushLine() {
                lines += current.toString()
                current.clear()
            }

            fun appendInterpolationBody(body: String) {
                body.forEach { ch ->
                    if (ch == '\n') flushLine() else current.append(ch)
                }
            }

            var index = 0
            while (index < source.length) {
                when {
                    source[index] == '\n' -> {
                        flushLine()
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
                                    if (source[index] == '\n') flushLine()
                                    index++
                                }
                            }
                        }
                    }

                    source.startsWith("\"\"\"", index) -> {
                        index += 3
                        while (index < source.length) {
                            when {
                                source.startsWith("\"\"\"", index) -> {
                                    index += 3
                                    break
                                }

                                source[index] == '$' && source.getOrNull(index + 1) == '{' -> {
                                    val (next, body) = interpolation(source, index)
                                    appendInterpolationBody(body)
                                    index = next
                                }

                                else -> {
                                    if (source[index] == '\n') flushLine()
                                    index++
                                }
                            }
                        }
                    }

                    source[index] == '"' -> {
                        index++
                        while (index < source.length && source[index] != '"') {
                            when {
                                source[index] == '\\' -> index += 2

                                source[index] == '\n' -> {
                                    flushLine()
                                    index++
                                }

                                source[index] == '$' && source.getOrNull(index + 1) == '{' -> {
                                    val (next, body) = interpolation(source, index)
                                    appendInterpolationBody(body)
                                    index = next
                                }

                                source[index] == '$' && source.getOrNull(index + 1).isIdentifierStart() -> {
                                    index++
                                    val start = index
                                    while (index < source.length && source[index].isIdentifierPart()) index++
                                    current.append(' ').append(source, start, index)
                                }

                                else -> index++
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
            if (current.isNotEmpty()) flushLine()
            return lines
        }

        /** Тело `${...}` без вырезания: границы ищутся по балансу скобок. */
        fun interpolation(source: String, start: Int): Pair<Int, String> {
            var index = start + 2
            var depth = 1
            val body = StringBuilder()
            while (index < source.length) {
                when (source[index]) {
                    '{' -> {
                        depth++
                        body.append('{')
                        index++
                    }

                    '}' -> {
                        depth--
                        index++
                        if (depth == 0) break
                        body.append('}')
                    }

                    else -> {
                        body.append(source[index])
                        index++
                    }
                }
            }
            return index to body.toString()
        }

        fun Char?.isIdentifierStart(): Boolean = this != null && (this == '_' || this.isLetter())

        fun Char.isIdentifierPart(): Boolean = this == '_' || this.isLetterOrDigit()
    }
}
