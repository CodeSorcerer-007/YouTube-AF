package com.af.youtube

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import android.util.Rational
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.af.youtube.data.AppPreferences
import com.af.youtube.data.AppThemeMode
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
import kotlinx.coroutines.launch

enum class ScreenState {
    MAIN,
    SETTINGS
}

data class IncomingUrlEvent(
    val url: String,
    val nonce: Long = System.nanoTime()
)

class MainActivity : ComponentActivity(), PlaybackController {

    private val incomingUrlEventState = mutableStateOf<IncomingUrlEvent?>(null)
    private var isVideoPlaying = false
    private var isVerticalVideo = false
    private var hasActiveMediaSession = false
    private var lastSyncedPlayingState: Boolean? = null
    private var lastPipPlayingState: Boolean? = null
    private var lastPipVerticalState: Boolean? = null
    private val isInPipModeState = mutableStateOf(false)
    private var powerManager: PowerManager? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var mediaSession: MediaSession? = null
    private var activeWebView: YouTubeWebView? = null

    // Track active media metadata for Service & Notification synchronization
    private var currentTitle: String = "Ad-Free YouTube"
    private var currentAuthor: String = "AF YouTube"
    private var currentPositionMs: Long = 0L
    private var currentDurationMs: Long = 0L

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        Log.d("AFPlayback", "Notification permission granted: $isGranted")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        PlaybackManager.registerController(this)

        // Android 12+ system splashscreen
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Initialize partial wake lock to support screen-off background playback
        powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "AFYouTube:BackgroundAudio"
        )?.apply {
            setReferenceCounted(false)
        }

        initMediaSession()
        checkNotificationPermission()

        // Capture incoming intent data (deep links or shared URLs)
        extractUrlFromIntent(intent)?.let { url ->
            incomingUrlEventState.value = IncomingUrlEvent(url)
        }

        val app = application as AFYouTubeApp
        val engine = app.adBlockEngine
        val filterManager = app.filterListManager
        val statsRepo = app.statsRepository
        val userPrefs = app.userPreferences

        setContent {
            val prefsOrNull by userPrefs.appPreferences.collectAsState(initial = null)
            val prefs = prefsOrNull
            val systemInDark = isSystemInDarkTheme()
            val themeMode = prefs?.themeMode ?: AppThemeMode.OLED_DARK
            val isDarkAppearance = when (themeMode) {
                AppThemeMode.OLED_DARK, AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemInDark
            }

            // Keep AdBlockEngine flags synced with saved preferences
            LaunchedEffect(prefs?.adBlockEnabled, prefs?.cosmeticFilterEnabled) {
                prefs?.let {
                    engine.isEnabled = it.adBlockEnabled
                    engine.isCosmeticEnabled = it.cosmeticFilterEnabled
                }
            }

            val filterListStatuses by filterManager.statusFlow.collectAsState()
            val targetUrlEvent by incomingUrlEventState
            val isInPipMode by isInPipModeState

            val mainViewModel: MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                factory = MainViewModelFactory(filterManager, statsRepo)
            )

            var currentScreen by remember { mutableStateOf(ScreenState.MAIN) }
            val coroutineScope = rememberCoroutineScope()
            var isUpdatingFilters by remember { mutableStateOf(false) }

            AFYouTubeTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (prefs != null) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            MainScreen(
                                engine = engine,
                                filterManager = filterManager,
                                statsRepository = statsRepo,
                                userPreferences = userPrefs,
                                viewModel = mainViewModel,
                                themeMode = prefs.themeMode,
                                isDarkAppearance = isDarkAppearance,
                                videoQuality = prefs.videoQuality,
                                autoFullscreenLandscape = prefs.autoFullscreenLandscape,
                                desktopMode = prefs.desktopMode,
                                targetUrlEvent = targetUrlEvent,
                                isInPipMode = isInPipMode,
                                fullscreenExtendedMode = prefs.fullscreenExtendedMode,
                                onToggleFullscreenExtendedMode = { enabled ->
                                    coroutineScope.launch {
                                        userPrefs.setFullscreenExtendedMode(enabled)
                                    }
                                },
                                sponsorBlockEnabled = prefs.sponsorBlockEnabled,
                                hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
                                onPlaybackStateChanged = { playing, vertical ->
                                    updatePlaybackState(playing, vertical)
                                },
                                onMediaStateChanged = { title, author, isPlaying, pos, dur ->
                                    updateMediaSession(title, author, isPlaying, pos, dur)
                                },
                                onMediaInactive = {
                                    clearMediaSessionAndNotification()
                                },
                                onWebViewAttached = { wv ->
                                    activeWebView = wv
                                },
                                onNavigateToSettings = { currentScreen = ScreenState.SETTINGS }
                            )

                            AnimatedVisibility(
                                visible = currentScreen == ScreenState.SETTINGS,
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                SettingsScreen(
                                    adBlockEnabled = prefs.adBlockEnabled,
                                    onToggleAdBlock = { enabled ->
                                        engine.isEnabled = enabled
                                        activeWebView?.setShieldsEnabled(enabled)
                                        coroutineScope.launch {
                                            userPrefs.setAdBlockEnabled(enabled)
                                        }
                                    },
                                    cosmeticFilterEnabled = prefs.cosmeticFilterEnabled,
                                    onToggleCosmeticFilter = { enabled ->
                                        engine.isCosmeticEnabled = enabled
                                        activeWebView?.setCosmeticFilterEnabled(enabled)
                                        coroutineScope.launch {
                                            userPrefs.setCosmeticFilterEnabled(enabled)
                                        }
                                    },
                                    themeMode = prefs.themeMode,
                                    isDarkAppearance = isDarkAppearance,
                                    onSelectThemeMode = { mode ->
                                        coroutineScope.launch {
                                            userPrefs.setThemeMode(mode)
                                        }
                                    },
                                    videoQuality = prefs.videoQuality,
                                    onSelectVideoQuality = { quality ->
                                        coroutineScope.launch {
                                            userPrefs.setVideoQuality(quality)
                                        }
                                    },
                                    autoFullscreenLandscape = prefs.autoFullscreenLandscape,
                                    onToggleAutoFullscreen = { enabled ->
                                        coroutineScope.launch {
                                            userPrefs.setAutoFullscreenLandscape(enabled)
                                        }
                                    },
                                    desktopMode = prefs.desktopMode,
                                    onToggleDesktopMode = { enabled ->
                                        coroutineScope.launch {
                                            userPrefs.setDesktopMode(enabled)
                                        }
                                    },
                                    fullscreenExtendedMode = prefs.fullscreenExtendedMode,
                                    onToggleFullscreenExtendedMode = { enabled ->
                                        coroutineScope.launch {
                                            userPrefs.setFullscreenExtendedMode(enabled)
                                        }
                                    },
                                    sponsorBlockEnabled = prefs.sponsorBlockEnabled,
                                    onToggleSponsorBlock = { enabled ->
                                        coroutineScope.launch {
                                            userPrefs.setSponsorBlockEnabled(enabled)
                                        }
                                    },
                                    hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
                                    onToggleHapticFeedback = { enabled ->
                                        coroutineScope.launch {
                                            userPrefs.setHapticFeedbackEnabled(enabled)
                                        }
                                    },
                                    filterLists = filterListStatuses,
                                    isUpdatingFilters = isUpdatingFilters,
                                    onUpdateFiltersClick = {
                                        coroutineScope.launch {
                                            isUpdatingFilters = true
                                            filterManager.updateFiltersOnline()
                                            isUpdatingFilters = false
                                        }
                                    },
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
                                    onBackClick = { currentScreen = ScreenState.MAIN }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            isInPipModeState.value = isInPictureInPictureMode
        }
    }

    private fun extractUrlFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        val dataUrl = intent.dataString
        if (!dataUrl.isNullOrBlank()) return dataUrl

        if (intent.action == Intent.ACTION_SEND) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return null
            val match = YOUTUBE_URL_REGEX.find(sharedText)
            if (match != null) return match.value
        }
        return null
    }

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun updatePlaybackState(playing: Boolean, vertical: Boolean) {
        val playingChanged = (playing != isVideoPlaying)
        val verticalChanged = (vertical != isVerticalVideo)

        isVideoPlaying = playing
        isVerticalVideo = vertical
        activeWebView?.keepBackgroundAudioAlive = playing

        if (playing) {
            hasActiveMediaSession = true
            try {
                if (wakeLock?.isHeld == false) {
                    wakeLock?.acquire(3 * 60 * 60 * 1000L)
                    Log.d("AFPlayback", "Acquired partial wake lock for background audio")
                }
            } catch (e: Exception) {
                Log.w("AFPlayback", "Failed to acquire wake lock: ${e.message}")
            }
        } else if (playingChanged) {
            try {
                if (wakeLock?.isHeld == true) {
                    wakeLock?.release()
                    Log.d("AFPlayback", "Released partial wake lock")
                }
            } catch (e: Exception) {
                Log.w("AFPlayback", "Failed to release wake lock: ${e.message}")
            }
        }

        if (playingChanged || verticalChanged) {
            updatePipParams()
        }

        if (hasActiveMediaSession && lastSyncedPlayingState != playing) {
            syncPlaybackService(playing)
        }
    }

    private fun syncPlaybackService(isPlaying: Boolean) {
        if (!isPlaying && !hasActiveMediaSession) return
        lastSyncedPlayingState = isPlaying

        val serviceIntent = Intent(this, MediaPlaybackService::class.java).apply {
            action = MediaPlaybackService.ACTION_UPDATE_STATE
            putExtra(MediaPlaybackService.EXTRA_TITLE, currentTitle)
            putExtra(MediaPlaybackService.EXTRA_ARTIST, currentAuthor)
            putExtra(MediaPlaybackService.EXTRA_IS_PLAYING, isPlaying)
            putExtra(MediaPlaybackService.EXTRA_POSITION, currentPositionMs)
            putExtra(MediaPlaybackService.EXTRA_DURATION, currentDurationMs)
        }
        try {
            if (isPlaying) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
            } else {
                startService(serviceIntent)
            }
        } catch (e: Exception) {
            Log.w("AFPlayback", "Failed to sync MediaPlaybackService: ${e.message}")
        }
    }

    private fun clearMediaSessionAndNotification() {
        hasActiveMediaSession = false
        lastSyncedPlayingState = null
        isVideoPlaying = false
        activeWebView?.keepBackgroundAudioAlive = false
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {}
        try {
            mediaSession?.isActive = false
            val stopIntent = Intent(this, MediaPlaybackService::class.java).apply {
                action = MediaPlaybackService.ACTION_STOP
            }
            stopService(stopIntent)
        } catch (_: Exception) {}
        updatePipParams()
    }

    private fun buildPipParams(): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
        val ratio = if (isVerticalVideo) Rational(9, 16) else Rational(16, 9)
        builder.setAspectRatio(ratio)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(isVideoPlaying)
        }

        val actions = mutableListOf<RemoteAction>()

        val prevIntent = Intent(this, MediaActionReceiver::class.java).apply { action = MediaActionReceiver.ACTION_PREV }
        val prevPending = PendingIntent.getBroadcast(
            this,
            11,
            prevIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        actions.add(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_previous),
                "Previous",
                "Previous",
                prevPending
            )
        )

        val toggleAction = if (isVideoPlaying) MediaActionReceiver.ACTION_PAUSE else MediaActionReceiver.ACTION_PLAY
        val toggleIcon = if (isVideoPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleDesc = if (isVideoPlaying) "Pause" else "Play"
        val toggleIntent = Intent(this, MediaActionReceiver::class.java).apply { action = toggleAction }
        val togglePending = PendingIntent.getBroadcast(
            this,
            12,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        actions.add(
            RemoteAction(
                Icon.createWithResource(this, toggleIcon),
                toggleDesc,
                toggleDesc,
                togglePending
            )
        )

        val nextIntent = Intent(this, MediaActionReceiver::class.java).apply { action = MediaActionReceiver.ACTION_NEXT }
        val nextPending = PendingIntent.getBroadcast(
            this,
            13,
            nextIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        actions.add(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_next),
                "Next",
                "Next",
                nextPending
            )
        )

        builder.setActions(actions)
        return builder.build()
    }

    private fun updatePipParams() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (lastPipPlayingState == isVideoPlaying && lastPipVerticalState == isVerticalVideo) {
                return
            }
            lastPipPlayingState = isVideoPlaying
            lastPipVerticalState = isVerticalVideo
            try {
                setPictureInPictureParams(buildPipParams())
            } catch (e: Exception) {
                Log.w("AFPlayback", "Failed to update PiP params: ${e.message}")
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val screenInteractive = powerManager?.isInteractive != false
        if (isVideoPlaying && screenInteractive && !isInPictureInPictureMode) {
            enterPipMode()
        }
    }

    private fun enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                activeWebView?.setPipMode(true)
                enterPictureInPictureMode(buildPipParams())
            } catch (e: Exception) {
                Log.w("AFPlayback", "Failed to enter Picture-in-Picture: ${e.message}")
            }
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractUrlFromIntent(intent)?.let { url ->
            incomingUrlEventState.value = IncomingUrlEvent(url)
        }
    }

    private fun initMediaSession() {
        try {
            mediaSession = MediaSession(this, "AFYouTubeMediaSession").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() {
                        sendPlayCommand()
                    }

                    override fun onPause() {
                        sendPauseCommand()
                    }

                    override fun onSkipToNext() {
                        sendNextCommand()
                    }

                    override fun onSkipToPrevious() {
                        sendPreviousCommand()
                    }

                    override fun onSeekTo(pos: Long) {
                        val sec = pos / 1000.0
                        activeWebView?.evaluateJavascript(
                            "var v = document.querySelector('video'); if (v) v.currentTime = $sec;",
                            null
                        )
                    }
                })
                isActive = false
            }
        } catch (e: Exception) {
            Log.w("AFPlayback", "Failed to initialize MediaSession: ${e.message}")
        }
    }

    private fun updateMediaSession(
        title: String,
        author: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long
    ) {
        if (isPlaying) {
            hasActiveMediaSession = true
        }
        if (!hasActiveMediaSession) return

        currentTitle = title.ifEmpty { "Ad-Free YouTube" }
        currentAuthor = author.ifEmpty { "AF YouTube" }
        currentPositionMs = positionMs
        currentDurationMs = durationMs

        try {
            if (mediaSession?.isActive == false) {
                mediaSession?.isActive = true
            }
            val state = if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            val playbackState = PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or
                        PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SEEK_TO
                )
                .setState(state, positionMs, if (isPlaying) 1.0f else 0f)
                .build()
            mediaSession?.setPlaybackState(playbackState)

            val metadata = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, currentTitle)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, currentAuthor)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
                .build()
            mediaSession?.setMetadata(metadata)

            syncPlaybackService(isPlaying)
        } catch (e: Exception) {
            Log.w("AFPlayback", "Failed to update MediaSession metadata: ${e.message}")
        }
    }

    override fun executeCommand(command: PlaybackCommand) {
        when (command) {
            PlaybackCommand.Play -> sendPlayCommand()
            PlaybackCommand.Pause -> sendPauseCommand()
            PlaybackCommand.TogglePlay -> sendTogglePlayCommand()
            PlaybackCommand.Next -> sendNextCommand()
            PlaybackCommand.Previous -> sendPreviousCommand()
            is PlaybackCommand.SeekTo -> {
                val sec = command.positionMs / 1000.0
                activeWebView?.evaluateJavascript(
                    "var v = document.querySelector('video'); if (v) v.currentTime = $sec;",
                    null
                )
            }
        }
    }

    override fun getMediaSessionToken(): MediaSession.Token? = mediaSession?.sessionToken

    fun sendPlayCommand() {
        activeWebView?.playPlaybackExplicitly()
    }

    fun sendPauseCommand() {
        activeWebView?.pausePlaybackExplicitly()
    }

    fun sendTogglePlayCommand() {
        activeWebView?.evaluateJavascript(
            "var v = document.querySelector('video'); if (v) { if (v.paused) { if (typeof window.__af_explicit_play === 'function') window.__af_explicit_play(); else v.play(); } else { if (typeof window.__af_explicit_pause === 'function') window.__af_explicit_pause(); else v.pause(); } }",
            null
        )
    }

    fun sendNextCommand() {
        activeWebView?.evaluateJavascript(
            "var b = document.querySelector('.ytp-next-button, button[aria-label*=\"Next video\" i], button[aria-label*=\"Next\" i]'); if (b) b.click();",
            null
        )
    }

    fun sendPreviousCommand() {
        activeWebView?.evaluateJavascript(
            "var b = document.querySelector('.ytp-prev-button, button[aria-label*=\"Previous video\" i], button[aria-label*=\"Previous\" i]'); if (b) b.click();",
            null
        )
    }

    override fun trimMemory(level: Int) {
        runOnUiThread {
            activeWebView?.trimMemory(level)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        PlaybackManager.unregisterController(this)
        try {
            stopService(Intent(this, MediaPlaybackService::class.java))
        } catch (_: Exception) {}
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {}
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
            mediaSession = null
        } catch (_: Exception) {}
        activeWebView = null
    }

    companion object {
        private val YOUTUBE_URL_REGEX = Regex("""https?://(?:www\.|m\.|music\.)?(?:youtube\.com|youtu\.be)/\S+""")
    }
}
