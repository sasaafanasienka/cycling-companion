package com.velocompanion.companion.ble

import com.velocompanion.protocol.BulkFragmenter
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.payload.FragmentPayload
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Политика очереди приоритетов на виртуальных часах (E01-REQ-36..40).
 *
 * Время передаётся аргументом, поэтому 500 мс троттлинга и 2 с срока жизни
 * проверяются без `sleep` и без диспетчера: тест двигает счётчик сам.
 */
class FrameQueueTest {

    @Test
    fun controlOvertakesQueuedStream() {
        val queue = FrameQueue()
        val stream = TestFrames.telemetry()
        val control = TestFrames.rideControlEnd()

        assertEquals(EnqueueResult.Queued, queue.enqueue(stream, nowMillis = 0))
        assertEquals(EnqueueResult.Queued, queue.enqueue(control, nowMillis = 0))

        assertEquals(control, queue.poll(nowMillis = 0).frame, "CONTROL уходит раньше STREAM")
        assertEquals(stream, queue.poll(nowMillis = 1).frame, "STREAM не потерян, а отложен")
    }

    @Test
    fun controlFragmentsLeaveBackToBack() {
        val queue = FrameQueue()
        val fragments = BulkFragmenter.fragment(TestFrames.maximalMediaMetadata(), attPayload = 20, messageId = 3)
        assertEquals(10, fragments.size, "132 байта при attPayload 20 — десять фрагментов")

        fragments.forEach { assertEquals(EnqueueResult.Queued, queue.enqueue(it, nowMillis = 0)) }
        queue.enqueue(TestFrames.telemetry(seq = 9), nowMillis = 0)

        assertEquals(fragments[0], queue.poll(nowMillis = 0).frame)
        assertEquals(fragments[1], queue.poll(nowMillis = 0).frame, "серия CONTROL идёт подряд")
    }

    @Test
    fun controlFramesAreNotEvictedByLowerClasses() {
        val queue = FrameQueue()
        val acks = (0 until 20).map { TestFrames.ack(seq = it) }
        acks.forEach { assertEquals(EnqueueResult.Queued, queue.enqueue(it, nowMillis = 0)) }
        val event = TestFrames.notification()
        queue.enqueue(event, nowMillis = 0)
        val stream = TestFrames.telemetry()
        queue.enqueue(stream, nowMillis = 0)

        val sent = acks.indices.map { queue.poll(nowMillis = 0).frame }
        assertEquals(acks, sent, "ни один CONTROL-кадр не вытеснен младшими классами")
        assertEquals(event, queue.poll(nowMillis = 0).frame, "EVENT идёт после CONTROL")
        assertEquals(stream, queue.poll(nowMillis = 0).frame)
        assertTrue(queue.isEmpty)
    }

    @Test
    fun controlQueueIsBoundedAtItsDepth() {
        val queue = FrameQueue()
        val depth = FrameQueueLimits.DEFAULT_CONTROL_DEPTH
        val acks = (0 until depth).map { TestFrames.ack(seq = it) }
        acks.forEach { assertEquals(EnqueueResult.Queued, queue.enqueue(it, nowMillis = 0)) }

        assertEquals(
            EnqueueResult.Rejected,
            queue.enqueue(TestFrames.ack(seq = depth), nowMillis = 0),
            "сверх предела CONTROL кадр не принимается, а не вытесняет стоящий",
        )
        assertEquals(depth, queue.pendingCount(FramePriority.CONTROL), "очередь не выросла")

        val sent = acks.indices.map { queue.poll(nowMillis = 0).frame }
        assertEquals(acks, sent, "принятые кадры не потеряны")
    }

    @Test
    fun newestStreamOfATypeReplacesTheOlder() {
        val queue = FrameQueue()
        val older = TestFrames.telemetry(seq = 1)
        val newer = TestFrames.telemetry(seq = 2)

        assertEquals(EnqueueResult.Queued, queue.enqueue(older, nowMillis = 0))
        val replaced = assertIs<EnqueueResult.Replaced>(queue.enqueue(newer, nowMillis = 10))

        assertEquals(DropReason.STREAM_SUPERSEDED, replaced.dropped.reason)
        assertEquals(FramePriority.STREAM, replaced.dropped.priority)
        assertEquals(listOf(older), replaced.dropped.frames)
        assertEquals(newer, queue.poll(nowMillis = 10).frame)
        assertEquals(0, queue.pendingCount)
    }

    @Test
    fun streamTypesKeepTheirOrderOfArrival() {
        val queue = FrameQueue()
        val telemetry = TestFrames.telemetry()
        val position = TestFrames.position()

        queue.enqueue(position, nowMillis = 0)
        queue.enqueue(telemetry, nowMillis = 0)

        assertEquals(position, queue.poll(nowMillis = 0).frame)
        assertEquals(telemetry, queue.poll(nowMillis = 0).frame)
    }

    @Test
    fun eventSendsOneMessagePerFiveHundredMilliseconds() {
        val queue = FrameQueue()
        val first = TestFrames.notification(seq = 1, notifId = 1)
        val second = TestFrames.notification(seq = 2, notifId = 2)

        queue.enqueue(first, nowMillis = 0)
        assertEquals(first, queue.poll(nowMillis = 0).frame)

        queue.enqueue(second, nowMillis = 100)
        assertNull(queue.poll(nowMillis = 100).frame, "слот EVENT ещё не наступил")
        assertNull(queue.poll(nowMillis = 499).frame, "499 мс — ещё рано")
        assertEquals(second, queue.poll(nowMillis = 500).frame, "ровно через 500 мс — можно")
    }

    @Test
    fun eventOverflowDropsTheOldestAndKeepsTheFiveNewest() {
        val queue = FrameQueue()
        val held = (1..5).map { TestFrames.notification(seq = it, notifId = it) }
        held.forEach { assertEquals(EnqueueResult.Queued, queue.enqueue(it, nowMillis = 0)) }

        val sixth = TestFrames.notification(seq = 6, notifId = 6)
        val replaced = assertIs<EnqueueResult.Replaced>(queue.enqueue(sixth, nowMillis = 10))

        assertEquals(DropReason.EVENT_OVERFLOW, replaced.dropped.reason)
        assertEquals(FramePriority.EVENT, replaced.dropped.priority)
        assertEquals(listOf(held.first()), replaced.dropped.frames, "теряется самое старое")
        assertEquals(5, queue.pendingCount(FramePriority.EVENT))

        val sent = (0 until 5).map { index -> queue.poll(nowMillis = 10L + index * 500L).frame }
        assertEquals(held.drop(1) + sixth, sent, "остались пять самых новых, порядок — по поступлению")
    }

    /** Несколько переполнений в одном окне: теряются старые, а не только что принятые. */
    @Test
    fun repeatedEventOverflowKeepsTheNewestFive() {
        val queue = FrameQueue()
        val messages = (1..9).map { TestFrames.notification(seq = it, notifId = it) }
        val dropped = mutableListOf<Frame>()

        messages.forEachIndexed { index, message ->
            when (val result = queue.enqueue(message, nowMillis = index.toLong())) {
                is EnqueueResult.Queued -> Unit
                is EnqueueResult.Replaced -> {
                    assertEquals(DropReason.EVENT_OVERFLOW, result.dropped.reason)
                    dropped += result.dropped.frames
                }

                EnqueueResult.Rejected -> error("EVENT не отказывает входу")
            }
        }

        assertEquals(messages.take(4), dropped, "выбыли четыре самых старых сообщения")
        assertEquals(5, queue.pendingCount(FramePriority.EVENT))

        val sent = (0 until 5).map { index -> queue.poll(nowMillis = 100L + index * 500L).frame }
        assertEquals(messages.takeLast(5), sent, "в очереди остались пять самых новых")
    }

    @Test
    fun eventFragmentSeriesIsNotThrottledMidMessage() {
        val queue = FrameQueue()
        val fragments = BulkFragmenter.fragment(
            TestFrames.maximalMediaMetadata(),
            attPayload = 20,
            messageId = 7,
        )
        assertEquals(10, fragments.size)
        fragments.forEach { assertEquals(EnqueueResult.Queued, queue.enqueue(it, nowMillis = 0)) }

        val sent = fragments.indices.map { index -> queue.poll(nowMillis = index.toLong()).frame }
        assertEquals(fragments, sent, "фрагменты одного сообщения идут подряд, троттлинг считает сообщения")
    }

    /**
     * Продолжение серии ищется по всей очереди: если между фрагментами встало
     * другое сообщение, продолжение всё равно попадает в свою серию, иначе
     * `BulkReassembler` получил бы фрагменты не по порядку и выбросил сообщение.
     */
    @Test
    fun eventFragmentContinuationFindsItsSeriesAnywhereInTheQueue() {
        val queue = FrameQueue()
        val first = BulkFragmenter.fragment(TestFrames.maximalMediaMetadata(seq = 1), attPayload = 20, messageId = 11)
        val second = BulkFragmenter.fragment(TestFrames.maximalMediaMetadata(seq = 30), attPayload = 20, messageId = 12)
        assertEquals(10, first.size)
        assertEquals(10, second.size)

        queue.enqueue(first[0], nowMillis = 0)
        queue.enqueue(second[0], nowMillis = 0)
        (1 until 10).forEach { index ->
            assertEquals(EnqueueResult.Queued, queue.enqueue(first[index], nowMillis = 0))
            assertEquals(EnqueueResult.Queued, queue.enqueue(second[index], nowMillis = 0))
        }
        // Ни одна серия не вытеснена: продолжения нашли свои сообщения, поэтому
        // двадцать фрагментов уместились в две записи из пяти возможных.
        assertEquals(20, queue.pendingCount(FramePriority.EVENT))

        val delivered = (0 until 20).map { index -> queue.poll(nowMillis = index * 100L).frame }
        val fragments = delivered.map { assertIs<FragmentPayload>(assertNotNull(it).payload) }

        assertEquals(
            (0 until 10).toList(),
            fragments.filter { it.messageId == 11 }.map { it.fragmentIndex },
            "первая серия пришла по порядку",
        )
        assertEquals(
            (0 until 10).toList(),
            fragments.filter { it.messageId == 12 }.map { it.fragmentIndex },
            "вторая серия пришла по порядку",
        )
        assertTrue(queue.isEmpty)
    }

    @Test
    fun streamIsNotStarvedWhileEventIsThrottled() {
        val queue = FrameQueue()
        val firstEvent = TestFrames.notification(seq = 1, notifId = 1)
        queue.enqueue(firstEvent, nowMillis = 0)
        assertEquals(firstEvent, queue.poll(nowMillis = 0).frame)

        val held = TestFrames.notification(seq = 2, notifId = 2)
        queue.enqueue(held, nowMillis = 100)
        val stream = TestFrames.telemetry(seq = 3)
        queue.enqueue(stream, nowMillis = 100)

        assertEquals(stream, queue.poll(nowMillis = 100).frame, "ожидание слота EVENT не держит STREAM")
        assertNull(queue.poll(nowMillis = 499).frame)
        assertEquals(held, queue.poll(nowMillis = 500).frame)
    }

    @Test
    fun streamAtExactlyTheExpiryBoundaryIsNotExpired() {
        val queue = FrameQueue()
        val frame = TestFrames.position()
        queue.enqueue(frame, nowMillis = 1_000)

        val result = queue.poll(nowMillis = 3_000)
        assertEquals(frame, result.frame, "ровно 2 000 мс ожидания — это не «дольше двух секунд»")
        assertTrue(result.expired.isEmpty())
        assertTrue(queue.isEmpty)
    }

    @Test
    fun streamIsDroppedAfterTwoSecondsAndTheNextTickIsFresh() {
        val queue = FrameQueue()
        val stale = TestFrames.telemetry(seq = 1)
        queue.enqueue(stale, nowMillis = 0)

        val result = queue.poll(nowMillis = 2_001)

        assertNull(result.frame, "устаревший STREAM не отправляется")
        val expired = result.expired.single()
        assertEquals(DropReason.STREAM_EXPIRED, expired.reason)
        assertEquals(FramePriority.STREAM, expired.priority)
        assertEquals(listOf(stale), expired.frames)
        assertEquals(2_001L, expired.waitedMillis)
        assertTrue(queue.isEmpty)

        val fresh = TestFrames.telemetry(seq = 2)
        queue.enqueue(fresh, nowMillis = 2_002)
        assertEquals(fresh, queue.poll(nowMillis = 2_002).frame, "следующий тик приходит свежим")
    }

    /**
     * `expired` заполняется независимо от `frame`: интеграция, которая смотрит
     * только на кадр, потеряет сведения об истечении.
     */
    @Test
    fun pollReportsExpiredStreamsAlongsideAControlFrame() {
        val queue = FrameQueue()
        val stale = TestFrames.telemetry()
        queue.enqueue(stale, nowMillis = 0)
        val control = TestFrames.ack(seq = 1)
        queue.enqueue(control, nowMillis = 2_000)

        val result = queue.poll(nowMillis = 2_001)

        assertEquals(control, result.frame, "CONTROL уходит")
        val expired = result.expired.single()
        assertEquals(DropReason.STREAM_EXPIRED, expired.reason)
        assertEquals(listOf(stale), expired.frames, "и это тот же самый опрос")
    }

    @Test
    fun streamIsSentAsSoonAsControlDrains() {
        val queue = FrameQueue()
        queue.enqueue(TestFrames.rideControlEnd(seq = 5), nowMillis = 0)
        queue.enqueue(TestFrames.telemetry(seq = 1), nowMillis = 0)

        assertNotNull(queue.poll(nowMillis = 0).frame, "CONTROL первым")
        val stream = queue.poll(nowMillis = 1).frame
        assertNotNull(stream, "STREAM не голодает, когда CONTROL кончился")
        assertEquals(TestFrames.telemetry(seq = 1), stream)
    }

    @Test
    fun queueReportsNothingWhenItIsEmpty() {
        val queue = FrameQueue()
        assertTrue(queue.isEmpty)
        val result: PollResult = queue.poll(nowMillis = 0)
        assertNull(result.frame)
        assertTrue(result.expired.isEmpty())
        assertEquals(0, queue.pendingCount)
    }

    @Test
    fun framesOfDifferentClassesAreKeptInTheirOwnQueues() {
        val queue = FrameQueue()
        queue.enqueue(TestFrames.telemetry(), nowMillis = 0)
        queue.enqueue(TestFrames.notification(), nowMillis = 0)
        queue.enqueue(TestFrames.ack(), nowMillis = 0)

        assertEquals(1, queue.pendingCount(FramePriority.CONTROL))
        assertEquals(1, queue.pendingCount(FramePriority.EVENT))
        assertEquals(1, queue.pendingCount(FramePriority.STREAM))
        assertEquals(3, queue.pendingCount)

        val order = (0 until 3).mapNotNull { queue.poll(nowMillis = it * 1_000L).frame?.type }
        assertEquals(
            listOf(FrameType.ACK, FrameType.NOTIFICATION, FrameType.TELEMETRY),
            order,
        )
    }

    /**
     * Явная таблица канона ADR-004 (6 CONTROL + 3 EVENT + 2 STREAM): тест ловит
     * переклассификацию любого типа, а не только перечисленных в нём.
     */
    @Test
    fun everyFrameTypeBelongsToItsCanonicalClass() {
        val canonical = mapOf(
            FrameType.HELLO to FramePriority.CONTROL,
            FrameType.TIME_SYNC to FramePriority.CONTROL,
            FrameType.ACK to FramePriority.CONTROL,
            FrameType.MEDIA_COMMAND to FramePriority.CONTROL,
            FrameType.RIDE_CONTROL to FramePriority.CONTROL,
            FrameType.RIDE_SESSION to FramePriority.CONTROL,
            FrameType.NOTIFICATION to FramePriority.EVENT,
            FrameType.ICON to FramePriority.EVENT,
            FrameType.MEDIA_METADATA to FramePriority.EVENT,
            FrameType.TELEMETRY to FramePriority.STREAM,
            FrameType.POSITION to FramePriority.STREAM,
        )

        assertEquals(canonical, FrameType.entries.associateWith { it.priority })
    }

    /** `ride_session` is CONTROL and is not displaced by queued STREAM/EVENT. */
    @Test
    fun rideSessionIsControlAndIsNotDisplacedByLowerClasses() {
        val queue = FrameQueue()
        val stream = TestFrames.telemetry(seq = 1)
        val event = TestFrames.notification(seq = 2)
        val session = TestFrames.rideSession(seq = 3)

        assertEquals(EnqueueResult.Queued, queue.enqueue(stream, nowMillis = 0))
        assertEquals(EnqueueResult.Queued, queue.enqueue(event, nowMillis = 0))
        assertEquals(EnqueueResult.Queued, queue.enqueue(session, nowMillis = 0))

        assertEquals(session, queue.poll(nowMillis = 0).frame, "ride_session leaves first")
        assertEquals(event, queue.poll(nowMillis = 0).frame, "EVENT follows CONTROL")
        assertEquals(stream, queue.poll(nowMillis = 0).frame, "STREAM is last")
        assertTrue(queue.isEmpty)
    }

    /** Класс CONTROL уходит на первом опросе, пока EVENT ждёт свой слот. */
    @Test
    fun controlClassFramesLeaveBeforeAThrottledEvent() {
        val queue = FrameQueue()
        val firstEvent = TestFrames.notification(seq = 1, notifId = 1)
        queue.enqueue(firstEvent, nowMillis = 0)
        assertEquals(firstEvent, queue.poll(nowMillis = 0).frame, "слот EVENT занят")

        queue.enqueue(TestFrames.notification(seq = 2, notifId = 2), nowMillis = 10)
        val timeSync = TestFrames.timeSync(seq = 3)
        val rideControl = TestFrames.rideControlEnd(seq = 4)
        queue.enqueue(timeSync, nowMillis = 10)
        queue.enqueue(rideControl, nowMillis = 10)

        assertEquals(timeSync, queue.poll(nowMillis = 10).frame, "TIME_SYNC не ждёт 500 мс")
        assertEquals(rideControl, queue.poll(nowMillis = 10).frame, "RIDE_CONTROL тоже")
        assertNull(queue.poll(nowMillis = 10).frame, "а EVENT всё ещё ждёт слот")
    }
}
