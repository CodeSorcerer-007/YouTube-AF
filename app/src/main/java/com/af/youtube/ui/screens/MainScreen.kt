package com.af.youtube.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.af.youtube.IncomingActionEvent
import com.af.youtube.R
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import com.af.youtube.data.AppThemeMode
import com.af.youtube.data.VideoQualityPreference
import com.af.youtube.playback.SleepTimerOption
import com.af.youtube.ui.components.ConnectionErrorOverlay
import com.af.youtube.ui.components.InAppMiniplayerBar
import com.af.youtube.ui.components.InAppMiniplayerThumbnailOverlay
import com.af.youtube.ui.components.LuxuryTopBar
import com.af.youtube.ui.components.NativePlayerGestureOverlay
import com.af.youtube.ui.components.PlaybackOptionsSheet
import com.af.youtube.ui.components.ShieldDetailsSheet
import com.af.youtube.ui.components.computeMiniplayerAlpha
import com.af.youtube.ui.theme.LocalAFSemanticColors
import com.af.youtube.ui.viewmodel.MainViewModel
import com.af.youtube.webview.FullscreenListener
import com.af.youtube.webview.LayoutStateListener
import com.af.youtube.webview.MediaSessionListener
import com.af.youtube.webview.PageLoadListener
import com.af.youtube.webview.YouTubeWebView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    engine: AdBlockEngine,
    statsRepository: AdBlockStatsRepository,
    viewModel: MainViewModel,
    themeMode: AppThemeMode,
    isDarkAppearance: Boolean,
    videoQuality: VideoQualityPreference,
    playbackSpeed: Float,
    autoFullscreenLandscape: Boolean,
    desktopMode: Boolean,
    incomingActionEvent: IncomingActionEvent?,
    isInPipMode: Boolean,
    fullscreenExtendedMode: Boolean,
    gestureControlsEnabled: Boolean,
    onToggleFullscreenExtendedMode: (Boolean) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onToggleShield: (Boolean) -> Unit,
    sponsorBlockEnabled: Boolean,
    hapticFeedbackEnabled: Boolean,
    onPlaybackStateChanged: (isPlaying: Boolean, isVertical: Boolean) -> Unit,
    onMediaStateChanged: (videoId: String, title: String, author: String, videoUrl: String, isPlaying: Boolean, pos: Long, dur: Long, speed: Float) -> Unit,
    onMediaInactive: () -> Unit,
    onPlayerRectChanged: (Rect?) -> Unit,
    onRequestEnterPip: () -> Unit,
    onWebViewAttached: (YouTubeWebView) -> Unit,
    isMainScreenVisible: Boolean = true,
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val semanticColors = LocalAFSemanticColors.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isShieldEnabled by engine.isEnabledFlow.collectAsStateWithLifecycle()
    val isCosmeticEnabled by engine.isCosmeticEnabledFlow.collectAsStateWithLifecycle()
    val adsBlockedCount by viewModel.adsBlockedCount.collectAsStateWithLifecycle()
    val trackersBlockedCount by viewModel.trackersBlockedCount.collectAsStateWithLifecycle()
    val sponsorsSkippedCount by viewModel.sponsorsSkippedCount.collectAsStateWithLifecycle()
    val sponsorSecondsSaved by viewModel.sponsorSecondsSaved.collectAsStateWithLifecycle()
    val filterListStatuses by viewModel.filterListStatuses.collectAsStateWithLifecycle()
    val playbackSnapshot by viewModel.playbackSnapshot.collectAsStateWithLifecycle()

    var fullscreenCustomView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val webViewSlots = remember { arrayOfNulls<YouTubeWebView>(2) }
    val lastBrowseUrlBySlot = remember { mutableStateMapOf<Int, String>() }
    val minimizeDragAnim = remember { Animatable(0f) }
    val miniOffsetX = remember { Animatable(0f) }
    val miniOffsetY = remember { Animatable(0f) }

    val isAnyFullscreen = fullscreenCustomView != null || uiState.isHtml5Fullscreen
    var enteredFullscreenFromPortrait by remember { mutableStateOf(false) }
    var autoEnteredViaLandscape by remember { mutableStateOf(false) }
    var lastFullscreenPillInteraction by remember { mutableLongStateOf(0L) }

    val activeSlotLatest = rememberUpdatedState(uiState.activeSlot)
    val minimizedSlotLatest = rememberUpdatedState(uiState.minimizedSlot)
    val isHtml5FsLatest = rememberUpdatedState(uiState.isHtml5Fullscreen)
    val customViewLatest = rememberUpdatedState(fullscreenCustomView)
    val autoLandscapeLatest = rememberUpdatedState(autoEnteredViaLandscape)
    val isAnyFullscreenLatest = rememberUpdatedState(isAnyFullscreen)
    val isInPipModeLatest = rememberUpdatedState(isInPipMode)
    val desktopModeLatest = rememberUpdatedState(desktopMode)
    val isWatchPageLatest = rememberUpdatedState(uiState.isWatchPage)
    val isShortsPageLatest = rememberUpdatedState(uiState.isShortsPage)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun defaultHomeUrl(): String =
        if (desktopModeLatest.value) YouTubeWebView.YOUTUBE_DESKTOP_URL else YouTubeWebView.YOUTUBE_MOBILE_URL

    fun audioOwnerSlot(): Int = minimizedSlotLatest.value ?: activeSlotLatest.value

    fun dismissMinimizedPlayer() {
        val mSlot = minimizedSlotLatest.value ?: return
        webViewSlots[mSlot]?.parkAndSilence()
        viewModel.dismissMinimizedPlayer()
        coroutineScope.launch {
            miniOffsetX.snapTo(0f)
            miniOffsetY.snapTo(0f)
        }
        onPlaybackStateChanged(false, false)
        onMediaInactive()
    }

    val pulseResumePlayback: () -> Unit = {
        val audioView = webViewSlots[audioOwnerSlot()]
        if (uiState.isVideoPlaying || uiState.miniplayerState.isPlaying) {
            audioView?.resumePlayback()
        }
    }

    val fullscreenListener = remember {
        object : FullscreenListener {
            override fun onEnterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
                (view.parent as? ViewGroup)?.removeView(view)
                val currentOrient = context.resources.configuration.orientation
                enteredFullscreenFromPortrait =
                    (currentOrient == Configuration.ORIENTATION_PORTRAIT) && !autoLandscapeLatest.value
                fullscreenCustomView = view
                customViewCallback = callback
                webViewSlots[activeSlotLatest.value]?.setFullscreenExtendedMode(fullscreenExtendedMode)
                pulseResumePlayback()
            }

            override fun onExitFullscreen() {
                fullscreenCustomView?.let { v -> (v.parent as? ViewGroup)?.removeView(v) }
                fullscreenCustomView = null
                customViewCallback = null
                if (!isHtml5FsLatest.value) {
                    enteredFullscreenFromPortrait = false
                    autoEnteredViaLandscape = false
                }
                pulseResumePlayback()
            }
        }
    }

    val pageLoadListener = remember {
        object : PageLoadListener {
            override fun onProgressChanged(progress: Int) {
                viewModel.onWebProgressChanged(progress)
            }

            override fun onTitleReceived(title: String) {}
        }
    }

    // Memoize per-slot listeners to avoid allocations during recomposition
    val slotLayoutListeners = remember {
        Array(2) { slotIndex ->
            object : LayoutStateListener {
                override fun onLayoutStateChanged(
                    isMiniPlayer: Boolean,
                    isFullscreen: Boolean,
                    isPlaying: Boolean,
                    isWatchPage: Boolean,
                    isVerticalVideo: Boolean,
                    isShortsPage: Boolean,
                    controlsVisible: Boolean,
                    hasOpenOverlay: Boolean
                ) {
                    val isForeground = (slotIndex == activeSlotLatest.value)
                    val isMinimizedAudio = (slotIndex == minimizedSlotLatest.value)

                    if (isForeground) {
                        if ((isWatchPage || isShortsPage) && minimizedSlotLatest.value != null) {
                            dismissMinimizedPlayer()
                        }
                        if (isFullscreen && !isHtml5FsLatest.value && customViewLatest.value == null && !autoLandscapeLatest.value) {
                            val currentOrient = context.resources.configuration.orientation
                            enteredFullscreenFromPortrait = (currentOrient == Configuration.ORIENTATION_PORTRAIT)
                        }
                        if (!isFullscreen) {
                            autoEnteredViaLandscape = false
                            if (customViewLatest.value == null) {
                                enteredFullscreenFromPortrait = false
                            }
                        }
                        viewModel.onLayoutStateChanged(
                            isMiniPlayer = isMiniPlayer,
                            isFullscreen = isFullscreen,
                            isPlaying = isPlaying,
                            isWatchPage = isWatchPage,
                            isVertical = isVerticalVideo,
                            isShortsPage = isShortsPage,
                            controlsVisible = controlsVisible,
                            hasOpenOverlay = hasOpenOverlay
                        )
                    }

                    if (isMinimizedAudio) {
                        viewModel.onMinimizedPlayingUpdated(isPlaying)
                    }

                    if (slotIndex == audioOwnerSlot()) {
                        onPlaybackStateChanged(isPlaying, isVerticalVideo)
                    }
                }
            }
        }
    }

    val slotMediaListeners = remember {
        Array(2) { slotIndex ->
            object : MediaSessionListener {
                override fun onMediaStateChanged(
                    videoId: String,
                    title: String,
                    author: String,
                    videoUrl: String,
                    isPlaying: Boolean,
                    positionMs: Long,
                    durationMs: Long,
                    playbackSpeed: Float
                ) {
                    if (slotIndex == minimizedSlotLatest.value ||
                        (minimizedSlotLatest.value == null && slotIndex == activeSlotLatest.value)
                    ) {
                        viewModel.onMiniplayerStateUpdated(title, author, isPlaying, positionMs, durationMs)
                        onMediaStateChanged(videoId, title, author, videoUrl, isPlaying, positionMs, durationMs, playbackSpeed)
                    }
                }

                override fun onMediaInactive() {
                    if (slotIndex == audioOwnerSlot()) {
                        onMediaInactive()
                    }
                }
            }
        }
    }

    var triggerMinimizeCurrentVideo: () -> Unit = {}

    fun obtainOrCreateWebView(ctx: Context, slotIndex: Int): YouTubeWebView {
        webViewSlots[slotIndex]?.let { existing ->
            existing.isCustomHapticFeedbackEnabled = hapticFeedbackEnabled
            return existing
        }
        return YouTubeWebView(
            context = ctx,
            engine = engine,
            statsRepository = statsRepository,
            fullscreenListener = fullscreenListener,
            pageLoadListener = pageLoadListener,
            initialDesktopMode = desktopModeLatest.value,
            initialThemeMode = themeMode,
            initialIsDarkAppearance = isDarkAppearance,
            initialSponsorBlockEnabled = sponsorBlockEnabled,
            initialQualityCode = videoQuality.qualityCode,
            initialPlaybackSpeed = playbackSpeed,
            layoutStateListener = slotLayoutListeners[slotIndex],
            mediaSessionListener = slotMediaListeners[slotIndex],
            onFullscreenModeToggleListener = { isExtended ->
                if (slotIndex == activeSlotLatest.value) {
                    onToggleFullscreenExtendedMode(isExtended)
                    viewModel.setFullscreenPillVisible(true)
                    lastFullscreenPillInteraction = System.currentTimeMillis()
                }
            },
            onFullscreenTapListener = {
                if (slotIndex == activeSlotLatest.value) {
                    viewModel.setFullscreenPillVisible(true)
                    lastFullscreenPillInteraction = System.currentTimeMillis()
                }
            },
            onManualFullscreenExitListener = {
                if (slotIndex == activeSlotLatest.value) {
                    viewModel.setUserManuallyExitedFullscreen(true)
                    enteredFullscreenFromPortrait = false
                    autoEnteredViaLandscape = false
                }
            },
            onMinimizeDragUpdateListener = { dyPx ->
                if (slotIndex == activeSlotLatest.value && minimizedSlotLatest.value == null) {
                    coroutineScope.launch { minimizeDragAnim.snapTo(dyPx) }
                }
            },
            onMinimizeDragEndListener = { shouldMinimize ->
                if (slotIndex == activeSlotLatest.value) {
                    if (shouldMinimize && minimizedSlotLatest.value == null) {
                        triggerMinimizeCurrentVideo()
                    }
                    coroutineScope.launch {
                        if (shouldMinimize) {
                            minimizeDragAnim.snapTo(0f)
                        } else {
                            minimizeDragAnim.animateTo(
                                0f,
                                spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                    }
                }
            },
            onPlayerRectChangedListener = { rect ->
                if (slotIndex == audioOwnerSlot()) {
                    viewModel.onPlayerRectChanged(rect)
                    onPlayerRectChanged(rect)
                }
            },
            onBottomNavHeightChangedListener = { heightDp ->
                if (slotIndex == activeSlotLatest.value) {
                    viewModel.onBottomNavHeightChanged(heightDp)
                }
            },
            onUrlChangedListener = { updatedUrl ->
                val isMediaUrl = updatedUrl.contains("/watch") || updatedUrl.contains("/shorts")
                if (!isMediaUrl && updatedUrl.startsWith("http")) {
                    lastBrowseUrlBySlot[slotIndex] = updatedUrl
                }
                if (slotIndex == activeSlotLatest.value) {
                    viewModel.setCanGoBack(webViewSlots[slotIndex]?.canGoBackSkippingBlank() == true)
                }
            },
            onMainFrameErrorListener = { errorCode, description, failingUrl ->
                if (slotIndex == activeSlotLatest.value) {
                    viewModel.onMainFrameError(errorCode, description, failingUrl)
                }
            },
            onMainFrameRecoveredListener = {
                if (slotIndex == activeSlotLatest.value) {
                    viewModel.onMainFrameRecovered()
                }
            }
        ).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isCustomHapticFeedbackEnabled = hapticFeedbackEnabled
            webViewSlots[slotIndex] = this
        }
    }

    fun minimizeCurrentVideo() {
        if (isAnyFullscreenLatest.value || isInPipModeLatest.value || isShortsPageLatest.value || !isWatchPageLatest.value) return
        if (minimizedSlotLatest.value != null) return

        val currentSlot = uiState.activeSlot
        val miniWv = webViewSlots[currentSlot] ?: return
        val nextBrowseSlot = if (currentSlot == 0) 1 else 0
        val browseUrl = lastBrowseUrlBySlot[currentSlot]?.takeIf { it.isNotBlank() } ?: defaultHomeUrl()

        val browseWv = obtainOrCreateWebView(context, nextBrowseSlot).apply {
            isSwipeMinimizeEligible = false
            isMiniPlayerTouchLocked = false
            setInAppMiniPlayer(false)
        }
        val currentBrowseUrl = browseWv.url.orEmpty()
        if (currentBrowseUrl.isEmpty() || currentBrowseUrl == "about:blank" || currentBrowseUrl.contains("/watch")) {
            browseWv.loadUrl(browseUrl)
        }

        miniWv.isSwipeMinimizeEligible = false
        miniWv.setInAppMiniPlayer(true)
        miniWv.isMiniPlayerTouchLocked = true
        miniWv.performHaptic()

        viewModel.minimizeVideo(currentSlot, nextBrowseSlot)
        coroutineScope.launch {
            miniOffsetX.snapTo(0f)
            miniOffsetY.snapTo(with(density) { 28.dp.toPx() })
            miniOffsetY.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
        }
    }

    fun expandMinimizedVideo() {
        val mSlot = uiState.minimizedSlot ?: return
        val miniWv = webViewSlots[mSlot] ?: return
        val prevBrowseSlot = uiState.activeSlot

        webViewSlots[prevBrowseSlot]?.isSwipeMinimizeEligible = false
        miniWv.isMiniPlayerTouchLocked = false
        miniWv.setInAppMiniPlayer(false)
        miniWv.performHaptic()

        viewModel.expandVideo()
        coroutineScope.launch {
            miniOffsetX.snapTo(0f)
            miniOffsetY.snapTo(0f)
        }
    }

    triggerMinimizeCurrentVideo = { minimizeCurrentVideo() }

    val displayedForegroundSlot = if (isInPipMode && uiState.minimizedSlot != null) uiState.minimizedSlot!! else uiState.activeSlot
    val foregroundWebView = webViewSlots[uiState.activeSlot]
    val audioWebView = webViewSlots[uiState.minimizedSlot ?: uiState.activeSlot] ?: foregroundWebView

    LaunchedEffect(uiState.activeSlot, uiState.minimizedSlot, foregroundWebView, audioWebView) {
        audioWebView?.let(onWebViewAttached)
        viewModel.setCanGoBack(foregroundWebView?.canGoBackSkippingBlank() == true)
    }

    LaunchedEffect(
        uiState.activeSlot,
        uiState.minimizedSlot,
        uiState.isWatchPage,
        uiState.isShortsPage,
        isAnyFullscreen,
        isInPipMode,
        uiState.webErrorDescription
    ) {
        val eligible = (uiState.minimizedSlot == null) &&
            uiState.isWatchPage &&
            !uiState.isShortsPage &&
            !isAnyFullscreen &&
            !isInPipMode &&
            (uiState.webErrorDescription == null)
        webViewSlots[uiState.activeSlot]?.isSwipeMinimizeEligible = eligible
        val otherSlot = if (uiState.activeSlot == 0) 1 else 0
        webViewSlots[otherSlot]?.isSwipeMinimizeEligible = false
    }

    LaunchedEffect(isInPipMode, audioWebView) {
        if (isInPipMode) {
            audioWebView?.isMiniPlayerTouchLocked = false
            audioWebView?.setInAppMiniPlayer(false)
            audioWebView?.setPipMode(true)
        } else {
            webViewSlots.forEach { wv ->
                wv?.setPipMode(false)
                if (!isAnyFullscreenLatest.value) {
                    wv?.setFullscreenExtendedMode(false)
                    wv?.exitPlayerFullscreen()
                }
            }
            if (configuration.orientation == Configuration.ORIENTATION_PORTRAIT &&
                isAnyFullscreenLatest.value && !uiState.isVerticalVideo
            ) {
                customViewCallback?.onCustomViewHidden()
                fullscreenListener.onExitFullscreen()
                viewModel.forceExitHtml5Fullscreen()
                webViewSlots[uiState.activeSlot]?.exitPlayerFullscreen()
            }
            val minimized = uiState.minimizedSlot
            if (minimized != null) {
                webViewSlots[minimized]?.setInAppMiniPlayer(true)
                webViewSlots[minimized]?.isMiniPlayerTouchLocked = true
                webViewSlots[minimized]?.forceVideoRepaint()
            } else {
                webViewSlots[uiState.activeSlot]?.forceVideoRepaint()
            }
        }
    }

    LaunchedEffect(isAnyFullscreen, fullscreenExtendedMode, isInPipMode) {
        val effectiveExtended = isAnyFullscreen && !isInPipMode && fullscreenExtendedMode
        webViewSlots[uiState.activeSlot]?.setFullscreenExtendedMode(effectiveExtended)
        if (!isAnyFullscreen && !isInPipMode) {
            webViewSlots[uiState.activeSlot]?.forceVideoRepaint()
        }
    }

    LaunchedEffect(isShieldEnabled) { webViewSlots.forEach { it?.setShieldsEnabled(isShieldEnabled) } }
    LaunchedEffect(isCosmeticEnabled) { webViewSlots.forEach { it?.setCosmeticFilterEnabled(isCosmeticEnabled) } }
    LaunchedEffect(sponsorBlockEnabled) { webViewSlots.forEach { it?.updateSponsorBlockEnabled(sponsorBlockEnabled) } }
    LaunchedEffect(hapticFeedbackEnabled) { webViewSlots.forEach { it?.isCustomHapticFeedbackEnabled = hapticFeedbackEnabled } }
    LaunchedEffect(desktopMode) { webViewSlots[uiState.activeSlot]?.setDesktopMode(desktopMode) }
    LaunchedEffect(themeMode, isDarkAppearance) { webViewSlots.forEach { it?.setThemeMode(themeMode, isDarkAppearance) } }
    LaunchedEffect(videoQuality) { webViewSlots.forEach { it?.setVideoQuality(videoQuality.qualityCode) } }
    LaunchedEffect(playbackSpeed) { webViewSlots.forEach { it?.setPlaybackSpeed(playbackSpeed) } }

    // Monitor End-of-Video sleep timer completion
    LaunchedEffect(playbackSnapshot.sleepTimerOption, playbackSnapshot.isPlaying, playbackSnapshot.positionMs, playbackSnapshot.durationMs) {
        if (playbackSnapshot.sleepTimerOption == SleepTimerOption.END_OF_VIDEO &&
            playbackSnapshot.durationMs > 2000L &&
            playbackSnapshot.positionMs >= playbackSnapshot.durationMs - 800L
        ) {
            audioWebView?.pausePlaybackExplicitly()
            viewModel.selectSleepTimer(SleepTimerOption.OFF)
        }
    }

    DisposableEffect(isAnyFullscreen, uiState.isVerticalVideo, isDarkAppearance, enteredFullscreenFromPortrait, autoEnteredViaLandscape) {
        val activity = context as? Activity
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }

        if (isAnyFullscreen) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (!uiState.isVerticalVideo && enteredFullscreenFromPortrait && !autoEnteredViaLandscape) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            insetsController?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            insetsController?.isAppearanceLightStatusBars = !isDarkAppearance
            insetsController?.isAppearanceLightNavigationBars = !isDarkAppearance
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }

        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            insetsController?.isAppearanceLightStatusBars = !isDarkAppearance
            insetsController?.isAppearanceLightNavigationBars = !isDarkAppearance
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Momentarily display fullscreen aspect ratio HUD on tap or toggle, then fade out
    LaunchedEffect(isAnyFullscreen, lastFullscreenPillInteraction) {
        if (isAnyFullscreen && lastFullscreenPillInteraction > 0L) {
            viewModel.setFullscreenPillVisible(true)
            delay(1800)
            viewModel.setFullscreenPillVisible(false)
        } else {
            viewModel.setFullscreenPillVisible(false)
        }
    }

    LaunchedEffect(
        configuration.orientation,
        autoFullscreenLandscape,
        uiState.isWatchPage,
        uiState.isVideoPlaying,
        uiState.isVerticalVideo,
        uiState.minimizedSlot,
        isInPipMode
    ) {
        if (!autoFullscreenLandscape || uiState.minimizedSlot != null || isInPipMode) return@LaunchedEffect

        val currentWv = webViewSlots[uiState.activeSlot]
        if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            if (!isAnyFullscreen && (uiState.isWatchPage || uiState.isVideoPlaying) && !uiState.isVerticalVideo && !uiState.userManuallyExitedFullscreen) {
                autoEnteredViaLandscape = true
                enteredFullscreenFromPortrait = false
                currentWv?.triggerPlayerFullscreen()
            }
        } else if (configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            viewModel.setUserManuallyExitedFullscreen(false)
            autoEnteredViaLandscape = false
            enteredFullscreenFromPortrait = false
            if (isAnyFullscreen) {
                customViewCallback?.onCustomViewHidden()
                fullscreenListener.onExitFullscreen()
                currentWv?.exitPlayerFullscreen()
            }
        }
    }

    // Handle deep links, share intents, and launcher app shortcuts
    LaunchedEffect(incomingActionEvent) {
        val ev = incomingActionEvent ?: return@LaunchedEffect
        when (ev) {
            is IncomingActionEvent.OpenUrl -> {
                webViewSlots[uiState.activeSlot]?.let { wv ->
                    dismissMinimizedPlayer()
                    viewModel.onMainFrameRecovered()
                    wv.loadUrl(ev.url)
                }
            }
            is IncomingActionEvent.OpenSearch -> {
                webViewSlots[uiState.activeSlot]?.openYouTubeSearch()
            }
            is IncomingActionEvent.OpenShields -> {
                viewModel.setShieldSheetVisible(true)
            }
        }
    }

    fun performSmartBack(targetWv: YouTubeWebView?, exitAppAtRoot: Boolean) {
        if (targetWv == null) {
            if (exitAppAtRoot) {
                if (uiState.minimizedSlot != null) dismissMinimizedPlayer()
                else (context as? Activity)?.finish()
            }
            return
        }
        targetWv.tryDismissInPageOverlay { dismissed ->
            if (dismissed) {
                viewModel.setCanGoBack(targetWv.canGoBackSkippingBlank())
                return@tryDismissInPageOverlay
            }
            viewModel.onMainFrameRecovered()
            when {
                targetWv.goBackSkippingBlank() -> {
                    viewModel.setCanGoBack(targetWv.canGoBackSkippingBlank())
                }
                !targetWv.isAtRootHome() -> {
                    targetWv.openYouTubeHome()
                }
                uiState.minimizedSlot != null -> {
                    dismissMinimizedPlayer()
                }
                exitAppAtRoot -> {
                    (context as? Activity)?.finish()
                }
            }
        }
    }

    BackHandler(enabled = isMainScreenVisible) {
        val currentWv = webViewSlots[uiState.activeSlot]
        when {
            isAnyFullscreen -> {
                viewModel.setUserManuallyExitedFullscreen(true)
                viewModel.forceExitHtml5Fullscreen()
                enteredFullscreenFromPortrait = false
                autoEnteredViaLandscape = false
                customViewCallback?.onCustomViewHidden()
                fullscreenListener.onExitFullscreen()
                currentWv?.exitPlayerFullscreen()
                currentWv?.setFullscreenExtendedMode(false)
                currentWv?.forceVideoRepaint()
            }
            uiState.showPlaybackOptionsSheet -> viewModel.setPlaybackOptionsSheetVisible(false)
            uiState.showShieldSheet -> viewModel.setShieldSheetVisible(false)
            uiState.isMiniPlayer -> currentWv?.closeMiniPlayer()
            else -> performSmartBack(currentWv, exitAppAtRoot = true)
        }
    }

    val containerBg = if (isAnyFullscreen || isInPipMode) Color.Black else MaterialTheme.colorScheme.background
    val showTopChrome = !isAnyFullscreen && !isInPipMode

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        if (showTopChrome) {
            LuxuryTopBar(
                canGoBack = uiState.canGoBack || uiState.hasOpenOverlay,
                isWatchPage = uiState.isWatchPage,
                isShortsPage = uiState.isShortsPage,
                isMinimized = uiState.minimizedSlot != null,
                isShieldEnabled = isShieldEnabled,
                blockedCount = adsBlockedCount + trackersBlockedCount,
                playbackSpeed = playbackSpeed,
                hasSleepTimer = playbackSnapshot.sleepTimerOption != SleepTimerOption.OFF,
                onBackClick = {
                    performSmartBack(webViewSlots[uiState.activeSlot], exitAppAtRoot = false)
                },
                onHomeClick = {
                    viewModel.onMainFrameRecovered()
                    webViewSlots[uiState.activeSlot]?.openYouTubeHome()
                },
                onSearchClick = {
                    viewModel.onMainFrameRecovered()
                    webViewSlots[uiState.activeSlot]?.openYouTubeSearch()
                },
                onMinimizeClick = { minimizeCurrentVideo() },
                onPipClick = onRequestEnterPip,
                onPlaybackOptionsClick = { viewModel.setPlaybackOptionsSheetVisible(true) },
                onShieldPillClick = { viewModel.setShieldSheetVisible(true) },
                onSettingsClick = onNavigateToSettings
            )
        }

        var contentBoxRootOffset by remember { mutableStateOf(IntOffset.Zero) }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInRoot()
                    val next = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
                    if (contentBoxRootOffset != next) {
                        contentBoxRootOffset = next
                    }
                }
        ) {
            val dragPx = minimizeDragAnim.value.coerceAtLeast(0f)
            val maxDragPx = with(density) { 260.dp.toPx() }.coerceAtLeast(1f)
            val dragFraction = (dragPx / maxDragPx).coerceIn(0f, 1f)
            val miniDismissXPx = with(density) { 96.dp.toPx() }
            val miniDismissYPx = with(density) { 54.dp.toPx() }
            val miniCardAlpha = computeMiniplayerAlpha(miniOffsetX.value, miniOffsetY.value, miniDismissXPx, miniDismissYPx)
            var miniCutoutBaseOffset by remember { mutableStateOf<IntOffset?>(null) }

            val dynamicDockBottomDp = remember(uiState.bottomNavHeightDp, desktopMode) {
                if (desktopMode || uiState.bottomNavHeightDp < 8f) {
                    10.dp
                } else {
                    (uiState.bottomNavHeightDp + 6f).dp
                }
            }

            for (slotIdx in 0..1) {
                val isAllocated = if (slotIdx == 0) uiState.slot0Allocated else uiState.slot1Allocated
                if (isAllocated) {
                    key(slotIdx) {
                        val isForeground = (slotIdx == displayedForegroundSlot)
                        val isInAppMini = (!isForeground && slotIdx == uiState.minimizedSlot && !isInPipMode && !isAnyFullscreen)
                        val slotRole = when {
                            isForeground -> "FG"
                            isInAppMini -> "MINI"
                            else -> "PARKED"
                        }
                        val slotModifier = when {
                            isForeground -> {
                                val baseMod = if (isAnyFullscreen || isInPipMode) {
                                    Modifier.fillMaxSize()
                                } else {
                                    Modifier
                                        .fillMaxSize()
                                        .navigationBarsPadding()
                                        .imePadding()
                                }
                                baseMod
                                    .zIndex(0f)
                                    .graphicsLayer {
                                        if (!isAnyFullscreen && !isInPipMode && dragPx > 0f) {
                                            translationY = dragPx * 0.58f
                                            val s = 1f - 0.14f * dragFraction
                                            scaleX = s
                                            scaleY = s
                                        }
                                    }
                            }
                            isInAppMini -> {
                                val anchorMod = miniCutoutBaseOffset?.let { base ->
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .offset {
                                            IntOffset(
                                                base.x + miniOffsetX.value.roundToInt(),
                                                base.y + miniOffsetY.value.roundToInt()
                                            )
                                        }
                                } ?: Modifier
                                    .align(Alignment.BottomStart)
                                    .navigationBarsPadding()
                                    .padding(start = 10.dp, bottom = dynamicDockBottomDp + 2.5.dp)
                                    .offset { IntOffset(miniOffsetX.value.roundToInt(), miniOffsetY.value.roundToInt()) }

                                anchorMod
                                    .size(width = 128.dp, height = 72.dp)
                                    .clip(RoundedCornerShape(topStart = 13.dp))
                                    .zIndex(3f)
                                    .graphicsLayer { alpha = miniCardAlpha }
                            }
                            else -> {
                                Modifier
                                    .align(Alignment.TopStart)
                                    .size(1.dp)
                                    .zIndex(-1f)
                                    .graphicsLayer { alpha = 0f }
                            }
                        }

                        AndroidView(
                            modifier = slotModifier,
                            factory = { ctx ->
                                val wv = obtainOrCreateWebView(ctx, slotIdx)
                                val isPipTarget = isInPipMode && uiState.minimizedSlot != null && slotIdx == uiState.minimizedSlot
                                if (!isPipTarget && slotRole == "FG") {
                                    wv.isMiniPlayerTouchLocked = false
                                    wv.setInAppMiniPlayer(false)
                                }
                                if (wv.url.isNullOrEmpty() && slotIdx == 0 && uiState.minimizedSlot == null) {
                                    val initialOpen = incomingActionEvent as? IncomingActionEvent.OpenUrl
                                    if (initialOpen != null) {
                                        wv.loadUrl(initialOpen.url)
                                    } else if (incomingActionEvent is IncomingActionEvent.OpenSearch) {
                                        wv.openYouTubeSearch()
                                    } else {
                                        wv.openYouTubeHome()
                                    }
                                }
                                onWebViewAttached(audioWebView ?: wv)
                                wv
                            },
                            update = { webView ->
                                webView.isCustomHapticFeedbackEnabled = hapticFeedbackEnabled
                                webView.isMiniPlayerTouchLocked = !isForeground
                                if (webView.lastVisualRole != slotRole) {
                                    webView.lastVisualRole = slotRole
                                    if (slotRole != "PARKED") {
                                        webView.forceViewportRelayout()
                                    }
                                }
                            }
                        )
                    }
                }
            }

            uiState.webErrorDescription?.let { errDesc ->
                if (!isInPipMode && !isAnyFullscreen) {
                    ConnectionErrorOverlay(
                        errorDescription = errDesc,
                        onRetryClick = {
                            viewModel.onMainFrameRecovered()
                            val retryUrl = uiState.failingErrorUrl
                            val wv = webViewSlots[uiState.activeSlot]
                            if (!retryUrl.isNullOrBlank() && retryUrl != "about:blank") {
                                wv?.loadUrl(retryUrl)
                            } else {
                                wv?.reloadCurrentPage()
                            }
                        },
                        onOpenSettingsClick = onNavigateToSettings,
                        modifier = Modifier
                            .zIndex(7f)
                            .navigationBarsPadding()
                    )
                }
            }

            if (uiState.webProgress in 1..99 && !isInPipMode) {
                LinearProgressIndicator(
                    progress = { uiState.webProgress / 100f },
                    modifier = Modifier
                        .zIndex(1f)
                        .fillMaxWidth()
                        .height(2.dp)
                        .align(Alignment.TopCenter),
                    color = semanticColors.crimson,
                    trackColor = Color.Transparent
                )
            }

            val mSlot = uiState.minimizedSlot
            val miniWebView = if (mSlot != null) webViewSlots[mSlot] else null
            if (mSlot != null && miniWebView != null && !isInPipMode && !isAnyFullscreen) {
                val handleToggleMiniPlayPause: () -> Unit = {
                    val playingNow = uiState.miniplayerState.isPlaying
                    viewModel.onMinimizedPlayingUpdated(!playingNow)
                    if (playingNow) miniWebView.pausePlaybackExplicitly() else miniWebView.playPlaybackExplicitly()
                    miniWebView.performHaptic()
                }
                val handleDismissMini: () -> Unit = {
                    dismissMinimizedPlayer()
                    webViewSlots[uiState.activeSlot]?.performHaptic()
                }

                InAppMiniplayerBar(
                    dragKey = mSlot,
                    offsetX = miniOffsetX,
                    offsetY = miniOffsetY,
                    scope = coroutineScope,
                    title = uiState.miniplayerState.title,
                    author = uiState.miniplayerState.author,
                    isPlaying = uiState.miniplayerState.isPlaying,
                    positionMs = uiState.miniplayerState.positionMs,
                    durationMs = uiState.miniplayerState.durationMs,
                    bottomDockPadding = dynamicDockBottomDp,
                    onCutoutPositioned = { rootBase ->
                        val localBase = IntOffset(
                            rootBase.x - contentBoxRootOffset.x,
                            rootBase.y - contentBoxRootOffset.y
                        )
                        if (miniCutoutBaseOffset != localBase) {
                            miniCutoutBaseOffset = localBase
                        }
                    },
                    onExpand = { expandMinimizedVideo() },
                    onTogglePlayPause = handleToggleMiniPlayPause,
                    onDismiss = handleDismissMini,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(2f)
                )

                InAppMiniplayerThumbnailOverlay(
                    dragKey = mSlot,
                    offsetX = miniOffsetX,
                    offsetY = miniOffsetY,
                    scope = coroutineScope,
                    title = uiState.miniplayerState.title,
                    bottomCutoutPadding = dynamicDockBottomDp + 2.5.dp,
                    onExpand = { expandMinimizedVideo() },
                    onDismiss = handleDismissMini,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .zIndex(4f)
                )
            }

            fullscreenCustomView?.let { customView ->
                AndroidView(
                    modifier = Modifier
                        .zIndex(8f)
                        .fillMaxSize()
                        .background(Color.Black),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            (customView.parent as? ViewGroup)?.removeView(customView)
                            addView(customView)
                        }
                    },
                    update = { frameLayout ->
                        if (customView.parent != frameLayout) {
                            (customView.parent as? ViewGroup)?.removeView(customView)
                            frameLayout.removeAllViews()
                            frameLayout.addView(customView)
                        }
                    }
                )
            }

            if (isAnyFullscreen && !isInPipMode) {
                NativePlayerGestureOverlay(
                    enabled = gestureControlsEnabled,
                    modifier = Modifier.zIndex(8f)
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isAnyFullscreen && !isInPipMode && uiState.showFullscreenPill,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .zIndex(9f)
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
            ) {
                val aspectCd = stringResource(
                    if (fullscreenExtendedMode) R.string.fullscreen_mode_extended_cd
                    else R.string.fullscreen_mode_fit_cd
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .semantics {
                            role = Role.Button
                            contentDescription = aspectCd
                        }
                        .clickable {
                            lastFullscreenPillInteraction = System.currentTimeMillis()
                            val newMode = !fullscreenExtendedMode
                            onToggleFullscreenExtendedMode(newMode)
                            webViewSlots[uiState.activeSlot]?.setFullscreenExtendedMode(newMode)
                            webViewSlots[uiState.activeSlot]?.performHaptic()
                        }
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xD90E0E12),
                        border = BorderStroke(
                            0.8.dp,
                            if (fullscreenExtendedMode) semanticColors.shieldGreen.copy(alpha = 0.55f)
                            else Color.White.copy(alpha = 0.22f)
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = if (fullscreenExtendedMode) Icons.Default.ZoomOutMap else Icons.Default.AspectRatio,
                                contentDescription = null,
                                tint = if (fullscreenExtendedMode) semanticColors.shieldGreen else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (fullscreenExtendedMode) R.string.fullscreen_mode_extended
                                    else R.string.fullscreen_mode_fit
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            if (uiState.showPlaybackOptionsSheet && !isInPipMode) {
                PlaybackOptionsSheet(
                    currentSpeed = playbackSpeed,
                    currentSleepOption = playbackSnapshot.sleepTimerOption,
                    isFullscreenExtended = fullscreenExtendedMode,
                    onSelectSpeed = onSelectPlaybackSpeed,
                    onSelectSleepTimer = viewModel::selectSleepTimer,
                    onToggleExtendedMode = {
                        val next = !fullscreenExtendedMode
                        onToggleFullscreenExtendedMode(next)
                        webViewSlots[uiState.activeSlot]?.setFullscreenExtendedMode(next)
                    },
                    onEnterPip = onRequestEnterPip,
                    onDismiss = { viewModel.setPlaybackOptionsSheetVisible(false) }
                )
            }

            if (uiState.showShieldSheet && !isInPipMode) {
                val requestsCheckedCount by viewModel.requestsEvaluatedCount.collectAsStateWithLifecycle()
                val recentBlockedRequests by viewModel.recentBlockedRequests.collectAsStateWithLifecycle()
                ShieldDetailsSheet(
                    sheetState = sheetState,
                    isShieldEnabled = isShieldEnabled,
                    onToggleShield = onToggleShield,
                    adsBlockedCount = adsBlockedCount,
                    trackersBlockedCount = trackersBlockedCount,
                    requestsEvaluatedCount = requestsCheckedCount,
                    sponsorsSkippedCount = sponsorsSkippedCount,
                    sponsorSecondsSaved = sponsorSecondsSaved,
                    recentBlockedRequests = recentBlockedRequests,
                    filterLists = filterListStatuses,
                    isUpdatingFilters = uiState.isUpdatingFilters,
                    onUpdateFiltersClick = viewModel::updateFiltersOnline,
                    onRefreshPageClick = {
                        viewModel.setShieldSheetVisible(false)
                        viewModel.onMainFrameRecovered()
                        webViewSlots[uiState.activeSlot]?.reloadCurrentPage()
                    },
                    onShareClick = {
                        viewModel.setShieldSheetVisible(false)
                        val currentUrl = audioWebView?.url?.takeIf { !it.isNullOrBlank() && it != "about:blank" }
                            ?: defaultHomeUrl()
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, currentUrl)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.share_video_chooser)))
                    },
                    onOpenSettingsClick = {
                        viewModel.setShieldSheetVisible(false)
                        onNavigateToSettings()
                    },
                    onDismissRequest = { viewModel.setShieldSheetVisible(false) }
                )
            }
        }
    }
}
