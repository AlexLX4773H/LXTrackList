package com.lx.tracklist.util

import com.google.gson.JsonParser
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.remote.GameSearchResult
import com.lx.tracklist.data.remote.IgdbApiClient
import com.lx.tracklist.ui.search.SearchResultItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Src08OpenLinksTest {

    @Test
    fun `IGDB queries request slug and url and GameSearchResult falls back to IGDB search when only numeric ID is present`() {
        val searchJson = """
            [
              {
                "id": 119171,
                "name": "Baldur's Gate 3",
                "slug": "baldurs-gate-3",
                "url": "https://www.igdb.com/games/baldurs-gate-3"
              }
            ]
        """.trimIndent()
        val parsedList = IgdbApiClient.parseSearchResultsJson(searchJson)
        assertEquals(1, parsedList.size)
        assertEquals("https://www.igdb.com/games/baldurs-gate-3", parsedList.first().webUrl)

        val detailObj = JsonParser.parseString(searchJson).asJsonArray.get(0).asJsonObject
        val detail = IgdbApiClient.parseGameDetailsJson(detailObj, "119171")
        assertEquals("https://www.igdb.com/games/baldurs-gate-3", detail.siteUrl)

        val legacyNumeric = GameSearchResult(
            externalId = "119171",
            title = "Baldur's Gate 3",
            externalSource = ExternalSources.IGDB,
            siteUrl = null
        )
        assertFalse(legacyNumeric.webUrl.contains("/games/119171"))
        assertTrue(legacyNumeric.webUrl.startsWith("https://www.igdb.com/search?"))

        val openOptions = ExternalLinkHelper.buildGameOpenOptions(
            title = "Baldur's Gate 3",
            externalId = "119171",
            externalSource = ExternalSources.IGDB,
            webUrl = "https://www.igdb.com/games/119171"
        )
        assertFalse(openOptions.first().url.contains("/games/119171"))
        assertTrue(openOptions.first().url.startsWith("https://www.igdb.com/search?"))
    }

    @Test
    fun `AddEdit and NYP Search Light Novels route to Light Novel Open options instead of Google Books`() {
        val lnAddEditOptions = ExternalLinkHelper.buildMalOrBookSyncResultOpenOptions(
            mediaType = MediaType.BOOK,
            title = "Ascendance of a Bookworm",
            externalId = "108735",
            externalSource = ExternalSources.ANILIST,
            directAniListId = 108735L
        )
        assertTrue(lnAddEditOptions.any { it.title == "AniList" && it.url == "https://anilist.co/manga/108735" })
        assertTrue(lnAddEditOptions.any { it.title == "BookWalker" })
        assertFalse(lnAddEditOptions.any { it.title.contains("Google Books") })

        val bookOptions = ExternalLinkHelper.buildMalOrBookSyncResultOpenOptions(
            mediaType = MediaType.BOOK,
            title = "Clean Code",
            externalId = "gb123",
            externalSource = ExternalSources.GOOGLE_BOOKS
        )
        assertTrue(bookOptions.any { it.title.contains("Google Books") })

        val nypMalLn = SearchResultItem(
            externalId = "174021",
            externalSource = ExternalSources.MAL,
            mediaType = MediaType.BOOK,
            title = "Upcoming Light Novel",
            statusText = "NYP",
            isLightNovel = false
        )
        assertTrue(nypMalLn.isLightNovelResult())
    }
}
