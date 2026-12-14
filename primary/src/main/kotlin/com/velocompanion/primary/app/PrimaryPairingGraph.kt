package com.velocompanion.primary.app

import android.content.Context
import com.velocompanion.primary.ble.LinkState
import com.velocompanion.primary.link.BlePrimaryTransport
import com.velocompanion.primary.link.LinkSlot
import com.velocompanion.primary.link.LinkStartFailure
import com.velocompanion.primary.link.LinkStartResult
import com.velocompanion.primary.onboarding.primaryRequiredPermissions
import com.velocompanion.primary.pairing.PairingAudit
import com.velocompanion.primary.pairing.PairingCoordinator
import com.velocompanion.primary.pairing.PairingState
import com.velocompanion.primary.pairing.SecureEphemeralKeySource
import com.velocompanion.primary.pairing.SecurePinSource
import com.velocompanion.primary.platform.AndroidBluetoothStatusSource
import com.velocompanion.primary.platform.AndroidPermissionGateway
import com.velocompanion.primary.platform.AndroidPlatformCapabilities
import com.velocompanion.primary.platform.BleAccess
import com.velocompanion.primary.platform.BluetoothStatus
import com.velocompanion.primary.platform.DeviceIdentity
import com.velocompanion.primary.platform.PlatformCapabilities
import com.velocompanion.primary.platform.SystemMonotonicClock
import com.velocompanion.primary.platform.keystore.AndroidPairingStore
import com.velocompanion.protocol.Frame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Ручной контейнер сопряжения `primary` (ADR-014).
 *
 * Собирает ровно то, что нужно этой истории: координатор сопряжения,
 * GATT-транспорт в [LinkSlot], гейт пары и платформенные реализации.
 * Автоподключение, сервисы и журнал приходят в s05..s09.
 *
 * Поток односторонний и сериализованный: `transport.incoming` → [PairingCoordinator]
 * → ответы в один исходящий канал → единственный отправитель → `transport.send`.
 * Один канал, а не корутина на пачку: иначе `hello` и `pair_reply` могли бы
 * обогнать друг друга и рукопожатие разъехалось бы (F-16).
 */
class PrimaryPairingGraph(context: Context) {

    private val appContext: Context = context.applicationContext
    private val clock = SystemMonotonicClock
    private val capabilities = AndroidPlatformCapabilities(appContext)
    private val permissions = AndroidPermissionGateway(appContext, capabilities)
    private val bluetooth = AndroidBluetoothStatusSource(appContext)
    private val store = AndroidPairingStore(appContext, capabilities)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val linkSlot = LinkSlot<BlePrimaryTransport>()
    private val outbound = Channel<Frame>(capacity = OUTBOUND_CAPACITY)

    private val _linkRefusal = MutableStateFlow<LinkStartFailure?>(null)

    /** Почему линк не поднялся; `null` — попытка удалась или ещё не было. */
    val linkRefusal: StateFlow<LinkStartFailure?> = _linkRefusal.asStateFlow()

    /**
     * Аудит пока никуда не пишется: журнал сессии — история s09 (E01-REQ-90..104).
     * Интерфейс уже отдаёт только метаданные, поэтому писателю нечего фильтровать.
     */
    val coordinator = PairingCoordinator(
        localDeviceId = DeviceIdentity(appContext).deviceId(),
        pinSource = SecurePinSource(),
        ephemeralKeys = SecureEphemeralKeySource(),
        store = store,
        audit = PairingAudit.NONE,
    )

    private var watchJob: Job? = null
    private var senderJob: Job? = null

    /** Проверить платформу и попробовать поднять линк; вызывается из Activity. */
    fun start() {
        refreshPlatformStatus()
        startSender()
        openLink()
    }

    /** Возможности платформы: порог API и требование разрешений (INV-11, ADR-011). */
    val platformCapabilities: PlatformCapabilities get() = capabilities

    /** Имена разрешений, которые спрашивает шаг 1 (E01-REQ-71). */
    fun onboardingPermissions(): List<String> = primaryRequiredPermissions(capabilities)

    /** Каких runtime-разрешений не хватает прямо сейчас. */
    fun missingPermissions(): List<String> = permissions.missing(onboardingPermissions())

    /** Состояние адаптера на сейчас: шаг 2 пересчитывается при каждом возврате. */
    fun bluetoothStatus(): BluetoothStatus = bluetooth.status()

    /**
     * Сколько осталось от окна сопряжения (E01-REQ-44).
     *
     * Считается по монотонным часам: райдер видит таймер, а не «окно открыто».
     */
    fun remainingWindowMillis(): Long {
        val state = coordinator.state.value
        return if (state is PairingState.WindowOpen) {
            (state.expiresAtMillis - clock.nowMillis()).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    /** Перечитать платформу: разрешения и адаптер (возврат из настроек). */
    fun refresh() {
        refreshPlatformStatus()
    }

    /**
     * Действие райдера: открыть окно сопряжения (E01-REQ-43).
     *
     * Если линк не поднят (разрешение отозвано, Bluetooth выключен, прошлая сессия
     * кончилась), сначала поднимаем его заново: окно без рекламы бессмысленно, но
     * и молчать нельзя — экран покажет отказ.
     */
    fun startPairing(): Boolean {
        refreshPlatformStatus()
        startSender()
        if (linkSlot.link == null) openLink()
        return coordinator.startPairing(clock.nowMillis())
    }

    /** Закрыть окно и освободить линк; Activity вызывает это в `onDestroy`. */
    fun stop() {
        watchJob?.cancel()
        watchJob = null
        senderJob?.cancel()
        senderJob = null
        val link = linkSlot.link
        if (link != null && linkSlot.release(link)) {
            // Синхронно, до отмены scope: иначе объявление могло пережить Activity.
            link.stop()
        }
        outbound.close()
        scope.cancel()
    }

    private fun refreshPlatformStatus() {
        coordinator.onPlatformStatus(
            permissions = permissions.bleAccess(setOf(BleAccess.ADVERTISE, BleAccess.CONNECT)),
            bluetooth = bluetooth.status(),
        )
    }

    private fun startSender() {
        if (senderJob != null) return
        senderJob = scope.launch {
            for (frame in outbound) {
                if (!coordinator.allowsOutbound(frame)) continue
                val link = linkSlot.link ?: continue
                link.send(frame)
            }
        }
    }

    private fun openLink() {
        watchJob?.cancel()
        val link = linkSlot.open {
            val candidate = BlePrimaryTransport(appContext, capabilities, permissions, clock)
            when (val result = candidate.start()) {
                is LinkStartResult.Refused -> {
                    _linkRefusal.value = result.cause
                    candidate.stop()
                    null
                }

                LinkStartResult.Started -> {
                    _linkRefusal.value = null
                    candidate
                }
            }
        } ?: return

        watchJob = scope.launch {
            launch {
                link.state.collect { state ->
                    when (state) {
                        is LinkState.Live -> enqueue(coordinator.onLinkLive())
                        is LinkState.Lost -> {
                            coordinator.onLinkLost()
                            releaseLink(link)
                        }

                        is LinkState.Closed -> releaseLink(link)
                        else -> Unit
                    }
                }
            }
            launch {
                link.incoming.collect { frame ->
                    enqueue(coordinator.onFrame(frame, clock.nowMillis()))
                }
            }
            launch {
                link.peerAddress.collect { address -> coordinator.onPeerAddress(address) }
            }
        }
    }

    /**
     * Потеря связи или закрытие: транспорт не переиспользуется, слот
     * освобождается, и следующее действие райдера создаст новый линк (F-5).
     */
    private fun releaseLink(link: BlePrimaryTransport) {
        if (!linkSlot.release(link)) return
        scope.launch { link.close() }
    }

    private fun enqueue(frames: List<Frame>) {
        frames.forEach { outbound.trySend(it) }
    }

    private companion object {
        /** Ёмкость исходящего канала: рукопожатие и ответы, не поток данных. */
        const val OUTBOUND_CAPACITY: Int = 64
    }
}
