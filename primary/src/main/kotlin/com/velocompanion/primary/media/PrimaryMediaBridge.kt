package com.velocompanion.primary.media

import com.velocompanion.protocol.Frame
import com.velocompanion.protocol.FrameFlags
import com.velocompanion.protocol.payload.AckPayload
import com.velocompanion.protocol.payload.AckStatus
import com.velocompanion.protocol.payload.MediaCommand
import com.velocompanion.protocol.payload.MediaMetadataPayload
import com.velocompanion.protocol.payload.MediaPlaybackState

/**
 * Pure primary-side media remote (E05-REQ-01..15, 27, 28, 33, 36; ADR-008).
 *
 * The notification listener hands this bridge the media notification's OS key,
 * package and optional session token. The bridge binds at most one controller
 * for the notification's package, validates the package, subscribes to
 * metadata/playback/session callbacks and emits the existing v2.1
 * `media_metadata` payload on bind, on every change and on a new live link.
 * Notification removal or session destruction releases the controller and
 * emits `state = none`.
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

    /**
     * A posted or updated notification from the listener. Non-media
     * notifications are ignored; the primary's own package is ignored before
     * any resolution. A notification without a token uses the same-package
     * resolver only.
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
            if (token == null || token == current.token) return
        }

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

    /** The media notification disappeared: close the bound session with `state = none`. */
    @Synchronized
    fun onNotificationRemoved(key: String, packageName: String = "") {
        val current = binding ?: return
        if (current.key != key) return
        if (packageName.isNotEmpty() && current.packageName != packageName) return
        if (!hasAccess()) {
            releaseCurrent(emitNone = false)
            return
        }
        releaseCurrent(emitNone = true)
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
