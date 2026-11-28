package com.lx.tracklist.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.lx.tracklist.ui.components.ThemedFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.RelatedMediaItem
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.effectiveMediaTypeFor
import com.lx.tracklist.ui.components.AddRelatedToLibraryDialog
import com.lx.tracklist.ui.components.CategorySelectorSheet
import com.lx.tracklist.ui.components.ChangeStatusOnIncrementDialog
import com.lx.tracklist.ui.components.LXConfirmDialog
import com.lx.tracklist.ui.components.LXDialog
import com.lx.tracklist.ui.components.MediaCard
import com.lx.tracklist.ui.components.StatusFilterTabs
import com.lx.tracklist.ui.components.TopNavBar
import com.lx.tracklist.ui.components.getCategoryIcon
import com.lx.tracklist.ui.theme.LXBackgroundBlack
import com.lx.tracklist.ui.theme.LXBorder
import com.lx.tracklist.ui.theme.LXErrorRed
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXSurfaceBlack
import com.lx.tracklist.ui.theme.LXSurfaceElevated
import com.lx.tracklist.ui.theme.LXTextPrimary
import com.lx.tracklist.ui.theme.LXTextSecondary
import com.lx.tracklist.ui.theme.LocalLXColors
import com.lx.tracklist.ui.theme.ThemeManager
import com.lx.tracklist.ui.theme.parseHexColor
import kotlinx.coroutines.launch

private sealed interface HomeTab {
    fun stableKey(): String
    fun pagerKey(categoryKey: String): String = "${categoryKey}_${stableKey()}"

    data object All : HomeTab {
        override fun stableKey(): String = "all"
    }

    data class Status(val status: MediaStatus) : HomeTab {
        override fun stableKey(): String = "status_${status.name}"
    }

    data class SubCat(val subCategory: SubCategory) : HomeTab {
        override fun stableKey(): String = "subcat_${subCategory.name.trim().lowercase()}"
    }
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onEntryClick: (Long) -> Unit,
    onAddNewEntry: (mediaType: MediaType, customCategory: String?, subCategory: String?, status: MediaStatus) -> Unit,
    onEditEntry: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600
    var subCategoryToDelete by remember { mutableStateOf<SubCategory?>(null) }
    var entryToChangeStatusOnIncrement by remember { mutableStateOf<MediaEntry?>(null) }
    var relatedItemToAdd by remember { mutableStateOf<RelatedMediaItem?>(null) }
    var isAddingRelated by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val statuses = remember {
        listOf(
            MediaStatus.WATCHING,
            MediaStatus.PLAN_TO_WATCH,
            MediaStatus.COMPLETED,
            MediaStatus.ON_HOLD,
            MediaStatus.DROPPED
        )
    }

    val homeTabs = remember(state.subCategories) {
        buildList<HomeTab> {
            add(HomeTab.All)
            statuses.forEach { add(HomeTab.Status(it)) }
            state.subCategories.forEach { add(HomeTab.SubCat(it)) }
        }
    }

    val currentTabIndex = remember(state.selectedStatus, state.selectedSubCategory, homeTabs) {
        when {
            state.selectedSubCategory != null -> {
                val idx = homeTabs.indexOfFirst {
                    it is HomeTab.SubCat && it.subCategory.name.equals(state.selectedSubCategory, ignoreCase = true)
                }
                if (idx >= 0) idx else 0
            }
            state.selectedStatus != null -> {
                val idx = homeTabs.indexOfFirst {
                    it is HomeTab.Status && it.status == state.selectedStatus
                }
                if (idx >= 0) idx else 0
            }
            else -> 0
        }
    }

    val pagerState = key(state.activeUser?.id ?: 0L) {
        rememberPagerState(
            initialPage = currentTabIndex.coerceIn(0, (homeTabs.size - 1).coerceAtLeast(0)),
            pageCount = { homeTabs.size }
        )
    }

    // Sync pager swipe to ViewModel ONLY when pager settles
    LaunchedEffect(pagerState, homeTabs) {
        snapshotFlow { pagerState.settledPage }.collect { settledIndex ->
            val targetTab = homeTabs.getOrNull(settledIndex) ?: HomeTab.All
            when (targetTab) {
                is HomeTab.All -> {
                    if (state.selectedStatus != null || state.selectedSubCategory != null) {
                        viewModel.selectStatus(null)
                    }
                }
                is HomeTab.Status -> {
                    if (state.selectedStatus != targetTab.status || state.selectedSubCategory != null) {
                        viewModel.selectStatus(targetTab.status)
                    }
                }
                is HomeTab.SubCat -> {
                    if (!state.selectedSubCategory.equals(targetTab.subCategory.name, ignoreCase = true)) {
                        viewModel.selectSubCategory(targetTab.subCategory.name)
                    }
                }
            }
        }
    }

    // Sync tab selection from ViewModel / outside to pager
    LaunchedEffect(currentTabIndex) {
        if (!pagerState.isScrollInProgress && pagerState.currentPage != currentTabIndex && currentTabIndex in 0 until homeTabs.size) {
            pagerState.animateScrollToPage(currentTabIndex)
        }
    }

    // Handle back button for search and category sheet
    BackHandler(enabled = state.isSearchActive || state.isCategorySheetOpen) {
        if (state.isCategorySheetOpen) {
            viewModel.setCategorySheetOpen(false)
        } else if (state.isSearchActive) {
            viewModel.toggleSearch()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = if (ThemeManager.effectiveBackgroundImage != null) Color.Transparent else LXBackgroundBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = if (isTablet) ScaffoldDefaults.contentWindowInsets else WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                TopNavBar(
                    selectedCategory = state.selectedCategory,
                    customCategoryTitle = state.selectedCustomCategory,
                    customCategories = state.customCategories,
                    onCategoryClick = { viewModel.setCategorySheetOpen(true) },
                    searchQuery = state.searchQuery,
                    onSearchQueryChange = { viewModel.setSearchQuery(it) },
                    isSearchActive = state.isSearchActive,
                    onToggleSearch = { viewModel.toggleSearch() },
                    isSyncRunning = state.isSyncRunning,
                    onRefresh = { viewModel.setRefreshDialogOpen(true) },
                    selectedSort = state.selectedSort,
                    onSortSelected = { viewModel.selectSort(it) },
                    activeUser = state.activeUser,
                    onLogoClick = { viewModel.setUserSwitcherOpen(true) }
                )

                StatusFilterTabs(
                    selectedCategory = state.selectedCategory,
                    selectedStatus = state.selectedStatus,
                    selectedSubCategory = state.selectedSubCategory,
                    statusCounts = state.statusCounts,
                    subCategories = state.subCategories,
                    subCategoryCounts = state.subCategoryCounts,
                    totalCount = state.totalCount,
                    onStatusSelected = { status ->
                        viewModel.selectStatus(status)
                        val targetIdx = if (status == null) 0 else homeTabs.indexOfFirst { it is HomeTab.Status && it.status == status }
                        if (targetIdx in 0 until homeTabs.size) {
                            coroutineScope.launch { pagerState.animateScrollToPage(targetIdx) }
                        }
                    },
                    onSubCategorySelected = { subCatName ->
                        viewModel.selectSubCategory(subCatName)
                        val targetIdx = if (subCatName == null) 0 else homeTabs.indexOfFirst {
                            it is HomeTab.SubCat && it.subCategory.name.equals(subCatName, ignoreCase = true)
                        }
                        if (targetIdx in 0 until homeTabs.size) {
                            coroutineScope.launch { pagerState.animateScrollToPage(targetIdx) }
                        }
                    },
                    onAddSubCategoryClick = { viewModel.setAddSubCategoryDialogOpen(true) },
                    onDeleteSubCategory = { subCategoryToDelete = it }
                )
            }
        },
        floatingActionButton = {
            ThemedFloatingActionButton(
                onClick = {
                    val currentTab = homeTabs.getOrNull(pagerState.currentPage) ?: HomeTab.All
                    val initialStatus = when (currentTab) {
                        is HomeTab.Status -> currentTab.status
                        else -> state.selectedStatus ?: MediaStatus.WATCHING
                    }
                    val initialSubCategory = when (currentTab) {
                        is HomeTab.SubCat -> currentTab.subCategory.name
                        else -> state.selectedSubCategory
                    }
                    onAddNewEntry(
                        state.selectedCategory,
                        state.selectedCustomCategory,
                        initialSubCategory,
                        initialStatus
                    )
                },
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            val activeCategoryKey = state.selectedCustomCategory ?: state.selectedCategory.name
            HorizontalPager(
                state = pagerState,
                key = { page -> homeTabs.getOrNull(page)?.pagerKey(activeCategoryKey) ?: "${activeCategoryKey}_page_$page" },
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = state.isSwipeToSwitchTabsEnabled
            ) { pageIndex ->
                val tab = homeTabs.getOrNull(pageIndex) ?: HomeTab.All
                val pageEntries = remember(tab, state.categoryEntries) {
                    when (tab) {
                        is HomeTab.All -> state.categoryEntries
                        is HomeTab.Status -> state.categoryEntries.filter { it.status == tab.status }
                        is HomeTab.SubCat -> state.categoryEntries.filter {
                            it.subCategory.equals(tab.subCategory.name, ignoreCase = true)
                        }
                    }
                }

                val tabKey = tab.stableKey()
                val gridState = rememberSaveable(
                    state.selectedCategory,
                    state.selectedCustomCategory,
                    tabKey,
                    saver = LazyGridState.Saver
                ) {
                    LazyGridState()
                }

                if (pageEntries.isEmpty()) {
                    val emptyMediaType = state.selectedCustomCategory?.let {
                        state.customCategories.effectiveMediaTypeFor(it)
                    } ?: state.selectedCategory
                    val emptyCategoryName = state.selectedCustomCategory ?: state.selectedCategory.displayName
                    EmptyState(
                        categoryName = emptyCategoryName,
                        mediaType = emptyMediaType,
                        statusLabel = (tab as? HomeTab.Status)?.status?.getDisplayLabel(emptyMediaType),
                        subCategoryName = (tab as? HomeTab.SubCat)?.subCategory?.name,
                        searchQuery = state.searchQuery,
                        onClearSearch = { viewModel.setSearchQuery("") }
                    )
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 340.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = pageEntries,
                            key = { it.id }
                        ) { entry ->
                            MediaCard(
                                entry = entry,
                                onClick = { onEntryClick(entry.id) },
                                onIncrement = {
                                    if (entry.shouldPromptStatusOnIncrement()) {
                                        entryToChangeStatusOnIncrement = entry
                                    } else {
                                        viewModel.incrementProgress(entry)
                                    }
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(entry) },
                                onDelete = { viewModel.deleteEntry(entry) },
                                onEdit = { onEditEntry(entry.id) },
                                allLibraryEntries = state.allUserEntries,
                                customCategories = state.customCategories,
                                onRelatedEntryClick = { onEntryClick(it) },
                                onAddRelatedItem = { item -> relatedItemToAdd = item }
                            )
                        }
                    }
                }
            }

            if (relatedItemToAdd != null) {
                val context = LocalContext.current
                relatedItemToAdd?.let { item ->
                    AddRelatedToLibraryDialog(
                        item = item,
                        isAdding = isAddingRelated,
                        confirmButtonText = "Add to Library",
                        onConfirm = { status ->
                            if (!isAddingRelated) {
                                isAddingRelated = true
                                coroutineScope.launch {
                                    try {
                                        viewModel.addRelatedToLibrary(item, status, context)
                                            .onSuccess {
                                                relatedItemToAdd = null
                                                snackbarHostState.showSnackbar("Added to ${item.mediaType.displayName}")
                                            }
                                            .onFailure { err ->
                                                snackbarHostState.showSnackbar("Couldn't add: ${err.message ?: "Unknown error"}")
                                            }
                                    } finally {
                                        isAddingRelated = false
                                    }
                                }
                            }
                        },
                        onDismiss = {
                            if (!isAddingRelated) {
                                relatedItemToAdd = null
                            }
                        }
                    )
                }
            }

            if (state.isCategorySheetOpen) {
                CategorySelectorSheet(
                    selectedCategory = state.selectedCategory,
                    selectedCustomCategory = state.selectedCustomCategory,
                    categoryCounts = state.categoryCounts,
                    customCategories = state.customCategories,
                    customCategoryCounts = state.customCategoryCounts,
                    onSelectCategory = { viewModel.selectCategory(it) },
                    onSelectCustomCategory = { viewModel.selectCustomCategory(it) },
                    onDismiss = { viewModel.setCategorySheetOpen(false) }
                )
            }

            if (state.isAddSubCategoryDialogOpen) {
                AddSubCategoryDialog(
                    categoryName = state.selectedCustomCategory ?: state.selectedCategory.displayName,
                    mediaType = resolveHomeActiveCategory(state.customCategories, state.selectedCustomCategory, state.selectedCategory),
                    onConfirm = { name, color -> viewModel.addSubCategory(name, color) },
                    onDismiss = { viewModel.setAddSubCategoryDialogOpen(false) }
                )
            }

            if (state.isRefreshDialogOpen) {
                val context = LocalContext.current
                HomeRefreshDialog(
                    isSyncRunning = state.isSyncRunning,
                    syncStatusMessage = state.syncStatusMessage,
                    syncCompletedCount = state.syncCompletedCount,
                    syncTotalCount = state.syncTotalCount,
                    categoryName = state.selectedCustomCategory ?: state.selectedCategory.displayName,
                    selectedMediaType = state.selectedCustomCategory?.let { state.customCategories.effectiveMediaTypeFor(it) } ?: state.selectedCategory,
                    selectedSubCategory = state.selectedSubCategory,
                    selectedStatus = state.selectedStatus,
                    currentTabCount = state.entries.size,
                    airingCount = state.categoryEntries.count { it.isAiring },
                    categoryTotalCount = state.categoryEntries.size,
                    libraryTotalCount = state.allUserEntries.size,
                    onStartRefresh = { scope, force -> viewModel.startRefresh(context, scope, force) },
                    onCancelSync = { viewModel.cancelSync(context) },
                    onDismiss = { viewModel.setRefreshDialogOpen(false) }
                )
            }

            subCategoryToDelete?.let { subCat ->
                val colors = LocalLXColors.current
                val catLabel = state.selectedCustomCategory ?: state.selectedCategory.displayName
                val entryCount = state.categoryEntries.count {
                    it.subCategory.equals(subCat.name, ignoreCase = true)
                }
                if (entryCount == 0) {
                    LXConfirmDialog(
                        title = "Delete Subcategory?",
                        message = "Delete \"${subCat.name}\" from $catLabel?",
                        confirmText = "Delete",
                        onConfirm = {
                            viewModel.deleteSubCategory(subCat, clearFromEntries = false)
                            subCategoryToDelete = null
                        },
                        onDismiss = { subCategoryToDelete = null },
                        destructive = true
                    )
                } else {
                    var clearFromEntries by remember(subCat) { mutableStateOf(true) }
                    LXDialog(
                        onDismissRequest = { subCategoryToDelete = null },
                        title = {
                            Text(
                                text = "Delete Subcategory?",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                        },
                        text = {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Delete \"${subCat.name}\" from $catLabel? $entryCount ${if (entryCount == 1) "entry currently uses" else "entries currently use"} this subcategory.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { clearFromEntries = !clearFromEntries }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = clearFromEntries,
                                        onCheckedChange = { clearFromEntries = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colors.error,
                                            uncheckedColor = colors.textSecondary,
                                            checkmarkColor = com.lx.tracklist.ui.theme.contrastTextOn(colors.error)
                                        )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column {
                                        Text(
                                            text = "Also clear \"${subCat.name}\" from $entryCount ${if (entryCount == 1) "entry" else "entries"}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = if (clearFromEntries) {
                                                "Removes the tab and clears its subcategory label."
                                            } else {
                                                "Removes saved tab settings; entries keep an auto-tab."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { subCategoryToDelete = null }) {
                                Text("Cancel", color = colors.textSecondary)
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    viewModel.deleteSubCategory(subCat, clearFromEntries = clearFromEntries)
                                    subCategoryToDelete = null
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.error,
                                    contentColor = com.lx.tracklist.ui.theme.contrastTextOn(colors.error)
                                )
                            ) {
                                Text("Delete", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            }

            entryToChangeStatusOnIncrement?.let { targetEntry ->
                ChangeStatusOnIncrementDialog(
                    entry = targetEntry,
                    onChangeStatus = {
                        entryToChangeStatusOnIncrement = null
                        viewModel.incrementProgress(targetEntry, andChangeStatusTo = MediaStatus.WATCHING)
                    },
                    onKeepPlanStatus = {
                        entryToChangeStatusOnIncrement = null
                        viewModel.incrementProgress(targetEntry)
                    },
                    onDismiss = { entryToChangeStatusOnIncrement = null }
                )
            }
        }
    }
}

@Composable
fun AddSubCategoryDialog(
    categoryName: String,
    mediaType: MediaType = MediaType.ANIME,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    val colorOptions = listOf("#A7EF60", "#4DA8DA", "#BB86FC", "#FF7597", "#FFD700", "#00E5FF", "#FF8A65")
    var selectedColor by remember { mutableStateOf(colorOptions.first()) }

    LXDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "New Subcategory for $categoryName",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = LXTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Subcategory Name",
                    style = MaterialTheme.typography.labelMedium,
                    color = LXTextSecondary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text(mediaType.subcategoryPlaceholderExample(categoryName), color = LXTextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LXPrimaryGreen,
                        unfocusedBorderColor = LXBorder,
                        focusedTextColor = LXTextPrimary,
                        unfocusedTextColor = LXTextPrimary,
                        cursorColor = LXPrimaryGreen
                    )
                )

                Text(
                    text = "Badge Color",
                    style = MaterialTheme.typography.labelMedium,
                    color = LXTextSecondary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(colorOptions) { hex ->
                        val color = parseHexColor(hex)
                        val isChosen = selectedColor == hex
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (isChosen) 3.dp else 1.dp,
                                    color = if (isChosen) LXTextPrimary else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isChosen) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = com.lx.tracklist.ui.theme.contrastTextOn(color), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(name, selectedColor)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Add Subcategory", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LXTextSecondary)
            }
        }
    )
}

/** Empty-state title, helper subtitle, and clear-search visibility for [EmptyState]. */
internal data class HomeEmptyStateCopy(
    val title: String,
    val subtitle: String?,
    val showClearSearch: Boolean
)

/**
 * Formats WRD-15 Home empty-state copy: `No <Category> in “<Status>” yet` for empty status tabs
 * and `No results for “<query>”` without misleading create/import copy when searching.
 */
internal fun resolveHomeEmptyStateCopy(
    categoryName: String,
    statusLabel: String?,
    subCategoryName: String?,
    searchQuery: String
): HomeEmptyStateCopy {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() -> HomeEmptyStateCopy(
            title = "No results for \u201C$trimmed\u201D",
            subtitle = null,
            showClearSearch = true
        )
        statusLabel != null -> HomeEmptyStateCopy(
            title = "No $categoryName in \u201C$statusLabel\u201D yet",
            subtitle = "Tap + to create an entry or import from Settings",
            showClearSearch = false
        )
        subCategoryName != null -> HomeEmptyStateCopy(
            title = "No $categoryName in \u201C$subCategoryName\u201D yet",
            subtitle = "Tap + to create an entry or import from Settings",
            showClearSearch = false
        )
        else -> HomeEmptyStateCopy(
            title = "No $categoryName entries yet",
            subtitle = "Tap + to create an entry or import from Settings",
            showClearSearch = false
        )
    }
}

@Composable
private fun EmptyState(
    categoryName: String,
    mediaType: MediaType,
    statusLabel: String?,
    subCategoryName: String?,
    searchQuery: String,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val copy = remember(categoryName, statusLabel, subCategoryName, searchQuery) {
        resolveHomeEmptyStateCopy(
            categoryName = categoryName,
            statusLabel = statusLabel,
            subCategoryName = subCategoryName,
            searchQuery = searchQuery
        )
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (copy.showClearSearch) Icons.Default.Search else getCategoryIcon(mediaType),
            contentDescription = null,
            tint = LXTextSecondary.copy(alpha = 0.4f),
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = copy.title,
            style = MaterialTheme.typography.titleMedium,
            color = LXTextSecondary
        )
        if (copy.subtitle != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = copy.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = LXTextSecondary.copy(alpha = 0.7f)
            )
        }
        if (copy.showClearSearch) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onClearSearch,
                colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Clear Search", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun HomeRefreshDialog(
    isSyncRunning: Boolean,
    syncStatusMessage: String?,
    syncCompletedCount: Int,
    syncTotalCount: Int,
    categoryName: String,
    selectedMediaType: MediaType? = null,
    selectedSubCategory: String?,
    selectedStatus: MediaStatus?,
    currentTabCount: Int,
    airingCount: Int,
    categoryTotalCount: Int,
    libraryTotalCount: Int,
    onStartRefresh: (HomeRefreshScope, Boolean) -> Unit,
    onCancelSync: () -> Unit,
    onDismiss: () -> Unit
) {
    if (isSyncRunning) {
        LXDialog(
            onDismissRequest = onDismiss,
            icon = {
                val infiniteTransition = rememberInfiniteTransition(label = "dialogSyncSpin")
                val spinAngle by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "spin"
                )
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    tint = LXPrimaryGreen,
                    modifier = Modifier.size(32.dp).rotate(spinAngle)
                )
            },
            title = {
                Text(
                    text = "Sync in Progress",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (syncTotalCount > 0) {
                        val progressFraction = (syncCompletedCount.toFloat() / syncTotalCount.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = LXPrimaryGreen,
                            trackColor = LXBorder
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$syncCompletedCount / $syncTotalCount processed",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextSecondary
                            )
                            Text(
                                text = "${(progressFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = LXPrimaryGreen
                            )
                        }
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = LXPrimaryGreen,
                            trackColor = LXBorder
                        )
                    }
                    Text(
                        text = syncStatusMessage ?: "Updating entries...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LXTextPrimary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelSync()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LXErrorRed.copy(alpha = 0.2f), contentColor = LXErrorRed),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cancel Sync", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Close", color = LXTextSecondary)
                }
            }
        )
        return
    }

    val dialogCopy = remember(
        categoryName,
        selectedMediaType,
        selectedSubCategory,
        selectedStatus,
        currentTabCount,
        airingCount
    ) {
        resolveHomeRefreshDialogCopy(
            categoryName = categoryName,
            selectedMediaType = selectedMediaType,
            selectedSubCategory = selectedSubCategory,
            selectedStatus = selectedStatus,
            currentTabCount = currentTabCount,
            airingCount = airingCount
        )
    }

    var selectedScope by remember {
        mutableStateOf(
            when {
                currentTabCount > 0 -> HomeRefreshScope.CURRENT_VIEW
                dialogCopy.ongoingOptionTitle != null && airingCount > 0 -> HomeRefreshScope.AIRING_ONLY
                else -> HomeRefreshScope.CURRENT_CATEGORY
            }
        )
    }
    var forceRefresh by remember { mutableStateOf(false) }

    LXDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    tint = LXPrimaryGreen,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = dialogCopy.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Select what to update for $categoryName:",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                // Option 1: Current View (Tab / Subcategory)
                RefreshOptionCard(
                    title = dialogCopy.tabOptionTitle,
                    subtitle = dialogCopy.tabOptionSubtitle,
                    selected = selectedScope == HomeRefreshScope.CURRENT_VIEW,
                    enabled = currentTabCount > 0,
                    onClick = { selectedScope = HomeRefreshScope.CURRENT_VIEW }
                )

                // Option 2: Ongoing (Airing / Publishing) only in categories that support ongoing status
                val ongoingTitle = dialogCopy.ongoingOptionTitle
                val ongoingSubtitle = dialogCopy.ongoingOptionSubtitle
                if (ongoingTitle != null && ongoingSubtitle != null) {
                    RefreshOptionCard(
                        title = ongoingTitle,
                        subtitle = ongoingSubtitle,
                        selected = selectedScope == HomeRefreshScope.AIRING_ONLY,
                        enabled = airingCount > 0,
                        onClick = { selectedScope = HomeRefreshScope.AIRING_ONLY }
                    )
                }

                // Option 3: Entire category
                RefreshOptionCard(
                    title = "All $categoryName ($categoryTotalCount)",
                    subtitle = "Refresh all items in this category",
                    selected = selectedScope == HomeRefreshScope.CURRENT_CATEGORY,
                    enabled = categoryTotalCount > 0,
                    onClick = { selectedScope = HomeRefreshScope.CURRENT_CATEGORY }
                )

                // Option 4: Entire library
                RefreshOptionCard(
                    title = "Entire Library ($libraryTotalCount)",
                    subtitle = "Refresh all media across all categories",
                    selected = selectedScope == HomeRefreshScope.ALL_CATEGORIES,
                    enabled = libraryTotalCount > 0,
                    onClick = { selectedScope = HomeRefreshScope.ALL_CATEGORIES }
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Force full metadata refresh checkbox
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { forceRefresh = !forceRefresh }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = forceRefresh,
                        onCheckedChange = { forceRefresh = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = LXPrimaryGreen,
                            uncheckedColor = LXTextSecondary,
                            checkmarkColor = LXBackgroundBlack
                        )
                    )
                    Column {
                        Text(
                            text = "Force full metadata refresh",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = LXTextPrimary
                        )
                        Text(
                            text = "Re-download synopsis, tags, score & details",
                            style = MaterialTheme.typography.bodySmall,
                            color = LXTextSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            val count = when (selectedScope) {
                HomeRefreshScope.CURRENT_VIEW -> currentTabCount
                HomeRefreshScope.AIRING_ONLY -> airingCount
                HomeRefreshScope.CURRENT_CATEGORY -> categoryTotalCount
                HomeRefreshScope.ALL_CATEGORIES -> libraryTotalCount
            }
            Button(
                onClick = {
                    onStartRefresh(selectedScope, forceRefresh)
                    onDismiss()
                },
                enabled = count > 0,
                colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = if (count > 0) "Refresh ($count)" else "Refresh",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LXTextSecondary)
            }
        }
    )
}

@Composable
private fun RefreshOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val borderColor = if (selected) LXPrimaryGreen else LXBorder
    val bgColor = if (selected) LXPrimaryGreen.copy(alpha = 0.1f) else LXSurfaceBlack
    val alpha = if (enabled) 1f else 0.4f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RadioButton(
            selected = selected,
            onClick = if (enabled) onClick else null,
            enabled = enabled,
            colors = RadioButtonDefaults.colors(
                selectedColor = LXPrimaryGreen,
                unselectedColor = LXTextSecondary
            )
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) LXPrimaryGreen else LXTextPrimary.copy(alpha = alpha)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = LXTextSecondary.copy(alpha = alpha)
            )
        }
    }
}

/** Category-aware display strings for [HomeRefreshDialog]. */
internal data class HomeRefreshDialogCopy(
    val title: String = "Refresh Metadata",
    val tabOptionTitle: String,
    val tabOptionSubtitle: String,
    val ongoingOptionTitle: String?,
    val ongoingOptionSubtitle: String?
)

/**
 * Resolves WRD-14 wording for [HomeRefreshDialog], hiding the ongoing option when
 * [selectedMediaType] does not support ongoing tracking (`ongoingBadge() == null`).
 */
internal fun resolveHomeRefreshDialogCopy(
    categoryName: String,
    selectedMediaType: MediaType?,
    selectedSubCategory: String?,
    selectedStatus: MediaStatus?,
    currentTabCount: Int,
    airingCount: Int
): HomeRefreshDialogCopy {
    val tabTitle = when {
        selectedSubCategory != null -> "Subcategory: $selectedSubCategory"
        selectedStatus != null ->
            "Tab: ${selectedMediaType?.let { selectedStatus.getDisplayLabel(it) } ?: selectedStatus.getNeutralLabel()}"
        else -> "Current Tab"
    }
    val hasOngoing = selectedMediaType?.ongoingBadge() != null
    val ongoingLabel = selectedMediaType?.ongoingLabel()
    val ongoingTitle = if (hasOngoing && ongoingLabel != null) {
        "$ongoingLabel $categoryName ($airingCount)"
    } else {
        null
    }
    val ongoingSubtitle = when (selectedMediaType) {
        MediaType.ANIME, MediaType.SHOW -> "Fast update for newly aired episodes & schedule"
        MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> "Fast update for newly published chapters & release status"
        else -> null
    }
    val tabSubtitle = when (selectedMediaType) {
        MediaType.ANIME, MediaType.SHOW -> "Refresh metadata, episode counts & status for items in this view"
        MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> "Refresh metadata, chapter counts & status for items in this view"
        else -> "Refresh metadata & release details for items in this view"
    }
    return HomeRefreshDialogCopy(
        tabOptionTitle = "$tabTitle ($currentTabCount)",
        tabOptionSubtitle = tabSubtitle,
        ongoingOptionTitle = ongoingTitle,
        ongoingOptionSubtitle = ongoingSubtitle
    )
}
