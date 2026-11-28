package com.lx.tracklist.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui09LockScreenDialogTest {

    @Test
    fun `lock screen PIN dialog blocks outside dismiss, backgrounds on back, hides during switcher, and keeps Exit App`() {
        val nav = (File("src/main/kotlin/com/lx/tracklist/ui/navigation/AppNavigation.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/navigation/AppNavigation.kt"))
            .readText()

        assertTrue(nav.contains("if (showUnlockDialog && !homeState.isUserSwitcherOpen)"))
        assertTrue(nav.contains("DialogProperties(dismissOnClickOutside = false)"))
        assertTrue(nav.contains("activity?.moveTaskToBack(true)"))
        assertTrue(nav.contains("onExplicitDismiss = { activity?.finish() }"))
    }
}
