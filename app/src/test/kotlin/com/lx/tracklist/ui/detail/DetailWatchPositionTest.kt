package com.lx.tracklist.ui.detail

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.edit.AddEditInputParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailWatchPositionTest {

    @Test
    fun `applySetProgress updates and clears watch position for anime`() {
        val anime = MediaEntry(
            id = 1L,
            title = "Flex Air",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            currentEpisodes = 6,
            totalEpisodes = 12,
            episodeLengthMinutes = 24
        )

        val withWatchTime = DetailViewModel.applySetProgress(
            cur = anime,
            newProgress = 6.0,
            watchPositionSeconds = 750, // 12m 30s
            now = 5_000L
        )
        assertEquals(6, withWatchTime.currentEpisodes)
        assertEquals(750, withWatchTime.currentTimeSeconds)
        assertEquals(12, withWatchTime.currentTimeMinutes)
        assertEquals("12m 30s", withWatchTime.formatPlaybackTime())
        assertEquals(52, withWatchTime.getPlaybackProgressPercent())
        assertEquals(MediaStatus.WATCHING, withWatchTime.status)

        val subMinute = DetailViewModel.applySetProgress(
            cur = withWatchTime,
            newProgress = 6.0,
            watchPositionSeconds = 45,
            now = 6_000L
        )
        assertEquals(45, subMinute.currentTimeSeconds)
        assertNull(subMinute.currentTimeMinutes)
        assertEquals("45s", subMinute.formatPlaybackTime())

        val cleared = DetailViewModel.applySetProgress(
            cur = subMinute,
            newProgress = 6.0,
            watchPositionSeconds = null,
            now = 7_000L
        )
        assertNull(cleared.currentTimeSeconds)
        assertNull(cleared.currentTimeMinutes)

        // Transitioning to COMPLETED clears lingering intra-episode watch position
        val completed = DetailViewModel.applySetProgress(
            cur = withWatchTime,
            newProgress = 12.0,
            watchPositionSeconds = 750,
            now = 8_000L
        )
        assertEquals(MediaStatus.COMPLETED, completed.status)
        assertEquals(12, completed.currentEpisodes)
        assertNull(completed.currentTimeSeconds)
        assertNull(completed.currentTimeMinutes)
    }

    @Test
    fun `applySetShowProgress updates season, episode, and watch position together`() {
        val show = MediaEntry(
            id = 2L,
            title = "Multi-Season Show",
            mediaType = MediaType.SHOW,
            status = MediaStatus.WATCHING,
            currentSeasons = 1,
            totalSeasons = 2,
            currentEpisodes = 4,
            seasonEpisodesJson = "[10, 10]",
            episodeLengthMinutes = 45
        )

        val updated = DetailViewModel.applySetShowProgress(
            cur = show,
            season = 2,
            episode = 3,
            watchPositionSeconds = 1350, // 22m 30s
            now = 10_000L
        )
        assertEquals(2, updated.currentSeasons)
        assertEquals(3, updated.currentEpisodes)
        assertEquals(1350, updated.currentTimeSeconds)
        assertEquals(22, updated.currentTimeMinutes)
        assertEquals(50, updated.getPlaybackProgressPercent())

        val completed = DetailViewModel.applySetShowProgress(
            cur = updated,
            season = 2,
            episode = 10,
            watchPositionSeconds = 1350,
            now = 11_000L
        )
        assertEquals(MediaStatus.COMPLETED, completed.status)
        assertNull(completed.currentTimeSeconds)
        assertNull(completed.currentTimeMinutes)
    }

    @Test
    fun `applySetMovieProgress sets custom watch position and toggles completion`() {
        val movie = MediaEntry(
            id = 3L,
            title = "Inception",
            mediaType = MediaType.MOVIE,
            status = MediaStatus.PLAN_TO_WATCH,
            durationMinutes = 148
        )

        val partial = DetailViewModel.applySetMovieProgress(
            cur = movie,
            markCompleted = false,
            watchPositionSeconds = 4530, // 1h 15m 30s
            now = 20_000L
        )
        assertEquals(MediaStatus.PLAN_TO_WATCH, partial.status)
        assertEquals(4530, partial.currentTimeSeconds)
        assertEquals(75, partial.currentTimeMinutes)
        assertEquals("1h 15m 30s", partial.formatPlaybackTime())
        assertEquals(51, partial.getPlaybackProgressPercent())

        val watched = DetailViewModel.applySetMovieProgress(
            cur = partial,
            markCompleted = true,
            watchPositionSeconds = 4530,
            now = 21_000L
        )
        assertEquals(MediaStatus.COMPLETED, watched.status)
        assertEquals(21_000L, watched.finishDate)
        assertNull(watched.currentTimeSeconds)
        assertNull(watched.currentTimeMinutes)

        // Unmarking completed movie transitions back to WATCHING and keeps entered watch position
        val rewatch = DetailViewModel.applySetMovieProgress(
            cur = watched,
            markCompleted = false,
            watchPositionSeconds = 900, // 15m
            now = 22_000L
        )
        assertEquals(MediaStatus.WATCHING, rewatch.status)
        assertEquals(900, rewatch.currentTimeSeconds)
        assertEquals(15, rewatch.currentTimeMinutes)
    }

    @Test
    fun `playback time parser handles entity dialog formats and rejects invalid input`() {
        assertEquals(900, AddEditInputParsers.parsePlaybackTimeSeconds("15").value)
        assertEquals(750, AddEditInputParsers.parsePlaybackTimeSeconds("12:30").value)
        assertEquals(4510, AddEditInputParsers.parsePlaybackTimeSeconds("1:15:10").value)
        assertEquals(4520, AddEditInputParsers.parsePlaybackTimeSeconds("1h 15m 20s").value)
        assertEquals(45, AddEditInputParsers.parsePlaybackTimeSeconds("45s").value)
        assertNull(AddEditInputParsers.parsePlaybackTimeSeconds("").value)

        val invalid = AddEditInputParsers.parsePlaybackTimeSeconds("12:75")
        assertFalse(invalid.isValid)
        assertTrue(invalid.error != null)

        assertEquals("12:30", AddEditInputParsers.formatPlaybackSeconds(750))
        assertEquals("1:15:10", AddEditInputParsers.formatPlaybackSeconds(4510))
        assertEquals("15", AddEditInputParsers.formatPlaybackSeconds(900))
    }
}
