package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.components.SortOption
import com.lx.tracklist.ui.library.LibrarySortOption
import org.junit.Assert.assertEquals
import org.junit.Test

class Wrd07SortLabelsTest {

    @Test
    fun sortOptionsMatchWrd07AcrossAllAndMusicAndUseEnDash() {
        assertEquals("Title (A–Z)", LibrarySortOption.TITLE_ASC.displayName)
        assertEquals("Title (Z–A)", LibrarySortOption.TITLE_DESC.displayName)
        assertEquals("Title (A–Z)", SortOption.TITLE_ASC.displayName)
        assertEquals("Title (Z–A)", SortOption.TITLE_DESC.displayName)

        assertEquals("Most Repeated", LibrarySortOption.REWATCH_DESC.displayName)
        assertEquals("Most Time Spent", LibrarySortOption.TIME_SPENT_DESC.displayName)
        assertEquals("Most Time Remaining", LibrarySortOption.TIME_REMAINING_DESC.displayName)

        assertEquals("Most Relistened", LibrarySortOption.REWATCH_DESC.getDisplayLabel(MediaType.MUSIC))
        assertEquals("Most Time Listened", LibrarySortOption.TIME_SPENT_DESC.getDisplayLabel(MediaType.MUSIC))
        assertEquals("Most Time to Listen", LibrarySortOption.TIME_REMAINING_DESC.getDisplayLabel(MediaType.MUSIC))

        assertEquals("Most Time Listened", SortOption.TIME_SPENT_DESC.getDisplayLabel(MediaType.MUSIC))
        assertEquals("Most Time to Listen", SortOption.TIME_REMAINING_DESC.getDisplayLabel(MediaType.MUSIC))
        assertEquals("Most Time Spent", SortOption.TIME_SPENT_DESC.getDisplayLabel(null))
        assertEquals("Most Time Remaining", SortOption.TIME_REMAINING_DESC.getDisplayLabel(null))
    }
}
