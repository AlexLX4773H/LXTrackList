package com.lx.tracklist.data.remote.mal

import com.lx.tracklist.data.model.ExternalSources
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Anime facts from the official MAL API, read with only the app's client ID. */
class MalApiFactsTest {

    private lateinit var originalClient: OkHttpClient

    @Before
    fun setUp() {
        originalClient = MalApiClient.factsHttpClient
    }

    @After
    fun tearDown() {
        MalApiClient.factsHttpClient = originalClient
    }

    private fun utc(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day)
        }.timeInMillis

    /** MAL's real reply for 64530. It is Rx but only "gray" nsfw, so the rating alone marks it adult. */
    private val finishedOvaJson = """
        {"id":64530,"title":"Mujikaku na Osananajimi to Kyoumi Honi de Yattemitara The Animation",
         "main_picture":{"medium":"https://cdn.myanimelist.net/images/anime/1265/158825.webp",
          "large":"https://cdn.myanimelist.net/images/anime/1265/158825l.webp"},
         "num_episodes":3,"status":"finished_airing","start_date":"2026-09-25","end_date":"2026-10-30",
         "media_type":"ova","nsfw":"gray","rating":"rx","mean":7.46,"average_episode_duration":1359}
    """.trimIndent()

    @Test
    fun `a finished adult OVA maps to its episodes, dates and adult flag`() {
        val details = MalApiClient.parseAnimeFacts(finishedOvaJson, 64530L)
        assertEquals(64530L, details.malId)
        assertEquals(3, details.totalEpisodes)
        assertEquals(false, details.isAiring)
        assertEquals(utc(2026, 9, 25), details.airedStartDate)
        assertEquals(utc(2026, 10, 30), details.airedEndDate)
        assertEquals("OVA", details.type)
        assertEquals(true, details.isAdult)
        assertEquals(23, details.durationMinutes)
        assertEquals(ExternalSources.MAL, details.sourceProvider)
    }

    @Test
    fun `an airing show keeps its broadcast and an unknown episode count stays unknown`() {
        val details = MalApiClient.parseAnimeFacts(
            """{"id":1,"title":"Weekly","num_episodes":0,"status":"currently_airing","start_date":"2026-10",
                "media_type":"tv","nsfw":"white","rating":"pg_13",
                "broadcast":{"day_of_the_week":"sunday","start_time":"23:00"}}""",
            1L
        )
        assertEquals(true, details.isAiring)
        assertNull(details.totalEpisodes)
        assertEquals(utc(2026, 10, 1), details.airedStartDate)
        assertNull(details.airedEndDate)
        assertEquals("Sundays at 23:00 (JST)", details.broadcastTime)
        assertNotNull(details.nextAiringEpoch)
        assertEquals(false, details.isAdult)
    }

    @Test
    fun `a work not yet aired is not airing`() {
        val details = MalApiClient.parseAnimeFacts(
            """{"id":2,"title":"Soon","status":"not_yet_aired","start_date":"2027","media_type":"movie","nsfw":"gray"}""",
            2L
        )
        assertEquals(false, details.isAiring)
        assertEquals(utc(2027, 1, 1), details.airedStartDate)
        assertEquals(false, details.isAdult)
    }

    @Test
    fun `the request sends the client ID and asks for the fields it maps`() {
        var sent: Request? = null
        MalApiClient.factsHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                sent = chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(finishedOvaJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val details = MalApiClient.fetchAnimeFactsByClientId(64530L, clientId = "test-client").getOrThrow()

        assertEquals(3, details.totalEpisodes)
        val request = sent!!
        assertEquals("test-client", request.header("X-MAL-CLIENT-ID"))
        assertEquals("/v2/anime/64530", request.url.encodedPath)
        val fields = request.url.queryParameter("fields").orEmpty()
        listOf("num_episodes", "status", "start_date", "end_date", "media_type", "nsfw", "rating", "broadcast")
            .forEach { assertTrue("missing field $it", fields.contains(it)) }
    }

    @Test
    fun `without a client ID nothing is sent`() {
        var calls = 0
        MalApiClient.factsHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain -> calls++; chain.proceed(chain.request()) }
            .build()

        val result = MalApiClient.fetchAnimeFactsByClientId(64530L, clientId = "  ")

        assertTrue(result.isFailure)
        assertEquals(0, calls)
    }

    @Test
    fun `an error status is a failure`() {
        MalApiClient.factsHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("""{"error":"not_found"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        assertTrue(MalApiClient.fetchAnimeFactsByClientId(64530L, clientId = "test-client").isFailure)
    }
}
