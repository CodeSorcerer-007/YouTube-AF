package com.af.youtube.ui.viewmodel

import com.af.youtube.adblock.filter.FilterListProvider
import com.af.youtube.adblock.filter.FilterListStatus
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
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
    private lateinit var statsRepository: AdBlockStatsRepository
    private lateinit var fakeFilterProvider: FakeFilterListProvider
    private lateinit var viewModel: MainViewModel

    private class FakeFilterListProvider : FilterListProvider {
        private val _flow = MutableStateFlow<List<FilterListStatus>>(emptyList())
        override val statusFlow: StateFlow<List<FilterListStatus>> = _flow.asStateFlow()

        var updateCalled = false

        override suspend fun updateFiltersOnline(): Result<Int> {
            updateCalled = true
            return Result.success(100)
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        statsRepository = AdBlockStatsRepository()
        fakeFilterProvider = FakeFilterListProvider()
        viewModel = MainViewModel(fakeFilterProvider, statsRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialUiState() {
        val state = viewModel.uiState.value
        assertEquals(0, state.webProgress)
        assertTrue(state.isInitialLoading)
        assertNull(state.webErrorDescription)
        assertNull(state.failingErrorUrl)
        assertEquals(0, state.activeSlot)
        assertNull(state.minimizedSlot)
        assertFalse(state.showShieldSheet)
        assertFalse(state.isUpdatingFilters)
    }

    @Test
    fun testWebProgressUpdates() {
        viewModel.onWebProgressChanged(25)
        assertEquals(25, viewModel.uiState.value.webProgress)
        assertTrue(viewModel.uiState.value.isInitialLoading)

        viewModel.onWebProgressChanged(60)
        assertEquals(60, viewModel.uiState.value.webProgress)
        assertFalse(viewModel.uiState.value.isInitialLoading)
    }

    @Test
    fun testMainFrameErrorAndRecovery() {
        viewModel.onMainFrameError(404, "Not Found", "https://example.com")
        assertEquals("https://example.com", viewModel.uiState.value.failingErrorUrl)
        assertEquals("Not Found", viewModel.uiState.value.webErrorDescription)

        viewModel.onMainFrameRecovered()
        assertNull(viewModel.uiState.value.failingErrorUrl)
        assertNull(viewModel.uiState.value.webErrorDescription)
    }

    @Test
    fun testShieldSheetVisibility() {
        viewModel.setShieldSheetVisible(true)
        assertTrue(viewModel.uiState.value.showShieldSheet)

        viewModel.setShieldSheetVisible(false)
        assertFalse(viewModel.uiState.value.showShieldSheet)
    }

    @Test
    fun testMinimizeAndExpandVideo() {
        viewModel.minimizeVideo(currentActiveSlot = 0, nextSlot = 1)
        val state = viewModel.uiState.value
        assertEquals(0, state.minimizedSlot)
        assertEquals(1, state.activeSlot)
        assertFalse(state.isWatchPage)

        viewModel.expandVideo()
        val expandedState = viewModel.uiState.value
        assertNull(expandedState.minimizedSlot)
        assertEquals(0, expandedState.activeSlot)
        assertTrue(expandedState.isWatchPage)
    }

    @Test
    fun testDismissMinimizedPlayer() {
        viewModel.minimizeVideo(currentActiveSlot = 0, nextSlot = 1)
        viewModel.dismissMinimizedPlayer()
        assertNull(viewModel.uiState.value.minimizedSlot)
        assertFalse(viewModel.uiState.value.miniplayerState.isPlaying)
    }

    @Test
    fun testMiniplayerMetadataUpdate() {
        viewModel.onMiniplayerStateUpdated("Test Title", "Test Author", true, 12000L, 60000L)
        val mini = viewModel.uiState.value.miniplayerState
        assertEquals("Test Title", mini.title)
        assertEquals("Test Author", mini.author)
        assertTrue(mini.isPlaying)
        assertEquals(12000L, mini.positionMs)
        assertEquals(60000L, mini.durationMs)
    }

    @Test
    fun testUpdateFiltersOnlineCallsProvider() = runTest {
        viewModel.updateFiltersOnline()
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(fakeFilterProvider.updateCalled)
        assertFalse(viewModel.uiState.value.isUpdatingFilters)
    }
}
