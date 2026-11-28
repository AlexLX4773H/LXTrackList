package com.lx.tracklist.data.remote.mal

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.library.InclusionFilterOption
import com.lx.tracklist.ui.library.LibraryFilterState
import com.lx.tracklist.ui.library.filterLibraryEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Job22BatchTrackingEligibilityTest {

    private fun entry(
        id: Long,
        mediaType: MediaType,
        externalSource: String? = null,
        externalId: String? = null,
        isExternallyTracked: Boolean = false
    ) = MediaEntry(
        id = id,
        title = "Entry $id",
        mediaType = mediaType,
        status = MediaStatus.WATCHING,
        externalSource = externalSource,
        externalId = externalId,
        isExternallyTracked = isExternallyTracked
    )

    @Test
    fun `enable tracking selects only MAL-linked anime manga manhwa books and skips games movies music`() {
        val entries = listOf(
            entry(id = 1L, mediaType = MediaType.ANIME, externalSource = "MAL", externalId = "1001"),
            entry(id = 2L, mediaType = MediaType.MANGA, externalSource = "MyAnimeList", externalId = "2002"),
            entry(id = 3L, mediaType = MediaType.MANHWA, externalSource = "MAL", externalId = "3003"),
            entry(id = 4L, mediaType = MediaType.BOOK, externalSource = "MAL", externalId = "4004"),
            entry(id = 5L, mediaType = MediaType.BOOK, externalSource = "GOOGLE_BOOKS", externalId = "gb1"),
            entry(id = 6L, mediaType = MediaType.GAME, externalSource = "IGDB", externalId = "1942"),
            entry(id = 7L, mediaType = MediaType.MOVIE, externalSource = "TMDB", externalId = "550"),
            entry(id = 8L, mediaType = MediaType.MUSIC, externalSource = "MUSICBRAINZ", externalId = "mbid-1"),
            entry(id = 9L, mediaType = MediaType.ANIME, externalSource = "ANILIST", externalId = "999"),
            entry(id = 10L, mediaType = MediaType.ANIME, externalSource = "MAL", externalId = "not-numeric")
        )

        val partition = MalSyncManager.partitionBatchExternalTracking(entries, enable = true)
        assertEquals(listOf(1L, 2L, 3L, 4L), partition.eligibleIds)
        assertEquals(6, partition.skippedCount)
        assertEquals(
            "Tracking enabled for 4 • 6 skipped (not linked to MAL)",
            MalSyncManager.formatBatchExternalTrackingMessage(
                updatedCount = partition.eligibleIds.size,
                skippedCount = partition.skippedCount,
                enable = true
            )
        )

        val eligibleSet = partition.eligibleIds.toSet()
        val updatedEntries = entries.map { e ->
            if (e.id in eligibleSet) e.copy(isExternallyTracked = true) else e
        }
        val trackedOnly = filterLibraryEntries(
            entries = updatedEntries,
            filter = LibraryFilterState(externalTrackingFilter = InclusionFilterOption.INCLUDE_ONLY)
        )
        assertEquals(listOf(1L, 2L, 3L, 4L), trackedOnly.map { it.id })
        assertFalse(trackedOnly.any { it.mediaType in setOf(MediaType.GAME, MediaType.MOVIE, MediaType.MUSIC) })
    }

    @Test
    fun `disable tracking includes all selected entries and formats count messages`() {
        val entries = listOf(
            entry(id = 1L, mediaType = MediaType.GAME, externalSource = "IGDB", externalId = "1", isExternallyTracked = true),
            entry(id = 2L, mediaType = MediaType.ANIME, externalSource = "MAL", externalId = "2", isExternallyTracked = true)
        )

        val disablePartition = MalSyncManager.partitionBatchExternalTracking(entries, enable = false)
        assertEquals(listOf(1L, 2L), disablePartition.eligibleIds)
        assertEquals(0, disablePartition.skippedCount)
        assertEquals(
            "Tracking disabled for 2 entries",
            MalSyncManager.formatBatchExternalTrackingMessage(
                updatedCount = disablePartition.eligibleIds.size,
                skippedCount = disablePartition.skippedCount,
                enable = false
            )
        )

        assertTrue(
            MalSyncManager.formatBatchExternalTrackingMessage(
                updatedCount = 1,
                skippedCount = 0,
                enable = true
            ) == "Tracking enabled for 1 entry"
        )
    }
}
