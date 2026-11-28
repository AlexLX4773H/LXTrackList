package com.lx.tracklist.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui11ColorWheelTest {

    @Test
    fun `ColorWheelPicker preserves hue via unkeyed remember, rememberUpdatedState, unclipped thumb, and swatch descriptions`() {
        val picker = (File("src/main/kotlin/com/lx/tracklist/ui/settings/ColorWheelPicker.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/settings/ColorWheelPicker.kt"))
            .readText()

        assertFalse(picker.contains("var hue by remember(selectedHex)"))
        assertTrue(picker.contains("var hue by remember { mutableFloatStateOf"))
        assertTrue(picker.contains("rememberUpdatedState(brightness)"))
        assertFalse(picker.contains("quickColors.forEach { (hex, _)"))
        assertTrue(picker.contains("contentDescription = \"\$name (\$hex)\""))
    }
}
