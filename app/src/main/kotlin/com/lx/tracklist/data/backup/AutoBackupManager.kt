package com.lx.tracklist.data.backup

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import com.lx.tracklist.LXApplication
import com.lx.tracklist.data.exporter.JsonExporter
import com.lx.tracklist.data.local.StorageHelper
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.util.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

data class AutoBackupState(
    /** Settings of every profile that has any stored; see [settingsFor]. */
    val profiles: Map<Long, AutoBackupSettings> = emptyMap(),
    val isRunning: Boolean = false,
    /** The profile being backed up right now, while [isRunning]. */
    val runningProfileId: Long? = null,
    val progressDone: Int = 0,
    val progressTotal: Int = 0,
    val currentProfileName: String? = null
) {
    fun settingsFor(profileId: Long): AutoBackupSettings = profiles[profileId] ?: AutoBackupSettings()
}

/**
 * Creates automatic backups while the app is open. Each profile turns them on for itself and has its own
 * frequency, retention count and folder; a profile with them Off is never backed up. [checkAndRun] is called
 * when the app opens, when it returns to the foreground and periodically while it stays open; it backs up every
 * profile whose interval says a backup is due, whichever profile is active. Passkey profiles are encrypted with
 * their passkey.
 */
object AutoBackupManager {

    private const val PREFS_NAME = "lx_auto_backup_prefs"
    private const val USER_PREFS_NAME = "lx_user_prefs"
    private const val KEY_ACTIVE_USER_ID = "active_user_id"
    private const val PROGRESS_UPDATE_INTERVAL_MS = 300L

    const val STORAGE_PERMISSION_ERROR = "Storage access not granted. Grant it in Backup & Restore."

    private val _state = MutableStateFlow(AutoBackupState())
    val state: StateFlow<AutoBackupState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)

    @Volatile
    private var initialized = false

    @Volatile
    private var legacyFolderMoved = false

    @Synchronized
    fun init(context: Context) {
        val prefs = prefs(context)
        migrateLegacySettings(context, prefs)
        _state.update { it.copy(profiles = AutoBackupPrefsCodec.decodeAll(prefs.all)) }
        initialized = true
    }

    /** Older versions had one app-wide setting; it now belongs to the profile that was active at the update. */
    private fun migrateLegacySettings(context: Context, prefs: SharedPreferences) {
        val activeProfileId = context.applicationContext
            .getSharedPreferences(USER_PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_ACTIVE_USER_ID, 1L)
        val edits = AutoBackupPrefsCodec.legacyMigration(prefs.all, activeProfileId)
        if (edits.isEmpty()) return
        val editor = prefs.edit()
        edits.forEach { (key, value) ->
            when (value) {
                null -> editor.remove(key)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is String -> editor.putString(key, value)
                else -> editor.remove(key)
            }
        }
        editor.commit()
    }

    fun setEnabled(context: Context, profileId: Long, enabled: Boolean) {
        ensureInitialized(context)
        prefs(context).edit().putBoolean(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.ENABLED, profileId), enabled).apply()
        updateSettings(profileId) { it.copy(enabled = enabled) }
        clearFailureBackoff(context, profileId)
        if (enabled) checkAndRun(context)
    }

    fun setInterval(context: Context, profileId: Long, interval: AutoBackupInterval) {
        ensureInitialized(context)
        prefs(context).edit().putString(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.INTERVAL, profileId), interval.name).apply()
        updateSettings(profileId) { it.copy(interval = interval) }
        clearFailureBackoff(context, profileId)
        checkAndRun(context)
    }

    fun setMaxBackups(context: Context, profileId: Long, maxBackups: Int) {
        ensureInitialized(context)
        val clamped = maxBackups.coerceIn(AutoBackupRules.MAX_BACKUPS_RANGE)
        prefs(context).edit().putInt(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.MAX_BACKUPS, profileId), clamped).apply()
        updateSettings(profileId) { it.copy(maxBackups = clamped) }
    }

    fun setCustomFolder(context: Context, profileId: Long, path: String?) {
        ensureInitialized(context)
        val clean = path?.trim()?.takeIf { it.isNotBlank() }
        val key = AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.CUSTOM_FOLDER, profileId)
        prefs(context).edit().apply {
            if (clean != null) putString(key, clean) else remove(key)
        }.apply()
        updateSettings(profileId) { it.copy(customFolderPath = clean) }
        clearFailureBackoff(context, profileId)
        checkAndRun(context)
    }

    /** Forgets a deleted profile's settings. Its backup files are left on disk. */
    fun removeProfile(context: Context, profileId: Long) {
        ensureInitialized(context)
        prefs(context).edit().apply {
            AutoBackupPrefsCodec.keysFor(profileId).forEach { remove(it) }
        }.apply()
        _state.update { it.copy(profiles = it.profiles - profileId) }
    }

    /** Starts a backup in the background if any profile's is due. Safe to call often; overlapping calls are ignored. */
    fun checkAndRun(context: Context) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val moveLegacy = !legacyFolderMoved
        if (!moveLegacy && !anyDue()) return
        if (!running.compareAndSet(false, true)) return
        scope.launch {
            try {
                if (moveLegacy) moveLegacyBackups(appContext)
                if (anyDue()) runBackup(appContext)
            } finally {
                running.set(false)
            }
        }
    }

    private fun anyDue(): Boolean {
        val now = System.currentTimeMillis()
        return _state.value.profiles.values.any { isDue(it, now) }
    }

    /**
     * Older versions saved automatic backups to `output/autobackup` by default; moves them once into the current
     * default folder so they sit with the new ones and keep being pruned. Left alone if a profile chose that
     * folder itself. Without storage access it is tried again on the next check.
     */
    private fun moveLegacyBackups(context: Context) {
        if (!StorageHelper.hasStoragePermission(context)) return
        runCatching {
            val legacy = StorageHelper.getLegacyAutoBackupFolder()
            if (!legacy.isDirectory) return@runCatching
            val legacyPath = legacy.absoluteFile.normalize()
            val chosenByAProfile = _state.value.profiles.values.any { settings ->
                settings.customFolderPath?.let { File(it).absoluteFile.normalize() == legacyPath } == true
            }
            if (!chosenByAProfile) AutoBackupRules.moveBackups(legacy, StorageHelper.getDefaultAutoBackupFolder())
        }
        legacyFolderMoved = true
    }

    private fun isDue(settings: AutoBackupSettings, now: Long): Boolean =
        AutoBackupRules.shouldAttempt(settings.enabled, settings.lastBackupAt, settings.lastFailureAt, now, settings.interval)

    private class ProfileBackup(val profile: UserProfile, val settings: AutoBackupSettings, val entries: List<MediaEntry>)

    private suspend fun runBackup(context: Context) {
        val startedAt = System.currentTimeMillis()
        val repository = LXApplication.instance.repository
        var dueProfiles: List<UserProfile> = emptyList()
        try {
            dueProfiles = repository.getAllUsersSync().filter { isDue(_state.value.settingsFor(it.id), startedAt) }
            if (dueProfiles.isEmpty()) return

            if (!StorageHelper.hasStoragePermission(context)) {
                // Not a failed run: back up as soon as access is granted, without the retry delay.
                dueProfiles.forEach { recordError(context, it.id, STORAGE_PERMISSION_ERROR, isFailure = false) }
                return
            }

            val backups = dueProfiles.mapNotNull { profile ->
                val entries = repository.getAllEntriesForUserSync(profile.id)
                if (entries.isEmpty()) {
                    // Nothing to protect yet; check again later without notifying.
                    if (_state.value.settingsFor(profile.id).lastError == STORAGE_PERMISSION_ERROR) clearError(context, profile.id)
                    null
                } else {
                    ProfileBackup(profile, _state.value.settingsFor(profile.id), entries)
                }
            }
            if (backups.isEmpty()) return

            val total = backups.sumOf { it.entries.size }
            _state.update {
                it.copy(isRunning = true, progressDone = 0, progressTotal = total, currentProfileName = null, runningProfileId = null)
            }

            var doneBefore = 0
            var encryptedCount = 0
            var backedUpEntries = 0
            val savedFiles = mutableListOf<File>()
            val failures = mutableListOf<String>()
            var lastProgressUpdate = 0L
            backups.forEachIndexed { index, backup ->
                val profile = backup.profile
                try {
                    reportProgress(context, profile, index, backups.size, doneBefore, total)
                    val folder = StorageHelper.getAutoBackupFolder(backup.settings.customFolderPath)
                    if (!folder.isDirectory) throw IOException("Cannot create backup folder ${folder.absolutePath}")
                    AutoBackupRules.deleteLeftoverTempFiles(folder)

                    val (customCategories, subCategories) = JsonExporter.categoriesUsedBy(
                        backup.entries,
                        repository.getCustomCategoriesSync(profile.id),
                        repository.getAllSubCategoriesSync(profile.id)
                    )
                    val exported = JsonExporter.exportForProfile(
                        entries = backup.entries,
                        customCategories = customCategories,
                        subCategories = subCategories,
                        profile = profile,
                        exportedAt = startedAt
                    ) { written ->
                        val nowMs = SystemClock.elapsedRealtime()
                        if (nowMs - lastProgressUpdate >= PROGRESS_UPDATE_INTERVAL_MS) {
                            lastProgressUpdate = nowMs
                            reportProgress(context, profile, index, backups.size, doneBefore + written, total)
                        }
                    }

                    val fileName = AutoBackupRules.buildBackupFileName(startedAt, profile.id, profile.name, exported.isEncrypted)
                    val saved = writeAtomically(folder, fileName, exported.content)
                    AutoBackupRules.pruneProfileBackups(folder, profile.id, backup.settings.maxBackups)
                    recordSuccess(context, profile.id, startedAt, saved.absolutePath)

                    if (exported.isEncrypted) encryptedCount++
                    backedUpEntries += backup.entries.size
                    savedFiles += saved
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // One profile's problem doesn't stop the others; it is retried after the usual delay.
                    val message = errorMessage(e)
                    recordError(context, profile.id, message, isFailure = true)
                    failures += "${profile.name}: $message"
                }
                doneBefore += backup.entries.size
            }

            _state.update { it.copy(progressDone = total, currentProfileName = null, runningProfileId = null) }
            if (failures.isNotEmpty()) {
                NotificationHelper.showAutoBackupFailed(context, failures.joinToString("\n"))
            } else if (savedFiles.isNotEmpty()) {
                NotificationHelper.showAutoBackupComplete(context, backedUpEntries, encryptedCount, savedFiles)
            }
        } catch (e: CancellationException) {
            NotificationHelper.cancelAutoBackupNotification(context)
            throw e
        } catch (e: Exception) {
            val message = errorMessage(e)
            dueProfiles.forEach { recordError(context, it.id, message, isFailure = true) }
            NotificationHelper.showAutoBackupFailed(context, message)
        } finally {
            _state.update { it.copy(isRunning = false, currentProfileName = null, runningProfileId = null) }
        }
    }

    private fun errorMessage(e: Exception): String =
        e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName

    private fun reportProgress(context: Context, profile: UserProfile, index: Int, profileCount: Int, done: Int, total: Int) {
        _state.update {
            it.copy(progressDone = done, progressTotal = total, currentProfileName = profile.name, runningProfileId = profile.id)
        }
        NotificationHelper.showAutoBackupProgress(context, profile.name, index, profileCount, done, total)
    }

    /**
     * Writes to a `.tmp` file first so an interrupted run never leaves a half-written backup. Returns the saved
     * file, and fails unless it is really there, so a run is never reported as done without its file.
     */
    private fun writeAtomically(folder: File, fileName: String, content: String): File {
        val temp = File(folder, "$fileName.tmp")
        val target = File(folder, fileName)
        try {
            temp.writeText(content, Charsets.UTF_8)
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
            }
        } finally {
            if (temp.exists()) temp.delete()
        }
        if (!target.isFile || target.length() == 0L) {
            throw IOException("Backup file was not saved: ${target.absolutePath}")
        }
        return target
    }

    private fun recordSuccess(context: Context, profileId: Long, at: Long, filePath: String) {
        prefs(context).edit()
            .putLong(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.LAST_BACKUP_AT, profileId), at)
            .putLong(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.LAST_FAILURE_AT, profileId), 0L)
            .remove(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.LAST_ERROR, profileId))
            .putString(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.LAST_FILE, profileId), filePath)
            .apply()
        updateSettings(profileId) { it.copy(lastBackupAt = at, lastFailureAt = 0L, lastError = null, lastBackupFile = filePath) }
    }

    private fun recordError(context: Context, profileId: Long, message: String, isFailure: Boolean) {
        val failureAt = if (isFailure) System.currentTimeMillis() else 0L
        prefs(context).edit()
            .putString(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.LAST_ERROR, profileId), message)
            .putLong(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.LAST_FAILURE_AT, profileId), failureAt)
            .apply()
        updateSettings(profileId) { it.copy(lastError = message, lastFailureAt = failureAt) }
    }

    private fun clearError(context: Context, profileId: Long) {
        prefs(context).edit().remove(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.LAST_ERROR, profileId)).apply()
        updateSettings(profileId) { it.copy(lastError = null) }
    }

    /** A settings change is a deliberate retry, so it skips the wait that follows a failed run. */
    private fun clearFailureBackoff(context: Context, profileId: Long) {
        if (_state.value.settingsFor(profileId).lastFailureAt == 0L) return
        prefs(context).edit().putLong(AutoBackupPrefsCodec.key(AutoBackupPrefsCodec.LAST_FAILURE_AT, profileId), 0L).apply()
        updateSettings(profileId) { it.copy(lastFailureAt = 0L) }
    }

    private fun updateSettings(profileId: Long, transform: (AutoBackupSettings) -> AutoBackupSettings) {
        _state.update { s -> s.copy(profiles = s.profiles + (profileId to transform(s.settingsFor(profileId)))) }
    }

    private fun ensureInitialized(context: Context) {
        if (!initialized) init(context.applicationContext)
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
