package com.velocompanion.companion.ride

import com.velocompanion.companion.ui.theme.VeloDimens
import com.velocompanion.companion.ui.theme.VeloTimings
import com.velocompanion.companion.ui.theme.VeloType
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * JVM proof of the media card geometry and map floor (E05-REQ-42..45): the
 * full card is 328×196dp with three 64dp buttons and 12dp gaps, and the
 * existing E02 overlap budget keeps it above the puck and attribution and at
 * most at the 27% map-band limit.
 */
class MediaCardGeometryTest {

    @Test
    fun `media card and button tokens match DESIGN`() {
        assertEquals(328, VeloDimens.CARD_WIDTH_DP)
        assertEquals(196, VeloDimens.MEDIA_CARD_HEIGHT_DP)
        assertEquals(64, VeloDimens.MEDIA_BUTTON_DP)
        assertEquals(12, VeloDimens.MEDIA_BUTTON_GAP_DP)
        assertEquals(16, VeloDimens.MEDIA_BUTTON_RADIUS_DP)
        assertEquals(28f, VeloType.TRACK_TITLE_SP)
        assertEquals(32f, VeloType.TRACK_TITLE_LINE_SP)
        assertEquals(20f, VeloType.TRACK_ARTIST_SP)
        assertEquals(26f, VeloType.TRACK_ARTIST_LINE_SP)
        assertEquals(14f, VeloType.TRACK_PLAYER_SP)
        assertEquals(18f, VeloType.TRACK_PLAYER_LINE_SP)
        assertEquals(1_500L, VeloTimings.MEDIA_COMMAND_TIMEOUT_MS)
        assertEquals(3_000L, VeloTimings.MEDIA_NO_PLAYER_MS)
    }

    @Test
    fun `the 196dp card fits the existing 27 percent budget on supported heights`() {
        listOf(640, 780, 840).forEach { contentHeight ->
            val band = BandLayout.mapHeightDp(contentHeight)
            assertTrue(
                CardOverlap.maxHeightDp(contentHeight, band) >= VeloDimens.MEDIA_CARD_HEIGHT_DP,
                "contentHeight=$contentHeight must fit the 196dp media card",
            )
            val overlap = CardOverlap.overlapDp(
                contentHeightDp = contentHeight,
                cardHeightDp = VeloDimens.MEDIA_CARD_HEIGHT_DP,
                bandHeightDp = band,
            )
            assertTrue(
                overlap <= CardOverlap.limitDp(band),
                "contentHeight=$contentHeight overlap=$overlap limit=${CardOverlap.limitDp(band)}",
            )
            assertTrue(
                overlap <= CardOverlap.maxOverlapFromBandTopDp(band),
                "E05-REQ-43: puck and attribution floor stays clear",
            )
        }
    }

    @Test
    fun `the longest media card never reaches the puck or attribution floor`() {
        val contentHeight = 780
        val band = BandLayout.mapHeightDp(contentHeight)
        val mediaBottom = CardOverlap.bottomDp(contentHeight, VeloDimens.MEDIA_CARD_HEIGHT_DP)
        val bandTop = contentHeight - band
        val puckTop = bandTop + MapBand.puckTopDp(band)
        val attributionTop = bandTop + MapBand.attributionTopDp(band, navBarInsetDp = 0f)

        assertTrue(mediaBottom < puckTop, "card bottom $mediaBottom above puck top $puckTop")
        assertTrue(mediaBottom < attributionTop, "card bottom $mediaBottom above attribution $attributionTop")
        assertEquals(0, CardOverlap.overlapDp(contentHeight, VeloDimens.MEDIA_CARD_HEIGHT_DP, band))
    }
}
