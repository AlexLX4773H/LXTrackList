package com.lx.tracklist.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui08BottomSheetsTest {

    private fun readUi(rel: String): String =
        (File("src/main/kotlin/com/lx/tracklist/ui/$rel")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/$rel"))
            .readText()

    @Test
    fun `bottom sheet submenus apply navigationBarsPadding, shared drag handle, and clipped mode cards`() {
        val discovery = readUi("search/SearchDiscoverySheet.kt")
        assertTrue(discovery.contains(".navigationBarsPadding()"))
        assertTrue(discovery.contains("heightIn(min = 42.dp)"))
        assertFalse(discovery.contains("modifier = modifier.height(42.dp)"))

        assertTrue(readUi("search/GamePlatformsSubMenu.kt").contains(".navigationBarsPadding()"))
        assertTrue(readUi("search/SearchDiscoveryLanguageSubMenu.kt").contains(".navigationBarsPadding()"))

        val sgd = readUi("components/SteamGridDbPickerSheet.kt")
        assertTrue(sgd.contains("dragHandle = {"))
        assertTrue(sgd.contains(".width(36.dp)"))
        assertTrue(sgd.contains(".navigationBarsPadding()"))

        assertTrue(readUi("search/GameDiscoveryContent.kt").contains(".clip(cardShape)"))
        assertTrue(readUi("search/MusicDiscoveryContent.kt").contains(".clip(cardShape)"))
    }
}
