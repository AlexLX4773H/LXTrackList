package com.lx.tracklist.data.remote

import com.google.gson.JsonParser
import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.RelatedMediaItem
import com.lx.tracklist.data.repository.MediaRepository
import com.lx.tracklist.ui.detail.formatRelatedRelationshipChip
import com.lx.tracklist.ui.detail.formatRelatedUnitsInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class Par07RelatedItemsTest {

    @Test
    fun `parseAniListRelations maps KR to MANHWA and NOVEL to BOOK Light Novel`() {
        val json = """
            {
              "relations": {
                "edges": [
                  {
                    "relationType": "SEQUEL",
                    "node": {
                      "id": 1001,
                      "idMal": 2001,
                      "type": "MANGA",
                      "format": "MANGA",
                      "countryOfOrigin": "KR",
                      "title": { "english": "Solo Leveling: Ragnarok" }
                    }
                  },
                  {
                    "relationType": "ADAPTATION",
                    "node": {
                      "id": 1002,
                      "idMal": 2002,
                      "type": "MANGA",
                      "format": "NOVEL",
                      "countryOfOrigin": "JP",
                      "title": { "english": "Frieren Light Novel" }
                    }
                  },
                  {
                    "relationType": "ALTERNATIVE",
                    "node": {
                      "id": 1003,
                      "idMal": null,
                      "type": "ANIME",
                      "format": "TV",
                      "countryOfOrigin": "JP",
                      "title": { "english": "Frieren Alt" }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val relations = JikanApiClient.parseAniListRelations(JsonParser.parseString(json).asJsonObject)
        assertEquals(3, relations.size)

        val krSequel = relations[0]
        assertEquals(MediaType.MANHWA, krSequel.mediaType)
        assertNull(krSequel.subCategory)
        assertEquals("Sequel", krSequel.relationship)

        val novelAdaptation = relations[1]
        assertEquals(MediaType.BOOK, novelAdaptation.mediaType)
        assertEquals("Light Novel", novelAdaptation.subCategory)
        assertTrue(novelAdaptation.isLightNovelRelation())

        val altVersion = relations[2]
        assertEquals(MediaType.ANIME, altVersion.mediaType)
        assertEquals("Alternative Version", altVersion.relationship)

        val dao = Proxy.newProxyInstance(
            MediaEntryDao::class.java.classLoader,
            arrayOf(MediaEntryDao::class.java)
        ) { _, method, _ ->
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                List::class.java -> emptyList<Any>()
                else -> null
            }
        } as MediaEntryDao
        val repo = MediaRepository(dao = dao, userProfileDao = null)
        val builtLn = repo.buildAnimeMangaRelatedMediaEntry(
            userId = 1L,
            item = novelAdaptation,
            details = JikanMediaDetails(
                malId = 2002L,
                title = "Frieren Light Novel",
                externalScore = 8.4f,
                sourceProvider = ExternalSources.ANILIST,
                totalChapters = 18
            ),
            status = MediaStatus.PLAN_TO_WATCH
        )
        assertEquals(MediaType.BOOK, builtLn.mediaType)
        assertEquals("Light Novel", builtLn.subCategory)
        assertEquals(18, builtLn.totalChapters)
    }

    @Test
    fun `related sheet units and relationship labels use consistent formatters and Title Case`() {
        assertEquals("320 Pages", formatRelatedUnitsInfo(MediaType.BOOK, isLightNovel = false, totalUnits = 320, totalVolumes = null, durationMinutes = null))
        assertEquals("12 Chapters • 3 Volumes", formatRelatedUnitsInfo(MediaType.BOOK, isLightNovel = true, totalUnits = 12, totalVolumes = 3, durationMinutes = null))
        assertEquals("3:05", formatRelatedUnitsInfo(MediaType.MUSIC, isLightNovel = false, totalUnits = null, totalVolumes = null, durationMinutes = 185))
        assertEquals("Avg 100%: 1.8 days", formatRelatedUnitsInfo(MediaType.GAME, isLightNovel = false, totalUnits = null, totalVolumes = null, durationMinutes = 2520))
        assertEquals("Avg 100%: 12h 30m", formatRelatedUnitsInfo(MediaType.GAME, isLightNovel = false, totalUnits = null, totalVolumes = null, durationMinutes = 750))
        assertEquals("24 Episodes • 24 min/ep", formatRelatedUnitsInfo(MediaType.SHOW, isLightNovel = false, totalUnits = 24, totalVolumes = null, durationMinutes = 24))
        assertEquals("2h 10m", formatRelatedUnitsInfo(MediaType.MOVIE, isLightNovel = false, totalUnits = null, totalVolumes = null, durationMinutes = 130))

        assertEquals("Alternative Version", formatRelatedRelationshipChip("Alternative"))
        assertEquals("Alternative Version", formatRelatedRelationshipChip("ALT VERSION"))
        assertEquals("Parent Story", formatRelatedRelationshipChip("PARENT"))
        assertEquals("Part of Series", formatRelatedRelationshipChip("Part of Series"))
    }
}
