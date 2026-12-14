package com.velocompanion.companion.link

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Отказ скана как значение (R39, R47, R49).
 *
 * У публичного `BluetoothLeScanner` нет булева результата: `startScan(filters,
 * settings, callback)` возвращает `void`, поэтому «система не приняла запуск»
 * видно либо до вызова — по собственному бюджету пяти запусков в 30 секунд,
 * либо после — в `onScanFailed(code)`. Оба пути обязаны давать явное состояние:
 * иначе экран считает секунды поиска, которого нет. Радио здесь нет, поэтому
 * проверяются ровно те значения, которые потом попадают в состояние.
 */
class ScanThrottleTest {

    @Test
    fun `a refused start is an explicit refusal, not a running search`() {
        // Первый запуск отклонён системой (выключенный сканер, политика OEM):
        // бюджета нет, значит причина — отказ, а не троттлинг.
        val throttle = ScanThrottle()
        throttle.record(nowMillis = 0L)

        assertFalse(throttle.exhausted(0L), "первый отказ — не троттлинг")
        assertEquals(LinkStartFailure.SCAN_REFUSED, scanFailure(ScanCode.INTERNAL_ERROR))
        assertEquals(LinkStartResult.Refused(LinkStartFailure.SCAN_REFUSED, 3).cause, scanFailure(3))
    }

    @Test
    fun `five starts in thirty seconds refuse the sixth before it burns the budget`() {
        val throttle = ScanThrottle()
        repeat(5) { attempt -> throttle.record(attempt * 1_000L) }

        assertTrue(throttle.exhausted(4_000L), "пять запусков в окне — бюджет израсходован")
        assertEquals(
            LinkStartResult.Refused(LinkStartFailure.SCAN_THROTTLED),
            throttle.startRefusal(4_000L),
            "шестой запуск даже не просится: его откажет платформа",
        )
        assertEquals(26_000L, throttle.retryAfterMillis(4_000L), "ждать до конца окна самого старого запуска")
    }

    @Test
    fun `an empty budget asks the platform for the scan`() {
        val throttle = ScanThrottle()

        assertNull(throttle.startRefusal(0L), "пока бюджет пуст, запуск разрешён")
    }

    @Test
    fun `the window forgets old starts`() {
        val throttle = ScanThrottle()
        repeat(5) { attempt -> throttle.record(attempt * 1_000L) }

        assertFalse(throttle.exhausted(30_000L), "через 30 секунд окно пусто")
        assertEquals(0L, throttle.retryAfterMillis(30_000L))
        assertNull(throttle.startRefusal(30_000L))
    }

    @Test
    fun `the platform throttle code is named as a throttle`() {
        assertEquals(LinkStartFailure.SCAN_THROTTLED, scanFailure(ScanCode.SCANNING_TOO_FREQUENTLY))
    }

    @Test
    fun `every other scan code is one refusal for the rider`() {
        listOf(
            ScanCode.ALREADY_STARTED,
            ScanCode.APPLICATION_REGISTRATION_FAILED,
            ScanCode.INTERNAL_ERROR,
            ScanCode.FEATURE_UNSUPPORTED,
            ScanCode.OUT_OF_HARDWARE_RESOURCES,
            UNKNOWN_CODE,
        ).forEach { code ->
            assertEquals(
                LinkStartFailure.SCAN_REFUSED,
                scanFailure(code),
                "код $code — это «система не дала искать», подробности живут в Refused.code",
            )
        }
    }

    private companion object {
        /** Код, которого в этой версии платформы нет: он всё равно остаётся отказом. */
        const val UNKNOWN_CODE: Int = 99
    }
}
