package com.velocompanion.companion.app

import android.content.Context
import com.velocompanion.companion.ble.LinkState
import com.velocompanion.companion.link.BleCompanionTransport
import com.velocompanion.companion.link.BondRequestResult
import com.velocompanion.companion.link.CompanionBondState
import com.velocompanion.companion.link.LinkSlot
import com.velocompanion.companion.link.LinkStartFailure
import com.velocompanion.companion.link.LinkStartResult
import com.velocompanion.companion.onboarding.requiredPermissions
import com.velocompanion.companion.pairing.PairingAudit
import com.velocompanion.companion.pairing.PairingClient
import com.velocompanion.companion.pairing.PairingLimits
import com.velocompanion.companion.pairing.PinSubmitResult
import com.velocompanion.companion.pairing.SecureEphemeralKeySource
import com.velocompanion.companion.pairing.SecureNonceSource
import com.velocompanion.companion.platform.AndroidBluetoothStatusSource
import com.velocompanion.companion.platform.AndroidPermissionGateway
import com.velocompanion.companion.platform.AndroidPlatformCapabilities
import com.velocompanion.companion.platform.BleAccess
import com.velocompanion.companion.platform.BluetoothStatus
import com.velocompanion.companion.platform.DeviceIdentity
import com.velocompanion.companion.platform.PermissionState
import com.velocompanion.companion.platform.PlatformCapabilities
import com.velocompanion.companion.platform.SystemMonotonicClock
import com.velocompanion.companion.platform.keystore.AndroidPairingStore
import com.velocompanion.protocol.Frame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Ручной контейнер сопряжения `companion` (ADR-014).
 *
 * Собирает клиент сопряжения, GATT-клиент в [LinkSlot] и платформенные
 * реализации. Состояние связи (s05), карта (E03) и сервисы (s07) сюда не входят:
 * эта история отвечает за PIN, `pair_proof` и явные отказы.
 *
 * Все отправки идут через один канал и одного отправителя, поэтому `hello`,
 * `pair_request` и `pair_proof` не обгоняют друг друга (F-16). Потеря связи
 * освобождает слот: следующий поиск создаёт новый транспорт (F-5).
 *
 * Онбординг s06 видит наружу ровно то, что ему нужно для шагов: стадию линка,
 * адрес найденного `primary`, OS-bond и исход нажатий. Модель экрана остаётся
 * чистой (`onboarding/CompanionOnboarding.kt`), а здесь — только платформа.
 */
class CompanionPairingGraph(context: Context) {

    private val appContext: Context = context.applicationContext
    private val clock = SystemMonotonicClock
    private val capabilities = AndroidPlatformCapabilities(appContext)
    private val permissions = AndroidPermissionGateway(appContext, capabilities)
    private val bluetooth = AndroidBluetoothStatusSource(appContext)
    private val store = AndroidPairingStore(appContext, capabilities)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val linkSlot = LinkSlot<BleCompanionTransport>()
    private val outbound = Channel<Frame>(capacity = OUTBOUND_CAPACITY)

    private val _linkRefusal = MutableStateFlow<LinkStartFailure?>(null)
    private val _bond = MutableStateFlow<CompanionBondState>(CompanionBondState.Unknown)
    private val _linkStage = MutableStateFlow<LinkState>(LinkState.Idle)
    private val _peerAddress = MutableStateFlow<String?>(null)

    /** Почему линк не поднялся; `null` — попытка удалась или ещё не было. */
    val linkRefusal: StateFlow<LinkStartFailure?> = _linkRefusal.asStateFlow()

    /** Состояние OS-bond: именно оно объясняет «нужно сопряжение снова» (E01-REQ-50). */
    val bond: StateFlow<CompanionBondState> = _bond.asStateFlow()

    /** Стадия линка для шагов онбординга (E01-REQ-80): идёт поиск или уже связь. */
    val linkStage: StateFlow<LinkState> = _linkStage.asStateFlow()

    /** Адрес найденного `primary`; `null` — ещё не нашли (шаг 3). */
    val peerAddress: StateFlow<String?> = _peerAddress.asStateFlow()

    /** Возможности платформы: порог API и требование runtime-разрешений (INV-11). */
    val platformCapabilities: PlatformCapabilities get() = capabilities

    /**
     * Аудит пока никуда не пишется: журнал — история s09. Интерфейс уже отдаёт
     * только метаданные, без PIN, ключа, proof и tag (E01-REQ-51).
     */
    val client = PairingClient(
        localDeviceId = DeviceIdentity(appContext).deviceId(),
        ephemeralKeys = SecureEphemeralKeySource(),
        nonces = SecureNonceSource(),
        store = store,
        audit = PairingAudit.NONE,
    )

    private var watchJob: Job? = null
    private var senderJob: Job? = null
    private var ackTickerJob: Job? = null

    /**
     * Вторая и последующие попытки поиска не пиннятся по адресу.
     *
     * Первый поиск идёт строго по адресу из записи (ADR-006, шаг 3). Если адрес
     * недостижим — пир сменил приватный адрес, запись от другого телефона, —
     * пиннинг не даёт результатов вовсе; тогда повторный поиск отпускает
     * зависшее подключение и сканирует без адресного фильтра, а от чужого пира
     * защищает проверка идентичности (`ForeignPeer`, `ack(7)`), а не радио.
     */
    private var unpinnedScan: Boolean = false

    /** Действие райдера: искать `primary` и поднимать линк. */
    fun start() {
        refreshPlatformStatus()
        startSender()
        openLink()
    }

    /**
     * Повторный поиск после потери связи или зависшего скана (автоподключение —
     * история s05).
     *
     * Живой линк (`Live`) не трогается: поиск не должен рвать подтверждённую
     * сессию. Зависшее подключение (`Connecting`, скан без результатов, пир не
     * отвечает) освобождается и пересоздаётся — иначе экран навсегда остаётся на
     * «Ищу основной телефон», а кнопка мертва (R-2, тот же класс, что F-5).
     */
    fun rescan() {
        refreshPlatformStatus()
        startSender()
        val current = linkSlot.link
        if (current != null &&
            linkSlot.releaseIfStale(current) { it.state.value is LinkState.Connecting }
        ) {
            watchJob?.cancel()
            watchJob = null
            current.stop()
            // Зависший скан мог упереться в недостижимый адрес: следующая
            // попытка идёт без адресного фильтра (R-2).
            unpinnedScan = true
        }
        if (linkSlot.link == null) openLink()
    }

    /**
     * Каких runtime-разрешений не хватает прямо сейчас (E01-REQ-70).
     *
     * Список читается при каждом `onResume`, поэтому возврат из системных
     * настроек сразу виден на экране.
     */
    fun missingPermissions(): List<String> = permissions.missing(onboardingPermissions())

    /** Имена разрешений, которые спрашивает шаг 1: поиск и подключение. */
    fun onboardingPermissions(): List<String> = requiredPermissions(capabilities)

    /** Состояние адаптера на сейчас: шаг 2 пересчитывается при каждом возврате. */
    fun bluetoothStatus(): BluetoothStatus = bluetooth.status()

    /** Перечитать платформу: разрешения и адаптер. */
    fun refresh() {
        refreshPlatformStatus()
    }

    /**
     * PIN с экрана `primary` (E01-REQ-43, E01-REQ-78).
     *
     * Возвращает **причину**, а не `Boolean`: нет связки, нет разрешений, не тот
     * ввод или окно закрыто — разные советы райдеру, и экран обязан их назвать
     * (INV-5).
     */
    fun submitPin(pin: String): PinSubmitResult {
        if (permissions.bleAccess(setOf(BleAccess.SCAN, BleAccess.CONNECT)) is PermissionState.Denied) {
            return PinSubmitResult.MissingPermissions
        }
        val link = linkSlot.link ?: return PinSubmitResult.NoLink
        if (link.state.value !is LinkState.Live) return PinSubmitResult.NoLink
        if (pin.length != PairingLimits.PIN_DIGITS || pin.any { !it.isDigit() }) {
            return PinSubmitResult.InvalidPin
        }
        val frames = client.submitPin(pin, clock.nowMillis())
        if (frames.isEmpty()) return PinSubmitResult.NotAccepted
        if (!frames.all { outbound.trySend(it).isSuccess }) return PinSubmitResult.NotAccepted
        return PinSubmitResult.Sent
    }

    /**
     * Кнопка «Сопрячь телефоны» (E01-REQ-80): системное спаривание по нажатию.
     *
     * Автоматического вызова нет ни на одном пути: райдер нажимает — ОС
     * показывает диалог.
     */
    fun requestBond(): BondRequestResult {
        val link = linkSlot.link ?: return BondRequestResult.NoPeer
        return link.createBond()
    }

    fun stop() {
        watchJob?.cancel()
        watchJob = null
        senderJob?.cancel()
        senderJob = null
        ackTickerJob?.cancel()
        ackTickerJob = null
        val link = linkSlot.link
        if (link != null && linkSlot.release(link)) {
            // Синхронно, до отмены scope: скан и GATT не должны пережить Activity.
            link.stop()
        }
        outbound.close()
        scope.cancel()
    }

    private fun refreshPlatformStatus() {
        client.onPlatformStatus(
            permissions = permissions.bleAccess(setOf(BleAccess.SCAN, BleAccess.CONNECT)),
            bluetooth = bluetooth.status(),
        )
        linkSlot.link?.let { link -> _linkStage.value = link.state.value }
    }

    private fun startSender() {
        if (senderJob != null) return
        senderJob = scope.launch {
            for (frame in outbound) {
                val link = linkSlot.link ?: continue
                link.send(frame)
            }
        }
    }

    private fun openLink() {
        watchJob?.cancel()
        val link = linkSlot.open {
            val candidate = BleCompanionTransport(
                context = appContext,
                capabilities = capabilities,
                permissions = permissions,
                clock = clock,
                expectedPeerAddress = {
                    if (unpinnedScan) null else store.loadRecord()?.peerAddress
                },
            )
            when (val result = candidate.startScan()) {
                is LinkStartResult.Refused -> {
                    _linkRefusal.value = result.cause
                    candidate.stop()
                    null
                }

                LinkStartResult.Started -> {
                    _linkRefusal.value = null
                    _linkStage.value = candidate.state.value
                    candidate
                }
            }
        } ?: return

        watchJob = scope.launch {
            launch {
                link.state.collect { state ->
                    _linkStage.value = state
                    when (state) {
                        is LinkState.Live -> {
                            // Связь состоялась: следующий поиск снова пиннится по
                            // адресу из записи.
                            unpinnedScan = false
                            enqueue(client.onLinkLive())
                        }

                        is LinkState.Lost -> {
                            client.onLinkLost()
                            _peerAddress.value = null
                            releaseLink(link)
                        }

                        is LinkState.Closed -> releaseLink(link)
                        else -> Unit
                    }
                }
            }
            launch {
                link.incoming.collect { frame ->
                    enqueue(client.onFrame(frame, clock.nowMillis()))
                }
            }
            launch {
                link.peerAddress.collect { address ->
                    _peerAddress.value = address
                    client.onPeerAddress(address)
                }
            }
            launch { link.bond.collect { state -> onBondChanged(state) } }
        }
        startAckTicker()
    }

    private fun startAckTicker() {
        if (ackTickerJob != null) return
        ackTickerJob = scope.launch {
            while (isActive) {
                delay(ACK_TICK_MILLIS)
                client.onAckTimeout(clock.nowMillis())?.let { enqueue(listOf(it)) }
            }
        }
    }

    /**
     * OS-bond: при существующей записи пары потеря bond'а — это «нужно сопряжение
     * снова»; без записи — шаг системного диалога. Реагируем на само состояние
     * `Required`, а не только на переход, иначе после перезапуска с уже удалённым
     * bond'ом экран молчал бы (F-6).
     */
    private fun onBondChanged(state: CompanionBondState) {
        _bond.value = state
        when (state) {
            is CompanionBondState.Bonded -> client.onPeerFound()
            is CompanionBondState.Required ->
                if (store.loadRecord() != null) {
                    client.onBondMissing()
                } else {
                    client.onBondRequired(state.encryptionRequiredByOs)
                }

            else -> Unit
        }
    }

    /** Потеря связи: транспорт не переиспользуется, слот свободен для нового (F-5). */
    private fun releaseLink(link: BleCompanionTransport) {
        if (!linkSlot.release(link)) return
        scope.launch { link.close() }
    }

    private fun enqueue(frames: List<Frame>) {
        frames.forEach { outbound.trySend(it) }
    }

    private companion object {
        /** Ёмкость исходящего канала: рукопожатие, PIN и доказательство. */
        const val OUTBOUND_CAPACITY: Int = 64

        /** Шаг тикера таймаута `ack`: 500 мс проверяются с точностью 100 мс. */
        const val ACK_TICK_MILLIS: Long = 100L
    }
}
