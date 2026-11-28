package com.lx.tracklist.data.remote

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.search.OriginalLanguageRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Job09LanguageNormalizationTest {

    private val gson = Gson()

    @Test
    fun `JOB-09 JikanApiClient parseJikanData does not guess language from media type`() {
        val animeObj = gson.fromJson(
            """
            {
              "mal_id": 52991,
              "title": "Sousou no Frieren",
              "type": "TV",
              "episodes": 28
            }
            """.trimIndent(),
            JsonObject::class.java
        )
        val manhwaObj = gson.fromJson(
            """
            {
              "mal_id": 121496,
              "title": "Solo Leveling",
              "type": "Manhwa",
              "chapters": 179
            }
            """.trimIndent(),
            JsonObject::class.java
        )

        val parsedAnime = JikanApiClient.parseJikanData(animeObj, fallbackMalId = 52991L)
        val parsedManhwa = JikanApiClient.parseJikanData(manhwaObj, fallbackMalId = 121496L)

        assertNull("Jikan anime must not guess 'ja' from media type", parsedAnime.originalLanguage)
        assertNull("Jikan manhwa must not guess 'ko' from media type", parsedManhwa.originalLanguage)
    }

    @Test
    fun `JOB-09 JikanApiClient parseAniListMedia maps countryOfOrigin without guessing when missing`() {
        val withCountry = gson.fromJson(
            """
            {
              "id": 154587,
              "idMal": 52991,
              "format": "TV",
              "countryOfOrigin": "CN",
              "title": { "romaji": "Link Click" }
            }
            """.trimIndent(),
            JsonObject::class.java
        )
        val withoutCountry = gson.fromJson(
            """
            {
              "id": 999999,
              "format": "MANGA",
              "title": { "romaji": "Unknown Origin" }
            }
            """.trimIndent(),
            JsonObject::class.java
        )

        assertEquals("zh", JikanApiClient.parseAniListMedia(withCountry, null).originalLanguage)
        assertNull(JikanApiClient.parseAniListMedia(withoutCountry, null).originalLanguage)
    }

    @Test
    fun `JOB-09 OpenLibraryBook normalizes eng to en and sync preserves user-set language`() {
        val openLibraryBook = OpenLibraryApiClient.parseSearchDoc(
            gson.fromJson(
                """
                {
                  "key": "/works/OL123W",
                  "title": "Project Hail Mary",
                  "author_name": ["Andy Weir"],
                  "language": ["eng"]
                }
                """.trimIndent(),
                JsonObject::class.java
            )
        )!!
        assertEquals("en", openLibraryBook.language)

        // Blank entry receives normalized ISO 639-1 language
        val blankEntry = MediaEntry(
            id = 1L,
            title = "Project Hail Mary",
            mediaType = MediaType.BOOK,
            status = MediaStatus.WATCHING,
            externalId = "OL123W",
            externalSource = ExternalSources.OPEN_LIBRARY,
            originalLanguage = null
        )
        val (filled, _) = BookSyncManager.applyBookMetadataToFresh(
            latest = blankEntry,
            bookDetails = openLibraryBook.copy(language = "eng"),
            forceRefresh = false
        )
        assertEquals("en", filled.originalLanguage)

        // User-set language ("fr") survives Fetch Missing across Jikan, TMDB, Books
        val userLangJikan = MediaEntry(
            id = 2L,
            title = "Wakfu",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            externalId = "100",
            externalSource = ExternalSources.MAL,
            originalLanguage = "fr"
        )
        val (afterJikan, _) = JikanSyncManager.applyJikanMetadataToFresh(
            latest = userLangJikan,
            details = JikanMediaDetails(malId = 100L, title = "Wakfu", originalLanguage = "ja"),
            forceRefresh = false
        )
        assertEquals("fr", afterJikan.originalLanguage)

        val userLangTmdb = MediaEntry(
            id = 3L,
            title = "Dark",
            mediaType = MediaType.SHOW,
            status = MediaStatus.COMPLETED,
            externalId = "70523",
            externalSource = ExternalSources.TMDB,
            originalLanguage = "fr"
        )
        val (afterTmdb, _) = TmdbSyncManager.applyTmdbMetadataToFresh(
            latest = userLangTmdb,
            details = TmdbMediaDetails(tmdbId = 70523L, title = "Dark", posterUrl = null, originalLanguage = "de"),
            forceRefresh = false
        )
        assertEquals("fr", afterTmdb.originalLanguage)

        // resolveFillIfBlank normalizes ISO 639-2/BCP-47 when blank and keeps user value when non-blank
        assertEquals("en", OriginalLanguageRegistry.resolveFillIfBlank(null, "en-US"))
        assertEquals("ko", OriginalLanguageRegistry.resolveFillIfBlank("   ", "kor"))
        assertEquals("fr", OriginalLanguageRegistry.resolveFillIfBlank("fr", "jpn"))
    }
}
