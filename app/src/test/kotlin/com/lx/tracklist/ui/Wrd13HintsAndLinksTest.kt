package com.lx.tracklist.ui

import com.lx.tracklist.ui.search.formatSearchInitialHint
import com.lx.tracklist.ui.settings.RELEASE_GITHUB_ACTION_LABEL
import com.lx.tracklist.util.formatReleaseNotesLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests WRD-13 hint accuracy, consistent GitHub release action wording, and Markdown stripping. */
class Wrd13HintsAndLinksTest {

    @Test
    fun `search initial hint points to top right menu for every category`() {
        val hint = formatSearchInitialHint()
        assertTrue(hint.contains("top right"))
        assertFalse(hint.contains("top left"))
    }

    @Test
    fun `release action label is standardized and release notes strip Markdown headings and bullets`() {
        assertEquals("View Release on GitHub", RELEASE_GITHUB_ACTION_LABEL)

        val rawNotes = """
            ## What's New
            - **Fast sync** via [API](https://example.com)
            * Added __dark__ `config`
            ### Fixes
            + Minor polish
        """.trimIndent()

        val lines = formatReleaseNotesLines(rawNotes)
        assertEquals(
            listOf(
                "What's New",
                "• Fast sync via API",
                "• Added dark config",
                "Fixes",
                "• Minor polish"
            ),
            lines
        )
    }
}
