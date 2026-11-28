package com.lx.tracklist.ui

import com.lx.tracklist.ui.search.formatDiscoverApplyLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui05TextOverflowTest {

    @Test
    fun `formatDiscoverApplyLabel returns concise Discover and pluralized filter badge`() {
        assertEquals("Discover", formatDiscoverApplyLabel(0))
        assertEquals("Discover • 1 filter", formatDiscoverApplyLabel(1))
        assertEquals("Discover • 5 filters", formatDiscoverApplyLabel(5))
    }

    @Test
    fun `fixed-height controls across screens guard against text overflow with maxLines and Ellipsis`() {
        fun readUi(rel: String): String =
            (File("src/main/kotlin/com/lx/tracklist/ui/$rel")
                .takeIf { it.exists() }
                ?: File("app/src/main/kotlin/com/lx/tracklist/ui/$rel"))
                .readText()

        val library = readUi("library/LibraryScreen.kt")
        assertTrue(library.contains("Text(\"Fetch Missing\", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)"))
        assertTrue(library.contains("Text(\"Re-fetch All\", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)"))

        val topNav = readUi("components/TopNavBar.kt")
        assertTrue(topNav.contains("text = customCategoryTitle ?: selectedCategory.displayName"))
        assertTrue(topNav.contains("overflow = TextOverflow.Ellipsis"))

        val card = readUi("components/MediaCard.kt")
        assertTrue(card.contains("text = entry.customCategory"))
        assertTrue(card.contains("softWrap = false"))

        val home = readUi("home/HomeScreen.kt")
        assertTrue(home.contains("text = \"New Subcategory for \$categoryName\""))
        assertTrue(home.contains("overflow = TextOverflow.Ellipsis"))
    }
}
