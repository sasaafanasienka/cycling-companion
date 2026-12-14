package com.velocompanion.companion.ble

import com.velocompanion.protocol.Frame
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Loopback-транспорт: задержка, потери, дубли, состояние и отмена (E01-REQ-35).
 *
 * Тест работает только через [FrameTransport] — тот же интерфейс, который в s04
 * получит BLE-реализацию, поэтому проверяет контракт шва, а не класс провода.
 * Время виртуальное: `runTest` двигает его без ожидания в реальном времени.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LoopbackFrameTransportTest {

    private companion object {
        /** Зерно провода: с ним прогон потерь и дублей воспроизводим из журнала. */
        const val SEED: Int = 20261210
    }

    @Test
    fun framesArriveInOrder() = runTest {
        val (primary, companion) = loopbackPair()
        val sent = listOf(TestFrames.telemetry(1), TestFrames.position(2), TestFrames.ack(3))
        val received = mutableListOf<Frame>()
        val collector = launch { companion.incoming.take(sent.size).toList(received) }

        sent.forEach { assertEquals(TransportResult.Accepted, primary.send(it)) }
        collector.join()

        assertEquals(sent, received)
    }

    @Test
    fun delayDefersDelivery() = runTest {
        val (primary, companion) = loopbackPair(delayMillis = 20)
        val received = mutableListOf<Frame>()
        val collector = launch { companion.incoming.collect { received += it } }
        val frame = TestFrames.telemetry()

        val sender = launch { primary.send(frame) }
        runCurrent()
        assertTrue(received.isEmpty(), "кадр не доставлен мгновенно")

        advanceTimeBy(19)
        runCurrent()
        assertTrue(received.isEmpty(), "19 мс — ещё не доставлен")

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(frame), received, "на 20-й миллисекунде кадр на месте")

        sender.join()
        collector.cancel()
    }

    @Test
    fun lossOfOneLeavesAGap() = runTest {
        val (primary, companion) = loopbackPair(lossRate = 1.0)
        val received = mutableListOf<Frame>()
        val collector = launch { companion.incoming.collect { received += it } }

        assertEquals(TransportResult.Accepted, primary.send(TestFrames.telemetry()))
        advanceUntilIdle()

        assertTrue(received.isEmpty(), "потерянный кадр не приходит никогда")
        collector.cancel()
    }

    @Test
    fun duplicatesAreDeliveredTwice() = runTest {
        val (primary, companion) = loopbackPair(duplicateRate = 1.0)
        val frame = TestFrames.telemetry()
        val received = mutableListOf<Frame>()
        val collector = launch { companion.incoming.take(2).toList(received) }

        assertEquals(TransportResult.Accepted, primary.send(frame))
        collector.join()

        assertEquals(listOf(frame, frame), received)
    }

    /**
     * E01-REQ-35 в том виде, в каком он записан: 20 мс задержки, 10 % потерь и
     * 10 % дублей на фиксированном зерне. Проверяются свойства, а не выборка:
     * порядок не переставлен, потери видны разрывом, дубли — повтором соседнего
     * кадра.
     */
    @Test
    fun lossyAndDuplicateyLinkKeepsOrder() = runTest {
        val (primary, companion) = loopbackPair(
            delayMillis = 20,
            lossRate = 0.1,
            duplicateRate = 0.1,
            random = Random(SEED),
        )
        val sent = (0 until 20).map { TestFrames.ack(seq = it) }
        val received = mutableListOf<Frame>()
        val collector = launch { companion.incoming.collect { received += it } }
        val sender = launch { sent.forEach { primary.send(it) } }

        advanceUntilIdle()
        collector.cancel()

        assertTrue(sender.isCompleted, "провод принял все кадры")
        val positions = received.map { frame -> sent.indexOfFirst { it == frame } }
        assertTrue(positions.all { it >= 0 }, "доставлено только отправленное")
        assertTrue(
            positions.zipWithNext().all { (previous, next) -> next >= previous },
            "порядок сохранён: дубль повторяет соседний кадр, потеря даёт пропуск, но не перестановку",
        )

        val unique = received.distinct()
        assertTrue(unique.size < sent.size, "10 % потерь: часть кадров до получателя не дошла")
        assertTrue(received.size > unique.size, "10 % дублей: часть кадров доставлена дважды")
    }


    @Test
    fun closeClosesTheEndAndMarksThePeerLost() = runTest {
        val (primary, companion) = loopbackPair(attPayloadBytes = LOOPBACK_MIN_ATT_PAYLOAD)

        assertEquals(LinkState.Live(LOOPBACK_MIN_ATT_PAYLOAD), primary.state.value)
        assertEquals(LinkState.Live(LOOPBACK_MIN_ATT_PAYLOAD), companion.state.value)

        primary.close()

        assertEquals(LinkState.Closed, primary.state.value)
        assertEquals(LinkState.Lost(LinkLossReason.PEER_CLOSED), companion.state.value)
    }

    /**
     * Контракт `incoming`: поток завершается при `Closed` и `Lost`, а не
     * зависает. Коллектор пира должен закончиться сам, без отмены.
     */
    @Test
    fun collectorCompletesWhenTheLinkCloses() = runTest {
        val (primary, companion) = loopbackPair()
        val received = mutableListOf<Frame>()
        val collector = launch { companion.incoming.collect { received += it } }
        primary.send(TestFrames.telemetry())

        runCurrent()
        primary.close()
        collector.join()

        assertTrue(collector.isCompleted, "поток завершился, а не повис")
        assertEquals(1, received.size, "кадр, пришедший до закрытия, не потерян")
    }

    @Test
    fun sendAfterCloseIsRejectedAsValue() = runTest {
        val (primary, companion) = loopbackPair(delayMillis = 50)
        primary.close()

        assertEquals(
            TransportResult.Rejected(TransportError.Closed),
            primary.send(TestFrames.ack()),
        )
        assertEquals(
            TransportResult.Rejected(TransportError.NotConnected),
            companion.send(TestFrames.ack()),
            "у пира связь потеряна, а не закрыта",
        )
    }

    @Test
    fun cancelledSendDoesNotDeliver() = runTest {
        val (primary, companion) = loopbackPair(delayMillis = 50)
        val received = mutableListOf<Frame>()
        val collector = launch { companion.incoming.collect { received += it } }

        val sender = launch { primary.send(TestFrames.telemetry()) }
        runCurrent()
        sender.cancel()
        advanceUntilIdle()

        assertTrue(received.isEmpty(), "отменённый `send` не доставляет кадр")
        assertEquals(LinkState.Live(LOOPBACK_MIN_ATT_PAYLOAD), primary.state.value, "отмена кадра не рвёт связь")
        collector.cancel()
    }

    @Test
    fun sendSuspendsWhenTheWireBufferIsFull() = runTest {
        val (primary, _) = loopbackPair()
        var sent = 0
        val senders = (0..LOOPBACK_WIRE_CAPACITY).map { seq ->
            launch {
                primary.send(TestFrames.ack(seq = seq))
                sent++
            }
        }

        advanceUntilIdle()

        assertEquals(LOOPBACK_WIRE_CAPACITY, sent, "лишний кадр ждёт, а не копится в памяти")
        senders.forEach { it.cancel() }
    }
}
