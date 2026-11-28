package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.library.LibrarySortOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class Wrd01RepeatWordingTest {

    @Test
    fun librarySortOptionUsesNeutralAndMediaTypeRepeatVerbsWithoutHyphens() {
        assertEquals("Most Repeated", LibrarySortOption.REWATCH_DESC.displayName)
        assertEquals("Most Repeated", LibrarySortOption.REWATCH_DESC.getDisplayLabel(null))
        assertEquals("Most Rewatched", LibrarySortOption.REWATCH_DESC.getDisplayLabel(MediaType.ANIME))
        assertEquals("Most Reread", LibrarySortOption.REWATCH_DESC.getDisplayLabel(MediaType.MANGA))
        assertEquals("Most Replayed", LibrarySortOption.REWATCH_DESC.getDisplayLabel(MediaType.GAME))
        assertEquals("Most Relistened", LibrarySortOption.REWATCH_DESC.getDisplayLabel(MediaType.MUSIC))
    }

    @Test
    fun noHardcodedRewatchingOrHyphenatedRereadLiteralsOutsideMediaType() {
        val uiRoot = listOf(File("src/main/kotlin/com/lx/tracklist/ui"), File("app/src/main/kotlin/com/lx/tracklist/ui"))
            .firstOrNull { it.exists() }
            ?: error("Could not locate ui source directory")

        val forbiddenRegex = Regex(""""[^"]*(REWATCHING|Rewatching|Re-read|Re-watch)[^"]*"""")
        val offenders = mutableListOf<String>()
        uiRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                if (!line.trimStart().startsWith("//") && forbiddenRegex.containsMatchIn(line)) {
                    offenders.add("${file.name}:${idx + 1}: ${line.trim()}")
                }
            }
        }
        assertEquals("Unexpected hardcoded repeat wording literals:\n${offenders.joinToString("\n")}", emptyList<String>(), offenders)
    }
}
