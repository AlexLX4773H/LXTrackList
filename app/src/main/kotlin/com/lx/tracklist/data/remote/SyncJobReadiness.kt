package com.lx.tracklist.data.remote

import com.lx.tracklist.data.local.FailedCoverTracker
import com.lx.tracklist.data.local.PlaceholderCovers
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.remote.mal.MalSyncProgress
import java.util.Locale

enum class BatteryMode(val badgeLabel: String) {
    UNRESTRICTED("UNRESTRICTED"),
    OPTIMIZED("OPTIMIZED"),
    RESTRICTED("RESTRICTED")
}

/**
 * Standardized status/readiness badge states rendered on External Sync Job cards.
 */
enum class SyncJobBadgeState(val label: String) {
    SYNCING("SYNCING"),
    RESOLVING("RESOLVING"),
    READY("READY"),
    KEY_NEEDED("KEY NEEDED"),
    NOT_LINKED("NOT LINKED"),
    ERROR("ERROR")
}

/**
 * Immutable summary of a sync job's most recent completed, canceled, or failed run.
 */
data class SyncResult(
    val finishedAt: Long,
    val updated: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val message: String? = null,
    val isError: Boolean = false,
    val isCancelled: Boolean = false
)

/**
 * Unified UI state rendered by [com.lx.tracklist.ui.components.SyncJobCard] across all 7 sync cards.
 */
data class SyncJobUiState(
    val badge: SyncJobBadgeState,
    val isRunning: Boolean = false,
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val pendingCount: Int = 0,
    val updatedCount: Int = 0,
    val failedCount: Int = 0,
    val skippedCount: Int = 0,
    val currentTitle: String = "",
    val statusMessage: String? = null,
    val warningHint: String? = null,
    val errorMessage: String? = null,
    val lastRunSummary: String? = null,
    val updatedVerb: String = "updated"
) {
    val progressFraction: Float
        get() = if (totalCount > 0) (completedCount.toFloat() / totalCount).coerceIn(0f, 1f) else 0f

    val progressSummaryText: String
        get() = if (totalCount > 0) {
            "$completedCount / $totalCount • $updatedCount $updatedVerb • $failedCount failed"
        } else {
            statusMessage?.takeIf { it.isNotBlank() } ?: "Preparing..."
        }

    val pendingDetailsText: String?
        get() = if (totalCount > 0 && (pendingCount > 0 || skippedCount > 0)) {
            buildString {
                if (pendingCount > 0) append("Pending: $pendingCount remaining")
                if (skippedCount > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("$skippedCount skipped")
                }
            }
        } else {
            null
        }
}

/**
 * Aggregated badge state for the Settings main-menu "External Sync Jobs" row.
 */
data class ExternalSyncJobsSummary(
    val badgeText: String,
    val isActive: Boolean
)

/**
 * Pure readiness helpers mapping sync manager running flags, errors, [SyncResult], and API key
 * configuration onto the canonical badge and UI states shown in Settings -> External Sync Jobs.
 */
object SyncJobReadiness {

    const val MISSING_KEY_HINT = "Add an API key in Settings → API Keys"
    const val AIRING_RESYNC_INTERVAL_MS = 24L * 60 * 60 * 1000L
    const val SYNC_OVERVIEW_TITLE = "External Sync Jobs"
    const val SYNC_OVERVIEW_DESCRIPTION =
        "Automate fetching official high-resolution posters, runtimes, broadcast dates, season & episode counts, completion times, platforms, tags, album tracks, and ratings from MyAnimeList (Jikan), MangaDex, AniList, Kitsu, The Movie Database (TMDB), Google Books, Open Library, IGDB, RAWG, SteamGridDB, Apple Music / iTunes, MusicBrainz, and Cover Art Archive."

    fun resolveBatteryMode(
        isIgnoringBatteryOptimizations: Boolean,
        isBackgroundRestricted: Boolean
    ): BatteryMode = when {
        isIgnoringBatteryOptimizations -> BatteryMode.UNRESTRICTED
        isBackgroundRestricted -> BatteryMode.RESTRICTED
        else -> BatteryMode.OPTIMIZED
    }

    fun formatBatteryCardCopy(
        batteryMode: BatteryMode,
        isAnyJobRunning: Boolean
    ): String = when (batteryMode) {
        BatteryMode.UNRESTRICTED -> if (isAnyJobRunning) {
            "Foreground Service and Unrestricted battery mode are active. Sync jobs will run to completion in the background without being paused or killed by Android when you switch apps or lock your screen."
        } else {
            "Unrestricted battery mode is enabled. Sync jobs start a Foreground Service when running so updates complete in the background without being paused or killed by Android."
        }
        BatteryMode.RESTRICTED ->
            "Android battery usage is set to Restricted for this app, which blocks background syncs when you switch apps or lock your screen. Set battery usage to \"Unrestricted\" to allow background syncing."
        BatteryMode.OPTIMIZED ->
            "Android battery optimization and OEM task killers (Samsung, Xiaomi, OnePlus, Oppo) can pause or freeze background sync when you lock your screen or switch apps. The app runs a Foreground Service during syncs, and setting battery usage to \"Unrestricted\" guarantees uninterrupted background syncing."
    }

    fun formatMalMenuSubtitle(
        isConnected: Boolean,
        username: String?,
        isAutoPushEnabled: Boolean
    ): String {
        if (!isConnected) return "Connect MyAnimeList to push watched episodes & read chapters"
        val userLabel = username?.takeIf { it.isNotBlank() } ?: "user"
        val pushStatus = if (isAutoPushEnabled) "Auto-push active" else "Auto-push off"
        return "MyAnimeList connected (@$userLabel) • $pushStatus"
    }

    fun formatMalCardSyncNote(
        lastSyncFormatted: String?,
        isAutoPushEnabled: Boolean
    ): String {
        val pushPart = if (isAutoPushEnabled) " • Live auto-sync active" else " • Auto-push off"
        val syncPart = lastSyncFormatted?.takeIf { it.isNotBlank() }?.let { " • Last synced: $it" }.orEmpty()
        return "$pushPart$syncPart"
    }

    fun evaluateNeedsSync(
        entry: MediaEntry,
        forceRefresh: Boolean,
        hasValidId: Boolean,
        missingEssentialField: Boolean,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val canReplaceCover = !(entry.isCoverLocked && !entry.coverImageUri.isNullOrBlank())
        if (forceRefresh) return true
        // A source's placeholder image is never the poster, however recent the last sync.
        if (canReplaceCover && PlaceholderCovers.isPlaceholder(entry.coverImageUri)) return true
        val lastSyncAt = entry.lastMetadataSyncAt ?: return true
        val elapsed = now - lastSyncAt
        if (elapsed in 0L until AIRING_RESYNC_INTERVAL_MS) return false
        val isCoverBroken = if (canReplaceCover) {
            try {
                val uri = entry.coverImageUri
                uri?.startsWith("file:") == true ||
                    (!uri.isNullOrBlank() && FailedCoverTracker.isEntryCoverBroken(entry))
            } catch (_: Throwable) {
                entry.coverImageUri?.startsWith("file:") == true
            }
        } else {
            false
        }
        if (isCoverBroken) return true
        if (!hasValidId) return true
        if (entry.isAiring) return true
        return missingEssentialField
    }

    /**
     * Returns true when [uri] points to a user-picked custom cover (`data:`, `content://`,
     * `file:`, or a SteamGridDB custom poster pick) that Re-fetch All should keep by default.
     */
    fun isUserPickedCover(uri: String?): Boolean {
        val clean = uri?.trim()?.lowercase(Locale.ROOT) ?: return false
        if (clean.isBlank()) return false
        return clean.startsWith("data:") ||
            clean.startsWith("content:") ||
            clean.startsWith("file:") ||
            clean.contains("steamgriddb.com")
    }

    /**
     * Resolves the cover URI after metadata sync, keeping user-picked custom covers unless
     * [forceRefresh] and [replaceCustomCovers] are both true. A placeholder never comes in, and
     * a stored one is replaced like a broken cover.
     */
    fun resolveSyncedCoverUri(
        existingUri: String?,
        incomingUri: String?,
        isCoverBroken: Boolean = false,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false,
        isCoverLocked: Boolean = false
    ): String? {
        if (isCoverLocked && !existingUri.isNullOrBlank()) return existingUri
        val incoming = PlaceholderCovers.realPosterOrNull(incomingUri) ?: return existingUri
        val existing = existingUri?.takeIf { it.isNotBlank() } ?: return incoming
        val isUserPicked = isUserPickedCover(existing)
        val shouldReplace = when {
            isUserPicked -> forceRefresh && replaceCustomCovers
            forceRefresh -> true
            isCoverBroken || PlaceholderCovers.isPlaceholder(existing) -> true
            else -> false
        }
        return if (shouldReplace && incoming != existing) incoming else existing
    }

    fun buildSyncResult(
        updated: Int = 0,
        failed: Int = 0,
        skipped: Int = 0,
        total: Int = updated + failed + skipped,
        lastError: String? = null,
        emptyOrInfoMessage: String? = null,
        isCancelled: Boolean = false,
        finishedAt: Long = System.currentTimeMillis()
    ): SyncResult {
        val allFailed = !isCancelled && total > 0 && failed >= total && updated == 0
        val fatalNoItemsError = !isCancelled && total == 0 && updated == 0 &&
            !lastError.isNullOrBlank() && emptyOrInfoMessage == null
        val isErr = allFailed || fatalNoItemsError
        val msg = when {
            isCancelled -> emptyOrInfoMessage ?: "Sync canceled"
            isErr -> lastError ?: emptyOrInfoMessage ?: "Sync failed"
            else -> emptyOrInfoMessage
        }
        return SyncResult(
            finishedAt = finishedAt,
            updated = updated,
            failed = failed,
            skipped = skipped,
            message = msg,
            isError = isErr,
            isCancelled = isCancelled
        )
    }

    fun formatRelativeTimeAgo(
        finishedAt: Long,
        now: Long = System.currentTimeMillis()
    ): String {
        val diffMs = (now - finishedAt).coerceAtLeast(0L)
        return when {
            diffMs < 60_000L -> "just now"
            diffMs < 3_600_000L -> "${diffMs / 60_000L} min ago"
            diffMs < 86_400_000L -> "${diffMs / 3_600_000L} h ago"
            else -> "${diffMs / 86_400_000L} d ago"
        }
    }

    fun formatLastRunSummary(
        result: SyncResult,
        now: Long = System.currentTimeMillis(),
        updatedVerb: String = "updated"
    ): String {
        if (result.isError) {
            return result.message?.takeIf { it.isNotBlank() }
                ?: "Sync failed (${formatRelativeTimeAgo(result.finishedAt, now)})"
        }
        val ago = formatRelativeTimeAgo(result.finishedAt, now)
        return when {
            result.isCancelled -> buildString {
                append("Canceled ")
                append(ago)
                if (result.updated > 0 || result.failed > 0 || result.skipped > 0) {
                    append(" • ${result.updated} $updatedVerb")
                    if (result.failed > 0) append(" • ${result.failed} failed")
                    if (result.skipped > 0) append(" • ${result.skipped} skipped")
                }
            }
            result.updated > 0 || result.failed > 0 || result.skipped > 0 -> buildString {
                append("Last run ")
                append(ago)
                append(" • ")
                append("${result.updated} $updatedVerb")
                if (result.failed > 0) append(" • ${result.failed} failed")
                if (result.skipped > 0) append(" • ${result.skipped} skipped")
            }
            !result.message.isNullOrBlank() -> "Last run $ago • ${result.message}"
            else -> "Last run $ago • 0 $updatedVerb"
        }
    }

    internal fun hasFatalJobError(
        isRunning: Boolean,
        isCompleted: Boolean,
        updatedCount: Int,
        failedCount: Int,
        totalCount: Int,
        errorMessage: String?
    ): Boolean {
        if (isRunning || errorMessage.isNullOrBlank()) return false
        val trimmed = errorMessage.trim()
        if (trimmed.startsWith("No ", ignoreCase = true) ||
            trimmed.contains("already up to date", ignoreCase = true) ||
            trimmed.contains("cancel", ignoreCase = true)
        ) {
            return false
        }
        if (!isCompleted) return true
        if (totalCount == 0) return true
        return failedCount >= totalCount && updatedCount == 0
    }

    fun jikanBadge(isRunning: Boolean, hasError: Boolean = false): SyncJobBadgeState = when {
        isRunning -> SyncJobBadgeState.SYNCING
        hasError -> SyncJobBadgeState.ERROR
        else -> SyncJobBadgeState.READY
    }

    fun tmdbBadge(
        isRunning: Boolean,
        isTmdbConfigured: Boolean,
        hasError: Boolean = false
    ): SyncJobBadgeState = when {
        isRunning -> SyncJobBadgeState.SYNCING
        !isTmdbConfigured -> SyncJobBadgeState.KEY_NEEDED
        hasError -> SyncJobBadgeState.ERROR
        else -> SyncJobBadgeState.READY
    }

    fun bookBadge(isRunning: Boolean, hasError: Boolean = false): SyncJobBadgeState = when {
        isRunning -> SyncJobBadgeState.SYNCING
        hasError -> SyncJobBadgeState.ERROR
        else -> SyncJobBadgeState.READY
    }

    fun gameBadge(
        isRunning: Boolean,
        isIgdbConfigured: Boolean,
        isRawgConfigured: Boolean,
        hasError: Boolean = false
    ): SyncJobBadgeState = when {
        isRunning -> SyncJobBadgeState.SYNCING
        !isIgdbConfigured && !isRawgConfigured -> SyncJobBadgeState.KEY_NEEDED
        hasError -> SyncJobBadgeState.ERROR
        else -> SyncJobBadgeState.READY
    }

    fun musicBadge(isRunning: Boolean, hasError: Boolean = false): SyncJobBadgeState = when {
        isRunning -> SyncJobBadgeState.SYNCING
        hasError -> SyncJobBadgeState.ERROR
        else -> SyncJobBadgeState.READY
    }

    fun softwareBadge(isRunning: Boolean, hasError: Boolean = false): SyncJobBadgeState = when {
        isRunning -> SyncJobBadgeState.SYNCING
        hasError -> SyncJobBadgeState.ERROR
        else -> SyncJobBadgeState.READY
    }

    fun resolveIdsBadge(isRunning: Boolean, hasError: Boolean = false): SyncJobBadgeState = when {
        isRunning -> SyncJobBadgeState.RESOLVING
        hasError -> SyncJobBadgeState.ERROR
        else -> SyncJobBadgeState.READY
    }

    fun malBadge(
        isRunning: Boolean,
        isConfigured: Boolean,
        isConnected: Boolean,
        hasError: Boolean = false
    ): SyncJobBadgeState = when {
        isRunning -> SyncJobBadgeState.SYNCING
        !isConfigured -> SyncJobBadgeState.KEY_NEEDED
        !isConnected -> SyncJobBadgeState.NOT_LINKED
        hasError -> SyncJobBadgeState.ERROR
        else -> SyncJobBadgeState.READY
    }

    private fun resolveOutcomeMessages(
        isRunning: Boolean,
        fatalProgressError: Boolean,
        progressErrorMessage: String?,
        lastResult: SyncResult?,
        now: Long,
        updatedVerb: String = "updated",
        fallbackSummary: String? = null
    ): Pair<String?, String?> {
        if (isRunning) return null to null
        if (lastResult != null) {
            return if (lastResult.isError) {
                val errText = lastResult.message?.takeIf { it.isNotBlank() } ?: progressErrorMessage ?: "Sync failed"
                errText to null
            } else {
                null to formatLastRunSummary(lastResult, now = now, updatedVerb = updatedVerb)
            }
        }
        val err = if (fatalProgressError) progressErrorMessage else null
        return err to fallbackSummary
    }

    fun jikanUiState(
        progress: JikanSyncProgress,
        lastResult: SyncResult? = null,
        now: Long = System.currentTimeMillis()
    ): SyncJobUiState {
        val fatalProgressError = hasFatalJobError(
            isRunning = progress.isRunning,
            isCompleted = progress.isCompleted,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            totalCount = progress.totalCount,
            errorMessage = progress.lastErrorMessage
        )
        val hasError = (!progress.isRunning && lastResult?.isError == true) || (lastResult == null && fatalProgressError)
        val (errMsg, summary) = resolveOutcomeMessages(
            isRunning = progress.isRunning,
            fatalProgressError = fatalProgressError,
            progressErrorMessage = progress.lastErrorMessage,
            lastResult = lastResult,
            now = now
        )
        return SyncJobUiState(
            badge = jikanBadge(progress.isRunning, hasError = hasError),
            isRunning = progress.isRunning,
            completedCount = progress.completedCount,
            totalCount = progress.totalCount,
            pendingCount = progress.pendingCount,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            currentTitle = progress.currentTitle,
            statusMessage = progress.statusMessage,
            errorMessage = errMsg,
            lastRunSummary = summary
        )
    }

    fun tmdbUiState(
        progress: TmdbSyncProgress,
        isTmdbConfigured: Boolean,
        lastResult: SyncResult? = null,
        now: Long = System.currentTimeMillis()
    ): SyncJobUiState {
        val fatalProgressError = hasFatalJobError(
            isRunning = progress.isRunning,
            isCompleted = progress.isCompleted,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            totalCount = progress.totalCount,
            errorMessage = progress.lastErrorMessage
        )
        val hasError = isTmdbConfigured && ((!progress.isRunning && lastResult?.isError == true) || (lastResult == null && fatalProgressError))
        val (errMsg, summary) = if (isTmdbConfigured) {
            resolveOutcomeMessages(
                isRunning = progress.isRunning,
                fatalProgressError = fatalProgressError,
                progressErrorMessage = progress.lastErrorMessage,
                lastResult = lastResult,
                now = now
            )
        } else {
            null to null
        }
        return SyncJobUiState(
            badge = tmdbBadge(progress.isRunning, isTmdbConfigured, hasError = hasError),
            isRunning = progress.isRunning,
            completedCount = progress.completedCount,
            totalCount = progress.totalCount,
            pendingCount = progress.pendingCount,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            currentTitle = progress.currentTitle,
            statusMessage = progress.statusMessage,
            warningHint = if (!isTmdbConfigured) MISSING_KEY_HINT else null,
            errorMessage = errMsg,
            lastRunSummary = summary
        )
    }

    fun bookUiState(
        progress: BookSyncProgress,
        lastResult: SyncResult? = null,
        now: Long = System.currentTimeMillis()
    ): SyncJobUiState {
        val fatalProgressError = hasFatalJobError(
            isRunning = progress.isRunning,
            isCompleted = progress.isCompleted,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            totalCount = progress.totalCount,
            errorMessage = progress.lastErrorMessage
        )
        val hasError = (!progress.isRunning && lastResult?.isError == true) || (lastResult == null && fatalProgressError)
        val (errMsg, summary) = resolveOutcomeMessages(
            isRunning = progress.isRunning,
            fatalProgressError = fatalProgressError,
            progressErrorMessage = progress.lastErrorMessage,
            lastResult = lastResult,
            now = now
        )
        return SyncJobUiState(
            badge = bookBadge(progress.isRunning, hasError = hasError),
            isRunning = progress.isRunning,
            completedCount = progress.completedCount,
            totalCount = progress.totalCount,
            pendingCount = progress.pendingCount,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            currentTitle = progress.currentTitle,
            statusMessage = progress.statusMessage,
            errorMessage = errMsg,
            lastRunSummary = summary
        )
    }

    fun gameUiState(
        progress: GameSyncProgress,
        isIgdbConfigured: Boolean,
        isRawgConfigured: Boolean,
        lastResult: SyncResult? = null,
        now: Long = System.currentTimeMillis()
    ): SyncJobUiState {
        val keysConfigured = isIgdbConfigured || isRawgConfigured
        val fatalProgressError = hasFatalJobError(
            isRunning = progress.isRunning,
            isCompleted = progress.isCompleted,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            totalCount = progress.totalCount,
            errorMessage = progress.lastErrorMessage
        )
        val hasError = keysConfigured && ((!progress.isRunning && lastResult?.isError == true) || (lastResult == null && fatalProgressError))
        val (errMsg, summary) = if (keysConfigured) {
            resolveOutcomeMessages(
                isRunning = progress.isRunning,
                fatalProgressError = fatalProgressError,
                progressErrorMessage = progress.lastErrorMessage,
                lastResult = lastResult,
                now = now
            )
        } else {
            null to null
        }
        return SyncJobUiState(
            badge = gameBadge(progress.isRunning, isIgdbConfigured, isRawgConfigured, hasError = hasError),
            isRunning = progress.isRunning,
            completedCount = progress.completedCount,
            totalCount = progress.totalCount,
            pendingCount = progress.pendingCount,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            currentTitle = progress.currentTitle,
            statusMessage = progress.statusMessage,
            warningHint = if (!keysConfigured) MISSING_KEY_HINT else null,
            errorMessage = errMsg,
            lastRunSummary = summary
        )
    }

    fun musicUiState(
        progress: MusicSyncProgress,
        lastResult: SyncResult? = null,
        now: Long = System.currentTimeMillis()
    ): SyncJobUiState {
        val fatalProgressError = hasFatalJobError(
            isRunning = progress.isRunning,
            isCompleted = progress.isCompleted,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            totalCount = progress.totalCount,
            errorMessage = progress.lastErrorMessage
        )
        val hasError = (!progress.isRunning && lastResult?.isError == true) || (lastResult == null && fatalProgressError)
        val (errMsg, summary) = resolveOutcomeMessages(
            isRunning = progress.isRunning,
            fatalProgressError = fatalProgressError,
            progressErrorMessage = progress.lastErrorMessage,
            lastResult = lastResult,
            now = now
        )
        return SyncJobUiState(
            badge = musicBadge(progress.isRunning, hasError = hasError),
            isRunning = progress.isRunning,
            completedCount = progress.completedCount,
            totalCount = progress.totalCount,
            pendingCount = progress.pendingCount,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            currentTitle = progress.currentTitle,
            statusMessage = progress.statusMessage,
            errorMessage = errMsg,
            lastRunSummary = summary
        )
    }

    fun softwareUiState(
        progress: SoftwareSyncProgress,
        lastResult: SyncResult? = null,
        now: Long = System.currentTimeMillis()
    ): SyncJobUiState {
        val fatalProgressError = hasFatalJobError(
            isRunning = progress.isRunning,
            isCompleted = progress.isCompleted,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            totalCount = progress.totalCount,
            errorMessage = progress.lastErrorMessage
        )
        val hasError = (!progress.isRunning && lastResult?.isError == true) || (lastResult == null && fatalProgressError)
        val (errMsg, summary) = resolveOutcomeMessages(
            isRunning = progress.isRunning,
            fatalProgressError = fatalProgressError,
            progressErrorMessage = progress.lastErrorMessage,
            lastResult = lastResult,
            now = now
        )
        return SyncJobUiState(
            badge = softwareBadge(progress.isRunning, hasError = hasError),
            isRunning = progress.isRunning,
            completedCount = progress.completedCount,
            totalCount = progress.totalCount,
            pendingCount = progress.pendingCount,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            currentTitle = progress.currentTitle,
            statusMessage = progress.statusMessage,
            errorMessage = errMsg,
            lastRunSummary = summary
        )
    }

    fun resolveIdsUiState(
        progress: TachiyomiResolveProgress,
        lastResult: SyncResult? = null,
        now: Long = System.currentTimeMillis()
    ): SyncJobUiState {
        val effectiveError = progress.lastErrorMessage
            ?: progress.statusMessage?.takeIf { it.startsWith("ID resolution error:", ignoreCase = true) }
        val fatalProgressError = hasFatalJobError(
            isRunning = progress.isRunning,
            isCompleted = progress.isCompleted,
            updatedCount = progress.resolvedCount,
            failedCount = progress.failedCount,
            totalCount = progress.totalCount,
            errorMessage = effectiveError
        )
        val hasError = (!progress.isRunning && lastResult?.isError == true) || (lastResult == null && fatalProgressError)
        val reportLine = progress.lastReportPath?.takeIf { it.isNotBlank() }?.let { "Last Report: $it" }
        val (errMsg, baseSummary) = resolveOutcomeMessages(
            isRunning = progress.isRunning,
            fatalProgressError = fatalProgressError,
            progressErrorMessage = effectiveError,
            lastResult = lastResult,
            now = now,
            updatedVerb = "linked",
            fallbackSummary = reportLine
        )
        val combinedSummary = when {
            baseSummary != null && reportLine != null && baseSummary != reportLine -> "$baseSummary\n$reportLine"
            else -> baseSummary ?: reportLine
        }
        return SyncJobUiState(
            badge = resolveIdsBadge(progress.isRunning, hasError = hasError),
            isRunning = progress.isRunning,
            completedCount = progress.completedCount,
            totalCount = progress.totalCount,
            pendingCount = progress.pendingCount,
            updatedCount = progress.resolvedCount,
            failedCount = progress.failedCount,
            skippedCount = progress.skippedCount,
            currentTitle = progress.currentTitle,
            statusMessage = progress.statusMessage,
            errorMessage = errMsg,
            lastRunSummary = combinedSummary,
            updatedVerb = "linked"
        )
    }

    fun malUiState(
        progress: MalSyncProgress,
        isConfigured: Boolean,
        isConnected: Boolean,
        lastResult: SyncResult? = null,
        now: Long = System.currentTimeMillis()
    ): SyncJobUiState {
        val hasError = !progress.isRunning && (
            lastResult?.isError == true ||
                (lastResult == null && !progress.errorMessage.isNullOrBlank())
            )
        val fallbackCompleted = if (!progress.isRunning && progress.isCompleted && !progress.statusMessage.isNullOrBlank()) {
            progress.statusMessage
        } else {
            null
        }
        val (errMsg, summary) = resolveOutcomeMessages(
            isRunning = progress.isRunning,
            fatalProgressError = !progress.errorMessage.isNullOrBlank(),
            progressErrorMessage = progress.errorMessage,
            lastResult = lastResult,
            now = now,
            fallbackSummary = fallbackCompleted
        )
        return SyncJobUiState(
            badge = malBadge(
                isRunning = progress.isRunning,
                isConfigured = isConfigured,
                isConnected = isConnected,
                hasError = hasError
            ),
            isRunning = progress.isRunning,
            completedCount = progress.completedCount,
            totalCount = progress.totalCount,
            pendingCount = progress.pendingCount,
            updatedCount = progress.updatedCount,
            failedCount = progress.failedCount,
            currentTitle = progress.currentTitle,
            statusMessage = progress.statusMessage,
            warningHint = if (!isConfigured) {
                "MyAnimeList login isn't available in this build (missing client ID)."
            } else {
                null
            },
            errorMessage = errMsg,
            lastRunSummary = summary
        )
    }

    /**
     * Applies the unified selection rule: explicit user selections always fetch
     * regardless of completeness/TTL; full-library syncs filter via [needsSyncPredicate].
     */
    inline fun <T> selectEntriesToSync(
        pool: List<T>,
        hasExplicitTargets: Boolean,
        needsSyncPredicate: (T) -> Boolean
    ): List<T> = if (hasExplicitTargets) pool else pool.filter(needsSyncPredicate)

    /**
     * Compares two [MediaEntry] snapshots ignoring housekeeping timestamps
     * (`lastMetadataSyncAt`, `updatedAt`) so sync jobs count an entry as
     * updated only when at least one metadata field changed.
     */
    fun hasMetadataChanges(before: MediaEntry, after: MediaEntry): Boolean {
        return before.copy(lastMetadataSyncAt = 0L, updatedAt = 0L) !=
            after.copy(lastMetadataSyncAt = 0L, updatedAt = 0L)
    }

    /** 429 as a number of its own, so "port 42920" or "1.429s" in an error is not a rate limit. */
    private val HTTP_429 = Regex("(?<![\\w.])429(?!\\w)")

    /** True if [message] names HTTP 429 as a number of its own. */
    private fun mentionsHttp429(message: String?): Boolean = message != null && HTTP_429.containsMatchIn(message)

    /**
     * True if [throwable] or any cause in its chain is an HTTP 429 / rate-limit error.
     */
    fun isRateLimitError(throwable: Throwable?): Boolean {
        var cur = throwable
        while (cur != null) {
            if (cur is RateLimitException || cur is HostRateLimitedException) return true
            val msg = cur.message.orEmpty()
            if (mentionsHttp429(msg) ||
                msg.contains("rate limit", ignoreCase = true) ||
                msg.contains("quota", ignoreCase = true)
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    /**
     * Pairs `externalScore` and `externalScoreSource` atomically so a score is never written
     * under a mismatched source or a dangling source when score is null.
     */
    fun resolveScorePair(
        existingScore: Float?,
        existingScoreSource: String?,
        incomingScore: Float?,
        incomingScoreSource: String?,
        forceRefresh: Boolean
    ): Pair<Float?, String?> {
        val cleanExisting = existingScore?.takeIf { it > 0f }
        val cleanIncoming = incomingScore?.takeIf { it > 0f }
        val canonicalExistingSrc = existingScoreSource?.trim()?.takeIf { it.isNotBlank() }
            ?.let { com.lx.tracklist.data.model.ExternalSources.canonical(it) ?: it }
        val canonicalIncomingSrc = incomingScoreSource?.trim()?.takeIf { it.isNotBlank() }
            ?.let { com.lx.tracklist.data.model.ExternalSources.canonical(it) ?: it }
        return if (cleanIncoming != null && (cleanExisting == null || forceRefresh)) {
            cleanIncoming to canonicalIncomingSrc
        } else if (cleanExisting != null) {
            cleanExisting to canonicalExistingSrc
        } else {
            null to null
        }
    }

    fun mainMenuSummary(
        isJikanRunning: Boolean,
        isTmdbRunning: Boolean,
        isBookRunning: Boolean,
        isGameRunning: Boolean,
        isMusicRunning: Boolean,
        isResolveIdsRunning: Boolean,
        isMalPullRunning: Boolean,
        isSoftwareRunning: Boolean = false
    ): ExternalSyncJobsSummary {
        val anySyncRunning = isJikanRunning || isTmdbRunning || isBookRunning ||
            isGameRunning || isMusicRunning || isSoftwareRunning || isMalPullRunning
        return when {
            anySyncRunning -> ExternalSyncJobsSummary(badgeText = "SYNCING", isActive = true)
            isResolveIdsRunning -> ExternalSyncJobsSummary(badgeText = "RESOLVING", isActive = true)
            else -> ExternalSyncJobsSummary(badgeText = "READY", isActive = false)
        }
    }
}
