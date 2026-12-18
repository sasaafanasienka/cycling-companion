package com.velocompanion.primary.notifications

import com.velocompanion.protocol.DecodeResult
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameCodec
import com.velocompanion.protocol.FrameFlags
import com.velocompanion.protocol.FrameType
import com.velocompanion.protocol.Utf8
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The primary producer of E04 s02 (E04-REQ-45..63): stable ids, the s01 filter
 * before any frame, allowed fields only, truncation, icon once and the
 * unknown-removal policy.
 */
class PrimaryNotificationPipelineTest {

    private class Fixture(
        filter: NotificationFilter = NotificationFilter.ALL_APPS,
        favourites: List<String> = emptyList(),
        digest: Int = 0x1234,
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
        val postedNotifications: MutableList<Pair<String, Int>> = mutableListOf()
        private var seq: Int = 0

        val pipeline: PrimaryNotificationPipeline = PrimaryNotificationPipeline(
            filter = engine::onNotification,
            nextSeq = { seq++ and 0xFF },
            send = { frames += it },
            packageDigest = { digest },
            ownPackage = ownPackage,
            onNotificationPosted = { kind, notifId -> postedNotifications += kind to notifId },
        )

        /** Simulates the graph's sender confirming every frame as Sent. */
        fun confirmSent() {
            frames.forEach { pipeline.onFrameSent(it) }
        }
    }

    @Test
    fun `posted updated and removed keep one local id and only the allowed fields`() {
        val fixture = Fixture()

        fixture.pipeline.onPosted("key", "pkg", "Аня", "Привет", { null })
        fixture.pipeline.onPosted("key", "pkg", "Аня", "Обновлено", { null })
        fixture.pipeline.onRemoved("key")

        assertEquals(3, fixture.frames.size)
        val payloads = fixture.frames.map { it.payload as NotificationPayload }
        assertEquals(
            listOf(NotificationEvent.POSTED, NotificationEvent.UPDATED, NotificationEvent.REMOVED),
            payloads.map { it.event },
        )
        assertEquals(1, payloads.map { it.notifId }.distinct().size, "E04-REQ-48: one id for the trio")
        assertEquals(listOf(1, 1, 1), payloads.map { it.verdict })
        assertEquals(0, payloads[0].iconId)
        assertEquals("Аня", payloads[0].sender)
        assertEquals("Привет", payloads[0].text)
        assertEquals("", payloads[2].sender)
        assertEquals("", payloads[2].text)
    }

    @Test
    fun `calls-only rejects a message before any frame and the rejection is counted once`() {
        val fixture = Fixture(filter = NotificationFilter.CALLS_ONLY)
        val mask = ByteArray(32) { 1 }

        fixture.pipeline.onPosted("key", "pkg", "Мама", "Привет", { mask })
        fixture.pipeline.onPosted("key", "pkg", "Мама", "Привет снова", { mask })
        fixture.pipeline.onRemoved("key")

        assertTrue(
            fixture.frames.isEmpty(),
            "E04-REQ-29..30, 35: neither the notification nor its icon reaches the queue",
        )
        assertEquals(1, fixture.filteredCount, "E04-REQ-31: one filtered line per rejection")
    }

    @Test
    fun `accepted messages carry verdict 1 for all apps and 3 for favourites`() {
        val all = Fixture(filter = NotificationFilter.ALL_APPS)
        all.pipeline.onPosted("k", "pkg", "Аня", "text", { null })
        assertEquals(1, (all.frames.single().payload as NotificationPayload).verdict)

        val favourites = Fixture(
            filter = NotificationFilter.FAVOURITES,
            favourites = listOf("Мама"),
        )
        favourites.pipeline.onPosted("k1", "pkg", " мама ", "text", { null })
        favourites.pipeline.onPosted("k2", "pkg", "Магазин", "text", { null })

        assertEquals(1, favourites.frames.size)
        assertEquals(3, (favourites.frames.single().payload as NotificationPayload).verdict)
        assertEquals(1, favourites.filteredCount)
    }

    @Test
    fun `call values pass through the filter as values with verdict 2`() {
        val fixture = Fixture(filter = NotificationFilter.CALLS_ONLY)

        fixture.pipeline.onNotification("call", "pkg", NotificationEvent.CALL, "Мама", "", { null })
        fixture.pipeline.onNotification(
            "missed",
            "pkg",
            NotificationEvent.MISSED_CALL,
            "Мама",
            "",
            { null },
        )

        val payloads = fixture.frames.map { it.payload as NotificationPayload }
        assertEquals(
            listOf(NotificationEvent.CALL, NotificationEvent.MISSED_CALL),
            payloads.map { it.event },
        )
        assertTrue(payloads.all { it.verdict == 2 })
        assertEquals(0, fixture.filteredCount)
    }

    @Test
    fun `an allowed update uses the current verdict after a filter change`() {
        val fixture = Fixture(filter = NotificationFilter.ALL_APPS)

        fixture.pipeline.onPosted("k", "pkg", "Аня", "t", { null })
        fixture.settings = fixture.settings.copy(filter = NotificationFilter.CALLS_ONLY)
        fixture.pipeline.onPosted("k", "pkg", "Аня", "t2", { null })

        val payloads = fixture.frames.map { it.payload as NotificationPayload }
        assertEquals(
            listOf(NotificationEvent.POSTED, NotificationEvent.UPDATED),
            payloads.map { it.event },
        )
        assertEquals(listOf(1, 2), payloads.map { it.verdict })
        assertEquals(0, fixture.filteredCount)
    }

    @Test
    fun `long sender and text are cut at code point boundaries and set TRUNCATED`() {
        val fixture = Fixture()
        val sender = "Аня" + "😀".repeat(10)
        val text = "Привет " + "😀".repeat(30)

        fixture.pipeline.onPosted("key", "pkg", sender, text, { null })

        val frame = fixture.frames.single()
        val payload = frame.payload as NotificationPayload
        assertTrue(payload.wasTruncated)
        assertTrue(frame.flags.has(FrameFlags.TRUNCATED))

        val encoded = FrameCodec.encode(frame)
        val decoded = (FrameCodec.decode(encoded) as DecodeResult.Decoded).frame
        assertTrue(decoded.flags.has(FrameFlags.TRUNCATED))
        val wire = decoded.payload as NotificationPayload
        assertTrue(Utf8.byteLength(wire.sender) <= NotificationPayload.SENDER_LIMIT_BYTES)
        assertTrue(Utf8.byteLength(wire.text) <= NotificationPayload.TEXT_LIMIT_BYTES)
        assertEquals(Utf8.truncate(sender, NotificationPayload.SENDER_LIMIT_BYTES), wire.sender)
        assertEquals(Utf8.truncate(text, NotificationPayload.TEXT_LIMIT_BYTES), wire.text)
        assertTrue(encoded.size <= 127)
    }

    @Test
    fun `the icon is sent once per package and the notification carries its id`() {
        val fixture = Fixture(digest = 0x1234)
        val mask = ByteArray(32) { (it + 1).toByte() }

        fixture.pipeline.onPosted("k1", "pkg", "Аня", "t", { mask })
        fixture.confirmSent()
        fixture.pipeline.onPosted("k2", "pkg", "Аня", "t2", { mask })
        fixture.confirmSent()
        fixture.pipeline.onPosted("k3", "other", "Боря", "t3", { mask })
        fixture.confirmSent()

        assertEquals(5, fixture.frames.size)
        assertEquals(
            listOf(
                FrameType.ICON,
                FrameType.NOTIFICATION,
                FrameType.NOTIFICATION,
                FrameType.ICON,
                FrameType.NOTIFICATION,
            ),
            fixture.frames.map { it.type },
        )
        val icon = fixture.frames[0].payload as IconPayload
        assertEquals(1, icon.iconId)
        assertEquals(0x1234, icon.packageDigest)
        assertEquals(IconPayload.FORMAT_MONOCHROME_16X16, icon.format)
        assertTrue(icon.bitmap.contentEquals(mask))
        assertEquals(1, (fixture.frames[1].payload as NotificationPayload).iconId)
        assertEquals(1, (fixture.frames[2].payload as NotificationPayload).iconId)
        assertEquals(2, (fixture.frames[3].payload as IconPayload).iconId)
    }

    @Test
    fun `an icon frame blocked before send is retried with the same id`() {
        val fixture = Fixture()
        val mask = ByteArray(32) { 1 }

        fixture.pipeline.onPosted("k1", "pkg", "Аня", "t", { mask })
        // The identity gate blocked both frames: nothing is confirmed as sent.
        fixture.pipeline.onPosted("k2", "pkg", "Аня", "t2", { mask })

        val icons = fixture.frames.filter { it.type == FrameType.ICON }.map { it.payload as IconPayload }
        val notifications = fixture.frames
            .filter { it.type == FrameType.NOTIFICATION }
            .map { it.payload as NotificationPayload }
        assertEquals(listOf(1, 1), icons.map { it.iconId })
        assertEquals(listOf(1, 1), notifications.map { it.iconId })

        fixture.confirmSent()
        fixture.pipeline.onPosted("k3", "pkg", "Аня", "t3", { mask })
        assertEquals(
            2,
            fixture.frames.count { it.type == FrameType.ICON },
            "a confirmed icon is not sent again",
        )
    }

    @Test
    fun `no drawable means icon id zero and no icon frame`() {
        val fixture = Fixture()

        fixture.pipeline.onPosted("k", "pkg", "Аня", "t", { null })

        assertEquals(1, fixture.frames.size)
        assertEquals(FrameType.NOTIFICATION, fixture.frames.single().type)
        assertEquals(0, (fixture.frames.single().payload as NotificationPayload).iconId)
    }

    @Test
    fun `the primary's own package is ignored before the filter and occupies no notifId`() {
        val own = "com.velocompanion.primary"
        val fixture = Fixture(ownPackage = own)
        val mask = ByteArray(32) { 1 }

        fixture.pipeline.onPosted("own", own, "Velocompanion", "Поездка", { mask })
        fixture.pipeline.onNotification(
            "own",
            own,
            NotificationEvent.UPDATED,
            "Velocompanion",
            "Поездка",
            { mask },
        )
        fixture.pipeline.onRemoved("own", own)

        assertTrue(fixture.frames.isEmpty(), "own package gives no notification and no icon frame")
        assertEquals(0, fixture.filteredCount, "own package never reaches the filter")

        // A foreign notification still goes through and gets the first id:
        // the own package occupied neither the filter nor the id allocator.
        fixture.pipeline.onPosted("foreign", "com.example.chat", "Аня", "Привет", { null })
        val payload = fixture.frames.single().payload as NotificationPayload
        assertEquals(NotificationEvent.POSTED, payload.event)
        assertEquals(1, payload.notifId)
    }

    @Test
    fun `accepted posted call and missed call frames report notification_posted while updated and removed do not`() {
        val fixture = Fixture()

        fixture.pipeline.onPosted("k", "pkg", "Аня", "Привет", { null })
        fixture.pipeline.onPosted("k", "pkg", "Аня", "Ещё", { null })
        fixture.pipeline.onPosted(
            "call",
            "pkg",
            "Мама",
            "",
            { null },
            CallSignalFacts(category = "call", modeRingtone = true),
        )
        fixture.pipeline.onPosted(
            "call",
            "pkg",
            "Мама",
            "",
            { null },
            CallSignalFacts(category = "call", modeRingtone = true),
        )
        fixture.pipeline.onPosted(
            "missed",
            "pkg",
            "Мама",
            "",
            { null },
            CallSignalFacts(category = "missed_call"),
        )
        fixture.pipeline.onRemoved("k")

        assertEquals(
            listOf("posted" to 1, "call" to 2, "call" to 2, "missed_call" to 3),
            fixture.postedNotifications,
        )
    }

    @Test
    fun `filtered and own-package notifications never report notification_posted`() {
        val filtered = Fixture(filter = NotificationFilter.CALLS_ONLY)
        filtered.pipeline.onPosted("k", "pkg", "Аня", "Привет", { null })
        assertTrue(filtered.frames.isEmpty())
        assertTrue(filtered.postedNotifications.isEmpty())

        val own = Fixture(ownPackage = "com.velocompanion.primary")
        own.pipeline.onPosted("own", "com.velocompanion.primary", "Velocompanion", "Поездка", { null })
        assertTrue(own.frames.isEmpty())
        assertTrue(own.postedNotifications.isEmpty())
    }

    @Test
    fun `removed for an unknown key gets a fresh id and the companion gate ignores it`() {
        val fixture = Fixture()

        fixture.pipeline.onRemoved("never-seen")

        val payload = fixture.frames.single().payload as NotificationPayload
        assertEquals(NotificationEvent.REMOVED, payload.event)
        assertEquals(1, payload.verdict)
    }

    @Test
    fun `media notifications never reach the E04 filter id frames or journal`() {
        val fixture = Fixture(filter = NotificationFilter.ALL_APPS)
        val mask = ByteArray(32) { 1 }

        // E05-REQ-85..87: posted, updated and removed media events and a direct
        // explicit event all stop before the filter, an id, a frame or the
        // notification_posted journal line.
        fixture.pipeline.onPosted(
            "media",
            "com.spotify",
            "Плот",
            "Земфира",
            { mask },
            CallSignalFacts(category = NotificationRouting.CATEGORY_TRANSPORT),
            isMedia = true,
        )
        fixture.pipeline.onPosted("media", "com.spotify", "Плот", "Земфира", { mask }, isMedia = true)
        fixture.pipeline.onNotification(
            "media",
            "com.spotify",
            NotificationEvent.UPDATED,
            "Плот",
            "Земфира",
            { mask },
            isMedia = true,
        )
        fixture.pipeline.onRemoved("media", "com.spotify", isMedia = true)

        assertTrue(fixture.frames.isEmpty(), "no notification and no icon frame for media")
        assertEquals(0, fixture.filteredCount, "media is never a filter decision")
        assertTrue(fixture.postedNotifications.isEmpty(), "no notification_posted line for media")

        // A media event allocated no notifId: the next ordinary notification
        // still gets the first id.
        fixture.pipeline.onPosted("chat", "com.example.chat", "Аня", "Привет", { null })
        val payload = fixture.frames.single().payload as NotificationPayload
        assertEquals(NotificationEvent.POSTED, payload.event)
        assertEquals(1, payload.notifId)
        assertEquals(listOf("posted" to 1), fixture.postedNotifications)
    }

    @Test
    fun `a transport category is excluded even when the listener flag is missing`() {
        val fixture = Fixture(filter = NotificationFilter.CALLS_ONLY)
        val mask = ByteArray(32) { 1 }

        fixture.pipeline.onPosted(
            "media",
            "com.spotify",
            "Плот",
            "Земфира",
            { mask },
            CallSignalFacts(category = NotificationRouting.CATEGORY_TRANSPORT),
        )

        assertTrue(fixture.frames.isEmpty(), "E05-REQ-83/85: transport is media without the flag")
        assertEquals(0, fixture.filteredCount, "E05-REQ-87: not counted as filtered")
        assertTrue(fixture.postedNotifications.isEmpty())
    }

    @Test
    fun `a non-media notification from a music app keeps the E04 path`() {
        val mask = ByteArray(32) { 1 }

        val callsOnly = Fixture(filter = NotificationFilter.CALLS_ONLY)
        callsOnly.pipeline.onPosted(
            "msg",
            "com.spotify",
            "Друг",
            "Слушай это",
            { mask },
            isMedia = false,
        )
        assertTrue(callsOnly.frames.isEmpty(), "E05-REQ-89: calls-only still filters a message")
        assertEquals(1, callsOnly.filteredCount)

        val all = Fixture(filter = NotificationFilter.ALL_APPS)
        all.pipeline.onPosted("msg", "com.spotify", "Друг", "Слушай это", { null }, isMedia = false)
        val payload = all.frames.single().payload as NotificationPayload
        assertEquals(NotificationEvent.POSTED, payload.event)
        assertEquals("Друг", payload.sender)
        assertEquals("Слушай это", payload.text)
        assertEquals(listOf("posted" to 1), all.postedNotifications)
    }
}
