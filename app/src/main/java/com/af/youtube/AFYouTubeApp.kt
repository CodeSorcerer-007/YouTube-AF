package com.af.youtube

import android.app.Application
import android.content.ComponentCallbacks2
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.filter.FilterListManager
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import com.af.youtube.data.UserPreferencesRepository
import com.af.youtube.playback.PlaybackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AFYouTubeApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    lateinit var statsRepository: AdBlockStatsRepository
        private set

    lateinit var adBlockEngine: AdBlockEngine
        private set

    lateinit var filterListManager: FilterListManager
        private set

    lateinit var userPreferences: UserPreferencesRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        userPreferences = UserPreferencesRepository(this)
        statsRepository = AdBlockStatsRepository()
        adBlockEngine = AdBlockEngine(statsRepository)
        filterListManager = FilterListManager(this, adBlockEngine)

        // Initialize engine and filter lists immediately
        applicationScope.launch(Dispatchers.IO) {
            val isEnabled = userPreferences.adBlockEnabled.first()
            val isCosmeticEnabled = userPreferences.cosmeticFilterEnabled.first()
            adBlockEngine.isEnabled = isEnabled
            adBlockEngine.isCosmeticEnabled = isCosmeticEnabled
            filterListManager.loadAllFilters()
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        ) {
            PlaybackManager.trimMemory(level)
        }
    }

    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        PlaybackManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }

    companion object {
        lateinit var instance: AFYouTubeApp
            private set
    }
}
