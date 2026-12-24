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
        // Лимиты сопряжения, запись пары и счётчик seq: расхождение здесь
        // означало бы разное окно поиска и разное рукопожатие у двух концов пары.
        pair("pairing/PairingContract.kt", testSource = false),
        // Байты identity-обмена (`ANNOUNCE` и `IDENTITY`) и вердикт по записи
        // пары: сервер и клиент обязаны понимать эти два значения одинаково,
        // иначе «чужая пара» и «своя» читаются по-разному на двух телефонах.
        pair("pairing/IdentityContract.kt", testSource = false),
        // Журнал событий линка: у обоих концов один словарь и одни 8 строк,
        // потому что владелец присылает два скриншота рядом (INV-5).
        pair("link/LinkEventLog.kt", testSource = false),
        // Модель разрешений, часы и Bluetooth-статус: фича видит одни и те же
        // возможности на обоих концах, иначе отказ читается по-разному.
        pair("platform/PlatformContract.kt", testSource = false),
        // UUID сервиса и характеристик: сервер и клиент обязаны считать их
        // одинаково, иначе связь не поднимется вообще.
        pair("link/LinkUuids.kt", testSource = false),

        // Владелец линка: одна и та же жизнь транспорта на обоих концах (F-5).
        pair("link/LinkSlot.kt", testSource = false),
        // Причина отказа линка — общий словарь, а не два разных набора значений.
        pair("link/LinkStartResult.kt", testSource = false),
        // Тема и токены: экраны сопряжения обоих приложений — один продукт, и
        // расхождение в палитре или кеглях обязано валить `check`, а не
        // находиться глазами на двух телефонах (E02-REQ-07, DESIGN.md).
        pair("ui/theme/VeloTokens.kt", testSource = false),
        pair("ui/theme/Theme.kt", testSource = false),
        pair("ui/theme/Contrast.kt", testSource = false),
        pair("ui/theme/PlatformTypeface.kt", testSource = false),
    )

    /**
     * Пакеты, где каждый `.kt` в `src/main` обязан быть объяснён: либо он в
     * [PAIRS] (зеркало, содержимое сверяется), либо в списке роли ниже
     * (роль, а не копия). Так файл, добавленный только в одно приложение, не
     * проскакивает мимо сверки (F-9).
     */
    val COVERED_PREFIXES: List<String> = listOf("pairing/", "link/", "platform/")

    /** Файлы, которые существуют только на `primary` и не зеркалируются. */
    val PRIMARY_ONLY: List<String> = listOf(
        only("primary", "pairing/PairingState.kt"),
        only("primary", "pairing/PairingCoordinator.kt"),
        only("primary", "pairing/PrimaryPairingScreen.kt"),
        // Отладочные сценарии экрана сопряжения: у эмулятора нет ни рекламы, ни
        // системного bond, поэтому состояния «проверяем связь» и «не отвечает»
        // иначе не снять (инструмент разработки, в release его нет).
        only("primary", "pairing/PairingDemo.kt"),
        only("primary", "pairing/GatedSender.kt"),
        only("primary", "link/BlePrimaryTransport.kt"),
        // Чтение CCCD на сервере: включение и снятие подписки — два разных
        // факта, которые экран обязан различать без таймаута.
        only("primary", "link/CccdSubscription.kt"),
        // Коды `AdvertiseCallback`: словарь сервера, у клиента своего скана нет
        // (ADR-006, hotfix 0.3.1).
        only("primary", "link/AdvertiseCodes.kt"),
        // Платформенные реализации primary: часы, разрешения, адаптер,
        // идентификатор устройства и запись пары (ключей в ней нет — ADR-006).
        only("primary", "platform/AndroidPlatform.kt"),
        // Короткий PARTIAL wake lock разрешён только primary (E01-REQ-85/86).
        only("primary", "platform/PrimaryWakeLock.kt"),
        // Special access к уведомлениям: только на primary (E04-REQ-05..07, AD-11).
        only("primary", "platform/NotificationListenerAccess.kt"),
    )

    /**
     * Файлы, которые существуют только на `companion` и не зеркалируются.
     *
     * Своего хранилища пары у руля нет: оно живёт в
     * `platform/AndroidPlatform.kt` рядом с идентификатором устройства, как и на
     * `primary` — запись пары состоит из фактов, а ключей у пары больше нет
     * (ADR-006), поэтому Keystore-обёртки в этом модуле не существует.
     */
    val COMPANION_ONLY: List<String> = listOf(
        only("companion", "pairing/CompanionPairingState.kt"),
        only("companion", "pairing/PairingClient.kt"),
        // Что делает «Повторить»: починка тупика, поэтому решение вынесено в
        // чистую функцию и проверяется на JVM.
        only("companion", "pairing/RetryPolicy.kt"),
        only("companion", "link/BleCompanionTransport.kt"),
        // Решение о переподписке на CCCD после bond: значение, а не `if` в
        // колбэке — иначе момент, когда подписка теряется, виден только на
        // телефоне (hotfix 0.3.4).
        only("companion", "link/BondSubscription.kt"),
        // Автоповтор подписки после подтверждённой identity: расписание с
        // бэкоффом — значение, которое JVM-тесты проверяют без радио.
        only("companion", "link/SubscriptionRetry.kt"),
        // Frame-flow watchdog (bug 17): only the client watches frames arriving
        // from the primary; the server side has no matching wait.
        only("companion", "link/FrameFlowWatchdog.kt"),
        // GATT connection setup: one request at a time, MTU then discovery
        // (bug 1.11). The server has no such sequence.
        only("companion", "link/GattSetup.kt"),
        // One outstanding GATT request at a time across CCCD, announce, read and
        // frame writes, held until its callback (bug 1.12). Client-only.
        only("companion", "link/GattOperationGate.kt"),
        // Автоподключение: расписание 1/2/4/8/15 с, джиттер, скан-резерв и
        // жизненный цикл — политика, которую проверяет JVM, без радио.
        only("companion", "link/AutoConnectSupervisor.kt"),
        // Каденция time_sync и выбор смещения по минимальному RTT (E01-REQ-59/60).
        only("companion", "pairing/TimeSyncExchange.kt"),
        // Выбор адреса при скане — забота клиента; сервер адресов не выбирает.
        only("companion", "link/PeerSelector.kt"),
        // Коды `ScanCallback` и бюджет пяти запусков в 30 секунд: словарь
        // клиента, у сервера своего скана нет (hotfix 0.3.1).
        only("companion", "link/ScanThrottle.kt"),
        only("companion", "platform/AndroidPlatform.kt"),
    )

    fun register(project: Project) {
        val root = project.rootProject
        val inputs = project.objects.fileCollection()
        PAIRS.forEach { (canonical, mirrored) ->
            inputs.from(root.file(canonical), root.file(mirrored))
        }
        PRIMARY_ONLY.forEach { inputs.from(root.file(it)) }
        COMPANION_ONLY.forEach { inputs.from(root.file(it)) }

        val parity = project.tasks.register(TASK_NAME, AppCopyParityTask::class.java) {
            group = "verification"
            description = "Сверка копий :companion с каноном :primary: множество, содержимое и покрытие пакетов."
            pairs.set(PAIRS.map { (canonical, mirrored) -> "$canonical$SEPARATOR$mirrored" })
            files.from(inputs)
            canonicalSrc.set(root.layout.projectDirectory.dir("$PRIMARY_ROOT"))
            mirroredSrc.set(root.layout.projectDirectory.dir("$COMPANION_ROOT"))
            rootDir.set(root.layout.projectDirectory)
            coveredPrefixes.set(COVERED_PREFIXES)
            primaryOnly.set(PRIMARY_ONLY)
            companionOnly.set(COMPANION_ONLY)
        }
        project.tasks.named("check").configure { dependsOn(parity) }
    }

    private fun pair(file: String, testSource: Boolean): Pair<String, String> {
        val canonicalPackage = if (testSource) PRIMARY_TEST_PACKAGE else PRIMARY_PACKAGE
        val mirroredPackage = if (testSource) COMPANION_TEST_PACKAGE else COMPANION_PACKAGE
        return "$PRIMARY_ROOT/$canonicalPackage/$file" to "$COMPANION_ROOT/$mirroredPackage/$file"
    }

    /** Путь файла `src/main` одного приложения от корня сборки. */
    private fun only(module: String, file: String): String =
        "$module/src/main/kotlin/com/velocompanion/$module/$file"

    private const val SEPARATOR: Char = '|'
}
