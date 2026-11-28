package com.lx.tracklist.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Par16MusicCardProgressTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate source file $relativePath")
        return file.readText()
    }

    @Test
    fun musicDisplayProgressExcludesAlbumAndFormatsDurationAndTrack() {
        val trackWithAlbum = MediaEntry(
            id = 1L,
            title = "In the End",
            mediaType = MediaType.MUSIC,
            status = MediaStatus.COMPLETED,
            durationMinutes = 184,
            movieSeriesName = "Hybrid Theory",
            movieSeriesNumber = 8
        )
        assertEquals("3:04 • Track 8", trackWithAlbum.displayProgress)
        assertFalse(trackWithAlbum.displayProgress.contains("Hybrid Theory"))

        val trackWithoutNumber = trackWithAlbum.copy(movieSeriesNumber = null)
        assertEquals("3:04", trackWithoutNumber.displayProgress)

        // WRD-16: Empty music progress falls back to status.getDisplayLabel(MUSIC)
        val fallback = trackWithAlbum.copy(durationMinutes = null, movieSeriesNumber = null)
        assertEquals("Completed", fallback.displayProgress)
        assertEquals("Dropped", fallback.copy(status = MediaStatus.DROPPED).displayProgress)
    }

    @Test
    fun mediaCardProgressTextTruncatesSingleLineWithoutPushingBadges() {
        val mediaCard = readSource("src/main/kotlin/com/lx/tracklist/ui/components/MediaCard.kt")
        val progressBlock = mediaCard.substringAfter("text = entry.displayProgress").take(350)
        assertTrue(progressBlock.contains("maxLines = 1"))
        assertTrue(progressBlock.contains("overflow = TextOverflow.Ellipsis"))
    }
}
