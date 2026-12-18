package com.lx.tracklist.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.lx.tracklist.LXApplication
import com.lx.tracklist.util.NotificationHelper
import com.lx.tracklist.data.backup.AutoBackupInterval
import com.lx.tracklist.data.backup.AutoBackupManager
import com.lx.tracklist.data.backup.AutoBackupSettings
import com.lx.tracklist.data.backup.AutoBackupState
import com.lx.tracklist.data.exporter.EncryptedBackup
import com.lx.tracklist.data.exporter.EncryptedBackupEnvelope
import com.lx.tracklist.data.exporter.ExportedBackup
import com.lx.tracklist.data.exporter.JsonExporter
import com.lx.tracklist.data.exporter.WrongPasskeyException
import com.lx.tracklist.data.importer.CsvImporter
import com.lx.tracklist.data.importer.JsonImportResult
import com.lx.tracklist.data.importer.JsonImporter
import com.lx.tracklist.data.importer.MalXmlImporter
import com.lx.tracklist.data.importer.TachiyomiImporter
import com.lx.tracklist.data.importer.jellyfin.JellyfinBackupReader
import com.lx.tracklist.data.local.CoverCacheManager
import com.lx.tracklist.data.local.StorageFileInfo
import com.lx.tracklist.data.local.StorageHelper
import com.lx.tracklist.data.remote.AppUpdateChecker
import com.lx.tracklist.data.remote.AppUpdateDownloader
import com.lx.tracklist.data.remote.AppUpdateStatus
import com.lx.tracklist.data.remote.BookSyncManager
import com.lx.tracklist.data.remote.JikanSyncManager
import com.lx.tracklist.data.remote.MusicSyncManager
import com.lx.tracklist.data.remote.SoftwareSyncManager
import com.lx.tracklist.data.remote.SyncJob
import com.lx.tracklist.data.remote.TachiyomiResolverManager
import com.lx.tracklist.data.remote.TmdbSyncManager
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.data.model.effectiveMediaType
import com.lx.tracklist.data.model.validateCustomCategoryName
import com.lx.tracklist.data.repository.ConflictStrategy
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Result of reading an import file: a Jellyfin library/user picker, parsed entries for the category picker,
 * or a passkey-encrypted backup that needs its passkey before it can be read.
 */
sealed interface PreparedImport {
    data class Jellyfin(val preview: JellyfinImportPreview) : PreparedImport
    data class Parsed(val result: JsonImportResult) : PreparedImport
    data class Encrypted(val envelope: EncryptedBackupEnvelope) : PreparedImport
}

/** An encrypted backup waiting for the passkey it was made with. */
data class EncryptedImportPrompt(
    val fileName: String,
    val profileName: String?,
    val envelope: EncryptedBackupEnvelope,
    val isDecrypting: Boolean = false,
    val error: String? = null
)

data class ImportCategoryGroup(
    val key: String,
    val displayName: String,
    val parentCategoryName: String? = null,
    val isSubCategory: Boolean = false,
    val isCustomCategory: Boolean = false,
    val mediaType: MediaType? = null,
    val customCategoryName: String? = null,
    val subCategoryName: String? = null,
    val count: Int
)

data class ImportPreviewState(
    val sourceName: String,
    val allEntries: List<MediaEntry>,
    val categoryGroups: List<ImportCategoryGroup>,
    val selectedCategoryKeys: Set<String> = emptySet(),
    val isImporting: Boolean = false,
    val isTachiyomiSource: Boolean = false,
    val importFavorites: Boolean = false,
    val importParseErrors: List<String> = emptyList(),
    val customCategories: List<CustomCategory> = emptyList(),
    val subCategories: List<SubCategory> = emptyList(),
    /** Set for a Jellyfin backup: libraries + Jellyfin user replace the category checklist. */
    val jellyfin: JellyfinImportPreview? = null
) {
    val totalCount: Int get() = jellyfin?.totalCount ?: allEntries.size
    private val normalizedSelectedKeys: Set<String> by lazy { normalizeCategoryKeys(selectedCategoryKeys) }
    val selectedCount: Int get() = jellyfin?.selectedCount ?: allEntries.count { entry ->
        isCategoryKeySelected(entry, normalizedSelectedKeys)
    }
}

fun getCategoryKeyForEntry(entry: MediaEntry): String {
    val baseKey = if (!entry.customCategory.isNullOrBlank()) {
        "CUSTOM:${entry.customCategory.trim()}"
    } else {
        "TYPE:${entry.mediaType.name}"
    }
    return if (!entry.subCategory.isNullOrBlank()) {
        "$baseKey:SUB:${entry.subCategory.trim()}"
    } else {
        baseKey
    }
}

internal fun normalizeCategoryKeys(keys: Iterable<String>): Set<String> =
    keys.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }

internal fun isCategoryKeySelected(entry: MediaEntry, normalizedSelectedKeys: Set<String>): Boolean =
    normalizedSelectedKeys.contains(getCategoryKeyForEntry(entry).lowercase(Locale.ROOT))

private fun appendGroupsForCategory(
    groups: MutableList<ImportCategoryGroup>,
    baseKey: String,
    categoryKeyForSubLookup: String,
    displayTitle: String,
    isCustomCategory: Boolean,
    mediaType: MediaType?,
    customCategoryName: String?,
    categoryEntries: List<MediaEntry>,
    definedSubCategories: List<SubCategory>
) {
    if (categoryEntries.isEmpty()) return

    val definedForCategory = definedSubCategories
        .filter { it.categoryKey.trim().equals(categoryKeyForSubLookup, ignoreCase = true) }
        .map { it.name.trim() }
        .filter { it.isNotBlank() }
    val definedLookup = definedForCategory.associateBy { it.lowercase(Locale.ROOT) }

    val entrySubNames = categoryEntries.mapNotNull { it.subCategory?.trim() }
        .filter { it.isNotBlank() }

    val subCatNames = (definedForCategory + entrySubNames)
        .distinctBy { it.lowercase(Locale.ROOT) }
        .sortedWith(String.CASE_INSENSITIVE_ORDER)

    if (subCatNames.isEmpty()) {
        groups.add(
            ImportCategoryGroup(
                key = baseKey,
                displayName = displayTitle,
                isCustomCategory = isCustomCategory,
                isSubCategory = false,
                mediaType = mediaType,
                customCategoryName = customCategoryName,
                count = categoryEntries.size
            )
        )
        return
    }

    for (subName in subCatNames) {
        val canonicalSubName = definedLookup[subName.lowercase(Locale.ROOT)] ?: subName
        val count = categoryEntries.count { it.subCategory?.trim().equals(canonicalSubName, ignoreCase = true) }
        val isDefined = definedLookup.containsKey(subName.lowercase(Locale.ROOT))
        if (count > 0 || isDefined) {
            groups.add(
                ImportCategoryGroup(
                    key = "$baseKey:SUB:$canonicalSubName",
                    displayName = canonicalSubName,
                    parentCategoryName = displayTitle,
                    isCustomCategory = isCustomCategory,
                    isSubCategory = true,
                    mediaType = mediaType,
                    customCategoryName = customCategoryName,
                    subCategoryName = canonicalSubName,
                    count = count
                )
            )
        }
    }

    val uncategorizedCount = categoryEntries.count { it.subCategory.isNullOrBlank() }
    if (uncategorizedCount > 0) {
        groups.add(
            ImportCategoryGroup(
                key = baseKey,
                displayName = "$displayTitle (Uncategorized)",
                parentCategoryName = displayTitle,
                isCustomCategory = isCustomCategory,
                isSubCategory = false,
                mediaType = mediaType,
                customCategoryName = customCategoryName,
                count = uncategorizedCount
            )
        )
    }
}

fun buildCategoryGroups(
    entries: List<MediaEntry>,
    definedSubCategories: List<SubCategory> = emptyList()
): List<ImportCategoryGroup> {
    val groups = mutableListOf<ImportCategoryGroup>()

    // 1. Built-in types
    for (type in MediaType.entries) {
        val typeEntries = entries.filter { it.customCategory.isNullOrBlank() && it.mediaType == type }
        appendGroupsForCategory(
            groups = groups,
            baseKey = "TYPE:${type.name}",
            categoryKeyForSubLookup = type.name,
            displayTitle = type.displayName,
            isCustomCategory = false,
            mediaType = type,
            customCategoryName = null,
            categoryEntries = typeEntries,
            definedSubCategories = definedSubCategories
        )
    }

    // 2. Custom categories
    val customCatNames = entries.mapNotNull { it.customCategory?.trim() }
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .sortedWith(String.CASE_INSENSITIVE_ORDER)

    for (catName in customCatNames) {
        val catEntries = entries.filter { it.customCategory?.trim().equals(catName, ignoreCase = true) }
        appendGroupsForCategory(
            groups = groups,
            baseKey = "CUSTOM:$catName",
            categoryKeyForSubLookup = catName,
            displayTitle = catName,
            isCustomCategory = true,
            mediaType = null,
            customCategoryName = catName,
            categoryEntries = catEntries,
            definedSubCategories = definedSubCategories
        )
    }

    return groups
}

data class ExportCategorySection(
    val parentKey: String,
    val displayName: String,
    val isCustomCategory: Boolean,
    val mediaType: MediaType?,
    val customCategoryName: String? = null,
    val items: List<ImportCategoryGroup>
) {
    val hasSubCategories: Boolean get() = items.any { it.isSubCategory }
    val totalCount: Int get() = items.sumOf { it.count }
    val allKeys: Set<String> get() = items.map { it.key }.toSet()
}

fun buildExportCategorySections(groups: List<ImportCategoryGroup>): List<ExportCategorySection> {
    val grouped = LinkedHashMap<String, MutableList<ImportCategoryGroup>>()
    for (group in groups) {
        val parentKey = if (group.isCustomCategory) {
            "CUSTOM:${group.customCategoryName ?: group.displayName}"
        } else {
            "TYPE:${group.mediaType?.name ?: group.displayName}"
        }
        grouped.getOrPut(parentKey.lowercase(Locale.ROOT)) { mutableListOf() }.add(group)
    }
    return grouped.values.map { list ->
        val first = list.first()
        val parentKey = if (first.isCustomCategory) {
            "CUSTOM:${first.customCategoryName ?: first.displayName}"
        } else {
            "TYPE:${first.mediaType?.name ?: first.displayName}"
        }
        val title = first.parentCategoryName
            ?: first.customCategoryName
            ?: first.mediaType?.displayName
            ?: first.displayName
        ExportCategorySection(
            parentKey = parentKey,
            displayName = title,
            isCustomCategory = first.isCustomCategory,
            mediaType = first.mediaType,
            customCategoryName = first.customCategoryName,
            items = list
        )
    }
}

enum class ExportDestination {
    HOME_OUTPUT_FOLDER,
    CUSTOM_FILE
}

data class ExportPreviewState(
    val destination: ExportDestination = ExportDestination.HOME_OUTPUT_FOLDER,
    val allEntries: List<MediaEntry>,
    val categoryGroups: List<ImportCategoryGroup>,
    val selectedCategoryKeys: Set<String> = emptySet(),
    val subCategories: List<SubCategory> = emptyList(),
    val isExporting: Boolean = false
) {
    private val normalizedSelectedKeys: Set<String> by lazy { normalizeCategoryKeys(selectedCategoryKeys) }
    val sections: List<ExportCategorySection> by lazy { buildExportCategorySections(categoryGroups) }
    val totalCount: Int get() = allEntries.size
    val selectedCount: Int get() = allEntries.count { isCategoryKeySelected(it, normalizedSelectedKeys) }
    val isAllSelected: Boolean
        get() = categoryGroups.isNotEmpty() &&
            categoryGroups.all { normalizedSelectedKeys.contains(it.key.lowercase(Locale.ROOT)) }

    fun isKeySelected(key: String): Boolean = normalizedSelectedKeys.contains(key.lowercase(Locale.ROOT))

    fun getFilteredEntries(): List<MediaEntry> = allEntries.filter { isCategoryKeySelected(it, normalizedSelectedKeys) }
}

internal fun formatImportStatusMessage(
    inserted: Int,
    updated: Int,
    skipped: Int,
    parseErrorNote: String? = null
): String {
    val summary = "Imported $inserted new • updated $updated • skipped $skipped"
    return if (!parseErrorNote.isNullOrBlank()) "$summary ($parseErrorNote)" else summary
}

data class SettingsUiState(
    val selectedConflictStrategy: ConflictStrategy = ConflictStrategy.MERGE,
    val isImporting: Boolean = false,
    val isExporting: Boolean = false,
    val isPreparingImport: Boolean = false,
    val isPreparingExport: Boolean = false,
    val importPreview: ImportPreviewState? = null,
    val exportPreview: ExportPreviewState? = null,
    val statusMessage: String? = null,
    val isErrorMessage: Boolean = false,
    val hasStoragePermission: Boolean = false,
    val inputFiles: List<StorageFileInfo> = emptyList(),
    val homeFolderPath: String = "",
    val customCategories: List<CustomCategory> = emptyList(),
    val allSubCategories: List<SubCategory> = emptyList(),
    val activeUser: UserProfile = UserProfile(id = 1L, name = "Main Profile", isDefault = true),
    val allUsers: List<UserProfile> = emptyList(),
    val isSwipeToSwitchTabsEnabled: Boolean = true,
    val isTachiyomiImportAsFavorites: Boolean = false,
    val coverCacheSizeFormatted: String = "0 B",
    val coverCacheCount: Int = 0,
    val isClearingCoverCache: Boolean = false,
    val isReindexingCovers: Boolean = false,
    val reindexProgress: Float = 0f,
    val reindexStatusText: String? = null,
    val updateStatus: AppUpdateStatus = AppUpdateStatus.Idle,
    val isMalConnected: Boolean = false,
    val isMalConnecting: Boolean = false,
    val malUsername: String? = null,
    val malPictureUrl: String? = null,
    val isMalAutoSyncEnabled: Boolean = true,
    val malLastSyncFormatted: String? = null,
    val isMalConfigured: Boolean = false,
    val duplicateMergePreview: List<com.lx.tracklist.data.repository.DuplicateMergePair>? = null,
    val isScanningDuplicates: Boolean = false,
    val isMergingDuplicates: Boolean = false,
    val refetchEntryCounts: Map<SyncJob, Int> = emptyMap(),
    val encryptedImportPrompt: EncryptedImportPrompt? = null,
    /** The active profile's automatic backup settings (every profile has its own). */
    val autoBackup: AutoBackupSettings = AutoBackupSettings(),
    /** Run progress, for whichever profile is being backed up. */
    val autoBackupRun: AutoBackupState = AutoBackupState(),
    val autoBackupFolderPath: String = "",
    val defaultAutoBackupFolderPath: String = ""
)

class SettingsViewModel(
    private val repository: MediaRepository,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle()
) : ViewModel() {

    companion object {
        internal const val KEY_PENDING_EXPORT_CATEGORY_KEYS = "pending_export_category_keys"
        internal const val PENDING_EXPORT_LOST_MESSAGE =
            "Export category selection was lost. Please select categories again before saving."

        internal fun resolveDisplayName(context: Context, uri: Uri): String {
            val queried = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && cursor.moveToFirst()) cursor.getString(nameIdx) else null
                }
            }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }
            if (queried != null) return queried

            val fallbackSegment = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.startsWith("msf:", ignoreCase = true) }
            return fallbackSegment ?: (uri.lastPathSegment?.trim()?.takeIf { it.isNotBlank() } ?: "Selected File")
        }

        internal const val UNSUPPORTED_ZIP_ERROR = "Not a supported backup file"
        internal const val JELLYFIN_IMPORT_ALL_SKIP_NOTE = "Jellyfin backups must be imported one at a time"

        /** A Jellyfin backup zip becomes a library/user picker preview; anything else returns null. */
        internal fun readJellyfinPreviewOrNull(bytes: ByteArray): JellyfinImportPreview? {
            if (!JellyfinBackupReader.isJellyfinBackup(bytes)) return null
            return JellyfinImportPreview.create(JellyfinBackupReader.read(bytes))
        }

        /** File variant: detects and reads the backup through the zip directory, never loading the whole file. */
        internal fun readJellyfinPreviewOrNull(file: java.io.File): JellyfinImportPreview? {
            if (!JellyfinBackupReader.isJellyfinBackup(file)) return null
            return JellyfinImportPreview.create(JellyfinBackupReader.read(file))
        }

        /** True when [file] starts with the zip signature; reads only its first 4 bytes. */
        internal fun isZipFile(file: java.io.File): Boolean = JellyfinBackupReader.looksLikeZip(file)

        /**
         * Prepares an import from a local file. Zips are never read into memory: a Jellyfin backup becomes a
         * library/user picker, any other zip is rejected; other files go through content sniffing.
         */
        internal fun prepareImportFromFile(
            file: java.io.File,
            fileName: String,
            importAsFavorites: Boolean
        ): PreparedImport {
            if (isZipFile(file)) {
                val jellyfin = readJellyfinPreviewOrNull(file) ?: return PreparedImport.Parsed(
                    JsonImportResult(errors = listOf(UNSUPPORTED_ZIP_ERROR))
                )
                return PreparedImport.Jellyfin(jellyfin)
            }
            val bytes = StorageHelper.openFileInputStream(file).use { it.readBytes() }
            EncryptedBackup.readEnvelope(bytes)?.let { return PreparedImport.Encrypted(it) }
            return PreparedImport.Parsed(parseBytesWithContentSniffing(bytes, fileName, importAsFavorites))
        }

        internal const val ENCRYPTED_IMPORT_ALL_SKIP_NOTE =
            "Encrypted backup: import it on its own to enter its passkey"
        internal const val WRONG_BACKUP_PASSKEY_MESSAGE = "Incorrect passkey for this backup"

        /** Entries (re-targeted at [targetUserId]) and sub-categories that a confirmed import writes. */
        internal fun entriesAndSubCategoriesForImport(
            preview: ImportPreviewState,
            targetUserId: Long
        ): Pair<List<MediaEntry>, List<SubCategory>> {
            val jellyfin = preview.jellyfin
            if (jellyfin != null) {
                val payload = jellyfin.payload()
                val entries = preparePreviewEntriesForImport(
                    entries = payload.entries,
                    importFavorites = false,
                    targetUserId = targetUserId
                )
                return entries to payload.subCategories
            }
            val normalizedSelected = normalizeCategoryKeys(preview.selectedCategoryKeys)
            val selectedEntries = preview.allEntries
                .filter { entry -> isCategoryKeySelected(entry, normalizedSelected) }
            val entries = preparePreviewEntriesForImport(
                entries = selectedEntries,
                importFavorites = preview.importFavorites,
                targetUserId = targetUserId
            )
            return entries to preview.subCategories
        }

        internal fun parseBytesWithContentSniffing(
            bytes: ByteArray,
            fileName: String,
            importAsFavorites: Boolean
        ): JsonImportResult {
            // Jellyfin backups are routed before this point; any other zip is unsupported.
            if (JellyfinBackupReader.looksLikeZip(bytes)) return JsonImportResult(errors = listOf(UNSUPPORTED_ZIP_ERROR))
            val lowerName = fileName.lowercase()
            return when {
                lowerName.endsWith(".tachibk") || lowerName.endsWith(".proto.gz") -> {
                    JsonImportResult(
                        entries = TachiyomiImporter.parse(
                            java.io.ByteArrayInputStream(bytes),
                            importAsFavorites = importAsFavorites
                        )
                    )
                }
                lowerName.endsWith(".xml") || lowerName.endsWith(".xml.gz") -> {
                    JsonImportResult(entries = MalXmlImporter.parse(java.io.ByteArrayInputStream(bytes)))
                }
                lowerName.endsWith(".csv") -> {
                    CsvImporter.parseWithReport(java.io.ByteArrayInputStream(bytes))
                }
                lowerName.endsWith(".json") -> {
                    JsonImporter.parseWithReport(java.io.ByteArrayInputStream(bytes))
                }
                lowerName.endsWith(".gz") -> parseGzipByHeaderSniffing(bytes, importAsFavorites)
                else -> sniffUnrecognizedExtension(bytes, importAsFavorites)
            }
        }

        private fun parseGzipByHeaderSniffing(
            bytes: ByteArray,
            importAsFavorites: Boolean
        ): JsonImportResult {
            val isXmlPayload = runCatching {
                java.util.zip.GZIPInputStream(java.io.ByteArrayInputStream(bytes)).use { gz ->
                    val probe = ByteArray(256)
                    val count = gz.read(probe)
                    if (count > 0) {
                        probe.decodeToString(0, count).trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("<")
                    } else false
                }
            }.getOrDefault(false)

            if (isXmlPayload) {
                return JsonImportResult(entries = MalXmlImporter.parse(java.io.ByteArrayInputStream(bytes)))
            }
            val tachiyomiEntries = runCatching {
                TachiyomiImporter.parse(java.io.ByteArrayInputStream(bytes), importAsFavorites = importAsFavorites)
            }.getOrNull()
            if (tachiyomiEntries != null && tachiyomiEntries.isNotEmpty()) {
                return JsonImportResult(entries = tachiyomiEntries)
            }
            return JsonImportResult(entries = MalXmlImporter.parse(java.io.ByteArrayInputStream(bytes)))
        }

        private fun sniffUnrecognizedExtension(
            bytes: ByteArray,
            importAsFavorites: Boolean
        ): JsonImportResult {
            val isGzip = bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
            if (isGzip) {
                return parseGzipByHeaderSniffing(bytes, importAsFavorites)
            }
            val textPrefix = bytes.copyOf(minOf(bytes.size, 512))
                .toString(Charsets.UTF_8)
                .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            return when {
                textPrefix.startsWith("{") || textPrefix.startsWith("[") -> {
                    JsonImporter.parseWithReport(java.io.ByteArrayInputStream(bytes))
                }
                textPrefix.startsWith("<") -> {
                    JsonImportResult(entries = MalXmlImporter.parse(java.io.ByteArrayInputStream(bytes)))
                }
                else -> {
                    CsvImporter.parseWithReport(java.io.ByteArrayInputStream(bytes))
                }
            }
        }

        internal fun preparePreviewEntriesForImport(
            entries: List<MediaEntry>,
            importFavorites: Boolean,
            targetUserId: Long
        ): List<MediaEntry> = entries.map { entry ->
            val base = entry.copy(id = 0L, userId = targetUserId)
            val isTachiyomiEntry =
                ExternalSources.canonical(base.externalSource, base.externalId) == ExternalSources.TACHIYOMI
            if (isTachiyomiEntry) {
                base.copy(isFavorite = importFavorites || entry.isFavorite)
            } else {
                base
            }
        }
    }

    val jikanSyncState = JikanSyncManager.syncState
    val tmdbSyncState = TmdbSyncManager.syncState
    val bookSyncState = BookSyncManager.syncState
    val gameSyncState = com.lx.tracklist.data.remote.GameSyncManager.syncState
    val musicSyncState = MusicSyncManager.syncState
    val softwareSyncState = SoftwareSyncManager.syncState
    val malSyncState = com.lx.tracklist.data.remote.mal.MalSyncManager.syncState
    val tachiyomiResolveState = TachiyomiResolverManager.resolveState

    val jikanLastResult = JikanSyncManager.lastResult
    val tmdbLastResult = TmdbSyncManager.lastResult
    val bookLastResult = BookSyncManager.lastResult
    val gameLastResult = com.lx.tracklist.data.remote.GameSyncManager.lastResult
    val musicLastResult = MusicSyncManager.lastResult
    val softwareLastResult = SoftwareSyncManager.lastResult
    val malLastResult = com.lx.tracklist.data.remote.mal.MalSyncManager.lastResult
    val tachiyomiResolveLastResult = TachiyomiResolverManager.lastResult

    private val _uiState = MutableStateFlow(SettingsUiState(selectedConflictStrategy = repository.getConflictStrategy()))
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(AutoBackupManager.state, repository.activeUser) { run, user -> run to run.settingsFor(user.id) }
                .collect { (run, settings) ->
                    _uiState.update { state ->
                        state.copy(
                            autoBackup = settings,
                            autoBackupRun = run,
                            autoBackupFolderPath = autoBackupFolderPath(settings.customFolderPath, state.homeFolderPath)
                        )
                    }
                }
        }
        viewModelScope.launch {
            repository.customCategories.collect { cats ->
                _uiState.update { it.copy(customCategories = cats) }
            }
        }
        viewModelScope.launch {
            repository.allSubCategories.collect { subCats ->
                _uiState.update { it.copy(allSubCategories = subCats) }
            }
        }
        viewModelScope.launch {
            repository.activeUser.collect { user ->
                _uiState.update { state ->
                    state.copy(
                        activeUser = user,
                        selectedConflictStrategy = repository.getConflictStrategy(user.id)
                    )
                }
                refreshMalStatus()
            }
        }
        viewModelScope.launch {
            com.lx.tracklist.data.remote.mal.MalAuthManager.authEvents.collect { authResult ->
                refreshMalStatus()
                if (authResult.profileId == _uiState.value.activeUser.id) {
                    if (authResult.success) {
                        _uiState.update {
                            it.copy(
                                isMalConnecting = false,
                                statusMessage = "Connected to MyAnimeList as @${authResult.username}",
                                isErrorMessage = false
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isMalConnecting = false,
                                statusMessage = authResult.errorMessage ?: "MAL connection failed",
                                isErrorMessage = true
                            )
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            repository.allUsers.collect { users ->
                _uiState.update { state ->
                    state.copy(allUsers = users)
                }
            }
        }
        viewModelScope.launch {
            repository.isSwipeToSwitchTabsEnabled.collect { enabled ->
                _uiState.update { it.copy(isSwipeToSwitchTabsEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            repository.isTachiyomiImportAsFavorites.collect { enabled ->
                _uiState.update { it.copy(isTachiyomiImportAsFavorites = enabled) }
            }
        }
        viewModelScope.launch {
            repository.getAllEntries().collect { entries ->
                val counts = mapOf(
                    SyncJob.JIKAN to entries.count { JikanSyncManager.isMalSource(it) && it.title.isNotBlank() },
                    SyncJob.TMDB to entries.count { TmdbSyncManager.isTmdbSource(it) && it.title.isNotBlank() },
                    SyncJob.BOOKS to entries.count { BookSyncManager.isBookSource(it) && it.title.isNotBlank() },
                    SyncJob.GAMES to entries.count { com.lx.tracklist.data.remote.GameSyncManager.isGameSource(it) && it.title.isNotBlank() },
                    SyncJob.MUSIC to entries.count { MusicSyncManager.isMusicSource(it) && it.title.isNotBlank() },
                    SyncJob.SOFTWARE to entries.count { SoftwareSyncManager.isSoftwareSource(it) && it.title.isNotBlank() }
                )
                _uiState.update { it.copy(refetchEntryCounts = counts) }
            }
        }
    }

    fun startJikanSync(
        context: Context,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false
    ) {
        val user = _uiState.value.activeUser
        JikanSyncManager.startSync(
            context = context,
            repository = repository,
            forceRefresh = forceRefresh,
            targetProfileId = user.id,
            targetProfileName = user.name,
            replaceCustomCovers = replaceCustomCovers
        )
    }

    fun cancelJikanSync(context: Context? = null) {
        JikanSyncManager.cancelSync(context)
    }

    fun startTmdbSync(
        context: Context,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false
    ) {
        val user = _uiState.value.activeUser
        TmdbSyncManager.startSync(
            context = context,
            repository = repository,
            forceRefresh = forceRefresh,
            targetProfileId = user.id,
            targetProfileName = user.name,
            replaceCustomCovers = replaceCustomCovers
        )
    }

    fun cancelTmdbSync(context: Context? = null) {
        TmdbSyncManager.cancelSync(context)
    }

    fun startBookSync(
        context: Context,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false
    ) {
        val user = _uiState.value.activeUser
        BookSyncManager.startSync(
            context = context,
            repository = repository,
            forceRefresh = forceRefresh,
            targetProfileId = user.id,
            targetProfileName = user.name,
            replaceCustomCovers = replaceCustomCovers
        )
    }

    fun cancelBookSync(context: Context? = null) {
        BookSyncManager.cancelSync(context)
    }

    fun startGameSync(
        context: Context,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false
    ) {
        val user = _uiState.value.activeUser
        com.lx.tracklist.data.remote.GameSyncManager.syncLibrary(
            context = context,
            repository = repository,
            profileId = user.id,
            profileName = user.name,
            forceRefresh = forceRefresh,
            replaceCustomCovers = replaceCustomCovers
        )
    }

    fun cancelGameSync(context: Context? = null) {
        com.lx.tracklist.data.remote.GameSyncManager.cancelSync(context)
    }

    fun startMusicSync(
        context: Context,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false
    ) {
        val user = _uiState.value.activeUser
        MusicSyncManager.syncLibrary(
            context = context,
            repository = repository,
            profileId = user.id,
            profileName = user.name,
            forceRefresh = forceRefresh,
            replaceCustomCovers = replaceCustomCovers
        )
    }

    fun cancelMusicSync(context: Context? = null) {
        MusicSyncManager.cancelSync(context)
    }

    fun startSoftwareSync(
        context: Context,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false
    ) {
        val user = _uiState.value.activeUser
        SoftwareSyncManager.syncLibrary(
            context = context,
            repository = repository,
            profileId = user.id,
            profileName = user.name,
            forceRefresh = forceRefresh,
            replaceCustomCovers = replaceCustomCovers
        )
    }

    fun cancelSoftwareSync(context: Context? = null) {
        SoftwareSyncManager.cancelSync(context)
    }

    fun startTachiyomiResolution(context: Context) {
        val user = _uiState.value.activeUser
        TachiyomiResolverManager.startResolution(
            context = context,
            repository = repository,
            targetProfileId = user.id,
            targetProfileName = user.name
        )
    }

    fun cancelTachiyomiResolution(context: Context) {
        TachiyomiResolverManager.cancelResolution(context)
    }

    fun onAppResumed(context: Context = LXApplication.instance.applicationContext) {
        refreshMalStatus(context)
        checkStorageStatus(context)
        if (_uiState.value.isMalConnecting) {
            viewModelScope.launch {
                kotlinx.coroutines.delay(2500L)
                if (_uiState.value.isMalConnecting && !_uiState.value.isMalConnected) {
                    _uiState.update { it.copy(isMalConnecting = false) }
                }
            }
        }
    }

    fun refreshMalStatus(context: Context = LXApplication.instance.applicationContext) {
        val user = _uiState.value.activeUser
        val store = com.lx.tracklist.data.remote.mal.MalTokenStore(context)
        val isConn = store.isLoggedIn(user.id)
        val username = store.getMalUsername(user.id)
        val pic = store.getMalPictureUrl(user.id)
        val autoSync = store.isAutoSyncEnabled(user.id)
        val lastSync = store.getLastSyncTimestamp(user.id)
        val lastSyncStr = if (lastSync > 0) {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
            sdf.format(java.util.Date(lastSync))
        } else null
        val configured = com.lx.tracklist.data.remote.mal.MalAuthManager.isConfigured()

        _uiState.update {
            it.copy(
                isMalConnecting = if (isConn) false else it.isMalConnecting,
                isMalConnected = isConn,
                malUsername = username,
                malPictureUrl = pic,
                isMalAutoSyncEnabled = autoSync,
                malLastSyncFormatted = lastSyncStr,
                isMalConfigured = configured
            )
        }
    }

    fun startMalAuth(context: Context) {
        val user = _uiState.value.activeUser
        _uiState.update { it.copy(isMalConnecting = true) }
        val result = com.lx.tracklist.data.remote.mal.MalAuthManager.startOAuth(context, user.id)
        result.onFailure { err ->
            _uiState.update {
                it.copy(
                    isMalConnecting = false,
                    statusMessage = err.message ?: "Failed to start MAL authorization",
                    isErrorMessage = true
                )
            }
        }
    }

    fun disconnectMal(context: Context = LXApplication.instance.applicationContext) {
        val user = _uiState.value.activeUser
        com.lx.tracklist.data.remote.mal.MalTokenStore(context).clear(user.id)
        refreshMalStatus(context)
        _uiState.update {
            it.copy(
                statusMessage = "Disconnected from MyAnimeList",
                isErrorMessage = false
            )
        }
    }

    fun setMalAutoSync(enabled: Boolean, context: Context = LXApplication.instance.applicationContext) {
        val user = _uiState.value.activeUser
        com.lx.tracklist.data.remote.mal.MalTokenStore(context).setAutoSyncEnabled(user.id, enabled)
        refreshMalStatus(context)
    }

    fun startMalPull(context: Context) {
        val user = _uiState.value.activeUser
        val strategy = repository.getConflictStrategy(user.id)
        com.lx.tracklist.data.remote.mal.MalSyncManager.startFullPull(
            context = context,
            userId = user.id,
            repository = repository,
            strategy = strategy
        )
    }

    fun cancelMalPull() {
        com.lx.tracklist.data.remote.mal.MalSyncManager.cancelSync()
    }

    fun updateStartupDefaults(
        profileId: Long,
        defaultMediaType: MediaType?,
        defaultCustomCategory: String?,
        defaultSubCategory: String?,
        defaultStatus: MediaStatus?
    ) {
        viewModelScope.launch {
            repository.updateProfileStartupDefaults(
                profileId = profileId,
                defaultMediaType = defaultMediaType,
                defaultCustomCategory = defaultCustomCategory,
                defaultSubCategory = defaultSubCategory,
                defaultStatus = defaultStatus
            )
            val profileName = _uiState.value.allUsers.firstOrNull { it.id == profileId }?.name ?: "Profile"
            val categoryLabel = defaultCustomCategory ?: (defaultMediaType ?: MediaType.ANIME).displayName
            val tabLabel = defaultSubCategory ?: (defaultStatus?.getDisplayLabel(defaultMediaType ?: MediaType.ANIME) ?: "All")
            _uiState.update {
                it.copy(
                    statusMessage = "Startup defaults updated for \"$profileName\" ($categoryLabel • $tabLabel)",
                    isErrorMessage = false
                )
            }
        }
    }

    fun resetStartupDefaults(profileId: Long) {
        updateStartupDefaults(
            profileId = profileId,
            defaultMediaType = MediaType.ANIME,
            defaultCustomCategory = null,
            defaultSubCategory = null,
            defaultStatus = null
        )
    }

    fun setSwipeToSwitchTabsEnabled(enabled: Boolean) {
        repository.setSwipeToSwitchTabsEnabled(enabled)
    }

    fun updatePassKey(newPassKey: String?) {
        viewModelScope.launch {
            val user = _uiState.value.activeUser
            repository.updatePassKey(user.id, newPassKey)
            _uiState.update {
                it.copy(
                    statusMessage = if (newPassKey != null) "Passkey updated successfully for \"${user.name}\"" else "Passkey removed for \"${user.name}\"",
                    isErrorMessage = false
                )
            }
        }
    }

    fun setTachiyomiImportAsFavorites(enabled: Boolean) {
        repository.setTachiyomiImportAsFavorites(enabled)
    }

    fun setImportFavorites(enabled: Boolean) {
        _uiState.update { state ->
            val preview = state.importPreview ?: return@update state
            state.copy(importPreview = preview.copy(importFavorites = enabled))
        }
    }

    fun addCustomCategory(
        name: String,
        isWatchType: Boolean,
        trackingUnit: TrackingUnit = TrackingUnit.CHAPTERS,
        colorHex: String = "#A7EF60",
        mediaType: MediaType? = null
    ) {
        val trimmed = name.trim()
        val validationError = validateCustomCategoryName(
            trimmed,
            _uiState.value.customCategories.map { it.name }
        )
        if (validationError != null) {
            _uiState.update {
                it.copy(
                    statusMessage = validationError,
                    isErrorMessage = true
                )
            }
            return
        }
        val resolvedType = mediaType ?: if (isWatchType) MediaType.ANIME else MediaType.MANGA
        viewModelScope.launch {
            repository.addCustomCategory(
                name = trimmed,
                isWatchType = resolvedType.isWatchType,
                trackingUnit = trackingUnit,
                colorHex = colorHex,
                mediaType = resolvedType
            )
            _uiState.update {
                it.copy(
                    statusMessage = "Created custom category \"$trimmed\"",
                    isErrorMessage = false
                )
            }
        }
    }

    fun updateCustomCategory(
        category: CustomCategory,
        mediaType: MediaType,
        trackingUnit: TrackingUnit,
        colorHex: String
    ) {
        viewModelScope.launch {
            repository.updateCustomCategory(
                category.copy(
                    mediaType = mediaType,
                    isWatchType = mediaType.isWatchType,
                    trackingUnit = trackingUnit,
                    colorHex = colorHex
                )
            )
            _uiState.update {
                it.copy(
                    statusMessage = "Updated custom category \"${category.name}\"",
                    isErrorMessage = false
                )
            }
        }
    }

    /** Saves the profile order (Settings → Profile Order); [orderedIds] lists every profile, first first. */
    fun reorderProfiles(orderedIds: List<Long>) {
        viewModelScope.launch {
            repository.reorderUsers(orderedIds)
        }
    }

    /** Puts the profiles back in the order they were created. */
    fun resetProfileOrder() {
        reorderProfiles(ProfileOrdering.creationOrderIds(_uiState.value.allUsers))
    }

    suspend fun countEntriesInCustomCategory(category: CustomCategory): Int {
        val targetUserId = if (category.userId > 0L) category.userId else _uiState.value.activeUser.id
        return repository.countEntriesInCustomCategory(category.name, targetUserId)
    }

    fun deleteCustomCategory(category: CustomCategory, deleteEntries: Boolean = false) {
        viewModelScope.launch {
            repository.deleteCustomCategory(category, deleteEntries = deleteEntries)
            val affected = _uiState.value.allUsers.filter { it.defaultCustomCategory.equals(category.name, ignoreCase = true) }
            val fallbackType = category.effectiveMediaType()
            for (p in affected) {
                repository.updateUser(p.copy(defaultCustomCategory = null, defaultMediaType = fallbackType, defaultSubCategory = null))
            }
            _uiState.update {
                it.copy(
                    statusMessage = "Deleted category \"${category.name}\"",
                    isErrorMessage = false
                )
            }
        }
    }

    fun checkStorageStatus(context: Context) {
        val hasPerm = StorageHelper.hasStoragePermission(context)
        val files = if (hasPerm) StorageHelper.listInputFiles() else emptyList()
        val path = if (hasPerm) StorageHelper.getBaseDir().absolutePath else "/storage/emulated/0/LXTrackList"

        _uiState.update {
            it.copy(
                hasStoragePermission = hasPerm,
                inputFiles = files,
                homeFolderPath = path,
                defaultAutoBackupFolderPath = defaultAutoBackupFolderPath(path),
                autoBackupFolderPath = autoBackupFolderPath(it.autoBackup.customFolderPath, path)
            )
        }
        refreshCoverCacheStats(context)
    }

    private fun defaultAutoBackupFolderPath(homeFolderPath: String): String =
        "${homeFolderPath.ifBlank { "/storage/emulated/0/LXTrackList" }.trimEnd('/')}/autobackup"

    private fun autoBackupFolderPath(customPath: String?, homeFolderPath: String): String =
        customPath ?: defaultAutoBackupFolderPath(homeFolderPath)

    // Automatic backup settings belong to the active profile only.
    fun setAutoBackupEnabled(context: Context, enabled: Boolean) {
        AutoBackupManager.setEnabled(context, repository.activeUser.value.id, enabled)
    }

    fun setAutoBackupInterval(context: Context, interval: AutoBackupInterval) {
        AutoBackupManager.setInterval(context, repository.activeUser.value.id, interval)
    }

    fun setAutoBackupMaxCount(context: Context, maxBackups: Int) {
        AutoBackupManager.setMaxBackups(context, repository.activeUser.value.id, maxBackups)
    }

    fun setAutoBackupFolder(context: Context, path: String?) {
        AutoBackupManager.setCustomFolder(context, repository.activeUser.value.id, path)
        _uiState.update {
            it.copy(
                statusMessage = if (path.isNullOrBlank()) "Auto backup folder reset to default." else "Auto backup folder updated.",
                isErrorMessage = false
            )
        }
    }

    fun setCustomStoragePath(context: Context, path: String?) {
        StorageHelper.setCustomStoragePath(context, path)
        checkStorageStatus(context)
        _uiState.update {
            it.copy(
                statusMessage = if (path.isNullOrBlank()) "Storage location reset to default." else "Storage location updated.",
                isErrorMessage = false
            )
        }
    }

    fun refreshCoverCacheStats(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val sizeBytes = CoverCacheManager.getCacheSizeBytes(context)
            val count = CoverCacheManager.getCachedFileCount(context)
            val formatted = CoverCacheManager.formatBytes(sizeBytes)
            _uiState.update {
                it.copy(
                    coverCacheSizeFormatted = formatted,
                    coverCacheCount = count
                )
            }
        }
    }

    fun clearCoverCache(context: Context) {
        if (_uiState.value.isClearingCoverCache || _uiState.value.isReindexingCovers) return
        _uiState.update { it.copy(isClearingCoverCache = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                CoverCacheManager.clearCache(context)
                val sizeBytes = CoverCacheManager.getCacheSizeBytes(context)
                val count = CoverCacheManager.getCachedFileCount(context)
                val formatted = CoverCacheManager.formatBytes(sizeBytes)
                _uiState.update {
                    it.copy(
                        coverCacheSizeFormatted = formatted,
                        coverCacheCount = count,
                        isClearingCoverCache = false,
                        statusMessage = "All cover image cache cleared",
                        isErrorMessage = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isClearingCoverCache = false,
                        statusMessage = "Couldn't clear image cache: ${e.message ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun clearUnlinkedCoverCache(context: Context) {
        if (_uiState.value.isClearingCoverCache || _uiState.value.isReindexingCovers) return
        _uiState.update { it.copy(isClearingCoverCache = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val allEntries = repository.getAllEntriesAllUsersSync()
                val allProfiles = repository.getAllUsersSync()
                val activeUrls = mutableSetOf<String>()
                allEntries.forEach { entry ->
                    entry.coverImageUri?.trim()?.let { if (it.isNotBlank()) activeUrls.add(it) }
                }
                allProfiles.forEach { profile ->
                    profile.avatarImageUri?.trim()?.let { if (it.isNotBlank()) activeUrls.add(it) }
                }

                val stats = CoverCacheManager.clearUnlinkedCache(context, activeUrls)
                val formatted = CoverCacheManager.formatBytes(stats.remainingBytes)
                val freedFormatted = CoverCacheManager.formatBytes(stats.freedBytes)
                _uiState.update {
                    it.copy(
                        coverCacheSizeFormatted = formatted,
                        coverCacheCount = stats.remainingFiles,
                        isClearingCoverCache = false,
                        statusMessage = "Cleared ${stats.freedFiles} unlinked cached files ($freedFormatted freed). Active library covers preserved.",
                        isErrorMessage = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isClearingCoverCache = false,
                        statusMessage = "Couldn't clean up image cache: ${e.message ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun reindexCoverImages(context: Context) {
        if (_uiState.value.isReindexingCovers) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isReindexingCovers = true,
                    reindexProgress = 0f,
                    reindexStatusText = "Scanning entries...",
                    statusMessage = null
                )
            }

            try {
                val allEntries = withContext(Dispatchers.IO) {
                    repository.getAllEntriesSync()
                }

                val result = CoverCacheManager.reindexCovers(context, allEntries) { current, total, success, failed ->
                    val progress = if (total > 0) current.toFloat() / total.toFloat() else 1f
                    _uiState.update {
                        it.copy(
                            reindexProgress = progress,
                            reindexStatusText = "Reindexing: $current / $total ($success cached${if (failed > 0) ", $failed failed" else ""})"
                        )
                    }
                }

                val sizeBytes = withContext(Dispatchers.IO) { CoverCacheManager.getCacheSizeBytes(context) }
                val count = withContext(Dispatchers.IO) { CoverCacheManager.getCachedFileCount(context) }
                val formatted = CoverCacheManager.formatBytes(sizeBytes)

                _uiState.update {
                    it.copy(
                        isReindexingCovers = false,
                        reindexProgress = 1f,
                        reindexStatusText = null,
                        coverCacheSizeFormatted = formatted,
                        coverCacheCount = count,
                        statusMessage = if (result.total == 0) {
                            "No entries with web cover URLs found to reindex"
                        } else {
                            "Reindexed covers: ${result.succeeded} cached successfully${if (result.failed > 0) ", ${result.failed} failed/unreachable" else ""}"
                        },
                        isErrorMessage = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isReindexingCovers = false,
                        reindexProgress = 0f,
                        reindexStatusText = null,
                        statusMessage = "Reindex failed: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun requestStoragePermission(context: Context) {
        StorageHelper.requestStoragePermission(context)
    }

    fun setConflictStrategy(strategy: ConflictStrategy) {
        val userId = _uiState.value.activeUser.id
        repository.setConflictStrategy(strategy, userId)
        _uiState.update { it.copy(selectedConflictStrategy = strategy) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private var updateDownloadJob: kotlinx.coroutines.Job? = null

    fun checkForUpdates() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        viewModelScope.launch {
            _uiState.update { it.copy(updateStatus = AppUpdateStatus.Checking) }
            val result = AppUpdateChecker.checkForUpdate()
            result.fold(
                onSuccess = { info ->
                    _uiState.update {
                        it.copy(
                            updateStatus = if (info.isUpdateAvailable) {
                                AppUpdateStatus.UpdateAvailable(info)
                            } else {
                                AppUpdateStatus.UpToDate(info)
                            }
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            updateStatus = AppUpdateStatus.Error(
                                message = error.message ?: "Failed to connect to GitHub Releases",
                                fallbackUrl = AppUpdateChecker.RELEASES_PAGE_URL
                            )
                        )
                    }
                }
            )
        }
    }

    fun downloadAndInstallUpdate(context: Context) {
        val currentStatus = _uiState.value.updateStatus
        if (currentStatus !is AppUpdateStatus.UpdateAvailable) return
        val downloadUrl = currentStatus.updateInfo.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            return
        }

        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    updateStatus = currentStatus.copy(
                        isDownloading = true,
                        downloadProgress = 0f,
                        downloadedBytes = 0L,
                        totalBytes = 0L,
                        downloadError = null,
                        downloadedFile = null
                    )
                )
            }

            val result = AppUpdateDownloader.downloadApk(
                context = context.applicationContext,
                downloadUrl = downloadUrl,
                version = currentStatus.updateInfo.latestVersion
            ) { downloaded, total ->
                val fraction = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                _uiState.update { state ->
                    val s = state.updateStatus
                    if (s is AppUpdateStatus.UpdateAvailable && s.isDownloading) {
                        state.copy(
                            updateStatus = s.copy(
                                downloadProgress = fraction,
                                downloadedBytes = downloaded,
                                totalBytes = total
                            )
                        )
                    } else state
                }
            }

            result.fold(
                onSuccess = { apkFile ->
                    _uiState.update { state ->
                        val s = state.updateStatus
                        if (s is AppUpdateStatus.UpdateAvailable) {
                            state.copy(
                                updateStatus = s.copy(
                                    isDownloading = false,
                                    downloadProgress = 1f,
                                    downloadedFile = apkFile,
                                    downloadError = null
                                )
                            )
                        } else state
                    }
                    withContext(Dispatchers.Main) {
                        val installResult = AppUpdateDownloader.installApk(context, apkFile)
                        if (installResult.isFailure) {
                            val err = installResult.exceptionOrNull()?.message
                            _uiState.update { it.copy(statusMessage = err) }
                        }
                    }
                },
                onFailure = { error ->
                    if (error is kotlinx.coroutines.CancellationException) return@fold
                    _uiState.update { state ->
                        val s = state.updateStatus
                        if (s is AppUpdateStatus.UpdateAvailable) {
                            state.copy(
                                updateStatus = s.copy(
                                    isDownloading = false,
                                    downloadError = error.message ?: "Failed to download update"
                                )
                            )
                        } else state
                    }
                }
            )
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _uiState.update { state ->
            val s = state.updateStatus
            if (s is AppUpdateStatus.UpdateAvailable) {
                state.copy(
                    updateStatus = s.copy(
                        isDownloading = false,
                        downloadProgress = null,
                        downloadedBytes = 0L,
                        totalBytes = 0L,
                        downloadError = null
                    )
                )
            } else state
        }
    }

    fun installDownloadedUpdate(context: Context) {
        val s = _uiState.value.updateStatus
        if (s is AppUpdateStatus.UpdateAvailable && s.downloadedFile != null) {
            val result = AppUpdateDownloader.installApk(context, s.downloadedFile)
            if (result.isFailure) {
                val err = result.exceptionOrNull()?.message
                _uiState.update { it.copy(statusMessage = err) }
            }
        }
    }

    fun importLocalFile(context: Context, fileInfo: StorageFileInfo) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingImport = true, statusMessage = null) }
            try {
                val prepared = withContext(Dispatchers.IO) {
                    prepareImportFromFile(fileInfo.file, fileInfo.name, _uiState.value.isTachiyomiImportAsFavorites)
                }
                handlePreparedImport(
                    prepared = prepared,
                    sourceName = fileInfo.name,
                    isTachiyomiFileType = fileInfo.fileType.contains("Tachiyomi", ignoreCase = true)
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isPreparingImport = false,
                        statusMessage = "Import failed: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun importAllLocalFiles(context: Context) {
        val files = _uiState.value.inputFiles
        if (files.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingImport = true, statusMessage = null) }
            val allParsedEntries = mutableListOf<MediaEntry>()
            val allParsedCustomCategories = mutableListOf<CustomCategory>()
            val allParsedSubCategories = mutableListOf<SubCategory>()
            val allErrors = mutableListOf<String>()

            withContext(Dispatchers.IO) {
                for (fileInfo in files) {
                    try {
                        // Zips are checked through their directory only; a large backup is never read into memory.
                        if (isZipFile(fileInfo.file)) {
                            val note = if (JellyfinBackupReader.isJellyfinBackup(fileInfo.file)) {
                                JELLYFIN_IMPORT_ALL_SKIP_NOTE
                            } else {
                                UNSUPPORTED_ZIP_ERROR
                            }
                            allErrors.add("${fileInfo.name}: $note")
                            continue
                        }
                        val bytes = StorageHelper.openFileInputStream(fileInfo.file).use { it.readBytes() }
                        if (EncryptedBackup.isEncryptedBackup(bytes)) {
                            allErrors.add("${fileInfo.name}: $ENCRYPTED_IMPORT_ALL_SKIP_NOTE")
                            continue
                        }
                        val parsed = parseBytesForImport(bytes, fileInfo.name)
                        allParsedEntries.addAll(parsed.entries)
                        allParsedCustomCategories.addAll(parsed.customCategories)
                        allParsedSubCategories.addAll(parsed.subCategories)
                        allErrors.addAll(parsed.errors.map { "${fileInfo.name}: $it" })
                    } catch (e: Exception) {
                        allErrors.add("${fileInfo.name}: ${e.localizedMessage ?: "failed to read"}")
                    }
                }
            }

            if (allParsedEntries.isEmpty()) {
                val reasonSuffix = allErrors.firstOrNull()?.let { " ($it)" } ?: ""
                _uiState.update {
                    it.copy(
                        isPreparingImport = false,
                        statusMessage = "No valid entries found across ${files.size} input files$reasonSuffix",
                        isErrorMessage = true
                    )
                }
                return@launch
            }

            val groups = buildCategoryGroups(allParsedEntries)
            val allKeys = groups.map { it.key }.toSet()
            val isTachiyomi = files.any {
                it.name.endsWith(".tachibk", ignoreCase = true) ||
                it.name.endsWith(".proto.gz", ignoreCase = true) ||
                it.fileType.contains("Tachiyomi", ignoreCase = true)
            } || allParsedEntries.any { ExternalSources.canonical(it.externalSource) == ExternalSources.TACHIYOMI }

            _uiState.update {
                it.copy(
                    isPreparingImport = false,
                    importPreview = ImportPreviewState(
                        sourceName = "All ${files.size} input files",
                        allEntries = allParsedEntries,
                        categoryGroups = groups,
                        selectedCategoryKeys = allKeys,
                        isTachiyomiSource = isTachiyomi,
                        importFavorites = _uiState.value.isTachiyomiImportAsFavorites,
                        importParseErrors = allErrors,
                        customCategories = allParsedCustomCategories.distinctBy { it.name.trim().lowercase() },
                        subCategories = allParsedSubCategories.distinctBy {
                            "${it.categoryKey.trim().lowercase()}::${it.name.trim().lowercase()}"
                        }
                    )
                )
            }
        }
    }

    fun toggleCategorySelection(categoryKey: String) {
        _uiState.update { state ->
            val preview = state.importPreview ?: return@update state
            val currentKeys = preview.selectedCategoryKeys
            val newKeys = if (currentKeys.contains(categoryKey)) {
                currentKeys - categoryKey
            } else {
                currentKeys + categoryKey
            }
            state.copy(importPreview = preview.copy(selectedCategoryKeys = newKeys))
        }
    }

    fun selectAllCategories() {
        _uiState.update { state ->
            val preview = state.importPreview ?: return@update state
            val allKeys = preview.categoryGroups.map { it.key }.toSet()
            state.copy(importPreview = preview.copy(selectedCategoryKeys = allKeys))
        }
    }

    fun deselectAllCategories() {
        _uiState.update { state ->
            val preview = state.importPreview ?: return@update state
            state.copy(importPreview = preview.copy(selectedCategoryKeys = emptySet()))
        }
    }

    fun cancelImportPreview() {
        _uiState.update { it.copy(importPreview = null) }
    }

    fun confirmImport() {
        val preview = _uiState.value.importPreview ?: return
        val activeUserId = _uiState.value.activeUser.id
        val activeProfileName = _uiState.value.activeUser.name
        val (filteredEntries, subCategoriesToImport) = entriesAndSubCategoriesForImport(preview, activeUserId)

        if (filteredEntries.isEmpty()) {
            _uiState.update {
                it.copy(
                    importPreview = null,
                    statusMessage = if (preview.jellyfin != null) {
                        "No libraries were selected for import"
                    } else {
                        "No categories were selected for import"
                    },
                    isErrorMessage = true
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    isImporting = true,
                    importPreview = preview.copy(isImporting = true)
                )
            }

            val appContext = LXApplication.instance.applicationContext
            NotificationHelper.showImportProgress(appContext, preview.sourceName, profileName = activeProfileName)

            try {
                withContext(Dispatchers.IO) {
                    createPreImportSnapshotIfNotEmpty(appContext, activeUserId)
                }
                val (inserted, updated) = withContext(Dispatchers.IO) {
                    repository.importEntries(
                        entries = filteredEntries,
                        strategy = _uiState.value.selectedConflictStrategy,
                        targetUserId = activeUserId,
                        importedCustomCategories = preview.customCategories,
                        importedSubCategories = subCategoriesToImport
                    )
                }

                NotificationHelper.showImportComplete(
                    context = appContext,
                    sourceName = preview.sourceName,
                    totalCount = filteredEntries.size,
                    addedCount = inserted,
                    updatedCount = updated,
                    profileName = activeProfileName
                )

                val mergeSkipped = (filteredEntries.size - inserted - updated).coerceAtLeast(0)
                val parseErrorCount = preview.importParseErrors.size
                val totalSkipped = mergeSkipped + parseErrorCount
                val parseNote = preview.importParseErrors.firstOrNull()
                    ?.takeIf { parseErrorCount > 0 }
                _uiState.update {
                    it.copy(
                        isImporting = false,
                        importPreview = null,
                        statusMessage = formatImportStatusMessage(
                            inserted = inserted,
                            updated = updated,
                            skipped = totalSkipped,
                            parseErrorNote = parseNote
                        ),
                        isErrorMessage = false
                    )
                }
            } catch (e: Exception) {
                NotificationHelper.showImportFailed(
                    context = appContext,
                    sourceName = preview.sourceName,
                    errorMessage = e.localizedMessage ?: "Unknown error",
                    profileName = activeProfileName
                )

                _uiState.update {
                    it.copy(
                        isImporting = false,
                        importPreview = null,
                        statusMessage = "Import failed: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    private var pendingCustomExportEntries: List<MediaEntry>? = null

    fun prepareExport(destination: ExportDestination) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingExport = true, statusMessage = null) }
            try {
                val (allEntries, allSubCategories) = withContext(Dispatchers.IO) {
                    repository.getAllEntriesSync() to repository.getAllSubCategoriesSync()
                }

                if (allEntries.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isPreparingExport = false,
                            statusMessage = "No media entries found in library to export",
                            isErrorMessage = true
                        )
                    }
                    return@launch
                }

                val groups = buildCategoryGroups(allEntries, allSubCategories)
                val allKeys = groups.map { it.key }.toSet()
                _uiState.update {
                    it.copy(
                        isPreparingExport = false,
                        exportPreview = ExportPreviewState(
                            destination = destination,
                            allEntries = allEntries,
                            categoryGroups = groups,
                            selectedCategoryKeys = allKeys,
                            subCategories = allSubCategories
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isPreparingExport = false,
                        statusMessage = "Failed to load entries for export: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun setExportDestination(destination: ExportDestination) {
        _uiState.update { state ->
            val preview = state.exportPreview ?: return@update state
            state.copy(exportPreview = preview.copy(destination = destination))
        }
    }

    fun toggleExportCategorySelection(categoryKey: String) {
        _uiState.update { state ->
            val preview = state.exportPreview ?: return@update state
            val currentKeys = preview.selectedCategoryKeys
            val hasKey = currentKeys.any { it.equals(categoryKey, ignoreCase = true) }
            val newKeys = if (hasKey) {
                currentKeys.filterNot { it.equals(categoryKey, ignoreCase = true) }.toSet()
            } else {
                currentKeys + categoryKey
            }
            state.copy(exportPreview = preview.copy(selectedCategoryKeys = newKeys))
        }
    }

    fun toggleExportCategoryKeys(sectionKeys: Set<String>) {
        if (sectionKeys.isEmpty()) return
        _uiState.update { state ->
            val preview = state.exportPreview ?: return@update state
            val normalizedSection = normalizeCategoryKeys(sectionKeys)
            val allSelected = sectionKeys.all { preview.isKeySelected(it) }
            val newKeys = if (allSelected) {
                preview.selectedCategoryKeys
                    .filterNot { normalizedSection.contains(it.lowercase(Locale.ROOT)) }
                    .toSet()
            } else {
                preview.selectedCategoryKeys
                    .filterNot { normalizedSection.contains(it.lowercase(Locale.ROOT)) }
                    .toSet() + sectionKeys
            }
            state.copy(exportPreview = preview.copy(selectedCategoryKeys = newKeys))
        }
    }

    fun selectAllExportCategories() {
        _uiState.update { state ->
            val preview = state.exportPreview ?: return@update state
            val allKeys = preview.categoryGroups.map { it.key }.toSet()
            state.copy(exportPreview = preview.copy(selectedCategoryKeys = allKeys))
        }
    }

    fun deselectAllExportCategories() {
        _uiState.update { state ->
            val preview = state.exportPreview ?: return@update state
            state.copy(exportPreview = preview.copy(selectedCategoryKeys = emptySet()))
        }
    }

    fun cancelExportPreview() {
        _uiState.update { it.copy(exportPreview = null) }
    }

    fun confirmExportToHomeOutput(context: Context) {
        val preview = _uiState.value.exportPreview ?: return
        val filteredEntries = preview.getFilteredEntries()

        if (filteredEntries.isEmpty()) {
            _uiState.update {
                it.copy(
                    exportPreview = null,
                    statusMessage = "No categories or subcategories were selected for export",
                    isErrorMessage = true
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    isExporting = true,
                    exportPreview = preview.copy(isExporting = true)
                )
            }
            try {
                val profile = repository.activeUser.value
                val (exported, targetFile) = withContext(Dispatchers.IO) {
                    val exported = exportEntriesForActiveProfile(filteredEntries)
                    exported to StorageHelper.exportToJsonFile(
                        jsonContent = exported.content,
                        profileName = profile.name,
                        encrypted = exported.isEncrypted
                    )
                }

                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportPreview = null,
                        statusMessage = "Saved ${filteredEntries.size} entries${encryptedNote(exported, profile)} to:\n${targetFile.absolutePath}",
                        isErrorMessage = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportPreview = null,
                        statusMessage = "Export failed: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun startCustomExport(onLaunchPicker: () -> Unit) {
        val preview = _uiState.value.exportPreview ?: return
        val filteredEntries = preview.getFilteredEntries()
        if (filteredEntries.isEmpty()) {
            _uiState.update {
                it.copy(
                    exportPreview = null,
                    statusMessage = "No categories or subcategories were selected for export",
                    isErrorMessage = true
                )
            }
            return
        }
        pendingCustomExportEntries = filteredEntries
        savedStateHandle[KEY_PENDING_EXPORT_CATEGORY_KEYS] = ArrayList(preview.selectedCategoryKeys)
        _uiState.update { it.copy(exportPreview = null) }
        onLaunchPicker()
    }

    fun exportPendingToCustomUri(context: Context, destinationUri: Uri) {
        val cachedEntries = pendingCustomExportEntries
        val savedCategoryKeys = savedStateHandle.get<ArrayList<String>>(KEY_PENDING_EXPORT_CATEGORY_KEYS)
        pendingCustomExportEntries = null
        savedStateHandle.remove<ArrayList<String>>(KEY_PENDING_EXPORT_CATEGORY_KEYS)

        if (cachedEntries == null && savedCategoryKeys.isNullOrEmpty()) {
            _uiState.update {
                it.copy(
                    isExporting = false,
                    statusMessage = PENDING_EXPORT_LOST_MESSAGE,
                    isErrorMessage = true
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, statusMessage = null) }
            try {
                val profile = repository.activeUser.value
                val (exportedCount, exported) = withContext(Dispatchers.IO) {
                    val normalizedSaved = savedCategoryKeys?.let { normalizeCategoryKeys(it) }.orEmpty()
                    val entries = cachedEntries ?: repository.getAllEntriesSync().filter { entry ->
                        isCategoryKeySelected(entry, normalizedSaved)
                    }
                    if (entries.isEmpty()) {
                        throw IllegalStateException("Selected categories contain no entries to export")
                    }
                    val exported = exportEntriesForActiveProfile(entries)
                    writeExportToUri(context, destinationUri, exported)
                    entries.size to exported
                }

                _uiState.update {
                    it.copy(
                        isExporting = false,
                        statusMessage = "Successfully exported $exportedCount entries${encryptedNote(exported, profile)} to JSON backup",
                        isErrorMessage = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        statusMessage = "Export failed: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun importFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingImport = true, statusMessage = null) }
            try {
                val fileName = resolveDisplayName(context, uri)
                val prepared = withContext(Dispatchers.IO) {
                    // Copy to a cache file so zips (possibly multi-GB Jellyfin backups) can be read via ZipFile.
                    val temp = java.io.File.createTempFile("import-", ".tmp", context.cacheDir)
                    try {
                        val stream = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("Cannot open selected file")
                        stream.use { input -> temp.outputStream().use { input.copyTo(it) } }
                        prepareImportFromFile(temp, fileName, _uiState.value.isTachiyomiImportAsFavorites)
                    } finally {
                        temp.delete()
                    }
                }
                handlePreparedImport(prepared, fileName)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isPreparingImport = false,
                        statusMessage = "Import failed: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun exportToCustomUri(context: Context, destinationUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, statusMessage = null) }
            try {
                val profile = repository.activeUser.value
                val (allEntries, exported) = withContext(Dispatchers.IO) {
                    val entriesList = repository.getAllEntriesSync()
                    val exported = JsonExporter.exportForProfile(
                        entries = entriesList,
                        customCategories = repository.getCustomCategoriesSync(),
                        subCategories = repository.getAllSubCategoriesSync(),
                        profile = profile
                    )
                    writeExportToUri(context, destinationUri, exported)
                    entriesList to exported
                }

                _uiState.update {
                    it.copy(
                        isExporting = false,
                        statusMessage = "Successfully exported ${allEntries.size} entries${encryptedNote(exported, profile)} to JSON backup",
                        isErrorMessage = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        statusMessage = "Export failed: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun scanDuplicates() {
        val current = _uiState.value
        if (current.isScanningDuplicates || current.isMergingDuplicates) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanningDuplicates = true,
                    statusMessage = "Scanning your library for duplicate entries...",
                    isErrorMessage = false
                )
            }
            try {
                val pairs = withContext(Dispatchers.IO) {
                    repository.findDuplicatePairs(_uiState.value.activeUser.id)
                }
                _uiState.update {
                    if (pairs.isEmpty()) {
                        it.copy(
                            isScanningDuplicates = false,
                            duplicateMergePreview = null,
                            statusMessage = "No duplicate entries found in your library.",
                            isErrorMessage = false
                        )
                    } else {
                        it.copy(
                            isScanningDuplicates = false,
                            duplicateMergePreview = pairs,
                            statusMessage = null
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanningDuplicates = false,
                        statusMessage = "Scan failed: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun dismissDuplicatePreview() {
        if (_uiState.value.isMergingDuplicates) return
        _uiState.update { it.copy(duplicateMergePreview = null) }
    }

    fun mergeDuplicates(onComplete: ((Int) -> Unit)? = null) {
        val current = _uiState.value
        if (current.isMergingDuplicates || current.isScanningDuplicates) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isMergingDuplicates = true,
                    statusMessage = "Merging duplicate entries in your library...",
                    isErrorMessage = false
                )
            }
            try {
                val mergedCount = withContext(Dispatchers.IO) {
                    repository.deduplicateLibrary(_uiState.value.activeUser.id)
                }
                _uiState.update {
                    it.copy(
                        isMergingDuplicates = false,
                        duplicateMergePreview = null,
                        statusMessage = if (mergedCount > 0) "Successfully merged $mergedCount duplicate entries!" else "No duplicate entries found in your library.",
                        isErrorMessage = false
                    )
                }
                onComplete?.invoke(mergedCount)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isMergingDuplicates = false,
                        statusMessage = "Merge failed: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    private fun parseBytesForImport(bytes: ByteArray, name: String): JsonImportResult =
        parseBytesWithContentSniffing(
            bytes = bytes,
            fileName = name,
            importAsFavorites = _uiState.value.isTachiyomiImportAsFavorites
        )

    /** Routes a prepared import to the Jellyfin picker, the passkey prompt, or the category picker. */
    private fun handlePreparedImport(
        prepared: PreparedImport,
        sourceName: String,
        isTachiyomiFileType: Boolean = false
    ) {
        when (prepared) {
            is PreparedImport.Jellyfin -> showJellyfinPreview(prepared.preview, sourceName)
            is PreparedImport.Encrypted -> _uiState.update {
                it.copy(
                    isPreparingImport = false,
                    encryptedImportPrompt = EncryptedImportPrompt(
                        fileName = sourceName,
                        profileName = prepared.envelope.profileName,
                        envelope = prepared.envelope
                    )
                )
            }
            is PreparedImport.Parsed -> showParsedImportPreview(prepared.result, sourceName, isTachiyomiFileType)
        }
    }

    /** Opens the import dialog with the category picker for [parsed], or reports that nothing was found. */
    private fun showParsedImportPreview(
        parsed: JsonImportResult,
        sourceName: String,
        isTachiyomiFileType: Boolean = false
    ) {
        val entries = parsed.entries
        if (entries.isEmpty()) {
            val reasonSuffix = parsed.errors.firstOrNull()?.let { " ($it)" } ?: ""
            _uiState.update {
                it.copy(
                    isPreparingImport = false,
                    statusMessage = "No valid media entries found in $sourceName$reasonSuffix",
                    isErrorMessage = true
                )
            }
            return
        }

        val groups = buildCategoryGroups(entries)
        val allKeys = groups.map { it.key }.toSet()
        val isTachiyomi = sourceName.endsWith(".tachibk", ignoreCase = true) ||
                sourceName.endsWith(".proto.gz", ignoreCase = true) ||
                isTachiyomiFileType ||
                entries.any { ExternalSources.canonical(it.externalSource) == ExternalSources.TACHIYOMI }

        _uiState.update {
            it.copy(
                isPreparingImport = false,
                importPreview = ImportPreviewState(
                    sourceName = sourceName,
                    allEntries = entries,
                    categoryGroups = groups,
                    selectedCategoryKeys = allKeys,
                    isTachiyomiSource = isTachiyomi,
                    importFavorites = it.isTachiyomiImportAsFavorites,
                    importParseErrors = parsed.errors,
                    customCategories = parsed.customCategories,
                    subCategories = parsed.subCategories
                )
            )
        }
    }

    /** Tries [passkey] on the pending encrypted backup; on success the normal import preview opens. */
    fun submitEncryptedImportPasskey(passkey: String) {
        val prompt = _uiState.value.encryptedImportPrompt ?: return
        if (prompt.isDecrypting) return
        _uiState.update { it.copy(encryptedImportPrompt = prompt.copy(isDecrypting = true, error = null)) }
        viewModelScope.launch {
            try {
                val parsed = withContext(Dispatchers.Default) {
                    val plain = EncryptedBackup.decrypt(prompt.envelope, passkey)
                    JsonImporter.parseWithReport(plain.byteInputStream(Charsets.UTF_8))
                }
                _uiState.update { it.copy(encryptedImportPrompt = null) }
                showParsedImportPreview(parsed, prompt.fileName)
            } catch (_: WrongPasskeyException) {
                _uiState.update { state ->
                    state.copy(
                        encryptedImportPrompt = state.encryptedImportPrompt?.copy(
                            isDecrypting = false,
                            error = WRONG_BACKUP_PASSKEY_MESSAGE
                        )
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        encryptedImportPrompt = null,
                        statusMessage = "Import failed: ${e.localizedMessage ?: "Unknown error"}",
                        isErrorMessage = true
                    )
                }
            }
        }
    }

    fun cancelEncryptedImport() {
        _uiState.update { it.copy(encryptedImportPrompt = null) }
    }

    /** Opens the import dialog with the Jellyfin user/library picker. */
    private fun showJellyfinPreview(jellyfin: JellyfinImportPreview, fileName: String) {
        _uiState.update {
            it.copy(
                isPreparingImport = false,
                importPreview = ImportPreviewState(
                    sourceName = fileName,
                    allEntries = emptyList(),
                    categoryGroups = emptyList(),
                    selectedCategoryKeys = emptySet(),
                    jellyfin = jellyfin
                )
            )
        }
    }

    fun selectJellyfinUser(userId: String) {
        val preview = _uiState.value.importPreview ?: return
        val jellyfin = preview.jellyfin ?: return
        if (preview.isImporting || jellyfin.selectedUserId == userId) return
        viewModelScope.launch {
            val rebuilt = withContext(Dispatchers.Default) { jellyfin.withUser(userId) }
            updateJellyfinPreview { current ->
                // Ignore a stale rebuild if another backup was opened in the meantime.
                if (current.backup !== jellyfin.backup) return@updateJellyfinPreview current
                // Keep any library ticks made while the entries were rebuilding.
                rebuilt.copy(
                    selectedLibraryIds = current.selectedLibraryIds,
                    keepLibrariesAsSubCategories = current.keepLibrariesAsSubCategories
                )
            }
        }
    }

    fun toggleJellyfinLibrary(libraryId: String) = updateJellyfinPreview { it.toggleLibrary(libraryId) }

    fun setAllJellyfinLibrariesSelected(selected: Boolean) =
        updateJellyfinPreview { it.withAllLibrariesSelected(selected) }

    fun setKeepJellyfinLibrariesAsSubCategories(enabled: Boolean) =
        updateJellyfinPreview { it.copy(keepLibrariesAsSubCategories = enabled) }

    private fun updateJellyfinPreview(transform: (JellyfinImportPreview) -> JellyfinImportPreview) {
        _uiState.update { state ->
            val preview = state.importPreview ?: return@update state
            val jellyfin = preview.jellyfin ?: return@update state
            if (preview.isImporting) return@update state
            state.copy(importPreview = preview.copy(jellyfin = transform(jellyfin)))
        }
    }

    private suspend fun createPreImportSnapshotIfNotEmpty(appContext: Context, activeUserId: Long) {
        val existingEntries = repository.getAllEntriesForUserSync(activeUserId)
        if (existingEntries.isEmpty()) return
        val customCats = repository.getCustomCategoriesSync(activeUserId)
        val subCats = repository.getAllSubCategoriesSync(activeUserId)
        // Snapshots land in shared storage, so a passkey profile's snapshot is encrypted like its exports.
        val profile = repository.activeUser.value.takeIf { it.id == activeUserId }
            ?: repository.getAllUsersSync().firstOrNull { it.id == activeUserId }
        val snapshot = JsonExporter.exportForProfile(existingEntries, customCats, subCats, profile)
        val fallbackDir = java.io.File(appContext.filesDir, "backup")
        StorageHelper.createPreImportSnapshot(
            jsonContent = snapshot.content,
            profileName = profile?.name.orEmpty(),
            encrypted = snapshot.isEncrypted,
            fallbackBackupDir = fallbackDir
        )
    }

    /** Backup body for [entries] of the active profile with only the categories they use; encrypted for passkey profiles. */
    private suspend fun exportEntriesForActiveProfile(entries: List<MediaEntry>): ExportedBackup {
        val (customCats, subCats) = JsonExporter.categoriesUsedBy(
            entries,
            repository.getCustomCategoriesSync(),
            repository.getAllSubCategoriesSync()
        )
        return JsonExporter.exportForProfile(entries, customCats, subCats, repository.activeUser.value)
    }

    private fun writeExportToUri(context: Context, destinationUri: Uri, exported: ExportedBackup) {
        val outputStream = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IllegalStateException("Cannot write to destination file")
        outputStream.use { out ->
            out.write(exported.content.toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

    private fun encryptedNote(exported: ExportedBackup, profile: UserProfile): String =
        if (exported.isEncrypted) " (encrypted with \"${profile.name}\" passkey)" else ""

}

class SettingsViewModelFactory(private val repository: MediaRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return SettingsViewModel(repository, extras.createSavedStateHandle()) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return SettingsViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
