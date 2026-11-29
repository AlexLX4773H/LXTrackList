package com.lx.tracklist.data.repository

import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/** A metadata refresh only moves "Recently updated" when the refreshed data actually differs. */
class MetadataRefreshTimestampTest {

    private val stored = MediaEntry(
        id = 7L,
        userId = 1L,
        title = "Frieren",
        mediaType = MediaType.ANIME,
        status = MediaStatus.WATCHING,
        description = "An elf mage outlives her party.",
        totalEpisodes = 28,
        updatedAt = 1_000L,
        lastMetadataSyncAt = 500L
    )

    private fun fakeDao(initial: MediaEntry): Pair<MediaEntryDao, () -> MediaEntry> {
        var row = initial
        val dao = Proxy.newProxyInstance(
            MediaEntryDao::class.java.classLoader,
            arrayOf(MediaEntryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getEntryByIdSync" -> row
                "update" -> {
                    row = args[0] as MediaEntry
                    Unit
                }
                else -> Unit
            }
        } as MediaEntryDao
        return dao to { row }
    }

    @Test
    fun `refresh with identical data keeps the stored updatedAt but records the sync time`() = runBlocking {
        val (dao, row) = fakeDao(stored)
        val repo = MediaRepository(dao)

        val changed = repo.updateMetadataOnly(stored.copy(updatedAt = 9_000L, lastMetadataSyncAt = 9_000L))

        assertFalse(changed)
        assertEquals(1_000L, row().updatedAt)
        assertEquals(9_000L, row().lastMetadataSyncAt)
    }

    @Test
    fun `refresh that changes metadata moves updatedAt forward`() = runBlocking {
        val (dao, row) = fakeDao(stored)
        val repo = MediaRepository(dao)

        val changed = repo.updateMetadataOnly(stored.copy(totalEpisodes = 29, updatedAt = 9_000L))

        assertTrue(changed)
        assertEquals(9_000L, row().updatedAt)
        assertEquals(29, row().totalEpisodes)
    }

    @Test
    fun `refresh with a blank userId still compares against the stored row`() = runBlocking {
        val (dao, row) = fakeDao(stored)
        val repo = MediaRepository(dao)

        val changed = repo.updateMetadataOnly(stored.copy(userId = 0L, updatedAt = 9_000L))

        assertFalse(changed)
        assertEquals(1L, row().userId)
        assertEquals(1_000L, row().updatedAt)
    }
}
