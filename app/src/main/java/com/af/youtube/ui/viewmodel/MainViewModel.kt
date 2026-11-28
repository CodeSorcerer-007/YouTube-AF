package com.af.youtube.ui.viewmodel

import android.graphics.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.af.youtube.adblock.filter.FilterListProvider
import com.af.youtube.adblock.filter.FilterListStatus
import com.af.youtube.adblock.model.BlockedRequest
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import com.af.youtube.playback.PlaybackSessionManager
import com.af.youtube.playback.PlaybackSnapshot
import com.af.youtube.playback.SleepTimerOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MiniplayerState(
    val title: String = "",
    val author: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

data class MainUiState(
    val webProgress: Int = 0,
    val webErrorDescription: String? = null,
    val failingErrorUrl: String? = null,
    val activeSlot: Int = 0,
    val minimizedSlot: Int? = null,
    val slot0Allocated: Boolean = true,
    val slot1Allocated: Boolean = false,
    val showShieldSheet: Boolean = false,
    val showPlaybackOptionsSheet: Boolean = false,
    val isUpdatingFilters: Boolean = false,
    val miniplayerState: MiniplayerState = MiniplayerState(),
    val isWatchPage: Boolean = false,
    val isShortsPage: Boolean = false,
    val isVideoPlaying: Boolean = false,
    val isVerticalVideo: Boolean = false,
    val isMiniPlayer: Boolean = false,
    val isHtml5Fullscreen: Boolean = false,
    val controlsVisible: Boolean = false,
    val showFullscreenPill: Boolean = false,
    val userManuallyExitedFullscreen: Boolean = false,
    val canGoBack: Boolean = false,
    val hasOpenOverlay: Boolean = false,
    val bottomNavHeightDp: Float = 56f,
    val playerRect: Rect? = null
)

class MainViewModel(
    private val filterProvider: FilterListProvider,
    private val statsRepository: AdBlockStatsRepository,
    private val playbackSessionManager: PlaybackSessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val adsBlockedCount: StateFlow<Long> = statsRepository.adsBlockedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val trackersBlockedCount: StateFlow<Long> = statsRepository.trackersBlockedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val sponsorsSkippedCount: StateFlow<Long> = statsRepository.sponsorsSkippedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val sponsorSecondsSaved: StateFlow<Long> = statsRepository.sponsorSecondsSavedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val requestsEvaluatedCount: StateFlow<Long> = statsRepository.requestsEvaluatedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val recentBlockedRequests: StateFlow<List<BlockedRequest>> = statsRepository.recentBlockedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val filterListStatuses: StateFlow<List<FilterListStatus>> = filterProvider.statusFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val playbackSnapshot: StateFlow<PlaybackSnapshot> = playbackSessionManager.snapshotFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlaybackSnapshot())

    fun onWebProgressChanged(progress: Int) {
        _uiState.update { it.copy(webProgress = progress) }
    }

    fun onMainFrameError(errorCode: Int, description: String, failingUrl: String) {
        _uiState.update {
            it.copy(
                failingErrorUrl = failingUrl,
                webErrorDescription = description.ifBlank { "Network error ($errorCode)" }
            )
        }
    }

    fun onMainFrameRecovered() {
        _uiState.update {
            it.copy(
                webErrorDescription = null,
                failingErrorUrl = null
            )
        }
    }

    fun setCanGoBack(canGoBack: Boolean) {
        _uiState.update { current ->
            if (current.canGoBack == canGoBack) current else current.copy(canGoBack = canGoBack)
        }
    }

    fun setShieldSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showShieldSheet = visible) }
    }

    fun setPlaybackOptionsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showPlaybackOptionsSheet = visible) }
    }

    fun updateFiltersOnline() {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingFilters = true) }
            filterProvider.updateFiltersOnline()
            _uiState.update { it.copy(isUpdatingFilters = false) }
        }
    }

    fun onMiniplayerStateUpdated(
        title: String,
        author: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long
    ) {
        _uiState.update { current ->
            current.copy(
                miniplayerState = MiniplayerState(
                    title = title.ifBlank { current.miniplayerState.title },
                    author = author.ifBlank { current.miniplayerState.author },
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs
                )
            )
        }
    }

    fun onMinimizedPlayingUpdated(isPlaying: Boolean) {
        _uiState.update { current ->
            current.copy(miniplayerState = current.miniplayerState.copy(isPlaying = isPlaying))
        }
    }

    fun onLayoutStateChanged(
        isMiniPlayer: Boolean,
        isFullscreen: Boolean,
        isPlaying: Boolean,
        isWatchPage: Boolean,
        isVertical: Boolean,
        isShortsPage: Boolean,
        controlsVisible: Boolean,
        hasOpenOverlay: Boolean = false
    ) {
        _uiState.update { current ->
            current.copy(
                isMiniPlayer = isMiniPlayer,
                isHtml5Fullscreen = isFullscreen,
                isVideoPlaying = isPlaying,
                isWatchPage = isWatchPage,
                isVerticalVideo = isVertical,
                isShortsPage = isShortsPage,
                controlsVisible = controlsVisible,
                hasOpenOverlay = hasOpenOverlay
            )
        }
    }

    fun forceExitHtml5Fullscreen() {
        _uiState.update { current ->
            if (!current.isHtml5Fullscreen) current else current.copy(isHtml5Fullscreen = false)
        }
    }

    fun onBottomNavHeightChanged(heightDp: Float) {
        _uiState.update { current ->
            if (current.bottomNavHeightDp == heightDp) current else current.copy(bottomNavHeightDp = heightDp)
        }
    }

    fun onPlayerRectChanged(rect: Rect?) {
        _uiState.update { current ->
            if (current.playerRect == rect) current else current.copy(playerRect = rect)
        }
    }

    fun minimizeVideo(currentActiveSlot: Int, nextSlot: Int) {
        _uiState.update { current ->
            current.copy(
                minimizedSlot = currentActiveSlot,
                activeSlot = nextSlot,
                slot0Allocated = current.slot0Allocated || nextSlot == 0,
                slot1Allocated = current.slot1Allocated || nextSlot == 1,
                isWatchPage = false,
                isShortsPage = false,
                isMiniPlayer = false,
                miniplayerState = current.miniplayerState.copy(isPlaying = current.isVideoPlaying),
                webErrorDescription = null
            )
        }
    }

    fun expandVideo() {
        _uiState.update { current ->
            val mSlot = current.minimizedSlot ?: return@update current
            current.copy(
                minimizedSlot = null,
                activeSlot = mSlot,
                isWatchPage = true,
                isShortsPage = false,
                isVideoPlaying = current.miniplayerState.isPlaying,
                webErrorDescription = null
            )
        }
    }

    fun dismissMinimizedPlayer() {
        _uiState.update { current ->
            current.copy(
                minimizedSlot = null,
                miniplayerState = current.miniplayerState.copy(isPlaying = false)
            )
        }
    }

    fun setFullscreenPillVisible(visible: Boolean) {
        _uiState.update { it.copy(showFullscreenPill = visible) }
    }

    fun setUserManuallyExitedFullscreen(exited: Boolean) {
        _uiState.update { it.copy(userManuallyExitedFullscreen = exited) }
    }

    fun selectSleepTimer(option: SleepTimerOption) {
        playbackSessionManager.setSleepTimer(option)
    }
}

class MainViewModelFactory(
    private val filterProvider: FilterListProvider,
    private val statsRepository: AdBlockStatsRepository,
    private val playbackSessionManager: PlaybackSessionManager
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            return MainViewModel(filterProvider, statsRepository, playbackSessionManager) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
