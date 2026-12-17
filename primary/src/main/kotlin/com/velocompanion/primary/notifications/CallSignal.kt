package com.velocompanion.primary.notifications

/**
 * The public call facts the Android listener extracts for one notification
 * (E04-REQ-94..100, ADR-009).
 *
 * Only three public reads exist here: the notification category, whether
 * `AudioManager.mode` is `MODE_RINGTONE`, and whether `fullScreenIntent` is
 * present. There is no call-log, phone-state, telephony-manager or dialer-role
 * access.
 */
data class CallSignalFacts(
    val category: String? = null,
    val modeRingtone: Boolean = false,
    val hasFullScreenIntent: Boolean = false,
) {

    val isCallCategory: Boolean get() = category == CallSignalClassifier.CATEGORY_CALL

    val isMissedCallCategory: Boolean get() = category == CallSignalClassifier.CATEGORY_MISSED_CALL

    /** ADR-009: one of the two confirmations is enough. */
    val confirmedRinging: Boolean get() = modeRingtone || hasFullScreenIntent
}

/** What one listener callback means for the notification stream. */
sealed interface CallSignalDecision {

    /** Confirmed incoming ringing call: the frame event is `call`. */
    data object Ringing : CallSignalDecision

    /** `CATEGORY_MISSED_CALL`: the frame event is `missed_call`. */
    data object Missed : CallSignalDecision

    /** A ringing call that no longer has its confirmation: send `removed`. */
    data object Ended : CallSignalDecision

    /** Everything else keeps the ordinary posted/updated rules. */
    data object Ordinary : CallSignalDecision
}

/**
 * Pure ADR-009 classification (E04-REQ-94..99).
 *
 * `event=call` only when the category is `CATEGORY_CALL` and a confirmation is
 * present. A new category-call without confirmation is an ordinary `posted`,
 * never a guessed `call`. While the same OS key is in the ringing state its
 * updates stay `call`; a ringing call that is removed is `removed` (handled by
 * the pipeline removal path), and one that loses its confirmation is `Ended`
 * (also `removed`). `CATEGORY_MISSED_CALL` always maps to `missed_call`.
 */
object CallSignalClassifier {

    /** `Notification.CATEGORY_CALL` value on the public Android API. */
    const val CATEGORY_CALL: String = "call"

    /** `Notification.CATEGORY_MISSED_CALL` value (API 31 constant, string here). */
    const val CATEGORY_MISSED_CALL: String = "missed_call"

    fun classify(facts: CallSignalFacts, wasRinging: Boolean): CallSignalDecision {
        if (facts.isMissedCallCategory) return CallSignalDecision.Missed
        if (facts.isCallCategory && facts.confirmedRinging) return CallSignalDecision.Ringing
        return if (wasRinging) CallSignalDecision.Ended else CallSignalDecision.Ordinary
    }
}
