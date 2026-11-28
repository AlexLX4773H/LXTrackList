package com.lx.tracklist.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.theme.LocalLXColors

internal fun formatIncrementPromptActions(mediaType: MediaType): Pair<String, String> {
    val statusLabel = MediaStatus.WATCHING.getDisplayLabel(mediaType)
    val planLabel = MediaStatus.PLAN_TO_WATCH.getDisplayLabel(mediaType)
    return "Start $statusLabel" to "Keep as $planLabel"
}

/**
 * Confirmation prompt shown before incrementing progress on a Plan-to-Watch/Read/Play entry
 * so the user can choose to start it (move to Watching/Reading/Playing) or keep its Plan status.
 */
@Composable
fun ChangeStatusOnIncrementDialog(
    entry: MediaEntry,
    onChangeStatus: () -> Unit,
    onKeepPlanStatus: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalLXColors.current
    val statusLabel = MediaStatus.WATCHING.getDisplayLabel(entry.mediaType)
    val planLabel = MediaStatus.PLAN_TO_WATCH.getDisplayLabel(entry.mediaType)
    val (startActionLabel, keepActionLabel) = formatIncrementPromptActions(entry.mediaType)

    LXDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = colors.primary)
                Text(
                    text = "Start $statusLabel?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "\"${entry.title}\" is currently in $planLabel. Would you like to change its status to $statusLabel?",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Adding progress indicates you have started this title.",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onChangeStatus,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onAccent
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = startActionLabel,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onKeepPlanStatus,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = keepActionLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        }
    )
}
