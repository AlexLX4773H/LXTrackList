package com.lx.tracklist.ui.edit

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Dead06FranchisePreservedTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `applying a game sync result keeps franchise data and the columns stay in the model`() {
        val vm = readSource("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditViewModel.kt")
        assertTrue(vm.contains("isGameFranchise = current.isGameFranchise,\n") || vm.contains("isGameFranchise = current.isGameFranchise,\r\n"))
        assertTrue(vm.contains("gameSeriesEntries = current.gameSeriesEntries"))
        assertFalse(
            "Game sync apply must not reset franchise data",
            Regex("""gamePlatforms = mergedPlatforms,\s*isGameFranchise = false""").containsMatchIn(vm)
        )

        val entry = readSource("src/main/kotlin/com/lx/tracklist/data/model/MediaEntry.kt")
        assertTrue(entry.contains("val isGameFranchise: Boolean = false"))
        assertTrue(entry.contains("val gameSeriesEntriesJson: String? = null"))
        assertTrue(entry.contains("fun getFranchiseProgressSummary()"))
    }
}
