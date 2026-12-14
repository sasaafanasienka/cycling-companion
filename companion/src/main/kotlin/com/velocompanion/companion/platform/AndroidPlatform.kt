package com.velocompanion.companion.platform

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock

/**
 * Android-реализации фасада ADR-011 для `companion`: единственные файлы
 * приложения, которым разрешено знать номер API и спрашивать `Context`.
 *
 * Скан на API 26–30 требует ещё и локации (иначе `BluetoothLeScanner` не отдаёт
 * результатов), поэтому `PlatformCapabilities.requiresLocationForScan` здесь не
 * декоративен, а условие работы поиска `primary`.
 */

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

    /**
     * `companion` не показывает уведомлений в этой истории: зона уведомлений —
     * E04, а foreground-сервис приходит с s07. Спрашивать нечего.
     */
    override val requiresNotificationPermission: Boolean = false

    /**
     * Порог `companion` — API 26 (INV-11, `minSdk` манифеста).
     *
     * Проверка «лишняя» по данным lint, и это осознанно: манифест не пускает
     * приложение ниже 26, но контракт INV-11 требует, чтобы онбординг
     * останавливался по собственному порогу, а не по обещанию. Флаг проверяется
     * тестом на JVM с подделанными возможностями.
     */
    @SuppressLint("ObsoleteSdkInt")
    override val meetsApiFloor: Boolean = Build.VERSION.SDK_INT >= MIN_SDK

    @SuppressLint("MissingPermission")
    private fun adapterSupportsAdvertising(): Boolean =
        adapter?.isMultipleAdvertisementSupported == true

    private companion object {
        /** Ниже этого уровня `companion` не работает (E01-REQ-06, E01-REQ-79). */
        const val MIN_SDK: Int = 26
    }
}

/**
 * Разрешения: только чтение состояния через [RuntimePermissions] — имена
 * записаны в одном месте (E01-REQ-70, ADR-011).
 *
 * Системный диалог показывает `CompanionActivity`: `registerForActivityResult`
 * принадлежит Activity, а фасад отвечает, чего не хватает до и после.
 */
class AndroidPermissionGateway(
    private val context: Context,
    private val capabilities: PlatformCapabilities,
) : PermissionGateway {

    override fun bleAccess(needed: Set<BleAccess>): PermissionState {
        val missing = missing(requiredPermissions(needed))
        return if (missing.isEmpty()) {
            PermissionState.Granted
        } else {
            // Текст идёт райдеру, а не разработчику: имена разрешений платформы
            // ему ничего не говорят, и они остаются в журнале, не на экране.
            PermissionState.Denied(needed, "нет разрешения Bluetooth")
        }
    }

    override fun requiredPermissions(needed: Set<BleAccess>): List<String> =
        RuntimePermissions.forBle(needed, capabilities)

    override fun missing(permissions: List<String>): List<String> = permissions.filter { permission ->
        context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
    }
}

/** Монотонные часы: таймаут `ack` в 500 мс не зависит от перевода часов. */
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
 * Он входит в соль пары, поэтому обязан переживать перезапуск: сброс означал бы
 * `pairingKey`, который больше не выводится на обеих сторонах.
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
