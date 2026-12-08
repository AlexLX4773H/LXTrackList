package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.remote.JikanApiClient.Lookup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * [MalAnimeFacts] checks a stale AniList anime record against MAL. The case is anime 64530,
 * which AniList (213732) still lists as releasing with no episode count, while MAL has it
 * finished with 3 episodes.
 */
class MalAnimeFactsTest {

    private lateinit var originalSources: (Long) -> List<Lookup>
    private val ran = mutableListOf<String>()

    @Before
    fun setUp() {
        originalSources = MalAnimeFacts.sources
    }

    @After
    fun tearDown() {
        MalAnimeFacts.sources = originalSources
    }

    private fun utc(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day)
        }.timeInMillis

    /** What AniList returns for 213732 today. */
    private val staleAniList = JikanMediaDetails(
        malId = 64530L,
        aniListId = 213732L,
        title = "Mujikaku na Osananajimi to Kyoumi Honi de Yatte Mitara THE ANIMATION",
        posterUrl = "https://s4.anilist.co/cover/bx213732.jpg",
        totalEpisodes = null,
        airedStartDate = utc(2026, 9, 25),
        airedEndDate = null,
        isAiring = true,
        nextAiringEpoch = null,
        externalScore = 6.9f,
        externalScoreSource = ExternalSources.ANILIST,
        type = "OVA",
        sourceProvider = ExternalSources.ANILIST,
        isAdult = true
    )

    /** What MAL says about 64530. */
    private val malFinished = JikanMediaDetails(
        malId = 64530L,
        title = "Mujikaku na Osananajimi to Kyoumi Honi de Yattemitara The Animation",
        totalEpisodes = 3,
        airedStartDate = utc(2026, 9, 25),
        airedEndDate = utc(2026, 10, 30),
        isAiring = false,
        type = "OVA",
        sourceProvider = ExternalSources.MAL,
        isAdult = true
    )

    private fun source(name: String, result: Result<JikanMediaDetails>) = Lookup(name) {
        ran += name
        result
    }

    private fun useSources(vararg lookups: Lookup) {
        MalAnimeFacts.sources = { lookups.toList() }
    }

    // needsMalCheck

    @Test
    fun `a releasing AniList record with no episode count or schedule is checked`() {
        assertTrue(MalAnimeFacts.needsMalCheck(staleAniList))
    }

    @Test
    fun `a complete finished AniList record is not checked`() {
        val complete = staleAniList.copy(totalEpisodes = 12, isAiring = false, airedEndDate = utc(2026, 12, 1))
        assertFalse(MalAnimeFacts.needsMalCheck(complete))
    }

    @Test
    fun `an AniList show airing on a schedule is not checked`() {
        val scheduled = staleAniList.copy(totalEpisodes = 12, nextAiringEpoch = utc(2026, 12, 14))
        assertFalse(MalAnimeFacts.needsMalCheck(scheduled))
    }

    @Test
    fun `a finished AniList record with no end date is checked`() {
        val noEnd = staleAniList.copy(totalEpisodes = 3, isAiring = false)
        assertTrue(MalAnimeFacts.needsMalCheck(noEnd))
    }

    @Test
    fun `MAL's own records and records without a MAL id are not checked`() {
        assertFalse(MalAnimeFacts.needsMalCheck(staleAniList.copy(sourceProvider = ExternalSources.MAL)))
        assertFalse(MalAnimeFacts.needsMalCheck(staleAniList.copy(malId = null)))
        assertFalse(MalAnimeFacts.needsMalCheck(staleAniList.copy(malId = 0L)))
    }

    // overlay

    @Test
    fun `MAL's status, episodes and dates replace AniList's`() {
        val merged = MalAnimeFacts.overlay(staleAniList, malFinished)
        assertEquals(false, merged.isAiring)
        assertEquals(3, merged.totalEpisodes)
        assertEquals(3, merged.airedEpisodes)
        assertEquals(utc(2026, 9, 25), merged.airedStartDate)
        assertEquals(utc(2026, 10, 30), merged.airedEndDate)
        assertNull(merged.nextAiringEpoch)
        assertEquals(true, merged.isAdult)
    }

    @Test
    fun `AniList keeps its score, poster, title and ids`() {
        val merged = MalAnimeFacts.overlay(staleAniList, malFinished)
        assertEquals(6.9f, merged.externalScore)
        assertEquals(ExternalSources.ANILIST, merged.externalScoreSource)
        assertEquals(staleAniList.posterUrl, merged.posterUrl)
        assertEquals(staleAniList.title, merged.title)
        assertEquals(213732L, merged.aniListId)
        assertEquals(64530L, merged.malId)
        assertEquals(ExternalSources.ANILIST, merged.sourceProvider)
    }

    @Test
    fun `a show MAL lists as airing takes MAL's broadcast and next airing time`() {
        val malAiring = malFinished.copy(
            totalEpisodes = null,
            airedEndDate = null,
            isAiring = true,
            broadcastTime = "Sundays at 23:00 (JST)",
            nextAiringEpoch = utc(2026, 12, 13),
            airedEpisodes = 10
        )
        val merged = MalAnimeFacts.overlay(staleAniList, malAiring)
        assertEquals(true, merged.isAiring)
        assertEquals("Sundays at 23:00 (JST)", merged.broadcastTime)
        assertEquals(utc(2026, 12, 13), merged.nextAiringEpoch)
        assertEquals(10, merged.airedEpisodes)
        assertNull(merged.totalEpisodes)
    }

    @Test
    fun `an adult flag from either side is kept`() {
        val merged = MalAnimeFacts.overlay(staleAniList.copy(isAdult = false), malFinished.copy(isAdult = true))
        assertEquals(true, merged.isAdult)
        val kept = MalAnimeFacts.overlay(staleAniList.copy(isAdult = true), malFinished.copy(isAdult = false))
        assertEquals(true, kept.isAdult)
    }

    // enrichAnime

    @Test
    fun `the MAL page is used when the MAL API cannot answer`() {
        useSources(
            source("MAL API", Result.failure(IllegalStateException("No MAL client ID in this build"))),
            source("MAL page", Result.success(malFinished))
        )
        val enriched = MalAnimeFacts.enrichAnime(staleAniList)
        assertEquals(listOf("MAL API", "MAL page"), ran)
        assertEquals(3, enriched.totalEpisodes)
        assertEquals(false, enriched.isAiring)
    }

    @Test
    fun `the MAL page is not fetched when the MAL API answers`() {
        useSources(
            source("MAL API", Result.success(malFinished)),
            source("MAL page", Result.success(malFinished))
        )
        MalAnimeFacts.enrichAnime(staleAniList)
        assertEquals(listOf("MAL API"), ran)
    }

    @Test
    fun `when every MAL source fails the AniList record is returned as it was`() {
        useSources(
            source("MAL API", Result.failure(Exception("HTTP 500"))),
            source("MAL page", Result.failure(Exception("timeout")))
        )
        assertSame(staleAniList, MalAnimeFacts.enrichAnime(staleAniList))
    }

    @Test
    fun `a MAL record with neither status nor episode count is not an answer`() {
        val titleOnly = JikanMediaDetails(malId = 64530L, title = "Mujikaku", sourceProvider = ExternalSources.MAL)
        useSources(
            source("MAL API", Result.success(titleOnly)),
            source("MAL page", Result.success(malFinished))
        )
        val enriched = MalAnimeFacts.enrichAnime(staleAniList)
        assertEquals(listOf("MAL API", "MAL page"), ran)
        assertEquals(3, enriched.totalEpisodes)
    }

    @Test
    fun `a record that needs no check sends no request`() {
        useSources(source("MAL API", Result.success(malFinished)))
        val complete = staleAniList.copy(totalEpisodes = 12, isAiring = false, airedEndDate = utc(2026, 12, 1))
        assertSame(complete, MalAnimeFacts.enrichAnime(complete))
        assertTrue(ran.isEmpty())
    }

    @Test
    fun `MAL is asked for the record's own MAL id`() {
        var askedFor: Long? = null
        MalAnimeFacts.sources = { malId ->
            askedFor = malId
            listOf(source("MAL API", Result.success(malFinished)))
        }
        MalAnimeFacts.enrichAnime(staleAniList)
        assertEquals(64530L, askedFor)
    }

    @Test
    fun `MAL pages are fetched at most once a second`() {
        assertTrue(HostRateLimiter.minIntervalForHost("myanimelist.net") >= 1000L)
    }

    // End to end, as a library entry: the entry on the phone, refreshed and synced.

    private val entryOnPhone = MediaEntry(
        id = 7L,
        title = "Mujikaku na Osananajimi to Kyoumi Honi de Yatte Mitara THE ANIMATION",
        mediaType = MediaType.ANIME,
        status = MediaStatus.PLAN_TO_WATCH,
        externalId = "213732",
        externalSource = ExternalSources.ANILIST,
        isAiring = true,
        totalEpisodes = 0,
        airedStartDate = utc(2026, 9, 25),
        externalScore = 6.9f,
        externalScoreSource = ExternalSources.ANILIST,
        isAdult = true
    )

    @Test
    fun `a refreshed entry shows MAL's 3 episodes, finished, with its end date`() {
        useSources(source("MAL page", Result.success(malFinished)))
        val details = MalAnimeFacts.enrichAnime(staleAniList)

        for (forceRefresh in listOf(true, false)) {
            val (updated, changed) = JikanSyncManager.applyJikanMetadataToFresh(
                latest = entryOnPhone,
                details = details,
                forceRefresh = forceRefresh
            )
            assertTrue(changed)
            assertEquals(3, updated.totalEpisodes)
            assertFalse(updated.isAiring)
            assertEquals(utc(2026, 9, 25), updated.airedStartDate)
            assertEquals(utc(2026, 10, 30), updated.airedEndDate)
            assertNull(updated.nextAiringEpoch)
        }
    }
}
