package com.lx.tracklist.data.local

import android.util.Log
import com.lx.tracklist.BuildConfig
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.remote.SyncJob
import com.lx.tracklist.data.remote.SyncResult
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** What syncing one entry did, as its log line names it. */
enum class SyncLogOutcome(val label: String) {
    UPDATED("UPDATED"),
    UNCHANGED("NO CHANGE"),
    SKIPPED("SKIPPED"),
    FAILED("FAILED")
}

/**
 * The log of one sync job run. Each line is appended to [file] as it happens, so a run that is
 * killed still leaves what it did. Entries sync in parallel, so writes are serialized. Without a
 * file (the folder could not be written) every call does nothing.
 */
class SyncRunLog internal constructor(
    val file: File?,
    private val startedAt: Long,
    private val clock: () -> Long,
    private val timeZone: TimeZone
) {
    private val lock = Any()
    private val counts = IntArray(SyncLogOutcome.entries.size)
    private var finished = false

    @Volatile
    private var writable = file != null

    /** One entry's line: when, what happened, its title, and [detail] (what changed, or the error). */
    fun entry(title: String, outcome: SyncLogOutcome, detail: String? = null) {
        val line = buildString {
            append(outcome.label.padEnd(OUTCOME_WIDTH))
            append(title.oneLine())
            detail?.oneLine()?.takeIf { it.isNotEmpty() }?.let { append(" · ").append(it) }
        }
        synchronized(lock) {
            if (finished) return
            counts[outcome.ordinal]++
            appendTimed(line)
        }
    }

    /** [entry]'s line, labelled with its title and stored id. */
    fun entry(entry: MediaEntry, outcome: SyncLogOutcome, detail: String? = null) {
        entry(SyncJobLogs.label(entry), outcome, detail)
    }

    /** A line about the run itself, such as how many entries are eligible. */
    fun note(text: String) {
        synchronized(lock) {
            if (finished) return
            appendTimed(text.oneLine())
        }
    }

    /**
     * Writes the footer: when the run ended, how long it took, what its entries did, and how it
     * ended ([result]'s message, cancel or error). Only the first call writes.
     */
    fun finish(result: SyncResult?) {
        synchronized(lock) {
            if (finished) return
            finished = true
            val endedAt = clock()
            val tally = SyncLogOutcome.entries
                .filter { counts[it.ordinal] > 0 }
                .joinToString(", ") { "${counts[it.ordinal]} ${it.label.lowercase(Locale.ROOT)}" }
                .ifEmpty { "none" }
            val outcome = when {
                result == null -> "Stopped before finishing"
                result.isCancelled -> "Canceled"
                result.isError -> "Failed"
                else -> "Completed"
            }
            val footer = buildString {
                appendLine(RULE)
                appendLine("Ended:    ${dateTime(endedAt)} (${SyncJobLogs.formatDuration(endedAt - startedAt)})")
                appendLine("Entries:  $tally")
                appendLine("Outcome:  $outcome")
                result?.message?.oneLine()?.takeIf { it.isNotEmpty() }?.let { appendLine("Message:  $it") }
            }
            appendRaw(footer)
        }
    }

    internal fun writeHeader(jobName: String, mode: String, profileName: String?, appVersion: String) {
        val header = buildString {
            appendLine("LX Track List · $jobName")
            appendLine("Mode:     $mode")
            profileName?.takeIf { it.isNotBlank() }?.let { appendLine("Profile:  ${it.oneLine()}") }
            appendLine("Started:  ${dateTime(startedAt)}")
            appendLine("App:      $appVersion")
            appendLine(RULE)
        }
        synchronized(lock) { appendRaw(header) }
    }

    private fun appendTimed(line: String) {
        appendRaw("${format("HH:mm:ss", clock())}  $line\n")
    }

    private fun appendRaw(text: String) {
        val target = file ?: return
        if (!writable) return
        try {
            FileOutputStream(target, true).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        } catch (e: Exception) {
            writable = false
            SyncJobLogs.warn("Could not write sync log ${target.absolutePath}: ${e.message}")
        }
    }

    private fun dateTime(millis: Long) = format("yyyy-MM-dd HH:mm:ss", millis)

    private fun format(pattern: String, millis: Long): String =
        SimpleDateFormat(pattern, Locale.US).apply { timeZone = this@SyncRunLog.timeZone }.format(Date(millis))

    private fun String.oneLine(): String = replace(Regex("\\s+"), " ").trim()

    private companion object {
        val OUTCOME_WIDTH = SyncLogOutcome.entries.maxOf { it.label.length } + 2
        val RULE = "-".repeat(60)
    }
}

/**
 * One text log per sync job run in `<root>/data/sync job logs/`, named after the job and the
 * time it started (`Anime_Manga_Sync_20261208_125102.txt`). Each job keeps its newest
 * [MAX_RUNS_PER_JOB] logs.
 */
object SyncJobLogs {

    private const val TAG = "SyncJobLogs"
    const val MAX_RUNS_PER_JOB = 20
    private const val STAMP_PATTERN = "yyyyMMdd_HHmmss"

    /**
     * Starts the log of a [job] run: creates its file in [folder], writes the header, and prunes
     * the job's older logs. With no usable [folder] the log does nothing.
     */
    fun start(
        job: SyncJob,
        mode: String,
        profileName: String?,
        folder: File? = defaultFolder(),
        clock: () -> Long = System::currentTimeMillis,
        timeZone: TimeZone = TimeZone.getDefault(),
        appVersion: String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    ): SyncRunLog {
        val startedAt = clock()
        val stem = fileStem(job)
        val file = folder?.let { createRunFile(it, stem, stamp(startedAt, timeZone)) }
        if (file == null) warn("No sync log for ${job.displayName}: the logs folder can't be written")
        val log = SyncRunLog(file, startedAt, clock, timeZone)
        log.writeHeader(job.displayName, mode, profileName, appVersion)
        if (folder != null && file != null) prune(folder, runFilePattern(stem, "txt"), MAX_RUNS_PER_JOB)
        return log
    }

    /** "Fetch Missing", "Re-fetch All, replacing custom covers", "Re-fetch (3 selected entries)". */
    fun modeLabel(forceRefresh: Boolean, replaceCustomCovers: Boolean = false, selectedCount: Int? = null): String {
        val base = when {
            selectedCount == null -> if (forceRefresh) "Re-fetch All" else "Fetch Missing"
            else -> {
                val noun = if (selectedCount == 1) "entry" else "entries"
                "${if (forceRefresh) "Re-fetch" else "Fetch Missing"} ($selectedCount selected $noun)"
            }
        }
        return if (forceRefresh && replaceCustomCovers) "$base, replacing custom covers" else base
    }

    /** "Title [MAL #123]", or the bare title when the entry has no stored id. */
    internal fun label(entry: MediaEntry): String {
        val id = entry.externalId?.trim()?.takeIf { it.isNotEmpty() } ?: return entry.title
        val source = entry.externalSource?.trim()?.takeIf { it.isNotEmpty() }?.let { "$it " }.orEmpty()
        return "${entry.title} [$source#$id]"
    }

    /** The job's name as a file name: "Anime & Manga Sync" is `Anime_Manga_Sync`. */
    internal fun fileStem(job: SyncJob): String =
        job.displayName.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_')

    internal fun stamp(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat(STAMP_PATTERN, Locale.US).apply { this.timeZone = timeZone }.format(Date(millis))

    /** `<stem>_<stamp>[_<n>].<extension>`; group 1 is the stamp with its `_<n>` suffix, so it sorts by time. */
    internal fun runFilePattern(stem: String, vararg extensions: String): Regex {
        val anyExtension = extensions.joinToString("|") { Regex.escape(it) }
        return Regex("^${Regex.escape(stem)}_(\\d{8}_\\d{6}(?:_\\d+)?)\\.(?:$anyExtension)$")
    }

    /**
     * Deletes the files in [folder] that [pattern] matches, except those of the newest [keep]
     * stamps (group 1). Files sharing a stamp, such as a report's `.txt` and `.json`, are one run.
     */
    internal fun prune(folder: File, pattern: Regex, keep: Int) {
        val runs = folder.listFiles { file -> file.isFile }.orEmpty()
            .mapNotNull { file -> pattern.matchEntire(file.name)?.let { it.groupValues[1] to file } }
        val kept = runs.map { it.first }.distinct().sortedDescending().take(keep).toSet()
        runs.filter { it.first !in kept }.forEach { (_, file) -> runCatching { file.delete() } }
    }

    /** "45s", "2m 8s", "1h 3m". */
    internal fun formatDuration(millis: Long): String {
        val totalSeconds = (millis.coerceAtLeast(0L) + 500L) / 1000L
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    internal fun warn(message: String) {
        try {
            Log.w(TAG, message)
        } catch (_: RuntimeException) {}
    }

    private fun defaultFolder(): File? = runCatching { StorageHelper.getSyncLogsFolder() }.getOrNull()

    /** A new file named for [stem] and [stamp], `_2`, `_3`... when a run of the same second exists. */
    private fun createRunFile(folder: File, stem: String, stamp: String): File? {
        if (!folder.isDirectory && !folder.mkdirs()) return null
        var candidate = File(folder, "${stem}_$stamp.txt")
        var suffix = 2
        while (candidate.exists()) {
            candidate = File(folder, "${stem}_${stamp}_$suffix.txt")
            suffix++
        }
        return candidate
    }
}

/** What a sync changed in an entry, as a log line lists it. */
object SyncLogDiff {

    fun changedFields(before: MediaEntry, after: MediaEntry): List<String> = buildList {
        if (before.coverImageUri != after.coverImageUri) add(coverChange(before.coverImageUri, after.coverImageUri))
        if (before.title != after.title) add("title")
        if (before.alternateTitle != after.alternateTitle) add("alternate titles")
        if (before.creator != after.creator) add("creator")
        if (before.description != after.description) add("synopsis")
        if (before.tags != after.tags) add("tags")
        if (before.externalId != after.externalId || before.externalSource != after.externalSource) {
            add("id ${after.externalSource ?: "?"} #${after.externalId ?: "?"}")
        }
        number("episodes", before.totalEpisodes, after.totalEpisodes)
        number("seasons", before.totalSeasons, after.totalSeasons)
        number("chapters", before.totalChapters, after.totalChapters)
        number("volumes", before.totalVolumes, after.totalVolumes)
        number("pages", before.totalPages, after.totalPages)
        if (before.episodeLengthMinutes != after.episodeLengthMinutes || before.durationMinutes != after.durationMinutes) add("runtime")
        if (before.airedStartDate != after.airedStartDate || before.airedEndDate != after.airedEndDate) add("dates")
        if (before.isAiring != after.isAiring) add(if (after.isAiring) "now airing" else "no longer airing")
        if (before.broadcastTime != after.broadcastTime || before.nextAiringEpoch != after.nextAiringEpoch) add("schedule")
        if (before.externalScore != after.externalScore) add("score")
        if (before.isAdult != after.isAdult) add("18+ flag")
        if (before.originalLanguage != after.originalLanguage) add("language")
        if (before.relatedEntriesJson != after.relatedEntriesJson) add("related entries")
        if (before.gamePlatforms != after.gamePlatforms) add("platforms")
        if (before.seasonEpisodesJson != after.seasonEpisodesJson) add("season episodes")
    }

    /** [changedFields] as one line, or null when nothing changed. */
    fun describe(before: MediaEntry, after: MediaEntry): String? =
        changedFields(before, after).takeIf { it.isNotEmpty() }?.joinToString(", ")

    private fun MutableList<String>.number(name: String, before: Int, after: Int) {
        if (before != after) add("$name $before → $after")
    }

    private fun coverChange(before: String?, after: String?): String = when {
        PlaceholderCovers.isPlaceholder(before) -> "cover (MAL placeholder replaced)"
        before.isNullOrBlank() -> "cover added"
        after.isNullOrBlank() -> "cover removed"
        else -> "cover"
    }
}
