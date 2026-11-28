package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.detail.resolveDetailProgressInfo
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests WRD-16 status-aware displayProgress fallbacks and unit-based Detail progress subtitles. */
class Wrd16FallbackProgressAndSubtitlesTest {

    @Test
    fun `movie and music empty displayProgress honor current entry status`() {
        val movieBase = MediaEntry(title = "Dune", mediaType = MediaType.MOVIE, status = MediaStatus.ON_HOLD)
        assertEquals("On Hold", movieBase.displayProgress)
        assertEquals("Dropped", movieBase.copy(status = MediaStatus.DROPPED).displayProgress)
        assertEquals("Plan to Watch", movieBase.copy(status = MediaStatus.PLAN_TO_WATCH).displayProgress)
        assertEquals("Completed", movieBase.copy(status = MediaStatus.COMPLETED).displayProgress)

        val musicBase = MediaEntry(title = "Numb", mediaType = MediaType.MUSIC, status = MediaStatus.ON_HOLD)
        assertEquals("On Hold", musicBase.displayProgress)
        assertEquals("Dropped", musicBase.copy(status = MediaStatus.DROPPED).displayProgress)
        assertEquals("Listening", musicBase.copy(status = MediaStatus.WATCHING).displayProgress)
        assertEquals("Plan to Listen", musicBase.copy(status = MediaStatus.PLAN_TO_WATCH).displayProgress)
    }

    @Test
    fun `detail progress subtitles describe units cleanly without leaking status words`() {
        val singleSeasonShow = MediaEntry(
            title = "Andor",
            mediaType = MediaType.SHOW,
            status = MediaStatus.WATCHING,
            currentSeasons = 1,
            totalSeasons = 1,
            currentEpisodes = 4,
            totalEpisodes = 12
        )
        assertEquals("Episodes watched", resolveDetailProgressInfo(singleSeasonShow).description)

        val droppedMovie = MediaEntry(title = "Tenet", mediaType = MediaType.MOVIE, status = MediaStatus.DROPPED)
        assertEquals("Film watched", resolveDetailProgressInfo(droppedMovie).description)

        val onHoldMusic = MediaEntry(
            title = "Echoes",
            mediaType = MediaType.MUSIC,
            status = MediaStatus.ON_HOLD,
            durationMinutes = 184
        )
        assertEquals("Tracks listened (3:04)", resolveDetailProgressInfo(onHoldMusic).description)
    }
}
