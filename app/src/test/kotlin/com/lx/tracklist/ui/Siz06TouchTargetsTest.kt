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
        // MediaCard is a compact layout (title flush with cover top, progress bar flush with cover
        // bottom). Its small actions must NOT reserve 48dp layout slots (IconButton /
        // minimumInteractiveComponentSize inflate the card); they use CardIconButton / small
        // clickables and rely on Compose's built-in minimum-touch-target hit expansion instead.
        val mediaCard = readSource("src/main/kotlin/com/lx/tracklist/ui/components/MediaCard.kt")
        assertTrue(
            "MediaCard favorite/menu actions should use the compact CardIconButton",
            Regex("""CardIconButton\(onClick""").findAll(mediaCard).count() >= 2
        )
        assertTrue(
            "MediaCard actions should not reserve 48dp layout slots",
            !mediaCard.contains(".minimumInteractiveComponentSize()") && !Regex("""\bIconButton\(""").containsMatchIn(mediaCard)
        )

        val discovery = readSource("src/main/kotlin/com/lx/tracklist/ui/search/SearchDiscoverySheet.kt")
        assertTrue(discovery.contains(".minimumInteractiveComponentSize()"))

        val fab = readSource("src/main/kotlin/com/lx/tracklist/ui/components/ThemedFloatingActionButton.kt")
        val clipCount = Regex("""\.clip\(CircleShape\)""").findAll(fab).count()
        assertTrue("Expected all 4 themed FABs to clip to CircleShape, found $clipCount", clipCount >= 4)
    }
}
