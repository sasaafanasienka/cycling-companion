package com.velocompanion.primary.notifications

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameFlags
import com.velocompanion.protocol.payload.IconPayload
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload

/**
 * Pure primary-side notification producer (E04-REQ-45..63, ADR-009).
 *
 * The Android listener extracts only the package key, package name, title, text
 * and a lazy icon mask; this class owns the stable local `notifId`, the
 * filter-before-send call and the existing `notification`/`icon` frames. The
 * filter is invoked before a frame is built, so a rejected notification cannot
 * leak an icon or a notification frame. The frame sink is the graph's existing
 * outbound transport, whose `GatedSender` is the identity gate.
 *
 * `call` and `missed_call` are accepted as values by [onNotification] for the
 * call story; this story never classifies them and never shows their UI.
 *
 * The primary's own package is ignored before the filter, id allocation and
 * frames: the ongoing `RideSessionService` notification is the primary's own
 * FSM, not an app notification the handlebar should mirror.
 */
class PrimaryNotificationPipeline(
    private val filter: (event: Int, notifId: Int, sender: String) -> NotificationFilterResult,
    private val nextSeq: () -> Int,
    private val send: (List<Frame>) -> Unit,
    private val packageDigest: (String) -> Int = NotificationIconMask::digest,
    private val ownPackage: String = "",
) {

    private data class IconEntry(
        val iconId: Int,
        val digest: Int,
        val sent: Boolean,
    )

    /** OS notification key -> stable local id for the posted/updated/removed trio. */
    private val keys: MutableMap<String, Int> = mutableMapOf()

    /** Package name -> its one icon assignment; a present entry means the icon frame was sent. */
    private val icons: MutableMap<String, IconEntry> = mutableMapOf()

    private var nextNotifId: Int = 1
    private var nextIconId: Int = 1

    /**
     * A notification listener callback for a new or changed notification. The
     * same OS key becomes `updated` after its first `posted` (E04-REQ-46, 48).
     */
    @Synchronized
    fun onPosted(
        key: String,
        packageName: String,
        sender: String,
        text: String,
        icon: () -> ByteArray?,
    ) {
        val event = if (keys.containsKey(key)) NotificationEvent.UPDATED else NotificationEvent.POSTED
        handle(key, packageName, event, sender, text, icon)
    }

    /**
     * Explicit event entry for the call story's already-classified values. It
     * still goes through the same filter and frame rules; this story calls it
     * only from tests and from [onPosted]'s path.
     */
    @Synchronized
    fun onNotification(
        key: String,
        packageName: String,
        event: Int,
        sender: String,
        text: String,
        icon: () -> ByteArray?,
    ) {
        if (event == NotificationEvent.REMOVED) {
            onRemoved(key, packageName)
            return
        }
        handle(key, packageName, event, sender, text, icon)
    }

    /**
     * A removal. A filtered notification's stored decision makes the filter
     * return `Ignored`, so no frame is sent. A removal with no key in this
     * process (for example after a cold start) gets a fresh id and is sent; the
     * companion's unknown-id gate ignores it (E04-REQ-37).
     */
    @Synchronized
    fun onRemoved(key: String, packageName: String = "") {
        if (isOwnPackage(packageName)) return
        val notifId = keys.remove(key) ?: allocateNotifId()
        val result = filter(NotificationEvent.REMOVED, notifId, "")
        if (result is NotificationFilterResult.Send) {
            send(
                listOf(
                    notificationFrame(
                        event = NotificationEvent.REMOVED,
                        verdict = result.verdict,
                        notifId = notifId,
                        iconId = 0,
                        sender = "",
                        text = "",
                    ),
                ),
            )
        }
    }

    private fun handle(
        key: String,
        packageName: String,
        event: Int,
        sender: String,
        text: String,
        icon: () -> ByteArray?,
    ) {
        if (isOwnPackage(packageName)) return
        val notifId = keys.getOrPut(key) { allocateNotifId() }
        val result = filter(event, notifId, sender)
        if (result !is NotificationFilterResult.Send) return

        val frames = mutableListOf<Frame>()
        val iconId = iconFor(packageName, icon, frames)
        frames += notificationFrame(
            event = event,
            verdict = result.verdict,
            notifId = notifId,
            iconId = iconId,
            sender = sender,
            text = text,
        )
        send(frames)
    }

    /**
     * A frame actually left the app through the transport. Only this confirms
     * the package's icon as sent: a frame blocked by the identity gate must not
     * make the next notification reference an icon the companion never got.
     */
    @Synchronized
    fun onFrameSent(frame: Frame) {
        val icon = frame.payload as? IconPayload ?: return
        val packageName = icons.entries
            .firstOrNull { it.value.iconId == icon.iconId && it.value.digest == icon.packageDigest }
            ?.key ?: return
        val entry = icons[packageName] ?: return
        icons[packageName] = entry.copy(sent = true)
    }

    /**
     * Send the package icon once. A missing drawable is not cached: a later
     * notification of the same package may still supply it. An icon frame that
     * was not confirmed by [onFrameSent] is retried with the same id. With no
     * free icon id the notification carries 0 and the companion uses the glyph
     * fallback.
     */
    private fun iconFor(
        packageName: String,
        load: () -> ByteArray?,
        frames: MutableList<Frame>,
    ): Int {
        val existing = icons[packageName]
        if (existing != null && existing.sent) return existing.iconId
        val bitmap = load()?.takeIf { it.size == IconPayload.BITMAP_BYTES } ?: return 0
        if (existing != null) {
            frames += iconFrame(existing.iconId, existing.digest, bitmap)
            return existing.iconId
        }
        if (nextIconId > 0xFF) return 0
        val iconId = nextIconId++
        val digest = packageDigest(packageName)
        icons[packageName] = IconEntry(iconId = iconId, digest = digest, sent = false)
        frames += iconFrame(iconId, digest, bitmap)
        return iconId
    }

    private fun iconFrame(iconId: Int, digest: Int, bitmap: ByteArray): Frame =
        Frame(
            seq = nextSeq(),
            payload = IconPayload(
                iconId = iconId,
                packageDigest = digest,
                format = IconPayload.FORMAT_MONOCHROME_16X16,
                bitmap = bitmap,
            ),
        )

    private fun notificationFrame(
        event: Int,
        verdict: Int,
        notifId: Int,
        iconId: Int,
        sender: String,
        text: String,
    ): Frame {
        val payload = NotificationPayload(
            event = event,
            verdict = verdict,
            notifId = notifId,
            iconId = iconId,
            sender = sender,
            text = text,
        )
        val flags = if (payload.wasTruncated) {
            FrameFlags(FrameFlags.TRUNCATED)
        } else {
            FrameFlags.NONE
        }
        return Frame(seq = nextSeq(), flags = flags, payload = payload)
    }

    private fun isOwnPackage(packageName: String): Boolean =
        ownPackage.isNotEmpty() && packageName == ownPackage

    /** Stable local id; it never wraps onto an id still held by an active key. */
    private fun allocateNotifId(): Int {
        val used = keys.values.toSet()
        var candidate = nextNotifId
        repeat(0xFFFF) {
            if (candidate !in used) {
                nextNotifId = if (candidate == 0xFFFF) 1 else candidate + 1
                return candidate
            }
            candidate = if (candidate == 0xFFFF) 1 else candidate + 1
        }
        return candidate
    }
}
