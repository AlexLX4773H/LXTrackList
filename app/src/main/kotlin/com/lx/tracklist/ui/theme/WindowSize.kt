package com.lx.tracklist.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration

/** Width (dp) at which every screen switches to its tablet layout (SIZ-10). */
const val TABLET_BREAKPOINT_DP = 600

/** One tablet breakpoint for the whole app, so the shell and each screen agree (SIZ-10). */
@Composable
@ReadOnlyComposable
fun isTabletLayout(): Boolean = LocalConfiguration.current.screenWidthDp >= TABLET_BREAKPOINT_DP
