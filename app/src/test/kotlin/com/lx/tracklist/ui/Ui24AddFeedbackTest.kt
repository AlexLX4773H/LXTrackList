package com.lx.tracklist.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui24AddFeedbackTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `related add functions suspend returning Result and screens surface snackbar feedback`() {
        val viewModels = listOf(
            "src/main/kotlin/com/lx/tracklist/ui/home/HomeViewModel.kt",
            "src/main/kotlin/com/lx/tracklist/ui/library/LibraryViewModel.kt",
            "src/main/kotlin/com/lx/tracklist/ui/detail/DetailViewModel.kt"
        )
        viewModels.forEach { path ->
            val vm = readSource(path)
            assertTrue("$path should expose suspend fun addRelatedToLibrary returning Result<Long>", vm.contains("suspend fun addRelatedToLibrary(") && vm.contains("Result<Long>"))
        }

        val screens = listOf(
            "src/main/kotlin/com/lx/tracklist/ui/home/HomeScreen.kt",
            "src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt",
            "src/main/kotlin/com/lx/tracklist/ui/detail/DetailScreen.kt"
        )
        screens.forEach { path ->
            val src = readSource(path)
            assertTrue("$path should handle addRelatedToLibrary onSuccess", src.contains(".onSuccess"))
            assertTrue("$path should handle addRelatedToLibrary onFailure", src.contains(".onFailure"))
            assertTrue("$path should show snackbar feedback", src.contains("snackbarHostState.showSnackbar("))
        }

        val searchVm = readSource("src/main/kotlin/com/lx/tracklist/ui/search/SearchViewModel.kt")
        assertTrue(searchVm.contains("Couldn't add:"))
    }

    @Test
    fun `add related dialog status dropdown uses elevated surface and selected checkmark`() {
        val dialog = readSource("src/main/kotlin/com/lx/tracklist/ui/components/AddRelatedToLibraryDialog.kt")
        assertTrue(dialog.contains("containerColor = LXSurfaceElevated"))
        assertTrue(dialog.contains("Icons.Default.Check"))
        assertFalse(dialog.contains("Modifier.background(LXSurfaceBlack)"))
    }
}
