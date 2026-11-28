package com.lx.tracklist.data.remote

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class Job10TvAiredAndScheduleTest {

    private val gson = Gson()

    @Test
    fun `JOB-10 parseTvDetails sums prior seasons with last_episode_to_air and parses next_episode_to_air`() {
        val futureDate = LocalDate.now(ZoneOffset.UTC).plusDays(5)
        val futureDateStr = futureDate.toString()
        val expectedEpoch = futureDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        val json = """
            {
              "id": 95396,
              "name": "Multi-Season Show",
              "status": "Returning Series",
              "number_of_seasons": 3,
              "number_of_episodes": 32,
              "first_air_date": "2022-02-18",
              "seasons": [
                { "season_number": 0, "episode_count": 2 },
                { "season_number": 1, "episode_count": 10 },
                { "season_number": 2, "episode_count": 12 },
                { "season_number": 3, "episode_count": 10 }
              ],
              "last_episode_to_air": {
                "season_number": 3,
                "episode_number": 4,
                "air_date": "2026-11-20"
              },
              "next_episode_to_air": {
                "season_number": 3,
                "episode_number": 5,
                "air_date": "$futureDateStr",
                "runtime": 48
              }
            }
        """.trimIndent()

        val details = TmdbApiClient.parseTvDetails(gson.fromJson(json, JsonObject::class.java), 95396L)

        assertEquals(26, details.airedEpisodes)
        assertEquals(expectedEpoch, details.nextAiringEpoch)
        assertEquals(48, details.durationMinutes)
        assertEquals(true, details.isAiring)

        val baseShow = MediaEntry(
            id = 55L,
            title = "Multi-Season Show",
            mediaType = MediaType.SHOW,
            status = MediaStatus.WATCHING,
            externalId = "95396",
            externalSource = ExternalSources.TMDB
        )
        val (synced, hasChanges) = TmdbSyncManager.applyTmdbMetadataToFresh(
            latest = baseShow,
            details = details,
            forceRefresh = false
        )

        assertTrue(hasChanges)
        assertEquals(26, synced.airedEpisodes)
        assertEquals(expectedEpoch, synced.nextAiringEpoch)
        assertEquals(expectedEpoch, synced.getComputedNextAiringEpoch())
        val scheduleText = synced.formatAiringSchedule(short = true)
        assertNotNull(scheduleText)
    }

    @Test
    fun `JOB-10 finished show clears stale nextAiringEpoch`() {
        val showBefore = MediaEntry(
            id = 56L,
            title = "Completed Show",
            mediaType = MediaType.SHOW,
            status = MediaStatus.WATCHING,
            externalId = "100",
            externalSource = ExternalSources.TMDB,
            isAiring = true,
            airedEpisodes = 23,
            nextAiringEpoch = 1_900_000_000_000L
        )
        val finishedDetails = TmdbMediaDetails(
            tmdbId = 100L,
            title = "Completed Show",
            posterUrl = null,
            isAiring = false,
            airedEpisodes = 24,
            nextAiringEpoch = null
        )

        val (synced, hasChanges) = TmdbSyncManager.applyTmdbMetadataToFresh(
            latest = showBefore,
            details = finishedDetails,
            forceRefresh = false
        )

        assertTrue(hasChanges)
        assertEquals(false, synced.isAiring)
        assertEquals(24, synced.airedEpisodes)
        assertNull(synced.nextAiringEpoch)
    }
}
