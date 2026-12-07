package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class Job13LookupAndConfidenceTest {

    private lateinit var origJikanClient: OkHttpClient
    private lateinit var origJikanPageClient: OkHttpClient
    private lateinit var origMangaDexClient: OkHttpClient
    private lateinit var origKitsuClient: OkHttpClient

    @Before
    fun setUp() {
        origJikanClient = JikanApiClient.searchOkHttpClient
        origJikanPageClient = JikanApiClient.okHttpClient
        origMangaDexClient = MangaDexApiClient.okHttpClient
        origKitsuClient = KitsuApiClient.okHttpClient
    }

    @After
    fun tearDown() {
        JikanApiClient.searchOkHttpClient = origJikanClient
        JikanApiClient.okHttpClient = origJikanPageClient
        MangaDexApiClient.okHttpClient = origMangaDexClient
        KitsuApiClient.okHttpClient = origKitsuClient
    }

    @Test
    fun `stored ID lookup runs first regardless of manhwa type`() {
        val malManhwa = MediaEntry(
            title = "Solo Leveling",
            mediaType = MediaType.MANHWA,
            status = MediaStatus.WATCHING,
            externalSource = "MAL",
            externalId = "121496"
        )
        val aniManhwa = malManhwa.copy(externalSource = "AniList", externalId = "105398")
        val kitsuManga = malManhwa.copy(mediaType = MediaType.MANGA, externalSource = "Kitsu", externalId = "41370")
        val mdManhwa = malManhwa.copy(externalSource = "MangaDex", externalId = "32d76d19-8a05-4db0-9fc2-e0b0648fe9d0")
        val unlinked = malManhwa.copy(externalSource = null, externalId = null)

        assertEquals(
            JikanSyncManager.JikanLookupPlan(JikanSyncManager.JikanLookupKind.MAL_ID, "121496"),
            JikanSyncManager.resolveStoredLookupPlan(malManhwa)
        )
        assertEquals(
            JikanSyncManager.JikanLookupPlan(JikanSyncManager.JikanLookupKind.ANILIST_ID, "105398"),
            JikanSyncManager.resolveStoredLookupPlan(aniManhwa)
        )
        assertEquals(
            JikanSyncManager.JikanLookupPlan(JikanSyncManager.JikanLookupKind.KITSU_ID, "41370"),
            JikanSyncManager.resolveStoredLookupPlan(kitsuManga)
        )
        assertEquals(
            JikanSyncManager.JikanLookupPlan(JikanSyncManager.JikanLookupKind.MANGADEX_ID, "32d76d19-8a05-4db0-9fc2-e0b0648fe9d0"),
            JikanSyncManager.resolveStoredLookupPlan(mdManhwa)
        )
        assertEquals(
            JikanSyncManager.JikanLookupPlan(JikanSyncManager.JikanLookupKind.TITLE_SEARCH, "Solo Leveling"),
            JikanSyncManager.resolveStoredLookupPlan(unlinked)
        )
    }

    @Test
    fun `mal-linked manhwa queries by MAL ID before MangaDex title search and preserves MAL ID even on fallback`() {
        val requestedUrls = CopyOnWriteArrayList<String>()
        val anilistJson = """
            {
              "data": {
                "Media": {
                  "id": 105398,
                  "idMal": 121496,
                  "title": { "romaji": "Solo Leveling", "english": "Solo Leveling", "native": "나 혼자만 레벨업" },
                  "synonyms": [],
                  "coverImage": { "extraLarge": "https://cdn.example/solo.jpg" },
                  "chapters": 200,
                  "volumes": 14,
                  "status": "FINISHED",
                  "averageScore": 87,
                  "description": "E-rank hunter",
                  "genres": ["Action"],
                  "countryOfOrigin": "KR",
                  "staff": { "edges": [] }
                }
              }
            }
        """.trimIndent()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                requestedUrls.add(url)
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(anilistJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        JikanApiClient.searchOkHttpClient = mockClient
        MangaDexApiClient.okHttpClient = mockClient

        val res = JikanApiClient.fetchMediaDetails(
            malId = 121496L,
            isManga = true,
            title = "Solo Leveling",
            isManhwa = true
        )

        assertTrue(res.isSuccess)
        assertEquals(121496L, res.getOrThrow().malId)
        assertTrue("AniList ID lookup must run first", requestedUrls.any { it.contains("graphql.anilist.co") })
        assertFalse("MangaDex title search must not preempt MAL ID lookup", requestedUrls.any { it.contains("api.mangadex.org") })

        // Even if metadata came from fallback MangaDex UUID, existing valid MAL ID is preserved
        val malManhwa = MediaEntry(
            id = 5L,
            title = "Solo Leveling",
            mediaType = MediaType.MANHWA,
            status = MediaStatus.WATCHING,
            externalSource = ExternalSources.MAL,
            externalId = "121496"
        )
        val mdFallbackDetails = JikanMediaDetails(
            malId = null,
            title = "Solo Leveling",
            posterUrl = "https://cdn.example/md_solo.jpg",
            sourceProvider = "MangaDex",
            url = "https://mangadex.org/title/32d76d19-8a05-4db0-9fc2-e0b0648fe9d0"
        )
        val (updated, hasChanges) = JikanSyncManager.applyJikanMetadataToFresh(
            latest = malManhwa,
            details = mdFallbackDetails,
            usedFallbackResolution = true
        )
        assertTrue(hasChanges)
        assertEquals(ExternalSources.MAL, updated.externalSource)
        assertEquals("121496", updated.externalId)
    }

    @Test
    fun `mangadex kitsu anilist and jikan title searches reject non-confident first hits`() {
        val mdNonMatchJson = """
            {
              "data": [
                {
                  "id": "11111111-1111-1111-1111-111111111111",
                  "attributes": {
                    "title": { "en": "Completely Unrelated Parody" },
                    "altTitles": [],
                    "description": { "en": "Wrong manga" },
                    "tags": []
                  }
                }
              ]
            }
        """.trimIndent()
        val kitsuNonMatchJson = """
            {
              "data": [
                {
                  "id": "999",
                  "attributes": {
                    "slug": "unrelated-series",
                    "canonicalTitle": "Unrelated Anthology",
                    "titles": { "en": "Unrelated Anthology" },
                    "synopsis": "Wrong"
                  }
                }
              ]
            }
        """.trimIndent()
        val jikanNonMatchJson = """
            {
              "data": [
                {
                  "mal_id": 77777,
                  "title": "Different Manga Spinoff",
                  "titles": [{ "type": "Default", "title": "Different Manga Spinoff" }],
                  "images": { "jpg": { "large_image_url": "https://cdn.example/wrong.jpg" } }
                }
              ]
            }
        """.trimIndent()
        val anilistNonMatchJson = """
            {
              "data": {
                "Media": {
                  "id": 88888,
                  "idMal": 88888,
                  "title": { "romaji": "Totally Different Work", "english": "Totally Different Work" },
                  "synonyms": [],
                  "coverImage": { "large": "https://cdn.example/wrong2.jpg" }
                }
              }
            }
        """.trimIndent()

        fun clientReturning(body: String) = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        MangaDexApiClient.okHttpClient = clientReturning(mdNonMatchJson)
        val mdRes = MangaDexApiClient.searchMangaDetailsByTitle("Specific Target Title")
        assertTrue("MangaDex must reject non-matching first result", mdRes.isFailure)

        KitsuApiClient.okHttpClient = clientReturning(kitsuNonMatchJson)
        val kitsuMangaRes = KitsuApiClient.searchMangaDetailsByTitle("Specific Target Title")
        val kitsuAnimeRes = KitsuApiClient.searchAnimeDetailsByTitle("Specific Target Title")
        assertTrue("Kitsu manga must reject non-matching first result", kitsuMangaRes.isFailure)
        assertTrue("Kitsu anime must reject non-matching first result", kitsuAnimeRes.isFailure)

        JikanApiClient.searchOkHttpClient = clientReturning(anilistNonMatchJson)
        val aniRes = JikanApiClient.queryAniListByTitle("Specific Target Title", isManga = true)
        assertTrue("AniList title search must reject non-matching hit", aniRes.isFailure)

        JikanApiClient.searchOkHttpClient = clientReturning(jikanNonMatchJson)
        val jikanRes = JikanApiClient.searchMediaDetailsByTitle("Specific Target Title", isManga = true)
        assertTrue("Jikan title search cascade must fail when no candidate matches confidently", jikanRes.isFailure)
    }

    @Test
    fun `anime MAL id 61049 keeps the posterless anime instead of manga 61049`() {
        stubSharedMalId61049()
        val res = JikanApiClient.fetchMediaDetails(
            malId = 61049L,
            isManga = false,
            title = "Akuyaku Reijou Tensei Ojisan Mini"
        )
        assertTrue(res.isSuccess)
        val details = res.getOrThrow()
        assertEquals("From Bureaucrat to Villainess: Dad's Been Reincarnated! Mini", details.title)
        assertFalse(details.title!!.contains("Sakuraki"))
        assertEquals(false, details.isAdult)
        assertTrue(details.posterUrl.isNullOrBlank())
    }

    @Test
    fun `anime MAL id 61049 uses the anime page when AniList and Jikan miss it`() {
        val malRequests = CopyOnWriteArrayList<String>()
        stubMalPagesWhenCatalogsMiss(malRequests)
        val res = JikanApiClient.fetchMediaDetails(
            malId = 61049L,
            isManga = false,
            title = null
        )
        assertTrue(res.isSuccess)
        val details = res.getOrThrow()
        assertEquals("Akuyaku Reijou Tensei Ojisan Mini", details.title)
        assertEquals(
            "From Bureaucrat to Villainess: Dad's Been Reincarnated! Mini",
            details.alternateTitle
        )
        assertEquals("https://cdn.myanimelist.net/images/anime/1108/148086.jpg", details.posterUrl)
        assertEquals(61049L, details.malId)
        assertFalse(details.title!!.contains("Sakuraki"))
        assertTrue(malRequests.any { it.contains("/anime/61049") })
        assertTrue(malRequests.none { it.contains("/manga/61049") })
    }

    @Test
    fun `manga MAL id 61049 uses the manga page and does not adopt the anime`() {
        val malRequests = CopyOnWriteArrayList<String>()
        stubMalPagesWhenCatalogsMiss(malRequests)
        val res = JikanApiClient.fetchMediaDetails(
            malId = 61049L,
            isManga = true,
            title = null
        )
        assertTrue(res.isSuccess)
        val details = res.getOrThrow()
        assertEquals("Butou Shoujo-hime Sakuraki", details.title)
        assertEquals("https://cdn.example/sakuraki.jpg", details.posterUrl)
        assertEquals(61049L, details.malId)
        assertFalse(details.title!!.contains("Ojisan"))
        assertTrue(malRequests.any { it.contains("/manga/61049") })
        assertTrue(malRequests.none { it.contains("/anime/61049") })
    }

    @Test
    fun `cross type MAL id is accepted when that record title matches`() {
        stubSharedMalId61049()
        val res = JikanApiClient.fetchMediaDetails(
            malId = 61049L,
            isManga = false,
            title = "Butou Shoujo-hime Sakuraki"
        )
        assertTrue(res.isSuccess)
        val details = res.getOrThrow()
        assertEquals("Butou Shoujo-hime Sakuraki", details.title)
        assertEquals(true, details.isAdult)
        assertEquals("https://cdn.example/sakuraki.jpg", details.posterUrl)
    }

    @Test
    fun `matching anime metadata clears latched 18+ and the unrelated alternate title`() {
        val poisoned = MediaEntry(
            id = 61L,
            title = "Akuyaku Reijou Tensei Ojisan Mini",
            mediaType = MediaType.ANIME,
            status = MediaStatus.PLAN_TO_WATCH,
            externalId = "61049",
            externalSource = ExternalSources.MAL,
            isAdult = true,
            tags = "Hentai",
            creator = "SHIUN, Tanuki Ookuma",
            coverImageUri = "https://cdn.example/sakuraki.jpg",
            alternateTitle = "From Bureaucrat to Villainess: Dad's Been Reincarnated! Mini\nButou Shoujo-hime Sakuraki"
        )
        val corrected = JikanMediaDetails(
            malId = 61049L,
            title = "Akuyaku Reijou Tensei Ojisan Mini",
            alternateTitle = "From Bureaucrat to Villainess: Dad's Been Reincarnated! Mini",
            posterUrl = "https://cdn.example/ojisan.jpg",
            tags = "Comedy",
            isAdult = false,
            authors = "AQUA ARIS",
            sourceProvider = ExternalSources.MAL
        )
        val (updated, hasChanges) = JikanSyncManager.applyJikanMetadataToFresh(
            latest = poisoned,
            details = corrected
        )
        assertTrue(hasChanges)
        assertFalse(updated.isAdult)
        assertEquals("Comedy", updated.tags)
        assertEquals("AQUA ARIS", updated.creator)
        assertEquals(
            "From Bureaucrat to Villainess: Dad's Been Reincarnated! Mini",
            updated.alternateTitle
        )
    }

    private fun stubMalPagesWhenCatalogsMiss(malRequests: MutableList<String>) {
        val animePage = """
            <html><head>
            <meta property="og:title" content="Akuyaku Reijou Tensei Ojisan Mini">
            <meta property="og:image" content="https://cdn.myanimelist.net/images/anime/1108/148086.jpg">
            <meta property="og:url" content="https://myanimelist.net/anime/61049/Akuyaku_Reijou_Tensei_Ojisan_Mini">
            </head><body>
            <p class="title-english title-inherit">From Bureaucrat to Villainess: Dad&#039;s Been Reincarnated! Mini</p>
            </body></html>
        """.trimIndent()
        val mangaPage = """
            <html><head>
            <meta property="og:title" content="Butou Shoujo-hime Sakuraki">
            <meta property="og:image" content="https://cdn.example/sakuraki.jpg">
            <meta property="og:url" content="https://myanimelist.net/manga/61049/Butou_Shoujo-hime_Sakuraki">
            </head></html>
        """.trimIndent()

        fun htmlResponse(chain: okhttp3.Interceptor.Chain, body: String, code: Int = 200) = Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Not Found")
            .body(body.toResponseBody("text/html".toMediaType()))
            .build()

        JikanApiClient.searchOkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                htmlResponse(chain, "{}", code = 404)
            }
            .build()
        JikanApiClient.okHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                malRequests.add(url)
                when {
                    url.contains("/anime/61049") -> htmlResponse(chain, animePage)
                    url.contains("/manga/61049") -> htmlResponse(chain, mangaPage)
                    else -> htmlResponse(chain, "missing", code = 404)
                }
            }
            .build()
    }

    private fun stubSharedMalId61049() {
        val animeAniList = """
            {"data":{"Media":{
              "id":170942,"idMal":61049,
              "title":{"romaji":"Akuyaku Reijou Tensei Ojisan Mini","english":"From Bureaucrat to Villainess: Dad's Been Reincarnated! Mini"},
              "synonyms":[],
              "format":"ONA",
              "isAdult":false,
              "genres":["Comedy"],
              "studios":{"nodes":[{"name":"AQUA ARIS"}]}
            }}}
        """.trimIndent()
        val mangaAniList = """
            {"data":{"Media":{
              "id":39999,"idMal":61049,
              "title":{"romaji":"Butou Shoujo-hime Sakuraki"},
              "synonyms":[],
              "format":"NOVEL",
              "isAdult":true,
              "genres":["Hentai"],
              "coverImage":{"large":"https://cdn.example/sakuraki.jpg"},
              "staff":{"edges":[
                {"role":"Art","node":{"name":{"full":"SHIUN"}}},
                {"role":"Story","node":{"name":{"full":"Tanuki Ookuma"}}}
              ]}
            }}}
        """.trimIndent()
        val animeJikan = """
            {"data":{
              "mal_id":61049,
              "title":"Akuyaku Reijou Tensei Ojisan Mini",
              "title_english":"From Bureaucrat to Villainess: Dad's Been Reincarnated! Mini",
              "type":"ONA",
              "rating":"PG-13 - Teens 13 or older",
              "genres":[{"name":"Comedy"}],
              "studios":[{"name":"AQUA ARIS"}]
            }}
        """.trimIndent()
        val mangaJikan = """
            {"data":{
              "mal_id":61049,
              "title":"Butou Shoujo-hime Sakuraki",
              "type":"Light Novel",
              "genres":[{"name":"Hentai"}],
              "images":{"jpg":{"large_image_url":"https://cdn.example/sakuraki.jpg"}},
              "authors":[{"name":"SHIUN"},{"name":"Tanuki Ookuma"}]
            }}
        """.trimIndent()

        fun jsonResponse(chain: okhttp3.Interceptor.Chain, body: String, code: Int = 200) = Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Not Found")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

        JikanApiClient.searchOkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val requestBody = chain.request().body?.let { body ->
                    val buffer = okio.Buffer()
                    body.writeTo(buffer)
                    buffer.readUtf8()
                }.orEmpty()
                when {
                    url.contains("graphql.anilist.co") && requestBody.contains("\"type\":\"MANGA\"") ->
                        jsonResponse(chain, mangaAniList)
                    url.contains("graphql.anilist.co") ->
                        jsonResponse(chain, animeAniList)
                    url.contains("/manga/61049") ->
                        jsonResponse(chain, mangaJikan)
                    url.contains("/anime/61049") ->
                        jsonResponse(chain, animeJikan)
                    else -> jsonResponse(chain, "{}", code = 404)
                }
            }
            .build()
        KitsuApiClient.okHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain -> jsonResponse(chain, "{}", code = 404) }
            .build()
    }
}
