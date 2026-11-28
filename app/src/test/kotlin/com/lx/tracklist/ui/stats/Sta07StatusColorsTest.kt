package com.lx.tracklist.ui.stats

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Sta07StatusColorsTest {

    @Test
    fun `stats and detail screens use shared theme statusColor without hard-coded MAL hex constants`() {
        val statsFile = File("src/main/kotlin/com/lx/tracklist/ui/stats/StatsScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/stats/StatsScreen.kt")
        val detailFile = File("src/main/kotlin/com/lx/tracklist/ui/detail/DetailScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/detail/DetailScreen.kt")

        val statsText = statsFile.readText()
        val detailText = detailFile.readText()

        listOf("0xFF2ECC71", "0xFF7F8C8D", "0xFF2980B9", "0xFFF1C40F", "0xFFE74C3C").forEach { hex ->
            assertFalse("StatsScreen still contains $hex", statsText.contains(hex))
        }
        assertTrue(statsText.contains("com.lx.tracklist.ui.theme.statusColor("))
        assertTrue(detailText.contains("com.lx.tracklist.ui.theme.statusColor(status)"))
    }
}
