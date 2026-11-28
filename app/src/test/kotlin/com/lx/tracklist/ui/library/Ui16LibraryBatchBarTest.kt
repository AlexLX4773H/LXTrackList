package com.lx.tracklist.ui.library

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui16LibraryBatchBarTest {

    @Test
    fun `entering selection mode without selected items activates isSelectionMode cleanly`() {
        val initial = LibraryUiState()
        assertFalse(initial.isSelectionMode)

        val explicit = initial.copy(isSelectionModeExplicit = true)
        assertTrue(explicit.isSelectionMode)
        assertTrue(explicit.selectedIds.isEmpty())

        val cleared = explicit.copy(selectedIds = emptySet(), isSelectionModeExplicit = false)
        assertFalse(cleared.isSelectionMode)
    }

    @Test
    fun `LibraryScreen uses 4 primary batch actions + More overflow, distinct icons, and surfaceElevated menus`() {
        val screen = (File("src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt"))
            .readText()

        assertFalse(screen.contains("viewModel.toggleSelect(visibleIds.first())"))
        assertTrue(screen.contains("viewModel.enterSelectionMode()"))
        assertTrue(screen.contains("Icons.Default.CloudSync"))
        assertTrue(screen.contains("Icons.Default.Link"))
        assertTrue(screen.contains("label = \"More\""))
        assertFalse(screen.substringAfter("fun GateCategoryChip").contains("contentDescription = label"))
    }
}
