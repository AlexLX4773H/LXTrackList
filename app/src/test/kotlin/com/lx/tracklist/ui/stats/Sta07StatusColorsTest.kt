package com.lx.tracklist.ui.stats

import androidx.compose.ui.graphics.Color
import com.lx.tracklist.data.model.MediaStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Sta07StatusColorsTest {

    @Test
    fun `stats screen uses fixed stats palette and detail screen keeps theme statusColor`() {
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
        assertTrue(statsText.contains("statsStatusColor("))
        assertFalse(
            "StatsScreen should not use theme-driven status colors",
            statsText.contains("com.lx.tracklist.ui.theme.statusColor(")
        )
        assertTrue(detailText.contains("com.lx.tracklist.ui.theme.statusColor(status)"))
    }

    @Test
    fun `stats status palette matches MAL reference colors`() {
        assertEquals(Color(0xFF35B64F), statsStatusColor(MediaStatus.WATCHING))
        assertEquals(Color(0xFF3F68CF), statsStatusColor(MediaStatus.COMPLETED))
        assertEquals(Color(0xFFE8BB17), statsStatusColor(MediaStatus.ON_HOLD))
        assertEquals(Color(0xFFC9393B), statsStatusColor(MediaStatus.DROPPED))
        assertEquals(Color(0xFF9A9A9A), statsStatusColor(MediaStatus.PLAN_TO_WATCH))
    }

    @Test
    fun `stats status colors are all distinct`() {
        val colors = MediaStatus.entries.map { statsStatusColor(it) }
        assertEquals(MediaStatus.entries.size, colors.toSet().size)
        assertNotEquals(statsStatusColor(MediaStatus.WATCHING), statsStatusColor(MediaStatus.COMPLETED))
    }
}
