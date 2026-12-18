package com.velocompanion.companion.journal

import com.velocompanion.companion.platform.MonotonicClock
import com.velocompanion.companion.platform.WallClock
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Append-only journal ring writer (`docs/journal-format-v1.md`).
 *
 * Files are `journal-v1-<generation>.log`, at most three newest generations,
 * each capped at [JournalFormat.MAX_FILE_BYTES]. Export concatenates them in
 * ascending generation order. All failures are swallowed so a journal problem
 * never breaks the ride; nothing here touches the network or `:protocol`.
 */
class SessionJournal(
    private val directory: File,
    private val device: JournalDevice,
    private val monoClock: MonotonicClock,
    private val wallClock: WallClock,
    private val maxFileBytes: Long = JournalFormat.MAX_FILE_BYTES,
    private val maxFiles: Int = JournalFormat.MAX_FILES,
) {

    private val lock = Any()
    private var currentGeneration: Long
    private var currentSize: Long

    init {
        require(maxFileBytes > 0L) { "maxFileBytes must be positive: $maxFileBytes" }
        require(maxFiles >= 1) { "maxFiles must be positive: $maxFiles" }
        if (!directory.exists()) directory.mkdirs()
        val existing = journalFiles()
        currentGeneration = existing.maxOfOrNull { generationOf(it) } ?: 1L
        currentSize = fileFor(currentGeneration).let { if (it.exists()) it.length() else 0L }
        pruneLocked()
    }

    /**
     * Append one line. [monoMillis] can be supplied when the event's moment is
     * already known (the primary's `session_start` shares the moment of the
     * first telemetry's `sampledAt`).
     */
    fun record(
        session: ULong?,
        event: JournalEvent,
        metrics: List<JournalMetric> = emptyList(),
        monoMillis: Long = monoClock.nowMillis(),
    ) {
        // E05-REQ-73..75: the media-command events are ride-scoped facts. They
        // are never written with session=none; the ring itself stays unchanged.
        if (session == null && (event == JournalEvent.TAP || event == JournalEvent.APPLIED)) return
        val line = runCatching {
            JournalFormat.render(
                wallEpochMillis = wallClock.nowEpochMillis(),
                monoMillis = monoMillis,
                device = device,
                session = session,
                event = event,
                metrics = metrics,
            )
        }.getOrNull() ?: return
        val bytes = (line + "\n").toByteArray(Charsets.UTF_8)
        synchronized(lock) {
            try {
                if (currentSize > 0L && currentSize + bytes.size > maxFileBytes) rotateLocked()
                val file = fileFor(currentGeneration)
                file.parentFile?.mkdirs()
                FileOutputStream(file, true).use { it.write(bytes) }
                currentSize += bytes.size
            } catch (failure: IOException) {
                // A journal write failure is not allowed to break the ride.
            }
        }
    }

    /** The existing ring files, oldest generation first. */
    fun files(): List<File> = synchronized(lock) { journalFiles() }

    /** Total bytes currently stored by the ring. */
    fun sizeBytes(): Long = synchronized(lock) { journalFiles().sumOf { it.length() } }

    /** Concatenated ring content, oldest to newest, for the manual export. */
    fun exportText(): String = synchronized(lock) {
        journalFiles().joinToString(separator = "") { file ->
            runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        }
    }

    private fun rotateLocked() {
        currentGeneration += 1L
        currentSize = 0L
        // Keep room for the new generation file: total must stay at maxFiles.
        val older = journalFiles().filter { generationOf(it) < currentGeneration }
        val keep = maxFiles - 1
        if (older.size > keep) {
            older.sortedBy { generationOf(it) }
                .take(older.size - keep)
                .forEach { file ->
                    try {
                        file.delete()
                    } catch (_: SecurityException) {
                        // A failed cleanup must not break the ride.
                    }
                }
        }
    }

    private fun pruneLocked() {
        val files = journalFiles()
        if (files.size <= maxFiles) return
        files.sortedBy { generationOf(it) }
            .take(files.size - maxFiles)
            .forEach { file ->
                try {
                    file.delete()
                } catch (_: SecurityException) {
                    // A failed cleanup must not break the ride.
                }
            }
    }

    private fun journalFiles(): List<File> =
        directory.listFiles()
            .orEmpty()
            .filter { it.isFile && GENERATION_PATTERN.matches(it.name) }
            .sortedBy { generationOf(it) }

    private fun fileFor(generation: Long): File =
        File(directory, "${JournalFormat.FILE_PREFIX}${generation.toString().padStart(6, '0')}${JournalFormat.FILE_SUFFIX}")

    private fun generationOf(file: File): Long =
        GENERATION_PATTERN.matchEntire(file.name)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

    private companion object {
        val GENERATION_PATTERN: Regex =
            Regex("^${Regex.escape(JournalFormat.FILE_PREFIX)}(\\d+)${Regex.escape(JournalFormat.FILE_SUFFIX)}$")
    }
}
