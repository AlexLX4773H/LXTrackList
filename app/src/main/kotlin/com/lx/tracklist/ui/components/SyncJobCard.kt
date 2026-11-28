package com.lx.tracklist.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lx.tracklist.data.remote.SyncJobBadgeState
import com.lx.tracklist.data.remote.SyncJobUiState
import com.lx.tracklist.ui.theme.LocalLXColors

enum class SyncJobActionStyle {
    PRIMARY,
    SECONDARY,
    DESTRUCTIVE
}

data class SyncJobAction(
    val label: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val isLoading: Boolean = false,
    val style: SyncJobActionStyle = SyncJobActionStyle.PRIMARY,
    val weight: Float = 1f
)

@Composable
fun SyncJobStatusBadge(
    badgeState: SyncJobBadgeState,
    modifier: Modifier = Modifier
) {
    val colors = LocalLXColors.current
    val badgeColor = when (badgeState) {
        SyncJobBadgeState.SYNCING,
        SyncJobBadgeState.RESOLVING -> colors.primary
        SyncJobBadgeState.READY,
        SyncJobBadgeState.NOT_LINKED -> colors.textSecondary
        SyncJobBadgeState.KEY_NEEDED -> colors.warning
        SyncJobBadgeState.ERROR -> colors.error
    }
    LXBadge(text = badgeState.label, color = badgeColor, modifier = modifier)
}

/**
 * Unified External Sync Job card built on [LXCard] with fixed section order:
 * header (icon, single-line title, badge) -> description -> optional supporting content ->
 * progress block -> last-run / warning / error row -> actions.
 */
@Composable
fun SyncJobCard(
    title: String,
    description: String,
    icon: ImageVector,
    state: SyncJobUiState,
    primaryActions: List<SyncJobAction>,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    monospaceLastRun: Boolean = false,
    supportingContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val colors = LocalLXColors.current
    val resolvedAccent = accentColor ?: colors.primary

    LXCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Header: icon + title (maxLines = 1) + standardized badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = resolvedAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                SyncJobStatusBadge(badgeState = state.badge)
            }

            // 2. Description
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            // Optional provider-specific body (attribution banner, MAL account card/switch, tips)
            supportingContent?.invoke(this)

            // 3. Progress block (when running)
            if (state.isRunning) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceElevated)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.progressSummaryText,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        if (state.totalCount > 0) {
                            Text(
                                text = "${(state.progressFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = resolvedAccent
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.progressTrack)
                    ) {
                        if (state.totalCount > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(state.progressFraction)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(resolvedAccent)
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxSize(),
                                color = resolvedAccent,
                                trackColor = colors.progressTrack
                            )
                        }
                    }

                    val activeItemText = when {
                        state.currentTitle.isNotBlank() -> "Current: ${state.currentTitle}"
                        state.totalCount > 0 && !state.statusMessage.isNullOrBlank() -> state.statusMessage
                        else -> null
                    }
                    if (!activeItemText.isNullOrBlank()) {
                        Text(
                            text = activeItemText,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    state.pendingDetailsText?.let { pendingLine ->
                        Text(
                            text = pendingLine,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                // 4. Last-run / warning / error row
                if (!state.warningHint.isNullOrBlank()) {
                    Text(
                        text = state.warningHint,
                        style = MaterialTheme.typography.labelMedium.copy(color = colors.warning),
                    )
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.error.copy(alpha = 0.14f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = colors.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = colors.error,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else if (!state.lastRunSummary.isNullOrBlank()) {
                    if (monospaceLastRun) {
                        Text(
                            text = state.lastRunSummary,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = colors.textSecondary
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.primary.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = state.lastRunSummary,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 5. Actions row
                if (primaryActions.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        primaryActions.forEach { action ->
                            val actionModifier = if (primaryActions.size == 1) {
                                Modifier.fillMaxWidth()
                            } else {
                                Modifier.weight(action.weight)
                            }
                            SyncJobActionButton(
                                action = action,
                                accentColor = resolvedAccent,
                                modifier = actionModifier
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncJobActionButton(
    action: SyncJobAction,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalLXColors.current
    val shape = RoundedCornerShape(8.dp)
    val contentColorOnAccent = colors.onAccent

    when (action.style) {
        SyncJobActionStyle.PRIMARY -> {
            Button(
                onClick = action.onClick,
                enabled = action.enabled && !action.isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = contentColorOnAccent,
                    disabledContainerColor = colors.surfaceElevated,
                    disabledContentColor = colors.textSecondary
                ),
                shape = shape,
                modifier = modifier
            ) {
                SyncJobActionLabel(action = action, indicatorColor = contentColorOnAccent, bold = true)
            }
        }
        SyncJobActionStyle.SECONDARY -> {
            OutlinedButton(
                onClick = action.onClick,
                enabled = action.enabled && !action.isLoading,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = accentColor,
                    disabledContentColor = colors.textSecondary
                ),
                border = BorderStroke(
                    1.dp,
                    if (action.enabled) accentColor.copy(alpha = 0.5f) else colors.border
                ),
                shape = shape,
                modifier = modifier
            ) {
                SyncJobActionLabel(action = action, indicatorColor = accentColor, bold = false)
            }
        }
        SyncJobActionStyle.DESTRUCTIVE -> {
            OutlinedButton(
                onClick = action.onClick,
                enabled = action.enabled && !action.isLoading,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = colors.error,
                    disabledContentColor = colors.textSecondary
                ),
                border = BorderStroke(
                    1.dp,
                    if (action.enabled) colors.error.copy(alpha = 0.5f) else colors.border
                ),
                shape = shape,
                modifier = modifier
            ) {
                SyncJobActionLabel(action = action, indicatorColor = colors.error, bold = false)
            }
        }
    }
}

@Composable
private fun SyncJobActionLabel(
    action: SyncJobAction,
    indicatorColor: Color,
    bold: Boolean
) {
    if (action.isLoading) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = indicatorColor,
            strokeWidth = 2.dp
        )
        Spacer(modifier = Modifier.width(6.dp))
    } else if (action.icon != null) {
        Icon(
            imageVector = action.icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
    }
    Text(
        text = action.label,
        style = MaterialTheme.typography.bodySmall.copy(
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
