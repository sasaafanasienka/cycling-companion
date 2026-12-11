package com.velocompanion.primary.platform

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock

/**
 * Android-реализации фасада ADR-011 для `primary`: единственные файлы
 * приложения, которым разрешено знать номер API и спрашивать `Context`.
 *
 * Graceful degradation (INV-5) начинается здесь: ни один метод не бросает
 * исключение и не показывает диалог, всё заканчивается значением
 * [PermissionState], [BluetoothStatus] или флагом возможности.
 */

/** Возможности платформы: границы 28 (StrongBox), 31 (runtime BLE). */
class AndroidPlatformCapabilities(context: Context) : PlatformCapabilities {

    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    override val requiresBleRuntimePermissions: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    override val requiresLocationForScan: Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S

    override val supportsLeAdvertising: Boolean get() = adapterSupportsAdvertising()

    override val supportsStrongBox: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    /** Чтение флага адаптера под `BLUETOOTH_CONNECT`; вызывающий уже спросил фасад. */
    @SuppressLint("MissingPermission")
    private fun adapterSupportsAdvertising(): Boolean =
        adapter?.isMultipleAdvertisementSupported == true
}

/**
 * Разрешения BLE — только чтение состояния.
 *
 * Запрос и тексты «зачем» принадлежат онбордингу s06 (E01-REQ-70..81); здесь
 * фасад отвечает, что есть сейчас, чтобы экран сопряжения показал явный отказ,
 * а не пустой список устройств.
 */
class AndroidPermissionGateway(
    private val context: Context,
    private val capabilities: PlatformCapabilities,
) : PermissionGateway {

    override fun bleAccess(needed: Set<BleAccess>): PermissionState {
        if (!capabilities.requiresBleRuntimePermissions) return PermissionState.Granted
        val missing = needed.filter { access ->
            permissionsFor(access).any { permission ->
                context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
            }
        }.toSet()
        return if (missing.isEmpty()) {
            PermissionState.Granted
        } else {
            PermissionState.Denied(missing, "нет разрешений Bluetooth: ${missing.joinToString()}")
        }
    }

    override fun requiredPermissions(needed: Set<BleAccess>): List<String> =
        needed.flatMap { permissionsFor(it) }.distinct()

    @SuppressLint("InlinedApi")
    private fun permissionsFor(access: BleAccess): List<String> = buildList {
        if (!capabilities.requiresBleRuntimePermissions) return@buildList
        when (access) {
            BleAccess.SCAN -> add(android.Manifest.permission.BLUETOOTH_SCAN)
            BleAccess.ADVERTISE -> add(android.Manifest.permission.BLUETOOTH_ADVERTISE)
            BleAccess.CONNECT -> add(android.Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (capabilities.requiresLocationForScan && access == BleAccess.SCAN) {
            add(android.Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
}

/** Монотонные часы: окно и таймауты не зависят от перевода часов. */
object SystemMonotonicClock : MonotonicClock {
    override fun nowMillis(): Long = SystemClock.elapsedRealtime()
}

/** Состояние адаптера как значение; `BluetoothAdapter.getState` не бросает. */
class AndroidBluetoothStatusSource(private val context: Context) : BluetoothStatusSource {

    @SuppressLint("MissingPermission")
    override fun status(): BluetoothStatus {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return BluetoothStatus.NO_ADAPTER
        return if (adapter.isEnabled) BluetoothStatus.ON else BluetoothStatus.OFF
    }
}

/**
 * Идентификатор устройства — 8 байт, как `deviceId` в `hello` (ADR-005).
 *
 * Генерируется один раз и живёт в приватных настройках приложения: он не секрет
 * (это часть соли пары), но обязан переживать перезапуск, иначе `pairingKey`
 * перестанет выводиться на обеих сторонах одинаково.
 */
class DeviceIdentity(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    init {
        if (!prefs.contains(KEY)) {
            val bytes = ByteArray(DEVICE_ID_BYTES)
            java.security.SecureRandom().nextBytes(bytes)
            prefs.edit().putString(KEY, java.util.Base64.getEncoder().encodeToString(bytes)).apply()
        }
    }

    fun deviceId(): ByteArray {
        val stored = prefs.getString(KEY, null) ?: return ByteArray(DEVICE_ID_BYTES)
        return java.util.Base64.getDecoder().decode(stored).copyOf(DEVICE_ID_BYTES)
    }

    private companion object {
        const val PREFS: String = "velocompanion.link"
        const val KEY: String = "device_id"
        const val DEVICE_ID_BYTES: Int = 8
    }
}
