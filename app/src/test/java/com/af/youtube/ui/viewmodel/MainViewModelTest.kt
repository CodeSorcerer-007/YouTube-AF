package com.af.youtube.ui.viewmodel

import com.af.youtube.adblock.filter.FilterListProvider
import com.af.youtube.adblock.filter.FilterListStatus
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import com.af.youtube.playback.PlaybackSessionManager
import com.af.youtube.playback.SleepTimerOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeFilterProvider: FakeFilterListProvider
    private lateinit var statsRepository: AdBlockStatsRepository
    private lateinit var playbackSessionManager: PlaybackSessionManager
    private lateinit var viewModel: MainViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeFilterProvider = FakeFilterListProvider()
        statsRepository = AdBlockStatsRepository()
        playbackSessionManager = PlaybackSessionManager { 1_000L }
        viewModel = MainViewModel(fakeFilterProvider, statsRepository, playbackSessionManager)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialUiState_reflectsCleanIdleDefaults() {
        val state = viewModel.uiState.value
        assertEquals(0, state.webProgress)
        assertNull(state.webErrorDescription)
        assertEquals(0, state.activeSlot)
        assertNull(state.minimizedSlot)
        assertTrue(state.slot0Allocated)
        assertFalse(state.slot1Allocated)
        assertFalse(state.showShieldSheet)
        assertFalse(state.showPlaybackOptionsSheet)
        assertFalse(state.isUpdatingFilters)
        assertNull(state.filterUpdateMessage)
        assertTrue(state.isAtRootHome)
        assertEquals(56f, state.bottomNavHeightDp)
    }

    @Test
    fun webProgressErrorAndRecovery_updateUiStateProperly() {
        viewModel.onWebProgressChanged(75)
        assertEquals(75, viewModel.uiState.value.webProgress)

        viewModel.onMainFrameError(-2, "", "https://m.youtube.com/watch?v=test")
        assertEquals("Network error (-2)", viewModel.uiState.value.webErrorDescription)
        assertEquals("https://m.youtube.com/watch?v=test", viewModel.uiState.value.failingErrorUrl)

        viewModel.onMainFrameRecovered()
        assertNull(viewModel.uiState.value.webErrorDescription)
        assertNull(viewModel.uiState.value.failingErrorUrl)
    }

    @Test
    fun minimizeExpandAndDismiss_manageSlotAllocationCleanly() {
        viewModel.onLayoutStateChanged(
            isMiniPlayer = false,
            isFullscreen = true,
            isPlaying = true,
            isWatchPage = true,
            isVertical = false,
            isShortsPage = false,
            hasOpenOverlay = true
        )
        playbackSessionManager.updateMediaState(
            videoId = "vidA",
            title = "Video A",
            author = "Channel A",
            videoUrl = "https://m.youtube.com/watch?v=vidA",
            isPlaying = true,
            positionMs = 15_000L,
            durationMs = 60_000L,
            playbackSpeed = 1.0f,
            isVertical = false
        )

        viewModel.minimizeVideo(currentActiveSlot = 0, nextSlot = 1)
        val minimized = viewModel.uiState.value
        assertEquals(0, minimized.minimizedSlot)
        assertEquals(1, minimized.activeSlot)
        assertTrue(minimized.slot1Allocated)
        assertFalse(minimized.isWatchPage)
        assertFalse(minimized.isHtml5Fullscreen)
        assertFalse(minimized.hasOpenOverlay)
        assertTrue(viewModel.playbackSnapshot.value.isPlaying)

        viewModel.setMinimizedPlayingOptimistic(false)
        assertFalse(viewModel.playbackSnapshot.value.isPlaying)
        viewModel.setMinimizedPlayingOptimistic(true)
        assertTrue(viewModel.playbackSnapshot.value.isPlaying)

        viewModel.expandVideo()
        val expanded = viewModel.uiState.value
        assertNull(expanded.minimizedSlot)
        assertEquals(0, expanded.activeSlot)
        assertTrue(expanded.isWatchPage)
        assertTrue(expanded.isVideoPlaying)

        viewModel.minimizeVideo(currentActiveSlot = 0, nextSlot = 1)
        viewModel.dismissMinimizedPlayer()
        val dismissed = viewModel.uiState.value
        assertNull(dismissed.minimizedSlot)
    }

    @Test
    fun updateFiltersOnlineAndSleepTimer_propagateToFlows() = runTest {
        viewModel.updateFiltersOnline()
        advanceUntilIdle()
        assertEquals(1, fakeFilterProvider.updateCount)
        assertFalse(viewModel.uiState.value.isUpdatingFilters)
        assertEquals("Synced (1234 rules active)", viewModel.uiState.value.filterUpdateMessage)
        assertEquals(1234, viewModel.filterListStatuses.value.first().ruleCount)

        viewModel.clearFilterUpdateMessage()
        assertNull(viewModel.uiState.value.filterUpdateMessage)

        viewModel.selectSleepTimer(SleepTimerOption.MINUTES_30)
        assertEquals(SleepTimerOption.MINUTES_30, playbackSessionManager.snapshotFlow.value.sleepTimerOption)
    }

    @Test
    fun overlayAndFullscreenReset_updateUiStateCleanly() {
        viewModel.onLayoutStateChanged(
            isMiniPlayer = false,
            isFullscreen = true,
            isPlaying = true,
            isWatchPage = true,
            isVertical = false,
            isShortsPage = false,
            hasOpenOverlay = true
        )
        assertTrue(viewModel.uiState.value.hasOpenOverlay)
        assertTrue(viewModel.uiState.value.isHtml5Fullscreen)

        viewModel.forceExitHtml5Fullscreen()
        assertFalse(viewModel.uiState.value.isHtml5Fullscreen)

        viewModel.setUrlNavigationState(canGoBack = true, isAtRootHome = false)
        assertTrue(viewModel.uiState.value.canGoBack)
        assertFalse(viewModel.uiState.value.isAtRootHome)
        viewModel.setUrlNavigationState(canGoBack = false, isAtRootHome = true)
        assertFalse(viewModel.uiState.value.canGoBack)
        assertTrue(viewModel.uiState.value.isAtRootHome)
    }

    private class FakeFilterListProvider : FilterListProvider {
        var updateCount = 0
        private val _statusFlow = MutableStateFlow<List<FilterListStatus>>(emptyList())
        override val statusFlow: StateFlow<List<FilterListStatus>> = _statusFlow

        override suspend fun updateFiltersOnline(): Result<Int> {
            updateCount++
            _statusFlow.value = listOf(
                FilterListStatus(
                    name = "EasyList Test",
                    ruleCount = 1234,
                    lastUpdated = 999L,
                    isBundled = false
                )
            )
            return Result.success(1234)
        }
    }
}
