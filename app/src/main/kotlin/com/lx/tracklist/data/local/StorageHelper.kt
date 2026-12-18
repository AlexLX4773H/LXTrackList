package com.lx.tracklist.data.local

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.lx.tracklist.data.backup.AutoBackupRules
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StorageFileInfo(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val fileType: String
) {
    val sizeFormatted: String
        get() = when {
            sizeBytes < 1024 -> "$sizeBytes B"
            sizeBytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", sizeBytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
        }

    val lastModifiedFormatted: String
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(lastModified))
}

object StorageHelper {

    private const val FOLDER_NAME_PRIMARY = "LXTrackList"
    private const val FOLDER_NAME_TYPO = "LXTractList"
    private const val PREFS_NAME = "lx_storage_prefs"
    private const val KEY_CUSTOM_STORAGE_PATH = "custom_storage_path"
    internal const val MAX_AUTO_SNAPSHOTS = 5
    internal const val SNAPSHOT_FILE_PREFIX = "LX_PreImport_"
    private const val AUTO_BACKUP_FOLDER_NAME = "autobackup"
    internal const val SYNC_LOGS_FOLDER_NAME = "sync job logs"

    /** `LX_PreImport_<profile name>_<stamp>[_Encrypted].json`, saved before each import. */
    private val SNAPSHOT_FILE_PATTERN = Regex("""^LX_PreImport_.+_(\d{8}_\d{6}_\d{3})(?:_Encrypted)?\.json$""")
    /** Older versions named them `LX_AutoSnapshot_<stamp>.json`, without the profile. */
    private val LEGACY_SNAPSHOT_FILE_PATTERN = Regex("""^LX_AutoSnapshot_(\d{8}_\d{6}_\d{3})\.json$""")

    /** `LX_Track_List_Backup_<profile name>_<stamp>[_Encrypted].json`, for manual exports. */
    fun buildManualExportFileName(profileName: String, stamp: String, encrypted: Boolean): String {
        val safeName = AutoBackupRules.fileSafeProfileName(profileName)
        val suffix = if (encrypted) "_Encrypted" else ""
        return "LX_Track_List_Backup_${safeName}_$stamp$suffix.json"
    }

    /** Timestamp format used in manual backup file names (`yyyyMMdd_HHmmss`). */
    fun manualExportStamp(timestampMillis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMillis))

    @Volatile
    private var cachedCustomPath: String? = null

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        cachedCustomPath = prefs.getString(KEY_CUSTOM_STORAGE_PATH, null)?.trim()?.takeIf { it.isNotBlank() }
    }

    fun getCustomStoragePath(context: Context? = null): String? {
        if (cachedCustomPath != null) return cachedCustomPath
        if (context != null) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            cachedCustomPath = prefs.getString(KEY_CUSTOM_STORAGE_PATH, null)?.trim()?.takeIf { it.isNotBlank() }
        }
        return cachedCustomPath
    }

    fun setCustomStoragePath(context: Context, path: String?) {
        val cleanPath = path?.trim()?.takeIf { it.isNotBlank() }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (cleanPath != null) {
                putString(KEY_CUSTOM_STORAGE_PATH, cleanPath)
            } else {
                remove(KEY_CUSTOM_STORAGE_PATH)
            }
            apply()
        }
        cachedCustomPath = cleanPath
    }

    fun getDefaultBaseDir(): File {
        val root = Environment.getExternalStorageDirectory()
        val typoDir = File(root, FOLDER_NAME_TYPO)
        val primaryDir = File(root, FOLDER_NAME_PRIMARY)
        return if (typoDir.exists() && typoDir.isDirectory) typoDir else primaryDir
    }

    fun parseTreeUriToPath(uri: Uri): String? {
        val uriStr = uri.toString()
        if (uriStr.contains("primary%3A", ignoreCase = true)) {
            val rel = Uri.decode(uriStr.substringAfter("primary%3A"))
            return "${Environment.getExternalStorageDirectory().absolutePath}/$rel".trimEnd('/')
        }
        val path = uri.path ?: return null
        if (path.contains("primary:")) {
            val rel = path.substringAfter("primary:")
            return "${Environment.getExternalStorageDirectory().absolutePath}/$rel".trimEnd('/')
        }
        return null
    }

    fun hasStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val write = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            val read = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            write && read
        }
    }

    fun requestStoragePermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
            }
        }
    }

    fun getBaseDir(): File {
        val custom = cachedCustomPath
        if (!custom.isNullOrBlank()) {
            val dir = File(custom)
            if (!dir.exists()) {
                dir.mkdirs()
            }
            return dir
        }

        val root = Environment.getExternalStorageDirectory()
        val typoDir = File(root, FOLDER_NAME_TYPO)
        val primaryDir = File(root, FOLDER_NAME_PRIMARY)

        // If user already created LXTractList folder, support it
        val targetDir = if (typoDir.exists() && typoDir.isDirectory) typoDir else primaryDir

        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        return targetDir
    }

    fun getInputFolder(): File {
        val folder = File(getBaseDir(), "input")
        if (!folder.exists()) {
            folder.mkdirs()
        }
        return folder
    }

    fun getOutputFolder(): File {
        val folder = File(getBaseDir(), "output")
        if (!folder.exists()) {
            folder.mkdirs()
        }
        return folder
    }

    fun getDataFolder(): File {
        val folder = File(getBaseDir(), "data")
        if (!folder.exists()) {
            folder.mkdirs()
        }
        return folder
    }

    /** `<root>/data/sync job logs`: one log per sync job run, and the ID resolution reports. Created if missing. */
    fun getSyncLogsFolder(): File {
        val folder = File(getDataFolder(), SYNC_LOGS_FOLDER_NAME)
        if (!folder.exists()) {
            folder.mkdirs()
        }
        return folder
    }

    /** The sync logs folder inside [dataFolderPath], a path as [getDisplayDataFolderPath] gives it. */
    fun formatDisplaySyncLogsFolderPath(dataFolderPath: String): String =
        "${dataFolderPath.trimEnd('/', '\\')}/$SYNC_LOGS_FOLDER_NAME"

    fun getBackupFolder(): File {
        val folder = File(getBaseDir(), "backup")
        if (!folder.exists()) {
            folder.mkdirs()
        }
        return folder
    }

    /**
     * Writes the JSON snapshot taken before an import into the `backup/` folder (falling back to
     * [fallbackBackupDir] if external storage is unavailable), named after [profileName], and prunes older
     * snapshots so at most [MAX_AUTO_SNAPSHOTS] files are retained.
     */
    fun createPreImportSnapshot(
        jsonContent: String,
        profileName: String,
        encrypted: Boolean,
        fallbackBackupDir: File? = null
    ): File? {
        val primaryDir = runCatching { getBackupFolder() }.getOrNull()
        val targetDirs = listOfNotNull(primaryDir, fallbackBackupDir)
        for (dir in targetDirs) {
            val saved = runCatching { writeSnapshotAndPrune(dir, jsonContent, profileName, encrypted) }.getOrNull()
            if (saved != null) return saved
        }
        return null
    }

    internal fun writeSnapshotAndPrune(
        backupDir: File,
        jsonContent: String,
        profileName: String,
        encrypted: Boolean,
        timestampMillis: Long = System.currentTimeMillis(),
        maxSnapshots: Int = MAX_AUTO_SNAPSHOTS
    ): File {
        if (!backupDir.exists() && !backupDir.mkdirs()) {
            throw IllegalStateException("Cannot create backup directory: ${backupDir.absolutePath}")
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(timestampMillis))
        val name = AutoBackupRules.fileSafeProfileName(profileName)
        val suffix = if (encrypted) "_Encrypted" else ""
        val targetFile = File(backupDir, "$SNAPSHOT_FILE_PREFIX${name}_$stamp$suffix.json")
        FileOutputStream(targetFile).use { fos ->
            fos.write(jsonContent.toByteArray(Charsets.UTF_8))
            fos.flush()
        }

        // Newest first by the time in the name: the profile name comes first, so the plain name order is not by date.
        val existingSnapshots = backupDir.listFiles { file -> file.isFile }.orEmpty()
            .mapNotNull { file ->
                val match = SNAPSHOT_FILE_PATTERN.matchEntire(file.name)
                    ?: LEGACY_SNAPSHOT_FILE_PATTERN.matchEntire(file.name)
                    ?: return@mapNotNull null
                match.groupValues[1] to file
            }
            .sortedWith(compareByDescending<Pair<String, File>> { it.first }.thenByDescending { it.second.lastModified() })
            .map { it.second }

        if (existingSnapshots.size > maxSnapshots) {
            existingSnapshots.drop(maxSnapshots).forEach { obsolete ->
                runCatching { obsolete.delete() }
            }
        }
        return targetFile
    }

    /**
     * Returns the human-readable report/data folder path without creating directories on disk.
     */
    fun getDisplayDataFolderPath(
        context: Context? = null,
        basePathOverride: String? = null
    ): String {
        val configured = basePathOverride?.trim()?.takeIf { it.isNotBlank() }
            ?: getCustomStoragePath(context)
        val defaultBase = if (configured == null) {
            runCatching { getDefaultBaseDir().absolutePath }.getOrNull()
        } else {
            null
        }
        return formatDisplayDataFolderPath(customPath = configured, defaultBasePath = defaultBase)
    }

    internal fun formatDisplayDataFolderPath(
        customPath: String?,
        defaultBasePath: String?
    ): String {
        val base = customPath?.trim()?.takeIf { it.isNotBlank() }
            ?: defaultBasePath?.trim()?.takeIf { it.isNotBlank() }
            ?: "/$FOLDER_NAME_PRIMARY"
        val normalized = base.trimEnd('/', '\\')
        return "$normalized/data"
    }

    fun buildResolveIdsDescription(dataFolderPath: String): String {
        return "Links entries without a database ID (Anime, Manga, Manhwa, Books, Movies, TV Shows, Games) " +
            "to MyAnimeList, AniList, MangaDex, Kitsu, TMDB, Google Books, Open Library, IGDB or RAWG. " +
            "Music isn't supported. A report is saved with the sync job logs (${formatDisplaySyncLogsFolderPath(dataFolderPath)})."
    }

    fun listDataFiles(): List<StorageFileInfo> {
        val dataDir = getDataFolder()
        val files = dataDir.listFiles() ?: return emptyList()

        return files
            .filter { it.isFile }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val type = detectType(file.name)
                StorageFileInfo(
                    file = file,
                    name = file.name,
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    fileType = type
                )
            }
    }

    fun listInputFiles(): List<StorageFileInfo> {
        val inputDir = getInputFolder()
        val files = inputDir.listFiles() ?: return emptyList()

        return files
            .filter { it.isFile && isSupportedFormat(it.name) }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val type = detectType(file.name)
                StorageFileInfo(
                    file = file,
                    name = file.name,
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    fileType = type
                )
            }
    }

    fun getDefaultAutoBackupFolder(): File = File(getBaseDir(), AUTO_BACKUP_FOLDER_NAME)

    /** Where older versions put automatic backups by default; their files are moved to [getDefaultAutoBackupFolder]. */
    fun getLegacyAutoBackupFolder(): File = File(File(getBaseDir(), "output"), AUTO_BACKUP_FOLDER_NAME)

    /** Automatic-backup folder: [customPath] when set, else `<root>/autobackup`. Created if missing. */
    fun getAutoBackupFolder(customPath: String?): File {
        val folder = customPath?.trim()?.takeIf { it.isNotBlank() }?.let { File(it) } ?: getDefaultAutoBackupFolder()
        if (!folder.exists()) {
            folder.mkdirs()
        }
        return folder
    }

    fun exportToJsonFile(jsonContent: String, profileName: String, encrypted: Boolean = false): File {
        val outputDir = getOutputFolder()
        val targetFile = File(outputDir, buildManualExportFileName(profileName, manualExportStamp(), encrypted))

        FileOutputStream(targetFile).use { fos ->
            fos.write(jsonContent.toByteArray(Charsets.UTF_8))
            fos.flush()
        }
        return targetFile
    }

    fun openFileInputStream(file: File): FileInputStream {
        return FileInputStream(file)
    }

    fun saveAvatarImage(context: Context, sourceUri: Uri): String? {
        return try {
            val avatarsDir = File(context.filesDir, "avatars")
            if (!avatarsDir.exists()) {
                avatarsDir.mkdirs()
            }
            val targetFile = File(avatarsDir, "avatar_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            }
            targetFile.absolutePath
        } catch (_: Exception) {
            sourceUri.toString()
        }
    }

    internal fun isSupportedFormat(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".xml") ||
                lower.endsWith(".xml.gz") ||
                lower.endsWith(".gz") ||
                lower.endsWith(".csv") ||
                lower.endsWith(".json") ||
                lower.endsWith(".tachibk") ||
                lower.endsWith(".zip")
    }

    internal fun detectType(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".tachibk") || lower.endsWith(".proto.gz") -> "Tachiyomi (.tachibk)"
            lower.endsWith(".xml.gz") || (lower.endsWith(".gz") && !lower.endsWith(".proto.gz")) -> "MAL XML (GZ)"
            lower.endsWith(".xml") -> "MAL XML"
            lower.endsWith(".csv") -> "CSV"
            lower.endsWith(".json") -> "JSON"
            lower.endsWith(".txt") || lower.endsWith(".md") -> "Report / Text"
            lower.endsWith(".zip") -> "Jellyfin Backup (.zip)"
            else -> "Data"
        }
    }
}
