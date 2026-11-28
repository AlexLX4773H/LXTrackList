package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Wrd02ReleaseBadgesTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate source file $relativePath")
        return file.readText()
    }

    @Test
    fun unreleasedAndOngoingBadgesMatchFnd03ForEveryMediaType() {
        val futureTime = System.currentTimeMillis() + 86_400_000L * 10
        val unreleasedTrack = MediaEntry(
            id = 1L,
            title = "Future Track",
            mediaType = MediaType.MUSIC,
            status = MediaStatus.PLAN_TO_WATCH,
            airedStartDate = futureTime
        )
        assertEquals("UNRELEASED", unreleasedTrack.releaseBadge())

        val airingMovie = MediaEntry(
            id = 2L,
            title = "Movie",
            mediaType = MediaType.MOVIE,
            status = MediaStatus.PLAN_TO_WATCH,
            isAiring = true
        )
        assertNull(airingMovie.releaseBadge())
        assertEquals("NYA", MediaType.MOVIE.unreleasedBadge())
        assertEquals("PUBLISHING", MediaType.BOOK.ongoingBadge())
    }

    @Test
    fun screensAndSearchViewModelUseFnd03BadgesWithoutNyr() {
        val mediaCard = readSource("src/main/kotlin/com/lx/tracklist/ui/components/MediaCard.kt")
        val detailScreen = readSource("src/main/kotlin/com/lx/tracklist/ui/detail/DetailScreen.kt")
        val searchVm = readSource("src/main/kotlin/com/lx/tracklist/ui/search/SearchViewModel.kt")

        assertTrue(mediaCard.contains("entry.mediaType.unreleasedBadge()"))
        assertTrue(mediaCard.contains("entry.mediaType.ongoingBadge()"))
        assertTrue(detailScreen.contains("entry.mediaType.unreleasedBadge()"))
        assertTrue(detailScreen.contains("entry.mediaType.ongoingBadge()"))
        assertFalse(searchVm.contains("\"NYR\""))
        assertTrue(searchVm.contains("MediaType.MUSIC.unreleasedBadge()"))
        assertTrue(searchVm.contains("targetType.unreleasedBadge()"))
    }
}
