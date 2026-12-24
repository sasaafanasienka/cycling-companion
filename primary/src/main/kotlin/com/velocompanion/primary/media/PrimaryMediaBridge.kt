package com.velocompanion.primary.media

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameFlags
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.AckStatus
import com.velocompanion.protocol.payload.MediaCommand
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.MediaPlaybackState

/**
 * One-shot delayed work for the media-notification replacement grace
 * (E05-REQ-93..95). The bridge is pure; the graph supplies the coroutine
 * scheduler and tests supply a fake one.
 */
fun interface RemovalTimer {
    /** Runs [action] once after [delayMs]; the returned function cancels it. */
    fun schedule(delayMs: Long, action: () -> Unit): () -> Unit
}

/**
 * Pure primary-side media remote (E05-REQ-01..15, 27, 28, 33, 36; ADR-008).
 *
 * The notification listener hands this bridge the media notification's OS key,
 * package and optional session token. The bridge binds at most one controller
 * for the notification's package, validates the package, subscribes to
 * metadata/playback/session callbacks and emits the existing v2.1
 * `media_metadata` payload on bind, on every change and on a new live link.
 * A media-notification removal arms a short replacement grace (E05-REQ-93..95):
 * a re-post/replacement inside the window cancels it, otherwise it releases
 * the controller and emits `state = none`; session destruction emits it at once.
 *
 * The framework's active-session list call does not appear here: the injected
 * resolver owns it and returns at most the same-package controller
 * ([MediaSessionResolver]). No list crosses this boundary.
 *
 * Commands are applied only to the bound controller. The answer is always an
 * `ack` with `ackedSeq = commandId`: `OK` when the transport call was made,
 * `UNKNOWN_COMMAND` for a value outside the four, otherwise a non-ok status.
 */
class PrimaryMediaBridge(
    private val resolver: MediaSessionResolver,
    private val nextSeq: () -> Int,
    private val send: (Frame) -> Unit,
    private val playerName: (String) -> String = { it },
    private val hasAccess: () -> Boolean,
    private val ownPackage: String = "",
    /**
     * Schedules the short replacement grace after a media-notification
     * removal (E05-REQ-93..95). The graph supplies a real coroutine delay;
     * tests supply a fake. Kept required so no caller silently skips the grace.
     */
    private val removalTimer: RemovalTimer,
    /**
     * Additive journal seam of E05 s03: called with the `commandId` only when
     * a command was really applied in the bound controller and will be ACKed
     * OK (E05-REQ-74). Unknown, unbound, refused and access-missing commands
     * never call it.
     */
    private val onApplied: (commandId: Int) -> Unit = {},
) {

    private class Binding(
        val key: String,
        val packageName: String,
        val token: Any?,
        val controller: MediaSessionController,
        val callback: MediaSessionCallback,
    )

    private var binding: Binding? = null

    /** The removed key still waiting out the replacement grace, if any. */
    private var removalKey: String? = null

    /** Cancel handle of the armed grace task. */
    private var removalCancel: (() -> Unit)? = null

    /**
     * A posted or updated notification from the listener. Non-media
     * notifications are ignored; the primary's own package is ignored before
     * any resolution. A notification without a token uses the same-package
     * resolver only. A media post during a pending removal grace is the
     * replacement: it cancels the grace and updates the same binding.
     */
    @Synchronized
    fun onMediaNotification(
        key: String,
        packageName: String,
        token: Any?,
        isMedia: Boolean,
    ) {
        if (!isMedia) return
        if (!hasAccess()) {
            releaseCurrent(emitNone = false)
            return
        }
        if (ownPackage.isNotEmpty() && packageName == ownPackage) return

        val current = binding
        if (current != null && current.key == key && current.packageName == packageName) {
            // The notification is present again (same key, maybe an updated
            // token): the session did not end.
            cancelRemoval()
            if (token == null || token == current.token) return
        }
        // A different notification only replaces the binding once it resolves
        // and passes the package check; a failed resolution leaves any pending
        // removal grace of the old binding untouched. A successful bind cancels
        // the grace through releaseCurrent (E05-REQ-93).

        val controller =
            if (token != null) resolver.controllerForToken(token)
            else resolver.controllerForPackage(packageName)
        if (controller == null) return
        if (controller.packageName != packageName) {
            controller.release()
            return
        }
        bind(key, packageName, token, controller)
    }

    /**
     * A replay of one active media notification (BUG-01..04): access was
     * granted or re-granted, the listener connected, or the rider returned
     * from the system access settings with a live link. An ordinary post of
     * the same key/package/token is a no-op (nothing changed), but a replay is
     * an explicit request to announce the current state again. For the already
     * bound session it resends `media_metadata`; any other notification falls
     * through to the ordinary post path so a new player still binds/replaces.
     */
    @Synchronized
    fun onMediaReplay(
        key: String,
        packageName: String,
        token: Any?,
        isMedia: Boolean,
    ) {
        if (!isMedia) return
        if (!hasAccess()) {
            releaseCurrent(emitNone = false)
            return
        }
        if (ownPackage.isNotEmpty() && packageName == ownPackage) return
        val current = binding
        if (current != null && current.key == key && current.packageName == packageName &&
            (token == null || token == current.token)
        ) {
            // The same notification is still present; a missing/equal token
            // means the same session, so only the explicit resend is needed.
            cancelRemoval()
            sendCurrent()
            return
        }
        onMediaNotification(key, packageName, token, isMedia = true)
    }

    /**
     * The media notification disappeared. A player that re-posts its own
     * media notification on a track change (cancel + notify, same or new
     * token) must not be reported as `state = none`; the binding is kept
     * during [REMOVAL_GRACE_MS] and any replacement cancels the grace. The
     * final removal, or session destruction (which cancels the grace and
     * sends at once), closes the session with `state = none`.
     */
    @Synchronized
    fun onNotificationRemoved(key: String, packageName: String = "") {
        val current = binding ?: return
        if (current.key != key) return
        if (packageName.isNotEmpty() && current.packageName != packageName) return
        if (!hasAccess()) {
            releaseCurrent(emitNone = false)
            return
        }
        if (removalKey == key) return
        cancelRemoval()
        removalKey = key
        val handle = removalTimer.schedule(REMOVAL_GRACE_MS) { onRemovalGraceElapsed(key) }
        if (removalKey == key) {
            removalCancel = handle
        } else {
            // A synchronous timer already elapsed inside schedule(); nothing to keep.
            handle()
        }
    }

    @Synchronized
    private fun onRemovalGraceElapsed(key: String) {
        if (removalKey != key) return
        removalKey = null
        removalCancel = null
        val current = binding ?: return
        if (current.key != key) return
        if (!hasAccess()) {
            releaseCurrent(emitNone = false)
            return
        }
        releaseCurrent(emitNone = true)
    }

    private fun cancelRemoval() {
        removalKey = null
        val cancel = removalCancel
        removalCancel = null
        cancel?.invoke()
    }

    /** A new ready live link: resend the current metadata if a session is bound. */
    @Synchronized
    fun onLinkLive() {
        if (!hasAccess()) return
        sendCurrent()
    }

    /** Access was revoked mid-session: drop the controller without sending any media frame. */
    @Synchronized
    fun onAccessRevoked() {
        releaseCurrent(emitNone = false)
    }

    /**
     * Apply one of the four commands to the bound controller and answer its
     * `commandId`. Without a bound notification-owned controller nothing is
     * applied and the answer is a non-ok `ack`; the same non-ok answer is sent
     * when listener access is missing, because E05-REQ-09 forbids media
     * metadata, not the required command acknowledgement (E05-REQ-33).
     */
    @Synchronized
    fun onCommand(command: Int, commandId: Int) {
        if (!hasAccess()) {
            sendAck(commandId, ackStatusForUnapplied(command))
            return
        }
        if (command !in KNOWN_COMMANDS) {
            sendAck(commandId, AckStatus.UNKNOWN_COMMAND)
            return
        }
        val current = binding ?: run {
            sendAck(commandId, AckStatus.REJECTED_BY_STATE)
            return
        }
        val controls = current.controller.transportControls()
        val applied = controls != null && runCatching {
            when (command) {
                MediaCommand.PLAY -> controls.play()
                MediaCommand.PAUSE -> controls.pause()
                MediaCommand.NEXT -> controls.skipToNext()
                MediaCommand.PREVIOUS -> controls.skipToPrevious()
                else -> false
            }
        }.getOrDefault(false)
        // The journal line marks the real apply moment; a journal failure must
        // never break the acknowledgement of an applied command.
        if (applied) {
            try {
                onApplied(commandId)
            } catch (_: RuntimeException) {
                // Best-effort local journal: the applied command is still ACKed OK.
            }
        }
        sendAck(
            commandId = commandId,
            status = if (applied) AckStatus.OK else AckStatus.REJECTED_BY_STATE,
        )
    }

    private fun bind(
        key: String,
        packageName: String,
        token: Any?,
        controller: MediaSessionController,
    ) {
        releaseCurrent(emitNone = false)
        val callback = object : MediaSessionCallback {
            override fun onMetadataChanged() = onControllerChanged(controller)

            override fun onPlaybackStateChanged() = onControllerChanged(controller)

            override fun onSessionDestroyed() = onControllerDestroyed(controller)
        }
        // Register before the binding is visible: a callback fired during
        // registration is ignored and the explicit send below is the only one.
        controller.registerCallback(callback)
        binding = Binding(
            key = key,
            packageName = packageName,
            token = token,
            controller = controller,
            callback = callback,
        )
        sendCurrent()
    }

    @Synchronized
    private fun onControllerChanged(controller: MediaSessionController) {
        if (binding?.controller !== controller) return
        if (!hasAccess()) {
            releaseCurrent(emitNone = false)
            return
        }
        sendCurrent()
    }

    @Synchronized
    private fun onControllerDestroyed(controller: MediaSessionController) {
        if (binding?.controller !== controller) return
        if (!hasAccess()) {
            releaseCurrent(emitNone = false)
            return
        }
        releaseCurrent(emitNone = true)
    }

    private fun releaseCurrent(emitNone: Boolean) {
        // Releasing the binding always ends any pending removal grace.
        cancelRemoval()
        val current = binding ?: return
        binding = null
        current.controller.unregisterCallback(current.callback)
        current.controller.release()
        if (emitNone) sendNone()
    }

    private fun sendCurrent() {
        val current = binding ?: return
        if (!hasAccess()) return
        val metadata = current.controller.metadata()
        val payload = MediaMetadataPayload(
            state = when (current.controller.playback()) {
                MediaPlayback.PLAYING -> MediaPlaybackState.PLAYING
                MediaPlayback.PAUSED -> MediaPlaybackState.PAUSED
            },
            player = playerName(current.packageName),
            title = metadata.title,
            artist = metadata.artist,
        )
        val flags = if (payload.wasTruncated) {
            FrameFlags(FrameFlags.TRUNCATED)
        } else {
            FrameFlags.NONE
        }
        send(Frame(seq = nextSeq(), flags = flags, payload = payload))
    }

    private fun sendNone() {
        send(
            Frame(
                seq = nextSeq(),
                payload = MediaMetadataPayload(
                    state = MediaPlaybackState.NONE,
                    player = "",
                    title = "",
                    artist = "",
                ),
            ),
        )
    }

    private fun sendAck(commandId: Int, status: Int) {
        send(
            Frame(
                seq = nextSeq(),
                payload = AckPayload(ackedSeq = commandId, status = status),
            ),
        )
    }

    companion object {

        /**
         * E05-REQ-93..95: how long a removed media notification is held before
         * it is reported as `state = none`. A player that re-posts on track
         * change does so immediately; a final removal still hides the surface
         * after this short grace. Session destruction does not wait.
         */
        const val REMOVAL_GRACE_MS: Long = 400L

        private val KNOWN_COMMANDS: Set<Int> = setOf(
            MediaCommand.PLAY,
            MediaCommand.PAUSE,
            MediaCommand.NEXT,
            MediaCommand.PREVIOUS,
        )

        /**
         * Answer one incoming `media_command` even when no bridge exists
         * (no listener access or no media notification yet). E05-REQ-33 needs
         * a non-ok `ack` whenever the primary cannot apply the command;
         * E05-REQ-09 forbids only `media_metadata` and creating the bridge
         * without access, not this acknowledgement.
         */
        fun handleIncomingCommand(
            command: Int,
            commandId: Int,
            bridge: PrimaryMediaBridge?,
            nextSeq: () -> Int,
            send: (Frame) -> Unit,
        ) {
            if (bridge != null) {
                bridge.onCommand(command, commandId)
                return
            }
            send(
                Frame(
                    seq = nextSeq(),
                    payload = AckPayload(
                        ackedSeq = commandId,
                        status = ackStatusForUnapplied(command),
                    ),
                ),
            )
        }

        /** Unknown values keep their own status; every other unapplied case is rejected by state. */
        private fun ackStatusForUnapplied(command: Int): Int =
            if (command in KNOWN_COMMANDS) AckStatus.REJECTED_BY_STATE else AckStatus.UNKNOWN_COMMAND
    }
}
