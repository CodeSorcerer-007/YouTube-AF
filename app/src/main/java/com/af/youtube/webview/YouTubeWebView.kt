package com.af.youtube.webview

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.Rect
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.af.youtube.BuildConfig
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.engine.UrlPatternMatcher
import com.af.youtube.adblock.model.BlockCategory
import com.af.youtube.adblock.model.ResourceType
import com.af.youtube.adblock.stats.AdBlockStatsRepository
import com.af.youtube.data.AppThemeMode
import org.json.JSONObject
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}

interface LayoutStateListener {
    fun onLayoutStateChanged(
        isMiniPlayer: Boolean,
        isFullscreen: Boolean,
        isPlaying: Boolean,
        isWatchPage: Boolean,
        isVerticalVideo: Boolean,
        isShortsPage: Boolean,
        controlsVisible: Boolean,
        hasOpenOverlay: Boolean = false
    )
}

interface MediaSessionListener {
    fun onMediaStateChanged(
        videoId: String,
        title: String,
        author: String,
        videoUrl: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        playbackSpeed: Float
    )

    fun onMediaInactive() {}
}

@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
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
    initialPlaybackSpeed: Float = 1.0f,
    var layoutStateListener: LayoutStateListener? = null,
    var mediaSessionListener: MediaSessionListener? = null,
    var onFullscreenModeToggleListener: ((Boolean) -> Unit)? = null,
    var onFullscreenTapListener: (() -> Unit)? = null,
    var onManualFullscreenExitListener: (() -> Unit)? = null,
    var onMinimizeDragUpdateListener: ((Float) -> Unit)? = null,
    var onMinimizeDragEndListener: ((Boolean) -> Unit)? = null,
    var onPlayerRectChangedListener: ((Rect?) -> Unit)? = null,
    var onBottomNavHeightChangedListener: ((Float) -> Unit)? = null,
    var onUrlChangedListener: ((String) -> Unit)? = null,
    var onMainFrameErrorListener: ((errorCode: Int, description: String, failingUrl: String) -> Unit)? = null,
    var onMainFrameRecoveredListener: (() -> Unit)? = null,
    var onFullscreenGestureUpdateListener: ((isBrightness: Boolean, percent: Int) -> Unit)? = null,
    var onRenderProcessGoneListener: ((YouTubeWebView) -> Unit)? = null
) : WebView(context) {

    // Strip embedded-WebView markers so Google Account sign-in works natively
    val customMobileUserAgent: String by lazy {
        try {
            val defaultUa = WebSettings.getDefaultUserAgent(context)
            defaultUa.replace("; wv", "").replace(Regex("Version/\\d+\\.\\d+ "), "")
        } catch (_: Exception) {
            "Mozilla/5.0 (Linux; Android 13; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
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
    var preferredPlaybackSpeed: Float = initialPlaybackSpeed.coerceIn(0.25f, 3.0f)
        private set

    @Volatile
    private var effectiveThemeName: String = resolveJsThemeName(initialThemeMode, initialIsDarkAppearance)

    val effectiveThemeNameValue: String
        get() = effectiveThemeName

    @Volatile
    private var lastIsLightPolarity: Boolean = !initialIsDarkAppearance

    @Volatile
    private var isDesktopModeActive: Boolean = initialDesktopMode

    val desktopModeActive: Boolean
        get() = isDesktopModeActive

    @Volatile
    private var isFullscreenExtendedActive: Boolean = false

    @Volatile
    private var isInAppMiniPlayerState: Boolean = false

    val inAppMiniPlayerActive: Boolean
        get() = isInAppMiniPlayerState

    @Volatile
    private var isPipModeState: Boolean = false

    val pipModeActive: Boolean
        get() = isPipModeState

    @Volatile
    var isSwipeMinimizeEligible: Boolean = false

    @Volatile
    var isFullscreenEdgeGestureEligible: Boolean = false

    @Volatile
    var isMiniPlayerTouchLocked: Boolean = false

    @Volatile
    var lastVisualRole: String = ""

    @Volatile
    private var playerTopCssPx: Float = 48f

    @Volatile
    private var playerBottomCssPx: Float = 266f

    @Volatile
    private var viewportCssWidth: Float = 0f

    private var customWebViewClient: YouTubeWebViewClient? = null
    private var customWebChromeClient: YouTubeWebChromeClient? = null
    private var configScriptHandler: ScriptHandler? = null

    @Volatile
    private var lastRealWindowVisibility: Int = View.VISIBLE
    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop
    private var swipeDownStartRawX: Float = 0f
    private var swipeDownStartRawY: Float = 0f
    private var isDraggingToMinimize: Boolean = false
    private var minimizeGestureRejected: Boolean = false
    private var minimizeVelocityTracker: VelocityTracker? = null
    private val fullscreenEdgeGestureHelper: FullscreenEdgeGestureHelper = FullscreenEdgeGestureHelper(
        hostView = this,
        isEnabled = { isFullscreenEdgeGestureEligible && !isSwipeMinimizeEligible },
        onHapticTick = { performHaptic(HapticKind.TICK) },
        onGestureUpdate = { isBrightness, percent ->
            onFullscreenGestureUpdateListener?.invoke(isBrightness, percent)
        }
    )

    init {
        configureSecureSettings(initialDesktopMode, initialIsDarkAppearance)
        setupClients()
        setupMessagingBridge()
        setupDocumentStartScript()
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
            return fullscreenEdgeGestureHelper.dispatchTouchEvent(ev) { forwarded ->
                super.dispatchTouchEvent(forwarded)
            }
        }

        fullscreenEdgeGestureHelper.reset()

        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isDraggingToMinimize = false
                minimizeGestureRejected = false
                swipeDownStartRawX = ev.rawX
                swipeDownStartRawY = ev.rawY

                if (ev.pointerCount == 1) {
                    val cssScale = if (viewportCssWidth > 0f && width > 0) {
                        width.toFloat() / viewportCssWidth
                    } else {
                        density
                    }
                    val topPx = playerTopCssPx * cssScale
                    val bottomPx = if (playerBottomCssPx > playerTopCssPx + 60f) {
                        playerBottomCssPx * cssScale
                    } else {
                        270f * density
                    }
                    val inPlayerBox = ev.y >= (topPx.coerceAtLeast(16f * density)) && ev.y <= bottomPx
                    if (inPlayerBox) {
                        minimizeVelocityTracker?.recycle()
                        minimizeVelocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                    } else {
                        minimizeGestureRejected = true
                    }
                } else {
                    minimizeGestureRejected = true
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (isDraggingToMinimize) {
                    isDraggingToMinimize = false
                    minimizeVelocityTracker?.recycle()
                    minimizeVelocityTracker = null
                    onMinimizeDragEndListener?.invoke(false)
                }
                minimizeGestureRejected = true
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount > 1) {
                    minimizeGestureRejected = true
                    return super.dispatchTouchEvent(ev)
                }
                val dx = ev.rawX - swipeDownStartRawX
                val dy = ev.rawY - swipeDownStartRawY

                // Portrait watch swipe-down to minimize (screen-space raw coords prevent translationY feedback)
                minimizeVelocityTracker?.addMovement(ev)
                if (!isDraggingToMinimize && !minimizeGestureRejected) {
                    when {
                        dy < -touchSlop -> minimizeGestureRejected = true
                        abs(dx) > touchSlop && abs(dx) >= abs(dy) -> minimizeGestureRejected = true
                        dy > touchSlop * 1.5f && dy > abs(dx) * 1.4f -> {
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
                    val dy = (ev.rawY - swipeDownStartRawY).coerceAtLeast(0f)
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

    fun ensureBackgroundVisibilityAlive() {
        if (lastRealWindowVisibility != View.VISIBLE && keepBackgroundAudioAlive) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        val wasHidden = lastRealWindowVisibility != View.VISIBLE
        lastRealWindowVisibility = visibility
        if (visibility != View.VISIBLE && keepBackgroundAudioAlive) {
            super.onWindowVisibilityChanged(View.VISIBLE)
            return
        }
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE && wasHidden) {
            forceVideoRepaint()
        }
    }

    private fun resolveJsThemeName(mode: AppThemeMode, isDarkAppearance: Boolean): String {
        return when (mode) {
            AppThemeMode.OLED_DARK -> "OLED_DARK"
            AppThemeMode.DARK -> "DARK"
            AppThemeMode.LIGHT -> "LIGHT"
            AppThemeMode.SYSTEM -> if (isDarkAppearance) "OLED_DARK" else "LIGHT"
        }
    }

    private fun buildThemeCookie(isLight: Boolean, existingCookieHeader: String? = null): String {
        val tz = Uri.encode(TimeZone.getDefault().id)
        val f6 = if (isLight) "80000" else "400"
        val existingPref = existingCookieHeader
            ?.split(';')
            ?.map { it.trim() }
            ?.firstOrNull { it.startsWith("PREF=") }
            ?.removePrefix("PREF=")
            .orEmpty()
        val params = LinkedHashMap<String, String>()
        if (existingPref.isNotBlank()) {
            for (part in existingPref.split('&')) {
                val eq = part.indexOf('=')
                if (eq > 0) {
                    params[part.substring(0, eq)] = part.substring(eq + 1)
                }
            }
        }
        params["f6"] = f6
        params["tz"] = tz
        val merged = params.entries.joinToString("&") { "${it.key}=${it.value}" }
        return "PREF=$merged; path=/; domain=.youtube.com"
    }

    private fun configureSecureSettings(desktopMode: Boolean, isDarkAppearance: Boolean) {
        setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

        val s = settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = false

        s.userAgentString = if (desktopMode) customDesktopUserAgent else customMobileUserAgent
        s.setSupportZoom(true)
        s.builtInZoomControls = desktopMode
        s.displayZoomControls = false
        setInitialScale(0)

        s.allowFileAccess = false
        s.allowContentAccess = false
        s.setGeolocationEnabled(false)

        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.cacheMode = WebSettings.LOAD_DEFAULT

        applyWebViewDarkening(isDarkAppearance)

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(this, true)
        val prefCookie = buildThemeCookie(!isDarkAppearance, runCatching { cookieManager.getCookie("https://m.youtube.com") }.getOrNull())
        try {
            cookieManager.setCookie("https://m.youtube.com", prefCookie)
            cookieManager.setCookie("https://www.youtube.com", prefCookie)
            cookieManager.flush()
        } catch (e: Exception) {
            Log.w("AFShields", "Theme cookie write error: ${e.message}")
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
            onPageFinishedCallback = { pageLoadListener?.onProgressChanged(100) },
            onUrlUpdatedCallback = { updatedUrl ->
                post { onUrlChangedListener?.invoke(updatedUrl) }
            },
            onMainFrameErrorCallback = { errorCode, description, failingUrl ->
                post { onMainFrameErrorListener?.invoke(errorCode, description, failingUrl) }
            },
            onMainFrameRecoveredCallback = {
                post { onMainFrameRecoveredListener?.invoke() }
            },
            onRenderProcessGoneCallback = {
                post { onRenderProcessGoneListener?.invoke(this) }
            }
        )
        customWebViewClient = client
        webViewClient = client
        val chromeClient = YouTubeWebChromeClient(
            context = context,
            fullscreenListener = fullscreenListener,
            pageLoadListener = pageLoadListener
        )
        customWebChromeClient = chromeClient
        webChromeClient = chromeClient
    }

    fun forceHideCustomView() {
        customWebChromeClient?.forceHideCustomView()
    }

    private fun isTrustedOriginUri(raw: String): Boolean {
        if (raw.isEmpty()) return false
        val host = Uri.parse(raw).host?.lowercase(Locale.ROOT) ?: return false
        return host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" ||
            host.endsWith(".youtube-nocookie.com") ||
            host == "youtu.be"
    }

    private fun setupMessagingBridge() {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(
                this,
                "afBridge",
                setOf(
                    "https://youtube.com",
                    "https://*.youtube.com",
                    "https://youtube-nocookie.com",
                    "https://*.youtube-nocookie.com"
                )
            ) { _, message, sourceOrigin, isMainFrame, _ ->
                if (!isMainFrame || !isTrustedOriginUri(sourceOrigin.toString())) return@addWebMessageListener
                val raw = message.data ?: return@addWebMessageListener
                handleBridgePayload(raw)
            }
        } else {
            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun postMessage(rawJson: String) {
                        if (!isTrustedOriginUri(customWebViewClient?.lastCommittedUrl.orEmpty())) return
                        handleBridgePayload(rawJson)
                    }
                },
                "afBridge"
            )
        }
    }

    private fun setupDocumentStartScript() {
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                refreshDocumentStartConfig()
                val scriptlet = YouTubeWebViewClient.loadShieldScriptlet(context)
                if (scriptlet.isNotEmpty()) {
                    WebViewCompat.addDocumentStartJavaScript(
                        this,
                        scriptlet,
                        YOUTUBE_ALLOWED_ORIGINS
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("AFShields", "DocumentStartScript registration skipped: ${e.message}")
        }
    }

    private fun refreshDocumentStartConfig() {
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                configScriptHandler?.remove()
                configScriptHandler = WebViewCompat.addDocumentStartJavaScript(
                    this,
                    YouTubeWebViewClient.buildConfigJs(engine, this),
                    YOUTUBE_ALLOWED_ORIGINS
                )
            }
        } catch (_: Exception) { }
    }

    private fun handleBridgePayload(rawJson: String) {
        val json = runCatching { JSONObject(rawJson) }.getOrNull() ?: return
        when (json.optString("type")) {
            "ad_blocked" -> {
                val reason = json.optString("reason")
                val domain = json.optString("domain").ifBlank { "m.youtube.com" }
                val catName = json.optString("category", BlockCategory.ADVERTISEMENT.name)
                val category = runCatching { BlockCategory.valueOf(catName) }
                    .getOrDefault(BlockCategory.ADVERTISEMENT)
                if (reason.isNotBlank()) {
                    post {
                        statsRepository.recordBlockedRequest(
                            url = reason,
                            domain = domain,
                            resourceType = ResourceType.OTHER,
                            rule = "Scriptlet:$reason",
                            category = category
                        )
                    }
                }
            }
            "player_bounds" -> {
                val left = json.optDouble("left", 0.0).toFloat()
                val top = json.optDouble("top", 0.0).toFloat()
                val right = json.optDouble("right", 0.0).toFloat()
                val bottom = json.optDouble("bottom", 0.0).toFloat()
                val viewportW = json.optDouble("viewportW", 0.0).toFloat()
                playerTopCssPx = top.coerceAtLeast(0f)
                playerBottomCssPx = bottom.coerceAtLeast(0f)
                if (viewportW > 80f) {
                    viewportCssWidth = viewportW
                }

                post {
                    val density = resources.displayMetrics.density.coerceAtLeast(1f)
                    val scale = if (viewportCssWidth > 80f && width > 0) {
                        width.toFloat() / viewportCssWidth
                    } else {
                        density
                    }
                    val rect = if (right - left > 40f && bottom - top > 40f) {
                        val loc = IntArray(2)
                        getLocationOnScreen(loc)
                        Rect(
                            loc[0] + (left * scale).roundToInt(),
                            loc[1] + (top * scale).roundToInt(),
                            loc[0] + (right * scale).roundToInt(),
                            loc[1] + (bottom * scale).roundToInt()
                        )
                    } else {
                        null
                    }
                    onPlayerRectChangedListener?.invoke(rect)
                }
            }
            "bottom_nav_height" -> {
                val heightCss = json.optDouble("height", 0.0).toFloat().coerceIn(0f, 120f)
                post { onBottomNavHeightChangedListener?.invoke(heightCss) }
            }
            "layout_state" -> {
                post {
                    layoutStateListener?.onLayoutStateChanged(
                        isMiniPlayer = json.optBoolean("isMiniPlayer", false),
                        isFullscreen = json.optBoolean("isFullscreen", false),
                        isPlaying = json.optBoolean("isPlaying", false),
                        isWatchPage = json.optBoolean("isWatchPage", false),
                        isVerticalVideo = json.optBoolean("isVertical", false),
                        isShortsPage = json.optBoolean("isShortsPage", false),
                        controlsVisible = json.optBoolean("controlsVisible", false),
                        hasOpenOverlay = json.optBoolean("hasOpenOverlay", false)
                    )
                }
            }
            "media_state" -> {
                post {
                    mediaSessionListener?.onMediaStateChanged(
                        videoId = json.optString("videoId"),
                        title = json.optString("title"),
                        author = json.optString("author"),
                        videoUrl = json.optString("videoUrl"),
                        isPlaying = json.optBoolean("isPlaying", false),
                        positionMs = (json.optDouble("positionSec", 0.0) * 1000.0).toLong(),
                        durationMs = (json.optDouble("durationSec", 0.0) * 1000.0).toLong(),
                        playbackSpeed = json.optDouble("playbackRate", 1.0).toFloat().coerceIn(0.25f, 3.0f)
                    )
                }
            }
            "media_inactive" -> {
                post { mediaSessionListener?.onMediaInactive() }
            }
            "fullscreen_mode" -> {
                val extended = json.optBoolean("isExtended", false)
                post {
                    isFullscreenExtendedActive = extended
                    onFullscreenModeToggleListener?.invoke(extended)
                    performHaptic(HapticKind.TICK)
                }
            }
            "fullscreen_tap" -> {
                post { onFullscreenTapListener?.invoke() }
            }
            "manual_fullscreen_exit" -> {
                post { onManualFullscreenExitListener?.invoke() }
            }
            "sponsor_skipped" -> {
                val category = json.optString("category", "sponsor")
                val durationSec = json.optDouble("durationSec", 0.0).toFloat()
                post {
                    statsRepository.recordSponsorSkipped(category, durationSec)
                    performHaptic(HapticKind.CONFIRM)
                }
            }
            "haptic" -> {
                post { performHaptic(HapticKind.CONFIRM) }
            }
        }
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
            Log.w("AFShields", "WebView darkening config error: ${e.message}")
        }
    }

    enum class HapticKind { CONFIRM, TICK }

    fun performHaptic(kind: HapticKind = HapticKind.CONFIRM) {
        if (!isCustomHapticFeedbackEnabled) return
        try {
            isHapticFeedbackEnabled = true
            val constant = when {
                kind == HapticKind.TICK -> HapticFeedbackConstants.CLOCK_TICK
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
                else -> HapticFeedbackConstants.VIRTUAL_KEY
            }
            performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
        } catch (_: Exception) { }
    }

    fun setThemeMode(mode: AppThemeMode, isDarkAppearance: Boolean) {
        val jsTheme = resolveJsThemeName(mode, isDarkAppearance)
        val isLight = !isDarkAppearance
        effectiveThemeName = jsTheme

        val bgColor = when (jsTheme) {
            "LIGHT" -> Color.WHITE
            "DARK" -> Color.parseColor("#0F0F11")
            else -> Color.BLACK
        }
        setBackgroundColor(bgColor)
        applyWebViewDarkening(isDarkAppearance)

        val cookieManager = CookieManager.getInstance()
        val prefCookie = buildThemeCookie(isLight, runCatching { cookieManager.getCookie("https://m.youtube.com") }.getOrNull())
        try {
            cookieManager.setCookie("https://m.youtube.com", prefCookie)
            cookieManager.setCookie("https://www.youtube.com", prefCookie)
            cookieManager.flush()
        } catch (_: Exception) { }

        refreshDocumentStartConfig()
        val polarityChanged = lastIsLightPolarity != isLight
        lastIsLightPolarity = isLight

        if (polarityChanged && !url.isNullOrEmpty() && url != "about:blank") {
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
        refreshDocumentStartConfig()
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
        refreshDocumentStartConfig()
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
        refreshDocumentStartConfig()
        evaluateJavascript(
            "if (typeof window.__af_set_sponsorblock_enabled === 'function') { window.__af_set_sponsorblock_enabled($enabled); }",
            null
        )
    }

    fun setVideoQuality(qualityCode: String) {
        preferredQualityCode = qualityCode
        refreshDocumentStartConfig()
        evaluateJavascript(
            "if (typeof window.__af_set_preferred_quality === 'function') { window.__af_set_preferred_quality('$qualityCode'); }",
            null
        )
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        preferredPlaybackSpeed = clamped
        refreshDocumentStartConfig()
        evaluateJavascript(
            "if (typeof window.__af_set_playback_speed === 'function') { window.__af_set_playback_speed($clamped); } else { var v = document.querySelector('video'); if (v) v.playbackRate = $clamped; }",
            null
        )
    }

    fun seekToMs(positionMs: Long) {
        val sec = (positionMs.coerceAtLeast(0L)) / 1000.0
        evaluateJavascript(
            "if (typeof window.__af_seek_to === 'function') { window.__af_seek_to($sec); } else { var v = document.querySelector('video'); if (v) v.currentTime = $sec; }",
            null
        )
    }

    fun seekRelativeMs(deltaMs: Long) {
        val deltaSec = deltaMs / 1000.0
        evaluateJavascript(
            "if (typeof window.__af_seek_relative === 'function') { window.__af_seek_relative($deltaSec); } else { var v = document.querySelector('video'); if (v) v.currentTime = Math.max(0, v.currentTime + ($deltaSec)); }",
            null
        )
    }

    fun setVolumeMultiplier(multiplier: Float) {
        val clamped = multiplier.coerceIn(0f, 1f)
        evaluateJavascript(
            "var v = document.querySelector('video'); if (v) v.volume = $clamped;",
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

    fun togglePlaybackExplicitly() {
        evaluateJavascript(
            "var v = document.querySelector('video'); if (v) { if (v.paused) { if (typeof window.__af_explicit_play === 'function') window.__af_explicit_play(); else v.play(); } else { if (typeof window.__af_explicit_pause === 'function') window.__af_explicit_pause(); else v.pause(); } }",
            null
        )
    }

    fun playNextTrack() {
        evaluateJavascript(
            "var b = document.querySelector('.ytp-next-button, button[aria-label*=\"Next video\" i], button[aria-label*=\"Next\" i]'); if (b) b.click();",
            null
        )
    }

    fun playPreviousTrack() {
        evaluateJavascript(
            "var b = document.querySelector('.ytp-prev-button, button[aria-label*=\"Previous video\" i], button[aria-label*=\"Previous\" i]'); if (b) b.click();",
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
        refreshDocumentStartConfig()
        evaluateJavascript(
            "window.__af_desktop_mode = $enabled; if (typeof window.__af_set_desktop_mode === 'function') { window.__af_set_desktop_mode($enabled); }",
            null
        )

        val currentUrl = url ?: return
        if (currentUrl == "about:blank") return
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
        isPipModeState = active
        refreshDocumentStartConfig()
        evaluateJavascript(
            "window.__af_pip_active = $active; if (typeof window.__af_set_pip_mode === 'function') { window.__af_set_pip_mode($active); } else { document.documentElement.classList.toggle('af-pip-mode', $active); if (document.body) document.body.classList.toggle('af-pip-mode', $active); }",
            null
        )
    }

    fun setInAppMiniPlayer(active: Boolean) {
        isInAppMiniPlayerState = active
        isMiniPlayerTouchLocked = active
        refreshDocumentStartConfig()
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

    fun forceVideoRepaint() {
        post {
            requestLayout()
            invalidate()
            evaluateJavascript(
                "if (typeof window.__af_repaint_video === 'function') { window.__af_repaint_video(); } else { window.dispatchEvent(new Event('resize')); }",
                null
            )
        }
        postDelayed({
            requestLayout()
            invalidate()
            evaluateJavascript(
                "if (typeof window.__af_repaint_video === 'function') { window.__af_repaint_video(); }",
                null
            )
        }, 140L)
    }

    fun onHostResume(inPipMode: Boolean) {
        if (!inPipMode) {
            setPipMode(false)
            if (keepBackgroundAudioAlive) {
                forceVideoRepaint()
            }
        }
    }

    fun parkAndSilence() {
        isMiniPlayerTouchLocked = false
        isInAppMiniPlayerState = false
        isPipModeState = false
        keepBackgroundAudioAlive = false
        isFullscreenExtendedActive = false
        fullscreenEdgeGestureHelper.reset()
        lastVisualRole = ""
        playerTopCssPx = 48f
        playerBottomCssPx = 266f
        viewportCssWidth = 0f
        pausePlaybackExplicitly()
        setInAppMiniPlayer(false)
        setFullscreenExtendedMode(false)
        customWebViewClient?.resetCommittedState()
        customWebViewClient?.pendingClearHistoryOnCommit = true
        clearHistory()
        loadUrl("about:blank")
    }

    fun exitPlayerFullscreen() {
        evaluateJavascript("if (typeof window.__af_exit_fullscreen === 'function') { window.__af_exit_fullscreen(); }", null)
    }

    private fun findPreviousNonBlankStepOffset(): Int? {
        val history = copyBackForwardList()
        val cur = history.currentIndex
        for (i in (cur - 1) downTo 0) {
            val itemUrl = history.getItemAtIndex(i)?.url.orEmpty()
            if (itemUrl.isNotBlank() && !itemUrl.startsWith("about:")) {
                return i - cur
            }
        }
        return null
    }

    fun canGoBackSkippingBlank(): Boolean = findPreviousNonBlankStepOffset() != null

    fun goBackSkippingBlank(): Boolean {
        val offset = findPreviousNonBlankStepOffset() ?: return false
        if (canGoBackOrForward(offset)) {
            goBackOrForward(offset)
            return true
        }
        return false
    }

    fun isAtRootHome(): Boolean {
        val raw = url?.takeIf { it.startsWith("http") }
            ?: customWebViewClient?.lastCommittedUrl.orEmpty()
        if (raw.isBlank()) return true
        val uri = Uri.parse(raw)
        val path = uri.path.orEmpty()
        val hasContentQuery = !uri.getQueryParameter("v").isNullOrBlank() ||
            !uri.getQueryParameter("search_query").isNullOrBlank()
        return (path.isEmpty() || path == "/") && !hasContentQuery
    }

    fun tryDismissInPageOverlay(onResult: (Boolean) -> Unit) {
        val currentUrl = url.orEmpty()
        if (!currentUrl.startsWith("http")) {
            onResult(false)
            return
        }
        evaluateJavascript(
            "(function(){ try { return typeof window.__af_try_dismiss_overlay === 'function' ? !!window.__af_try_dismiss_overlay() : false; } catch(e) { return false; } })();"
        ) { raw ->
            onResult(raw == "true")
        }
    }

    fun closeMiniPlayer() {
        evaluateJavascript(
            """
            (function() {
                var closeBtn = document.querySelector('ytm-miniplayer button[aria-label*="Close" i], .ytm-miniplayer button[aria-label*="Close" i], ytd-miniplayer button[aria-label*="Close" i], ytd-miniplayer #close-button button, button.ytm-miniplayer-close, [aria-label*="Close player" i], [aria-label*="Close miniplayer" i]');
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

    fun openYouTubeHome(clearHistoryOnLoad: Boolean = false) {
        customWebViewClient?.pendingOpenSearchOnFinish = false
        if (clearHistoryOnLoad) {
            customWebViewClient?.pendingClearHistoryOnCommit = true
            clearHistory()
        }
        loadUrl(if (isDesktopModeActive) YOUTUBE_DESKTOP_URL else YOUTUBE_MOBILE_URL)
    }

    fun openYouTubeSearch() {
        val currentUrl = url.orEmpty()
        if (currentUrl.contains("youtube.com", ignoreCase = true) && !currentUrl.startsWith("about:")) {
            evaluateJavascript(
                "(function(){ return typeof window.__af_open_search === 'function' ? window.__af_open_search() : 'need_load'; })();"
            ) { result ->
                val status = result?.trim('"')
                if (status == "opened") {
                    requestFocus()
                } else {
                    customWebViewClient?.pendingOpenSearchOnFinish = true
                    loadUrl(if (isDesktopModeActive) YOUTUBE_DESKTOP_URL else YOUTUBE_MOBILE_URL)
                }
            }
        } else {
            customWebViewClient?.pendingOpenSearchOnFinish = true
            loadUrl(if (isDesktopModeActive) YOUTUBE_DESKTOP_URL else YOUTUBE_MOBILE_URL)
        }
    }

    fun triggerInPageSearchAfterLoad() {
        postDelayed({
            evaluateJavascript(
                "if (typeof window.__af_open_search === 'function') { window.__af_open_search(); }",
                null
            )
            requestFocus()
        }, 180L)
    }

    fun reloadCurrentPage() {
        reload()
    }

    fun clearBrowsingPrivacyData(clearCookies: Boolean, clearStorage: Boolean, clearCache: Boolean) {
        if (clearCache) clearCache(true)
        if (clearStorage) {
            clearFormData()
            WebStorage.getInstance().deleteAllData()
        }
        if (clearCookies) {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    fun trimMemory(level: Int) {
        try {
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                clearCache(false)
            }
        } catch (_: Exception) { }
    }

    companion object {
        const val YOUTUBE_MOBILE_URL = "https://m.youtube.com/"
        const val YOUTUBE_DESKTOP_URL = "https://www.youtube.com/"
        private val YOUTUBE_ALLOWED_ORIGINS = setOf(
            "https://youtube.com",
            "https://*.youtube.com",
            "https://youtube-nocookie.com",
            "https://*.youtube-nocookie.com"
        )
    }
}

/**
 * Shared edge vertical drag handler for fullscreen left-edge brightness and right-edge volume
 * gestures. Used by both [YouTubeWebView] and the native HTML5 custom-view container so both
 * fullscreen paths feel identical without swallowing edge taps or Edge-Back swipes.
 */
internal class FullscreenEdgeGestureHelper(
    private val hostView: View,
    private val isEnabled: () -> Boolean,
    private val onHapticTick: () -> Unit,
    private val onGestureUpdate: (isBrightness: Boolean, percent: Int) -> Unit
) {
    private enum class EdgeZone { NONE, LEFT, RIGHT }

    private val touchSlop: Int = ViewConfiguration.get(hostView.context).scaledTouchSlop
    private val audioManager: AudioManager? by lazy {
        hostView.context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private var startRawX: Float = 0f
    private var startRawY: Float = 0f
    private var prevRawY: Float = 0f
    private var armedZone: EdgeZone = EdgeZone.NONE
    private var isDragging: Boolean = false
    private var brightness: Float = -1f
    private var brightnessBucket: Int = -1
    private var audioStep: Int = -1
    private var audioFloat: Float = 0f

    fun reset() {
        armedZone = EdgeZone.NONE
        isDragging = false
    }

    fun dispatchTouchEvent(ev: MotionEvent, superDispatch: (MotionEvent) -> Boolean): Boolean {
        if (!isEnabled()) {
            reset()
            return superDispatch(ev)
        }

        val density = hostView.resources.displayMetrics.density.coerceAtLeast(1f)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                reset()
                startRawX = ev.rawX
                startRawY = ev.rawY
                prevRawY = ev.rawY
                val width = hostView.width
                val height = hostView.height
                if (ev.pointerCount == 1 && width > 0 && height > 0) {
                    val edgeWidthPx = 76f * density
                    val topGuard = height * 0.10f
                    val bottomGuard = height * 0.90f
                    if (ev.y in topGuard..bottomGuard) {
                        armedZone = when {
                            ev.x <= edgeWidthPx -> EdgeZone.LEFT
                            ev.x >= width - edgeWidthPx -> EdgeZone.RIGHT
                            else -> EdgeZone.NONE
                        }
                        if (armedZone == EdgeZone.LEFT) {
                            val existing = hostView.context.findActivity()?.window?.attributes?.screenBrightness ?: -1f
                            brightness = if (existing >= 0f) existing else 0.5f
                            brightnessBucket = (brightness * 10f).roundToInt()
                        } else if (armedZone == EdgeZone.RIGHT) {
                            audioManager?.let { mgr ->
                                val maxVol = mgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val curVol = mgr.getStreamVolume(AudioManager.STREAM_MUSIC)
                                audioFloat = curVol.toFloat() / maxVol.toFloat()
                                audioStep = curVol
                            }
                        }
                    }
                }
                return superDispatch(ev)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                reset()
                return superDispatch(ev)
            }

            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount > 1) {
                    reset()
                    return superDispatch(ev)
                }
                val dx = ev.rawX - startRawX
                val dy = ev.rawY - startRawY
                val stepDy = ev.rawY - prevRawY
                prevRawY = ev.rawY

                if (armedZone != EdgeZone.NONE) {
                    if (!isDragging) {
                        if (abs(dx) > touchSlop && abs(dx) >= abs(dy)) {
                            armedZone = EdgeZone.NONE
                        } else if (abs(dy) > touchSlop * 1.35f && abs(dy) > abs(dx) * 1.35f) {
                            isDragging = true
                            hostView.cancelLongPress()
                            hostView.parent?.requestDisallowInterceptTouchEvent(true)
                            val cancelEvent = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                            superDispatch(cancelEvent)
                            cancelEvent.recycle()
                        }
                    }
                    if (isDragging) {
                        val travelHeight = hostView.height.coerceAtLeast(1) * 0.65f
                        val deltaFrac = -stepDy / travelHeight
                        if (armedZone == EdgeZone.LEFT) {
                            brightness = (brightness + deltaFrac).coerceIn(0.02f, 1.0f)
                            hostView.context.findActivity()?.window?.let { win ->
                                val lp: WindowManager.LayoutParams = win.attributes
                                lp.screenBrightness = brightness
                                win.attributes = lp
                            }
                            val pct = (brightness * 100f).roundToInt()
                            val bucket = pct / 10
                            if (bucket != brightnessBucket) {
                                brightnessBucket = bucket
                                onHapticTick()
                            }
                            onGestureUpdate(true, pct)
                        } else if (armedZone == EdgeZone.RIGHT) {
                            audioManager?.let { mgr ->
                                val maxVol = mgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                audioFloat = (audioFloat + deltaFrac).coerceIn(0f, 1f)
                                val targetStep = (audioFloat * maxVol).roundToInt().coerceIn(0, maxVol)
                                if (targetStep != audioStep) {
                                    audioStep = targetStep
                                    mgr.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                                    onHapticTick()
                                }
                                val pct = (targetStep * 100f / maxVol).roundToInt()
                                onGestureUpdate(false, pct)
                            }
                        }
                        return true
                    }
                }
                return superDispatch(ev)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasDragging = isDragging
                reset()
                return if (wasDragging) true else superDispatch(ev)
            }
        }
        return superDispatch(ev)
    }
}
