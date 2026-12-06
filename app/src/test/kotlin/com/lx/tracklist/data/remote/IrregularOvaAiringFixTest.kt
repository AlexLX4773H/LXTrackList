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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Calendar
import java.util.TimeZone

class IrregularOvaAiringFixTest {

    private val gson = Gson()

    private fun oct2016Epoch(): Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(2016, Calendar.OCTOBER, 7, 0, 0, 0)
    }.timeInMillis

    @Test
    fun `parseAniListMedia does not invent airedEpisodes or schedule for unscheduled OVA`() {
        val json = """
            {
              "id": 21828,
              "idMal": 32587,
              "title": { "romaji": "Shoujo Ramune" },
              "format": "OVA",
              "status": "RELEASING",
              "episodes": null,
              "nextAiringEpisode": null,
              "startDate": { "year": 2016, "month": 10, "day": 7 },
              "isAdult": true
            }
        """.trimIndent()

        val details = JikanApiClient.parseAniListMedia(gson.fromJson(json, JsonObject::class.java), 32587L)

        assertEquals(true, details.isAiring)
        assertNull(details.totalEpisodes)
        assertNull(details.airedEpisodes)
        assertNull(details.nextAiringEpoch)
        assertNull(details.broadcastTime)
    }

    @Test
    fun `parseAniListMedia still uses authoritative nextAiringEpisode when episodes is null`() {
        val futureSec = (System.currentTimeMillis() / 1000L) + 3L * 24 * 60 * 60
        val json = """
            {
              "id": 21,
              "idMal": 21,
              "title": { "romaji": "One Piece" },
              "format": "TV",
              "status": "RELEASING",
              "episodes": null,
              "nextAiringEpisode": { "episode": 1121, "airingAt": $futureSec },
              "startDate": { "year": 1999, "month": 10, "day": 20 }
            }
        """.trimIndent()

        val details = JikanApiClient.parseAniListMedia(gson.fromJson(json, JsonObject::class.java), 21L)

        assertEquals(1120, details.airedEpisodes)
        assertEquals(futureSec * 1000L, details.nextAiringEpoch)
        assertNotNull(details.broadcastTime)
    }

    @Test
    fun `parseAniListMedia projects weekly TV anime when totalEpisodes is known`() {
        val threeWeeksAgo = LocalDate.now(ZoneOffset.UTC).minusDays(21)
        val json = """
            {
              "id": 99999,
              "idMal": 99999,
              "title": { "romaji": "Seasonal TV Anime" },
              "format": "TV",
              "status": "RELEASING",
              "episodes": 12,
              "nextAiringEpisode": null,
              "startDate": {
                "year": ${threeWeeksAgo.year},
                "month": ${threeWeeksAgo.monthValue},
                "day": ${threeWeeksAgo.dayOfMonth}
              }
            }
        """.trimIndent()

        val details = JikanApiClient.parseAniListMedia(gson.fromJson(json, JsonObject::class.java), 99999L)

        assertNotNull(details.airedEpisodes)
        assertTrue("Expected ~4 aired episodes, got ${details.airedEpisodes}", details.airedEpisodes!! in 3..5)
    }

    @Test
    fun `parseJikanData does not project episodes or Friday countdown for unscheduled OVA`() {
        val json = """
            {
              "mal_id": 32587,
              "title": "Shoujo Ramune",
              "type": "OVA",
              "airing": true,
              "status": "Currently Airing",
              "episodes": null,
              "aired": { "from": "2016-10-07T00:00:00+00:00", "to": null },
              "broadcast": { "string": "Unknown", "day": null, "time": null, "timezone": null }
            }
        """.trimIndent()

        val details = JikanApiClient.parseJikanData(gson.fromJson(json, JsonObject::class.java), 32587L)

        assertEquals(true, details.isAiring)
        assertNull(details.airedEpisodes)
        assertNull(details.broadcastTime)
        assertNull(details.nextAiringEpoch)
    }

    @Test
    fun `parseJikanData still computes airedEpisodes and broadcast schedule for weekly TV anime`() {
        val threeWeeksAgoIso = Instant.ofEpochMilli(System.currentTimeMillis() - 21L * 24 * 60 * 60 * 1000L).toString()
        val json = """
            {
              "mal_id": 88888,
              "title": "Weekly TV Show",
              "type": "TV",
              "airing": true,
              "status": "Currently Airing",
              "episodes": 12,
              "aired": { "from": "$threeWeeksAgoIso", "to": null },
              "broadcast": { "string": "Sundays at 00:00 (JST)" }
            }
        """.trimIndent()

        val details = JikanApiClient.parseJikanData(gson.fromJson(json, JsonObject::class.java), 88888L)

        assertEquals(4, details.airedEpisodes)
        assertEquals("Sundays at 00:00 (JST)", details.broadcastTime)
        assertNotNull(details.nextAiringEpoch)
    }

    @Test
    fun `MediaEntry preserves manual airedEpisodes and omits fake weekday countdown on unscheduled OVA`() {
        val start2016 = oct2016Epoch()
        val now2026 = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, Calendar.DECEMBER, 6, 8, 30, 0)
        }.timeInMillis

        val initialOva = MediaEntry(
            id = 1L,
            title = "Shoujo Ramune",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            isAiring = true,
            totalEpisodes = 0,
            airedEpisodes = 0,
            airedStartDate = start2016,
            broadcastTime = null,
            nextAiringEpoch = null
        )

        assertEquals(0, initialOva.getEffectiveAiredEpisodes(now = now2026))
        assertNull(initialOva.getComputedNextAiringEpoch())

        // User edits airedEpisodes to 8 in Add/Edit screen
        val editedUnknownTotal = initialOva.copy(airedEpisodes = 8)
        assertEquals(8, editedUnknownTotal.getEffectiveAiredEpisodes(now = now2026))
        assertNull(editedUnknownTotal.getComputedNextAiringEpoch())

        // Even if the user also sets a planned totalEpisodes = 12, a multi-year unscheduled OVA stays at 8
        val editedKnownTotal = initialOva.copy(airedEpisodes = 8, totalEpisodes = 12)
        assertEquals(8, editedKnownTotal.getEffectiveAiredEpisodes(now = now2026))
    }

    @Test
    fun `JikanSyncManager preserves manual airedEpisodes 8 and heals legacy 531 estimate on refresh`() {
        val start2016 = oct2016Epoch()
        val now2026 = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, Calendar.DECEMBER, 6, 8, 30, 0)
        }.timeInMillis
        val expectedLegacyWeeks = ((now2026 - start2016) / MediaEntry.WEEKLY_INTERVAL_MS).toInt() + 1
        assertEquals(531, expectedLegacyWeeks)

        val aniListOvaDetails = JikanMediaDetails(
            malId = 32587L,
            aniListId = 21828L,
            title = "Shoujo Ramune",
            type = "OVA",
            isAiring = true,
            totalEpisodes = null,
            airedEpisodes = null,
            airedStartDate = start2016,
            broadcastTime = null,
            nextAiringEpoch = null,
            sourceProvider = ExternalSources.ANILIST
        )

        // 1. User-edited count (8) survives forceRefresh and periodic sync
        val userEditedEntry = MediaEntry(
            id = 10L,
            title = "Shoujo Ramune",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            externalId = "32587",
            externalSource = ExternalSources.MAL,
            isAiring = true,
            totalEpisodes = 0,
            airedEpisodes = 8,
            airedStartDate = start2016
        )
        val (afterRefreshEdited, _) = JikanSyncManager.applyJikanMetadataToFresh(
            latest = userEditedEntry,
            details = aniListOvaDetails,
            forceRefresh = true,
            now = now2026
        )
        assertEquals(8, afterRefreshEdited.airedEpisodes)
        assertNull(afterRefreshEdited.nextAiringEpoch)

        // 2. Legacy corrupted row (531 + bogus nextAiringEpoch without broadcastTime) heals back to 0 / null
        val corruptedEntry = userEditedEntry.copy(
            airedEpisodes = 531,
            broadcastTime = null,
            nextAiringEpoch = now2026 + 5L * 24 * 60 * 60 * 1000L
        )
        val (healed, hasChanges) = JikanSyncManager.applyJikanMetadataToFresh(
            latest = corruptedEntry,
            details = aniListOvaDetails,
            forceRefresh = true,
            now = now2026
        )
        assertTrue(hasChanges)
        assertEquals(0, healed.airedEpisodes)
        assertNull(healed.nextAiringEpoch)
    }

    @Test
    fun `JikanSyncManager clears stale schedule when airing anime finishes`() {
        val airingBefore = MediaEntry(
            id = 20L,
            title = "Seasonal Anime",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            externalId = "12345",
            externalSource = ExternalSources.MAL,
            isAiring = true,
            totalEpisodes = 12,
            airedEpisodes = 11,
            broadcastTime = "Sundays at 00:00 (JST)",
            nextAiringEpoch = 1_900_000_000_000L
        )
        val finishedDetails = JikanMediaDetails(
            malId = 12345L,
            title = "Seasonal Anime",
            type = "TV",
            isAiring = false,
            totalEpisodes = 12,
            airedEpisodes = null,
            broadcastTime = null,
            nextAiringEpoch = null
        )

        val (updated, hasChanges) = JikanSyncManager.applyJikanMetadataToFresh(
            latest = airingBefore,
            details = finishedDetails,
            forceRefresh = false,
            now = 1_800_000_000_000L
        )

        assertTrue(hasChanges)
        assertEquals(false, updated.isAiring)
        assertNull(updated.broadcastTime)
        assertNull(updated.nextAiringEpoch)
    }
}
