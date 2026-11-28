package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.search.OriginalLanguageRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Job07MetadataFieldsTest {

    @Test
    fun `JOB-07 OriginalLanguageRegistry normalizes ISO 639-2 and locale tags to ISO 639-1`() {
        assertEquals("en", OriginalLanguageRegistry.normalizeToIso6391("eng"))
        assertEquals("en", OriginalLanguageRegistry.normalizeToIso6391("en-US"))
        assertEquals("ja", OriginalLanguageRegistry.normalizeToIso6391("jpn"))
        assertEquals("ko", OriginalLanguageRegistry.normalizeToIso6391("kor"))
        assertEquals("zh", OriginalLanguageRegistry.normalizeToIso6391("chi"))
        assertEquals("zh", OriginalLanguageRegistry.normalizeToIso6391("zho"))
        assertEquals("fr", OriginalLanguageRegistry.normalizeToIso6391("fre"))
        assertNull(OriginalLanguageRegistry.normalizeToIso6391("und"))
        assertNull(OriginalLanguageRegistry.normalizeToIso6391("  "))
    }

    @Test
    fun `JOB-07 BookDetails toMediaEntry populates creator and normalized originalLanguage`() {
        val book = BookDetails(
            id = "OL123W",
            title = "Dune",
            subtitle = "Dune Chronicles #1",
            authors = listOf("Frank Herbert", "Brian Herbert"),
            language = "eng",
            pageCount = 688,
            sourceProvider = ExternalSources.OPEN_LIBRARY
        )

        val entry = book.toMediaEntry(userId = 1L, status = MediaStatus.PLAN_TO_WATCH)
        assertEquals("Frank Herbert, Brian Herbert", entry.creator)
        assertEquals("en", entry.originalLanguage)
        assertEquals("Author", entry.getCreatorRoleLabel())
    }

    @Test
    fun `JOB-07 BookSyncManager applyBookMetadataToFresh fills creator alternateTitle and normalized language`() {
        val blankBook = MediaEntry(
            id = 5L,
            title = "The Three-Body Problem",
            mediaType = MediaType.BOOK,
            status = MediaStatus.WATCHING,
            externalId = "OL99W",
            externalSource = ExternalSources.OPEN_LIBRARY
        )
        val remote = BookDetails(
            id = "OL99W",
            title = "San Ti",
            subtitle = "Remembrance of Earth's Past #1",
            authors = listOf("Cixin Liu"),
            language = "chi",
            pageCount = 400,
            sourceProvider = ExternalSources.OPEN_LIBRARY
        )

        val (updated, hasChanges) = BookSyncManager.applyBookMetadataToFresh(
            latest = blankBook,
            bookDetails = remote,
            forceRefresh = false
        )

        assertTrue(hasChanges)
        assertEquals("Cixin Liu", updated.creator)
        assertEquals("zh", updated.originalLanguage)
        assertEquals("San Ti\nRemembrance of Earth's Past #1", updated.alternateTitle)
    }

    @Test
    fun `JOB-07 GameSyncManager fills creator alternateTitle and replaces tags on forceRefresh`() {
        val baseGame = MediaEntry(
            id = 9L,
            title = "Elden Ring",
            mediaType = MediaType.GAME,
            status = MediaStatus.WATCHING,
            externalId = "119133",
            externalSource = ExternalSources.IGDB,
            tags = "Old Tag"
        )
        val details = GameDetails(
            externalId = "119133",
            externalSource = ExternalSources.IGDB,
            title = "Elden Ring",
            alternateTitles = listOf("ELDEN RING", "Elden Ring: Shadow Edition", "エルデンリング"),
            developers = listOf("FromSoftware", "Bandai Namco Support"),
            publishers = listOf("Bandai Namco Entertainment"),
            genres = listOf("Role-playing (RPG)", "Adventure"),
            platforms = listOf("PC", "PS5")
        )

        // Normal sync: fills creator & distinct alternateTitles, preserves non-blank tags
        val normalSync = GameSyncManager.applySyncedGameDetails(
            entry = baseGame,
            details = details,
            forceRefresh = false
        )
        assertEquals("FromSoftware", normalSync.creator)
        assertEquals("Developer", normalSync.getCreatorRoleLabel())
        assertEquals("Elden Ring: Shadow Edition\nエルデンリング", normalSync.alternateTitle)
        assertEquals("Old Tag", normalSync.tags)

        // Force refresh: replaces tags with genres
        val forcedSync = GameSyncManager.applySyncedGameDetails(
            entry = normalSync,
            details = details,
            forceRefresh = true
        )
        assertEquals("Role-playing (RPG), Adventure", forcedSync.tags)
    }

    @Test
    fun `JOB-07 RawgApiClient parseGameDetailsJson extracts alternative_names`() {
        val json = """
            {
              "id": 3498,
              "name": "Grand Theft Auto V",
              "alternative_names": ["GTA 5", "GTA V"],
              "developers": [{"name": "Rockstar North"}],
              "genres": [{"name": "Action"}]
            }
        """.trimIndent()

        val details = RawgApiClient.parseGameDetailsJson(json, "3498")
        assertEquals(listOf("GTA 5", "GTA V"), details.alternateTitles)
        assertEquals(listOf("Rockstar North"), details.developers)
    }
}
