package com.velocompanion.companion.ride

import com.velocompanion.companion.platform.MonotonicClock

/** Подставные монотонные часы: тест двигает время сам и никогда не спит. */
class FakeMonotonicClock(var now: Long = 0L) : MonotonicClock {

    override fun nowMillis(): Long = now

    fun advanceBy(millis: Long) {
        now += millis
    }

    /** Перегрузка для констант из `VeloTimings`, которые заданы в Int. */
    fun advanceBy(millis: Int) {
        now += millis.toLong()
    }
}
