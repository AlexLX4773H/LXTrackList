package com.lx.tracklist.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lx.tracklist.ui.theme.LXBackgroundBlack
import com.lx.tracklist.ui.theme.LXBorder
import com.lx.tracklist.ui.theme.LXErrorRed
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXSurfaceBlack
import com.lx.tracklist.ui.theme.LXSurfaceElevated
import com.lx.tracklist.ui.theme.LXTextPrimary
import com.lx.tracklist.ui.theme.LXTextSecondary
import com.lx.tracklist.util.DurationFormatter
import kotlin.math.roundToInt

/**
 * Shared Watch Position editor used by both Add/Edit and Entity Detail progress dialogs.
 * Displays live formatted duration + percentage preview, fractional runtime quick-select chips
 * when [runtimeMinutes] is positive, and a Clear button whenever a position or draft text exists.
 */
@Composable
fun PlaybackTimeInputSection(
    rawText: String,
    onRawTextChange: (String) -> Unit,
    previewSeconds: Int?,
    runtimeMinutes: Int?,
    errorText: String?,
    onSelectPresetMinutes: (Int?) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    onImeDone: () -> Unit = {},
    fieldLabel: String = "Watch Position (min or m:ss)",
    chipHeight: Dp = 32.dp,
    containerColor: Color = LXSurfaceElevated,
    borderColor: Color? = null
) {
    val focusManager = LocalFocusManager.current
    val previewPos = previewSeconds?.takeIf { it > 0 }
    val validRuntime = runtimeMinutes?.takeIf { it > 0 }
    val showClear = previewPos != null || rawText.isNotBlank()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .then(
                if (borderColor != null) {
                    Modifier.border(BorderStroke(1.dp, borderColor), RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Current Watch Time (Optional)",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = LXTextPrimary
            )
            if (previewPos != null) {
                val formatted = DurationFormatter.formatRuntimeSeconds(previewPos)
                val pctStr = if (validRuntime != null) {
                    val pct = ((previewPos.toDouble() * 100.0) / (validRuntime.toDouble() * 60.0))
                        .toInt()
                        .coerceIn(0, 100)
                    " • $pct%"
                } else {
                    ""
                }
                Text(
                    text = "$formatted$pctStr",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = LXPrimaryGreen
                )
            }
        }

        OutlinedTextField(
            value = rawText,
            onValueChange = onRawTextChange,
            label = { Text(fieldLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            placeholder = { Text("e.g. 15 or 12:30 or 1h 15m 20s") },
            isError = errorText != null,
            supportingText = errorText?.let { err -> { Text(err, color = LXErrorRed) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onImeDone() }),
            modifier = Modifier
                .fillMaxWidth()
                .then(fieldModifier),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = LXPrimaryGreen,
                unfocusedBorderColor = LXBorder,
                focusedLabelColor = LXPrimaryGreen,
                unfocusedLabelColor = LXTextSecondary,
                focusedTextColor = LXTextPrimary,
                unfocusedTextColor = LXTextPrimary,
                cursorColor = LXPrimaryGreen,
                focusedTrailingIconColor = LXPrimaryGreen,
                unfocusedTrailingIconColor = LXTextSecondary,
                errorBorderColor = LXErrorRed,
                errorLabelColor = LXErrorRed,
                errorTextColor = LXTextPrimary,
                errorCursorColor = LXErrorRed
            ),
            singleLine = true,
            maxLines = 1
        )

        if (validRuntime != null || showClear) {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (validRuntime != null) {
                        val q1 = (validRuntime * 0.25).roundToInt().coerceAtLeast(1)
                        val q2 = (validRuntime * 0.50).roundToInt().coerceAtLeast(1)
                        val q3 = (validRuntime * 0.75).roundToInt().coerceAtLeast(1)
                        listOf(
                            "1/4 (${q1}m)" to q1,
                            "1/2 (${q2}m)" to q2,
                            "3/4 (${q3}m)" to q3
                        ).forEach { (label, minVal) ->
                            val secVal = minVal * 60
                            val isSelected = previewSeconds == secVal
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        onSelectPresetMinutes(null)
                                    } else {
                                        onSelectPresetMinutes(minVal)
                                    }
                                    focusManager.clearFocus()
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier.height(chipHeight),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LXPrimaryGreen,
                                    selectedLabelColor = LXBackgroundBlack,
                                    containerColor = LXSurfaceBlack,
                                    labelColor = LXTextSecondary
                                )
                            )
                        }
                    }

                    if (showClear) {
                        TextButton(
                            onClick = {
                                onClear()
                                focusManager.clearFocus()
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(chipHeight)
                        ) {
                            Text(
                                text = "Clear",
                                color = LXErrorRed,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
