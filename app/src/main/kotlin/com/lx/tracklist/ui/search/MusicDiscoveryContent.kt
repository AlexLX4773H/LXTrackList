package com.lx.tracklist.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lx.tracklist.ui.theme.LXBorder
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXSurfaceElevated
import com.lx.tracklist.ui.theme.LXTextPrimary
import com.lx.tracklist.ui.theme.LXTextSecondary
import com.lx.tracklist.util.formatFilterCountSuffix
import com.lx.tracklist.util.formatIncludeExcludeOrDefault

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MusicDiscoveryContent(
    currentYear: Int,
    selectedMusicMode: MusicDiscoveryMode,
    onSelectMusicMode: (MusicDiscoveryMode) -> Unit,
    selectedGenre: String?,
    onSelectGenre: (String?) -> Unit,
    selectedMusicStartYear: Int?,
    selectedMusicEndYear: Int?,
    onRangeChange: (Int?, Int?) -> Unit,
    selectedMusicSort: MusicSortOrder,
    onSelectMusicSort: (MusicSortOrder) -> Unit,
    musicIncludedTags: Set<String>,
    musicExcludedTags: Set<String>,
    onOpenTags: () -> Unit,
    onRemoveIncludedTag: (String) -> Unit,
    onRemoveExcludedTag: (String) -> Unit,
    selectedLanguages: Set<String> = emptySet(),
    onOpenLanguages: () -> Unit = {},
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        // 1. Discovery Mode Selector
        Text(
            text = "Discovery Mode",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = LXTextSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MusicDiscoveryMode.entries.forEach { mode ->
                val isSelected = selectedMusicMode == mode
                val cardShape = RoundedCornerShape(8.dp)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(cardShape)
                        .clickable { onSelectMusicMode(mode) },
                    color = if (isSelected) LXPrimaryGreen.copy(alpha = 0.2f) else LXSurfaceElevated,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) LXPrimaryGreen else LXBorder
                    ),
                    shape = cardShape
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = mode.iconEmoji,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = mode.displayName,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) LXPrimaryGreen else LXTextPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2. Year Range Selector (for BY_YEAR) or Genre Picker (for BY_GENRE)
        if (selectedMusicMode == MusicDiscoveryMode.BY_YEAR) {
            YearRangeSelector(
                startYear = selectedMusicStartYear,
                endYear = selectedMusicEndYear,
                onRangeChange = onRangeChange
            )
            Spacer(modifier = Modifier.height(10.dp))
        } else if (selectedMusicMode == MusicDiscoveryMode.BY_GENRE) {
            Text(
                text = "Genre (Single-Select)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = LXTextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MusicTagRegistry.PRESET_GENRES.forEach { genreTag ->
                        val isSelected = selectedGenre.equals(genreTag.name, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onSelectGenre(if (isSelected) null else genreTag.name)
                            },
                            label = { Text(genreTag.name, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.height(32.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LXPrimaryGreen.copy(alpha = 0.2f),
                                selectedLabelColor = LXPrimaryGreen,
                                containerColor = LXSurfaceElevated,
                                labelColor = LXTextSecondary
                            )
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // 3. Music Sort Order (if in BY_YEAR or BY_GENRE)
        if (selectedMusicMode != MusicDiscoveryMode.TOP_CHARTS) {
            Text(
                text = "Sort By",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = LXTextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MusicSortOrder.entries.forEach { sort ->
                        val isSelected = selectedMusicSort == sort
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectMusicSort(sort) },
                            label = { Text(sort.displayName, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.height(32.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LXPrimaryGreen.copy(alpha = 0.2f),
                                selectedLabelColor = LXPrimaryGreen,
                                containerColor = LXSurfaceElevated,
                                labelColor = LXTextSecondary
                            )
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // 5. Full Tags Section Button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(LXSurfaceElevated)
                .border(1.dp, LXBorder, RoundedCornerShape(10.dp))
                .clickable { onOpenTags() }
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(LXPrimaryGreen.copy(alpha = 0.15f), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = LXPrimaryGreen,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column {
                        Text(
                            text = DISCOVERY_TAGS_CARD_TITLE,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                        val subtitle = formatIncludeExcludeOrDefault(
                            musicIncludedTags.size,
                            musicExcludedTags.size,
                            "Tap to filter by genres & tags"
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (musicIncludedTags.isNotEmpty() || musicExcludedTags.isNotEmpty()) LXPrimaryGreen else LXTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = "Open Tags",
                    tint = if (musicIncludedTags.isNotEmpty() || musicExcludedTags.isNotEmpty()) LXPrimaryGreen else LXTextSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }

            if (musicIncludedTags.isNotEmpty() || musicExcludedTags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        musicIncludedTags.forEach { tag ->
                            SearchTagBadge(
                                label = "+$tag",
                                isIncluded = true,
                                onRemove = { onRemoveIncludedTag(tag) }
                            )
                        }
                        musicExcludedTags.forEach { tag ->
                            SearchTagBadge(
                                label = "-$tag",
                                isIncluded = false,
                                onRemove = { onRemoveExcludedTag(tag) }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 6. Original Language Filter
        LanguageFilterEntryCard(
            selectedLanguages = selectedLanguages,
            onClick = onOpenLanguages,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 7. Apply Action Button
        val yearStr = when {
            selectedMusicStartYear != null && selectedMusicEndYear != null && selectedMusicStartYear == selectedMusicEndYear -> "$selectedMusicStartYear"
            selectedMusicStartYear != null && selectedMusicEndYear != null -> "$selectedMusicStartYear–$selectedMusicEndYear"
            selectedMusicStartYear != null -> "From $selectedMusicStartYear"
            selectedMusicEndYear != null -> "Up to $selectedMusicEndYear"
            else -> "$currentYear"
        }
        val activeGenreLabel = selectedGenre?.takeIf { it.isNotBlank() } ?: musicIncludedTags.firstOrNull()
        val modeText = when (selectedMusicMode) {
            MusicDiscoveryMode.TOP_CHARTS -> if (!activeGenreLabel.isNullOrBlank() && musicIncludedTags.size <= 1 && musicExcludedTags.isEmpty()) "Discover Top $activeGenreLabel Tracks" else "Discover Top Music Charts"
            MusicDiscoveryMode.BY_GENRE -> if (!activeGenreLabel.isNullOrBlank() && musicIncludedTags.size <= 1 && musicExcludedTags.isEmpty()) "Discover $activeGenreLabel Tracks" else "Discover Music by Genre"
            MusicDiscoveryMode.BY_YEAR -> "Discover Music $yearStr".trim()
        }
        val showTagCounts = (selectedMusicMode == MusicDiscoveryMode.BY_YEAR || musicIncludedTags.size > 1 || musicExcludedTags.isNotEmpty())
        val tagsText = if (showTagCounts) formatFilterCountSuffix(musicIncludedTags.size, musicExcludedTags.size) else ""
        val activeFilters = musicIncludedTags.size + musicExcludedTags.size +
            (if (!selectedGenre.isNullOrBlank()) 1 else 0) +
            (if (selectedMusicMode == MusicDiscoveryMode.BY_YEAR) 1 else 0)

        Text(
            text = "$modeText$tagsText",
            style = MaterialTheme.typography.bodySmall,
            color = LXTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Button(
            onClick = onApply,
            colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
        ) {
            Text(
                text = formatDiscoverApplyLabel(activeFilters),
                fontWeight = FontWeight.Bold,
                color = com.lx.tracklist.ui.theme.LXOnAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
