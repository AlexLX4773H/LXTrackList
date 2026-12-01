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

    // ---- Import merge repairs entries an older import wrongly marked Completed ----

    /** An old import marked it Completed at Ch 4 with 455 aired; ID resolution later bumped updatedAt. */
    private val staleCompleted = MediaEntry(
        id = 7L,
        title = "Wife is School Goddess",
        mediaType = MediaType.MANHWA,
        status = MediaStatus.COMPLETED,
        currentChapters = 4,
        totalChapters = 0,
        airedChapters = 455,
        isAiring = true,
        finishDate = 1_500L,
        coverImageUri = "https://covers.example/resolved.jpg",
        externalSource = ExternalSources.MAL,
        externalId = "12345",
        updatedAt = 9_000L
    )

    /** The same series from a fixed re-import: 4 of 455 read, so Reading. */
    private val reimported = MediaEntry(
        title = "Wife is School Goddess",
        mediaType = MediaType.MANHWA,
        status = MediaStatus.WATCHING,
        currentChapters = 4,
        totalChapters = 455,
        updatedAt = 1_000L
    )

    @Test
    fun `import merge reopens a completed entry whose progress is short of its total`() {
        val merged = createDummyRepository().mergeEntries(staleCompleted, reimported, reopenUnfinishedCompleted = true)
        assertEquals(MediaStatus.WATCHING, merged.status)
        assertEquals(null, merged.finishDate)
        // Everything else still merges as usual.
        assertEquals(4, merged.currentChapters)
        assertEquals(455, merged.totalChapters)
        assertEquals("https://covers.example/resolved.jpg", merged.coverImageUri)
        assertEquals(ExternalSources.MAL, merged.externalSource)
        assertEquals("12345", merged.externalId)

        val unread = createDummyRepository().mergeEntries(
            staleCompleted.copy(currentChapters = 0),
            reimported.copy(status = MediaStatus.PLAN_TO_WATCH, currentChapters = 0),
            reopenUnfinishedCompleted = true
        )
        assertEquals(MediaStatus.PLAN_TO_WATCH, unread.status)
    }

    @Test
    fun `completed is kept when not an import, the import is completed, or progress is full or unmeasurable`() {
        val repo = createDummyRepository()
        // Duplicates tool / default callers: no reopening.
        assertEquals(MediaStatus.COMPLETED, repo.mergeEntries(staleCompleted, reimported).status)
        // The import also says Completed.
        assertEquals(
            MediaStatus.COMPLETED,
            repo.mergeEntries(staleCompleted, reimported.copy(status = MediaStatus.COMPLETED), reopenUnfinishedCompleted = true).status
        )
        // Merged progress reaches the total.
        assertEquals(
            MediaStatus.COMPLETED,
            repo.mergeEntries(staleCompleted.copy(currentChapters = 455), reimported, reopenUnfinishedCompleted = true).status
        )
        // Nothing to measure against (no total, no aired count).
        assertEquals(
            MediaStatus.COMPLETED,
            repo.mergeEntries(
                staleCompleted.copy(airedChapters = 0),
                reimported.copy(totalChapters = 0),
                reopenUnfinishedCompleted = true
            ).status
        )
        // An authoritative MAL pull keeps its own status rules.
        assertEquals(
            MediaStatus.WATCHING,
            repo.mergeEntries(staleCompleted, reimported.copy(externalSource = ExternalSources.MAL, externalId = "12345"),
                authoritativeUserFields = true, reopenUnfinishedCompleted = true).status
        )
    }
}
