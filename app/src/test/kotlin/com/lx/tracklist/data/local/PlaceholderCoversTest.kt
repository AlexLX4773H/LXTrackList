package com.lx.tracklist.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [PlaceholderCovers] knows MAL's stand-in images from real posters. */
class PlaceholderCoversTest {

    @Test
    fun `MAL's site icons, banner and question marks are placeholders`() {
        listOf(
            "https://cdn.myanimelist.net/img/sp/icon/apple-touch-icon-256.png",
            "http://cdn.myanimelist.net/img/sp/icon/apple-touch-icon-256.png",
            "https://myanimelist.net/img/sp/icon/apple-touch-icon-256.png",
            "  https://cdn.myanimelist.net/img/sp/icon/apple-touch-icon-256.png?s=abc  ",
            "https://cdn.myanimelist.net/img/sp/icon/twitter-card.png",
            "https://cdn.myanimelist.net/img/sp/icon/TWITTER-CARD.PNG?v=2",
            "https://cdn.myanimelist.net/img/sp/icon/some-future-icon.svg",
            "https://cdn.myanimelist.net/images/qm_50.gif",
            "https://cdn.myanimelist.net/r/84x124/images/questionmark_23.gif?s=f7dcbc4a4603d18356d3dfef8abd655c"
        ).forEach { assertTrue(it, PlaceholderCovers.isPlaceholder(it)) }
    }

    @Test
    fun `real posters, other hosts and blanks are not placeholders`() {
        listOf(
            "https://cdn.myanimelist.net/images/anime/1208/94745l.jpg",
            "https://api-cdn.myanimelist.net/images/anime/1265/158825l.webp",
            "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx1.png",
            "https://cdn.myanimelist.net/images/manga/3/258224l.jpg",
            "https://example.com/img/sp/icon/apple-touch-icon-256.png",
            "https://example.com/img/sp/icon/twitter-card.png",
            "https://notmyanimelist.net/img/sp/icon/apple-touch-icon-256.png",
            "content://media/external/images/media/42",
            "not a url",
            "",
            null
        ).forEach { assertFalse(it.toString(), PlaceholderCovers.isPlaceholder(it)) }
    }

    @Test
    fun `realPosterOrNull keeps a real poster trimmed and drops placeholders and blanks`() {
        assertEquals(
            "https://cdn.myanimelist.net/images/anime/8/4038l.jpg",
            PlaceholderCovers.realPosterOrNull("  https://cdn.myanimelist.net/images/anime/8/4038l.jpg ")
        )
        assertNull(PlaceholderCovers.realPosterOrNull("https://cdn.myanimelist.net/img/sp/icon/apple-touch-icon-256.png"))
        assertNull(PlaceholderCovers.realPosterOrNull("https://cdn.myanimelist.net/img/sp/icon/twitter-card.png"))
        assertNull(PlaceholderCovers.realPosterOrNull("   "))
        assertNull(PlaceholderCovers.realPosterOrNull(null))
    }
}
