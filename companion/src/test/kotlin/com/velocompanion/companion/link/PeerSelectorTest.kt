package com.velocompanion.companion.link

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Выбор результата при скане (ADR-006, шаг 2 порядка сессии; INV-20).
 *
 * Главное, что здесь держится: скан **не** фильтруется адресом. Записанный
 * адрес — проверка идентичности, и чужой адрес не должен ни запирать поиск, ни
 * молча подключать чужой телефон. Проверяется на JVM: радио здесь нет.
 */
class PeerSelectorTest {

    @Test
    fun `the scan is never pinned to an address`() {
        val selector = PeerSelector("AA:BB:CC:DD:EE:01")

        assertNull(selector.scanAddress, "адреса в ScanFilter нет: иначе смена адреса запирает поиск")
    }

    @Test
    fun `a matching address is taken at once`() {
        val selector = PeerSelector("AA:BB:CC:DD:EE:01")
        selector.onScanStarted(nowMillis = 0L)

        assertEquals("AA:BB:CC:DD:EE:01", selector.choose("AA:BB:CC:DD:EE:01", 1_000L))
        assertEquals(
            "aa:bb:cc:dd:ee:01",
            selector.choose("aa:bb:cc:dd:ee:01", 1_000L),
            "регистр адреса не важен",
        )
    }

    @Test
    fun `a foreign address is ignored until the grace has passed`() {
        val selector = PeerSelector("AA:BB:CC:DD:EE:01")
        selector.onScanStarted(nowMillis = 0L)

        assertNull(
            selector.choose("AA:BB:CC:DD:EE:02", 9_999L),
            "чужой адрес не подключается, пока запись ещё может ответить",
        )
        assertFalse(selector.accepts("AA:BB:CC:DD:EE:02"), "чужой адрес остаётся чужим")
    }

    @Test
    fun `a scan without an address finds the peer under a foreign recorded address`() {
        val selector = PeerSelector("AA:BB:CC:DD:EE:01")
        selector.onScanStarted(nowMillis = 0L)

        assertEquals(
            "AA:BB:CC:DD:EE:02",
            selector.choose("AA:BB:CC:DD:EE:02", PeerSelector.ADDRESS_GRACE_MILLIS),
            "после 10 секунд без совпадений пир отдаётся модели: она скажет «это не та пара»",
        )
    }

    @Test
    fun `without a record the first found device is taken`() {
        val selector = PeerSelector(null)
        selector.onScanStarted(nowMillis = 0L)

        assertNull(selector.scanAddress, "фильтра по адресу нет")
        assertEquals("AA:BB:CC:DD:EE:02", selector.choose("AA:BB:CC:DD:EE:02", 0L))
        assertTrue(selector.accepts("AA:BB:CC:DD:EE:02"))
    }

    @Test
    fun `a changed peer RPA resolves through the recorded identity address at once`() {
        val selector = PeerSelector(
            expectedAddress = "54:77:E2:22:B6:21",
            expectedIdentityAddress = "E4:84:D3:F2:A6:35",
        )
        selector.onScanStarted(nowMillis = 0L)

        assertTrue(selector.accepts("E4:84:D3:F2:A6:35"), "identity из записи пары принят сразу")
        assertEquals(
            "E4:84:D3:F2:A6:35",
            selector.choose("E4:84:D3:F2:A6:35", nowMillis = 0L),
        )
        assertTrue(selector.accepts("e4:84:d3:f2:a6:35"))
        assertTrue(selector.accepts("54:77:E2:22:B6:21"), "старый bonded RPA тоже остаётся адресом записи")
        assertFalse(selector.accepts("AA:BB:CC:DD:EE:99"), "чужой адрес остаётся чужим")
    }

    @Test
    fun `a result without an address and a foreign candidate before the start are not taken`() {
        val selector = PeerSelector("AA:BB:CC:DD:EE:01")

        assertNull(selector.choose(null, 0L), "адрес результата — единственный факт; без него подключаться некуда")
        assertNull(
            selector.choose("AA:BB:CC:DD:EE:02", 60_000L),
            "пока скан не отмечен как начатый, «давно ищем» — не факт",
        )
    }
}
