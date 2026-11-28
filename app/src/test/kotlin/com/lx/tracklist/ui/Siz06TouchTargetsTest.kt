package com.lx.tracklist.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz06TouchTargetsTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `small card actions and filter remove icons enforce 48dp touch targets and themed fab clips to shape`() {
        val mediaCard = readSource("src/main/kotlin/com/lx/tracklist/ui/components/MediaCard.kt")
        val minSizeCount = Regex("""\.minimumInteractiveComponentSize\(\)""").findAll(mediaCard).count()
        assertTrue("Expected at least 7 minimumInteractiveComponentSize calls in MediaCard, found $minSizeCount", minSizeCount >= 7)

        val discovery = readSource("src/main/kotlin/com/lx/tracklist/ui/search/SearchDiscoverySheet.kt")
        assertTrue(discovery.contains(".minimumInteractiveComponentSize()"))

        val fab = readSource("src/main/kotlin/com/lx/tracklist/ui/components/ThemedFloatingActionButton.kt")
        val clipCount = Regex("""\.clip\(CircleShape\)""").findAll(fab).count()
        assertTrue("Expected all 4 themed FABs to clip to CircleShape, found $clipCount", clipCount >= 4)
    }
}
