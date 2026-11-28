package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class Job06LifecycleTest {

    @Before
    fun setUp() {
        HostRateLimiter.resetForTest()
        com.lx.tracklist.data.local.FailedCoverTracker.resetForTest()
    }

    @After
    fun tearDown() {
        HostRateLimiter.resetForTest()
        com.lx.tracklist.data.local.FailedCoverTracker.resetForTest()
    }

    @Test
    fun `JOB-06 HostRateLimiter enforces minimum Jikan and MusicBrainz intervals per host`() = runTest {
        var fakeNow = 10_000L
        val sleeps = mutableListOf<Long>()
        HostRateLimiter.clockMs = { fakeNow }
        HostRateLimiter.sleepFn = { ms ->
            sleeps.add(ms)
            fakeNow += ms
        }
        HostRateLimiter.suspendDelayFn = { ms ->
            sleeps.add(ms)
            fakeNow += ms
        }

        assertTrue(HostRateLimiter.minIntervalForHost("api.jikan.moe") >= 350L)
        assertTrue(HostRateLimiter.minIntervalForHost("musicbrainz.org") >= 1000L)

        // Two immediate Jikan blocking requests space by >= 350 ms
        val waitJ1 = HostRateLimiter.throttleBlocking("api.jikan.moe")
        val waitJ2 = HostRateLimiter.throttleBlocking("api.jikan.moe")
        assertEquals(0L, waitJ1)
        assertTrue("Second Jikan call must wait >= 350ms, waited $waitJ2", waitJ2 >= 350L)

        // Independent host (TMDB) is not delayed by Jikan's slot
        val waitTmdb = HostRateLimiter.throttleBlocking("api.themoviedb.org")
        assertEquals(0L, waitTmdb)

        // MusicBrainz suspend throttle spaces consecutive calls by >= 1100 ms
        val waitM1 = HostRateLimiter.throttle("musicbrainz.org")
        val waitM2 = HostRateLimiter.throttle("musicbrainz.org")
        assertEquals(0L, waitM1)
        assertTrue("Second MusicBrainz call must wait >= 1000ms, waited $waitM2", waitM2 >= 1000L)
    }

    @Test
    fun `JOB-06 HostRateLimitInterceptor throttles raw OkHttp requests and honors PreThrottledTag`() = runTest {
        var fakeNow = 50_000L
        val waited = mutableListOf<Long>()
        HostRateLimiter.clockMs = { fakeNow }
        HostRateLimiter.sleepFn = { ms ->
            waited.add(ms)
            fakeNow += ms
        }

        val interceptor = HostRateLimitInterceptor()
        val rawReq = Request.Builder().url("https://api.jikan.moe/v4/anime/1").build()
        val preTaggedReq = Request.Builder()
            .url("https://musicbrainz.org/ws/2/recording/123")
            .tag(PreThrottledTag::class.java, PreThrottledTag)
            .build()

        interceptor.intercept(fakeChain(rawReq))
        interceptor.intercept(fakeChain(rawReq))
        assertTrue("Expected second raw Jikan request to throttle >= 350ms", waited.sum() >= 350L)

        val beforePreTagged = waited.size
        interceptor.intercept(fakeChain(preTaggedReq))
        assertEquals("Pre-throttled request must not double-sleep in interceptor", beforePreTagged, waited.size)
    }

    @Test
    fun `JOB-06 explicitly selected complete game and music entries still fetch`() {
        val now = 1_800_000_000_000L
        val completeGame = MediaEntry(
            id = 10L,
            title = "Elden Ring",
            mediaType = MediaType.GAME,
            status = MediaStatus.COMPLETED,
            externalId = "119133",
            externalSource = ExternalSources.IGDB,
            coverImageUri = "https://images.igdb.com/cover.jpg",
            gamePlatforms = "PC, PS5",
            description = "Action RPG",
            creator = "FromSoftware",
            tags = "RPG",
            lastMetadataSyncAt = now
        )
        val completeMusic = MediaEntry(
            id = 20L,
            title = "Papercut",
            mediaType = MediaType.MUSIC,
            status = MediaStatus.COMPLETED,
            externalId = "mbid-1",
            externalSource = ExternalSources.MUSICBRAINZ,
            coverImageUri = "https://coverartarchive.org/cover.jpg",
            creator = "Linkin Park",
            durationMinutes = 184,
            movieSeriesName = "Hybrid Theory",
            lastMetadataSyncAt = now
        )

        assertFalse(GameSyncManager.needsSync(completeGame, forceRefresh = false, now = now))
        assertFalse(MusicSyncManager.needsSync(completeMusic, forceRefresh = false, now = now))

        val autoGames = SyncJobReadiness.selectEntriesToSync(
            pool = listOf(completeGame),
            hasExplicitTargets = false,
            needsSyncPredicate = { GameSyncManager.needsSync(it, forceRefresh = false, now = now) }
        )
        assertTrue(autoGames.isEmpty())

        val selectedGames = SyncJobReadiness.selectEntriesToSync(
            pool = listOf(completeGame),
            hasExplicitTargets = true,
            needsSyncPredicate = { GameSyncManager.needsSync(it, forceRefresh = false, now = now) }
        )
        assertEquals(listOf(completeGame), selectedGames)

        val selectedMusic = SyncJobReadiness.selectEntriesToSync(
            pool = listOf(completeMusic),
            hasExplicitTargets = true,
            needsSyncPredicate = { MusicSyncManager.needsSync(it, forceRefresh = false, now = now) }
        )
        assertEquals(listOf(completeMusic), selectedMusic)
    }

    @Test
    fun `JOB-06 hasMetadataChanges ignores sync timestamps and detects real field updates`() {
        val t0 = 1_800_000_000_000L
        val t1 = t0 + 120_000L
        val gameBefore = MediaEntry(
            id = 1L,
            title = "Hollow Knight",
            mediaType = MediaType.GAME,
            status = MediaStatus.COMPLETED,
            externalId = "14593",
            externalSource = ExternalSources.IGDB,
            coverImageUri = "https://images.igdb.com/hk.jpg",
            gamePlatforms = "PC, Switch",
            description = "Metroidvania",
            creator = "Team Cherry",
            tags = "Adventure",
            externalScore = 9.1f,
            externalScoreSource = ExternalSources.IGDB,
            durationMinutes = 1800,
            airedStartDate = 1_487_894_400_000L,
            lastMetadataSyncAt = t0,
            updatedAt = t0
        )

        val unchangedDetails = GameDetails(
            externalId = "14593",
            externalSource = ExternalSources.IGDB,
            title = "Hollow Knight",
            coverUrl = "https://images.igdb.com/hk.jpg",
            summary = "Metroidvania",
            platforms = listOf("PC", "Switch"),
            genres = listOf("Adventure"),
            rating = 9.1f,
            ratingSource = ExternalSources.IGDB,
            completionTimeMinutes = 1800,
            releaseDateMillis = 1_487_894_400_000L
        )

        val afterNoOp = GameSyncManager.applySyncedGameDetails(
            entry = gameBefore,
            details = unchangedDetails,
            coverUri = gameBefore.coverImageUri,
            platformsStr = gameBefore.gamePlatforms,
            relatedJson = gameBefore.relatedEntriesJson,
            forceRefresh = true,
            now = t1
        )
        assertFalse(
            "Timestamp-only refresh must not count as updated",
            SyncJobReadiness.hasMetadataChanges(gameBefore, afterNoOp)
        )

        val changed = afterNoOp.copy(externalScore = 9.5f)
        assertTrue(SyncJobReadiness.hasMetadataChanges(gameBefore, changed))
    }

    @Test
    fun `JOB-06 isRateLimitError detects RateLimitException and HTTP 429 causes`() {
        assertTrue(SyncJobReadiness.isRateLimitError(RateLimitException("OpenLibrary work HTTP 429")))
        assertTrue(SyncJobReadiness.isRateLimitError(RuntimeException("Google Books HTTP 429: Quota exceeded")))
        assertTrue(
            SyncJobReadiness.isRateLimitError(
                IllegalStateException("wrapper", RateLimitException("429"))
            )
        )
        assertFalse(SyncJobReadiness.isRateLimitError(NotFoundException("Not found (404)")))
    }

    @Test
    fun `JOB-06 cooperative cancellation stops processing within one item and rethrows`() = runTest {
        val processed = mutableListOf<Int>()
        val firstProcessed = CompletableDeferred<Unit>()
        var caughtCancellation = false

        val job = launch(Dispatchers.Default, start = CoroutineStart.DEFAULT) {
            try {
                for (item in listOf(1, 2, 3, 4)) {
                    coroutineContext.ensureActive()
                    processed.add(item)
                    if (item == 1) {
                        firstProcessed.complete(Unit)
                    }
                    // Yield until cancelled externally after item 1
                    while (true) {
                        coroutineContext.ensureActive()
                        kotlinx.coroutines.delay(5)
                    }
                }
            } catch (e: CancellationException) {
                caughtCancellation = true
                throw e
            }
        }

        firstProcessed.await()
        job.cancel()
        job.join()

        assertTrue("CancellationException must be caught and rethrown", caughtCancellation)
        assertTrue("Job must terminate as cancelled", job.isCancelled)
        assertEquals("Loop must stop within one item", listOf(1), processed)
    }

    private fun fakeChain(request: Request): Interceptor.Chain = object : Interceptor.Chain {
        override fun request(): Request = request
        override fun proceed(request: Request): Response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("{}".toResponseBody("application/json".toMediaType()))
            .build()
        override fun connection(): Connection? = null
        override fun call(): Call = throw UnsupportedOperationException()
        override fun connectTimeoutMillis(): Int = 1000
        override fun withConnectTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        override fun readTimeoutMillis(): Int = 1000
        override fun withReadTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        override fun writeTimeoutMillis(): Int = 1000
        override fun withWriteTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
    }
}
