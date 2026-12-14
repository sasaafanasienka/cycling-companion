package com.velocompanion.primary.link

import org.junit.Test
import kotlin.test.assertEquals

/**
 * Отказ рекламы как значение (R41, R42, INV-5).
 *
 * Код `onStartFailure` раньше выбрасывался, и три разные причины выглядели
 * одной строкой «не удалось». Здесь проверяется перевод кода в причину: от неё
 * зависит текст на экране и то, что попадёт в диагностику отдельным числом.
 */
class AdvertiseCodesTest {

    @Test
    fun `too many advertisers keeps its own cause`() {
        assertEquals(
            LinkStartFailure.ADVERTISE_TOO_MANY_ADVERTISERS,
            advertiseFailure(AdvertiseCode.TOO_MANY_ADVERTISERS),
        )
    }

    @Test
    fun `an internal failure and a repeated start are the same answer for the rider`() {
        assertEquals(
            LinkStartFailure.ADVERTISE_INTERNAL_ERROR,
            advertiseFailure(AdvertiseCode.INTERNAL_ERROR),
        )
        assertEquals(
            LinkStartFailure.ADVERTISE_INTERNAL_ERROR,
            advertiseFailure(AdvertiseCode.ALREADY_STARTED),
        )
    }

    @Test
    fun `a packet that does not fit is named separately`() {
        assertEquals(
            LinkStartFailure.ADVERTISE_DATA_TOO_LARGE,
            advertiseFailure(AdvertiseCode.DATA_TOO_LARGE),
        )
    }

    @Test
    fun `an adapter without advertising is not cured by a retry`() {
        assertEquals(
            LinkStartFailure.NO_LE_ADVERTISER,
            advertiseFailure(AdvertiseCode.FEATURE_UNSUPPORTED),
        )
    }

    @Test
    fun `an unknown code stays a plain start failure`() {
        assertEquals(LinkStartFailure.START_FAILED, advertiseFailure(UNKNOWN_CODE))
    }

    @Test
    fun `the refusal keeps the platform code for the diagnostics line`() {
        val refused = LinkStartResult.Refused(
            advertiseFailure(AdvertiseCode.TOO_MANY_ADVERTISERS),
            AdvertiseCode.TOO_MANY_ADVERTISERS,
        )

        assertEquals(2, refused.code)
        assertEquals(LinkStartFailure.ADVERTISE_TOO_MANY_ADVERTISERS, refused.cause)
    }

    private companion object {
        const val UNKNOWN_CODE: Int = 42
    }
}
