package com.lx.tracklist.data.backup

/** One profile's automatic backup settings and last-run record. Every profile has its own; new ones start Off. */
data class AutoBackupSettings(
    val enabled: Boolean = false,
    val interval: AutoBackupInterval = AutoBackupInterval.DAILY,
    val maxBackups: Int = AutoBackupRules.DEFAULT_MAX_BACKUPS,
    val customFolderPath: String? = null,
    val lastBackupAt: Long = 0L,
    val lastFailureAt: Long = 0L,
    val lastError: String? = null,
    /** Absolute path of the file the last successful backup wrote. */
    val lastBackupFile: String? = null
)

/**
 * Stores [AutoBackupSettings] per profile in one SharedPreferences file as `<name>_p<profileId>` keys.
 * Pure (works on the `prefs.all` map), so it can be unit-tested.
 */
object AutoBackupPrefsCodec {

    const val ENABLED = "enabled"
    const val INTERVAL = "interval"
    const val MAX_BACKUPS = "max_backups"
    const val CUSTOM_FOLDER = "custom_folder_path"
    const val LAST_BACKUP_AT = "last_backup_at"
    const val LAST_FAILURE_AT = "last_failure_at"
    const val LAST_ERROR = "last_error"
    const val LAST_FILE = "last_backup_file"

    /** Every per-profile setting. Before per-profile settings, these keys (without a suffix) applied to every profile. */
    val SETTING_NAMES =
        listOf(ENABLED, INTERVAL, MAX_BACKUPS, CUSTOM_FOLDER, LAST_BACKUP_AT, LAST_FAILURE_AT, LAST_ERROR, LAST_FILE)

    private val PROFILE_KEY = Regex("""^(${SETTING_NAMES.joinToString("|")})_p(\d+)$""")

    fun key(name: String, profileId: Long): String = "${name}_p$profileId"

    fun keysFor(profileId: Long): List<String> = SETTING_NAMES.map { key(it, profileId) }

    /** Every profile that has at least one stored setting; profiles without any use the defaults (Off). */
    fun decodeAll(all: Map<String, *>): Map<Long, AutoBackupSettings> {
        val result = HashMap<Long, AutoBackupSettings>()
        for ((rawKey, value) in all) {
            val match = PROFILE_KEY.matchEntire(rawKey) ?: continue
            val profileId = match.groupValues[2].toLongOrNull() ?: continue
            val current = result[profileId] ?: AutoBackupSettings()
            result[profileId] = when (match.groupValues[1]) {
                ENABLED -> current.copy(enabled = value as? Boolean ?: false)
                INTERVAL -> current.copy(interval = AutoBackupInterval.fromName(value as? String))
                MAX_BACKUPS -> current.copy(
                    maxBackups = ((value as? Number)?.toInt() ?: AutoBackupRules.DEFAULT_MAX_BACKUPS)
                        .coerceIn(AutoBackupRules.MAX_BACKUPS_RANGE)
                )
                CUSTOM_FOLDER -> current.copy(customFolderPath = (value as? String)?.trim()?.takeIf { it.isNotBlank() })
                LAST_BACKUP_AT -> current.copy(lastBackupAt = (value as? Number)?.toLong() ?: 0L)
                LAST_FAILURE_AT -> current.copy(lastFailureAt = (value as? Number)?.toLong() ?: 0L)
                LAST_ERROR -> current.copy(lastError = value as? String)
                LAST_FILE -> current.copy(lastBackupFile = (value as? String)?.trim()?.takeIf { it.isNotBlank() })
                else -> current
            }
        }
        return result
    }

    /**
     * Moves the old app-wide settings onto [activeProfileId] (the profile in use when the app was updated), so
     * only that profile keeps automatic backups On. Returns the edits to apply: a `null` value removes the key.
     * Empty when there is nothing to migrate. A setting the profile already has is not overwritten.
     */
    fun legacyMigration(all: Map<String, *>, activeProfileId: Long): Map<String, Any?> {
        val edits = LinkedHashMap<String, Any?>()
        for (name in SETTING_NAMES) {
            if (!all.containsKey(name)) continue
            val target = key(name, activeProfileId)
            val value = all[name]
            if (!all.containsKey(target) && value != null) edits[target] = value
            edits[name] = null
        }
        return edits
    }
}
