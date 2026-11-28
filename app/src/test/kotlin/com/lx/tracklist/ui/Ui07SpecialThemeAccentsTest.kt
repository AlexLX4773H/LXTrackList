package com.lx.tracklist.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui07SpecialThemeAccentsTest {

    private fun readUi(rel: String): String =
        (File("src/main/kotlin/com/lx/tracklist/ui/$rel")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/$rel"))
            .readText()

    @Test
    fun `tabs top bar and navigation use shared theme accent token for special themes`() {
        val tabs = readUi("components/StatusFilterTabs.kt")
        val topNav = readUi("components/TopNavBar.kt")
        val nav = readUi("navigation/AppNavigation.kt")

        assertFalse(tabs.contains("Color(0xFFF87171)"))
        assertTrue(tabs.contains("com.lx.tracklist.ui.theme.LXAccent"))

        assertFalse(topNav.contains("Color(0xFFFC8181)"))
        assertTrue(topNav.contains("com.lx.tracklist.ui.theme.LXAccent"))

        assertFalse(nav.contains("Color(0xFFFC8181)"))
        assertFalse(nav.contains("Color(0xFFF6E05E)"))
        assertTrue(nav.contains("com.lx.tracklist.ui.theme.LXAccent"))
    }
}
