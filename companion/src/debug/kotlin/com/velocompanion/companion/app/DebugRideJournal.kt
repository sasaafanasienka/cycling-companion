package com.velocompanion.companion.app

import android.content.Context
import com.velocompanion.companion.journal.CompanionJournal
import com.velocompanion.companion.journal.JournalDevice
import com.velocompanion.companion.journal.SessionJournal
import com.velocompanion.companion.platform.SystemMonotonicClock
import com.velocompanion.companion.platform.SystemWallClock
import com.velocompanion.companion.ride.CompanionRideRuntime
import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.Version
import com.velocompanion.protocol.payload.RideSessionPayload
import java.io.File
import kotlin.random.Random

/**
 * Debug-only journal for emulator scenarios (E02-REQ-146..151). Release has no
 * debug source set, so no fabricated session can put lines in a product journal.
 *
 * The emulator has no second phone, so a debug scenario plays the simulated
 * primary: it announces a fresh `ride_session`, carries a zero-offset
 * `time_sync`, and feeds real `:protocol` telemetry through `CompanionRideFeed`.
 * The app then writes the same `first_draw`/`draw`/`stage`/`overlap` lines the
 * live path writes, into the ordinary app-private journal file.
 */
internal object DebugRideJournal {

    @Volatile
    private var journal: CompanionJournal? = null

    fun attach(context: Context) {
        val existing = journal
        if (existing != null) {
            CompanionRideRuntime.feed.attachJournal(existing)
            return
        }
        val clock = SystemMonotonicClock
        val sessionJournal = SessionJournal(
            directory = File(context.filesDir, "journal"),
            device = JournalDevice.COMPANION,
            monoClock = clock,
            wallClock = SystemWallClock,
        )
        val writer = CompanionJournal(sessionJournal, clock)
        journal = writer
        CompanionRideRuntime.feed.attachJournal(writer)
    }

    /** One fresh debug session: zero offset, then the announced 64-bit id. */
    fun startRide() {
        val writer = journal ?: return
        CompanionRideRuntime.feed.attachJournal(writer)
        writer.onTimeSync(offsetMillis = 0L, rttMillis = 0L)
        val id = Random.nextLong().toULong()
        CompanionRideRuntime.feed.onFrame(
            Frame(
                version = Version.V2_1,
                seq = 0,
                payload = RideSessionPayload(sessionId = id),
            ),
        )
    }
}
