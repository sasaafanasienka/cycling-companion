package com.velocompanion.primary.pairing

import com.velocompanion.primary.ble.FrameTransport
import com.velocompanion.primary.ble.TransportResult
import com.velocompanion.protocol.Frame

/** Что стало с кадром, который продюсер отдал в гейт. */
sealed interface SendOutcome {

    /** Кадр принят транспортом. */
    data object Sent : SendOutcome

    /** Гейт пары закрыт: кадр не покинул приложение (E01-REQ-100). */
    data object BlockedByPairingGate : SendOutcome

    /** Транспорт отказал; причина — его значение, а не исключение. */
    data class TransportRejected(val result: TransportResult.Rejected) : SendOutcome
}

/**
 * Гейт данных поверх транспортного шва (E01-REQ-100, INV-12).
 *
 * Между продюсером кадров и `FrameTransport` стоит одна проверка: пока пара не
 * подтверждена доказательством, кадры с данными не уходят вовсе. Шов s03 при
 * этом не меняется — блокировка происходит до `send`, а не внутри реализации
 * GATT, поэтому BLE-транспорт остаётся простым и одинаковым для всех кадров.
 *
 * Проверка вынесена в отдельный класс, а не в сам координатор, по одной
 * причине: её видно в тесте. `ProofGatedSenderTest` гоняет гейт на loopback и
 * доказывает, что до верного тега на той стороне не появляется ни одного
 * `telemetry`/`position`.
 */
class ProofGatedSender(
    private val coordinator: PairingCoordinator,
    private val transport: FrameTransport,
) {

    /** Пропускает кадр к транспорту, если гейт пары открыт. */
    suspend fun send(frame: Frame): SendOutcome {
        if (!coordinator.allowsOutbound(frame)) return SendOutcome.BlockedByPairingGate
        return when (val result = transport.send(frame)) {
            TransportResult.Accepted -> SendOutcome.Sent
            is TransportResult.Rejected -> SendOutcome.TransportRejected(result)
        }
    }
}
