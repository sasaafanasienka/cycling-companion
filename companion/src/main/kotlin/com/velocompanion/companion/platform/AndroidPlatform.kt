package com.velocompanion.companion.platform

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.view.Window
import android.view.WindowManager
import androidx.core.content.edit
import com.velocompanion.companion.pairing.BondedPeer
import com.velocompanion.companion.pairing.BondedTransport
import com.velocompanion.companion.pairing.PairingRecord
import com.velocompanion.companion.pairing.PairingRecordStore
import com.velocompanion.companion.pairing.PeerBond
import com.velocompanion.companion.pairing.identityAddressFor
import com.velocompanion.companion.ride.RideAccess
import com.velocompanion.companion.ride.RideAccessSnapshot
import com.velocompanion.companion.ride.RideAccessSource
import com.velocompanion.companion.ride.OwnFixSource
import com.velocompanion.companion.ride.PositionFrame
import com.velocompanion.companion.ride.RideWindowPort
import com.velocompanion.companion.ride.toRideAccess
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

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

    /**
     * API 33+: без `POST_NOTIFICATIONS` ongoing-уведомление сервиса связи
     * останется невидимым (E01-REQ-88). Сам сервис при отказе продолжает жить.
     */
    override val requiresNotificationPermission: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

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

    /**
     * Факт для строки «Диагностика»: «Android 14 (API 34)».
     *
     * Здесь и только здесь номер API превращается в текст: райдеру нужна
     * версия Android, чтобы отличить «телефон не тот» от «разрешение не то», а
     * фиче по-прежнему запрещено знать номер (ADR-011).
     */
    override val androidVersion: String =
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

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

/**
 * Снимок доступа экрана поездки из платформенного фасада (E02-REQ-132..134,
 * 141; ADR-011).
 *
 * Только чтение: запросов разрешений здесь нет, диалог остаётся в онбординге.
 * Bluetooth читается тем же [PermissionGateway], что и у `E01`; отсутствие
 * адаптера и отсутствие провайдеров локации дают `Unavailable(reason)`, а
 * невыданные разрешения — `Denied(reason)`. Номер API не проверяется: все
 * используемые вызовы доступны с `minSdk` 26.
 */
class AndroidRideAccessSource(
    private val context: Context,
    private val permissions: PermissionGateway,
    private val bluetooth: BluetoothStatusSource,
) : RideAccessSource {

    override fun read(): RideAccessSnapshot {
        val permissionState = permissions.bleAccess(setOf(BleAccess.SCAN, BleAccess.CONNECT))
        val noAdapter = runCatching {
            bluetooth.status() == BluetoothStatus.NO_ADAPTER
        }.getOrDefault(false)
        val bluetoothAccess = if (noAdapter) {
            RideAccess.Unavailable("Bluetooth недоступен на этом устройстве")
        } else {
            permissionState.toRideAccess()
        }

        val locationManager = context.getSystemService(LocationManager::class.java)
        val hasProvider = locationManager != null && runCatching {
            locationManager.allProviders.isNotEmpty()
        }.getOrDefault(false)
        val locationGranted = context.checkSelfPermission(RuntimePermissions.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(RuntimePermissions.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val locationAccess = when {
            !hasProvider -> RideAccess.Unavailable("Геолокация недоступна на этом устройстве")
            locationGranted -> RideAccess.Granted
            else -> RideAccess.Denied("нет разрешения на геолокацию")
        }
        return RideAccessSnapshot(
            bluetooth = bluetoothAccess,
            location = locationAccess,
        )
    }
}

/**
 * Оконный порт `companion` на настоящем `Window` (E02-REQ-121, 126; AD-10).
 *
 * Экран держится `FLAG_KEEP_SCREEN_ON` на окне Activity; яркость пишется в
 * `WindowManager.LayoutParams.screenBrightness` (0.20–1.00). Wakelock'а здесь
 * нет намеренно: `companion` не берёт их никогда (ADR-010).
 */
class AndroidRideWindow(
    private val window: Window,
) : RideWindowPort {

    override fun setKeepScreenOn(enabled: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (enabled) {
            window.addFlags(flag)
        } else {
            window.clearFlags(flag)
        }
    }

    override fun setScreenBrightness(value: Float) {
        val attributes = window.attributes
        attributes.screenBrightness = value
        window.attributes = attributes
    }
}

/**
 * Foreground-service types of the single `companion` service (ADR-010,
 * E03-REQ-86/87, ADR-011). API 29+ uses `connectedDevice`; while the rider's
 * own-GNSS fallback is active the guarded `location` type is added, so the
 * normal path stays exactly `connectedDevice`. API 26–28 returns 0 and
 * `ServiceCompat` falls back to the untyped `startForeground`.
 */
@SuppressLint("InlinedApi") // The constants are read only after the apiAtLeastQ guard.
fun companionForegroundServiceTypes(
    locationFallback: Boolean,
    apiAtLeastQ: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
    connectedDeviceAvailable: Boolean = true,
): Int {
    if (!apiAtLeastQ) return 0
    var types = 0
    if (connectedDeviceAvailable) {
        types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
    }
    if (locationFallback) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
    return types
}

/**
 * Own GNSS source of the `companion` fallback (E03-REQ-78..92).
 *
 * It uses only the public `LocationManager` GPS provider, asks for fixes at
 * 1 Hz and emits `PositionFrame(ownFix = true)` with the monotonic sample time.
 * The class is permission-guarded: without fine/coarse location it simply does
 * not start. The source is a position source only — no speed, distance, time or
 * journal fact is produced here (INV-13/15).
 */
@SuppressLint("MissingPermission")
class AndroidOwnFixSource(context: Context) : OwnFixSource {

    private val appContext: Context = context.applicationContext
    private val manager: LocationManager? =
        appContext.getSystemService(LocationManager::class.java)
    private val _fixes = MutableSharedFlow<PositionFrame>(extraBufferCapacity = 8)
    override val fixes: Flow<PositionFrame> = _fixes

    private var listening: Boolean = false
    private var listener: LocationListener? = null

    @Synchronized
    override fun start() {
        if (listening) return
        val locationManager = manager ?: return
        if (!hasLocationPermission()) return
        val callback = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                _fixes.tryEmit(
                    PositionFrame(
                        latitudeE7 = (location.latitude * E7).roundToInt(),
                        longitudeE7 = (location.longitude * E7).roundToInt(),
                        sampledAtMillis = location.elapsedRealtimeNanos / 1_000_000L,
                        gapBefore = false,
                        ownFix = true,
                    ),
                )
            }

            @Deprecated("Deprecated in Android API 29; still abstract on API 26–28.")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) =
                Unit

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit
        }
        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                UPDATE_INTERVAL_MILLIS,
                MIN_DISTANCE_METERS,
                callback,
                Looper.getMainLooper(),
            )
            listener = callback
            listening = true
        } catch (refused: SecurityException) {
            // Permission was revoked between the check and the request: no fixes.
        } catch (unavailable: IllegalArgumentException) {
            // The ROM has no GPS provider: behave as an unavailable source.
        }
    }

    @Synchronized
    override fun stop() {
        if (!listening) return
        listening = false
        val callback = listener
        listener = null
        val locationManager = manager ?: return
        if (callback != null) {
            runCatching { locationManager.removeUpdates(callback) }
        }
    }

    private fun hasLocationPermission(): Boolean =
        appContext.checkSelfPermission(RuntimePermissions.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            appContext.checkSelfPermission(RuntimePermissions.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private companion object {
        const val E7: Double = 10_000_000.0
        const val UPDATE_INTERVAL_MILLIS: Long = 1_000L
        const val MIN_DISTANCE_METERS: Float = 0f
    }
}

/** Монотонные часы: таймаут `ack` в 500 мс не зависит от перевода часов. */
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

    /**
     * The OS bond of the recorded address, read without connecting (INV-20).
     *
     * A record whose bond was forgotten in the system settings must show
     * «нужно сопряжение», not start an automatic `connectGatt` loop: the app
     * never creates a bond on its own. Missing permission or a malformed address
     * is treated as "no bond"; the permission block reports the real reason.
     */
    @SuppressLint("MissingPermission")
    fun bondState(address: String): PeerBond {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return PeerBond.NONE
        return runCatching {
            when (adapter.getRemoteDevice(address).bondState) {
                android.bluetooth.BluetoothDevice.BOND_BONDED -> PeerBond.BONDED
                android.bluetooth.BluetoothDevice.BOND_BONDING -> PeerBond.BONDING
                else -> PeerBond.NONE
            }
        }.getOrDefault(PeerBond.NONE)
    }
}

/**
 * Идентификатор устройства — 8 байт, как `deviceId` в `hello` (ADR-005).
 *
 * Он и есть та заявка, которую `primary` сверяет с записью пары, поэтому обязан
 * переживать перезапуск: сброс означал бы «это другой телефон» на каждом старте.
 */
class DeviceIdentity(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    init {
        if (!prefs.contains(KEY)) {
            val bytes = ByteArray(DEVICE_ID_BYTES)
            java.security.SecureRandom().nextBytes(bytes)
            prefs.edit { putString(KEY, java.util.Base64.getEncoder().encodeToString(bytes)) }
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

/**
 * Pair record on plain preferences — no keys, because there are none (ADR-006).
 *
 * Stored: both `deviceId`s, the LE address from the link (`peer_address`), the
 * optional stable public identity address resolved from the system bond
 * (`peer_identity_address`, bug 16), the pairing time and the schema version of
 * the record itself. A record written by the retired PIN ceremony has schema 1
 * and reads as "not paired". Schema 2 records from 0.6.0 still load and migrate
 * in memory; their identity is resolved from the system bond when available.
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
            val primaryId = java.util.Base64.getDecoder().decode(primary)
            val companionId = java.util.Base64.getDecoder().decode(companion)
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
            putString(KEY_DEVICE_PRIMARY, java.util.Base64.getEncoder().encodeToString(record.deviceIdPrimary))
            putString(KEY_DEVICE_COMPANION, java.util.Base64.getEncoder().encodeToString(record.deviceIdCompanion))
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
        val linkName = deviceName(link)
        val bonded = runCatching { adapter.bondedDevices }.getOrNull().orEmpty().map { device ->
            BondedPeer(
                address = device.address,
                name = deviceName(device).orEmpty(),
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

    private fun deviceName(device: BluetoothDevice): String? =
        runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
}
