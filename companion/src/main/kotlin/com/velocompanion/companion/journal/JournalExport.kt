package com.velocompanion.companion.journal

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.velocompanion.companion.platform.WallClock
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Manual journal export (E01-REQ-92, INV-6): the tester taps the action, the
 * app writes one consolidated file under its cache and shares that file with
 * the system share sheet. No upload target is added, no network permission is
 * used, and nothing leaves the phone until the tester picks a share target.
 */
object JournalExport {

    const val EXPORT_DIR: String = "journal-export"
    const val MIME_TYPE: String = "text/plain"

    private val stampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC)

    /** The authority declared in the manifest provider. */
    fun authority(packageName: String): String = "$packageName.journalfiles"

    /** Write the ordered ring content into `cacheDir/journal-export/` and return it, or `null`. */
    fun writeExport(
        cacheDir: File,
        journal: SessionJournal,
        device: JournalDevice,
        wallClock: WallClock,
    ): File? {
        val directory = File(cacheDir, EXPORT_DIR)
        if (!directory.exists() && !directory.mkdirs()) return null
        val stamp = stampFormatter.format(Instant.ofEpochMilli(wallClock.nowEpochMillis()))
        val file = File(directory, "velocompanion-journal-v1-${device.wire}-$stamp.txt")
        return runCatching {
            file.writeText(journal.exportText(), Charsets.UTF_8)
            file
        }.getOrNull()
    }

    /** Build the one local share intent; exposed for structural tests. */
    fun shareIntent(context: Context, file: File, chooserTitle: String): Intent {
        val uri = FileProvider.getUriForFile(context, authority(context.packageName), file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, chooserTitle).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /** Export and open the chooser; `false` when the platform refuses. */
    fun exportAndShare(
        context: Context,
        journal: SessionJournal,
        device: JournalDevice,
        wallClock: WallClock,
        chooserTitle: String,
    ): Boolean {
        val file = writeExport(context.cacheDir, journal, device, wallClock) ?: return false
        return runCatching {
            context.startActivity(shareIntent(context, file, chooserTitle))
            true
        }.getOrDefault(false)
    }
}
