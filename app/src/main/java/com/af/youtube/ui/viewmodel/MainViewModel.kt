package com.af.youtube.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.af.youtube.adblock.filter.FilterListProvider
import com.af.youtube.adblock.filter.FilterListStatus
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import com.af.youtube.adblock.model.BlockedRequest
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
    val isInitialLoading: Boolean = true,
    val webErrorDescription: String? = null,
    val failingErrorUrl: String? = null,
    val activeSlot: Int = 0,
    val minimizedSlot: Int? = null,
    val showShieldSheet: Boolean = false,
    val isUpdatingFilters: Boolean = false,
    val miniplayerState: MiniplayerState = MiniplayerState(),
    val isWatchPage: Boolean = false,
    val isShortsPage: Boolean = false,
    val isVideoPlaying: Boolean = false,
    val isVerticalVideo: Boolean = false,
    val isMiniPlayer: Boolean = false,
    val isHtml5Fullscreen: Boolean = false,
    val showFullscreenPill: Boolean = true,
    val userManuallyExitedFullscreen: Boolean = false
)

class MainViewModel(
    private val filterProvider: FilterListProvider,
    private val statsRepository: AdBlockStatsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val adsBlockedCount: StateFlow<Long> = statsRepository.adsBlockedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val trackersBlockedCount: StateFlow<Long> = statsRepository.trackersBlockedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val sponsorsSkippedCount: StateFlow<Long> = statsRepository.sponsorsSkippedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val requestsEvaluatedCount: StateFlow<Long> = statsRepository.requestsEvaluatedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val recentBlockedRequests: StateFlow<List<BlockedRequest>> = statsRepository.recentBlockedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val filterListStatuses: StateFlow<List<FilterListStatus>> = filterProvider.statusFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun onWebProgressChanged(progress: Int) {
        _uiState.update { current ->
            current.copy(
                webProgress = progress,
                isInitialLoading = if (progress >= 40) false else current.isInitialLoading
            )
        }
    }

    fun onMainFrameError(errorCode: Int, description: String, failingUrl: String) {
        _uiState.update { current ->
            current.copy(
                failingErrorUrl = failingUrl,
                webErrorDescription = description.ifBlank { "Network error ($errorCode) loading page" }
            )
        }
    }

    fun onMainFrameRecovered() {
        _uiState.update { current ->
            current.copy(
                webErrorDescription = null,
                failingErrorUrl = null
            )
        }
    }

    fun setInitialLoadingComplete() {
        _uiState.update { it.copy(isInitialLoading = false) }
    }

    fun setShieldSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showShieldSheet = visible) }
    }

    fun updateFiltersOnline() {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingFilters = true) }
            filterProvider.updateFiltersOnline()
            _uiState.update { it.copy(isUpdatingFilters = false) }
        }
    }

    fun onMiniplayerStateUpdated(title: String, author: String, isPlaying: Boolean, positionMs: Long, durationMs: Long) {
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

    fun onLayoutStateChanged(
        isMiniPlayer: Boolean,
        isFullscreen: Boolean,
        isPlaying: Boolean,
        isWatchPage: Boolean,
        isVertical: Boolean,
        isShortsPage: Boolean
    ) {
        _uiState.update { current ->
            current.copy(
                isMiniPlayer = isMiniPlayer,
                isHtml5Fullscreen = isFullscreen,
                isVideoPlaying = isPlaying,
                isWatchPage = isWatchPage,
                isVerticalVideo = isVertical,
                isShortsPage = isShortsPage
            )
        }
    }

    fun minimizeVideo(currentActiveSlot: Int, nextSlot: Int) {
        _uiState.update { current ->
            current.copy(
                minimizedSlot = currentActiveSlot,
                activeSlot = nextSlot,
                isWatchPage = false,
                isShortsPage = false,
                isMiniPlayer = false,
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
}

class MainViewModelFactory(
    private val filterProvider: FilterListProvider,
    private val statsRepository: AdBlockStatsRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            return MainViewModel(filterProvider, statsRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
