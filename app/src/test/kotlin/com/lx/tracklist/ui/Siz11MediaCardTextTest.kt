package com.lx.tracklist.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz11MediaCardTextTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    private val base = "src/main/kotlin/com/lx/tracklist/ui/"

    @Test
    fun `media card and search card share title subtitle and progress tokens`() {
        val card = readSource(base + "components/MediaCard.kt")
        assertFalse(Regex("""fontSize = \d""").containsMatchIn(card))
        // Home/Library entity cards use the compact card tokens (defined in ui/theme/Type.kt,
        // derived from titleSmall / caption / labelMedium / badge one step smaller).
        assertTrue(card.contains("style = MaterialTheme.typography.cardTitle"))
        assertTrue(card.contains("style = MaterialTheme.typography.cardSubtitle"))
        assertTrue(card.contains("style = MaterialTheme.typography.cardProgress"))
        assertTrue(card.contains("style = MaterialTheme.typography.cardBadge"))
        val type = readSource(base + "theme/Type.kt")
        assertTrue(type.contains("val Typography.cardTitle"))
        assertTrue(type.contains("titleSmall.copy(fontWeight = FontWeight.Bold"))
        assertFalse(
            Regex("""text = relItem\.releaseYear,\s*color = colors\.textSecondary,\s*style = MaterialTheme\.typography\.labelSmall""")
                .containsMatchIn(card)
        )

        val search = readSource(base + "search/SearchScreen.kt")
        assertTrue(
            Regex("""text = item\.title,\s*style = MaterialTheme\.typography\.titleSmall\.copy\(fontWeight = FontWeight\.Bold\)""")
                .containsMatchIn(search)
        )
        assertFalse(
            Regex("""text = item\.title,\s*style = MaterialTheme\.typography\.titleMedium""").containsMatchIn(search)
        )
    }
}
