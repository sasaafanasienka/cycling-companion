package com.velocompanion.companion.ble

import com.velocompanion.protocol.Frame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlin.random.Random

/**
 * Loopback-транспорт для тестов без устройств (E01-REQ-35, AD-14).
 *
 * Живёт в тестовом сорсете приложения, а не в отдельном модуле: ADR-014
 * (alternatives, п. 5) прямо отверг `:test-fixtures` — четвёртый модуль дороже
 * дублирования фейка, а шов остаётся тем же, что у BLE-реализации s04.
 *
 * Провод ведёт себя как настоящий, только управляемо:
 *
 * - **Задержка.** `send` приостанавливается на [delayMillis] — виртуальные часы
 *   `runTest` двигают её без `sleep`, задержка входит в отмену и в обратное
 *   давление, как запись в характеристику.
 * - **Потери.** [lossRate] — доля кадров, которые до получателя не доходят.
 *   Потеря не ошибка отправителя: кадр принят проводом и пропал, ровно как в
 *   эфире; тест видит разрыв в приёме.
 * - **Дубли.** [duplicateRate] — доля кадров, доставленных дважды.
 * - **Состояние.** Оба конца стартуют `Live(attPayloadBytes)`; `close` одного
 *   конца даёт ему `Closed`, а пиру — `Lost(PEER_CLOSED)`, и его `incoming`
 *   завершается.
 *
 * Конец возвращается как [FrameTransport], поэтому тест проверяет контракт шва,
 * а не класс реализации: BLE-реализация s04 подставляется без правки тестов.
 *
 * Чего провод не умеет — [TransportError.WriteFailed]: у него нет GATT-записи,
 * поэтому отказ возможен только значениями `Closed` и `NotConnected`.
 */
internal class LoopbackFrameTransport(
    private val delayMillis: Long,
    private val lossRate: Double,
    private val duplicateRate: Double,
    private val random: Random,
    private val outgoing: SendChannel<Frame>,
    private val incomingChannel: Channel<Frame>,
    private val ownState: MutableStateFlow<LinkState>,
    private val peerState: MutableStateFlow<LinkState>,
) : FrameTransport {

    override val state: StateFlow<LinkState> = ownState.asStateFlow()

    override val incoming: Flow<Frame> = incomingChannel.receiveAsFlow()

    override suspend fun send(frame: Frame): TransportResult {
        when (ownState.value) {
            is LinkState.Closed -> return TransportResult.Rejected(TransportError.Closed)
            is LinkState.Lost -> return TransportResult.Rejected(TransportError.NotConnected)
            else -> Unit
        }

        if (delayMillis > 0) delay(delayMillis)

        // Пока кадр «летел», связь могли закрыть с любой стороны.
        when (ownState.value) {
            is LinkState.Closed -> return TransportResult.Rejected(TransportError.Closed)
            is LinkState.Lost -> return TransportResult.Rejected(TransportError.NotConnected)
            else -> Unit
        }

        // Потеря — свойство провода, а не отказ: отправитель отдал кадр линку.
        if (random.nextDouble() < lossRate) return TransportResult.Accepted

        return try {
            outgoing.send(frame)
            if (random.nextDouble() < duplicateRate) outgoing.send(frame)
            TransportResult.Accepted
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (closed: ClosedSendChannelException) {
            TransportResult.Rejected(TransportError.Closed)
        }    }

    override suspend fun close() {
        if (ownState.value is LinkState.Closed) return
        ownState.value = LinkState.Closed
        if (peerState.value !is LinkState.Closed) {
            peerState.value = LinkState.Lost(LinkLossReason.PEER_CLOSED)
        }
        incomingChannel.close()
        outgoing.close()
    }
}

/** Ёмкость провода: больше — и `send` начинает приостанавливаться (backpressure). */
internal const val LOOPBACK_WIRE_CAPACITY: Int = 16

/** Минимальный `attPayload`: 20 байт при MTU 23 (ADR-004). */
internal const val LOOPBACK_MIN_ATT_PAYLOAD: Int = 20

/**
 * Пара концов loopback-провода: `first` — `primary`, `second` — `companion`.
 *
 * @param delayMillis задержка доставки одного кадра, мс
 * @param lossRate доля теряемых кадров, `0.0..1.0` (`1.0` — теряется всё)
 * @param duplicateRate доля кадров, доставляемых дважды, `0.0..1.0`
 * @param attPayloadBytes согласованная полезная нагрузка ATT (`mtu − 3`)
 * @param random источник случайности; в тестах — с фиксированным зерном. Из
 *   него выводятся два независимых источника, по одному на конец
 */
internal fun loopbackPair(
    delayMillis: Long = 0L,
    lossRate: Double = 0.0,
    duplicateRate: Double = 0.0,
    attPayloadBytes: Int = LOOPBACK_MIN_ATT_PAYLOAD,
    random: Random = Random.Default,
): Pair<FrameTransport, FrameTransport> {
    require(delayMillis >= 0) { "задержка не может быть отрицательной: $delayMillis" }
    require(lossRate in 0.0..1.0) { "доля потерь вне 0..1: $lossRate" }
    require(duplicateRate in 0.0..1.0) { "доля дублей вне 0..1: $duplicateRate" }
    require(attPayloadBytes >= LOOPBACK_MIN_ATT_PAYLOAD) {
        "attPayload меньше $LOOPBACK_MIN_ATT_PAYLOAD: $attPayloadBytes"
    }

    val primaryState = MutableStateFlow<LinkState>(LinkState.Live(attPayloadBytes))
    val companionState = MutableStateFlow<LinkState>(LinkState.Live(attPayloadBytes))
    val toPrimary = Channel<Frame>(capacity = LOOPBACK_WIRE_CAPACITY)
    val toCompanion = Channel<Frame>(capacity = LOOPBACK_WIRE_CAPACITY)

    // У каждого конца свой источник случайности, выведенный из одного зерна:
    // иначе потеря или дубль на одной стороне сдвигали бы последовательность
    // решений на другой, и воспроизвести сценарий из журнала было бы нельзя.
    val primaryRandom = Random(random.nextInt())
    val companionRandom = Random(random.nextInt())

    val primary = LoopbackFrameTransport(
        delayMillis = delayMillis,
        lossRate = lossRate,
        duplicateRate = duplicateRate,
        random = primaryRandom,
        outgoing = toCompanion,
        incomingChannel = toPrimary,
        ownState = primaryState,
        peerState = companionState,
    )
    val companion = LoopbackFrameTransport(
        delayMillis = delayMillis,
        lossRate = lossRate,
        duplicateRate = duplicateRate,
        random = companionRandom,
        outgoing = toPrimary,
        incomingChannel = toCompanion,
        ownState = companionState,
        peerState = primaryState,
    )
    return primary to companion
}
