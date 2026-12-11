package com.velocompanion.companion.platform

/**
 * Платформенные абстракции ADR-011, общие для обоих приложений.
 *
 * `Build.VERSION.SDK_INT` разрешён только в пакете `platform/`; наружу пакет
 * отдаёт не номер версии, а возможность: [PlatformCapabilities] — что умеет
 * устройство, [PermissionGateway] — что разрешено, [MonotonicClock] — время,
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
 * локация), 28 (StrongBox). Номера версий не выходят за пределы `platform/`.
 */
interface PlatformCapabilities {

    /** API 31+: `BLUETOOTH_SCAN`/`ADVERTISE`/`CONNECT` — runtime-разрешения. */
    val requiresBleRuntimePermissions: Boolean

    /** API 26–30: без `ACCESS_FINE_LOCATION` скан не отдаёт результатов. */
    val requiresLocationForScan: Boolean

    /** Умеет ли адаптер объявлять сервис (`BluetoothLeAdvertiser`). */
    val supportsLeAdvertising: Boolean

    /** API 28+: StrongBox доступен как необязательный апгрейд Keystore. */
    val supportsStrongBox: Boolean
}

/**
 * Запрос и состояние доступа. Полный онбординг разрешений — история s06
 * (E01-REQ-70..81); здесь фасад только отвечает, что есть сейчас, и называет
 * список разрешений, которые понадобятся.
 */
interface PermissionGateway {

    /** Доступ к перечисленным возможностям прямо сейчас. */
    fun bleAccess(needed: Set<BleAccess>): PermissionState

    /** Имена разрешений платформы для шага онбординга; пусто, если не нужны. */
    fun requiredPermissions(needed: Set<BleAccess>): List<String>
}

/**
 * Монотонные часы. Окно сопряжения в 5 минут и таймаут `ack` в 500 мс
 * меряются только ими: перевод часов райдером не должен ни закрывать окно
 * раньше, ни открывать его позже.
 */
fun interface MonotonicClock {
    fun nowMillis(): Long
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
