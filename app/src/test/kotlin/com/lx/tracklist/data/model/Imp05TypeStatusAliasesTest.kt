package com.lx.tracklist.data.model

import com.lx.tracklist.data.importer.CsvImporter
import com.lx.tracklist.data.importer.JsonImporter
import com.lx.tracklist.data.local.Converters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class Imp05TypeStatusAliasesTest {

    @Test
    fun `MediaType fromStringOrNull maps every documented alias and returns null for unknowns`() {
        listOf("TV", "TV Show", "TV Shows", "Show", "Shows", "Series", "Drama").forEach {
            assertEquals("Failed on $it", MediaType.SHOW, MediaType.fromStringOrNull(it))
        }
        listOf("Film", "Movie", "Movies").forEach {
            assertEquals("Failed on $it", MediaType.MOVIE, MediaType.fromStringOrNull(it))
        }
        listOf("Light Novel", "Novel", "LN", "Book", "Books").forEach {
            assertEquals("Failed on $it", MediaType.BOOK, MediaType.fromStringOrNull(it))
        }
        listOf("Manhua", "Webtoon", "Manhwa").forEach {
            assertEquals("Failed on $it", MediaType.MANHWA, MediaType.fromStringOrNull(it))
        }
        listOf("Album", "Song", "Track", "Music").forEach {
            assertEquals("Failed on $it", MediaType.MUSIC, MediaType.fromStringOrNull(it))
        }
        listOf("Video Game", "Video Games", "Game", "Games").forEach {
            assertEquals("Failed on $it", MediaType.GAME, MediaType.fromStringOrNull(it))
        }
        assertNull(MediaType.fromStringOrNull("Podcast"))
        assertNull(MediaType.fromStringOrNull("   "))
    }

    @Test
    fun `MediaStatus fromStringOrNull maps every documented alias and returns null for unknowns`() {
        listOf("Finished", "Done", "Watched", "Read", "Played", "Listened", "Complete", "Completed").forEach {
            assertEquals("Failed on $it", MediaStatus.COMPLETED, MediaStatus.fromStringOrNull(it))
        }
        listOf("Paused", "Hold", "On Hold").forEach {
            assertEquals("Failed on $it", MediaStatus.ON_HOLD, MediaStatus.fromStringOrNull(it))
        }
        listOf("Want to read", "Want to watch", "Backlog", "Planned", "Wishlist", "Plan", "Plan to Watch").forEach {
            assertEquals("Failed on $it", MediaStatus.PLAN_TO_WATCH, MediaStatus.fromStringOrNull(it))
        }
        listOf("Dropped", "Abandoned").forEach {
            assertEquals("Failed on $it", MediaStatus.DROPPED, MediaStatus.fromStringOrNull(it))
        }
        listOf("Reading", "Playing", "Listening", "Watching", "Current").forEach {
            assertEquals("Failed on $it", MediaStatus.WATCHING, MediaStatus.fromStringOrNull(it))
        }
        assertNull(MediaStatus.fromStringOrNull("Archived"))
    }

    @Test
    fun `CSV and JSON importers use alias mapping and report unknown types or statuses as skipped rows`() {
        val csv = """
            title,mediaType,status
            "Breaking Bad",Series,Watched
            "Monogatari",Light Novel,Reading
            "Some Show",Podcast,Watching
            "Weird Status",Film,Archived
        """.trimIndent()

        val csvReport = CsvImporter.parseWithReport(ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)))
        assertEquals(2, csvReport.entries.size)
        assertEquals(MediaType.SHOW, csvReport.entries[0].mediaType)
        assertEquals(MediaStatus.COMPLETED, csvReport.entries[0].status)
        assertEquals(MediaType.BOOK, csvReport.entries[1].mediaType)
        assertEquals("Light Novel", csvReport.entries[1].subCategory)
        assertEquals(MediaStatus.WATCHING, csvReport.entries[1].status)
        assertEquals(2, csvReport.errors.size)
        assertTrue(csvReport.errors[0].contains("Podcast"))
        assertTrue(csvReport.errors[1].contains("Archived"))

        val json = """
            [
              {"title": "Dark Souls", "mediaType": "Album", "status": "Listened"},
              {"title": "Invalid Entry", "mediaType": "BoardGame", "status": "Done"}
            ]
        """.trimIndent()
        val jsonReport = JsonImporter.parseWithReport(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        assertEquals(1, jsonReport.entries.size)
        assertEquals(MediaType.MUSIC, jsonReport.entries[0].mediaType)
        assertEquals(MediaStatus.COMPLETED, jsonReport.entries[0].status)
        assertEquals(1, jsonReport.errors.size)
        assertTrue(jsonReport.errors.first().contains("BoardGame"))

        // Room Converters still gracefully fall back when reading corrupted DB strings
        val converters = Converters()
        assertEquals(MediaType.ANIME, converters.toMediaType("CORRUPTED_TYPE"))
        assertEquals(MediaStatus.WATCHING, converters.toMediaStatus("CORRUPTED_STATUS"))
    }
}
