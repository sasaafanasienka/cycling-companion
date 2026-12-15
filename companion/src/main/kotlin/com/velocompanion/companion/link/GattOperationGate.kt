package com.velocompanion.companion.link

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One GATT request at a time for the companion's client (bug 1.12).
 *
 * Android allows a single outstanding request per GATT client. In 0.3.9 the
 * `writeLock` covered only the call itself and released before its callback,
 * while the frame `CCCD` write was not covered at all. When the bond already
 * existed, `onServicesDiscovered` started the descriptor write and the identity
 * loop issued `ANNOUNCE` in the same window: `writeCharacteristic` returned
 * `false`, no callback and no journal line followed, the model retried at once,
 * the retry collided too, and the pair ended in «Не отвечает».
 *
 * This gate holds one operation — the Android call **and** the wait for its
 * callback — until it finishes, is cancelled, or its bounded window expires. A
 * lost callback therefore cannot freeze the identity exchange forever, and the
 * next operation is issued only once the slot is free.
 */
class GattOperationGate {

    /** The result of one serialized GATT operation. */
    sealed interface Outcome<out T> {

        /** The operation ran and returned [value]. */
        data class Completed<T>(val value: T) : Outcome<T>

        /** The operation did not finish inside its window (or waited too long). */
        data object TimedOut : Outcome<Nothing>
    }

    private val mutex = Mutex()

    /**
     * Run [operation] while holding the single GATT slot for at most
     * [timeoutMillis] in total (waiting included). Cancelling the caller
     * releases the slot as well.
     */
    suspend fun <T> run(timeoutMillis: Long, operation: suspend () -> T): Outcome<T> {
        require(timeoutMillis > 0L) { "timeoutMillis must be positive: $timeoutMillis" }
        return withTimeoutOrNull(timeoutMillis) {
            mutex.withLock {
                Outcome.Completed(operation())
            }
        } ?: Outcome.TimedOut
    }
}
