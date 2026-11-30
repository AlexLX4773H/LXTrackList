package com.lx.tracklist.data.backup

import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class AutoBackupInterval(val days: Int, val label: String) {
    DAILY(1, "Daily"),
    EVERY_2_DAYS(2, "Every 2 days"),
    WEEKLY(7, "Weekly");

    companion object {
        fun fromName(name: String?): AutoBackupInterval = entries.firstOrNull { it.name == name } ?: DAILY
    }
}

/** Scheduling, naming and retention rules for automatic backups. Pure, so they can be unit-tested. */
object AutoBackupRules {

    const val FILE_PREFIX = "LX_AutoBackup_"
    const val DEFAULT_MAX_BACKUPS = 7
    val MAX_BACKUPS_RANGE = 1..99
    const val FAILURE_RETRY_DELAY_MS = 60L * 60L * 1000L
    private const val MAX_NAME_CHARS = 40
    private const val ENCRYPTED_SUFFIX = "_Encrypted"

    private val FILE_PATTERN = Regex("""^LX_AutoBackup_(\d{8}_\d{6})_P(\d+)_.*\.json$""")
    private val STAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)

    /**
     * Calendar-day rule: a backup is due once at least [AutoBackupInterval.days] local calendar days have
     * passed since the last one (Daily = no backup yet today). A clock set backwards is never due.
     */
    fun isBackupDue(
        lastBackupAt: Long,
        now: Long,
        interval: AutoBackupInterval,
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (lastBackupAt <= 0L) return true
        val lastDate = Instant.ofEpochMilli(lastBackupAt).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(lastDate, today) >= interval.days
    }

    /**
     * Whether a check should start a backup now. After a failed run it waits [FAILURE_RETRY_DELAY_MS]
     * so a persistent problem doesn't raise a failure notification on every check.
     */
    fun shouldAttempt(
        enabled: Boolean,
        lastBackupAt: Long,
        lastFailureAt: Long,
        now: Long,
        interval: AutoBackupInterval,
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (!enabled) return false
        if (!isBackupDue(lastBackupAt, now, interval, zone)) return false
        if (lastFailureAt > 0L && now >= lastFailureAt && now - lastFailureAt < FAILURE_RETRY_DELAY_MS) return false
        return true
    }

    fun sanitizeProfileName(name: String): String {
        val cleaned = name.trim()
            .replace(Regex("[^\\p{L}\\p{N}]+"), "-")
            .trim('-')
            .take(MAX_NAME_CHARS)
            .trim('-')
        return cleaned.ifBlank { "Profile" }
    }

    /** e.g. `LX_AutoBackup_20261130_101500_P1_Main-Profile.json`; timestamp first so names sort by date. */
    fun buildBackupFileName(
        timestampMillis: Long,
        profileId: Long,
        profileName: String,
        encrypted: Boolean,
        zone: ZoneId = ZoneId.systemDefault()
    ): String {
        val stamp = STAMP_FORMAT.format(Instant.ofEpochMilli(timestampMillis).atZone(zone))
        val suffix = if (encrypted) ENCRYPTED_SUFFIX else ""
        return "$FILE_PREFIX${stamp}_P${profileId}_${sanitizeProfileName(profileName)}$suffix.json"
    }

    /** This profile's automatic backups in [dir], newest first. Matched by profile id, so renames don't matter. */
    fun listProfileBackups(dir: File, profileId: Long): List<File> {
        val files = dir.listFiles { file -> file.isFile } ?: return emptyList()
        return files
            .mapNotNull { file ->
                val match = FILE_PATTERN.matchEntire(file.name) ?: return@mapNotNull null
                if (match.groupValues[2].toLongOrNull() != profileId) return@mapNotNull null
                match.groupValues[1] to file
            }
            .sortedWith(compareByDescending<Pair<String, File>> { it.first }.thenByDescending { it.second.lastModified() })
            .map { it.second }
    }

    /** Deletes this profile's automatic backups beyond the newest [keep]; returns the files it deleted. */
    fun pruneProfileBackups(dir: File, profileId: Long, keep: Int): List<File> {
        val obsolete = listProfileBackups(dir, profileId).drop(keep.coerceAtLeast(1))
        return obsolete.filter { it.delete() }
    }

    /** Removes `.tmp` files left behind by a backup that was interrupted. */
    fun deleteLeftoverTempFiles(dir: File) {
        dir.listFiles { file -> file.isFile && file.name.startsWith(FILE_PREFIX) && file.name.endsWith(".tmp") }
            ?.forEach { runCatching { it.delete() } }
    }
}
