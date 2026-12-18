package com.lx.tracklist.ui.edit

import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.remote.GameDetails
import com.lx.tracklist.data.remote.GameSearchResult
import com.lx.tracklist.data.remote.JikanMediaDetails
import com.lx.tracklist.data.remote.MusicSearchResult
import com.lx.tracklist.data.remote.SoftwareDetails
import com.lx.tracklist.data.remote.TmdbMediaDetails
import com.lx.tracklist.data.remote.TmdbSearchResult
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class AddEditCoverLockTest {

    @Test
    fun `applyEdits carries isCoverLocked for existing and new entries`() {
        val original = MediaEntry(
            id = 10L,
            userId = 1L,
            title = "Frieren",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            coverImageUri = "https://custom.example/cover.jpg",
            isCoverLocked = false
        )

        val lockedEdit = applyEdits(
            original = original,
            s = AddEditUiState(
                id = 10L,
                userId = 1L,
                title = "Frieren",
                mediaType = MediaType.ANIME,
                status = MediaStatus.WATCHING,
                coverImageUri = "https://custom.example/cover.jpg",
                isCoverLocked = true
            ),
            activeUserId = 1L,
            now = 1_000L
        )
        assertTrue(lockedEdit.isCoverLocked)

        val unlockedNew = applyEdits(
            original = null,
            s = AddEditUiState(title = "New Entry", mediaType = MediaType.BOOK),
            activeUserId = 1L,
            now = 1_000L
        )
        assertFalse(unlockedNew.isCoverLocked)

        val lockedNew = applyEdits(
            original = null,
            s = AddEditUiState(
                title = "Locked New Entry",
                mediaType = MediaType.BOOK,
                coverImageUri = "https://custom.example/book.jpg",
                isCoverLocked = true
            ),
            activeUserId = 1L,
            now = 1_000L
        )
        assertTrue(lockedNew.isCoverLocked)
    }

    @Test
    fun `locked form keeps current cover when external search results are applied`() {
        val lockedCover = "https://custom.example/locked.jpg"

        val malApplied = applyMalSelection(
            current = AddEditUiState(
                title = "Frieren",
                mediaType = MediaType.ANIME,
                coverImageUri = lockedCover,
                isCoverLocked = true
            ),
            item = JikanMediaDetails(
                malId = 52991L,
                title = "Frieren",
                posterUrl = "https://mal.example/poster.jpg",
                sourceProvider = ExternalSources.MAL
            ),
            entryId = 1L
        )
        assertEquals(lockedCover, malApplied.coverImageUri)

        val tmdbApplied = applyTmdbSelection(
            current = AddEditUiState(
                title = "Severance",
                mediaType = MediaType.SHOW,
                coverImageUri = lockedCover,
                isCoverLocked = true
            ),
            item = TmdbSearchResult(tmdbId = 95396L, title = "Severance", isMovie = false, posterUrl = "https://tmdb.example/item.jpg"),
            fullDetails = TmdbMediaDetails(tmdbId = 95396L, title = "Severance", posterUrl = "https://tmdb.example/full.jpg")
        )
        assertEquals(lockedCover, tmdbApplied.coverImageUri)

        val gameApplied = applyGameSelection(
            current = AddEditUiState(
                title = "Hades",
                mediaType = MediaType.GAME,
                coverImageUri = lockedCover,
                isCoverLocked = true
            ),
            item = GameSearchResult(externalId = "113112", externalSource = ExternalSources.IGDB, title = "Hades", coverUrl = "https://igdb.example/item.jpg"),
            fullDetails = GameDetails(externalId = "113112", externalSource = ExternalSources.IGDB, title = "Hades", coverUrl = "https://igdb.example/full.jpg")
        )
        assertEquals(lockedCover, gameApplied.coverImageUri)

        val musicApplied = applyMusicSelection(
            current = AddEditUiState(
                title = "Aruarian Dance",
                mediaType = MediaType.MUSIC,
                coverImageUri = lockedCover,
                isCoverLocked = true
            ),
            item = MusicSearchResult(externalId = "mb-1", externalSource = ExternalSources.MUSICBRAINZ, title = "Aruarian Dance", artist = "Nujabes", coverUrl = "https://music.example/cover.jpg")
        )
        assertEquals(lockedCover, musicApplied.coverImageUri)

        val softwareApplied = applySoftwareSelection(
            state = AddEditUiState(
                title = "Obsidian",
                mediaType = MediaType.SOFTWARE,
                coverImageUri = lockedCover,
                isCoverLocked = true
            ),
            details = SoftwareDetails(externalId = "md.obsidian.Obsidian", externalSource = ExternalSources.FLATHUB, title = "Obsidian", iconUrl = "https://flathub.example/icon.png")
        )
        assertEquals(lockedCover, softwareApplied.coverImageUri)
    }

    @Test
    fun `unlocked form updates cover on search result and manual cover edits always work when locked`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val stored = MediaEntry(
                id = 5L,
                userId = 1L,
                title = "Portal 2",
                mediaType = MediaType.GAME,
                status = MediaStatus.COMPLETED,
                coverImageUri = "https://custom.example/locked.jpg",
                isCoverLocked = true
            )
            var updatedRow = stored
            val dao = Proxy.newProxyInstance(
                MediaEntryDao::class.java.classLoader,
                arrayOf(MediaEntryDao::class.java)
            ) { _, method, args ->
                when (method.name) {
                    "getEntryByIdSync" -> stored
                    "update" -> {
                        updatedRow = args!![0] as MediaEntry
                        Unit
                    }
                    else -> when (method.returnType) {
                        Boolean::class.javaPrimitiveType -> false
                        Int::class.javaPrimitiveType -> 0
                        Long::class.javaPrimitiveType -> 0L
                        List::class.java -> emptyList<Any>()
                        Flow::class.java -> emptyFlow<Any>()
                        else -> null
                    }
                }
            } as MediaEntryDao

            val vm = AddEditViewModel(MediaRepository(dao), entryId = 5L)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.isCoverLocked)

            // Manual edits work while locked
            vm.updateCoverUri("https://manual.example/picked.jpg")
            assertEquals("https://manual.example/picked.jpg", vm.uiState.value.coverImageUri)
            vm.updateCoverLocked(false)
            assertFalse(vm.uiState.value.isCoverLocked)
            vm.updateCoverLocked(true)
            vm.saveEntry()
            advanceUntilIdle()
            assertEquals("https://manual.example/picked.jpg", updatedRow.coverImageUri)
            assertTrue(updatedRow.isCoverLocked)

            // Unlocked search result still updates cover
            val unlockedApplied = applyMalSelection(
                current = AddEditUiState(
                    title = "Frieren",
                    mediaType = MediaType.ANIME,
                    coverImageUri = "https://old.example/cover.jpg",
                    isCoverLocked = false
                ),
                item = JikanMediaDetails(malId = 52991L, title = "Frieren", posterUrl = "https://mal.example/new.jpg", sourceProvider = ExternalSources.MAL),
                entryId = 1L
            )
            assertEquals("https://mal.example/new.jpg", unlockedApplied.coverImageUri)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
