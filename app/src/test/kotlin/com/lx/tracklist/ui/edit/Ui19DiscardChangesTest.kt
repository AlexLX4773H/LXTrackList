package com.lx.tracklist.ui.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui19DiscardChangesTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `normalizedForDirtyCheck ignores transient flags and detects content edits`() {
        val base = AddEditUiState(title = "Steins;Gate", currentEpisodes = 12)
        val saving = base.copy(isSaving = true, errorMessage = "tmp", startDateClearedByUser = true)
        assertEquals(base.normalizedForDirtyCheck(), saving.normalizedForDirtyCheck())

        val edited = base.copy(currentEpisodes = 13)
        assertNotEquals(base.normalizedForDirtyCheck(), edited.normalizedForDirtyCheck())
    }

    @Test
    fun `add edit screen intercepts back navigation with destructive discard confirmation`() {
        val screen = readSource("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt")
        val vm = readSource("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditViewModel.kt")

        assertTrue(vm.contains("fun hasUnsavedChanges(): Boolean"))
        assertTrue(screen.contains("BackHandler(onBack = handleBackRequest)"))
        assertTrue(screen.contains("IconButton(onClick = handleBackRequest)"))
        assertTrue(screen.contains("title = \"Discard changes?\""))
        assertTrue(screen.contains("confirmText = \"Discard\""))
        assertTrue(screen.contains("destructive = true"))
    }
}
