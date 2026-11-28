package com.lx.tracklist.ui.stats

import com.lx.tracklist.util.DurationFormatter
import com.lx.tracklist.util.formatCount
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.ui.components.LXChip
import com.lx.tracklist.ui.components.UserAvatarButton
import com.lx.tracklist.ui.theme.badge
import com.lx.tracklist.ui.theme.LXBackgroundBlack
import com.lx.tracklist.ui.theme.LXBorder
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXProgressTrack
import com.lx.tracklist.ui.theme.LXScoreGold
import com.lx.tracklist.ui.theme.LXSurfaceBlack
import com.lx.tracklist.ui.theme.LXSurfaceElevated
import com.lx.tracklist.ui.theme.LXTextDisabled
import com.lx.tracklist.ui.theme.LXTextPrimary
import com.lx.tracklist.ui.theme.LXTextSecondary
import com.lx.tracklist.ui.theme.ThemeManager
import com.lx.tracklist.ui.theme.parseHexColor
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    activeUser: UserProfile? = null,
    onUserAvatarClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600
    var showScoreDistributionSheet by remember { mutableStateOf(false) }
    var scoreDistributionCategory by remember { mutableStateOf<String?>(null) }
    var showCategoryDistributionSheet by remember { mutableStateOf(false) }
    var selectedCategoryForSheet by remember { mutableStateOf("ALL") }
    var inlineMalCategoryKey by remember { mutableStateOf("ALL") }

    if (showScoreDistributionSheet) {
        ScoreDistributionSheet(
            entries = state.allEntries,
            customCategories = state.customCategories,
            initialCategory = scoreDistributionCategory,
            onDismiss = {
                showScoreDistributionSheet = false
                scoreDistributionCategory = null
            }
        )
    }

    if (showCategoryDistributionSheet) {
        CategoryDistributionSheet(
            entries = state.allEntries,
            customCategories = state.customCategories,
            precomputedSummaries = state.categorySummaries,
            initialCategoryKey = selectedCategoryForSheet,
            onDismiss = { showCategoryDistributionSheet = false },
            onOpenScoreDistribution = { catKey ->
                showCategoryDistributionSheet = false
                scoreDistributionCategory = catKey
                showScoreDistributionSheet = true
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = if (ThemeManager.effectiveBackgroundImage != null) Color.Transparent else LXBackgroundBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    UserAvatarButton(
                        activeUser = activeUser,
                        onClick = onUserAvatarClick
                    )
                },
                title = {
                    Text(
                        text = "Statistics & Analytics",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LXBackgroundBlack)
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isTablet) 960.dp else 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = if (isTablet) 24.dp else 16.dp,
                        vertical = if (isTablet) 16.dp else 12.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isTablet) {
                    // 4 in 1 row on tablet with matching uniform heights
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatCard("Total Entries", formatCount(state.totalEntries), Icons.Default.PlayCircleOutline, modifier = Modifier.weight(1f).fillMaxHeight())
                        StatCard("Completed", formatCount(state.completedCount), Icons.Default.CheckCircle, valueColor = LXPrimaryGreen, modifier = Modifier.weight(1f).fillMaxHeight())
                        StatCard(
                            title = "Mean Score",
                            value = formatMeanScore(state.averageScore),
                            icon = Icons.Default.Star,
                            valueColor = LXScoreGold,
                            onClick = {
                                scoreDistributionCategory = "ALL"
                                showScoreDistributionSheet = true
                            },
                            subtitle = "Tap for graph",
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        StatCard("Favorites", formatCount(state.totalFavorites), Icons.Default.Favorite, valueColor = LXPrimaryGreen, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    // 2x2 on phone with uniform heights and equal 12dp grid gaps
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard("Total Entries", formatCount(state.totalEntries), Icons.Default.PlayCircleOutline, modifier = Modifier.weight(1f).fillMaxHeight())
                            StatCard("Completed", formatCount(state.completedCount), Icons.Default.CheckCircle, valueColor = LXPrimaryGreen, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatCard(
                                title = "Mean Score",
                                value = formatMeanScore(state.averageScore),
                                icon = Icons.Default.Star,
                                valueColor = LXScoreGold,
                                onClick = {
                                    scoreDistributionCategory = "ALL"
                                    showScoreDistributionSheet = true
                                },
                                subtitle = "Tap for graph",
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                            StatCard("Favorites", formatCount(state.totalFavorites), Icons.Default.Favorite, valueColor = LXPrimaryGreen, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }

                // Consumed Metrics
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                    border = BorderStroke(1.dp, LXBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Total Media Consumed",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXPrimaryGreen
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            maxItemsInEachRow = 3
                        ) {
                            MetricColumn(label = "Episodes", value = formatCount(state.totalEpisodesWatched))
                            MetricColumn(label = "Chapters", value = formatCount(state.totalChaptersRead))
                            MetricColumn(label = "Volumes", value = formatCount(state.totalVolumesRead))
                            if (state.totalPagesRead > 0) {
                                MetricColumn(label = "Pages", value = formatCount(state.totalPagesRead))
                            }
                            if (state.totalMoviesWatched > 0) {
                                MetricColumn(label = "Movies Watched", value = formatCount(state.totalMoviesWatched))
                            }
                            if (state.totalHoursPlayed > 0.0) {
                                MetricColumn(label = "Hours Played", value = DurationFormatter.formatHours(state.totalHoursPlayed))
                            }
                            if (state.totalListeningHours > 0.0) {
                                MetricColumn(label = "Listening Time", value = DurationFormatter.formatHours(state.totalListeningHours))
                            }
                        }
                    }
                }

                // Category & Status Side-by-side on tablet or stacked on phone
                if (isTablet) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CategoryBreakdownCard(
                            state = state,
                            onCategoryClick = { catKey ->
                                selectedCategoryForSheet = catKey
                                showCategoryDistributionSheet = true
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        StatusBreakdownCard(
                            state = state,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                } else {
                    CategoryBreakdownCard(
                        state = state,
                        onCategoryClick = { catKey ->
                            selectedCategoryForSheet = catKey
                            showCategoryDistributionSheet = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    StatusBreakdownCard(state = state, modifier = Modifier.fillMaxWidth())
                }

                // MAL-Style Featured Category Distribution Card directly on Stats page
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Stats & Distribution",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXPrimaryGreen
                        )
                        TextButton(
                            onClick = {
                                selectedCategoryForSheet = inlineMalCategoryKey
                                showCategoryDistributionSheet = true
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "View Full Breakdown",
                                color = LXPrimaryGreen,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Category selection chips
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            LXChip(
                                selected = inlineMalCategoryKey == "ALL",
                                label = "All Categories",
                                onClick = { inlineMalCategoryKey = "ALL" }
                            )
                        }
                        items(MediaType.entries) { cat ->
                            LXChip(
                                selected = inlineMalCategoryKey == cat.name,
                                label = cat.displayName,
                                onClick = { inlineMalCategoryKey = cat.name }
                            )
                        }
                        items(state.customCategories) { customCat ->
                            val customKey = customStatsKey(customCat.name)
                            LXChip(
                                selected = inlineMalCategoryKey.equals(customKey, ignoreCase = true),
                                label = customCat.name,
                                onClick = { inlineMalCategoryKey = customKey }
                            )
                        }
                    }

                    val inlineSummary = remember(state.categorySummaries, state.allEntries, inlineMalCategoryKey, state.customCategories) {
                        state.categorySummaries[inlineMalCategoryKey]
                            ?: calculateCategoryStatSummary(state.allEntries, inlineMalCategoryKey, state.customCategories)
                    }

                    MalCategoryStatsCard(
                        summary = inlineSummary,
                        onDetailsClick = {
                            selectedCategoryForSheet = inlineMalCategoryKey
                            showCategoryDistributionSheet = true
                        }
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun CategoryBreakdownCard(
    state: StatsUiState,
    onCategoryClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCategoryClick("ALL") },
        colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
        border = BorderStroke(1.dp, LXPrimaryGreen.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Category Distribution",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXPrimaryGreen
                        )
                        Text(
                            text = "Tap for MAL breakdown",
                            style = MaterialTheme.typography.badge,
                            color = LXPrimaryGreen.copy(alpha = 0.8f)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "View Details",
                        tint = LXPrimaryGreen.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }

                MediaType.entries.forEach { cat ->
                    val count = state.categoryCounts[cat] ?: 0
                    val fraction = if (state.totalEntries > 0) count.toFloat() / state.totalEntries else 0f

                    val catColor = categoryAccentColor(cat.name, state.customCategories)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onCategoryClick(cat.name) }
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(cat.displayName, color = LXTextPrimary, style = MaterialTheme.typography.bodyMedium)
                            Text("$count", color = LXTextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(LXProgressTrack)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(catColor)
                            )
                        }
                    }
                }

                // If any custom categories exist, display them as well
                state.customCategories.forEach { customCat ->
                    val count = countEntriesForCustomCategory(state.allEntries, customCat.name)
                    val fraction = if (state.totalEntries > 0) count.toFloat() / state.totalEntries else 0f
                    val catColor = parseHexColor(customCat.colorHex, fallback = LXScoreGold)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onCategoryClick(customStatsKey(customCat.name)) }
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(customCat.name, color = catColor, style = MaterialTheme.typography.bodyMedium)
                            Text("$count", color = LXTextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(LXProgressTrack)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(catColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBreakdownCard(state: StatsUiState, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
        border = BorderStroke(1.dp, LXBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Status Overview",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXPrimaryGreen
                )

                MediaStatus.entries.forEach { st ->
                    val count = state.statusCounts[st] ?: 0
                    val fraction = if (state.totalEntries > 0) count.toFloat() / state.totalEntries else 0f
                    val statusColor = com.lx.tracklist.ui.theme.statusColor(st)

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(st.getNeutralLabel(), color = LXTextPrimary, style = MaterialTheme.typography.bodyMedium)
                            Text("$count", color = LXTextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(LXProgressTrack)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(statusColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    valueColor: Color = LXTextPrimary,
    onClick: (() -> Unit)? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onClick)
                } else Modifier
            ),
        colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
        border = BorderStroke(1.dp, if (onClick != null) LXScoreGold.copy(alpha = 0.5f) else LXBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = LXTextSecondary, style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(icon, contentDescription = null, tint = valueColor, modifier = Modifier.size(18.dp))
                    if (onClick != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "View Details",
                            tint = LXScoreGold.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Text(
                text = value,
                color = valueColor,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.badge,
                    color = LXScoreGold.copy(alpha = 0.85f)
                )
            } else {
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
fun MalCategoryStatsCard(
    summary: CategoryStatSummary,
    modifier: Modifier = Modifier,
    onDetailsClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
        border = BorderStroke(1.dp, LXBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: "$displayName Stats" and "View Full Breakdown" link
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${summary.displayName} Stats",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onDetailsClick != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onDetailsClick)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "View Full Breakdown",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = LXPrimaryGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = LXPrimaryGreen,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Time Spent & Mean Score Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Time Spent: ",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LXTextSecondary
                    )
                    Text(
                        text = DurationFormatter.formatHours(summary.daysSpent * 24.0),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Mean Score: ",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LXTextSecondary
                    )
                    Text(
                        text = formatMeanScore(summary.meanScore),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (summary.meanScore > 0) LXScoreGold else LXTextPrimary
                    )
                }
            }

            // Proportional Multi-color Stacked Bar (matching MAL Image 2)
            val watchingCount = summary.statusCounts[MediaStatus.WATCHING] ?: 0
            val planToCount = summary.statusCounts[MediaStatus.PLAN_TO_WATCH] ?: 0
            val completedCount = summary.statusCounts[MediaStatus.COMPLETED] ?: 0
            val onHoldCount = summary.statusCounts[MediaStatus.ON_HOLD] ?: 0
            val droppedCount = summary.statusCounts[MediaStatus.DROPPED] ?: 0
            val totalInStatus = watchingCount + planToCount + completedCount + onHoldCount + droppedCount

            val barHeight = 14.dp
            if (totalInStatus == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(RoundedCornerShape(7.dp))
                        .background(LXProgressTrack)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(RoundedCornerShape(7.dp))
                        .background(LXProgressTrack)
                ) {
                    if (watchingCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(watchingCount.toFloat())
                                .fillMaxHeight()
                                .background(com.lx.tracklist.ui.theme.statusColor(MediaStatus.WATCHING))
                        )
                    }
                    if (planToCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(planToCount.toFloat())
                                .fillMaxHeight()
                                .background(com.lx.tracklist.ui.theme.statusColor(MediaStatus.PLAN_TO_WATCH))
                        )
                    }
                    if (completedCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(completedCount.toFloat())
                                .fillMaxHeight()
                                .background(com.lx.tracklist.ui.theme.statusColor(MediaStatus.COMPLETED))
                        )
                    }
                    if (onHoldCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(onHoldCount.toFloat())
                                .fillMaxHeight()
                                .background(com.lx.tracklist.ui.theme.statusColor(MediaStatus.ON_HOLD))
                        )
                    }
                    if (droppedCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(droppedCount.toFloat())
                                .fillMaxHeight()
                                .background(com.lx.tracklist.ui.theme.statusColor(MediaStatus.DROPPED))
                        )
                    }
                }
            }

            // 2-Column Breakdown (matching MAL Image 2)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left Column: Status counts with colored dots
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MalStatusRow(
                        color = com.lx.tracklist.ui.theme.statusColor(MediaStatus.WATCHING),
                        label = summary.getStatusLabel(MediaStatus.WATCHING),
                        count = watchingCount
                    )
                    MalStatusRow(
                        color = com.lx.tracklist.ui.theme.statusColor(MediaStatus.PLAN_TO_WATCH),
                        label = summary.getStatusLabel(MediaStatus.PLAN_TO_WATCH),
                        count = planToCount
                    )
                    MalStatusRow(
                        color = com.lx.tracklist.ui.theme.statusColor(MediaStatus.COMPLETED),
                        label = summary.getStatusLabel(MediaStatus.COMPLETED),
                        count = completedCount
                    )
                    MalStatusRow(
                        color = com.lx.tracklist.ui.theme.statusColor(MediaStatus.ON_HOLD),
                        label = summary.getStatusLabel(MediaStatus.ON_HOLD),
                        count = onHoldCount
                    )
                    MalStatusRow(
                        color = com.lx.tracklist.ui.theme.statusColor(MediaStatus.DROPPED),
                        label = summary.getStatusLabel(MediaStatus.DROPPED),
                        count = droppedCount
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Right Column: Summary metrics (Total Entries, Rewatched/Reread/Replayed, Episodes/Chapters/Volumes)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MalMetricRow(label = "Total Entries", value = summary.totalEntries.formatCommas())
                    val rewatchStatLabel = when {
                        summary.categoryKey.equals("ALL", ignoreCase = true) -> "Repeated"
                        summary.isMusic -> MediaType.MUSIC.repeatedLabel()
                        summary.isGame -> MediaType.GAME.repeatedLabel()
                        summary.isVideo -> MediaType.ANIME.repeatedLabel()
                        else -> MediaType.MANGA.repeatedLabel()
                    }
                    MalMetricRow(
                        label = rewatchStatLabel,
                        value = summary.rewatchedCount.formatCommas()
                    )
                    resolveMalUnitRows(summary).forEach { (metricLabel, metricValue, isHighlight) ->
                        MalMetricRow(
                            label = metricLabel,
                            value = metricValue,
                            valueColor = if (isHighlight) LXPrimaryGreen else LXTextPrimary
                        )
                    }
                    if (summary.daysRemaining > 0) {
                        val toCompleteValue = DurationFormatter.formatHours(summary.daysRemaining * 24.0)
                        MalMetricRow(
                            label = "To Complete",
                            value = toCompleteValue,
                            valueColor = LXPrimaryGreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MalStatusRow(color: Color, label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                color = LXTextPrimary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = count.formatCommas(),
            color = LXTextPrimary,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1
        )
    }
}

@Composable
private fun MalMetricRow(
    label: String,
    value: String,
    valueColor: Color = LXTextPrimary
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = LXTextSecondary,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = value,
            color = valueColor,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDistributionSheet(
    entries: List<MediaEntry>,
    customCategories: List<CustomCategory>,
    precomputedSummaries: Map<String, CategoryStatSummary> = emptyMap(),
    initialCategoryKey: String = "ALL",
    onDismiss: () -> Unit,
    onOpenScoreDistribution: (String) -> Unit
) {
    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCategoryKey by remember { mutableStateOf(initialCategoryKey) }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                return available
            }
        }
    }

    val activeSummary = remember(precomputedSummaries, entries, selectedCategoryKey, customCategories) {
        precomputedSummaries[selectedCategoryKey]
            ?: calculateCategoryStatSummary(entries, selectedCategoryKey, customCategories)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LXSurfaceBlack,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        sheetMaxWidth = if (isTablet) 720.dp else Dp.Unspecified,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(LXBorder)
            )
        }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(nestedScrollConnection)
        ) {
            val maxSheetHeight = maxHeight * 0.90f
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Category Distribution Breakdown",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Detailed counts, status distribution & metrics",
                        style = MaterialTheme.typography.bodySmall,
                        color = LXTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = LXTextSecondary)
                }
            }

            HorizontalDivider(color = LXBorder, thickness = 1.dp)

            // Category Chips Row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Select Category",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextSecondary
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        LXChip(
                            selected = selectedCategoryKey == "ALL",
                            label = "All Categories",
                            onClick = { selectedCategoryKey = "ALL" }
                        )
                    }

                    items(MediaType.entries) { cat ->
                        LXChip(
                            selected = selectedCategoryKey == cat.name,
                            label = cat.displayName,
                            onClick = { selectedCategoryKey = cat.name }
                        )
                    }

                    items(customCategories) { customCat ->
                        val customKey = customStatsKey(customCat.name)
                        LXChip(
                            selected = selectedCategoryKey.equals(customKey, ignoreCase = true),
                            label = customCat.name,
                            onClick = { selectedCategoryKey = customKey }
                        )
                    }
                }
            }

            // MAL Card for active selection
            MalCategoryStatsCard(summary = activeSummary)

            // Additional breakdown metrics
            if (activeSummary.totalEntries > 0) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = LXSurfaceElevated),
                    border = BorderStroke(1.dp, LXBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${activeSummary.displayName} Completion & Status Breakdown",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )

                        // Status Percentages with progress bars
                        MediaStatus.entries.forEach { status ->
                            val count = activeSummary.statusCounts[status] ?: 0
                            val pct = if (activeSummary.totalEntries > 0) (count * 100f / activeSummary.totalEntries) else 0f
                            val statusColor = com.lx.tracklist.ui.theme.statusColor(status)
                            val label = activeSummary.getStatusLabel(status)

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                                        Text(
                                            text = label,
                                            color = LXTextPrimary,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "${formatCount(count)} (${String.format(Locale.US, "%.1f", pct)}%)",
                                        color = LXTextSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(LXProgressTrack)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(pct / 100f)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(statusColor)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = LXBorder.copy(alpha = 0.5f), thickness = 1.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Favorite, contentDescription = null, tint = LXPrimaryGreen, modifier = Modifier.size(15.dp))
                                Text(
                                    text = "Favorites: ${formatCount(activeSummary.favoritesCount)}",
                                    color = LXTextPrimary,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = LXScoreGold, modifier = Modifier.size(15.dp))
                                Text(
                                    text = "Scored: ${formatCount(activeSummary.scoredCount)}/${formatCount(activeSummary.totalEntries)}",
                                    color = LXTextPrimary,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                onOpenScoreDistribution(selectedCategoryKey)
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = LXScoreGold.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, LXScoreGold.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = LXScoreGold, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Score Distribution Graph",
                                    color = LXScoreGold,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = LXScoreGold,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // If ALL is selected, list other individual categories that have entries!
            if (selectedCategoryKey == "ALL") {
                val individualSummaries = remember(precomputedSummaries, entries, customCategories) {
                    val builtIn = MediaType.entries
                        .filter { cat -> entries.any { it.mediaType == cat && it.customCategory == null } }
                        .map { cat ->
                            precomputedSummaries[cat.name]
                                ?: calculateCategoryStatSummary(entries, cat.name, customCategories)
                        }
                    val custom = customCategories
                        .filter { customCat -> entries.any { it.customCategory.equals(customCat.name, ignoreCase = true) } }
                        .map { customCat ->
                            val key = customStatsKey(customCat.name)
                            precomputedSummaries[key]
                                ?: calculateCategoryStatSummary(entries, key, customCategories)
                        }
                    builtIn + custom
                }

                if (individualSummaries.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Individual Categories Breakdown",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LXPrimaryGreen
                    )

                    individualSummaries.forEach { subSummary ->
                        MalCategoryStatsCard(summary = subSummary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
}

private fun Int.formatCommas(): String = formatCount(this)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScoreDistributionSheet(
    entries: List<MediaEntry>,
    customCategories: List<CustomCategory>,
    initialCategory: String? = null,
    onDismiss: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Determine sensible initial category: passed category, else ANIME if entries exist, else ALL
    val initialCat = remember(entries, initialCategory) {
        initialCategory ?: if (entries.any { it.mediaType == MediaType.ANIME }) "ANIME" else "ALL"
    }
    var selectedCategoryKey by remember { mutableStateOf(initialCat) }
    var completedOnly by remember { mutableStateOf(false) }
    var inspectedScore by remember { mutableStateOf<Int?>(null) }

    val data = remember(entries, selectedCategoryKey, completedOnly) {
        calculateScoreDistribution(entries, selectedCategoryKey, completedOnly)
    }

    val selectedCategoryDisplayName = remember(selectedCategoryKey, customCategories) {
        when {
            selectedCategoryKey == "ALL" -> "All Categories"
            selectedCategoryKey.startsWith(STATS_CUSTOM_KEY_PREFIX) -> {
                val customName = selectedCategoryKey.removePrefix(STATS_CUSTOM_KEY_PREFIX)
                customCategories.firstOrNull { it.name.equals(customName, ignoreCase = true) }?.name ?: customName
            }
            else -> {
                MediaType.entries.firstOrNull { it.name.equals(selectedCategoryKey, ignoreCase = true) }?.displayName
                    ?: customCategories.firstOrNull { it.name.equals(selectedCategoryKey, ignoreCase = true) }?.name
                    ?: selectedCategoryKey
            }
        }
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                return available
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LXSurfaceBlack,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        sheetMaxWidth = if (isTablet) 720.dp else Dp.Unspecified,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(LXBorder)
            )
        }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(nestedScrollConnection)
        ) {
            val maxSheetHeight = maxHeight * 0.90f
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "$selectedCategoryDisplayName Statistics: Overview",
                        style = MaterialTheme.typography.bodySmall,
                        color = LXTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = LXScoreGold,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (completedOnly) "Completed Score Distribution" else "Score Distribution",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val badgeBg = categoryAccentColor(selectedCategoryKey, customCategories)
                        Box(
                            modifier = Modifier
                                .widthIn(max = 120.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeBg)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = selectedCategoryDisplayName,
                                style = MaterialTheme.typography.badge,
                                color = com.lx.tracklist.ui.theme.contrastTextOn(badgeBg),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = LXTextSecondary)
                }
            }

            HorizontalDivider(color = LXBorder, thickness = 1.dp)

            // Category Chips Row (Horizontal Scroll)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextSecondary
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        LXChip(
                            selected = selectedCategoryKey == "ALL",
                            label = "All Categories",
                            onClick = {
                                selectedCategoryKey = "ALL"
                                inspectedScore = null
                            }
                        )
                    }

                    items(MediaType.entries) { cat ->
                        val isSelected = selectedCategoryKey == cat.name
                        LXChip(
                            selected = isSelected,
                            label = cat.displayName,
                            onClick = {
                                selectedCategoryKey = cat.name
                                inspectedScore = null
                            }
                        )
                    }

                    items(customCategories) { customCat ->
                        val customKey = customStatsKey(customCat.name)
                        val isSelected = selectedCategoryKey.equals(customKey, ignoreCase = true)
                        LXChip(
                            selected = isSelected,
                            label = customCat.name,
                            onClick = {
                                selectedCategoryKey = customKey
                                inspectedScore = null
                            }
                        )
                    }
                }
            }

            // Status Filter Toggle: All Statuses vs Completed Only
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(LXSurfaceElevated)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (!completedOnly) LXPrimaryGreen.copy(alpha = 0.2f) else Color.Transparent)
                        .border(
                            width = if (!completedOnly) 1.dp else 0.dp,
                            color = if (!completedOnly) LXPrimaryGreen else Color.Transparent,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable {
                            completedOnly = false
                            inspectedScore = null
                        }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "All Statuses",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = if (!completedOnly) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (!completedOnly) LXPrimaryGreen else LXTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (completedOnly) LXScoreGold.copy(alpha = 0.2f) else Color.Transparent)
                        .border(
                            width = if (completedOnly) 1.dp else 0.dp,
                            color = if (completedOnly) LXScoreGold else Color.Transparent,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable {
                            completedOnly = true
                            inspectedScore = null
                        }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Completed Only",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = if (completedOnly) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (completedOnly) LXScoreGold else LXTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Empty State (Image 2) or Score Distribution Chart (Image 1)
            if (data.scoredCount == 0) {
                // "and if there is no scores for the catgory put up a messgae." (Image 2)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = LXSurfaceElevated),
                    border = BorderStroke(1.dp, LXBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = LXTextSecondary.copy(alpha = 0.6f),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "There is not enough list data to display this graph.",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = LXTextSecondary
                        )
                        if (data.totalCategoryEntries > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = formatScoreEmptyStateSubtitle(completedOnly, data.totalCategoryEntries),
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextDisabled
                            )
                        }
                    }
                }
            } else {
                // Chart Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = LXSurfaceElevated),
                    border = BorderStroke(1.dp, LXBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Vertical bar chart with horizontal score numbers (1..10) along X axis
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                (1..10).forEach { score ->
                                    val count = data.distribution[score] ?: 0
                                    val isCurrentInspected = (inspectedScore == score)
                                    val heightFraction = if (data.maxFrequency > 0) {
                                        count.toFloat() / data.maxFrequency
                                    } else 0f

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable {
                                                inspectedScore = if (inspectedScore == score) null else score
                                            }
                                            .padding(horizontal = 1.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom
                                    ) {
                                        // Count text above bar (always rendered so 0-count bars keep identical height)
                                        Text(
                                            text = if (count > 0) "$count" else "0",
                                            style = MaterialTheme.typography.badge.copy(
                                                fontWeight = if (isCurrentInspected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = when {
                                                count <= 0 -> Color.Transparent
                                                isCurrentInspected -> LXScoreGold
                                                else -> LXTextSecondary
                                            },
                                            maxLines = 1
                                        )

                                        Spacer(modifier = Modifier.height(2.dp))

                                        // Bar Container
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f, fill = false),
                                            contentAlignment = Alignment.BottomCenter
                                        ) {
                                            // Empty track slot background
                                            Box(
                                                modifier = Modifier
                                                    .width(18.dp)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                                    .background(LXProgressTrack.copy(alpha = 0.35f))
                                            )

                                            // Filled bar
                                            if (count > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(18.dp)
                                                        .fillMaxHeight(fraction = heightFraction.coerceIn(0.04f, 1f))
                                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                                        .background(
                                                            if (isCurrentInspected) LXScoreGold
                                                            else Color(0xFF4C6EF5) // Sleek indigo/blue matching sample
                                                        )
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(6.dp))

                                        // Score Number (Horizontal row at bottom)
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (isCurrentInspected) LXScoreGold else Color.Transparent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "$score",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (isCurrentInspected) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = if (isCurrentInspected) LXBackgroundBlack else LXTextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Inspected Score Tooltip / Card (or peak score by default)
                        val activeInspect = inspectedScore ?: data.distribution.maxBy { it.value }.key
                        val inspectCount = data.distribution[activeInspect] ?: 0
                        val inspectPercent = if (data.scoredCount > 0) (inspectCount * 100f / data.scoredCount) else 0f

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LXSurfaceBlack)
                                .border(1.dp, LXBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Score: $activeInspect — ${getScoreLabel(activeInspect)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LXScoreGold
                                )
                                Text(
                                    text = "${formatCount(inspectCount)} entries (${String.format(Locale.US, "%.1f", inspectPercent)}% of scored)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LXTextSecondary
                                )
                            }
                            Text(
                                text = "★ $activeInspect/10",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LXScoreGold
                            )
                        }
                    }
                }

                // Summary Stats Footer (Matching Image 1: Days/Completed, Scored Anime, Mean Score)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LXSurfaceElevated)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Scored $selectedCategoryDisplayName",
                            style = MaterialTheme.typography.labelSmall,
                            color = LXTextSecondary
                        )
                        Text(
                            text = formatCount(data.scoredCount),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXPrimaryGreen
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Mean Score",
                            style = MaterialTheme.typography.labelSmall,
                            color = LXTextSecondary
                        )
                        Text(
                            text = formatMeanScore(data.meanScore),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXScoreGold
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Total Entries",
                            style = MaterialTheme.typography.labelSmall,
                            color = LXTextSecondary
                        )
                        Text(
                            text = formatCount(data.totalCategoryEntries),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
}

@Composable
private fun MetricColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = LXPrimaryGreen,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
        )
        Text(
            text = label,
            color = LXTextSecondary,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/** Formats mean score to 2 decimal places, returning "—" when no scored entries exist. */
internal fun formatMeanScore(score: Double): String =
    if (score > 0.0) String.format(Locale.US, "%.2f", score) else "\u2014"

/** Formats the empty-state subtitle for [ScoreDistributionSheet], respecting the Completed Only filter (STA-10). */
internal fun formatScoreEmptyStateSubtitle(completedOnly: Boolean, filteredCount: Int): String =
    if (completedOnly) {
        "No completed entries are scored yet."
    } else {
        "Found ${com.lx.tracklist.util.plural(filteredCount, "entry", "entries")}, but none have been scored 1–10 yet."
    }

/**
 * Resolves the primary consumed-unit row for [CategoryStatSummary] per WRD-23:
 * Music uses "Tracks Listened" (completed + relistens), Movies use "Movies Watched" (completed + rewatches),
 * Anime/TV use "Episodes", print uses "Chapters", and Games omit it.
 */
internal fun resolveMalPrimaryCountMetric(summary: CategoryStatSummary): Pair<String, Int>? {
    val completedWithRepeats = (summary.statusCounts[MediaStatus.COMPLETED] ?: 0) + summary.rewatchedCount
    return when {
        summary.isMusic -> "Tracks Listened" to completedWithRepeats
        summary.isGame -> null
        summary.isMovie -> "Movies Watched" to completedWithRepeats
        summary.isVideo -> "Episodes" to summary.episodesCount
        else -> "Chapters" to summary.chaptersCount
    }
}

/**
 * Shared category accent color map across all 8 [MediaType]s plus custom category `colorHex` (STA-06).
 */
internal fun categoryAccentColor(
    categoryKey: String?,
    customCategories: List<CustomCategory>
): Color {
    val explicitCustom = parseCustomStatsName(categoryKey)
    val customCat = (explicitCustom ?: categoryKey)?.let { lookup ->
        customCategories.firstOrNull { it.name.equals(lookup.trim(), ignoreCase = true) }
    }
    if (customCat != null) {
        return parseHexColor(customCat.colorHex, fallback = LXPrimaryGreen)
    }
    return when (categoryKey?.uppercase(Locale.US)) {
        "ANIME" -> Color(0xFFE54D4D)
        "MANGA" -> Color(0xFFF0932B)
        "MANHWA" -> Color(0xFF6C5CE7)
        "MOVIE" -> Color(0xFF00CEC9)
        "SHOW" -> Color(0xFF0984E3)
        "BOOK" -> Color(0xFFE84393)
        "GAME" -> Color(0xFF10B981)
        "MUSIC" -> Color(0xFFEC4899)
        else -> LXPrimaryGreen
    }
}

internal data class MalUnitRow(
    val label: String,
    val value: String,
    val isHighlight: Boolean = false
)

/**
 * Resolves the unit rows shown in the right column of [MalCategoryStatsCard] per STA-06:
 * - "All Categories": every non-zero consumed unit row
 * - Anime / TV Shows: Episodes (+ Seasons for TV Shows)
 * - Movies: Movies Watched
 * - Games: Hours Played (when > 0) and Completed
 * - Music: Listening Time (when > 0) and Tracks Listened
 * - Manga / Manhwa / Books: Chapters, Volumes (when > 0), and Pages (when > 0)
 */
internal fun resolveMalUnitRows(summary: CategoryStatSummary): List<MalUnitRow> {
    if (summary.isAll) {
        return buildList {
            if (summary.episodesCount > 0) add(MalUnitRow("Episodes", summary.episodesCount.formatCommas()))
            if (summary.chaptersCount > 0) add(MalUnitRow("Chapters", summary.chaptersCount.formatCommas()))
            if (summary.volumesCount > 0) add(MalUnitRow("Volumes", summary.volumesCount.formatCommas()))
            if (summary.pagesCount > 0) add(MalUnitRow("Pages", summary.pagesCount.formatCommas()))
            if (summary.moviesWatchedCount > 0) add(MalUnitRow("Movies Watched", summary.moviesWatchedCount.formatCommas()))
            if (summary.tracksListenedCount > 0) add(MalUnitRow("Tracks Listened", summary.tracksListenedCount.formatCommas()))
            if (summary.hoursPlayed > 0.0) add(MalUnitRow("Hours Played", DurationFormatter.formatHours(summary.hoursPlayed), isHighlight = true))
            if (summary.listeningHours > 0.0) add(MalUnitRow("Listening Time", DurationFormatter.formatHours(summary.listeningHours), isHighlight = true))
        }
    }
    return when {
        summary.isMusic -> buildList {
            val hours = summary.listeningHours.takeIf { it > 0.0 } ?: (summary.daysSpent * 24.0)
            if (hours > 0.0) {
                add(MalUnitRow("Listening Time", DurationFormatter.formatHours(hours), isHighlight = true))
            }
            resolveMalPrimaryCountMetric(summary)?.let { (label, count) ->
                add(MalUnitRow(label, count.formatCommas()))
            }
        }
        summary.isGame -> buildList {
            val hours = summary.hoursPlayed.takeIf { it > 0.0 } ?: (summary.daysSpent * 24.0)
            if (hours > 0.0) {
                add(MalUnitRow("Hours Played", DurationFormatter.formatHours(hours), isHighlight = true))
            }
            add(MalUnitRow("Completed", (summary.statusCounts[MediaStatus.COMPLETED] ?: 0).formatCommas()))
        }
        summary.isMovie -> listOfNotNull(
            resolveMalPrimaryCountMetric(summary)?.let { (label, count) -> MalUnitRow(label, count.formatCommas()) }
        )
        summary.isVideo -> buildList {
            add(MalUnitRow("Episodes", summary.episodesCount.formatCommas()))
            if (summary.isShow && summary.seasonsCount > 0) {
                add(MalUnitRow("Seasons", summary.seasonsCount.formatCommas()))
            }
        }
        else -> buildList {
            add(MalUnitRow("Chapters", summary.chaptersCount.formatCommas()))
            if (summary.volumesCount > 0) add(MalUnitRow("Volumes", summary.volumesCount.formatCommas()))
            if (summary.pagesCount > 0) add(MalUnitRow("Pages", summary.pagesCount.formatCommas()))
        }
    }
}
