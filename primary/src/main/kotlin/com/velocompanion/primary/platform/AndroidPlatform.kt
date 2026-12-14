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

/** Возможности платформы: границы 28 (StrongBox), 31 (runtime BLE), 33 (уведомления). */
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

    /** API 33+: без `POST_NOTIFICATIONS` сервис не увидит райдер в шторке (E01-REQ-71). */
    override val requiresNotificationPermission: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /**
     * Порог `primary` — API 29 (INV-11, `minSdk` манифеста).
     *
     * Проверка «лишняя» по данным lint, и это осознанно: манифест не пускает
     * приложение ниже 29, но контракт INV-11 требует, чтобы онбординг
     * останавливался по собственному порогу, а не по обещанию. Флаг проверяется
     * тестом на JVM с подделанными возможностями.
     */
    @SuppressLint("ObsoleteSdkInt")
    override val meetsApiFloor: Boolean = Build.VERSION.SDK_INT >= MIN_SDK

    /** Чтение флага адаптера под `BLUETOOTH_CONNECT`; вызывающий уже спросил фасад. */
    @SuppressLint("MissingPermission")
    private fun adapterSupportsAdvertising(): Boolean =
        adapter?.isMultipleAdvertisementSupported == true

    private companion object {
        /** Ниже этого уровня `primary` не работает (E01-REQ-07, E01-REQ-79). */
        const val MIN_SDK: Int = 29
    }
}

/**
 * Разрешения BLE и уведомлений: имена — из [RuntimePermissions], состояние — из
 * `checkSelfPermission` (ADR-011, E01-REQ-71).
 *
 * Системный диалог показывает `PrimaryActivity`: `registerForActivityResult`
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
