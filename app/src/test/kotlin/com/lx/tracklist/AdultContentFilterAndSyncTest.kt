package com.lx.tracklist

import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.lx.tracklist.data.exporter.JsonExporter
import com.lx.tracklist.data.importer.CsvImporter
import com.lx.tracklist.data.importer.JsonImporter
import com.lx.tracklist.data.importer.MalXmlImporter
import com.lx.tracklist.data.local.LXTrackListDatabase
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.remote.AniListNovelApiClient
import com.lx.tracklist.data.remote.BookDetails
import com.lx.tracklist.data.remote.BookSyncManager
import com.lx.tracklist.data.remote.GameSyncManager
import com.lx.tracklist.data.remote.GoogleBooksApiClient
import com.lx.tracklist.data.remote.IgdbApiClient
import com.lx.tracklist.data.remote.JikanApiClient
import com.lx.tracklist.data.remote.JikanMediaDetails
import com.lx.tracklist.data.remote.JikanSyncManager
import com.lx.tracklist.data.remote.KitsuApiClient
import com.lx.tracklist.data.remote.MangaDexApiClient
import com.lx.tracklist.data.remote.RawgApiClient
import com.lx.tracklist.data.remote.SyncJobReadiness
import com.lx.tracklist.data.remote.TmdbApiClient
import com.lx.tracklist.data.remote.TmdbSearchResult
import com.lx.tracklist.data.remote.TmdbSyncManager
import com.lx.tracklist.ui.edit.AddEditUiState
import com.lx.tracklist.ui.edit.applyEdits
import com.lx.tracklist.ui.edit.applyTmdbSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.lang.reflect.Proxy

class AdultContentFilterAndSyncTest {

    private val gson = Gson()

    @Test
    fun `MediaEntry isAdultContent recognizes explicit flag and adult tags without Ecchi false positives`() {
        assertTrue(
            MediaEntry(
                title = "Manual 18+",
                mediaType = MediaType.MOVIE,
                status = MediaStatus.PLAN_TO_WATCH,
                isAdult = true
            ).isAdultContent()
        )

        for (tag in listOf("Hentai", "NSFW", "Pornographic", "Adults Only", "Adult Only", "R18", "Rx", "18+")) {
            assertTrue(
                "Expected tag '$tag' to mark entry 18+",
                MediaEntry.hasAdultTag("Action, $tag", MediaType.ANIME)
            )
        }

        // Erotic is an 18+ signal only for Games (matching IGDB theme 42 'Erotic' discovery filter)
        assertTrue(MediaEntry.hasAdultTag("Visual Novel, Erotic", MediaType.GAME))
        assertFalse(MediaEntry.hasAdultTag("Erotic, Romance", MediaType.ANIME))

        // Ecchi and Adult Cast must not be classified as 18+
        assertFalse(MediaEntry.hasAdultTag("Ecchi, Adult Cast, Comedy", MediaType.ANIME))
        assertFalse(
            MediaEntry(
                title = "Normal",
                mediaType = MediaType.MANGA,
                status = MediaStatus.PLAN_TO_WATCH,
                tags = "Action, Drama"
            ).isAdultContent()
        )
    }

    @Test
    fun `remote parsers populate isAdult across anime, manga, light novels, books, movies, TV, and games`() {
        // Jikan (MAL) Rx rating
        val jikanRx = gson.fromJson(
            """{"mal_id": 1, "title": "OVA", "rating": "Rx - Hentai", "genres": [{"name": "Hentai"}]}""",
            JsonObject::class.java
        )
        assertEquals(true, JikanApiClient.parseJikanData(jikanRx, 1L).isAdult)

        val jikanPg13 = gson.fromJson(
            """{"mal_id": 2, "title": "Shounen", "rating": "PG-13 - Teens 13 or older", "genres": [{"name": "Action"}]}""",
            JsonObject::class.java
        )
        assertEquals(false, JikanApiClient.parseJikanData(jikanPg13, 2L).isAdult)

        // AniList single-item query includes isAdult (and falls back to Hentai tag)
        val aniListAdult = gson.fromJson(
            """{"id": 10, "idMal": 10, "title": {"romaji": "Adult OVA"}, "isAdult": true}""",
            JsonObject::class.java
        )
        assertEquals(true, JikanApiClient.parseAniListMedia(aniListAdult, 10L).isAdult)

        val aniListNovelAdult = gson.fromJson(
            """{"id": 11, "idMal": 11, "title": {"romaji": "Adult LN"}, "isAdult": true}""",
            JsonObject::class.java
        )
        assertEquals(true, AniListNovelApiClient.parseAniListNovelMedia(aniListNovelAdult).isAdult)

        // MangaDex pornographic contentRating vs safe
        val mdAdult = gson.fromJson(
            """{"id": "md-1", "attributes": {"title": {"en": "Adult Manga"}, "contentRating": "pornographic"}}""",
            JsonObject::class.java
        )
        assertEquals(true, MangaDexApiClient.parseMangaDexItem(mdAdult)?.isAdult)

        val mdSafe = gson.fromJson(
            """{"id": "md-2", "attributes": {"title": {"en": "Safe Manga"}, "contentRating": "safe"}}""",
            JsonObject::class.java
        )
        assertEquals(false, MangaDexApiClient.parseMangaDexItem(mdSafe)?.isAdult)

        // Kitsu nsfw / R18
        val kitsuNsfw = gson.fromJson(
            """{"id": "k1", "attributes": {"canonicalTitle": "Adult Kitsu", "nsfw": true}}""",
            JsonObject::class.java
        )
        assertEquals(true, KitsuApiClient.parseKitsuItem(kitsuNsfw, isAnime = true)?.isAdult)

        val kitsuR18 = gson.fromJson(
            """{"id": "k2", "attributes": {"canonicalTitle": "R18 Kitsu", "nsfw": false, "ageRating": "R18"}}""",
            JsonObject::class.java
        )
        assertEquals(true, KitsuApiClient.parseKitsuItem(kitsuR18, isAnime = false)?.isAdult)

        // TMDB Movie & TV adult flag
        val tmdbMovie = gson.fromJson("""{"id": 50, "title": "Adult Movie", "adult": true}""", JsonObject::class.java)
        assertTrue(TmdbApiClient.parseMovieDetails(tmdbMovie, 50L).isAdult)
        val tmdbTv = gson.fromJson("""{"id": 51, "name": "Adult TV", "adult": true}""", JsonObject::class.java)
        assertTrue(TmdbApiClient.parseTvDetails(tmdbTv, 51L).isAdult)

        // Google Books MATURE maturityRating
        val googleBookMature = gson.fromJson(
            """{"id": "gb-1", "volumeInfo": {"title": "Mature Book", "maturityRating": "MATURE"}}""",
            JsonObject::class.java
        )
        assertEquals(true, GoogleBooksApiClient.parseVolumeItem(googleBookMature)?.isAdult)

        // IGDB Theme 42 ('Erotic') on search + details
        val igdbSearchJson = """[{"id": 99, "name": "Erotic Game", "themes": [{"id": 42, "name": "Erotic"}]}]"""
        assertTrue(IgdbApiClient.parseSearchResultsJson(igdbSearchJson).single().isAdult)
        val igdbDetailObj = gson.fromJson("""{"id": 99, "name": "Erotic Game", "themes": [42]}""", JsonObject::class.java)
        assertTrue(IgdbApiClient.parseGameDetailsJson(igdbDetailObj, "99").isAdult)

        // RAWG nsfw tag & adults-only ESRB rating
        val rawgSearchJson = """{"results": [{"id": 77, "name": "NSFW Game", "tags": [{"name": "NSFW"}]}]}"""
        assertTrue(RawgApiClient.parseSearchResultsJson(rawgSearchJson).single().isAdult)
        val rawgDetailJson = """{"id": 78, "name": "AO Game", "esrb_rating": {"slug": "adults-only"}}"""
        assertTrue(RawgApiClient.parseGameDetailsJson(rawgDetailJson, "78").isAdult)
    }

    @Test
    fun `sync managers preserve and propagate isAdult and detect metadata change`() {
        val baseAnime = MediaEntry(
            id = 1L,
            title = "Anime",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            externalId = "32587",
            externalSource = ExternalSources.ANILIST,
            tags = "Drama"
        )
        val adultAnimeDetails = JikanMediaDetails(
            malId = null,
            aniListId = 21828L,
            title = "Anime",
            isAdult = true,
            sourceProvider = ExternalSources.ANILIST
        )
        val (syncedAnime, animeChanged) = JikanSyncManager.applyJikanMetadataToFresh(baseAnime, adultAnimeDetails)
        assertTrue(animeChanged)
        assertTrue(syncedAnime.isAdult)
        assertTrue(SyncJobReadiness.hasMetadataChanges(baseAnime, syncedAnime))

        val baseMovie = MediaEntry(
            id = 2L,
            title = "Film",
            mediaType = MediaType.MOVIE,
            status = MediaStatus.PLAN_TO_WATCH,
            externalId = "50",
            externalSource = ExternalSources.TMDB
        )
        val tmdbDetails = TmdbApiClient.parseMovieDetails(
            gson.fromJson("""{"id": 50, "title": "Film", "adult": true}""", JsonObject::class.java),
            50L
        )
        val (syncedMovie, movieChanged) = TmdbSyncManager.applyTmdbMetadataToFresh(baseMovie, tmdbDetails)
        assertTrue(movieChanged)
        assertTrue(syncedMovie.isAdult)

        val baseBook = MediaEntry(
            id = 3L,
            title = "Novel",
            mediaType = MediaType.BOOK,
            status = MediaStatus.PLAN_TO_WATCH,
            externalId = "gb-1",
            externalSource = ExternalSources.GOOGLE_BOOKS
        )
        val adultBook = BookDetails(
            id = "gb-1",
            title = "Novel",
            categories = listOf("Fiction"),
            sourceProvider = ExternalSources.GOOGLE_BOOKS,
            isAdult = true
        )
        val (syncedBook, bookChanged) = BookSyncManager.applyBookMetadataToFresh(baseBook, adultBook)
        assertTrue(bookChanged)
        assertTrue(syncedBook.isAdult)

        val baseGame = MediaEntry(
            id = 4L,
            title = "VN",
            mediaType = MediaType.GAME,
            status = MediaStatus.PLAN_TO_WATCH,
            externalId = "99",
            externalSource = ExternalSources.IGDB
        )
        val igdbDetails = IgdbApiClient.parseGameDetailsJson(
            gson.fromJson("""{"id": 99, "name": "VN", "themes": [{"id": 42, "name": "Erotic"}]}""", JsonObject::class.java),
            "99"
        )
        val syncedGame = GameSyncManager.applySyncedGameDetails(baseGame, igdbDetails)
        assertTrue(syncedGame.isAdult)
    }

    @Test
    fun `json export import, csv import, mal xml import, and add edit preserve isAdult`() {
        val original = MediaEntry(
            id = 10L,
            title = "Manual Adult Item",
            mediaType = MediaType.MOVIE,
            status = MediaStatus.COMPLETED,
            isAdult = true
        )
        val json = JsonExporter.exportToJson(listOf(original))
        assertTrue(json.contains("\"isAdult\": true"))
        val importedJson = JsonImporter.parseWithReport(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8))).entries.single()
        assertTrue(importedJson.isAdult)
        assertTrue(importedJson.isAdultContent())

        // Legacy JSON without isAdult field still infers 18+ from tags
        val legacyJson = """{"entries":[{"title":"Legacy OVA","mediaType":"ANIME","status":"COMPLETED","tags":"Hentai, OVA"}]}"""
        val legacyEntry = JsonImporter.parseWithReport(ByteArrayInputStream(legacyJson.toByteArray(Charsets.UTF_8))).entries.single()
        assertTrue(legacyEntry.isAdult)

        // CSV import with isAdult column and tag inference
        val csv = """
            title,mediaType,status,isAdult,tags
            "Flagged Film",MOVIE,COMPLETED,true,"Drama"
            "Tag Hentai",ANIME,WATCHING,false,"Hentai, Fantasy"
            "Normal Show",ANIME,WATCHING,false,"Comedy, Ecchi"
        """.trimIndent()
        val csvEntries = CsvImporter.parse(ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)))
        assertEquals(listOf(true, true, false), csvEntries.map { it.isAdult })

        // MAL XML import infers isAdult from adult tags
        val malXml = """
            <?xml version="1.0" encoding="UTF-8" ?>
            <myanimelist>
                <anime>
                    <series_animedb_id>999</series_animedb_id>
                    <series_title>Adult OVA</series_title>
                    <my_status>Completed</my_status>
                    <my_tags>Hentai, OVA</my_tags>
                </anime>
            </myanimelist>
        """.trimIndent()
        val malEntry = MalXmlImporter.parse(ByteArrayInputStream(malXml.toByteArray(Charsets.UTF_8))).single()
        assertTrue(malEntry.isAdult)

        // Add/Edit form preserves and updates isAdult + TMDB selection
        val tmdbState = applyTmdbSelection(
            current = AddEditUiState(title = "Adult Film", mediaType = MediaType.MOVIE),
            item = TmdbSearchResult(tmdbId = 77L, title = "Adult Film", isMovie = true, isAdult = true),
            fullDetails = null
        )
        assertTrue(tmdbState.isAdult)
        val savedEntry = applyEdits(original = null, s = tmdbState, activeUserId = 1L, now = 1000L)
        assertTrue(savedEntry.isAdult)
    }

    @Test
    fun `database migration 22 to 23 adds isAdult column, index, and backfill SQL`() {
        val migration = LXTrackListDatabase.MIGRATION_22_23
        assertEquals(22, migration.startVersion)
        assertEquals(23, migration.endVersion)

        val statements = mutableListOf<String>()
        val dbProxy = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty() && args[0] is String) {
                statements.add(args[0] as String)
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        migration.migrate(dbProxy)
        assertTrue(statements.any { it.contains("ADD COLUMN isAdult INTEGER NOT NULL DEFAULT 0") })
        assertTrue(statements.any { it.contains("index_media_entries_isAdult") })
        assertTrue(statements.any { it.contains("SET isAdult = 1") && it.contains("%,hentai,%") && it.contains("%,erotic,%") })
    }

    @Test
    fun `database migration 23 to 24 adds currentTimeSeconds and backfills from currentTimeMinutes`() {
        val migration = LXTrackListDatabase.MIGRATION_23_24
        assertEquals(23, migration.startVersion)
        assertEquals(24, migration.endVersion)

        val statements = mutableListOf<String>()
        val dbProxy = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty() && args[0] is String) {
                statements.add(args[0] as String)
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        migration.migrate(dbProxy)
        assertTrue(statements.any { it.contains("ADD COLUMN currentTimeSeconds INTEGER DEFAULT NULL") })
        assertTrue(statements.any { it.contains("SET currentTimeSeconds = currentTimeMinutes * 60") })
    }
}
