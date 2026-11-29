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
import androidx.compose.runtime.mutableIntStateOf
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
import com.af.youtube.download.DownloadFormatSelector
import com.af.youtube.playback.SleepTimerOption
import com.af.youtube.ui.components.ConnectionErrorOverlay
import com.af.youtube.ui.components.DownloadSheet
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
import com.af.youtube.webview.findActivity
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
    onConsumeIncomingAction: (Long) -> Unit = {},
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
    onEnsureStoragePermission: (onGranted: () -> Unit) -> Unit = { it() },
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
    val downloadTasks by viewModel.downloadTasks.collectAsStateWithLifecycle()
    val probeUiState by viewModel.probeUiState.collectAsStateWithLifecycle()
    val activeDownloadCount = remember(downloadTasks) { downloadTasks.count { it.status.isActive } }

    var fullscreenCustomView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val webViewSlots = remember { arrayOfNulls<YouTubeWebView>(2) }
    val slotGenerations = remember { mutableStateMapOf<Int, Int>() }
    val pendingRecoveryUrlBySlot = remember { mutableStateMapOf<Int, String>() }
    val lastBrowseUrlBySlot = remember { mutableStateMapOf<Int, String>() }
    val minimizeDragAnim = remember { Animatable(0f) }
    val miniOffsetX = remember { Animatable(0f) }
    val miniOffsetY = remember { Animatable(0f) }

    val isAnyFullscreen = fullscreenCustomView != null || uiState.isHtml5Fullscreen
    var enteredFullscreenFromPortrait by remember { mutableStateOf(false) }
    var autoEnteredViaLandscape by remember { mutableStateOf(false) }
    var restoringPortraitAfterFsExit by remember { mutableStateOf(false) }
    var lastForcedFsExitMs by remember { mutableLongStateOf(0L) }
    var lastTrackedMediaKey by remember { mutableStateOf("") }
    var lastFullscreenPillInteraction by remember { mutableLongStateOf(0L) }
    var lastHandledActionNonce by remember { mutableLongStateOf(-1L) }

    var gestureHudIsBrightness by remember { mutableStateOf(true) }
    var gestureHudPercent by remember { mutableIntStateOf(0) }
    var gestureHudNonce by remember { mutableIntStateOf(0) }

    val activeSlotLatest = rememberUpdatedState(uiState.activeSlot)
    val minimizedSlotLatest = rememberUpdatedState(uiState.minimizedSlot)
    val isHtml5FsLatest = rememberUpdatedState(uiState.isHtml5Fullscreen)
    val customViewLatest = rememberUpdatedState(fullscreenCustomView)
    val autoLandscapeLatest = rememberUpdatedState(autoEnteredViaLandscape)
    val isAnyFullscreenLatest = rememberUpdatedState(isAnyFullscreen)
    val isInPipModeLatest = rememberUpdatedState(isInPipMode)
    val gestureControlsLatest = rememberUpdatedState(gestureControlsEnabled)
    val hasOpenOverlayLatest = rememberUpdatedState(uiState.hasOpenOverlay)
    val desktopModeLatest = rememberUpdatedState(desktopMode)
    val isWatchPageLatest = rememberUpdatedState(uiState.isWatchPage)
    val isShortsPageLatest = rememberUpdatedState(uiState.isShortsPage)
    val fullscreenExtendedLatest = rememberUpdatedState(fullscreenExtendedMode)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun defaultHomeUrl(): String =
        if (desktopModeLatest.value) YouTubeWebView.YOUTUBE_DESKTOP_URL else YouTubeWebView.YOUTUBE_MOBILE_URL

    fun audioOwnerSlot(): Int {
        val state = viewModel.uiState.value
        return state.minimizedSlot ?: state.activeSlot
    }

    fun restoreWindowBrightness() {
        context.findActivity()?.window?.let { win ->
            val lp = win.attributes
            if (lp.screenBrightness >= 0f) {
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = lp
            }
        }
    }

    fun pulseResumePlayback() {
        val state = viewModel.uiState.value
        val snap = viewModel.playbackSnapshot.value
        val audioView = webViewSlots[audioOwnerSlot()]
        if (state.isVideoPlaying || snap.isPlaying) {
            audioView?.resumePlayback()
        }
    }

    fun dismissMinimizedPlayer() {
        val state = viewModel.uiState.value
        val mSlot = state.minimizedSlot ?: return
        webViewSlots[mSlot]?.parkAndSilence()
        viewModel.dismissMinimizedPlayer()
        webViewSlots[state.activeSlot]?.let(onWebViewAttached)
        coroutineScope.launch {
            miniOffsetX.snapTo(0f)
            miniOffsetY.snapTo(0f)
        }
        onPlaybackStateChanged(false, false)
        onMediaInactive()
    }

    fun exitAllFullscreen(targetWv: YouTubeWebView? = webViewSlots[viewModel.uiState.value.activeSlot]) {
        val wasPortraitInitiated = enteredFullscreenFromPortrait && !autoEnteredViaLandscape
        lastForcedFsExitMs = android.os.SystemClock.uptimeMillis()
        viewModel.forceExitHtml5Fullscreen()
        enteredFullscreenFromPortrait = false
        autoEnteredViaLandscape = false
        if (wasPortraitInitiated && context.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) {
            restoringPortraitAfterFsExit = true
        }
        restoreWindowBrightness()
        targetWv?.forceHideCustomView()
        customViewCallback?.onCustomViewHidden()
        fullscreenCustomView?.let { v -> (v.parent as? ViewGroup)?.removeView(v) }
        fullscreenCustomView = null
        customViewCallback = null
        targetWv?.exitPlayerFullscreen()
        targetWv?.setFullscreenExtendedMode(false)
        targetWv?.forceVideoRepaint()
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
                restoringPortraitAfterFsExit = false
                webViewSlots[activeSlotLatest.value]?.setFullscreenExtendedMode(fullscreenExtendedLatest.value)
                pulseResumePlayback()
            }

            override fun onExitFullscreen() {
                fullscreenCustomView?.let { v -> (v.parent as? ViewGroup)?.removeView(v) }
                fullscreenCustomView = null
                customViewCallback = null
                if (!isHtml5FsLatest.value) {
                    enteredFullscreenFromPortrait = false
                    autoEnteredViaLandscape = false
                    restoreWindowBrightness()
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
                        val recentlyForcedExit = (android.os.SystemClock.uptimeMillis() - lastForcedFsExitMs) < 350L
                        val effectiveFullscreen = isFullscreen && !recentlyForcedExit
                        if ((isWatchPage || isShortsPage) && minimizedSlotLatest.value != null) {
                            dismissMinimizedPlayer()
                        }
                        if (effectiveFullscreen && !isHtml5FsLatest.value && customViewLatest.value == null && !autoLandscapeLatest.value) {
                            val currentOrient = context.resources.configuration.orientation
                            enteredFullscreenFromPortrait = (currentOrient == Configuration.ORIENTATION_PORTRAIT)
                            restoringPortraitAfterFsExit = false
                        }
                        if (!effectiveFullscreen) {
                            autoEnteredViaLandscape = false
                            if (customViewLatest.value == null) {
                                enteredFullscreenFromPortrait = false
                            }
                        }
                        viewModel.onLayoutStateChanged(
                            isMiniPlayer = isMiniPlayer,
                            isFullscreen = effectiveFullscreen,
                            isPlaying = isPlaying,
                            isWatchPage = isWatchPage,
                            isVertical = isVerticalVideo,
                            isShortsPage = isShortsPage,
                            hasOpenOverlay = hasOpenOverlay
                        )
                    }

                    if (slotIndex == audioOwnerSlot()) {
                        webViewSlots[slotIndex]?.keepBackgroundAudioAlive = isPlaying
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
                    if (slotIndex == audioOwnerSlot()) {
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
                    val mediaKey = if (isMediaUrl) {
                        val parsed = runCatching { android.net.Uri.parse(updatedUrl) }.getOrNull()
                        parsed?.getQueryParameter("v")?.takeIf { it.isNotBlank() } ?: parsed?.path.orEmpty()
                    } else ""
                    if (mediaKey != lastTrackedMediaKey) {
                        lastTrackedMediaKey = mediaKey
                        viewModel.setUserManuallyExitedFullscreen(false)
                    }
                    val wv = webViewSlots[slotIndex]
                    viewModel.setUrlNavigationState(
                        canGoBack = wv?.canGoBackSkippingBlank() == true,
                        isAtRootHome = wv?.isAtRootHome() == true
                    )
                }
            },
            onMainFrameErrorListener = { errorCode, description, failingUrl ->
                if (slotIndex == activeSlotLatest.value) {
                    if (isAnyFullscreenLatest.value) {
                        exitAllFullscreen(webViewSlots[slotIndex])
                    }
                    viewModel.onMainFrameError(errorCode, description, failingUrl)
                }
            },
            onMainFrameRecoveredListener = {
                if (slotIndex == activeSlotLatest.value) {
                    viewModel.onMainFrameRecovered()
                }
            },
            onFullscreenGestureUpdateListener = { isBrightness, percent ->
                if (slotIndex == activeSlotLatest.value) {
                    gestureHudIsBrightness = isBrightness
                    gestureHudPercent = percent
                    gestureHudNonce++
                }
            },
            onRenderProcessGoneListener = { crashedWv ->
                val idx = webViewSlots.indexOf(crashedWv)
                if (idx in 0..1) {
                    val recoverUrl = crashedWv.url?.takeIf { it.startsWith("http") }
                        ?: lastBrowseUrlBySlot[idx]
                    if (!recoverUrl.isNullOrBlank()) {
                        pendingRecoveryUrlBySlot[idx] = recoverUrl
                    }
                    crashedWv.layoutStateListener = null
                    crashedWv.mediaSessionListener = null
                    crashedWv.onRenderProcessGoneListener = null
                    (crashedWv.parent as? ViewGroup)?.removeView(crashedWv)
                    crashedWv.destroy()
                    webViewSlots[idx] = null
                    if (viewModel.uiState.value.minimizedSlot == idx) {
                        viewModel.dismissMinimizedPlayer()
                        onPlaybackStateChanged(false, false)
                        onMediaInactive()
                    }
                    if (viewModel.uiState.value.activeSlot == idx) {
                        fullscreenCustomView?.let { v -> (v.parent as? ViewGroup)?.removeView(v) }
                        fullscreenCustomView = null
                        customViewCallback = null
                        viewModel.forceExitHtml5Fullscreen()
                    }
                    slotGenerations[idx] = (slotGenerations[idx] ?: 0) + 1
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
        val state = viewModel.uiState.value
        if (isAnyFullscreenLatest.value || isInPipModeLatest.value || state.isShortsPage || !state.isWatchPage || state.hasOpenOverlay) return
        if (state.minimizedSlot != null) return

        val currentSlot = state.activeSlot
        val miniWv = webViewSlots[currentSlot] ?: return
        val nextBrowseSlot = if (currentSlot == 0) 1 else 0
        val browseUrl = lastBrowseUrlBySlot[currentSlot]?.takeIf { it.isNotBlank() } ?: defaultHomeUrl()

        val browseWv = obtainOrCreateWebView(context, nextBrowseSlot).apply {
            isSwipeMinimizeEligible = false
            isFullscreenEdgeGestureEligible = false
            isMiniPlayerTouchLocked = false
            setInAppMiniPlayer(false)
            setDesktopMode(desktopModeLatest.value)
        }
        val currentBrowseUrl = browseWv.url.orEmpty()
        if (currentBrowseUrl.isEmpty() ||
            currentBrowseUrl == "about:blank" ||
            currentBrowseUrl.contains("/watch") ||
            currentBrowseUrl.contains("/shorts")
        ) {
            browseWv.loadUrl(browseUrl)
        }

        miniWv.isSwipeMinimizeEligible = false
        miniWv.isFullscreenEdgeGestureEligible = false
        miniWv.keepBackgroundAudioAlive = state.isVideoPlaying || viewModel.playbackSnapshot.value.isPlaying
        miniWv.setInAppMiniPlayer(true)
        miniWv.isMiniPlayerTouchLocked = true
        miniWv.performHaptic()

        viewModel.minimizeVideo(currentSlot, nextBrowseSlot)
        onWebViewAttached(miniWv)
        coroutineScope.launch {
            miniOffsetX.snapTo(0f)
            miniOffsetY.snapTo(with(density) { 28.dp.toPx() })
            miniOffsetY.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
        }
    }

    fun expandMinimizedVideo() {
        val state = viewModel.uiState.value
        val mSlot = state.minimizedSlot ?: return
        val miniWv = webViewSlots[mSlot] ?: return
        val prevBrowseSlot = state.activeSlot

        webViewSlots[prevBrowseSlot]?.let { parked ->
            parked.isSwipeMinimizeEligible = false
            parked.isFullscreenEdgeGestureEligible = false
            parked.parkAndSilence()
        }
        miniWv.isMiniPlayerTouchLocked = false
        miniWv.setInAppMiniPlayer(false)
        miniWv.performHaptic()

        viewModel.expandVideo()
        onWebViewAttached(miniWv)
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
        viewModel.setUrlNavigationState(
            canGoBack = foregroundWebView?.canGoBackSkippingBlank() == true,
            isAtRootHome = foregroundWebView?.isAtRootHome() == true
        )
    }

    LaunchedEffect(
        uiState.activeSlot,
        uiState.minimizedSlot,
        uiState.isWatchPage,
        uiState.isShortsPage,
        uiState.hasOpenOverlay,
        isAnyFullscreen,
        isInPipMode,
        gestureControlsEnabled,
        uiState.webErrorDescription
    ) {
        val eligible = (uiState.minimizedSlot == null) &&
            uiState.isWatchPage &&
            !uiState.isShortsPage &&
            !isAnyFullscreen &&
            !isInPipMode &&
            !uiState.hasOpenOverlay &&
            (uiState.webErrorDescription == null)
        val edgeEligible = isAnyFullscreen && !isInPipMode && gestureControlsEnabled && !uiState.hasOpenOverlay
        webViewSlots[uiState.activeSlot]?.let { activeWv ->
            activeWv.isSwipeMinimizeEligible = eligible
            activeWv.isFullscreenEdgeGestureEligible = edgeEligible
        }
        val otherSlot = if (uiState.activeSlot == 0) 1 else 0
        webViewSlots[otherSlot]?.let { otherWv ->
            otherWv.isSwipeMinimizeEligible = false
            otherWv.isFullscreenEdgeGestureEligible = false
        }
    }

    LaunchedEffect(isInPipMode, audioWebView) {
        if (isInPipMode) {
            restoreWindowBrightness()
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
                isAnyFullscreenLatest.value &&
                !uiState.isVerticalVideo &&
                !enteredFullscreenFromPortrait
            ) {
                exitAllFullscreen(webViewSlots[uiState.activeSlot])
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
            restoreWindowBrightness()
            gestureHudNonce = 0
            webViewSlots[uiState.activeSlot]?.forceVideoRepaint()
        }
    }

    LaunchedEffect(isShieldEnabled) { webViewSlots.forEach { it?.setShieldsEnabled(isShieldEnabled) } }
    LaunchedEffect(isCosmeticEnabled) { webViewSlots.forEach { it?.setCosmeticFilterEnabled(isCosmeticEnabled) } }
    LaunchedEffect(sponsorBlockEnabled) { webViewSlots.forEach { it?.updateSponsorBlockEnabled(sponsorBlockEnabled) } }
    LaunchedEffect(hapticFeedbackEnabled) { webViewSlots.forEach { it?.isCustomHapticFeedbackEnabled = hapticFeedbackEnabled } }
    LaunchedEffect(desktopMode) { webViewSlots.forEach { it?.setDesktopMode(desktopMode) } }
    LaunchedEffect(themeMode, isDarkAppearance) { webViewSlots.forEach { it?.setThemeMode(themeMode, isDarkAppearance) } }
    LaunchedEffect(videoQuality) { webViewSlots.forEach { it?.setVideoQuality(videoQuality.qualityCode) } }
    LaunchedEffect(playbackSpeed) { webViewSlots.forEach { it?.setPlaybackSpeed(playbackSpeed) } }

    DisposableEffect(Unit) {
        onDispose {
            restoreWindowBrightness()
            for (i in 0..1) {
                webViewSlots[i]?.let { wv ->
                    wv.layoutStateListener = null
                    wv.mediaSessionListener = null
                    wv.onRenderProcessGoneListener = null
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.destroy()
                }
                webViewSlots[i] = null
            }
        }
    }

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

    DisposableEffect(isAnyFullscreen, uiState.isVerticalVideo, isDarkAppearance, enteredFullscreenFromPortrait, autoEnteredViaLandscape, isInPipMode, restoringPortraitAfterFsExit) {
        val activity = context.findActivity()
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }

        if (isAnyFullscreen && !isInPipMode) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (!uiState.isVerticalVideo && enteredFullscreenFromPortrait && !autoEnteredViaLandscape) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            insetsController?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            restoreWindowBrightness()
            activity?.requestedOrientation = if (restoringPortraitAfterFsExit) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            insetsController?.isAppearanceLightStatusBars = !isDarkAppearance
            insetsController?.isAppearanceLightNavigationBars = !isDarkAppearance
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }

        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            restoreWindowBrightness()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            insetsController?.isAppearanceLightStatusBars = !isDarkAppearance
            insetsController?.isAppearanceLightNavigationBars = !isDarkAppearance
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(restoringPortraitAfterFsExit, configuration.orientation) {
        if (!restoringPortraitAfterFsExit) return@LaunchedEffect
        if (configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            restoringPortraitAfterFsExit = false
            viewModel.setUserManuallyExitedFullscreen(false)
        } else {
            delay(700)
            restoringPortraitAfterFsExit = false
            viewModel.setUserManuallyExitedFullscreen(false)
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
            if (isAnyFullscreen && !uiState.isVerticalVideo && !enteredFullscreenFromPortrait) {
                exitAllFullscreen(currentWv)
            }
        }
    }

    // Handle deep links, share intents, and launcher app shortcuts
    LaunchedEffect(incomingActionEvent) {
        val ev = incomingActionEvent ?: return@LaunchedEffect
        if (ev.nonce == lastHandledActionNonce) return@LaunchedEffect
        lastHandledActionNonce = ev.nonce
        when (ev) {
            is IncomingActionEvent.OpenUrl -> {
                viewModel.setShieldSheetVisible(false)
                viewModel.setPlaybackOptionsSheetVisible(false)
                if (isAnyFullscreenLatest.value) {
                    exitAllFullscreen(webViewSlots[uiState.activeSlot])
                }
                dismissMinimizedPlayer()
                viewModel.onMainFrameRecovered()
                webViewSlots[viewModel.uiState.value.activeSlot]?.loadUrl(ev.url)
            }
            is IncomingActionEvent.OpenSearch -> {
                viewModel.setShieldSheetVisible(false)
                viewModel.setPlaybackOptionsSheetVisible(false)
                if (isAnyFullscreenLatest.value) {
                    exitAllFullscreen(webViewSlots[uiState.activeSlot])
                }
                webViewSlots[viewModel.uiState.value.activeSlot]?.openYouTubeSearch()
            }
            is IncomingActionEvent.OpenShields -> {
                viewModel.setPlaybackOptionsSheetVisible(false)
                if (isAnyFullscreenLatest.value) {
                    exitAllFullscreen(webViewSlots[uiState.activeSlot])
                }
                viewModel.setShieldSheetVisible(true)
            }
        }
        onConsumeIncomingAction(ev.nonce)
    }

    fun performSmartBack(targetWv: YouTubeWebView?, exitAppAtRoot: Boolean) {
        if (targetWv == null) {
            if (exitAppAtRoot) {
                if (uiState.minimizedSlot != null) dismissMinimizedPlayer()
                else context.findActivity()?.finish()
            }
            return
        }
        targetWv.tryDismissInPageOverlay { dismissed ->
            if (dismissed) {
                viewModel.setUrlNavigationState(
                    canGoBack = targetWv.canGoBackSkippingBlank(),
                    isAtRootHome = targetWv.isAtRootHome()
                )
                return@tryDismissInPageOverlay
            }
            viewModel.onMainFrameRecovered()
            when {
                targetWv.goBackSkippingBlank() -> {
                    viewModel.setUrlNavigationState(
                        canGoBack = targetWv.canGoBackSkippingBlank(),
                        isAtRootHome = targetWv.isAtRootHome()
                    )
                }
                !targetWv.isAtRootHome() -> {
                    targetWv.openYouTubeHome(clearHistoryOnLoad = true)
                    viewModel.setUrlNavigationState(canGoBack = false, isAtRootHome = true)
                }
                uiState.minimizedSlot != null -> {
                    dismissMinimizedPlayer()
                }
                exitAppAtRoot -> {
                    context.findActivity()?.finish()
                }
            }
        }
    }

    val interceptBack = isMainScreenVisible && !isInPipMode && (
        isAnyFullscreen ||
            uiState.showDownloadSheet ||
            uiState.showPlaybackOptionsSheet ||
            uiState.showShieldSheet ||
            uiState.isMiniPlayer ||
            uiState.hasOpenOverlay ||
            uiState.canGoBack ||
            !uiState.isAtRootHome ||
            uiState.minimizedSlot != null
        )

    BackHandler(enabled = interceptBack) {
        val currentWv = webViewSlots[uiState.activeSlot]
        when {
            isAnyFullscreen -> {
                if (currentWv != null && uiState.hasOpenOverlay) {
                    currentWv.tryDismissInPageOverlay { dismissed ->
                        if (!dismissed) {
                            viewModel.setUserManuallyExitedFullscreen(true)
                            exitAllFullscreen(currentWv)
                        }
                    }
                } else {
                    viewModel.setUserManuallyExitedFullscreen(true)
                    exitAllFullscreen(currentWv)
                }
            }
            uiState.showDownloadSheet -> viewModel.closeDownloadSheet()
            uiState.showPlaybackOptionsSheet -> viewModel.setPlaybackOptionsSheetVisible(false)
            uiState.showShieldSheet -> viewModel.setShieldSheetVisible(false)
            uiState.isMiniPlayer -> currentWv?.closeMiniPlayer()
            else -> performSmartBack(currentWv, exitAppAtRoot = true)
        }
    }

    fun openCurrentDownloadSheet() {
        val fgWv = webViewSlots[uiState.activeSlot]
        val candidateUrl = fgWv?.url?.takeIf { DownloadFormatSelector.isDownloadableYouTubePage(it) }
            ?: playbackSnapshot.videoUrl.takeIf { DownloadFormatSelector.isDownloadableYouTubePage(it) }
        val candidateTitle = playbackSnapshot.title.ifBlank { fgWv?.title.orEmpty() }
        viewModel.openDownloadSheet(
            mediaUrl = candidateUrl,
            fallbackTitle = candidateTitle,
            fallbackAuthor = playbackSnapshot.author
        )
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
                canGoBack = uiState.canGoBack || uiState.hasOpenOverlay || !uiState.isAtRootHome,
                isWatchPage = uiState.isWatchPage,
                isShortsPage = uiState.isShortsPage,
                isMinimized = uiState.minimizedSlot != null,
                isShieldEnabled = isShieldEnabled,
                blockedCount = adsBlockedCount + trackersBlockedCount,
                playbackSpeed = playbackSpeed,
                hasSleepTimer = playbackSnapshot.sleepTimerOption != SleepTimerOption.OFF,
                activeDownloadCount = activeDownloadCount,
                onBackClick = {
                    performSmartBack(webViewSlots[uiState.activeSlot], exitAppAtRoot = false)
                },
                onHomeClick = {
                    viewModel.onMainFrameRecovered()
                    webViewSlots[uiState.activeSlot]?.openYouTubeHome(clearHistoryOnLoad = true)
                    viewModel.setUrlNavigationState(canGoBack = false, isAtRootHome = true)
                },
                onSearchClick = {
                    viewModel.onMainFrameRecovered()
                    webViewSlots[uiState.activeSlot]?.openYouTubeSearch()
                },
                onMinimizeClick = { minimizeCurrentVideo() },
                onDownloadClick = { openCurrentDownloadSheet() },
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
                    val slotGen = slotGenerations[slotIdx] ?: 0
                    key(slotIdx, slotGen) {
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
                                val recoverUrl = pendingRecoveryUrlBySlot.remove(slotIdx)
                                if (!recoverUrl.isNullOrBlank()) {
                                    wv.loadUrl(recoverUrl)
                                } else if (wv.url.isNullOrEmpty() && slotIdx == 0 && uiState.minimizedSlot == null) {
                                    val ev = incomingActionEvent
                                    if (ev != null) {
                                        lastHandledActionNonce = ev.nonce
                                        when (ev) {
                                            is IncomingActionEvent.OpenUrl -> wv.loadUrl(ev.url)
                                            is IncomingActionEvent.OpenSearch -> wv.openYouTubeSearch()
                                            is IncomingActionEvent.OpenShields -> {
                                                wv.openYouTubeHome()
                                                viewModel.setShieldSheetVisible(true)
                                            }
                                        }
                                        onConsumeIncomingAction(ev.nonce)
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
                if (!isInPipMode) {
                    ConnectionErrorOverlay(
                        errorDescription = errDesc,
                        onRetryClick = {
                            val retryUrl = uiState.failingErrorUrl
                            viewModel.onMainFrameRecovered()
                            val wv = webViewSlots[uiState.activeSlot]
                            if (!retryUrl.isNullOrBlank() && retryUrl != "about:blank") {
                                wv?.loadUrl(retryUrl)
                            } else {
                                wv?.reloadCurrentPage()
                            }
                        },
                        onOpenSettingsClick = onNavigateToSettings,
                        modifier = Modifier
                            .zIndex(9.5f)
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
                    val playingNow = playbackSnapshot.isPlaying
                    viewModel.setMinimizedPlayingOptimistic(!playingNow)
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
                    title = playbackSnapshot.title,
                    author = playbackSnapshot.author,
                    isPlaying = playbackSnapshot.isPlaying,
                    positionMs = playbackSnapshot.positionMs,
                    durationMs = playbackSnapshot.durationMs,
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
                    title = playbackSnapshot.title,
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
                        object : FrameLayout(ctx) {
                            private val edgeHelper = com.af.youtube.webview.FullscreenEdgeGestureHelper(
                                hostView = this,
                                isEnabled = {
                                    gestureControlsLatest.value && !isInPipModeLatest.value && !hasOpenOverlayLatest.value
                                },
                                onHapticTick = {
                                    webViewSlots[activeSlotLatest.value]?.performHaptic()
                                },
                                onGestureUpdate = { isBrightness, percent ->
                                    gestureHudIsBrightness = isBrightness
                                    gestureHudPercent = percent
                                    gestureHudNonce++
                                }
                            )

                            override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
                                return edgeHelper.dispatchTouchEvent(ev) { forwarded ->
                                    super.dispatchTouchEvent(forwarded)
                                }
                            }
                        }.apply {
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
                    visible = gestureControlsEnabled && gestureHudNonce > 0,
                    isBrightness = gestureHudIsBrightness,
                    percent = gestureHudPercent,
                    triggerNonce = gestureHudNonce,
                    modifier = Modifier.zIndex(8.5f)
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
                    onOpenDownload = { openCurrentDownloadSheet() },
                    onDismiss = { viewModel.setPlaybackOptionsSheetVisible(false) }
                )
            }

            if (uiState.showDownloadSheet && !isInPipMode) {
                DownloadSheet(
                    canPickMediaFromCurrentPage = uiState.downloadTargetUrl != null,
                    targetTitle = uiState.downloadTargetTitle,
                    targetAuthor = uiState.downloadTargetAuthor,
                    probeState = probeUiState,
                    tasks = downloadTasks,
                    engineVersion = viewModel.getExtractorEngineVersion(),
                    isUpdatingEngine = uiState.isUpdatingEngine,
                    engineUpdateMessage = uiState.engineUpdateMessage,
                    onRetryProbe = viewModel::retryProbe,
                    onSelectVideoQuality = { height, qualityLabel ->
                        onEnsureStoragePermission {
                            viewModel.enqueueVideoDownload(height, qualityLabel)
                        }
                    },
                    onSelectAudioPreset = { preset ->
                        onEnsureStoragePermission {
                            viewModel.enqueueAudioMp3Download(preset)
                        }
                    },
                    onCancelTask = viewModel::cancelDownload,
                    onRetryTask = { task ->
                        onEnsureStoragePermission {
                            viewModel.retryDownload(task)
                        }
                    },
                    onOpenTask = { task ->
                        viewModel.openDownloadedMedia(context, task)
                    },
                    onDeleteTask = viewModel::removeDownloadHistory,
                    onClearCompleted = viewModel::clearCompletedDownloads,
                    onUpdateEngine = viewModel::updateExtractorEngine,
                    onDismiss = viewModel::closeDownloadSheet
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
                    filterUpdateMessage = uiState.filterUpdateMessage,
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
