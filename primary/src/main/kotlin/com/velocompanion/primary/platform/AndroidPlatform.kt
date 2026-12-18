package com.velocompanion.primary.platform

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import com.velocompanion.primary.location.PositionFix
import com.velocompanion.primary.location.PositionSource
import com.velocompanion.primary.pairing.BondedPeer
import com.velocompanion.primary.pairing.BondedTransport
import com.velocompanion.primary.pairing.PairingRecord
import com.velocompanion.primary.pairing.PairingRecordStore
import com.velocompanion.primary.pairing.identityAddressFor
import com.velocompanion.primary.session.BatterySource
import com.velocompanion.protocol.payload.TelemetryPayload
import androidx.core.content.edit
import java.util.Base64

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

    /**
     * Факт для строки «Диагностика»: «Android 14 (API 34)».
     *
     * Здесь и только здесь номер API превращается в текст: райдеру нужна
     * версия Android, чтобы отличить «телефон не тот» от «разрешение не то», а
     * фиче по-прежнему запрещено знать номер (ADR-011).
     */
    override val androidVersion: String =
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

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

/** Wall clock for the human-readable journal field only. */
object SystemWallClock : WallClock {
    override fun nowEpochMillis(): Long = System.currentTimeMillis()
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
 * Реальный источник позиции `primary` поверх `LocationManager` (ADR-007, ADR-010).
 *
 * GNSS включается только на время сессии: `start` просит `GPS_PROVIDER` с
 * интервалом 1 с и `minUpdateInterval` 500 мс, если разрешение выдано и
 * провайдер включён; `stop` снимает обновления. Без разрешения, без адаптера
 * или с выключенной локацией источник молчит — движок метрик тогда отдаёт
 * скорость 0 и не растит дистанцию, а не выдумывает фикс (INV-5).
 *
 * Здесь же переводится `Location` в `PositionFix`: наружу не выходит ни один
 * `android.*`, движок остаётся JVM-тестируемым.
 */
@SuppressLint("MissingPermission")
class AndroidLocationSource(private val context: Context) : PositionSource {

    private val manager: LocationManager? =
        context.getSystemService(LocationManager::class.java)
    private var listener: LocationListener? = null
    private var sink: ((PositionFix) -> Unit)? = null

    override fun start(sink: (PositionFix) -> Unit) {
        stop()
        this.sink = sink
        val locationManager = manager ?: return
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val provider = PROVIDERS.firstOrNull { candidate ->
            runCatching { locationManager.isProviderEnabled(candidate) }.getOrDefault(false)
        } ?: return
        val locationListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                sink(location.toPositionFix())
            }

            @Deprecated("Deprecated in the platform API")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit
        }
        listener = locationListener
        try {
            locationManager.requestLocationUpdates(
                provider,
                UPDATE_INTERVAL_MILLIS,
                MIN_DISTANCE_METERS,
                locationListener,
                Looper.getMainLooper(),
            )
        } catch (refused: SecurityException) {
            listener = null
            this.sink = null
        } catch (invalid: IllegalArgumentException) {
            listener = null
            this.sink = null
        }
    }

    override fun stop() {
        val active = listener ?: return
        listener = null
        sink = null
        try {
            manager?.removeUpdates(active)
        } catch (ignored: RuntimeException) {
            // Провайдер уже исчез: снимать нечего.
        }
    }

    private fun Location.toPositionFix(): PositionFix = PositionFix(
        latitude = latitude,
        longitude = longitude,
        speedMetersPerSecond = if (hasSpeed()) speed.toDouble() else null,
        accuracyMeters = if (hasAccuracy()) accuracy.toDouble() else Double.MAX_VALUE,
        sampledAtMillis = elapsedRealtimeNanos / 1_000_000L,
        gpsFix = if (hasAltitude()) {
            TelemetryPayload.GPS_FIX_3D
        } else {
            TelemetryPayload.GPS_FIX_2D
        },
    )

    private companion object {
        /** ADR-010: GNSS `primary` — интервал 1000 мс, без порога по расстоянию. */
        const val UPDATE_INTERVAL_MILLIS: Long = 1_000L
        const val MIN_DISTANCE_METERS: Float = 0f

        /** GPS первым; сетевой провайдер — только если GPS выключен. */
        val PROVIDERS: List<String> = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
        )
    }
}

/**
 * Заряд `primary` для `telemetry.batteryPrimary` (ADR-004).
 *
 * `BatteryManager` отдаёт процент без регистрации приёмника; `null`, если
 * платформа значения не дала, — кадр уходит с `255` («неизвестно»).
 */
class AndroidBatterySource(context: Context) : BatterySource {

    private val manager: BatteryManager? =
        context.getSystemService(BatteryManager::class.java)

    override fun percent(): Int? {
        val value = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: return null
        return value.takeIf { it in 0..100 }
    }
}

/**
 * Human name of a media player for `media_metadata.player` (E05-REQ-12).
 *
 * The label of the notification's package; a missing label or package falls
 * back to the package name itself. No new permission and no query of a player
 * list — the package comes only from the active media notification.
 */
class AndroidAppLabel(private val context: Context) {

    fun label(packageName: String): String {
        val manager = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                manager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            runCatching { manager.getApplicationInfo(packageName, 0) }.getOrNull()
        }
        return info?.let { applicationInfo ->
            runCatching { manager.getApplicationLabel(applicationInfo).toString() }.getOrNull()
        }?.takeIf { it.isNotBlank() } ?: packageName
    }
}

/**
 * Device identifier: 8 bytes, as `hello.deviceId` (ADR-005).
 *
 * Generated once and kept in the app's private preferences. It is not a secret —
 * it is the fact the peer is checked against — but it must survive a restart,
 * otherwise the recorded pair would stop matching after every process death.
 */
class DeviceIdentity(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    init {
        if (!prefs.contains(KEY)) {
            val bytes = ByteArray(DEVICE_ID_BYTES)
            java.security.SecureRandom().nextBytes(bytes)
            prefs.edit { putString(KEY, Base64.getEncoder().encodeToString(bytes)) }
        }
    }

    fun deviceId(): ByteArray {
        val stored = prefs.getString(KEY, null) ?: return ByteArray(DEVICE_ID_BYTES)
        return Base64.getDecoder().decode(stored).copyOf(DEVICE_ID_BYTES)
    }

    private companion object {
        const val PREFS: String = "velocompanion.link"
        const val KEY: String = "device_id"
        const val DEVICE_ID_BYTES: Int = 8
    }
}

/**
 * Pair record on plain preferences — no keys, because there are none (ADR-006).
 *
 * Stored: both `deviceId`s, the LE address from the link (`peer_address`), the
 * optional stable public identity address resolved from the system bond
 * (`peer_identity_address`, bug 16), the pairing time and the schema version of
 * the record itself. A record written by the PIN era has schema 1 and reads as
 * "not paired". Schema 2 records from 0.6.0 still load and migrate in memory;
 * their identity is resolved from the system bond when available.
 */
class AndroidPairingRecordStore internal constructor(
    private val prefs: android.content.SharedPreferences,
) : PairingRecordStore {

    constructor(context: Context) : this(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE))

    override fun load(): PairingRecord? {
        val schema = prefs.getInt(KEY_SCHEMA, 0)
        if (schema !in PairingRecord.OLDEST_READABLE_SCHEMA..PairingRecord.SCHEMA_VERSION) return null
        val primary = prefs.getString(KEY_DEVICE_PRIMARY, null) ?: return null
        val companion = prefs.getString(KEY_DEVICE_COMPANION, null) ?: return null
        val address = prefs.getString(KEY_PEER_ADDRESS, null) ?: return null
        val identity = prefs.getString(KEY_PEER_IDENTITY_ADDRESS, null)?.takeIf { it.isNotBlank() }
        return try {
            val primaryId = Base64.getDecoder().decode(primary)
            val companionId = Base64.getDecoder().decode(companion)
            if (primaryId.size != PairingRecord.DEVICE_ID_BYTES ||
                companionId.size != PairingRecord.DEVICE_ID_BYTES
            ) {
                return null
            }
            PairingRecord(
                deviceIdPrimary = primaryId,
                deviceIdCompanion = companionId,
                peerAddress = address,
                pairedAtMillis = prefs.getLong(KEY_PAIRED_AT, 0L),
                schemaVersion = PairingRecord.SCHEMA_VERSION,
                peerIdentityAddress = identity,
            )
        } catch (malformed: IllegalArgumentException) {
            null
        }
    }

    override fun save(record: PairingRecord) {
        prefs.edit {
            putString(KEY_DEVICE_PRIMARY, Base64.getEncoder().encodeToString(record.deviceIdPrimary))
            putString(KEY_DEVICE_COMPANION, Base64.getEncoder().encodeToString(record.deviceIdCompanion))
            putString(KEY_PEER_ADDRESS, record.peerAddress)
            val identity = record.peerIdentityAddress?.takeIf { it.isNotBlank() }
            if (identity != null) {
                putString(KEY_PEER_IDENTITY_ADDRESS, identity)
            } else {
                remove(KEY_PEER_IDENTITY_ADDRESS)
            }
            putLong(KEY_PAIRED_AT, record.pairedAtMillis)
            putInt(KEY_SCHEMA, record.schemaVersion)
        }
    }

    override fun clear() {
        prefs.edit { clear() }
    }

    private companion object {
        const val PREFS: String = "velocompanion.pairing"
        const val KEY_DEVICE_PRIMARY: String = "device_id_primary"
        const val KEY_DEVICE_COMPANION: String = "device_id_companion"
        const val KEY_PEER_ADDRESS: String = "peer_address"
        const val KEY_PEER_IDENTITY_ADDRESS: String = "peer_identity_address"
        const val KEY_PAIRED_AT: String = "paired_at"
        const val KEY_SCHEMA: String = "schema_version"
    }
}

/**
 * Resolves the paired peer's stable public identity address from the system
 * bond list (bug 16).
 *
 * The LE address a GATT link reports before the bond is an RPA; the system bond
 * list carries the phone's Classic/public identity record (same system device
 * name, distinct address) beside the LE record. [identityAddressFor] picks that
 * unique identity; missing permission, a disabled adapter or a malformed
 * address degrade to `null` and the caller keeps the recorded LE address
 * (INV-5). Only public `BluetoothAdapter`/`BluetoothDevice` facts are read.
 */
@SuppressLint("MissingPermission")
class AndroidPeerIdentityResolver(context: Context) {

    private val appContext: Context = context.applicationContext

    fun resolve(linkAddress: String): String? {
        if (linkAddress.isBlank()) return null
        val adapter = appContext.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        if (!adapter.isEnabled) return null
        val link = runCatching { adapter.getRemoteDevice(linkAddress) }.getOrNull() ?: return null
        val linkName = runCatching { link.name }.getOrNull()?.takeIf { it.isNotBlank() }
        val bonded = runCatching { adapter.bondedDevices }.getOrNull().orEmpty().map { device ->
            BondedPeer(
                address = device.address,
                name = runCatching { device.name }.getOrNull().orEmpty(),
                transport = when (device.type) {
                    BluetoothDevice.DEVICE_TYPE_CLASSIC -> BondedTransport.BR_EDR
                    BluetoothDevice.DEVICE_TYPE_LE -> BondedTransport.LE
                    BluetoothDevice.DEVICE_TYPE_DUAL -> BondedTransport.DUAL
                    else -> BondedTransport.UNKNOWN
                },
            )
        }
        return identityAddressFor(linkAddress, linkName, bonded)
    }
}
