package com.lx.tracklist.data.repository

import android.content.Context
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.lx.tracklist.data.local.CustomCategoryDao
import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.local.PlaceholderCovers
import com.lx.tracklist.data.local.StatusCount
import com.lx.tracklist.data.local.SubCategoryDao
import com.lx.tracklist.data.local.UserProfileDao
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.MetadataMergeRules
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.model.RelatedMediaItem
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.TitleMatch
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.data.model.validateCustomCategoryName
import com.lx.tracklist.data.remote.BookMetadataManager
import com.lx.tracklist.data.remote.GameMetadataManager
import com.lx.tracklist.data.remote.GoogleBooksApiClient
import com.lx.tracklist.data.remote.ITunesApiClient
import com.lx.tracklist.data.remote.JikanApiClient
import com.lx.tracklist.data.remote.JikanMediaDetails
import com.lx.tracklist.data.remote.KitsuApiClient
import com.lx.tracklist.data.remote.MalWorkKind
import com.lx.tracklist.data.remote.MangaDexApiClient
import com.lx.tracklist.data.remote.MusicMetadataManager
import com.lx.tracklist.data.remote.OpenLibraryApiClient
import com.lx.tracklist.data.remote.SyncJobReadiness
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

enum class ConflictStrategy {
    SKIP,
    OVERWRITE,
    MERGE
}

/**
 * Returns IDs of Software entries needing hour fill when batch-updating to Completed, else empty.
 */
internal fun softwareIdsNeedingHourFill(entries: List<MediaEntry>, status: MediaStatus): List<Long> =
    if (status == MediaStatus.COMPLETED) {
        entries.filter { it.mediaType == MediaType.SOFTWARE }.map { it.id }
    } else {
        emptyList()
    }

data class DuplicateMergePair(
    val primary: MediaEntry,
    val duplicate: MediaEntry
)

/**
 * Atomically pairs [userId] with the Room-backed collections scoped to that profile so
 * ViewModels never observe a newly switched active user together with stale entries or
 * categories from the previous profile.
 */
data class UserMediaSnapshot(
    val userId: Long,
    val entries: List<MediaEntry>,
    val customCategories: List<CustomCategory>,
    val subCategories: List<SubCategory>
)

class MediaRepository(
    private val dao: MediaEntryDao,
    private val userProfileDao: UserProfileDao? = null,
    private val customCategoryDao: CustomCategoryDao? = null,
    private val subCategoryDao: SubCategoryDao? = null,
    private val context: Context? = null,
    private val database: RoomDatabase? = null
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context?.getSharedPreferences("lx_user_prefs", Context.MODE_PRIVATE)

    private val defaultUser = UserProfile(id = 1L, name = "Main Profile", avatarColorHex = "#A7EF60", isDefault = true)
    private val savedInitialUserId = prefs?.getLong("active_user_id", 1L) ?: 1L
    private val _activeUser = MutableStateFlow(
        if (savedInitialUserId != 1L) UserProfile(id = savedInitialUserId, name = "Profile $savedInitialUserId", avatarColorHex = "#A7EF60") else defaultUser
    )
    val activeUser: StateFlow<UserProfile> = _activeUser.asStateFlow()

    private val _isUserInitialized = MutableStateFlow(false)
    val isUserInitialized: StateFlow<Boolean> = _isUserInitialized.asStateFlow()

    private val _isSwipeToSwitchTabsEnabled = MutableStateFlow(
        prefs?.getBoolean("swipe_to_switch_tabs_$savedInitialUserId", prefs?.getBoolean("swipe_to_switch_tabs", true) ?: true) ?: true
    )
    val isSwipeToSwitchTabsEnabled: StateFlow<Boolean> = _isSwipeToSwitchTabsEnabled.asStateFlow()

    fun setSwipeToSwitchTabsEnabled(enabled: Boolean) {
        _isSwipeToSwitchTabsEnabled.value = enabled
        val userId = _activeUser.value.id
        prefs?.edit()?.putBoolean("swipe_to_switch_tabs_$userId", enabled)?.apply()
    }

    private val _isTachiyomiImportAsFavorites = MutableStateFlow(
        prefs?.getBoolean("tachiyomi_import_as_favorites_$savedInitialUserId", prefs?.getBoolean("tachiyomi_import_as_favorites", false) ?: false) ?: false
    )
    val isTachiyomiImportAsFavorites: StateFlow<Boolean> = _isTachiyomiImportAsFavorites.asStateFlow()

    fun setTachiyomiImportAsFavorites(enabled: Boolean) {
        _isTachiyomiImportAsFavorites.value = enabled
        val userId = _activeUser.value.id
        prefs?.edit()?.putBoolean("tachiyomi_import_as_favorites_$userId", enabled)?.apply()
    }

    fun getConflictStrategy(userId: Long? = null): ConflictStrategy {
        val targetUserId = userId ?: _activeUser.value.id
        val savedName = prefs?.getString("conflict_strategy_$targetUserId", null)
            ?: prefs?.getString("conflict_strategy", ConflictStrategy.MERGE.name)
            ?: ConflictStrategy.MERGE.name
        return try {
            ConflictStrategy.valueOf(savedName)
        } catch (_: Exception) {
            ConflictStrategy.MERGE
        }
    }

    fun setConflictStrategy(strategy: ConflictStrategy, userId: Long? = null) {
        val targetUserId = userId ?: _activeUser.value.id
        prefs?.edit()?.putString("conflict_strategy_$targetUserId", strategy.name)?.apply()
    }

    init {
        initUserProfile()
    }

    private fun initUserProfile() {
        if (userProfileDao != null) {
            repoScope.launch {
                try {
                    val count = userProfileDao.getCount()
                    if (count == 0) {
                        userProfileDao.insert(defaultUser)
                    }
                    val savedUserId = prefs?.getLong("active_user_id", 1L) ?: 1L
                    val profile = userProfileDao.getProfileById(savedUserId)
                        ?: userProfileDao.getAllProfilesSync().firstOrNull()
                        ?: defaultUser
                    _activeUser.value = profile
                    context?.let { com.lx.tracklist.ui.theme.ThemeManager.loadForProfile(profile.id, it) }
                    _isSwipeToSwitchTabsEnabled.value = prefs?.getBoolean("swipe_to_switch_tabs_${profile.id}", true) ?: true
                    _isTachiyomiImportAsFavorites.value = prefs?.getBoolean("tachiyomi_import_as_favorites_${profile.id}", false) ?: false
                    dao.sanitizeZeroUserIds(defaultUser.id)
                } catch (_: Exception) {
                } finally {
                    _isUserInitialized.value = true
                }
            }
        } else {
            _isUserInitialized.value = true
        }
    }

    val allUsers: Flow<List<UserProfile>>
        get() = userProfileDao?.getAllProfiles() ?: emptyFlow()

    suspend fun getAllUsersSync(): List<UserProfile> = userProfileDao?.getAllProfilesSync() ?: emptyList()

    suspend fun switchUser(profile: UserProfile) {
        // Cancel any running background sync for the previous profile so jobs don't cross over
        try {
            com.lx.tracklist.data.remote.JikanSyncManager.cancelSync(context)
            com.lx.tracklist.data.remote.TmdbSyncManager.cancelSync(context)
            com.lx.tracklist.data.remote.BookSyncManager.cancelSync(context)
            com.lx.tracklist.data.remote.GameSyncManager.cancelSync(context)
            com.lx.tracklist.data.remote.MusicSyncManager.cancelSync(context)
            com.lx.tracklist.data.remote.SoftwareSyncManager.cancelSync(context)
            com.lx.tracklist.data.remote.TachiyomiResolverManager.cancelResolution(context)
            com.lx.tracklist.data.remote.mal.MalSyncManager.cancelSync(context)
        } catch (_: Exception) {}

        _activeUser.value = profile
        prefs?.edit()?.putLong("active_user_id", profile.id)?.apply()
        _isSwipeToSwitchTabsEnabled.value = prefs?.getBoolean("swipe_to_switch_tabs_${profile.id}", true) ?: true
        _isTachiyomiImportAsFavorites.value = prefs?.getBoolean("tachiyomi_import_as_favorites_${profile.id}", false) ?: false
        context?.let { com.lx.tracklist.ui.theme.ThemeManager.loadForProfile(profile.id, it) }
    }

    suspend fun createUser(
        name: String,
        avatarColorHex: String = "#A7EF60",
        avatarImageUri: String? = null,
        passKey: String? = null
    ): UserProfile {
        val newProfile = UserProfile(
            name = name.trim().ifBlank { "User" },
            avatarColorHex = avatarColorHex,
            avatarImageUri = avatarImageUri,
            isDefault = false,
            passKey = passKey?.trim()?.takeIf { it.length == 4 && it.all { ch -> ch.isDigit() } },
            // A new profile goes to the end of the user's order.
            sortOrder = (userProfileDao?.getMaxSortOrder() ?: 0) + 1
        )
        val id = userProfileDao?.insert(newProfile) ?: 1L
        val saved = newProfile.copy(id = id)
        switchUser(saved)
        return saved
    }

    suspend fun updatePassKey(profileId: Long, newPassKey: String?) {
        val profile = userProfileDao?.getProfileById(profileId) ?: return
        val sanitized = newPassKey?.trim()?.takeIf { it.length == 4 && it.all { ch -> ch.isDigit() } }
        val updated = profile.copy(passKey = sanitized)
        userProfileDao?.update(updated)
        if (_activeUser.value.id == profileId) {
            _activeUser.value = updated
        }
    }

    suspend fun deleteUser(profile: UserProfile) {
        if (userProfileDao == null) return
        val all = userProfileDao.getAllProfilesSync()
        if (all.size <= 1) return // Do not delete only user

        // Delete user's media entries and external tracking credentials
        dao.deleteAllByUser(profile.id)
        prefs?.edit()?.remove("conflict_strategy_${profile.id}")?.apply()
        try {
            context?.let { ctx ->
                com.lx.tracklist.data.remote.mal.MalTokenStore(ctx).clear(profile.id)
                com.lx.tracklist.ui.theme.ThemeManager.deleteForProfile(profile.id, ctx)
                com.lx.tracklist.data.backup.AutoBackupManager.removeProfile(ctx, profile.id)
            }
        } catch (_: Exception) {}
        userProfileDao.delete(profile)

        val remaining = userProfileDao.getAllProfilesSync()
        if (_activeUser.value.id == profile.id && remaining.isNotEmpty()) {
            switchUser(remaining.first())
        }
    }

    suspend fun updateUser(profile: UserProfile) {
        // Only reorderUsers moves a profile: callers may hold a copy from before a reorder.
        val stored = userProfileDao?.getProfileById(profile.id)
        val updated = if (stored != null) profile.copy(sortOrder = stored.sortOrder) else profile
        userProfileDao?.update(updated)
        if (_activeUser.value.id == profile.id) {
            _activeUser.value = updated
        }
    }

    /** Saves [orderedIds] as the profile order (Switch Profile sheet), first id first. */
    suspend fun reorderUsers(orderedIds: List<Long>) {
        val profileDao = userProfileDao ?: return
        suspend fun writeOrder() {
            orderedIds.forEachIndexed { index, id -> profileDao.updateSortOrder(id, index) }
        }
        val db = database
        if (db != null) {
            db.withTransaction { writeOrder() }
        } else {
            writeOrder()
        }
        profileDao.getProfileById(_activeUser.value.id)?.let { _activeUser.value = it }
    }

    suspend fun updateProfileStartupDefaults(
        profileId: Long,
        defaultMediaType: MediaType?,
        defaultCustomCategory: String?,
        defaultSubCategory: String?,
        defaultStatus: MediaStatus?
    ) {
        val profile = userProfileDao?.getProfileById(profileId) ?: return
        val updated = profile.copy(
            defaultMediaType = defaultMediaType,
            defaultCustomCategory = defaultCustomCategory,
            defaultSubCategory = defaultSubCategory,
            defaultStatus = defaultStatus
        )
        updateUser(updated)
    }

    // Custom Categories - Reactive to activeUser
    @OptIn(ExperimentalCoroutinesApi::class)
    val customCategories: Flow<List<CustomCategory>>
        get() = if (customCategoryDao != null) {
            _activeUser.flatMapLatest { user -> customCategoryDao.getAllCategories(user.id) }
        } else emptyFlow()

    suspend fun getCustomCategoriesSync(userId: Long = _activeUser.value.id): List<CustomCategory> =
        customCategoryDao?.getAllCategoriesSync(userId) ?: emptyList()

    suspend fun getAllSubCategoriesSync(userId: Long = _activeUser.value.id): List<SubCategory> =
        subCategoryDao?.getAllSubCategoriesSync(userId) ?: emptyList()

    suspend fun addCustomCategory(
        name: String,
        mediaType: MediaType? = null,
        isWatchType: Boolean = false,
        trackingUnit: TrackingUnit = TrackingUnit.CHAPTERS,
        colorHex: String = "#A7EF60",
        userId: Long? = null
    ): Long {
        val targetUserId = userId ?: _activeUser.value.id
        val cat = CustomCategory(
            userId = targetUserId,
            name = name.trim(),
            mediaType = mediaType,
            isWatchType = isWatchType,
            trackingUnit = trackingUnit,
            colorHex = colorHex
        )
        return customCategoryDao?.insert(cat) ?: 0L
    }

    suspend fun updateCustomCategory(category: CustomCategory) {
        val existingOtherNames = customCategoryDao
            ?.getAllCategoriesSync(category.userId)
            ?.filter { it.id != category.id }
            ?.map { it.name }
            .orEmpty()
        if (validateCustomCategoryName(category.name, existingOtherNames) != null) return
        customCategoryDao?.update(category.copy(name = category.name.trim()))
    }

    suspend fun countEntriesInCustomCategory(name: String, userId: Long? = null): Int {
        val targetUserId = userId ?: _activeUser.value.id
        return dao.countByCustomCategory(targetUserId, name)
    }

    suspend fun clearCustomCategory(name: String, userId: Long? = null) {
        val targetUserId = userId ?: _activeUser.value.id
        dao.clearCustomCategory(targetUserId, name, System.currentTimeMillis())
    }

    suspend fun deleteCustomCategory(category: CustomCategory, deleteEntries: Boolean = false) {
        val targetUserId = if (category.userId > 0L) category.userId else _activeUser.value.id
        if (deleteEntries) {
            dao.deleteByCustomCategory(targetUserId, category.name)
        } else {
            clearCustomCategory(category.name, targetUserId)
        }
        subCategoryDao?.deleteByCategoryKey(targetUserId, category.name)
        customCategoryDao?.delete(category)
    }

    // Sub Categories (specific to a category) - Reactive to activeUser
    @OptIn(ExperimentalCoroutinesApi::class)
    fun getSubCategories(categoryKey: String): Flow<List<SubCategory>> {
        return if (subCategoryDao != null) {
            _activeUser.flatMapLatest { user -> subCategoryDao.getSubCategoriesByCategory(user.id, categoryKey) }
        } else emptyFlow()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val allSubCategories: Flow<List<SubCategory>>
        get() = if (subCategoryDao != null) {
            _activeUser.flatMapLatest { user -> subCategoryDao.getAllSubCategories(user.id) }
        } else emptyFlow()

    suspend fun ensureSubCategory(categoryKey: String, name: String, userId: Long? = null) {
        val trimmedName = name.trim()
        val trimmedKey = categoryKey.trim()
        if (trimmedName.isBlank() || trimmedKey.isBlank()) return
        val dao = subCategoryDao ?: return
        val targetUserId = userId ?: _activeUser.value.id
        if (dao.getSubCategory(targetUserId, trimmedKey, trimmedName) == null) {
            dao.insert(
                SubCategory(
                    userId = targetUserId,
                    categoryKey = trimmedKey,
                    name = trimmedName
                )
            )
        }
    }

    suspend fun addSubCategory(categoryKey: String, name: String, colorHex: String = "#A7EF60", userId: Long? = null) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val targetUserId = userId ?: _activeUser.value.id
        subCategoryDao?.insert(
            SubCategory(
                userId = targetUserId,
                categoryKey = categoryKey,
                name = trimmed,
                colorHex = colorHex
            )
        )
    }

    suspend fun deleteSubCategory(subCategory: SubCategory) {
        subCategoryDao?.delete(subCategory)
    }

    suspend fun deleteSubCategoryByName(
        categoryKey: String,
        name: String,
        userId: Long? = null,
        clearFromEntries: Boolean = false
    ) {
        val targetUserId = userId ?: _activeUser.value.id
        subCategoryDao?.deleteByName(targetUserId, categoryKey, name)
        if (clearFromEntries) {
            val now = System.currentTimeMillis()
            val matchingCustom = customCategoryDao?.getCategoryByName(targetUserId, categoryKey)
            val builtInType = if (matchingCustom == null) {
                MediaType.entries.firstOrNull { it.name.equals(categoryKey, ignoreCase = true) }
            } else {
                null
            }
            if (builtInType != null) {
                dao.clearSubCategoryForBuiltIn(targetUserId, builtInType, name, now)
            } else {
                dao.clearSubCategoryForCustom(targetUserId, categoryKey, name, now)
            }
        }
    }

    // Media Entries Queries - Reactive to activeUser
    @OptIn(ExperimentalCoroutinesApi::class)
    fun activeUserMediaSnapshot(): Flow<UserMediaSnapshot> {
        if (userProfileDao == null) {
            return _activeUser.flatMapLatest { user ->
                val entriesFlow = dao.getAllEntries().onStart { emit(emptyList()) }
                val customFlow = (customCategoryDao?.getAllCategories(user.id) ?: flowOf(emptyList()))
                    .onStart { emit(emptyList()) }
                val subFlow = (subCategoryDao?.getAllSubCategories(user.id) ?: flowOf(emptyList()))
                    .onStart { emit(emptyList()) }
                combine(entriesFlow, customFlow, subFlow) { entries, customCats, subCats ->
                    UserMediaSnapshot(
                        userId = user.id,
                        entries = entries,
                        customCategories = customCats,
                        subCategories = subCats
                    )
                }
            }
        }
        return _activeUser.flatMapLatest { user ->
            combine(
                dao.getAllEntriesByUser(user.id),
                customCategoryDao?.getAllCategories(user.id) ?: flowOf(emptyList()),
                subCategoryDao?.getAllSubCategories(user.id) ?: flowOf(emptyList())
            ) { entries, customCats, subCats ->
                UserMediaSnapshot(
                    userId = user.id,
                    entries = entries,
                    customCategories = customCats,
                    subCategories = subCats
                )
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllEntries(): Flow<List<MediaEntry>> {
        return if (userProfileDao != null) {
            _activeUser.flatMapLatest { user -> dao.getAllEntriesByUser(user.id) }
        } else {
            dao.getAllEntries()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getEntriesByCategory(mediaType: MediaType): Flow<List<MediaEntry>> {
        return if (userProfileDao != null) {
            _activeUser.flatMapLatest { user -> dao.getEntriesByUserAndCategory(user.id, mediaType) }
        } else {
            dao.getEntriesByCategory(mediaType)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getEntriesByCategoryAndStatus(mediaType: MediaType, status: MediaStatus): Flow<List<MediaEntry>> {
        return if (userProfileDao != null) {
            _activeUser.flatMapLatest { user -> dao.getEntriesByUserAndCategoryAndStatus(user.id, mediaType, status) }
        } else {
            dao.getEntriesByCategoryAndStatus(mediaType, status)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getFavorites(): Flow<List<MediaEntry>> {
        return if (userProfileDao != null) {
            _activeUser.flatMapLatest { user -> dao.getFavoritesByUser(user.id) }
        } else {
            dao.getFavorites()
        }
    }

    fun getEntryById(id: Long): Flow<MediaEntry?> = dao.getEntryById(id)

    suspend fun getEntryByIdSync(id: Long): MediaEntry? = dao.getEntryByIdSync(id)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun searchEntries(query: String): Flow<List<MediaEntry>> {
        return if (userProfileDao != null) {
            _activeUser.flatMapLatest { user -> dao.searchEntriesByUser(user.id, query) }
        } else {
            dao.searchEntries(query)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getStatusCountsByCategory(mediaType: MediaType): Flow<List<StatusCount>> {
        return if (userProfileDao != null) {
            _activeUser.flatMapLatest { user -> dao.getStatusCountsByUserAndCategory(user.id, mediaType) }
        } else {
            dao.getStatusCountsByCategory(mediaType)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getTotalCountByCategory(mediaType: MediaType): Flow<Int> {
        return if (userProfileDao != null) {
            _activeUser.flatMapLatest { user -> dao.getTotalCountByUserAndCategory(user.id, mediaType) }
        } else {
            dao.getTotalCountByCategory(mediaType)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getTotalCount(): Flow<Int> {
        return if (userProfileDao != null) {
            _activeUser.flatMapLatest { user -> dao.getTotalCountByUser(user.id) }
        } else {
            dao.getTotalCount()
        }
    }

    suspend fun insert(entry: MediaEntry): Long {
        val entryWithUser = if (entry.userId <= 0L) {
            entry.copy(userId = _activeUser.value.id)
        } else {
            entry
        }
        val id = dao.insert(entryWithUser)
        context?.let { ctx ->
            com.lx.tracklist.data.remote.mal.MalSyncManager.pushUpdateInBackground(ctx, entryWithUser.copy(id = id))
        }
        return id
    }

    internal var dispatchMalPush: (MediaEntry) -> Unit = { updated ->
        context?.let { ctx ->
            com.lx.tracklist.data.remote.mal.MalSyncManager.pushUpdateInBackground(ctx, updated)
        }
    }

    /**
     * Persists a metadata refresh (e.g. background sync, ID resolution, detail refresh) without
     * triggering a MAL push. When the refreshed data matches the stored row (ignoring sync
     * housekeeping timestamps), the stored [MediaEntry.updatedAt] is kept so the entry does not
     * jump to the top of "Recently updated" without a real change.
     *
     * Always keeps the stored [MediaEntry.isCoverLocked] flag. When locked and a non-blank cover
     * is already stored, the cover image is kept unless [allowCoverChange] is true.
     *
     * @return true when at least one metadata field changed.
     */
    suspend fun updateMetadataOnly(entry: MediaEntry, allowCoverChange: Boolean = false): Boolean {
        val existing = dao.getEntryByIdSync(entry.id)
        val withUser = if (entry.userId <= 0L) {
            entry.copy(userId = existing?.userId ?: _activeUser.value.id)
        } else {
            entry
        }
        val guarded = if (existing != null) {
            val keepLockedCover = !allowCoverChange &&
                existing.isCoverLocked &&
                !existing.coverImageUri.isNullOrBlank()
            withUser.copy(
                isCoverLocked = existing.isCoverLocked,
                coverImageUri = if (keepLockedCover) existing.coverImageUri else withUser.coverImageUri
            )
        } else {
            withUser
        }
        val changed = existing == null || SyncJobReadiness.hasMetadataChanges(existing, guarded)
        val effectiveEntry = if (existing != null && !changed) guarded.copy(updatedAt = existing.updatedAt) else guarded
        if (effectiveEntry != existing) {
            dao.update(effectiveEntry)
        }
        return changed
    }

    suspend fun update(entry: MediaEntry) {
        val previous = dao.getEntryByIdSync(entry.id)
        val effectiveEntry = if (entry.userId <= 0L) {
            entry.copy(userId = previous?.userId ?: _activeUser.value.id)
        } else {
            entry
        }
        dao.update(effectiveEntry)
        if (hasTrackedUserFieldChanges(previous, effectiveEntry)) {
            dispatchMalPush(effectiveEntry)
        }
    }

    suspend fun delete(entry: MediaEntry) {
        val userId = if (entry.userId > 0L) entry.userId else _activeUser.value.id
        dao.deleteByIdAndUser(entry.id, userId)
    }

    suspend fun deleteById(id: Long) = dao.deleteByIdAndUser(id, _activeUser.value.id)

    suspend fun deleteEntries(ids: List<Long>) {
        if (ids.isEmpty()) return
        dao.deleteEntriesByIdsAndUser(_activeUser.value.id, ids)
    }

    suspend fun batchUpdateCategory(ids: List<Long>, mediaType: MediaType, customCategory: String?) {
        if (ids.isEmpty()) return
        dao.updateCategoryForIdsAndUser(_activeUser.value.id, ids, mediaType, customCategory, System.currentTimeMillis())
    }

    suspend fun batchUpdateSubCategory(ids: List<Long>, subCategory: String?) {
        if (ids.isEmpty()) return
        dao.updateSubCategoryForIdsAndUser(_activeUser.value.id, ids, subCategory, System.currentTimeMillis())
    }

    suspend fun batchUpdateStatus(ids: List<Long>, status: MediaStatus) {
        if (ids.isEmpty()) return
        val userId = _activeUser.value.id
        val now = System.currentTimeMillis()
        if (status == MediaStatus.COMPLETED) {
            suspend fun runBatch() {
                val entries = dao.getEntriesByIdsTypeAndUser(userId, ids, MediaType.SOFTWARE)
                val softwareIds = softwareIdsNeedingHourFill(entries, status).toSet()
                entries.filter { it.id in softwareIds }.forEach { entry ->
                    dao.update(
                        entry.withSoftwareCompletedHours().copy(
                            status = MediaStatus.COMPLETED,
                            finishDate = entry.finishDate ?: now,
                            updatedAt = now
                        )
                    )
                }
                val otherIds = ids.filterNot { it in softwareIds }
                if (otherIds.isNotEmpty()) {
                    dao.updateStatusForIdsAndUser(userId, otherIds, status, now)
                }
            }
            val db = database
            if (db != null) {
                db.withTransaction { runBatch() }
            } else {
                runBatch()
            }
            return
        }
        dao.updateStatusForIdsAndUser(userId, ids, status, now)
    }

    suspend fun batchUpdateFavorite(ids: List<Long>, isFavorite: Boolean) {
        if (ids.isEmpty()) return
        dao.updateFavoriteForIdsAndUser(_activeUser.value.id, ids, isFavorite, System.currentTimeMillis())
    }

    suspend fun toggleFavorite(entry: MediaEntry) {
        dao.update(entry.copy(isFavorite = !entry.isFavorite, updatedAt = System.currentTimeMillis()))
    }

    suspend fun batchUpdateExternalTracking(
        ids: List<Long>,
        isExternallyTracked: Boolean
    ): com.lx.tracklist.data.remote.mal.MalSyncManager.BatchExternalTrackingPartition {
        if (ids.isEmpty()) {
            return com.lx.tracklist.data.remote.mal.MalSyncManager.BatchExternalTrackingPartition(
                eligibleIds = emptyList(),
                skippedCount = 0
            )
        }
        val userId = _activeUser.value.id
        val selectedEntries = ids.mapNotNull { id -> dao.getEntryByIdAndUserSync(id, userId) }
        val partition = com.lx.tracklist.data.remote.mal.MalSyncManager.partitionBatchExternalTracking(
            entries = selectedEntries,
            enable = isExternallyTracked
        )
        if (partition.eligibleIds.isNotEmpty()) {
            dao.updateExternalTrackingForIdsAndUser(
                userId,
                partition.eligibleIds,
                isExternallyTracked,
                System.currentTimeMillis()
            )
        }
        if (isExternallyTracked && partition.eligibleIds.isNotEmpty()) {
            context?.let { ctx ->
                partition.eligibleIds.forEach { id ->
                    val entry = dao.getEntryByIdSync(id)
                    if (entry != null && entry.isExternallyTracked) {
                        com.lx.tracklist.data.remote.mal.MalSyncManager.pushUpdateInBackground(ctx, entry)
                    }
                }
            }
        }
        return partition
    }

    suspend fun setExternalTracking(entry: MediaEntry, isExternallyTracked: Boolean): MediaEntry {
        val effectiveEntry = if (entry.userId <= 0L) {
            val existing = dao.getEntryByIdSync(entry.id)
            entry.copy(userId = existing?.userId ?: _activeUser.value.id)
        } else {
            entry
        }
        val updated = effectiveEntry.copy(isExternallyTracked = isExternallyTracked, updatedAt = System.currentTimeMillis())
        dao.update(updated)
        if (isExternallyTracked) {
            context?.let { ctx ->
                com.lx.tracklist.data.remote.mal.MalSyncManager.pushUpdateInBackground(ctx, updated)
            }
        }
        return updated
    }

    suspend fun incrementProgress(entry: MediaEntry, andChangeStatusTo: MediaStatus? = null): MediaEntry {
        val resolvedEntry = if (entry.userId <= 0L) {
            val existing = dao.getEntryByIdSync(entry.id)
            entry.copy(userId = existing?.userId ?: _activeUser.value.id)
        } else {
            entry
        }
        val effectiveEntry = if (andChangeStatusTo != null) {
            val now = System.currentTimeMillis()
            val todayStart = com.lx.tracklist.util.DateFormats.localTodayAsUtcDateMillis()
            resolvedEntry.copy(
                status = andChangeStatusTo,
                startDate = if (andChangeStatusTo == MediaStatus.WATCHING && resolvedEntry.startDate == null) todayStart else resolvedEntry.startDate,
                updatedAt = now
            )
        } else {
            resolvedEntry
        }
        val updated = effectiveEntry.incrementProgress()
        dao.update(updated)
        context?.let { ctx ->
            com.lx.tracklist.data.remote.mal.MalSyncManager.pushUpdateInBackground(ctx, updated)
        }
        return updated
    }

    suspend fun importEntries(
        entries: List<MediaEntry>,
        strategy: ConflictStrategy,
        targetUserId: Long = _activeUser.value.id,
        isAuthoritativePull: Boolean = false,
        importedCustomCategories: List<CustomCategory> = emptyList(),
        importedSubCategories: List<SubCategory> = emptyList()
    ): Pair<Int, Int> { // Returns Pair(insertedCount, updatedCount)
        val runImport: suspend () -> Pair<Int, Int> = {
            var inserted = 0
            var updated = 0

        // Restore explicitly exported custom categories with their base mediaType, unit, and color
        if (customCategoryDao != null && importedCustomCategories.isNotEmpty()) {
            val existingCategories = customCategoryDao.getAllCategoriesSync(targetUserId).toMutableList()
            for (importedCat in importedCustomCategories) {
                val cleanName = importedCat.name.trim()
                if (cleanName.isBlank()) continue
                val existingCat = existingCategories.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
                if (existingCat == null) {
                    val insertedCat = importedCat.copy(
                        id = 0L,
                        userId = targetUserId,
                        name = cleanName,
                        colorHex = importedCat.colorHex.takeIf { it.isNotBlank() } ?: "#A7EF60"
                    )
                    val newId = customCategoryDao.insert(insertedCat)
                    existingCategories.add(insertedCat.copy(id = newId))
                } else if (strategy == ConflictStrategy.OVERWRITE || existingCat.mediaType == null) {
                    val updatedCat = existingCat.copy(
                        mediaType = importedCat.mediaType ?: existingCat.mediaType,
                        isWatchType = importedCat.isWatchType,
                        trackingUnit = importedCat.trackingUnit,
                        colorHex = importedCat.colorHex.takeIf { it.isNotBlank() } ?: existingCat.colorHex
                    )
                    customCategoryDao.update(updatedCat)
                    existingCategories.removeAll { it.id == existingCat.id }
                    existingCategories.add(updatedCat)
                }
            }
        }

        // Restore explicitly exported subcategories with their colors
        if (subCategoryDao != null && importedSubCategories.isNotEmpty()) {
            for (importedSub in importedSubCategories) {
                val cleanKey = importedSub.categoryKey.trim()
                val cleanName = importedSub.name.trim()
                if (cleanKey.isBlank() || cleanName.isBlank()) continue
                if (subCategoryDao.getSubCategory(targetUserId, cleanKey, cleanName) == null) {
                    subCategoryDao.insert(
                        importedSub.copy(
                            id = 0L,
                            userId = targetUserId,
                            categoryKey = cleanKey,
                            name = cleanName,
                            colorHex = importedSub.colorHex.takeIf { it.isNotBlank() } ?: "#A7EF60"
                        )
                    )
                }
            }
        }

        // Auto-create any missing custom categories referenced only by entries
        if (customCategoryDao != null) {
            val uniqueCustomCats = entries.mapNotNull { it.customCategory?.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            for (catName in uniqueCustomCats) {
                val sample = entries.firstOrNull { it.customCategory?.trim().equals(catName, ignoreCase = true) }
                val targetType = sample?.mediaType ?: MediaType.MANGA
                val existing = customCategoryDao.getCategoryByName(targetUserId, catName)
                if (existing == null) {
                    val isWatch = sample?.let {
                        it.mediaType == MediaType.ANIME || it.mediaType == MediaType.SHOW || it.mediaType == MediaType.MOVIE
                    } ?: false
                    val unit = sample?.trackingUnit ?: TrackingUnit.CHAPTERS
                    customCategoryDao.insert(
                        CustomCategory(
                            userId = targetUserId,
                            name = catName,
                            mediaType = targetType,
                            isWatchType = isWatch,
                            trackingUnit = unit
                        )
                    )
                } else if (existing.mediaType == null) {
                    customCategoryDao.update(existing.copy(mediaType = targetType))
                }
            }
        }

        // Auto-create any missing sub categories
        for (rawEntry in entries) {
            val subCat = rawEntry.subCategory?.trim()
            if (!subCat.isNullOrBlank()) {
                val catKey = if (!rawEntry.customCategory.isNullOrBlank()) {
                    rawEntry.customCategory.trim()
                } else {
                    rawEntry.mediaType.name
                }
                ensureSubCategory(catKey, subCat, targetUserId)
            }
        }

        val userEntries = dao.getAllEntriesByUserSync(targetUserId).toMutableList()

        for (rawEntry in entries) {
            val entry = rawEntry.copy(userId = targetUserId)
            val existing = findExistingEntry(targetUserId, entry, userEntries)

            if (existing == null) {
                val newId = dao.insert(entry.copy(id = 0L, userId = targetUserId))
                val insertedEntry = entry.copy(id = newId, userId = targetUserId)
                userEntries.add(insertedEntry)
                inserted++
            } else {
                when (strategy) {
                    ConflictStrategy.SKIP -> {
                        // Do nothing
                    }
                    ConflictStrategy.OVERWRITE -> {
                        val preserveLockedCover = isAuthoritativePull && existing.isCoverLocked
                        val overwritten = entry.copy(
                            id = existing.id,
                            userId = targetUserId,
                            coverImageUri = if (preserveLockedCover && !existing.coverImageUri.isNullOrBlank()) {
                                existing.coverImageUri
                            } else {
                                entry.coverImageUri
                            },
                            isCoverLocked = if (isAuthoritativePull) existing.isCoverLocked else entry.isCoverLocked,
                            updatedAt = System.currentTimeMillis()
                        )
                        dao.update(overwritten)
                        userEntries.removeAll { it.id == existing.id }
                        userEntries.add(overwritten)
                        updated++
                    }
                    ConflictStrategy.MERGE -> {
                        val merged = mergeEntries(
                            existing = existing,
                            imported = entry,
                            authoritativeUserFields = isAuthoritativePull,
                            reopenUnfinishedCompleted = true
                        ).copy(id = existing.id, userId = targetUserId)
                        dao.update(merged)
                        userEntries.removeAll { it.id == existing.id }
                        userEntries.add(merged)
                        updated++
                    }
                    }
                }
            }

            Pair(inserted, updated)
        }

        val db = database
        return if (db != null) {
            db.withTransaction { runImport() }
        } else {
            runImport()
        }
    }

    suspend fun findExistingEntry(
        targetUserId: Long,
        imported: MediaEntry,
        cachedEntries: List<MediaEntry>? = null
    ): MediaEntry? {
        val impExtId = imported.externalId?.trim()?.takeIf { it.isNotBlank() && it != "0" && it != "null" }
        val impExtSrc = imported.externalSource?.trim()?.takeIf { it.isNotBlank() }
            ?.let { ExternalSources.canonical(it, impExtId) ?: it }
        val impTitle = imported.title.trim()
        val impType = imported.mediaType

        // 1. Authoritative externalId and externalSource (strictly scoped to compatible media type)
        if (impExtId != null && impExtSrc != null) {
            val direct = dao.findAllByExternalId(targetUserId, impExtId, impExtSrc)
                .firstOrNull { isMediaTypeCompatible(it.mediaType, impType) }
            if (direct != null) return direct
        }

        // 2. Exact externalId across matching source (strictly scoped to compatible media type)
        if (impExtId != null) {
            val byAnyId = dao.findAllByAnyExternalId(targetUserId, impExtId)
                .firstOrNull { isMediaTypeCompatible(it.mediaType, impType) }
            if (byAnyId != null) {
                // If byAnyId has an externalSource specified, it MUST match impExtSrc.
                // Different external sources (e.g. MAL vs Tachiyomi/AniList) use different ID spaces.
                val existingCanon = ExternalSources.canonical(byAnyId.externalSource, byAnyId.externalId)
                    ?: byAnyId.externalSource
                val isSourceCompatible = existingCanon == null ||
                        (impExtSrc != null && existingCanon.equals(impExtSrc, ignoreCase = true))
                val isTitleCompatible = byAnyId.title.equals(impTitle, ignoreCase = true) ||
                        TitleMatch.normalizeTitle(byAnyId.title) ==
                        TitleMatch.normalizeTitle(impTitle)

                if (isSourceCompatible && (existingCanon != null || isTitleCompatible)) {
                    return byAnyId
                }
            }
        }

        // 3. Exact Title and Media Type
        val byTitle = dao.findByTitleAndType(targetUserId, impTitle, impType)
            ?.takeIf { isMusicIdentityCompatible(it, imported) && isSoftwareIdentityCompatible(it, imported) }
        if (byTitle != null) {
            val existingCanon = ExternalSources.canonical(byTitle.externalSource, byTitle.externalId)
                ?: byTitle.externalSource
            val isConflictingExtId = impExtSrc != null && impExtId != null &&
                    existingCanon != null &&
                    existingCanon.equals(impExtSrc, ignoreCase = true) &&
                    !byTitle.externalId.isNullOrBlank() &&
                    byTitle.externalId != impExtId
            if (!isConflictingExtId) return byTitle
        }

        // 4. Cross-reading type match (e.g. Manga vs Manhwa for the same title)
        if (impType.isReadType) {
            val altReadType = if (impType == MediaType.MANHWA) MediaType.MANGA else MediaType.MANHWA
            val byAltType = dao.findByTitleAndType(targetUserId, impTitle, altReadType)
            if (byAltType != null) {
                val isConflictingExtId = impExtSrc != null && impExtId != null &&
                        byAltType.externalSource != null &&
                        byAltType.externalSource.equals(impExtSrc, ignoreCase = true) &&
                        !byAltType.externalId.isNullOrBlank() &&
                        byAltType.externalId != impExtId
                if (!isConflictingExtId) return byAltType
            }
        }

        // 5. Check against all existing user entries for Alternate Titles, Preserved Tachiyomi IDs, or Normalized Match
        val userEntries = cachedEntries ?: dao.getAllEntriesByUserSync(targetUserId)
        if (userEntries.isEmpty()) return null

        val normImpTitle = TitleMatch.normalizeTitle(impTitle)

        for (existing in userEntries) {
            if (!isMediaTypeCompatible(existing.mediaType, impType)) continue
            if (!isMusicIdentityCompatible(existing, imported) || !isSoftwareIdentityCompatible(existing, imported)) continue

            // If both entries have an authoritative externalSource (e.g. "MAL"), but different external IDs,
            // they are definitively two separate entries in that catalog. Never merge them!
            if (impExtSrc != null && impExtId != null &&
                existing.externalSource != null &&
                existing.externalSource.equals(impExtSrc, ignoreCase = true) &&
                !existing.externalId.isNullOrBlank() &&
                existing.externalId != impExtId
            ) {
                continue
            }

            // 5a. Preserved Tachiyomi ID match in description or user comments
            // ONLY applies if the imported entry has a Tachiyomi ID marker, avoiding false substring matches on bare numbers
            val isTachiImport = impExtSrc?.contains("TACHIYOMI", ignoreCase = true) == true || impExtId?.startsWith("/") == true
            if (isTachiImport && impExtId != null) {
                val tachiMarker = "[Tachiyomi ID: $impExtId]"
                val hasMarker = ((existing.description ?: existing.notes)?.contains(tachiMarker) == true) ||
                        existing.userComments?.contains(tachiMarker) == true
                if (hasMarker) return existing
            }

            // 5b. Alternate Title match (either existing has imported title in its alternates, or imported has existing title)
            val existingAlts = existing.alternateTitle?.split("\n")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
            if (existingAlts.any { it.equals(impTitle, ignoreCase = true) }) {
                return existing
            }
            if (existing.title.equals(impTitle, ignoreCase = true)) {
                return existing
            }
            val importedAlts = imported.alternateTitle?.split("\n")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
            if (importedAlts.any { it.equals(existing.title, ignoreCase = true) }) {
                return existing
            }

            // 5c. Normalized Title match (space & punctuation agnostic)
            val normExistingTitle = TitleMatch.normalizeTitle(existing.title)
            if (normImpTitle.isNotBlank() && normExistingTitle == normImpTitle) {
                return existing
            }
            if (normImpTitle.isNotBlank() && existingAlts.any { TitleMatch.normalizeTitle(it) == normImpTitle }) {
                return existing
            }
            if (normExistingTitle.isNotBlank() && importedAlts.any { TitleMatch.normalizeTitle(it) == normExistingTitle }) {
                return existing
            }
        }

        return null
    }

    /**
     * Songs are matched by title, but "Intro" on two albums (or by two artists) is two different tracks.
     * Two MUSIC entries only count as the same song when neither the artist nor the album contradicts:
     * values match loosely (case-insensitive, one containing the other, e.g. "Band X" vs "Band X, Guest"),
     * and a blank value on either side never contradicts. Non-music entries are always compatible.
     */
    fun isMusicIdentityCompatible(existing: MediaEntry, imported: MediaEntry): Boolean {
        if (existing.mediaType != MediaType.MUSIC || imported.mediaType != MediaType.MUSIC) return true
        return looselySame(existing.creator, imported.creator) && looselySame(existing.albumName, imported.albumName)
    }

    private fun looselySame(a: String?, b: String?): Boolean =
        MediaRepository.looselySame(a, b)

    fun isMediaTypeCompatible(typeA: MediaType, typeB: MediaType): Boolean {
        if (typeA == typeB) return true
        if (typeA.isReadType && typeB.isReadType) return true
        if (typeA.isWatchType && typeB.isWatchType) return true
        if (typeA.isPlayType && typeB.isPlayType) return true
        if (typeA.isListenType && typeB.isListenType) return true
        return false
    }

    suspend fun getAllEntriesSync(): List<MediaEntry> {
        return if (userProfileDao != null) {
            dao.getAllEntriesByUserSync(_activeUser.value.id)
        } else {
            dao.getAllEntriesSync()
        }
    }

    suspend fun getAllEntriesForUserSync(userId: Long): List<MediaEntry> {
        return if (userProfileDao != null) {
            dao.getAllEntriesByUserSync(userId)
        } else {
            dao.getAllEntriesSync()
        }
    }

    suspend fun getAllEntriesAllUsersSync(): List<MediaEntry> {
        return dao.getAllEntriesSync()
    }

    /**
     * @param reopenUnfinishedCompleted set by imports: a Completed entry whose merged progress is short of its known
     * total takes the imported status when the import is not Completed either.
     */
    fun mergeEntries(
        existing: MediaEntry,
        imported: MediaEntry,
        authoritativeUserFields: Boolean = false,
        reopenUnfinishedCompleted: Boolean = false
    ): MediaEntry {
        val isAuthoritativeMal = authoritativeUserFields &&
            (ExternalSources.canonical(imported.externalSource, imported.externalId) == ExternalSources.MAL)

        val maxEpisodes = if (isAuthoritativeMal) imported.currentEpisodes else max(existing.currentEpisodes, imported.currentEpisodes)
        val maxTotalEp = if (existing.totalEpisodes > 0) existing.totalEpisodes else imported.totalEpisodes
        val maxVol = if (isAuthoritativeMal) imported.currentVolumes else max(existing.currentVolumes, imported.currentVolumes)
        val maxTotalVol = if (existing.totalVolumes > 0) existing.totalVolumes else imported.totalVolumes
        val maxCh = if (isAuthoritativeMal) imported.currentChapters else max(existing.currentChapters, imported.currentChapters)
        val maxTotalCh = if (existing.totalChapters > 0) existing.totalChapters else imported.totalChapters
        val maxPages = max(existing.currentPages, imported.currentPages)
        val maxTotalPages = if (existing.totalPages > 0) existing.totalPages else imported.totalPages

        val resolvedStatus = when {
            isAuthoritativeMal -> imported.status
            imported.updatedAt > existing.updatedAt -> imported.status
            imported.status == MediaStatus.COMPLETED && imported.updatedAt == existing.updatedAt -> MediaStatus.COMPLETED
            else -> existing.status
        }

        // Merge tags
        val existingTags = existing.tags?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val importedTags = imported.tags?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val mergedTags = (existingTags + importedTags).distinct().joinToString(", ")

        // Merge platforms
        val existingPlatforms = existing.gamePlatforms?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val importedPlatforms = imported.gamePlatforms?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val mergedPlatforms = (existingPlatforms + importedPlatforms).distinct().joinToString(", ").takeIf { it.isNotBlank() }

        // Preserve external source & ID: If existing is already linked to external database (MangaDex, MAL, AniList, TMDB), keep it!
        val isExistingLinked = !existing.externalSource.isNullOrBlank() && !com.lx.tracklist.data.remote.JikanSyncManager.isTachiyomiSource(existing)
        val isImportedLinked = !imported.externalSource.isNullOrBlank() && !com.lx.tracklist.data.remote.JikanSyncManager.isTachiyomiSource(imported)
        val finalExternalId = when {
            isExistingLinked -> existing.externalId
            isImportedLinked -> imported.externalId
            else -> imported.externalId ?: existing.externalId
        }
        val rawMergedSource = when {
            isExistingLinked -> existing.externalSource
            isImportedLinked -> imported.externalSource
            else -> imported.externalSource ?: existing.externalSource
        }
        val finalExternalSource = rawMergedSource?.let { ExternalSources.canonical(it, finalExternalId) ?: it }

        // Merge alternate titles (keep all known names)
        val existingAlts = existing.alternateTitle?.split("\n")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
        val importedAlts = imported.alternateTitle?.split("\n")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
        val otherTitles = listOfNotNull(
            imported.title.takeIf { !it.equals(existing.title, ignoreCase = true) }
        )
        val mergedAlts = (existingAlts + importedAlts + otherTitles).distinct().filter { !it.equals(existing.title, ignoreCase = true) }
        val finalAlternateTitle = mergedAlts.joinToString("\n").takeIf { it.isNotBlank() } ?: existing.alternateTitle

        // Preserve Tachiyomi ID in description if imported was from Tachiyomi
        val impTachiId = imported.externalId?.takeIf {
            !it.isNullOrBlank() && (imported.externalSource?.contains("TACHIYOMI", ignoreCase = true) == true || it.startsWith("/"))
        }
        val tachiMarker = if (impTachiId != null) "[Tachiyomi ID: $impTachiId]" else null
        val importedDesc = imported.description ?: imported.notes
        val existingDesc = existing.description ?: existing.notes
        val baseDesc = if (!importedDesc.isNullOrBlank()) importedDesc else existingDesc
        val finalDesc = if (tachiMarker != null && baseDesc?.contains(tachiMarker) != true) {
            if (baseDesc.isNullOrBlank()) tachiMarker else "$baseDesc\n\n$tachiMarker"
        } else baseDesc

        val finalUserComments = if (!imported.userComments.isNullOrBlank()) imported.userComments else existing.userComments

        // Cover: prefer a web cover over a local file: one, and any real cover over a placeholder
        // (a source's stand-in image, [PlaceholderCovers]).
        fun isWebPoster(uri: String?) = uri != null && !uri.startsWith("file:") && !PlaceholderCovers.isPlaceholder(uri)
        val finalCover = when {
            existing.isCoverLocked && !existing.coverImageUri.isNullOrBlank() -> existing.coverImageUri
            imported.isCoverLocked && !imported.coverImageUri.isNullOrBlank() -> imported.coverImageUri
            isWebPoster(existing.coverImageUri) -> existing.coverImageUri
            isWebPoster(imported.coverImageUri) -> imported.coverImageUri
            PlaceholderCovers.isPlaceholder(imported.coverImageUri) -> existing.coverImageUri ?: imported.coverImageUri
            else -> imported.coverImageUri ?: existing.coverImageUri
        }

        val finalSeasonEpisodesJson = if (imported.getSeasonEpisodes().size > existing.getSeasonEpisodes().size) {
            imported.seasonEpisodesJson
        } else {
            existing.seasonEpisodesJson ?: imported.seasonEpisodesJson
        }

        val finalRelatedJson = existing.relatedEntriesJson?.takeIf { it.isNotBlank() && it != "[]" }
            ?: imported.relatedEntriesJson?.takeIf { it.isNotBlank() && it != "[]" }
            ?: existing.relatedEntriesJson

        val finalCustomUnitLabel = existing.customUnitLabel?.takeIf { it.isNotBlank() }
            ?: imported.customUnitLabel?.takeIf { it.isNotBlank() }
        val finalTrackingUnit = when {
            existing.trackingUnit == TrackingUnit.CUSTOM -> TrackingUnit.CUSTOM
            imported.trackingUnit == TrackingUnit.CUSTOM && !finalCustomUnitLabel.isNullOrBlank() -> TrackingUnit.CUSTOM
            !isAuthoritativeMal && imported.updatedAt > existing.updatedAt && imported.trackingUnit != TrackingUnit.CHAPTERS -> imported.trackingUnit
            existing.trackingUnit == TrackingUnit.CHAPTERS && existing.currentChapters == 0 && imported.trackingUnit != TrackingUnit.CHAPTERS -> imported.trackingUnit
            else -> existing.trackingUnit
        }

        val finalPriority = when {
            !isAuthoritativeMal && imported.updatedAt > existing.updatedAt && imported.priority != Priority.MEDIUM -> imported.priority
            existing.priority == Priority.MEDIUM -> imported.priority
            else -> existing.priority
        }

        val (mergedExtScore, mergedExtScoreSrc) = com.lx.tracklist.data.remote.SyncJobReadiness.resolveScorePair(
            existingScore = existing.externalScore,
            existingScoreSource = existing.externalScoreSource,
            incomingScore = imported.externalScore,
            incomingScoreSource = imported.externalScoreSource,
            forceRefresh = true
        )

        return existing.copy(
            score = imported.score ?: existing.score,
            externalScore = mergedExtScore,
            externalScoreSource = mergedExtScoreSrc,
            status = resolvedStatus,
            startDate = imported.startDate ?: existing.startDate,
            finishDate = imported.finishDate ?: existing.finishDate,
            airedStartDate = existing.airedStartDate ?: imported.airedStartDate,
            airedEndDate = existing.airedEndDate ?: imported.airedEndDate,
            externalId = finalExternalId,
            externalSource = finalExternalSource,
            alternateTitle = finalAlternateTitle,
            originalLanguage = existing.originalLanguage?.takeIf { it.isNotBlank() }
                ?: imported.originalLanguage?.takeIf { it.isNotBlank() },
            priority = finalPriority,
            isFavorite = existing.isFavorite || imported.isFavorite,
            rewatchCount = if (isAuthoritativeMal) imported.rewatchCount else if (imported.rewatchCount > 0) imported.rewatchCount else existing.rewatchCount,
            isRewatching = if (isAuthoritativeMal) imported.isRewatching else (imported.isRewatching || existing.isRewatching),
            episodeLengthMinutes = existing.episodeLengthMinutes ?: imported.episodeLengthMinutes,
            currentTimeMinutes = imported.getEffectiveCurrentTimeSeconds()?.let { (it / 60).takeIf { mins -> mins > 0 } }
                ?: existing.currentTimeMinutes,
            currentTimeSeconds = imported.getEffectiveCurrentTimeSeconds() ?: existing.getEffectiveCurrentTimeSeconds(),
            durationMinutes = existing.durationMinutes ?: imported.durationMinutes,
            seasonNumber = maxOf(existing.seasonNumber, imported.seasonNumber),
            currentSeasons = maxOf(existing.currentSeasons, imported.currentSeasons),
            totalSeasons = maxOf(existing.totalSeasons, imported.totalSeasons),
            seasonEpisodesJson = finalSeasonEpisodesJson,
            currentEpisodes = maxEpisodes,
            totalEpisodes = maxTotalEp,
            airedEpisodes = maxOf(existing.airedEpisodes, imported.airedEpisodes),
            currentVolumes = maxVol,
            totalVolumes = maxTotalVol,
            currentChapters = maxCh,
            totalChapters = maxTotalCh,
            airedChapters = maxOf(existing.airedChapters, imported.airedChapters),
            currentPages = maxPages,
            totalPages = maxTotalPages,
            trackingUnit = finalTrackingUnit,
            customUnitLabel = finalCustomUnitLabel,
            customUnitCurrent = maxOf(existing.customUnitCurrent, imported.customUnitCurrent),
            customUnitTotal = if (existing.customUnitTotal > 0.0) existing.customUnitTotal else imported.customUnitTotal,
            movieSeriesName = existing.movieSeriesName?.takeIf { it.isNotBlank() }
                ?: imported.movieSeriesName?.takeIf { it.isNotBlank() },
            movieSeriesNumber = existing.movieSeriesNumber ?: imported.movieSeriesNumber,
            musicAlbumId = existing.musicAlbumId?.takeIf { it.isNotBlank() }
                ?: imported.musicAlbumId?.takeIf { it.isNotBlank() },
            gamePlatforms = mergedPlatforms,
            gameProgressPercent = maxOf(existing.gameProgressPercent, imported.gameProgressPercent),
            isGameFranchise = existing.isGameFranchise || imported.isGameFranchise,
            gameSeriesEntriesJson = existing.gameSeriesEntriesJson?.takeIf { it.isNotBlank() && it != "[]" }
                ?: imported.gameSeriesEntriesJson?.takeIf { it.isNotBlank() },
            relatedEntriesJson = finalRelatedJson,
            tags = mergedTags.ifBlank { null },
            creator = existing.creator?.takeIf { it.isNotBlank() } ?: imported.creator?.takeIf { it.isNotBlank() },
            description = finalDesc,
            userComments = finalUserComments,
            coverImageUri = finalCover,
            isCoverLocked = existing.isCoverLocked || imported.isCoverLocked,
            customCategory = existing.customCategory?.takeIf { it.isNotBlank() } ?: imported.customCategory?.takeIf { it.isNotBlank() },
            subCategory = existing.subCategory?.takeIf { it.isNotBlank() } ?: imported.subCategory?.takeIf { it.isNotBlank() },
            isExternallyTracked = existing.isExternallyTracked || imported.isExternallyTracked,
            isAdult = MetadataMergeRules.resolveAdultFlag(
                currentIsAdult = existing.isAdult,
                incomingIsAdult = imported.isAdult,
                appliedTags = mergedTags,
                mediaType = existing.mediaType,
                confirmedMatch = false
            ),
            isAiring = if (isAuthoritativeMal) imported.isAiring else (imported.isAiring || existing.isAiring),
            broadcastTime = existing.broadcastTime?.takeIf { it.isNotBlank() } ?: imported.broadcastTime?.takeIf { it.isNotBlank() },
            nextAiringEpoch = existing.nextAiringEpoch ?: imported.nextAiringEpoch,
            updatedAt = System.currentTimeMillis()
        ).let { merged ->
            // A Completed entry whose progress is still short of its known total (e.g. Ch 4/455), re-imported from a
            // source that also says it is not finished, takes the imported status. This repairs entries an older
            // import marked Completed: their updatedAt was bumped by ID resolution, so the newer-wins rule keeps it.
            val reopen = reopenUnfinishedCompleted &&
                !isAuthoritativeMal &&
                merged.status == MediaStatus.COMPLETED &&
                imported.status != MediaStatus.COMPLETED &&
                (merged.knownProgressFraction() ?: 1f) < 1f
            if (reopen) merged.copy(status = imported.status, finishDate = imported.finishDate) else merged
        }
    }

    suspend fun findDuplicatePairs(targetUserId: Long = _activeUser.value.id): List<DuplicateMergePair> {
        val entries = dao.getAllEntriesByUserSync(targetUserId).toMutableList()
        if (entries.size < 2) return emptyList()

        val pairs = mutableListOf<DuplicateMergePair>()
        val deletedIds = mutableSetOf<Long>()

        for (i in 0 until entries.size) {
            if (deletedIds.contains(entries[i].id)) continue

            for (j in i + 1 until entries.size) {
                if (deletedIds.contains(entries[j].id)) continue

                val currentA = entries[i]
                val currentB = entries[j]
                if (areEntriesDuplicates(currentA, currentB)) {
                    val (primary, duplicate) = pickPrimaryAndDuplicate(currentA, currentB)
                    val merged = mergeEntries(primary, duplicate).copy(id = primary.id, userId = targetUserId)
                    pairs.add(DuplicateMergePair(primary = primary, duplicate = duplicate))
                    deletedIds.add(duplicate.id)
                    if (primary.id == currentA.id) {
                        entries[i] = merged
                    } else {
                        entries[j] = merged
                        break
                    }
                }
            }
        }
        return pairs
    }

    suspend fun deduplicateLibrary(targetUserId: Long = _activeUser.value.id): Int {
        val pairs = findDuplicatePairs(targetUserId)
        if (pairs.isEmpty()) return 0

        val updatedById = mutableMapOf<Long, MediaEntry>()
        for (pair in pairs) {
            val currentPrimary = updatedById[pair.primary.id]
                ?: dao.getEntryByIdSync(pair.primary.id)
                ?: pair.primary
            val merged = mergeEntries(currentPrimary, pair.duplicate).copy(id = currentPrimary.id, userId = targetUserId)
            dao.update(merged)
            dao.delete(pair.duplicate)
            updatedById[currentPrimary.id] = merged
        }
        return pairs.size
    }

    fun areEntriesDuplicates(entryA: MediaEntry, entryB: MediaEntry): Boolean {
        if (entryA.mediaType != entryB.mediaType) return false

        val extIdA = entryA.externalId?.trim()?.takeIf { it.isNotBlank() && it != "0" && it != "null" }
        val extIdB = entryB.externalId?.trim()?.takeIf { it.isNotBlank() && it != "0" && it != "null" }
        val srcA = com.lx.tracklist.data.model.ExternalSources.canonical(entryA.externalSource, extIdA)
        val srcB = com.lx.tracklist.data.model.ExternalSources.canonical(entryB.externalSource, extIdB)

        // 1. Both have IDs from the same canonical source: equal IDs decide; different IDs are distinct works.
        if (extIdA != null && extIdB != null && srcA != null && srcA == srcB) {
            return extIdA.equals(extIdB, ignoreCase = true)
        }

        // Release year compatibility when both have airedStartDate.
        val yearA = entryA.airedStartDate?.let { MediaEntry.extractYearFromMillis(it) }
        val yearB = entryB.airedStartDate?.let { MediaEntry.extractYearFromMillis(it) }
        if (yearA != null && yearB != null && yearA != yearB) {
            return false
        }

        // 2. Tachiyomi ID cross-match in description or user comments
        if (extIdA != null && extIdA.startsWith("/") &&
            ((entryB.description ?: entryB.notes)?.contains(extIdA) == true || entryB.userComments?.contains(extIdA) == true)
        ) {
            return true
        }
        if (extIdB != null && extIdB.startsWith("/") &&
            ((entryA.description ?: entryA.notes)?.contains(extIdB) == true || entryA.userComments?.contains(extIdB) == true)
        ) {
            return true
        }

        // 3. Exact title or alternate-title match
        val titleA = entryA.title.trim()
        val titleB = entryB.title.trim()
        if (titleA.equals(titleB, ignoreCase = true)) {
            return true
        }

        val altsA = entryA.alternateTitle?.split("\n")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
        val altsB = entryB.alternateTitle?.split("\n")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()

        if (altsA.any { it.equals(titleB, ignoreCase = true) } || altsB.any { it.equals(titleA, ignoreCase = true) }) {
            return true
        }

        // 4. Normalized space-agnostic title match
        val normA = TitleMatch.normalizeTitle(titleA)
        val normB = TitleMatch.normalizeTitle(titleB)
        if (normA.isNotBlank() && normA == normB) {
            return true
        }
        if (normA.isNotBlank() && altsB.any { TitleMatch.normalizeTitle(it) == normA }) {
            return true
        }
        if (normB.isNotBlank() && altsA.any { TitleMatch.normalizeTitle(it) == normB }) {
            return true
        }

        return false
    }

    fun pickPrimaryAndDuplicate(entryA: MediaEntry, entryB: MediaEntry): Pair<MediaEntry, MediaEntry> {
        val aLinked = !entryA.externalSource.isNullOrBlank() && !com.lx.tracklist.data.remote.JikanSyncManager.isTachiyomiSource(entryA)
        val bLinked = !entryB.externalSource.isNullOrBlank() && !com.lx.tracklist.data.remote.JikanSyncManager.isTachiyomiSource(entryB)

        return when {
            aLinked && !bLinked -> Pair(entryA, entryB)
            bLinked && !aLinked -> Pair(entryB, entryA)
            entryA.currentChapters >= entryB.currentChapters -> Pair(entryA, entryB)
            else -> Pair(entryB, entryA)
        }
    }

    internal fun buildAnimeMangaRelatedMediaEntry(
        userId: Long,
        item: RelatedMediaItem,
        details: JikanMediaDetails?,
        status: MediaStatus
    ): MediaEntry {
        val canonicalSrc = ExternalSources.canonical(item.externalSource, item.externalId)
        val isVideo = item.mediaType == MediaType.ANIME
        val resolvedSource = canonicalSrc
            ?: ExternalSources.canonical(details?.sourceProvider)
            ?: ExternalSources.MAL
        val (relExtScore, relExtScoreSrc) = when {
            details?.externalScore != null -> details.externalScore to (details.externalScoreSource?.let { ExternalSources.canonical(it) ?: it } ?: resolvedSource)
            item.score != null -> item.score to (canonicalSrc ?: resolvedSource)
            else -> null to null
        }
        return MediaEntry(
            userId = userId,
            title = details?.title ?: item.title,
            alternateTitle = details?.alternateTitle,
            mediaType = item.mediaType,
            subCategory = item.subCategory?.takeIf { it.isNotBlank() },
            status = status,
            creator = details?.authors?.takeIf { it.isNotBlank() },
            externalId = item.externalId,
            externalSource = resolvedSource,
            externalScore = relExtScore,
            externalScoreSource = relExtScoreSrc,
            coverImageUri = details?.posterUrl ?: item.posterUrl,
            totalEpisodes = if (isVideo) (details?.totalEpisodes ?: 0) else 0,
            totalChapters = if (!isVideo) (details?.totalChapters ?: 0) else 0,
            totalVolumes = if (!isVideo) (details?.totalVolumes ?: 0) else 0,
            trackingUnit = TrackingUnit.CHAPTERS,
            episodeLengthMinutes = details?.durationMinutes,
            durationMinutes = if (item.mediaType == MediaType.MOVIE) details?.durationMinutes else null,
            tags = details?.tags,
            isAdult = (details?.isAdult == true) || MediaEntry.hasAdultTag(details?.tags, item.mediaType),
            description = details?.synopsis,
            airedStartDate = details?.airedStartDate,
            airedEndDate = details?.airedEndDate,
            isAiring = details?.isAiring ?: false
        )
    }

    suspend fun addRelatedItem(
        item: RelatedMediaItem,
        status: MediaStatus,
        context: Context? = null,
        targetUserId: Long? = null
    ): Long {
        val effectiveUserId = targetUserId ?: activeUser.value.id
        return withContext(Dispatchers.IO) {
            val canonSrc = ExternalSources.canonical(item.externalSource, item.externalId)
            val isBookProvider = canonSrc == ExternalSources.GOOGLE_BOOKS || canonSrc == ExternalSources.OPEN_LIBRARY
            val isMalOrAniBookRelation = item.mediaType == MediaType.BOOK &&
                (item.isLightNovelRelation() || canonSrc == ExternalSources.MAL || canonSrc == ExternalSources.ANILIST || canonSrc == ExternalSources.KITSU)
            val entry = if (isBookProvider || (item.mediaType == MediaType.BOOK && !isMalOrAniBookRelation)) {
                val bookDetails = if (canonSrc == ExternalSources.GOOGLE_BOOKS) {
                    GoogleBooksApiClient.fetchVolumeDetails(item.externalId, context).getOrNull()
                        ?: BookMetadataManager.searchBooks(item.title, context, limit = 1).getOrNull()?.firstOrNull()
                } else {
                    val workKey = item.externalId.removePrefix("/works/").removePrefix("/").trim()
                    OpenLibraryApiClient.fetchWorkDetails(workKey).getOrNull()
                        ?: BookMetadataManager.searchBooks(item.title, context, limit = 1).getOrNull()?.firstOrNull()
                }

                val targetUnit = when {
                    (bookDetails?.pageCount ?: 0) > 0 -> TrackingUnit.PAGES
                    (bookDetails?.totalVolumes ?: 0) > 0 -> TrackingUnit.VOLUMES
                    (bookDetails?.totalChapters ?: 0) > 0 -> TrackingUnit.CHAPTERS
                    else -> TrackingUnit.PAGES
                }
                val publishEpoch = bookDetails?.publishedDate?.let { dateStr ->
                    com.lx.tracklist.util.DateFormats.parseFlexibleDateOnly(dateStr)
                }
                val bookSrc = canonSrc ?: ExternalSources.canonical(bookDetails?.sourceProvider) ?: ExternalSources.GOOGLE_BOOKS
                val (relBookScore, relBookScoreSrc) = when {
                    bookDetails?.averageScore != null -> bookDetails.averageScore to (ExternalSources.canonical(bookDetails.scoreSource ?: bookDetails.sourceProvider) ?: bookSrc)
                    item.score != null -> item.score to (canonSrc ?: bookSrc)
                    else -> null to null
                }

                MediaEntry(
                    userId = effectiveUserId,
                    title = bookDetails?.title ?: item.title,
                    alternateTitle = bookDetails?.subtitle,
                    mediaType = MediaType.BOOK,
                    status = status,
                    creator = bookDetails?.authorString?.takeIf { it.isNotBlank() },
                    externalId = item.externalId,
                    externalSource = bookSrc,
                    externalScore = relBookScore,
                    externalScoreSource = relBookScoreSrc,
                    coverImageUri = bookDetails?.coverUrl ?: item.posterUrl,
                    totalPages = bookDetails?.pageCount ?: 0,
                    totalVolumes = bookDetails?.totalVolumes ?: 0,
                    totalChapters = bookDetails?.totalChapters ?: 0,
                    trackingUnit = targetUnit,
                    tags = bookDetails?.buildTagsString(),
                    isAdult = (bookDetails?.isAdult == true) || MediaEntry.hasAdultTag(bookDetails?.buildTagsString(), MediaType.BOOK),
                    description = bookDetails?.buildDescriptionWithMetadata(),
                    airedStartDate = publishEpoch,
                    airedEndDate = publishEpoch,
                    isAiring = false
                )
            } else if (item.mediaType == MediaType.GAME || canonSrc == ExternalSources.IGDB || canonSrc == ExternalSources.RAWG) {
                val fullGame = if (context != null) {
                    GameMetadataManager.getGameDetails(
                        context = context,
                        externalId = item.externalId,
                        externalSource = canonSrc ?: item.externalSource,
                        title = item.title,
                        releaseYear = item.releaseYear
                    ).getOrNull()
                } else null
                val releaseMillis = fullGame?.releaseDateMillis ?: item.releaseYear?.trim()?.take(4)?.toIntOrNull()?.let { year ->
                    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
                    cal.set(year, java.util.Calendar.JANUARY, 1, 0, 0, 0)
                    cal.timeInMillis
                }
                val platformsList = fullGame?.platforms?.takeIf { it.isNotEmpty() } ?: item.platforms.orEmpty()
                val gameSrc = canonSrc ?: ExternalSources.IGDB
                val (relGameScore, relGameScoreSrc) = when {
                    fullGame?.rating != null -> fullGame.rating to (ExternalSources.canonical(fullGame.ratingSource) ?: gameSrc)
                    item.score != null -> item.score to (canonSrc ?: gameSrc)
                    else -> null to null
                }
                MediaEntry(
                    userId = effectiveUserId,
                    title = fullGame?.title ?: item.title,
                    alternateTitle = fullGame?.alternateTitles?.firstOrNull(),
                    mediaType = MediaType.GAME,
                    status = status,
                    creator = fullGame?.developers?.firstOrNull()?.takeIf { it.isNotBlank() } ?: fullGame?.publishers?.firstOrNull()?.takeIf { it.isNotBlank() },
                    externalId = item.externalId,
                    externalSource = gameSrc,
                    externalScore = relGameScore,
                    externalScoreSource = relGameScoreSrc,
                    coverImageUri = fullGame?.coverUrl ?: item.posterUrl,
                    airedStartDate = releaseMillis,
                    trackingUnit = TrackingUnit.PERCENTAGE,
                    gamePlatforms = MediaEntry.formatGamePlatforms(platformsList),
                    tags = fullGame?.genres?.joinToString(", "),
                    isAdult = (fullGame?.isAdult == true) || MediaEntry.hasAdultTag(fullGame?.genres?.joinToString(", "), MediaType.GAME),
                    description = fullGame?.buildDescriptionWithMetadata(),
                    durationMinutes = fullGame?.completionTimeMinutes,
                    relatedEntriesJson = if (fullGame != null && fullGame.relatedItems.isNotEmpty()) com.google.gson.Gson().toJson(fullGame.relatedItems) else null
                )
            } else if (item.mediaType == MediaType.MUSIC || canonSrc == ExternalSources.APPLE_MUSIC || canonSrc == ExternalSources.MUSICBRAINZ) {
                val track = if (item.externalId.isNotBlank() && item.externalId.all { it.isDigit() }) {
                    ITunesApiClient.lookupTrack(item.externalId).getOrNull()
                } else {
                    null
                } ?: MusicMetadataManager.searchMusic(item.title, limit = 1).getOrNull()?.firstOrNull()

                val effectiveTitle = track?.title ?: item.title
                val effectiveArtist = track?.artist?.takeIf { it.isNotBlank() }
                val effectiveAlbum = track?.albumName?.takeIf { it.isNotBlank() }
                val effectiveExtId = track?.externalId?.takeIf { it.isNotBlank() } ?: item.externalId
                val effectiveExtSrc = ExternalSources.canonical(track?.externalSource)
                    ?: canonSrc
                    ?: ExternalSources.APPLE_MUSIC
                val relatedAlbumItems = MusicMetadataManager.fetchRelatedAlbumTracks(
                    title = effectiveTitle,
                    artist = effectiveArtist,
                    albumName = effectiveAlbum,
                    musicAlbumId = track?.musicAlbumId,
                    externalId = effectiveExtId,
                    externalSource = effectiveExtSrc
                ).getOrNull()?.filter { rel ->
                    !(rel.externalId.equals(effectiveExtId, ignoreCase = true) && rel.title.equals(effectiveTitle, ignoreCase = true)) &&
                    !rel.title.equals(effectiveTitle, ignoreCase = true)
                }

                val (relMusicScore, relMusicScoreSrc) = when {
                    track?.score != null -> track.score to (ExternalSources.canonical(track.externalSource) ?: effectiveExtSrc)
                    item.score != null -> item.score to (canonSrc ?: effectiveExtSrc)
                    else -> null to null
                }

                MediaEntry(
                    userId = effectiveUserId,
                    title = effectiveTitle,
                    alternateTitle = track?.alternateTitle,
                    mediaType = MediaType.MUSIC,
                    status = status,
                    creator = effectiveArtist,
                    movieSeriesName = effectiveAlbum,
                    movieSeriesNumber = track?.trackNumber,
                    musicAlbumId = track?.musicAlbumId,
                    externalId = effectiveExtId,
                    externalSource = effectiveExtSrc,
                    externalScore = relMusicScore,
                    externalScoreSource = relMusicScoreSrc,
                    coverImageUri = track?.coverUrl ?: track?.albumCoverUrl ?: item.posterUrl,
                    durationMinutes = track?.durationSeconds,
                    tags = track?.genres?.joinToString(", ")?.takeIf { it.isNotBlank() },
                    description = effectiveAlbum?.let { "Album: $it" },
                    airedStartDate = track?.releaseDateMillis,
                    airedEndDate = track?.releaseDateMillis,
                    trackingUnit = TrackingUnit.PERCENTAGE,
                    originalLanguage = track?.originalLanguage,
                    relatedEntriesJson = if (!relatedAlbumItems.isNullOrEmpty()) com.google.gson.Gson().toJson(relatedAlbumItems) else null
                )
            } else if (canonSrc == ExternalSources.TMDB) {
                val tmdbId = item.externalId.toLongOrNull() ?: 0L
                if (item.mediaType == MediaType.MOVIE) {
                    val fullDetails = com.lx.tracklist.data.remote.TmdbApiClient.fetchMovieDetails(tmdbId, context).getOrNull()
                    val relMovieScore = fullDetails?.externalScore ?: item.score
                    MediaEntry(
                        userId = effectiveUserId,
                        title = fullDetails?.title ?: item.title,
                        alternateTitle = fullDetails?.alternateTitle,
                        mediaType = MediaType.MOVIE,
                        status = status,
                        creator = fullDetails?.resolveCreatorFor(false),
                        externalId = item.externalId,
                        externalSource = ExternalSources.TMDB,
                        externalScore = relMovieScore,
                        externalScoreSource = if (relMovieScore != null) ExternalSources.TMDB else null,
                        coverImageUri = fullDetails?.posterUrl ?: item.posterUrl,
                        durationMinutes = fullDetails?.durationMinutes,
                        tags = fullDetails?.tags,
                        isAdult = (fullDetails?.isAdult == true) || MediaEntry.hasAdultTag(fullDetails?.tags, MediaType.MOVIE),
                        description = fullDetails?.buildDescriptionWithMetadata() ?: fullDetails?.synopsis,
                        airedStartDate = fullDetails?.airedStartDate,
                        airedEndDate = fullDetails?.airedEndDate ?: fullDetails?.airedStartDate
                    )
                } else {
                    val fullDetails = com.lx.tracklist.data.remote.TmdbApiClient.fetchTvDetails(tmdbId, context).getOrNull()
                    val tvIsAiring = fullDetails?.isAiring ?: false
                    val tvAiredStartDate = fullDetails?.airedStartDate
                    val tvAiredEndDate = if (tvIsAiring) null else (fullDetails?.airedEndDate ?: tvAiredStartDate)
                    val relTvScore = fullDetails?.externalScore ?: item.score
                    MediaEntry(
                        userId = effectiveUserId,
                        title = fullDetails?.title ?: item.title,
                        alternateTitle = fullDetails?.alternateTitle,
                        mediaType = MediaType.SHOW,
                        status = status,
                        creator = fullDetails?.resolveCreatorFor(true),
                        externalId = item.externalId,
                        externalSource = ExternalSources.TMDB,
                        externalScore = relTvScore,
                        externalScoreSource = if (relTvScore != null) ExternalSources.TMDB else null,
                        coverImageUri = fullDetails?.posterUrl ?: item.posterUrl,
                        totalEpisodes = fullDetails?.totalEpisodes ?: 0,
                        totalSeasons = fullDetails?.totalSeasons ?: 1,
                        seasonEpisodesJson = fullDetails?.seasonEpisodes?.let { MediaEntry.formatSeasonEpisodes(it) },
                        episodeLengthMinutes = fullDetails?.durationMinutes,
                        tags = fullDetails?.tags,
                        isAdult = (fullDetails?.isAdult == true) || MediaEntry.hasAdultTag(fullDetails?.tags, MediaType.SHOW),
                        description = fullDetails?.buildDescriptionWithMetadata() ?: fullDetails?.synopsis,
                        airedStartDate = tvAiredStartDate,
                        airedEndDate = tvAiredEndDate,
                        isAiring = tvIsAiring
                    )
                }
            } else {
                val isManga = item.mediaType == MediaType.MANGA || item.mediaType == MediaType.MANHWA || item.mediaType == MediaType.BOOK
                val numericId = item.externalId.trim().toLongOrNull() ?: 0L
                val details = when (canonSrc) {
                    ExternalSources.ANILIST -> {
                        if (numericId > 0) JikanApiClient.queryAniListById(aniListId = numericId, isManga = isManga).getOrNull()
                        else JikanApiClient.queryAniListByTitle(item.title, isManga).getOrNull()
                    }
                    ExternalSources.MANGADEX -> {
                        MangaDexApiClient.fetchMangaDetails(item.externalId).getOrNull()
                    }
                    ExternalSources.KITSU -> {
                        KitsuApiClient.fetchDetailsById(item.externalId, isAnime = !isManga).getOrNull()
                    }
                    else -> {
                        if (numericId > 0) JikanApiClient.fetchMediaDetails(numericId, MalWorkKind.of(isManga)).getOrNull() else null
                    }
                }
                buildAnimeMangaRelatedMediaEntry(
                    userId = effectiveUserId,
                    item = item,
                    details = details,
                    status = status
                )
            }
            insert(entry)
        }
    }

    companion object {
        internal fun looselySame(a: String?, b: String?): Boolean {
            val x = a?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return true
            val y = b?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return true
            return x == y || x.contains(y) || y.contains(x)
        }

        /**
         * Two Software entries with matching titles only represent the same app when their
         * developers loosely match (blank developer on either side never contradicts).
         */
        fun isSoftwareIdentityCompatible(existing: MediaEntry, imported: MediaEntry): Boolean {
            if (existing.mediaType != MediaType.SOFTWARE || imported.mediaType != MediaType.SOFTWARE) return true
            return looselySame(existing.creator, imported.creator)
        }

        /**
         * Returns true when a user-tracked field (status, score, progress, rewatch state,
         * personal dates, or newly enabled external tracking) differs from [previous].
         */
        internal fun hasTrackedUserFieldChanges(previous: MediaEntry?, updated: MediaEntry): Boolean {
            if (previous == null) return true
            return previous.status != updated.status ||
                previous.score != updated.score ||
                previous.currentEpisodes != updated.currentEpisodes ||
                previous.currentChapters != updated.currentChapters ||
                previous.currentVolumes != updated.currentVolumes ||
                previous.currentPages != updated.currentPages ||
                previous.currentSeasons != updated.currentSeasons ||
                previous.isRewatching != updated.isRewatching ||
                previous.rewatchCount != updated.rewatchCount ||
                previous.startDate != updated.startDate ||
                previous.finishDate != updated.finishDate ||
                (updated.isExternallyTracked && !previous.isExternallyTracked)
        }
    }
}
