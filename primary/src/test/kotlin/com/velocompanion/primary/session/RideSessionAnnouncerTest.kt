package com.velocompanion.primary.session

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.RideSessionPayload
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Unit contract of the per-ride id and announcement state (E01-REQ-108,
 * ADR-015): generation once, a fresh id after the ride ends, CONTROL frame
 * shape, pending retry after a refused enqueue and no-op repeats.
 */
class RideSessionAnnouncerTest {

    @Test
    fun `a session generates its id once and a repeated start keeps it`() {
        var calls = 0
        val announcer = RideSessionAnnouncer(
            newSessionId = {
                calls++
                5uL
            },
            nextSeq = { 0 },
            enqueue = { true },
        )

        assertEquals(5uL, announcer.startSession())
        assertEquals(5uL, announcer.startSession())
        assertEquals(1, calls)
        assertTrue(announcer.isSessionActive)
        assertEquals(5uL, announcer.currentSessionId)
    }

    @Test
    fun `a new ride after end gets a new generated id and the old one is gone`() {
        val ids = ArrayDeque(listOf(1uL, 2uL))
        val announcer = RideSessionAnnouncer(
            newSessionId = { ids.removeFirst() },
            nextSeq = { 0 },
            enqueue = { true },
        )

        assertEquals(1uL, announcer.startSession())
        announcer.endSession()
        assertFalse(announcer.isSessionActive)
        assertNull(announcer.currentSessionId)

        assertEquals(2uL, announcer.startSession())
        assertNotEquals(1uL, announcer.currentSessionId)
    }

    @Test
    fun `an id already issued in this process is redrawn instead of reused`() {
        val ids = ArrayDeque(listOf(1uL, 1uL, 2uL))
        var draws = 0
        val announcer = RideSessionAnnouncer(
            newSessionId = {
                draws++
                ids.removeFirst()
            },
            nextSeq = { 0 },
            enqueue = { true },
        )

        assertEquals(1uL, announcer.startSession())
        announcer.endSession()
        assertEquals(2uL, announcer.startSession())
        assertEquals(3, draws, "the repeated first draw was rejected")
    }

    @Test
    fun `flush queues a 12 byte schema 2 1 ride_session and clears pending`() {
        val enqueued = mutableListOf<Frame>()
        val announcer = RideSessionAnnouncer(
            newSessionId = { 0x0123_4567_89AB_CDEFuL },
            nextSeq = { 11 },
            enqueue = { frame ->
                enqueued += frame
                true
            },
        )
        announcer.startSession()

        assertTrue(announcer.requestAnnouncement())
        assertTrue(announcer.flush())
        assertFalse(announcer.hasPendingAnnouncement)
        val frame = enqueued.single()
        assertEquals(FrameType.RIDE_SESSION, frame.type)
        assertEquals(Version.V2_1, frame.version)
        assertEquals(11, frame.seq)
        assertEquals(0x0123_4567_89AB_CDEFuL, (frame.payload as RideSessionPayload).sessionId)
        assertEquals("21220b00efcdab8967452301", FrameCodec.encode(frame).joinToString("") {
            "%02x".format(it.toInt() and 0xFF)
        })

        assertTrue(announcer.flush(), "nothing pending is a successful no-op")
        assertEquals(1, enqueued.size, "a repeated flush does not queue the same value again")
    }

    @Test
    fun `a refused enqueue keeps the announcement pending for retry`() {
        val enqueued = mutableListOf<Frame>()
        var attempts = 0
        val announcer = RideSessionAnnouncer(
            newSessionId = { 42uL },
            nextSeq = { 1 },
            enqueue = { frame ->
                attempts++
                if (attempts == 1) {
                    false
                } else {
                    enqueued += frame
                    true
                }
            },
        )
        announcer.startSession()
        announcer.requestAnnouncement()

        assertFalse(announcer.flush())
        assertTrue(announcer.hasPendingAnnouncement)
        assertTrue(enqueued.isEmpty())

        assertTrue(announcer.flush())
        assertFalse(announcer.hasPendingAnnouncement)
        assertEquals(2, attempts)
        assertEquals(42uL, (enqueued.single().payload as RideSessionPayload).sessionId)
    }

    @Test
    fun `repeated requests before flush collapse into one frame`() {
        val enqueued = mutableListOf<Frame>()
        val announcer = RideSessionAnnouncer(
            newSessionId = { 7uL },
            nextSeq = { 3 },
            enqueue = { frame ->
                enqueued += frame
                true
            },
        )
        announcer.startSession()

        assertTrue(announcer.requestAnnouncement())
        assertTrue(announcer.requestAnnouncement())
        assertTrue(announcer.flush())

        assertEquals(1, enqueued.size)
        assertEquals(7uL, (enqueued.single().payload as RideSessionPayload).sessionId)
    }

    @Test
    fun `requesting before a session and ending with a pending frame queue nothing`() {
        val enqueued = mutableListOf<Frame>()
        val announcer = RideSessionAnnouncer(
            newSessionId = { 9uL },
            nextSeq = { 0 },
            enqueue = { frame ->
                enqueued += frame
                true
            },
        )

        assertFalse(announcer.requestAnnouncement())
        announcer.startSession()
        assertTrue(announcer.requestAnnouncement())
        announcer.endSession()
        assertFalse(announcer.hasPendingAnnouncement)

        assertTrue(announcer.flush())
        assertFalse(announcer.requestAnnouncement())
        assertTrue(enqueued.isEmpty(), "ending the ride drops the pending announcement")
    }
}
