package com.velocompanion.companion.media

import com.velocompanion.companion.ui.theme.VeloDimens

/**
 * Pure height arithmetic of the animated strip band (E05-REQ-102..104).
 *
 * One progress drives the strip height, the centre-stage height and the
 * metrics lift; the strip band equals the 68dp the metrics rise, so the map
 * never moves and the row lifts exactly 68dp at the end of the transition.
 * Kept out of Compose so the JVM can prove the intermediate states.
 */
object MediaStripLayout {

    /** 56dp strip + 12dp gap. */
    const val BAND_DP: Int = VeloDimens.MEDIA_STRIP_DP + VeloDimens.MEDIA_STRIP_GAP_DP

    fun progress(value: Float): Float = value.coerceIn(0f, 1f)

    fun stripHeightDp(progress: Float): Float = BAND_DP * progress(progress)

    fun stageHeightDp(stageWithoutStripDp: Int, progress: Float): Float =
        stageWithoutStripDp - stripHeightDp(progress)

    /** The row's bottom rises by this many dp at the given progress. */
    fun metricsLiftDp(progress: Float): Float =
        VeloDimens.METRICS_RAISE_WITH_STRIP_DP * progress(progress)
}
