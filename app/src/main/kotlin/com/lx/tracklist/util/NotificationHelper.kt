package com.lx.tracklist.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lx.tracklist.MainActivity
import com.lx.tracklist.R
import com.lx.tracklist.data.remote.SyncJob
import java.io.File

object NotificationHelper {

    internal var onCompleteNotificationForTest: ((title: String, isCancelled: Boolean) -> Unit)? = null

    const val CHANNEL_IMPORT_EXPORT = "channel_import_export"
    const val CHANNEL_JIKAN_SYNC = "jikan_sync_channel"
    const val CHANNEL_TMDB_SYNC = "tmdb_sync_channel"
    const val CHANNEL_BOOK_SYNC = "book_sync_channel"
    const val CHANNEL_GAME_SYNC = "game_sync_channel"
    const val CHANNEL_MUSIC_SYNC = "music_sync_channel"
    const val CHANNEL_SOFTWARE_SYNC = "software_sync_channel"
    const val CHANNEL_TACHIYOMI_RESOLVE = "tachiyomi_resolve_channel"
    const val CHANNEL_MAL_ACCOUNT = "mal_account_sync_channel"
    const val CHANNEL_SYNC_SERVICE = "sync_service_channel"
    const val CHANNEL_AUTO_BACKUP = "auto_backup_channel"

    const val NOTIFICATION_ID_IMPORT = 47010
    const val NOTIFICATION_ID_JIKAN = 47007
    const val NOTIFICATION_ID_TMDB = 47008
    const val NOTIFICATION_ID_BOOK = 47011
    const val NOTIFICATION_ID_GAME = 47012
    const val NOTIFICATION_ID_MUSIC = 47013
    const val NOTIFICATION_ID_SOFTWARE = 47016
    const val NOTIFICATION_ID_TACHIYOMI = 47009
    const val NOTIFICATION_ID_MAL_ACCOUNT = 47014
    const val NOTIFICATION_ID_SYNC_SERVICE = 47000
    const val NOTIFICATION_ID_AUTO_BACKUP = 47015

    fun initNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            val importChannel = NotificationChannel(
                CHANNEL_IMPORT_EXPORT,
                "Import & Export",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows progress and completion for backup file imports and exports"
            }

            val jikanChannel = NotificationChannel(
                CHANNEL_JIKAN_SYNC,
                SyncJob.JIKAN.displayName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows completion updates for ${SyncJob.JIKAN.displayName}"
            }

            val tmdbChannel = NotificationChannel(
                CHANNEL_TMDB_SYNC,
                SyncJob.TMDB.displayName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows completion updates for ${SyncJob.TMDB.displayName}"
            }

            val bookChannel = NotificationChannel(
                CHANNEL_BOOK_SYNC,
                SyncJob.BOOKS.displayName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows completion updates for ${SyncJob.BOOKS.displayName}"
            }

            val gameChannel = NotificationChannel(
                CHANNEL_GAME_SYNC,
                SyncJob.GAMES.displayName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows completion updates for ${SyncJob.GAMES.displayName}"
            }

            val musicChannel = NotificationChannel(
                CHANNEL_MUSIC_SYNC,
                SyncJob.MUSIC.displayName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows completion updates for ${SyncJob.MUSIC.displayName}"
            }

            val softwareChannel = NotificationChannel(
                CHANNEL_SOFTWARE_SYNC,
                SyncJob.SOFTWARE.displayName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows completion updates for ${SyncJob.SOFTWARE.displayName}"
            }

            val tachiyomiChannel = NotificationChannel(
                CHANNEL_TACHIYOMI_RESOLVE,
                SyncJob.RESOLVE_IDS.displayName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows completion and report updates for ${SyncJob.RESOLVE_IDS.displayName}"
            }

            val malAccountChannel = NotificationChannel(
                CHANNEL_MAL_ACCOUNT,
                SyncJob.MAL_ACCOUNT.displayName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows completion updates for ${SyncJob.MAL_ACCOUNT.displayName}"
            }

            val syncServiceChannel = NotificationChannel(
                CHANNEL_SYNC_SERVICE,
                "Background Sync Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps metadata, poster, and external tracking sync running in the background without being paused by Android"
                setShowBadge(false)
            }

            val autoBackupChannel = NotificationChannel(
                CHANNEL_AUTO_BACKUP,
                "Automatic Backups",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress while automatic backups are created"
                setShowBadge(false)
            }

            manager.createNotificationChannel(importChannel)
            manager.createNotificationChannel(autoBackupChannel)
            manager.createNotificationChannel(jikanChannel)
            manager.createNotificationChannel(tmdbChannel)
            manager.createNotificationChannel(bookChannel)
            manager.createNotificationChannel(gameChannel)
            manager.createNotificationChannel(musicChannel)
            manager.createNotificationChannel(softwareChannel)
            manager.createNotificationChannel(tachiyomiChannel)
            manager.createNotificationChannel(malAccountChannel)
            manager.createNotificationChannel(syncServiceChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun getMainActivityPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getActivity(context, 0, intent, flags)
    }

    private fun getLargeIcon(context: Context) = try {
        BitmapFactory.decodeResource(context.resources, R.drawable.lx_logo)
    } catch (_: Exception) {
        null
    }

    fun cleanSourceName(sourceName: String): String {
        val trimmed = sourceName.trim()
        val afterSlash = trimmed.substringAfterLast('/')
        return afterSlash.substringAfterLast(':').ifBlank { trimmed }
    }

    fun showImportProgress(context: Context, sourceName: String, profileName: String? = null) {
        if (!hasNotificationPermission(context)) return

        try {
            val shortName = cleanSourceName(sourceName)
            val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
            val pendingIntent = getMainActivityPendingIntent(context)
            val builder = NotificationCompat.Builder(context, CHANNEL_IMPORT_EXPORT)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("${prefix}Importing $shortName")
                .setContentText("Reading and importing entries into library...")
                .setProgress(0, 0, true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_IMPORT, builder.build())
        } catch (_: Exception) {}
    }

    fun showImportComplete(
        context: Context,
        sourceName: String,
        totalCount: Int,
        addedCount: Int,
        updatedCount: Int,
        profileName: String? = null
    ) {
        if (!hasNotificationPermission(context)) return

        try {
            val shortName = cleanSourceName(sourceName)
            val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
            val pendingIntent = getMainActivityPendingIntent(context)
            val summaryText = "Imported $totalCount entries ($addedCount added, $updatedCount updated)"
            val expandedText = "Import completed successfully from $shortName into ${profileName ?: "profile"}\n• Total: $totalCount entries\n• Added: $addedCount new\n• Updated: $updatedCount existing"

            val builder = NotificationCompat.Builder(context, CHANNEL_IMPORT_EXPORT)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("${prefix}Import Completed")
                .setContentText(summaryText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_IMPORT, builder.build())
        } catch (_: Exception) {}
    }

    fun showImportFailed(context: Context, sourceName: String, errorMessage: String, profileName: String? = null) {
        if (!hasNotificationPermission(context)) return

        try {
            val shortName = cleanSourceName(sourceName)
            val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
            val pendingIntent = getMainActivityPendingIntent(context)
            val builder = NotificationCompat.Builder(context, CHANNEL_IMPORT_EXPORT)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("${prefix}Import Failed")
                .setContentText("Failed to import $shortName: $errorMessage")
                .setStyle(NotificationCompat.BigTextStyle().bigText("Failed to import $shortName\n$errorMessage"))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_IMPORT, builder.build())
        } catch (_: Exception) {}
    }

    fun buildSyncServiceNotification(
        context: Context,
        title: String,
        content: String,
        progress: Int = 0,
        maxProgress: Int = 0,
        indeterminate: Boolean = false,
        profileName: String? = null
    ): Notification {
        val pendingIntent = getMainActivityPendingIntent(context)
        val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""

        val cancelIntent = Intent(context, com.lx.tracklist.data.remote.SyncForegroundService::class.java).apply {
            action = com.lx.tracklist.data.remote.SyncForegroundService.ACTION_CANCEL_ALL
        }
        val cancelPendingIntent = PendingIntent.getService(
            context,
            47099,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_SYNC_SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$prefix$title")
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(R.drawable.ic_notification, "Cancel Sync", cancelPendingIntent)

        if (maxProgress > 0) {
            builder.setProgress(maxProgress, progress, false)
        } else if (indeterminate) {
            builder.setProgress(0, 0, true)
        }

        getLargeIcon(context)?.let { builder.setLargeIcon(it) }

        return builder.build()
    }

    fun showJikanSyncComplete(
        context: Context,
        completed: Int,
        total: Int,
        updated: Int,
        failed: Int,
        lastError: String?,
        isCancelled: Boolean,
        profileName: String? = null
    ) {
        val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
        val jobName = SyncJob.JIKAN.displayName
        onCompleteNotificationForTest?.invoke("$prefix$jobName${if (isCancelled) " canceled" else ""}", isCancelled)
        if (!hasNotificationPermission(context)) return

        try {
            val pendingIntent = getMainActivityPendingIntent(context)
            val title: String
            val content: String
            val expanded: String

            if (isCancelled) {
                title = "$prefix$jobName canceled"
                content = "$completed / $total completed ($updated updated)"
                expanded = "Metadata sync was canceled by user.\n• Profile: ${profileName ?: "Active"}\n• Processed: $completed / $total\n• Updated: $updated entries"
            } else if (total == 0) {
                title = "$prefix$jobName"
                content = if (lastError != null) lastError else "All anime & manga entries are already up to date"
                expanded = if (lastError != null) lastError else "All anime and manga entries already have posters and details."
            } else if (failed == 0) {
                title = "$prefix$jobName completed"
                content = "Updated $updated entries with posters & details"
                expanded = "Successfully synced $total entries for ${profileName ?: "profile"} from MyAnimeList, AniList, MangaDex & Kitsu.\n• Updated: $updated entries with high-res posters & runtimes"
            } else {
                title = "$prefix$jobName finished"
                content = "$updated updated, $failed failed"
                expanded = "Sync finished for ${profileName ?: "profile"} with issues:\n• Updated: $updated entries\n• Failed: $failed entries${if (!lastError.isNullOrBlank()) "\n• Note: $lastError" else ""}"
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_JIKAN_SYNC)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_JIKAN, builder.build())
        } catch (_: Exception) {}
    }

    fun showTmdbSyncComplete(
        context: Context,
        completed: Int,
        total: Int,
        updated: Int,
        failed: Int,
        lastError: String?,
        isCancelled: Boolean,
        profileName: String? = null
    ) {
        val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
        val jobName = SyncJob.TMDB.displayName
        onCompleteNotificationForTest?.invoke("$prefix$jobName${if (isCancelled) " canceled" else ""}", isCancelled)
        if (!hasNotificationPermission(context)) return

        try {
            val pendingIntent = getMainActivityPendingIntent(context)
            val title: String
            val content: String
            val expanded: String

            if (isCancelled) {
                title = "$prefix$jobName canceled"
                content = "$completed / $total completed ($updated updated)"
                expanded = "Metadata sync was canceled by user.\n• Profile: ${profileName ?: "Active"}\n• Processed: $completed / $total\n• Updated: $updated entries"
            } else if (total == 0) {
                title = "$prefix$jobName"
                content = if (lastError != null) lastError else "All movie & TV entries are already up to date"
                expanded = if (lastError != null) lastError else "All movie and show entries already have posters and details."
            } else if (failed == 0) {
                title = "$prefix$jobName completed"
                content = "Updated $updated entries with posters & details"
                expanded = "Successfully synced $total entries for ${profileName ?: "profile"} from The Movie Database!\n• Updated: $updated entries with official posters, runtimes & episode counts"
            } else {
                title = "$prefix$jobName finished"
                content = "$updated updated, $failed failed"
                expanded = "Sync finished for ${profileName ?: "profile"} with issues:\n• Updated: $updated entries\n• Failed: $failed entries${if (!lastError.isNullOrBlank()) "\n• Note: $lastError" else ""}"
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_TMDB_SYNC)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_TMDB, builder.build())
        } catch (_: Exception) {}
    }

    fun showGameSyncComplete(
        context: Context,
        completed: Int,
        total: Int,
        updated: Int,
        failed: Int,
        lastError: String?,
        isCancelled: Boolean,
        profileName: String? = null,
        emptyMessage: String? = null
    ) {
        val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
        val jobName = SyncJob.GAMES.displayName
        onCompleteNotificationForTest?.invoke("$prefix$jobName${if (isCancelled) " canceled" else ""}", isCancelled)
        if (!hasNotificationPermission(context)) return

        try {
            val pendingIntent = getMainActivityPendingIntent(context)
            val title: String
            val content: String
            val expanded: String

            if (isCancelled) {
                title = "$prefix$jobName canceled"
                content = "$completed / $total completed ($updated updated)"
                expanded = "Metadata sync was canceled by user.\n• Profile: ${profileName ?: "Active"}\n• Processed: $completed / $total\n• Updated: $updated games"
            } else if (total == 0) {
                title = "$prefix$jobName"
                content = lastError ?: emptyMessage ?: "No game entries to sync"
                expanded = content
            } else if (failed == 0) {
                title = "$prefix$jobName completed"
                content = "Updated $updated games with covers & details"
                expanded = "Successfully synced $total games for ${profileName ?: "profile"} from IGDB & RAWG!\n• Updated: $updated games with official covers, platforms, completion times & genres"
            } else {
                title = "$prefix$jobName finished"
                content = "$updated updated, $failed failed"
                expanded = "Sync finished for ${profileName ?: "profile"} with issues:\n• Updated: $updated games\n• Failed: $failed games${if (!lastError.isNullOrBlank()) "\n• Note: $lastError" else ""}"
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_GAME_SYNC)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_GAME, builder.build())
        } catch (_: Exception) {}
    }

    fun showMusicSyncComplete(
        context: Context,
        completed: Int,
        total: Int,
        updated: Int,
        failed: Int,
        lastError: String?,
        isCancelled: Boolean,
        profileName: String? = null
    ) {
        val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
        val jobName = SyncJob.MUSIC.displayName
        onCompleteNotificationForTest?.invoke("$prefix$jobName${if (isCancelled) " canceled" else ""}", isCancelled)
        if (!hasNotificationPermission(context)) return

        try {
            val pendingIntent = getMainActivityPendingIntent(context)
            val title: String
            val content: String
            val expanded: String

            if (isCancelled) {
                title = "$prefix$jobName canceled"
                content = "$completed / $total completed ($updated updated)"
                expanded = "Music metadata sync was canceled by user.\n• Profile: ${profileName ?: "Active"}\n• Processed: $completed / $total\n• Updated: $updated tracks"
            } else if (total == 0) {
                title = "$prefix$jobName"
                content = if (lastError != null) lastError else "All music tracks are already up to date"
                expanded = if (lastError != null) lastError else "All music entries already have album art, metadata, and related tracks."
            } else if (failed == 0) {
                title = "$prefix$jobName completed"
                content = "Updated $updated tracks with covers & album info"
                expanded = "Successfully synced $total tracks for ${profileName ?: "profile"} from Apple Music & MusicBrainz!\n• Updated: $updated tracks with album art, genres, dates & related album tracks"
            } else {
                title = "$prefix$jobName finished"
                content = "$updated updated, $failed failed"
                expanded = "Sync finished for ${profileName ?: "profile"} with issues:\n• Updated: $updated tracks\n• Failed: $failed tracks${if (!lastError.isNullOrBlank()) "\n• Note: $lastError" else ""}"
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_MUSIC_SYNC)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_MUSIC, builder.build())
        } catch (_: Exception) {}
    }

    fun showSoftwareSyncComplete(
        context: Context,
        completed: Int,
        total: Int,
        updated: Int,
        failed: Int,
        lastError: String?,
        isCancelled: Boolean,
        profileName: String? = null
    ) {
        val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
        val jobName = SyncJob.SOFTWARE.displayName
        onCompleteNotificationForTest?.invoke("$prefix$jobName${if (isCancelled) " canceled" else ""}", isCancelled)
        if (!hasNotificationPermission(context)) return

        try {
            val pendingIntent = getMainActivityPendingIntent(context)
            val title: String
            val content: String
            val expanded: String

            if (isCancelled) {
                title = "$prefix$jobName canceled"
                content = "$completed / $total completed ($updated updated)"
                expanded = "Software metadata sync was canceled by user.\n• Profile: ${profileName ?: "Active"}\n• Processed: $completed / $total\n• Updated: $updated entries"
            } else if (total == 0) {
                title = "$prefix$jobName"
                content = if (lastError != null) lastError else "All software entries are already up to date"
                expanded = if (lastError != null) lastError else "All software entries already have icons and metadata."
            } else if (failed == 0) {
                title = "$prefix$jobName completed"
                content = "Updated $updated software entries"
                expanded = "Successfully synced $total software entries for ${profileName ?: "profile"} from Wikidata, Flathub & App Store!\n• Updated: $updated entries with icons, developers, platforms & metadata"
            } else {
                title = "$prefix$jobName finished"
                content = "$updated updated, $failed failed"
                expanded = "Sync finished for ${profileName ?: "profile"} with issues:\n• Updated: $updated entries\n• Failed: $failed entries${if (!lastError.isNullOrBlank()) "\n• Note: $lastError" else ""}"
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_SOFTWARE_SYNC)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_SOFTWARE, builder.build())
        } catch (_: Exception) {}
    }

    fun showBookSyncComplete(
        context: Context,
        completed: Int,
        total: Int,
        updated: Int,
        failed: Int,
        lastError: String?,
        isCancelled: Boolean,
        profileName: String? = null
    ) {
        val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
        val jobName = SyncJob.BOOKS.displayName
        onCompleteNotificationForTest?.invoke("$prefix$jobName${if (isCancelled) " canceled" else ""}", isCancelled)
        if (!hasNotificationPermission(context)) return

        try {
            val pendingIntent = getMainActivityPendingIntent(context)
            val title: String
            val content: String
            val expanded: String

            if (isCancelled) {
                title = "$prefix$jobName canceled"
                content = "$completed / $total completed ($updated updated)"
                expanded = "Metadata sync was canceled by user.\n• Profile: ${profileName ?: "Active"}\n• Processed: $completed / $total\n• Updated: $updated entries"
            } else if (total == 0) {
                title = "$prefix$jobName"
                content = if (lastError != null) lastError else "All book entries are already up to date"
                expanded = if (lastError != null) lastError else "All book and novel entries already have covers and details."
            } else if (failed == 0) {
                title = "$prefix$jobName completed"
                content = "Updated $updated entries with covers & details"
                expanded = "Successfully synced $total entries for ${profileName ?: "profile"} from Google Books & Open Library!\n• Updated: $updated entries with high-res covers, pages & descriptions"
            } else {
                title = "$prefix$jobName finished"
                content = "$updated updated, $failed failed"
                expanded = "Sync finished for ${profileName ?: "profile"} with issues:\n• Updated: $updated entries\n• Failed: $failed entries${if (!lastError.isNullOrBlank()) "\n• Note: $lastError" else ""}"
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_BOOK_SYNC)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_BOOK, builder.build())
        } catch (_: Exception) {}
    }

    fun showTachiyomiResolveComplete(
        context: Context,
        completed: Int,
        total: Int,
        resolved: Int,
        skipped: Int,
        failed: Int,
        reportPath: String?,
        isCancelled: Boolean,
        profileName: String? = null
    ) {
        val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
        val jobName = SyncJob.RESOLVE_IDS.displayName
        onCompleteNotificationForTest?.invoke("$prefix$jobName${if (isCancelled) " canceled" else ""}", isCancelled)
        if (!hasNotificationPermission(context)) return

        try {
            val pendingIntent = getMainActivityPendingIntent(context)
            val title: String
            val content: String
            val expanded: String

            if (isCancelled) {
                title = "$prefix$jobName canceled"
                content = "$completed / $total processed ($resolved linked)"
                expanded = "ID resolution was canceled by user.\n• Processed: $completed / $total\n• Linked: $resolved\n• Skipped: $skipped"
            } else if (total == 0) {
                title = "$prefix$jobName"
                content = "No entries needed ID resolution"
                expanded = "All selected or library entries already have official external IDs linked."
            } else {
                title = "$prefix$jobName finished"
                content = "$resolved linked, $skipped skipped${if (failed > 0) ", $failed failed" else ""}"
                val reportLine = if (!reportPath.isNullOrBlank()) "\n• Report saved: $reportPath" else ""
                expanded = "Resolution summary for ${profileName ?: "profile"}:\n• Processed: $completed / $total\n• Successfully Linked: $resolved\n• Skipped (No Exact Match): $skipped${if (failed > 0) "\n• Errors: $failed" else ""}$reportLine"
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_TACHIYOMI_RESOLVE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_TACHIYOMI, builder.build())
        } catch (_: Exception) {}
    }

    fun showMalAccountSyncComplete(
        context: Context,
        totalCount: Int,
        summaryMessage: String? = null,
        errorMessage: String? = null,
        isCancelled: Boolean = false,
        profileName: String? = null
    ) {
        val prefix = if (!profileName.isNullOrBlank()) "[$profileName] " else ""
        val jobName = SyncJob.MAL_ACCOUNT.displayName
        onCompleteNotificationForTest?.invoke("$prefix$jobName${if (isCancelled) " canceled" else ""}", isCancelled)
        if (!hasNotificationPermission(context)) return

        try {
            val pendingIntent = getMainActivityPendingIntent(context)
            val title: String
            val content: String
            when {
                isCancelled -> {
                    title = "$prefix$jobName canceled"
                    content = summaryMessage ?: "MyAnimeList sync was canceled by user."
                }
                !errorMessage.isNullOrBlank() -> {
                    title = "$prefix$jobName failed"
                    content = errorMessage
                }
                else -> {
                    title = "$prefix$jobName completed"
                    content = summaryMessage ?: "Synced $totalCount entries from MyAnimeList"
                }
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_MAL_ACCOUNT)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(content))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_MAL_ACCOUNT, builder.build())
        } catch (_: Exception) {}
    }

    internal fun autoBackupProgressText(
        profileName: String?,
        profileIndex: Int,
        profileCount: Int,
        done: Int,
        total: Int
    ): String {
        if (profileName == null || total <= 0) return "Preparing backup..."
        val profilePart = if (profileCount > 1) "$profileName (${profileIndex + 1} of $profileCount)" else profileName
        return "$profilePart • ${formatCount(done)} / ${formatCount(total)} entries"
    }

    fun showAutoBackupProgress(
        context: Context,
        profileName: String?,
        profileIndex: Int,
        profileCount: Int,
        done: Int,
        total: Int
    ) {
        if (!hasNotificationPermission(context)) return

        try {
            val builder = NotificationCompat.Builder(context, CHANNEL_AUTO_BACKUP)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Creating automatic backup")
                .setContentText(autoBackupProgressText(profileName, profileIndex, profileCount, done, total))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(getMainActivityPendingIntent(context))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)

            if (total > 0) {
                builder.setProgress(total, done.coerceIn(0, total), false)
            } else {
                builder.setProgress(0, 0, true)
            }

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_AUTO_BACKUP, builder.build())
        } catch (_: Exception) {}
    }

    /** Says where each backup went (folder and file name), and stays until tapped or swiped away. */
    fun showAutoBackupComplete(
        context: Context,
        entryCount: Int,
        encryptedCount: Int,
        savedFiles: List<File>
    ) {
        if (!hasNotificationPermission(context)) return

        try {
            val profiles = plural(savedFiles.size, "profile", "profiles")
            val entries = plural(entryCount, "entry", "entries")
            val encryptedLine = if (encryptedCount > 0) {
                "\n• Encrypted with passkey: ${plural(encryptedCount, "profile", "profiles")}"
            } else ""
            val byFolder = savedFiles.groupBy { it.parent.orEmpty() }
            val summary = byFolder.keys.singleOrNull()?.let { "Saved to $it" } ?: "Saved ${plural(savedFiles.size, "file", "files")}"
            val fileLines = byFolder.entries.joinToString("\n") { (folder, files) ->
                "Saved to $folder:" + files.joinToString("") { "\n• ${it.name}" }
            }
            val builder = NotificationCompat.Builder(context, CHANNEL_AUTO_BACKUP)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Automatic backup complete")
                .setContentText(summary)
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "Backed up $entries from $profiles.$encryptedLine\n$fileLines"
                    )
                )
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(getMainActivityPendingIntent(context))
                .setPriority(NotificationCompat.PRIORITY_LOW)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_AUTO_BACKUP, builder.build())
        } catch (_: Exception) {}
    }

    fun showAutoBackupFailed(context: Context, errorMessage: String) {
        if (!hasNotificationPermission(context)) return

        try {
            val builder = NotificationCompat.Builder(context, CHANNEL_AUTO_BACKUP)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Automatic backup failed")
                .setContentText(errorMessage)
                .setStyle(NotificationCompat.BigTextStyle().bigText(errorMessage))
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(getMainActivityPendingIntent(context))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            getLargeIcon(context)?.let { builder.setLargeIcon(it) }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_AUTO_BACKUP, builder.build())
        } catch (_: Exception) {}
    }

    fun cancelAutoBackupNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_AUTO_BACKUP)
        } catch (_: Exception) {}
    }
}
