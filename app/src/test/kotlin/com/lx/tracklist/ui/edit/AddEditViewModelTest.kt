package com.lx.tracklist.ui.edit

import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.remote.JikanMediaDetails
import com.lx.tracklist.data.remote.SyncJob
import com.lx.tracklist.data.remote.SyncRouter
import com.lx.tracklist.data.remote.TmdbSearchResult
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger

class AddEditViewModelTest {

    @Test
    fun `applyEdits preserves non-form fields when saving an existing entry`() {
        val original = MediaEntry(
            id = 42L,
            userId = 2L,
            title = "Old Title",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_100_000L,
            broadcastTime = "Sundays at 17:30 (JST)",
            nextAiringEpoch = 1_800_000_000_000L,
            relatedEntriesJson = "[{\"title\":\"Sequel\",\"externalId\":\"999\",\"externalSource\":\"MAL\"}]",
            isGameFranchise = true,
            gameSeriesEntriesJson = "[{\"title\":\"DLC\",\"status\":\"COMPLETED\"}]",
            lastMetadataSyncAt = 1_750_000_000_000L,
            startDate = 1_700_000_000_000L
        )

        val stateWithNewTitle = AddEditUiState(
            id = 42L,
            userId = 2L,
            title = "New Title",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            startDate = original.startDate
        )

        val edited = applyEdits(original, stateWithNewTitle, activeUserId = 2L, now = 1_760_000_000_000L)

        assertEquals(42L, edited.id)
        assertEquals("New Title", edited.title)
        assertEquals(1_760_000_000_000L, edited.updatedAt)

        // Preserved metadata that is not editable on the Add/Edit form
        assertEquals(original.createdAt, edited.createdAt)
        assertEquals(original.broadcastTime, edited.broadcastTime)
        assertEquals(original.nextAiringEpoch, edited.nextAiringEpoch)
        assertEquals(original.relatedEntriesJson, edited.relatedEntriesJson)
        assertEquals(original.isGameFranchise, edited.isGameFranchise)
        assertEquals(original.gameSeriesEntriesJson, edited.gameSeriesEntriesJson)
        assertEquals(original.lastMetadataSyncAt, edited.lastMetadataSyncAt)
    }

    @Test
    fun `applyEdits builds a new entry when original is null`() {
        val state = AddEditUiState(
            id = 0L,
            userId = 1L,
            title = "New Game",
            mediaType = MediaType.GAME,
            status = MediaStatus.PLAN_TO_WATCH,
            gamePlatforms = "PC, Steam"
        )

        val created = applyEdits(original = null, s = state, activeUserId = 1L, now = 1_760_000_000_000L)

        assertEquals(0L, created.id)
        assertEquals("New Game", created.title)
        assertEquals(MediaType.GAME, created.mediaType)
        assertEquals(false, created.isGameFranchise)
        assertEquals(null, created.gameSeriesEntriesJson)
    }

    @Test
    fun `applyTmdbSelection keeps ANIME as ANIME with TMDB source and only re-types MOVIE and SHOW`() {
        val tmdbTvResult = TmdbSearchResult(
            tmdbId = 209867L,
            title = "Frieren: Beyond Journey's End",
            isMovie = false
        )
        val tmdbMovieResult = TmdbSearchResult(
            tmdbId = 129L,
            title = "Spirited Away",
            isMovie = true
        )

        val animeState = AddEditUiState(title = "Frieren", mediaType = MediaType.ANIME)
        val updatedAnimeTv = applyTmdbSelection(animeState, tmdbTvResult, fullDetails = null)
        assertEquals(MediaType.ANIME, updatedAnimeTv.mediaType)
        assertEquals(ExternalSources.TMDB, updatedAnimeTv.externalSource)
        assertEquals("209867", updatedAnimeTv.externalId)
        val savedAnime = applyEdits(null, updatedAnimeTv, activeUserId = 1L, now = 1L)
        assertEquals(SyncJob.TMDB, SyncRouter.jobFor(savedAnime))

        val animeMovieState = AddEditUiState(title = "Spirited Away", mediaType = MediaType.ANIME)
        val updatedAnimeMovie = applyTmdbSelection(animeMovieState, tmdbMovieResult, fullDetails = null)
        assertEquals(MediaType.ANIME, updatedAnimeMovie.mediaType)
        assertEquals(ExternalSources.TMDB, updatedAnimeMovie.externalSource)

        val movieTurnedShow = applyTmdbSelection(
            AddEditUiState(title = "Fargo", mediaType = MediaType.MOVIE),
            tmdbTvResult,
            fullDetails = null
        )
        assertEquals(MediaType.SHOW, movieTurnedShow.mediaType)
    }

    @Test
    fun `BUG-16 music duration parser accepts m ss and seconds and rejects seconds outside 0-59`() {
        val ms = AddEditInputParsers.parseMusicDurationSeconds("3:05")
        assertTrue(ms.isValid)
        assertEquals(185, ms.value)
        assertEquals("3:05", AddEditInputParsers.formatMusicDurationSeconds(185))

        val plainSecs = AddEditInputParsers.parseMusicDurationSeconds("225")
        assertTrue(plainSecs.isValid)
        assertEquals(225, plainSecs.value)

        val invalidSecs = AddEditInputParsers.parseMusicDurationSeconds("3:75")
        assertFalse(invalidSecs.isValid)
        assertNotNull(invalidSecs.error)

        val cleared = AddEditInputParsers.parseMusicDurationSeconds("")
        assertTrue(cleared.isValid)
        assertNull(cleared.value)
    }

    @Test
    fun `BUG-16 playback parser preserves seconds across mm ss, hh mm ss, duration words, and plain minutes`() {
        val plainMins = AddEditInputParsers.parsePlaybackTimeSeconds("15")
        assertTrue(plainMins.isValid)
        assertEquals(900, plainMins.value)
        assertEquals("15", AddEditInputParsers.formatPlaybackSeconds(plainMins.value))

        val elevenEleven = AddEditInputParsers.parsePlaybackTimeSeconds("11:11")
        assertTrue(elevenEleven.isValid)
        assertEquals(671, elevenEleven.value)
        assertEquals("11:11", AddEditInputParsers.formatPlaybackSeconds(elevenEleven.value))

        val subMinute = AddEditInputParsers.parsePlaybackTimeSeconds("0:45")
        assertTrue(subMinute.isValid)
        assertEquals(45, subMinute.value)
        assertEquals("0:45", AddEditInputParsers.formatPlaybackSeconds(subMinute.value))

        val mmSs = AddEditInputParsers.parsePlaybackTimeSeconds("12:30")
        assertTrue(mmSs.isValid)
        assertEquals(750, mmSs.value)
        assertEquals("12:30", AddEditInputParsers.formatPlaybackSeconds(mmSs.value))

        val hMmSs = AddEditInputParsers.parsePlaybackTimeSeconds("1:15:10")
        assertTrue(hMmSs.isValid)
        assertEquals(4510, hMmSs.value)
        assertEquals("1:15:10", AddEditInputParsers.formatPlaybackSeconds(hMmSs.value))

        val hoursAndMins = AddEditInputParsers.parsePlaybackTimeSeconds("1h 15m")
        assertTrue(hoursAndMins.isValid)
        assertEquals(4500, hoursAndMins.value)
        assertEquals("75", AddEditInputParsers.formatPlaybackSeconds(hoursAndMins.value))

        val wordsWithSeconds = AddEditInputParsers.parsePlaybackTimeSeconds("1h 15m 20s")
        assertTrue(wordsWithSeconds.isValid)
        assertEquals(4520, wordsWithSeconds.value)
        assertEquals("1:15:20", AddEditInputParsers.formatPlaybackSeconds(wordsWithSeconds.value))

        val onlySeconds = AddEditInputParsers.parsePlaybackTimeSeconds("45s")
        assertTrue(onlySeconds.isValid)
        assertEquals(45, onlySeconds.value)
        assertEquals("0:45", AddEditInputParsers.formatPlaybackSeconds(onlySeconds.value))

        val zeroCleared = AddEditInputParsers.parsePlaybackTimeSeconds("0:00")
        assertTrue(zeroCleared.isValid)
        assertNull(zeroCleared.value)

        val invalidSec = AddEditInputParsers.parsePlaybackTimeSeconds("12:75")
        assertFalse(invalidSec.isValid)
        assertNotNull(invalidSec.error)

        val garbage = AddEditInputParsers.parsePlaybackTimeSeconds("1h abc")
        assertFalse(garbage.isValid)
        assertNotNull(garbage.error)

        val overflow = AddEditInputParsers.parsePlaybackTimeSeconds("999999999:00")
        assertFalse(overflow.isValid)
        assertNotNull(overflow.error)
    }

    @Test
    fun `BUG-16 game hours parser handles decimals without truncation and formats cleanly`() {
        val tenAndHalf = AddEditInputParsers.parseGameHoursToMinutes("10.5")
        assertTrue(tenAndHalf.isValid)
        assertEquals(630, tenAndHalf.value)
        assertEquals("10.5", AddEditInputParsers.formatMinutesAsHours(630))

        // Avoids floating point truncation like 1.2 * 60 = 71.9999 -> 71
        val onePointTwo = AddEditInputParsers.parseGameHoursToMinutes("1.2")
        assertTrue(onePointTwo.isValid)
        assertEquals(72, onePointTwo.value)
        assertEquals("1.2", AddEditInputParsers.formatMinutesAsHours(72))

        val zero = AddEditInputParsers.parseGameHoursToMinutes("0")
        assertTrue(zero.isValid)
        assertNull(zero.value)

        val negative = AddEditInputParsers.parseGameHoursToMinutes("-2")
        assertFalse(negative.isValid)
        assertNotNull(negative.error)
    }

    @Test
    fun `BUG-16 external score parser respects source scales preserves 0 and precision`() {
        val malPrecision = AddEditInputParsers.parseExternalScore("8.25", "MAL")
        assertTrue(malPrecision.isValid)
        assertEquals(8.25f, malPrecision.value)
        assertEquals("8.25", AddEditInputParsers.formatEditableScore(malPrecision.value))

        val zeroScore = AddEditInputParsers.parseExternalScore("0", "TMDB")
        assertTrue(zeroScore.isValid)
        assertEquals(0f, zeroScore.value)
        assertEquals("0", AddEditInputParsers.formatEditableScore(0f))

        val outOfMalRange = AddEditInputParsers.parseExternalScore("85", "MAL")
        assertFalse(outOfMalRange.isValid)
        assertNotNull(outOfMalRange.error)

        val validMetacritic = AddEditInputParsers.parseExternalScore("85", "Metacritic")
        assertTrue(validMetacritic.isValid)
        assertEquals(85f, validMetacritic.value)

        val overHundred = AddEditInputParsers.parseExternalScore("105", "Rotten Tomatoes")
        assertFalse(overHundred.isValid)
        assertNotNull(overHundred.error)
    }

    @Test
    fun `reading types restrict units and coerce legacy Percentage or Custom to Chapters on save`() {
        assertEquals(
            listOf(TrackingUnit.CHAPTERS, TrackingUnit.VOLUMES, TrackingUnit.PAGES, TrackingUnit.COMBINED),
            TrackingUnit.READING_UNITS
        )
        assertEquals(TrackingUnit.CHAPTERS, TrackingUnit.sanitizeForMediaType(TrackingUnit.PERCENTAGE, MediaType.MANGA))
        assertEquals(TrackingUnit.CHAPTERS, TrackingUnit.sanitizeForMediaType(TrackingUnit.CUSTOM, MediaType.MANHWA))
        assertEquals(TrackingUnit.CHAPTERS, TrackingUnit.sanitizeForMediaType(TrackingUnit.PERCENTAGE, MediaType.BOOK))
        assertEquals(TrackingUnit.PAGES, TrackingUnit.sanitizeForMediaType(TrackingUnit.PAGES, MediaType.BOOK))
        assertEquals(TrackingUnit.PERCENTAGE, TrackingUnit.sanitizeForMediaType(TrackingUnit.PERCENTAGE, MediaType.GAME))
        assertEquals(TrackingUnit.PERCENTAGE, TrackingUnit.sanitizeForMediaType(TrackingUnit.CHAPTERS, MediaType.GAME))
        assertEquals(TrackingUnit.CUSTOM, TrackingUnit.sanitizeForMediaType(TrackingUnit.CUSTOM, MediaType.GAME))
        assertEquals(listOf(TrackingUnit.PERCENTAGE, TrackingUnit.CUSTOM), TrackingUnit.GAME_UNITS)

        val original = MediaEntry(
            id = 88L,
            userId = 1L,
            title = "Legacy Manga",
            mediaType = MediaType.MANGA,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.PERCENTAGE
        )
        val state = AddEditUiState(
            id = 88L,
            title = "Legacy Manga",
            mediaType = MediaType.MANGA,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.PERCENTAGE
        )
        val savedExisting = applyEdits(original, state, activeUserId = 1L, now = 2_000L)
        assertEquals(TrackingUnit.CHAPTERS, savedExisting.trackingUnit)

        val newBookState = AddEditUiState(
            title = "Legacy Custom Book",
            mediaType = MediaType.BOOK,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.CUSTOM
        )
        val savedNew = applyEdits(null, newBookState, activeUserId = 1L, now = 2_000L)
        assertEquals(TrackingUnit.CHAPTERS, savedNew.trackingUnit)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `saveEntry sets isSaving synchronously and prevents duplicate inserts or saved events on rapid double tap`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val insertCount = AtomicInteger(0)
            val dao = Proxy.newProxyInstance(
                MediaEntryDao::class.java.classLoader,
                arrayOf(MediaEntryDao::class.java)
            ) { _, method, _ ->
                when (method.name) {
                    "insert" -> {
                        insertCount.incrementAndGet().toLong()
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

            val vm = AddEditViewModel(MediaRepository(dao = dao, userProfileDao = null), entryId = null)
            val events = mutableListOf<Unit>()
            val collector = launch {
                vm.savedEvent.collect { events.add(it) }
            }

            // Blank title must not enter isSaving lock
            vm.saveEntry()
            assertFalse(vm.uiState.value.isSaving)
            assertEquals("Title cannot be empty", vm.uiState.value.errorMessage)

            // Valid title: rapid double tap before coroutine resumes inserts once & emits one event
            vm.updateTitle("Frieren")
            vm.saveEntry()
            assertTrue(vm.uiState.value.isSaving)

            vm.saveEntry()
            advanceUntilIdle()

            assertEquals(1, insertCount.get())
            assertEquals(1, events.size)
            assertFalse(vm.uiState.value.isSaving)
            assertTrue(vm.uiState.value.isSaved)

            // Post-save tap also ignored
            vm.saveEntry()
            advanceUntilIdle()
            assertEquals(1, insertCount.get())
            assertEquals(1, events.size)

            val gameVm = AddEditViewModel(
                repository = MediaRepository(dao = dao, userProfileDao = null),
                entryId = null,
                initialMediaType = MediaType.GAME
            )
            assertEquals(TrackingUnit.PERCENTAGE, gameVm.uiState.value.trackingUnit)

            collector.cancel()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `startDate is not stamped on load, category switch, or clearing a Watching entry, only on status transition to Watching`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val savedEntries = mutableListOf<MediaEntry>()
            val existingWatchingNoDate = MediaEntry(
                id = 10L,
                userId = 1L,
                title = "Old Watching Without Date",
                mediaType = MediaType.ANIME,
                status = MediaStatus.WATCHING,
                startDate = null
            )
            val existingWatchingWithDate = MediaEntry(
                id = 11L,
                userId = 1L,
                title = "Watching With Date",
                mediaType = MediaType.ANIME,
                status = MediaStatus.WATCHING,
                startDate = 1_700_000_000_000L
            )
            val existingPlanned = MediaEntry(
                id = 12L,
                userId = 1L,
                title = "Planned Entry",
                mediaType = MediaType.ANIME,
                status = MediaStatus.PLAN_TO_WATCH,
                startDate = null
            )
            val stored = mapOf(
                10L to existingWatchingNoDate,
                11L to existingWatchingWithDate,
                12L to existingPlanned
            )

            val dao = Proxy.newProxyInstance(
                MediaEntryDao::class.java.classLoader,
                arrayOf(MediaEntryDao::class.java)
            ) { _, method, args ->
                when (method.name) {
                    "getEntryByIdSync" -> stored[args[0] as Long]
                    "update" -> {
                        savedEntries.add(args[0] as MediaEntry)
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

            val repo = MediaRepository(dao = dao, userProfileDao = null)

            // 1. Opening & saving an old WATCHING entry with null startDate preserves null
            val vm1 = AddEditViewModel(repo, entryId = 10L)
            advanceUntilIdle()
            assertNull(vm1.uiState.value.startDate)
            vm1.selectCategory(MediaType.SHOW)
            assertNull(vm1.uiState.value.startDate)
            vm1.saveEntry()
            advanceUntilIdle()
            assertNull(savedEntries.last().startDate)

            // 2. Clearing startDate on a WATCHING entry keeps it null when saved
            val vm2 = AddEditViewModel(repo, entryId = 11L)
            advanceUntilIdle()
            assertEquals(1_700_000_000_000L, vm2.uiState.value.startDate)
            vm2.updateStartDate(null)
            assertNull(vm2.uiState.value.startDate)
            vm2.saveEntry()
            advanceUntilIdle()
            assertNull(savedEntries.last().startDate)

            // 3. Switching PLAN_TO_WATCH -> WATCHING auto-fills today's startDate unless cleared
            val vm3 = AddEditViewModel(repo, entryId = 12L)
            advanceUntilIdle()
            assertNull(vm3.uiState.value.startDate)
            vm3.updateStatus(MediaStatus.WATCHING)
            assertNotNull(vm3.uiState.value.startDate)
            vm3.saveEntry()
            advanceUntilIdle()
            assertNotNull(savedEntries.last().startDate)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `applyCategorySwitch converts Movie-Music duration, clears incompatible game or music fields, resets TrackingUnit, and lists reset effects`() {
        // 1. 110-min Movie -> Music converts 110 min to 6600s ("110:00") and clears Movie franchise fields
        val movieState = AddEditUiState(
            title = "Spirited Away",
            mediaType = MediaType.MOVIE,
            durationMinutes = 110,
            movieSeriesName = "Ghibli",
            movieSeriesNumber = 1
        )
        assertEquals(110, movieState.runtimeMinutes)
        val movieEffects = describeCategorySwitchChanges(movieState, MediaType.MUSIC)
        assertTrue(movieEffects.any { it.contains("110:00") })
        assertTrue(movieEffects.any { it.contains("Movie series", ignoreCase = true) })

        val toMusic = applyCategorySwitch(movieState, MediaType.MUSIC)
        assertEquals(6600, toMusic.trackDurationSeconds)
        assertEquals("110:00", AddEditInputParsers.formatMusicDurationSeconds(toMusic.trackDurationSeconds))
        assertEquals("", toMusic.movieSeriesName)
        assertNull(toMusic.movieSeriesNumber)

        // 2. Music -> Movie divides seconds by 60 (6600s -> 110 min) and clears music fields
        val musicState = AddEditUiState(
            title = "Track",
            mediaType = MediaType.MUSIC,
            durationMinutes = 6600,
            movieSeriesName = "Album",
            movieSeriesNumber = 3,
            musicAlbumId = "alb-123"
        )
        assertEquals(6600, musicState.trackDurationSeconds)
        val musicEffects = describeCategorySwitchChanges(musicState, MediaType.MOVIE)
        assertTrue(musicEffects.any { it.contains("110 min") })
        assertTrue(musicEffects.any { it.contains("Album", ignoreCase = true) })

        val toMovie = applyCategorySwitch(musicState, MediaType.MOVIE)
        assertEquals(110, toMovie.runtimeMinutes)
        assertNull(toMovie.musicAlbumId)
        assertEquals("", toMovie.albumName)
        assertNull(toMovie.trackNumber)

        // 3. Movie -> Game clears duration and resets TrackingUnit to PERCENTAGE
        val toGame = applyCategorySwitch(movieState, MediaType.GAME)
        assertNull(toGame.durationMinutes)
        assertEquals(TrackingUnit.PERCENTAGE, toGame.trackingUnit)

        // 4. Game (CUSTOM Hours + platforms + avg completion) -> Manga clears game fields and resets TrackingUnit to CHAPTERS
        val gameState = AddEditUiState(
            title = "Elden Ring",
            mediaType = MediaType.GAME,
            subCategory = "Soulslike",
            trackingUnit = TrackingUnit.CUSTOM,
            customUnitLabel = "Hours",
            customUnitCurrent = 45.0,
            customUnitTotal = 100.0,
            durationMinutes = 6000,
            gamePlatforms = "PC (Steam), PS5",
            isGameFranchise = true,
            gameProgressPercent = 45
        )
        assertEquals(6000, gameState.avgCompletionMinutes)
        val gameEffects = describeCategorySwitchChanges(gameState, MediaType.MANGA)
        assertTrue(gameEffects.any { it.contains("Subcategory") })
        assertTrue(gameEffects.any { it.contains("Avg completion time", ignoreCase = true) })
        assertTrue(gameEffects.any { it.contains("Platforms", ignoreCase = true) })
        assertTrue(gameEffects.any { it.contains("tracking unit", ignoreCase = true) })

        val toManga = applyCategorySwitch(gameState, MediaType.MANGA)
        assertNull(toManga.durationMinutes)
        assertNull(toManga.subCategory)
        assertEquals(TrackingUnit.CHAPTERS, toManga.trackingUnit)
        assertEquals("", toManga.gamePlatforms)
        assertEquals("", toManga.customUnitLabel)
        assertEquals(0.0, toManga.customUnitCurrent, 0.001)
        assertNull(toManga.customUnitTotal)
        assertEquals(0, toManga.gameProgressPercent)
        assertFalse(toManga.isGameFranchise)
    }

    @Test
    fun `applyEdits and applyCategorySwitch preserve exact watch position seconds`() {
        val animeState = AddEditUiState(
            title = "Frieren",
            mediaType = MediaType.ANIME,
            episodeLengthMinutes = 20,
            currentTimeSeconds = 671 // 11:11
        )
        val savedAnime = applyEdits(original = null, s = animeState, activeUserId = 1L, now = 1_000L)
        assertEquals(671, savedAnime.currentTimeSeconds)
        assertEquals(11, savedAnime.currentTimeMinutes)
        assertEquals("11m 11s", savedAnime.formatPlaybackTime())
        assertEquals(55, savedAnime.getPlaybackProgressPercent())

        val subMinuteState = animeState.copy(currentTimeSeconds = 45)
        val savedSubMinute = applyEdits(original = null, s = subMinuteState, activeUserId = 1L, now = 1_000L)
        assertEquals(45, savedSubMinute.currentTimeSeconds)
        assertNull(savedSubMinute.currentTimeMinutes)
        assertEquals("45s", savedSubMinute.formatPlaybackTime())

        val switchedToMovie = applyCategorySwitch(animeState, MediaType.MOVIE)
        assertEquals(671, switchedToMovie.currentTimeSeconds)

        val switchedToBook = applyCategorySwitch(animeState, MediaType.BOOK)
        assertNull(switchedToBook.currentTimeSeconds)
    }

    @Test
    fun `external sync query reads a source's own ids and keeps the url's work kind`() {
        val mal = ExternalDbSource.MAL
        assertEquals(ExternalIdQuery("61049", isBareNumber = true), ExternalDbSearch.parseIdQuery("61049", mal))
        assertEquals(
            ExternalIdQuery("61049", LinkedWorkKind.ANIME),
            ExternalDbSearch.parseIdQuery("https://myanimelist.net/anime/61049/Akuyaku_Reijou_Tensei_Ojisan_Mini", mal)
        )
        // The manga page must not turn into an anime lookup for the same number.
        assertEquals(
            ExternalIdQuery("61049", LinkedWorkKind.MANGA),
            ExternalDbSearch.parseIdQuery("https://myanimelist.net/manga/61049/Butou_Shoujo-hime_Sakuraki", mal)
        )
        assertNull(ExternalDbSearch.parseIdQuery("Akuyaku Reijou Tensei Ojisan Mini", mal))
        assertEquals(
            ExternalIdQuery("1438", LinkedWorkKind.TV),
            ExternalDbSearch.parseIdQuery("https://www.themoviedb.org/tv/1438-the-wire", ExternalDbSource.TMDB)
        )
    }

    @Test
    fun `external sync query never reads another site's url or a book title as an id`() {
        assertNull(ExternalDbSearch.parseIdQuery("https://www.themoviedb.org/movie/603", ExternalDbSource.MAL))
        assertNull(ExternalDbSearch.parseIdQuery("https://anilist.co/anime/21", ExternalDbSource.MAL))
        assertNull(ExternalDbSearch.parseIdQuery("1984", ExternalDbSource.GOOGLE_BOOKS))
        assertNull(ExternalDbSearch.parseIdQuery("1984", ExternalDbSource.OPEN_LIBRARY))
        assertNull(ExternalDbSearch.parseIdQuery("1989", ExternalDbSource.MUSICBRAINZ))
        assertNull(ExternalDbSearch.parseIdQuery("12345", ExternalDbSource.MANGADEX))
        assertEquals(
            ExternalIdQuery("32d76d19-8a05-4db0-9fc2-e0b0648fe9d0"),
            ExternalDbSearch.parseIdQuery("https://mangadex.org/title/32d76d19-8a05-4db0-9fc2-e0b0648fe9d0", ExternalDbSource.MANGADEX)
        )
    }

    @Test
    fun `a bare number may be an id or a title, and id hits are listed first`() {
        val results = ExternalResults(mal = listOf(JikanMediaDetails(malId = 86L, title = "id hit"))) +
            ExternalResults(mal = listOf(JikanMediaDetails(malId = 41457L, title = "86")))
        assertEquals(listOf("id hit", "86"), results.mal.map { it.title })
        assertTrue(ExternalDbSearch.parseIdQuery("86", ExternalDbSource.MAL)!!.isBareNumber)
    }

    @Test
    fun `applying a matching anime clears a latched 18+ flag and the unrelated alternate title`() {
        val current = AddEditUiState(
            title = "Akuyaku Reijou Tensei Ojisan Mini",
            mediaType = MediaType.ANIME,
            isAdult = true,
            tags = "Hentai",
            creator = "SHIUN, Tanuki Ookuma",
            alternateTitle = "From Bureaucrat to Villainess: Dad's Been Reincarnated! Mini\nButou Shoujo-hime Sakuraki"
        )
        val anime = JikanMediaDetails(
            malId = 61049L,
            title = "Akuyaku Reijou Tensei Ojisan Mini",
            alternateTitle = "From Bureaucrat to Villainess: Dad's Been Reincarnated! Mini",
            tags = "Comedy",
            isAdult = false,
            authors = "AQUA ARIS",
            sourceProvider = ExternalSources.MAL
        )
        val updated = applyMalSelection(current, anime, entryId = 61L)
        assertFalse(updated.isAdult)
        assertEquals("Comedy", updated.tags)
        assertEquals("AQUA ARIS", updated.creator)
        assertEquals(
            "From Bureaucrat to Villainess: Dad's Been Reincarnated! Mini",
            updated.alternateTitle
        )
        assertFalse(updated.alternateTitle.contains("Sakuraki"))
    }
}
