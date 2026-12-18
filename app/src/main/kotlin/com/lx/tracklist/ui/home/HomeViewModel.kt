package com.lx.tracklist.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.data.model.effectiveMediaTypeFor
import com.lx.tracklist.data.remote.BookSyncManager
import com.lx.tracklist.data.remote.GameSyncManager
import com.lx.tracklist.data.remote.JikanSyncManager
import com.lx.tracklist.data.remote.MusicSyncManager
import com.lx.tracklist.data.remote.SoftwareSyncManager
import com.lx.tracklist.data.remote.SyncForegroundService
import com.lx.tracklist.data.remote.SyncJob
import com.lx.tracklist.data.remote.SyncRouter
import com.lx.tracklist.data.remote.TachiyomiResolverManager
import com.lx.tracklist.data.remote.TmdbSyncManager
import com.lx.tracklist.data.repository.MediaRepository
import com.lx.tracklist.ui.components.SortOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Resolves the effective [MediaType] for the currently active Home selection, giving
 * priority to [customCategoryName] via [effectiveMediaTypeFor] so cold start, profile
 * switch, and category switch always use the custom category's configured base type.
 */
internal fun resolveHomeActiveCategory(
    customCategories: List<CustomCategory>,
    customCategoryName: String?,
    fallbackCategory: MediaType
): MediaType {
    if (customCategoryName.isNullOrBlank()) return fallbackCategory
    return customCategories.effectiveMediaTypeFor(customCategoryName) ?: fallbackCategory
}

enum class HomeRefreshScope {
    CURRENT_VIEW,
    AIRING_ONLY,
    CURRENT_CATEGORY,
    ALL_CATEGORIES
}

data class HomeUiState(
    val selectedCategory: MediaType = MediaType.ANIME,
    val selectedCustomCategory: String? = null,
    val selectedSubCategory: String? = null,
    val selectedStatus: MediaStatus? = null,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val selectedSort: SortOption = SortOption.RECENTLY_UPDATED,
    val isCategorySheetOpen: Boolean = false,
    val isUserSwitcherOpen: Boolean = false,
    val isAddSubCategoryDialogOpen: Boolean = false,
    val isRefreshDialogOpen: Boolean = false,
    val isSyncRunning: Boolean = false,
    val syncStatusMessage: String? = null,
    val syncCompletedCount: Int = 0,
    val syncTotalCount: Int = 0,
    val entries: List<MediaEntry> = emptyList(),
    val allUserEntries: List<MediaEntry> = emptyList(),
    val categoryEntries: List<MediaEntry> = emptyList(),
    val statusCounts: Map<MediaStatus, Int> = emptyMap(),
    val totalCount: Int = 0,
    val categoryCounts: Map<MediaType, Int> = emptyMap(),
    val customCategories: List<CustomCategory> = emptyList(),
    val customCategoryCounts: Map<String, Int> = emptyMap(),
    val subCategories: List<SubCategory> = emptyList(),
    val subCategoryCounts: Map<String, Int> = emptyMap(),
    val activeUser: UserProfile = UserProfile(id = 1L, name = "Main Profile", isDefault = true),
    val entriesUserId: Long = 1L,
    val isSwitchingUser: Boolean = false,
    val allUsers: List<UserProfile> = emptyList(),
    val isSwipeToSwitchTabsEnabled: Boolean = true,
    val isUserInitialized: Boolean = false
)

private data class SwitchControlState(
    val targetUserId: Long? = null,
    val isSwitchInFlight: Boolean = false,
    val isCreatingUser: Boolean = false
)

/**
 * Returns true while a profile switch or creation is in progress, or when the emitted Room
 * media snapshot does not yet belong to [activeUserId] / [targetUserId].
 */
internal fun isHomeProfileSwitchPending(
    activeUserId: Long,
    snapshotUserId: Long,
    targetUserId: Long?,
    isSwitchInFlight: Boolean,
    isCreatingUser: Boolean
): Boolean {
    if (isSwitchInFlight || isCreatingUser) return true
    if (activeUserId != snapshotUserId) return true
    if (targetUserId != null && (activeUserId != targetUserId || snapshotUserId != targetUserId)) return true
    return false
}

private data class FilterState(
    val category: MediaType = MediaType.ANIME,
    val customCategory: String? = null,
    val subCategory: String? = null,
    val status: MediaStatus? = null,
    val query: String = "",
    val isSearching: Boolean = false,
    val sort: SortOption = SortOption.RECENTLY_UPDATED,
    val isSheetOpen: Boolean = false,
    val isUserSwitcherOpen: Boolean = false,
    val isAddSubCategoryDialogOpen: Boolean = false,
    val isRefreshDialogOpen: Boolean = false
)

private data class SyncProgressInfo(
    val isRunning: Boolean = false,
    val statusMessage: String? = null,
    val completedCount: Int = 0,
    val totalCount: Int = 0
)

private data class UserAndSettingsContext(
    val activeUser: UserProfile,
    val allUsers: List<UserProfile>,
    val isSwipeEnabled: Boolean,
    val isUserInitialized: Boolean,
    val syncInfo: SyncProgressInfo
)

class HomeViewModel(private val repository: MediaRepository) : ViewModel() {

    private val _filterState = MutableStateFlow(FilterState())
    private val _switchControlState = MutableStateFlow(SwitchControlState())
    private var lastAppliedProfile: UserProfile? = null

    init {
        viewModelScope.launch {
            repository.activeUser.collect { user ->
                val isFirst = (lastAppliedProfile == null)
                val isUserSwitch = (lastAppliedProfile != null && lastAppliedProfile?.id != user.id)
                val isDefaultsUpdatedForActive = (lastAppliedProfile != null &&
                        (lastAppliedProfile?.defaultMediaType != user.defaultMediaType ||
                                lastAppliedProfile?.defaultCustomCategory != user.defaultCustomCategory ||
                                lastAppliedProfile?.defaultSubCategory != user.defaultSubCategory ||
                                lastAppliedProfile?.defaultStatus != user.defaultStatus))

                if (isFirst || isUserSwitch || isDefaultsUpdatedForActive) {
                    lastAppliedProfile = user
                    applyProfileDefaults(user)
                }
            }
        }
    }

    private fun applyProfileDefaults(profile: UserProfile) {
        val targetCustomCat = profile.defaultCustomCategory?.trim()?.ifBlank { null }
        val targetMediaType = if (!targetCustomCat.isNullOrBlank()) {
            profile.defaultMediaType ?: MediaType.MANGA
        } else {
            profile.defaultMediaType ?: MediaType.ANIME
        }
        val targetSubCat = profile.defaultSubCategory?.trim()?.ifBlank { null }
        val targetStatus = if (targetSubCat != null) null else profile.defaultStatus

        _filterState.update { current ->
            current.copy(
                category = targetMediaType,
                customCategory = targetCustomCat,
                subCategory = targetSubCat,
                status = targetStatus
            )
        }
    }

    private val syncProgressFlow = combine(
        combine(JikanSyncManager.syncState, TmdbSyncManager.syncState, BookSyncManager.syncState) { j, t, b -> Triple(j, t, b) },
        combine(GameSyncManager.syncState, MusicSyncManager.syncState, SoftwareSyncManager.syncState, TachiyomiResolverManager.resolveState) { g, m, s, r -> listOf(g, m, s, r) }
    ) { (j, t, b), other ->
        val g = other[0] as com.lx.tracklist.data.remote.GameSyncProgress
        val m = other[1] as com.lx.tracklist.data.remote.MusicSyncProgress
        val s = other[2] as com.lx.tracklist.data.remote.SoftwareSyncProgress
        val r = other[3] as com.lx.tracklist.data.remote.TachiyomiResolveProgress
        val running = j.isRunning || t.isRunning || b.isRunning || g.isRunning || m.isRunning || s.isRunning || r.isRunning
        val status = when {
            r.isRunning -> r.statusMessage ?: "Resolving Tachiyomi entries..."
            j.isRunning -> j.statusMessage ?: "Syncing Anime / Manga..."
            t.isRunning -> t.statusMessage ?: "Syncing Movies & TV Shows..."
            b.isRunning -> b.statusMessage ?: "Syncing Books..."
            g.isRunning -> g.statusMessage ?: "Syncing Games..."
            m.isRunning -> m.statusMessage ?: "Syncing Music..."
            s.isRunning -> s.statusMessage ?: "Syncing Software..."
            else -> null
        }
        val completed = (if (j.isRunning) j.completedCount else 0) +
                (if (t.isRunning) t.completedCount else 0) +
                (if (b.isRunning) b.completedCount else 0) +
                (if (g.isRunning) g.completedCount else 0) +
                (if (m.isRunning) m.completedCount else 0) +
                (if (s.isRunning) s.completedCount else 0) +
                (if (r.isRunning) r.completedCount else 0)
        val total = (if (j.isRunning) j.totalCount else 0) +
                (if (t.isRunning) t.totalCount else 0) +
                (if (b.isRunning) b.totalCount else 0) +
                (if (g.isRunning) g.totalCount else 0) +
                (if (m.isRunning) m.totalCount else 0) +
                (if (s.isRunning) s.totalCount else 0) +
                (if (r.isRunning) r.totalCount else 0)
        SyncProgressInfo(running, status, completed, total)
    }

    private val userAndSettingsContextFlow = combine(
        repository.activeUser,
        repository.allUsers,
        repository.isSwipeToSwitchTabsEnabled,
        repository.isUserInitialized,
        syncProgressFlow
    ) { active, all, swipe, initialized, syncInfo ->
        UserAndSettingsContext(active, all, swipe, initialized, syncInfo)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        _filterState,
        repository.activeUserMediaSnapshot(),
        userAndSettingsContextFlow,
        _switchControlState
    ) { filter, snapshot, ctx, switchControl ->
        val allEntries = snapshot.entries
        val customCats = snapshot.customCategories
        val allSubCats = snapshot.subCategories
        val isSwitchingUser = isHomeProfileSwitchPending(
            activeUserId = ctx.activeUser.id,
            snapshotUserId = snapshot.userId,
            targetUserId = switchControl.targetUserId,
            isSwitchInFlight = switchControl.isSwitchInFlight,
            isCreatingUser = switchControl.isCreatingUser
        )
        val resolvedCategory = resolveHomeActiveCategory(customCats, filter.customCategory, filter.category)
        val activeKey = filter.customCategory ?: resolvedCategory.name

        // 1. Drawer category counts
        val catCounts = MediaType.entries.associateWith { cat ->
            allEntries.count { it.mediaType == cat && it.customCategory == null }
        }
        val customCatCounts = customCats.associate { customCat ->
            customCat.name to allEntries.count { it.customCategory.equals(customCat.name, ignoreCase = true) }
        }

        // 2. Entries in active category
        val categoryEntries = if (!filter.customCategory.isNullOrBlank()) {
            allEntries.filter { it.customCategory.equals(filter.customCategory, ignoreCase = true) }
        } else {
            allEntries.filter { it.mediaType == resolvedCategory && it.customCategory == null }
        }

        // 3. Subcategories for the active category (NOT shared)
        val subCatsForActive = resolveHomeSubCategories(
            userId = ctx.activeUser.id,
            activeKey = activeKey,
            dbSubCategories = allSubCats,
            categoryEntries = categoryEntries
        )

        val subCatCounts = subCatsForActive.associate { subCat ->
            subCat.name to categoryEntries.count { it.subCategory.equals(subCat.name, ignoreCase = true) }
        }

        // 4. Status counts for the active category
        val stCounts = MediaStatus.entries.associateWith { st ->
            categoryEntries.count { it.status == st }
        }

        // 5. Query filtering on category entries
        val queryFiltered = filterHomeEntriesByQuery(categoryEntries, filter.query)

        // 6. Sort all category entries
        val sortedCategoryEntries = when (filter.sort) {
            SortOption.RECENTLY_UPDATED -> queryFiltered.sortedByDescending { it.updatedAt }
            SortOption.TITLE_ASC -> queryFiltered.sortedBy { it.title.lowercase() }
            SortOption.TITLE_DESC -> queryFiltered.sortedByDescending { it.title.lowercase() }
            SortOption.SCORE_DESC -> queryFiltered.sortedWith(
                compareByDescending<MediaEntry> { it.normalizedScore() ?: -1 }.thenByDescending { it.updatedAt }
            )
            SortOption.PROGRESS_DESC -> queryFiltered.sortedByDescending { it.progressFraction }
            SortOption.TIME_SPENT_DESC -> queryFiltered.sortedWith(
                compareByDescending<MediaEntry> { it.calculateSpentTimeMinutes() }.thenByDescending { it.updatedAt }
            )
            SortOption.TIME_REMAINING_DESC -> queryFiltered.sortedWith(
                compareByDescending<MediaEntry> { it.calculateRemainingTimeMinutes() }.thenByDescending { it.updatedAt }
            )
        }

        // 7. Filter entries by active status or subcategory tab
        val sortedActiveFiltered = when {
            filter.status != null -> sortedCategoryEntries.filter { it.status == filter.status }
            !filter.subCategory.isNullOrBlank() -> sortedCategoryEntries.filter { it.subCategory.equals(filter.subCategory, ignoreCase = true) }
            else -> sortedCategoryEntries
        }

        HomeUiState(
            selectedCategory = resolvedCategory,
            selectedCustomCategory = filter.customCategory,
            selectedSubCategory = filter.subCategory,
            selectedStatus = filter.status,
            searchQuery = filter.query,
            isSearchActive = filter.isSearching,
            selectedSort = filter.sort,
            isCategorySheetOpen = filter.isSheetOpen,
            isUserSwitcherOpen = filter.isUserSwitcherOpen,
            isAddSubCategoryDialogOpen = filter.isAddSubCategoryDialogOpen,
            isRefreshDialogOpen = filter.isRefreshDialogOpen,
            isSyncRunning = ctx.syncInfo.isRunning,
            syncStatusMessage = ctx.syncInfo.statusMessage,
            syncCompletedCount = ctx.syncInfo.completedCount,
            syncTotalCount = ctx.syncInfo.totalCount,
            entries = sortedActiveFiltered,
            allUserEntries = allEntries,
            categoryEntries = sortedCategoryEntries,
            statusCounts = stCounts,
            totalCount = categoryEntries.size,
            categoryCounts = catCounts,
            customCategories = customCats,
            customCategoryCounts = customCatCounts,
            subCategories = subCatsForActive,
            subCategoryCounts = subCatCounts,
            activeUser = ctx.activeUser,
            entriesUserId = snapshot.userId,
            isSwitchingUser = isSwitchingUser,
            allUsers = ctx.allUsers,
            isSwipeToSwitchTabsEnabled = ctx.isSwipeEnabled,
            isUserInitialized = ctx.isUserInitialized
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun selectCategory(category: MediaType) {
        _filterState.update { it.copy(category = category, customCategory = null, subCategory = null, status = null) }
    }

    fun selectCustomCategory(customCategoryName: String?) {
        _filterState.update { it.copy(customCategory = customCategoryName, subCategory = null, status = null) }
    }

    fun selectSubCategory(subCategoryName: String?) {
        _filterState.update { it.copy(subCategory = subCategoryName, status = null) }
    }

    fun selectStatus(status: MediaStatus?) {
        _filterState.update { it.copy(status = status, subCategory = null) }
    }

    fun setAddSubCategoryDialogOpen(open: Boolean) {
        _filterState.update { it.copy(isAddSubCategoryDialogOpen = open) }
    }

    fun addSubCategory(name: String, colorHex: String = "#A7EF60") {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val activeKey = _filterState.value.customCategory ?: _filterState.value.category.name
        viewModelScope.launch {
            repository.addSubCategory(
                categoryKey = activeKey,
                name = trimmed,
                colorHex = colorHex
            )
            selectSubCategory(trimmed)
            setAddSubCategoryDialogOpen(false)
        }
    }

    fun deleteSubCategory(subCategory: SubCategory, clearFromEntries: Boolean = false) {
        viewModelScope.launch {
            repository.deleteSubCategoryByName(
                categoryKey = subCategory.categoryKey,
                name = subCategory.name,
                userId = subCategory.userId.takeIf { it > 0L },
                clearFromEntries = clearFromEntries
            )
            if (_filterState.value.subCategory.equals(subCategory.name, ignoreCase = true)) {
                selectSubCategory(null)
            }
        }
    }

    fun setSearchQuery(query: String) {
        _filterState.update { it.copy(query = query) }
    }

    fun toggleSearch() {
        _filterState.update {
            val next = !it.isSearching
            it.copy(isSearching = next, query = if (!next) "" else it.query)
        }
    }

    fun selectSort(sort: SortOption) {
        _filterState.update { it.copy(sort = sort) }
    }

    fun setCategorySheetOpen(open: Boolean) {
        _filterState.update { it.copy(isSheetOpen = open) }
    }

    fun setUserSwitcherOpen(open: Boolean) {
        _filterState.update { it.copy(isUserSwitcherOpen = open) }
    }

    fun switchUser(profile: UserProfile) {
        val targetCat = profile.defaultMediaType ?: MediaType.ANIME
        val targetCustomCat = profile.defaultCustomCategory?.trim()?.ifBlank { null }
        val targetSubCat = profile.defaultSubCategory?.trim()?.ifBlank { null }
        val targetStatus = profile.defaultStatus
        _switchControlState.update {
            it.copy(targetUserId = profile.id, isSwitchInFlight = true)
        }
        _filterState.update {
            it.copy(
                category = targetCat,
                customCategory = targetCustomCat,
                subCategory = targetSubCat,
                status = if (targetSubCat != null) null else targetStatus,
                query = "",
                isSearching = false,
                isUserSwitcherOpen = false
            )
        }
        viewModelScope.launch {
            try {
                repository.switchUser(profile)
            } finally {
                _switchControlState.update { it.copy(isSwitchInFlight = false) }
            }
        }
    }

    fun createUser(
        name: String,
        colorHex: String,
        avatarImageUri: String? = null,
        passKey: String? = null,
        onCreated: ((UserProfile?) -> Unit)? = null
    ) {
        _switchControlState.update { it.copy(isCreatingUser = true, targetUserId = null) }
        viewModelScope.launch {
            var created: UserProfile? = null
            try {
                created = repository.createUser(name, colorHex, avatarImageUri, passKey)
                _switchControlState.update { it.copy(targetUserId = created.id, isCreatingUser = false) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _switchControlState.update { it.copy(isCreatingUser = false) }
                throw e
            } catch (_: Throwable) {
                _switchControlState.update { it.copy(isCreatingUser = false) }
            } finally {
                onCreated?.invoke(created)
            }
        }
    }

    fun updateUser(profile: UserProfile) {
        viewModelScope.launch {
            repository.updateUser(profile)
        }
    }

    fun deleteUser(profile: UserProfile) {
        val deletingActive = profile.id == repository.activeUser.value.id
        if (deletingActive) {
            _switchControlState.update { it.copy(targetUserId = null, isSwitchInFlight = true) }
        }
        viewModelScope.launch {
            try {
                repository.deleteUser(profile)
            } finally {
                if (deletingActive) {
                    val newActiveId = repository.activeUser.value.id
                    _switchControlState.update {
                        it.copy(targetUserId = newActiveId, isSwitchInFlight = false)
                    }
                }
            }
        }
    }

    fun incrementProgress(entry: MediaEntry, andChangeStatusTo: MediaStatus? = null) {
        viewModelScope.launch {
            repository.incrementProgress(entry, andChangeStatusTo)
        }
    }

    fun toggleFavorite(entry: MediaEntry) {
        viewModelScope.launch {
            repository.toggleFavorite(entry)
        }
    }

    fun deleteEntry(entry: MediaEntry) {
        viewModelScope.launch {
            repository.delete(entry)
        }
    }

    suspend fun addRelatedToLibrary(
        item: com.lx.tracklist.data.model.RelatedMediaItem,
        status: MediaStatus,
        context: android.content.Context? = null
    ): Result<Long> {
        return try {
            val id = repository.addRelatedItem(item, status, context, targetUserId = repository.activeUser.value.id)
            if (id <= 0L) {
                Result.failure(IllegalStateException("Could not save entry"))
            } else {
                Result.success(id)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setRefreshDialogOpen(open: Boolean) {
        _filterState.update { it.copy(isRefreshDialogOpen = open) }
    }

    fun cancelSync(context: Context) {
        SyncForegroundService.cancelAllSyncs(context)
    }

    fun startRefresh(context: Context, scope: HomeRefreshScope, forceRefresh: Boolean) {
        val targetEntries = resolveHomeRefreshTargets(uiState.value, scope)

        if (targetEntries.isEmpty()) return

        val grouped = targetEntries.groupBy { SyncRouter.jobFor(it) }
        val jikanIds = grouped[SyncJob.JIKAN].orEmpty().map { it.id }.toSet()
        val tmdbIds = grouped[SyncJob.TMDB].orEmpty().map { it.id }.toSet()
        val bookIds = grouped[SyncJob.BOOKS].orEmpty().map { it.id }.toSet()
        val gameIds = grouped[SyncJob.GAMES].orEmpty().map { it.id }.toSet()
        val musicIds = grouped[SyncJob.MUSIC].orEmpty().map { it.id }.toSet()
        val softwareIds = grouped[SyncJob.SOFTWARE].orEmpty().map { it.id }.toSet()
        val tachiyomiIds = grouped[SyncJob.RESOLVE_IDS].orEmpty().map { it.id }.toSet()

        val user = repository.activeUser.value
        if (tachiyomiIds.isNotEmpty()) {
            TachiyomiResolverManager.startResolution(
                context = context,
                repository = repository,
                targetEntryIds = tachiyomiIds,
                targetProfileId = user.id,
                targetProfileName = user.name
            )
        }
        if (jikanIds.isNotEmpty()) {
            JikanSyncManager.startSync(
                context = context,
                repository = repository,
                forceRefresh = forceRefresh,
                targetEntryIds = jikanIds,
                targetProfileId = user.id,
                targetProfileName = user.name
            )
        }
        if (tmdbIds.isNotEmpty()) {
            TmdbSyncManager.startSync(
                context = context,
                repository = repository,
                forceRefresh = forceRefresh,
                targetEntryIds = tmdbIds,
                targetProfileId = user.id,
                targetProfileName = user.name
            )
        }
        if (bookIds.isNotEmpty()) {
            BookSyncManager.startSync(
                context = context,
                repository = repository,
                forceRefresh = forceRefresh,
                targetEntryIds = bookIds,
                targetProfileId = user.id,
                targetProfileName = user.name
            )
        }
        if (gameIds.isNotEmpty()) {
            GameSyncManager.syncLibrary(
                context = context,
                repository = repository,
                profileId = user.id,
                profileName = user.name,
                forceRefresh = forceRefresh,
                targetEntryIds = gameIds
            )
        }
        if (musicIds.isNotEmpty()) {
            MusicSyncManager.syncLibrary(
                context = context,
                repository = repository,
                profileId = user.id,
                profileName = user.name,
                forceRefresh = forceRefresh,
                targetEntryIds = musicIds
            )
        }
        if (softwareIds.isNotEmpty()) {
            SoftwareSyncManager.syncLibrary(
                context = context,
                repository = repository,
                profileId = user.id,
                profileName = user.name,
                forceRefresh = forceRefresh,
                targetEntryIds = softwareIds
            )
        }
    }
}

/**
 * Applies the Home search box [query] to [entries] using the Library search rule
 * ([MediaEntry.matchesSearchQuery]) plus the entry's subcategory name.
 */
internal fun filterHomeEntriesByQuery(entries: List<MediaEntry>, query: String): List<MediaEntry> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return entries
    return entries.filter {
        it.matchesSearchQuery(trimmed) ||
            (it.subCategory?.contains(trimmed, ignoreCase = true) == true)
    }
}

/**
 * Entries a Home refresh of [scope] targets. The ongoing (Airing / Publishing) option is
 * scoped to the current tab or subcategory ([HomeUiState.entries]), not the whole category.
 */
internal fun resolveHomeRefreshTargets(state: HomeUiState, scope: HomeRefreshScope): List<MediaEntry> =
    when (scope) {
        HomeRefreshScope.CURRENT_VIEW -> state.entries
        HomeRefreshScope.AIRING_ONLY -> state.entries.filter { it.isAiring }
        HomeRefreshScope.CURRENT_CATEGORY -> state.categoryEntries
        HomeRefreshScope.ALL_CATEGORIES -> state.allUserEntries
    }

/**
 * Combines saved DB subcategories with entry-derived subcategory tabs for [activeKey].
 * Derived tabs always use `createdAt = 0L` so reactive entry updates do not recreate pager pages.
 */
internal fun resolveHomeSubCategories(
    userId: Long,
    activeKey: String,
    dbSubCategories: List<SubCategory>,
    categoryEntries: List<MediaEntry>
): List<SubCategory> {
    val subCatsForActive = dbSubCategories
        .filter { it.categoryKey.equals(activeKey, ignoreCase = true) }
        .toMutableList()
    val existingNames = subCatsForActive.map { it.name.trim().lowercase() }.toSet()

    categoryEntries.mapNotNull { it.subCategory?.trim() }
        .filter { it.isNotBlank() && !existingNames.contains(it.lowercase()) }
        .distinctBy { it.lowercase() }
        .forEach { newName ->
            subCatsForActive.add(
                SubCategory(
                    userId = userId,
                    categoryKey = activeKey,
                    name = newName,
                    createdAt = 0L
                )
            )
        }
    return subCatsForActive
}

class HomeViewModelFactory(private val repository: MediaRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return HomeViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
