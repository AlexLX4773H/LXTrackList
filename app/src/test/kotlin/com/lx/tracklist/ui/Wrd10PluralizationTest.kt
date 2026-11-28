package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.detail.formatRelatedUnitsInfo
import com.lx.tracklist.util.plural
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Wrd10PluralizationTest {

    @Test
    fun pluralHelperAndRelatedUnitsHandleSingularAndPluralCounts() {
        assertEquals("1 Episode", plural(1, "Episode"))
        assertEquals("12 Episodes", plural(12, "Episode"))
        assertEquals("1 try", plural(1, "try", "tries"))
        assertEquals("2 tries", plural(2, "try", "tries"))

        assertEquals("1 Episode", formatRelatedUnitsInfo(MediaType.ANIME, isLightNovel = false, totalUnits = 1, totalVolumes = null, durationMinutes = null))
        assertEquals("1 Chapter • 1 Volume", formatRelatedUnitsInfo(MediaType.MANGA, isLightNovel = false, totalUnits = 1, totalVolumes = 1, durationMinutes = null))
        assertEquals("1 Page", formatRelatedUnitsInfo(MediaType.BOOK, isLightNovel = false, totalUnits = 1, totalVolumes = null, durationMinutes = null))
    }

    @Test
    fun libraryAndPasskeyCopyRespectWrd10PluralAndSentenceCaseRules() {
        val uiRoot = listOf(File("src/main/kotlin/com/lx/tracklist/ui"), File("app/src/main/kotlin/com/lx/tracklist/ui"))
            .firstOrNull { it.exists() }
            ?: error("Could not locate ui source directory")

        val library = File(uiRoot, "library/LibraryScreen.kt").readText()
        assertTrue(library.contains("\"\${state.selectedIds.size} selected\""))
        assertFalse(library.contains("\"\${state.selectedIds.size} Selected\""))
        assertTrue(library.contains("if (selectedCount == 1) \"Delete\" else \"Delete \$selectedCount\""))
        assertTrue(library.contains("plural(state.selectedIds.size, \"entry\", \"entries\")"))

        val passkeyDialog = File(uiRoot, "components/PasskeyVerificationDialog.kt").readText()
        assertTrue(passkeyDialog.contains("plural(left, \"try\", \"tries\")"))
    }
}
