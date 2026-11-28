package com.lx.tracklist.data.repository

import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.model.TrackingUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class Imp07MergeRulesTest {

    private fun createDummyRepository(): MediaRepository {
        val daoMock = Proxy.newProxyInstance(
            MediaEntryDao::class.java.classLoader,
            arrayOf(MediaEntryDao::class.java)
        ) { _, method, _ ->
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                List::class.java -> emptyList<Any>()
                else -> null
            }
        } as MediaEntryDao
        return MediaRepository(dao = daoMock, userProfileDao = null)
    }

    @Test
    fun `MAL authoritative merge updates status score and progress to DROPPED or ON_HOLD`() {
        val repo = createDummyRepository()
        val existing = MediaEntry(
            id = 1L,
            title = "Sample Anime",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            score = 8,
            currentEpisodes = 12,
            totalEpisodes = 24,
            externalId = "12345",
            externalSource = ExternalSources.MAL,
            isExternallyTracked = true,
            isFavorite = true,
            updatedAt = 2_000L
        )
        val malPulled = MediaEntry(
            title = "Sample Anime",
            mediaType = MediaType.ANIME,
            status = MediaStatus.DROPPED,
            score = 5,
            currentEpisodes = 6,
            totalEpisodes = 24,
            externalId = "12345",
            externalSource = ExternalSources.MAL,
            isExternallyTracked = true,
            originalLanguage = "ja",
            updatedAt = 1_000L
        )

        val merged = repo.mergeEntries(existing, malPulled, authoritativeUserFields = true)
        assertEquals(MediaStatus.DROPPED, merged.status)
        assertEquals(5, merged.score)
        assertEquals(6, merged.currentEpisodes)
        assertEquals("ja", merged.originalLanguage)
        assertTrue(merged.isFavorite)
    }

    @Test
    fun `file import merge fills missing metadata custom units and respects newer updatedAt status`() {
        val repo = createDummyRepository()
        val existing = MediaEntry(
            id = 2L,
            title = "Sample Game",
            mediaType = MediaType.GAME,
            status = MediaStatus.PLAN_TO_WATCH,
            priority = Priority.MEDIUM,
            trackingUnit = TrackingUnit.CHAPTERS,
            gameProgressPercent = 20,
            updatedAt = 1_000L
        )
        val newerImport = MediaEntry(
            title = "Sample Game",
            mediaType = MediaType.GAME,
            status = MediaStatus.ON_HOLD,
            originalLanguage = "en",
            gamePlatforms = "PC, Steam Deck",
            gameProgressPercent = 65,
            priority = Priority.HIGH,
            isFavorite = true,
            relatedEntriesJson = "[{\"id\":\"42\",\"title\":\"DLC\",\"type\":\"DLC\"}]",
            trackingUnit = TrackingUnit.CUSTOM,
            customUnitLabel = "Quests",
            customUnitCurrent = 14.0,
            customUnitTotal = 30.0,
            updatedAt = 5_000L
        )

        val merged = repo.mergeEntries(existing, newerImport, authoritativeUserFields = false)
        assertEquals(MediaStatus.ON_HOLD, merged.status)
        assertEquals("en", merged.originalLanguage)
        assertEquals("PC, Steam Deck", merged.gamePlatforms)
        assertEquals(65, merged.gameProgressPercent)
        assertEquals(Priority.HIGH, merged.priority)
        assertTrue(merged.isFavorite)
        assertEquals("[{\"id\":\"42\",\"title\":\"DLC\",\"type\":\"DLC\"}]", merged.relatedEntriesJson)
        assertEquals(TrackingUnit.CUSTOM, merged.trackingUnit)
        assertEquals("Quests", merged.customUnitLabel)
        assertEquals(14.0, merged.customUnitCurrent, 0.01)
        assertEquals(30.0, merged.customUnitTotal, 0.01)

        val existingMusic = MediaEntry(
            id = 3L,
            title = "Instant Crush",
            mediaType = MediaType.MUSIC,
            status = MediaStatus.COMPLETED,
            updatedAt = 5_000L
        )
        val olderMusicImport = MediaEntry(
            title = "Instant Crush",
            mediaType = MediaType.MUSIC,
            status = MediaStatus.DROPPED,
            movieSeriesName = "Random Access Memories",
            movieSeriesNumber = 5,
            musicAlbumId = "mb-album-1",
            updatedAt = 1_000L
        )
        val mergedMusic = repo.mergeEntries(existingMusic, olderMusicImport, authoritativeUserFields = false)
        assertEquals(MediaStatus.COMPLETED, mergedMusic.status)
        assertEquals("Random Access Memories", mergedMusic.movieSeriesName)
        assertEquals(5, mergedMusic.movieSeriesNumber)
        assertEquals("mb-album-1", mergedMusic.musicAlbumId)
    }
}
