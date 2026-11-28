package com.lx.tracklist.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui12ThemesPageTest {

    private fun readUi(rel: String): String =
        (File("src/main/kotlin/com/lx/tracklist/ui/$rel")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/$rel"))
            .readText()

    @Test
    fun `Themes page and editor use OpenDocument with local persistence, horizontalScroll swatches, and Reset confirmation`() {
        val themes = readUi("settings/ThemesContent.kt")
        val editor = readUi("settings/CustomThemeEditorDialog.kt")

        assertFalse(themes.contains("ActivityResultContracts.GetContent()"))
        assertFalse(editor.contains("ActivityResultContracts.GetContent()"))
        assertTrue(themes.contains("ActivityResultContracts.OpenDocument()"))
        assertTrue(editor.contains("ActivityResultContracts.OpenDocument()"))
        assertTrue(themes.contains("persistPickedWallpaper(context, uri)"))
        assertTrue(editor.contains("persistPickedWallpaper(context, uri)"))
        assertTrue(themes.contains("title = \"Reset Theme?\""))
        assertTrue(themes.contains(".horizontalScroll(rememberScrollState())"))
    }
}
