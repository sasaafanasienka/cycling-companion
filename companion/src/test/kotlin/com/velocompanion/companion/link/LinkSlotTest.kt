package com.velocompanion.companion.link

import com.velocompanion.companion.ble.FrameTransport
import com.velocompanion.companion.ble.LinkState
import com.velocompanion.companion.ble.TransportResult
import com.velocompanion.companion.ble.loopbackPair
import com.velocompanion.protocol.Frame
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Жизнь линка (F-5, R-2): потеря связи освобождает слот, а зависшее подключение
 * освобождается повторным поиском, чтобы кнопка «Найти основной телефон» не
 * становилась мёртвой навсегда.
 *
 * Проверяется на loopback и на минимальном фейке транспорта: сам слот — это
 * настоящий код, который держат оба графа.
 */
class LinkSlotTest {

    /** Транспорт с заданным состоянием: нужен, чтобы изобразить висящий `Connecting`. */
    private class FakeTransport(initial: LinkState) : FrameTransport {

        private val _state = MutableStateFlow(initial)
        override val state: StateFlow<LinkState> = _state.asStateFlow()
        override val incoming: Flow<Frame> = emptyFlow()

        var closed: Boolean = false
            private set

        override suspend fun send(frame: Frame): TransportResult = TransportResult.Accepted

        override suspend fun close() {
            closed = true
        }
    }

    @Test
    fun `a released link is not reused and the next open creates a new one`() {
        val (first, _) = loopbackPair()
        val (second, _) = loopbackPair()
        val slot = LinkSlot<FrameTransport>()

        val opened = slot.open { first }
        assertSame(first, opened)
        assertSame(first, slot.open { error("пока линк жив, второй не создаётся") })

        assertTrue(slot.release(first), "владелец освобождает слот")
        assertNull(slot.link, "после потери связи линка нет")

        val next = slot.open { second }
        assertSame(second, next)
        assertNotSame(first, next, "закрытый транспорт не переиспользуется")
    }

    @Test
    fun `a refused open leaves the slot empty for the next attempt`() {
        val slot = LinkSlot<FrameTransport>()
        var attempts = 0

        assertNull(slot.open { attempts++; null })
        assertEquals(1, attempts)
        assertNull(slot.link)

        val (transport, _) = loopbackPair()
        assertSame(transport, slot.open { attempts++; transport })
        assertEquals(2, attempts, "повторная попытка снова спрашивает фабрику")
    }

    @Test
    fun `a foreign link cannot release the slot`() {
        val (owned, _) = loopbackPair()
        val (foreign, _) = loopbackPair()
        val slot = LinkSlot<FrameTransport>()
        val opened = slot.open { owned }

        assertFalse(slot.release(foreign), "чужой линк слот не освобождает")
        assertSame(opened, slot.link)
        assertTrue(slot.release(owned))
        assertNull(slot.link)
    }

    @Test
    fun `a hanging scan is released by the next search but a live link is kept`() {
        val slot = LinkSlot<FrameTransport>()
        val hanging = FakeTransport(LinkState.Connecting)
        slot.open { hanging }
        assertSame(hanging, slot.link)

        val isConnecting: (FrameTransport) -> Boolean = { it.state.value is LinkState.Connecting }

        assertFalse(
            slot.releaseIfStale(hanging) { it.state.value is LinkState.Live },
            "живой линк повторный поиск не трогает",
        )
        assertSame(hanging, slot.link)

        assertTrue(slot.releaseIfStale(hanging, isConnecting), "висящий Connecting освобождается")
        assertNull(slot.link)

        val (fresh, _) = loopbackPair()
        assertSame(fresh, slot.open { fresh }, "повторный поиск открывает новый транспорт")
    }
}
