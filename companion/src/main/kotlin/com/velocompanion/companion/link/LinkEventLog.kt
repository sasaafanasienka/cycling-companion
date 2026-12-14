package com.velocompanion.companion.link

import com.velocompanion.companion.pairing.IdentityStatus

/**
 * The last few facts of the link, in the order they happened (INV-5).
 *
 * The 0.3.4 screens could say "no answer" and nothing else: the rider had no way
 * to tell a missing bond from a refused write, a lost subscription or a silent
 * peer, and a developer had to guess from `logcat`. This log is the answer to
 * "what did the link actually do", it survives on screen, and its text is copied
 * out with one tap.
 *
 * It is a ring of the last [CAPACITY] entries and holds no secrets: `deviceId`
 * is not logged, names are not logged, keys do not exist in this app at all.
 * Every entry carries monotonic milliseconds so two phones' logs can be put side
 * by side.
 *
 * Both apps log the same vocabulary, so this file is copied verbatim into
 * `:companion` (checked by `checkAppCopyParity`).
 */
class LinkEventLog(private val capacity: Int = CAPACITY) {

    init {
        require(capacity > 0) { "capacity must be positive: $capacity" }
    }

    private val entries: ArrayDeque<LinkEventLine> = ArrayDeque(capacity)

    /** Add one fact; the oldest entry goes when the ring is full. */
    @Synchronized
    fun record(event: LinkEvent, atMillis: Long) {
        if (entries.size == capacity) entries.removeFirst()
        entries.addLast(LinkEventLine(atMillis = atMillis, text = event.text()))
    }

    /** The entries, oldest first — what the diagnostics block lists. */
    @Synchronized
    fun lines(): List<LinkEventLine> = entries.toList()

    /** The entries as one text, ready for the clipboard; empty when nothing happened. */
    @Synchronized
    fun text(): String = entries.joinToString(separator = "\n") { it.display() }

    /** Forget everything: a new session starts with an empty journal. */
    @Synchronized
    fun clear() {
        entries.clear()
    }

    companion object {
        /** How many events the screen keeps: eight lines fit the diagnostics block. */
        const val CAPACITY: Int = 8
    }
}

/** One journal line: monotonic milliseconds and what happened. */
data class LinkEventLine(val atMillis: Long, val text: String) {

    /** `12345 мс  gatt connected` — the form the rider copies and sends. */
    fun display(): String = "$atMillis мс  $text"
}

/** What can happen to the link; the text is the same in both apps and in the copy. */
enum class LinkEventKind {
    BOND,
    GATT_CONNECTED,
    SERVICES_DISCOVERED,
    ANNOUNCE_WRITE,
    IDENTITY_READ,
    SUBSCRIBE,
    IDENTITY,
    DISCONNECTED,
}

/**
 * One fact of the link.
 *
 * [ok] is the outcome where there is one, [code] is the platform or identity
 * status that came with it. A refused write and an unanswered read are both
 * `ok = false` with the code the stack gave, because "which code" is the whole
 * point of the journal.
 */
data class LinkEvent(
    val kind: LinkEventKind,
    val ok: Boolean = true,
    val code: Int? = null,
) {

    /** The line the rider reads and copies. */
    fun text(): String = when (kind) {
        LinkEventKind.BOND -> "bond"
        LinkEventKind.GATT_CONNECTED -> "gatt connected"
        LinkEventKind.SERVICES_DISCOVERED -> if (ok) "services discovered" else "services failed${codeSuffix()}"
        LinkEventKind.ANNOUNCE_WRITE -> "write announce ${state()}${codeSuffix()}"
        LinkEventKind.IDENTITY_READ -> "read identity ${state()}${codeSuffix()}"
        LinkEventKind.SUBSCRIBE -> "subscribe ${state()}${codeSuffix()}"
        LinkEventKind.IDENTITY -> identityText()
        LinkEventKind.DISCONNECTED -> "disconnected${codeSuffix()}"
    }

    private fun identityText(): String = when {
        ok -> "identity ok"
        code == IdentityStatus.VERSION_MISMATCH -> "identity version${codeSuffix()}"
        else -> "identity mismatch${codeSuffix()}"
    }

    private fun state(): String = if (ok) "ok" else "fail"

    private fun codeSuffix(): String = code?.let { " ($it)" }.orEmpty()
}
