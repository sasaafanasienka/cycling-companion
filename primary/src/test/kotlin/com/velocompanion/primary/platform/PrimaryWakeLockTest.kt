package com.velocompanion.primary.platform

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The primary wake-lock budget on the JVM (E01-REQ-85).
 *
 * The Android gateway needs PowerManager, but the timeout bound and the
 * try/finally release are policy: a fake seam proves both without a device.
 */
class PrimaryWakeLockTest {

    @Test
    fun `the identity section acquires only PARTIAL with a timeout of at most ten seconds and releases it`() {
        val gateway = FakeGateway()
        val handle = FakeHandle()
        gateway.handle = handle
        val wakeLock = PrimaryWakeLock(gateway)

        val result = wakeLock.withTimeout { "identity" }

        assertEquals("identity", result)
        assertEquals(listOf(PrimaryWakeLock.TAG to PrimaryWakeLock.WAKE_LOCK_TIMEOUT_MILLIS), gateway.calls)
        assertTrue(gateway.calls.single().second <= 10_000L)
        assertEquals(1, handle.releases)
        assertEquals(1, gateway.acquired)
    }

    @Test
    fun `the wake lock is released when the guarded work throws`() {
        val gateway = FakeGateway()
        val handle = FakeHandle()
        gateway.handle = handle
        val wakeLock = PrimaryWakeLock(gateway)

        assertFailsWith<IllegalStateException> {
            wakeLock.withTimeout { error("identity failed") }
        }

        assertEquals(1, handle.releases, "finally must release the wake lock on the error path too")
        assertTrue(gateway.calls.single().second <= 10_000L)
    }

    @Test
    fun `a timeout above ten seconds is rejected before any acquisition`() {
        val gateway = FakeGateway()

        assertFailsWith<IllegalArgumentException> {
            PrimaryWakeLock(gateway, timeoutMillis = 10_001L).withTimeout { "never runs" }
        }

        assertTrue(gateway.calls.isEmpty())
    }

    @Test
    fun `an unavailable wake lock does not prevent the critical section`() {
        val gateway = FakeGateway()
        val wakeLock = PrimaryWakeLock(gateway)

        val result = wakeLock.withTimeout { 42 }

        assertEquals(42, result)
        assertEquals(1, gateway.calls.size)
    }

    private class FakeGateway : WakeLockGateway {
        val calls = mutableListOf<Pair<String, Long>>()
        var handle: TimedWakeLockHandle? = null
        var acquired = 0
            private set

        override fun acquirePartial(tag: String, timeoutMillis: Long): TimedWakeLockHandle? {
            calls += tag to timeoutMillis
            acquired++
            return handle
        }
    }

    private class FakeHandle : TimedWakeLockHandle {
        var releases = 0
            private set

        override fun release() {
            releases++
            assertTrue(releases <= 1, "a wake lock handle is released once")
        }
    }
}
