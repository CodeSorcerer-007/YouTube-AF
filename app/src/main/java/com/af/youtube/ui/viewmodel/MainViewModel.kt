package com.af.youtube.ui.viewmodel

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
    val filterUpdateMessage: String? = null,
    val isWatchPage: Boolean = false,
    val isShortsPage: Boolean = false,
    val isVideoPlaying: Boolean = false,
    val isVerticalVideo: Boolean = false,
    val isMiniPlayer: Boolean = false,
    val isHtml5Fullscreen: Boolean = false,
    val showFullscreenPill: Boolean = false,
    val userManuallyExitedFullscreen: Boolean = false,
    val canGoBack: Boolean = false,
    val isAtRootHome: Boolean = true,
    val hasOpenOverlay: Boolean = false,
    val bottomNavHeightDp: Float = 56f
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

    val playbackSnapshot: StateFlow<PlaybackSnapshot> = playbackSessionManager.snapshotFlow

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

    fun setUrlNavigationState(canGoBack: Boolean, isAtRootHome: Boolean) {
        _uiState.update { current ->
            if (current.canGoBack == canGoBack && current.isAtRootHome == isAtRootHome) {
                current
            } else {
                current.copy(canGoBack = canGoBack, isAtRootHome = isAtRootHome)
            }
        }
    }

    fun setShieldSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showShieldSheet = visible) }
    }

    fun setPlaybackOptionsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showPlaybackOptionsSheet = visible) }
    }

    fun clearFilterUpdateMessage() {
        _uiState.update { it.copy(filterUpdateMessage = null) }
    }

    fun updateFiltersOnline() {
        if (_uiState.value.isUpdatingFilters) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingFilters = true, filterUpdateMessage = null) }
            try {
                val result = filterProvider.updateFiltersOnline()
                val msg = result.fold(
                    onSuccess = { count -> "Synced ($count rules active)" },
                    onFailure = { err -> err.message?.takeIf { it.isNotBlank() }?.let { "Update failed: $it" } ?: "Update failed" }
                )
                _uiState.update { it.copy(filterUpdateMessage = msg) }
            } finally {
                _uiState.update { it.copy(isUpdatingFilters = false) }
            }
        }
    }

    fun setMinimizedPlayingOptimistic(isPlaying: Boolean) {
        if (_uiState.value.minimizedSlot == null) return
        playbackSessionManager.updatePlayingFlag(isPlaying, playbackSnapshot.value.isVerticalVideo)
    }

    fun onLayoutStateChanged(
        isMiniPlayer: Boolean,
        isFullscreen: Boolean,
        isPlaying: Boolean,
        isWatchPage: Boolean,
        isVertical: Boolean,
        isShortsPage: Boolean,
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
                hasOpenOverlay = hasOpenOverlay
            )
        }
    }

    fun forceExitHtml5Fullscreen() {
        _uiState.update { current ->
            if (!current.isHtml5Fullscreen && !current.showFullscreenPill) {
                current
            } else {
                current.copy(isHtml5Fullscreen = false, showFullscreenPill = false)
            }
        }
    }

    fun onBottomNavHeightChanged(heightDp: Float) {
        _uiState.update { current ->
            if (current.bottomNavHeightDp == heightDp) current else current.copy(bottomNavHeightDp = heightDp)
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
                isHtml5Fullscreen = false,
                showFullscreenPill = false,
                userManuallyExitedFullscreen = false,
                hasOpenOverlay = false,
                webErrorDescription = null,
                failingErrorUrl = null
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
                isMiniPlayer = false,
                isHtml5Fullscreen = false,
                showFullscreenPill = false,
                userManuallyExitedFullscreen = false,
                hasOpenOverlay = false,
                isVideoPlaying = playbackSnapshot.value.isPlaying,
                webErrorDescription = null,
                failingErrorUrl = null
            )
        }
    }

    fun dismissMinimizedPlayer() {
        _uiState.update { current ->
            if (current.minimizedSlot == null) current else current.copy(minimizedSlot = null)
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
