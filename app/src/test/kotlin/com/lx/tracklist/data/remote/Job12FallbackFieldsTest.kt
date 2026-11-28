package com.lx.tracklist.data.remote

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lx.tracklist.data.importer.TachiyomiImporter
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/**
 * Regression tests for JOB-12 low-quality fallback fixes across Kitsu, MangaDex,
 * TachiyomiImporter, and TMDB.
 */
class Job12FallbackFieldsTest {

    @Test
    fun kitsuDoesNotPutSubtypeIntoTagsAndUsesCategoriesWhenProvided() {
        val withoutCategories = JsonParser.parseString(
            """
            {
              "id": "42",
              "type": "anime",
              "attributes": {
                "canonicalTitle": "Cowboy Bebop",
                "subtype": "TV",
                "averageRating": "82.5"
              }
            }
            """.trimIndent()
        ).asJsonObject
        val noCatParsed = KitsuApiClient.parseKitsuItem(withoutCategories, isAnime = true)
        assertNotNull(noCatParsed)
        assertEquals("TV", noCatParsed!!.type)
        assertNull(noCatParsed.tags)

        val withCategories = JsonParser.parseString(
            """
            {
              "id": "42",
              "type": "anime",
              "attributes": {
                "canonicalTitle": "Cowboy Bebop",
                "subtype": "TV"
              },
              "relationships": {
                "categories": {
                  "data": [
                    {"type": "categories", "id": "1"},
                    {"type": "categories", "id": "2"}
                  ]
                }
              }
            }
            """.trimIndent()
        ).asJsonObject
        val catParsed = KitsuApiClient.parseKitsuItem(
            withCategories,
            isAnime = true,
            includedCategoriesById = mapOf("1" to "Sci-Fi", "2" to "Action")
        )
        assertNotNull(catParsed)
        assertEquals("Sci-Fi, Action", catParsed!!.tags)
    }

    @Test
    fun mangadexNeverFallsBackToCreatedAtWhenYearMissing() {
        val origClient = MangaDexApiClient.okHttpClient
        try {
            val payload = """
                {
                  "result": "ok",
                  "data": {
                    "id": "11111111-1111-1111-1111-111111111111",
                    "type": "manga",
                    "attributes": {
                      "title": {"en": "Undated Entry"},
                      "originalLanguage": "ja",
                      "status": "ongoing",
                      "createdAt": "2020-05-12T10:00:00+00:00",
                      "tags": []
                    },
                    "relationships": []
                  }
                }
            """.trimIndent()
            MangaDexApiClient.okHttpClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(payload.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            val res = MangaDexApiClient.fetchMangaDetails("11111111-1111-1111-1111-111111111111")
            assertTrue(res.isSuccess)
            assertNull(res.getOrThrow().airedStartDate)
        } finally {
            MangaDexApiClient.okHttpClient = origClient
        }
    }

    @Test
    fun tachiyomiImporterSetsCreatorFromAuthorAndArtist() {
        val jsonBackup = mapOf(
            "backupManga" to listOf(
                mapOf(
                    "source" to 1L,
                    "url" to "/manga/solo-leveling",
                    "title" to "Solo Leveling",
                    "author" to "Chugong",
                    "artist" to "DUBU",
                    "description" to "Hunter dungeon story.",
                    "genre" to listOf("Action", "Fantasy")
                )
            )
        )
        val rawBytes = GsonBuilder().create().toJson(jsonBackup).toByteArray(Charsets.UTF_8)
        val gzOut = ByteArrayOutputStream().apply {
            GZIPOutputStream(this).use { it.write(rawBytes) }
        }.toByteArray()

        val imported = TachiyomiImporter.parse(ByteArrayInputStream(gzOut))
        assertEquals(1, imported.size)
        assertEquals("Chugong, DUBU", imported.first().creator)
        assertTrue(imported.first().description?.contains("Author: Chugong") == true)
    }

    @Test
    fun tmdbMovieSetsCollectionSeriesNumberAndLabelsNonCollectionRecommendationsAsRecommended() {
        val movieJson = JsonParser.parseString(
            """
            {
              "id": 157336,
              "title": "Dune: Part Two",
              "release_date": "2024-02-27",
              "vote_average": 8.2,
              "belongs_to_collection": {
                "id": 726871,
                "name": "Dune Collection"
              },
              "collection": {
                "parts": [
                  {"id": 999999, "title": "Dune: Part Three", "release_date": ""},
                  {"id": 157336, "title": "Dune: Part Two", "release_date": "2024-02-27", "vote_average": 8.2},
                  {"id": 438631, "title": "Dune", "release_date": "2021-09-15", "vote_average": 7.8}
                ]
              },
              "recommendations": {
                "results": [
                  {
                    "id": 27205,
                    "title": "Inception",
                    "release_date": "2010-07-16",
                    "vote_average": 8.4
                  },
                  {
                    "id": 335984,
                    "title": "Blade Runner 2049",
                    "release_date": "2017-10-04",
                    "vote_average": 7.6
                  }
                ]
              }
            }
            """.trimIndent()
        ).asJsonObject

        val details = TmdbApiClient.parseMovieDetails(movieJson, 157336L)
        assertEquals("Dune Collection", details.movieSeriesName)
        assertEquals(2, details.movieSeriesNumber)

        val related = details.relatedItems.orEmpty()
        val dune1 = related.firstOrNull { it.externalId == "438631" }
        assertNotNull(dune1)
        assertEquals("Prequel", dune1!!.relationship)

        val inception = related.firstOrNull { it.externalId == "27205" }
        assertNotNull(inception)
        assertEquals("Recommended", inception!!.relationship)

        val br2049 = related.firstOrNull { it.externalId == "335984" }
        assertNotNull(br2049)
        assertEquals("Recommended", br2049!!.relationship)
    }
}
