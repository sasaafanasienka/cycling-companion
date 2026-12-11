package com.velocompanion.companion.link

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Выбор адреса при скане (ADR-006, шаг 3 порядка сессии; N-1).
 *
 * На стенде с двумя `primary` «первый найденный» — это лотерея; при сохранённой
 * записи решение принимает адрес из неё. Проверяется на JVM: радио здесь нет.
 */
class PeerSelectorTest {

    @Test
    fun `with a stored address only that address is accepted`() {
        val selector = PeerSelector("AA:BB:CC:DD:EE:01")

        assertEquals("AA:BB:CC:DD:EE:01", selector.scanAddress, "адрес идёт в ScanFilter")
        assertTrue(selector.accepts("AA:BB:CC:DD:EE:01"))
        assertTrue(selector.accepts("aa:bb:cc:dd:ee:01"), "регистр адреса не важен")
        assertFalse(selector.accepts("AA:BB:CC:DD:EE:02"), "чужой primary не подходит")
        assertFalse(selector.accepts(null))
    }

    @Test
    fun `without a record the first found device is accepted`() {
        val selector = PeerSelector(null)

        assertNull(selector.scanAddress, "фильтра по адресу нет")
        assertTrue(selector.accepts("AA:BB:CC:DD:EE:02"))
        assertTrue(selector.accepts(null))
    }
}
