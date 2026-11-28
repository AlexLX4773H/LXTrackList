package com.lx.tracklist.ui.library

import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Par13LibraryAiringFilterTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate source file $relativePath")
        return file.readText()
    }

    @Test
    fun oneShotCategoriesSkipOngoingStateInCycleAndCopy() {
        listOf(MediaType.GAME, MediaType.MOVIE, MediaType.MUSIC).forEach { type ->
            assertFalse(type.supportsOngoingAiringFilter())
            assertEquals(AiringFilterOption.NYA_ONLY, AiringFilterOption.ALL.nextFor(type))
            assertEquals(AiringFilterOption.EXCLUDE, AiringFilterOption.NYA_ONLY.nextFor(type))
            assertEquals(AiringFilterOption.ALL, AiringFilterOption.EXCLUDE.nextFor(type))

            val allCopy = resolveAiringFilterCopy(type, AiringFilterOption.ALL)
            assertEquals("Unreleased / Released", allCopy.title)
            assertNull(allCopy.badgeLabel)

            val nyaCopy = resolveAiringFilterCopy(type, AiringFilterOption.NYA_ONLY)
            assertEquals("Unreleased", nyaCopy.pillLabel)
            assertEquals("+Unreleased", nyaCopy.badgeLabel)

            val releasedCopy = resolveAiringFilterCopy(type, AiringFilterOption.EXCLUDE)
            assertEquals("Released", releasedCopy.pillLabel)
            assertEquals("Released", releasedCopy.badgeLabel)
        }
    }

    @Test
    fun watchReadAndMixedCategoriesUseExactPar13Labels() {
        listOf(MediaType.ANIME, MediaType.SHOW).forEach { type ->
            assertTrue(type.supportsOngoingAiringFilter())
            assertEquals(AiringFilterOption.AIRING_ONLY, AiringFilterOption.ALL.nextFor(type))
            assertEquals("+Airing", resolveAiringFilterCopy(type, AiringFilterOption.AIRING_ONLY).badgeLabel)
            assertEquals("+NYA", resolveAiringFilterCopy(type, AiringFilterOption.NYA_ONLY).badgeLabel)
            assertEquals("Finished", resolveAiringFilterCopy(type, AiringFilterOption.EXCLUDE).badgeLabel)
        }

        listOf(MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK).forEach { type ->
            assertTrue(type.supportsOngoingAiringFilter())
            assertEquals("Publishing / Not Yet Published", resolveAiringFilterCopy(type, AiringFilterOption.ALL).title)
            assertEquals("+Publishing", resolveAiringFilterCopy(type, AiringFilterOption.AIRING_ONLY).badgeLabel)
            assertEquals("+NYP", resolveAiringFilterCopy(type, AiringFilterOption.NYA_ONLY).badgeLabel)
            assertEquals("Finished", resolveAiringFilterCopy(type, AiringFilterOption.EXCLUDE).badgeLabel)
        }

        assertEquals("Ongoing / Unreleased", resolveAiringFilterCopy(null, AiringFilterOption.ALL).title)
        assertEquals("+Ongoing", resolveAiringFilterCopy(null, AiringFilterOption.AIRING_ONLY).badgeLabel)
        assertEquals("+Unreleased", resolveAiringFilterCopy(null, AiringFilterOption.NYA_ONLY).badgeLabel)
        assertEquals("Finished", resolveAiringFilterCopy(null, AiringFilterOption.EXCLUDE).badgeLabel)
    }

    @Test
    fun libraryScreenUsesGetCategoryIconForAiringRow() {
        val libraryScreen = readSource("src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt")
        assertTrue(libraryScreen.contains("resolvedExtraCategory?.let { getCategoryIcon(it) }"))
        assertFalse(libraryScreen.contains("Excluding / Hiding Ongoing"))
    }
}
