package com.velocompanion.companion.platform

/**
 * Платформенные абстракции ADR-011, общие для обоих приложений.
 *
 * `Build.VERSION.SDK_INT` разрешён только в пакете `platform/`; наружу пакет
 * отдаёт не номер версии, а возможность: [PlatformCapabilities] — что умеет
 * устройство, [PermissionGateway] — что разрешено, [RuntimePermissions] — какие
 * имена разрешений за это отвечают, [MonotonicClock] — время,
 * [BluetoothStatusSource] — включён ли адаптер. Фича видит значения этих типов
 * и не знает, на какой версии Android она живёт.
 *
 * Файл обязан быть буквально одинаковым в обоих приложениях: расхождение здесь
 * означало бы разные ответы на один и тот же отказ (проверяется
 * `checkAppCopyParity`).
 */

/** Что именно нужно от Bluetooth; по этому набору [PermissionGateway] отвечает. */
enum class BleAccess {

    /** Поиск `primary` с руля (E01-REQ-70, s06 — запрос, здесь — состояние). */
    SCAN,

    /** Объявление сервиса на `primary` (E01-REQ-41). */
    ADVERTISE,

    /** Подключение и запись в характеристику с обеих сторон. */
    CONNECT,
}

/**
 * Состояние доступа — значение, а не исключение (ADR-011, INV-5).
 *
 * `Denied` называет недостающий доступ, чтобы экран показал причину и одно
 * действие, а не «что-то не так»; `Unavailable` — случай, когда доступа нет в
 * принципе (нет адаптера, платформа не поддерживает).
 */
sealed interface PermissionState {

    data object Granted : PermissionState

    data class Denied(val missing: Set<BleAccess>, val reason: String) : PermissionState

    data class Unavailable(val reason: String) : PermissionState
}

/**
 * Флаги платформы: границы 31 (runtime-разрешения BLE), 26–30 (скану нужна
 * локация), 33 (`POST_NOTIFICATIONS`), 28 (StrongBox) и собственный порог
 * приложения (26 у `companion`, 29 у `primary`, INV-11).
 *
 * Номера версий не выходят за пределы `platform/`.
 */
interface PlatformCapabilities {

    /** API 31+: `BLUETOOTH_SCAN`/`ADVERTISE`/`CONNECT` — runtime-разрешения. */
    val requiresBleRuntimePermissions: Boolean

    /** API 26–30: без `ACCESS_FINE_LOCATION` скан не отдаёт результатов. */
    val requiresLocationForScan: Boolean

    /** Умеет ли адаптер объявлять сервис (`BluetoothLeAdvertiser`). */
    val supportsLeAdvertising: Boolean

    /** API 33+: `POST_NOTIFICATIONS` — runtime-разрешение (E01-REQ-71). */
    val requiresNotificationPermission: Boolean

    /**
     * Не ниже ли устройство собственного порога приложения (INV-11).
     *
     * Манифест уже не даёт установиться ниже `minSdk`, поэтому ответ на
     * настоящем устройстве всегда `true`; флаг существует, чтобы онбординг
     * останавливался по контракту, а не по обещанию, и проверялся на JVM.
     */
    val meetsApiFloor: Boolean

    /**
     * Версия платформы одним фактом для строки «Диагностика»: «Android 14 (API 34)».
     *
     * Номер API не выходит за пакет `platform/`: фича получает готовый текст и
     * по-прежнему не знает, на какой версии она живёт (ADR-011).
     */
    val androidVersion: String
}

/**
 * Имена runtime-разрешений — единственное место, где они записаны (E01-REQ-70,
 * E01-REQ-71).
 *
 * Онбординг и [PermissionGateway] читают один и тот же список, поэтому
 * проверенные в тестах имена — это ровно те имена, которые уходят в системный
 * диалог. До 31 BLE-разрешения установочные, до 33 уведомления не спрашиваются:
 * список получается пустым, и запрашивать нечего.
 */
object RuntimePermissions {

    /**
     * Литералы, а не `android.Manifest.permission.*`: файл остаётся чистым и
     * проверяется на JVM, а значения — стабильные строки платформы, которые не
     * менялись с момента появления разрешения.
     */

    /** API 31+: поиск BLE-устройств. */
    val BLUETOOTH_SCAN: String = "android.permission.BLUETOOTH_SCAN"

    /** API 31+: объявление сервиса. */
    val BLUETOOTH_ADVERTISE: String = "android.permission.BLUETOOTH_ADVERTISE"

    /** API 31+: подключение к устройству и его имя. */
    val BLUETOOTH_CONNECT: String = "android.permission.BLUETOOTH_CONNECT"

    /** API 26–30: без локации скан не отдаёт результатов. */
    val ACCESS_FINE_LOCATION: String = "android.permission.ACCESS_FINE_LOCATION"

    /** С API 31 точную локацию просят вместе с приблизительной (CoarseFineLocation). */
    val ACCESS_COARSE_LOCATION: String = "android.permission.ACCESS_COARSE_LOCATION"

    /** API 33+: показ уведомлений. */
    val POST_NOTIFICATIONS: String = "android.permission.POST_NOTIFICATIONS"

    /** Разрешения под перечисленные возможности; до 31 список пуст. */
    fun forBle(needed: Set<BleAccess>, capabilities: PlatformCapabilities): List<String> =
        buildList {
            if (capabilities.requiresBleRuntimePermissions) {
                if (BleAccess.SCAN in needed) add(BLUETOOTH_SCAN)
                if (BleAccess.ADVERTISE in needed) add(BLUETOOTH_ADVERTISE)
                if (BleAccess.CONNECT in needed) add(BLUETOOTH_CONNECT)
            }
            if (capabilities.requiresLocationForScan && BleAccess.SCAN in needed) {
                add(ACCESS_FINE_LOCATION)
            }
        }.distinct()

    /** Разрешения на уведомления; до 33 платформа их не требует. */
    fun forNotifications(capabilities: PlatformCapabilities): List<String> =
        if (capabilities.requiresNotificationPermission) listOf(POST_NOTIFICATIONS) else emptyList()

    /**
     * Разрешения собственного GNSS-резерва `companion` (E03-REQ-78, 88):
     * точная и приблизительная локация. Запрашиваются через онбординг вместе
     * с остальными разрешениями; сам экран поездки запросов не делает.
     */
    fun forOwnLocation(): List<String> = listOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
}

/**
 * Запрос и состояние доступа (ADR-011).
 *
 * Онбординг s06 спрашивает здесь имена для системного диалога и состояние
 * после него; сам диалог показывает `Activity`, потому что `registerForActivityResult`
 * живёт в UI, а не в фасаде.
 */
interface PermissionGateway {

    /** Доступ к перечисленным возможностям прямо сейчас. */
    fun bleAccess(needed: Set<BleAccess>): PermissionState

    /** Имена разрешений платформы для шага онбординга; пусто, если не нужны. */
    fun requiredPermissions(needed: Set<BleAccess>): List<String>

    /**
     * Каких из перечисленных разрешений не хватает; пустой список — выданы все.
     *
     * Проверка идёт по именам, а не по [BleAccess]: так уведомления и локация
     * проверяются тем же кодом, что и Bluetooth, без второго словаря.
     */
    fun missing(permissions: List<String>): List<String>
}

/**
 * Монотонные часы. Окно поиска в 30 секунд и пауза перезапуска рекламы в 15
 * секунд меряются только ими: перевод часов райдером не должен ни обрывать
 * поиск раньше, ни открывать его позже.
 */
fun interface MonotonicClock {
    fun nowMillis(): Long
}

/**
 * Wall clock for the human-readable `wall` field of the session journal.
 *
 * Only the journal reads it; measurements use [MonotonicClock]. It is a seam so
 * the line format stays byte-deterministic in JVM tests.
 */
fun interface WallClock {
    fun nowEpochMillis(): Long
}

/** Состояние адаптера — значение, без диалогов и исключений (INV-5). */
enum class BluetoothStatus {
    ON,
    OFF,
    NO_ADAPTER,
}

/** Источник состояния адаптера; Android-реализация живёт в `AndroidPlatform`. */
interface BluetoothStatusSource {
    fun status(): BluetoothStatus
}
