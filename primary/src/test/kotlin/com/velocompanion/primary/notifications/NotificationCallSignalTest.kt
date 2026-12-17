package com.velocompanion.primary.notifications

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The primary call/missed classification of E04 s03 (E04-REQ-94..100,
 * ADR-009): only the public category, `AudioManager.mode` and
 * `fullScreenIntent` facts decide an event; a confirmed call is `call`, an
 * unconfirmed category-call is `posted`, a ringing key's updates stay `call`,
 * a ring end/removal is `removed`, and `CATEGORY_MISSED_CALL` is `missed_call`.
 */
class NotificationCallSignalTest {

    private class Fixture(
        filter: NotificationFilter = NotificationFilter.ALL_APPS,
        favourites: List<String> = emptyList(),
        ownPackage: String = "",
    ) {
        var settings: NotificationSettings = NotificationSettings(filter, favourites)
        var filteredCount: Int = 0
            private set

        val engine: NotificationFilterEngine = NotificationFilterEngine(
            settings = { settings },
            onFiltered = { filteredCount += 1 },
        )

        val frames: MutableList<Frame> = mutableListOf()
        private var seq: Int = 0

        val pipeline: PrimaryNotificationPipeline = PrimaryNotificationPipeline(
            filter = engine::onNotification,
            nextSeq = { seq++ and 0xFF },
            send = { frames += it },
            packageDigest = { 0x1234 },
            ownPackage = ownPackage,
        )

        fun notifications(): List<NotificationPayload> =
            frames.mapNotNull { it.payload as? NotificationPayload }

        fun events(): List<Int> = notifications().map { it.event }
    }

    private fun call(
        modeRingtone: Boolean = false,
        fullScreenIntent: Boolean = false,
    ): CallSignalFacts = CallSignalFacts(
        category = CallSignalClassifier.CATEGORY_CALL,
        modeRingtone = modeRingtone,
        hasFullScreenIntent = fullScreenIntent,
    )

    private fun missed(): CallSignalFacts = CallSignalFacts(
        category = CallSignalClassifier.CATEGORY_MISSED_CALL,
    )

    @Test
    fun `call needs category call and one confirmation while misses use the missed category`() {
        val mode = call(modeRingtone = true)
        val fullScreen = call(fullScreenIntent = true)
        val both = call(modeRingtone = true, fullScreenIntent = true)
        val unconfirmed = call()
        val otherCategory = CallSignalFacts(
            category = "msg",
            modeRingtone = true,
            hasFullScreenIntent = true,
        )

        assertEquals(CallSignalDecision.Ringing, CallSignalClassifier.classify(mode, wasRinging = false))
        assertEquals(CallSignalDecision.Ringing, CallSignalClassifier.classify(fullScreen, wasRinging = false))
        assertEquals(CallSignalDecision.Ringing, CallSignalClassifier.classify(both, wasRinging = false))
        assertEquals(CallSignalDecision.Ordinary, CallSignalClassifier.classify(unconfirmed, wasRinging = false))
        assertEquals(CallSignalDecision.Ordinary, CallSignalClassifier.classify(otherCategory, wasRinging = false))
        assertEquals(CallSignalDecision.Ordinary, CallSignalClassifier.classify(CallSignalFacts(), wasRinging = false))
        assertEquals(CallSignalDecision.Missed, CallSignalClassifier.classify(missed(), wasRinging = false))
        assertEquals(CallSignalDecision.Missed, CallSignalClassifier.classify(missed(), wasRinging = true))

        assertEquals(
            CallSignalDecision.Ended,
            CallSignalClassifier.classify(unconfirmed, wasRinging = true),
            "a ringing call that lost its confirmation has ended",
        )
        assertEquals(
            CallSignalDecision.Ended,
            CallSignalClassifier.classify(otherCategory, wasRinging = true),
            "a ringing key whose notification is no longer a call has ended",
        )
        assertEquals(
            CallSignalDecision.Ringing,
            CallSignalClassifier.classify(mode, wasRinging = true),
            "while a call rings its updates stay call",
        )
        assertEquals("call", CallSignalClassifier.CATEGORY_CALL)
        assertEquals("missed_call", CallSignalClassifier.CATEGORY_MISSED_CALL)
    }

    @Test
    fun `a confirmed call is call and an unconfirmed category call stays posted`() {
        val fixture = Fixture()

        fixture.pipeline.onPosted("ring", "pkg", "Мама", "", { null }, call(modeRingtone = true))
        fixture.pipeline.onPosted("uncertain", "pkg", "Мама", "", { null }, call())

        assertEquals(
            listOf(NotificationEvent.CALL, NotificationEvent.POSTED),
            fixture.events(),
            "E04-REQ-94..95: only the confirmed signal rises to call",
        )
        assertTrue(fixture.notifications().all { it.event != NotificationEvent.UPDATED })
        assertEquals(0, fixture.filteredCount)
    }

    @Test
    fun `ringing updates of the same notif id remain call with one stable id`() {
        val fixture = Fixture()

        fixture.pipeline.onPosted("ring", "pkg", "Мама", "", { null }, call(modeRingtone = true))
        fixture.pipeline.onPosted(
            "ring",
            "pkg",
            "Мама (обновление)",
            "",
            { null },
            call(fullScreenIntent = true),
        )
        fixture.pipeline.onRemoved("ring")

        assertEquals(
            listOf(NotificationEvent.CALL, NotificationEvent.CALL, NotificationEvent.REMOVED),
            fixture.events(),
            "E04-REQ-97..98: updates stay call, removal sends removed",
        )
        val ids = fixture.notifications().map { it.notifId }.distinct()
        assertEquals(1, ids.size, "one stable local id for the ringing trio")
        assertEquals("Мама (обновление)", fixture.notifications()[1].sender)
    }

    @Test
    fun `a ringing call that loses its confirmation or is removed ends with removed`() {
        val lost = Fixture()
        lost.pipeline.onPosted("ring", "pkg", "Мама", "", { null }, call(modeRingtone = true))
        lost.pipeline.onPosted("ring", "pkg", "Мама", "", { null }, call())

        assertEquals(
            listOf(NotificationEvent.CALL, NotificationEvent.REMOVED),
            lost.events(),
            "E04-REQ-98: the ringing call ends when its confirmation disappears",
        )
        assertEquals(1, lost.notifications().map { it.notifId }.distinct().size)

        // The same OS key can ring again later; the ended ring released it.
        lost.pipeline.onPosted("ring", "pkg", "Мама", "", { null }, call(fullScreenIntent = true))
        assertEquals(NotificationEvent.CALL, lost.events().last())
        assertEquals(2, lost.notifications().last().notifId)

        val removed = Fixture()
        removed.pipeline.onPosted("ring", "pkg", "Мама", "", { null }, call(modeRingtone = true))
        removed.pipeline.onRemoved("ring")
        assertEquals(
            listOf(NotificationEvent.CALL, NotificationEvent.REMOVED),
            removed.events(),
            "E04-REQ-98: an explicit removal of the ring sends removed",
        )
    }

    @Test
    fun `a missed category is missed call and calls pass every filter`() {
        val filters = listOf(
            NotificationFilter.ALL_APPS,
            NotificationFilter.CALLS_ONLY,
            NotificationFilter.FAVOURITES,
        )
        filters.forEach { filter ->
            val callFixture = Fixture(filter = filter)
            callFixture.pipeline.onPosted("ring", "pkg", "Мама", "", { null }, call(modeRingtone = true))
            assertEquals(listOf(NotificationEvent.CALL), callFixture.events(), "filter=$filter")
            assertEquals(0, callFixture.filteredCount, "filter=$filter")
            assertEquals(filter.verdict, callFixture.notifications().single().verdict, "filter=$filter")

            val missedFixture = Fixture(filter = filter)
            missedFixture.pipeline.onPosted("missing", "pkg", "Мама", "", { null }, missed())
            assertEquals(listOf(NotificationEvent.MISSED_CALL), missedFixture.events(), "filter=$filter")
            assertEquals(0, missedFixture.filteredCount, "filter=$filter")
            assertEquals(filter.verdict, missedFixture.notifications().single().verdict, "filter=$filter")
        }
    }

    @Test
    fun `an unconfirmed category call is an ordinary posted notification for the filter`() {
        val fixture = Fixture(filter = NotificationFilter.CALLS_ONLY)

        fixture.pipeline.onPosted("uncertain", "pkg", "Мама", "Привет", { null }, call())

        assertTrue(fixture.frames.isEmpty(), "E04-REQ-95: posted still obeys the s01 filter")
        assertEquals(1, fixture.filteredCount)
    }

    @Test
    fun `a missed call after a ring sends missed call with the same id when transformed in place`() {
        val inPlace = Fixture()
        inPlace.pipeline.onPosted("ring", "pkg", "Мама", "", { null }, call(modeRingtone = true))
        inPlace.pipeline.onPosted("ring", "pkg", "Мама", "", { null }, missed())

        assertEquals(
            listOf(NotificationEvent.CALL, NotificationEvent.MISSED_CALL),
            inPlace.events(),
            "E04-REQ-96, 99: the dialer transformed the ringing notification into a missed call",
        )
        assertEquals(1, inPlace.notifications().map { it.notifId }.distinct().size)

        val newKey = Fixture()
        newKey.pipeline.onPosted("ring", "pkg", "Мама", "", { null }, call(modeRingtone = true))
        newKey.pipeline.onRemoved("ring")
        newKey.pipeline.onPosted("missing", "pkg", "Мама", "", { null }, missed())
        assertEquals(
            listOf(NotificationEvent.CALL, NotificationEvent.REMOVED, NotificationEvent.MISSED_CALL),
            newKey.events(),
            "E04-REQ-98..99: ring removal followed by the missed-call notification",
        )
        assertEquals(
            listOf(1, 1, 2),
            newKey.notifications().map { it.notifId },
            "the missed notification gets its own local id",
        )
    }
}
