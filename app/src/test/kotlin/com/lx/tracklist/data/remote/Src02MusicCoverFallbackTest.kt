package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Src02MusicCoverFallbackTest {

    @Test
    fun `resolveCoverUrlWith uses coverFinder when existing cover is null or CoverArtArchive`() = runBlocking {
        var calls = 0
        val foundNull = MusicMetadataManager.resolveCoverUrlWith(
            artist = "Nujabes",
            title = "Aruarian Dance",
            existingCoverUrl = null
        ) { _, _ ->
            calls++
            "https://is1-ssl.mzstatic.com/image/thumb/cover/600x600bb.jpg"
        }
        assertEquals(1, calls)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/cover/600x600bb.jpg", foundNull)

        val replacedCaa = MusicMetadataManager.resolveCoverUrlWith(
            artist = "Nujabes",
            title = "Luv(sic)",
            existingCoverUrl = "https://coverartarchive.org/release/123/front-500.jpg"
        ) { _, _ ->
            calls++
            "https://is1-ssl.mzstatic.com/image/thumb/cover/600x600bb.jpg"
        }
        assertEquals(2, calls)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/cover/600x600bb.jpg", replacedCaa)

        val preservedExisting = MusicMetadataManager.resolveCoverUrlWith(
            artist = "Nujabes",
            title = "Feather",
            existingCoverUrl = "https://is1-ssl.mzstatic.com/image/thumb/existing.jpg"
        ) { _, _ ->
            calls++
            "https://should-not-be-called.example/cover.jpg"
        }
        assertEquals(2, calls)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/existing.jpg", preservedExisting)
    }

    @Test
    fun `MusicSyncManager cover fallback populates missing or broken track cover and preserves custom covers`() = runBlocking {
        val noCoverEntry = MediaEntry(
            id = 1L,
            title = "Aruarian Dance",
            mediaType = MediaType.MUSIC,
            status = MediaStatus.WATCHING,
            creator = "Nujabes",
            coverImageUri = null
        )
        val mbMatch = MusicSearchResult(
            externalId = "mb-1",
            externalSource = ExternalSources.MUSICBRAINZ,
            title = "Aruarian Dance",
            artist = "Nujabes",
            coverUrl = null,
            albumCoverUrl = null
        )

        var resolverCalls = 0
        val resolvedMissing = MusicSyncManager.resolveRemoteCoverWithFallback(
            latest = noCoverEntry,
            match = mbMatch,
            initialRemoteCover = null,
            isCoverBroken = false,
            replaceCustomCovers = false
        ) { artist, title, existing ->
            resolverCalls++
            assertEquals("Nujabes", artist)
            assertEquals("Aruarian Dance", title)
            assertNull(existing)
            "https://is1-ssl.mzstatic.com/image/thumb/resolved.jpg"
        }
        assertEquals(1, resolverCalls)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/resolved.jpg", resolvedMissing)

        val brokenEntry = noCoverEntry.copy(coverImageUri = "https://coverartarchive.org/dead.jpg")
        val resolvedBroken = MusicSyncManager.resolveRemoteCoverWithFallback(
            latest = brokenEntry,
            match = mbMatch.copy(coverUrl = "https://coverartarchive.org/dead.jpg"),
            initialRemoteCover = "https://coverartarchive.org/dead.jpg",
            isCoverBroken = true,
            replaceCustomCovers = false
        ) { _, _, existing ->
            resolverCalls++
            assertNull(existing)
            "https://is1-ssl.mzstatic.com/image/thumb/fixed.jpg"
        }
        assertEquals(2, resolverCalls)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/fixed.jpg", resolvedBroken)

        var skippedForCustom = false
        val customCoverEntry = noCoverEntry.copy(coverImageUri = "content://media/external/images/media/42")
        val customResult = MusicSyncManager.resolveRemoteCoverWithFallback(
            latest = customCoverEntry,
            match = mbMatch,
            initialRemoteCover = null,
            isCoverBroken = false,
            replaceCustomCovers = false
        ) { _, _, _ ->
            skippedForCustom = true
            "https://should-not-run"
        }
        assertFalse(skippedForCustom)
        assertNull(customResult)
        assertTrue(SyncJobReadiness.isUserPickedCover(customCoverEntry.coverImageUri))
    }
}
