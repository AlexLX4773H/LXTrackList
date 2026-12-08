package com.lx.tracklist.data.remote

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * AniList, Kitsu and Open Library hand out stand-in images (or "no cover" ids) when a title has
 * no cover. Their parsers turn those into "no poster", the way the MAL parsers already do.
 */
class SourcePlaceholderPosterTest {

    private val gson = Gson()

    private fun json(text: String): JsonObject = gson.fromJson(text, JsonObject::class.java)

    @Test
    fun `AniList's default cover is no poster`() {
        val media = json(
            """{"id": 1, "idMal": 1, "title": {"romaji": "No Art Yet"},
               "coverImage": {"extraLarge": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/default.jpg",
                              "large": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/default.jpg"}}"""
        )
        assertNull(JikanApiClient.parseAniListMedia(media, 1L).posterUrl)
    }

    @Test
    fun `AniList's real cover is kept`() {
        val real = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx1-CXtrrkMpJ8Zq.png"
        val media = json(
            """{"id": 1, "idMal": 1, "title": {"romaji": "Cowboy Bebop"}, "coverImage": {"extraLarge": "$real"}}"""
        )
        assertEquals(real, JikanApiClient.parseAniListMedia(media, 1L).posterUrl)
    }

    @Test
    fun `AniList light novel default cover is no poster`() {
        val media = json(
            """{"id": 2, "idMal": 2, "title": {"romaji": "LN"},
               "coverImage": {"extraLarge": "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/default.jpg"}}"""
        )
        assertNull(AniListNovelApiClient.parseAniListNovelMedia(media).posterUrl)
    }

    @Test
    fun `Kitsu's missing poster is no poster`() {
        val item = json(
            """{"id": "k1", "attributes": {"canonicalTitle": "Kitsu Title",
               "posterImage": {"large": "https://media.kitsu.app/anime/poster_images/large/missing.png"}}}"""
        )
        assertNull(KitsuApiClient.parseKitsuItem(item, isAnime = true)?.posterUrl)
    }

    @Test
    fun `Open Library cover ids of 0 or below give no cover URL`() {
        assertNull(OpenLibraryApiClient.coverUrlForId(-1L))
        assertNull(OpenLibraryApiClient.coverUrlForId(0L))
        assertNull(OpenLibraryApiClient.coverUrlForId(null))
        assertEquals("https://covers.openlibrary.org/b/id/12345-L.jpg", OpenLibraryApiClient.coverUrlForId(12345L))
    }

    @Test
    fun `Open Library skips -1 in a covers array`() {
        val covers = gson.fromJson("[-1, 8739161]", JsonArray::class.java)
        assertEquals(8739161L, OpenLibraryApiClient.firstCoverId(covers))
        assertNull(OpenLibraryApiClient.firstCoverId(gson.fromJson("[-1]", JsonArray::class.java)))
        assertNull(OpenLibraryApiClient.firstCoverId(null))
    }

    @Test
    fun `Open Library ISBN covers ask for a 404 instead of a blank image`() {
        assertEquals(
            "https://covers.openlibrary.org/b/isbn/9780140328721-L.jpg?default=false",
            OpenLibraryApiClient.coverUrlForIsbn("9780140328721")
        )
    }
}
