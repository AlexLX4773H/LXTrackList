package com.lx.tracklist.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for JOB-19 Resolve IDs description accuracy and configurable data folder path.
 */
class Job19ResolveIdsDescriptionTest {

    @Test
    fun resolveIdsDescriptionUsesConfiguredDataFolderAndAccurateScope() {
        val customDataPath = StorageHelper.formatDisplayDataFolderPath(
            customPath = "/storage/emulated/0/Documents/MyLibrary/",
            defaultBasePath = "/storage/emulated/0/LXTrackList"
        )
        assertEquals("/storage/emulated/0/Documents/MyLibrary/data", customDataPath)

        val defaultDataPath = StorageHelper.formatDisplayDataFolderPath(
            customPath = null,
            defaultBasePath = "/storage/emulated/0/LXTrackList"
        )
        assertEquals("/storage/emulated/0/LXTrackList/data", defaultDataPath)

        val description = StorageHelper.buildResolveIdsDescription(customDataPath)
        assertTrue(description.contains("Anime, Manga, Manhwa, Books, Movies, TV Shows, Games"))
        assertTrue(description.contains("Music isn't supported"))
        assertTrue(description.contains("(/storage/emulated/0/Documents/MyLibrary/data/sync job logs)"))
    }

    @Test
    fun syncLogsFolderSitsInsideTheDataFolder() {
        assertEquals(
            "/storage/emulated/0/LXTrackList/data/sync job logs",
            StorageHelper.formatDisplaySyncLogsFolderPath("/storage/emulated/0/LXTrackList/data/")
        )
    }
}
