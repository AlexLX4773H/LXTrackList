package com.lx.tracklist.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lx.tracklist.ui.library.TagSelectionState
import com.lx.tracklist.ui.theme.LXBackgroundBlack
import com.lx.tracklist.ui.theme.LXErrorRed
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXTextSecondary

/**
 * Tri-state include / exclude checkbox shared by the Library tag filter, the Search & Discover
 * tag submenu and the game platform submenu (DEAD-04: previously duplicated in two files).
 */
@Composable
fun TriStateTagCheckbox(
    state: TagSelectionState,
    modifier: Modifier = Modifier
) {
    val boxSize = 20.dp
    val shape = RoundedCornerShape(4.dp)

    when (state) {
        TagSelectionState.UNSELECTED -> {
            Box(
                modifier = modifier
                    .size(boxSize)
                    .border(BorderStroke(1.5.dp, LXTextSecondary.copy(alpha = 0.6f)), shape)
                    .clip(shape)
            )
        }
        TagSelectionState.INCLUDED -> {
            Box(
                modifier = modifier
                    .size(boxSize)
                    .background(LXPrimaryGreen, shape)
                    .clip(shape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Included",
                    tint = LXBackgroundBlack,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        TagSelectionState.EXCLUDED -> {
            Box(
                modifier = modifier
                    .size(boxSize)
                    .background(LXErrorRed, shape)
                    .clip(shape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Excluded",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}
