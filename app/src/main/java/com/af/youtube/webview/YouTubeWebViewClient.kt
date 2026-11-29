package com.af.youtube.webview

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.WebViewFeature
import com.af.youtube.adblock.engine.AdBlockEngine
import com.af.youtube.adblock.engine.UrlPatternMatcher
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

class YouTubeWebViewClient(
    context: Context,
    private val engine: AdBlockEngine,
    private val onPageFinishedCallback: ((String) -> Unit)? = null,
    private val onUrlUpdatedCallback: ((String) -> Unit)? = null,
    private val onMainFrameErrorCallback: ((errorCode: Int, description: String, failingUrl: String) -> Unit)? = null,
    private val onMainFrameRecoveredCallback: (() -> Unit)? = null,
    private val onRenderProcessGoneCallback: ((WebView) -> Unit)? = null
) : WebViewClient() {

    private val appContext: Context = context.applicationContext
    private val tag = "AFShields"

    @Volatile
    var lastCommittedUrl: String = ""
        private set

    @Volatile
    var lastCommittedHost: String = "m.youtube.com"
        private set

    @Volatile
    private var hasMainFrameErrorThisLoad: Boolean = false

    @Volatile
    private var lastFailingUrlThisLoad: String = ""

    @Volatile
    private var lastInjectedUrlKey: String = ""

    @Volatile
    var pendingClearHistoryOnCommit: Boolean = false

    @Volatile
    var pendingOpenSearchOnFinish: Boolean = false

    private val cachedScriptlet: String by lazy {
        loadShieldScriptlet(appContext)
    }

    init {
        activeHostRef.set(lastCommittedHost)
        ensureServiceWorkerInterception(engine)
    }

    fun resetCommittedState() {
        lastCommittedUrl = ""
        lastCommittedHost = "m.youtube.com"
        hasMainFrameErrorThisLoad = false
        lastFailingUrlThisLoad = ""
        lastInjectedUrlKey = ""
        activeHostRef.set(lastCommittedHost)
    }

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        if (request == null) return null
        return interceptRequest(engine, request, lastCommittedHost)
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val uri = request?.url ?: return false
        val urlString = uri.toString()
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: ""

        if (scheme == "intent" || scheme == "vnd.youtube") {
            return handleAppRedirectScheme(view, uri, urlString, scheme)
        }

        val host = uri.host?.lowercase(Locale.ROOT) ?: ""
        if (isPermittedHost(host)) {
            if (engine.isEnabled && request.isForMainFrame && TRACKING_QUERY_PARAMS.any { uri.queryParameterNames.contains(it) }) {
                val cleaned = stripTrackingParams(uri)
                if (cleaned != urlString) {
                    view?.post { view.loadUrl(cleaned) }
                    return true
                }
            }
            return false
        }

        if (scheme == "http" || scheme == "https") {
            // Only allow external browser for known trusted non-YouTube domains.
            // Block unrecognised external navigation to prevent open-redirect abuse.
            val allowedExternalHosts = setOf(
                "accounts.google.com", "myaccount.google.com",
                "support.google.com", "policies.google.com"
            )
            val hostOk = allowedExternalHosts.any { allowed ->
                host == allowed || host.endsWith(".$allowed")
            }
            if (hostOk) {
                try {
                    appContext.startActivity(
                        Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    )
                } catch (e: Exception) {
                    Log.w(tag, "Failed to launch external browser for $urlString: ${e.message}")
                }
            } else {
                Log.d(tag, "Blocked unrecognised external navigation to: $urlString")
            }
            return true
        }

        return true
    }

    private fun handleAppRedirectScheme(
        view: WebView?,
        uri: Uri,
        urlString: String,
        scheme: String
    ): Boolean {
        try {
            if (scheme == "vnd.youtube") {
                val ssp = uri.schemeSpecificPart?.removePrefix("//")?.trim() ?: ""
                val paramV = uri.getQueryParameter("v")?.trim().orEmpty()
                val rawQuery = uri.query?.takeIf { it.isNotBlank() }?.let { "?$it" } ?: ""
                val pathBeforeQuery = ssp.substringBefore('?').trim('/')
                val targetUrl = when {
                    paramV.isNotEmpty() -> "https://m.youtube.com/watch$rawQuery"
                    pathBeforeQuery.isNotEmpty() && !pathBeforeQuery.contains('/') &&
                        !pathBeforeQuery.equals("watch", ignoreCase = true) && !pathBeforeQuery.contains('.') ->
                        "https://m.youtube.com/watch?v=$pathBeforeQuery" +
                            (uri.query?.takeIf { it.isNotBlank() }?.let { "&$it" } ?: "")
                    pathBeforeQuery.isNotEmpty() -> "https://m.youtube.com/$pathBeforeQuery$rawQuery"
                    else -> "https://m.youtube.com/"
                }
                view?.post { view.loadUrl(targetUrl) }
                return true
            }
            val parsedIntent = Intent.parseUri(urlString, Intent.URI_INTENT_SCHEME)
            val fallbackUrl = parsedIntent.getStringExtra("browser_fallback_url")
            if (!fallbackUrl.isNullOrEmpty()) {
                view?.post { view.loadUrl(fallbackUrl) }
                return true
            }
            val rawHost = uri.host ?: "m.youtube.com"
            val path = uri.path ?: ""
            val query = uri.query?.let { "?$it" } ?: ""
            val targetHost = if (rawHost.contains("youtube.com")) rawHost else "m.youtube.com"
            view?.post { view.loadUrl("https://$targetHost$path$query") }
        } catch (e: Exception) {
            Log.w(tag, "Failed to parse redirect URI: ${e.message}")
        }
        return true
    }

    private fun stripTrackingParams(uri: Uri): String {
        val builder = uri.buildUpon().clearQuery()
        for (name in uri.queryParameterNames) {
            if (name !in TRACKING_QUERY_PARAMS) {
                for (value in uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, value)
                }
            }
        }
        return builder.build().toString()
    }

    private fun isPermittedHost(host: String): Boolean {
        if (host.isEmpty()) return false
        val allowedSuffixes = listOf(
            "youtube.com",
            "youtube-nocookie.com",
            "youtu.be",
            "googlevideo.com",
            "google.com",
            "gstatic.com",
            "googleusercontent.com",
            "ytimg.com"
        )
        if (allowedSuffixes.any { host == it || host.endsWith(".$it") }) return true
        return ACCOUNTS_GOOGLE_HOST_REGEX.matches(host)
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        if (url != null && url.startsWith("chrome-error://")) {
            hasMainFrameErrorThisLoad = true
            return
        }
        if (url.isNullOrBlank() || url.startsWith("about:")) return
        hasMainFrameErrorThisLoad = false
        lastFailingUrlThisLoad = ""
        lastInjectedUrlKey = ""
        updateCommittedOrigin(url)
    }

    override fun onPageCommitVisible(view: WebView?, url: String?) {
        super.onPageCommitVisible(view, url)
        if (view != null && url != null) {
            if (url.startsWith("about:")) {
                resetCommittedState()
                view.clearHistory()
                pendingClearHistoryOnCommit = true
                onUrlUpdatedCallback?.invoke(url)
                return
            }
            if (url.startsWith("chrome-error://")) {
                hasMainFrameErrorThisLoad = true
                val fallback = lastFailingUrlThisLoad.ifBlank {
                    lastCommittedUrl.ifBlank { YouTubeWebView.YOUTUBE_MOBILE_URL }
                }
                onMainFrameErrorCallback?.invoke(-2, "Unable to reach YouTube", fallback)
                return
            }
            if (pendingClearHistoryOnCommit && !hasMainFrameErrorThisLoad) {
                pendingClearHistoryOnCommit = false
                view.clearHistory()
            }
            updateCommittedOrigin(url)
            if (!hasMainFrameErrorThisLoad) {
                onMainFrameRecoveredCallback?.invoke()
            }
            injectShields(view, url)
            onPageFinishedCallback?.invoke(url)
        }
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        if (view != null && url != null) {
            if (url.startsWith("about:")) {
                resetCommittedState()
                view.clearHistory()
                pendingClearHistoryOnCommit = true
                onUrlUpdatedCallback?.invoke(url)
                return
            }
            if (url.startsWith("chrome-error://")) {
                hasMainFrameErrorThisLoad = true
                val fallback = lastFailingUrlThisLoad.ifBlank {
                    lastCommittedUrl.ifBlank { YouTubeWebView.YOUTUBE_MOBILE_URL }
                }
                onMainFrameErrorCallback?.invoke(-2, "Unable to reach YouTube", fallback)
                return
            }
            if (pendingClearHistoryOnCommit && !hasMainFrameErrorThisLoad && url == lastCommittedUrl) {
                pendingClearHistoryOnCommit = false
                view.clearHistory()
            }
            updateCommittedOrigin(url)
            if (!hasMainFrameErrorThisLoad) {
                onMainFrameRecoveredCallback?.invoke()
            }
            injectShields(view, url)
            onPageFinishedCallback?.invoke(url)
            if (pendingOpenSearchOnFinish) {
                pendingOpenSearchOnFinish = false
                (view as? YouTubeWebView)?.triggerInPageSearchAfterLoad()
            }
        }
    }

    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        if (view != null && url != null && !url.startsWith("about:") && !url.startsWith("chrome-error://")) {
            updateCommittedOrigin(url)
            injectShields(view, url)
        }
    }

    private fun updateCommittedOrigin(url: String?) {
        if (!url.isNullOrEmpty() && !url.startsWith("about:") && !url.startsWith("chrome-error://")) {
            lastCommittedUrl = url
            val extracted = UrlPatternMatcher.extractDomainFromUrl(url)
            if (extracted.isNotEmpty()) {
                lastCommittedHost = extracted
                activeHostRef.set(extracted)
            }
            onUrlUpdatedCallback?.invoke(url)
        }
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
    ) {
        super.onReceivedError(view, request, error)
        if (request?.isForMainFrame == true && error != null) {
            val code = error.errorCode
            val desc = error.description?.toString().orEmpty()
            if (desc.contains("ERR_ABORTED", ignoreCase = true) || code == ERROR_UNSUPPORTED_SCHEME) {
                return
            }
            hasMainFrameErrorThisLoad = true
            val reqUrl = request.url.toString()
            if (!reqUrl.startsWith("chrome-error://")) {
                lastFailingUrlThisLoad = reqUrl
            }
            onMainFrameErrorCallback?.invoke(code, desc, reqUrl)
        }
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?
    ) {
        super.onReceivedHttpError(view, request, errorResponse)
        if (request?.isForMainFrame == true && errorResponse != null) {
            val status = errorResponse.statusCode
            if (status >= 500) {
                hasMainFrameErrorThisLoad = true
                lastFailingUrlThisLoad = request.url.toString()
                onMainFrameErrorCallback?.invoke(status, "HTTP $status ${errorResponse.reasonPhrase}", lastFailingUrlThisLoad)
            }
        }
    }

    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        Log.e(tag, "Render process exited; didCrash=${detail?.didCrash()}")
        if (view != null) {
            val callback = onRenderProcessGoneCallback
            if (callback != null) {
                view.post { callback(view) }
            } else {
                val target = lastCommittedUrl.ifBlank { YouTubeWebView.YOUTUBE_MOBILE_URL }
                view.post { runCatching { view.loadUrl(target) } }
            }
        }
        return true
    }

    private fun injectShields(view: WebView, url: String) {
        if (url.startsWith("about:")) return
        try {
            val ytwv = view as? YouTubeWebView
            val configJs = buildConfigJs(engine, ytwv)
            view.evaluateJavascript(configJs, null)

            val domain = UrlPatternMatcher.extractDomainFromUrl(url)
            if (engine.isEnabled && engine.isCosmeticEnabled) {
                val cosmeticJs = engine.cosmeticManager.generateInjectionJs(domain)
                if (cosmeticJs.isNotEmpty()) {
                    view.evaluateJavascript(cosmeticJs, null)
                }
            } else {
                view.evaluateJavascript(engine.cosmeticManager.generateRemovalJs(), null)
            }

            if (cachedScriptlet.isNotEmpty()) {
                // Re-running init triggers __af_reinit_shields if already mounted in the same document
                if (lastInjectedUrlKey != url) {
                    lastInjectedUrlKey = url
                    view.evaluateJavascript(cachedScriptlet, null)
                }
            }
        } catch (e: Exception) {
            Log.e(tag, "Error injecting shields: ${e.message}")
        }
    }

    companion object {
        private val TRACKING_QUERY_PARAMS = setOf("si")
        private val ACCOUNTS_GOOGLE_HOST_REGEX =
            Regex("""^accounts\.google\.(?:com|[a-z]{2}|co\.[a-z]{2}|com\.[a-z]{2})$""")
        private val activeHostRef = AtomicReference("m.youtube.com")
        @Volatile
        private var swInitialized = false

        private fun ensureServiceWorkerInterception(engine: AdBlockEngine) {
            if (swInitialized) return
            swInitialized = true
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE)) {
                try {
                    val swController = ServiceWorkerControllerCompat.getInstance()
                    swController.setServiceWorkerClient(object : ServiceWorkerClientCompat() {
                        override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                            return interceptRequest(engine, request, activeHostRef.get() ?: "m.youtube.com")
                        }
                    })
                } catch (e: Throwable) {
                    Log.w("AFShields", "ServiceWorker interception restricted: ${e.message}")
                }
            }
        }

        private fun interceptRequest(
            engine: AdBlockEngine,
            request: WebResourceRequest,
            originHost: String
        ): WebResourceResponse? {
            val url = request.url.toString()
            val result = engine.evaluate(
                url = url,
                headers = request.requestHeaders,
                isForMainFrame = request.isForMainFrame,
                pageOriginHost = originHost
            )
            if (result.isBlocked) {
                return WebResourceResponse(
                    "text/plain",
                    "UTF-8",
                    ByteArrayInputStream(ByteArray(0))
                )
            }
            return null
        }

        fun loadShieldScriptlet(context: Context): String {
            return try {
                context.assets.open("filters/youtube_shields_scriptlet.js").use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                }
            } catch (e: Exception) {
                Log.e("AFShields", "Failed to load shields scriptlet: ${e.message}")
                ""
            }
        }

        fun buildConfigJs(engine: AdBlockEngine, ytwv: YouTubeWebView?): String {
            return buildString {
                append("window.__af_shields_enabled = ").append(engine.isEnabled).append(';')
                append("window.__af_cosmetic_enabled = ").append(engine.isCosmeticEnabled).append(';')
                if (ytwv != null) {
                    append("window.__af_sponsorblock_enabled = ").append(ytwv.isSponsorBlockActive).append(';')
                    append("window.__af_desktop_mode = ").append(ytwv.desktopModeActive).append(';')
                    append("window.__af_current_theme = '").append(ytwv.effectiveThemeNameValue).append("';")
                    append("window.__af_preferred_quality = '").append(ytwv.preferredQualityCode).append("';")
                    append("window.__af_preferred_speed = ").append(ytwv.preferredPlaybackSpeed).append(';')
                    append("window.__af_inapp_miniplayer = ").append(ytwv.inAppMiniPlayerActive).append(';')
                    append("window.__af_pip_active = ").append(ytwv.pipModeActive).append(';')
                }
            }
        }
    }
}
