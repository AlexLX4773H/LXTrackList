package com.lx.tracklist.data.remote

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * A 429 from AniList or Jikan pauses that host for as long as the server asks, and requests
 * during the pause fail at once instead of extending the server's block.
 */
class HostRateLimiterPauseTest {

    private var fakeNow = 1_000_000L
    private val sleeps = mutableListOf<Long>()

    /** Canned answers for the terminal interceptor, taken in order; the last one repeats. */
    private val answers = ArrayDeque<CannedAnswer>()
    private var sent = 0

    private data class CannedAnswer(val code: Int, val headers: Map<String, String> = emptyMap(), val body: String = "{}")

    private lateinit var origSearchClient: OkHttpClient

    @Before
    fun setUp() {
        HostRateLimiter.resetForTest()
        HostRateLimiter.clockMs = { fakeNow }
        HostRateLimiter.sleepFn = { ms ->
            sleeps.add(ms)
            fakeNow += ms
        }
        origSearchClient = JikanApiClient.searchOkHttpClient
    }

    @After
    fun tearDown() {
        JikanApiClient.searchOkHttpClient = origSearchClient
        HostRateLimiter.resetForTest()
    }

    /** A client with the real rate-limit interceptor and canned server answers behind it. */
    private fun cannedClient(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(HostRateLimitInterceptor())
        .addInterceptor(Interceptor { chain ->
            sent++
            val answer = if (answers.size > 1) answers.removeFirst() else answers.first()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(answer.code)
                .message("canned")
                .apply { answer.headers.forEach { (k, v) -> header(k, v) } }
                .body(answer.body.toResponseBody("application/json".toMediaType()))
                .build()
        })
        .build()

    private fun get(client: OkHttpClient, url: String): Int =
        client.newCall(Request.Builder().url(url).build()).execute().use { it.code }

    @Test
    fun `parseRetryAfterMs reads seconds, then an epoch reset, and ignores garbage`() {
        assertEquals(30_250L, HostRateLimiter.parseRetryAfterMs("30", null, fakeNow))
        assertEquals(250L, HostRateLimiter.parseRetryAfterMs("0", "999999", fakeNow))
        val resetIn20s = (fakeNow + 20_000L) / 1000L
        assertEquals(20_250L, HostRateLimiter.parseRetryAfterMs(null, resetIn20s.toString(), fakeNow))
        assertEquals(250L, HostRateLimiter.parseRetryAfterMs(null, "1", fakeNow))
        assertNull(HostRateLimiter.parseRetryAfterMs(null, null, fakeNow))
        assertNull(HostRateLimiter.parseRetryAfterMs("soon", "later", fakeNow))
        assertNull(HostRateLimiter.parseRetryAfterMs("-5", null, fakeNow))
    }

    @Test
    fun `an AniList 429 pauses AniList, and requests during the pause are never sent`() {
        val client = cannedClient()
        answers += CannedAnswer(429, mapOf("Retry-After" to "30"))
        answers += CannedAnswer(200)

        assertEquals(429, get(client, "https://graphql.anilist.co/"))
        assertEquals(1, sent)
        assertEquals(30_250L, HostRateLimiter.pausedForMs("graphql.anilist.co"))

        try {
            get(client, "https://graphql.anilist.co/")
            fail("A request during the pause must not be sent")
        } catch (e: HostRateLimitedException) {
            assertTrue(e.message!!, e.message!!.contains("429"))
            assertTrue(SyncJobReadiness.isRateLimitError(e))
        }
        assertEquals(1, sent)

        // Other hosts are not held back by AniList's pause.
        assertEquals(0L, HostRateLimiter.pausedForMs("api.jikan.moe"))

        fakeNow += 30_250L
        assertEquals(200, get(client, "https://graphql.anilist.co/"))
        assertEquals(2, sent)
    }

    @Test
    fun `an AniList 429 without Retry-After pauses a minute, capped`() {
        assertEquals(60_000L, HostRateLimiter.recordRateLimited("graphql.anilist.co", null))
        assertEquals(HostRateLimiter.MAX_PAUSE_MS, HostRateLimiter.recordRateLimited("graphql.anilist.co", 3_600_000L))
        assertEquals(HostRateLimiter.MAX_PAUSE_MS, HostRateLimiter.pausedForMs("graphql.anilist.co"))
    }

    @Test
    fun `Jikan's pause without Retry-After doubles per consecutive 429 and resets after an answer`() {
        assertEquals(2_000L, HostRateLimiter.recordRateLimited("api.jikan.moe", null))
        assertEquals(4_000L, HostRateLimiter.recordRateLimited("api.jikan.moe", null))
        HostRateLimiter.recordAnswered("api.jikan.moe")
        assertEquals(2_000L, HostRateLimiter.recordRateLimited("api.jikan.moe", null))
    }

    @Test
    fun `hosts other than Jikan and AniList are never paused`() {
        val client = cannedClient()
        answers += CannedAnswer(429, mapOf("Retry-After" to "30"))

        assertEquals(429, get(client, "https://api.themoviedb.org/3/movie/1"))
        assertEquals(429, get(client, "https://api.themoviedb.org/3/movie/1"))
        assertEquals(2, sent)
        assertEquals(0L, HostRateLimiter.pausedForMs("api.themoviedb.org"))
        assertFalse(HostRateLimiter.pausesOn429("api.themoviedb.org"))
    }

    @Test
    fun `retryWaitMs is the longest pause among the hosts, at least the floor, at most the cap`() {
        val hosts = listOf("graphql.anilist.co", "api.jikan.moe")
        assertEquals(1_500L, HostRateLimiter.retryWaitMs(hosts, floorMs = 1_500L))
        HostRateLimiter.recordRateLimited("api.jikan.moe", 5_000L)
        HostRateLimiter.recordRateLimited("graphql.anilist.co", 20_000L)
        assertEquals(20_000L, HostRateLimiter.retryWaitMs(hosts, floorMs = 1_500L))
        assertEquals(HostRateLimiter.MAX_PAUSE_MS, HostRateLimiter.retryWaitMs(hosts, floorMs = 600_000L))
    }

    @Test
    fun `429 counts only as a number of its own, not inside a port or a duration`() {
        // The error text an emulator sync produced when Jikan was unreachable: no 429 anywhere.
        val connectFailure = "Jikan search: failed to connect to /135.181.39.91 (port 443) from /10.0.2.16 " +
            "(port 42920) after 5000ms, AniList search: AniList HTTP 404: {\"errors\":[{\"status\":404}]}"
        assertFalse(SyncJobReadiness.isRateLimitError(Exception(connectFailure)))
        assertFalse(SyncJobReadiness.isRateLimitError(Exception("Read timed out after 1.429s")))
        assertFalse(SyncJobReadiness.isRateLimitError(Exception("Kitsu id 54290 not found")))

        assertTrue(SyncJobReadiness.isRateLimitError(Exception("AniList HTTP 429: {\"errors\":[{\"status\":429}]}")))
        assertTrue(SyncJobReadiness.isRateLimitError(Exception("Jikan API rate limit (429) for anime #1")))
        assertTrue(SyncJobReadiness.isRateLimitError(Exception("{\"status\":429,\"type\":\"RateLimitException\"}")))
        assertTrue(SyncJobReadiness.isRateLimitError(HostRateLimitedException("graphql.anilist.co", 30_000L)))
    }

    @Test
    fun `an AniList lookup answered 429 for a minute fails at once without sleeping or retrying`() {
        JikanApiClient.searchOkHttpClient = cannedClient()
        answers += CannedAnswer(429, mapOf("Retry-After" to "60"))

        val result = JikanApiClient.queryAniList(malId = 1L, isManga = false)

        assertTrue(result.isFailure)
        assertTrue(SyncJobReadiness.isRateLimitError(result.exceptionOrNull()))
        assertEquals(1, sent)
        assertEquals(emptyList<Long>(), sleeps)

        // The next lookup is refused locally while AniList's pause lasts.
        val second = JikanApiClient.queryAniList(malId = 2L, isManga = false)
        assertTrue(SyncJobReadiness.isRateLimitError(second.exceptionOrNull()))
        assertEquals(1, sent)
    }

    @Test
    fun `a short 429 pause is slept through and the lookup retried once`() {
        JikanApiClient.searchOkHttpClient = cannedClient()
        answers += CannedAnswer(429, mapOf("Retry-After" to "1"))
        answers += CannedAnswer(200, body = """{"data":{}}""")

        val result = JikanApiClient.queryAniList(malId = 1L, isManga = false)

        assertEquals(2, sent)
        assertEquals(listOf(1_250L), sleeps.filter { it >= 1_000L })
        assertTrue(result.exceptionOrNull() is NotFoundException)
    }
}
