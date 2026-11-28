package com.lx.tracklist.ui.edit

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui21LockedFieldsTapTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `locked external id and score fields have transparent tap overlay`() {
        val screen = readSource("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt")
        val overlayCount = Regex("""\.matchParentSize\(\)\s*\.clickable\s*\{\s*showForeignDbWarningDialog\s*=\s*true\s*\}""")
            .findAll(screen)
            .count()
        assertTrue("Expected at least 2 locked-field tap overlays (External ID & External Score), found $overlayCount", overlayCount >= 2)
    }
}
