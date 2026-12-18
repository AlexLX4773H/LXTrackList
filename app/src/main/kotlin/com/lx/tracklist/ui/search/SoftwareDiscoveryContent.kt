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
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Tag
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lx.tracklist.data.model.SoftwarePlatforms
import com.lx.tracklist.data.remote.SoftwareMetadataManager
import com.lx.tracklist.ui.theme.LXBorder
import com.lx.tracklist.ui.theme.LXErrorRed
import com.lx.tracklist.ui.theme.LXOnAccent
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXSurfaceElevated
import com.lx.tracklist.ui.theme.LXTextPrimary
import com.lx.tracklist.ui.theme.LXTextSecondary
import com.lx.tracklist.util.formatFilterCountSuffix
import com.lx.tracklist.util.formatIncludeExcludeOrDefault

/**
 * Cycles [name] through unselected → included → excluded → unselected, case-insensitively.
 * Returns the new (included, excluded) sets.
 */
internal fun cycleTriState(name: String, included: Set<String>, excluded: Set<String>): Pair<Set<String>, Set<String>> {
    val clean = name.trim()
    val without: (Set<String>) -> Set<String> = { set -> set.filterNot { it.equals(clean, ignoreCase = true) }.toSet() }
    val isIncluded = included.any { it.equals(clean, ignoreCase = true) }
    val isExcluded = excluded.any { it.equals(clean, ignoreCase = true) }
    return when {
        !isIncluded && !isExcluded -> (included + clean) to without(excluded)
        isIncluded -> without(included) to (without(excluded) + clean)
        else -> without(included) to without(excluded)
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SoftwareDiscoveryContent(
    selectedMode: ContentDiscoveryMode,
    onSelectMode: (ContentDiscoveryMode) -> Unit,
    startYear: Int?,
    endYear: Int?,
    onRangeChange: (Int?, Int?) -> Unit,
    selectedSort: SoftwareSortOrder,
    onSelectSort: (SoftwareSortOrder) -> Unit,
    includedTags: Set<String>,
    excludedTags: Set<String>,
    onOpenTags: () -> Unit,
    onRemoveIncludedTag: (String) -> Unit,
    onRemoveExcludedTag: (String) -> Unit,
    includedPlatforms: Set<String>,
    excludedPlatforms: Set<String>,
    onCyclePlatform: (String) -> Unit,
    onApply: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // 1. Discovery mode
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
            ContentDiscoveryMode.entries.forEach { mode ->
                val isSelected = selectedMode == mode
                val cardShape = RoundedCornerShape(8.dp)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(cardShape)
                        .clickable { onSelectMode(mode) },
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
                        Text(text = mode.iconEmoji, style = MaterialTheme.typography.titleSmall)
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

        // 2. Year range (By Year)
        if (selectedMode == ContentDiscoveryMode.BY_YEAR) {
            YearRangeSelector(
                startYear = startYear,
                endYear = endYear,
                onRangeChange = onRangeChange
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Release years come from English Wikipedia; up to ${SoftwareMetadataManager.MAX_DISCOVERY_YEARS} years are searched, newest first.",
                style = MaterialTheme.typography.labelSmall,
                color = LXTextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        // 3. Sort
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
                SoftwareSortOrder.entries.forEach { sort ->
                    FilterChip(
                        selected = selectedSort == sort,
                        onClick = { onSelectSort(sort) },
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

        // 4. Genres & tags (sub-menu)
        Spacer(modifier = Modifier.height(10.dp))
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
                    SectionIcon { Icon(Icons.Default.Tag, contentDescription = null, tint = LXPrimaryGreen, modifier = Modifier.size(16.dp)) }
                    Column {
                        Text(
                            text = DISCOVERY_TAGS_CARD_TITLE,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                        Text(
                            text = formatIncludeExcludeOrDefault(
                                includedTags.size,
                                excludedTags.size,
                                "Any of the genres; every licence tag (Open Source...)"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (includedTags.isNotEmpty() || excludedTags.isNotEmpty()) LXPrimaryGreen else LXTextSecondary
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = "Open Tags Filter",
                    tint = LXPrimaryGreen,
                    modifier = Modifier.size(14.dp)
                )
            }
            if (includedTags.isNotEmpty() || excludedTags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    includedTags.forEach { tag ->
                        SearchTagBadge(label = "+$tag", isIncluded = true, onRemove = { onRemoveIncludedTag(tag) })
                    }
                    excludedTags.forEach { tag ->
                        SearchTagBadge(label = "-$tag", isIncluded = false, onRemove = { onRemoveExcludedTag(tag) })
                    }
                }
            }
        }

        // 5. Platforms (inline tri-state chips: only a handful of platforms)
        Spacer(modifier = Modifier.height(10.dp))
        val hasPlatforms = includedPlatforms.isNotEmpty() || excludedPlatforms.isNotEmpty()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(LXSurfaceElevated)
                .border(1.dp, if (hasPlatforms) LXPrimaryGreen.copy(alpha = 0.5f) else LXBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionIcon { Icon(Icons.Default.Devices, contentDescription = null, tint = LXPrimaryGreen, modifier = Modifier.size(16.dp)) }
                Column {
                    Text(
                        text = "Platforms",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                    Text(
                        text = formatIncludeExcludeOrDefault(
                            includedPlatforms.size,
                            excludedPlatforms.size,
                            "Tap to include, again to exclude (any of)"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasPlatforms) LXPrimaryGreen else LXTextSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SoftwarePlatforms.CANONICAL.forEach { platform ->
                    val isIncluded = includedPlatforms.any { it.equals(platform, ignoreCase = true) }
                    val isExcluded = excludedPlatforms.any { it.equals(platform, ignoreCase = true) }
                    PlatformTriStateChip(
                        label = platform,
                        isIncluded = isIncluded,
                        isExcluded = isExcluded,
                        onClick = { onCyclePlatform(platform) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 6. Apply
        val yearStr = when {
            startYear != null && endYear != null && startYear == endYear -> "$startYear"
            startYear != null && endYear != null -> "$startYear–$endYear"
            startYear != null -> "From $startYear"
            endYear != null -> "Up to $endYear"
            else -> ""
        }
        val modeText = when (selectedMode) {
            ContentDiscoveryMode.BY_YEAR -> "Discover Software $yearStr".trim()
            ContentDiscoveryMode.MOST_POPULAR -> "Discover Most Popular Software"
        }
        val tagsText = formatFilterCountSuffix(includedTags.size, excludedTags.size)
        val platformsText = formatFilterCountSuffix(includedPlatforms.size, excludedPlatforms.size, unit = "plat")
        val activeFilters = includedTags.size + excludedTags.size + includedPlatforms.size + excludedPlatforms.size +
            (if (selectedMode == ContentDiscoveryMode.BY_YEAR) 1 else 0)
        Text(
            text = "$modeText$tagsText$platformsText",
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
                color = LXOnAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionIcon(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .background(LXPrimaryGreen.copy(alpha = 0.15f), RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun PlatformTriStateChip(
    label: String,
    isIncluded: Boolean,
    isExcluded: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    val accent = when {
        isIncluded -> LXPrimaryGreen
        isExcluded -> LXErrorRed
        else -> null
    }
    Surface(
        modifier = Modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = accent?.copy(alpha = 0.15f) ?: LXSurfaceElevated,
        border = BorderStroke(1.dp, accent?.copy(alpha = 0.6f) ?: LXBorder)
    ) {
        Text(
            text = when {
                isIncluded -> "+$label"
                isExcluded -> "−$label"
                else -> label
            },
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (accent != null) FontWeight.Bold else FontWeight.Medium
            ),
            color = accent ?: LXTextPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
