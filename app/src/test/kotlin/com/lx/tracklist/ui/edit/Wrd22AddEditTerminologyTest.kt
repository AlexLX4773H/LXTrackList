package com.lx.tracklist.ui.edit

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Tests WRD-22 Add/Edit terminology standardization. */
class Wrd22AddEditTerminologyTest {

    @Test
    fun `add edit screen avoids legacy foreign database, TVDb, alternative titles, and summary synonyms`() {
        val candidates = listOf(
            File("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt"),
            File("app/src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt")
        )
        val source = candidates.first { it.exists() }.readText()

        assertFalse(source.contains("\"Foreign Database"))
        assertFalse(source.contains("\"Edit Foreign Database"))
        assertFalse(source.contains("foreign database ID"))
        assertFalse(source.contains("Alternative Titles:"))
        assertFalse(source.contains("\"TVDb\""))
        assertFalse(source.contains("\"Cover preview\""))
        assertFalse(source.contains("\"Select date\""))
        assertTrue(source.contains("\"External Database Information\""))
        assertTrue(source.contains("\"External ID\""))
        assertTrue(source.contains("\"External Source\""))
        assertTrue(source.contains("\"Alternate Titles:\""))
        assertTrue(source.contains("\"Description\""))
    }
}
