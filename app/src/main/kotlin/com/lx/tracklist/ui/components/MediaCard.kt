package com.lx.tracklist.ui.components

import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.theme.badge
import com.lx.tracklist.ui.theme.cardBadge
import com.lx.tracklist.ui.theme.cardMeta
import com.lx.tracklist.ui.theme.cardProgress
import com.lx.tracklist.ui.theme.cardSubtitle
import com.lx.tracklist.ui.theme.cardTitle

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import com.lx.tracklist.R
import com.lx.tracklist.data.local.PlaceholderCovers
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.RelatedMediaItem
import com.lx.tracklist.ui.theme.LXErrorRed
import com.lx.tracklist.ui.theme.ThemeManager
import com.lx.tracklist.ui.theme.parseHexColor
import java.util.Date
import java.util.Locale

internal fun softwareCoverContentScale(mediaType: MediaType): ContentScale =
    if (mediaType == MediaType.SOFTWARE) ContentScale.Fit else ContentScale.Crop

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaCard(
    entry: MediaEntry,
    onClick: () -> Unit,
    onIncrement: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    allLibraryEntries: List<MediaEntry> = emptyList(),
    customCategories: List<CustomCategory> = emptyList(),
    onRelatedEntryClick: ((Long) -> Unit)? = null,
    onAddRelatedItem: ((RelatedMediaItem) -> Unit)? = null
) {
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val progressAnimated by animateFloatAsState(targetValue = entry.progressFraction, label = "progress")
    val colors = ThemeManager.currentColors
    val insets = ThemeManager.currentCardInsets
    val isBeyond = ThemeManager.isBeyondTheme
    val isSlime = ThemeManager.isSlimeTheme
    val isGate = ThemeManager.isGateTheme
    val isSky = ThemeManager.isSkyTheme
    val isAdvanced = ThemeManager.isAdvancedTheme

    Box(modifier = modifier.fillMaxWidth()) {
        // Outer Shell Sprites for Advanced Themes
        if (isBeyond) {
            Image(
                painter = painterResource(R.drawable.theme_beyond_card_frame_ornate),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.matchParentSize()
            )
        } else if (isSlime) {
            Image(
                painter = painterResource(R.drawable.theme_slime_card_frame_ornate),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.matchParentSize()
            )
        } else if (isGate) {
            Image(
                painter = painterResource(R.drawable.theme_gate_card_frame_ornate),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.matchParentSize()
            )
        } else if (isSky) {
            Image(
                painter = painterResource(R.drawable.theme_sky_card_frame_ornate),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.matchParentSize()
            )
        }

        // Inner Panel Box with theme-specific padding insets
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = insets.outerToInnerStart,
                    end = insets.outerToInnerEnd,
                    top = insets.outerToInnerTop,
                    bottom = insets.outerToInnerBottom
                )
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(insets.innerCornerRadius))
                    .border(
                        width = if (isSelected) 2.dp else insets.innerBorderWidth,
                        color = if (isSelected) colors.primary else insets.innerBorderColor,
                        shape = RoundedCornerShape(insets.innerCornerRadius)
                    )
                    .combinedClickable(
                        onClick = {
                            if (isSelectionMode) {
                                onToggleSelect?.invoke()
                            } else {
                                onClick()
                            }
                        },
                        onLongClick = {
                            if (isSelectionMode) {
                                onToggleSelect?.invoke()
                            } else {
                                onLongClick?.invoke()
                            }
                        }
                    ),
                color = if (isSelected) {
                    colors.primary.copy(alpha = 0.12f)
                } else if (isAdvanced) {
                    colors.surface.copy(alpha = insets.innerSurfaceAlpha)
                } else {
                    colors.surface
                }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 10.dp,
                                end = 10.dp,
                                top = 5.dp,
                                bottom = 5.dp
                            ),
                        verticalAlignment = Alignment.Top
                    ) {
                        // Selection Checkbox (Visible in Selection Mode)
                        if (isSelectionMode) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) colors.primary else Color.Transparent)
                                    .border(2.dp, if (isSelected) colors.primary else colors.border, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = colors.background,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                        }

                        // Cover Image Thumbnail
                        Box(
                            modifier = Modifier
                                .width(insets.thumbnailWidth)
                                .height(insets.thumbnailHeight)
                                .clip(RoundedCornerShape(6.dp))
                                .background(com.lx.tracklist.ui.theme.LXSurfaceVariant)
                                .then(
                                    if (insets.thumbnailBorderWidth > 0.dp) {
                                        Modifier.border(insets.thumbnailBorderWidth, insets.thumbnailBorderColor, RoundedCornerShape(6.dp))
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (PlaceholderCovers.isPlaceholder(entry.coverImageUri)) {
                                // A source's stand-in image is not the poster: show it as a broken cover.
                                SmallLogoPlaceholder(size = 40.dp, isError = true)
                            } else if (!entry.coverImageUri.isNullOrBlank()) {
                                SubcomposeAsyncImage(
                                    model = entry.coverImageUri,
                                    contentDescription = entry.title,
                                    modifier = if (entry.mediaType == MediaType.SOFTWARE) {
                                        Modifier.fillMaxSize().padding(12.dp)
                                    } else {
                                        Modifier.fillMaxSize()
                                    },
                                    contentScale = softwareCoverContentScale(entry.mediaType),
                                    success = {
                                        com.lx.tracklist.data.local.FailedCoverTracker.markSuccess(entry.id, entry.coverImageUri)
                                        SubcomposeAsyncImageContent()
                                    },
                                    loading = {
                                        SmallLogoPlaceholder(size = 40.dp, isError = false)
                                    },
                                    error = {
                                        com.lx.tracklist.data.local.FailedCoverTracker.markFailed(entry.id, entry.coverImageUri)
                                        SmallLogoPlaceholder(size = 40.dp, isError = true)
                                    }
                                )
                            } else {
                                SmallLogoPlaceholder(size = 40.dp, isError = false)
                            }

                            // Decorative Thumbnail Border Sprite (Beyond and Slime)
                            if (insets.showThumbnailBorderSprite && insets.thumbnailBorderRes != null) {
                                Image(
                                    painter = painterResource(insets.thumbnailBorderRes),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.FillBounds
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        // Details Column
                        // Min height = cover height + SpaceBetween: title sits flush with the
                        // cover's top, progress bar flush with its bottom. Grows if content overflows.
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = insets.thumbnailHeight),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            // Title and Actions
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = entry.title,
                                    // Trim leading above the first / below the last line so the
                                    // title sits flush with the cover top and wastes no height.
                                    style = MaterialTheme.typography.cardTitle
                                        .copy(
                                            lineHeightStyle = LineHeightStyle(
                                                alignment = LineHeightStyle.Alignment.Center,
                                                trim = LineHeightStyle.Trim.Both
                                            )
                                        ),
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CardIconButton(onClick = onToggleFavorite) {
                                        if (isBeyond) {
                                            Image(
                                                painter = painterResource(if (entry.isFavorite) R.drawable.theme_beyond_icon_heart_active else R.drawable.theme_beyond_icon_favorite),
                                                contentDescription = "Favorite",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else if (isSlime) {
                                            Image(
                                                painter = painterResource(if (entry.isFavorite) R.drawable.theme_slime_icon_heart_active else R.drawable.theme_slime_icon_favorite),
                                                contentDescription = "Favorite",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else if (isGate) {
                                            Image(
                                                painter = painterResource(if (entry.isFavorite) R.drawable.theme_gate_icon_heart_active else R.drawable.theme_gate_icon_favorite),
                                                contentDescription = "Favorite",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else if (isSky) {
                                            Image(
                                                painter = painterResource(if (entry.isFavorite) R.drawable.theme_sky_icon_heart_active else R.drawable.theme_sky_icon_favorite),
                                                contentDescription = "Favorite",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (entry.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = "Favorite",
                                                tint = if (entry.isFavorite) colors.primary else colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    Box {
                                        CardIconButton(onClick = { showMenu = true }) {
                                            if (isBeyond) {
                                                Image(
                                                    painter = painterResource(R.drawable.theme_beyond_icon_more),
                                                    contentDescription = "Options",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            } else if (isSlime) {
                                                Image(
                                                    painter = painterResource(R.drawable.theme_slime_icon_more),
                                                    contentDescription = "Options",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            } else if (isGate) {
                                                Image(
                                                    painter = painterResource(R.drawable.theme_gate_icon_more),
                                                    contentDescription = "Options",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            } else if (isSky) {
                                                Image(
                                                    painter = painterResource(R.drawable.theme_sky_icon_more),
                                                    contentDescription = "Options",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.MoreVert,
                                                    contentDescription = "Options",
                                                    tint = colors.textSecondary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }

                                        DropdownMenu(
                                            expanded = showMenu,
                                            onDismissRequest = { showMenu = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Edit Entry") },
                                                onClick = {
                                                    showMenu = false
                                                    onEdit()
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Delete", color = colors.error) },
                                                onClick = {
                                                    showMenu = false
                                                    showDeleteConfirm = true
                                                }
                                            )
                                        }
                                        if (showDeleteConfirm) {
                                            LXConfirmDialog(
                                                title = "Delete \"${entry.title}\"?",
                                                message = "This removes the entry from your library.",
                                                confirmText = "Delete",
                                                onConfirm = {
                                                    showDeleteConfirm = false
                                                    onDelete()
                                                },
                                                onDismiss = { showDeleteConfirm = false },
                                                destructive = true
                                            )
                                        }
                                    }
                                }
                            }

                            // Subtitle / Date / Alternate title
                            val dateInfo = when {
                                entry.formatAiredDateRange().isNotBlank() -> entry.formatAiredDateRange()
                                entry.formatUserDateRange().isNotBlank() -> entry.formatUserDateRange()
                                else -> ""
                            }
                            val subtitleText = when {
                                !entry.creator.isNullOrBlank() -> "${entry.getCreatorRoleLabel()}: ${entry.creator}"
                                !entry.alternateTitle.isNullOrBlank() -> entry.getAlternateTitles().joinToString(" • ")
                                dateInfo.isNotBlank() -> dateInfo
                                else -> entry.singleItemCategoryLabel()
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.cardSubtitle,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(vertical = 0.dp)
                            )
                          }

                          // Bottom group: progress info/badges + airing strip + progress bar
                          Column(
                              modifier = Modifier.padding(top = 2.dp),
                              verticalArrangement = Arrangement.spacedBy(2.dp)
                          ) {
                            // Progress info & Badges
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.displayProgress,
                                    style = MaterialTheme.typography.cardProgress,
                                    color = colors.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .padding(end = 6.dp)
                                )

                                Row(
                                    modifier = Modifier.weight(1f, fill = false),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (entry.mediaType == MediaType.GAME) {
                                        val platforms = entry.getGamePlatformList()
                                        if (platforms.isNotEmpty()) {
                                            val firstTwo = platforms.take(2).joinToString(", ")
                                            val extra = if (platforms.size > 2) " +${platforms.size - 2}" else ""
                                            Text(
                                                text = "🎮 $firstTwo$extra",
                                                style = MaterialTheme.typography.cardBadge,
                                                color = colors.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .background(colors.primary.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else if (entry.mediaType == MediaType.SOFTWARE) {
                                        val platforms = entry.getSoftwarePlatformList()
                                        if (platforms.isNotEmpty()) {
                                            val firstTwo = platforms.take(2).joinToString(", ")
                                            val extra = if (platforms.size > 2) " +${platforms.size - 2}" else ""
                                            Text(
                                                text = "💻 $firstTwo$extra",
                                                style = MaterialTheme.typography.cardBadge,
                                                color = colors.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .background(colors.primary.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    if (entry.mediaType == MediaType.MUSIC && !entry.movieSeriesName.isNullOrBlank()) {
                                        Text(
                                            text = "💿 ${entry.movieSeriesName}",
                                            style = MaterialTheme.typography.cardBadge,
                                            color = colors.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .background(colors.primary.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }

                                    if (!entry.customCategory.isNullOrBlank()) {
                                        val customAccent = remember(entry.customCategory, customCategories, colors.primary) {
                                            customCategories
                                                .firstOrNull { it.name.equals(entry.customCategory, ignoreCase = true) }
                                                ?.colorHex
                                                ?.let { parseHexColor(it, fallback = colors.primary) }
                                                ?: colors.primary
                                        }
                                        Text(
                                            text = entry.customCategory,
                                            style = MaterialTheme.typography.cardBadge,
                                            color = customAccent,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .widthIn(max = 120.dp)
                                                .background(customAccent.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }

                                    if (entry.isNotYetAiredOrPublished) {
                                        val nyaLabel = entry.mediaType.unreleasedBadge()
                                        Text(
                                            text = nyaLabel,
                                            style = MaterialTheme.typography.cardBadge,
                                            color = com.lx.tracklist.ui.theme.LXWarningAmber,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier
                                                .background(com.lx.tracklist.ui.theme.LXWarningAmber.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    } else if (entry.isAiring) {
                                        entry.mediaType.ongoingBadge()?.let { airingLabel ->
                                            Text(
                                                text = airingLabel,
                                                style = MaterialTheme.typography.cardBadge,
                                                color = colors.airingBlue,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier
                                                    .background(colors.airingBlue.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    if (entry.isRewatching) {
                                        val rewatchText = entry.mediaType.repeatingLabel().uppercase()
                                        Text(
                                            text = rewatchText,
                                            style = MaterialTheme.typography.cardBadge,
                                            color = colors.primary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier
                                                .background(colors.primary.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }

                                    if (entry.score != null && entry.score > 0) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .background(colors.scoreGold.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Star,
                                                contentDescription = null,
                                                tint = colors.scoreGold,
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = "${entry.score}",
                                                style = MaterialTheme.typography.cardBadge,
                                                color = colors.scoreGold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    } else if (entry.externalScore != null && entry.externalScore > 0f) {
                                        val scoreStr = if (entry.externalScore % 1.0f == 0.0f) {
                                            entry.externalScore.toInt().toString()
                                        } else {
                                            String.format(Locale.US, "%.1f", entry.externalScore)
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .background(colors.scoreGold.copy(alpha = 0.10f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Star,
                                                contentDescription = null,
                                                tint = colors.scoreGold.copy(alpha = 0.7f),
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = scoreStr,
                                                style = MaterialTheme.typography.cardMeta,
                                                color = colors.scoreGold.copy(alpha = 0.85f),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            // Airing strip + progress bar stacked on the left, Quick Increment button
                            // to their right (bottom-aligned): the button doesn't add a row of its own,
                            // so the bar stays flush with the cover's bottom edge.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom
                            ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                            val shouldShowAiringSchedule = entry.isNotYetAiredOrPublished ||
                                    (entry.isAiring && (entry.mediaType == com.lx.tracklist.data.model.MediaType.ANIME || entry.mediaType == com.lx.tracklist.data.model.MediaType.SHOW))
                            if (shouldShowAiringSchedule) {
                                val airingCardText = entry.formatAiringCardText()
                                if (!airingCardText.isNullOrBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(colors.airingBlue.copy(alpha = 0.10f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            tint = colors.airingBlue,
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = airingCardText,
                                            style = MaterialTheme.typography.cardMeta,
                                            color = colors.airingBlue,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                                if (isBeyond) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Image(
                                            painter = painterResource(R.drawable.theme_beyond_progress_bar_bg),
                                            contentDescription = null,
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                        )
                                        if (progressAnimated > 0.01f) {
                                            Image(
                                                painter = painterResource(R.drawable.theme_beyond_progress_bar_fill),
                                                contentDescription = null,
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .fillMaxWidth(progressAnimated)
                                            )
                                        }
                                    }
                                } else if (isSlime) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Image(
                                            painter = painterResource(R.drawable.theme_slime_progress_bar_bg),
                                            contentDescription = null,
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                        )
                                        if (progressAnimated > 0.01f) {
                                            Image(
                                                painter = painterResource(R.drawable.theme_slime_progress_bar_fill),
                                                contentDescription = null,
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .fillMaxWidth(progressAnimated)
                                            )
                                        }
                                    }
                                } else if (isGate) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Image(
                                            painter = painterResource(R.drawable.theme_gate_progress_bar_bg),
                                            contentDescription = null,
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (progressAnimated > 0.01f) {
                                            Image(
                                                painter = painterResource(R.drawable.theme_gate_progress_bar_fill),
                                                contentDescription = null,
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier
                                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                                    .fillMaxHeight()
                                                    .fillMaxWidth(progressAnimated)
                                            )
                                        }
                                    }
                                } else if (isSky) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(11.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Image(
                                            painter = painterResource(R.drawable.theme_sky_progress_bar_bg),
                                            contentDescription = null,
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (progressAnimated > 0.01f) {
                                            Image(
                                                painter = painterResource(R.drawable.theme_sky_progress_bar_fill),
                                                contentDescription = null,
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier
                                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                                    .fillMaxHeight()
                                                    .fillMaxWidth(progressAnimated)
                                            )
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(colors.progressTrack)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(progressAnimated)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(colors.primary)
                                        )
                                    }
                                }

                            }

                                Spacer(modifier = Modifier.width(8.dp))
                                val stepContentDescription = entry.progressStepContentDescription()

                                if (isBeyond) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clickable(onClick = onIncrement),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(R.drawable.theme_beyond_icon_card_star),
                                            contentDescription = stepContentDescription,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                } else if (isSlime) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clickable(onClick = onIncrement),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(R.drawable.theme_slime_icon_card_slime),
                                            contentDescription = stepContentDescription,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                } else if (isSky) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clickable(onClick = onIncrement),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(R.drawable.theme_sky_icon_plus),
                                            contentDescription = stepContentDescription,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                } else if (isGate) {
                                    // Gate theme quick progress "+1" action matching Gate's angular gold-framed style (PAR-17)
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(colors.primary.copy(alpha = 0.16f))
                                            .border(1.dp, colors.primary.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                                            .clickable(onClick = onIncrement),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = stepContentDescription,
                                            tint = colors.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(colors.primary.copy(alpha = 0.15f))
                                            .border(1.dp, colors.primary.copy(alpha = 0.4f), CircleShape)
                                            .clickable(onClick = onIncrement),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = stepContentDescription,
                                            tint = colors.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                          }
                        }
                    }

                // Related Franchise Section (Extracted during Sync)
                val correlatedRelated = remember(entry.relatedEntriesJson, allLibraryEntries) {
                    entry.getCorrelatedRelatedItems(allLibraryEntries)
                }

                if (correlatedRelated.isNotEmpty()) {
                    var isRelatedExpanded by remember { mutableStateOf(false) }
                    val trackingCount = remember(correlatedRelated) { correlatedRelated.count { it.inLibraryEntryId != null } }
                    val untrackedCount = correlatedRelated.size - trackingCount

                    HorizontalDivider(
                        color = colors.border.copy(alpha = 0.4f),
                        thickness = 0.5.dp
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(bottomStart = insets.innerCornerRadius, bottomEnd = insets.innerCornerRadius))
                            .background(colors.surfaceVariant.copy(alpha = 0.85f))
                            .clickable { isRelatedExpanded = !isRelatedExpanded }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f, fill = false),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🔗 ${correlatedRelated.size} Related:",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.cardSubtitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            // Tracking pill
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.primary.copy(alpha = 0.15f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$trackingCount Tracking",
                                    color = colors.primary,
                                    style = MaterialTheme.typography.cardBadge
                                )
                            }

                            // Untracked pill
                            if (untrackedCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(com.lx.tracklist.ui.theme.LXWarningAmber.copy(alpha = 0.15f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "$untrackedCount Untracked",
                                        color = com.lx.tracklist.ui.theme.LXWarningAmber,
                                        style = MaterialTheme.typography.cardBadge
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (isRelatedExpanded) "Hide ▲" else "View ▼",
                            color = colors.primary,
                            style = MaterialTheme.typography.cardBadge,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }

                    if (isRelatedExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceVariant.copy(alpha = 0.95f))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            correlatedRelated.forEach { relItem ->
                                val isItemTracking = relItem.inLibraryEntryId != null
                                val relColor = when {
                                    relItem.relationship.contains("Sequel", ignoreCase = true) -> colors.primary
                                    relItem.relationship.contains("Prequel", ignoreCase = true) -> com.lx.tracklist.ui.theme.LXInfoBlue
                                    relItem.relationship.contains("Collection", ignoreCase = true) || relItem.relationship.contains("Part", ignoreCase = true) || relItem.relationship.startsWith("Track", ignoreCase = true) || relItem.relationship.contains("Album", ignoreCase = true) -> colors.scoreGold
                                    relItem.relationship.contains("Spin", ignoreCase = true) || relItem.relationship.contains("Side", ignoreCase = true) -> com.lx.tracklist.ui.theme.LXAccent
                                    else -> colors.textSecondary
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.surface)
                                        .border(BorderStroke(0.5.dp, colors.border.copy(alpha = 0.5f)), RoundedCornerShape(6.dp))
                                        .clickable {
                                            if (isItemTracking && relItem.inLibraryEntryId != null) {
                                                onRelatedEntryClick?.invoke(relItem.inLibraryEntryId)
                                            } else if (!isItemTracking) {
                                                onAddRelatedItem?.invoke(relItem)
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(relColor.copy(alpha = 0.15f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = relItem.relationship.uppercase(),
                                                    color = relColor,
                                                    style = MaterialTheme.typography.badge
                                                )
                                            }
                                            if (!relItem.releaseYear.isNullOrBlank()) {
                                                Text(
                                                    text = relItem.releaseYear,
                                                    color = colors.textSecondary,
                                                    style = MaterialTheme.typography.badge
                                                )
                                            }
                                        }
                                        Text(
                                            text = relItem.title,
                                            color = colors.textPrimary,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(6.dp))

                                    if (isItemTracking) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.primary.copy(alpha = 0.15f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = colors.primary,
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Text(
                                                text = relItem.inLibraryStatus?.getDisplayLabel(relItem.mediaType) ?: "Tracking",
                                                color = colors.primary,
                                                style = MaterialTheme.typography.badge
                                            )
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.surfaceElevated)
                                                .border(0.5.dp, colors.border, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = null,
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Text(
                                                text = "Track",
                                                color = colors.textPrimary,
                                                style = MaterialTheme.typography.badge
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
}

/**
 * Compact icon button for card actions. Unlike M3 IconButton it does not reserve a
 * 48dp layout slot; Compose hit-testing still expands the touch area for small targets.
 */
@Composable
private fun CardIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun SmallLogoPlaceholder(size: Dp, isError: Boolean = false) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(R.drawable.lx_logo),
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
            contentScale = ContentScale.Fit
        )
        if (isError) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.BrokenImage,
                    contentDescription = "Image Failed to Load",
                    tint = LXErrorRed,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
