package com.lx.tracklist.ui.edit

import com.lx.tracklist.data.model.ExternalSources
import kotlin.math.roundToInt
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explicit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lx.tracklist.R
import com.lx.tracklist.data.remote.JikanMediaDetails
import com.lx.tracklist.data.remote.mal.MalSyncManager
import com.lx.tracklist.util.ExternalLinkHelper
import com.lx.tracklist.data.remote.TmdbSearchResult
import java.util.Date
import java.util.Locale
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.effectiveMediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.model.SoftwarePlatforms
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.data.remote.GameSearchResult
import com.lx.tracklist.data.remote.MusicSearchResult
import com.lx.tracklist.data.remote.SoftwareSearchResult
import com.lx.tracklist.ui.components.CoverImageSearchDialog
import com.lx.tracklist.ui.components.LXBadge
import com.lx.tracklist.ui.components.LXChip
import com.lx.tracklist.ui.components.LXConfirmDialog
import com.lx.tracklist.ui.components.LXDialog
import com.lx.tracklist.ui.components.LXOpenMenu
import com.lx.tracklist.ui.components.SteamGridDbPickerSheet
import com.lx.tracklist.ui.components.UserAvatarButton
import com.lx.tracklist.ui.theme.LocalLXColors
import com.lx.tracklist.ui.search.OriginalLanguageRegistry
import com.lx.tracklist.ui.theme.LXBackgroundBlack
import com.lx.tracklist.ui.theme.ThemeManager
import com.lx.tracklist.ui.theme.LXBorder
import com.lx.tracklist.ui.theme.LXErrorRed
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXScoreGold
import com.lx.tracklist.ui.theme.LXSurfaceBlack
import com.lx.tracklist.ui.theme.LXSurfaceElevated
import com.lx.tracklist.ui.theme.LXTextPrimary
import com.lx.tracklist.ui.theme.LXTextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditScreen(
    viewModel: AddEditViewModel,
    onNavigateBack: () -> Unit,
    activeUser: UserProfile? = null,
    onUserAvatarClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val syncState by viewModel.syncState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showExternalSyncDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val customCategories by viewModel.customCategories.collectAsState(initial = emptyList())
    val subCategories by viewModel.subCategories.collectAsState(initial = emptyList())
    var showCoverSearchDialog by remember { mutableStateOf(false) }
    var showSteamGridPicker by remember { mutableStateOf(false) }
    var mainCategoryExpanded by remember { mutableStateOf(false) }
    var subCategoryExpanded by remember { mutableStateOf(false) }
    var pendingMainCategory by remember { mutableStateOf<MainCategoryItem?>(null) }
    var pendingSubCategoryChange by remember { mutableStateOf<PendingSubCategoryChange?>(null) }
    var isForeignDbUnlocked by remember { mutableStateOf(false) }
    var showForeignDbWarningDialog by remember { mutableStateOf(false) }
    var showLanguagePickerDialog by remember { mutableStateOf(false) }
    var databaseSourceExpanded by remember { mutableStateOf(false) }
    var externalScoreSourceExpanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val pendingFieldCommits = remember { LinkedHashMap<String, () -> Boolean>() }
    val softwareValidationError = if (state.mediaType == MediaType.SOFTWARE) {
        validateSoftwareHours(state.customUnitCurrent, state.customUnitTotal)
    } else null
    val isSaveDisabled = state.isSaving || state.isSaved || softwareValidationError != null

    val handleSave: () -> Unit = {
        if (!isSaveDisabled) {
            val results = pendingFieldCommits.values.toList().map { it() }
            if (results.all { it }) {
                focusManager.clearFocus()
                viewModel.saveEntry()
            }
        }
    }

    var showDiscardChangesDialog by remember { mutableStateOf(false) }
    val handleBackRequest: () -> Unit = {
        if (viewModel.hasUnsavedChanges()) {
            showDiscardChangesDialog = true
        } else {
            onNavigateBack()
        }
    }

    BackHandler(onBack = handleBackRequest)

    LaunchedEffect(Unit) {
        viewModel.savedEvent.collect {
            onNavigateBack()
        }
    }

    LaunchedEffect(syncState.successMessage) {
        val msg = syncState.successMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSyncMessage()
        }
    }

    if (showDiscardChangesDialog) {
        LXConfirmDialog(
            title = "Discard changes?",
            message = "You have unsaved changes. Leave without saving?",
            confirmText = "Discard",
            destructive = true,
            onConfirm = {
                showDiscardChangesDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardChangesDialog = false }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = if (ThemeManager.effectiveBackgroundImage != null) Color.Transparent else LXBackgroundBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (state.id == 0L) "Add New Entry" else "Edit Entry",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                },
                navigationIcon = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 4.dp)
                    ) {
                        IconButton(onClick = handleBackRequest) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = LXPrimaryGreen
                            )
                        }
                        UserAvatarButton(
                            activeUser = activeUser,
                            onClick = onUserAvatarClick,
                            size = 32.dp,
                            paddingStart = 0.dp,
                            paddingEnd = 4.dp
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = handleSave,
                        enabled = !isSaveDisabled
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Save",
                            tint = if (isSaveDisabled) LXTextSecondary else LXPrimaryGreen
                        )
                    }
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
                    .widthIn(max = 760.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            if (state.errorMessage != null) {
                Text(
                    text = state.errorMessage ?: "",
                    color = LXErrorRed,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // Title
            OutlinedTextField(
                value = state.title,
                onValueChange = { viewModel.updateTitle(it) },
                label = { Text("Title *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = outlinedColors()
            )

            // Sync from External DB Option (shown once title is added)
            if (state.title.isNotBlank()) {
                var showSyncDropdown by remember { mutableStateOf(false) }

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showSyncDropdown = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = LXSurfaceElevated.copy(alpha = 0.5f),
                            contentColor = LXPrimaryGreen
                        ),
                        border = BorderStroke(1.dp, LXPrimaryGreen.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = LXPrimaryGreen
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sync from External DB",
                            color = LXPrimaryGreen,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = LXPrimaryGreen
                        )
                    }

                    DropdownMenu(
                        expanded = showSyncDropdown,
                        onDismissRequest = { showSyncDropdown = false },
                        modifier = Modifier
                            .background(LXSurfaceElevated)
                            .border(1.dp, LXBorder, RoundedCornerShape(8.dp))
                    ) {
                        val orderedMenuSources = remember(state.mediaType) {
                            AddEditViewModel.externalSyncSourcesFor(state.mediaType)
                        }

                        orderedMenuSources.forEachIndexed { idx, src ->
                            if (idx > 0) {
                                HorizontalDivider(color = LXBorder.copy(alpha = 0.5f))
                            }
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (src == ExternalDbSource.TMDB) {
                                            Image(
                                                painter = painterResource(R.drawable.ic_tmdb_logo),
                                                contentDescription = "TMDB",
                                                modifier = Modifier.height(14.dp).width(20.dp)
                                            )
                                        }
                                        Column {
                                            Text(syncMenuTitle(src, state.mediaType), fontWeight = FontWeight.Bold, color = LXTextPrimary)
                                            Text(syncMenuSubtitle(src, state.mediaType), style = MaterialTheme.typography.labelMedium, color = LXTextSecondary)
                                        }
                                    }
                                },
                                onClick = {
                                    showSyncDropdown = false
                                    viewModel.searchExternalDb(state.title, src, context)
                                    showExternalSyncDialog = true
                                }
                            )
                        }
                    }
                }
            }

            // Alternate Titles (Support for multiple alternate titles)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Alternate Titles (Optional)",
                        style = MaterialTheme.typography.titleSmall,
                        color = LXTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { viewModel.addAlternateTitle() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "+ Add Alternate Title",
                            maxLines = 1,
                            softWrap = false,
                            color = LXPrimaryGreen,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                if (state.alternateTitles.isEmpty()) {
                    Text(
                        text = "No alternate titles added",
                        style = MaterialTheme.typography.bodySmall,
                        color = LXTextSecondary.copy(alpha = 0.7f),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                } else {
                    state.alternateTitles.forEachIndexed { index, altTitle ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = altTitle,
                                onValueChange = { viewModel.updateAlternateTitle(index, it) },
                                label = { Text("Alternate Title ${index + 1}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                placeholder = { Text(state.mediaType.alternateTitlePlaceholderExample(state.customCategory)) },
                                singleLine = true,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                                colors = outlinedColors()
                            )
                            IconButton(onClick = { viewModel.removeAlternateTitle(index) }) {
                                Icon(Icons.Default.Close, contentDescription = "Remove", tint = LXErrorRed)
                            }
                        }
                    }
                }
            }

            // Status Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Status", style = MaterialTheme.typography.titleSmall, color = LXTextPrimary)
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MediaStatus.entries.forEach { st ->
                            FilterChip(
                                selected = state.status == st,
                                onClick = { viewModel.updateStatus(st) },
                                label = { Text(st.getDisplayLabel(state.mediaType), style = MaterialTheme.typography.bodySmall) },
                                modifier = Modifier.height(32.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LXPrimaryGreen,
                                    selectedLabelColor = LXBackgroundBlack,
                                    containerColor = LXSurfaceElevated,
                                    labelColor = LXTextSecondary
                                )
                            )
                        }
                    }
                }
            }

            // Score Picker (0-10)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Score", style = MaterialTheme.typography.titleSmall, color = LXTextPrimary)
                    Text(
                        text = if (state.score != null && state.score!! > 0) "${state.score}/10" else "Unrated",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LXScoreGold,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (0..10).forEach { s ->
                        val isSelected = if (s == 0) (state.score == null || state.score!! <= 0) else state.score == s
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) LXScoreGold else LXSurfaceElevated)
                                .clickable {
                                    viewModel.updateScore(if (s == 0 || state.score == s) null else s)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (s == 0) "-" else "$s",
                                color = if (isSelected) LXBackgroundBlack else LXTextSecondary,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            // Priority Picker (Low / Medium / High)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val themeColors = LocalLXColors.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Priority",
                        style = MaterialTheme.typography.titleSmall,
                        color = themeColors.textPrimary
                    )
                    Text(
                        text = state.priority.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = themeColors.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Priority.entries.forEach { priority ->
                        LXChip(
                            selected = state.priority == priority,
                            label = priority.displayName,
                            onClick = { viewModel.updatePriority(priority) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Type-Specific Tracking Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                border = androidx.compose.foundation.BorderStroke(1.dp, LXBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Progress Tracking",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LXPrimaryGreen
                    )

                    when (state.mediaType) {
                        MediaType.ANIME, MediaType.SHOW -> {
                            val hasSeasonTracking = state.mediaType == MediaType.SHOW && state.seasonEpisodes.any { it > 0 }
                            val curSeasonEps = if (hasSeasonTracking) {
                                state.seasonEpisodes.getOrElse(state.currentSeasons - 1) { 0 }
                            } else 0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = if (state.currentEpisodes > 0) state.currentEpisodes.toString() else "",
                                    onValueChange = { viewModel.updateCurrentEpisodes(it.toIntOrNull() ?: 0) },
                                    label = { Text(if (hasSeasonTracking) "Season Episodes" else "Watched Episodes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    singleLine = true,
                                    maxLines = 1,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    colors = outlinedColors()
                                )
                                if (state.isAiring) {
                                    OutlinedTextField(
                                        value = if (state.airedEpisodes > 0) state.airedEpisodes.toString() else "",
                                        onValueChange = { viewModel.updateAiredEpisodes(it.toIntOrNull() ?: 0) },
                                        label = { Text("Aired Episodes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        maxLines = 1,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        colors = outlinedColors()
                                    )
                                }
                                OutlinedTextField(
                                    value = if (state.totalEpisodes > 0) state.totalEpisodes.toString() else "",
                                    onValueChange = { viewModel.updateTotalEpisodes(it.toIntOrNull() ?: 0) },
                                    label = { Text("Total Episodes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    singleLine = true,
                                    maxLines = 1,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    colors = outlinedColors()
                                )
                            }

                            if (state.mediaType == MediaType.SHOW) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = if (state.currentSeasons > 0) state.currentSeasons.toString() else "",
                                        onValueChange = { viewModel.updateCurrentSeasons(it.toIntOrNull() ?: 0) },
                                        label = { Text("Current Season", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        placeholder = { Text("1") },
                                        singleLine = true,
                                        maxLines = 1,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        colors = outlinedColors()
                                    )
                                    OutlinedTextField(
                                        value = if (state.totalSeasons > 0) state.totalSeasons.toString() else "",
                                        onValueChange = { viewModel.updateTotalSeasons(it.toIntOrNull() ?: 0) },
                                        label = { Text("Total Seasons", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        placeholder = { Text("1") },
                                        singleLine = true,
                                        maxLines = 1,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        colors = outlinedColors()
                                    )
                                }

                                var showSeasonEditor by remember { mutableStateOf(false) }
                                val displaySeasonCount = state.totalSeasons.coerceIn(1, 200)
                                val trackedSeasonEpsSum = (0 until displaySeasonCount).sumOf { state.seasonEpisodes.getOrElse(it) { 0 } }
                                val seasonSummaryText = if (hasSeasonTracking) {
                                    val curStr = if (curSeasonEps > 0) "S${state.currentSeasons}: $curSeasonEps eps • " else ""
                                    "${curStr}${displaySeasonCount} seasons ($trackedSeasonEpsSum eps total)"
                                } else {
                                    "Tap to set episodes per season (auto-advances season)"
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = LXSurfaceElevated,
                                    border = BorderStroke(1.dp, LXBorder.copy(alpha = 0.7f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateContentSize()
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showSeasonEditor = !showSeasonEditor },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Season-by-Season Episodes",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (hasSeasonTracking) LXPrimaryGreen else LXTextPrimary
                                                )
                                                Text(
                                                    text = seasonSummaryText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = LXTextSecondary
                                                )
                                            }
                                            Icon(
                                                imageVector = if (showSeasonEditor) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = if (showSeasonEditor) "Collapse seasons" else "Expand seasons",
                                                tint = LXTextSecondary
                                            )
                                        }

                                        if (showSeasonEditor) {
                                            HorizontalDivider(color = LXBorder.copy(alpha = 0.5f))
                                            Text(
                                                text = "When you finish a season's last episode and tap +1, it advances to the next season at Ep 1.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = LXTextSecondary
                                            )
                                            val seasonIndices = (0 until displaySeasonCount).toList()
                                            seasonIndices.chunked(3).forEach { rowIndices ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(IntrinsicSize.Min),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    rowIndices.forEach { sIdx ->
                                                        val epVal = state.seasonEpisodes.getOrElse(sIdx) { 0 }
                                                        val isCurSeason = (sIdx + 1) == state.currentSeasons
                                                        OutlinedTextField(
                                                            value = if (epVal > 0) epVal.toString() else "",
                                                            onValueChange = { txt ->
                                                                viewModel.updateSeasonEpisodeCount(sIdx, txt.toIntOrNull() ?: 0)
                                                            },
                                                            label = {
                                                                Text(
                                                                    text = "S${sIdx + 1} Eps",
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    color = if (isCurSeason) LXPrimaryGreen else LXTextSecondary
                                                                )
                                                            },
                                                            placeholder = { Text("?") },
                                                            singleLine = true,
                                                            maxLines = 1,
                                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxHeight(),
                                                            colors = outlinedColors()
                                                        )
                                                    }
                                                    repeat(3 - rowIndices.size) {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                            if (state.totalSeasons > 200) {
                                                Text(
                                                    text = "Showing first 200 seasons.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = LXTextSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = if (state.episodeLengthMinutes != null && state.episodeLengthMinutes!! > 0) state.episodeLengthMinutes.toString() else "",
                                onValueChange = { viewModel.updateEpisodeLengthMinutes(it.toIntOrNull()?.takeIf { len -> len > 0 }) },
                                label = { Text("Episode Length (min)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                placeholder = { Text("e.g. 24") },
                                singleLine = true,
                                maxLines = 1,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                                colors = outlinedColors()
                            )

                            CurrentPlaybackTimeSection(
                                currentTimeSeconds = state.currentTimeSeconds,
                                runtimeMinutes = state.episodeLengthMinutes,
                                onUpdateTime = { viewModel.updateCurrentTimeSeconds(it) },
                                pendingCommits = pendingFieldCommits
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Currently Airing?", color = LXTextPrimary, style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = state.isAiring,
                                    onCheckedChange = { viewModel.updateIsAiring(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = LXBackgroundBlack,
                                        checkedTrackColor = LXPrimaryGreen
                                    )
                                )
                            }
                        }

                        MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> {
                            val readingUnit = TrackingUnit.sanitizeForMediaType(state.trackingUnit, state.mediaType)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Tracking Unit", style = MaterialTheme.typography.bodyMedium, color = LXTextSecondary)
                                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        TrackingUnit.READING_UNITS.forEach { unit ->
                                            FilterChip(
                                                selected = readingUnit == unit,
                                                onClick = { viewModel.updateTrackingUnit(unit) },
                                                label = { Text(unit.displayName, style = MaterialTheme.typography.bodySmall) },
                                                modifier = Modifier.height(28.dp),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = LXPrimaryGreen,
                                                    selectedLabelColor = LXBackgroundBlack,
                                                    containerColor = LXSurfaceElevated,
                                                    labelColor = LXTextSecondary
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            if (readingUnit == TrackingUnit.CHAPTERS || readingUnit == TrackingUnit.COMBINED) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = if (state.currentChapters > 0) state.currentChapters.toString() else "",
                                        onValueChange = { viewModel.updateCurrentChapters(it.toIntOrNull() ?: 0) },
                                        label = { Text("Read Chapters", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        maxLines = 1,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        colors = outlinedColors()
                                    )
                                    if (state.isAiring) {
                                        OutlinedTextField(
                                            value = if (state.airedChapters > 0) state.airedChapters.toString() else "",
                                            onValueChange = { viewModel.updateAiredChapters(it.toIntOrNull() ?: 0) },
                                            label = { Text("Published Chapters", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            singleLine = true,
                                            maxLines = 1,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                            colors = outlinedColors()
                                        )
                                    }
                                    OutlinedTextField(
                                        value = if (state.totalChapters > 0) state.totalChapters.toString() else "",
                                        onValueChange = { viewModel.updateTotalChapters(it.toIntOrNull() ?: 0) },
                                        label = { Text("Total Chapters", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        maxLines = 1,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        colors = outlinedColors()
                                    )
                                }
                            }

                            if (readingUnit == TrackingUnit.VOLUMES || readingUnit == TrackingUnit.COMBINED) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = if (state.currentVolumes > 0) state.currentVolumes.toString() else "",
                                        onValueChange = { viewModel.updateCurrentVolumes(it.toIntOrNull() ?: 0) },
                                        label = { Text("Read Volumes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        maxLines = 1,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        colors = outlinedColors()
                                    )
                                    OutlinedTextField(
                                        value = if (state.totalVolumes > 0) state.totalVolumes.toString() else "",
                                        onValueChange = { viewModel.updateTotalVolumes(it.toIntOrNull() ?: 0) },
                                        label = { Text("Total Volumes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        maxLines = 1,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        colors = outlinedColors()
                                    )
                                }
                            }

                            if (readingUnit == TrackingUnit.PAGES || readingUnit == TrackingUnit.COMBINED) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = if (state.currentPages > 0) state.currentPages.toString() else "",
                                        onValueChange = { viewModel.updateCurrentPages(it.toIntOrNull() ?: 0) },
                                        label = { Text("Read Pages", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        maxLines = 1,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        colors = outlinedColors()
                                    )
                                    OutlinedTextField(
                                        value = if (state.totalPages > 0) state.totalPages.toString() else "",
                                        onValueChange = { viewModel.updateTotalPages(it.toIntOrNull() ?: 0) },
                                        label = { Text("Total Pages", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        maxLines = 1,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        colors = outlinedColors()
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Currently Publishing / Ongoing?", color = LXTextPrimary, style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = state.isAiring,
                                    onCheckedChange = { viewModel.updateIsAiring(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = LXBackgroundBlack,
                                        checkedTrackColor = LXPrimaryGreen
                                    )
                                )
                            }
                        }

                        MediaType.MOVIE -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.movieSeriesName,
                                    onValueChange = { viewModel.updateMovieSeriesName(it) },
                                    label = { Text("Franchise / Series", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    singleLine = true,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .weight(1.5f)
                                        .fillMaxHeight(),
                                    colors = outlinedColors()
                                )
                                OutlinedTextField(
                                    value = if ((state.movieSeriesNumber ?: 0) > 0) state.movieSeriesNumber.toString() else "",
                                    onValueChange = { viewModel.updateMovieSeriesNumber(it.toIntOrNull()?.takeIf { v -> v > 0 }) },
                                    label = { Text("Movie #", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    placeholder = { Text("Optional") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    colors = outlinedColors()
                                )
                            }

                            OutlinedTextField(
                                value = state.runtimeMinutes?.takeIf { it > 0 }?.toString() ?: "",
                                onValueChange = { viewModel.updateDurationMinutes(it.toIntOrNull()?.takeIf { len -> len > 0 }) },
                                label = { Text("Runtime (min)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                placeholder = { Text("e.g. 110") },
                                singleLine = true,
                                maxLines = 1,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                                colors = outlinedColors()
                            )

                            CurrentPlaybackTimeSection(
                                currentTimeSeconds = state.currentTimeSeconds,
                                runtimeMinutes = state.runtimeMinutes,
                                onUpdateTime = { viewModel.updateCurrentTimeSeconds(it) },
                                pendingCommits = pendingFieldCommits
                            )
                        }
                        MediaType.GAME -> {
                            // Platforms Section
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Platforms",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LXTextPrimary
                                )
                                val presetPlatforms = remember {
                                    MediaEntry.CANONICAL_GAME_PLATFORMS
                                }
                                val currentPlatforms = remember(state.gamePlatforms) {
                                    MediaEntry.splitRawGamePlatforms(state.gamePlatforms)
                                }
                                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        presetPlatforms.forEach { platform ->
                                            val isSelected = currentPlatforms.any {
                                                it.equals(platform, ignoreCase = true) ||
                                                    MediaEntry.canonicalizeGamePlatform(it).equals(platform, ignoreCase = true)
                                            }
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { viewModel.toggleGamePlatform(platform) },
                                                label = { Text(platform, style = MaterialTheme.typography.labelMedium) },
                                                modifier = Modifier.height(28.dp),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = LXPrimaryGreen,
                                                    selectedLabelColor = LXBackgroundBlack,
                                                    containerColor = LXSurfaceElevated,
                                                    labelColor = LXTextSecondary
                                                )
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = state.gamePlatforms,
                                    onValueChange = { viewModel.updateGamePlatforms(it) },
                                    label = { Text("Platform(s) (comma-separated or custom)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    placeholder = { Text("e.g. PC, PlayStation, Xbox, Switch, Mobile, Retro") },
                                    singleLine = true,
                                    maxLines = 1,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = outlinedColors()
                                )
                            }

                            // Progress Tracking
                            HorizontalDivider(color = LXBorder.copy(alpha = 0.5f))

                            Text(
                                text = "Tracking Unit",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LXTextPrimary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = state.trackingUnit != TrackingUnit.CUSTOM,
                                    onClick = { viewModel.updateTrackingUnit(TrackingUnit.PERCENTAGE) },
                                    label = { Text("Percentage (0–100%)", style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.weight(1f).height(28.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LXPrimaryGreen,
                                        selectedLabelColor = LXBackgroundBlack,
                                        containerColor = LXSurfaceElevated,
                                        labelColor = LXTextSecondary
                                    )
                                )
                                FilterChip(
                                    selected = state.trackingUnit == TrackingUnit.CUSTOM,
                                    onClick = { viewModel.updateTrackingUnit(TrackingUnit.CUSTOM) },
                                    label = { Text("Custom Unit", style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.weight(1f).height(28.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LXPrimaryGreen,
                                        selectedLabelColor = LXBackgroundBlack,
                                        containerColor = LXSurfaceElevated,
                                        labelColor = LXTextSecondary
                                    )
                                )
                            }

                            if (state.trackingUnit != TrackingUnit.CUSTOM) {
                                // Percentage Mode Slider & Controls
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Progress: ${state.gameProgressPercent}%",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = LXPrimaryGreen
                                        )
                                        if (state.gameProgressPercent >= 100) {
                                            Surface(
                                                color = LXPrimaryGreen.copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = "Completed",
                                                    color = LXPrimaryGreen,
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    Slider(
                                        value = state.gameProgressPercent.toFloat(),
                                        onValueChange = { viewModel.updateGameProgressPercent(it.roundToInt()) },
                                        valueRange = 0f..100f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = LXPrimaryGreen,
                                            activeTrackColor = LXPrimaryGreen,
                                            inactiveTrackColor = LXBorder
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    if (state.durationMinutes != null && state.durationMinutes!! > 0) {
                                        val h = state.durationMinutes!! / 60
                                        val m = state.durationMinutes!! % 60
                                        val durStr = if (h > 0 && m > 0) "${h}h ${m}m" else if (h > 0) "${h}h" else "${m}m"
                                        Text(
                                            text = "⏱️ Avg 100% Completion: ~$durStr",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LXPrimaryGreen.copy(alpha = 0.9f)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { viewModel.updateGameProgressPercent(state.gameProgressPercent - 5) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text("-5%", style = MaterialTheme.typography.labelMedium)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.updateGameProgressPercent(state.gameProgressPercent - 1) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text("-1%", style = MaterialTheme.typography.labelMedium)
                                        }
                                        val focusRequester = remember { FocusRequester() }
                                        val focusManager = LocalFocusManager.current
                                        var isFocused by remember { mutableStateOf(false) }
                                        var localText by remember { mutableStateOf(state.gameProgressPercent.toString()) }

                                        LaunchedEffect(state.gameProgressPercent) {
                                            if (!isFocused) {
                                                if (localText.toIntOrNull() != state.gameProgressPercent) {
                                                    localText = state.gameProgressPercent.toString()
                                                }
                                            }
                                        }

                                        BasicTextField(
                                            value = localText,
                                            onValueChange = { input ->
                                                val digits = input.filter { it.isDigit() }.take(3)
                                                localText = digits
                                                val num = digits.toIntOrNull()
                                                if (num != null) {
                                                    val clamped = num.coerceIn(0, 100)
                                                    viewModel.updateGameProgressPercent(clamped)
                                                } else if (digits.isEmpty()) {
                                                    viewModel.updateGameProgressPercent(0)
                                                }
                                            },
                                            textStyle = MaterialTheme.typography.labelLarge.copy(
                                                color = LXTextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center
                                            ),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Number,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onDone = {
                                                    focusManager.clearFocus()
                                                }
                                            ),
                                            singleLine = true,
                                            maxLines = 1,
                                            cursorBrush = SolidColor(LXPrimaryGreen),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(32.dp)
                                                .background(LXSurfaceElevated, RoundedCornerShape(6.dp))
                                                .border(
                                                    width = if (isFocused) 1.5.dp else 1.dp,
                                                    color = if (isFocused) LXPrimaryGreen else LXBorder,
                                                    shape = RoundedCornerShape(6.dp)
                                                )
                                                .focusRequester(focusRequester)
                                                .onFocusChanged { focusState ->
                                                    isFocused = focusState.isFocused
                                                    if (!focusState.isFocused && localText.isEmpty()) {
                                                        localText = state.gameProgressPercent.toString()
                                                    }
                                                },
                                            decorationBox = { innerTextField ->
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (localText.isEmpty()) {
                                                        Text(
                                                            text = "0",
                                                            color = LXTextSecondary.copy(alpha = 0.4f),
                                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                            textAlign = TextAlign.Center
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                            }
                                        )
                                        OutlinedButton(
                                            onClick = { viewModel.updateGameProgressPercent(state.gameProgressPercent + 1) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text("+1%", style = MaterialTheme.typography.labelMedium)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.updateGameProgressPercent(state.gameProgressPercent + 5) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text("+5%", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            } else {
                                // Custom Units Mode
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Unit Presets",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LXTextSecondary
                                    )
                                    val unitPresets = remember {
                                        listOf("Levels", "Cities", "Chapters", "Missions", "Hours", "Quests")
                                    }
                                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            unitPresets.forEach { preset ->
                                                val isSelected = state.customUnitLabel.equals(preset, ignoreCase = true)
                                                FilterChip(
                                                    selected = isSelected,
                                                    onClick = { viewModel.updateCustomUnitLabel(preset) },
                                                    label = { Text(preset, style = MaterialTheme.typography.labelMedium) },
                                                    modifier = Modifier.height(28.dp),
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = LXPrimaryGreen,
                                                        selectedLabelColor = LXBackgroundBlack,
                                                        containerColor = LXSurfaceElevated,
                                                        labelColor = LXTextSecondary
                                                    )
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = state.customUnitLabel,
                                        onValueChange = { viewModel.updateCustomUnitLabel(it) },
                                        label = { Text("Unit Name (e.g. Levels, Chapters)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        maxLines = 1,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = outlinedColors()
                                    )

                                    var currentProgressText by remember {
                                        mutableStateOf(if (state.customUnitCurrent > 0.0) MediaEntry.formatCustomUnitValue(state.customUnitCurrent) else "")
                                    }
                                    var totalTargetText by remember {
                                        mutableStateOf(if ((state.customUnitTotal ?: 0.0) > 0.0) MediaEntry.formatCustomUnitValue(state.customUnitTotal!!) else "")
                                    }

                                    LaunchedEffect(state.customUnitCurrent) {
                                        if (currentProgressText.isEmpty() && state.customUnitCurrent == 0.0) {
                                            // Keep empty if user explicitly cleared it
                                        } else if (currentProgressText.toDoubleOrNull() != state.customUnitCurrent) {
                                            currentProgressText = if (state.customUnitCurrent > 0.0) MediaEntry.formatCustomUnitValue(state.customUnitCurrent) else ""
                                        }
                                    }

                                    LaunchedEffect(state.customUnitTotal) {
                                        val total = state.customUnitTotal ?: 0.0
                                        if (totalTargetText.isEmpty() && total == 0.0) {
                                            // Keep empty if user explicitly cleared it
                                        } else if (totalTargetText.toDoubleOrNull() != state.customUnitTotal) {
                                            totalTargetText = if (total > 0.0) MediaEntry.formatCustomUnitValue(total) else ""
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Min),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = currentProgressText,
                                            onValueChange = { input ->
                                                val filtered = input.replace(',', '.')
                                                if (filtered.isEmpty() || filtered.matches(Regex("""^\d*\.?\d*$"""))) {
                                                    currentProgressText = filtered
                                                    val parsed = filtered.toDoubleOrNull() ?: 0.0
                                                    viewModel.updateCustomUnitCurrent(parsed)
                                                }
                                            },
                                            label = { Text("Current Progress", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            placeholder = { Text("0") },
                                            singleLine = true,
                                            maxLines = 1,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                            colors = outlinedColors()
                                        )
                                        OutlinedTextField(
                                            value = totalTargetText,
                                            onValueChange = { input ->
                                                val filtered = input.replace(',', '.')
                                                if (filtered.isEmpty() || filtered.matches(Regex("""^\d*\.?\d*$"""))) {
                                                    totalTargetText = filtered
                                                    val parsed = filtered.toDoubleOrNull()?.takeIf { it > 0.0 }
                                                    viewModel.updateCustomUnitTotal(parsed)
                                                }
                                            },
                                            label = { Text("Total Target", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            placeholder = {
                                                val targetPlaceholder = if (state.customUnitLabel.equals("Hours", ignoreCase = true) && (state.avgCompletionMinutes ?: 0) > 0) {
                                                    "Avg: ${MediaEntry.formatCustomUnitValue(state.avgCompletionMinutes!! / 60.0)}"
                                                } else "Optional"
                                                Text(targetPlaceholder)
                                            },
                                            singleLine = true,
                                            maxLines = 1,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                            colors = outlinedColors()
                                        )
                                    }
                                }
                            }

                            // Average Completion Time (Editable & Auto-Populated)
                            val gameHoursField = rememberEditableParsedField(
                                fieldKey = "game_hours",
                                externalValue = state.avgCompletionMinutes,
                                formatExternal = AddEditInputParsers::formatMinutesAsHours,
                                parse = AddEditInputParsers::parseGameHoursToMinutes,
                                onCommit = { viewModel.updateDurationMinutes(it) },
                                pendingCommits = pendingFieldCommits
                            )
                            val gameHoursErr = gameHoursField.error()
                            OutlinedTextField(
                                value = gameHoursField.text(),
                                onValueChange = gameHoursField.onValueChange,
                                label = { Text("Avg 100% Completion (h)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                placeholder = { Text("e.g. 50 (auto-synced from IGDB/RAWG)") },
                                singleLine = true,
                                maxLines = 1,
                                isError = gameHoursErr != null,
                                supportingText = gameHoursErr?.let { err -> { Text(err, color = LXErrorRed) } },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (gameHoursField.commit()) {
                                            focusManager.clearFocus()
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(gameHoursField.modifier),
                                colors = outlinedColors()
                            )
                        }

                        MediaType.MUSIC -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.albumName,
                                    onValueChange = { viewModel.updateMovieSeriesName(it) },
                                    label = { Text("Album Name", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    singleLine = true,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .weight(1.5f)
                                        .fillMaxHeight(),
                                    colors = outlinedColors()
                                )
                                OutlinedTextField(
                                    value = state.trackNumber?.takeIf { it > 0 }?.toString() ?: "",
                                    onValueChange = { viewModel.updateMovieSeriesNumber(it.toIntOrNull()?.takeIf { v -> v > 0 }) },
                                    label = { Text("Track #", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    placeholder = { Text("Optional") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    colors = outlinedColors()
                                )
                            }

                            val musicDurationField = rememberEditableParsedField(
                                fieldKey = "music_duration",
                                externalValue = state.trackDurationSeconds,
                                formatExternal = AddEditInputParsers::formatMusicDurationSeconds,
                                parse = AddEditInputParsers::parseMusicDurationSeconds,
                                onCommit = { viewModel.updateDurationMinutes(it) },
                                pendingCommits = pendingFieldCommits
                            )
                            val musicDurationErr = musicDurationField.error()
                            OutlinedTextField(
                                value = musicDurationField.text(),
                                onValueChange = musicDurationField.onValueChange,
                                label = { Text("Track Length (m:ss)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                placeholder = { Text("e.g. 3:45 or 225") },
                                singleLine = true,
                                maxLines = 1,
                                isError = musicDurationErr != null,
                                supportingText = musicDurationErr?.let { err -> { Text(err, color = LXErrorRed) } },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (musicDurationField.commit()) {
                                            focusManager.clearFocus()
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(musicDurationField.modifier),
                                colors = outlinedColors()
                            )
                        }

                        MediaType.SOFTWARE -> {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Platforms",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LXTextPrimary
                                )
                                val presetPlatforms = remember { SoftwarePlatforms.CANONICAL }
                                val currentPlatforms = remember(state.gamePlatforms) {
                                    MediaEntry.splitRawGamePlatforms(state.gamePlatforms)
                                }
                                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        presetPlatforms.forEach { platform ->
                                            val isSelected = currentPlatforms.any {
                                                it.equals(platform, ignoreCase = true) ||
                                                    SoftwarePlatforms.canonicalize(it).equals(platform, ignoreCase = true)
                                            }
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { viewModel.toggleSoftwarePlatform(platform) },
                                                label = { Text(platform, style = MaterialTheme.typography.labelMedium) },
                                                modifier = Modifier.height(28.dp),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = LXPrimaryGreen,
                                                    selectedLabelColor = LXBackgroundBlack,
                                                    containerColor = LXSurfaceElevated,
                                                    labelColor = LXTextSecondary
                                                )
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = state.gamePlatforms,
                                    onValueChange = { viewModel.updateGamePlatforms(it) },
                                    label = { Text("Platform(s) (comma-separated or custom)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    placeholder = { Text("e.g. Windows, macOS, Linux, Android, iOS, Web") },
                                    singleLine = true,
                                    maxLines = 1,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = outlinedColors()
                                )
                            }

                            HorizontalDivider(color = LXBorder.copy(alpha = 0.5f))

                            var isHoursUsedFocused by remember { mutableStateOf(false) }
                            var isTotalHoursFocused by remember { mutableStateOf(false) }
                            var hoursUsedText by remember(state.id, state.mediaType) {
                                mutableStateOf(
                                    if (state.customUnitCurrent > 0.0) {
                                        MediaEntry.formatCustomUnitValue(state.customUnitCurrent)
                                    } else ""
                                )
                            }
                            var totalHoursText by remember(state.id, state.mediaType) {
                                mutableStateOf(
                                    state.customUnitTotal?.let { MediaEntry.formatCustomUnitValue(it) } ?: ""
                                )
                            }

                            LaunchedEffect(state.customUnitCurrent, state.mediaType) {
                                if (!isHoursUsedFocused) {
                                    val expected = if (state.customUnitCurrent > 0.0) {
                                        MediaEntry.formatCustomUnitValue(state.customUnitCurrent)
                                    } else ""
                                    if (hoursUsedText.toDoubleOrNull()?.coerceAtLeast(0.0) != state.customUnitCurrent &&
                                        !(hoursUsedText.isEmpty() && state.customUnitCurrent == 0.0)
                                    ) {
                                        hoursUsedText = expected
                                    }
                                }
                            }

                            LaunchedEffect(state.customUnitTotal, state.mediaType) {
                                if (!isTotalHoursFocused) {
                                    val expected = state.customUnitTotal?.let { MediaEntry.formatCustomUnitValue(it) } ?: ""
                                    if (totalHoursText.toDoubleOrNull() != state.customUnitTotal &&
                                        !(totalHoursText.isEmpty() && state.customUnitTotal == null)
                                    ) {
                                        totalHoursText = expected
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                OutlinedTextField(
                                    value = hoursUsedText,
                                    onValueChange = { input ->
                                        val filtered = input.replace(',', '.')
                                        if (filtered.isEmpty() || filtered.matches(Regex("""^-?\d*\.?\d*$"""))) {
                                            hoursUsedText = filtered
                                            val parsed = filtered.toDoubleOrNull()
                                            viewModel.updateCustomUnitCurrent(parsed ?: 0.0)
                                        }
                                    },
                                    label = { Text("Hours used", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    placeholder = { Text("0") },
                                    singleLine = true,
                                    maxLines = 1,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .onFocusChanged { isHoursUsedFocused = it.isFocused },
                                    colors = outlinedColors()
                                )
                                OutlinedTextField(
                                    value = totalHoursText,
                                    onValueChange = { input ->
                                        val filtered = input.replace(',', '.')
                                        if (filtered.isEmpty() || filtered.matches(Regex("""^-?\d*\.?\d*$"""))) {
                                            totalHoursText = filtered
                                            val parsed = filtered.toDoubleOrNull()
                                            viewModel.updateSoftwareTotalHours(parsed)
                                        }
                                    },
                                    label = { Text("Total hours", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    placeholder = { Text("100") },
                                    isError = softwareValidationError != null,
                                    supportingText = softwareValidationError?.let { err -> { Text(err, color = LXErrorRed) } },
                                    singleLine = true,
                                    maxLines = 1,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .onFocusChanged { isTotalHoursFocused = it.isFocused },
                                    colors = outlinedColors()
                                )
                            }
                        }
                    }
                }
            }

            // Dates & Schedule Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                border = BorderStroke(1.dp, LXBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Dates & Schedule",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LXPrimaryGreen
                    )

                    // Personal Watch / Reading / Playing / Listening Dates (WRD-08)
                    Text(
                        text = state.mediaType.personalDatesLabel(),
                        style = MaterialTheme.typography.labelLarge,
                        color = LXTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )

                    AdaptiveDateRow(
                        startLabel = "Started",
                        startTimestamp = state.startDate,
                        onStartDateSelected = { viewModel.updateStartDate(it) },
                        endLabel = "Finished",
                        endTimestamp = state.finishDate,
                        onEndDateSelected = { viewModel.updateFinishDate(it) }
                    )

                    HorizontalDivider(color = LXBorder.copy(alpha = 0.5f), thickness = 0.5.dp)

                    // Broadcast / Publishing / Release Dates
                    val isSingleReleaseDate = state.mediaType == MediaType.MOVIE ||
                        state.mediaType == MediaType.GAME ||
                        state.mediaType == MediaType.MUSIC ||
                        state.mediaType == MediaType.SOFTWARE
                    if (isSingleReleaseDate) {
                        DatePickerField(
                            label = "Release Date",
                            timestamp = state.airedStartDate,
                            onDateSelected = {
                                viewModel.updateAiredStartDate(it)
                                viewModel.updateAiredEndDate(null)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        val airedLabel = if (state.mediaType.isWatchType) "Aired Dates" else "Published Dates"
                        Text(
                            text = airedLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = LXTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )

                        AdaptiveDateRow(
                            startLabel = if (state.mediaType.isWatchType) "Aired From" else "Published From",
                            startTimestamp = state.airedStartDate,
                            onStartDateSelected = { viewModel.updateAiredStartDate(it) },
                            endLabel = if (state.mediaType.isWatchType) "Aired To" else "Published To",
                            endTimestamp = state.airedEndDate,
                            onEndDateSelected = { viewModel.updateAiredEndDate(it) }
                        )
                    }
                }
            }

            // Rewatch Details Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                border = BorderStroke(1.dp, LXBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${state.mediaType.repeatVerb()} Details",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LXPrimaryGreen
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Currently ${state.mediaType.repeatingLabel()}?",
                                color = LXTextPrimary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Flag that you are ${state.mediaType.repeatingLabel().lowercase(Locale.ROOT)} this title",
                                color = LXTextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = state.isRewatching,
                            onCheckedChange = { viewModel.updateIsRewatching(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = LXBackgroundBlack,
                                checkedTrackColor = LXPrimaryGreen
                            )
                        )
                    }
                    OutlinedTextField(
                        value = if (state.rewatchCount > 0) state.rewatchCount.toString() else "",
                        onValueChange = { viewModel.updateRewatchCount(it.toIntOrNull() ?: 0) },
                        label = { Text(state.mediaType.timesRepeatedLabel(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("0") },
                        singleLine = true,
                        maxLines = 1,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        colors = outlinedColors()
                    )
                }
            }

            // Foreign Database Information Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                border = BorderStroke(1.dp, LXBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "External Database Information",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LXPrimaryGreen
                            )
                            Text(
                                text = "Source database and external ID (e.g. TMDB ID for Movies / TV Shows, MAL ID for Anime / Manga)",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextSecondary
                            )
                        }
                        if (!isForeignDbUnlocked) {
                            TextButton(
                                onClick = { showForeignDbWarningDialog = true }
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = LXScoreGold, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit", color = LXScoreGold, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = databaseSourceExpanded && isForeignDbUnlocked,
                            onExpandedChange = {
                                if (!isForeignDbUnlocked) {
                                    showForeignDbWarningDialog = true
                                } else {
                                    databaseSourceExpanded = it
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            OutlinedTextField(
                                value = state.externalSource.ifBlank { "None" },
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                maxLines = 1,
                                label = { Text("External Source", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = databaseSourceExpanded)
                                },
                                colors = outlinedColors(),
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                            )

                            ExposedDropdownMenu(
                                expanded = databaseSourceExpanded && isForeignDbUnlocked,
                                onDismissRequest = { databaseSourceExpanded = false },
                                modifier = Modifier.background(LXSurfaceElevated)
                            ) {
                                val allSources = remember(state.externalSource, state.mediaType) {
                                    val list = com.lx.tracklist.data.model.ExternalSources
                                        .editableDatabaseSourcesFor(state.mediaType)
                                        .toMutableList()
                                    if (state.externalSource.isNotBlank() && list.none { it.equals(state.externalSource, ignoreCase = true) }) {
                                        list.add(0, state.externalSource)
                                    }
                                    list
                                }

                                allSources.forEach { source ->
                                    val isSelected = state.externalSource.equals(source, ignoreCase = true)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = source,
                                                color = if (isSelected) LXPrimaryGreen else LXTextPrimary,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            viewModel.updateExternalSource(source)
                                            databaseSourceExpanded = false
                                        }
                                    )
                                }

                                HorizontalDivider(color = LXBorder.copy(alpha = 0.5f))

                                val isNoneSelected = state.externalSource.isBlank()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "None (No External DB)",
                                            color = if (isNoneSelected) LXPrimaryGreen else LXTextSecondary,
                                            fontWeight = if (isNoneSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        viewModel.updateExternalSource("")
                                        databaseSourceExpanded = false
                                    }
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.5f)
                                .fillMaxHeight()
                        ) {
                            OutlinedTextField(
                                value = state.externalId,
                                onValueChange = {
                                    if (isForeignDbUnlocked) viewModel.updateExternalId(it)
                                    else showForeignDbWarningDialog = true
                                },
                                readOnly = !isForeignDbUnlocked,
                                label = { Text("External ID", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                placeholder = { Text("e.g. 38101") },
                                singleLine = true,
                                maxLines = 1,
                                modifier = Modifier.fillMaxSize(),
                                colors = outlinedColors()
                            )
                            if (!isForeignDbUnlocked) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clickable { showForeignDbWarningDialog = true }
                                )
                            }
                        }
                    }

                    val externalScoreField = rememberEditableParsedField(
                        fieldKey = "external_score",
                        externalValue = state.externalScore,
                        formatExternal = AddEditInputParsers::formatEditableScore,
                        parse = { input -> AddEditInputParsers.parseExternalScore(input, state.externalScoreSource) },
                        onCommit = { viewModel.updateExternalScore(it) },
                        pendingCommits = pendingFieldCommits,
                        readOnly = !isForeignDbUnlocked,
                        validationKey = state.externalScoreSource
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = externalScoreSourceExpanded && isForeignDbUnlocked,
                            onExpandedChange = {
                                if (!isForeignDbUnlocked) {
                                    showForeignDbWarningDialog = true
                                } else {
                                    externalScoreSourceExpanded = it
                                }
                            },
                            modifier = Modifier
                                .weight(1.2f)
                                .fillMaxHeight()
                        ) {
                            OutlinedTextField(
                                value = state.externalScoreSource.ifBlank { "None" },
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                maxLines = 1,
                                label = { Text("Score Source", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = externalScoreSourceExpanded)
                                },
                                colors = outlinedColors(),
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                            )

                            ExposedDropdownMenu(
                                expanded = externalScoreSourceExpanded && isForeignDbUnlocked,
                                onDismissRequest = { externalScoreSourceExpanded = false },
                                modifier = Modifier.background(LXSurfaceElevated)
                            ) {
                                val allScoreSources = remember(state.externalScoreSource, state.mediaType) {
                                    val list = com.lx.tracklist.data.model.ExternalSources
                                        .editableScoreSourcesFor(state.mediaType)
                                        .toMutableList()
                                    if (state.externalScoreSource.isNotBlank() && list.none { it.equals(state.externalScoreSource, ignoreCase = true) }) {
                                        list.add(0, state.externalScoreSource)
                                    }
                                    list
                                }

                                allScoreSources.forEach { source ->
                                    val isSelected = state.externalScoreSource.equals(source, ignoreCase = true)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = source,
                                                color = if (isSelected) LXPrimaryGreen else LXTextPrimary,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            viewModel.updateExternalScoreSource(source)
                                            externalScoreSourceExpanded = false
                                        }
                                    )
                                }

                                HorizontalDivider(color = LXBorder.copy(alpha = 0.5f))

                                val isNoneSelected = state.externalScoreSource.isBlank()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "None (No Score Source)",
                                            color = if (isNoneSelected) LXPrimaryGreen else LXTextSecondary,
                                            fontWeight = if (isNoneSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        viewModel.updateExternalScoreSource("")
                                        externalScoreSourceExpanded = false
                                    }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1.5f)
                                .fillMaxHeight()
                        ) {
                            OutlinedTextField(
                                value = externalScoreField.text(),
                                onValueChange = { input ->
                                    if (isForeignDbUnlocked) {
                                        externalScoreField.onValueChange(input)
                                    } else {
                                        showForeignDbWarningDialog = true
                                    }
                                },
                                readOnly = !isForeignDbUnlocked,
                                isError = externalScoreField.error() != null,
                                label = { Text("External Score", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                placeholder = { Text("e.g. 8.5") },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (externalScoreField.commit()) {
                                            focusManager.clearFocus()
                                        }
                                    }
                                ),
                                singleLine = true,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(externalScoreField.modifier),
                                colors = outlinedColors()
                            )
                            if (!isForeignDbUnlocked) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clickable { showForeignDbWarningDialog = true }
                                )
                            }
                        }
                    }
                    externalScoreField.error()?.let { scoreErr ->
                        Text(
                            text = scoreErr,
                            color = LXErrorRed,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }

                    if (state.mediaType == MediaType.MUSIC) {
                        OutlinedTextField(
                            value = state.musicAlbumId.orEmpty().ifBlank { "Not linked" },
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            maxLines = 1,
                            label = { Text("Album ID (Synced)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = outlinedColors()
                        )
                    }

                    if (state.mediaType == MediaType.GAME && (state.title.isNotBlank() || state.externalId.isNotBlank())) {
                        val uriHandler = LocalUriHandler.current
                        var showGameOpenMenu by remember { mutableStateOf(false) }
                        val gameOpenOptions = remember(state.title, state.externalId, state.externalSource) {
                            ExternalLinkHelper.buildGameOpenOptions(
                                title = state.title,
                                externalId = state.externalId.ifBlank { null },
                                externalSource = state.externalSource.ifBlank { "IGDB" },
                                webUrl = null
                            )
                        }
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showGameOpenMenu = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, LXBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LXPrimaryGreen)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (gameOpenOptions.size > 1) "Open ▾" else "Open",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            LXOpenMenu(
                                options = gameOpenOptions,
                                expanded = showGameOpenMenu,
                                onDismiss = { showGameOpenMenu = false },
                                onOpen = { option ->
                                    ExternalLinkHelper.openUrlSafely(option.url, uriHandler, context)
                                }
                            )
                        }
                    }
                }
            }

            // Cover Image Section with Web Search Button & Preview
            if (state.mediaType == MediaType.GAME) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Cover Image",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LXTextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showSteamGridPicker = true },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LXScoreGold.copy(alpha = 0.15f),
                                contentColor = LXScoreGold
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SteamGridDB", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = { showCoverSearchDialog = true },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LXPrimaryGreen.copy(alpha = 0.15f),
                                contentColor = LXPrimaryGreen
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Search Web", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cover Image", style = MaterialTheme.typography.titleSmall, color = LXTextPrimary)
                    Button(
                        onClick = { showCoverSearchDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LXPrimaryGreen.copy(alpha = 0.15f),
                            contentColor = LXPrimaryGreen
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Search Web", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
                    }
                }
            }

            // Lock Cover Image Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.updateCoverLocked(!state.isCoverLocked) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (state.isCoverLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = "Lock cover image",
                        tint = if (state.isCoverLocked) LXPrimaryGreen else LXTextSecondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Lock cover image",
                            color = LXTextPrimary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (state.isCoverLocked) {
                                "Refreshes and sync jobs keep this cover"
                            } else {
                                "Refreshes may replace this cover"
                            },
                            color = LXTextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Switch(
                    checked = state.isCoverLocked,
                    onCheckedChange = { viewModel.updateCoverLocked(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LXBackgroundBlack,
                        checkedTrackColor = LXPrimaryGreen,
                        uncheckedThumbColor = LXTextSecondary,
                        uncheckedTrackColor = LXSurfaceElevated
                    )
                )
            }

            var isCoverImageError by remember(state.coverImageUri) { mutableStateOf(false) }

            if (state.coverImageUri.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LXSurfaceElevated)
                        .border(
                            width = 1.dp,
                            color = if (isCoverImageError) LXErrorRed else LXBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(
                                width = 1.dp,
                                color = if (isCoverImageError) LXErrorRed else LXBorder,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .background(com.lx.tracklist.ui.theme.LXSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = state.coverImageUri,
                            contentDescription = "Cover Preview",
                            onError = { isCoverImageError = true },
                            onSuccess = { isCoverImageError = false },
                            onLoading = { isCoverImageError = false },
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                        if (isCoverImageError) {
                            Icon(
                                imageVector = Icons.Default.BrokenImage,
                                contentDescription = "Image Failed to Load",
                                tint = LXErrorRed,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isCoverImageError) "Cover Preview (Failed to Load)" else "Cover Preview",
                            color = if (isCoverImageError) LXErrorRed else LXPrimaryGreen,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = state.coverImageUri,
                            color = if (isCoverImageError) LXErrorRed.copy(alpha = 0.85f) else LXTextSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isCoverImageError) {
                            Text(
                                text = "Image URL is not accessible or failed to load",
                                color = LXErrorRed,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.updateCoverUri("") }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove",
                            tint = if (isCoverImageError) LXErrorRed else LXTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.coverImageUri,
                onValueChange = {
                    isCoverImageError = false
                    viewModel.updateCoverUri(it)
                },
                label = { Text("Cover Image URL (or search above)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                maxLines = 1,
                isError = isCoverImageError,
                supportingText = if (isCoverImageError) {
                    {
                        Text(
                            text = "Image could not be loaded from this URL. Server may block hotlinking or URL is broken.",
                            color = LXErrorRed,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                } else null,
                modifier = Modifier.fillMaxWidth(),
                colors = outlinedColors()
            )

            if (showCoverSearchDialog) {
                val catLabel = if (state.mediaType == MediaType.BOOK && state.customCategory?.contains("light novel", ignoreCase = true) == true) {
                    "Light Novel"
                } else {
                    state.mediaType.singularName
                }
                val q = state.mediaType.formatCoverSearchSeed(
                    title = state.title,
                    categoryLabel = catLabel
                )
                CoverImageSearchDialog(
                    initialQuery = q,
                    onImageSelected = { url ->
                        viewModel.updateCoverUri(url)
                        showCoverSearchDialog = false
                    },
                    onDismiss = { showCoverSearchDialog = false }
                )
            }

            if (showSteamGridPicker) {
                SteamGridDbPickerSheet(
                    initialTitle = state.title,
                    onPosterSelected = { url ->
                        viewModel.updateCoverUri(url)
                        showSteamGridPicker = false
                    },
                    onDismiss = { showSteamGridPicker = false }
                )
            }

            if (showLanguagePickerDialog) {
                OriginalLanguagePickerDialog(
                    currentLanguageCode = state.originalLanguage,
                    mediaType = state.mediaType,
                    onSelectLanguage = { code ->
                        viewModel.updateOriginalLanguage(code)
                    },
                    onDismiss = { showLanguagePickerDialog = false }
                )
            }

            if (showExternalSyncDialog) {
                ExternalDbSyncDialog(
                    onDismiss = { showExternalSyncDialog = false },
                    syncState = syncState,
                    initialQuery = state.title,
                    mediaType = state.mediaType,
                    onSearch = { query, source -> viewModel.searchExternalDb(query, source, context) },
                    onSelectMal = { item ->
                        viewModel.applySelectedMalResult(item)
                        showExternalSyncDialog = false
                    },
                    onSelectTmdb = { item ->
                        viewModel.applySelectedTmdbResult(item, context)
                        showExternalSyncDialog = false
                    },
                    onSelectGame = { item ->
                        viewModel.applySelectedGameResult(item, context)
                        showExternalSyncDialog = false
                    },
                    onSelectMusic = { item ->
                        viewModel.applySelectedMusicResult(item)
                        showExternalSyncDialog = false
                    },
                    onSelectSoftware = { item ->
                        viewModel.applySelectedSoftwareResult(item)
                        showExternalSyncDialog = false
                    }
                )
            }

            // Tags
            OutlinedTextField(
                value = state.tags,
                onValueChange = { viewModel.updateTags(it) },
                label = { Text("Tags (comma-separated, e.g. action, isekai)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
                colors = outlinedColors()
            )

            // Description
            OutlinedTextField(
                value = state.description,
                onValueChange = { viewModel.updateDescription(it) },
                label = { Text("Description") },
                placeholder = { Text("Overview, synopsis, or background details...") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
                colors = outlinedColors()
            )

            // User Comments
            OutlinedTextField(
                value = state.userComments,
                onValueChange = { viewModel.updateUserComments(it) },
                label = { Text("User Comments") },
                placeholder = { Text("Your personal thoughts, reflections, or review...") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
                colors = outlinedColors()
            )

            // Favorite Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.updateIsFavorite(!state.isFavorite) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (state.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = null,
                    tint = if (state.isFavorite) LXPrimaryGreen else LXTextSecondary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Mark as Favorite", color = LXTextPrimary, style = MaterialTheme.typography.bodyMedium)
            }

            // 18+ Content Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.updateIsAdult(!state.isAdult) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Explicit,
                        contentDescription = "18+ Content",
                        tint = if (state.isAdult) com.lx.tracklist.ui.theme.LXErrorRed else LXTextSecondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("18+ Content", color = LXTextPrimary, style = MaterialTheme.typography.bodyMedium)
                }
                Switch(
                    checked = state.isAdult,
                    onCheckedChange = { viewModel.updateIsAdult(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LXBackgroundBlack,
                        checkedTrackColor = com.lx.tracklist.ui.theme.LXErrorRed,
                        uncheckedThumbColor = LXTextSecondary,
                        uncheckedTrackColor = LXSurfaceElevated
                    )
                )
            }

            // External Tracking Toggle (matches Detail gating via MalSyncManager)
            val canTrack = MalSyncManager.canBeExternallyTracked(
                mediaType = state.mediaType,
                externalSource = state.externalSource,
                externalId = state.externalId
            )
            val showExternalTrackingRow = state.mediaType == MediaType.ANIME ||
                state.mediaType == MediaType.MANGA ||
                state.mediaType == MediaType.MANHWA ||
                MediaEntry.isLightNovelCategory(state.mediaType, state.customCategory, state.subCategory) ||
                canTrack ||
                state.isExternallyTracked
            if (showExternalTrackingRow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "External Tracking",
                            tint = if (state.isExternallyTracked) LXPrimaryGreen else LXTextSecondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("External Tracking", color = LXTextPrimary, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = when {
                                    state.isExternallyTracked -> "Live sync enabled for linked MyAnimeList ID"
                                    canTrack -> "Sync disabled (local only)"
                                    else -> "Link a MyAnimeList ID to enable live sync"
                                },
                                color = LXTextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Switch(
                        checked = state.isExternallyTracked,
                        onCheckedChange = { enabled ->
                            if (canTrack || !enabled) {
                                viewModel.updateIsExternallyTracked(enabled)
                            }
                        },
                        enabled = canTrack || state.isExternallyTracked,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = LXBackgroundBlack,
                            checkedTrackColor = LXPrimaryGreen,
                            uncheckedThumbColor = LXTextSecondary,
                            uncheckedTrackColor = LXSurfaceElevated
                        )
                    )
                }
            }

            // Confirmation Dialog for Main Category
            if (pendingMainCategory != null) {
                val target = pendingMainCategory!!
                val currentCategoryDisplayName = state.customCategory ?: state.mediaType.displayName
                val switchEffects = remember(state, target) {
                    describeCategorySwitchChanges(state, target.mediaType)
                }
                val message = buildString {
                    append("Are you sure you want to change the category from \"$currentCategoryDisplayName\" to \"${target.displayName}\"?")
                    if (switchEffects.isNotEmpty()) {
                        append("\n\nAffected fields:\n• ")
                        append(switchEffects.joinToString("\n• "))
                    }
                }
                LXConfirmDialog(
                    title = "Change Main Category?",
                    message = message,
                    confirmText = "Change",
                    onConfirm = {
                        viewModel.selectCategory(target.mediaType, target.customCategory)
                        pendingMainCategory = null
                    },
                    onDismiss = { pendingMainCategory = null }
                )
            }

            // Confirmation Dialog for Sub Category
            if (pendingSubCategoryChange != null) {
                val targetName = pendingSubCategoryChange!!.name
                val currentSubName = if (state.subCategory.isNullOrBlank()) "None" else state.subCategory!!
                val targetDisplay = targetName ?: "None"
                val dialogMessage = if (targetName == null) {
                    "Are you sure you want to remove the subcategory \"$currentSubName\"?"
                } else if (state.subCategory.isNullOrBlank()) {
                    "Are you sure you want to set the subcategory to \"$targetDisplay\"?"
                } else {
                    "Are you sure you want to change the subcategory from \"$currentSubName\" to \"$targetDisplay\"?"
                }

                LXConfirmDialog(
                    title = "Change Subcategory?",
                    message = dialogMessage,
                    confirmText = "Change",
                    onConfirm = {
                        viewModel.updateSubCategory(targetName)
                        pendingSubCategoryChange = null
                    },
                    onDismiss = { pendingSubCategoryChange = null }
                )
            }

            // Warning Dialog for Foreign Database ID / Source editing
            if (showForeignDbWarningDialog) {
                LXDialog(
                    onDismissRequest = { showForeignDbWarningDialog = false },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = LXScoreGold)
                            Text(
                                text = "Edit External ID?",
                                color = LXTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    text = {
                        Text(
                            text = "Modifying the external ID or source may affect automated poster fetching and synchronization with external databases (such as TMDB or MyAnimeList). Are you sure you want to edit this?",
                            color = LXTextSecondary
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                isForeignDbUnlocked = true
                                showForeignDbWarningDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LXPrimaryGreen,
                                contentColor = LXBackgroundBlack
                            )
                        ) {
                            Text("Enable Editing", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showForeignDbWarningDialog = false }) {
                            Text("Cancel", color = LXTextSecondary)
                        }
                    }
                )
            }

            // Main Category Dropdown
            val allMainCategories = remember(customCategories, state.mediaType) {
                val list = mutableListOf<MainCategoryItem>()
                MediaType.entries.forEach { cat ->
                    list.add(MainCategoryItem(displayName = cat.displayName, mediaType = cat, customCategory = null))
                }
                customCategories.forEach { customCat ->
                    list.add(
                        MainCategoryItem(
                            displayName = customCat.name,
                            mediaType = customCat.effectiveMediaType(),
                            customCategory = customCat.name
                        )
                    )
                }
                list
            }
            val currentCategoryDisplayName = state.customCategory ?: state.mediaType.displayName

            ExposedDropdownMenuBox(
                expanded = mainCategoryExpanded,
                onExpandedChange = { mainCategoryExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = currentCategoryDisplayName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Main Category") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = mainCategoryExpanded)
                    },
                    colors = outlinedColors(),
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = mainCategoryExpanded,
                    onDismissRequest = { mainCategoryExpanded = false },
                    modifier = Modifier.background(LXSurfaceElevated)
                ) {
                    allMainCategories.forEach { item ->
                        val isSelected = if (item.customCategory != null) {
                            state.customCategory.equals(item.customCategory, ignoreCase = true)
                        } else {
                            state.customCategory == null && state.mediaType == item.mediaType
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = item.displayName,
                                    color = if (isSelected) LXPrimaryGreen else LXTextPrimary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                mainCategoryExpanded = false
                                if (!isSelected) {
                                    pendingMainCategory = item
                                }
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = LXPrimaryGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null
                        )
                    }
                }
            }

            // Sub Category (Optional) Dropdown
            val currentSubCategoryDisplayName = if (state.subCategory.isNullOrBlank()) "None" else state.subCategory!!

            ExposedDropdownMenuBox(
                expanded = subCategoryExpanded,
                onExpandedChange = { subCategoryExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = currentSubCategoryDisplayName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Subcategory (Optional)") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = subCategoryExpanded)
                    },
                    colors = outlinedColors(),
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = subCategoryExpanded,
                    onDismissRequest = { subCategoryExpanded = false },
                    modifier = Modifier.background(LXSurfaceElevated)
                ) {
                    // "None" option
                    val isNoneSelected = state.subCategory.isNullOrBlank()
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "None",
                                color = if (isNoneSelected) LXPrimaryGreen else LXTextPrimary,
                                fontWeight = if (isNoneSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            subCategoryExpanded = false
                            if (!isNoneSelected) {
                                pendingSubCategoryChange = PendingSubCategoryChange(null)
                            }
                        },
                        trailingIcon = if (isNoneSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = LXPrimaryGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null
                    )

                    // Sub categories from repository
                    subCategories.forEach { subCat ->
                        val isSelected = state.subCategory.equals(subCat.name, ignoreCase = true)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = subCat.name,
                                    color = if (isSelected) LXPrimaryGreen else LXTextPrimary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                subCategoryExpanded = false
                                if (!isSelected) {
                                    pendingSubCategoryChange = PendingSubCategoryChange(subCat.name)
                                }
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = LXPrimaryGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null
                        )
                    }

                    // Existing sub category if currently set on the entry but not in repository subCategories list
                    if (!state.subCategory.isNullOrBlank() && subCategories.none { it.name.equals(state.subCategory, ignoreCase = true) }) {
                        val customSubName = state.subCategory!!
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = customSubName,
                                    color = LXPrimaryGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            onClick = {
                                subCategoryExpanded = false
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = LXPrimaryGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        )
                    }
                }
            }

            if (subCategories.isEmpty() && state.subCategory.isNullOrBlank()) {
                Text(
                    text = "No sub categories available for this category. Sub categories can be created from the Home screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )
            }

            // Original Language (All categories including Games)
            run {
                val currentLangOpt = remember(state.originalLanguage) {
                    OriginalLanguageRegistry.findByCode(state.originalLanguage)
                }
                val langDisplayText = remember(state.originalLanguage) {
                    formatLanguageFieldValue(state.originalLanguage)
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = langDisplayText,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Original Language (Optional)") },
                        leadingIcon = {
                            Text(
                                text = currentLangOpt?.flagEmoji ?: "🌐",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        },
                        trailingIcon = {
                            if (!state.originalLanguage.isNullOrBlank()) {
                                IconButton(onClick = { viewModel.updateOriginalLanguage(null) }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear Original Language",
                                        tint = LXTextSecondary
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Select Original Language",
                                    tint = LXTextSecondary
                                )
                            }
                        },
                        colors = outlinedColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(end = if (!state.originalLanguage.isNullOrBlank()) 48.dp else 0.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showLanguagePickerDialog = true }
                    )
                }
            }

            // Universal Creator Field (Artist, Studio, Author, Developer, Director)
            OutlinedTextField(
                value = state.creator,
                onValueChange = { viewModel.updateCreator(it) },
                label = { Text("${state.mediaType.getCreatorRoleLabel()} (Optional)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
                colors = outlinedColors()
            )

            // Save Button
            Button(
                onClick = handleSave,
                enabled = !state.isSaving && !state.isSaved,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LXPrimaryGreen,
                    contentColor = LXBackgroundBlack
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = if (state.id == 0L) "Add to Tracker" else "Save Changes",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
}

@Composable
private fun outlinedColors() = OutlinedTextFieldDefaults.colors(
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
)

private data class MainCategoryItem(
    val displayName: String,
    val mediaType: MediaType,
    val customCategory: String?
)

private data class PendingSubCategoryChange(
    val name: String?
)

@Composable
private fun AdaptiveDateRow(
    startLabel: String,
    startTimestamp: Long?,
    onStartDateSelected: (Long?) -> Unit,
    endLabel: String,
    endTimestamp: Long?,
    onEndDateSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val dateRangeError = remember(startTimestamp, endTimestamp) {
        validateDateRange(startTimestamp, endTimestamp)
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth < 280.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DatePickerField(
                        label = startLabel,
                        timestamp = startTimestamp,
                        onDateSelected = onStartDateSelected,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DatePickerField(
                        label = endLabel,
                        timestamp = endTimestamp,
                        minDateMillis = startTimestamp,
                        onDateSelected = onEndDateSelected,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DatePickerField(
                        label = startLabel,
                        timestamp = startTimestamp,
                        onDateSelected = onStartDateSelected,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    DatePickerField(
                        label = endLabel,
                        timestamp = endTimestamp,
                        minDateMillis = startTimestamp,
                        onDateSelected = onEndDateSelected,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
        if (dateRangeError != null) {
            Text(
                text = dateRangeError,
                style = MaterialTheme.typography.bodySmall,
                color = LXErrorRed
            )
        }
    }
}

internal fun formatLanguageFieldValue(code: String?): String {
    val clean = code?.trim()?.takeIf { it.isNotEmpty() } ?: return "None (Not specified)"
    val opt = OriginalLanguageRegistry.findByCode(clean)
    return if (opt != null) "${opt.displayName} (${opt.code})" else clean
}

internal fun validateDateRange(startTimestamp: Long?, endTimestamp: Long?): String? =
    if (startTimestamp != null && endTimestamp != null && endTimestamp < startTimestamp) {
        "End date cannot be before start date."
    } else {
        null
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerField(
    label: String,
    timestamp: Long?,
    onDateSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    minDateMillis: Long? = null
) {
    val colors = com.lx.tracklist.ui.theme.LocalLXColors.current
    val displayValue = remember(timestamp) {
        timestamp?.let { com.lx.tracklist.util.DateFormats.formatDateOnly(it, "MMM d, yyyy") } ?: ""
    }
    var showPicker by remember { mutableStateOf(false) }

    if (showPicker) {
        val selectableDates = remember(minDateMillis) {
            object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    minDateMillis == null || utcTimeMillis >= minDateMillis
            }
        }
        val pickerState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = timestamp?.takeIf { it > 0L },
            selectableDates = selectableDates
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { showPicker = false },
            colors = androidx.compose.material3.DatePickerDefaults.colors(
                containerColor = colors.surfaceElevated
            ),
            shape = RoundedCornerShape(16.dp),
            confirmButton = {
                Button(
                    onClick = {
                        pickerState.selectedDateMillis?.let { onDateSelected(it) }
                        showPicker = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onAccent
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        ) {
            androidx.compose.material3.DatePicker(
                state = pickerState,
                colors = androidx.compose.material3.DatePickerDefaults.colors(
                    containerColor = colors.surfaceElevated,
                    titleContentColor = colors.textPrimary,
                    headlineContentColor = colors.textPrimary,
                    weekdayContentColor = colors.textSecondary,
                    subheadContentColor = colors.textSecondary,
                    yearContentColor = colors.textPrimary,
                    currentYearContentColor = colors.primary,
                    selectedYearContentColor = colors.onAccent,
                    selectedYearContainerColor = colors.primary,
                    dayContentColor = colors.textPrimary,
                    disabledDayContentColor = colors.textDisabled,
                    selectedDayContentColor = colors.onAccent,
                    selectedDayContainerColor = colors.primary,
                    todayContentColor = colors.primary,
                    todayDateBorderColor = colors.primary,
                    dividerColor = colors.border
                )
            )
        }
    }

    Surface(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { showPicker = true },
        shape = RoundedCornerShape(8.dp),
        color = LXSurfaceElevated.copy(alpha = 0.5f),
        border = BorderStroke(
            1.dp,
            if (timestamp != null) LXPrimaryGreen.copy(alpha = 0.6f) else LXBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = null,
                tint = if (timestamp != null) LXPrimaryGreen else LXPrimaryGreen.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (timestamp != null) LXPrimaryGreen else LXTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = displayValue.ifEmpty { "Select Date" },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (timestamp != null) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (timestamp != null) LXTextPrimary else LXTextSecondary.copy(alpha = 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (timestamp != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(LXBorder.copy(alpha = 0.6f))
                        .clickable(
                            role = androidx.compose.ui.semantics.Role.Button,
                            onClickLabel = "Clear Date",
                            onClick = { onDateSelected(null) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear Date",
                        tint = LXTextPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExternalDbSyncDialog(
    onDismiss: () -> Unit,
    syncState: ExternalSyncUiState,
    initialQuery: String,
    mediaType: MediaType = MediaType.ANIME,
    onSearch: (String, ExternalDbSource) -> Unit,
    onSelectMal: (JikanMediaDetails) -> Unit,
    onSelectTmdb: (TmdbSearchResult) -> Unit,
    onSelectGame: (GameSearchResult) -> Unit = {},
    onSelectMusic: (MusicSearchResult) -> Unit = {},
    onSelectSoftware: (SoftwareSearchResult) -> Unit = {}
) {
    var searchInput by remember(initialQuery) { mutableStateOf(initialQuery) }
    var expandedItemKey by remember { mutableStateOf<String?>(null) }
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current

    fun openExternalUrl(url: String?) {
        if (url.isNullOrBlank()) return
        ExternalLinkHelper.openUrlSafely(url, uriHandler, context)
    }

    val availableSources = remember(mediaType, syncState.selectedSource) {
        val base = AddEditViewModel.externalSyncSourcesFor(mediaType)
        if (syncState.selectedSource !in base) {
            base + syncState.selectedSource
        } else {
            base
        }
    }

    LXDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Sync, contentDescription = null, tint = LXPrimaryGreen)
                Text(
                    text = "Sync from External DB",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )
            }
        },
        text = {
            val maxResultsHeight = (LocalConfiguration.current.screenHeightDp * 0.42f)
                .dp
                .coerceIn(140.dp, 380.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Search input
                OutlinedTextField(
                    value = searchInput,
                    onValueChange = { searchInput = it },
                    label = { Text("Search Title or ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        expandedItemKey = null
                        onSearch(searchInput, syncState.selectedSource)
                    }),
                    trailingIcon = {
                        IconButton(onClick = {
                            expandedItemKey = null
                            onSearch(searchInput, syncState.selectedSource)
                        }) {
                            Icon(Icons.Default.Search, contentDescription = "Search", tint = LXPrimaryGreen)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LXPrimaryGreen,
                        unfocusedBorderColor = LXBorder,
                        focusedLabelColor = LXPrimaryGreen,
                        unfocusedLabelColor = LXTextSecondary,
                        focusedTextColor = LXTextPrimary,
                        unfocusedTextColor = LXTextPrimary,
                        cursorColor = LXPrimaryGreen
                    )
                )

                // Source Choice Chips: Filtered by mediaType, horizontally scrollable
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    availableSources.forEach { source ->
                        val isChipSelected = syncState.selectedSource == source
                        val chipLabelText = when {
                            source == ExternalDbSource.ANILIST && mediaType == MediaType.BOOK -> "AniList (Light Novel)"
                            else -> source.displayName
                        }
                        FilterChip(
                            selected = isChipSelected,
                            onClick = {
                                if (!isChipSelected) {
                                    expandedItemKey = null
                                    onSearch(searchInput, source)
                                }
                            },
                            label = {
                                if (source == ExternalDbSource.TMDB) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(R.drawable.ic_tmdb_logo),
                                            contentDescription = source.shortName,
                                            modifier = Modifier.height(12.dp).width(18.dp)
                                        )
                                        Text(source.shortName, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
                                    }
                                } else {
                                    Text(chipLabelText, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LXPrimaryGreen,
                                selectedLabelColor = LXBackgroundBlack,
                                containerColor = LXSurfaceElevated,
                                labelColor = LXTextSecondary
                            )
                        )
                    }
                }

                // Results Container
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = maxResultsHeight)
                ) {
                    if (syncState.isSearching) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = LXPrimaryGreen, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            val executedQuery = syncState.query.ifBlank { searchInput }
                            Text(
                                text = "Searching ${syncState.selectedSource.shortName} for '$executedQuery'...",
                                color = LXTextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else if (syncState.errorMessage != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = syncState.errorMessage,
                                color = LXTextSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else if (syncState.selectedSource == ExternalDbSource.IGDB || syncState.selectedSource == ExternalDbSource.RAWG) {
                        if (syncState.gameResults.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Enter a game title and tap search.", color = LXTextSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(syncState.gameResults, key = { idx, item -> "${item.externalSource}_${item.externalId}_$idx" }) { _, item ->
                                    val itemKey = "${item.externalSource}_${item.externalId}_${item.title}"
                                    val isExpanded = expandedItemKey == itemKey
                                    val openOptions = remember(item) {
                                        ExternalLinkHelper.buildGameOpenOptions(
                                            title = item.title,
                                            externalId = item.externalId,
                                            externalSource = item.externalSource,
                                            webUrl = item.webUrl
                                        )
                                    }

                                    val cardModel = remember(item) {
                                        val metaItems = buildList {
                                            if (!item.releaseYear.isNullOrBlank()) add(item.releaseYear)
                                            if (item.platforms.isNotEmpty()) {
                                                add(item.platforms.take(2).joinToString(", ") + if (item.platforms.size > 2) " +${item.platforms.size - 2}" else "")
                                            }
                                        }
                                        val details = buildList {
                                            if (item.platforms.isNotEmpty()) add("Platforms:" to item.platforms.joinToString(", "))
                                            if (item.genres.isNotEmpty()) add("Genres:" to item.genres.joinToString(", "))
                                        }
                                        SyncResultCardModel(
                                            title = item.title,
                                            subtitle = item.alternateTitle?.replace("\n", " • "),
                                            coverUrl = item.coverUrl,
                                            isMusicArtwork = false,
                                            sourceLabel = ExternalSources.canonical(item.externalSource, item.externalId)
                                                ?: item.externalSource,
                                            scoreText = formatScore(item.score),
                                            metaItems = metaItems,
                                            alternateTitlesList = emptyList(),
                                            expandedDetails = details,
                                            descriptionText = item.summary
                                        )
                                    }
                                    SyncResultCard(
                                        item = cardModel,
                                        expanded = isExpanded,
                                        onToggleExpand = { expandedItemKey = if (isExpanded) null else itemKey },
                                        onApply = { onSelectGame(item) },
                                        openOptions = openOptions,
                                        onOpenUrl = { openExternalUrl(it) }
                                    )
                                }
                            }
                        }
                    } else if (syncState.selectedSource == ExternalDbSource.MUSICBRAINZ) {
                        if (syncState.musicResults.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Enter a track or artist title and tap search.", color = LXTextSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(syncState.musicResults, key = { idx, item -> "${item.externalSource}_${item.externalId}_$idx" }) { _, item ->
                                    val itemKey = "music_${item.externalSource}_${item.externalId}_${item.title}"
                                    val isExpanded = expandedItemKey == itemKey
                                    val openOptions = remember(item) {
                                        ExternalLinkHelper.buildMusicOpenOptions(
                                            title = item.title,
                                            artist = item.artist,
                                            album = item.albumName,
                                            externalId = item.externalId,
                                            externalSource = item.externalSource,
                                            webUrl = item.webUrl
                                        )
                                    }
                                    val cardModel = remember(item) {
                                        val metaItems = buildList {
                                            if (!item.albumName.isNullOrBlank()) add(item.albumName)
                                            if (item.durationSeconds != null && item.durationSeconds > 0) {
                                                add(MediaEntry.formatMusicDuration(item.durationSeconds))
                                            }
                                            if (item.releaseYear != null) add(item.releaseYear.toString())
                                        }
                                        val details = buildList {
                                            if (!item.artist.isNullOrBlank()) add("Artist:" to item.artist)
                                            if (!item.albumName.isNullOrBlank()) add("Album:" to item.albumName)
                                            if (item.durationSeconds != null && item.durationSeconds > 0) {
                                                add("Duration:" to MediaEntry.formatMusicDuration(item.durationSeconds))
                                            }
                                            if (item.releaseYear != null) add("Release Year:" to item.releaseYear.toString())
                                        }
                                        SyncResultCardModel(
                                            title = item.title,
                                            subtitle = item.artist,
                                            coverUrl = item.coverUrl,
                                            isMusicArtwork = true,
                                            sourceLabel = ExternalSources.canonical(
                                                item.externalSource,
                                                item.externalId
                                            ) ?: item.externalSource,
                                            metaItems = metaItems,
                                            expandedDetails = details
                                        )
                                    }
                                    SyncResultCard(
                                        item = cardModel,
                                        expanded = isExpanded,
                                        onToggleExpand = { expandedItemKey = if (isExpanded) null else itemKey },
                                        onApply = { onSelectMusic(item) },
                                        openOptions = openOptions,
                                        onOpenUrl = { openExternalUrl(it) }
                                    )
                                }
                            }
                        }
                    } else if (syncState.selectedSource == ExternalDbSource.WIKIDATA ||
                        syncState.selectedSource == ExternalDbSource.FLATHUB ||
                        syncState.selectedSource == ExternalDbSource.APP_STORE
                    ) {
                        if (syncState.softwareResults.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Enter a software title and tap search.", color = LXTextSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(
                                    syncState.softwareResults,
                                    key = { idx, item -> "${item.externalSource}_${item.externalId}_$idx" }
                                ) { _, item ->
                                    val itemKey = "software_${item.externalSource}_${item.externalId}_${item.title}"
                                    val isExpanded = expandedItemKey == itemKey
                                    val canonicalSrc = remember(item.externalSource) {
                                        ExternalSources.canonical(item.externalSource) ?: item.externalSource
                                    }
                                    val openOptions = remember(item, canonicalSrc) {
                                        item.webUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                            listOf(ExternalLinkHelper.ExternalOpenOption(canonicalSrc, url, url))
                                        }.orEmpty()
                                    }
                                    val cardModel = remember(item, canonicalSrc) {
                                        val subtitleStr = listOfNotNull(
                                            item.developer?.takeIf { it.isNotBlank() }?.let { "Developer: $it" },
                                            item.releaseYear?.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ").takeIf { it.isNotBlank() }
                                        val metaItems = buildList {
                                            if (item.platforms.isNotEmpty()) {
                                                val shown = item.platforms.take(2).joinToString(", ")
                                                val extra = if (item.platforms.size > 2) " +${item.platforms.size - 2}" else ""
                                                add("$shown$extra")
                                            }
                                        }
                                        val details = buildList {
                                            item.developer?.takeIf { it.isNotBlank() }?.let { add("Developer:" to it) }
                                            if (item.platforms.isNotEmpty()) add("Platforms:" to item.platforms.joinToString(", "))
                                            if (item.tags.isNotEmpty()) add("Tags:" to item.tags.joinToString(", "))
                                            item.license?.takeIf { it.isNotBlank() }?.let { add("License:" to it) }
                                            item.releaseYear?.takeIf { it.isNotBlank() }?.let { add("Release Year:" to it) }
                                        }
                                        SyncResultCardModel(
                                            title = item.title,
                                            subtitle = subtitleStr,
                                            coverUrl = item.iconUrl,
                                            isMusicArtwork = true,
                                            sourceLabel = canonicalSrc,
                                            scoreText = formatScore(item.score),
                                            metaItems = metaItems,
                                            expandedDetails = details,
                                            descriptionText = item.summary
                                        )
                                    }
                                    SyncResultCard(
                                        item = cardModel,
                                        expanded = isExpanded,
                                        onToggleExpand = { expandedItemKey = if (isExpanded) null else itemKey },
                                        onApply = { onSelectSoftware(item) },
                                        openOptions = openOptions,
                                        onOpenUrl = { openExternalUrl(it) }
                                    )
                                }
                            }
                        }
                    } else if (syncState.selectedSource != ExternalDbSource.TMDB) {
                        if (syncState.malResults.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Enter a title and tap search.", color = LXTextSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(syncState.malResults, key = { idx, item -> "${item.sourceProvider}_${item.malId ?: item.url ?: idx}_${item.title.hashCode()}_$idx" }) { _, item ->
                                    val itemKey = "${item.sourceProvider}_${item.malId ?: item.url}_${item.title}"
                                    val isExpanded = expandedItemKey == itemKey
                                    val webUrl = item.webUrl
                                    val openOptions = remember(item, mediaType) {
                                        val displayTitle = item.title ?: ""
                                        val prefRef = item.preferredExternalRef()
                                        val extId = prefRef?.second ?: item.malId?.toString() ?: item.url?.substringAfterLast('/')
                                        val extSrc = prefRef?.first ?: ExternalSources.canonical(item.sourceProvider) ?: item.sourceProvider
                                        ExternalLinkHelper.buildMalOrBookSyncResultOpenOptions(
                                            mediaType = mediaType,
                                            title = displayTitle,
                                            externalId = extId,
                                            externalSource = extSrc,
                                            directMalId = item.malId,
                                            directAniListId = item.aniListId,
                                            directSiteUrl = item.url,
                                            webUrl = item.webUrl
                                        )
                                    }

                                    val cardModel = remember(item, mediaType) {
                                        val metaItems = buildList {
                                            if (item.totalEpisodes != null && item.totalEpisodes > 0) {
                                                add("${item.totalEpisodes} eps")
                                            } else if (item.totalChapters != null && item.totalChapters > 0) {
                                                add("${item.totalChapters} ch")
                                            } else if (item.totalPages != null && item.totalPages > 0) {
                                                add("${item.totalPages} pages")
                                            }
                                            if (item.totalVolumes != null && item.totalVolumes > 0) {
                                                add("Vol ${item.totalVolumes}")
                                            }
                                        }
                                        val details = buildList {
                                            formatDateRange(item.airedStartDate, item.airedEndDate)?.let { dateRange ->
                                                val datePrefix = when {
                                                    mediaType == MediaType.MOVIE || mediaType == MediaType.GAME || mediaType == MediaType.MUSIC || mediaType == MediaType.SOFTWARE -> "Release Date:"
                                                    mediaType.isWatchType -> "Aired:"
                                                    else -> "Published:"
                                                }
                                                add(datePrefix to dateRange)
                                            }
                                            item.isAiring?.let { airing ->
                                                val ongoingText = mediaType.ongoingLabel() ?: "Ongoing"
                                                add("Status:" to if (airing) ongoingText else "Finished")
                                            }
                                            if (item.totalVolumes != null && item.totalVolumes > 0) {
                                                add("Volumes:" to "Vol ${item.totalVolumes}")
                                            }
                                            if (item.durationMinutes != null && item.durationMinutes > 0) {
                                                val durLabel = if (mediaType == MediaType.MOVIE) {
                                                    com.lx.tracklist.util.DurationFormatter.formatRuntime(item.durationMinutes)
                                                } else {
                                                    com.lx.tracklist.util.DurationFormatter.formatPerEpisode(item.durationMinutes)
                                                }
                                                add("Duration:" to durLabel)
                                            }
                                            if (!item.tags.isNullOrBlank()) {
                                                add("Genres:" to item.tags)
                                            }
                                        }
                                        SyncResultCardModel(
                                            title = item.title ?: "Unknown",
                                            subtitle = item.alternateTitle?.replace("\n", " • "),
                                            coverUrl = item.posterUrl,
                                            isMusicArtwork = false,
                                            sourceLabel = ExternalSources.canonical(item.sourceProvider) ?: item.sourceProvider,
                                            scoreText = formatScore(item.externalScore),
                                            metaItems = metaItems,
                                            typeBadge = item.type?.takeIf { it.isNotBlank() },
                                            alternateTitlesList = item.alternateTitle?.lines()?.filter { it.isNotBlank() }.orEmpty(),
                                            expandedDetails = details,
                                            descriptionText = item.synopsis
                                        )
                                    }
                                    SyncResultCard(
                                        item = cardModel,
                                        expanded = isExpanded,
                                        onToggleExpand = { expandedItemKey = if (isExpanded) null else itemKey },
                                        onApply = { onSelectMal(item) },
                                        openOptions = openOptions,
                                        onOpenUrl = { openExternalUrl(it) }
                                    )
                                }
                            }
                        }
                    } else {
                        // TMDB results
                        if (syncState.tmdbResults.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Enter a title and tap search.", color = LXTextSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(syncState.tmdbResults) { item ->
                                    val itemKey = "tmdb_${item.tmdbId}_${item.title}"
                                    val isExpanded = expandedItemKey == itemKey
                                    val webUrl = item.webUrl
                                    val openOptions = remember(item) {
                                        ExternalLinkHelper.buildTmdbOpenOptions(
                                            title = item.title,
                                            tmdbId = item.tmdbId.toString(),
                                            isMovie = item.isMovie,
                                            imdbId = null,
                                            webUrl = item.webUrl
                                        )
                                    }

                                    val cardModel = remember(item) {
                                        val details = buildList {
                                            if (!item.originalTitle.isNullOrBlank() && item.originalTitle != item.title) {
                                                add("Original Title:" to item.originalTitle)
                                            }
                                            if (!item.releaseYear.isNullOrBlank()) {
                                                add("Release Year:" to item.releaseYear)
                                            }
                                            add("Type:" to if (item.isMovie) "Movie" else "TV Show")
                                        }
                                        SyncResultCardModel(
                                            title = item.title,
                                            subtitle = item.originalTitle?.takeIf { it.isNotBlank() && it != item.title },
                                            coverUrl = item.posterUrl,
                                            isMusicArtwork = false,
                                            sourceLabel = ExternalSources.TMDB,
                                            scoreText = formatScore(item.voteAverage),
                                            metaItems = listOfNotNull(item.releaseYear?.takeIf { it.isNotBlank() }),
                                            typeBadge = if (item.isMovie) "Movie" else "TV Show",
                                            expandedDetails = details,
                                            descriptionText = item.overview
                                        )
                                    }
                                    SyncResultCard(
                                        item = cardModel,
                                        expanded = isExpanded,
                                        onToggleExpand = { expandedItemKey = if (isExpanded) null else itemKey },
                                        onApply = { onSelectTmdb(item) },
                                        openOptions = openOptions,
                                        onOpenUrl = { openExternalUrl(it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LXTextSecondary)
            }
        }
    )
}

private data class SyncResultCardModel(
    val title: String,
    val subtitle: String? = null,
    val coverUrl: String? = null,
    val isMusicArtwork: Boolean = false,
    val sourceLabel: String,
    val scoreText: String? = null,
    val metaItems: List<String> = emptyList(),
    val typeBadge: String? = null,
    val alternateTitlesList: List<String> = emptyList(),
    val expandedDetails: List<Pair<String, String>> = emptyList(),
    val descriptionText: String? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncResultCard(
    item: SyncResultCardModel,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onApply: () -> Unit,
    openOptions: List<ExternalLinkHelper.ExternalOpenOption>,
    onOpenUrl: (String) -> Unit
) {
    val lxColors = LocalLXColors.current
    val artworkHeight = if (item.isMusicArtwork) 52.dp else 72.dp
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = LXSurfaceElevated),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (expanded) LXPrimaryGreen.copy(alpha = 0.6f) else LXBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleExpand),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!item.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.coverUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(width = 52.dp, height = artworkHeight)
                            .clip(RoundedCornerShape(6.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(width = 52.dp, height = artworkHeight)
                            .clip(RoundedCornerShape(6.dp))
                            .background(LXBackgroundBlack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (item.isMusicArtwork) Icons.Default.MusicNote else Icons.Default.Image,
                            contentDescription = null,
                            tint = if (item.isMusicArtwork) LXPrimaryGreen.copy(alpha = 0.7f) else LXTextSecondary.copy(alpha = 0.5f)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary,
                        maxLines = if (expanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.subtitle.isNullOrBlank()) {
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (item.isMusicArtwork) LXPrimaryGreen else LXTextSecondary,
                            maxLines = if (expanded) 3 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item.scoreText?.let { score ->
                            Text(
                                text = "★ $score",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LXScoreGold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        item.metaItems.forEach { meta ->
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = LXTextSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        item.typeBadge?.let { badge ->
                            LXBadge(text = badge, color = LXPrimaryGreen)
                        }
                        LXBadge(
                            text = item.sourceLabel,
                            color = if (item.sourceLabel == ExternalSources.APPLE_MUSIC) lxColors.primary else lxColors.info
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Button(
                        onClick = onApply,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LXPrimaryGreen,
                            contentColor = lxColors.onAccent
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apply", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (openOptions.isNotEmpty()) {
                            var showCardMenu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(
                                    onClick = {
                                        if (openOptions.size > 1) showCardMenu = true
                                        else onOpenUrl(openOptions.first().url)
                                    },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Open",
                                        tint = LXTextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (openOptions.size > 1) {
                                    LXOpenMenu(
                                        options = openOptions,
                                        expanded = showCardMenu,
                                        onDismiss = { showCardMenu = false },
                                        onOpen = { opt -> onOpenUrl(opt.url) }
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onToggleExpand,
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (expanded) "Collapse" else "Expand details",
                                tint = LXPrimaryGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (expanded) {
                HorizontalDivider(color = LXBorder.copy(alpha = 0.6f))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (item.alternateTitlesList.isNotEmpty()) {
                        Text(
                            text = "Alternate Titles:",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LXTextSecondary
                        )
                        Text(
                            text = item.alternateTitlesList.joinToString("\n• ", prefix = "• "),
                            style = MaterialTheme.typography.labelSmall,
                            color = LXTextPrimary.copy(alpha = 0.9f)
                        )
                    }

                    item.expandedDetails.forEach { (label, value) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = LXTextSecondary
                            )
                            Text(
                                text = value,
                                style = MaterialTheme.typography.labelSmall,
                                color = LXTextPrimary
                            )
                        }
                    }

                    if (!item.descriptionText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LXBackgroundBlack, RoundedCornerShape(6.dp))
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "Description",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LXPrimaryGreen
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.descriptionText,
                                style = MaterialTheme.typography.labelSmall,
                                color = LXTextPrimary.copy(alpha = 0.9f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (openOptions.isNotEmpty()) {
                            var showExpandedMenu by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.weight(1.35f)) {
                                OutlinedButton(
                                    onClick = {
                                        if (openOptions.size > 1) showExpandedMenu = true
                                        else onOpenUrl(openOptions.first().url)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 40.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, LXBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LXPrimaryGreen),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (openOptions.size > 1) "Open ▾" else "Open",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (openOptions.size > 1) {
                                    LXOpenMenu(
                                        options = openOptions,
                                        expanded = showExpandedMenu,
                                        onDismiss = { showExpandedMenu = false },
                                        onOpen = { option -> onOpenUrl(option.url) }
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onApply,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LXPrimaryGreen,
                                contentColor = lxColors.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Apply",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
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

private fun formatDateRange(startDate: Long?, endDate: Long?): String? {
    if (startDate == null && endDate == null) return null
    val loc = Locale.getDefault()
    return when {
        startDate != null && endDate != null ->
            "${com.lx.tracklist.util.DateFormats.formatDateOnly(startDate, "MMM d, yyyy", loc)} - ${com.lx.tracklist.util.DateFormats.formatDateOnly(endDate, "MMM d, yyyy", loc)}"
        startDate != null -> "Started ${com.lx.tracklist.util.DateFormats.formatDateOnly(startDate, "MMM d, yyyy", loc)}"
        endDate != null -> "Ended ${com.lx.tracklist.util.DateFormats.formatDateOnly(endDate, "MMM d, yyyy", loc)}"
        else -> null
    }
}

private fun formatScore(score: Float?): String? {
    if (score == null || score <= 0f) return null
    return if (score % 1.0f == 0.0f) {
        score.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", score).trimEnd('0').trimEnd('.')
    }
}

private class EditableFieldController(
    val text: () -> String,
    val error: () -> String?,
    val onValueChange: (String) -> Unit,
    val commit: () -> Boolean,
    val setTextAndClearError: (String) -> Unit,
    val modifier: Modifier
)

@Composable
private fun <T> rememberEditableParsedField(
    fieldKey: String,
    externalValue: T,
    formatExternal: (T) -> String,
    parse: (String) -> FieldParseResult<T>,
    onCommit: (T) -> Unit,
    pendingCommits: MutableMap<String, () -> Boolean>,
    readOnly: Boolean = false,
    validationKey: Any? = Unit
): EditableFieldController {
    val latestFormat by rememberUpdatedState(formatExternal)
    val latestParse by rememberUpdatedState(parse)
    val latestOnCommit by rememberUpdatedState(onCommit)

    var rawText by remember { mutableStateOf(formatExternal(externalValue)) }
    var isFocused by remember { mutableStateOf(false) }
    var wasFocused by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val commitInput: () -> Boolean = {
        if (readOnly) {
            errorText = null
            true
        } else {
            val res = latestParse(rawText)
            errorText = res.error
            if (res.isValid) {
                @Suppress("UNCHECKED_CAST")
                val parsedValue = res.value as T
                latestOnCommit(parsedValue)
                rawText = latestFormat(parsedValue)
            }
            res.isValid
        }
    }
    val latestCommit by rememberUpdatedState(commitInput)

    LaunchedEffect(externalValue) {
        if (!isFocused) {
            rawText = latestFormat(externalValue)
            errorText = null
        }
    }

    LaunchedEffect(validationKey) {
        if (!readOnly && rawText.isNotBlank() && errorText != null) {
            latestCommit()
        }
    }

    DisposableEffect(fieldKey, pendingCommits, readOnly) {
        pendingCommits[fieldKey] = { latestCommit() }
        onDispose { pendingCommits.remove(fieldKey) }
    }

    val modifier = Modifier.onFocusChanged { focusState ->
        if (focusState.isFocused) {
            wasFocused = true
            isFocused = true
        } else {
            isFocused = false
            if (wasFocused) {
                wasFocused = false
                latestCommit()
            }
        }
    }

    return EditableFieldController(
        text = { rawText },
        error = { errorText },
        onValueChange = { input ->
            rawText = input
            if (errorText != null) {
                errorText = latestParse(input).error
            }
        },
        commit = {
            wasFocused = false
            latestCommit()
        },
        setTextAndClearError = { newValue ->
            wasFocused = false
            rawText = newValue
            errorText = null
        },
        modifier = modifier
    )
}

@Composable
private fun CurrentPlaybackTimeSection(
    currentTimeSeconds: Int?,
    runtimeMinutes: Int?,
    onUpdateTime: (Int?) -> Unit,
    pendingCommits: MutableMap<String, () -> Boolean> = remember { LinkedHashMap() }
) {
    val focusManager = LocalFocusManager.current
    val playbackField = rememberEditableParsedField(
        fieldKey = "playback_time",
        externalValue = currentTimeSeconds,
        formatExternal = AddEditInputParsers::formatPlaybackSeconds,
        parse = AddEditInputParsers::parsePlaybackTimeSeconds,
        onCommit = onUpdateTime,
        pendingCommits = pendingCommits
    )
    val playbackError = playbackField.error()
    val liveSeconds = AddEditInputParsers.parsePlaybackTimeSeconds(playbackField.text()).let { parsed ->
        if (parsed.isValid) parsed.value else currentTimeSeconds
    }

    com.lx.tracklist.ui.components.PlaybackTimeInputSection(
        rawText = playbackField.text(),
        onRawTextChange = playbackField.onValueChange,
        previewSeconds = liveSeconds,
        runtimeMinutes = runtimeMinutes,
        errorText = playbackError,
        onSelectPresetMinutes = { minVal ->
            if (minVal == null) {
                playbackField.setTextAndClearError("")
                onUpdateTime(null)
            } else {
                playbackField.setTextAndClearError(minVal.toString())
                onUpdateTime(minVal * 60)
            }
        },
        onClear = {
            playbackField.setTextAndClearError("")
            onUpdateTime(null)
        },
        fieldModifier = playbackField.modifier,
        onImeDone = {
            if (playbackField.commit()) {
                focusManager.clearFocus()
            }
        },
        fieldLabel = "Watch Position (min or m:ss)",
        chipHeight = 28.dp,
        containerColor = LXSurfaceElevated
    )
}

/** Sync-from-DB dropdown title per source (DEAD-02: one menu item instead of 9 copies). */
private fun syncMenuTitle(src: ExternalDbSource, mediaType: MediaType): String =
    if (src == ExternalDbSource.ANILIST && mediaType == MediaType.BOOK) "AniList (Light Novels)" else src.displayName

/** Sync-from-DB dropdown subtitle per source and category. */
private fun syncMenuSubtitle(src: ExternalDbSource, mediaType: MediaType): String = when (src) {
    ExternalDbSource.MUSICBRAINZ -> "Tracks, albums, artists & cover art"
    ExternalDbSource.MAL -> when (mediaType) {
        MediaType.BOOK -> "Light Novels & Web Novels"
        MediaType.MANGA -> "Manga & Asian Comics"
        MediaType.MANHWA -> "Manhwa & Webtoons"
        else -> "Anime & OVAs"
    }
    ExternalDbSource.MANGADEX -> "Manga, Manhwa, Manhua"
    ExternalDbSource.TMDB -> "Movies & TV Shows"
    ExternalDbSource.GOOGLE_BOOKS -> "Books & ISBNs"
    ExternalDbSource.OPEN_LIBRARY -> "Books & Open Library Works"
    ExternalDbSource.ANILIST -> when (mediaType) {
        MediaType.MANHWA -> "Korean Webtoons & Manhwa"
        MediaType.MANGA -> "Manga & Asian Comics"
        MediaType.BOOK -> "Light Novels & Web Novels"
        else -> "Anime & OVAs"
    }
    ExternalDbSource.IGDB -> "Games, Platforms & Franchises"
    ExternalDbSource.RAWG -> "Games Database (API key required)"
    ExternalDbSource.WIKIDATA -> "Universal software facts & Wikipedia links"
    ExternalDbSource.FLATHUB -> "Linux desktop apps & icons"
    ExternalDbSource.APP_STORE -> "iOS, iPadOS & macOS apps & ratings"
}
