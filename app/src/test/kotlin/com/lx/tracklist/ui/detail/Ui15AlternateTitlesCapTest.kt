package com.lx.tracklist.ui.detail

import com.lx.tracklist.data.model.MetadataMergeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui15AlternateTitlesCapTest {

    @Test
    fun `capAlternateTitles deduplicates case-insensitively and caps at 10`() {
        val raw = listOf("Alpha", "alpha", "  ", "Beta", "Gamma", "Delta", "Epsilon", "Zeta", "Eta", "Theta", "Iota", "Kappa", "Lambda")
        val capped = MetadataMergeRules.capAlternateTitles(raw)
        assertEquals(10, capped.size)
        assertEquals(listOf("Alpha", "Beta", "Gamma", "Delta", "Epsilon", "Zeta", "Eta", "Theta", "Iota", "Kappa"), capped)
    }

    @Test
    fun `DetailScreen uses DetailAlternateTitlesBlock capping initial list at 2 with +N more toggle`() {
        val detail = (File("src/main/kotlin/com/lx/tracklist/ui/detail/DetailScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/detail/DetailScreen.kt"))
            .readText()
        assertTrue(detail.contains("DetailAlternateTitlesBlock(altTitles = altTitles)"))
        assertTrue(detail.contains("altTitles.take(2)"))
        assertTrue(detail.contains("+\${altTitles.size - 2} more"))
    }
}
