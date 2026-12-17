package com.velocompanion.companion.notifications

import com.velocompanion.companion.ride.ResidentRequest
import com.velocompanion.protocol.payload.NotificationEvent
import com.velocompanion.protocol.payload.NotificationPayload

/** How the companion should read one `notification` frame's event byte. */
enum class NotificationSignalKind {
    Posted,
    Updated,
    Removed,
    Call,
    MissedCall,
}

/**
 * Domain signal between [com.velocompanion.companion.ride.CompanionRideFeed]
 * and the ride session (E04-REQ-45..48, 64). It keeps `ride/` free of
 * `:protocol` types while preserving the reader's resident mapping.
 */
sealed interface NotificationSignal {

    data class Event(
        val kind: NotificationSignalKind,
        val notifId: Int,
        val iconId: Int,
        val sender: String,
        val text: String,
        /** `null` for a removal; Call/MissedCall are values here and UI is s03. */
        val resident: ResidentRequest?,
    ) : NotificationSignal

    data class Icon(
        val iconId: Int,
        val packageDigest: Int,
        val format: Int,
        val bitmap: List<Byte>,
    ) : NotificationSignal
}

/**
 * Map a decoded `notification` frame to the domain event. The protocol fields
 * stay in the notifications package; the ride feed only forwards the result,
 * which keeps `ride/` free of `:protocol` and of any filter decision.
 */
fun NotificationPayload.toSignal(reader: NotificationResidentReader): NotificationSignal.Event =
    NotificationSignal.Event(
        kind = when (event) {
            NotificationEvent.UPDATED -> NotificationSignalKind.Updated
            NotificationEvent.REMOVED -> NotificationSignalKind.Removed
            NotificationEvent.MISSED_CALL -> NotificationSignalKind.MissedCall
            NotificationEvent.CALL -> NotificationSignalKind.Call
            else -> NotificationSignalKind.Posted
        },
        notifId = notifId,
        iconId = iconId,
        sender = sender,
        text = text,
        resident = reader.read(this),
    )
