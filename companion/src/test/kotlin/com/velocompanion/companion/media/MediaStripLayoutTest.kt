package com.velocompanion.companion.media

import com.velocompanion.companion.ui.theme.VeloDimens
import org.junit.Test
import kotlin.test.assertEquals

/**
 * JVM proof of the animated strip/metrics arithmetic (E05-REQ-102..104): one
 * progress grows the 68dp band, shrinks the centre stage by the same amount
 * and lifts the metrics row by 68dp at the end, so the map never moves.
 */
class MediaStripLayoutTest {

    @Test
    fun `the strip band equals the 68dp metrics lift`() {
        assertEquals(68, MediaStripLayout.BAND_DP)
        assertEquals(
            VeloDimens.METRICS_RAISE_WITH_STRIP_DP,
            MediaStripLayout.BAND_DP,
            "E05-REQ-104: the stage shrinks by exactly the metrics lift",
        )
    }

    @Test
    fun `progress interpolates strip stage and metrics without a jump`() {
        val stageWithoutStrip = 242

        assertEquals(0f, MediaStripLayout.stripHeightDp(0f))
        assertEquals(242f, MediaStripLayout.stageHeightDp(stageWithoutStrip, 0f))
        assertEquals(0f, MediaStripLayout.metricsLiftDp(0f))

        assertEquals(34f, MediaStripLayout.stripHeightDp(0.5f))
        assertEquals(208f, MediaStripLayout.stageHeightDp(stageWithoutStrip, 0.5f))
        assertEquals(34f, MediaStripLayout.metricsLiftDp(0.5f))
        assertEquals(
            stageWithoutStrip - MediaStripLayout.stageHeightDp(stageWithoutStrip, 0.5f),
            MediaStripLayout.metricsLiftDp(0.5f),
            "the stage shrink and the row lift are the same movement",
        )

        assertEquals(68f, MediaStripLayout.stripHeightDp(1f))
        assertEquals(174f, MediaStripLayout.stageHeightDp(stageWithoutStrip, 1f))
        assertEquals(68f, MediaStripLayout.metricsLiftDp(1f))
    }

    @Test
    fun `progress is clamped outside zero and one`() {
        assertEquals(0f, MediaStripLayout.progress(-1f))
        assertEquals(1f, MediaStripLayout.progress(2f))
        assertEquals(0f, MediaStripLayout.stripHeightDp(-0.5f))
        assertEquals(68f, MediaStripLayout.stripHeightDp(1.5f))
        assertEquals(242f, MediaStripLayout.stageHeightDp(242, -0.5f))
        assertEquals(174f, MediaStripLayout.stageHeightDp(242, 1.5f))
    }
}
