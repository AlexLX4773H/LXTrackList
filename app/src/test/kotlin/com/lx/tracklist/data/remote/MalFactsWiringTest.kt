package com.lx.tracklist.data.remote

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Both ways an anime's metadata is refreshed check stale AniList data against MAL. */
class MalFactsWiringTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `the Refresh Metadata button and the library sync both use MalAnimeFacts`() {
        listOf(
            "src/main/kotlin/com/lx/tracklist/ui/detail/DetailViewModel.kt",
            "src/main/kotlin/com/lx/tracklist/data/remote/JikanSyncManager.kt"
        ).forEach { path ->
            assertTrue("$path does not check stale anime data against MAL", readSource(path).contains("MalAnimeFacts.enrichAnime("))
        }
    }
}
