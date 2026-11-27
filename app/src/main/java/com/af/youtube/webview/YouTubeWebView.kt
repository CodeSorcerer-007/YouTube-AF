package com.af.youtube.webview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.af.youtube.BuildConfig
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.engine.UrlPatternMatcher
import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.model.ResourceType
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import com.af.youtube.data.AppThemeMode
import java.util.Locale
import kotlin.math.abs

interface LayoutStateListener {
    fun onLayoutStateChanged(
        isMiniPlayer: Boolean,
        isFullscreen: Boolean,
        isPlaying: Boolean,
        isWatchPage: Boolean,
        isVerticalVideo: Boolean,
        isShortsPage: Boolean
    )
}

interface MediaSessionListener {
    fun onMediaStateChanged(
        title: String,
        author: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long
    )

    fun onMediaInactive() {}
}

@SuppressLint("SetJavaScriptEnabled")
class YouTubeWebView(
    context: Context,
    private val engine: AdBlockEngine,
    private val statsRepository: AdBlockStatsRepository,
    private val fullscreenListener: FullscreenListener,
    private val pageLoadListener: PageLoadListener? = null,
    initialDesktopMode: Boolean = false,
    initialThemeMode: AppThemeMode = AppThemeMode.OLED_DARK,
    initialIsDarkAppearance: Boolean = true,
    initialSponsorBlockEnabled: Boolean = true,
    initialQualityCode: String = "highres",
    var layoutStateListener: LayoutStateListener? = null,
    var mediaSessionListener: MediaSessionListener? = null,
    var onFullscreenModeToggleListener: ((Boolean) -> Unit)? = null,
    var onFullscreenTapListener: (() -> Unit)? = null,
    var onManualFullscreenExitListener: (() -> Unit)? = null,
    var onMinimizeDragUpdateListener: ((Float) -> Unit)? = null,
    var onMinimizeDragEndListener: ((Boolean) -> Unit)? = null,
    var onUrlChangedListener: ((String) -> Unit)? = null,
    var onMainFrameErrorListener: ((errorCode: Int, description: String, failingUrl: String) -> Unit)? = null,
    var onMainFrameRecoveredListener: (() -> Unit)? = null
) : WebView(context) {

    // Clean standard Chrome Mobile User Agent string without the WebView 'Version/4.0' or 'wv' token,
    // allowing Google Sign-in to function without triggering Google's embedded WebView security block.
    val customMobileUserAgent: String by lazy {
        try {
            val defaultUa = WebSettings.getDefaultUserAgent(context)
            defaultUa.replace("; wv", "").replace(Regex("Version/\\d+\\.\\d+ "), "")
        } catch (e: Exception) {
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }
    }

    val customDesktopUserAgent: String =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    @Volatile
    var keepBackgroundAudioAlive: Boolean = false

    @Volatile
    var isCustomHapticFeedbackEnabled: Boolean = true

    @Volatile
    var isSponsorBlockActive: Boolean = initialSponsorBlockEnabled
        private set

    @Volatile
    var preferredQualityCode: String = initialQualityCode
        private set

    @Volatile
    private var effectiveThemeName: String = resolveJsThemeName(initialThemeMode, initialIsDarkAppearance)

    @Volatile
    private var lastIsLightPolarity: Boolean = !initialIsDarkAppearance

    @Volatile
    private var isDesktopModeActive: Boolean = initialDesktopMode

    @Volatile
    private var isFullscreenExtendedActive: Boolean = false

    @Volatile
    var isSwipeMinimizeEligible: Boolean = false

    @Volatile
    var isMiniPlayerTouchLocked: Boolean = false

    @Volatile
    var lastVisualRole: String = ""

    @Volatile
    private var playerTopCssPx: Float = 48f

    @Volatile
    private var playerBottomCssPx: Float = 266f

    private var customWebViewClient: YouTubeWebViewClient? = null
    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop
    private var swipeDownStartX: Float = 0f
    private var swipeDownStartY: Float = 0f
    private var isDraggingToMinimize: Boolean = false
    private var minimizeGestureRejected: Boolean = false
    private var minimizeVelocityTracker: VelocityTracker? = null

    init {
        configureSecureSettings(initialDesktopMode, initialIsDarkAppearance)
        setupClients()
        setupJavascriptBridge()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (isMiniPlayerTouchLocked) {
            return false
        }

        if (!isSwipeMinimizeEligible) {
            if (isDraggingToMinimize) {
                isDraggingToMinimize = false
                minimizeVelocityTracker?.recycle()
                minimizeVelocityTracker = null
                onMinimizeDragEndListener?.invoke(false)
            }
            return super.dispatchTouchEvent(ev)
        }

        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isDraggingToMinimize = false
                minimizeGestureRejected = false
                val topPx = playerTopCssPx * density
                val bottomPx = if (playerBottomCssPx > playerTopCssPx + 60f) {
                    playerBottomCssPx * density
                } else {
                    270f * density
                }
                // Ignore system status-bar pull-down area and touches below the player container
                val inPlayerBox = ev.y >= (topPx.coerceAtLeast(24f * density)) && ev.y <= bottomPx
                if (ev.pointerCount == 1 && inPlayerBox) {
                    swipeDownStartX = ev.x
                    swipeDownStartY = ev.y
                    minimizeVelocityTracker?.recycle()
                    minimizeVelocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                } else {
                    minimizeGestureRejected = true
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_MOVE -> {
                minimizeVelocityTracker?.addMovement(ev)
                if (ev.pointerCount > 1) {
                    minimizeGestureRejected = true
                }
                val dx = ev.x - swipeDownStartX
                val dy = ev.y - swipeDownStartY

                if (!isDraggingToMinimize && !minimizeGestureRejected) {
                    when {
                        dy < -touchSlop -> minimizeGestureRejected = true
                        abs(dx) > touchSlop && abs(dx) >= abs(dy) -> minimizeGestureRejected = true
                        dy > touchSlop * 1.6f && dy > abs(dx) * 1.45f -> {
                            isDraggingToMinimize = true
                            val cancelEvent = MotionEvent.obtain(ev).apply {
                                action = MotionEvent.ACTION_CANCEL
                            }
                            super.dispatchTouchEvent(cancelEvent)
                            cancelEvent.recycle()
                            onMinimizeDragUpdateListener?.invoke(dy.coerceAtLeast(0f))
                            return true
                        }
                    }
                } else if (isDraggingToMinimize) {
                    onMinimizeDragUpdateListener?.invoke(dy.coerceAtLeast(0f))
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDraggingToMinimize) {
                    minimizeVelocityTracker?.addMovement(ev)
                    minimizeVelocityTracker?.computeCurrentVelocity(1000)
                    val velocityY = minimizeVelocityTracker?.yVelocity ?: 0f
                    val dy = (ev.y - swipeDownStartY).coerceAtLeast(0f)
                    val shouldMinimize = (ev.actionMasked == MotionEvent.ACTION_UP) &&
                        (dy >= 92f * density || (dy >= 34f * density && velocityY >= 620f * density))
                    isDraggingToMinimize = false
                    minimizeGestureRejected = false
                    minimizeVelocityTracker?.recycle()
                    minimizeVelocityTracker = null
                    onMinimizeDragEndListener?.invoke(shouldMinimize)
                    return true
                }
                minimizeVelocityTracker?.recycle()
                minimizeVelocityTracker = null
                minimizeGestureRejected = false
                return super.dispatchTouchEvent(ev)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        // Keep Chromium WebView media pipeline alive during screen-off / background audio playback
        if (visibility != View.VISIBLE && keepBackgroundAudioAlive) {
            super.onWindowVisibilityChanged(View.VISIBLE)
            return
        }
        super.onWindowVisibilityChanged(visibility)
    }

    private fun resolveJsThemeName(mode: AppThemeMode, isDarkAppearance: Boolean): String {
        return when (mode) {
            AppThemeMode.OLED_DARK -> "OLED_DARK"
            AppThemeMode.DARK -> "DARK"
            AppThemeMode.LIGHT -> "LIGHT"
            AppThemeMode.SYSTEM -> if (isDarkAppearance) "OLED_DARK" else "LIGHT"
        }
    }

    private fun configureSecureSettings(desktopMode: Boolean, isDarkAppearance: Boolean) {
        // Enable Chrome DevTools remote debugging ONLY in debug builds
        setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

        val s = settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = false

        // User Agent & desktop zoom configuration
        s.userAgentString = if (desktopMode) customDesktopUserAgent else customMobileUserAgent
        s.setSupportZoom(true)
        s.builtInZoomControls = desktopMode
        s.displayZoomControls = false
        setInitialScale(0)

        // Security restrictions
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.setGeolocationEnabled(false)

        // Viewport and responsive layout
        s.useWideViewPort = true
        s.loadWithOverviewMode = true

        applyWebViewDarkening(isDarkAppearance)

        // Cache configuration
        s.cacheMode = WebSettings.LOAD_DEFAULT

        // Cookie management - Pre-set matching light/dark theme cookie for YouTube
        val prefCookie = if (isDarkAppearance) {
            "PREF=f6=400&tz=UTC; path=/; domain=.youtube.com"
        } else {
            "PREF=f6=80000&tz=UTC; path=/; domain=.youtube.com"
        }
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(this, true)
        try {
            cookieManager.setCookie("https://m.youtube.com", prefCookie)
            cookieManager.setCookie("https://www.youtube.com", prefCookie)
            cookieManager.flush()
        } catch (e: Exception) {
            Log.w("AFShields", "Could not set theme cookies: ${e.message}")
        }

        setBackgroundColor(if (isDarkAppearance) Color.BLACK else Color.WHITE)
        layoutParams = android.view.ViewGroup.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT
        )

        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        isFocusable = true
        isFocusableInTouchMode = true
        scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
    }

    private fun setupClients() {
        val client = YouTubeWebViewClient(
            context = context,
            engine = engine,
            onPageFinishedCallback = { _ ->
                pageLoadListener?.onProgressChanged(100)
            },
            onUrlUpdatedCallback = { updatedUrl ->
                post {
                    onUrlChangedListener?.invoke(updatedUrl)
                }
            },
            onMainFrameErrorCallback = { errorCode, description, failingUrl ->
                post {
                    onMainFrameErrorListener?.invoke(errorCode, description, failingUrl)
                }
            },
            onMainFrameRecoveredCallback = {
                post {
                    onMainFrameRecoveredListener?.invoke()
                }
            }
        )
        customWebViewClient = client
        webViewClient = client
        webChromeClient = YouTubeWebChromeClient(
            context = context,
            fullscreenListener = fullscreenListener,
            pageLoadListener = pageLoadListener
        )
    }

    private fun isTrustedYouTubeOrigin(): Boolean {
        val raw = customWebViewClient?.lastCommittedUrl.orEmpty()
        if (raw.isEmpty()) return false
        val host = Uri.parse(raw).host?.lowercase(Locale.ROOT) ?: return false
        return host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" ||
            host.endsWith(".youtube-nocookie.com") ||
            host == "youtu.be"
    }

    private fun setupJavascriptBridge() {
        addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onAdBlocked(reason: String, domain: String) {
                    if (!isTrustedYouTubeOrigin()) return
                    Log.d("AFShields", "[JS BLOCKED] $reason on $domain")
                    statsRepository.recordBlockedRequest(
                        url = reason,
                        domain = domain.ifEmpty { "m.youtube.com" },
                        resourceType = ResourceType.OTHER,
                        rule = "Scriptlet:$reason",
                        category = BlockCategory.ADVERTISEMENT
                    )
                }

                @JavascriptInterface
                fun onPlayerBoundsChanged(topCss: Float, bottomCss: Float) {
                    playerTopCssPx = topCss.coerceAtLeast(0f)
                    playerBottomCssPx = bottomCss.coerceAtLeast(0f)
                }

                @JavascriptInterface
                fun onLayoutStateChanged(
                    isMiniPlayer: Boolean,
                    isFullscreen: Boolean,
                    isPlaying: Boolean,
                    isWatchPage: Boolean,
                    isVertical: Boolean,
                    isShortsPage: Boolean
                ) {
                    if (!isTrustedYouTubeOrigin()) return
                    post {
                        layoutStateListener?.onLayoutStateChanged(
                            isMiniPlayer = isMiniPlayer,
                            isFullscreen = isFullscreen,
                            isPlaying = isPlaying,
                            isWatchPage = isWatchPage,
                            isVerticalVideo = isVertical,
                            isShortsPage = isShortsPage
                        )
                    }
                }

                @JavascriptInterface
                fun onMediaStateChanged(
                    title: String,
                    author: String,
                    isPlaying: Boolean,
                    positionSec: Double,
                    durationSec: Double
                ) {
                    if (!isTrustedYouTubeOrigin()) return
                    post {
                        mediaSessionListener?.onMediaStateChanged(
                            title = title,
                            author = author,
                            isPlaying = isPlaying,
                            positionMs = (positionSec * 1000).toLong(),
                            durationMs = (durationSec * 1000).toLong()
                        )
                    }
                }

                @JavascriptInterface
                fun onMediaInactive() {
                    post {
                        mediaSessionListener?.onMediaInactive()
                    }
                }

                @JavascriptInterface
                fun onFullscreenModeChanged(isExtended: Boolean) {
                    if (!isTrustedYouTubeOrigin()) return
                    post {
                        isFullscreenExtendedActive = isExtended
                        onFullscreenModeToggleListener?.invoke(isExtended)
                        performHaptic()
                    }
                }

                @JavascriptInterface
                fun onFullscreenTap() {
                    if (!isTrustedYouTubeOrigin()) return
                    post {
                        onFullscreenTapListener?.invoke()
                    }
                }

                @JavascriptInterface
                fun onManualFullscreenExit() {
                    if (!isTrustedYouTubeOrigin()) return
                    post {
                        onManualFullscreenExitListener?.invoke()
                    }
                }

                @JavascriptInterface
                fun triggerHapticFeedback() {
                    if (!isTrustedYouTubeOrigin()) return
                    post {
                        performHaptic()
                    }
                }

                @JavascriptInterface
                fun onSponsorSkipped(category: String, durationSec: Float) {
                    if (!isTrustedYouTubeOrigin()) return
                    post {
                        statsRepository.recordSponsorSkipped(category, durationSec)
                        performHaptic()
                    }
                }

                @JavascriptInterface
                fun isSponsorBlockEnabled(): Boolean = isSponsorBlockActive

                @JavascriptInterface
                fun isShieldsEnabled(): Boolean = engine.isEnabled

                @JavascriptInterface
                fun isCosmeticEnabled(): Boolean = engine.isCosmeticEnabled

                @JavascriptInterface
                fun getThemeMode(): String = effectiveThemeName

                @JavascriptInterface
                fun getPreferredQuality(): String = preferredQualityCode

                @JavascriptInterface
                fun isFullscreenExtendedMode(): Boolean = isFullscreenExtendedActive

                @JavascriptInterface
                fun isDesktopMode(): Boolean = isDesktopModeActive
            },
            "AFShields"
        )
    }

    private fun applyWebViewDarkening(isDarkAppearance: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)
            ) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, isDarkAppearance)
            } else {
                @Suppress("DEPRECATION")
                if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                    WebSettingsCompat.setForceDark(
                        settings,
                        if (isDarkAppearance) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
                    )
                }
                @Suppress("DEPRECATION")
                if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK_STRATEGY)) {
                    WebSettingsCompat.setForceDarkStrategy(
                        settings,
                        WebSettingsCompat.DARK_STRATEGY_WEB_THEME_DARKENING_ONLY
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("AFShields", "Failed to apply WebView darkening setting: ${e.message}")
        }
    }

    fun performHaptic() {
        if (!isCustomHapticFeedbackEnabled) return
        try {
            isHapticFeedbackEnabled = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                performHapticFeedback(
                    HapticFeedbackConstants.CONFIRM,
                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                )
            } else {
                performHapticFeedback(
                    HapticFeedbackConstants.VIRTUAL_KEY,
                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                )
            }
        } catch (e: Exception) {
            Log.w("AFShields", "Haptic feedback warning: ${e.message}")
        }
    }

    fun setThemeMode(mode: AppThemeMode, isDarkAppearance: Boolean) {
        val jsTheme = resolveJsThemeName(mode, isDarkAppearance)
        val isLight = !isDarkAppearance
        effectiveThemeName = jsTheme

        val bgColor = when (jsTheme) {
            "LIGHT" -> Color.WHITE
            "DARK" -> Color.parseColor("#0F0F0F")
            else -> Color.BLACK
        }
        setBackgroundColor(bgColor)
        applyWebViewDarkening(isDarkAppearance)

        val prefCookie = if (isLight) {
            "PREF=f6=80000&tz=UTC; path=/; domain=.youtube.com"
        } else {
            "PREF=f6=400&tz=UTC; path=/; domain=.youtube.com"
        }
        try {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setCookie("https://m.youtube.com", prefCookie)
            cookieManager.setCookie("https://www.youtube.com", prefCookie)
            cookieManager.flush()
        } catch (e: Exception) {
            Log.w("AFShields", "Failed to update theme cookie: ${e.message}")
        }

        val polarityChanged = lastIsLightPolarity != isLight
        lastIsLightPolarity = isLight

        if (polarityChanged && !url.isNullOrEmpty()) {
            // Preserve current watch timestamp when reloading YouTube to apply server/CSS light vs dark tokens cleanly
            evaluateJavascript(
                """
                (function() {
                    try {
                        var v = document.querySelector('video');
                        if (v && v.currentTime > 1 && window.location.pathname.startsWith('/watch')) {
                            var u = new URL(window.location.href);
                            u.searchParams.set('t', Math.floor(v.currentTime) + 's');
                            window.location.replace(u.toString());
                            return;
                        }
                    } catch (e) {}
                    window.location.reload();
                })();
                """.trimIndent(),
                null
            )
        } else {
            evaluateJavascript(
                "if (typeof window.__af_set_theme === 'function') { window.__af_set_theme('$jsTheme'); }",
                null
            )
        }
    }

    fun setShieldsEnabled(enabled: Boolean) {
        evaluateJavascript(
            "window.__af_shields_enabled = $enabled; if (typeof window.__af_set_shields_enabled === 'function') { window.__af_set_shields_enabled($enabled); }",
            null
        )
        if (!enabled) {
            evaluateJavascript(engine.cosmeticManager.generateRemovalJs(), null)
        } else if (engine.isCosmeticEnabled) {
            val domain = UrlPatternMatcher.extractDomainFromUrl(url ?: YOUTUBE_MOBILE_URL)
            val cosmeticJs = engine.cosmeticManager.generateInjectionJs(domain)
            if (cosmeticJs.isNotEmpty()) {
                evaluateJavascript(cosmeticJs, null)
            }
        }
    }

    fun setCosmeticFilterEnabled(enabled: Boolean) {
        evaluateJavascript(
            "window.__af_cosmetic_enabled = $enabled; if (typeof window.__af_set_cosmetic_enabled === 'function') { window.__af_set_cosmetic_enabled($enabled); }",
            null
        )
        if (!enabled || !engine.isEnabled) {
            evaluateJavascript(engine.cosmeticManager.generateRemovalJs(), null)
        } else {
            val domain = UrlPatternMatcher.extractDomainFromUrl(url ?: YOUTUBE_MOBILE_URL)
            val cosmeticJs = engine.cosmeticManager.generateInjectionJs(domain)
            if (cosmeticJs.isNotEmpty()) {
                evaluateJavascript(cosmeticJs, null)
            }
        }
    }

    fun updateSponsorBlockEnabled(enabled: Boolean) {
        isSponsorBlockActive = enabled
        evaluateJavascript(
            "if (typeof window.__af_set_sponsorblock_enabled === 'function') { window.__af_set_sponsorblock_enabled($enabled); }",
            null
        )
    }

    fun setVideoQuality(qualityCode: String) {
        preferredQualityCode = qualityCode
        evaluateJavascript(
            "if (typeof window.__af_set_preferred_quality === 'function') { window.__af_set_preferred_quality('$qualityCode'); }",
            null
        )
    }

    fun setFullscreenExtendedMode(extended: Boolean) {
        isFullscreenExtendedActive = extended
        evaluateJavascript(
            "if (typeof window.__af_set_fullscreen_mode === 'function') { window.__af_set_fullscreen_mode($extended); } else { document.documentElement.classList.toggle('af-fullscreen-extended', $extended); }",
            null
        )
    }

    fun toggleFullscreenMode() {
        evaluateJavascript(
            "if (typeof window.__af_toggle_fullscreen_mode === 'function') { window.__af_toggle_fullscreen_mode(); }",
            null
        )
    }

    fun resumePlayback() {
        evaluateJavascript(
            "if (typeof window.__af_resume_playback === 'function') { window.__af_resume_playback(); }",
            null
        )
    }

    fun pausePlaybackExplicitly() {
        evaluateJavascript(
            "if (typeof window.__af_explicit_pause === 'function') { window.__af_explicit_pause(); } else { var v = document.querySelector('video'); if (v) v.pause(); }",
            null
        )
    }

    fun playPlaybackExplicitly() {
        evaluateJavascript(
            "if (typeof window.__af_explicit_play === 'function') { window.__af_explicit_play(); } else { var v = document.querySelector('video'); if (v) v.play(); }",
            null
        )
    }

    fun setDesktopMode(enabled: Boolean) {
        if (isDesktopModeActive == enabled && url != null) return
        isDesktopModeActive = enabled
        settings.userAgentString = if (enabled) customDesktopUserAgent else customMobileUserAgent
        settings.builtInZoomControls = enabled
        settings.displayZoomControls = false
        setInitialScale(0)
        evaluateJavascript(
            "window.__af_desktop_mode = $enabled; if (typeof window.__af_set_desktop_mode === 'function') { window.__af_set_desktop_mode($enabled); }",
            null
        )

        val currentUrl = url ?: return
        if (enabled && currentUrl.contains("m.youtube.com")) {
            loadUrl(currentUrl.replace("m.youtube.com", "www.youtube.com"))
        } else if (!enabled && currentUrl.contains("www.youtube.com")) {
            loadUrl(currentUrl.replace("www.youtube.com", "m.youtube.com"))
        } else {
            reload()
        }
    }

    fun triggerPlayerFullscreen() {
        evaluateJavascript("if (typeof window.__af_trigger_fullscreen === 'function') { window.__af_trigger_fullscreen(); }", null)
    }

    fun setPipMode(active: Boolean) {
        evaluateJavascript(
            "window.__af_pip_active = $active; if (typeof window.__af_set_pip_mode === 'function') { window.__af_set_pip_mode($active); } else { document.documentElement.classList.toggle('af-pip-mode', $active); if (document.body) document.body.classList.toggle('af-pip-mode', $active); }",
            null
        )
    }

    fun setInAppMiniPlayer(active: Boolean) {
        isMiniPlayerTouchLocked = active
        evaluateJavascript(
            "window.__af_inapp_miniplayer = $active; if (typeof window.__af_set_inapp_miniplayer === 'function') { window.__af_set_inapp_miniplayer($active); } else { document.documentElement.classList.toggle('af-inapp-miniplayer', $active); if (document.body) document.body.classList.toggle('af-inapp-miniplayer', $active); }",
            null
        )
        forceViewportRelayout()
    }

    fun forceViewportRelayout() {
        post {
            requestLayout()
            invalidate()
            evaluateJavascript("window.dispatchEvent(new Event('resize'));", null)
        }
        postDelayed({
            requestLayout()
            invalidate()
            evaluateJavascript("window.dispatchEvent(new Event('resize'));", null)
        }, 120L)
    }

    fun parkAndSilence() {
        isMiniPlayerTouchLocked = false
        keepBackgroundAudioAlive = false
        pausePlaybackExplicitly()
        setInAppMiniPlayer(false)
        loadUrl("about:blank")
    }

    fun exitPlayerFullscreen() {
        evaluateJavascript("if (typeof window.__af_exit_fullscreen === 'function') { window.__af_exit_fullscreen(); }", null)
    }

    fun closeMiniPlayer() {
        evaluateJavascript(
            """
            (function() {
                var closeBtn = document.querySelector('ytm-miniplayer button[aria-label*="Close" i], .ytm-miniplayer button[aria-label*="Close" i], button.ytm-miniplayer-close, [aria-label*="Close player" i], [aria-label*="Close miniplayer" i]');
                if (closeBtn) {
                    closeBtn.click();
                } else {
                    var v = document.querySelector('video');
                    if (v) v.pause();
                }
            })();
            """.trimIndent(),
            null
        )
    }

    fun openYouTubeHome() {
        loadUrl(if (isDesktopModeActive) YOUTUBE_DESKTOP_URL else YOUTUBE_MOBILE_URL)
    }

    fun reloadCurrentPage() {
        reload()
    }

    fun clearBrowsingPrivacyData(clearCookies: Boolean, clearStorage: Boolean, clearCache: Boolean) {
        if (clearCache) {
            clearCache(true)
        }
        if (clearStorage) {
            clearFormData()
            WebStorage.getInstance().deleteAllData()
        }
        if (clearCookies) {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        try {
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
            ) {
                clearCache(false)
            }
        } catch (e: Exception) {
            Log.w("AFShields", "trimMemory error: ${e.message}")
        }
    }

    companion object {
        const val YOUTUBE_MOBILE_URL = "https://m.youtube.com/"
        const val YOUTUBE_DESKTOP_URL = "https://www.youtube.com/"
    }
}
