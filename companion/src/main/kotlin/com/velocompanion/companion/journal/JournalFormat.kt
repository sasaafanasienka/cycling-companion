package com.velocompanion.companion.journal

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** The device that wrote a journal line. */
enum class JournalDevice(val wire: String) {
    PRIMARY("primary"),
    COMPANION("companion"),
}

/** Event names of `docs/journal-format-v1.md`. */
enum class JournalEvent(val wire: String) {
    SESSION_START("session_start"),
    FIRST_FRAME("first_frame"),
    FRAME_GAP("frame_gap"),
    STALE("stale"),
    RECONNECT("reconnect"),
    TAP("tap"),
    APPLIED("applied"),
    NETWORK("network"),
    RIDE_END("ride_end"),
    TIME_SYNC("time_sync"),
    LINK_STATE("link_state"),
    BOND_CREATED("bond_created"),
    IDENTITY_MISMATCH("identity_mismatch"),
    UNKNOWN_TYPE("unknown_type"),
    BAD_VERSION("bad_version"),
    OVERSIZE("oversize"),
    FRAGMENT_TIMEOUT("fragment_timeout"),
    BAD_FRAGMENT("bad_fragment"),
    MALFORMED("malformed"),
    UNKNOWN_EVENT("unknown_event"),
    FILTERED("filtered"),
    DRAW("draw"),
    POSITION_DRAW("position_draw"),
    FIRST_DRAW("first_draw"),
    STAGE("stage"),
    SETTINGS("settings"),
    OVERLAP("overlap"),
    NOTIFICATION_POSTED("notification_posted"),
    NOTIFICATION_SHOWN("notification_shown"),
    NOTIFICATION_HIDDEN("notification_hidden"),
}

/**
 * Fixed metadata tokens of the notification journal events (E04-REQ-121..127).
 * Only these tokens may enter a line; any other value is rejected by the
 * writers, so free text from a notification can never be journaled.
 */
object NotificationJournalTokens {
    const val POSTED: String = "posted"
    const val CALL: String = "call"
    const val MISSED_CALL: String = "missed_call"
    const val TIMER: String = "timer"
    const val SWIPE: String = "swipe"
    const val REMOVED: String = "removed"
    const val PREEMPTED: String = "preempted"

    val KINDS: Set<String> = setOf(POSTED, CALL, MISSED_CALL)
    val HIDDEN_REASONS: Set<String> = setOf(TIMER, SWIPE, REMOVED, PREEMPTED)
}

/**
 * Fixed metadata of the media-command journal events (E05-REQ-73, 74, 82).
 * `tap` and `applied` carry only the decimal protocol `cmdId` byte; no title,
 * artist, player name, package or free text can enter the line.
 */
object MediaJournalTokens {
    const val CMD_ID_MIN: Int = 0
    const val CMD_ID_MAX: Int = 0xFF

    fun validCmdId(cmdId: Int): Boolean = cmdId in CMD_ID_MIN..CMD_ID_MAX
}

/**
 * Fixed metadata tokens of the additive `network` event (E06-REQ-26..28).
 *
 * The line carries the state and the preferred transport only: no SSID, no
 * address, no operator, no byte counts, no free text (INV-6, INV-7). The pair
 * is validated, so `bluetooth`/`wifi` can only appear with `up` and every other
 * state carries `none`.
 */
object NetworkJournalTokens {
    const val UNKNOWN: String = "unknown"
    const val OFF: String = "off"
    const val UP: String = "up"
    const val NO_UPSTREAM: String = "no_upstream"
    const val DROPPED: String = "dropped"
    const val BLUETOOTH: String = "bluetooth"
    const val WIFI: String = "wifi"
    const val NONE: String = "none"

    val STATES: Set<String> = setOf(UNKNOWN, OFF, UP, NO_UPSTREAM, DROPPED)
    val TRANSPORTS: Set<String> = setOf(BLUETOOTH, WIFI, NONE)

    /** Whether this state/transport pair is one the probe can publish. */
    fun validPair(state: String, transport: String): Boolean = when (state) {
        UP -> transport == BLUETOOTH || transport == WIFI
        UNKNOWN, OFF, NO_UPSTREAM, DROPPED -> transport == NONE
        else -> false
    }
}

/** Capture drop counters that have a journal line of their own. */
enum class DropKind(val event: JournalEvent) {
    UNKNOWN_TYPE(JournalEvent.UNKNOWN_TYPE),
    BAD_VERSION(JournalEvent.BAD_VERSION),
    OVERSIZE(JournalEvent.OVERSIZE),
    FRAGMENT_TIMEOUT(JournalEvent.FRAGMENT_TIMEOUT),
    BAD_FRAGMENT(JournalEvent.BAD_FRAGMENT),
    MALFORMED(JournalEvent.MALFORMED);

    companion object {
        /** `DecodeCounters.totals()` key to its journal event, or `null` if none. */
        fun fromCounter(name: String): DropKind? = entries.firstOrNull { it.event.wire == name }
    }
}

/** One `key=value` metric; keys and values are restricted to metadata. */
data class JournalMetric(val key: String, val value: String)

/** One parsed journal line. `session` is `null` for `session=none`. */
data class ParsedJournalLine(
    val wall: String,
    val mono: Long,
    val device: String,
    val session: String?,
    val event: String,
    val metrics: List<JournalMetric>,
    val raw: String,
) {
    fun metric(key: String): String? = metrics.firstOrNull { it.key == key }?.value
}

/**
 * Format v1 of the session journal (`docs/journal-format-v1.md`).
 *
 * One format for both apps; `:protocol` holds none of it (E01-INV-5). The
 * renderer is deterministic: the same field inputs produce the same bytes in
 * both modules, which the golden-line tests assert against one literal.
 */
object JournalFormat {

    const val VERSION: String = "v1"
    const val SESSION_NONE: String = "none"
    const val FILE_PREFIX: String = "journal-v1-"
    const val FILE_SUFFIX: String = ".log"
    const val MAX_FILE_BYTES: Long = 2L * 1024L * 1024L
    const val MAX_FILES: Int = 3

    /** `wall` is human-readable UTC; measurements use `mono`. */
    private val wallFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    private val metricKeyPattern = Regex("^[a-z][A-Za-z0-9]*$")
    private val metricValuePattern = Regex("^[A-Za-z0-9_.:-]+$")

    /** The canonical 16 lowercase hex digits of a 64-bit session id. */
    fun hex16(id: ULong): String = id.toString(16).lowercase().padStart(16, '0')

    /** The `session` field: 16 hex digits, or `none` outside an open ride. */
    fun sessionValue(id: ULong?): String = id?.let { hex16(it) } ?: SESSION_NONE

    /** Render one line without the trailing newline. */
    fun render(
        wallEpochMillis: Long,
        monoMillis: Long,
        device: JournalDevice,
        session: ULong?,
        event: JournalEvent,
        metrics: List<JournalMetric> = emptyList(),
    ): String {
        require(monoMillis >= 0L) { "mono must not be negative: $monoMillis" }
        val builder = StringBuilder(128)
        builder.append("wall=").append(formatWall(wallEpochMillis))
        builder.append("|mono=").append(monoMillis)
        builder.append("|device=").append(device.wire)
        builder.append("|session=").append(sessionValue(session))
        builder.append("|event=").append(event.wire)
        metrics.forEach { metric ->
            require(metricKeyPattern.matches(metric.key)) { "invalid journal metric key: ${metric.key}" }
            require(metricValuePattern.matches(metric.value)) {
                "invalid journal metric value for ${metric.key}"
            }
            require(metric.key != "wall" && metric.key != "mono" && metric.key != "device" &&
                metric.key != "session" && metric.key != "event") {
                "reserved journal field as metric: ${metric.key}"
            }
            builder.append('|').append(metric.key).append('=').append(metric.value)
        }
        return builder.toString()
    }

    /** UTC ISO-8601 with milliseconds, e.g. `2026-12-10T09:14:02.418Z`. */
    fun formatWall(epochMillis: Long): String = wallFormatter.format(Instant.ofEpochMilli(epochMillis))

    /** Parse one line; malformed or unknown lines return `null` and are ignored by the merge. */
    fun parse(raw: String): ParsedJournalLine? {
        val tokens = raw.split('|')
        if (tokens.size < 5) return null
        val fields = tokens.map { token ->
            val equals = token.indexOf('=')
            if (equals <= 0) return null
            token.substring(0, equals) to token.substring(equals + 1)
        }
        if (fields[0].first != "wall" ||
            fields[1].first != "mono" ||
            fields[2].first != "device" ||
            fields[3].first != "session" ||
            fields[4].first != "event"
        ) {
            return null
        }
        val wall = fields[0].second
        val mono = fields[1].second.toLongOrNull() ?: return null
        val device = fields[2].second
        if (device != JournalDevice.PRIMARY.wire && device != JournalDevice.COMPANION.wire) return null
        val sessionText = fields[3].second
        val session = if (sessionText == SESSION_NONE) {
            null
        } else {
            if (!Regex("^[0-9a-f]{16}$").matches(sessionText)) return null
            sessionText
        }
        val event = fields[4].second
        if (event.isEmpty()) return null
        val metrics = fields.drop(5).map { (key, value) ->
            if (key.isEmpty() || key in setOf("wall", "mono", "device", "session", "event")) return null
            JournalMetric(key, value)
        }
        if (metrics.map { it.key }.toSet().size != metrics.size) return null
        return ParsedJournalLine(
            wall = wall,
            mono = mono,
            device = device,
            session = session,
            event = event,
            metrics = metrics,
            raw = raw,
        )
    }
}
