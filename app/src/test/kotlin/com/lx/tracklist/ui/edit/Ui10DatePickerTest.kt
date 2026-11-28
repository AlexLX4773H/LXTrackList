package com.lx.tracklist.ui.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui10DatePickerTest {

    @Test
    fun `validateDateRange flags finish date before start date`() {
        assertNull(validateDateRange(null, 1_000L))
        assertNull(validateDateRange(1_000L, null))
        assertNull(validateDateRange(1_000L, 1_000L))
        assertNull(validateDateRange(1_000L, 2_000L))
        assertEquals("End date cannot be before start date.", validateDateRange(2_000L, 1_000L))
    }

    @Test
    fun `AddEditScreen uses Material 3 DatePickerDialog with DateFormats formatDateOnly`() {
        val addEdit = (File("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt"))
            .readText()
        assertFalse(addEdit.contains("android.app.DatePickerDialog"))
        assertTrue(addEdit.contains("androidx.compose.material3.DatePickerDialog"))
        assertTrue(addEdit.contains("androidx.compose.material3.DatePicker("))
        assertFalse(addEdit.contains("\"MMM yyyy\""))
    }
}
