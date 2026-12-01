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
    const val FALLBACK_PROFILE_NAME = "Profile"
    /** Room for the name inside Android's 255-byte file-name limit, next to the prefix, stamp, id and suffixes. */
    private const val MAX_NAME_BYTES = 150
    private const val ENCRYPTED_SUFFIX = "_Encrypted"

    /** `LX_AutoBackup_<name>_<stamp>_P<id>[_Encrypted].json`; the greedy name part anchors on the last stamp and id. */
    private val FILE_PATTERN = Regex("""^LX_AutoBackup_.+_(\d{8}_\d{6})_P(\d+)(?:_Encrypted)?\.json$""")
    /** Older versions: `LX_AutoBackup_<stamp>_P<id>_<name>.json`. */
    private val LEGACY_FILE_PATTERN = Regex("""^LX_AutoBackup_(\d{8}_\d{6})_P(\d+)_.*\.json$""")
    private val STAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
    private val WHITESPACE = Regex("""\s+""")
    private val NOT_ALLOWED_IN_FILE_NAMES = Regex("""[\\/:*?"<>|\p{Cntrl}]""")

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

    /**
     * The profile name as typed (spaces, capitals, any script, emoji), with only the characters a file name
     * can't hold replaced by `-`. Cut between whole characters if it would make the file name too long.
     */
    fun fileSafeProfileName(name: String): String {
        val cleaned = name
            .replace(WHITESPACE, " ")
            .replace(NOT_ALLOWED_IN_FILE_NAMES, "-")
            .trimFileNameEnds()
        return capUtf8Bytes(cleaned, MAX_NAME_BYTES).trimFileNameEnds().ifEmpty { FALLBACK_PROFILE_NAME }
    }

    private fun String.trimFileNameEnds(): String = trim(' ', '.', '-')

    private fun capUtf8Bytes(text: String, maxBytes: Int): String {
        var bytes = 0
        var end = 0
        while (end < text.length) {
            val codePoint = text.codePointAt(end)
            val size = when {
                codePoint < 0x80 -> 1
                codePoint < 0x800 -> 2
                codePoint < 0x10000 -> 3
                else -> 4
            }
            if (bytes + size > maxBytes) break
            bytes += size
            end += Character.charCount(codePoint)
        }
        return text.substring(0, end)
    }

    /** e.g. `LX_AutoBackup_Main Profile_20261130_101500_P1.json`; name first so a profile's files sit together. */
    fun buildBackupFileName(
        timestampMillis: Long,
        profileId: Long,
        profileName: String,
        encrypted: Boolean,
        zone: ZoneId = ZoneId.systemDefault()
    ): String {
        val stamp = STAMP_FORMAT.format(Instant.ofEpochMilli(timestampMillis).atZone(zone))
        val suffix = if (encrypted) ENCRYPTED_SUFFIX else ""
        return "$FILE_PREFIX${fileSafeProfileName(profileName)}_${stamp}_P$profileId$suffix.json"
    }

    /** The (stamp, profile id) of an automatic backup file name, current or older format; null for other files. */
    private fun parseBackupName(name: String): Pair<String, Long>? {
        val match = FILE_PATTERN.matchEntire(name) ?: LEGACY_FILE_PATTERN.matchEntire(name) ?: return null
        val profileId = match.groupValues[2].toLongOrNull() ?: return null
        return match.groupValues[1] to profileId
    }

    /** This profile's automatic backups in [dir], newest first. Matched by profile id, so renames don't matter. */
    fun listProfileBackups(dir: File, profileId: Long): List<File> {
        val files = dir.listFiles { file -> file.isFile } ?: return emptyList()
        return files
            .mapNotNull { file ->
                val (stamp, id) = parseBackupName(file.name) ?: return@mapNotNull null
                if (id != profileId) return@mapNotNull null
                stamp to file
            }
            .sortedWith(compareByDescending<Pair<String, File>> { it.first }.thenByDescending { it.second.lastModified() })
            .map { it.second }
    }

    /**
     * Moves every automatic backup from [from] into [to] (used when the default folder changed). A file whose
     * name already exists in [to] stays where it is. [from] is deleted once nothing is left in it.
     * Returns the moved files at their new location.
     */
    fun moveBackups(from: File, to: File): List<File> {
        if (!from.isDirectory) return emptyList()
        deleteLeftoverTempFiles(from)
        val backups = from.listFiles { file -> file.isFile && parseBackupName(file.name) != null }.orEmpty()
        if (backups.isNotEmpty() && !to.isDirectory && !to.mkdirs()) return emptyList()
        val moved = backups.mapNotNull { source ->
            val target = File(to, source.name)
            if (target.exists()) return@mapNotNull null
            val ok = source.renameTo(target) || runCatching {
                source.copyTo(target)
                source.delete()
                true
            }.getOrElse {
                target.delete()
                false
            }
            target.takeIf { ok }
        }
        if (from.listFiles().isNullOrEmpty()) from.delete()
        return moved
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
