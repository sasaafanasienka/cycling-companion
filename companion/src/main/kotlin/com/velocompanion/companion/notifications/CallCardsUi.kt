package com.velocompanion.companion.notifications

/**
 * The call card content (E04-REQ-101, 120).
 *
 * Only the sender from the `call` frame is kept: the card is a fact that the
 * phone is ringing on the primary, not a telephony control. There is no
 * answer/reject/callback action, no duration and no telecom field, and the
 * `call` event is used only for the 900 stage priority.
 */
data class CallCardUi(
    val notifId: Int,
    val sender: String,
)

/**
 * The missed-call card content (E04-REQ-102, 115). The companion stores only
 * the latest missed call; there is no count and no action.
 */
data class MissedCallCardUi(
    val notifId: Int,
    val sender: String,
)
