package com.lx.tracklist

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.lx.tracklist.data.backup.AutoBackupManager
import com.lx.tracklist.data.local.CoverCacheManager
import com.lx.tracklist.data.local.FailedCoverTracker
import com.lx.tracklist.data.local.LXTrackListDatabase
import com.lx.tracklist.data.local.StorageHelper
import com.lx.tracklist.data.remote.AniListNovelApiClient
import com.lx.tracklist.data.remote.JikanApiClient
import com.lx.tracklist.data.remote.KitsuApiClient
import com.lx.tracklist.data.remote.MangaDexApiClient
import com.lx.tracklist.data.remote.TmdbApiClient
import com.lx.tracklist.data.remote.TmdbDnsHelper
import com.lx.tracklist.data.remote.WikimediaUserAgentInterceptor
import com.lx.tracklist.data.repository.MediaRepository
import com.lx.tracklist.util.NotificationHelper

class LXApplication : Application(), ImageLoaderFactory {

    val database by lazy { LXTrackListDatabase.getDatabase(this) }
    val repository by lazy {
        MediaRepository(
            dao = database.mediaEntryDao(),
            userProfileDao = database.userProfileDao(),
            customCategoryDao = database.customCategoryDao(),
            subCategoryDao = database.subCategoryDao(),
            context = applicationContext,
            database = database
        )
    }

    companion object {
        lateinit var instance: LXApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        com.lx.tracklist.ui.theme.ThemeManager.init(this)
        StorageHelper.init(this)
        AutoBackupManager.init(this)
        NotificationHelper.initNotificationChannels(this)
        TmdbDnsHelper.createDoHResolver(this)
        TmdbApiClient.initWithDoH(this)
        JikanApiClient.initWithDoH(this)
        KitsuApiClient.initWithDoH(this)
        MangaDexApiClient.initWithDoH(this)
        AniListNovelApiClient.initWithDoH(this)
        FailedCoverTracker.initWithDoH(this)
    }

    override fun newImageLoader(): ImageLoader {
        val dohClient = TmdbDnsHelper.newClientBuilder()
            .dns(TmdbDnsHelper.createDoHResolver(this))
            .addInterceptor(WikimediaUserAgentInterceptor())
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(dohClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(CoverCacheManager.getCacheDir(this))
                    .maxSizeBytes(512L * 1024 * 1024) // 512 MB persistent cover cache
                    .build()
            }
            .respectCacheHeaders(false) // Keep cached images indefinitely regardless of HTTP Cache-Control headers
            .crossfade(true)
            .build()
    }
}
