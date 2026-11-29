package com.af.youtube

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import android.util.Rational
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.af.youtube.data.AppThemeMode
import com.af.youtube.di.ContainerProvider
import com.af.youtube.playback.PlaybackCommand
import com.af.youtube.playback.PlaybackController
import com.af.youtube.playback.PlaybackManager
import com.af.youtube.service.MediaActionReceiver
import com.af.youtube.service.MediaPlaybackService
import com.af.youtube.ui.screens.MainScreen
import com.af.youtube.ui.screens.SettingsScreen
import com.af.youtube.ui.theme.AFYouTubeTheme
import com.af.youtube.ui.viewmodel.MainViewModel
import com.af.youtube.ui.viewmodel.MainViewModelFactory
import com.af.youtube.webview.YouTubeWebView
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

enum class ScreenState {
    MAIN,
    SETTINGS
}

sealed interface IncomingActionEvent {
    val nonce: Long
    data class OpenUrl(val url: String, override val nonce: Long = System.nanoTime()) : IncomingActionEvent
    data class OpenSearch(override val nonce: Long = System.nanoTime()) : IncomingActionEvent
    data class OpenShields(override val nonce: Long = System.nanoTime()) : IncomingActionEvent
}

class MainActivity : ComponentActivity(), PlaybackController {

    private val incomingActionState = mutableStateOf<IncomingActionEvent?>(null)
    private val isInPipModeState = mutableStateOf(false)
    private val currentScreenState = mutableStateOf(ScreenState.MAIN)

    private var isVideoPlaying = false
    private var isVerticalVideo = false
    private var playerBoundsRect: Rect? = null
    private var lastPipPlayingState: Boolean? = null
    private var lastPipVerticalState: Boolean? = null
    private var lastPipRect: Rect? = null
    private var lastSavedHistoryEpoch = 0L
    private var isPlaybackServiceForegroundStarted = false

    private var powerManager: PowerManager? = null
    private var activeWebView: YouTubeWebView? = null
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private var pendingStoragePermissionCallback: (() -> Unit)? = null

    private val isPipSupported: Boolean by lazy {
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        Log.d("AFPlayback", "POST_NOTIFICATIONS granted=$isGranted")
    }

    private val requestStoragePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        val pending = pendingStoragePermissionCallback
        pendingStoragePermissionCallback = null
        if (isGranted) {
            pending?.invoke()
        }
    }

    private fun ensureLegacyStoragePermission(onGranted: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            onGranted()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onGranted()
        } else {
            pendingStoragePermissionCallback = onGranted
            requestStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        PlaybackManager.registerController(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val container = (application as ContainerProvider).container
        val engine = container.adBlockEngine
        val filterManager = container.filterListManager
        val statsRepo = container.statsRepository
        val userPrefs = container.userPreferences
        val sessionManager = container.playbackSessionManager

        var isPrefsReady = false
        splashScreen.setKeepOnScreenCondition { !isPrefsReady }

        powerManager = getSystemService(POWER_SERVICE) as? PowerManager
        checkNotificationPermission()
        handleIncomingIntent(intent)

        setContent {
            val prefsOrNull by userPrefs.appPreferences.collectAsStateWithLifecycle(initialValue = null)
            val prefs = prefsOrNull
            if (prefs != null && !isPrefsReady) {
                isPrefsReady = true
            }

            val systemInDark = isSystemInDarkTheme()
            val themeMode = prefs?.themeMode ?: AppThemeMode.OLED_DARK
            val dynamicColor = prefs?.dynamicColorEnabled ?: false
            val isDarkAppearance = when (themeMode) {
                AppThemeMode.OLED_DARK, AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemInDark
            }

            LaunchedEffect(prefs?.adBlockEnabled, prefs?.cosmeticFilterEnabled) {
                prefs?.let {
                    engine.isEnabled = it.adBlockEnabled
                    engine.isCosmeticEnabled = it.cosmeticFilterEnabled
                }
            }

            val filterListStatuses by filterManager.statusFlow.collectAsStateWithLifecycle()
            val incomingAction by incomingActionState
            val isInPipMode by isInPipModeState

            val mainViewModel: MainViewModel = viewModel(
                factory = MainViewModelFactory(filterManager, statsRepo, sessionManager, container.downloadManager)
            )
            val mainUiState by mainViewModel.uiState.collectAsStateWithLifecycle()
            val downloadTasks by mainViewModel.downloadTasks.collectAsStateWithLifecycle()

            var currentScreen by currentScreenState
            var settingsBackProgress by remember { mutableFloatStateOf(0f) }
            val coroutineScope = rememberCoroutineScope()

            PredictiveBackHandler(enabled = currentScreen == ScreenState.SETTINGS && !isInPipMode) { progressFlow ->
                try {
                    progressFlow.collect { backEvent ->
                        settingsBackProgress = backEvent.progress
                    }
                    settingsBackProgress = 0f
                    currentScreen = ScreenState.MAIN
                } catch (_: CancellationException) {
                    settingsBackProgress = 0f
                }
            }

            AFYouTubeTheme(
                themeMode = themeMode,
                dynamicColorEnabled = dynamicColor,
                hapticFeedbackEnabled = prefs?.hapticFeedbackEnabled ?: true
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (prefs != null) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (currentScreen == ScreenState.SETTINGS && !isInPipMode) {
                                            val shift = -0.18f * size.width * (1f - settingsBackProgress)
                                            translationX = shift
                                        }
                                    }
                            ) {
                                MainScreen(
                                    engine = engine,
                                    statsRepository = statsRepo,
                                    viewModel = mainViewModel,
                                    themeMode = prefs.themeMode,
                                    isDarkAppearance = isDarkAppearance,
                                    videoQuality = prefs.videoQuality,
                                    playbackSpeed = prefs.defaultPlaybackSpeed,
                                    autoFullscreenLandscape = prefs.autoFullscreenLandscape,
                                    desktopMode = prefs.desktopMode,
                                    incomingActionEvent = incomingAction,
                                    onConsumeIncomingAction = { nonce ->
                                        if (incomingActionState.value?.nonce == nonce) {
                                            incomingActionState.value = null
                                        }
                                    },
                                    isInPipMode = isInPipMode,
                                    fullscreenExtendedMode = prefs.fullscreenExtendedMode,
                                    gestureControlsEnabled = prefs.gestureControlsEnabled,
                                    onToggleFullscreenExtendedMode = { enabled ->
                                        coroutineScope.launch { userPrefs.setFullscreenExtendedMode(enabled) }
                                    },
                                    onSelectPlaybackSpeed = { speed ->
                                        coroutineScope.launch { userPrefs.setDefaultPlaybackSpeed(speed) }
                                        activeWebView?.setPlaybackSpeed(speed)
                                    },
                                    onToggleShield = { enabled ->
                                        engine.isEnabled = enabled
                                        activeWebView?.setShieldsEnabled(enabled)
                                        coroutineScope.launch { userPrefs.setAdBlockEnabled(enabled) }
                                    },
                                    sponsorBlockEnabled = prefs.sponsorBlockEnabled,
                                    hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
                                    onPlaybackStateChanged = { playing, vertical ->
                                        updatePlaybackState(playing, vertical)
                                    },
                                    onMediaStateChanged = { videoId, title, author, videoUrl, playing, posMs, durMs, speed ->
                                        onMediaStateFromWeb(
                                            videoId = videoId,
                                            title = title,
                                            author = author,
                                            videoUrl = videoUrl,
                                            playing = playing,
                                            posMs = posMs,
                                            durMs = durMs,
                                            speed = speed
                                        )
                                    },
                                    onMediaInactive = {
                                        clearMediaSessionAndNotification()
                                    },
                                    onPlayerRectChanged = { rect ->
                                        if (rect != playerBoundsRect) {
                                            playerBoundsRect = rect
                                            updatePipParams()
                                        }
                                    },
                                    onRequestEnterPip = { enterPipMode() },
                                    onWebViewAttached = { wv -> activeWebView = wv },
                                    isMainScreenVisible = (currentScreen == ScreenState.MAIN || isInPipMode),
                                    onEnsureStoragePermission = { grantedAction ->
                                        ensureLegacyStoragePermission(grantedAction)
                                    },
                                    onNavigateToSettings = {
                                        settingsBackProgress = 0f
                                        currentScreen = ScreenState.SETTINGS
                                    }
                                )
                            }

                            AnimatedVisibility(
                                visible = currentScreen == ScreenState.SETTINGS && !isInPipMode,
                                enter = slideInHorizontally(animationSpec = tween(260)) { it } + fadeIn(tween(180)),
                                exit = slideOutHorizontally(animationSpec = tween(240)) { it } + fadeOut(tween(180))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            if (settingsBackProgress > 0f) {
                                                translationX = settingsBackProgress * size.width * 0.25f
                                                val s = 1f - 0.05f * settingsBackProgress
                                                scaleX = s
                                                scaleY = s
                                            }
                                        }
                                ) {
                                    SettingsScreen(
                                        adBlockEnabled = prefs.adBlockEnabled,
                                        onToggleAdBlock = { enabled ->
                                            engine.isEnabled = enabled
                                            activeWebView?.setShieldsEnabled(enabled)
                                            coroutineScope.launch { userPrefs.setAdBlockEnabled(enabled) }
                                        },
                                        cosmeticFilterEnabled = prefs.cosmeticFilterEnabled,
                                        onToggleCosmeticFilter = { enabled ->
                                            engine.isCosmeticEnabled = enabled
                                            activeWebView?.setCosmeticFilterEnabled(enabled)
                                            coroutineScope.launch { userPrefs.setCosmeticFilterEnabled(enabled) }
                                        },
                                        themeMode = prefs.themeMode,
                                        onSelectThemeMode = { mode ->
                                            coroutineScope.launch { userPrefs.setThemeMode(mode) }
                                        },
                                        dynamicColorEnabled = prefs.dynamicColorEnabled,
                                        onToggleDynamicColor = { enabled ->
                                            coroutineScope.launch { userPrefs.setDynamicColorEnabled(enabled) }
                                        },
                                        videoQuality = prefs.videoQuality,
                                        onSelectVideoQuality = { quality ->
                                            coroutineScope.launch { userPrefs.setVideoQuality(quality) }
                                        },
                                        defaultPlaybackSpeed = prefs.defaultPlaybackSpeed,
                                        onSelectDefaultPlaybackSpeed = { spd ->
                                            coroutineScope.launch { userPrefs.setDefaultPlaybackSpeed(spd) }
                                        },
                                        autoFullscreenLandscape = prefs.autoFullscreenLandscape,
                                        onToggleAutoFullscreen = { enabled ->
                                            coroutineScope.launch { userPrefs.setAutoFullscreenLandscape(enabled) }
                                        },
                                        desktopMode = prefs.desktopMode,
                                        onToggleDesktopMode = { enabled ->
                                            coroutineScope.launch { userPrefs.setDesktopMode(enabled) }
                                        },
                                        fullscreenExtendedMode = prefs.fullscreenExtendedMode,
                                        onToggleFullscreenExtendedMode = { enabled ->
                                            coroutineScope.launch { userPrefs.setFullscreenExtendedMode(enabled) }
                                        },
                                        gestureControlsEnabled = prefs.gestureControlsEnabled,
                                        onToggleGestureControls = { enabled ->
                                            coroutineScope.launch { userPrefs.setGestureControlsEnabled(enabled) }
                                        },
                                        sponsorBlockEnabled = prefs.sponsorBlockEnabled,
                                        onToggleSponsorBlock = { enabled ->
                                            coroutineScope.launch { userPrefs.setSponsorBlockEnabled(enabled) }
                                        },
                                        hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
                                        onToggleHapticFeedback = { enabled ->
                                            coroutineScope.launch { userPrefs.setHapticFeedbackEnabled(enabled) }
                                        },
                                        filterLists = filterListStatuses,
                                        isUpdatingFilters = mainUiState.isUpdatingFilters,
                                        filterUpdateMessage = mainUiState.filterUpdateMessage,
                                        onUpdateFiltersClick = mainViewModel::updateFiltersOnline,
                                        onClearPrivacyData = { clearCookies, clearStorage, clearCache ->
                                            activeWebView?.clearBrowsingPrivacyData(clearCookies, clearStorage, clearCache)
                                            if (clearCookies) {
                                                CookieManager.getInstance().removeAllCookies(null)
                                                CookieManager.getInstance().flush()
                                            }
                                            if (clearStorage) {
                                                WebStorage.getInstance().deleteAllData()
                                            }
                                        },
                                        onBackClick = {
                                            settingsBackProgress = 0f
                                            currentScreen = ScreenState.MAIN
                                        },
                                        downloadsCount = downloadTasks.size,
                                        extractorEngineVersion = mainViewModel.getExtractorEngineVersion(),
                                        isUpdatingEngine = mainUiState.isUpdatingEngine,
                                        engineUpdateMessage = mainUiState.engineUpdateMessage,
                                        onOpenDownloadsClick = {
                                            settingsBackProgress = 0f
                                            currentScreen = ScreenState.MAIN
                                            mainViewModel.openDownloadSheet(null)
                                        },
                                        onUpdateEngineClick = mainViewModel::updateExtractorEngine
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        connectMediaController()
    }

    override fun onResume() {
        super.onResume()
        isInPipModeState.value = isInPictureInPictureMode
        activeWebView?.onHostResume(isInPictureInPictureMode)
    }

    override fun onStop() {
        super.onStop()
        val container = (application as ContainerProvider).container
        val snap = container.playbackSessionManager.snapshotFlow.value
        if (snap.isActive && snap.videoUrl.contains("/watch")) {
            val pos = snap.estimatedPositionMs()
            container.applicationScope.launch {
                container.userPreferences.saveLastPlayback(snap.videoUrl, snap.title, pos)
            }
        }
        mediaControllerFuture?.let { MediaController.releaseFuture(it) }
        mediaControllerFuture = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val container = (application as ContainerProvider).container
        when (intent.action) {
            ACTION_SEARCH -> {
                currentScreenState.value = ScreenState.MAIN
                incomingActionState.value = IncomingActionEvent.OpenSearch()
                return
            }
            ACTION_OPEN_SHIELDS -> {
                currentScreenState.value = ScreenState.MAIN
                incomingActionState.value = IncomingActionEvent.OpenShields()
                return
            }
            ACTION_RESUME_LAST -> {
                currentScreenState.value = ScreenState.MAIN
                container.applicationScope.launch {
                    val lastPrefs = container.userPreferences.appPreferences.first()
                    val normalized = normalizeYouTubeIntentUrl(lastPrefs.lastVideoUrl)
                    if (!normalized.isNullOrBlank()) {
                        val resumeUrl = appendResumeTimestamp(normalized, lastPrefs.lastVideoPositionMs)
                        runOnUiThread {
                            incomingActionState.value = IncomingActionEvent.OpenUrl(resumeUrl)
                        }
                    }
                }
                return
            }
        }

        val dataUrl = normalizeYouTubeIntentUrl(intent.dataString)
        if (!dataUrl.isNullOrBlank()) {
            currentScreenState.value = ScreenState.MAIN
            incomingActionState.value = IncomingActionEvent.OpenUrl(dataUrl)
            return
        }
        if (intent.action == Intent.ACTION_SEND) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            YOUTUBE_URL_REGEX.find(sharedText)?.let { match ->
                val cleaned = match.value.trimEnd('.', ',', ')', ']', '>', '"', '\'', '!', '?', ';')
                val normalized = normalizeYouTubeIntentUrl(cleaned)
                if (!normalized.isNullOrBlank()) {
                    currentScreenState.value = ScreenState.MAIN
                    incomingActionState.value = IncomingActionEvent.OpenUrl(normalized)
                }
            }
        }
    }

    private fun normalizeYouTubeIntentUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val parsed = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https" && scheme != "http") return null
        val host = parsed.host?.lowercase(Locale.ROOT) ?: return null
        val isTrustedYtHost = host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtu.be"
        if (!isTrustedYtHost) return null

        val builder = parsed.buildUpon().scheme("https")
        if (parsed.queryParameterNames.contains("si")) {
            builder.clearQuery()
            for (name in parsed.queryParameterNames) {
                if (name == "si") continue
                for (value in parsed.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, value)
                }
            }
        }
        return builder.build().toString()
    }

    private fun appendResumeTimestamp(url: String, positionMs: Long): String {
        val resumeSec = positionMs / 1000L
        if (resumeSec < 5L || !url.contains("/watch")) return url
        val uri = Uri.parse(url)
        val builder = uri.buildUpon().clearQuery()
        for (name in uri.queryParameterNames) {
            if (name == "t" || name == "start") continue
            for (value in uri.getQueryParameters(name)) {
                builder.appendQueryParameter(name, value)
            }
        }
        builder.appendQueryParameter("t", "${resumeSec}s")
        return builder.build().toString()
    }

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun connectMediaController() {
        if (mediaControllerFuture != null) return
        runCatching {
            val sessionToken = SessionToken(this, ComponentName(this, MediaPlaybackService::class.java))
            mediaControllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        }.onFailure { e ->
            Log.w("AFPlayback", "Failed to bind MediaPlaybackService: ${e.message}")
        }
    }

    private fun ensurePlaybackServiceRunning(requireForeground: Boolean) {
        connectMediaController()
        if (requireForeground && !isPlaybackServiceForegroundStarted) {
            isPlaybackServiceForegroundStarted = true
            runCatching {
                val intent = Intent(this, MediaPlaybackService::class.java).apply {
                    action = MediaPlaybackService.ACTION_ENSURE_STARTED
                }
                ContextCompat.startForegroundService(this, intent)
            }.onFailure { e ->
                isPlaybackServiceForegroundStarted = false
                Log.w("AFPlayback", "Failed to start MediaPlaybackService foreground: ${e.message}")
            }
        }
    }

    private fun updatePlaybackState(playing: Boolean, vertical: Boolean) {
        val playingChanged = (playing != isVideoPlaying)
        val verticalChanged = (vertical != isVerticalVideo)

        isVideoPlaying = playing
        isVerticalVideo = vertical
        activeWebView?.keepBackgroundAudioAlive = playing

        val sessionManager = (application as ContainerProvider).container.playbackSessionManager
        if (playingChanged || verticalChanged) {
            sessionManager.updatePlayingFlag(playing, vertical)
            updatePipParams()
        }
        if (playing) {
            ensurePlaybackServiceRunning(requireForeground = true)
        }
    }

    private fun onMediaStateFromWeb(
        videoId: String,
        title: String,
        author: String,
        videoUrl: String,
        playing: Boolean,
        posMs: Long,
        durMs: Long,
        speed: Float
    ) {
        val container = (application as ContainerProvider).container
        container.playbackSessionManager.updateMediaState(
            videoId = videoId,
            title = title,
            author = author,
            videoUrl = videoUrl,
            isPlaying = playing,
            positionMs = posMs,
            durationMs = durMs,
            playbackSpeed = speed,
            isVertical = isVerticalVideo
        )
        if (playing) {
            ensurePlaybackServiceRunning(requireForeground = true)
            val now = System.currentTimeMillis()
            if (now - lastSavedHistoryEpoch >= 15_000L && videoUrl.contains("/watch")) {
                lastSavedHistoryEpoch = now
                container.applicationScope.launch {
                    container.userPreferences.saveLastPlayback(videoUrl, title, posMs)
                }
            }
        }
    }

    private fun clearMediaSessionAndNotification() {
        isVideoPlaying = false
        isPlaybackServiceForegroundStarted = false
        activeWebView?.keepBackgroundAudioAlive = false
        (application as ContainerProvider).container.playbackSessionManager.clearSession()
        updatePipParams()
        runCatching {
            stopService(Intent(this, MediaPlaybackService::class.java))
        }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(if (isVerticalVideo) Rational(9, 16) else Rational(16, 9))

        playerBoundsRect?.let { rect ->
            if (!rect.isEmpty) {
                builder.setSourceRectHint(rect)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(isVideoPlaying)
            builder.setSeamlessResizeEnabled(true)
        }

        val rewIntent = Intent(this, MediaActionReceiver::class.java).apply { action = MediaActionReceiver.ACTION_REWIND_10 }
        val rewPending = PendingIntent.getBroadcast(
            this,
            11,
            rewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (isVideoPlaying) MediaActionReceiver.ACTION_PAUSE else MediaActionReceiver.ACTION_PLAY
        val toggleIcon = if (isVideoPlaying) R.drawable.ic_pip_pause else R.drawable.ic_pip_play
        val toggleLabel = getString(if (isVideoPlaying) R.string.media_pause else R.string.media_play)
        val togglePending = PendingIntent.getBroadcast(
            this,
            12,
            Intent(this, MediaActionReceiver::class.java).apply { action = toggleAction },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fwdIntent = Intent(this, MediaActionReceiver::class.java).apply { action = MediaActionReceiver.ACTION_FORWARD_10 }
        val fwdPending = PendingIntent.getBroadcast(
            this,
            13,
            fwdIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val actions = listOf(
            RemoteAction(
                Icon.createWithResource(this, R.drawable.ic_pip_rewind_10),
                getString(R.string.media_rewind_10),
                getString(R.string.media_rewind_10),
                rewPending
            ),
            RemoteAction(
                Icon.createWithResource(this, toggleIcon),
                toggleLabel,
                toggleLabel,
                togglePending
            ),
            RemoteAction(
                Icon.createWithResource(this, R.drawable.ic_pip_forward_10),
                getString(R.string.media_forward_10),
                getString(R.string.media_forward_10),
                fwdPending
            )
        )
        builder.setActions(actions)
        return builder.build()
    }

    private fun updatePipParams() {
        if (!isPipSupported) return
        if (lastPipPlayingState == isVideoPlaying &&
            lastPipVerticalState == isVerticalVideo &&
            lastPipRect == playerBoundsRect
        ) {
            return
        }
        lastPipPlayingState = isVideoPlaying
        lastPipVerticalState = isVerticalVideo
        lastPipRect = playerBoundsRect?.let { Rect(it) }
        try {
            setPictureInPictureParams(buildPipParams())
        } catch (e: Exception) {
            Log.w("AFPlayback", "PiP params update error: ${e.message}")
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!isPipSupported || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        val screenInteractive = powerManager?.isInteractive != false
        if (isVideoPlaying && screenInteractive && !isInPictureInPictureMode) {
            enterPipMode()
        }
    }

    private fun enterPipMode() {
        if (!isPipSupported) return
        try {
            enterPictureInPictureMode(buildPipParams())
        } catch (e: Exception) {
            Log.w("AFPlayback", "Failed to enter PiP: ${e.message}")
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
        activeWebView?.setPipMode(isInPictureInPictureMode)
    }

    override fun executeCommand(command: PlaybackCommand) {
        runOnUiThread {
            val wv = activeWebView ?: return@runOnUiThread
            when (command) {
                PlaybackCommand.Play -> {
                    wv.keepBackgroundAudioAlive = true
                    wv.ensureBackgroundVisibilityAlive()
                    ensurePlaybackServiceRunning(requireForeground = true)
                    wv.playPlaybackExplicitly()
                }
                PlaybackCommand.Pause -> wv.pausePlaybackExplicitly()
                PlaybackCommand.TogglePlay -> {
                    wv.keepBackgroundAudioAlive = true
                    wv.ensureBackgroundVisibilityAlive()
                    wv.togglePlaybackExplicitly()
                }
                PlaybackCommand.Next -> wv.playNextTrack()
                PlaybackCommand.Previous -> wv.playPreviousTrack()
                is PlaybackCommand.SeekTo -> wv.seekToMs(command.positionMs)
                is PlaybackCommand.SeekRelative -> wv.seekRelativeMs(command.deltaMs)
                is PlaybackCommand.SetSpeed -> wv.setPlaybackSpeed(command.speed)
                is PlaybackCommand.SetVolumeMultiplier -> wv.setVolumeMultiplier(command.volume)
            }
        }
    }

    override fun trimMemory(level: Int) {
        runOnUiThread {
            activeWebView?.trimMemory(level)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing && !isChangingConfigurations) {
            isVideoPlaying = false
            isPlaybackServiceForegroundStarted = false
            activeWebView?.keepBackgroundAudioAlive = false
            (application as ContainerProvider).container.playbackSessionManager.clearSession()
            runCatching {
                stopService(Intent(this, MediaPlaybackService::class.java))
            }
        }
        PlaybackManager.unregisterController(this)
        mediaControllerFuture?.let { MediaController.releaseFuture(it) }
        mediaControllerFuture = null
        activeWebView = null
    }

    companion object {
        private val YOUTUBE_URL_REGEX = Regex("""https?://(?:www\.|m\.|music\.)?(?:youtube\.com|youtu\.be)/\S+""")
        const val ACTION_SEARCH = "com.af.youtube.ACTION_SEARCH"
        const val ACTION_RESUME_LAST = "com.af.youtube.ACTION_RESUME_LAST"
        const val ACTION_OPEN_SHIELDS = "com.af.youtube.ACTION_OPEN_SHIELDS"
    }
}
