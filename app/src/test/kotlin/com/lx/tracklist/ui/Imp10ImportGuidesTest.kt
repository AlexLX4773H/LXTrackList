package com.lx.tracklist.ui

import com.lx.tracklist.ui.settings.ImportGuideCopy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Imp10ImportGuidesTest {

    @Test
    fun `import guides reference Pick File button MAL XML for AniList subcategories and Aniyomi scope`() {
        assertFalse(ImportGuideCopy.MAL_IMPORT_STEP.contains("Pick & Import File"))
        assertTrue(ImportGuideCopy.MAL_IMPORT_STEP.contains(ImportGuideCopy.PICK_FILE_BUTTON_LABEL))

        assertTrue(ImportGuideCopy.ANILIST_FORMAT_BADGE.contains("XML"))
        assertFalse(ImportGuideCopy.ANILIST_STEP_3.contains(".json"))
        assertTrue(ImportGuideCopy.ANILIST_STEP_3.contains(ImportGuideCopy.PICK_FILE_BUTTON_LABEL))

        assertTrue(ImportGuideCopy.TACHIYOMI_OVERVIEW.contains("Aniyomi: manga library only"))
        assertFalse(ImportGuideCopy.TACHIYOMI_IMPORT_STEP.contains("Pick & Import File"))
        assertFalse(ImportGuideCopy.TACHIYOMI_IMPORT_STEP.contains("custom categories"))
        assertTrue(ImportGuideCopy.TACHIYOMI_IMPORT_STEP.contains("subcategories"))
        assertTrue(ImportGuideCopy.TACHIYOMI_IMPORT_STEP.contains(ImportGuideCopy.PICK_FILE_BUTTON_LABEL))
    }
}
