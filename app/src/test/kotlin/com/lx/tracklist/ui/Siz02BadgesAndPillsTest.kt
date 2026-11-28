package com.lx.tracklist.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz02BadgesAndPillsTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `badges and pills follow unified LXBadge and LXPill spec`() {
        val mediaCard = readSource("src/main/kotlin/com/lx/tracklist/ui/components/MediaCard.kt")
        assertFalse(mediaCard.contains("horizontal = 4.dp, vertical = 1.dp"))
        assertFalse(mediaCard.contains("vertical = 1.5.dp"))
        assertFalse(mediaCard.contains("vertical = 2.5.dp"))
        assertFalse(mediaCard.contains("horizontal = 5.dp, vertical = 2.dp"))

        val detail = readSource("src/main/kotlin/com/lx/tracklist/ui/detail/DetailScreen.kt")
        assertTrue(detail.contains("LXBadge("))
        assertTrue(detail.contains("LXPill("))

        val library = readSource("src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt")
        assertTrue(library.contains("LXPill("))
    }
}
