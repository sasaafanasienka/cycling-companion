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
 *
 * E05-REQ-83..89: media notifications (`isMedia`, or a transport category)
 * are refused here at the very top, before the own-package check, the filter,
 * an id allocation, an icon cache entry or `notification_posted`. The E05
 * media bridge is their only consumer.
 */
class PrimaryNotificationPipeline(
    private val filter: (event: Int, notifId: Int, sender: String) -> NotificationFilterResult,
    private val nextSeq: () -> Int,
    private val send: (List<Frame>) -> Unit,
    private val packageDigest: (String) -> Int = NotificationIconMask::digest,
    private val ownPackage: String = "",
    /**
     * E04-REQ-121: called once for every accepted `posted`, `call` or
     * `missed_call` frame handed to [send], with only the fixed kind token and
     * the local `notifId`. `updated`, `removed`, filtered and own-package
     * events never call it; no sender, text or package is passed.
     */
    private val onNotificationPosted: (kind: String, notifId: Int) -> Unit = { _, _ -> },
) {

    private data class IconEntry(
        val iconId: Int,
        val digest: Int,
        val sent: Boolean,
    )

    /** OS notification key -> stable local id for the posted/updated/removed trio. */
    private val keys: MutableMap<String, Int> = mutableMapOf()

    /** OS keys currently in the confirmed ringing state (E04-REQ-97, 98). */
    private val ringingKeys: MutableSet<String> = mutableSetOf()

    /** Package name -> its one icon assignment; a present entry means the icon frame was sent. */
    private val icons: MutableMap<String, IconEntry> = mutableMapOf()

    private var nextNotifId: Int = 1
    private var nextIconId: Int = 1

    /**
     * A notification listener callback for a new or changed notification. The
     * public call facts are classified by [CallSignalClassifier] before the
     * usual key/id rules: a confirmed call sends `call` (its updates stay
     * `call` while the key rings), a missed category sends `missed_call`, a
     * ringing call that ends sends `removed`, and everything else keeps the
     * same OS key becoming `updated` after its first `posted` (E04-REQ-46, 48,
     * 94..99).
     */
    @Synchronized
    fun onPosted(
        key: String,
        packageName: String,
        sender: String,
        text: String,
        icon: () -> ByteArray?,
        call: CallSignalFacts = CallSignalFacts(),
        isMedia: Boolean = false,
    ) {
        // E05-REQ-84..87: a media notification never reaches the E04 filter,
        // id allocator, frames or `notification_posted`. The listener passes
        // the E05 flag; the transport category is a second guard for callers
        // that do not know the extra.
        if (isMedia || call.category == NotificationRouting.CATEGORY_TRANSPORT) return
        if (isOwnPackage(packageName)) return
        val wasRinging = key in ringingKeys
        when (CallSignalClassifier.classify(call, wasRinging)) {
            CallSignalDecision.Ringing -> {
                ringingKeys.add(key)
                handle(key, packageName, NotificationEvent.CALL, sender, text, icon)
            }

            CallSignalDecision.Missed -> {
                ringingKeys.remove(key)
                handle(key, packageName, NotificationEvent.MISSED_CALL, sender, text, icon)
            }

            CallSignalDecision.Ended -> {
                ringingKeys.remove(key)
                onRemoved(key, packageName)
            }

            CallSignalDecision.Ordinary -> {
                val event =
                    if (keys.containsKey(key)) NotificationEvent.UPDATED else NotificationEvent.POSTED
                handle(key, packageName, event, sender, text, icon)
            }
        }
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
        isMedia: Boolean = false,
    ) {
        if (isMedia) return
        if (event == NotificationEvent.REMOVED) {
            onRemoved(key, packageName)
            return
        }
        when (event) {
            NotificationEvent.CALL -> ringingKeys.add(key)
            NotificationEvent.MISSED_CALL -> ringingKeys.remove(key)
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
    fun onRemoved(key: String, packageName: String = "", isMedia: Boolean = false) {
        // E05-REQ-88: a media removal belongs only to the media bridge.
        if (isMedia) return
        if (isOwnPackage(packageName)) return
        ringingKeys.remove(key)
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
        when (event) {
            NotificationEvent.POSTED -> onNotificationPosted("posted", notifId)
            NotificationEvent.CALL -> onNotificationPosted("call", notifId)
            NotificationEvent.MISSED_CALL -> onNotificationPosted("missed_call", notifId)
        }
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
