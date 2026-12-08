package com.lx.tracklist.data.remote

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.lx.tracklist.data.local.FailedCoverTracker
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.remote.mal.MalApiClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * MAL serves its site icon (the blue "MyAnimeList" tile) as the picture of an 18+ title to
 * guests. No source may store it as a poster, a stored one is replaced on the next sync, and
 * MAL's API supplies the real picture when no other source has one.
 */
class MalPlaceholderPosterTest {

    private val placeholder = "https://cdn.myanimelist.net/img/sp/icon/apple-touch-icon-256.png"
    private val realPoster = "https://api-cdn.myanimelist.net/images/anime/1265/158825l.jpg"
    private lateinit var originalPosterSource: (Long, Boolean) -> Result<String?>

    @Before
    fun setUp() {
        originalPosterSource = MalPoster.source
        FailedCoverTracker.resetForTest()
    }

    @After
    fun tearDown() {
        MalPoster.source = originalPosterSource
        FailedCoverTracker.resetForTest()
    }

    private fun entry(cover: String?, lastSync: Long? = null) = MediaEntry(
        id = 7L,
        title = "Shoujo Title",
        mediaType = MediaType.ANIME,
        status = MediaStatus.COMPLETED,
        externalSource = ExternalSources.MAL,
        externalId = "12345",
        coverImageUri = cover,
        description = "A synopsis.",
        totalEpisodes = 2,
        episodeLengthMinutes = 24,
        lastMetadataSyncAt = lastSync
    )

    private fun details(poster: String?, malId: Long? = 12345L) =
        JikanMediaDetails(malId = malId, title = "Shoujo Title", posterUrl = poster, sourceProvider = ExternalSources.MAL)

    @Test
    fun `Jikan's placeholder image parses to no poster`() {
        val json = """
            {"mal_id": 12345, "title": "Shoujo Title",
             "images": {
               "jpg": {"image_url": "$placeholder", "large_image_url": "$placeholder"},
               "webp": {"image_url": "$placeholder", "large_image_url": "$placeholder"}
             }}
        """.trimIndent()
        val parsed = JikanApiClient.parseJikanData(Gson().fromJson(json, JsonObject::class.java), fallbackMalId = 12345L)
        assertNull(parsed.posterUrl)
    }

    @Test
    fun `the MAL page's placeholder og image parses to no poster`() {
        val html = """
            <html><head>
            <meta property="og:title" content="Shoujo Title">
            <meta property="og:image" content="$placeholder">
            </head><body></body></html>
        """.trimIndent()
        val page = MalWebPageClient.parse(html, 12345L, isManga = false, pageUrl = "https://myanimelist.net/anime/12345")
        assertNull(page!!.posterUrl)
    }

    @Test
    fun `the MAL API's main picture is read and a placeholder is dropped`() {
        assertEquals(realPoster, MalApiClient.parseMainPicture("""{"id":12345,"main_picture":{"medium":"x.jpg","large":"$realPoster"}}"""))
        assertNull(MalApiClient.parseMainPicture("""{"id":12345,"main_picture":{"large":"$placeholder"}}"""))
        assertNull(MalApiClient.parseMainPicture("""{"id":12345}"""))
    }

    @Test
    fun `MalPoster fills a missing poster from MAL's API`() {
        val asked = mutableListOf<Pair<Long, Boolean>>()
        MalPoster.source = { id, isManga -> asked += id to isManga; Result.success(realPoster) }

        assertEquals(realPoster, MalPoster.fillMissing(details(poster = null), isManga = false).posterUrl)
        assertEquals(realPoster, MalPoster.fillMissing(details(poster = placeholder), isManga = true).posterUrl)
        assertEquals(listOf(12345L to false, 12345L to true), asked)
    }

    @Test
    fun `MalPoster leaves a real poster, an id-less record and a failed or placeholder answer alone`() {
        var calls = 0
        MalPoster.source = { _, _ -> calls++; Result.success(placeholder) }
        val withPoster = details(poster = "https://s4.anilist.co/cover.png")
        assertSame(withPoster, MalPoster.fillMissing(withPoster, isManga = false))
        assertNull(MalPoster.fillMissing(details(poster = null, malId = null), isManga = false).posterUrl)
        assertEquals(0, calls)

        assertNull(MalPoster.fillMissing(details(poster = null), isManga = false).posterUrl)
        MalPoster.source = { _, _ -> Result.failure(IllegalStateException("No MAL client ID in this build")) }
        assertNull(MalPoster.fillMissing(details(poster = null), isManga = false).posterUrl)
    }

    @Test
    fun `MAL facts fill a missing poster but never replace a real one`() {
        val mal = details(poster = realPoster).copy(totalEpisodes = 2)
        assertEquals(realPoster, MalAnimeFacts.overlay(details(poster = null), mal).posterUrl)
        assertEquals(realPoster, MalAnimeFacts.overlay(details(poster = placeholder), mal).posterUrl)
        val aniList = "https://s4.anilist.co/cover.png"
        assertEquals(aniList, MalAnimeFacts.overlay(details(poster = aniList), mal).posterUrl)
    }

    @Test
    fun `a synced cover never becomes the placeholder and a stored one is replaced`() {
        assertEquals("https://old/poster.jpg", SyncJobReadiness.resolveSyncedCoverUri("https://old/poster.jpg", placeholder, forceRefresh = true))
        assertNull(SyncJobReadiness.resolveSyncedCoverUri(null, placeholder))
        assertEquals(realPoster, SyncJobReadiness.resolveSyncedCoverUri(placeholder, realPoster, isCoverBroken = false, forceRefresh = false))
        assertEquals(placeholder, SyncJobReadiness.resolveSyncedCoverUri(placeholder, null))
    }

    @Test
    fun `Fetch Missing picks up a placeholder cover even right after a sync`() {
        val t0 = 1_800_000_000_000L
        val oneHourLater = t0 + 60 * 60_000L
        assertTrue(JikanSyncManager.needsSync(entry(placeholder, lastSync = t0), forceRefresh = false, now = oneHourLater))
        assertFalse(JikanSyncManager.needsSync(entry(realPoster, lastSync = t0), forceRefresh = false, now = oneHourLater))
    }

    @Test
    fun `a Fetch Missing merge replaces the placeholder with the fetched poster`() {
        val latest = entry(placeholder)
        val (merged, changed) = JikanSyncManager.applyJikanMetadataToFresh(
            latest = latest,
            details = details(poster = realPoster),
            isCoverBroken = FailedCoverTracker.isEntryCoverBroken(latest),
            forceRefresh = false
        )
        assertTrue(changed)
        assertEquals(realPoster, merged.coverImageUri)
    }
}
