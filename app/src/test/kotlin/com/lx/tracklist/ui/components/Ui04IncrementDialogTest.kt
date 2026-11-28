package com.lx.tracklist.ui.components

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Ui04IncrementDialogTest {

    @Test
    fun `formatIncrementPromptActions builds Start and Keep labels cleanly`() {
        assertEquals("Start Watching" to "Keep as Plan to Watch", formatIncrementPromptActions(MediaType.ANIME))
        assertEquals("Start Reading" to "Keep as Plan to Read", formatIncrementPromptActions(MediaType.MANGA))
        assertEquals("Start Playing" to "Keep as Plan to Play", formatIncrementPromptActions(MediaType.GAME))
    }

    @Test
    fun `movies and music skip increment status prompt`() {
        val plannedMovie = MediaEntry(title = "Dune", mediaType = MediaType.MOVIE, status = MediaStatus.PLAN_TO_WATCH)
        val plannedMusic = MediaEntry(title = "Numb", mediaType = MediaType.MUSIC, status = MediaStatus.PLAN_TO_WATCH)
        val plannedAnime = MediaEntry(title = "Frieren", mediaType = MediaType.ANIME, status = MediaStatus.PLAN_TO_WATCH)

        assertFalse(plannedMovie.shouldPromptStatusOnIncrement())
        assertFalse(plannedMusic.shouldPromptStatusOnIncrement())
        assertTrue(plannedAnime.shouldPromptStatusOnIncrement())
    }
}
