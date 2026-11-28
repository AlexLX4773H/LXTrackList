package com.lx.tracklist.data.remote

import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class Dead05NoTitleHacksTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `tmdb sync and detail refresh contain no per-title special cases`() {
        listOf(
            "src/main/kotlin/com/lx/tracklist/data/remote/TmdbSyncManager.kt",
            "src/main/kotlin/com/lx/tracklist/ui/detail/DetailViewModel.kt"
        ).forEach { path ->
            val src = readSource(path)
            assertFalse("$path still special-cases \"Dr. Hudson\"", src.contains("Dr. Hudson"))
            assertFalse("$path still special-cases \"Black Widow\"", src.contains("\"Black Widow\""))
            assertFalse("$path still special-cases TMDB ID 19345", src.contains("\"19345\""))
            assertFalse("$path still has the isTvContaminatedMovie hack", src.contains("isTvContaminatedMovie"))
        }
    }
}
