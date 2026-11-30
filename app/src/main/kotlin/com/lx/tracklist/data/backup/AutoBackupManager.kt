package com.lx.tracklist.data.backup

import android.content.Context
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
    val enabled: Boolean = false,
    val interval: AutoBackupInterval = AutoBackupInterval.DAILY,
    val maxBackups: Int = AutoBackupRules.DEFAULT_MAX_BACKUPS,
    val customFolderPath: String? = null,
    val lastBackupAt: Long = 0L,
    val lastFailureAt: Long = 0L,
    val lastError: String? = null,
    val isRunning: Boolean = false,
    val progressDone: Int = 0,
    val progressTotal: Int = 0,
    val currentProfileName: String? = null
)

/**
 * Creates automatic backups of every profile while the app is open. [checkAndRun] is called when the app
 * opens, when it returns to the foreground and periodically while it stays open; it backs up only when
 * the configured interval says a backup is due. Passkey profiles are encrypted with their passkey.
 */
object AutoBackupManager {

    private const val PREFS_NAME = "lx_auto_backup_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_INTERVAL = "interval"
    private const val KEY_MAX_BACKUPS = "max_backups"
    private const val KEY_CUSTOM_FOLDER = "custom_folder_path"
    private const val KEY_LAST_BACKUP_AT = "last_backup_at"
    private const val KEY_LAST_FAILURE_AT = "last_failure_at"
    private const val KEY_LAST_ERROR = "last_error"
    private const val PROGRESS_UPDATE_INTERVAL_MS = 300L

    const val STORAGE_PERMISSION_ERROR = "Storage access not granted. Grant it in Backup & Restore."

    private val _state = MutableStateFlow(AutoBackupState())
    val state: StateFlow<AutoBackupState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        val prefs = prefs(context)
        _state.update {
            it.copy(
                enabled = prefs.getBoolean(KEY_ENABLED, false),
                interval = AutoBackupInterval.fromName(prefs.getString(KEY_INTERVAL, null)),
                maxBackups = prefs.getInt(KEY_MAX_BACKUPS, AutoBackupRules.DEFAULT_MAX_BACKUPS)
                    .coerceIn(AutoBackupRules.MAX_BACKUPS_RANGE),
                customFolderPath = prefs.getString(KEY_CUSTOM_FOLDER, null)?.trim()?.takeIf { p -> p.isNotBlank() },
                lastBackupAt = prefs.getLong(KEY_LAST_BACKUP_AT, 0L),
                lastFailureAt = prefs.getLong(KEY_LAST_FAILURE_AT, 0L),
                lastError = prefs.getString(KEY_LAST_ERROR, null)
            )
        }
        initialized = true
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        _state.update { it.copy(enabled = enabled) }
        clearFailureBackoff(context)
        if (enabled) checkAndRun(context)
    }

    fun setInterval(context: Context, interval: AutoBackupInterval) {
        prefs(context).edit().putString(KEY_INTERVAL, interval.name).apply()
        _state.update { it.copy(interval = interval) }
        clearFailureBackoff(context)
        checkAndRun(context)
    }

    fun setMaxBackups(context: Context, maxBackups: Int) {
        val clamped = maxBackups.coerceIn(AutoBackupRules.MAX_BACKUPS_RANGE)
        prefs(context).edit().putInt(KEY_MAX_BACKUPS, clamped).apply()
        _state.update { it.copy(maxBackups = clamped) }
    }

    fun setCustomFolder(context: Context, path: String?) {
        val clean = path?.trim()?.takeIf { it.isNotBlank() }
        prefs(context).edit().apply {
            if (clean != null) putString(KEY_CUSTOM_FOLDER, clean) else remove(KEY_CUSTOM_FOLDER)
        }.apply()
        _state.update { it.copy(customFolderPath = clean) }
        clearFailureBackoff(context)
        checkAndRun(context)
    }

    /** Starts a backup in the background if one is due. Safe to call often; overlapping calls are ignored. */
    fun checkAndRun(context: Context) {
        val appContext = context.applicationContext
        if (!initialized) init(appContext)
        val current = _state.value
        val now = System.currentTimeMillis()
        if (!AutoBackupRules.shouldAttempt(current.enabled, current.lastBackupAt, current.lastFailureAt, now, current.interval)) {
            return
        }
        if (!running.compareAndSet(false, true)) return
        scope.launch {
            try {
                runBackup(appContext)
            } finally {
                running.set(false)
            }
        }
    }

    private class ProfileBackup(val profile: UserProfile, val entries: List<MediaEntry>)

    private suspend fun runBackup(context: Context) {
        if (!StorageHelper.hasStoragePermission(context)) {
            // Not a failed run: back up as soon as access is granted, without the retry delay.
            recordError(context, STORAGE_PERMISSION_ERROR, isFailure = false)
            return
        }

        val startedAt = System.currentTimeMillis()
        val repository = LXApplication.instance.repository
        try {
            val backups = repository.getAllUsersSync().mapNotNull { profile ->
                val entries = repository.getAllEntriesForUserSync(profile.id)
                if (entries.isEmpty()) null else ProfileBackup(profile, entries)
            }
            // Nothing to protect yet; check again later without notifying.
            if (backups.isEmpty()) {
                if (_state.value.lastError == STORAGE_PERMISSION_ERROR) clearError(context)
                return
            }

            val folder = StorageHelper.getAutoBackupFolder(_state.value.customFolderPath)
            if (!folder.isDirectory) throw IOException("Cannot create backup folder ${folder.absolutePath}")
            AutoBackupRules.deleteLeftoverTempFiles(folder)

            val total = backups.sumOf { it.entries.size }
            _state.update { it.copy(isRunning = true, progressDone = 0, progressTotal = total, currentProfileName = null) }

            var doneBefore = 0
            var encryptedCount = 0
            var lastProgressUpdate = 0L
            backups.forEachIndexed { index, backup ->
                val profile = backup.profile
                reportProgress(context, profile.name, index, backups.size, doneBefore, total)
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
                        reportProgress(context, profile.name, index, backups.size, doneBefore + written, total)
                    }
                }
                if (exported.isEncrypted) encryptedCount++

                val fileName = AutoBackupRules.buildBackupFileName(startedAt, profile.id, profile.name, exported.isEncrypted)
                writeAtomically(folder, fileName, exported.content)
                AutoBackupRules.pruneProfileBackups(folder, profile.id, _state.value.maxBackups)
                doneBefore += backup.entries.size
            }

            prefs(context).edit()
                .putLong(KEY_LAST_BACKUP_AT, startedAt)
                .putLong(KEY_LAST_FAILURE_AT, 0L)
                .remove(KEY_LAST_ERROR)
                .apply()
            _state.update {
                it.copy(
                    lastBackupAt = startedAt,
                    lastFailureAt = 0L,
                    lastError = null,
                    progressDone = total,
                    currentProfileName = null
                )
            }
            NotificationHelper.showAutoBackupComplete(context, backups.size, total, encryptedCount, folder.absolutePath)
        } catch (e: CancellationException) {
            NotificationHelper.cancelAutoBackupNotification(context)
            throw e
        } catch (e: Exception) {
            val message = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            recordError(context, message, isFailure = true)
            NotificationHelper.showAutoBackupFailed(context, message)
        } finally {
            _state.update { it.copy(isRunning = false, currentProfileName = null) }
        }
    }

    private fun reportProgress(context: Context, profileName: String, index: Int, profileCount: Int, done: Int, total: Int) {
        _state.update { it.copy(progressDone = done, progressTotal = total, currentProfileName = profileName) }
        NotificationHelper.showAutoBackupProgress(context, profileName, index, profileCount, done, total)
    }

    /** Writes to a `.tmp` file first so an interrupted run never leaves a half-written backup. */
    private fun writeAtomically(folder: File, fileName: String, content: String) {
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
    }

    private fun recordError(context: Context, message: String, isFailure: Boolean) {
        val failureAt = if (isFailure) System.currentTimeMillis() else 0L
        prefs(context).edit()
            .putString(KEY_LAST_ERROR, message)
            .putLong(KEY_LAST_FAILURE_AT, failureAt)
            .apply()
        _state.update { it.copy(lastError = message, lastFailureAt = failureAt) }
    }

    private fun clearError(context: Context) {
        prefs(context).edit().remove(KEY_LAST_ERROR).apply()
        _state.update { it.copy(lastError = null) }
    }

    /** A settings change is a deliberate retry, so it skips the wait that follows a failed run. */
    private fun clearFailureBackoff(context: Context) {
        if (_state.value.lastFailureAt == 0L) return
        prefs(context).edit().putLong(KEY_LAST_FAILURE_AT, 0L).apply()
        _state.update { it.copy(lastFailureAt = 0L) }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
