package com.lx.tracklist.ui.edit

import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.remote.TmdbSearchResult
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class Par05AddEditFieldGapsTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createDummyRepository(): MediaRepository {
        val dao = Proxy.newProxyInstance(
            MediaEntryDao::class.java.classLoader,
            arrayOf(MediaEntryDao::class.java)
        ) { _, method, _ ->
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                List::class.java -> emptyList<Any>()
                kotlinx.coroutines.flow.Flow::class.java -> emptyFlow<Any>()
                else -> null
            }
        } as MediaEntryDao
        return MediaRepository(dao = dao, userProfileDao = null)
    }

    @Test
    fun `movies clear hidden isAiring and airedEndDate while games retain originalLanguage and custom platforms`() {
        val vm = AddEditViewModel(createDummyRepository(), entryId = null, initialMediaType = MediaType.MOVIE)
        vm.updateTitle("Upcoming Sci-Fi")
        vm.updateStatus(MediaStatus.PLAN_TO_WATCH)
        vm.updateIsAiring(true)
        vm.updateAiredEndDate(1_800_000_000_000L)

        val movieState = vm.applyTmdbSelectionToUiState(
            current = vm.uiState.value,
            item = TmdbSearchResult(tmdbId = 999L, title = "Upcoming Sci-Fi", isMovie = true, releaseDate = 1_900_000_000_000L),
            fullDetails = null
        )
        assertFalse(movieState.isAiring)
        assertNull(movieState.airedEndDate)

        val savedMovie = applyEdits(original = null, s = movieState, activeUserId = 1L)
        assertFalse(savedMovie.isAiring)
        assertNull(savedMovie.airedEndDate)

        val gameVm = AddEditViewModel(createDummyRepository(), entryId = null, initialMediaType = MediaType.GAME)
        gameVm.updateTitle("Portable RPG")
        gameVm.updateOriginalLanguage("ja")
        gameVm.updateGamePlatforms("Steam Deck, Nintendo 3DS")
        gameVm.toggleGamePlatform("Switch")
        assertEquals("Steam Deck, Nintendo 3DS, Switch", gameVm.uiState.value.gamePlatforms)

        val savedGame = applyEdits(original = null, s = gameVm.uiState.value, activeUserId = 1L)
        assertEquals("ja", savedGame.originalLanguage)
        assertEquals("Steam Deck, Nintendo 3DS, Switch", savedGame.gamePlatforms)
    }

    @Test
    fun `editable external database and score source lists are scoped per category`() {
        assertEquals(listOf("MAL", "AniList", "Kitsu", "TMDB"), ExternalSources.editableDatabaseSourcesFor(MediaType.ANIME))
        assertEquals(listOf("TMDB"), ExternalSources.editableDatabaseSourcesFor(MediaType.MOVIE))
        assertEquals(listOf("TMDB"), ExternalSources.editableDatabaseSourcesFor(MediaType.SHOW))
        assertEquals(listOf("Google Books", "Open Library", "MAL", "AniList"), ExternalSources.editableDatabaseSourcesFor(MediaType.BOOK))
        assertEquals(listOf("IGDB", "RAWG"), ExternalSources.editableDatabaseSourcesFor(MediaType.GAME))
        assertEquals(listOf("Apple Music", "MusicBrainz"), ExternalSources.editableDatabaseSourcesFor(MediaType.MUSIC))

        assertTrue(ExternalSources.editableScoreSourcesFor(MediaType.GAME).containsAll(listOf("IGDB", "RAWG")))
        assertTrue(ExternalSources.editableScoreSourcesFor(MediaType.BOOK).contains("Google Books"))

        val addEditSource = listOf(
            File("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt"),
            File("app/src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt")
        ).first { it.exists() }.readText()
        assertFalse(addEditSource.contains("TVDb"))
        assertTrue(addEditSource.contains("Album ID (Synced)"))
        assertTrue(addEditSource.contains("Original Language (All categories including Games)"))
    }
}
