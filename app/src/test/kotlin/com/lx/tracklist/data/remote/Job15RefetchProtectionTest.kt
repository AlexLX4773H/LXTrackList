package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for JOB-15 custom cover preservation on Re-fetch All.
 */
class Job15RefetchProtectionTest {

    @Test
    fun detectsUserPickedCustomCoversAcrossSchemesAndSteamGridDb() {
        assertTrue(SyncJobReadiness.isUserPickedCover("https://cdn2.steamgriddb.com/grid/custom123.png"))
        assertTrue(SyncJobReadiness.isUserPickedCover("content://media/external/images/media/42"))
        assertTrue(SyncJobReadiness.isUserPickedCover("data:image/jpeg;base64,/9j/4AAQ"))
        assertTrue(SyncJobReadiness.isUserPickedCover("file:///storage/emulated/0/Pictures/custom.jpg"))

        assertFalse(SyncJobReadiness.isUserPickedCover("https://image.tmdb.org/t/p/w500/poster.jpg"))
        assertFalse(SyncJobReadiness.isUserPickedCover("https://cdn.myanimelist.net/images/anime/1/1.jpg"))
        assertFalse(SyncJobReadiness.isUserPickedCover(null))
    }

    @Test
    fun refetchAllPreservesSteamGridDbAndLocalCustomCoversUnlessExplicitlyOptedIn() {
        val sgdbUrl = "https://cdn2.steamgriddb.com/grid/halo_custom.png"
        val igdbUrl = "https://images.igdb.com/igdb/image/upload/t_cover_big/co123.jpg"

        val preserved = SyncJobReadiness.resolveSyncedCoverUri(
            existingUri = sgdbUrl,
            incomingUri = igdbUrl,
            isCoverBroken = false,
            forceRefresh = true,
            replaceCustomCovers = false
        )
        assertEquals(sgdbUrl, preserved)

        val replacedWhenTicked = SyncJobReadiness.resolveSyncedCoverUri(
            existingUri = sgdbUrl,
            incomingUri = igdbUrl,
            isCoverBroken = false,
            forceRefresh = true,
            replaceCustomCovers = true
        )
        assertEquals(igdbUrl, replacedWhenTicked)

        // Standard non-custom covers still refresh on Re-fetch All
        val refreshedStandard = SyncJobReadiness.resolveSyncedCoverUri(
            existingUri = "https://image.tmdb.org/t/p/w500/old.jpg",
            incomingUri = "https://image.tmdb.org/t/p/w500/new.jpg",
            isCoverBroken = false,
            forceRefresh = true,
            replaceCustomCovers = false
        )
        assertEquals("https://image.tmdb.org/t/p/w500/new.jpg", refreshedStandard)
    }

    @Test
    fun syncManagersPreserveCustomContentCoversDuringForceRefreshByDefault() {
        val customUri = "content://com.android.providers.media.documents/document/image%3A99"
        val animeEntry = MediaEntry(
            id = 1L,
            userId = 1L,
            title = "Spy x Family",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            externalId = "50265",
            externalSource = ExternalSources.MAL,
            coverImageUri = customUri
        )
        val details = JikanMediaDetails(
            malId = 50265L,
            title = "SPY x FAMILY",
            posterUrl = "https://cdn.myanimelist.net/images/anime/1441/122795.jpg",
            synopsis = "Updated official synopsis.",
            tags = "Action, Comedy"
        )
        val (keptEntry, _) = JikanSyncManager.applyJikanMetadataToFresh(
            latest = animeEntry,
            details = details,
            forceRefresh = true,
            replaceCustomCovers = false
        )
        assertEquals(customUri, keptEntry.coverImageUri)
        assertEquals("Action, Comedy", keptEntry.tags)

        val (overwrittenEntry, _) = JikanSyncManager.applyJikanMetadataToFresh(
            latest = animeEntry,
            details = details,
            forceRefresh = true,
            replaceCustomCovers = true
        )
        assertEquals("https://cdn.myanimelist.net/images/anime/1441/122795.jpg", overwrittenEntry.coverImageUri)
    }
}
