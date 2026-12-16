package com.velocompanion.companion.journal

import com.velocompanion.protocol.DecodeCounters

/**
 * Turns protocol drop-counter increments into journal drop events
 * (E01-REQ-95). The counters stay protocol state; this app-side watcher only
 * compares the totals after a decode/reassembly step and reports each increase
 * once as its [DropKind].
 */
class DecodeDropWatcher(
    private val counters: DecodeCounters,
    private val onDrop: (DropKind) -> Unit,
) {

    private var previous: Map<String, Int> = counters.totals()

    /** Call after a decode or reassembly step copied the counters. */
    fun afterDecode() {
        val current = counters.totals()
        current.forEach { (name, total) ->
            val delta = total - (previous[name] ?: 0)
            if (delta > 0) {
                val kind = DropKind.fromCounter(name)
                if (kind != null) repeat(delta) { onDrop(kind) }
            }
        }
        previous = current
    }
}
