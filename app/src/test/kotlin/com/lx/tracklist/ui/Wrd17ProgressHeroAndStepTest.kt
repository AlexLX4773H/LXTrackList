package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.ui.detail.resolveDetailProgressInfo
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests WRD-17 Detail progress hero formatting (no "100% %") and real increment step labels. */
class Wrd17ProgressHeroAndStepTest {

    @Test
    fun `game percentage hero omits duplicate percent sign on totalStr`() {
        val game = MediaEntry(
            title = "Hades",
            mediaType = MediaType.GAME,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.PERCENTAGE,
            gameProgressPercent = 45
        )
        val info = resolveDetailProgressInfo(game)
        assertEquals("100", info.totalStr)
        assertEquals("%", info.unit)
    }

    @Test
    fun `progressStepLabel and contentDescription reflect actual increment sizes`() {
        val anime = MediaEntry(title = "Frieren", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING)
        assertEquals("+1", anime.progressStepLabel())
        assertEquals("+1 Progress", anime.progressStepContentDescription())

        val pageBook = MediaEntry(
            title = "Dune",
            mediaType = MediaType.BOOK,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.PAGES
        )
        assertEquals("+10 Pg", pageBook.progressStepLabel())
        assertEquals("+10 Pg Progress", pageBook.progressStepContentDescription())

        val percentGame = MediaEntry(
            title = "Hollow Knight",
            mediaType = MediaType.GAME,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.PERCENTAGE
        )
        assertEquals("+5%", percentGame.progressStepLabel())
        assertEquals("+5% Progress", percentGame.progressStepContentDescription())

        val customGame = MediaEntry(
            title = "Destiny 2",
            mediaType = MediaType.GAME,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.CUSTOM,
            customUnitLabel = "Raids"
        )
        assertEquals("+1", customGame.progressStepLabel())
    }
}
