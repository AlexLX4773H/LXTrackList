package com.lx.tracklist.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz07SwatchesTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    private val base = "src/main/kotlin/com/lx/tracklist/ui/"

    @Test
    fun `color swatches share one composable and avatar previews are 64dp`() {
        val common = readSource(base + "components/LXCommon.kt")
        assertTrue(common.contains("fun ColorSwatch("))
        assertTrue(common.contains("contrastTextOn"))

        assertTrue(readSource(base + "home/HomeScreen.kt").contains("ColorSwatch("))
        assertTrue(readSource(base + "settings/SettingsScreen.kt").contains("ColorSwatch("))

        val switcher = readSource(base + "components/UserSwitcherSheet.kt")
        assertEquals(4, Regex("""ColorSwatch\(""").findAll(switcher).count())
        assertTrue(!switcher.contains(".size(34.dp)"))
        assertTrue(!switcher.contains(".size(56.dp)"))
        assertTrue(!switcher.contains("headlineSmall"))
    }
}
