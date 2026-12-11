package com.velocompanion.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

/**
 * Сверка копий `:companion` с каноном `:primary` (ADR-014, alternatives п. 5).
 *
 * Тестовый шов и очередь продублированы в двух приложениях сознательно: общего
 * модуля нет (ADR-001), а `:protocol` закрыт для корутин и `Flow` (ADR-003).
 * Дублирование держится не обещанием, а этой задачей, и у неё две проверки.
 *
 * **Множество файлов.** Все `.kt` под `**\/ble/` в обоих приложениях обязаны
 * совпадать по относительному пути и ровно соответствовать объявленным парам.
 * Так ловится и «файл появился только в одной копии», и «седьмую пару забыли
 * вписать в список»: захардкоженный список пар сам по себе не заметил бы
 * ни того, ни другого.
 *
 * **Содержимое пары.** Файлы сравниваются построчно после нормализации: срезан
 * UTF-8 BOM, `CRLF` приведён к `LF`, строка `package ...` обезличена — она и
 * только она отличается между `com.velocompanion.primary.ble` и
 * `com.velocompanion.companion.ble`. Всё остальное, включая отступы, комментарии
 * и порядок тестов, обязано совпадать; в сообщении о расхождении пробельные
 * различия показаны явно (`·` вместо пробела, `→` вместо табуляции, длина
 * строки), иначе дрейф только в отступах выглядел бы как две одинаковые строки.
 *
 * Новый модуль для этого не нужен: задача живёт в `build-logic` и висит на
 * `check` того модуля, который является копией.
 */
@DisableCachingByDefault(because = "Дешёвое построчное сравнение и обход двух каталогов ble")
abstract class AppCopyParityTask : DefaultTask() {

    /**
     * Пары «канон|копия», пути от корня сборки. Разделитель — `|`: он не
     * встречается ни в одном пути репозитория, в отличие от `:`, которым
     * начинаются имена модулей.
     */
    @get:Input
    abstract val pairs: ListProperty<String>

    /** Те же файлы как входы задачи, чтобы `check` перезапускался при правке. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val files: ConfigurableFileCollection

    /** Корень исходников канона (`primary/src`): по нему сверяется множество. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val canonicalSrc: DirectoryProperty

    /** Корень исходников копии (`companion/src`). */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val mirroredSrc: DirectoryProperty

    /** Пакеты, где каждый файл `src/main` обязан быть зеркалом или файлом роли. */
    @get:Input
    abstract val coveredPrefixes: ListProperty<String>

    /** Файлы `src/main`, существующие только на `primary` (роль, не копия). */
    @get:Input
    abstract val primaryOnly: ListProperty<String>

    /** Файлы `src/main`, существующие только на `companion` (роль, не копия). */
    @get:Input
    abstract val companionOnly: ListProperty<String>

    @get:Internal
    abstract val rootDir: DirectoryProperty

    @TaskAction
    fun verify() {
        val root = rootDir.get().asFile
        val problems = mutableListOf<String>()

        val declared = pairs.get().map { entry ->
            val separator = entry.indexOf(PAIR_SEPARATOR)
            require(separator > 0) { "пара без разделителя '$PAIR_SEPARATOR': $entry" }
            entry.substring(0, separator) to entry.substring(separator + 1)
        }

        checkFileSet(
            problems = problems,
            side = "primary",
            appPackage = CANONICAL_PACKAGE,
            srcRoot = canonicalSrc.get().asFile,
            // Сверка множества касается только `ble/`: пары вне его объявлены
            // явно и проверяются содержимым, а не обходом каталога.
            declared = declared.map { (canonical, _) -> canonical }.filter { it.contains(BLE_SEGMENT) },
        )
        checkFileSet(
            problems = problems,
            side = "companion",
            appPackage = MIRRORED_PACKAGE,
            srcRoot = mirroredSrc.get().asFile,
            declared = declared.map { (_, mirrored) -> mirrored }.filter { it.contains(BLE_SEGMENT) },
        )

        declared.forEach { (canonicalPath, mirroredPath) ->
            val canonical = File(root, canonicalPath)
            val mirrored = File(root, mirroredPath)

            if (!canonical.isFile) {
                problems += "$canonicalPath: канонический файл не найден"
                return@forEach
            }
            if (!mirrored.isFile) {
                problems += "$mirroredPath: копия не найдена (канон — $canonicalPath)"
                return@forEach
            }

            val expected = normalizedLines(canonical)
            val actual = normalizedLines(mirrored)
            if (expected == actual) return@forEach

            problems += describe(canonicalPath, mirroredPath, expected, actual)
        }

        checkCoveredPrefixes(
            problems = problems,
            side = "primary",
            appPackage = CANONICAL_PACKAGE,
            srcRoot = canonicalSrc.get().asFile,
            declared = declared.map { (canonical, _) -> canonical },
            roleOnly = primaryOnly.get().toList(),
        )
        checkCoveredPrefixes(
            problems = problems,
            side = "companion",
            appPackage = MIRRORED_PACKAGE,
            srcRoot = mirroredSrc.get().asFile,
            declared = declared.map { (_, mirrored) -> mirrored },
            roleOnly = companionOnly.get().toList(),
        )

        if (problems.isNotEmpty()) {
            throw GradleException(
                buildString {
                    appendLine(
                        "Копии :companion разошлись с каноном :primary (ADR-014, alternatives п. 5):",
                    )
                    problems.forEach { appendLine("  $it") }
                    appendLine(
                        "  Копии отличаются только строкой 'package'. Правьте канон в :primary " +
                            "и переносите файл в :companion целиком, а не по частям. " +
                            "Новый файл в ble/ заявляйте в AppCopyParity.PAIRS.",
                    )
                },
            )
        }
    }

    /**
     * Сверка множества: каждый `.kt` под `**\/ble/` стороны обязан быть объявлен
     * в парах, а объявленный — существовать. Относительный путь нормализуется
     * по имени приложения, поэтому пары `main` и `test` сравниваются отдельно,
     * а не смешиваются по имени файла.
     */
    private fun checkFileSet(
        problems: MutableList<String>,
        side: String,
        appPackage: String,
        srcRoot: File,
        declared: List<String>,
    ) {
        if (!srcRoot.isDirectory) {
            problems += "primary/src или companion/src не найден: $srcRoot"
            return
        }

        val actual = bleSources(srcRoot, appPackage)
        val expected = declared.map { path ->
            path.substringAfter("$side/src/", missingDelimiterValue = path)
                .replace("/com/velocompanion/$appPackage/", "/com/velocompanion/app/")
        }.toSet()

        (actual - expected).sorted().forEach { path ->
            problems += "$side: $path не заявлен в AppCopyParity.PAIRS — такой файл не сверяется"
        }
        (expected - actual).sorted().forEach { path ->
            problems += "$side: $path заявлен в AppCopyParity.PAIRS, но файла нет"
        }
    }

    /**
     * Покрытие объявленных пакетов (F-9): в `src/main` каждого приложения каждый
     * `.kt` под [coveredPrefixes] обязан быть либо зеркалом из пар, либо файлом
     * роли из списка. Так «файл появился только в `:companion`» и «добавили в
     * оба, но забыли объявить» снова валят `check`, хотя содержимое ролей разное
     * по определению.
     */
    private fun checkCoveredPrefixes(
        problems: MutableList<String>,
        side: String,
        appPackage: String,
        srcRoot: File,
        declared: List<String>,
        roleOnly: List<String>,
    ) {
        val mainRoot = File(srcRoot, "main")
        if (!mainRoot.isDirectory) {
            problems += "$side/src/main не найден: $mainRoot"
            return
        }
        val prefixes = coveredPrefixes.get().toList()

        val actual = mainRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(srcRoot).invariantSeparatorsPath }
            .filter { path -> prefixes.any { path.contains("/$it") } }
            .map { path -> anonymize(path, appPackage) }
            .toSet()

        val expected = (declared + roleOnly)
            .filter { path -> prefixes.any { path.contains("/$it") } }
            .map { path -> anonymize(path.substringAfter("$side/src/", path), appPackage) }
            .toSet()

        (actual - expected).sorted().forEach { path ->
            problems += "$side: $path не заявлен ни в AppCopyParity.PAIRS, ни в списке роли — такой файл не сверяется"
        }
        (expected - actual).sorted().forEach { path ->
            problems += "$side: $path заявлен парой или ролью, но файла нет"
        }
    }

    /** Путь с обезличенным именем приложения, чтобы сравнивать стороны. */
    private fun anonymize(path: String, appPackage: String): String =
        path.replace("/com/velocompanion/$appPackage/", "/com/velocompanion/app/")

    /** Все `.kt` под `**\/ble/`, пути от `src` с обезличенным именем приложения. */
    private fun bleSources(srcRoot: File, appPackage: String): Set<String> =
        srcRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(srcRoot).invariantSeparatorsPath }
            .filter { path -> path.contains("/ble/") }
            .map { path -> path.replace("/com/velocompanion/$appPackage/", "/com/velocompanion/app/") }
            .toSet()

    private fun describe(
        canonicalPath: String,
        mirroredPath: String,
        expected: List<String>,
        actual: List<String>,
    ): String {
        val shared = minOf(expected.size, actual.size)
        val index = (0 until shared).firstOrNull { expected[it] != actual[it] }
        return if (index == null) {
            "«$mirroredPath» повторяет «$canonicalPath» только до строки $shared: " +
                "канон ${expected.size} строк, копия ${actual.size}"
        } else {
            buildString {
                append("«$mirroredPath» расходится с «$canonicalPath» в строке ${index + 1}: ")
                appendLine()
                append("    канон: ${visible(expected[index])}")
                appendLine()
                append("    копия: ${visible(actual[index])}")
            }
        }
    }

    /** Пробельные различия должны быть видны: иначе две строки выглядят одинаково. */
    private fun visible(line: String): String =
        line.replace("\t", "→").replace(" ", "·") + " [len=${line.length}]"

    /**
     * Строки файла после нормализации: BOM срезан, переводы строк приведены к
     * `LF`, строка пакета обезличена. Пустой хвост от финального перевода строки
     * не учитывается — иначе файл с `\n` в конце и без него считались бы
     * разными.
     */
    private fun normalizedLines(file: File): List<String> {
        val text = file.readText(Charsets.UTF_8).removePrefix(BOM)
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        return lines.map { line ->
            if (line.startsWith(PACKAGE_PREFIX)) {
                PACKAGE_PREFIX
            } else {
                // Импорты и ссылки на собственный пакет приложения отличаются так
                // же, как строка `package`: без обезличивания пара Keystore-обёртки
                // не сверялась бы вовсе.
                line.replace("com.velocompanion.$CANONICAL_PACKAGE", ANONYMOUS_APP)
                    .replace("com.velocompanion.$MIRRORED_PACKAGE", ANONYMOUS_APP)
            }
        }.dropLastWhile { it.isEmpty() }
    }

    private companion object {
        const val PAIR_SEPARATOR: Char = '|'
        const val PACKAGE_PREFIX: String = "package "
        const val BOM: String = "\uFEFF"
        const val BLE_SEGMENT: String = "/ble/"
        const val CANONICAL_PACKAGE: String = "primary"
        const val MIRRORED_PACKAGE: String = "companion"
        const val ANONYMOUS_APP: String = "com.velocompanion.app"
    }
}
