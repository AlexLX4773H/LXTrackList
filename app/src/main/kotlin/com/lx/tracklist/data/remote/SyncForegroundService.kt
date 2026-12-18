package com.lx.tracklist.data.remote

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.lx.tracklist.LXApplication
import com.lx.tracklist.data.remote.mal.MalSyncManager
import com.lx.tracklist.data.remote.mal.MalSyncProgress
import com.lx.tracklist.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground Service that keeps external sync operations (Jikan/MAL, TMDB, Books, Tachiyomi resolution, MAL account)
 * active when the app is in the background or when the screen is locked, preventing Android OS and OEM battery killers
 * from suspending network connections or killing the background process.
 */
class SyncForegroundService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var observerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile
    private var isForegroundStarted: Boolean = false

    companion object {
        private const val TAG = "SyncForegroundService"

        const val ACTION_START = "com.lx.tracklist.action.START_SYNC_SERVICE"
        const val ACTION_STOP = "com.lx.tracklist.action.STOP_SYNC_SERVICE"
        const val ACTION_CANCEL_ALL = "com.lx.tracklist.action.CANCEL_ALL_SYNCS"
        const val EXTRA_PROFILE_NAME = "extra_profile_name"

        @Volatile
        private var activeInstance: SyncForegroundService? = null

        @Volatile
        private var lastRequestedProfileName: String? = null

        private val _serviceStartFailure = MutableStateFlow<String?>(null)
        val serviceStartFailure: StateFlow<String?> = _serviceStartFailure.asStateFlow()

        /**
         * Returns true if any metadata or external sync job is currently running.
         */
        fun isAnySyncRunning(): Boolean {
            return JikanSyncManager.syncState.value.isRunning ||
                   TmdbSyncManager.syncState.value.isRunning ||
                   BookSyncManager.syncState.value.isRunning ||
                   GameSyncManager.syncState.value.isRunning ||
                   MusicSyncManager.syncState.value.isRunning ||
                   SoftwareSyncManager.syncState.value.isRunning ||
                   TachiyomiResolverManager.resolveState.value.isRunning ||
                   MalSyncManager.syncState.value.isRunning
        }

        /**
         * Starts the foreground service if not already active, or directly renews the wake lock
         * when the service is already running in the foreground.
         */
        fun start(context: Context, profileName: String? = null) {
            if (!profileName.isNullOrBlank()) {
                lastRequestedProfileName = profileName
            }
            val running = activeInstance
            if (running != null && running.isForegroundStarted) {
                running.acquireWakeLock()
                return
            }
            try {
                val intent = Intent(context, SyncForegroundService::class.java).apply {
                    action = ACTION_START
                    if (!profileName.isNullOrBlank()) {
                        putExtra(EXTRA_PROFILE_NAME, profileName)
                    }
                }
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SyncForegroundService", e)
                _serviceStartFailure.value = "Background sync notification could not start: ${e.message ?: "Foreground service blocked"}"
            }
        }

        /**
         * Explicitly stops the foreground service directly when it is running, without starting
         * the service solely to stop it.
         *
         * A service that has not called startForeground yet is left running: Android kills the
         * app when a service started with startForegroundService stops before that call, and a
         * sync with nothing to do finishes inside that window. The service's own observer stops
         * it once it is in the foreground and no sync is running.
         */
        fun stop(context: Context? = null) {
            val running = activeInstance ?: return
            if (!running.isForegroundStarted) return
            try {
                running.stopForegroundAndFinish()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop SyncForegroundService", e)
            }
        }

        /**
         * Starts the foreground service only if at least one sync job is active.
         */
        fun checkAndStart(context: Context) {
            if (isAnySyncRunning()) {
                start(context)
            }
        }

        /**
         * Checks whether any sync is still active; if none are, stops the foreground service.
         */
        fun checkAndStop(context: Context? = null) {
            if (!isAnySyncRunning()) {
                stop(context)
            }
        }

        /**
         * Cancels only the sync jobs that are currently running across all sync managers.
         */
        fun cancelAllSyncs(context: Context? = null) {
            try {
                val ctx = context ?: runCatching { LXApplication.instance }.getOrNull()
                if (JikanSyncManager.syncState.value.isRunning) {
                    JikanSyncManager.cancelSync(ctx)
                }
                if (TmdbSyncManager.syncState.value.isRunning) {
                    TmdbSyncManager.cancelSync(ctx)
                }
                if (BookSyncManager.syncState.value.isRunning) {
                    BookSyncManager.cancelSync(ctx)
                }
                if (GameSyncManager.syncState.value.isRunning) {
                    GameSyncManager.cancelSync(ctx)
                }
                if (MusicSyncManager.syncState.value.isRunning) {
                    MusicSyncManager.cancelSync(ctx)
                }
                if (SoftwareSyncManager.syncState.value.isRunning) {
                    SoftwareSyncManager.cancelSync(ctx)
                }
                if (TachiyomiResolverManager.resolveState.value.isRunning) {
                    TachiyomiResolverManager.cancelResolution(ctx)
                }
                if (MalSyncManager.syncState.value.isRunning) {
                    MalSyncManager.cancelSync(ctx)
                }
                stop(ctx)
            } catch (e: Exception) {
                Log.e(TAG, "Error cancelling all syncs", e)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        Log.d(TAG, "SyncForegroundService created")
        acquireWakeLock()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        super.onTimeout(startId, fgsType)
        Log.w(TAG, "SyncForegroundService dataSync timeout reached (startId=$startId, type=$fgsType); canceling active syncs")
        _serviceStartFailure.value = "Background sync stopped after reaching the Android dataSync time limit."
        cancelAllSyncs(this)
        stopForegroundAndFinish()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START

        if (action == ACTION_CANCEL_ALL) {
            Log.d(TAG, "Cancelling all active sync operations via foreground notification action")
            cancelAllSyncs(this)
            stopForegroundAndFinish()
            return START_NOT_STICKY
        }

        if (action == ACTION_STOP) {
            Log.d(TAG, "Stopping SyncForegroundService via action")
            stopForegroundAndFinish()
            return START_NOT_STICKY
        }

        // Renew wake lock timeout on every job start
        acquireWakeLock()

        val initialProfileName = intent?.getStringExtra(EXTRA_PROFILE_NAME) ?: lastRequestedProfileName
        // Show initial foreground notification once on startup without clobbering active progress
        if (!isForegroundStarted) {
            startForegroundNotification(initialProfileName)
        }

        // Start observing sync states only when not already active
        if (observerJob?.isActive != true) {
            startObservingSyncStates()
        }

        return START_NOT_STICKY
    }

    private fun startForegroundNotification(profileName: String? = null) {
        NotificationHelper.initNotificationChannels(this)
        val resolvedProfile = profileName?.takeIf { it.isNotBlank() } ?: resolveCurrentActiveProfileName()
        val initialNotification = NotificationHelper.buildSyncServiceNotification(
            context = this,
            title = "Syncing Library Data in Background",
            content = "Updating media entries and posters...",
            indeterminate = true,
            profileName = resolvedProfile
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NotificationHelper.NOTIFICATION_ID_SYNC_SERVICE,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NotificationHelper.NOTIFICATION_ID_SYNC_SERVICE, initialNotification)
            }
            isForegroundStarted = true
            _serviceStartFailure.value = null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground service notification", e)
            isForegroundStarted = false
            _serviceStartFailure.value = "Failed to start background sync notification: ${e.message ?: "Foreground service not permitted"}"
            stopSelf()
        }
    }

    private fun resolveCurrentActiveProfileName(): String? {
        return listOfNotNull(
            if (JikanSyncManager.syncState.value.isRunning) JikanSyncManager.syncState.value.profileName else null,
            if (TmdbSyncManager.syncState.value.isRunning) TmdbSyncManager.syncState.value.profileName else null,
            if (BookSyncManager.syncState.value.isRunning) BookSyncManager.syncState.value.profileName else null,
            if (GameSyncManager.syncState.value.isRunning) GameSyncManager.syncState.value.profileName else null,
            if (MusicSyncManager.syncState.value.isRunning) MusicSyncManager.syncState.value.profileName else null,
            if (SoftwareSyncManager.syncState.value.isRunning) SoftwareSyncManager.syncState.value.profileName else null,
            if (TachiyomiResolverManager.resolveState.value.isRunning) TachiyomiResolverManager.resolveState.value.profileName else null
        ).map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(", ").takeIf { it.isNotBlank() }
    }

    private fun startObservingSyncStates() {
        observerJob?.cancel()
        observerJob = serviceScope.launch {
            combine(
                combine(JikanSyncManager.syncState, TmdbSyncManager.syncState, BookSyncManager.syncState) { j, t, b -> Triple(j, t, b) },
                combine(GameSyncManager.syncState, MusicSyncManager.syncState, SoftwareSyncManager.syncState) { g, mu, sw -> Triple(g, mu, sw) },
                combine(TachiyomiResolverManager.resolveState, MalSyncManager.syncState) { r, m -> Pair(r, m) }
            ) { (jikan, tmdb, book), (game, music, software), (tachi, mal) ->
                SyncCombinedState(jikan, tmdb, book, game, music, software, tachi, mal)
            }.collect { combined ->
                if (!combined.isAnyRunning) {
                    // Small grace delay to avoid flickering between sequential jobs
                    delay(1200L)
                    if (!isAnySyncRunning()) {
                        Log.d(TAG, "All sync operations completed. Stopping foreground service.")
                        stopForegroundAndFinish()
                    }
                } else {
                    updateNotification(combined)
                }
            }
        }
    }

    private fun updateNotification(combined: SyncCombinedState) {
        val runningList = mutableListOf<String>()
        if (combined.jikan.isRunning) runningList.add(SyncJob.JIKAN.displayName)
        if (combined.tmdb.isRunning) runningList.add(SyncJob.TMDB.displayName)
        if (combined.book.isRunning) runningList.add(SyncJob.BOOKS.displayName)
        if (combined.game.isRunning) runningList.add(SyncJob.GAMES.displayName)
        if (combined.music.isRunning) runningList.add(SyncJob.MUSIC.displayName)
        if (combined.software.isRunning) runningList.add(SyncJob.SOFTWARE.displayName)
        if (combined.tachi.isRunning) runningList.add(SyncJob.RESOLVE_IDS.displayName)
        if (combined.mal.isRunning) runningList.add(SyncJob.MAL_ACCOUNT.displayName)

        val title: String
        val content: String
        val progress: Int
        val maxProgress: Int
        val indeterminate: Boolean

        if (runningList.size == 1) {
            when {
                combined.jikan.isRunning -> {
                    val j = combined.jikan
                    title = "${SyncJob.JIKAN.displayName} (${j.completedCount}/${j.totalCount})"
                    content = if (j.currentTitle.isNotBlank()) "Fetching: ${j.currentTitle}" else j.statusMessage ?: "Updating entries..."
                    progress = j.completedCount
                    maxProgress = j.totalCount
                    indeterminate = j.totalCount == 0
                }
                combined.tmdb.isRunning -> {
                    val t = combined.tmdb
                    title = "${SyncJob.TMDB.displayName} (${t.completedCount}/${t.totalCount})"
                    content = if (t.currentTitle.isNotBlank()) "Fetching: ${t.currentTitle}" else t.statusMessage ?: "Updating TMDB entries..."
                    progress = t.completedCount
                    maxProgress = t.totalCount
                    indeterminate = t.totalCount == 0
                }
                combined.book.isRunning -> {
                    val b = combined.book
                    title = "${SyncJob.BOOKS.displayName} (${b.completedCount}/${b.totalCount})"
                    content = if (b.currentTitle.isNotBlank()) "Fetching: ${b.currentTitle}" else b.statusMessage ?: "Updating book entries..."
                    progress = b.completedCount
                    maxProgress = b.totalCount
                    indeterminate = b.totalCount == 0
                }
                combined.game.isRunning -> {
                    val g = combined.game
                    title = "${SyncJob.GAMES.displayName} (${g.completedCount}/${g.totalCount})"
                    content = if (g.currentTitle.isNotBlank()) "Fetching: ${g.currentTitle}" else g.statusMessage ?: "Updating game entries..."
                    progress = g.completedCount
                    maxProgress = g.totalCount
                    indeterminate = g.totalCount == 0
                }
                combined.music.isRunning -> {
                    val mu = combined.music
                    title = "${SyncJob.MUSIC.displayName} (${mu.completedCount}/${mu.totalCount})"
                    content = if (mu.currentTitle.isNotBlank()) "Fetching: ${mu.currentTitle}" else mu.statusMessage ?: "Updating music entries..."
                    progress = mu.completedCount
                    maxProgress = mu.totalCount
                    indeterminate = mu.totalCount == 0
                }
                combined.software.isRunning -> {
                    val sw = combined.software
                    title = "${SyncJob.SOFTWARE.displayName} (${sw.completedCount}/${sw.totalCount})"
                    content = if (sw.currentTitle.isNotBlank()) "Fetching: ${sw.currentTitle}" else sw.statusMessage ?: "Updating software entries..."
                    progress = sw.completedCount
                    maxProgress = sw.totalCount
                    indeterminate = sw.totalCount == 0
                }
                combined.tachi.isRunning -> {
                    val r = combined.tachi
                    title = "${SyncJob.RESOLVE_IDS.displayName} (${r.completedCount}/${r.totalCount})"
                    content = if (r.currentTitle.isNotBlank()) "Resolving: ${r.currentTitle}" else "Matching IDs across databases..."
                    progress = r.completedCount
                    maxProgress = r.totalCount
                    indeterminate = r.totalCount == 0
                }
                else -> {
                    val m = combined.mal
                    title = "${SyncJob.MAL_ACCOUNT.displayName} (${m.completedCount}/${m.totalCount})"
                    content = m.statusMessage ?: "Updating MyAnimeList account..."
                    progress = m.completedCount
                    maxProgress = m.totalCount
                    indeterminate = m.totalCount == 0
                }
            }
        } else {
            title = "Syncing ${runningList.size} Jobs in Background"
            val parts = mutableListOf<String>()
            var totalComp = 0
            var totalMax = 0
            if (combined.jikan.isRunning) {
                parts.add("${SyncJob.JIKAN.displayName}: ${combined.jikan.completedCount}/${combined.jikan.totalCount}")
                totalComp += combined.jikan.completedCount
                totalMax += combined.jikan.totalCount
            }
            if (combined.tmdb.isRunning) {
                parts.add("${SyncJob.TMDB.displayName}: ${combined.tmdb.completedCount}/${combined.tmdb.totalCount}")
                totalComp += combined.tmdb.completedCount
                totalMax += combined.tmdb.totalCount
            }
            if (combined.book.isRunning) {
                parts.add("${SyncJob.BOOKS.displayName}: ${combined.book.completedCount}/${combined.book.totalCount}")
                totalComp += combined.book.completedCount
                totalMax += combined.book.totalCount
            }
            if (combined.game.isRunning) {
                parts.add("${SyncJob.GAMES.displayName}: ${combined.game.completedCount}/${combined.game.totalCount}")
                totalComp += combined.game.completedCount
                totalMax += combined.game.totalCount
            }
            if (combined.music.isRunning) {
                parts.add("${SyncJob.MUSIC.displayName}: ${combined.music.completedCount}/${combined.music.totalCount}")
                totalComp += combined.music.completedCount
                totalMax += combined.music.totalCount
            }
            if (combined.software.isRunning) {
                parts.add("${SyncJob.SOFTWARE.displayName}: ${combined.software.completedCount}/${combined.software.totalCount}")
                totalComp += combined.software.completedCount
                totalMax += combined.software.totalCount
            }
            if (combined.tachi.isRunning) {
                parts.add("${SyncJob.RESOLVE_IDS.displayName}: ${combined.tachi.completedCount}/${combined.tachi.totalCount}")
                totalComp += combined.tachi.completedCount
                totalMax += combined.tachi.totalCount
            }
            if (combined.mal.isRunning) {
                parts.add("${SyncJob.MAL_ACCOUNT.displayName}: ${combined.mal.completedCount}/${combined.mal.totalCount}")
                totalComp += combined.mal.completedCount
                totalMax += combined.mal.totalCount
            }
            content = parts.joinToString(" • ")
            progress = totalComp
            maxProgress = totalMax
            indeterminate = totalMax == 0
        }

        val activeProfileName = listOfNotNull(
            if (combined.jikan.isRunning) combined.jikan.profileName else null,
            if (combined.tmdb.isRunning) combined.tmdb.profileName else null,
            if (combined.book.isRunning) combined.book.profileName else null,
            if (combined.game.isRunning) combined.game.profileName else null,
            if (combined.music.isRunning) combined.music.profileName else null,
            if (combined.software.isRunning) combined.software.profileName else null,
            if (combined.tachi.isRunning) combined.tachi.profileName else null
        ).map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(", ").takeIf { it.isNotBlank() }

        try {
            val updatedNotification = NotificationHelper.buildSyncServiceNotification(
                context = this,
                title = title,
                content = content,
                progress = progress,
                maxProgress = maxProgress,
                indeterminate = indeterminate,
                profileName = activeProfileName
            )
            NotificationManagerCompat.from(this).notify(
                NotificationHelper.NOTIFICATION_ID_SYNC_SERVICE,
                updatedNotification
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error updating foreground sync notification", e)
        }
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LXTrackList:SyncForegroundWakeLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            // Acquire / renew the 30-minute safety timeout whenever a job starts
            wakeLock?.acquire(30 * 60 * 1000L)
            Log.d(TAG, "Foreground service WakeLock acquired/renewed")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to acquire wake lock in foreground service", e)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
                Log.d(TAG, "Foreground service WakeLock released")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to release wake lock in foreground service", e)
        }
    }

    private fun stopForegroundAndFinish() {
        try {
            isForegroundStarted = false
            lastRequestedProfileName = null
            releaseWakeLock()
            observerJob?.cancel()
            observerJob = null
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping foreground service", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstance === this) {
            activeInstance = null
        }
        isForegroundStarted = false
        releaseWakeLock()
        serviceScope.cancel()
        Log.d(TAG, "SyncForegroundService destroyed")
    }

    private data class SyncCombinedState(
        val jikan: JikanSyncProgress,
        val tmdb: TmdbSyncProgress,
        val book: BookSyncProgress,
        val game: GameSyncProgress,
        val music: MusicSyncProgress,
        val software: SoftwareSyncProgress,
        val tachi: TachiyomiResolveProgress,
        val mal: MalSyncProgress
    ) {
        val isAnyRunning: Boolean
            get() = jikan.isRunning || tmdb.isRunning || book.isRunning || game.isRunning || music.isRunning || software.isRunning || tachi.isRunning || mal.isRunning
    }
}
