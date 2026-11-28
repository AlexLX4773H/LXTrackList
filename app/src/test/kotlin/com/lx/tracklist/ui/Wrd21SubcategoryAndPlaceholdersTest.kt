package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Tests WRD-21 category-specific placeholders, cover search seeds, and Subcategory naming. */
class Wrd21SubcategoryAndPlaceholdersTest {

    @Test
    fun `subcategory and alternate title placeholders adapt to selected media type`() {
        val musicSub = MediaType.MUSIC.subcategoryPlaceholderExample()
        assertEquals("e.g. Instrumental, Live, Remix...", musicSub)
        assertFalse(musicSub.contains("Isekai"))

        val gameSub = MediaType.GAME.subcategoryPlaceholderExample()
        assertEquals("e.g. Backlog, Co-op, Indie...", gameSub)

        val animeSub = MediaType.ANIME.subcategoryPlaceholderExample()
        assertEquals("e.g. Favorites, Shonen, Isekai...", animeSub)

        assertEquals("e.g. Featured artist or remix title", MediaType.MUSIC.alternateTitlePlaceholderExample())
        assertEquals("e.g. Regional title or edition name", MediaType.GAME.alternateTitlePlaceholderExample())
        assertEquals("e.g. Romaji or Japanese title", MediaType.BOOK.alternateTitlePlaceholderExample("Light Novels"))
    }

    @Test
    fun `cover search seed uses title plus category label instead of hardcoded manga`() {
        assertEquals("Hades Game cover", MediaType.GAME.formatCoverSearchSeed("Hades"))
        assertEquals("Movie cover", MediaType.MOVIE.formatCoverSearchSeed(""))
        assertEquals("Overlord Light Novel cover", MediaType.BOOK.formatCoverSearchSeed("Overlord", "Light Novel"))
    }
}
