package com.lx.tracklist.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [PlaceholderCovers] knows every source's stand-in images from real posters. */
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
    fun `MAL's N-A images and company placeholder are placeholders`() {
        listOf(
            "https://cdn.myanimelist.net/images/na.gif",
            "https://akamai-origin.myanimelist.net/images/na.gif",
            "https://cdn.myanimelist.net/images/na_series.gif",
            "https://cdn.myanimelist.net/r/50x70/images/na_series.png?s=1",
            "https://cdn.myanimelist.net/images/company/placeholder.png"
        ).forEach { assertTrue(it, PlaceholderCovers.isPlaceholder(it)) }
    }

    @Test
    fun `other sources' stand-in images are placeholders`() {
        listOf(
            // AniList
            "https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/default.jpg",
            "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/default.jpg",
            // MangaDex
            "https://mangadex.org/img/cover-placeholder.jpg",
            // IGDB
            "https://images.igdb.com/igdb/image/upload/t_cover_big/nocover.png",
            "https://images.igdb.com/igdb/image/upload/t_cover_small/nocover_qhhlj6.jpg",
            // Google Books, any country host
            "http://books.google.com/googlebooks/images/no_cover_thumb.gif",
            "https://books.google.co.uk/googlebooks/images/no_cover_thumb.gif",
            // Open Library
            "https://openlibrary.org/images/icons/avatar_book-sm.png",
            "https://openlibrary.org/images/icons/avatar_book.png",
            "https://covers.openlibrary.org/b/id/-1-L.jpg",
            "https://covers.openlibrary.org/b/id/0-M.jpg",
            // Goodreads
            "https://s.gr-assets.com/assets/nophoto/book/111x148-bcc042a9c91a29c1d680899eff700a03.png",
            "https://www.goodreads.com/assets/nophoto/book/50x75-a91bf249278a81aabab721ef782c4a74.png",
            // Kitsu
            "https://media.kitsu.app/anime/poster_images/original/missing.png",
            "https://kitsu.io/images/original/missing.png"
        ).forEach { assertTrue(it, PlaceholderCovers.isPlaceholder(it)) }
    }

    @Test
    fun `common no-image file names on any host are placeholders`() {
        listOf(
            "https://mangasite.example/assets/no-image.png",
            "https://mangasite.example/img/noimage_250.jpg",
            "https://mangasite.example/img/No_Cover.JPG",
            "https://mangasite.example/images/nophoto.gif",
            "https://mangasite.example/static/no-poster.webp",
            "https://mangasite.example/static/no_thumbnail.png",
            "https://mangasite.example/static/placeholder.png",
            "https://mangasite.example/static/cover-placeholder.jpg",
            "https://mangasite.example/static/image-not-found.png",
            "https://mangasite.example/static/default_cover.jpg"
        ).forEach { assertTrue(it, PlaceholderCovers.isPlaceholder(it)) }
    }

    @Test
    fun `real posters, other hosts and blanks are not placeholders`() {
        listOf(
            "https://cdn.myanimelist.net/images/anime/1208/94745l.jpg",
            "https://api-cdn.myanimelist.net/images/anime/1265/158825l.webp",
            "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx1.png",
            "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/bx30013-BeslEMqiPhlM.jpg",
            "https://cdn.myanimelist.net/images/manga/3/258224l.jpg",
            "https://images.igdb.com/igdb/image/upload/t_cover_big_2x/co1wyy.jpg",
            "https://uploads.mangadex.org/covers/a1c7c817-4e59-43b7-9365-09675a149a6f/2529c0b6-f0f2-4ff2-a64b-5e5e7e6b6a5a.jpg.512.jpg",
            "https://covers.openlibrary.org/b/id/12345-L.jpg",
            "https://covers.openlibrary.org/b/isbn/9780140328721-L.jpg?default=false",
            "https://books.google.com/books/content?id=zyTCAlFPjgYC&printsec=frontcover&img=1&zoom=1",
            "https://media.kitsu.app/anime/poster_images/1/large.jpg",
            "https://image.tmdb.org/t/p/w500/qJ2tW6WMUDux911r6m7haRef0WH.jpg",
            "https://i.ytimg.com/vi/abc/hqdefault.jpg",
            "https://example.com/default.jpg",
            "https://mangasite.example/placeholder/abc123.jpg",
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
        assertNull(PlaceholderCovers.realPosterOrNull("https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/default.jpg"))
        assertNull(PlaceholderCovers.realPosterOrNull("https://images.igdb.com/igdb/image/upload/t_cover_big/nocover.png"))
        assertNull(PlaceholderCovers.realPosterOrNull("   "))
        assertNull(PlaceholderCovers.realPosterOrNull(null))
    }
}
