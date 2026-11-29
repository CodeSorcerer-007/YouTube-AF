package com.af.youtube.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import android.content.Context
import com.af.youtube.adblock.filter.FilterListProvider
import com.af.youtube.adblock.filter.FilterListStatus
import com.af.youtube.adblock.model.BlockedRequest
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import com.af.youtube.download.AudioQualityPreset
import com.af.youtube.download.DownloadTaskState
import com.af.youtube.download.MediaDownloadManager
import com.af.youtube.download.StreamProbeUiState
import com.af.youtube.playback.PlaybackSessionManager
import com.af.youtube.playback.PlaybackSnapshot
import com.af.youtube.playback.SleepTimerOption
import kotlinx.coroutines.Job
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
    val showDownloadSheet: Boolean = false,
    val downloadTargetUrl: String? = null,
    val downloadTargetTitle: String = "",
    val downloadTargetAuthor: String = "",
    val isUpdatingFilters: Boolean = false,
    val filterUpdateMessage: String? = null,
    val isUpdatingEngine: Boolean = false,
    val engineUpdateMessage: String? = null,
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
    private val playbackSessionManager: PlaybackSessionManager,
    private val downloadManager: MediaDownloadManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _probeUiState = MutableStateFlow<StreamProbeUiState>(StreamProbeUiState.Idle)
    val probeUiState: StateFlow<StreamProbeUiState> = _probeUiState.asStateFlow()
    private var probeJob: Job? = null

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

    val downloadTasks: StateFlow<List<DownloadTaskState>> =
        downloadManager?.tasksFlow ?: MutableStateFlow(emptyList())

    fun getExtractorEngineVersion(): String? = downloadManager?.getEngineVersion()

    fun hasRequiredStoragePermission(): Boolean = downloadManager?.hasRequiredStoragePermission() ?: true

    fun openDownloadSheet(
        mediaUrl: String?,
        fallbackTitle: String = "",
        fallbackAuthor: String = ""
    ) {
        val normalized = com.af.youtube.download.DownloadFormatSelector.normalizeYouTubeDownloadUrl(mediaUrl)
            ?.takeIf { com.af.youtube.download.DownloadFormatSelector.isDownloadableYouTubePage(it) }
        _uiState.update {
            it.copy(
                showDownloadSheet = true,
                showPlaybackOptionsSheet = false,
                showShieldSheet = false,
                downloadTargetUrl = normalized,
                downloadTargetTitle = fallbackTitle,
                downloadTargetAuthor = fallbackAuthor
            )
        }
        if (normalized != null) {
            val currentReady = (_probeUiState.value as? StreamProbeUiState.Ready)?.result
            if (currentReady?.videoUrl != normalized) {
                probeUrl(normalized)
            }
        }
    }

    fun closeDownloadSheet() {
        _uiState.update { it.copy(showDownloadSheet = false) }
    }

    fun retryProbe() {
        val url = _uiState.value.downloadTargetUrl ?: return
        probeUrl(url)
    }

    private fun probeUrl(normalizedUrl: String) {
        val mgr = downloadManager ?: return
        probeJob?.cancel()
        _probeUiState.value = StreamProbeUiState.Loading(normalizedUrl)
        probeJob = viewModelScope.launch {
            val res = mgr.probeVideoFormats(normalizedUrl)
            _probeUiState.value = res.fold(
                onSuccess = { StreamProbeUiState.Ready(it) },
                onFailure = { err ->
                    StreamProbeUiState.Error(
                        url = normalizedUrl,
                        message = err.message?.takeIf { it.isNotBlank() } ?: "Unable to fetch stream formats"
                    )
                }
            )
        }
    }

    fun enqueueVideoDownload(height: Int, qualityLabel: String) {
        val mgr = downloadManager ?: return
        val url = _uiState.value.downloadTargetUrl ?: return
        val ready = (_probeUiState.value as? StreamProbeUiState.Ready)?.result
        val title = ready?.title ?: _uiState.value.downloadTargetTitle
        val author = ready?.author ?: _uiState.value.downloadTargetAuthor
        mgr.enqueueVideoDownload(url, title, author, height, qualityLabel)
    }

    fun enqueueAudioMp3Download(preset: AudioQualityPreset) {
        val mgr = downloadManager ?: return
        val url = _uiState.value.downloadTargetUrl ?: return
        val ready = (_probeUiState.value as? StreamProbeUiState.Ready)?.result
        val title = ready?.title ?: _uiState.value.downloadTargetTitle
        val author = ready?.author ?: _uiState.value.downloadTargetAuthor
        mgr.enqueueAudioMp3Download(url, title, author, preset)
    }

    fun cancelDownload(jobId: String) {
        downloadManager?.cancelDownload(jobId)
    }

    fun retryDownload(task: DownloadTaskState) {
        downloadManager?.retryDownload(task)
    }

    fun removeDownloadHistory(jobId: String) {
        downloadManager?.removeHistoryEntry(jobId)
    }

    fun clearCompletedDownloads() {
        downloadManager?.clearCompletedHistory()
    }

    fun openDownloadedMedia(context: Context, task: DownloadTaskState) {
        downloadManager?.openInExternalApp(context, task)
    }

    fun updateExtractorEngine() {
        val mgr = downloadManager ?: return
        if (_uiState.value.isUpdatingEngine) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingEngine = true, engineUpdateMessage = null) }
            try {
                val res = mgr.updateExtractorEngine()
                val msg = res.fold(
                    onSuccess = { it },
                    onFailure = { err -> err.message?.takeIf { it.isNotBlank() }?.let { "Update failed: $it" } ?: "Update failed" }
                )
                _uiState.update { it.copy(engineUpdateMessage = msg) }
            } finally {
                _uiState.update { it.copy(isUpdatingEngine = false) }
            }
        }
    }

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
    private val playbackSessionManager: PlaybackSessionManager,
    private val downloadManager: MediaDownloadManager? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            return MainViewModel(filterProvider, statsRepository, playbackSessionManager, downloadManager) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
