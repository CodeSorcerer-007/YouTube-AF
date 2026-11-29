package com.af.youtube

import android.app.Application
import android.content.ComponentCallbacks2
import com.af.youtube.adblock.filter.FilterSyncWorker
import com.af.youtube.di.AppContainer
import com.af.youtube.di.ContainerProvider
import com.af.youtube.playback.PlaybackManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AFYouTubeApp : Application(), ContainerProvider {

    override lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        container.applicationScope.launch(Dispatchers.IO) {
            val prefs = container.userPreferences.appPreferences.first()
            container.adBlockEngine.isEnabled = prefs.adBlockEnabled
            container.adBlockEngine.isCosmeticEnabled = prefs.cosmeticFilterEnabled
            container.filterListManager.loadAllFilters()
        }

        container.downloadManager.warmUpEngineAsync()
        FilterSyncWorker.schedulePeriodicSync(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            PlaybackManager.trimMemory(level)
        }
    }

    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        PlaybackManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }
}
