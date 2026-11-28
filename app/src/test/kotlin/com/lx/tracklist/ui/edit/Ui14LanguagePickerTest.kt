package com.lx.tracklist.ui.edit

import com.lx.tracklist.ui.search.OriginalLanguageRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui14LanguagePickerTest {

    @Test
    fun `formatLanguageFieldValue omits duplicate flag and globe emojis`() {
        assertEquals("Japanese (ja)", formatLanguageFieldValue("ja"))
        assertEquals("xyz", formatLanguageFieldValue("xyz"))
        assertEquals("None (Not specified)", formatLanguageFieldValue(null))
    }

    @Test
    fun `shouldOfferCustomLanguageCode only triggers on 2-3 letter ISO codes with zero matches`() {
        val japMatches = listOfNotNull(OriginalLanguageRegistry.findByCode("ja"))
        assertFalse(shouldOfferCustomLanguageCode("jap", japMatches))
        assertFalse(shouldOfferCustomLanguageCode("a", emptyList<Any>()))
        assertFalse(shouldOfferCustomLanguageCode("klingon", emptyList<Any>()))
        assertFalse(shouldOfferCustomLanguageCode("12", emptyList<Any>()))
        assertTrue(shouldOfferCustomLanguageCode("tlh", emptyList<Any>()))
        assertTrue(shouldOfferCustomLanguageCode("eo", emptyList<Any>()))

        val picker = (File("src/main/kotlin/com/lx/tracklist/ui/edit/OriginalLanguagePickerDialog.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/edit/OriginalLanguagePickerDialog.kt"))
            .readText()
        assertFalse(picker.contains("IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp))"))
    }
}
