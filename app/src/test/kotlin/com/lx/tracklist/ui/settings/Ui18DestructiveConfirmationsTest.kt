package com.lx.tracklist.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui18DestructiveConfirmationsTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `clear entire image cache requires impact-stating confirmation and busy guard`() {
        val screen = readSource("src/main/kotlin/com/lx/tracklist/ui/settings/SettingsScreen.kt")
        val vm = readSource("src/main/kotlin/com/lx/tracklist/ui/settings/SettingsViewModel.kt")

        assertTrue(screen.contains("showClearEntireCacheConfirmDialog"))
        assertTrue(screen.contains("Deletes \${state.coverCacheSizeFormatted}"))
        assertTrue(screen.contains("!state.isClearingCoverCache"))
        assertTrue(vm.contains("val isClearingCoverCache: Boolean = false"))
        assertTrue(vm.contains("if (_uiState.value.isClearingCoverCache || _uiState.value.isReindexingCovers) return"))

        val option2Block = screen.substringAfter("// Option 2: Clear Entire Cache")
            .substringBefore("shape = lxCardShape()") // SIZ-09: cards read the theme shape
        assertFalse(
            "Option 2 card click must open confirmation instead of invoking onClearCoverCache() directly",
            option2Block.contains("onClearCoverCache()")
        )
    }

    @Test
    fun `duplicate merge and category deletion keep confirmation and busy guards`() {
        val screen = readSource("src/main/kotlin/com/lx/tracklist/ui/settings/SettingsScreen.kt")
        val vm = readSource("src/main/kotlin/com/lx/tracklist/ui/settings/SettingsViewModel.kt")

        assertTrue(screen.contains("enabled = !state.isMergingDuplicates"))
        assertTrue(screen.contains("countLabel"))
        assertTrue(vm.contains("if (current.isMergingDuplicates || current.isScanningDuplicates) return"))
    }
}
