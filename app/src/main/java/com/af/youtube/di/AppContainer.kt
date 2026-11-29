package com.af.youtube.di

import android.content.Context
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.filter.FilterListManager
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import com.af.youtube.data.UserPreferencesRepository
import com.af.youtube.download.MediaDownloadEngine
import com.af.youtube.download.MediaDownloadManager
import com.af.youtube.download.MediaStoreExporter
import com.af.youtube.playback.PlaybackSessionManager
import com.af.youtube.service.MediaArtworkCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

interface ContainerProvider {
    val container: AppContainer
}

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val userPreferences = UserPreferencesRepository(appContext)
    val statsRepository = AdBlockStatsRepository()
    val adBlockEngine = AdBlockEngine(statsRepository)
    val filterListManager = FilterListManager(appContext, adBlockEngine, okHttpClient)
    val artworkCache = MediaArtworkCache(okHttpClient)
    val playbackSessionManager = PlaybackSessionManager()
    val mediaStoreExporter = MediaStoreExporter(appContext)
    val downloadEngine = MediaDownloadEngine(appContext, mediaStoreExporter)
    val downloadManager = MediaDownloadManager(appContext, downloadEngine, mediaStoreExporter)
}
