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
    fun `media strip tokens and layout match DESIGN`() {
        assertEquals(328, VeloDimens.CARD_WIDTH_DP)
        assertEquals(56, VeloDimens.MEDIA_STRIP_DP)
        assertEquals(12, VeloDimens.MEDIA_STRIP_GAP_DP)
        assertEquals(16, VeloDimens.MEDIA_STRIP_CORNER_DP)
        assertEquals(48, VeloDimens.ACTION_DP, "E05-REQ-55: play/pause button 48dp")
        assertEquals(18, VeloDimens.MEDIA_STRIP_NOTE_DP)
        assertEquals(20f, VeloType.STRIP_TITLE_SP)
        assertEquals(24f, VeloType.STRIP_TITLE_LINE_SP)
        assertEquals(14f, VeloType.STRIP_ARTIST_SP)
        assertEquals(18f, VeloType.STRIP_ARTIST_LINE_SP)
    }

    @Test
    fun `the strip is its own 68dp band 12dp above the map with metrics and stage A`() {
        val contentHeight = 780
        val bands = BandLayout.bands(contentHeight, SpeedGeometry.A, stripVisible = true)
        assertEquals(68, bands.stripDp, "E05-REQ-56: 56dp strip + 12dp gap")
        assertEquals(174, bands.stageDp, "E05-REQ-56: the strip takes 68dp from the centre stage")
        assertEquals(260, bands.speedDp, "E05-REQ-60: the speed stays at stage A geometry")
        assertEquals(234, bands.mapDp, "E05-REQ-56: the map stays 30%")
        assertEquals(contentHeight, bands.totalDp)
        assertEquals(
            contentHeight - bands.mapDp - bands.gapDp - VeloDimens.METRICS_RAISE_WITH_STRIP_DP,
            BandLayout.metricsBottomFromTopDp(contentHeight, stripVisible = true),
            "E05-REQ-59: metrics stay visible raised 68dp",
        )

        val stageTop = bands.railDp + bands.gapDp + bands.speedDp
        val stripTop = stageTop + bands.stageDp
        val stripBottom = stripTop + VeloDimens.MEDIA_STRIP_DP
        val mapTop = contentHeight - bands.mapDp
        assertEquals(12, mapTop - stripBottom, "E05-REQ-57: strip sits 12dp above the map")
        assertTrue(stripBottom < mapTop, "E05-REQ-58: the strip never covers the map floor")
        assertEquals(0, CardOverlap.overlapDp(contentHeight, 0, bands.mapDp))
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
