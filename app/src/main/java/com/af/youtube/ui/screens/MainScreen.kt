package com.af.youtube.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.af.youtube.IncomingUrlEvent
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.filter.FilterListManager
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import com.af.youtube.data.AppThemeMode
import com.af.youtube.data.UserPreferencesRepository
import com.af.youtube.data.VideoQualityPreference
import com.af.youtube.ui.components.ConnectionErrorOverlay
import com.af.youtube.ui.components.InAppMiniplayerBar
import com.af.youtube.ui.components.InAppMiniplayerThumbnailOverlay
import com.af.youtube.ui.components.ShieldDetailsSheet
import com.af.youtube.ui.components.SubtleShieldPill
import com.af.youtube.ui.components.computeMiniplayerAlpha
import com.af.youtube.ui.theme.AccentCrimson
import com.af.youtube.ui.theme.ShieldEmerald
import com.af.youtube.ui.viewmodel.MainViewModel
import com.af.youtube.ui.viewmodel.MainViewModelFactory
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
    filterManager: FilterListManager,
    statsRepository: AdBlockStatsRepository,
    userPreferences: UserPreferencesRepository,
    viewModel: MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = MainViewModelFactory(filterManager, statsRepository)
    ),
    themeMode: AppThemeMode = AppThemeMode.OLED_DARK,
    isDarkAppearance: Boolean = true,
    videoQuality: VideoQualityPreference = VideoQualityPreference.HIGHRES,
    autoFullscreenLandscape: Boolean = true,
    desktopMode: Boolean = false,
    targetUrlEvent: IncomingUrlEvent? = null,
    isInPipMode: Boolean = false,
    fullscreenExtendedMode: Boolean = false,
    onToggleFullscreenExtendedMode: (Boolean) -> Unit = {},
    sponsorBlockEnabled: Boolean = true,
    hapticFeedbackEnabled: Boolean = true,
    onPlaybackStateChanged: (isPlaying: Boolean, isVertical: Boolean) -> Unit = { _, _ -> },
    onMediaStateChanged: (title: String, author: String, isPlaying: Boolean, positionMs: Long, durationMs: Long) -> Unit = { _, _, _, _, _ -> },
    onMediaInactive: () -> Unit = {},
    onWebViewAttached: (YouTubeWebView) -> Unit = {},
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current

    val isShieldEnabled by engine.isEnabledFlow.collectAsState()
    val isCosmeticEnabled by engine.isCosmeticEnabledFlow.collectAsState()
    val adsBlockedCount by viewModel.adsBlockedCount.collectAsState()
    val trackersBlockedCount by viewModel.trackersBlockedCount.collectAsState()
    val sponsorsSkippedCount by viewModel.sponsorsSkippedCount.collectAsState()
    val filterListStatuses by viewModel.filterListStatuses.collectAsState()

    var isUpdatingFilters by remember { mutableStateOf(false) }
    var showShieldSheet by remember { mutableStateOf(false) }
    var webProgress by remember { mutableIntStateOf(0) }
    var isInitialLoading by remember { mutableStateOf(true) }

    // Main-Frame Connection Error State
    var webErrorDescription by remember { mutableStateOf<String?>(null) }
    var failingErrorUrl by remember { mutableStateOf<String?>(null) }

    // HTML5 Fullscreen Video State
    var fullscreenCustomView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    // Dual-Slot Player & Zero-Reparenting In-App Miniplayer State
    val webViewSlots = remember { arrayOfNulls<YouTubeWebView>(2) }
    var slot0Allocated by remember { mutableStateOf(true) }
    var slot1Allocated by remember { mutableStateOf(false) }
    var activeSlot by remember { mutableIntStateOf(0) }
    var minimizedSlot by remember { mutableStateOf<Int?>(null) }
    val lastBrowseUrlBySlot = remember { mutableStateMapOf<Int, String>() }
    val activeSlotLatest = rememberUpdatedState(activeSlot)
    val minimizedSlotLatest = rememberUpdatedState(minimizedSlot)
    val minimizeDragAnim = remember { Animatable(0f) }
    val miniOffsetX = remember { Animatable(0f) }
    val miniOffsetY = remember { Animatable(0f) }

    // Tracked Miniplayer Bar Metadata
    var miniTitle by remember { mutableStateOf("") }
    var miniAuthor by remember { mutableStateOf("") }
    var miniIsPlaying by remember { mutableStateOf(false) }
    var miniPositionMs by remember { mutableLongStateOf(0L) }
    var miniDurationMs by remember { mutableLongStateOf(0L) }

    // Player Layout State (Foreground Slot)
    var isMiniPlayer by remember { mutableStateOf(false) }
    var isHtml5Fullscreen by remember { mutableStateOf(false) }
    var isVideoPlaying by remember { mutableStateOf(false) }
    var isWatchPage by remember { mutableStateOf(false) }
    var isVerticalVideo by remember { mutableStateOf(false) }
    var isShortsPage by remember { mutableStateOf(false) }

    val isAnyFullscreen = fullscreenCustomView != null || isHtml5Fullscreen
    var enteredFullscreenFromPortrait by remember { mutableStateOf(false) }
    var autoEnteredViaLandscape by remember { mutableStateOf(false) }
    val isHtml5FsLatest = rememberUpdatedState(isHtml5Fullscreen)
    val customViewLatest = rememberUpdatedState(fullscreenCustomView)
    val autoLandscapeLatest = rememberUpdatedState(autoEnteredViaLandscape)
    val isAnyFullscreenLatest = rememberUpdatedState(isAnyFullscreen)
    val isInPipModeLatest = rememberUpdatedState(isInPipMode)
    val desktopModeLatest = rememberUpdatedState(desktopMode)

    // In-Fullscreen UI Toggle Pill State
    var showFullscreenPill by remember { mutableStateOf(true) }
    var lastFullscreenPillInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var userManuallyExitedFullscreen by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun defaultHomeUrl(): String =
        if (desktopModeLatest.value) YouTubeWebView.YOUTUBE_DESKTOP_URL else YouTubeWebView.YOUTUBE_MOBILE_URL

    fun audioOwnerSlot(): Int = minimizedSlotLatest.value ?: activeSlotLatest.value

    fun dismissMinimizedPlayer() {
        val mSlot = minimizedSlotLatest.value ?: return
        webViewSlots[mSlot]?.parkAndSilence()
        minimizedSlot = null
        miniIsPlaying = false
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
        if (isVideoPlaying || miniIsPlaying) {
            audioView?.resumePlayback()
        }
    }

    val fullscreenListener = remember {
        object : FullscreenListener {
            override fun onEnterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
                Log.d("AFVideo", "Entering fullscreen custom view")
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
                Log.d("AFVideo", "Exiting fullscreen custom view")
                fullscreenCustomView?.let { v ->
                    (v.parent as? ViewGroup)?.removeView(v)
                }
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
                webProgress = progress
                viewModel.onWebProgressChanged(progress)
                if (progress >= 40) {
                    isInitialLoading = false
                }
            }

            override fun onTitleReceived(title: String) {}
        }
    }

    fun slotLayoutListener(slotIndex: Int) = object : LayoutStateListener {
        override fun onLayoutStateChanged(
            isMiniPlayerState: Boolean,
            isFullscreenState: Boolean,
            isPlayingState: Boolean,
            isWatchPageState: Boolean,
            isVerticalVideoState: Boolean,
            isShortsPageState: Boolean
        ) {
            val isForeground = (slotIndex == activeSlotLatest.value)
            val isMinimizedAudio = (slotIndex == minimizedSlotLatest.value)

            if (isForeground) {
                // Starting a new foreground watch/Shorts video automatically dismisses any active miniplayer
                if ((isWatchPageState || isShortsPageState) && minimizedSlotLatest.value != null) {
                    dismissMinimizedPlayer()
                }
                viewModel.onLayoutStateChanged(
                    isMiniPlayer = isMiniPlayerState,
                    isFullscreen = isFullscreenState,
                    isPlaying = isPlayingState,
                    isWatchPage = isWatchPageState,
                    isVertical = isVerticalVideoState,
                    isShortsPage = isShortsPageState
                )
                if (isFullscreenState && !isHtml5FsLatest.value && customViewLatest.value == null && !autoLandscapeLatest.value) {
                    val currentOrient = context.resources.configuration.orientation
                    enteredFullscreenFromPortrait = (currentOrient == Configuration.ORIENTATION_PORTRAIT)
                }
                if (!isFullscreenState) {
                    autoEnteredViaLandscape = false
                    if (customViewLatest.value == null) {
                        enteredFullscreenFromPortrait = false
                    }
                }
                isMiniPlayer = isMiniPlayerState
                isHtml5Fullscreen = isFullscreenState
                isVideoPlaying = isPlayingState
                isWatchPage = isWatchPageState
                isVerticalVideo = isVerticalVideoState
                isShortsPage = isShortsPageState
            }

            if (isMinimizedAudio) {
                miniIsPlaying = isPlayingState
            }

            if (slotIndex == audioOwnerSlot()) {
                onPlaybackStateChanged(isPlayingState, isVerticalVideoState)
            }
        }
    }

    fun slotMediaListener(slotIndex: Int) = object : MediaSessionListener {
        override fun onMediaStateChanged(
            title: String,
            author: String,
            isPlaying: Boolean,
            positionMs: Long,
            durationMs: Long
        ) {
            if (slotIndex == minimizedSlotLatest.value ||
                (minimizedSlotLatest.value == null && slotIndex == activeSlotLatest.value)
            ) {
                if (title.isNotBlank()) miniTitle = title
                if (author.isNotBlank()) miniAuthor = author
                miniIsPlaying = isPlaying
                miniPositionMs = positionMs
                miniDurationMs = durationMs
                viewModel.onMiniplayerStateUpdated(title, author, isPlaying, positionMs, durationMs)
                onMediaStateChanged(title, author, isPlaying, positionMs, durationMs)
            }
        }

        override fun onMediaInactive() {
            if (slotIndex == audioOwnerSlot()) {
                onMediaInactive()
            }
        }
    }

    // Forward declare createSlotWebView logic with stable slot callbacks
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
            layoutStateListener = slotLayoutListener(slotIndex),
            mediaSessionListener = slotMediaListener(slotIndex),
            onFullscreenModeToggleListener = { isExtended ->
                if (slotIndex == activeSlotLatest.value) {
                    onToggleFullscreenExtendedMode(isExtended)
                    lastFullscreenPillInteraction = System.currentTimeMillis()
                }
            },
            onFullscreenTapListener = {
                if (slotIndex == activeSlotLatest.value) {
                    showFullscreenPill = true
                    lastFullscreenPillInteraction = System.currentTimeMillis()
                }
            },
            onManualFullscreenExitListener = {
                if (slotIndex == activeSlotLatest.value) {
                    userManuallyExitedFullscreen = true
                    enteredFullscreenFromPortrait = false
                    autoEnteredViaLandscape = false
                }
            },
            onMinimizeDragUpdateListener = { dyPx ->
                if (slotIndex == activeSlotLatest.value && minimizedSlotLatest.value == null) {
                    coroutineScope.launch {
                        minimizeDragAnim.snapTo(dyPx)
                    }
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
                                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                    }
                }
            },
            onUrlChangedListener = { updatedUrl ->
                val isMediaUrl = updatedUrl.contains("/watch") || updatedUrl.contains("/shorts")
                if (!isMediaUrl && updatedUrl.startsWith("http")) {
                    lastBrowseUrlBySlot[slotIndex] = updatedUrl
                }
            },
            onMainFrameErrorListener = { errorCode, description, failingUrl ->
                if (slotIndex == activeSlotLatest.value) {
                    failingErrorUrl = failingUrl
                    webErrorDescription = description.ifBlank { "Network error while loading page" }
                    viewModel.onMainFrameError(errorCode, description, failingUrl)
                }
            },
            onMainFrameRecoveredListener = {
                if (slotIndex == activeSlotLatest.value) {
                    webErrorDescription = null
                    failingErrorUrl = null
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
        if (isAnyFullscreenLatest.value || isInPipModeLatest.value || isShortsPage || !isWatchPage) return
        if (minimizedSlot != null) return

        val currentSlot = activeSlot
        val miniWv = webViewSlots[currentSlot] ?: return
        val nextBrowseSlot = if (currentSlot == 0) 1 else 0
        if (nextBrowseSlot == 0) slot0Allocated = true else slot1Allocated = true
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

        miniIsPlaying = isVideoPlaying
        minimizedSlot = currentSlot
        activeSlot = nextBrowseSlot
        isWatchPage = false
        isShortsPage = false
        isMiniPlayer = false
        webErrorDescription = null
        viewModel.minimizeVideo(currentSlot, nextBrowseSlot)
        coroutineScope.launch {
            miniOffsetX.snapTo(0f)
            miniOffsetY.snapTo(with(density) { 28.dp.toPx() })
            miniOffsetY.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
        }
    }

    fun expandMinimizedVideo() {
        val mSlot = minimizedSlot ?: return
        val miniWv = webViewSlots[mSlot] ?: return
        val prevBrowseSlot = activeSlot

        webViewSlots[prevBrowseSlot]?.isSwipeMinimizeEligible = false
        miniWv.isMiniPlayerTouchLocked = false
        miniWv.setInAppMiniPlayer(false)
        miniWv.performHaptic()

        minimizedSlot = null
        activeSlot = mSlot
        isWatchPage = true
        isShortsPage = false
        isVideoPlaying = miniIsPlaying
        webErrorDescription = null
        viewModel.expandVideo()
        coroutineScope.launch {
            miniOffsetX.snapTo(0f)
            miniOffsetY.snapTo(0f)
        }
    }

    triggerMinimizeCurrentVideo = { minimizeCurrentVideo() }

    LaunchedEffect(Unit) {
        delay(1600)
        isInitialLoading = false
    }

    // Track current audio WebView in MainActivity for Shade & Hardware PiP controls
    val displayedForegroundSlot = if (isInPipMode && minimizedSlot != null) minimizedSlot!! else activeSlot
    val foregroundWebView = webViewSlots[activeSlot]
    val audioWebView = webViewSlots[minimizedSlot ?: activeSlot] ?: foregroundWebView

    LaunchedEffect(activeSlot, minimizedSlot, foregroundWebView, audioWebView) {
        audioWebView?.let { onWebViewAttached(it) }
    }

    // Keep swipe-down eligibility synced purely on portrait watch pages
    LaunchedEffect(activeSlot, minimizedSlot, isWatchPage, isShortsPage, isAnyFullscreen, isInPipMode, webErrorDescription) {
        val eligible = (minimizedSlot == null) &&
            isWatchPage &&
            !isShortsPage &&
            !isAnyFullscreen &&
            !isInPipMode &&
            (webErrorDescription == null)
        webViewSlots[activeSlot]?.isSwipeMinimizeEligible = eligible
        val otherSlot = if (activeSlot == 0) 1 else 0
        webViewSlots[otherSlot]?.isSwipeMinimizeEligible = false
    }

    // Toggle Picture-in-Picture CSS styling and scriptlet guard on the audio-owning YouTube WebView
    LaunchedEffect(isInPipMode, audioWebView) {
        if (isInPipMode) {
            audioWebView?.isMiniPlayerTouchLocked = false
            audioWebView?.setInAppMiniPlayer(false)
            audioWebView?.setPipMode(true)
        } else {
            webViewSlots.forEach { wv -> wv?.setPipMode(false) }
            minimizedSlot?.let { mSlot ->
                webViewSlots[mSlot]?.setInAppMiniPlayer(true)
                webViewSlots[mSlot]?.isMiniPlayerTouchLocked = true
            }
        }
    }

    // Sync fullscreen mode with foreground WebView
    LaunchedEffect(isAnyFullscreen, fullscreenExtendedMode) {
        if (isAnyFullscreen) {
            webViewSlots[activeSlot]?.setFullscreenExtendedMode(fullscreenExtendedMode)
        }
    }

    // Sync preferences across all active WebView slots
    LaunchedEffect(isShieldEnabled) {
        webViewSlots.forEach { it?.setShieldsEnabled(isShieldEnabled) }
    }

    LaunchedEffect(isCosmeticEnabled) {
        webViewSlots.forEach { it?.setCosmeticFilterEnabled(isCosmeticEnabled) }
    }

    LaunchedEffect(sponsorBlockEnabled) {
        webViewSlots.forEach { it?.updateSponsorBlockEnabled(sponsorBlockEnabled) }
    }

    LaunchedEffect(hapticFeedbackEnabled) {
        webViewSlots.forEach { it?.isCustomHapticFeedbackEnabled = hapticFeedbackEnabled }
    }

    LaunchedEffect(desktopMode) {
        webViewSlots[activeSlot]?.setDesktopMode(desktopMode)
    }

    LaunchedEffect(themeMode, isDarkAppearance) {
        webViewSlots.forEach { it?.setThemeMode(themeMode, isDarkAppearance) }
    }

    LaunchedEffect(videoQuality) {
        webViewSlots.forEach { it?.setVideoQuality(videoQuality.qualityCode) }
    }

    // Fullscreen system bars, status/nav bar light vs dark icons, orientation, and screen-on handling
    DisposableEffect(isAnyFullscreen, isVerticalVideo, isDarkAppearance, enteredFullscreenFromPortrait, autoEnteredViaLandscape) {
        val activity = context as? Activity
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }

        if (isAnyFullscreen) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (!isVerticalVideo && enteredFullscreenFromPortrait && !autoEnteredViaLandscape) {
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

    // Auto-hide fullscreen mode toggle pill after 3.5 seconds of inactivity
    LaunchedEffect(isAnyFullscreen, lastFullscreenPillInteraction) {
        if (isAnyFullscreen) {
            showFullscreenPill = true
            delay(3500)
            showFullscreenPill = false
        } else {
            showFullscreenPill = true
        }
    }

    // Auto-Fullscreen based on physical device orientation changes (when foreground video is expanded)
    LaunchedEffect(configuration.orientation, autoFullscreenLandscape, isWatchPage, isVideoPlaying, isVerticalVideo, minimizedSlot) {
        if (!autoFullscreenLandscape || minimizedSlot != null) return@LaunchedEffect

        val currentWv = webViewSlots[activeSlot]
        if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            if (!isAnyFullscreen && (isWatchPage || isVideoPlaying) && !isVerticalVideo && !userManuallyExitedFullscreen) {
                autoEnteredViaLandscape = true
                enteredFullscreenFromPortrait = false
                currentWv?.triggerPlayerFullscreen()
            }
        } else if (configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            userManuallyExitedFullscreen = false
            autoEnteredViaLandscape = false
            enteredFullscreenFromPortrait = false
            if (isAnyFullscreen) {
                customViewCallback?.onCustomViewHidden()
                fullscreenListener.onExitFullscreen()
                currentWv?.exitPlayerFullscreen()
            }
        }
    }

    // Handle deep links and incoming target URLs
    LaunchedEffect(targetUrlEvent) {
        val url = targetUrlEvent?.url
        if (!url.isNullOrEmpty() && webViewSlots[activeSlot] != null) {
            dismissMinimizedPlayer()
            webErrorDescription = null
            webViewSlots[activeSlot]?.loadUrl(url)
        }
    }

    // Android Hardware Back Navigation Hierarchy
    BackHandler(enabled = true) {
        val currentWv = webViewSlots[activeSlot]
        when {
            isAnyFullscreen -> {
                userManuallyExitedFullscreen = true
                enteredFullscreenFromPortrait = false
                autoEnteredViaLandscape = false
                customViewCallback?.onCustomViewHidden()
                fullscreenListener.onExitFullscreen()
                currentWv?.exitPlayerFullscreen()
            }
            showShieldSheet -> {
                showShieldSheet = false
            }
            isMiniPlayer -> {
                currentWv?.closeMiniPlayer()
            }
            currentWv?.canGoBack() == true -> {
                webErrorDescription = null
                currentWv.goBack()
            }
            minimizedSlot != null -> {
                dismissMinimizedPlayer()
            }
            else -> {
                (context as? Activity)?.finish()
            }
        }
    }

    val containerBg = if (isAnyFullscreen || isInPipMode) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.background
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        // Dedicated Edge-to-Edge Zero-Reparenting Dual-Slot WebView Surfaces
        val dragPx = minimizeDragAnim.value.coerceAtLeast(0f)
        val maxDragPx = with(density) { 260.dp.toPx() }.coerceAtLeast(1f)
        val dragFraction = (dragPx / maxDragPx).coerceIn(0f, 1f)
        val miniDismissXPx = with(density) { 96.dp.toPx() }
        val miniDismissYPx = with(density) { 54.dp.toPx() }
        val miniCardAlpha = computeMiniplayerAlpha(
            miniOffsetX.value,
            miniOffsetY.value,
            miniDismissXPx,
            miniDismissYPx
        )
        var miniCutoutBaseOffset by remember { mutableStateOf<IntOffset?>(null) }

        for (slotIdx in 0..1) {
            val isAllocated = if (slotIdx == 0) slot0Allocated else slot1Allocated
            if (isAllocated) {
                key(slotIdx) {
                    val isForeground = (slotIdx == displayedForegroundSlot)
                    val isInAppMini = (!isForeground && slotIdx == minimizedSlot && !isInPipMode && !isAnyFullscreen)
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
                                    .statusBarsPadding()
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
                                .padding(start = 10.dp, bottom = 60.5.dp)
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
                            val isPipTarget = isInPipMode && minimizedSlot != null && slotIdx == minimizedSlot
                            if (!isPipTarget && slotRole == "FG") {
                                wv.isMiniPlayerTouchLocked = false
                                wv.setInAppMiniPlayer(false)
                            }
                            if (wv.url.isNullOrEmpty() && slotIdx == 0 && minimizedSlot == null) {
                                val initialUrl = targetUrlEvent?.url
                                if (!initialUrl.isNullOrEmpty()) {
                                    wv.loadUrl(initialUrl)
                                } else {
                                    wv.openYouTubeHome()
                                }
                            }
                            onWebViewAttached(audioWebView ?: wv)
                            wv
                        },
                        update = { webView ->
                            webView.layoutStateListener = slotLayoutListener(slotIdx)
                            webView.mediaSessionListener = slotMediaListener(slotIdx)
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

        // Branded Native Offline / Network Error Overlay with Immediate Recovery Controls
        webErrorDescription?.let { errDesc ->
            if (!isInPipMode && !isAnyFullscreen) {
                ConnectionErrorOverlay(
                    errorDescription = errDesc,
                    onRetryClick = {
                        webErrorDescription = null
                        val retryUrl = failingErrorUrl
                        val wv = webViewSlots[activeSlot]
                        if (!retryUrl.isNullOrBlank() && retryUrl != "about:blank") {
                            wv?.loadUrl(retryUrl)
                        } else {
                            wv?.reloadCurrentPage()
                        }
                    },
                    onOpenSettingsClick = onNavigateToSettings,
                    modifier = Modifier
                        .zIndex(7f)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                )
            }
        }

        // Subtle Page Loading Indicator
        if (webProgress in 1..99 && !isInPipMode) {
            LinearProgressIndicator(
                progress = { webProgress / 100f },
                modifier = Modifier
                    .zIndex(1f)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(2.dp)
                    .align(Alignment.TopCenter),
                color = AccentCrimson,
                trackColor = Color.Transparent
            )
        }

        // Accessible Top-Left Minimize Video Chevron Affordance on Portrait Watch (non-gesture companion for swipe-down)
        AnimatedVisibility(
            visible = isWatchPage &&
                !isShortsPage &&
                !isAnyFullscreen &&
                !isInPipMode &&
                minimizedSlot == null &&
                webErrorDescription == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .zIndex(6f)
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(top = 52.dp, start = 6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = "Minimize video to miniplayer" }
                    .clickable { minimizeCurrentVideo() }
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x9E0E1118),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .padding(5.dp)
                            .size(18.dp)
                    )
                }
            }
        }

        // Floating Subtle Shield Pill (Auto-docks cleanly above Miniplayer & Shorts without touching header icons)
        val hasInAppMiniBar = minimizedSlot != null
        val isNativeOrWebMini = isMiniPlayer || hasInAppMiniBar
        val dockTopRight = isMiniPlayer || isShortsPage
        AnimatedVisibility(
            visible = !isAnyFullscreen && !isInPipMode && webErrorDescription == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = when {
                isShortsPage -> {
                    Modifier
                        .zIndex(5f)
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 88.dp, end = 8.dp)
                }
                hasInAppMiniBar -> {
                    Modifier
                        .zIndex(5f)
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(bottom = 140.dp, end = 12.dp)
                }
                isMiniPlayer -> {
                    Modifier
                        .zIndex(5f)
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 56.dp, end = 8.dp)
                }
                else -> {
                    Modifier
                        .zIndex(5f)
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(bottom = 62.dp, end = 12.dp)
                }
            }
        ) {
            SubtleShieldPill(
                blockedCount = adsBlockedCount + trackersBlockedCount,
                isShieldEnabled = isShieldEnabled,
                isPlayerFullscreen = isAnyFullscreen,
                isDocked = dockTopRight || isNativeOrWebMini,
                onClick = { showShieldSheet = true }
            )
        }

        // In-App Docked YouTube Miniplayer Shell + Interactive Video Overlay (zero WebView reparenting)
        val mSlot = minimizedSlot
        val miniWebView = if (mSlot != null) webViewSlots[mSlot] else null
        if (mSlot != null && miniWebView != null && !isInPipMode && !isAnyFullscreen) {
            val handleToggleMiniPlayPause: () -> Unit = {
                if (miniIsPlaying) {
                    miniIsPlaying = false
                    miniWebView.pausePlaybackExplicitly()
                } else {
                    miniIsPlaying = true
                    miniWebView.playPlaybackExplicitly()
                }
                miniWebView.performHaptic()
            }
            val handleDismissMini: () -> Unit = {
                dismissMinimizedPlayer()
                webViewSlots[activeSlot]?.performHaptic()
            }

            InAppMiniplayerBar(
                dragKey = mSlot,
                offsetX = miniOffsetX,
                offsetY = miniOffsetY,
                scope = coroutineScope,
                title = miniTitle,
                author = miniAuthor,
                isPlaying = miniIsPlaying,
                positionMs = miniPositionMs,
                durationMs = miniDurationMs,
                isDarkAppearance = isDarkAppearance,
                onCutoutPositioned = { base ->
                    if (miniCutoutBaseOffset != base) {
                        miniCutoutBaseOffset = base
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
                title = miniTitle,
                onExpand = { expandMinimizedVideo() },
                onDismiss = handleDismissMini,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .zIndex(4f)
            )
        }

        // HTML5 Fullscreen Video Overlay View (Rendered under floating aspect-ratio pill)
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

        // Floating Fullscreen Aspect Ratio Pill positioned at TopCenter (48dp accessible hit area)
        AnimatedVisibility(
            visible = isAnyFullscreen && !isInPipMode && showFullscreenPill,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .zIndex(8f)
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable {
                        lastFullscreenPillInteraction = System.currentTimeMillis()
                        val newMode = !fullscreenExtendedMode
                        onToggleFullscreenExtendedMode(newMode)
                        webViewSlots[activeSlot]?.setFullscreenExtendedMode(newMode)
                        webViewSlots[activeSlot]?.performHaptic()
                    }
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xE00C0E15),
                    border = BorderStroke(
                        1.dp,
                        if (fullscreenExtendedMode) ShieldEmerald.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.24f)
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = if (fullscreenExtendedMode) Icons.Default.ZoomOutMap else Icons.Default.AspectRatio,
                            contentDescription = if (fullscreenExtendedMode) "Extended Fullscreen" else "Normal Fullscreen",
                            tint = if (fullscreenExtendedMode) ShieldEmerald else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (fullscreenExtendedMode) "EXTENDED • FILL" else "NORMAL • 16:9",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                    }
                }
            }
        }

        // Branded Cold Startup Splash Screen
        AnimatedVisibility(
            visible = isInitialLoading && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.zIndex(9f)
        ) {
            SplashScreenView(loadingStatus = "Connecting to Ad-Free YouTube...")
        }

        // Shield Details Modal Sheet (Adaptive Light/Dark polarity + Live Intercept Log)
        if (showShieldSheet && !isInPipMode) {
            val requestsCheckedCount by statsRepository.requestsEvaluatedFlow.collectAsState()
            val recentBlockedRequests by statsRepository.recentBlockedFlow.collectAsState()
            ShieldDetailsSheet(
                sheetState = sheetState,
                isShieldEnabled = isShieldEnabled,
                isDarkAppearance = isDarkAppearance,
                onToggleShield = { enabled ->
                    engine.isEnabled = enabled
                    webViewSlots.forEach { it?.setShieldsEnabled(enabled) }
                    coroutineScope.launch {
                        userPreferences.setAdBlockEnabled(enabled)
                    }
                },
                adsBlockedCount = adsBlockedCount,
                trackersBlockedCount = trackersBlockedCount,
                requestsEvaluatedCount = requestsCheckedCount,
                sponsorsSkippedCount = sponsorsSkippedCount,
                recentBlockedRequests = recentBlockedRequests,
                filterLists = filterListStatuses,
                isUpdatingFilters = isUpdatingFilters,
                onUpdateFiltersClick = {
                    coroutineScope.launch {
                        isUpdatingFilters = true
                        filterManager.updateFiltersOnline()
                        isUpdatingFilters = false
                    }
                },
                onRefreshPageClick = {
                    showShieldSheet = false
                    webErrorDescription = null
                    webViewSlots[activeSlot]?.reloadCurrentPage()
                },
                onShareClick = {
                    showShieldSheet = false
                    val currentUrl = audioWebView?.url?.takeIf { !it.isNullOrBlank() && it != "about:blank" }
                        ?: defaultHomeUrl()
                    val sendIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        putExtra(Intent.EXTRA_TEXT, currentUrl)
                        type = "text/plain"
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Share Video Link"))
                },
                onOpenSettingsClick = {
                    showShieldSheet = false
                    onNavigateToSettings()
                },
                onDismissRequest = { showShieldSheet = false }
            )
        }
    }
}
